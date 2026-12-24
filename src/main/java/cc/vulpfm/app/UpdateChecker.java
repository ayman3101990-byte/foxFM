package cc.vulpfm.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Self-update from the public Cloudflare R2 bucket (HTTPS only, r2.dev hosts only).
 *
 * latest.json must carry versionCode, versionName, apk (https), size and sha256.
 * Size and sha256 are mandatory; the downloaded APK is verified (package name,
 * version code, signing certificate) before it is handed to the installer.
 */
final class UpdateChecker {

    static final String RAW_LATEST = "https://pub-bed5fe4f815d43409a7a80e9acdfe89c.r2.dev/latest.json";
    static final long CHECK_TTL_MS = 12L * 60 * 60 * 1000;
    static final String UA = "FoXFM-Android-Updater";
    /** SHA-256 of the release signing certificate; an APK with any other signer is refused. */
    static final String EXPECTED_CERT_SHA256 = "fe607df9f3ec807e5ce656f27bc64de0d1c6cbff294eac2af9133a0054e04d97";
    private static final long MAX_APK_BYTES = 200L * 1024 * 1024;

    private UpdateChecker() {}

    static final class Info {
        int versionCode;
        String versionName = "";
        String apkUrl = "";
        String notes = "";
        String sha256 = "";
        long size;
    }

    interface Progress { void onProgress(int percent, long done, long total); }

    // ---------------------------------------------------------------- stored state

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("fox", Context.MODE_PRIVATE);
    }

    static boolean due(Context c) {
        long at = prefs(c).getLong("update_last_check", 0);
        return at <= 0 || System.currentTimeMillis() - at >= CHECK_TTL_MS;
    }

    static void markChecked(Context c) {
        prefs(c).edit().putLong("update_last_check", System.currentTimeMillis()).apply();
    }

    static int currentVersionCode(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? (int) pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    static String currentVersionName(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionName == null ? "" : pi.versionName;
        } catch (Exception e) {
            return "";
        }
    }

    // ---------------------------------------------------------------- host allow-list

    static boolean trustedUrl(URL u) {
        if (u == null) return false;
        if (!"https".equalsIgnoreCase(u.getProtocol())) return false;
        String h = u.getHost();
        if (h == null) return false;
        h = h.toLowerCase(Locale.US);
        return h.equals("r2.dev") || h.endsWith(".r2.dev");
    }

    // ---------------------------------------------------------------- reading

    static Info fetchLatest() throws Exception {
        URL u = new URL(RAW_LATEST);
        if (!trustedUrl(u)) throw new Exception("update url not trusted");
        Info info = parseLatestJson(get(u, 32000));
        if (info == null || info.versionCode <= 0 || info.apkUrl.isEmpty()) throw new Exception("update info unavailable");
        return info;
    }

    private static String get(URL url, int maxBytes) throws Exception {
        HttpURLConnection c = null;
        try {
            URL cur = url;
            for (int hop = 0; hop < 4; hop++) {
                if (!trustedUrl(cur)) throw new Exception("untrusted host");
                c = (HttpURLConnection) cur.openConnection();
                c.setInstanceFollowRedirects(false);
                c.setRequestMethod("GET");
                c.setConnectTimeout(10000);
                c.setReadTimeout(15000);
                c.setUseCaches(false);
                c.setRequestProperty("User-Agent", UA);
                c.setRequestProperty("Accept", "application/json");
                int code = c.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = c.getHeaderField("Location");
                    c.disconnect(); c = null;
                    if (loc == null || loc.isEmpty()) throw new Exception("bad redirect");
                    cur = new URL(cur, loc);
                    continue;
                }
                if (code != 200) throw new Exception("HTTP " + code);
                try (InputStream in = c.getInputStream()) {
                    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n, total = 0;
                    while ((n = in.read(buf)) >= 0) {
                        total += n;
                        if (total > maxBytes) throw new Exception("response too large");
                        out.write(buf, 0, n);
                    }
                    return out.toString("UTF-8");
                }
            }
            throw new Exception("too many redirects");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    static Info parseLatestJson(String body) throws Exception {
        JSONObject o = new JSONObject(body);
        Info info = new Info();
        info.versionName = cleanVersion(o.optString("versionName", o.optString("version", "")));
        info.versionCode = o.optInt("versionCode", versionCodeFromName(info.versionName));
        info.apkUrl = firstNonEmpty(o.optString("apk", ""), o.optString("apkUrl", ""), o.optString("url", ""));
        info.sha256 = o.optString("sha256", "").trim().toLowerCase(Locale.US);
        info.notes = o.optString("notes", o.optString("changelog", ""));
        info.size = o.optLong("size", 0);
        return info;
    }

    static String cleanVersion(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        Matcher m = Pattern.compile("(\\d+)\\.(\\d+)(?:\\.(\\d+))?").matcher(s);
        return m.find() ? m.group(0) : s;
    }

    static int versionCodeFromName(String name) {
        if (name == null) return 0;
        Matcher m = Pattern.compile("(\\d+)\\.(\\d+)(?:\\.(\\d+))?").matcher(name);
        if (!m.find()) return 0;
        try {
            int major = Integer.parseInt(m.group(1));
            int minor = Integer.parseInt(m.group(2));
            if (major == 1 && m.group(3) != null) return 60 + Integer.parseInt(m.group(3));
            return major == 1 ? 10 + minor : major * 100 + minor;
        } catch (Exception e) {
            return 0;
        }
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) if (v != null && !v.trim().isEmpty()) return v.trim();
        return "";
    }

    // ---------------------------------------------------------------- download + verify

    static File download(Context c, Info info, Progress progress) throws Exception {
        if (info == null) throw new Exception("no update info");
        if (info.sha256 == null || info.sha256.length() != 64) throw new Exception("update sha256 missing");
        if (info.size <= 0 || info.size > MAX_APK_BYTES) throw new Exception("update size missing or invalid");
        URL start = new URL(info.apkUrl);
        if (!trustedUrl(start)) throw new Exception("untrusted update host");

        File dir = new File(c.getCacheDir(), "updates");
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("cannot create cache folder");
        String safe = info.versionName.replaceAll("[^0-9A-Za-z._-]", "_");
        if (safe.isEmpty()) safe = String.valueOf(info.versionCode);
        File out = new File(dir, "FoXFM-" + safe + ".apk");
        File part = new File(dir, "FoXFM-" + safe + ".apk.part");
        if (part.exists()) part.delete();

        HttpURLConnection conn = null;
        try {
            URL url = start;
            for (int hop = 0; hop < 6; hop++) {
                if (!trustedUrl(url)) throw new Exception("untrusted redirect");
                conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(20000);
                conn.setReadTimeout(30000);
                conn.setUseCaches(false);
                conn.setRequestProperty("User-Agent", UA);
                conn.setRequestProperty("Accept", "application/octet-stream");
                int code = conn.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = conn.getHeaderField("Location");
                    conn.disconnect();
                    conn = null;
                    if (loc == null || loc.isEmpty()) throw new Exception("bad redirect");
                    url = new URL(url, loc);
                    continue;
                }
                if (code != 200) throw new Exception("HTTP " + code);
                break;
            }
            if (conn == null) throw new Exception("too many redirects");

            long total = info.size;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long done = 0;
            int lastPercent = -1;
            try (InputStream in = new BufferedInputStream(conn.getInputStream());
                 FileOutputStream fos = new FileOutputStream(part)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) >= 0) {
                    done += n;
                    if (done > MAX_APK_BYTES) throw new Exception("update too large");
                    fos.write(buf, 0, n);
                    digest.update(buf, 0, n);
                    if (progress != null) {
                        int pct = total > 0 ? (int) Math.min(100, done * 100 / total) : -1;
                        if (pct != lastPercent && (pct < 0 || pct - lastPercent >= 2 || pct == 100)) {
                            lastPercent = pct;
                            progress.onProgress(pct, done, total);
                        }
                    }
                }
                fos.flush();
            }
            if (done != info.size) throw new Exception("size mismatch");
            String got = hex(digest.digest());
            if (!got.equalsIgnoreCase(info.sha256)) throw new Exception("sha256 mismatch");
            if (out.exists()) out.delete();
            if (!part.renameTo(out)) throw new Exception("cannot save the update file");
            verifyApk(c, out, info);
            pruneDir(dir, out);
            return out;
        } catch (Exception e) {
            if (part.exists()) part.delete();
            throw e;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Refuses an APK whose package name, version code or signing certificate differs. */
    static void verifyApk(Context c, File apk, Info info) throws Exception {
        PackageManager pm = c.getPackageManager();
        PackageInfo pi = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNATURES);
        if (pi == null) throw new Exception("update is not a valid APK");
        if (!c.getPackageName().equals(pi.packageName)) throw new Exception("update package name mismatch");
        long vc = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        if (info.versionCode > 0 && vc != info.versionCode) throw new Exception("update version code mismatch");
        Signature[] sigs = pi.signatures;
        if (sigs == null || sigs.length == 0) throw new Exception("update is unsigned");
        boolean matched = false;
        for (Signature s : sigs) {
            String Sha = hex(MessageDigest.getInstance("SHA-256").digest(s.toByteArray()));
            if (Sha.equalsIgnoreCase(EXPECTED_CERT_SHA256)) { matched = true; break; }
        }
        if (!matched) throw new Exception("update signature is not ours");
    }

    private static void pruneDir(File dir, File keep) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f == null || !f.isFile() || f.equals(keep)) continue;
            String n = f.getName().toLowerCase(Locale.US);
            if (n.endsWith(".apk") || n.endsWith(".part")) f.delete();
        }
    }

    private static String hex(byte[] data) {
        StringBuilder sb = new StringBuilder(data.length * 2);
        for (byte b : data) sb.append(String.format(Locale.US, "%02x", b & 0xff));
        return sb.toString();
    }

    // ---------------------------------------------------------------- install

    static boolean needsInstallPermission(Context c) {
        return Build.VERSION.SDK_INT >= 26 && !c.getPackageManager().canRequestPackageInstalls();
    }

    static Intent installPermissionIntent(Context c) {
        return new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.getPackageName()));
    }

    static void install(Activity a, File apk) {
        Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".fileprovider", apk);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        i.setClipData(ClipData.newRawUri("foxfm-update", uri));
        a.startActivity(i);
    }
}
