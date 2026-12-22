package cc.vulpfm.app;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.io.File;

/**
 * Cache housekeeping for Fox FM:
 *   - deletes cacheDir (logos, downloaded update APKs, web cache) on the first launch after any
 *     install/update,
 *   - clears everything when the cache grows past 20 MB,
 *   - keeps the logo cache under 6 MB,
 *   - schedules a weekly framework JobScheduler job (no extra libraries).
 */
final class CacheCleaner {
    static final long MAX_CACHE_BYTES = 20L * 1024 * 1024;
    static final long LOGO_CACHE_MAX_BYTES = LogoLoader.MAX_DISK_BYTES;
    static final long WEEK_MS = 7L * 24 * 60 * 60 * 1000;
    static final int JOB_ID = 0x464f5832; // "FOX2"
    private static final long OLD_APK_MS = 7L * 24 * 60 * 60 * 1000;

    private CacheCleaner() {}

    /** Called from MainActivity.onCreate: first launch after install/update, size cap, weekly job. */
    static void onAppOpen(Context context) {
        final Context app = context.getApplicationContext();
        final SharedPreferences p = app.getSharedPreferences("fox", Context.MODE_PRIVATE);
        final int code = UpdateChecker.currentVersionCode(app);
        final int last = p.getInt("last_run_version_code", 0);
        final boolean afterInstall = code > 0 && last != code;
        if (afterInstall) p.edit().putInt("last_run_version_code", code).apply();
        scheduleWeekly(app);
        new Thread(() -> {
            try {
                if (afterInstall) {
                    clearAll(app);
                    return;
                }
                if (totalCacheBytes(app) > MAX_CACHE_BYTES) {
                    clearAll(app);
                    return;
                }
                LogoLoader.trimDisk(app, LOGO_CACHE_MAX_BYTES);
                deleteOldApks(app, OLD_APK_MS);
            } catch (Throwable ignored) { }
        }, "fox-cache-open").start();
    }

    /** Scheduled job work: keep the cache bounded between launches. */
    static void cleanInBackground(Context context) {
        Context app = context.getApplicationContext();
        try {
            if (totalCacheBytes(app) > MAX_CACHE_BYTES) {
                clearAll(app);
                return;
            }
            LogoLoader.trimDisk(app, LOGO_CACHE_MAX_BYTES);
            deleteOldApks(app, OLD_APK_MS);
        } catch (Throwable ignored) { }
    }

    static void scheduleWeekly(Context context) {
        try {
            JobScheduler js = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            if (Build.VERSION.SDK_INT >= 24 && js.getPendingJob(JOB_ID) != null) return;
            ComponentName cn = new ComponentName(context.getApplicationContext(), CacheCleanJobService.class);
            JobInfo job = new JobInfo.Builder(JOB_ID, cn)
                    .setPeriodic(WEEK_MS)
                    .setPersisted(true)
                    .build();
            js.schedule(job);
        } catch (Throwable ignored) { }
    }

    static long totalCacheBytes(Context context) {
        Context app = context.getApplicationContext();
        long total = sizeOf(app.getCacheDir());
        File ext = app.getExternalCacheDir();
        if (ext != null) total += sizeOf(ext);
        return total;
    }

    /** Deletes cacheDir + external cacheDir contents and any temporary .apk/.part files. */
    static long clearAll(Context context) {
        Context app = context.getApplicationContext();
        long freed = 0;
        File cache = app.getCacheDir();
        if (cache != null) freed += deleteContents(cache);
        File ext = app.getExternalCacheDir();
        if (ext != null) freed += deleteContents(ext);
        freed += deleteTempFiles(app.getFilesDir());
        File extFiles = app.getExternalFilesDir(null);
        if (extFiles != null) freed += deleteTempFiles(extFiles);
        LogoLoader.clearMemory();
        return freed;
    }

    static long sizeOf(File file) {
        if (file == null || !file.exists()) return 0;
        if (file.isFile()) return file.length();
        File[] children = file.listFiles();
        if (children == null) return 0;
        long total = 0;
        for (File child : children) total += sizeOf(child);
        return total;
    }

    private static long deleteContents(File dir) {
        if (dir == null || !dir.isDirectory()) return 0;
        File[] children = dir.listFiles();
        if (children == null) return 0;
        long freed = 0;
        for (File child : children) {
            if (child.isDirectory()) {
                freed += deleteContents(child);
                child.delete();
            } else {
                long len = child.length();
                if (child.delete()) freed += len;
            }
        }
        return freed;
    }

    private static long deleteTempFiles(File root) {
        if (root == null || !root.isDirectory()) return 0;
        File[] children = root.listFiles();
        if (children == null) return 0;
        long freed = 0;
        for (File f : children) {
            if (f.isDirectory()) {
                if (f.getName().equals("updates")) freed += deleteContents(f);
                continue;
            }
            String n = f.getName().toLowerCase();
            if (n.endsWith(".apk") || n.endsWith(".part") || n.endsWith(".apk.part")) {
                long len = f.length();
                if (f.delete()) freed += len;
            }
        }
        return freed;
    }

    private static void deleteOldApks(Context context, long maxAgeMs) {
        long cutoff = System.currentTimeMillis() - maxAgeMs;
        File dir = new File(context.getCacheDir(), "updates");
        File[] files = dir.isDirectory() ? dir.listFiles() : null;
        if (files == null) return;
        for (File f : files) {
            if (!f.isFile()) continue;
            String n = f.getName().toLowerCase();
            if ((n.endsWith(".apk") || n.endsWith(".part")) && f.lastModified() < cutoff) f.delete();
        }
    }
}
