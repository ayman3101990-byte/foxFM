package cc.vulpfm.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.widget.ProgressBar;

import androidx.core.content.FileProvider;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.PersistableBundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.net.Uri;
import android.util.TypedValue;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import java.util.Locale;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.text.SimpleDateFormat;
import java.util.Date;

public class MainActivity extends Activity {

    // palette (night default); day variants applied by loadTheme()
    private static final int ORANGE = 0xFFFF6A00, ORANGE2 = 0xFFFF8A1F,
            // 1.43: same light orange as the MetaMango login button/icons (C_ORANGE2)
            ORANGE_LIGHT = 0xFFFFB24A,
            GREEN = 0xFF2FA84F, RED = 0xFFE5322D, WHITE = 0xFFFFFFFF, BLACK = 0xFF14100D;
    // 1.5.05: two distinct palettes — a deep blue-black night and a warm ivory day.
    private int BG = 0xFF07090F, CARD = 0xFF10141C, TEXT = 0xFFF5F6FA,
            DIM = 0xFF9AA3B2, LINE = 0xFF262C38, SOFT = 0xFF2A1B0E;
    private boolean isDark;

    // 1.5.02: 7 tabs, AnisFM sits between Home and Stations
    private static final String[] TAB_ICONS = {"home", "radio", "broadcast", "cal", "file", "lock", "gear"};
    private static final String[] TAB_NAME_KEYS = {"tabHome", "tabAnis", "tabRadio", "tabSched", "tabLinks", "tabMango", "tabSettings"};
    private static final int TAB_COUNT = 7;
    private static final int TAB_HOME = 0, TAB_ANIS = 1, TAB_RADIO = 2, TAB_SCHED = 3, TAB_LINKS = 4, TAB_MANGO = 5, TAB_SETTINGS = 6;
    private static final int PAGE_SCHED = TAB_SCHED, PAGE_LINKS = TAB_LINKS, PAGE_MANGO = TAB_MANGO;
    private static final int PAGE_COUNT = 7;
    private static final int BRAND_FOX = 0, BRAND_ANIS = 1;
    private static final int ANIS_BLUE = 0xFF2FC6FF, ANIS_BLUE_DEEP = 0xFF0A7BFF;

    private PlayerService svc;
    private boolean bound;
    private final Handler h = new Handler();

    private LinearLayout[] tabPages;
    private View[] tabIconViews;
    private TextView[] tabBtns;
    private LinearLayout[] tabCells;
    private int curTab = 0;
    private long lastScheduleRetry;
    // 1.47: avoid rebuilding the match list when the cached JSON did not change
    private String lastScheduleJson = null;
    private boolean lastScheduleEn = false;
    // 1.42: EPG mode flag (declared before the lambdas that read it)
    private boolean epgMode;

    private LinearLayout homeList, favRow;
    private TextView nowName, nowState, themeLabel, delayLabel, listenName, anisDelayLabel;
    // 1.5.02: AnisFM tab (same home design, blue identity, separate token/favorites)
    private LinearLayout anisHomeList, anisStationRow;
    private HorizontalScrollView anisStationScroll;
    private final List<StationCard> anisStationCards = new ArrayList<>();
    private View[] anisStationDots = new View[1];
    private LinearLayout anisStationDotsRow;
    private int lastAnisStationSel = -2;
    private TextView anisNowName, anisNowState, anisListenName;
    private IconView anisPlayIco;
    private WaveView anisBigWave, anisBigWaveRight;
    private PullRefreshLayout anisRefresh;
    private GlowSeekBar anisVolBar;
    private boolean ipFetching;
    private boolean updateChecking, updateDownloading;
    private File pendingInstallFile;
    // 1.6.16: short TTL — the IP country must follow network/VPN changes, not stay cached for hours.
    private static final long IP_TTL_MS = 2L * 60 * 1000;
    private String ipNetKey = "";
    private android.net.ConnectivityManager.NetworkCallback ipNetCallback;
    private IconView playIco, themeIco;
    private View liveDot;
    private WaveView bigWave, bigWaveRight;
    private boolean mangoBuilt;
    private boolean listOpen = true;
    private PullRefreshLayout homeRefresh, radioRefresh, schedRefresh, linksRefresh;

    // 1.41 redesign state
    private FrameLayout rootFrame;
    private LinearLayout stationRow;
    private HorizontalScrollView stationScroll;
    private ScrollView schedScroll;
    private final java.util.HashMap<String,Integer> hScrollMemo = new java.util.HashMap<>();
    private final List<StationCard> stationCards = new ArrayList<>();
    private View[] stationDots = new View[1];
    private LinearLayout stationDotsRow;
    private int lastStationSel = -2;
    private TextView sleepLabel;
    private GlowSeekBar volBar;
    private LinearLayout linkHost;
    private Dialog carDialog;
    private TextView carName, carState;
    private IconView carPlayIco;

    private static final class StationCard {
        int idx; NeonBoxView box; ImageView logo; TextView name; IconView eq;
    }

    private static final int EXPORT_DOCUMENT = 91;
    private FoxSession session;
    private AnisSession anisSession;
    private RadioCatalog catalog;
    private TextView homeTokenLabel, settingsTokenLabel, removeTokenBtn, updateBtn;
    private TextView anisSettingsTokenLabel, anisRemoveTokenBtn;
    // 1.5.02: token gate on Fox FM and Anis FM audio items («ادخل توكنك» + «جلب التوكن»)
    private int pendingPlayIdx = -1;
    private int pendingAnisIdx = -1;
    private int tokenDialogSeq;
    private FoxAccess.Format pendingFormat;
    private LinksExport.Content pendingLinksContent;
    private LinksExport.Format pendingLinksFormat;
    private int pendingLinksProc;
    private int pendingRevision = -1;

    private final ServiceConnection conn = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName n, IBinder b) {
            svc = ((PlayerService.LocalBinder) b).svc();
            bound = true;
            svc.setListener(() -> runOnUiThread(() -> refreshAll()));
            refreshAll();
        }
        @Override public void onServiceDisconnected(ComponentName n) { bound = false; }
    };

    private final Runnable scheduleReady = () -> {
        if (isDestroyed()) return;
        if (schedRefresh != null) schedRefresh.finishRefresh();
        if (epgMode) fillEpg(); else fillSchedule();
    };
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refreshLight();
            if (curTab == TAB_SCHED) {
                if (epgMode) {
                    // 1.43 fix: reset the selected EPG day only when the calendar day really changes,
                    // not on every tick (that used to force the view back to today right after
                    // the user picked tomorrow or another day).
                    String today = EpgClient.date(0);
                    if (!today.equals(epgToday)) {
                        epgToday = today;
                        epgDayOffset = 0;
                        epgDay = today;
                        eventsLiveOnly = false;
                        refreshEpg();
                    } else if (EpgClient.cached(MainActivity.this) == null && !EpgClient.isFetching()
                            && android.os.SystemClock.elapsedRealtime() - lastScheduleRetry > 60_000) {
                        lastScheduleRetry = android.os.SystemClock.elapsedRealtime();
                        refreshEpg();
                    }
                } else if (!ScheduleClient.date(0).equals(scheduleDate)) {
                    if (ScheduleClient.date(0).equals(schedDay) || schedDay.isEmpty()) schedDay = ScheduleClient.date(0);
                    refreshSchedule();
                } else if (ScheduleClient.cached(MainActivity.this) == null && !ScheduleClient.isFetching()
                        && android.os.SystemClock.elapsedRealtime() - lastScheduleRetry > 60_000) {
                    lastScheduleRetry = android.os.SystemClock.elapsedRealtime();
                    refreshSchedule();
                } else {
                    ScheduleClient.refresh(MainActivity.this, scheduleReady);
                }
            }
            h.postDelayed(this, 700);
        }
    };

    // 1.45: every size/space/font goes through the proportional screen scale (Ui).
    private int dp(int v) { return Ui.dp(this, v); }

    private GradientDrawable box(int color, int radDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radDp));
        return g;
    }

    private GradientDrawable borderBox(int color, int bgColor, int stroke, int radDp) {
        GradientDrawable g = box(bgColor, radDp);
        g.setStroke(dp(stroke), color);
        return g;
    }

    private GradientDrawable orangePill(int radDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{ORANGE, ORANGE2});
        g.setCornerRadius(dp(radDp));
        return g;
    }

    private TextView tv(String s, int color, float sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        Ui.textSize(t, sp);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private IconView ico(String kind, int color) {
        IconView v = new IconView(this, kind);
        v.setColorInt(color);
        return v;
    }

    private SharedPreferences prefs() { return getSharedPreferences("fox", MODE_PRIVATE); }
    /** 1.5.55: FoX FM Live 1..4 are the mandatory favourites (not FoX FM 1..4). */
    private TextView listenersChip;

    private String listenersString(int n) {
        String head = Lang.isEn(this) ? "Listeners: " : "المستمعين: ";
        return (Lang.isEn(this) ? "" : "🎧 ") + head + (n < 0 ? "—" : String.valueOf(n));
    }

    private void refreshListeners() {
        if (listenersChip == null) return;
        new Thread(() -> {
            int n = -1;
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL("https://vulpfm.cc/api/stats").openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                c.setRequestProperty("User-Agent", "FoX FM");
                if (c.getResponseCode() == 200) {
                    try (InputStream in = c.getInputStream()) {
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        byte[] b = new byte[512];
                        int r;
                        while ((r = in.read(b)) >= 0 && out.size() < 8192) out.write(b, 0, r);
                        org.json.JSONObject o = new org.json.JSONObject(out.toString("UTF-8"));
                        n = o.optInt("total_listeners", -1);
                    }
                }
            } catch (Throwable ignored) { }
            finally { if (c != null) c.disconnect(); }
            final int fn = n;
            if (fn >= 0) runOnUiThread(() -> { if (!isDestroyed() && listenersChip != null) listenersChip.setText(listenersString(fn)); });
        }).start();
    }

    private boolean mandatoryFoxFav(int idx) { return idx >= 0 && idx <= 3; }
    private boolean mandatoryAnisFav(int idx) { return idx >= 0 && idx <= 5; } // Anis Max 1..6
    private Set<String> favs() {
        SharedPreferences sp = prefs();
        Set<String> f = new HashSet<>(sp.getStringSet("favs", new HashSet<>()));
        if (!sp.getBoolean("favSeed56", false)) {
            sp.edit().putBoolean("favSeed56", true).apply();
        }
        if (sp.getBoolean("favFill62", false) && !sp.getBoolean("favTrim63", false)) {
            // 1.5.63: undo the 1.5.62 auto-restore — FoX FM 1..5 are not auto-added back
            for (int i = 4; i <= 8; i++) f.remove(String.valueOf(i));
            sp.edit().putStringSet("favs", f).putBoolean("favTrim63", true).apply();
        }
        for (int i = 0; i <= 3; i++) f.add(String.valueOf(i)); // Live 1..4 mandatory
        return f;
    }
    private Set<String> favCats() { return new HashSet<>(prefs().getStringSet("fav_cats", new HashSet<>())); }
    private void toggleFav(int idx) {
        Set<String> f = favs();
        String k = String.valueOf(idx);
        if (mandatoryFoxFav(idx)) {
            Toast.makeText(this, Lang.t(this, "favMandatory"), Toast.LENGTH_SHORT).show();
            return;
        }
        boolean added = f.add(k);
        if (!added) f.remove(k);
        prefs().edit().putStringSet("favs", f).apply();
        Toast.makeText(this, Lang.t(this, added ? "favAdded" : "favRemoved"), Toast.LENGTH_SHORT).show();
        buildStationCards();
        styleStationCards(svc != null ? svc.getChannel() : -1);
        rebuildLists();
    }
    private void toggleFavCat(int cat) {
        Set<String> f = favCats();
        String k = String.valueOf(cat);
        boolean added = f.add(k);
        if (!added) f.remove(k);
        prefs().edit().putStringSet("fav_cats", f).apply();
        Toast.makeText(this, Lang.t(this, added ? "favAdded" : "favRemoved"), Toast.LENGTH_SHORT).show();
        rebuildLists();
    }

    /** 1.5.09: the user picks the mode himself (one tap on the moon/sun pill). Default: night. */
    private String themeMode() {
        String mode = prefs().getString("theme_mode", "dark");
        return "light".equals(mode) ? "light" : "dark";
    }

    private String themeModeLabel() {
        return Lang.t(this, "dark".equals(themeMode()) ? "themeDark" : "themeLight");
    }

    private void toggleTheme() {
        String next = "dark".equals(themeMode()) ? "light" : "dark";
        prefs().edit().putString("theme_mode", next).putInt("keepTab", curTab).apply();
        recreate();
    }

    private void loadTheme() {
        isDark = "dark".equals(themeMode());
        if (isDark) {
            // distinct night design: deep blue-black, slate cards, neon orange
            BG = 0xFF07090F; CARD = 0xFF10141C; TEXT = 0xFFF5F6FA;
            DIM = 0xFF9AA3B2; LINE = 0xFF262C38; SOFT = 0xFF2A1B0E;
        } else {
            // distinct day design: warm ivory, white cards, dark coffee text
            BG = 0xFFFDF6EC; CARD = 0xFFFFFDF8; TEXT = 0xFF241C14;
            DIM = 0xFF7B6B5A; LINE = 0xFFF1DBC7; SOFT = 0xFFFDE3CF;
        }
    }

    /** 1.41: status/navigation bar follow the palette (dark icons on light mode). */
    private void applySystemBars() {
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        // Android 11+ (incl. Android 15/16 edge-to-edge): light/dark system bar icons via
        // WindowInsetsController; the old systemUiVisibility flags are deprecated there.
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                android.view.WindowInsetsController c = getWindow().getInsetsController();
                if (c != null) {
                    int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    c.setSystemBarsAppearance(isDark ? 0 : mask, mask);
                }
            } catch (Throwable ignored) { }
        }
        if (Build.VERSION.SDK_INT >= 23) {
            int flags = getWindow().getDecorView().getSystemUiVisibility();
            if (isDark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) {
                if (isDark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        boolean before = isDark;
        loadTheme();
        if (before != isDark) recreate();
        else refreshListenPill();
    }

    private void logCrash(Throwable t) {
        try { java.io.File f = new java.io.File(getExternalFilesDir(null), "crash.txt"); java.io.FileWriter w = new java.io.FileWriter(f, true); w.write("=== " + new java.util.Date() + " ===\n"); java.io.PrintWriter pw = new java.io.PrintWriter(w); t.printStackTrace(pw); pw.flush(); w.close(); } catch (Throwable ignored) { }
        try { android.util.Log.e("FoxFM", "CRASH", t); } catch (Throwable ignored) { }
    }

    @Override protected void onCreate(Bundle s) {
        try {
            final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler((th, ex) -> {
                logCrash(ex);
                try { Thread.sleep(200); } catch (Throwable ignored) { }
                if (prev != null) prev.uncaughtException(th, ex);
            });
        } catch (Throwable ignored) { }

        super.onCreate(s);
        session = FoxSession.get(this);
        anisSession = AnisSession.get(this);
        catalog = RadioCatalog.get(this);
        try { ScheduleClient.prefetch(this); } catch (Throwable ignored) { }
        if (s != null && s.getString("pendingFormat") != null) {
            pendingFormat = FoxAccess.Format.valueOf(s.getString("pendingFormat"));
            pendingRevision = s.getInt("pendingRevision", -1);
        }
        loadTheme();
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        applySystemBars();

        FrameLayout frame = new FrameLayout(this);
        rootFrame = frame;
        BgView bg = new BgView(this);
        bg.setDark(isDark);
        bg.setBackgroundColor(BG);
        frame.addView(bg, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        frame.addView(root, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout pages = new FrameLayout(this);
        tabPages = new LinearLayout[PAGE_COUNT];
        for (int i = 0; i < PAGE_COUNT; i++) {
            LinearLayout p = new LinearLayout(this);
            p.setOrientation(LinearLayout.VERTICAL);
            p.setVisibility(i == 0 ? View.VISIBLE : View.GONE);
            tabPages[i] = p;
            pages.addView(p, new FrameLayout.LayoutParams(-1, -1));
        }
        buildHome(tabPages[TAB_HOME]);
        root.addView(pages, new LinearLayout.LayoutParams(-1, 0, 1));

        root.addView(buildTabBar(), new LinearLayout.LayoutParams(-1, -2));
        setContentView(frame);

        // Android 15/16 (API 35+): edge-to-edge is enforced by the system. Pad the content
        // root by the system bars / cutout / IME insets so the header and bottom tab bar stay
        // clear of the status and navigation bars while the background still fills the screen.
        if (Build.VERSION.SDK_INT >= 35) {
            try {
                getWindow().setDecorFitsSystemWindows(false);
                final int bL = root.getPaddingLeft(), bT = root.getPaddingTop(),
                        bR = root.getPaddingRight(), bB = root.getPaddingBottom();
                frame.setOnApplyWindowInsetsListener((v, insets) -> {
                    try {
                        android.graphics.Insets sys = insets.getInsets(
                                android.view.WindowInsets.Type.systemBars()
                                        | android.view.WindowInsets.Type.displayCutout()
                                        | android.view.WindowInsets.Type.ime());
                        root.setPadding(bL + sys.left, bT + sys.top, bR + sys.right, bB + sys.bottom);
                    } catch (Throwable ignored) { }
                    return insets;
                });
                frame.requestApplyInsets();
            } catch (Throwable ignored) { }
        }

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        bindService(new Intent(this, PlayerService.class), conn, Context.BIND_AUTO_CREATE);

        // 1.5.54: the first frame shows Home right away; the other tabs and background work
        // are built after it, so launch is as fast as possible.
        root.post(() -> {
            if (isDestroyed()) return;
            buildPendingTabs();
            {
                int kt = prefs().getInt("keepTab", 0);
                if (kt > 0 && kt < TAB_COUNT) { prefs().edit().remove("keepTab").apply(); selectTab(kt); }
            }
            refreshTokenBadges();
            root.postDelayed(() -> {
                if (isDestroyed()) return;
                CacheCleaner.onAppOpen(this);
                ScheduleClient.refresh(this, () -> {
                    LogoLoader.prefetchSchedule(this);
                    if (curTab == TAB_SCHED && !epgMode) fillSchedule();
                });
                LogoLoader.prefetchSchedule(this);
            }, 400);
        });
    }

    private boolean anisBuilt, radioBuilt, schedBuilt, linksBuilt, settingsBuilt;
    private int stationCardCols = 4;
    private int foxCols = 4;
    private int foxMeasuredW = 0, anisMeasuredW = 0;
    private boolean eqTicking = false;
    private final android.os.Handler eqH = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable eqTick = new Runnable() {
        @Override public void run() {
            if (svc != null) {
                float a = svc.amplitude();
                boolean pl = svc.isPlaying();
                int ai = svc.getAnisChannel();
                if (foxEq != null) { foxEq.setAmplitude(a); foxEq.setRunning(pl && ai < 0); }
                if (anisEq != null) { anisEq.setAmplitude(a); anisEq.setRunning(pl && ai >= 0); }
            }
            if (eqTicking) eqH.postDelayed(this, 55);
        }
    };
    private LogoEqView foxEq, anisEq;

    /** 1.5.54: builds every tab that is not built yet (after the first frame, or on first use). */
    private void buildPendingTabs() {
        if (tabPages == null) return;
        if (!anisBuilt) { buildAnisHome(tabPages[TAB_ANIS]); anisBuilt = true; }
        if (!radioBuilt) { buildRadios(tabPages[TAB_RADIO]); radioBuilt = true; }
        if (!schedBuilt) { buildSchedule(tabPages[TAB_SCHED]); schedBuilt = true; }
        if (!linksBuilt) { buildLinks(tabPages[TAB_LINKS]); linksBuilt = true; }
        if (!settingsBuilt) { buildSettings(tabPages[TAB_SETTINGS]); settingsBuilt = true; }
    }

    /** Wraps a screen's ScrollView in the pull-to-refresh container (no extra dependency). */
    private PullRefreshLayout wrapRefresh(ScrollView sv, PullRefreshLayout.OnRefreshListener listener) {
        PullRefreshLayout pr = new PullRefreshLayout(this);
        pr.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        pr.setOnRefreshListener(listener);
        return pr;
    }

    private void finishRefreshSoon(final PullRefreshLayout pr, long delayMs) {
        h.postDelayed(() -> { if (pr != null && !isDestroyed()) pr.finishRefresh(); }, delayMs);
    }

    // ---------- tab bar ----------
    private View buildTabBar() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        wrap.setPadding(dp(10), dp(2), dp(10), dp(8));

        NeonBoxView bar = new NeonBoxView(this);
        bar.setStyle(26f, isDark ? 0xFF151210 : 0xFFFFFFFF, isDark ? 0xFF090909 : 0xFFFFFFFF,
                isDark ? 0xFF7A4A1C : ORANGE, 1.3f, ORANGE, isDark ? 8f : 4f, isDark ? 0.4f : 0.12f);
        wrap.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(4), dp(4), dp(4));
        bar.addView(row, new FrameLayout.LayoutParams(-1, -2));

        // Plain View[]: the AnisFM tab icon is an ImageView, the rest are IconViews.
        // (An IconView[] here threw ArrayStoreException in onCreate and closed the app at launch.)
        tabIconViews = new View[TAB_COUNT];
        tabBtns = new TextView[TAB_COUNT];
        tabCells = new LinearLayout[TAB_COUNT];
        for (int i = 0; i < TAB_COUNT; i++) {
            final int idx = i;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(2), dp(2), dp(2), dp(2));
            // 1.5.05: the AnisFM tab uses the same line-icon family as every other tab
            // (a radio glyph), not the Anis logo.
            View iv = ico(TAB_ICONS[i], DIM);
            cell.addView(iv, new LinearLayout.LayoutParams(dp(20), dp(20)));
            tabIconViews[i] = iv;
            TextView t = tv(Lang.t(this, TAB_NAME_KEYS[i]), DIM, 11f, false);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setIncludeFontPadding(false);
            t.setEllipsize(null);
            if (Build.VERSION.SDK_INT >= 26) {
                t.setAutoSizeTextTypeUniformWithConfiguration(
                        Ui.spPx(this, 6f), Ui.spPx(this, 10.5f), 1, TypedValue.COMPLEX_UNIT_PX);
            } else {
                Ui.textSize(t, 9.5f);
            }
            t.setPadding(dp(1), dp(3), dp(1), 0);
            cell.addView(t, new LinearLayout.LayoutParams(-1, dp(20)));
            tabBtns[i] = t;
            tabCells[i] = cell;
            cell.setOnClickListener(v -> selectTab(idx));
            row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        }
        styleTabs();
        return wrap;
    }

    /** Soft orange glow behind the active bottom tab (reference image). */
    private GradientDrawable activeTabGlow() {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(22));
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setGradientRadius(dp(46));
        g.setGradientCenter(0.5f, 0.42f);
        g.setColors(new int[]{isDark ? 0x55FF7A00 : 0x33FF7A00, 0x00FF7A00});
        return g;
    }

    private void styleTabs() {
        int activeTab = curTab;
        for (int i = 0; i < TAB_COUNT; i++) {
            boolean on = i == activeTab;
            int off = isDark ? DIM : 0xFF2E2A26;
            if (tabIconViews[i] instanceof IconView) ((IconView) tabIconViews[i]).setColorInt(on ? accent() : off);
            else if (tabIconViews[i] instanceof ImageView) ((ImageView) tabIconViews[i]).setAlpha(on ? 1f : 0.55f);
            tabBtns[i].setTextColor(on ? accent() : off);
            tabBtns[i].setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            tabCells[i].setBackground(on ? activeTabGlow() : null);
        }
    }

    private void selectTab(int i) {
        if (i < 0 || i >= TAB_COUNT) return;
        if (!anisBuilt || !radioBuilt || !schedBuilt || !linksBuilt || !settingsBuilt) buildPendingTabs();
        curTab = i;
        if (i == TAB_MANGO && !mangoBuilt) buildMango(tabPages[TAB_MANGO]);
        if (i == TAB_SCHED) refreshSchedule();
        if (i == TAB_RADIO) refreshRadioCatalog();
        if (i == TAB_ANIS) rebuildAnisLists();
        for (int j = 0; j < TAB_COUNT; j++) tabPages[j].setVisibility(j == i ? View.VISIBLE : View.GONE);
        styleTabs();
        refreshAll();
    }

    // ---------- header pills ----------
    private LinearLayout basePill(int heightDp) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.HORIZONTAL);
        p.setGravity(Gravity.CENTER_VERTICAL);
        p.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        p.setBackground(borderBox(isDark ? 0xFF7A5330 : 0xFFF0D8C6, isDark ? 0xFF241E18 : 0xFFFFFFFF, 1, heightDp / 2));
        p.setPadding(dp(12), 0, dp(12), 0);
        return p;
    }

    private View dotView(int color, int sizeDp) {
        View d = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setShape(GradientDrawable.OVAL);
        d.setBackground(g);
        d.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return d;
    }

    private View buildLangPill() {
        LinearLayout p = basePill(36);
        p.setGravity(Gravity.CENTER);
        TextView t = tv(Lang.isEn(this) ? "EN" : "AR", TEXT, 13, true);
        p.addView(t);
        IconView ch = ico("chevron", DIM);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(14), dp(14));
        cp.setMargins(dp(4), 0, 0, 0);
        p.addView(ch, cp);
        p.setOnClickListener(v -> { prefs().edit().putInt("keepTab", curTab).apply(); Lang.setEn(this, !Lang.isEn(this)); recreate(); });
        LinearLayout wrap = new LinearLayout(this);
        wrap.addView(p, new LinearLayout.LayoutParams(-2, dp(36)));
        return wrap;
    }

    private View buildThemePill() {
        // 1.5.05: the mode is automatic by the device clock, so this is only a status icon.
        LinearLayout p = basePill(36);
        p.setGravity(Gravity.CENTER);
        p.setContentDescription(Lang.t(this, "darkMode") + ": " + themeModeLabel());
        themeIco = ico(isDark ? "moon" : "sun", accent());
        p.addView(themeIco, new LinearLayout.LayoutParams(dp(20), dp(20)));
        p.setOnClickListener(v -> toggleTheme());
        LinearLayout wrap = new LinearLayout(this);
        wrap.addView(p, new LinearLayout.LayoutParams(-2, dp(36)));
        return wrap;
    }

    /** 1.5.04: key capsule at the top of Home / AnisFM — replaces the listeners counter and
     *  opens the token window (enter/change token, with «جلب التوكن» beside the field). */
    private LinearLayout tokenKeyPill(boolean narrow, boolean anis) {
        LinearLayout p = basePill(rddu(116));
        p.setPadding(rdp(34), 0, rdp(34), 0);
        p.setGravity(Gravity.CENTER);
        IconView key = ico("key", anis ? anisBlue() : accent());
        int icoDp = rdp(88);
        p.addView(key, new LinearLayout.LayoutParams(icoDp, icoDp));
        p.setContentDescription(Lang.t(this, anis ? "tokenAnisTitle" : "tokenFoXTitle"));
        p.setOnClickListener(v -> { try { showTokenDialog(anis ? BRAND_ANIS : BRAND_FOX); } catch (Throwable t) { logCrash(t); try { toast("tokenInvalid"); } catch (Throwable ignored) { } } });
        return p;
    }

    private LinearLayout infoPill(boolean narrow) { return infoPill(narrow, false); }

    private LinearLayout infoPill(boolean narrow, boolean anis) {
        // «يستمع من» capsule: location pin icon, country and label (reference proportions).
        LinearLayout p = basePill(rddu(90));
        p.setPadding(rdp(20), 0, rdp(24), 0);
        p.setGravity(Gravity.CENTER_VERTICAL);
        IconView pin = ico("pin", anis ? anisBlue() : accent());
        int pinDp = rdp(60);
        p.addView(pin, new LinearLayout.LayoutParams(pinDp, pinDp));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_VERTICAL);
        col.setPadding(rdp(10), 0, 0, 0);
        TextView val = tv("—", isDark ? TEXT : 0xFF141210, rsp(34), true);
        val.setSingleLine(true);
        val.setEllipsize(android.text.TextUtils.TruncateAt.END);
        val.setMaxWidth(rdp(235));
        if (anis) anisListenName = val; else listenName = val;
        col.addView(val, new LinearLayout.LayoutParams(-2, -2));
        TextView lb = tv(Lang.t(this, "listeningFrom"), isDark ? DIM : 0xFF5A5046, rsp(23), true);
        col.addView(lb, new LinearLayout.LayoutParams(-2, -2));
        p.addView(col, new LinearLayout.LayoutParams(-2, -2));
        p.setOnClickListener(v -> {
            prefs().edit().remove("ip_country_at").apply();
            refreshListenPill();
            refreshIpCountryIfStale();
        });
        refreshListenPill();
        refreshIpCountryIfStale();
        return p;
    }

    /** Home "Listening from" pill: shows the device's public-IP country as "country + flag" (flag + country in English). */
    private void refreshListenPill() {
        if (listenName == null && anisListenName == null) return;
        String code = prefs().getString("ip_country_code", "");
        String saved = prefs().getString("ip_country_name", "");
        code = code == null ? "" : code.trim().toUpperCase(Locale.US);
        saved = saved == null ? "" : saved.trim();
        boolean en = Lang.isEn(this);
        String label = "";
        if (!code.isEmpty()) {
            try {
                label = new Locale("", code).getDisplayCountry(new Locale(en ? "en" : "ar"));
            } catch (Exception ignored) { }
        }
        if (label == null || label.trim().isEmpty() || label.equalsIgnoreCase(code)) label = saved;
        if (label == null || label.trim().isEmpty()) label = "—";
        String flag = regionFlag(code);
        if (!flag.isEmpty() && !"—".equals(label)) {
            label = en ? (flag + " " + label) : (label + " " + flag);
        }
        if (listenName != null) listenName.setText(label);
        if (anisListenName != null) anisListenName.setText(label);
    }

    /** 1.6.16: identity of the current network (handle + transport). Any change, such as turning a
     *  VPN on or off, invalidates the cached IP country at once. */
    private String ipNetworkKey() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm == null) return "";
            android.net.Network n = cm.getActiveNetwork();
            if (n == null) return "";
            String tr = "";
            try {
                android.net.NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                if (nc != null) {
                    if (nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) tr = "vpn";
                    else if (nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)) tr = "wifi";
                    else if (nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)) tr = "cell";
                    else if (nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)) tr = "eth";
                }
            } catch (Throwable ignored) { }
            return n.toString() + "/" + tr;
        } catch (Throwable t) { return ""; }
    }

    /** 1.6.16: re-checks the IP country whenever the network changed (VPN, Wi-Fi, mobile data). */
    private void refreshIpCountryOnNetworkChange() {
        String key = ipNetworkKey();
        if (!key.isEmpty() && !key.equals(ipNetKey)) {
            ipNetKey = key;
            prefs().edit().remove("ip_country_at").apply();
        }
        refreshIpCountryIfStale();
    }

    private void registerIpNetworkCallback() {
        if (ipNetCallback != null || Build.VERSION.SDK_INT < 24) return;
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm == null) return;
            android.net.ConnectivityManager.NetworkCallback cb = new android.net.ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(android.net.Network network) {
                    runOnUiThread(() -> { if (!isDestroyed()) refreshIpCountryOnNetworkChange(); });
                }
                @Override public void onLost(android.net.Network network) {
                    runOnUiThread(() -> { if (!isDestroyed()) refreshIpCountryOnNetworkChange(); });
                }
                @Override public void onCapabilitiesChanged(android.net.Network network, android.net.NetworkCapabilities caps) {
                    runOnUiThread(() -> { if (!isDestroyed()) refreshIpCountryOnNetworkChange(); });
                }
            };
            cm.registerDefaultNetworkCallback(cb);
            ipNetCallback = cb;
        } catch (Throwable ignored) { }
    }

    private void unregisterIpNetworkCallback() {
        if (ipNetCallback == null) return;
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null) cm.unregisterNetworkCallback(ipNetCallback);
        } catch (Throwable ignored) { }
        ipNetCallback = null;
    }

    /** Refreshes the public-IP country in the background when the stored value is old or missing. */
    private void refreshIpCountryIfStale() {
        String key = ipNetworkKey();
        if (!key.isEmpty() && !key.equals(ipNetKey)) {
            ipNetKey = key;
            prefs().edit().remove("ip_country_at").apply();
        }
        if (ipFetching) return;
        long at = prefs().getLong("ip_country_at", 0);
        String code = prefs().getString("ip_country_code", "");
        long age = System.currentTimeMillis() - at;
        if (code != null && !code.trim().isEmpty() && at > 0 && age >= 0 && age < IP_TTL_MS) return;
        ipFetching = true;
        new Thread(() -> {
            String[] res;
            try { res = lookupIpCountry(); } catch (Exception e) { res = new String[]{"", ""}; }
            final String fcc = res[0] == null ? "" : res[0].trim().toUpperCase(Locale.US);
            if (!fcc.matches("[A-Z]{2}")) { ipFetching = false; return; }
            String arabic = "";
            try {
                String localized = new Locale("", fcc).getDisplayCountry(new Locale("ar"));
                if (localized != null && !localized.trim().isEmpty()) arabic = localized;
            } catch (Exception ignored) { }
            if (arabic.isEmpty()) arabic = res[1] == null ? "" : res[1].trim();
            prefs().edit().putString("ip_country_code", fcc)
                    .putString("ip_country_name", arabic)
                    .putLong("ip_country_at", System.currentTimeMillis()).apply();
            ipFetching = false;
            runOnUiThread(() -> { if (!isDestroyed()) refreshListenPill(); });
        }).start();
    }

    /**
     * Public-IP country as {ISO2 code, country name}. The first method is the exact one that works
     * in Yaman FM: a direct GET to https://api.country.is/ with its own User-Agent and timeouts.
     * Only if it fails are the other services tried, each with a short timeout, so a slow or
     * blocked provider never keeps the pill waiting: ipwho.is, get.geojs.io, Cloudflare trace, ipapi.co.
     */
    private static String[] lookupIpCountry() {
        // 1) api.country.is  {"ip":"...","country":"YE"}  (same request as Yaman FM)
        try {
            String[] r = fetchCountryIs();
            if (r != null) return r;
        } catch (Exception ignored) { }
        // 2) ipwho.is  {"success":true,"country_code":"YE","country":"Yemen"}
        try {
            org.json.JSONObject o = fetchIpJson("https://ipwho.is/");
            if (o != null && o.optBoolean("success", true)) {
                String[] r = ipResult(o.optString("country_code", ""), o.optString("country", ""));
                if (r != null) return r;
            }
        } catch (Exception ignored) { }
        // 3) get.geojs.io  {"country":"YE","country_3":"YEM","ip":"...","name":"Yemen"}
        try {
            org.json.JSONObject o = fetchIpJson("https://get.geojs.io/v1/ip/country.json");
            if (o != null) {
                String[] r = ipResult(o.optString("country", ""), o.optString("name", ""));
                if (r != null) return r;
            }
        } catch (Exception ignored) { }
        // 4) Cloudflare trace: plain text with a "loc=YE" line
        try {
            String text = fetchIpText("https://www.cloudflare.com/cdn-cgi/trace");
            if (text != null) {
                for (String line : text.split("\\r?\\n")) {
                    if (line.startsWith("loc=")) {
                        String[] r = ipResult(line.substring(4), "");
                        if (r != null) return r;
                    }
                }
            }
        } catch (Exception ignored) { }
        // 5) ipapi.co  {"country_code":"YE","country_name":"Yemen"}
        try {
            org.json.JSONObject o = fetchIpJson("https://ipapi.co/json/");
            if (o != null) {
                String[] r = ipResult(o.optString("country_code", ""), o.optString("country_name", ""));
                if (r != null) return r;
            }
        } catch (Exception ignored) { }
        return new String[]{"", ""};
    }

    /**
     * Primary country lookup, ported from Yaman FM: direct GET to api.country.is with the
     * YamanFMApp User-Agent, 15s connect / 30s read timeout and no caching.
     */
    private static String[] fetchCountryIs() throws Exception {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("https://api.country.is/").openConnection();
            c.setRequestMethod("GET");
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setUseCaches(false);
            c.setRequestProperty("User-Agent", "YamanFMApp/2.0 (Android)");
            c.setRequestProperty("Cache-Control", "no-cache");
            if (c.getResponseCode() != 200) return null;
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n, total = 0;
                while ((n = in.read(buf)) >= 0) {
                    total += n;
                    if (total > 32768) throw new IOException("too large");
                    out.write(buf, 0, n);
                }
                org.json.JSONObject o = new org.json.JSONObject(out.toString("UTF-8"));
                return ipResult(o.optString("country", ""), "");
            }
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Accepts a provider answer only when it carries a real ISO 3166-1 alpha-2 code. */
    private static String[] ipResult(String code, String name) {
        String cc = code == null ? "" : code.trim().toUpperCase(Locale.US);
        if (!cc.matches("[A-Z]{2}")) return null;
        if (cc.equals("XX") || cc.equals("T1")) return null;
        return new String[]{cc, name == null ? "" : name.trim()};
    }

    /** Reads a small JSON document over HTTPS (short timeout, bounded size): fallback providers only. */
    private static org.json.JSONObject fetchIpJson(String url) throws Exception {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestMethod("GET");
            c.setConnectTimeout(4000);
            c.setReadTimeout(5000);
            c.setUseCaches(false);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("Cache-Control", "no-cache");
            c.setRequestProperty("User-Agent", "FoxFM/1.33 Android");
            if (c.getResponseCode() != 200) return null;
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n, total = 0;
                while ((n = in.read(buf)) >= 0) {
                    total += n;
                    if (total > 32768) throw new IOException("too large");
                    out.write(buf, 0, n);
                }
                return new org.json.JSONObject(out.toString("UTF-8"));
            }
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Reads a small plain-text document over HTTPS (short timeout, bounded size): fallback providers only. */
    private static String fetchIpText(String url) throws Exception {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestMethod("GET");
            c.setConnectTimeout(4000);
            c.setReadTimeout(5000);
            c.setUseCaches(false);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Cache-Control", "no-cache");
            c.setRequestProperty("User-Agent", "FoxFM/1.33 Android");
            if (c.getResponseCode() != 200) return null;
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n, total = 0;
                while ((n = in.read(buf)) >= 0) {
                    total += n;
                    if (total > 16384) throw new IOException("too large");
                    out.write(buf, 0, n);
                }
                return out.toString("UTF-8");
            }
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Regional-indicator flag for an ISO country code, "" when the region is unset. */
    private static String regionFlag(String cc) {
        if (cc == null || cc.length() != 2) return "";
        cc = cc.toUpperCase(Locale.US);
        if (cc.charAt(0) < 'A' || cc.charAt(0) > 'Z' || cc.charAt(1) < 'A' || cc.charAt(1) > 'Z') return "";
        return new String(Character.toChars(0x1F1E6 + cc.charAt(0) - 'A'))
                + new String(Character.toChars(0x1F1E6 + cc.charAt(1) - 'A'));
    }

    // ---------- home ----------
    private int panelTop() { return isDark ? 0xFF191410 : 0xFFFFFFFF; }
    private int panelBottom() { return isDark ? 0xFF0B0A09 : 0xFFF1EDE8; }
    private int panelBorder() { return isDark ? 0xFF4A2C14 : 0xFFE6C8AA; }
    private int subtleBorder() { return isDark ? 0xFF3A2C20 : 0xFFE7DDD2; }
    private int circleTop() { return isDark ? 0xFF1A1511 : 0xFFFFFFFF; }
    private int circleBottom() { return isDark ? 0xFF070706 : 0xFFEDE8E2; }
    /** 1.48: orange accent for icons and labels on a light day-mode surface; night keeps ORANGE_LIGHT. */
    private int accent() { return isDark ? ORANGE_LIGHT : 0xFFC2410C; }
    /** 1.48: orange status/accent text readable on light cards in day mode; night keeps ORANGE. */
    private int accentStrong() { return isDark ? ORANGE : 0xFFC2410C; }

    /** 1.5.53: reference-image proportions — every home size is derived from the 1200px-wide mock. */
    private float refScale() {
        return getResources().getDisplayMetrics().widthPixels / 1200f
                / getResources().getDisplayMetrics().density;
    }
    private int rdp(float mockPx) {
        return Math.max(1, Math.round(mockPx * refScale() * getResources().getDisplayMetrics().density));
    }
    private int rdd(float mockPx) {
        return Math.max(1, Math.round(mockPx * refScale()));
    }
    private float rsp(float mockPx) {
        return Math.max(7f, mockPx * refScale() / 0.72f / uiF());
    }
    private float uiF() {
        float f = Ui.scale(this);
        return f <= 0f ? 1f : f;
    }
    private int rddu(float mockPx) {
        return Math.max(1, Math.round(mockPx * refScale() / uiF()));
    }
    private int homeInk() { return isDark ? TEXT : 0xFF141210; }
    private int homeSubInk() { return isDark ? DIM : 0xFF6B6258; }

    private void buildHome(LinearLayout p) {
        p.setBackground(new HomeBackdropDrawable(isDark));
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setFillViewport(true);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        c.setPadding(0, rdp(24), 0, rdp(26));
        sv.addView(c, new ScrollView.LayoutParams(-1, -2));
        homeRefresh = wrapRefresh(sv, () -> {
            refreshAll();
            rebuildLists();
            finishRefreshSoon(homeRefresh, 450);
        });
        p.addView(homeRefresh, new LinearLayout.LayoutParams(-1, -1));

        boolean narrow = getResources().getConfiguration().screenWidthDp < 360;

        // ---- top row: key pill left, «يستمع من» pill right (reference proportions) ----
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setPadding(rdp(30), 0, rdp(30), 0);
        topRow.addView(tokenKeyPill(narrow, false), new LinearLayout.LayoutParams(-2, -2));
        topRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        topRow.addView(infoPill(narrow, false), new LinearLayout.LayoutParams(-2, -2));
        c.addView(topRow, new LinearLayout.LayoutParams(-1, -2));

        // ---- hero: Fox logo centred between the pills, then the «— RADIO —» line ----
        FrameLayout hero = new FrameLayout(this);
        int heroH = homeHeroHeight(narrow);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(-1, heroH);
        c.addView(hero, heroLp);

        // 1.5.54: pulsing orange equalizer bars flank the logo (animated, never static)
        LogoEqView heroEq = new LogoEqView(this);
        foxEq = heroEq;
        heroEq.setBarColor(isDark ? 0xE0FF8A2B : 0xE0FF8A2B);
        FrameLayout.LayoutParams eqLp = new FrameLayout.LayoutParams(-1, Math.round(heroH * 0.58f), Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        hero.addView(heroEq, eqLp);

        ImageView heroLogo = new ImageView(this);
        heroLogo.setImageResource(isDark ? R.drawable.logo_dark : R.drawable.logo_light);
        heroLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(-1, Math.round(heroH * 0.88f), Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        hlp.leftMargin = dp(26);
        hlp.rightMargin = dp(26);
        hlp.topMargin = Math.round(heroH * 0.02f);
        hero.addView(heroLogo, hlp);

        LinearLayout subRow = new LinearLayout(this);
        subRow.setOrientation(LinearLayout.HORIZONTAL);
        subRow.setGravity(Gravity.CENTER_VERTICAL);
        subRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        View lineL = new View(this);
        lineL.setBackground(box(ORANGE, 3));
        subRow.addView(lineL, new LinearLayout.LayoutParams(rdp(108), rdp(5)));
        TextView sub = tv("RADIO", homeInk(), rsp(32), true);
        sub.setLetterSpacing(0.22f);
        sub.setPadding(rdp(18), 0, rdp(18), 0);
        subRow.addView(sub);
        View lineR = new View(this);
        lineR.setBackground(box(ORANGE, 3));
        subRow.addView(lineR, new LinearLayout.LayoutParams(rdp(108), rdp(5)));
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-2, -2);
        subLp.gravity = Gravity.CENTER_HORIZONTAL;
        subLp.topMargin = -rdp(6);
        c.addView(subRow, subLp);
        listenersChip = tv(listenersString(-1), homeSubInk(), rsp(26), true);
        listenersChip.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lclp = new LinearLayout.LayoutParams(-2, -2);
        lclp.gravity = Gravity.CENTER_HORIZONTAL;
        lclp.topMargin = rdp(8);
        c.addView(listenersChip, lclp);
        refreshListeners();

        // ---- «على الهواء» pill with the red dot, centred just above the card ----
        LinearLayout onAir = new LinearLayout(this);
        onAir.setOrientation(LinearLayout.HORIZONTAL);
        onAir.setGravity(Gravity.CENTER);
        onAir.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        onAir.setPadding(rdp(22), rdp(7), rdp(22), rdp(7));
        GradientDrawable oaBg = new GradientDrawable();
        oaBg.setColor(isDark ? 0xFF1A1512 : 0xFFFFFFFF);
        oaBg.setCornerRadius(rdp(27));
        oaBg.setStroke(Math.max(1, rdp(2)), isDark ? 0xFF4A2C14 : 0xFFF3D6BF);
        onAir.setBackground(oaBg);
        onAir.addView(ico("eq", accent()), new LinearLayout.LayoutParams(rdp(40), rdp(40)));
        TextView onAirT = tv(Lang.t(this, "onAir"), homeInk(), rsp(30), true);
        onAirT.setPadding(rdp(12), 0, rdp(12), 0);
        onAir.addView(onAirT);
        onAir.addView(dotView(RED, rddu(20)));
        LinearLayout.LayoutParams oaLp = new LinearLayout.LayoutParams(-2, -2);
        oaLp.gravity = Gravity.CENTER_HORIZONTAL;
        oaLp.topMargin = rdp(4);
        c.addView(onAir, oaLp);

        // ---- current audio: white capsule, orange 2dp frame, tower icon left + divider + title/desc ----
        NeonBoxView card = new NeonBoxView(this);
        card.setStyle(rddu(60), isDark ? 0xFF1C1712 : 0xFFFFFFFF, isDark ? 0xFF120F0C : 0xFFFFFFFF, ORANGE, 2f, ORANGE, isDark ? 6f : 5f, isDark ? 0.45f : 0.12f);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.leftMargin = rdp(200);
        cardLp.rightMargin = rdp(200);
        cardLp.topMargin = rdp(8);
        c.addView(card, cardLp);

        LinearLayout cardRowC = new LinearLayout(this);
        cardRowC.setOrientation(LinearLayout.HORIZONTAL);
        cardRowC.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        cardRowC.setGravity(Gravity.CENTER_VERTICAL);
        cardRowC.setMinimumHeight(rdp(172));
        cardRowC.setPadding(rdp(28), rdp(16), rdp(28), rdp(20));
        card.addView(cardRowC, new FrameLayout.LayoutParams(-1, -2));


        LinearLayout cardCol = new LinearLayout(this);
        cardCol.setOrientation(LinearLayout.VERTICAL);
        cardCol.setGravity(Gravity.CENTER);
        cardRowC.addView(cardCol, new LinearLayout.LayoutParams(0, -2, 1f));

        nowName = tv(Lang.t(this, "pickChannel"), isDark ? 0xFFF6EEE3 : 0xFF141210, rsp(50), true);
        nowName.setGravity(Gravity.CENTER);
        nowName.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        nowName.setSingleLine(true);
        nowName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nowName.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        cardCol.addView(nowName, new LinearLayout.LayoutParams(-1, -2));

        TextView tagline = tv(Lang.t(this, "stationTagline"), isDark ? 0xFFCDBFAE : 0xFF6B6258, rsp(32), false);
        tagline.setGravity(Gravity.CENTER);
        tagline.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        tagline.setMaxLines(2);
        tagline.setEllipsize(null);
        tagline.setLineSpacing(0f, 1.08f);
        tagline.setPadding(0, rdp(6), 0, 0);
        cardCol.addView(tagline, new LinearLayout.LayoutParams(-1, -2));

        nowState = tv("", isDark ? 0xFFFFA25A : 0xFFC2410C, rsp(24), true);
        nowState.setGravity(Gravity.CENTER);
        nowState.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        nowState.setPadding(0, rdp(4), 0, 0);
        nowState.setSingleLine(true);
        nowState.setEllipsize(null);
        nowState.setVisibility(View.GONE);
        cardCol.addView(nowState, new LinearLayout.LayoutParams(-1, -2));

        // ---- transport: prev / dark play with thick orange halo / next ----
        LinearLayout ctrls = new LinearLayout(this);
        ctrls.setOrientation(LinearLayout.HORIZONTAL);
        ctrls.setGravity(Gravity.CENTER);
        ctrls.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams ctp = new LinearLayout.LayoutParams(-1, -2);
        ctp.topMargin = rdp(20);
        c.addView(ctrls, ctp);

        NeonCircleView prev = new NeonCircleView(this);
        prev.setStyle(isDark ? 0xFF1C1712 : 0xFFFFFFFF, isDark ? 0xFF120F0C : 0xFFFAF5EF, ORANGE, 2f, ORANGE, 4f, isDark ? 0.45f : 0.10f);
        prev.addView(ico("prev", isDark ? 0xFFF6EEE3 : 0xFF141210), new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(dp(68), dp(68));
        prevLp.rightMargin = dp(8);
        ctrls.addView(prev, prevLp);

        NeonCircleView play = new NeonCircleView(this);
        play.setStyle(0xFF4A4A4A, 0xFF111111, ORANGE, 5.5f, ORANGE, 12f, isDark ? 0.85f : 0.50f);
        playIco = ico("play", WHITE);
        play.addView(playIco, new FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER));
        LinearLayout.LayoutParams playLp = new LinearLayout.LayoutParams(dp(110), dp(110));
        playLp.leftMargin = dp(8);
        playLp.rightMargin = dp(8);
        ctrls.addView(play, playLp);

        NeonCircleView next = new NeonCircleView(this);
        next.setStyle(isDark ? 0xFF1C1712 : 0xFFFFFFFF, isDark ? 0xFF120F0C : 0xFFFAF5EF, ORANGE, 2f, ORANGE, 4f, isDark ? 0.45f : 0.10f);
        next.addView(ico("next", isDark ? 0xFFF6EEE3 : 0xFF141210), new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        ctrls.addView(next, new LinearLayout.LayoutParams(dp(68), dp(68)));

        prev.setOnClickListener(v -> {
            if (!canUseTransport() || svc == null) return;
            try { svc.prev(); } catch (Throwable t) { toast("playUnavailable"); }
        });
        next.setOnClickListener(v -> {
            if (!canUseTransport() || svc == null) return;
            try { svc.next(); } catch (Throwable t) { toast("playUnavailable"); }
        });
        play.setOnClickListener(v -> foxPlayPressed());

        // ---- volume: speaker + orange slider + cast ----
        LinearLayout vol = new LinearLayout(this);
        vol.setOrientation(LinearLayout.HORIZONTAL);
        vol.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        vol.setGravity(Gravity.CENTER_VERTICAL);
        vol.setPadding(rdp(36), 0, rdp(36), 0);
        LinearLayout.LayoutParams volLp = new LinearLayout.LayoutParams(-1, dp(42));
        volLp.topMargin = dp(10);
        c.addView(vol, volLp);
        vol.addView(ico("speaker", homeInk()), new LinearLayout.LayoutParams(dp(20), dp(20)));
        volBar = new GlowSeekBar(this);
        if (isDark) volBar.setAccent(0xFFFF8A3D, 0xFFFFB37A, 0xFFFF9A4D);
        volBar.setProgress(1f);
        volBar.setOnVolumeChange(v -> { if (svc != null) svc.setVol(v); });
        LinearLayout.LayoutParams vblp = new LinearLayout.LayoutParams(0, dp(34), 1f);
        vblp.leftMargin = dp(10);
        vblp.rightMargin = dp(10);
        vol.addView(volBar, vblp);
        IconView castIco = ico("cast", homeInk());
        vol.addView(castIco, new LinearLayout.LayoutParams(dp(20), dp(20)));
        castIco.setOnClickListener(v ->
                Toast.makeText(this, Lang.t(this, "castNote"), Toast.LENGTH_SHORT).show());

        // ---- favourites box: rounded, orange frame, bold title + broadcast icon, six cards + dots ----
        NeonBoxView panel = new NeonBoxView(this);
        panel.setStyle(rddu(62), isDark ? 0xFF191410 : 0xFFFFFFFF, isDark ? 0xFF0B0A09 : 0xFFFFFFFF,
                ORANGE, 2f, ORANGE, 6f, isDark ? 0.35f : 0.12f);
        LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(-1, -2);
        panelLp.leftMargin = rdp(30);
        panelLp.rightMargin = rdp(30);
        panelLp.topMargin = rdp(28);
        c.addView(panel, panelLp);

        LinearLayout panelCol = new LinearLayout(this);
        panelCol.setOrientation(LinearLayout.VERTICAL);
        panelCol.setPadding(rdp(22), rdp(18), rdp(22), rdp(16));
        panel.addView(panelCol, new FrameLayout.LayoutParams(-1, -2));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        titleRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        titleRow.addView(tv(Lang.t(this, "favAudios"), homeInk(), rsp(40), true));
        LinearLayout.LayoutParams bclp = new LinearLayout.LayoutParams(rdp(54), rdp(54));
        bclp.leftMargin = rdp(8);
        titleRow.addView(ico("broadcast", accent()), bclp);
        panelCol.addView(titleRow, new LinearLayout.LayoutParams(-1, -2));

        stationScroll = new HorizontalScrollView(this);
        stationScroll.setHorizontalScrollBarEnabled(false);
        stationScroll.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams sslp = new LinearLayout.LayoutParams(-1, -2);
        sslp.topMargin = rdp(12);
        panelCol.addView(stationScroll, sslp);

        stationRow = new LinearLayout(this);
        stationRow.setOrientation(LinearLayout.HORIZONTAL);
        stationRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        stationRow.setGravity(Gravity.CENTER_VERTICAL);
        stationRow.setPadding(rdp(2), 0, rdp(2), 0);
        stationScroll.addView(stationRow, new HorizontalScrollView.LayoutParams(-2, -2));
        stationScroll.setClipChildren(false);
        stationScroll.setClipToPadding(false);
        stationRow.setClipChildren(false);
        stationRow.setClipToPadding(false);
        stationScroll.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) ->
                updateStationDots(scrollX));

        buildStationCards();
        lastStationSel = -2;
        styleStationCards(svc != null ? svc.getChannel() : -1);
        stationScroll.post(() -> {
            int w = stationScroll.getWidth();
            if (w > 0 && w != foxMeasuredW) {
                foxMeasuredW = w;
                buildStationCards();
                styleStationCards(svc != null ? svc.getChannel() : -1);
                stationScroll.scrollTo(0, 0);
            }
        });

        LinearLayout dots = new LinearLayout(this);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, rdp(14), 0, 0);
        stationDots = new View[5];
        for (int i = 0; i < stationDots.length; i++) {
            View d = new View(this);
            stationDots[i] = d;
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(rdp(20), rdp(20));
            dlp.leftMargin = rdp(10);
            dlp.rightMargin = rdp(10);
            dots.addView(d, dlp);
        }
        panelCol.addView(dots, new LinearLayout.LayoutParams(-1, -2));
        styleStationDots(0);

        // ---- delay + live pills ----
        LinearLayout pills = new LinearLayout(this);
        pills.setOrientation(LinearLayout.HORIZONTAL);
        pills.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, dp(44));
        pp.leftMargin = dp(12);
        pp.rightMargin = dp(12);
        pp.topMargin = dp(10);
        c.addView(pills, pp);

        LinearLayout delay = basePill(44);
        delay.setGravity(Gravity.CENTER);
        delay.addView(ico("clock", accent()), new LinearLayout.LayoutParams(dp(18), dp(18)));
        delayLabel = tv(Lang.t(this, "delay"), isDark ? 0xFFF6EEE3 : 0xFF2A1C10, 13.5f, true);
        delayLabel.setPadding(dp(7), 0, 0, 0);
        delayLabel.setMaxLines(1);
        delayLabel.setEllipsize(null);
        delay.addView(delayLabel);
        pills.addView(delay, new LinearLayout.LayoutParams(0, -1, 1f));
        delay.setOnClickListener(v -> {
            if (svc == null) return;
            svc.setDelay(nextDelay(svc.getDelay()));
            refreshLight();
        });
        delay.setOnLongClickListener(v -> {
            if (svc == null) return true;
            final int[] opts = delaySteps();
            String[] items = new String[opts.length];
            int checked = 0;
            for (int k = 0; k < opts.length; k++) {
                items[k] = delayOptionLabel(opts[k]);
                if (opts[k] == svc.getDelay()) checked = k;
            }
            new AlertDialog.Builder(this)
                    .setTitle(Lang.t(this, "delayPick"))
                    .setSingleChoiceItems(items, checked, (dlg, which) -> {
                        if (svc != null) svc.setDelay(opts[which]);
                        dlg.dismiss();
                    })
                    .show();
            return true;
        });

        View pillGap = new View(this);
        pills.addView(pillGap, new LinearLayout.LayoutParams(dp(8), 1));

        LinearLayout live = basePill(44);
        live.setGravity(Gravity.CENTER);
        liveDot = dotView(RED, 9);
        live.addView(liveDot);
        TextView liveLabel = tv(Lang.t(this, "live"), isDark ? 0xFFF6EEE3 : 0xFF2A1C10, 13.5f, true);
        liveLabel.setPadding(dp(7), 0, 0, 0);
        live.addView(liveLabel);
        pills.addView(live, new LinearLayout.LayoutParams(0, -1, 1f));
        live.setOnClickListener(v -> {
            if (svc == null) return;
            try { svc.goLive(); } catch (Throwable t) { toast("playUnavailable"); }
            refreshLight();
        });

        // ---- all Fox FM stations list ----
        LinearLayout lt = sectionHeader("", Lang.t(this, "allFoX"),
                Lang.t(this, "viewAll"), v -> {
                    listOpen = !listOpen;
                    homeList.setVisibility(listOpen ? View.VISIBLE : View.GONE);
                });
        LinearLayout.LayoutParams ltp = new LinearLayout.LayoutParams(-1, -2);
        ltp.leftMargin = rdp(46);
        ltp.rightMargin = rdp(46);
        ltp.topMargin = rdp(26);
        c.addView(lt, ltp);

        homeList = new LinearLayout(this);
        homeList.setOrientation(LinearLayout.VERTICAL);
        homeList.setPadding(rdp(46), 0, rdp(46), 0);
        c.addView(homeList, new LinearLayout.LayoutParams(-1, -2));
        rebuildLists();

        TextView creditHome = tv(Lang.t(this, "credit"), DIM, 12, false);
        creditHome.setGravity(Gravity.CENTER);
        creditHome.setPadding(0, dp(18), 0, dp(8));
        c.addView(creditHome, new LinearLayout.LayoutParams(-1, -2));
    }

    private int anisAccent() { return isDark ? ANIS_BLUE : 0xFF0648A8; }
    /** 1.5.12: Anis blue that stays readable on the light day-mode surfaces (darker blue by day). */
    private int anisBlue() { return isDark ? ANIS_BLUE : 0xFF0B63C5; }
    private int anisPanelTop() { return isDark ? 0xFF101A2A : 0xFFFFFFFF; }
    private int anisPanelBottom() { return isDark ? 0xFF070C14 : 0xFFF0F6FF; }
    private int anisPanelBorder() { return isDark ? 0xFF1D4A6B : 0xFFB9D9F5; }
    private int anisSubtleBorder() { return isDark ? 0xFF1A334A : 0xFFD6E4F3; }

    private Set<String> anisFavs() {
        Set<String> f = new HashSet<>(prefs().getStringSet("anis_favs", new HashSet<>()));
        for (int i = 0; i <= 5; i++) f.add(String.valueOf(i)); // Anis Max 1..6
        return f;
    }

    private void toggleAnisFav(int idx) {
        Set<String> f = anisFavs();
        String k = String.valueOf(idx);
        if (mandatoryAnisFav(idx)) {
            Toast.makeText(this, Lang.t(this, "favMandatory"), Toast.LENGTH_SHORT).show();
            return;
        }
        boolean added = f.add(k);
        if (!added) f.remove(k);
        prefs().edit().putStringSet("anis_favs", f).apply();
        Toast.makeText(this, Lang.t(this, added ? "favAdded" : "favRemoved"), Toast.LENGTH_SHORT).show();
        buildAnisStationCards();
        styleAnisStationCards(svc != null ? svc.getAnisChannel() : -1);
        fillAnisList();
    }

    private TextView actionLabelBlue(String text) {
        TextView btn = tv(text, WHITE, 13, true);
        btn.setSingleLine(true);
        btn.setMaxLines(1);
        btn.setIncludeFontPadding(false);
        if (Build.VERSION.SDK_INT >= 26) btn.setAutoSizeTextTypeUniformWithConfiguration(7, 13, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        btn.setPadding(dp(5), dp(4), dp(5), dp(4));
        btn.setMinHeight(dp(40));
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(gradientBox(ANIS_BLUE_DEEP, ANIS_BLUE, 12));
        return btn;
    }

    /** 1.5.02: AnisFM tab — the same Home layout with the Anis logo and a blue neon identity. */
    private void buildAnisHome(LinearLayout p) {
        p.setBackground(new HomeBackdropDrawable(isDark, true));
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setFillViewport(true);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        c.setPadding(0, rdp(24), 0, rdp(26));
        sv.addView(c, new ScrollView.LayoutParams(-1, -2));
        anisRefresh = wrapRefresh(sv, () -> {
            rebuildAnisLists();
            refreshAll();
            finishRefreshSoon(anisRefresh, 450);
        });
        p.addView(anisRefresh, new LinearLayout.LayoutParams(-1, -1));

        boolean narrow = getResources().getConfiguration().screenWidthDp < 360;

        // ---- top row: key pill left, «يستمع من» pill right ----
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setPadding(rdp(30), 0, rdp(30), 0);
        topRow.addView(tokenKeyPill(narrow, true), new LinearLayout.LayoutParams(-2, -2));
        topRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        topRow.addView(infoPill(narrow, true), new LinearLayout.LayoutParams(-2, -2));
        c.addView(topRow, new LinearLayout.LayoutParams(-1, -2));

        // ---- hero: Anis logo centred between the pills, then «— RADIO —» ----
        FrameLayout hero = new FrameLayout(this);
        int heroH = homeHeroHeight(narrow);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(-1, heroH);
        c.addView(hero, heroLp);

        // 1.5.54: pulsing blue equalizer bars flank the Anis logo
        LogoEqView heroEq = new LogoEqView(this);
        anisEq = heroEq;
        heroEq.setBarColor(isDark ? 0xE03AD9FF : 0xE02F9BFF);
        FrameLayout.LayoutParams eqLp = new FrameLayout.LayoutParams(-1, Math.round(heroH * 0.58f), Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        hero.addView(heroEq, eqLp);

        ImageView heroLogo = new ImageView(this);
        heroLogo.setImageResource(R.drawable.anis_logo_dark);
        heroLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(-1, Math.round(heroH * 0.88f), Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        hlp.leftMargin = dp(26);
        hlp.rightMargin = dp(26);
        hlp.topMargin = Math.round(heroH * 0.02f);
        hero.addView(heroLogo, hlp);

        LinearLayout subRow = new LinearLayout(this);
        subRow.setOrientation(LinearLayout.HORIZONTAL);
        subRow.setGravity(Gravity.CENTER_VERTICAL);
        subRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        View lineL = new View(this);
        lineL.setBackground(box(ANIS_BLUE, 3));
        subRow.addView(lineL, new LinearLayout.LayoutParams(rdp(108), rdp(5)));
        TextView sub = tv("RADIO", isDark ? TEXT : 0xFF141210, rsp(32), true);
        sub.setLetterSpacing(0.22f);
        sub.setPadding(rdp(18), 0, rdp(18), 0);
        subRow.addView(sub);
        View lineR = new View(this);
        lineR.setBackground(box(ANIS_BLUE, 3));
        subRow.addView(lineR, new LinearLayout.LayoutParams(rdp(108), rdp(5)));
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-2, -2);
        subLp.gravity = Gravity.CENTER_HORIZONTAL;
        subLp.topMargin = -rdp(6);
        c.addView(subRow, subLp);

        // ---- «على الهواء» pill above the card ----
        LinearLayout onAir = new LinearLayout(this);
        onAir.setOrientation(LinearLayout.HORIZONTAL);
        onAir.setGravity(Gravity.CENTER);
        onAir.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        onAir.setPadding(rdp(22), rdp(7), rdp(22), rdp(7));
        GradientDrawable oaBg = new GradientDrawable();
        oaBg.setColor(isDark ? 0xFF101B2A : 0xFFFFFFFF);
        oaBg.setCornerRadius(rdp(27));
        oaBg.setStroke(Math.max(1, rdp(2)), isDark ? 0xFF1D4A6B : 0xFFCFE4F7);
        onAir.setBackground(oaBg);
        onAir.addView(ico("eq", anisAccent()), new LinearLayout.LayoutParams(rdp(40), rdp(40)));
        TextView onAirT = tv(Lang.t(this, "onAir"), isDark ? TEXT : 0xFF0B1A2A, rsp(30), true);
        onAirT.setPadding(rdp(12), 0, rdp(12), 0);
        onAir.addView(onAirT);
        onAir.addView(dotView(RED, rddu(20)));
        LinearLayout.LayoutParams oaLp = new LinearLayout.LayoutParams(-2, -2);
        oaLp.gravity = Gravity.CENTER_HORIZONTAL;
        oaLp.topMargin = rdp(4);
        c.addView(onAir, oaLp);

        // ---- current audio: white capsule with blue 2dp frame ----
        NeonBoxView card = new NeonBoxView(this);
        card.setStyle(rddu(60), isDark ? 0xFF101C2B : 0xFFFFFFFF, isDark ? 0xFF0A131E : 0xFFFFFFFF, ANIS_BLUE, 2f, ANIS_BLUE, isDark ? 6f : 5f, isDark ? 0.45f : 0.12f);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.leftMargin = rdp(200);
        cardLp.rightMargin = rdp(200);
        cardLp.topMargin = rdp(8);
        c.addView(card, cardLp);

        LinearLayout cardRowC = new LinearLayout(this);
        cardRowC.setOrientation(LinearLayout.HORIZONTAL);
        cardRowC.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        cardRowC.setGravity(Gravity.CENTER_VERTICAL);
        cardRowC.setMinimumHeight(rdp(172));
        cardRowC.setPadding(rdp(28), rdp(16), rdp(28), rdp(20));
        card.addView(cardRowC, new FrameLayout.LayoutParams(-1, -2));


        LinearLayout cardCol = new LinearLayout(this);
        cardCol.setOrientation(LinearLayout.VERTICAL);
        cardCol.setGravity(Gravity.CENTER);
        cardRowC.addView(cardCol, new LinearLayout.LayoutParams(0, -2, 1f));

        anisNowName = tv(Lang.t(this, "pickChannel"), isDark ? 0xFFEAF3FF : 0xFF0B1A2A, rsp(50), true);
        anisNowName.setGravity(Gravity.CENTER);
        anisNowName.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        anisNowName.setSingleLine(true);
        anisNowName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        anisNowName.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        cardCol.addView(anisNowName, new LinearLayout.LayoutParams(-1, -2));

        TextView tagline = tv(Lang.t(this, "anisTagline"), isDark ? 0xFFA9BED6 : 0xFF5E6B78, rsp(32), false);
        tagline.setGravity(Gravity.CENTER);
        tagline.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        tagline.setMaxLines(2);
        tagline.setEllipsize(null);
        tagline.setLineSpacing(0f, 1.08f);
        tagline.setPadding(0, rdp(6), 0, 0);
        cardCol.addView(tagline, new LinearLayout.LayoutParams(-1, -2));

        anisNowState = tv("", isDark ? 0xFF6FC4FF : 0xFF0A5FC0, rsp(24), true);
        anisNowState.setGravity(Gravity.CENTER);
        anisNowState.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        anisNowState.setPadding(0, rdp(4), 0, 0);
        anisNowState.setSingleLine(true);
        anisNowState.setEllipsize(null);
        anisNowState.setVisibility(View.GONE);
        cardCol.addView(anisNowState, new LinearLayout.LayoutParams(-1, -2));

        // ---- transport ----
        LinearLayout ctrls = new LinearLayout(this);
        ctrls.setOrientation(LinearLayout.HORIZONTAL);
        ctrls.setGravity(Gravity.CENTER);
        ctrls.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams ctp = new LinearLayout.LayoutParams(-1, -2);
        ctp.topMargin = rdp(20);
        c.addView(ctrls, ctp);

        NeonCircleView prev = new NeonCircleView(this);
        prev.setStyle(isDark ? 0xFF101C2B : 0xFFFFFFFF, isDark ? 0xFF0A131E : 0xFFF5FAFF, ANIS_BLUE, 2f, ANIS_BLUE, 4f, isDark ? 0.45f : 0.10f);
        prev.addView(ico("prev", isDark ? 0xFFEAF3FF : 0xFF0B1A2A), new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(dp(68), dp(68));
        prevLp.rightMargin = dp(8);
        ctrls.addView(prev, prevLp);

        NeonCircleView play = new NeonCircleView(this);
        play.setStyle(0xFF44505C, 0xFF0E1318, ANIS_BLUE, 5.5f, ANIS_BLUE, 12f, isDark ? 0.85f : 0.50f);
        anisPlayIco = ico("play", WHITE);
        play.addView(anisPlayIco, new FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER));
        LinearLayout.LayoutParams playLp = new LinearLayout.LayoutParams(dp(110), dp(110));
        playLp.leftMargin = dp(8);
        playLp.rightMargin = dp(8);
        ctrls.addView(play, playLp);

        NeonCircleView next = new NeonCircleView(this);
        next.setStyle(isDark ? 0xFF101C2B : 0xFFFFFFFF, isDark ? 0xFF0A131E : 0xFFF5FAFF, ANIS_BLUE, 2f, ANIS_BLUE, 4f, isDark ? 0.45f : 0.10f);
        next.addView(ico("next", isDark ? 0xFFEAF3FF : 0xFF0B1A2A), new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        ctrls.addView(next, new LinearLayout.LayoutParams(dp(68), dp(68)));

        prev.setOnClickListener(v -> anisTransportStep(-1));
        next.setOnClickListener(v -> anisTransportStep(1));
        play.setOnClickListener(v -> anisPlayPressed());

        // ---- volume ----
        LinearLayout vol = new LinearLayout(this);
        vol.setOrientation(LinearLayout.HORIZONTAL);
        vol.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        vol.setGravity(Gravity.CENTER_VERTICAL);
        vol.setPadding(rdp(36), 0, rdp(36), 0);
        LinearLayout.LayoutParams volLp = new LinearLayout.LayoutParams(-1, dp(42));
        volLp.topMargin = dp(10);
        c.addView(vol, volLp);
        vol.addView(ico("speaker", isDark ? TEXT : 0xFF0B1A2A), new LinearLayout.LayoutParams(dp(20), dp(20)));
        anisVolBar = new GlowSeekBar(this);
        anisVolBar.setAccent(isDark ? 0xFF0A7BFF : 0xFF0B63C5, isDark ? 0xFF2FC6FF : 0xFF2F9BFF, isDark ? 0xFF35B4F2 : 0xFF1C8FD6);
        anisVolBar.setProgress(1f);
        anisVolBar.setOnVolumeChange(v -> { if (svc != null) svc.setVol(v); });
        LinearLayout.LayoutParams vblp = new LinearLayout.LayoutParams(0, dp(34), 1f);
        vblp.leftMargin = dp(10);
        vblp.rightMargin = dp(10);
        vol.addView(anisVolBar, vblp);
        vol.addView(ico("cast", isDark ? TEXT : 0xFF0B1A2A), new LinearLayout.LayoutParams(dp(20), dp(20)));

        // ---- favourites box ----
        NeonBoxView panel = new NeonBoxView(this);
        panel.setStyle(rddu(62), isDark ? 0xFF101A2A : 0xFFFFFFFF, isDark ? 0xFF070C14 : 0xFFFFFFFF,
                ANIS_BLUE, 2f, ANIS_BLUE, 6f, isDark ? 0.35f : 0.12f);
        LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(-1, -2);
        panelLp.leftMargin = rdp(30);
        panelLp.rightMargin = rdp(30);
        panelLp.topMargin = rdp(28);
        c.addView(panel, panelLp);

        LinearLayout panelCol = new LinearLayout(this);
        panelCol.setOrientation(LinearLayout.VERTICAL);
        panelCol.setPadding(rdp(22), rdp(18), rdp(22), rdp(16));
        panel.addView(panelCol, new FrameLayout.LayoutParams(-1, -2));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        titleRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        titleRow.addView(tv(Lang.t(this, "favAudios"), isDark ? TEXT : 0xFF0B1A2A, rsp(40), true));
        LinearLayout.LayoutParams bclp = new LinearLayout.LayoutParams(rdp(54), rdp(54));
        bclp.leftMargin = rdp(8);
        titleRow.addView(ico("broadcast", anisAccent()), bclp);
        panelCol.addView(titleRow, new LinearLayout.LayoutParams(-1, -2));

        anisStationScroll = new HorizontalScrollView(this);
        anisStationScroll.setHorizontalScrollBarEnabled(false);
        anisStationScroll.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams sslp = new LinearLayout.LayoutParams(-1, -2);
        sslp.topMargin = rdp(12);
        panelCol.addView(anisStationScroll, sslp);

        anisStationRow = new LinearLayout(this);
        anisStationRow.setOrientation(LinearLayout.HORIZONTAL);
        anisStationRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        anisStationRow.setGravity(Gravity.CENTER_VERTICAL);
        anisStationRow.setPadding(rdp(2), 0, rdp(2), 0);
        anisStationScroll.addView(anisStationRow, new HorizontalScrollView.LayoutParams(-2, -2));
        anisStationScroll.setClipChildren(false);
        anisStationScroll.setClipToPadding(false);
        anisStationRow.setClipChildren(false);
        anisStationRow.setClipToPadding(false);
        anisStationScroll.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) ->
                updateAnisStationDots(scrollX));

        buildAnisStationCards();
        lastAnisStationSel = -2;
        styleAnisStationCards(svc != null ? svc.getAnisChannel() : -1);

        LinearLayout dots = new LinearLayout(this);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, rdp(14), 0, 0);
        anisStationDots = new View[5];
        for (int i = 0; i < anisStationDots.length; i++) {
            View d = new View(this);
            anisStationDots[i] = d;
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(rdp(20), rdp(20));
            dlp.leftMargin = rdp(10);
            dlp.rightMargin = rdp(10);
            dots.addView(d, dlp);
        }
        panelCol.addView(dots, new LinearLayout.LayoutParams(-1, -2));
        styleAnisStationDots(0);

        // ---- delay + live pills ----
        LinearLayout pills = new LinearLayout(this);
        pills.setOrientation(LinearLayout.HORIZONTAL);
        pills.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, dp(44));
        pp.leftMargin = dp(12);
        pp.rightMargin = dp(12);
        pp.topMargin = dp(10);
        c.addView(pills, pp);

        LinearLayout delay = basePill(44);
        delay.setGravity(Gravity.CENTER);
        delay.addView(ico("clock", anisAccent()), new LinearLayout.LayoutParams(dp(18), dp(18)));
        anisDelayLabel = tv(Lang.t(this, "delay"), isDark ? TEXT : 0xFF0B1A2A, 13.5f, true);
        anisDelayLabel.setPadding(dp(7), 0, 0, 0);
        anisDelayLabel.setMaxLines(1);
        delay.addView(anisDelayLabel);
        pills.addView(delay, new LinearLayout.LayoutParams(0, -1, 1f));
        delay.setOnClickListener(v -> {
            if (svc == null) return;
            svc.setDelay(nextDelay(svc.getDelay()));
            refreshLight();
        });
        delay.setOnLongClickListener(v -> {
            if (svc == null) return true;
            final int[] opts = delaySteps();
            String[] items = new String[opts.length];
            int checked = 0;
            for (int k = 0; k < opts.length; k++) {
                items[k] = delayOptionLabel(opts[k]);
                if (opts[k] == svc.getDelay()) checked = k;
            }
            new AlertDialog.Builder(this)
                    .setTitle(Lang.t(this, "delayPick"))
                    .setSingleChoiceItems(items, checked, (dlg, which) -> {
                        if (svc != null) svc.setDelay(opts[which]);
                        dlg.dismiss();
                    })
                    .show();
            return true;
        });

        View pillGap = new View(this);
        pills.addView(pillGap, new LinearLayout.LayoutParams(dp(8), 1));

        LinearLayout live = basePill(44);
        live.setGravity(Gravity.CENTER);
        live.addView(dotView(RED, 9));
        TextView liveLabel = tv(Lang.t(this, "live"), isDark ? 0xFFEAF6FF : 0xFF0B1A2A, 13.5f, true);
        liveLabel.setPadding(dp(7), 0, 0, 0);
        live.addView(liveLabel);
        pills.addView(live, new LinearLayout.LayoutParams(0, -1, 1f));
        live.setOnClickListener(v -> {
            if (svc == null) return;
            try { svc.goLive(); } catch (Throwable t) { toast("playUnavailable"); }
            refreshLight();
        });

        LinearLayout lt = sectionHeader("", Lang.t(this, "allAnis"),
                Lang.t(this, "viewAll"), v -> {
                    if (anisHomeList != null)
                        anisHomeList.setVisibility(anisHomeList.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
                });
        LinearLayout.LayoutParams ltp = new LinearLayout.LayoutParams(-1, -2);
        ltp.leftMargin = rdp(46);
        ltp.rightMargin = rdp(46);
        ltp.topMargin = rdp(26);
        c.addView(lt, ltp);

        anisHomeList = new LinearLayout(this);
        anisHomeList.setOrientation(LinearLayout.VERTICAL);
        anisHomeList.setPadding(rdp(46), 0, rdp(46), 0);
        c.addView(anisHomeList, new LinearLayout.LayoutParams(-1, -2));
        fillAnisList();

        TextView creditHome = tv(Lang.t(this, "credit"), DIM, 12, false);
        creditHome.setGravity(Gravity.CENTER);
        creditHome.setPadding(0, dp(18), 0, dp(8));
        c.addView(creditHome, new LinearLayout.LayoutParams(-1, -2));
    }

    private int anisHeroHeight(boolean narrow) { return homeHeroHeight(narrow); }

    private int anisCardCols = 6;
    private void buildAnisStationCards() {
        if (anisStationRow == null) return;
        stationCardCols = 4;
        anisStationCards.clear();
        anisStationRow.removeAllViews();
        Set<String> fav = anisFavs();
        // 1.5.30: Anis Max 1..6 always come first, in order.
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < 6 && i < AnisChannels.count(); i++) order.add(i);
        for (int i = 6; i < AnisChannels.count(); i++)
            if (fav.contains(String.valueOf(i))) order.add(i);
        if (order.isEmpty()) {
            TextView empty = tv(Lang.t(this, "favAudiosEmpty"), DIM, 12, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(14), dp(12), dp(14), dp(12));
            empty.setBackground(borderBox(anisPanelBorder(), isDark ? 0xFF0B1420 : 0xFFFFFFFF, 1, 16));
            anisStationRow.addView(empty, new LinearLayout.LayoutParams(dp(210), dp(86)));
            return;
        }
        for (int idx : order) {
            final int ch = idx;
            StationCard sc = new StationCard();
            sc.idx = idx;
            sc.box = new NeonBoxView(this);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(favCardWidthDp(4, false)), dp(favCardWidthDp(4, false)));
            blp.leftMargin = dp(2);
            blp.rightMargin = dp(5);
            anisStationRow.addView(sc.box, blp);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER);
            col.setPadding(dp(2), dp(2), dp(2), dp(4));
            sc.box.addView(col, new FrameLayout.LayoutParams(-1, -1));

            sc.logo = new ImageView(this);
            sc.logo.setImageResource(R.drawable.anis_logo_dark);
            sc.logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            col.addView(sc.logo, new LinearLayout.LayoutParams(dp(34), dp(34)));

            sc.name = tv(AnisChannels.name(idx), TEXT, 8.5f, true);
            sc.name.setGravity(Gravity.CENTER);
            sc.name.setSingleLine(true);
            sc.name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sc.name.setPadding(0, dp(3), 0, 0);
            col.addView(sc.name, new LinearLayout.LayoutParams(-1, -2));

            sc.eq = null;

            sc.box.setOnClickListener(v -> playAnisChannel(ch));
            anisStationCards.add(sc);
        }
        int pagesA = Math.max(1, (order.size() + 3) / 4);
        if (anisStationDotsRow != null) {
            if (pagesA <= 1) { anisStationDotsRow.setVisibility(View.GONE); }
            else { anisStationDotsRow.setVisibility(View.VISIBLE); rebuildStationDots(pagesA, true); }
        }
    }

    /** 1.5.53: six favourites fit across the box (reference: 166×137 of the 1200px mock). */
    private int favCardWidthDp(int cols, boolean anis) {
        cols = Math.max(1, Math.min(4, cols));
        int avail = anis ? (anisMeasuredW > 0 ? anisMeasuredW : foxMeasuredW)
                : (foxMeasuredW > 0 ? foxMeasuredW : anisMeasuredW);
        if (avail <= 0) {
            avail = (int) Math.floor(getResources().getDisplayMetrics().widthPixels * 0.80f);
        }
        // 1.5.68: exact fit — 4 cards + margins fill the viewport; the 5th starts outside (no peek/cut)
        int wPx = (avail - dp(2) - dp(7) * cols) / cols - 1;
        int wDp = Math.max(34, Math.min(120, (int) Math.floor(wPx / getResources().getDisplayMetrics().density)));
        return wDp;
    }
    private int favCardHeightDp(int cols, boolean anis) {
        return favCardWidthDp(cols, anis); // 1.5.64: square cards
    }

    /** 1.5.46: the favourite card box is fixed; the icon scales in proportion to it (bigger on tablets, smaller on phones). */
    private float favScreenScale() {
        float sw = getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density;
        return Math.max(0.80f, Math.min(2.0f, sw / 360f));
    }

    private void styleAnisStationCards(int sel) {
        for (StationCard sc : anisStationCards) {
            boolean on = sc.idx == sel;
            // 1.5.30: the card stays exactly the same size whether playing or not.
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) sc.box.getLayoutParams();
            int w = dp(favCardWidthDp(4, false)), h = dp(favCardWidthDp(4, false));
            if (lp.width != w || lp.height != h) {
                lp.width = w;
                lp.height = h;
                sc.box.setLayoutParams(lp);
            }
            // 1.5.39: 1.5.29 look kept, but the frame size stays fixed in both states.
            sc.box.setStyle(16f, isDark ? 0xFF0B1522 : 0xFFFFFFFF, isDark ? 0xFF060B12 : 0xFFFFFFFF,
                    on ? ANIS_BLUE : (isDark ? anisSubtleBorder() : 0xFFD9E9F7), 1.5f, ANIS_BLUE,
                    on ? 6f : 5f, on ? (isDark ? 0.70f : 0.40f) : (isDark ? 0.45f : 0.28f));
            // 1.5.48: icon a little bigger than before, still in proportion to the fixed card.
            int cwPx = dp(favCardWidthDp(4, false));
            int chPx = dp(favCardWidthDp(4, false));
            float fs = Math.min(1.15f, favScreenScale());
            // 1.5.62: a perfect square icon sized by the card's width, same in every card
            int logoSz = Math.round(cwPx * 0.56f);
            logoSz = Math.min(logoSz, Math.max(dp(18), chPx - dp(32)));
            logoSz = Math.max(dp(18), Math.min(logoSz, dp(46)));
            LinearLayout.LayoutParams llp = (LinearLayout.LayoutParams) sc.logo.getLayoutParams();
            if (llp.width != logoSz || llp.height != logoSz) {
                llp.width = logoSz;
                llp.height = logoSz;
                sc.logo.setLayoutParams(llp);
            }
            sc.logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            sc.logo.setAdjustViewBounds(false);
            sc.logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            sc.logo.setAdjustViewBounds(false);
            try { sc.logo.setScaleX(on ? 1.10f : 1f); sc.logo.setScaleY(on ? 1.10f : 1f); } catch (Throwable ignored) { }
            try {
                sc.logo.setScaleX(1f);
                sc.logo.setScaleY(1f);
                sc.box.setTranslationZ(on ? 2f : 0f);
                sc.box.setScaleX(on ? 1.10f : 1f);
                sc.box.setScaleY(on ? 1.10f : 1f);
            } catch (Throwable ignored) { }
            // 1.5.47: the name scales with the card and always fits in full — no clipping on any phone or tablet.
            float nameSp = 8.5f * Math.min(1.12f, Math.max(0.9f, favScreenScale())); // pre-1.5.50 8.5sp
            String nm = sc.name.getText() == null ? "" : sc.name.getText().toString().trim();
            float availPx = dp(favCardWidthDp(4, false)) - dp(6);
            float oneSpPx = Math.max(1f, Ui.sp(this, 1f));
            float maxByWidthSp = availPx / (Math.max(4, nm.length()) * 0.56f * oneSpPx);
            nameSp = Math.max(6f, Math.min(nameSp, maxByWidthSp));
            nameSp = Math.min(nameSp, 11f);
            Ui.textSize(sc.name, nameSp);
            sc.name.setSingleLine(true);
            sc.name.setEllipsize(null);
            sc.name.setIncludeFontPadding(false);
            sc.name.setGravity(Gravity.CENTER);
            sc.name.setTextColor(isDark ? 0xFFDDEEFF : 0xFF2A3A4A);
            if (sc.eq != null) sc.eq.setVisibility(View.GONE);
        }
        lastAnisStationSel = sel;
        if (sel >= 0) {
            StationCard target = null;
            for (StationCard sc : anisStationCards) if (sc.idx == sel) target = sc;
            final StationCard ft = target;
            if (ft != null && anisStationScroll != null) {
                anisStationScroll.post(() -> {
                    if (anisStationScroll == null || ft == null) return;
                    int vw = anisStationScroll.getWidth();
                    if (vw <= 0) return;
                    int left = ft.box.getLeft(), right = ft.box.getRight();
                    int sx = anisStationScroll.getScrollX();
                    if (left < sx) anisStationScroll.scrollTo(left, 0);
                    else if (right > sx + vw) anisStationScroll.scrollTo(right - vw, 0);
                });
            }
        }
    }

    private void updateAnisStationDots(int scrollX) {
        if (anisStationRow == null || anisStationScroll == null) return;
        int max = Math.max(1, anisStationRow.getWidth() - anisStationScroll.getWidth());
        int idx = Math.round((scrollX / (float) max) * (anisStationDots.length - 1));
        styleAnisStationDots(Math.max(0, Math.min(anisStationDots.length - 1, idx)));
    }

    private void rebuildAnisLists() {
        buildAnisStationCards();
        styleAnisStationCards(svc != null ? svc.getAnisChannel() : -1);
        fillAnisList();
    }

    private void fillAnisList() {
        if (anisHomeList == null) return;
        anisHomeList.removeAllViews();
        int ch = svc != null ? svc.getAnisChannel() : -1;
        boolean playing = svc != null && svc.isPlaying();
        Set<String> f = anisFavs();
        for (int i = 0; i < AnisChannels.count(); i++) {
            anisHomeList.addView(anisRow(i, i == ch, playing && i == ch, f.contains(String.valueOf(i))), rowParams());
        }
    }

    private View anisRow(final int idx, boolean active, boolean playingNow, boolean isFav) {
        // 1.5.15: same card design as the Fox list (ringed play button, heart, EQ bars, active row
        // in full colour with the wave line under it), in Anis blue.
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(12), dp(10), dp(10), dp(10));
        wrap.setBackground(active
                ? gradientBox(isDark ? 0xFF0A6BE0 : 0xFF0A52A8, isDark ? 0xFF1FA8F0 : 0xFF1478D6, 18)
                : borderBox(anisSubtleBorder(), isDark ? 0xFF0B1420 : 0xFFFFFFFF, 1, 18));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setGravity(Gravity.CENTER_VERTICAL);
        wrap.addView(row, new LinearLayout.LayoutParams(-1, -2));

        WaveView mini = new WaveView(this);
        mini.setBars(5);
        mini.setColor(active ? WHITE : anisBlue());
        mini.setRunning(playingNow);
        row.addView(mini, new LinearLayout.LayoutParams(dp(26), dp(26)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), 0, dp(6), 0);
        TextView name = tv(AnisChannels.name(idx), active ? BLACK : TEXT, 16, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(name, new LinearLayout.LayoutParams(-1, -2));
        // 1.5.36: the small subtitle line under the audio name was removed.
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));

        IconView heart = ico(isFav ? "heart" : "heart_o", active ? (isDark ? WHITE : BLACK) : (isFav ? anisAccent() : DIM));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(24), dp(24));
        hp.setMargins(0, 0, dp(8), 0);
        row.addView(heart, hp);
        heart.setOnClickListener(v -> toggleAnisFav(idx));

        FrameLayout play = new FrameLayout(this);
        GradientDrawable pgd = new GradientDrawable();
        pgd.setShape(GradientDrawable.OVAL);
        if (active) {
            pgd.setColor(WHITE);
        } else {
            pgd.setColor(isDark ? 0xFF0B1420 : 0xFFFFFFFF);
            pgd.setStroke(dp(2), anisBlue());
        }
        play.setBackground(pgd);
        IconView pi = ico(active && playingNow ? "pause" : "play", active ? BLACK : anisAccent());
        play.addView(pi, new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
        row.addView(play, new LinearLayout.LayoutParams(dp(40), dp(40)));

        // 1.5.71: identical to Fox — the wave row exists only while this row is playing
        if (active) {
            WaveView under = new WaveView(this);
            under.setBars(28);
            under.setColor(WHITE);
            under.setRunning(playingNow);
            LinearLayout.LayoutParams up = new LinearLayout.LayoutParams(-1, dp(24));
            up.setMargins(0, dp(8), 0, 0);
            wrap.addView(under, up);
        }

        wrap.setOnClickListener(v -> playAnisChannel(idx));
        return wrap;
    }

    private void playAnisChannel(int idx) {
        if (AnisChannels.url(idx) == null) return;
        if (!anisHasToken()) {
            pendingAnisIdx = idx;
            try { showTokenDialog(BRAND_ANIS); } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); }
            return;
        }
        if (svc != null) {
            try { svc.playAnis(idx); } catch (Throwable t) { toast("playUnavailable"); }
            refreshAll();
        }
    }

    private int anisLastChannel() {
        int last = prefs().getInt("lastAnis", 0);
        return last >= 0 && last < AnisChannels.count() ? last : 0;
    }

    private void anisPlayPressed() {
        if (svc != null && svc.getAnisChannel() >= 0) {
            try { svc.toggle(); } catch (Throwable t) { toast("playUnavailable"); }
            refreshAll();
            return;
        }
        if (!canUseTransport(BRAND_ANIS)) return;
        if (svc != null) {
            int last = anisLastChannel();
            if (!anisHasToken()) {
                pendingAnisIdx = last;
                try { showTokenDialog(BRAND_ANIS); } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); }
                return;
            }
            try { svc.playAnis(last); } catch (Throwable t) { toast("playUnavailable"); }
            refreshAll();
        }
    }

    private void anisTransportStep(int by) {
        if (!canUseTransport(BRAND_ANIS)) return;
        if (svc != null && svc.getAnisChannel() >= 0) {
            try { if (by > 0) svc.next(); else svc.prev(); } catch (Throwable t) { toast("playUnavailable"); }
            refreshAll();
            return;
        }
        if (!anisHasToken()) {
            pendingAnisIdx = anisLastChannel();
            try { showTokenDialog(BRAND_ANIS); } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); }
            return;
        }
        int next = (anisLastChannel() + by + AnisChannels.count()) % AnisChannels.count();
        if (svc != null) {
            try { svc.playAnis(next); } catch (Throwable t) { toast("playUnavailable"); }
            refreshAll();
        }
    }

    private TextView addQuickAction(LinearLayout row, String iconKind, String label, View.OnClickListener click) {
        NeonBoxView box = new NeonBoxView(this);
        box.setStyle(20f, isDark ? 0xFF19140F : 0xFFFFFFFF, isDark ? 0xFF0A0908 : 0xFFF1EDE8,
                subtleBorder(), 1f, ORANGE, 8f, isDark ? 0.22f : 0.08f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(86), 1f);
        lp.leftMargin = dp(4);
        lp.rightMargin = dp(4);
        row.addView(box, lp);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setPadding(dp(2), dp(6), dp(2), dp(6));
        box.addView(col, new FrameLayout.LayoutParams(-1, -1));
        col.addView(ico(iconKind, accent()), new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView t = tv(label, TEXT, 10.5f, true);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(0, dp(4), 0, 0);
        col.addView(t, new LinearLayout.LayoutParams(-1, -2));
        box.setOnClickListener(click);
        return t;
    }

    private int homeHeroHeight(boolean narrow) {
        // 280dp at the 412dp reference width; follows the device width then the Ui scale bounds.
        float w = getResources().getDisplayMetrics().widthPixels;
        int byWidth = Math.round(w * (narrow ? 0.70f : 0.68f));
        int min = dp(narrow ? 220 : 242), max = dp(narrow ? 268 : 302);
        return Math.max(min, Math.min(max, byWidth));
    }

    private void buildStationCards() {
        if (stationRow == null) return;
        stationCards.clear();
        stationRow.removeAllViews();
        // 1.5.02: the home panel shows the listener's favorite Fox FM audios only
        Set<String> fav = favs();
        List<Integer> order = new ArrayList<>();
        // 1.5.55: FoX FM 1..6 always shown first (reference strip), then any other favourite (incl. Live 1..4).
        int[] preferred = {4, 5, 6, 7, 8, 9};
        for (int p : preferred) if (fav.contains(String.valueOf(p))) order.add(p);
        for (int i = 0; i < Channels.NAMES.length; i++)
            if (!order.contains(i) && fav.contains(String.valueOf(i))) order.add(i);
        stationCardCols = 4;
        foxCols = 4;
        if (order.isEmpty()) {
            TextView empty = tv(Lang.t(this, "favAudiosEmpty"), DIM, 12, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(14), dp(12), dp(14), dp(12));
            empty.setBackground(borderBox(LINE, CARD, 1, 16));
            stationRow.addView(empty, new LinearLayout.LayoutParams(dp(210), dp(86)));
            return;
        }
        for (int idx : order) {
            final int ch = idx;
            StationCard sc = new StationCard();
            sc.idx = idx;
            sc.box = new NeonBoxView(this);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(favCardWidthDp(4, false)), dp(favCardWidthDp(4, false)));
            blp.leftMargin = dp(2);
            blp.rightMargin = dp(5);
            stationRow.addView(sc.box, blp);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER);
            col.setPadding(dp(2), dp(2), dp(2), dp(4));
            sc.box.addView(col, new FrameLayout.LayoutParams(-1, -1));

            sc.logo = new ImageView(this);
            sc.logo.setImageResource(isDark ? R.drawable.logo_dark : R.drawable.logo_light);
            sc.logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            col.addView(sc.logo, new LinearLayout.LayoutParams(dp(34), dp(34)));

            sc.name = tv(Channels.NAMES[idx], TEXT, 8.5f, true);
            sc.name.setGravity(Gravity.CENTER);
            sc.name.setSingleLine(true);
            sc.name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sc.name.setPadding(0, dp(3), 0, 0);
            col.addView(sc.name, new LinearLayout.LayoutParams(-1, -2));

            // 1.5.40: the little wave badge above the favourite card was removed.
            sc.eq = null;

            sc.box.setOnClickListener(v -> playFoxFromUi(ch));
            stationCards.add(sc);
        }
        // 1.5.62: pagination dots follow the real number of pages of the strip
        int pages = Math.max(1, (order.size() + 3) / 4);
        if (stationDotsRow != null) {
            if (pages <= 1) { stationDotsRow.setVisibility(View.GONE); }
            else { stationDotsRow.setVisibility(View.VISIBLE); rebuildStationDots(pages, false); }
        }
    }

    private void foxPlayPressed() {
        if (svc == null) return;
        if (svc.getChannel() >= 0) {
            try { svc.toggle(); } catch (Throwable t) { toast("playUnavailable"); }
            refreshAll();
            return;
        }
        if (!foxHasToken()) {
            if (pendingPlayIdx < 0) pendingPlayIdx = tokenCheckChannel();
            try { showTokenDialog(BRAND_FOX); } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); }
            return;
        }
        int last = pendingPlayIdx >= 0 ? pendingPlayIdx : prefs().getInt("lastCh", 0);
        if (last < 0 || last >= Channels.NAMES.length) last = 0;
        pendingPlayIdx = -1;
        try { svc.play(last); } catch (Throwable t) { toast("playUnavailable"); }
        refreshAll();
    }

    private void playFoxFromUi(int idx) { playFoxChannel(idx); }

    /** 1.5.02: with no stored token, remember the audio the listener pressed, ask for the
     *  token, and start playback once it is verified and saved. With a token, play at once. */
    private void playFoxChannel(int idx) {
        if (!foxHasToken()) {
            pendingPlayIdx = idx;
            try { showTokenDialog(); } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); }
            return;
        }
        if (svc != null) {
            try { svc.play(idx); } catch (Throwable t) { toast("playUnavailable"); }
            refreshAll();
        }
    }

    private StationCard findStationCard(int idx) {
        for (StationCard sc : stationCards) if (sc.idx == idx) return sc;
        return null;
    }

    private void styleStationCards(int sel) {
        for (StationCard sc : stationCards) {
            boolean on = sc.idx == sel;
            // 1.5.32: the card frame keeps one fixed size whether playing or idle.
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) sc.box.getLayoutParams();
            int w = dp(favCardWidthDp(4, false)), h = dp(favCardWidthDp(4, false));
            if (lp.width != w || lp.height != h) {
                lp.width = w;
                lp.height = h;
                sc.box.setLayoutParams(lp);
            }
            // 1.5.39: 1.5.29 look kept, frame size fixed in both states.
            // 1.5.59: identical footprint on and off, only the frame colour glows
            sc.box.setStyle(16f, isDark ? 0xFF15120F : 0xFFFFFFFF, isDark ? 0xFF0B0B0B : 0xFFFFFFFF,
                    on ? ORANGE : (isDark ? subtleBorder() : 0xFFF4DDC8), 1.5f, ORANGE,
                    on ? 6f : 5f, on ? (isDark ? 0.70f : 0.40f) : (isDark ? 0.45f : 0.28f));
            // 1.5.48: icon a little bigger than before, still in proportion to the fixed card.
            int cwPx = dp(favCardWidthDp(4, false));
            int chPx = dp(favCardWidthDp(4, false));
            float fs = Math.min(1.15f, favScreenScale());
            // 1.5.62: a perfect square icon sized by the card's width, same in every card
            int logoSz = Math.round(cwPx * 0.56f);
            logoSz = Math.min(logoSz, Math.max(dp(18), chPx - dp(32)));
            logoSz = Math.max(dp(18), Math.min(logoSz, dp(46)));
            LinearLayout.LayoutParams llp = (LinearLayout.LayoutParams) sc.logo.getLayoutParams();
            if (llp.width != logoSz || llp.height != logoSz) {
                llp.width = logoSz;
                llp.height = logoSz;
                sc.logo.setLayoutParams(llp);
            }
            sc.logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            sc.logo.setAdjustViewBounds(false);
            sc.logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            sc.logo.setAdjustViewBounds(false);
            try { sc.logo.setScaleX(on ? 1.10f : 1f); sc.logo.setScaleY(on ? 1.10f : 1f); } catch (Throwable ignored) { }
            try {
                sc.logo.setScaleX(1f);
                sc.logo.setScaleY(1f);
                sc.box.setTranslationZ(on ? 2f : 0f);
                sc.box.setScaleX(on ? 1.10f : 1f);
                sc.box.setScaleY(on ? 1.10f : 1f);
            } catch (Throwable ignored) { }
            // 1.5.47: the name scales with the card and always fits in full — no clipping on any phone or tablet.
            float nameSp = 8.5f * Math.min(1.12f, Math.max(0.9f, favScreenScale())); // pre-1.5.50 8.5sp
            String nm = sc.name.getText() == null ? "" : sc.name.getText().toString().trim();
            float availPx = dp(favCardWidthDp(4, false)) - dp(6);
            float oneSpPx = Math.max(1f, Ui.sp(this, 1f));
            float maxByWidthSp = availPx / (Math.max(4, nm.length()) * 0.56f * oneSpPx);
            nameSp = Math.max(6f, Math.min(nameSp, maxByWidthSp));
            nameSp = Math.min(nameSp, 11f);
            Ui.textSize(sc.name, nameSp);
            sc.name.setSingleLine(true);
            sc.name.setEllipsize(null);
            sc.name.setIncludeFontPadding(false);
            sc.name.setGravity(Gravity.CENTER);
            sc.name.setTextColor(isDark ? 0xFFDDDDDD : 0xFF333333);
            if (sc.eq != null) sc.eq.setVisibility(View.GONE);
        }
        lastStationSel = sel;
        if (sel >= 0) {
            final StationCard target = findStationCard(sel);
            if (target != null && stationScroll != null) {
                stationScroll.post(() -> {
                    if (stationScroll == null || target == null) return;
                    int vw = stationScroll.getWidth();
                    if (vw <= 0) return;
                    int left = target.box.getLeft(), right = target.box.getRight();
                    int sx = stationScroll.getScrollX();
                    // 1.5.66: never reset the strip — only bring the card into view if hidden.
                    if (left < sx) stationScroll.scrollTo(left, 0);
                    else if (right > sx + vw) stationScroll.scrollTo(right - vw, 0);
                });
            }
        }
    }

    private void updateStationDots(int scrollX) {
        if (stationRow == null || stationScroll == null) return;
        int max = Math.max(1, stationRow.getWidth() - stationScroll.getWidth());
        int idx = Math.round((scrollX / (float) max) * (stationDots.length - 1));
        styleStationDots(Math.max(0, Math.min(stationDots.length - 1, idx)));
    }

    private void styleStationDots(int active) {
        for (int i = 0; i < stationDots.length; i++) {
            if (stationDots[i] == null) continue;
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            if (i == active) g.setColor(accent());
            else { g.setColor(0x00000000); g.setStroke(dp(1), isDark ? 0xFF4A4A4A : 0xFFB9B2AB); }
            stationDots[i].setBackground(g);
        }
    }

    private void styleAnisStationDots(int active) {
        for (int i = 0; i < anisStationDots.length; i++) {
            if (anisStationDots[i] == null) continue;
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            if (i == active) g.setColor(ANIS_BLUE);
            else { g.setColor(0x00000000); g.setStroke(dp(1), isDark ? 0xFF3A556E : 0xFFB7C6D6); }
            anisStationDots[i].setBackground(g);
        }
    }

    /** 1.5.52: one dot per page of six favourite cards, below the box. */
    private void rebuildStationDots(int pages, boolean anis) {
        LinearLayout row = anis ? anisStationDotsRow : stationDotsRow;
        if (row == null) return;
        row.removeAllViews();
        pages = Math.max(1, Math.min(8, pages));
        View[] arr = new View[pages];
        for (int i = 0; i < pages; i++) {
            View d = new View(this);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(5), dp(5));
            dlp.leftMargin = dp(4);
            dlp.rightMargin = dp(4);
            row.addView(d, dlp);
            arr[i] = d;
        }
        if (anis) { anisStationDots = arr; styleAnisStationDots(0); }
        else { stationDots = arr; styleStationDots(0); }
    }

    private LinearLayout.LayoutParams margins(int wDp, int hDp, int topDp, int leftDp, int rightDp, int bottomDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(wDp < 0 ? wDp : dp(wDp), hDp < 0 ? hDp : dp(hDp));
        p.setMargins(dp(leftDp), dp(topDp), dp(rightDp), dp(bottomDp));
        return p;
    }

    private FrameLayout circleIconBtn(String kind, int iconColor, int bgColor, int strokeColor, int sizeDp) {
        FrameLayout f = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setColor(bgColor);
        g.setShape(GradientDrawable.OVAL);
        g.setStroke(dp(1), strokeColor);
        f.setBackground(g);
        IconView iv = ico(kind, iconColor);
        f.addView(iv, new FrameLayout.LayoutParams(dp(sizeDp * 2 / 5), dp(sizeDp * 2 / 5), Gravity.CENTER));
        return f;
    }

    private LinearLayout sectionHeader(String iconKind, String title, String action, View.OnClickListener onAction) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (iconKind != null && !iconKind.isEmpty()) {
            IconView ic = ico(iconKind, accent());
            row.addView(ic, new LinearLayout.LayoutParams(dp(22), dp(22)));
        }
        TextView tt = tv(title, TEXT, 17, true);
        tt.setPadding(dp(8), 0, dp(6), 0);
        row.addView(tt, new LinearLayout.LayoutParams(0, -2, 1));
        if (action != null && onAction != null) {
            LinearLayout btn = basePill(34);
            btn.setPadding(dp(10), 0, dp(10), 0);
            btn.setGravity(Gravity.CENTER);
            TextView at = tv(action, TEXT, 12, true);
            btn.addView(at);
            IconView cv = ico("chevron", DIM);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(14), dp(14));
            cp.setMargins(dp(4), 0, 0, 0);
            btn.addView(cv, cp);
            btn.setOnClickListener(onAction);
            row.addView(btn, new LinearLayout.LayoutParams(-2, dp(34)));
        }
        return row;
    }

    // ---------- favorites tab (1.41: its own bottom tab like the reference) ----------
    private void buildFavorites(LinearLayout p) {
        ScrollView sv = new ScrollView(this);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(18), dp(14), dp(12));
        sv.addView(c);
        p.addView(sv, new LinearLayout.LayoutParams(-1, -1));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER);
        head.addView(ico("heart", accent()), new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView title = tv(Lang.t(this, "myFavStations"), TEXT, 20, true);
        title.setPadding(dp(8), 0, 0, 0);
        head.addView(title);
        c.addView(head, new LinearLayout.LayoutParams(-1, -2));

        TextView note = tv(Lang.t(this, "favoritesHint"), DIM, 12, false);
        note.setGravity(Gravity.CENTER);
        note.setPadding(0, dp(6), 0, dp(12));
        c.addView(note, new LinearLayout.LayoutParams(-1, -2));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        favRow = new LinearLayout(this);
        favRow.setOrientation(LinearLayout.HORIZONTAL);
        favRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        favRow.setPadding(0, dp(2), 0, dp(4));
        hs.addView(favRow, new HorizontalScrollView.LayoutParams(-2, -2));
        c.addView(hs, new LinearLayout.LayoutParams(-1, -2));
        fillFavRow();
    }

    // ---------- about tab + the schedule / links / mango screens ----------
    private void buildAbout(LinearLayout p) {
        ScrollView sv = new ScrollView(this);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(18), dp(22), dp(18), dp(20));
        sv.addView(c);
        p.addView(sv, new LinearLayout.LayoutParams(-1, -1));

        ImageView logo = new ImageView(this);
        logo.setImageResource(isDark ? R.drawable.logo_dark : R.drawable.logo_light);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        c.addView(logo, new LinearLayout.LayoutParams(dp(118), dp(118)));

        TextView name = tv("FoX FM", TEXT, 22, true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(6), 0, 0);
        c.addView(name, new LinearLayout.LayoutParams(-1, -2));

        TextView ver = tv(versionLabel(), DIM, 13, false);
        ver.setGravity(Gravity.CENTER);
        ver.setPadding(0, dp(4), 0, 0);
        c.addView(ver, new LinearLayout.LayoutParams(-1, -2));

        TextView desc = tv(Lang.t(this, "about"), DIM, 13.5f, false);
        desc.setGravity(Gravity.CENTER);
        desc.setLineSpacing(dp(3), 1f);
        desc.setPadding(dp(6), dp(14), dp(6), dp(6));
        c.addView(desc, new LinearLayout.LayoutParams(-1, -2));

        TextView sec = tv(Lang.t(this, "moreSections"), TEXT, 16, true);
        sec.setGravity(Gravity.START);
        sec.setPadding(dp(4), dp(18), dp(4), dp(8));
        c.addView(sec, new LinearLayout.LayoutParams(-1, -2));

        c.addView(subPageRow("cal", Lang.t(this, "scheduleTitle"), PAGE_SCHED), rowParams());
        c.addView(subPageRow("link", Lang.t(this, "linksTitle"), PAGE_LINKS), rowParams());
        c.addView(subPageRow("lock", Lang.t(this, "mangoTitle"), PAGE_MANGO), rowParams());

        addFollowSection(c);

        TextView cr = tv(Lang.t(this, "credit"), DIM, 12, false);
        cr.setGravity(Gravity.CENTER);
        cr.setPadding(0, dp(18), 0, 0);
        c.addView(cr);
    }

    private View subPageRow(String iconKind, String label, final int page) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(13), dp(12), dp(13));
        row.setBackground(borderBox(LINE, CARD, 1, 16));
        row.addView(ico(iconKind, accent()), new LinearLayout.LayoutParams(dp(21), dp(21)));
        TextView t = tv(label, TEXT, 15, true);
        t.setPadding(dp(10), 0, dp(6), 0);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(ico("chevron", DIM), new LinearLayout.LayoutParams(dp(16), dp(16)));
        row.setOnClickListener(v -> selectTab(page));
        return row;
    }

    /** 1.41: wraps the existing schedule / links / mango screens with a back bar. */
    private LinearLayout subContent(int page, String title, String iconKind) {
        LinearLayout root = tabPages[page];
        root.removeAllViews();
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(12), dp(14), dp(4));
        FrameLayout back = circleIconBtn("back", TEXT, CARD, LINE, 38);
        back.setOnClickListener(v -> selectTab(TAB_HOME));
        bar.addView(back, new LinearLayout.LayoutParams(dp(38), dp(38)));
        TextView t = tv(title, TEXT, 18, true);
        t.setPadding(dp(10), 0, 0, 0);
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout host = new LinearLayout(this);
        host.setOrientation(LinearLayout.VERTICAL);
        root.addView(host, new LinearLayout.LayoutParams(-1, 0, 1f));
        return host;
    }

    // ---------- quick actions: sleep timer / car mode / share ----------
    private void showSleepDialog() {
        if (svc == null) return;
        final int[] mins = {0, 15, 30, 45, 60, 90};
        String[] labels = new String[mins.length];
        labels[0] = Lang.t(this, "sleepOff");
        for (int i = 1; i < mins.length; i++) labels[i] = mins[i] + " " + Lang.t(this, "sleepMinutes");
        int checked = 0;
        long end = svc.getSleepEndAt();
        if (end > System.currentTimeMillis()) {
            long remain = (end - System.currentTimeMillis()) / 60000L;
            long bestDiff = Long.MAX_VALUE;
            for (int i = 1; i < mins.length; i++) {
                long d = Math.abs(mins[i] - remain);
                if (d < bestDiff) { bestDiff = d; checked = i; }
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(Lang.t(this, "sleepTimer"))
                .setSingleChoiceItems(labels, checked, (dlg, which) -> {
                    if (svc != null) {
                        svc.setSleepTimerMinutes(mins[which]);
                        if (mins[which] > 0) {
                            Toast.makeText(this, String.format(Locale.US, Lang.t(this, "sleepSet"), mins[which]),
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                    dlg.dismiss();
                    refreshLight();
                })
                .show();
    }

    private void openCarMode() {
        if (carDialog != null && carDialog.isShowing()) { carDialog.dismiss(); return; }
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setPadding(dp(22), dp(20), dp(22), dp(6));
        v.setBackground(new HomeBackdropDrawable(isDark));

        TextView title = tv(Lang.t(this, "carMode"), DIM, 13, true);
        title.setGravity(Gravity.CENTER);
        v.addView(title, new LinearLayout.LayoutParams(-1, -2));

        String nm = (svc != null && svc.nowName() != null) ? svc.nowName() : Channels.NAMES[0];
        carName = tv(nm, TEXT, 24, true);
        carName.setGravity(Gravity.CENTER);
        carName.setPadding(0, dp(10), 0, 0);
        v.addView(carName, new LinearLayout.LayoutParams(-1, -2));

        carState = tv("", accentStrong(), 13, true);
        carState.setGravity(Gravity.CENTER);
        carState.setPadding(0, dp(4), 0, dp(12));
        v.addView(carState, new LinearLayout.LayoutParams(-1, -2));

        NeonCircleView play = new NeonCircleView(this);
        play.setStyle(isDark ? 0xFF1C130C : 0xFFFFF4E8, 0xFF070605, ORANGE, 4.5f, ORANGE, 14f, 0.95f);
        carPlayIco = ico("play", WHITE);
        play.addView(carPlayIco, new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.CENTER));
        v.addView(play, new LinearLayout.LayoutParams(dp(154), dp(154)));
        play.setOnClickListener(x -> {
            if (svc == null) return;
            try { svc.toggle(); } catch (Throwable t) { toast("playUnavailable"); }
            refreshLight();
        });

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER);
        nav.setPadding(0, dp(14), 0, 0);
        NeonCircleView prev = new NeonCircleView(this);
        prev.setStyle(circleTop(), circleBottom(), isDark ? 0xFFC4621E : 0xFFFF8A3A, 1.8f, ORANGE, 9f, 0.35f);
        prev.addView(ico("prev", TEXT), new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        nav.addView(prev, new LinearLayout.LayoutParams(dp(94), dp(94)));
        View gap = new View(this);
        nav.addView(gap, new LinearLayout.LayoutParams(dp(36), dp(1)));
        NeonCircleView next = new NeonCircleView(this);
        next.setStyle(circleTop(), circleBottom(), isDark ? 0xFFC4621E : 0xFFFF8A3A, 1.8f, ORANGE, 9f, 0.35f);
        next.addView(ico("next", TEXT), new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        nav.addView(next, new LinearLayout.LayoutParams(dp(94), dp(94)));
        v.addView(nav, new LinearLayout.LayoutParams(-1, -2));
        prev.setOnClickListener(x -> {
            if (svc == null) return;
            try { svc.prev(); } catch (Throwable t) { toast("playUnavailable"); }
            refreshLight();
        });
        next.setOnClickListener(x -> {
            if (svc == null) return;
            try { svc.next(); } catch (Throwable t) { toast("playUnavailable"); }
            refreshLight();
        });

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(v)
                .setNegativeButton(Lang.t(this, "close"), null)
                .create();
        dlg.setOnDismissListener(d -> {
            carDialog = null; carName = null; carState = null; carPlayIco = null;
        });
        carDialog = dlg;
        dlg.show();
        refreshLight();
    }

    private void shareApp() {
        String station = (svc != null && svc.nowName() != null) ? svc.nowName() : Channels.NAMES[0];
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_SUBJECT, "FoX FM");
        i.putExtra(Intent.EXTRA_TEXT, String.format(Locale.US, Lang.t(this, "shareBody"), station));
        try {
            startActivity(Intent.createChooser(i, Lang.t(this, "share")));
        } catch (Exception ignored) { }
    }

    private void refreshSleepLabel() {
        if (sleepLabel == null) return;
        long end = svc != null ? svc.getSleepEndAt() : 0L;
        long now = System.currentTimeMillis();
        if (end > now) {
            long mins = Math.max(1, (end - now + 59999) / 60000);
            sleepLabel.setText(Lang.t(this, "sleepTimer") + " " + mins + " " + Lang.t(this, "sleepMinutes"));
        } else {
            sleepLabel.setText(Lang.t(this, "sleepTimer"));
        }
    }

    // ---------- channel rows ----------
    private void rebuildLists() {
        fillFavRow();
        if (homeList != null) fillList(homeList, null);
        fillAnisList();
        fillRadioList();
    }

    /** Horizontal «محطاتي المفضلة» cards: Fox logo for Fox audios, a music note for radio sections. */
    private void fillFavRow() {
        if (favRow == null) return;
        favRow.removeAllViews();
        Set<String> f = favs();
        Set<String> fc = favCats();
        int ch = svc != null ? svc.getChannel() : -1;
        boolean playing = svc != null && svc.isPlaying();
        int count = 0;
        for (int i = 0; i < Channels.NAMES.length; i++) {
            if (!f.contains(String.valueOf(i))) continue;
            favRow.addView(favChannelCard(i, i == ch, playing && i == ch));
            count++;
        }
        for (int c = 0; c < RADIO_SUB_KEYS.length; c++) {
            if (!fc.contains(String.valueOf(c))) continue;
            favRow.addView(favCategoryCard(c));
            count++;
        }
        if (count == 0) {
            TextView empty = tv(Lang.t(this, "favEmpty"), DIM, 12, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(12), dp(10), dp(12), dp(10));
            empty.setBackground(borderBox(LINE, CARD, 1, 16));
            favRow.addView(empty, new LinearLayout.LayoutParams(dp(250), dp(112)));
        }
    }

    private View favChannelCard(final int idx, boolean active, boolean playingNow) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(8), dp(10), dp(8), dp(8));
        card.setBackground(active ? gradientBox(ORANGE2, ORANGE, 18) : borderBox(LINE, CARD, 1, 18));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(108), dp(118));
        cp.setMargins(0, 0, dp(10), 0);
        card.setLayoutParams(cp);

        ImageView logo = new ImageView(this);
        logo.setImageResource(isDark ? R.drawable.logo_dark : R.drawable.logo_light);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        card.addView(logo, new LinearLayout.LayoutParams(dp(54), dp(54)));

        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER);
        nameRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        nameRow.setPadding(0, dp(6), 0, 0);
        TextView nm = tv(Channels.NAMES[idx], active ? (isDark ? WHITE : BLACK) : TEXT, 11, true);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nameRow.addView(nm, new LinearLayout.LayoutParams(0, -2, 1));
        IconView heart = ico("heart", active ? (isDark ? WHITE : BLACK) : accent());
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(16), dp(16));
        hp.setMargins(dp(4), 0, 0, 0);
        nameRow.addView(heart, hp);
        heart.setOnClickListener(v -> toggleFav(idx));
        card.addView(nameRow, new LinearLayout.LayoutParams(-1, -2));

        card.setOnClickListener(v -> {
            playFoxChannel(idx);
        });
        return card;
    }

    private View favCategoryCard(final int cat) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(8), dp(10), dp(8), dp(8));
        card.setBackground(borderBox(LINE, CARD, 1, 18));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(108), dp(118));
        cp.setMargins(0, 0, dp(10), 0);
        card.setLayoutParams(cp);

        IconView note = ico("note", accent());
        card.addView(note, new LinearLayout.LayoutParams(dp(46), dp(46)));

        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER);
        nameRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        nameRow.setPadding(0, dp(10), 0, 0);
        TextView nm = tv(Lang.t(this, RADIO_SUB_KEYS[cat]), TEXT, 11, true);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nameRow.addView(nm, new LinearLayout.LayoutParams(0, -2, 1));
        IconView heart = ico("heart", accent());
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(16), dp(16));
        hp.setMargins(dp(4), 0, 0, 0);
        nameRow.addView(heart, hp);
        heart.setOnClickListener(v -> toggleFavCat(cat));
        card.addView(nameRow, new LinearLayout.LayoutParams(-1, -2));

        card.setOnClickListener(v -> {
            radioSub = cat;
            selectTab(TAB_RADIO);
            styleRadioSubs();
            fillRadioList();
        });
        return card;
    }

    private GradientDrawable gradientBox(int from, int to, int radDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{from, to});
        g.setCornerRadius(dp(radDp));
        return g;
    }

    /** «عرض الكل» of the favorites section: every favorite (Fox audios + radio sections) in one dialog. */
    private void showFavoritesDialog() {
        Set<String> f = favs();
        Set<String> fc = favCats();
        if (f.isEmpty() && fc.isEmpty()) {
            Toast.makeText(this, Lang.t(this, "favEmpty"), Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(8), dp(16), dp(4));
        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(Lang.t(this, "favAllTitle"))
                .setView(sv)
                .setPositiveButton(Lang.t(this, "close"), null);
        final AlertDialog[] holder = new AlertDialog[1];
        for (int i = 0; i < Channels.NAMES.length; i++) {
            if (!f.contains(String.valueOf(i))) continue;
            final int idx = i;
            LinearLayout row = basePill(50);
            TextView nm = tv(Channels.NAMES[idx], TEXT, 14, true);
            nm.setPadding(dp(6), 0, 0, 0);
            row.addView(nm, new LinearLayout.LayoutParams(0, -2, 1));
            TextView act = actionLabel(Lang.isEn(this) ? "Play" : "تشغيل");
            act.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                playFoxChannel(idx);
            });
            row.addView(act);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, dp(4), 0, dp(4));
            col.addView(row, lp);
        }
        for (int c = 0; c < RADIO_SUB_KEYS.length; c++) {
            if (!fc.contains(String.valueOf(c))) continue;
            final int cat = c;
            LinearLayout row = basePill(50);
            TextView nm = tv(Lang.t(this, RADIO_SUB_KEYS[cat]), TEXT, 14, true);
            nm.setPadding(dp(6), 0, 0, 0);
            row.addView(nm, new LinearLayout.LayoutParams(0, -2, 1));
            TextView act = actionLabel(Lang.isEn(this) ? "Open" : "فتح");
            act.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                radioSub = cat;
                selectTab(TAB_RADIO);
                styleRadioSubs();
                fillRadioList();
            });
            row.addView(act);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, dp(4), 0, dp(4));
            col.addView(row, lp);
        }
        holder[0] = b.create();
        holder[0].show();
    }

    private void fillList(LinearLayout list, Set<String> only) {
        if (list == null) return;
        list.removeAllViews();
        int ch = svc != null ? svc.getChannel() : -1;
        boolean playing = svc != null && svc.isPlaying();
        Set<String> f = favs();
        for (int i = 0; i < Channels.NAMES.length; i++) {
            if (only != null && !only.contains(String.valueOf(i))) continue;
            list.addView(channelRow(i, i == ch, playing && i == ch, f.contains(String.valueOf(i))),
                    rowParams());
        }
        if (only != null && list.getChildCount() == 0) {
            TextView e = tv(Lang.t(this, "noFavs"), DIM, 14, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, dp(30), 0, dp(30));
            list.addView(e, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private LinearLayout.LayoutParams rowParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, 0, 0, dp(10));
        return p;
    }

    private String channelSubtitle(int idx) {
        String n = Channels.NAMES[idx];
        if (n.startsWith("FoX FM Live")) return Lang.t(this, "secLive");
        if (n.contains("StarzPlay")) return Lang.t(this, "secStarz");
        if (n.contains("Shasha")) return Lang.t(this, "secShasha");
        if (n.contains("Thmanyah")) return Lang.t(this, "secThmanyah");
        if (n.contains("Shahid")) return Lang.t(this, "secShahid");
        if (n.contains("Alkass")) return Lang.t(this, "secAlkass");
        if (n.contains("Xtra")) return Lang.t(this, "secXtra");
        if (n.contains(" EN ")) return Lang.t(this, "secEn");
        if (n.contains(" FR ")) return Lang.t(this, "secFr");
        return Lang.t(this, "secFoX");
    }

    private View channelRow(final int idx, boolean active, boolean playingNow, boolean isFav) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(12), dp(10), dp(10), dp(10));
        wrap.setBackground(active ? gradientBox(ORANGE2, ORANGE, 18) : borderBox(LINE, CARD, 1, 18));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setGravity(Gravity.CENTER_VERTICAL);
        wrap.addView(row, new LinearLayout.LayoutParams(-1, -2));

        WaveView mini = new WaveView(this);
        mini.setBars(5);
        mini.setColor(active ? WHITE : accent());
        mini.setRunning(playingNow);
        row.addView(mini, new LinearLayout.LayoutParams(dp(26), dp(26)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), 0, dp(6), 0);
        TextView name = tv(Channels.NAMES[idx], active ? BLACK : TEXT, 16, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(name, new LinearLayout.LayoutParams(-1, -2));
        // 1.5.36: the small subtitle line under the audio name was removed.
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));

        IconView heart = ico(isFav ? "heart" : "heart_o", active ? (isDark ? WHITE : BLACK) : (isFav ? accent() : DIM));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(24), dp(24));
        hp.setMargins(0, 0, dp(8), 0);
        row.addView(heart, hp);
        heart.setOnClickListener(v -> toggleFav(idx));

        FrameLayout play = new FrameLayout(this);
        GradientDrawable pgd = new GradientDrawable();
        pgd.setShape(GradientDrawable.OVAL);
        if (active) {
            pgd.setColor(WHITE);
        } else {
            pgd.setColor(CARD);
            pgd.setStroke(dp(2), ORANGE);
        }
        play.setBackground(pgd);
        IconView pi = ico(active && playingNow ? "pause" : "play", active ? BLACK : accent());
        play.addView(pi, new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
        row.addView(play, new LinearLayout.LayoutParams(dp(40), dp(40)));

        if (active) {
            WaveView under = new WaveView(this);
            under.setBars(28);
            under.setColor(WHITE);
            under.setRunning(playingNow);
            LinearLayout.LayoutParams up = new LinearLayout.LayoutParams(-1, dp(24));
            up.setMargins(0, dp(8), 0, 0);
            wrap.addView(under, up);
        }

        wrap.setOnClickListener(v -> {
            playFoxChannel(idx);
        });
        return wrap;
    }

    // ---------- stations tab (categories, separate from Fox FM's 33) ----------
    private LinearLayout radioList;
    private int radioSub; // index into RadioCatalog.CATEGORY_IDS
    private TextView[] subBtns;
    private static final String[] RADIO_SUB_KEYS = {
            "catQuran", "catNasheed", "catNews", "catSport", "catMusic", "catGeneral", "catCulture", "catEnglish"};

    private EditText radioSearch;
    private String radioQuery = "";

    private void buildRadios(LinearLayout p) {
        p.setBackground(new HomeBackdropDrawable(isDark));
        ScrollView sv = new ScrollView(this);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(16), dp(14), dp(10));
        sv.addView(c);
        radioRefresh = wrapRefresh(sv, () -> {
            fillRadioList();
            catalog.forceRefresh(() -> {
                if (isDestroyed()) return;
                if (radioRefresh != null) radioRefresh.finishRefresh();
                fillRadioList();
            });
        });
        p.addView(radioRefresh, new LinearLayout.LayoutParams(-1, -1));

        final EditText rs = new EditText(this);
        rs.setHint(Lang.isEn(this) ? "Search station..." : "ابحث عن إذاعة...");
        rs.setSingleLine(true);
        rs.setTextColor(TEXT);
        rs.setHintTextColor(DIM);
        rs.setTextSize(14f);
        rs.setBackground(borderBox(LINE, CARD, 1, 14));
        rs.setPadding(dp(14), dp(10), dp(14), dp(10));
        radioSearch = rs;
        rs.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a1, int a2, int a3, int a4) { }
            public void onTextChanged(CharSequence a1, int a2, int a3, int a4) { }
            public void afterTextChanged(android.text.Editable e) {
                radioQuery = e == null ? "" : e.toString().trim();
                fillRadioList();
            }
        });
        LinearLayout.LayoutParams rslp = new LinearLayout.LayoutParams(-1, -2);
        rslp.setMargins(0, dp(8), 0, dp(6));
        c.addView(rs, rslp);
        // inner category tabs, horizontally scrollable
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setFillViewport(false);
        hs.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout subs = new LinearLayout(this);
        subs.setOrientation(LinearLayout.HORIZONTAL);
        subs.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        subs.setPadding(0, dp(8), 0, dp(6));
        subBtns = new TextView[RADIO_SUB_KEYS.length];
        for (int k = 0; k < RADIO_SUB_KEYS.length; k++) {
            final int cat = k;
            TextView b = tv(Lang.t(this, RADIO_SUB_KEYS[k]), TEXT, 14, true);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            b.setPadding(dp(16), 0, dp(16), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(38));
            lp.setMargins(0, 0, dp(8), 0);
            subs.addView(b, lp);
            subBtns[k] = b;
            b.setOnClickListener(v -> { radioSub = cat; styleRadioSubs(); fillRadioList(); });
            // long-press a section (قسم) to add/remove it in «محطاتي المفضلة»
            b.setOnLongClickListener(v -> { toggleFavCat(cat); return true; });
        }
        hs.addView(subs, new android.widget.HorizontalScrollView.LayoutParams(-2, -2));
        c.addView(hs, new LinearLayout.LayoutParams(-1, -2));

        radioList = new LinearLayout(this);
        radioList.setOrientation(LinearLayout.VERTICAL);
        radioList.setPadding(0, dp(6), 0, 0);
        c.addView(radioList, new LinearLayout.LayoutParams(-1, -2));
        styleRadioSubs();
        fillRadioList();
    }

    private void styleRadioSubs() {
        if (subBtns == null) return;
        for (int k = 0; k < subBtns.length; k++) {
            boolean on = k == radioSub;
            subBtns[k].setBackground(on ? box(ORANGE, 19) : borderBox(LINE, CARD, 1, 19));
            subBtns[k].setTextColor(on ? WHITE : TEXT);
            // 1.6.16: station count beside each section, computed from catalog.json
            String label = Lang.t(this, RADIO_SUB_KEYS[k]);
            int count = catalog == null ? 0 : catalog.current().category(k).size();
            subBtns[k].setText(count > 0 ? label + " · " + count : label);
        }
    }

    private void fillRadioList() {
        if (radioList == null) return;
        styleRadioSubs(); // 1.6.16: keep the section station counts current
        radioList.removeAllViews();
        boolean playing = svc != null && svc.isPlaying();
        java.util.List<RadioCatalog.Entry> visible;
        String rq = radioQuery == null ? "" : radioQuery.toLowerCase(java.util.Locale.ROOT);
        if (!rq.isEmpty()) {
            visible = new java.util.ArrayList<>();
            for (RadioCatalog.Entry re : catalog.current().entries) {
                String nm = (re.displayName(true) + " " + re.displayName(false)).toLowerCase(java.util.Locale.ROOT);
                if (nm.contains(rq)) visible.add(re);
            }
        } else {
            visible = catalog.current().category(radioSub);
        }
        for (RadioCatalog.Entry station : visible) {
            boolean act = svc != null && svc.isRadioPlaying(station.id);
            radioList.addView(radioRow(station, act, act && playing), rowParams());
        }
        if (visible.isEmpty()) radioList.addView(tv(Lang.isEn(this) ? "No stations in this category" : "لا توجد إذاعات في هذا القسم", DIM, 13, false), rowParams());
    }

    private View radioRow(RadioCatalog.Entry station, boolean active, boolean playingNow) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(12), dp(14), dp(12));
        if (active) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{ORANGE2, ORANGE});
            g.setCornerRadius(dp(16));
            wrap.setBackground(g);
        } else {
            wrap.setBackground(borderBox(LINE, CARD, 1, 16));
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setGravity(Gravity.CENTER_VERTICAL);
        wrap.addView(row, new LinearLayout.LayoutParams(-1, -2));

        WaveView mini = new WaveView(this);
        mini.setBars(5);
        mini.setColor(active ? WHITE : accent());
        mini.setRunning(playingNow);
        row.addView(mini, new LinearLayout.LayoutParams(dp(26), dp(26)));

        TextView name = tv(station.displayName(Lang.isEn(this)), active ? BLACK : TEXT, 15, true);
        name.setPadding(dp(12), 0, dp(12), 0);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));

        FrameLayout play = new FrameLayout(this);
        GradientDrawable pgd = new GradientDrawable();
        pgd.setShape(GradientDrawable.OVAL);
        if (active) {
            pgd.setColor(WHITE);
        } else {
            pgd.setColor(CARD);
            pgd.setStroke(dp(1), ORANGE);
        }
        play.setBackground(pgd);
        IconView pi = ico(!station.stream ? "link" : active && playingNow ? "pause" : "play", active ? BLACK : accent());
        play.addView(pi, new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
        row.addView(play, new LinearLayout.LayoutParams(dp(38), dp(38)));

        if (active) {
            WaveView under = new WaveView(this);
            under.setBars(28);
            under.setColor(WHITE);
            under.setRunning(playingNow);
            LinearLayout.LayoutParams up = new LinearLayout.LayoutParams(-1, dp(26));
            up.setMargins(0, dp(8), 0, 0);
            wrap.addView(under, up);
        }

        wrap.setOnClickListener(v -> {
            if (!station.stream) {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(station.urls.get(0)))); }
                catch (android.content.ActivityNotFoundException e) {
                    Toast.makeText(this, Lang.t(this, "mangoNoBrowser"), Toast.LENGTH_SHORT).show();
                }
            } else if (svc != null) {
                // 1.40: any playback failure becomes a message instead of closing the app.
                try { svc.playRadio(station); }
                catch (Throwable t) { toast("radioError"); }
                refreshAll();
            }
        });
        return wrap;
    }

    // ---------- links tab (1.5.05: redesigned after the reference screens) ----------
    private LinksExport.Content linksContent() {
        String n = prefs().getString("links_content_name", LinksExport.Content.BOTH.name());
        try { return LinksExport.Content.valueOf(n); } catch (Exception e) { return LinksExport.Content.BOTH; }
    }

    private int linksProc() {
        return prefs().getInt("links_proc", LinksExport.PROC_ALL) == LinksExport.PROC_ALI
                ? LinksExport.PROC_ALI : LinksExport.PROC_ALL;
    }

    private void buildLinks(LinearLayout p) {
        linkHost = p;
        p.setBackground(new HomeBackdropDrawable(isDark));
        p.removeAllViews();
        ScrollView sv = new ScrollView(this);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        c.setPadding(dp(14), dp(14), dp(14), dp(18));
        sv.addView(c, new ScrollView.LayoutParams(-1, -2));
        linksRefresh = wrapRefresh(sv, () -> {
            rebuildLinksPage();
            finishRefreshSoon(linksRefresh, 350);
        });
        p.addView(linksRefresh, new LinearLayout.LayoutParams(-1, -1));

        // ---- top bar (1.5.06: title only — the token key and the day/night button were removed) ----
        LinearLayout titlePill = new LinearLayout(this);
        titlePill.setBackground(borderBox(LINE, CARD, 1, 18));
        titlePill.setGravity(Gravity.CENTER);
        titlePill.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        TextView tt = tv(Lang.t(this, "linksBarTitle"), TEXT, 16, true);
        tt.setGravity(Gravity.CENTER);
        titlePill.addView(tt);
        c.addView(titlePill, new LinearLayout.LayoutParams(-1, dp(48)));


        final LinksExport.Content sel = linksContent();

        // ---- card: file content ----
        LinearLayout cc = linksCardBox();
        cc.addView(linksCardTitle(Lang.t(this, "linksFileContent")));
        LinksExport.Content[] contents = LinksExport.Content.values();
        String[] contentLabels = {Lang.t(this, "linksFoXOnly"), Lang.t(this, "linksAnisOnly"), Lang.t(this, "linksBoth")};
        for (int i = 0; i < contents.length; i++) {
            final LinksExport.Content cv = contents[i];
            View row = linksOptionRow(contentLabels[i], cv == sel, accent(), () -> {
                prefs().edit().putString("links_content_name", cv.name()).apply();
                rebuildLinksPage();
            });
            cc.addView(row, linksRowParams(i == 0 ? 12 : 8));
        }
        c.addView(cc, linksBlockParams(14));

        // ---- card: processor type (Anis links only) ----
        if (sel != LinksExport.Content.FOX) {
            LinearLayout pc = linksCardBox();
            pc.addView(linksCardTitle(Lang.t(this, "linksProcessorTitle")));
            TextView note = tv(Lang.t(this, "linksProcessorNote"), DIM, 12.5f, false);
            note.setGravity(Gravity.CENTER);
            note.setPadding(0, dp(4), 0, dp(2));
            pc.addView(note, new LinearLayout.LayoutParams(-1, -2));
            final int proc = linksProc();
            View pAll = linksOptionRow(Lang.t(this, "linksProcAll"), proc == LinksExport.PROC_ALL, accent(), () -> {
                prefs().edit().putInt("links_proc", LinksExport.PROC_ALL).apply();
                rebuildLinksPage();
            });
            View pAli = linksOptionRow(Lang.t(this, "linksProcAli"), proc == LinksExport.PROC_ALI, accent(), () -> {
                prefs().edit().putInt("links_proc", LinksExport.PROC_ALI).apply();
                rebuildLinksPage();
            });
            pc.addView(pAll, linksRowParams(12));
            pc.addView(pAli, linksRowParams(8));
            c.addView(pc, linksBlockParams(12));
        }

        // ---- colored 2x3 grid: download buttons ----
        LinksExport.Format[] formats = LinksExport.Format.values();
        int[] col1 = {0xFFFF8A2B, 0xFFFF7A18, 0xFF39B45C, 0xFF3D7BFF, 0xFF1FA99B, 0xFF9B4DFF};
        int[] col2 = {0xFFE0600A, 0xFFD45600, 0xFF1F8F3E, 0xFF2158D8, 0xFF0E7C72, 0xFF6B2BD6};
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        for (int r = 0; r < 3; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            for (int col = 0; col < 2; col++) {
                int k = r * 2 + col;
                final LinksExport.Format f = formats[k];
                LinearLayout btn = linksFormatButton(f.name(), col1[k], col2[k], () -> beginLinksExport(f));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(58), 1f);
                if (col == 0) blp.setMargins(0, 0, dp(5), 0); else blp.setMargins(dp(5), 0, 0, 0);
                row.addView(btn, blp);
            }
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            if (r > 0) rlp.setMargins(0, dp(10), 0, 0);
            grid.addView(row, rlp);
        }
        c.addView(grid, linksBlockParams(16));

        TextView note2 = tv(Lang.t(this, "linksExportNote"), DIM, 12, false);
        note2.setGravity(Gravity.CENTER);
        note2.setPadding(0, dp(12), 0, 0);
        c.addView(note2, new LinearLayout.LayoutParams(-1, -2));
    }

    private void rebuildLinksPage() {
        if (linkHost != null) buildLinks(linkHost);
    }

    private LinearLayout linksCardBox() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(borderBox(LINE, CARD, 1, 22));
        card.setPadding(dp(14), dp(14), dp(14), dp(16));
        return card;
    }

    private TextView linksCardTitle(String text) {
        TextView t = tv(text, TEXT, 19, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 0, 0, dp(2));
        return t;
    }

    private LinearLayout.LayoutParams linksBlockParams(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(topDp), 0, 0);
        return lp;
    }

    private LinearLayout.LayoutParams linksRowParams(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(56));
        lp.setMargins(0, dp(topDp), 0, 0);
        return lp;
    }

    private View radioDot(boolean on, int onColor) {
        FrameLayout f = new FrameLayout(this);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(0x00000000);
        ring.setStroke(dp(2), on ? onColor : DIM);
        f.setBackground(ring);
        if (on) {
            View dot = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(onColor);
            dot.setBackground(g);
            f.addView(dot, new FrameLayout.LayoutParams(dp(12), dp(12), Gravity.CENTER));
        }
        return f;
    }

    private View linksOptionRow(String label, boolean selected, int onColor, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setBackground(borderBox(selected ? onColor : LINE,
                selected ? (isDark ? 0xFF161C28 : 0xFFFDF1E3) : CARD, selected ? 2 : 1, 16));
        row.setPadding(dp(14), 0, dp(14), 0);
        row.setClickable(true);
        row.setFocusable(true);
        TextView t = tv(label, TEXT, 15.5f, true);
        t.setGravity(Gravity.CENTER);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(radioDot(selected, onColor), new LinearLayout.LayoutParams(dp(24), dp(24)));
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private LinearLayout linksFormatButton(String label, int from, int to, Runnable onClick) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.HORIZONTAL);
        b.setGravity(Gravity.CENTER);
        b.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        b.setBackground(gradientBox(from, to, 16));
        b.setClickable(true);
        b.setFocusable(true);
        TextView t = tv(label, WHITE, 16, true);
        b.addView(t);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(18), dp(18));
        ilp.setMargins(dp(6), 0, 0, 0);
        b.addView(ico("download", WHITE), ilp);
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    /** 1.5.05: builds the selected list with the listener's own tokens and opens the save dialog. */
    private void beginLinksExport(LinksExport.Format format) {
        LinksExport.Content content = linksContent();
        int proc = linksProc();
        boolean anisMissing = false, foxMissing = false;
        try {
            if (content == LinksExport.Content.ANIS || content == LinksExport.Content.BOTH)
                anisMissing = !anisHasToken();
            if (content == LinksExport.Content.FOX || content == LinksExport.Content.BOTH)
                foxMissing = !foxHasToken();
        } catch (Throwable t) { logCrash(t); }
        if (anisMissing) {
            toast("linksNeedAnisToken");
            try { showTokenDialog(BRAND_ANIS); } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); }
            return;
        }
        if (foxMissing) {
            toast("linksNeedFoXToken");
            try { showTokenDialog(BRAND_FOX); } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); }
            return;
        }
        try {
            LinksExport.entries(content, session.access.grant(), anisSession.access.grant(), proc);
        } catch (Throwable e) {
            logCrash(e);
            toast("saveFailed");
            return;
        }
        if (pendingLinksFormat != null || pendingFormat != null) return;
        pendingLinksContent = content;
        pendingLinksFormat = format;
        pendingLinksProc = proc;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setType(format.mime);
        intent.putExtra(Intent.EXTRA_TITLE, LinksExport.fileName(content, format));
        try { startActivityForResult(intent, EXPORT_DOCUMENT); }
        catch (android.content.ActivityNotFoundException e) {
            pendingLinksFormat = null;
            pendingLinksContent = null;
            toast("saveFailed");
        }
    }

    private TextView actionLabel(String text) {
        // 1.43: light orange gradient matching the MetaMango login button.
        TextView btn = tv(text, WHITE, 13, true);
        btn.setPadding(dp(12), dp(6), dp(12), dp(6));
        btn.setMinHeight(dp(40));
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(gradientBox(ORANGE, ORANGE_LIGHT, 12));
        return btn;
    }

    private void beginExport(FoxAccess.Format format) {
        try {
            if (!foxHasToken()) {
                try { showTokenDialog(); } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); }
                return;
            }
            if (pendingFormat != null) return;
            pendingFormat = format;
            pendingRevision = session.access.revision();
        } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); return; }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setType(format.mime);
        intent.putExtra(Intent.EXTRA_TITLE, "FoXFM." + format.extension);
        try { startActivityForResult(intent, EXPORT_DOCUMENT); }
        catch (android.content.ActivityNotFoundException e) {
            pendingFormat = null;
            toast("saveFailed");
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (pendingFormat != null) {
            out.putString("pendingFormat", pendingFormat.name());
            out.putInt("pendingRevision", pendingRevision);
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != EXPORT_DOCUMENT) return;
        LinksExport.Format lf = pendingLinksFormat;
        LinksExport.Content lc = pendingLinksContent;
        int lp = pendingLinksProc;
        pendingLinksFormat = null;
        pendingLinksContent = null;
        FoxAccess.Format format = pendingFormat;
        pendingFormat = null;
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
            if (out == null) throw new IOException("No output stream");
            if (lf != null) {
                out.write(LinksExport.build(lc, lf, session.access.grant(), anisSession.access.grant(), lp));
            } else {
                out.write(FoxAccess.export(session.access.grant(), format));
            }
            toast("saveDone");
        } catch (IOException | RuntimeException e) { toast("saveFailed"); }
    }

    private TextView sectTitle(String s) {
        TextView t = tv(s, TEXT, 16, true);
        t.setPadding(dp(4), dp(8), dp(4), dp(8));
        return t;
    }

    private View linkRow(final int idx) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        wrap.setPadding(dp(14), dp(10), dp(14), dp(10));
        wrap.setBackground(borderBox(LINE, CARD, 1, 16));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        // all links get the same look, no «معطلة» tag (Ayman, 15 Dec)
        TextView name = tv(Channels.NAMES[idx], TEXT, 15, true);
        name.setSingleLine(true);
        col.addView(name);
        // the listener's token stays hidden on screen; copy still gets the full link
        TextView url = tv(Lang.t(this, "protectedLink"), DIM, 11, false);
        url.setSingleLine(true);
        col.addView(url);
        wrap.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        TextView cp = actionLabel(Lang.t(this, "copy"));
        wrap.addView(cp);
        cp.setOnClickListener(v -> {
            try {
                FoxAccess.Grant grant = session.access.grant();
                if (grant == null) { showTokenDialog(); return; }
                String target = grant.shareable(idx);
                if (target == null) return;
                ClipboardManager cm = getSystemService(ClipboardManager.class);
                ClipData clip = ClipData.newPlainText(Channels.NAMES[idx], target);
                if (Build.VERSION.SDK_INT >= 24) {
                    PersistableBundle extras = new PersistableBundle();
                    extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
                    clip.getDescription().setExtras(extras);
                }
                cm.setPrimaryClip(clip);
                toast("copied");
            } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); }
        });
        return wrap;
    }

    // ---------- other tabs ----------
    // ---------- schedule tab (live-feed.net TV guide, logos, channels, device time) ----------
    // 1.5.37: schedule cards follow the theme — light cards in day mode, dark cards at night.
    private int schedCard() { return isDark ? 0xFF141210 : 0xFFFFFDF8; }
    private int schedCard2() { return isDark ? 0xFF1C1712 : 0xFFFDF6EC; }
    private int schedLine() { return isDark ? 0xFF5A3A22 : 0xFFFFB880; }
    private int schedText() { return isDark ? 0xFFF5F6FA : 0xFF241C14; }
    private int schedDim() { return isDark ? 0xFFC9B8A6 : 0xFF6B6258; }
    private static final int SCHED_TIME = 0xFFFF9A2E,
            SCHED_BLUE = 0xFF6DB8FF, SCHED_BLUE_BG = 0xFF2563EB;

    private static final class SchChannel {
        String name = "", commentator = "", coverage = "", logo = "", sat = "", tunings = "";
        boolean online, local, limited;
    }

    private java.util.Map<String, String> channelNameByLogo;
    private static String logoPathKey(String u) {
        if (u == null) return "";
        String v = u.trim();
        int q = v.indexOf('?'); if (q >= 0) v = v.substring(0, q);
        int i = v.indexOf("/static/"); if (i >= 0) v = v.substring(i);
        return v;
    }
    private String channelNameForLogo(String logo) {
        if (logo == null || logo.trim().isEmpty()) return "";
        try {
            if (channelNameByLogo == null) {
                channelNameByLogo = new java.util.HashMap<>();
                java.io.InputStream in = getAssets().open("channel_names.json");
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                byte[] b = new byte[8192]; int n;
                while ((n = in.read(b)) >= 0) bo.write(b, 0, n);
                in.close();
                org.json.JSONObject root = new org.json.JSONObject(bo.toString("UTF-8"));
                java.util.Iterator<String> it = root.keys();
                while (it.hasNext()) {
                    org.json.JSONObject e = root.optJSONObject(it.next());
                    if (e == null) continue;
                    String nm = e.optString("n", "").trim();
                    String li = e.optString("i", "").trim();
                    if (!nm.isEmpty() && !li.isEmpty()) channelNameByLogo.put(logoPathKey(li), nm);
                }
            }
            String hit = channelNameByLogo.get(logoPathKey(logo));
            return hit == null ? "" : hit;
        } catch (Throwable ignored) { return ""; }
    }

    private LinearLayout schedList;
    private TextView schedHint;
    private String scheduleDate;
    private final Set<String> collapsedLeagues = new HashSet<>();
    // 1.49: Sat Air-style match schedule state
    private String schedDay = "";
    private int schedWeekOffset = 0;
    private boolean schedLiveOnly = false;
    private String schedSearch = "";
    // 1.5.01: league filter chip of the match schedule (leagueKey, "" = all competitions)
    private String schedLeagueFilter = "";
    private final Set<String> hiddenLeagues = new HashSet<>();
    private LinearLayout schedControls;
    private LinearLayout schedMatchesHost;
    // 1.42: EPG (beIN guide per channel, times in the device timezone)
    private LinearLayout epgHost;
    private TextView epgMatchesBtn, epgGuideBtn;
    private int epgDayOffset;
    private String epgDay = "";
    private String epgToday = "";
    private String epgChannel = "";
    // 1.45: EPG filters — league
    private String epgTypeFilter = "";
    private String epgLeagueFilter = "";
    // 1.48: small «مباشر» toggle in the EPG filter bar — only the programmes airing right now
    // (the selected channel's guide only; separate from the live-events «مباشر» filter in 1.49)
    private boolean epgLiveOnly = false;
    // 1.49: «الأحداث المباشرة» — the chosen day's live matches/events (true live only),
    // with its own «مباشر» filter for the events airing right now
    private boolean epgLiveEvents = false;
    private boolean eventsLiveOnly = false;

    private static class SatairRootHandler implements androidx.webkit.WebViewAssetLoader.PathHandler {
        private final android.content.Context ctx;
        SatairRootHandler(android.content.Context c) { ctx = c; }
        @Override
        public android.webkit.WebResourceResponse handle(String path) {
            try {
                if (path == null) return null;
                while (path.startsWith("/")) path = path.substring(1);
                if (path.isEmpty()) path = "index.html";
                java.io.InputStream is = ctx.getAssets().open("satair_web/" + path);
                String m = "application/octet-stream";
                if (path.endsWith(".html")) m = "text/html";
                else if (path.endsWith(".js")) m = "application/javascript";
                else if (path.endsWith(".css")) m = "text/css";
                else if (path.endsWith(".json")) m = "application/json";
                else if (path.endsWith(".png")) m = "image/png";
                else if (path.endsWith(".jpg") || path.endsWith(".jpeg")) m = "image/jpeg";
                else if (path.endsWith(".svg")) m = "image/svg+xml";
                else if (path.endsWith(".woff2")) m = "font/woff2";
                else if (path.endsWith(".woff")) m = "font/woff";
                return new android.webkit.WebResourceResponse(m, "UTF-8", is);
            } catch (Throwable t) {
                return null;
            }
        }
    }

    private boolean schedWebMode = false;
    private android.webkit.WebView schedWebView = null;
    private LinearLayout schedWebHost = null;
    private LinearLayout schedNativeHost = null;

    private void buildSchedule(LinearLayout p) {
        // API 23: default to the native schedule; old stock WebViews cannot run the bundled React bundle.
        schedWebMode = Build.VERSION.SDK_INT >= 24;
        p.setBackground(new HomeBackdropDrawable(isDark));
        p.removeAllViews();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        p.addView(root, new LinearLayout.LayoutParams(-1, -1));
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER);
        head.setPadding(0, dp(10), 0, dp(4));
        IconView hi = ico("cal", accent());
        head.addView(hi, new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView ht = tv(Lang.t(this, "scheduleTitle"), TEXT, 20, true);
        ht.setPadding(dp(8), 0, 0, 0);
        head.addView(ht);
        root.addView(head, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeRow.setBackground(borderBox(LINE, CARD, 1, 22));
        modeRow.setPadding(dp(4), dp(4), dp(4), dp(4));
        LinearLayout.LayoutParams mrp = new LinearLayout.LayoutParams(-1, -2);
        mrp.setMargins(dp(14), dp(2), dp(14), dp(4));
        root.addView(modeRow, mrp);
        epgMatchesBtn = tv(Lang.t(this, "epgMatches"), DIM, 13.5f, true);
        epgGuideBtn = tv(Lang.t(this, "epgGuide"), DIM, 13.5f, true);
        epgMatchesBtn.setGravity(Gravity.CENTER);
        epgGuideBtn.setGravity(Gravity.CENTER);
        epgMatchesBtn.setPadding(dp(8), dp(9), dp(8), dp(9));
        epgGuideBtn.setPadding(dp(8), dp(9), dp(8), dp(9));
        modeRow.addView(epgMatchesBtn, new LinearLayout.LayoutParams(0, -2, 1));
        modeRow.addView(epgGuideBtn, new LinearLayout.LayoutParams(0, -2, 1));
        epgMatchesBtn.setOnClickListener(v -> setScheduleMode(false));
        epgGuideBtn.setOnClickListener(v -> setScheduleMode(true));
        LinearLayout host = new LinearLayout(this);
        host.setOrientation(LinearLayout.VERTICAL);
        root.addView(host, new LinearLayout.LayoutParams(-1, 0, 1f));
        schedWebMode = Build.VERSION.SDK_INT >= 24;
        schedWebHost = new LinearLayout(this);
        schedWebHost.setOrientation(LinearLayout.VERTICAL);
        host.addView(schedWebHost, new LinearLayout.LayoutParams(-1, -1));
        try {
            android.webkit.WebView wv = new android.webkit.WebView(this);
            android.webkit.WebSettings ws = wv.getSettings();
            ws.setJavaScriptEnabled(true);
            ws.setDomStorageEnabled(true);
            ws.setDatabaseEnabled(true);
            // 1.6.16 security: the guide page needs no local file/content access.
            ws.setAllowFileAccess(false);
            ws.setAllowContentAccess(false);
            ws.setLoadWithOverviewMode(true);
            ws.setUseWideViewPort(true);
            ws.setMediaPlaybackRequiresUserGesture(false);
            wv.setBackgroundColor(isDark ? 0xFF0B0B0F : 0xFFFFF6EC);
            final androidx.webkit.WebViewAssetLoader loader = new androidx.webkit.WebViewAssetLoader.Builder()
                    .addPathHandler("/", new SatairRootHandler(this))
                    .build();
            wv.setWebViewClient(new android.webkit.WebViewClient() {
                @Override
                public android.webkit.WebResourceResponse shouldInterceptRequest(android.webkit.WebView view, android.webkit.WebResourceRequest request) {
                    android.webkit.WebResourceResponse rr = loader.shouldInterceptRequest(request.getUrl());
                    if (rr != null) return rr;
                    return super.shouldInterceptRequest(view, request);
                }
                @Override
                public boolean shouldOverrideUrlLoading(android.webkit.WebView view, android.webkit.WebResourceRequest request) {
                    try {
                        Uri u = request.getUrl();
                        String host = u == null || u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.US);
                        boolean ok = host.equals("appassets.androidplatform.net") || host.equals("r2.dev") || host.endsWith(".r2.dev");
                        return !ok;
                    } catch (Throwable t) { return true; }
                }
                @Override
                public void onPageFinished(android.webkit.WebView view, String url) {
                    String want = isDark ? "dark" : "light";
                    String wantLang = Lang.isEn(MainActivity.this) ? "en" : "ar";
                    view.evaluateJavascript("(function(){try{var t='" + want + "';var l='" + wantLang + "';var c=false;if(localStorage.getItem('theme')!==t){localStorage.setItem('theme',t);c=true;}if(localStorage.getItem('lang')!==l){localStorage.setItem('lang',l);c=true;}if(c){location.reload();}}catch(e){}})()", null);
                }
            });
            wv.loadUrl("https://appassets.androidplatform.net/");
            schedWebHost.addView(wv, new LinearLayout.LayoutParams(-1, -1));
            schedWebView = wv;
        } catch (Throwable t) {
            schedWebMode = false;
        }
        schedNativeHost = new LinearLayout(this);
        schedNativeHost.setOrientation(LinearLayout.VERTICAL);
        host.addView(schedNativeHost, new LinearLayout.LayoutParams(-1, -1));
        schedNativeHost.setVisibility(View.GONE);
        buildScheduleNative(schedNativeHost);
        head.setOnLongClickListener(v -> {
            boolean toWeb = schedNativeHost.getVisibility() == View.VISIBLE;
            schedNativeHost.setVisibility(toWeb ? View.GONE : View.VISIBLE);
            schedWebHost.setVisibility(toWeb ? View.VISIBLE : View.GONE);
            schedWebMode = toWeb;
            return true;
        });
        schedWebHost.setVisibility(schedWebMode ? View.VISIBLE : View.GONE);
        schedNativeHost.setVisibility(schedWebMode ? View.GONE : View.VISIBLE);
        epgMode = false;
        styleScheduleMode();
        Runnable start = () -> { try { refreshSchedule(); } catch (Throwable ignored) { } };
        if (getWindow().getDecorView().getHandler() != null) getWindow().getDecorView().post(start); else new android.os.Handler(android.os.Looper.getMainLooper()).post(start);
    }

    private void buildScheduleNative(LinearLayout p) {
        ScrollView sv = new ScrollView(this);
        schedScroll = sv;
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(16), dp(14), dp(10));
        sv.addView(c);
        schedRefresh = wrapRefresh(sv, () -> {
            if (epgMode) {
                EpgClient.forceRefresh(this, scheduleReady);
                ScheduleClient.prefetch(this);
                fillEpg();
            } else {
                ScheduleClient.forceRefresh(this, scheduleReady);
                fillSchedule();
            }
        });
        p.addView(schedRefresh, new LinearLayout.LayoutParams(-1, -1));

        schedHint = tv("", DIM, 12, false);
        schedHint.setGravity(Gravity.CENTER);
        schedHint.setPadding(0, dp(4), 0, dp(6));
        c.addView(schedHint, new LinearLayout.LayoutParams(-1, -2));

        schedList = new LinearLayout(this);
        schedList.setOrientation(LinearLayout.VERTICAL);
        c.addView(schedList, new LinearLayout.LayoutParams(-1, -2));

        epgHost = new LinearLayout(this);
        epgHost.setOrientation(LinearLayout.VERTICAL);
        epgHost.setVisibility(View.GONE);
        c.addView(epgHost, new LinearLayout.LayoutParams(-1, -2));

        styleScheduleMode();
    }

    private void styleScheduleMode() {
        if (epgMatchesBtn == null || epgGuideBtn == null) return;
        TextView on = epgMode ? epgGuideBtn : epgMatchesBtn;
        TextView off = epgMode ? epgMatchesBtn : epgGuideBtn;
        on.setBackground(orangePill(18));
        on.setTextColor(0xFFFFFFFF);
        off.setBackground(null);
        off.setTextColor(DIM);
    }

    private void setScheduleMode(boolean epg) {
        epgMode = epg;
        styleScheduleMode();
        boolean showWeb = !epg && schedWebMode;
        if (schedWebHost != null) schedWebHost.setVisibility(showWeb ? View.VISIBLE : View.GONE);
        if (schedNativeHost != null) schedNativeHost.setVisibility(epg || !schedWebMode ? View.VISIBLE : View.GONE);
        if (schedList != null) schedList.setVisibility(epg ? View.GONE : View.VISIBLE);
        if (epgHost != null) epgHost.setVisibility(epg ? View.VISIBLE : View.GONE);
        if (epg) refreshEpg(); else refreshSchedule();
    }

    private void refreshSchedule() {
        if (epgMode) { refreshEpg(); return; }
        // fast path: paint cached schedule immediately, then refresh in background
        try { fillSchedule(); } catch (Throwable ignored) { }
        ScheduleClient.forceRefresh(this, scheduleReady);
    }

    private void refreshEpg() {
        EpgClient.refresh(this, scheduleReady);
        ScheduleClient.prefetch(this);
        fillEpg();
    }

    private String scheduleDayLabel(String date) {
        if (date.equals(ScheduleClient.date(0))) return Lang.t(this, "today");
        if (date.equals(ScheduleClient.date(1))) return Lang.t(this, "tomorrow");
        if (date.equals(ScheduleClient.date(2))) return Lang.t(this, "dayAfter");
        return "";
    }

    private String matchesCountLabel(int n, boolean en) {
        if (en) return n + (n == 1 ? " match" : " matches");
        if (n == 1) return "مباراة واحدة";
        if (n == 2) return "مباراتان";
        if (n >= 3 && n <= 10) return n + " مباريات";
        return n + " مباراة";
    }

    private int parseColorSafe(String hex, int fallback) {
        if (hex == null || hex.trim().isEmpty()) return fallback;
        try { return Color.parseColor(hex.trim()); } catch (Exception e) { return fallback; }
    }

    // ---------- 1.49: Sat Air-style match schedule (same data: schedule.json from foxFM-updates) ----------

    private void loadHiddenLeagues() {
        hiddenLeagues.clear();
        try {
            String raw = prefs().getString("sched_hidden_leagues", "");
            if (raw != null && !raw.isEmpty()) {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    String v = arr.optString(i, "");
                    if (!v.isEmpty()) hiddenLeagues.add(v);
                }
            }
        } catch (Exception ignored) { }
    }

    private void saveHiddenLeagues() {
        JSONArray arr = new JSONArray();
        for (String v : hiddenLeagues) arr.put(v);
        prefs().edit().putString("sched_hidden_leagues", arr.toString()).apply();
    }

    private static String weekdayName(java.util.Calendar cal, boolean en) {
        int d = cal.get(java.util.Calendar.DAY_OF_WEEK) - 1;
        if (en) {
            String[] w = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
            return w[((d % 7) + 7) % 7];
        }
        String[] w = {"الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"};
        return w[((d % 7) + 7) % 7];
    }

    private static String weekdayShort(java.util.Calendar cal, boolean en) {
        int d = cal.get(java.util.Calendar.DAY_OF_WEEK) - 1;
        if (en) {
            String[] w = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
            return w[((d % 7) + 7) % 7];
        }
        String[] w = {"أحد", "إثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة", "سبت"};
        return w[((d % 7) + 7) % 7];
    }

    /** Device-local yyyy-MM-dd for the given date. */
    private static String isoDate(java.util.Calendar cal) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
        f.setTimeZone(java.util.TimeZone.getDefault());
        return f.format(cal.getTime());
    }

    /** Saturday-based? No: week strip runs Sunday..Saturday, like the reference app. */
    private static java.util.Calendar dayInWeek(int weekOffset, int index) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.set(java.util.Calendar.HOUR_OF_DAY, 12);
        cal.set(java.util.Calendar.MINUTE, 0);
        cal.set(java.util.Calendar.SECOND, 0);
        cal.set(java.util.Calendar.MILLISECOND, 0);
        int dow = cal.get(java.util.Calendar.DAY_OF_WEEK); // 1 = Sunday
        cal.add(java.util.Calendar.DAY_OF_YEAR, -((dow - 1) % 7));
        cal.add(java.util.Calendar.DAY_OF_YEAR, weekOffset * 7 + index);
        return cal;
    }

    private static String prettyDate(java.util.Calendar cal, boolean en) {
        return weekdayName(cal, en) + "  " + cal.get(java.util.Calendar.DAY_OF_MONTH) + "-"
                + (cal.get(java.util.Calendar.MONTH) + 1) + "-" + cal.get(java.util.Calendar.YEAR);
    }

    private void rememberHScrolls(View v) {
        if (v == null) return;
        if (v instanceof HorizontalScrollView && v.getTag() instanceof String) {
            hScrollMemo.put((String) v.getTag(), ((HorizontalScrollView) v).getScrollX());
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) rememberHScrolls(g.getChildAt(i));
        }
    }

    private void restoreHScrolls(View v) {
        if (v == null) return;
        if (v instanceof HorizontalScrollView && v.getTag() instanceof String) {
            final HorizontalScrollView h = (HorizontalScrollView) v;
            final Integer x = hScrollMemo.get((String) v.getTag());
            if (x != null) h.post(() -> h.scrollTo(x, 0));
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) restoreHScrolls(g.getChildAt(i));
        }
    }

    private void fillSchedule() {
        if (schedWebMode) return;
        int keepY = schedScroll == null ? 0 : schedScroll.getScrollY();
        rememberHScrolls(schedList);
        fillScheduleInner();
        restoreHScrolls(schedList);
        if (schedScroll != null) schedScroll.post(() -> schedScroll.scrollTo(0, keepY));
    }

    private void fillScheduleInner() {
        if (schedList == null) return;
        loadHiddenLeagues();
        boolean en = Lang.isEn(this);
        if (schedDay == null || schedDay.isEmpty()) schedDay = ScheduleClient.date(0);
        scheduleDate = ScheduleClient.date(0);
        schedHint.setText(ScheduleClient.isFetching() ? Lang.t(this, "updating") : Lang.t(this, "scheduleTimeNote"));
        schedList.removeAllViews();

        schedControls = new LinearLayout(this);
        schedControls.setOrientation(LinearLayout.VERTICAL);
        schedList.addView(schedControls, new LinearLayout.LayoutParams(-1, -2));
        schedMatchesHost = new LinearLayout(this);
        schedMatchesHost.setOrientation(LinearLayout.VERTICAL);
        schedList.addView(schedMatchesHost, new LinearLayout.LayoutParams(-1, -2));
        buildScheduleControls(en);
        renderScheduleMatches(en);
    }

    /** Sat Air-style day header, اليوم / مباشر buttons, week strip and team search. */
    private void buildScheduleControls(final boolean en) {
        if (schedControls == null) return;
        schedControls.removeAllViews();
        java.util.Calendar sel = java.util.Calendar.getInstance();
        try {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
            f.setTimeZone(java.util.TimeZone.getDefault());
            java.util.Date d = f.parse(schedDay);
            if (d != null) sel.setTime(d);
        } catch (Exception ignored) { }
        final String today = ScheduleClient.date(0);

        // date header + اليوم + مباشر
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setLayoutDirection(en ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
        TextView dateTv = tv(prettyDate(sel, en), TEXT, 16, true);
        top.addView(dateTv, new LinearLayout.LayoutParams(0, -2, 1));

        TextView todayBtn = tv(Lang.t(this, "today"), schedDay.equals(today) ? accentStrong() : DIM, 12, true);
        todayBtn.setGravity(Gravity.CENTER);
        todayBtn.setSingleLine(true);
        todayBtn.setPadding(dp(11), dp(7), dp(11), dp(7));
        todayBtn.setBackground(schedDay.equals(today) ? borderBox(accentStrong(), CARD, 1, 10) : box(SOFT, 10));
        todayBtn.setOnClickListener(v -> {
            schedDay = ScheduleClient.date(0);
            schedWeekOffset = 0;
            fillSchedule();
        });
        top.addView(todayBtn);

        TextView liveBtn = tv(Lang.t(this, "live"), schedLiveOnly ? (isDark ? WHITE : BLACK) : DIM, 12, true);
        liveBtn.setGravity(Gravity.CENTER);
        liveBtn.setSingleLine(true);
        liveBtn.setPadding(dp(11), dp(7), dp(11), dp(7));
        liveBtn.setBackground(null); // 1.5.39: no coloured pill, plain text only
        LinearLayout.LayoutParams liveLp = new LinearLayout.LayoutParams(-2, -2);
        liveLp.leftMargin = dp(6);
        liveBtn.setOnClickListener(v -> {
            schedLiveOnly = !schedLiveOnly;
            if (schedLiveOnly) {
                schedDay = ScheduleClient.date(0);
                schedWeekOffset = 0;
            }
            fillSchedule();
        });
        top.addView(liveBtn, liveLp);
        LinearLayout.LayoutParams topLp = new LinearLayout.LayoutParams(-1, -2);
        topLp.setMargins(0, dp(4), 0, dp(6));
        schedControls.addView(top, topLp);

        // week strip: 7 days (Sunday..Saturday) + previous/next week arrows
        LinearLayout weekRow = new LinearLayout(this);
        weekRow.setOrientation(LinearLayout.HORIZONTAL);
        weekRow.setGravity(Gravity.CENTER_VERTICAL);
        weekRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        TextView prev = tv("‹", DIM, 22, true);
        prev.setGravity(Gravity.CENTER);
        prev.setPadding(dp(6), dp(2), dp(6), dp(2));
        prev.setOnClickListener(v -> { schedWeekOffset--; fillSchedule(); });
        weekRow.addView(prev, new LinearLayout.LayoutParams(dp(26), dp(44)));
        for (int k = 0; k < 7; k++) {
            java.util.Calendar day = dayInWeek(schedWeekOffset, k);
            String iso = isoDate(day);
            boolean isSel = iso.equals(schedDay);
            boolean isToday = iso.equals(today);
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(2), dp(2), dp(2), dp(2));
            TextView wd = tv(weekdayShort(day, en), isSel ? accentStrong() : isToday ? TEXT : DIM,
                    10, isSel || isToday);
            wd.setGravity(Gravity.CENTER);
            wd.setSingleLine(true);
            cell.addView(wd);
            TextView num = tv(String.valueOf(day.get(java.util.Calendar.DAY_OF_MONTH)),
                    isSel ? WHITE : isToday ? TEXT : DIM, 14, true);
            num.setGravity(Gravity.CENTER);
            num.setSingleLine(true);
            num.setBackground(isSel ? orangePill(12) : isToday ? borderBox(LINE, CARD, 1, 12) : null);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(dp(34), dp(34));
            np.topMargin = dp(2);
            cell.addView(num, np);
            final String target = iso;
            cell.setOnClickListener(v -> {
                schedDay = target;
                if (!target.equals(ScheduleClient.date(0))) schedLiveOnly = false;
                ScheduleClient.forceRefresh(this, scheduleReady);
                fillSchedule();
            });
            weekRow.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        TextView next = tv("›", DIM, 22, true);
        next.setGravity(Gravity.CENTER);
        next.setPadding(dp(6), dp(2), dp(6), dp(2));
        next.setOnClickListener(v -> { schedWeekOffset++; fillSchedule(); });
        weekRow.addView(next, new LinearLayout.LayoutParams(dp(26), dp(44)));
        schedControls.addView(weekRow, new LinearLayout.LayoutParams(-1, -2));

        // team search (Sat Air: "ابحث عن فريق...")
        LinearLayout searchWrap = new LinearLayout(this);
        searchWrap.setOrientation(LinearLayout.HORIZONTAL);
        searchWrap.setGravity(Gravity.CENTER_VERTICAL);
        searchWrap.setBackground(borderBox(LINE, CARD, 1, 12));
        searchWrap.setPadding(dp(10), dp(2), dp(10), dp(2));
        android.widget.EditText search = new android.widget.EditText(this);
        search.setHint(Lang.t(this, "schedSearchHint"));
        search.setHintTextColor(DIM);
        search.setTextColor(TEXT);
        Ui.textSize(search, 13f);
        search.setSingleLine(true);
        search.setBackground(null);
        search.setText(schedSearch);
        search.setPadding(0, dp(8), 0, dp(8));
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(android.text.Editable s) {
                schedSearch = s == null ? "" : s.toString().trim();
                renderScheduleMatches(en);
            }
        });
        searchWrap.addView(search, new LinearLayout.LayoutParams(0, -2, 1));
        if (!schedSearch.isEmpty()) {
            TextView clear = tv("✕", DIM, 14, true);
            clear.setPadding(dp(8), dp(4), dp(2), dp(4));
            clear.setOnClickListener(v -> { schedSearch = ""; fillSchedule(); });
            searchWrap.addView(clear);
        }
        LinearLayout.LayoutParams srp = new LinearLayout.LayoutParams(-1, -2);
        srp.setMargins(0, dp(8), 0, dp(6));
        schedControls.addView(searchWrap, srp);

        // 1.5.01: league filter chips — every competition of this day, «الكل» first (Sat Air-style per-league view)
        List<GuideKinds.Option> leagueOpts = scheduleLeagueOptions(en);
        if (leagueOpts.size() >= 2) {
            if (!schedLeagueFilter.isEmpty() && !hasOptionKey(leagueOpts, schedLeagueFilter)) schedLeagueFilter = "";
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-1, -2);
            flp.setMargins(0, 0, 0, dp(2));
            schedControls.addView(chipFilterRow(Lang.t(this, "schedFilterLeague"), Lang.t(this, "schedAllLeagues"),
                    leagueOpts, schedLeagueFilter, key -> {
                        schedLeagueFilter = key == null ? "" : key;
                        fillSchedule();
                    }), flp);
        } else if (leagueOpts.size() < 2) {
            schedLeagueFilter = "";
        }

        // a way back to hidden competitions (Sat Air: إدارة الإخفاء)
        if (!hiddenLeagues.isEmpty()) {
            TextView show = tv(String.format(java.util.Locale.US, Lang.t(this, "schedShowHidden"), hiddenLeagues.size()),
                    accentStrong(), 12, true);
            show.setGravity(Gravity.CENTER);
            show.setPadding(dp(6), dp(8), dp(6), dp(4));
            show.setOnClickListener(v -> {
                hiddenLeagues.clear();
                saveHiddenLeagues();
                fillSchedule();
            });
            schedControls.addView(show, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    /** 1.5.01: competition id the app groups and filters by (older schedules fall back to the league name). */
    private static String leagueKeyOf(JSONObject m) {
        if (m == null) return "";
        String key = m.optString("leagueKey", "").trim();
        if (!key.isEmpty()) return key;
        String en = m.optString("leagueEn", "").trim();
        String ar = m.optString("league", "").trim();
        return en.isEmpty() ? ar : en;
    }

    /** Country label for the app language: countryAr from schedule.json first, then the built-in map. */
    private String countryLabel(JSONObject m, boolean en) {
        if (m == null) return "";
        if (en) return m.optString("country", "").trim();
        String ar = m.optString("countryAr", "").trim();
        if (!ar.isEmpty()) return ar;
        return ScheduleClient.countryAr(m.optString("country", ""));
    }

    /** 1.5.39: big-league priority: England, Spain, Italy, Germany, France, Turkey, Saudi, then the rest. */
    private static int schedLeagueRank(GuideKinds.Option o) {
        if (o == null) return 99;
        String t = ((o.key == null ? "" : o.key) + " " + (o.ar == null ? "" : o.ar) + " " + (o.en == null ? "" : o.en)).toLowerCase();
        if (t.contains("premier") || t.contains("إنجليز") || t.contains("انجليز") || t.contains("epl") || t.contains("english")) return 0;
        if (t.contains("إسبان") || t.contains("اسباني") || t.contains("espa") || t.contains("laliga") || t.contains("la liga") || t.contains("spanish")) return 1;
        if (t.contains("إيطال") || t.contains("ايطال") || t.contains("serie") || t.contains("italian")) return 2;
        if (t.contains("ألمان") || t.contains("المان") || t.contains("bundes") || t.contains("german")) return 3;
        if (t.contains("فرنس") || t.contains("ligue") || t.contains("french")) return 4;
        if (t.contains("ترك") || t.contains("turk") || t.contains("süper") || t.contains("super lig")) return 5;
        if (t.contains("سعود") || t.contains("saudi")) return 6;
        return 20;
    }

    /** One league-filter option per competition of the selected day, in kick-off order. */
    private List<GuideKinds.Option> scheduleLeagueOptions(final boolean en) {
        List<GuideKinds.Option> out = new ArrayList<>();
        String json = ScheduleClient.cached(this);
        if (json == null) return out;
        java.util.LinkedHashMap<String, GuideKinds.Option> opts = new java.util.LinkedHashMap<>();
        java.util.LinkedHashMap<String, Long> firstAt = new java.util.LinkedHashMap<>();
        try {
            JSONArray matches = new JSONObject(json).optJSONArray("matches");
            if (matches != null) {
                for (int i = 0; i < matches.length(); i++) {
                    JSONObject m = matches.optJSONObject(i);
                    if (m == null || !schedDay.equals(m.optString("date", ""))) continue;
                    String key = leagueKeyOf(m);
                    if (key.isEmpty() || opts.containsKey(key)) continue;
                    String ar = m.optString("league", "").trim();
                    String enName = m.optString("leagueEn", "").trim();
                    if (ar.isEmpty()) ar = enName;
                    if (enName.isEmpty()) enName = ar;
                    if (ar.isEmpty()) continue;
                    opts.put(key, new GuideKinds.Option(key, ar, enName));
                    firstAt.put(key, matchStartMs(m));
                }
            }
        } catch (Exception ignored) { }
        // 1.5.59: keep schedule.json's own league order (Sat Air order) for the filter chips too.
        for (String k : opts.keySet()) out.add(opts.get(k));
        return out;
    }

    private static boolean hasOptionKey(List<GuideKinds.Option> options, String key) {
        for (GuideKinds.Option o : options) if (o.key.equals(key)) return true;
        return false;
    }

    private static long matchStartMs(JSONObject m) {
        String date = m.optString("date", "").trim();
        String time = m.optString("time", "").trim();
        if (date.isEmpty()) return 0L;
        if (time.isEmpty()) time = "00:00";
        try {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US);
            f.setTimeZone(java.util.TimeZone.getDefault());
            f.setLenient(false);
            java.util.Date d = f.parse(date + " " + time);
            return d == null ? 0L : d.getTime();
        } catch (Exception e) {
            return 0L;
        }
    }

    private static boolean matchHasTime(JSONObject m) {
        return !m.optString("time", "").trim().isEmpty();
    }

    /** 0 = upcoming, 1 = live now, 2 = finished (1.50: source status + score when schedule.json has them). */
    private static int matchState(JSONObject m, long now) {
        return MatchScore.state(m, now);
    }

    private void renderScheduleMatches(boolean en) {
        if (schedMatchesHost == null) return;
        schedMatchesHost.removeAllViews();
        String json = ScheduleClient.cached(this);
        if (json == null) {
            TextView e = tv(ScheduleClient.isFetching() ? "" : Lang.t(this, "scheduleNote"), DIM, 14, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, dp(30), 0, dp(30));
            schedMatchesHost.addView(e, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        long now = System.currentTimeMillis();
        String query = schedSearch == null ? "" : schedSearch.trim().toLowerCase(java.util.Locale.ROOT);
        java.util.LinkedHashMap<String, List<JSONObject>> groups = new java.util.LinkedHashMap<>();
        java.util.LinkedHashMap<String, JSONObject> firsts = new java.util.LinkedHashMap<>();
        java.util.LinkedHashMap<String, Long> firstTime = new java.util.LinkedHashMap<>();
        try {
            JSONObject root = new JSONObject(json);
            JSONArray matches = root.optJSONArray("matches");
            if (matches != null) {
                for (int i = 0; i < matches.length(); i++) {
                    JSONObject m = matches.optJSONObject(i);
                    if (m == null) continue;
                    if (!schedDay.equals(m.optString("date", ""))) continue;
                    if (schedLiveOnly && matchState(m, now) != 1) continue;
                    if (!query.isEmpty()) {
                        String hay = (m.optString("home", "") + " " + m.optString("away", "") + " "
                                + m.optString("homeEn", "") + " " + m.optString("awayEn", "")).toLowerCase(java.util.Locale.ROOT);
                        if (!hay.contains(query)) continue;
                    }
                    String league = leagueKeyOf(m);
                    if (league.trim().isEmpty()) league = Lang.t(this, "secOther");
                    if (hiddenLeagues.contains(league)) continue;
                    if (!schedLeagueFilter.isEmpty() && !schedLeagueFilter.equals(league)) continue;
                    List<JSONObject> list = groups.get(league);
                    if (list == null) {
                        list = new ArrayList<>();
                        groups.put(league, list);
                        firsts.put(league, m);
                        firstTime.put(league, matchStartMs(m));
                    }
                    list.add(m);
                }
            }
        } catch (Exception e) {
            TextView er = tv(Lang.t(this, "scheduleNote"), DIM, 14, false);
            er.setGravity(Gravity.CENTER);
            er.setPadding(0, dp(20), 0, dp(20));
            schedMatchesHost.addView(er, new LinearLayout.LayoutParams(-1, -2));
            return;
        }

        if (groups.isEmpty()) {
            String msg;
            if (schedLiveOnly) msg = Lang.t(this, "schedNoLiveMatches");
            else if (!query.isEmpty()) msg = Lang.t(this, "schedNoSearchResults");
            else if (!schedLeagueFilter.isEmpty()) msg = Lang.t(this, "schedNoMatchesLeague");
            else msg = Lang.t(this, "schedNoMatchesDay");
            TextView nm = tv(msg, DIM, 13, false);
            nm.setGravity(Gravity.CENTER);
            nm.setPadding(0, dp(26), 0, dp(26));
            schedMatchesHost.addView(nm, new LinearLayout.LayoutParams(-1, -2));
            return;
        }

        // 1.5.13: the app no longer re-sorts the schedule — it keeps schedule.json's own order
        // (the script writes matches sorted by date, league_order_key and time), so league
        // strength/order changes come from the GitHub data only, without another app update.
        List<String> order = new ArrayList<>(groups.keySet());
        for (final String leagueKey : order) {
            final List<JSONObject> leagueMatches = groups.get(leagueKey);
            JSONObject m = firsts.get(leagueKey);
            String league = en ? m.optString("leagueEn", m.optString("league", ""))
                    : m.optString("league", m.optString("leagueEn", ""));
            if (league.trim().isEmpty()) league = Lang.t(this, "secOther");
            final String leagueTitle = league;
            final String groupKey = schedDay + "|" + leagueKey;
            boolean collapsed = collapsedLeagues.contains(groupKey);
            String sport = en ? m.optString("sport") : ScheduleClient.sportAr(m.optString("sport"));
            String country = countryLabel(m, en);
            String sub = sport;
            if (!country.isEmpty()) sub = sub.isEmpty() ? country : (sub + " · " + country);

            int cStart = parseColorSafe(m.optString("leagueColorStart", ""), schedCard2());
            int cEnd = parseColorSafe(m.optString("leagueColorEnd", ""), schedLine());
            GradientDrawable hg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{cStart, cEnd});
            hg.setCornerRadius(dp(14));
            hg.setStroke(dp(1), schedLine());

            LinearLayout hdr = new LinearLayout(this);
            hdr.setOrientation(LinearLayout.HORIZONTAL);
            hdr.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            hdr.setGravity(Gravity.CENTER_VERTICAL);
            hdr.setBackground(hg);
            // 1.5.66: readable league header — dark ink on light headers (day), white on dark ones
            int lr = (((cStart >> 16) & 255) * 3 + ((cStart >> 8) & 255) * 6 + (cStart & 255)) / 10;
            int lr2 = (((cEnd >> 16) & 255) * 3 + ((cEnd >> 8) & 255) * 6 + (cEnd & 255)) / 10;
            boolean hdrDark = Math.abs(lr + lr2) / 2 > 150;
            int hdrInk = hdrDark ? 0xFF1A1512 : Color.WHITE;
            int hdrSub = hdrDark ? 0xCC1A1512 : 0xCCFFFFFF;
            hdr.setPadding(dp(10), dp(9), dp(10), dp(9));
            View leagueLogo = logoBox(m.optString("leagueLogo", ""), league, 34, false);
            hdr.addView(leagueLogo, new LinearLayout.LayoutParams(dp(34), dp(34)));

            LinearLayout hv = new LinearLayout(this);
            hv.setOrientation(LinearLayout.VERTICAL);
            hv.setLayoutDirection(en ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
            hv.setPadding(dp(10), 0, dp(6), 0);
            TextView lt = tv(league, hdrInk, 15, true);
            lt.setMaxLines(2);
            hv.addView(lt, new LinearLayout.LayoutParams(-1, -2));
            if (!sub.isEmpty()) {
                TextView ct = tv(sub, hdrSub, 11, false);
                ct.setPadding(0, dp(1), 0, 0);
                hv.addView(ct, new LinearLayout.LayoutParams(-1, -2));
            }
            hdr.addView(hv, new LinearLayout.LayoutParams(0, -2, 1));

            TextView cnt = tv(matchesCountLabel(leagueMatches.size(), en), hdrInk, 11, true);
            cnt.setPadding(dp(7), dp(2), dp(7), dp(2));
            cnt.setBackground(borderBox(hdrDark ? 0x441A1512 : 0x66FFFFFF, hdrDark ? 0x33FFFFFF : 0x33000000, 1, 10));
            hdr.addView(cnt);

            final TextView arrow = tv(collapsed ? "▸" : "▾", hdrInk, 16, true);
            arrow.setPadding(dp(8), 0, 0, 0);
            hdr.addView(arrow);

            // Sat Air: hide-competition menu on the competition header
            TextView more = tv("⋮", hdrInk, 18, true);
            more.setPadding(dp(8), 0, dp(2), dp(0));
            hdr.addView(more);

            final LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setVisibility(collapsed ? View.GONE : View.VISIBLE);
            LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
            hp.setMargins(0, dp(2), 0, dp(10));
            hdr.setOnClickListener(v -> {
                boolean nowCollapsed;
                if (collapsedLeagues.contains(groupKey)) {
                    collapsedLeagues.remove(groupKey);
                    nowCollapsed = false;
                } else {
                    collapsedLeagues.add(groupKey);
                    nowCollapsed = true;
                }
                body.setVisibility(nowCollapsed ? View.GONE : View.VISIBLE);
                arrow.setText(nowCollapsed ? "▸" : "▾");
            });
            more.setOnClickListener(v -> {
                new AlertDialog.Builder(this)
                        .setTitle(leagueTitle)
                        .setItems(new String[]{Lang.t(this, "schedHideLeague")}, (d, which) -> {
                            hiddenLeagues.add(leagueKey);
                            saveHiddenLeagues();
                            fillSchedule();
                        }).show();
            });
            schedMatchesHost.addView(hdr, hp);
            schedMatchesHost.addView(body, new LinearLayout.LayoutParams(-1, -2));
            for (JSONObject match : leagueMatches) body.addView(schedMatchRow(match, en), rowParams());
        }
        LogoLoader.prefetchSchedule(this);
    }

    /** Sat Air-style match row: team logo+name | status | team logo+name; tap opens details. */
    private View schedMatchRow(final JSONObject m, final boolean en) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(en ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));
        row.setBackground(borderBox(schedLine(), schedCard(), 1, 12));
        row.setClickable(true);

        final String home = en ? m.optString("homeEn", m.optString("home", "")) : m.optString("home", "");
        final String away = en ? m.optString("awayEn", m.optString("away", "")) : m.optString("away", "");

        LinearLayout homeCol = new LinearLayout(this);
        homeCol.setOrientation(LinearLayout.VERTICAL);
        homeCol.setGravity(Gravity.CENTER_HORIZONTAL);
        homeCol.addView(logoBox(m.optString("homeLogo", ""), home, 36, true),
                new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView homeTv = tv(home, schedText(), 12, true);
        homeTv.setGravity(Gravity.CENTER);
        homeTv.setMaxLines(2);
        homeTv.setPadding(0, dp(4), 0, 0);
        homeCol.addView(homeTv, new LinearLayout.LayoutParams(-1, -2));
        row.addView(homeCol, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setGravity(Gravity.CENTER);
        int state = matchState(m, System.currentTimeMillis());
        if (state == 1) {
            if (MatchScore.hasScore(m)) {
                TextView sc = tv(MatchScore.scoreText(m, en), schedText(), 15, true);
                sc.setGravity(Gravity.CENTER);
                sc.setTextDirection(View.TEXT_DIRECTION_LTR);
                mid.addView(sc);
            }
            // 1.5.46: «مباشر» plain text, medium size and centred like the rest of the row.
            TextView lv = tv(Lang.t(this, "live"), isDark ? WHITE : BLACK, 12.5f, true);
            lv.setGravity(Gravity.CENTER);
            mid.addView(lv);
        } else if (state == 2) {
            if (MatchScore.hasScore(m)) {
                TextView sc = tv(MatchScore.scoreText(m, en), schedText(), 16, true);
                sc.setGravity(Gravity.CENTER);
                sc.setTextDirection(View.TEXT_DIRECTION_LTR);
                mid.addView(sc);
                TextView ft = tv(Lang.t(this, "schedStatusEnded"), schedDim(), 10, true);
                ft.setGravity(Gravity.CENTER);
                ft.setPadding(0, dp(2), 0, 0);
                mid.addView(ft);
            } else {
                TextView ft = tv(Lang.t(this, "schedStatusEnded"), schedDim(), 11, true);
                ft.setGravity(Gravity.CENTER);
                mid.addView(ft);
            }
        } else {
            String time = matchHasTime(m) ? TimeFmt.clock12(m.optString("time"), en) : Lang.t(this, "timeTba");
            TextView st = tv(time.isEmpty() ? Lang.t(this, "timeTba") : time, SCHED_TIME, 14, true);
            st.setGravity(Gravity.CENTER);
            mid.addView(st);
            String riyadhTime = TimeFmt.clock12(m.optString("riyadhTime"), en);
            if (!riyadhTime.isEmpty() && (!time.equals(riyadhTime) || m.optBoolean("timeRaw", false))) {
                TextView rz = tv(Lang.t(this, "scheduleRiyadhTime") + " " + riyadhTime, schedDim(), 9, false);
                rz.setGravity(Gravity.CENTER);
                mid.addView(rz);
            }
        }
        row.addView(mid, new LinearLayout.LayoutParams(dp(70), -2));

        LinearLayout awayCol = new LinearLayout(this);
        awayCol.setOrientation(LinearLayout.VERTICAL);
        awayCol.setGravity(Gravity.CENTER_HORIZONTAL);
        awayCol.addView(logoBox(m.optString("awayLogo", ""), away, 36, true),
                new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView awayTv = tv(away, schedText(), 12, true);
        awayTv.setGravity(Gravity.CENTER);
        awayTv.setMaxLines(2);
        awayTv.setPadding(0, dp(4), 0, 0);
        awayCol.addView(awayTv, new LinearLayout.LayoutParams(-1, -2));
        row.addView(awayCol, new LinearLayout.LayoutParams(0, -2, 1f));

        row.setOnClickListener(v -> showMatchDetailsDialog(m, en));
        return row;
    }

    /** Parses one schedule.json match into the channel list model. */
    private List<SchChannel> channelsOf(JSONObject m) {
        final List<SchChannel> list = new ArrayList<>();
        JSONArray channels = m.optJSONArray("channels");
        if (channels == null) return list;
        for (int i = 0; i < channels.length(); i++) {
            JSONObject ch = channels.optJSONObject(i);
            if (ch == null) continue;
            SchChannel sc = new SchChannel();
            String name = ch.optString("name").trim();
            String logo = ch.optString("logo", "").trim();
            if (name.isEmpty() || isMaskedName(name) || name.matches("(?i)^(قناة|Channel)\\s*\\d+$")) {
                String fromLogo = channelNameForLogo(logo);
                if (!fromLogo.isEmpty()) name = fromLogo;
            }
            if (name.isEmpty() || isMaskedName(name) || name.matches("(?i)^(قناة|Channel)\\s*\\d+$")) continue;
            sc.name = name;
            sc.commentator = ch.optString("commentator").trim();
            sc.logo = logo;
            sc.sat = ch.optString("sat", "").trim();
            sc.online = ch.optBoolean("online", false);
            sc.local = ch.optBoolean("local", false);
            sc.limited = ch.optBoolean("limited", false);
            JSONArray tps = ch.optJSONArray("tunings");
            StringBuilder tun = new StringBuilder();
            if (tps != null) {
                for (int t = 0; t < tps.length(); t++) {
                    String v = tps.optString(t, "").trim();
                    if (v.isEmpty()) continue;
                    if (tun.length() > 0) tun.append(" · ");
                    tun.append(v);
                }
            }
            sc.tunings = tun.toString();
            Object covObj = ch.opt("coverage");
            sc.coverage = covObj instanceof String ? ((String) covObj).trim() : "";
            list.add(sc);
        }
        return list;
    }

    /** 1.5.01: Sat Air-style details. «تفاصيل المباراة» = match facts; «القنوات الناقلة» = broadcaster cards. */
    private void showMatchDetailsDialog(final JSONObject m, final boolean en) {
        final List<SchChannel> all = channelsOf(m);
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(en ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(14), dp(12), dp(14), dp(14));
        sv.addView(root);

        // competition header
        String league = en ? m.optString("leagueEn", m.optString("league", "")) : m.optString("league", m.optString("leagueEn", ""));
        String sport = en ? m.optString("sport") : ScheduleClient.sportAr(m.optString("sport"));
        String country = countryLabel(m, en);
        LinearLayout comp = new LinearLayout(this);
        comp.setOrientation(LinearLayout.HORIZONTAL);
        comp.setGravity(Gravity.CENTER_VERTICAL);
        comp.addView(logoBox(m.optString("leagueLogo", ""), league, 30, false),
                new LinearLayout.LayoutParams(dp(30), dp(30)));
        LinearLayout compCol = new LinearLayout(this);
        compCol.setOrientation(LinearLayout.VERTICAL);
        compCol.setPadding(dp(8), 0, 0, 0);
        compCol.addView(tv(league, schedText(), 14, true));
        String sub = sport;
        if (!country.isEmpty()) sub = sub.isEmpty() ? country : (sub + " · " + country);
        if (!sub.isEmpty()) compCol.addView(tv(sub, schedDim(), 11, false));
        comp.addView(compCol, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(comp, margins(-1, -2, 0, 0, 4, 0));

        // teams + status
        LinearLayout teams = new LinearLayout(this);
        teams.setOrientation(LinearLayout.HORIZONTAL);
        teams.setLayoutDirection(en ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
        teams.setGravity(Gravity.CENTER_VERTICAL);
        teams.setPadding(dp(4), dp(12), dp(4), dp(12));
        final String home = en ? m.optString("homeEn", m.optString("home", "")) : m.optString("home", "");
        final String away = en ? m.optString("awayEn", m.optString("away", "")) : m.optString("away", "");
        LinearLayout hc = new LinearLayout(this);
        hc.setOrientation(LinearLayout.VERTICAL);
        hc.setGravity(Gravity.CENTER_HORIZONTAL);
        hc.addView(logoBox(m.optString("homeLogo", ""), home, 56, true),
                new LinearLayout.LayoutParams(dp(56), dp(56)));
        TextView ht = tv(home, schedText(), 13, true);
        ht.setGravity(Gravity.CENTER);
        ht.setMaxLines(2);
        ht.setPadding(0, dp(5), 0, 0);
        hc.addView(ht, new LinearLayout.LayoutParams(-1, -2));
        teams.addView(hc, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setGravity(Gravity.CENTER);
        int state = matchState(m, System.currentTimeMillis());
        if (state == 1) {
            if (MatchScore.hasScore(m)) {
                TextView sc = tv(MatchScore.scoreText(m, en), schedText(), 18, true);
                sc.setGravity(Gravity.CENTER);
                sc.setTextDirection(View.TEXT_DIRECTION_LTR);
                mid.addView(sc);
            }
            // 1.5.46: «مباشر» plain text, medium size and centred like the rest of the row.
            TextView lv = tv(Lang.t(this, "live"), isDark ? WHITE : BLACK, 12.5f, true);
            lv.setGravity(Gravity.CENTER);
            mid.addView(lv);
        } else {
            if (state == 2 && MatchScore.hasScore(m)) {
                TextView sc = tv(MatchScore.scoreText(m, en), schedText(), 18, true);
                sc.setGravity(Gravity.CENTER);
                sc.setTextDirection(View.TEXT_DIRECTION_LTR);
                mid.addView(sc);
            } else {
                TextView vs = tv(Lang.t(this, "schedVs"), schedDim(), 14, true);
                vs.setGravity(Gravity.CENTER);
                mid.addView(vs);
            }
            String time = matchHasTime(m) ? TimeFmt.clock12(m.optString("time"), en) : Lang.t(this, "timeTba");
            TextView tvTime = tv(time.isEmpty() ? Lang.t(this, "timeTba") : time,
                    state == 2 ? schedDim() : SCHED_TIME, 12, true);
            tvTime.setPadding(0, dp(3), 0, 0);
            mid.addView(tvTime);
            if (state == 2) {
                TextView ft = tv(Lang.t(this, "schedStatusEnded"), schedDim(), 10, false);
                mid.addView(ft);
            }
        }
        teams.addView(mid, new LinearLayout.LayoutParams(dp(74), -2));

        LinearLayout ac = new LinearLayout(this);
        ac.setOrientation(LinearLayout.VERTICAL);
        ac.setGravity(Gravity.CENTER_HORIZONTAL);
        ac.addView(logoBox(m.optString("awayLogo", ""), away, 56, true),
                new LinearLayout.LayoutParams(dp(56), dp(56)));
        TextView at = tv(away, schedText(), 13, true);
        at.setGravity(Gravity.CENTER);
        at.setMaxLines(2);
        at.setPadding(0, dp(5), 0, 0);
        ac.addView(at, new LinearLayout.LayoutParams(-1, -2));
        teams.addView(ac, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(teams, new LinearLayout.LayoutParams(-1, -2));

        // «📋 تفاصيل المباراة» — the match facts only (no channel list): competition, stage, country,
        // date, kick-off (12-hour), status, score, main channel, stadium.
        root.addView(tv("📋  " + Lang.t(this, "schedMatchDetails"), schedText(), 15, true),
                margins(-1, -2, 0, 4, 4, 4));
        final List<MatchDetails.Row> rows = MatchDetails.rows(m, en,
                key -> Lang.t(this, key), System.currentTimeMillis());
        LinearLayout infoCard = new LinearLayout(this);
        infoCard.setOrientation(LinearLayout.VERTICAL);
        infoCard.setBackground(borderBox(schedLine(), schedCard(), 1, 12));
        infoCard.setPadding(dp(12), dp(3), dp(12), dp(3));
        for (int i = 0; i < rows.size(); i++) {
            final MatchDetails.Row r = rows.get(i);
            if (i > 0) {
                View div = new View(this);
                div.setBackgroundColor(schedLine());
                infoCard.addView(div, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
            }
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setLayoutDirection(en ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(0, dp(8), 0, dp(8));
            TextView lab = tv(r.label + ":", schedDim(), 12, false);
            lab.setSingleLine(true);
            line.addView(lab, new LinearLayout.LayoutParams(-2, -2));
            TextView val = tv(r.value, schedText(), 13, true);
            val.setPadding(dp(10), 0, 0, 0);
            val.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            line.addView(val, new LinearLayout.LayoutParams(0, -2, 1));
            infoCard.addView(line, new LinearLayout.LayoutParams(-1, -2));
        }
        LinearLayout.LayoutParams icp = new LinearLayout.LayoutParams(-1, -2);
        icp.setMargins(0, 0, 0, dp(6));
        root.addView(infoCard, icp);

        final String ca = m.optString("commentatorAudio", "").trim();
        if (!ca.isEmpty()) {
            TextView playComm = tv("▶ " + (en ? "Commentator voice" : "صوت المعلق"), isDark ? ORANGE2 : 0xFFD05A00, 13, true);
            playComm.setGravity(Gravity.CENTER);
            playComm.setPadding(dp(12), dp(9), dp(12), dp(9));
            playComm.setBackground(borderBox(schedLine(), schedCard2(), 1, 12));
            final String playLabel = "▶ " + (en ? "Commentator voice" : "صوت المعلق");
            playComm.setOnClickListener(v -> {
                playComm.setText(en ? "Loading…" : "جارٍ التحميل…");
                try {
                    android.media.MediaPlayer mp = new android.media.MediaPlayer();
                    mp.setDataSource(ca);
                    mp.setOnPreparedListener(pl -> { playComm.setText(playLabel); pl.start(); });
                    mp.setOnCompletionListener(cl -> { cl.release(); playComm.setText(playLabel); });
                    mp.setOnErrorListener((er, what, extra) -> { playComm.setText(en ? "Could not play voice" : "تعذر تشغيل الصوت"); try { er.release(); } catch (Throwable ignored) { } return true; });
                    mp.prepareAsync();
                } catch (Throwable t) { playComm.setText(en ? "Could not play voice" : "تعذر تشغيل الصوت"); }
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
            cp.setMargins(0, 0, 0, dp(8));
            root.addView(playComm, cp);
        }
        // «📺 القنوات الناقلة» — the broadcaster cards (channel / satellite / tuning / commentator),
        // searchable by satellite or channel. Different content from the facts above.
        root.addView(tv("📺  " + Lang.t(this, "schedChannelsTitle"), schedText(), 15, true),
                margins(-1, -2, 0, 10, 4, 4));
        final LinearLayout chHost = new LinearLayout(this);
        chHost.setOrientation(LinearLayout.VERTICAL);
        if (all.size() >= 2) {
            LinearLayout sw = new LinearLayout(this);
            sw.setOrientation(LinearLayout.HORIZONTAL);
            sw.setGravity(Gravity.CENTER_VERTICAL);
            sw.setBackground(borderBox(schedLine(), schedCard2(), 1, 12));
            sw.setPadding(dp(10), 0, dp(10), 0);
            final android.widget.EditText q = new android.widget.EditText(this);
            q.setHint(Lang.t(this, "schedSearchChannelHint"));
            q.setHintTextColor(schedDim());
            q.setTextColor(schedText());
            Ui.textSize(q, 12.5f);
            q.setSingleLine(true);
            q.setBackground(null);
            q.setPadding(0, dp(8), 0, dp(8));
            sw.addView(q, new LinearLayout.LayoutParams(0, -2, 1));
            q.addTextChangedListener(new android.text.TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
                @Override public void afterTextChanged(android.text.Editable s) {
                    String t = s == null ? "" : s.toString().trim().toLowerCase(java.util.Locale.ROOT);
                    fillChannelCards(chHost, all, t, en);
                }
            });
            LinearLayout.LayoutParams swp = new LinearLayout.LayoutParams(-1, -2);
            swp.setMargins(0, 0, 0, dp(6));
            root.addView(sw, swp);
        }
        root.addView(chHost, new LinearLayout.LayoutParams(-1, -2));
        if (all.isEmpty()) {
            TextView none = tv(Lang.t(this, "schedNoChannelsRecorded"), schedDim(), 12, false);
            none.setPadding(dp(4), dp(6), dp(4), dp(6));
            chHost.addView(none);
        } else {
            fillChannelCards(chHost, all, "", en);
        }

        new AlertDialog.Builder(this)
                .setView(sv)
                .setPositiveButton(Lang.t(this, "close"), null)
                .show();
    }

    /** Expandable channel cards (القمر / الترددات / التغطية), filtered by the dialog search box. */
    private void fillChannelCards(LinearLayout host, List<SchChannel> all, String query, final boolean en) {
        host.removeAllViews();
        int shown = 0;
        for (int i = 0; i < all.size(); i++) {
            final SchChannel e = all.get(i);
            if (!query.isEmpty()) {
                String hay = (e.name + " " + e.sat + " " + e.tunings + " " + e.coverage).toLowerCase(java.util.Locale.ROOT);
                if (!hay.contains(query)) continue;
            }
            shown++;
            final LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(borderBox(schedLine(), schedCard(), 1, 12));

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.setPadding(dp(10), dp(9), dp(10), dp(9));
            top.addView(channelLogoBox(e.logo, e.name, 36), new LinearLayout.LayoutParams(dp(36), dp(36)));
            LinearLayout meta = new LinearLayout(this);
            meta.setOrientation(LinearLayout.VERTICAL);
            meta.setPadding(dp(8), 0, dp(4), 0);
            meta.addView(tv(i == 0 ? Lang.t(this, "schedBroadcastOn") : Lang.t(this, "schedAlsoOn"),
                    schedDim(), 10, false));
            meta.addView(tv(e.name, schedText(), 13, true));
            if (!e.commentator.isEmpty()) meta.addView(tv("🎤 " + e.commentator, schedDim(), 11, false));
            top.addView(meta, new LinearLayout.LayoutParams(0, -2, 1));
            TextView chev = tv("▾", schedDim(), 13, true);
            top.addView(chev);

            final LinearLayout detail = new LinearLayout(this);
            detail.setOrientation(LinearLayout.VERTICAL);
            detail.setPadding(dp(10), dp(6), dp(10), dp(9));
            detail.setVisibility(View.GONE);
            if (!e.sat.isEmpty()) detail.addView(tv("📡  " + Lang.t(this, "schedSatellite") + ": " + e.sat, schedDim(), 12, false));
            if (!e.tunings.isEmpty()) {
                TextView tp = tv("📶  " + Lang.t(this, "schedTunings") + ": " + e.tunings, SCHED_BLUE, 12, true);
                tp.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
                detail.addView(tp);
            }
            String cov = e.coverage;
            String flag = e.local ? Lang.t(this, "localCoverage")
                    : e.online ? Lang.t(this, "onlineCoverage")
                    : e.limited ? Lang.t(this, "limitedCoverage") : "";
            if (!flag.isEmpty()) detail.addView(tv("📺  " + Lang.t(this, "schedCoverage") + ": " + flag, SCHED_BLUE, 12, false));
            if (!cov.isEmpty()) detail.addView(tv(cov, schedDim(), 11, false));
            if (detail.getChildCount() == 0) detail.addView(tv(Lang.t(this, "schedNoChannelDetails"), schedDim(), 11, false));

            top.setOnClickListener(v -> {
                boolean open = detail.getVisibility() != View.VISIBLE;
                detail.setVisibility(open ? View.VISIBLE : View.GONE);
                chev.setText(open ? "▴" : "▾");
            });
            card.addView(top, new LinearLayout.LayoutParams(-1, -2));
            card.addView(detail, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
            cp.setMargins(0, dp(5), 0, 0);
            host.addView(card, cp);
        }
        if (shown == 0) {
            TextView none = tv(Lang.t(this, "schedNoChannelsRecorded"), schedDim(), 12, false);
            none.setGravity(Gravity.CENTER);
            none.setPadding(0, dp(10), 0, dp(10));
            host.addView(none);
        }
    }

    private void fillEpg() {
        if (epgHost == null) return;
        int keepY = schedScroll == null ? 0 : schedScroll.getScrollY();
        rememberHScrolls(epgHost);
        fillEpgInner();
        restoreHScrolls(epgHost);
        if (schedScroll != null) schedScroll.post(() -> schedScroll.scrollTo(0, keepY));
    }

    private void fillEpgInner() {
        if (epgHost == null) return;
        epgHost.removeAllViews();
        boolean en = Lang.isEn(this);
        epgToday = EpgClient.date(0);
        if (epgDay == null || epgDay.isEmpty() || !epgDay.equals(EpgClient.date(epgDayOffset))) {
            epgDay = EpgClient.date(epgDayOffset);
        }
        schedHint.setText(EpgClient.isFetching() ? Lang.t(this, "updating") : Lang.t(this, "epgTimeNote"));

        String json = EpgClient.cached(this);
        JSONObject daysMap = null;
        if (json != null) {
            try { daysMap = EpgClient.daysOf(json, en); } catch (Exception ignored) { daysMap = null; }
        }
        // 1.49: available days = the 4 guide days plus any extra day epg.json carries (up to 7)
        int dayCount = EpgClient.DAYS;
        if (daysMap != null) {
            while (dayCount < 7 && daysMap.has(EpgClient.date(dayCount))) dayCount++;
        }
        if (epgDayOffset >= dayCount) {
            epgDayOffset = dayCount - 1;
            epgDay = EpgClient.date(epgDayOffset);
        }
        if (epgDayOffset != 0) eventsLiveOnly = false;

        // day tabs (today / tomorrow / day after / the days the guide offers)
        HorizontalScrollView dayScroll = new HorizontalScrollView(this);
        dayScroll.setTag("epgDay");
        dayScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout dayRow = new LinearLayout(this);
        dayRow.setOrientation(LinearLayout.HORIZONTAL);
        dayRow.setPadding(dp(2), dp(4), dp(2), dp(6));
        for (int d = 0; d < dayCount; d++) {
            final int off = d;
            String date = EpgClient.date(off);
            String label;
            if (off == 0) label = Lang.t(this, "today");
            else if (off == 1) label = Lang.t(this, "tomorrow");
            else if (off == 2) label = Lang.t(this, "dayAfter");
            else label = EpgClient.dayTabLabel(date, en);
            TextView tab = tv(label, off == epgDayOffset ? 0xFFFFFFFF : DIM, 12.5f, off == epgDayOffset);
            tab.setGravity(Gravity.CENTER);
            tab.setSingleLine(true);
            tab.setPadding(dp(13), dp(8), dp(13), dp(8));
            tab.setBackground(off == epgDayOffset ? orangePill(18) : borderBox(LINE, CARD, 1, 18));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMargins(0, 0, dp(7), 0);
            dayRow.addView(tab, lp);
            tab.setOnClickListener(v -> {
                epgDayOffset = off;
                epgDay = EpgClient.date(off);
                // 1.49: switching the day keeps «الأحداث المباشرة» open and shows that day's
                // live events. «مباشر» means airing right now (today only), so it clears.
                if (off != 0) { epgLiveOnly = false; eventsLiveOnly = false; }
                // 1.43: switch immediately to the chosen day; refresh only in the background if stale.
                if (!EpgClient.isFetching()) EpgClient.refresh(this, scheduleReady);
                fillEpg();
            });
        }
        dayScroll.addView(dayRow);
        epgHost.addView(dayScroll, new LinearLayout.LayoutParams(-1, -2));

        if (json == null && !epgLiveEvents) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.setBackground(borderBox(schedLine(), schedCard(), 1, 16));
            box.setPadding(dp(14), dp(26), dp(14), dp(26));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
            bp.setMargins(0, dp(10), 0, 0);
            epgHost.addView(box, bp);
            ProgressBar pb = new ProgressBar(this);
            pb.setIndeterminate(true);
            box.addView(pb, new LinearLayout.LayoutParams(dp(34), dp(34)));
            TextView msg = tv(EpgClient.isFetching() ? Lang.t(this, "epgLoading") : Lang.t(this, "epgNoData"), DIM, 13, false);
            msg.setGravity(Gravity.CENTER);
            msg.setPadding(0, dp(10), 0, dp(4));
            box.addView(msg);
            if (!EpgClient.isFetching()) {
                TextView retry = tv(Lang.t(this, "epgRetry"), ORANGE2, 14, true);
                retry.setPadding(dp(10), dp(8), dp(10), dp(4));
                retry.setOnClickListener(v -> { EpgClient.forceRefresh(this, scheduleReady); fillEpg(); });
                box.addView(retry);
            }
            return;
        }

        JSONArray items = new JSONArray();
        if (json != null) {
            try {
                JSONObject dayObj = daysMap == null ? null : daysMap.optJSONObject(epgDay);
                items = dayObj == null ? new JSONArray() : dayObj.optJSONArray("items");
                if (items == null) items = new JSONArray();
            } catch (Exception e) {
                items = new JSONArray();
            }
            // 1.47: the Arabic guide must never show a Latin title, whatever the cache holds.
            if (!en) {
                for (int i = 0; i < items.length(); i++) {
                    JSONObject o = items.optJSONObject(i);
                    if (o == null) continue;
                    try {
                        String t = o.optString("title", "");
                        if (EpgAr.hasLatin(t)) o.put("title", EpgAr.translate(t));
                        String c = o.optString("category", "");
                        if (EpgAr.hasLatin(c)) o.put("category", EpgAr.translate(c));
                    } catch (Exception ignored) { }
                }
            }
        }

        java.util.LinkedHashMap<String, List<JSONObject>> byChannel = new java.util.LinkedHashMap<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject o = items.optJSONObject(i);
            if (o == null) continue;
            String key = o.optString("channel");
            List<JSONObject> list = byChannel.get(key);
            if (list == null) { list = new ArrayList<>(); byChannel.put(key, list); }
            list.add(o);
        }
        for (List<JSONObject> list : byChannel.values()) {
            java.util.Collections.sort(list, (a, b) -> Long.compare(a.optLong("start"), b.optLong("start")));
        }

        List<String> guideChannels = new ArrayList<>();
        for (String name : Channels.NAMES) {
            if (EpgClient.hasSource(name)) guideChannels.add(name);
        }

        // 1.46: the channel-type filter was removed (owner request); the league filter stays.
        List<GuideKinds.Option> leagueOpts = GuideKinds.leaguesPresent(byChannel);
        if (!leagueOpts.isEmpty()) {
            epgHost.addView(epgFilterRow(Lang.t(this, "epgFilterLeague"), leagueOpts, epgLeagueFilter, key -> {
                epgLeagueFilter = key;
                fillEpg();
            }), epgFilterParams());
        }
        // 1.49: «الأحداث المباشرة» + its own «مباشر» filter (or the channel guide's «مباشر»).
        if (!byChannel.isEmpty() || epgLiveEvents) {
            epgHost.addView(epgLiveFilterRow(), epgFilterParams());
        }

        if (!epgLiveEvents) {
            // channel chips: the approved EPG names (Fox FM 1..9, StarzPlay, Alkass, Xtra, EN, FR)
            HorizontalScrollView chScroll = new HorizontalScrollView(this);
            chScroll.setTag("epgChannel");
            chScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout chRow = new LinearLayout(this);
            chRow.setOrientation(LinearLayout.HORIZONTAL);
            chRow.setPadding(dp(2), dp(2), dp(2), dp(8));
            TextView all = tv(Lang.t(this, "epgAll"), epgChannel.isEmpty() ? 0xFFFFFFFF : DIM, 12f, epgChannel.isEmpty());
            all.setGravity(Gravity.CENTER);
            all.setSingleLine(true);
            all.setPadding(dp(12), dp(7), dp(12), dp(7));
            all.setBackground(epgChannel.isEmpty() ? orangePill(17) : borderBox(LINE, CARD, 1, 17));
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-2, -2);
            alp.setMargins(0, 0, dp(6), 0);
            chRow.addView(all, alp);
            all.setOnClickListener(v -> { epgChannel = ""; epgLiveOnly = false; fillEpg(); });
            for (final String name : guideChannels) {
                boolean on = name.equals(epgChannel);
                TextView chip = tv(EpgClient.epgDisplayName(name), on ? 0xFFFFFFFF : DIM, 12f, on);
                chip.setGravity(Gravity.CENTER);
                chip.setSingleLine(true);
                chip.setPadding(dp(12), dp(7), dp(12), dp(7));
                chip.setBackground(on ? orangePill(17) : borderBox(LINE, CARD, 1, 17));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.setMargins(0, 0, dp(6), 0);
                chRow.addView(chip, lp);
                chip.setOnClickListener(v -> { epgChannel = name; fillEpg(); });
            }
            chScroll.addView(chRow);
            epgHost.addView(chScroll, new LinearLayout.LayoutParams(-1, -2));
        }

        if (epgChannel.isEmpty()) epgLiveOnly = false;
        long now = System.currentTimeMillis();
        if (epgLiveEvents) {
            epgHost.addView(epgLiveEventsCard(daysMap, now, en), epgCardParams());
            return;
        }
        boolean filtering = (epgLeagueFilter != null && !epgLeagueFilter.isEmpty()) || epgLiveOnly;
        if (!epgChannel.isEmpty()) {
            String key = EpgClient.guideKeyForChannel(epgChannel);
            List<JSONObject> raw = key == null ? null : byChannel.get(key);
            List<JSONObject> list = epgVisibleItems(raw, now);
            epgHost.addView(epgChannelCard(epgChannel, list, now, en, true), epgCardParams());
            if (key == null || list.isEmpty()) {
                TextView nd = tv(Lang.t(this, key != null && epgLiveOnly ? "epgNoLive" : "epgNoGuide"), DIM, 13, false);
                nd.setGravity(Gravity.CENTER);
                nd.setPadding(0, dp(18), 0, dp(18));
                epgHost.addView(nd);
            }
            return;
        }

        if (byChannel.isEmpty()) {
            TextView nd = tv(Lang.t(this, "epgNoData"), DIM, 13, false);
            nd.setGravity(Gravity.CENTER);
            nd.setPadding(0, dp(22), 0, dp(22));
            epgHost.addView(nd);
            return;
        }
        boolean anyCard = false;
        for (String name : guideChannels) {
            String key = EpgClient.guideKeyForChannel(name);
            List<JSONObject> list = epgVisibleItems(key == null ? null : byChannel.get(key), now);
            if (filtering && list.isEmpty()) continue;
            epgHost.addView(epgChannelCard(name, list, now, en, false), epgCardParams());
            anyCard = true;
        }
        if (!anyCard) {
            TextView nd = tv(Lang.t(this, epgLiveOnly ? "epgNoLive" : "epgNoData"), DIM, 13, false);
            nd.setGravity(Gravity.CENTER);
            nd.setPadding(0, dp(22), 0, dp(22));
            epgHost.addView(nd);
        }
    }

    /** 1.46: the league filter is applied to a channel's programmes; 1.48 adds the «مباشر» toggle. */
    private List<JSONObject> epgVisibleItems(List<JSONObject> source, long now) {
        List<JSONObject> out = new ArrayList<>();
        if (source == null) return out;
        for (JSONObject o : source) {
            if (o == null) continue;
            if (epgLeagueFilter != null && !epgLeagueFilter.isEmpty()
                    && !epgLeagueFilter.equals(GuideKinds.leagueKey(o))) continue;
            if (epgLiveOnly) {
                long start = o.optLong("start");
                long end = o.optLong("end");
                if (start > now || now >= end) continue;
            }
            out.add(o);
        }
        return out;
    }

    /** 1.49: «الأحداث المباشرة» chip + a separate «مباشر» chip (events airing now / channel airing now). */
    private View epgLiveFilterRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setPadding(dp(2), 0, dp(2), dp(2));

        LinearLayout eventsChip = new LinearLayout(this);
        eventsChip.setOrientation(LinearLayout.HORIZONTAL);
        eventsChip.setGravity(Gravity.CENTER_VERTICAL);
        eventsChip.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        eventsChip.setPadding(dp(11), dp(6), dp(11), dp(6));
        eventsChip.setBackground(epgLiveEvents ? orangePill(16) : borderBox(LINE, CARD, 1, 16));
        eventsChip.addView(dotView(epgLiveEvents ? WHITE : RED, 7));
        TextView eventsLabel = tv(Lang.t(this, "epgLiveEvents"), epgLiveEvents ? WHITE : TEXT, 11.5f, epgLiveEvents);
        eventsLabel.setSingleLine(true);
        eventsLabel.setPadding(dp(5), 0, 0, 0);
        eventsChip.addView(eventsLabel);
        eventsChip.setOnClickListener(v -> {
            epgLiveEvents = !epgLiveEvents;
            if (!epgLiveEvents) eventsLiveOnly = false;
            fillEpg();
        });
        row.addView(eventsChip, new LinearLayout.LayoutParams(-2, -2));

        // «مباشر»: in the live-events list = only events airing right now;
        // in a selected channel's guide = only that channel's programmes airing right now (1.48).
        boolean showEventsLive = epgLiveEvents;
        boolean showChannelLive = !epgLiveEvents && !epgChannel.isEmpty();
        if (showEventsLive || showChannelLive) {
            final boolean on = showEventsLive ? eventsLiveOnly : epgLiveOnly;
            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            chip.setPadding(dp(11), dp(6), dp(11), dp(6));
            chip.setBackground(on ? orangePill(16) : borderBox(LINE, CARD, 1, 16));
            chip.addView(dotView(on ? WHITE : RED, 7));
            TextView label = tv(Lang.t(this, "live"), on ? WHITE : TEXT, 11.5f, on);
            label.setSingleLine(true);
            label.setPadding(dp(5), 0, 0, 0);
            chip.addView(label);
            chip.setOnClickListener(v -> {
                if (epgLiveEvents) {
                    eventsLiveOnly = !eventsLiveOnly;
                    if (eventsLiveOnly) {
                        epgDayOffset = 0;
                        epgDay = EpgClient.date(0);
                    }
                } else {
                    epgLiveOnly = !epgLiveOnly;
                    if (epgLiveOnly) {
                        epgDayOffset = 0;
                        epgDay = EpgClient.date(0);
                    }
                }
                fillEpg();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = dp(6);
            row.addView(chip, lp);
        }
        return row;
    }

    private JSONArray cachedScheduleMatches() {
        String s = ScheduleClient.cached(this);
        if (s == null) return null;
        try { return new JSONObject(s).optJSONArray("matches"); } catch (Exception e) { return null; }
    }

    /** 1.49: the chosen day's live matches/events (true live only: no repeats, no ordinary shows). */
    private View epgLiveEventsCard(JSONObject daysMap, long now, boolean en) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(borderBox(schedLine(), schedCard(), 1, 16));
        card.setPadding(dp(12), dp(12), dp(12), dp(12));

        JSONArray scheduleMatches = cachedScheduleMatches();
        List<LiveEvents.Event> all = LiveEvents.forDay(daysMap, scheduleMatches, epgDay, en, now,
                java.util.TimeZone.getDefault());
        List<LiveEvents.Event> live = LiveEvents.filter(all, epgLeagueFilter, eventsLiveOnly);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        head.addView(dotView(RED, 8));
        TextView title = tv(Lang.t(this, "epgLiveEvents"), schedText(), 15, true);
        title.setPadding(dp(7), 0, dp(6), 0);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        String dayLabel;
        if (epgDayOffset == 0) dayLabel = Lang.t(this, "today");
        else if (epgDayOffset == 1) dayLabel = Lang.t(this, "tomorrow");
        else if (epgDayOffset == 2) dayLabel = Lang.t(this, "dayAfter");
        else dayLabel = EpgClient.dayTabLabel(epgDay, en);
        TextView dayTv = tv(dayLabel, DIM, 11, false);
        dayTv.setPadding(0, 0, dp(6), 0);
        head.addView(dayTv);
        TextView cnt = tv(String.valueOf(live.size()), DIM, 11, false);
        head.addView(cnt);
        card.addView(head, new LinearLayout.LayoutParams(-1, -2));

        if (live.isEmpty()) {
            String msgKey = eventsLiveOnly ? "epgNoLiveNowEvents"
                    : (epgDayOffset == 0 ? "epgNoLiveEvents" : "epgNoLiveEventsDay");
            TextView nd = tv(Lang.t(this, msgKey), DIM, 13, false);
            nd.setGravity(Gravity.CENTER);
            nd.setPadding(0, dp(18), 0, dp(10));
            card.addView(nd, new LinearLayout.LayoutParams(-1, -2));
            return card;
        }
        for (LiveEvents.Event e : live) {
            card.addView(epgLiveEventRow(e, now, en), epgRowParams());
        }
        return card;
    }

    private View epgLiveEventRow(LiveEvents.Event e, long now, boolean en) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(9), dp(10), dp(9));
        row.setBackground(e.liveNow ? borderBox(ORANGE, schedCard2(), 2, 12)
                : borderBox(schedLine(), schedCard2(), 1, 12));

        LinearLayout timeCol = new LinearLayout(this);
        timeCol.setOrientation(LinearLayout.VERTICAL);
        timeCol.setGravity(Gravity.CENTER);
        TextView st = tv(EpgClient.timeLabel(e.start, en), e.liveNow ? ORANGE2 : SCHED_TIME, 13, true);
        st.setGravity(Gravity.CENTER);
        timeCol.addView(st);
        if (!e.fromSchedule && e.end > e.start) {
            TextView enTv = tv(EpgClient.timeLabel(e.end, en), schedDim(), 10.5f, false);
            enTv.setGravity(Gravity.CENTER);
            timeCol.addView(enTv);
        }
        row.addView(timeCol, new LinearLayout.LayoutParams(dp(54), -2));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(en ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
        col.setPadding(dp(8), 0, 0, 0);
        TextView title = tv(e.title, schedText(), 13, true);
        title.setMaxLines(3);
        col.addView(title, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout tags = new LinearLayout(this);
        tags.setOrientation(LinearLayout.HORIZONTAL);
        tags.setLayoutDirection(en ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
        tags.setGravity(Gravity.CENTER_VERTICAL);
        tags.setPadding(0, dp(4), 0, 0);
        if (e.liveNow) {
            TextView liveTag = tv(Lang.t(this, "epgNow"), 0xFFFFFFFF, 10, true);
            liveTag.setPadding(dp(7), dp(2), dp(7), dp(2));
            liveTag.setBackground(orangePill(9));
            tags.addView(liveTag);
        }
        String chLabel = e.channelLabel();
        if (!chLabel.isEmpty()) {
            TextView chTag = tv(chLabel, schedText(), 10, true);
            chTag.setSingleLine(true);
            chTag.setEllipsize(android.text.TextUtils.TruncateAt.END);
            chTag.setPadding(dp(7), dp(2), dp(7), dp(2));
            chTag.setBackground(borderBox(schedLine(), schedCard(), 1, 9));
            LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(-2, -2);
            chLp.leftMargin = dp(5);
            tags.addView(chTag, chLp);
        }
        String league = e.leagueLabel == null ? "" : e.leagueLabel;
        if (!league.isEmpty()) {
            TextView cat = tv(league, schedDim(), 10, false);
            cat.setPadding(dp(6), 0, 0, 0);
            tags.addView(cat);
        }
        col.addView(tags, new LinearLayout.LayoutParams(-1, -2));
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    /** One horizontal filter chip row (label + الكل + options). */
    private interface TextPick { void pick(String key); }

    private View epgFilterRow(String label, List<GuideKinds.Option> options, String selected,
                              TextPick onPick) {
        return chipFilterRow(label, Lang.t(this, "epgAll"), options, selected, onPick);
    }

    /** Horizontal chip row: label + the all-option + one chip per option. */
    private View chipFilterRow(String label, String allLabel, List<GuideKinds.Option> options, String selected,
                               TextPick onPick) {
        boolean en = Lang.isEn(this);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), 0, dp(2), dp(2));
        TextView lab = tv(label + ":", DIM, 11.5f, true);
        lab.setSingleLine(true);
        lab.setPadding(0, 0, dp(6), 0);
        row.addView(lab);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setTag("filter:" + label);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        boolean allOn = selected == null || selected.isEmpty();
        TextView all = tv(allLabel, allOn ? 0xFFFFFFFF : DIM, 11.5f, allOn);
        all.setGravity(Gravity.CENTER);
        all.setSingleLine(true);
        all.setPadding(dp(11), dp(6), dp(11), dp(6));
        all.setBackground(allOn ? orangePill(16) : borderBox(LINE, CARD, 1, 16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(0, 0, dp(5), 0);
        chips.addView(all, lp);
        all.setOnClickListener(v -> onPick.pick(""));
        for (final GuideKinds.Option o : options) {
            boolean on = o.key.equals(selected);
            TextView chip = tv(o.label(en), on ? 0xFFFFFFFF : DIM, 11.5f, on);
            chip.setGravity(Gravity.CENTER);
            chip.setSingleLine(true);
            chip.setPadding(dp(11), dp(6), dp(11), dp(6));
            chip.setBackground(on ? orangePill(16) : borderBox(LINE, CARD, 1, 16));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
            cp.setMargins(0, 0, dp(5), 0);
            chips.addView(chip, cp);
            chip.setOnClickListener(v -> onPick.pick(o.key));
        }
        scroll.addView(chips);
        row.addView(scroll, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    private LinearLayout.LayoutParams epgFilterParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(2), 0, dp(4));
        return lp;
    }

    private LinearLayout.LayoutParams epgCardParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(8), 0, 0);
        return lp;
    }


    private java.util.Map<String,String> epgLogoMap = null;
    private java.util.Map<String,String> epgLogoMap() {
        if (epgLogoMap != null) return epgLogoMap;
        java.util.Map<String,String> m = new java.util.HashMap<>();
        try {
            java.io.InputStream is = getAssets().open("channel_names.json");
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096]; int r;
            while ((r = is.read(b)) > 0) bo.write(b, 0, r);
            is.close();
            org.json.JSONObject root = new org.json.JSONObject(bo.toString("UTF-8"));
            java.util.Iterator<String> it = root.keys();
            while (it.hasNext()) {
                String k = it.next();
                Object v = root.opt(k);
                if (v instanceof org.json.JSONObject) {
                    org.json.JSONObject o = (org.json.JSONObject) v;
                    String nm = o.optString("n", "").trim();
                    String ic = o.optString("i", "").trim();
                    if (!nm.isEmpty() && !ic.isEmpty()) {
                        m.put(nm.toLowerCase(Locale.ROOT), ic.startsWith("http") ? ic : ("https://live-feed.net" + ic));
                    }
                }
            }
        } catch (Throwable ignored) { }
        epgLogoMap = m;
        return m;
    }
    /** 1.5.73: real channel badge for EPG channel cards (falls back to the initial when absent). */
    private String epgLogoUrl(String name) {
        if (name == null) return "";
        String n = name.trim();
        String low = n.toLowerCase(Locale.ROOT);
        if (low.startsWith("fox fm") || low.startsWith("fox sports") || low.equals("fox")) return isDark ? "res:logo_dark" : "res:logo_light";
        String mapped = epgLogoMap().get(n.toLowerCase(Locale.ROOT));
        if (mapped != null && !mapped.isEmpty()) return mapped;
        try {
            if (n.startsWith("beIN SPORTS ")) {
                int k = Integer.parseInt(n.substring("beIN SPORTS ".length()).trim());
                if (k >= 1 && k <= 9) return "https://live-feed.net/static/schedule-icons/channels/BS" + k + ".svg?v=1774809244";
            }
            if (n.startsWith("beIN XTRA ")) {
                int k = Integer.parseInt(n.substring("beIN XTRA ".length()).trim());
                if (k >= 1 && k <= 3) return "https://live-feed.net/static/schedule-icons/channels/BeIn%20Sports%20Xtra%20" + k + ".png?v=1774809721";
            }
            if (n.equals("beIN 1 English")) return "https://live-feed.net/static/schedule-icons/channels/BS1.svg?v=1774809244";
            if (n.equals("beIN 2 English")) return "https://live-feed.net/static/schedule-icons/channels/BS2.svg?v=1774809244";
            if (n.equals("beIN 1 French")) return "https://live-feed.net/static/schedule-icons/channels/BeIn%20Sports%20French%201.png?v=1774809716";
            if (n.equals("beIN 2 French")) return "https://live-feed.net/static/schedule-icons/channels/BeIn%20Sports%20French%202.png?v=1774809716";
            if (n.equals("STARZPLAY Sports 1")) return "https://live-feed.net/static/schedule-icons/channels/Starzplay_Sport_1.png?v=1775377493";
            if (n.equals("STARZPLAY Sports 2")) return "https://live-feed.net/static/schedule-icons/channels/Starzplay_Sport_2.png?v=1775377493";
        } catch (Exception ignored) { }
        return "";
    }

    private View epgChannelCard(final String channelName, final List<JSONObject> list,
                                long now, boolean en, boolean full) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(borderBox(schedLine(), schedCard(), 1, 16));
        card.setPadding(dp(12), dp(12), dp(12), dp(12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        View badge = channelLogoBox(epgLogoUrl(channelName), channelName, 34);
        head.addView(badge, new LinearLayout.LayoutParams(dp(34), dp(34)));
        TextView name = tv(EpgClient.epgDisplayName(channelName),
                schedText(), 15, true);
        name.setPadding(dp(10), 0, dp(6), 0);
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        String count = list.isEmpty() ? Lang.t(this, epgLiveOnly ? "epgNoLive" : "epgNoGuide")
                : (list.size() + (en ? " programmes" : " برنامج"));
        TextView cnt = tv(count, DIM, 11, false);
        head.addView(cnt);
        card.addView(head, new LinearLayout.LayoutParams(-1, -2));

        if (list.isEmpty()) return card;

        JSONObject current = null;
        int currentIdx = -1;
        for (int i = 0; i < list.size(); i++) {
            JSONObject p = list.get(i);
            if (p.optLong("start") <= now && now < p.optLong("end")) { current = p; currentIdx = i; break; }
        }
        JSONObject next = null;
        if (current == null) {
            for (JSONObject p : list) {
                if (p.optLong("start") > now) { next = p; break; }
            }
        }
        int first = currentIdx >= 0 ? currentIdx : (next != null ? list.indexOf(next) : 0);
        int show = full ? list.size() : Math.min(list.size(), first + 3);
        if (!full && first > 0 && currentIdx < 0) show = Math.min(list.size(), first + 2);
        int added = 0;
        for (int i = first; i < show; i++) {
            JSONObject p = list.get(i);
            boolean isNow = currentIdx == i;
            card.addView(epgProgramRow(p, isNow, en), epgRowParams());
            added++;
        }
        if (!full && first + added < list.size()) {
            final TextView more = tv(Lang.t(this, "epgShowAll"), ORANGE2, 12.5f, true);
            more.setGravity(Gravity.CENTER);
            more.setPadding(dp(8), dp(9), dp(8), dp(2));
            more.setOnClickListener(v -> { epgChannel = channelName; fillEpg(); });
            card.addView(more, new LinearLayout.LayoutParams(-1, -2));
        }
        return card;
    }

    private LinearLayout.LayoutParams epgRowParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(7), 0, 0);
        return lp;
    }

    private View epgProgramRow(JSONObject p, boolean now, boolean en) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(9), dp(10), dp(9));
        row.setBackground(now ? borderBox(ORANGE, schedCard2(), 2, 12) : borderBox(schedLine(), schedCard2(), 1, 12));

        long start = p.optLong("start");
        long end = p.optLong("end");
        LinearLayout timeCol = new LinearLayout(this);
        timeCol.setOrientation(LinearLayout.VERTICAL);
        timeCol.setGravity(Gravity.CENTER);
        TextView st = tv(EpgClient.timeLabel(start, en), now ? ORANGE2 : SCHED_TIME, 13, true);
        st.setGravity(Gravity.CENTER);
        TextView enTv = tv(EpgClient.timeLabel(end, en), schedDim(), 10.5f, false);
        enTv.setGravity(Gravity.CENTER);
        timeCol.addView(st);
        timeCol.addView(enTv);
        row.addView(timeCol, new LinearLayout.LayoutParams(dp(54), -2));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(en ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
        col.setPadding(dp(8), 0, 0, 0);
        TextView title = tv(EpgClient.displayText(p.optString("title"), en), schedText(), 13, now);
        title.setMaxLines(3);
        col.addView(title, new LinearLayout.LayoutParams(-1, -2));
        String category = EpgClient.displayText(p.optString("category", ""), en);
        if (now || p.optBoolean("live", false)) {
            LinearLayout tags = new LinearLayout(this);
            tags.setOrientation(LinearLayout.HORIZONTAL);
            tags.setPadding(0, dp(4), 0, 0);
            if (now) {
                TextView live = tv(Lang.t(this, "epgNow"), 0xFFFFFFFF, 10, true);
                live.setPadding(dp(7), dp(2), dp(7), dp(2));
                live.setBackground(orangePill(9));
                tags.addView(live);
            }
            if (!category.isEmpty()) {
                TextView cat = tv(category, schedDim(), 10, false);
                cat.setPadding(dp(6), dp(2), 0, dp(2));
                tags.addView(cat);
            }
            col.addView(tags);
        } else if (!category.isEmpty()) {
            TextView cat = tv(category, schedDim(), 10, false);
            cat.setPadding(0, dp(3), 0, 0);
            col.addView(cat);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    private String channelInitial(String name) {
        if (name == null) return "?";
        String n = name.startsWith("FoX FM ") ? name.substring(7) : name;
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            if (Character.isLetterOrDigit(c)) return String.valueOf(Character.toUpperCase(c));
        }
        return "?";
    }

    /** White rounded/circular logo holder with a letter fallback until the image loads. */
    private View logoBox(String url, String name, int sizeDp, boolean circular) {
        FrameLayout box = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        if (circular) g.setShape(GradientDrawable.OVAL);
        else g.setCornerRadius(dp(Math.max(6, sizeDp / 4)));
        g.setColor(WHITE);
        g.setStroke(dp(1), 0xFFDDE3EE);
        box.setBackground(g);

        TextView fb = tv(logoInitial(name), 0xFF475569, Math.max(11f, sizeDp * 0.42f), true);
        fb.setGravity(Gravity.CENTER);
        box.addView(fb, new FrameLayout.LayoutParams(-1, -1));

        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        if (url != null && url.startsWith("res:")) {
            try {
                String rn = url.substring(4);
                int rid = "logo_light".equals(rn) ? R.drawable.logo_light : R.drawable.logo_dark;
                android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeResource(getResources(), rid);
                if (bm != null) { iv.setImageBitmap(bm); fb.setVisibility(View.GONE); }
            } catch (Throwable ignored) { }
            box.setBackground(null);
            box.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            return box;
        }
        if (url != null && url.startsWith("asset:")) {
            try {
                java.io.InputStream in = getAssets().open(url.substring(6));
                android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeStream(in);
                in.close();
                if (bm != null) { iv.setImageBitmap(bm); fb.setVisibility(View.GONE); }
            } catch (Throwable ignored) { }
            box.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            return box;
        }
        int pad = dp(Math.max(2, sizeDp / 8));
        iv.setPadding(pad, pad, pad, pad);
        box.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        box.setContentDescription(name);
        LogoLoader.load(iv, url, fb, sizeDp);
        return box;
    }

    /** 1.38: channel logo holder. Dark near-black by default so white/transparent channel logos show
     *  clearly and the letter fallback is readable; when the loaded bitmap itself is a dark mark
     *  (e.g. Solo Calcio or Thmanyah's black SVG) the holder switches to white for contrast. */
    private View channelLogoBox(String url, String name, int sizeDp) {
        final int darkBg = 0xFF0B0F17, darkLine = 0xFF2B3547, lightText = 0xFFE5EAF2;
        final FrameLayout box = new FrameLayout(this);
        final GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(Math.max(6, sizeDp / 4)));
        g.setColor(isDark ? darkBg : WHITE);
        g.setStroke(dp(1), isDark ? darkLine : 0xFFDDE3EE);
        box.setBackground(g);

        final TextView fb = tv(logoInitial(name), lightText, Math.max(11f, sizeDp * 0.42f), true);
        fb.setGravity(Gravity.CENTER);
        box.addView(fb, new FrameLayout.LayoutParams(-1, -1));

        ImageView iv = new ImageView(this);
        if (url != null && url.startsWith("res:")) {
            try {
                String rn = url.substring(4);
                int rid = "logo_light".equals(rn) ? R.drawable.logo_light : R.drawable.logo_dark;
                android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeResource(getResources(), rid);
                if (bm != null) { iv.setImageBitmap(bm); fb.setVisibility(View.GONE); }
            } catch (Throwable ignored) { }
            box.setBackground(null);
            box.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            return box;
        }
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int pad = dp(Math.max(2, sizeDp / 8));
        iv.setPadding(pad, pad, pad, pad);
        box.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        box.setContentDescription(name);
        LogoLoader.load(iv, url, fb, sizeDp, bmp -> {
            if (LogoLoader.isLightLogo(bmp)) {
                g.setColor(darkBg);
                g.setStroke(dp(1), darkLine);
                fb.setTextColor(lightText);
            } else {
                g.setColor(WHITE);
                g.setStroke(dp(1), 0xFFDDE3EE);
                fb.setTextColor(0xFF475569);
            }
            box.setBackground(g);
        });
        return box;
    }

    private String logoInitial(String name) {
        if (name != null) {
            for (int i = 0; i < name.length(); i++) {
                char c = name.charAt(i);
                if (Character.isLetterOrDigit(c)) return String.valueOf(Character.toUpperCase(c));
            }
        }
        return "?";
    }

    private static boolean isMaskedName(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetterOrDigit(s.charAt(i))) return false;
        }
        return true;
    }

    private void buildSettings(LinearLayout p) {
        ScrollView sv = new ScrollView(this);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(20), dp(24), dp(20), dp(24));
        sv.addView(c);
        p.addView(sv, new LinearLayout.LayoutParams(-1, -1));
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER);
        IconView i = ico("gear", accent());
        head.addView(i, new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView t = tv(Lang.t(this, "settings"), TEXT, 20, true);
        t.setPadding(dp(8), 0, 0, 0);
        head.addView(t);
        c.addView(head, new LinearLayout.LayoutParams(-2, -2));

        LinearLayout themeRow = basePill(44);
        themeRow.setGravity(Gravity.CENTER_VERTICAL);
        themeLabel = tv(Lang.t(this, "darkMode") + " (" + themeModeLabel() + ")", TEXT, 13f, true);
        themeLabel.setMaxLines(2);
        themeRow.addView(themeLabel, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams lpTheme = new LinearLayout.LayoutParams(-2, -2);
        lpTheme.leftMargin = dp(6);
        themeRow.addView(buildThemePill(), lpTheme);
        LinearLayout.LayoutParams trp = new LinearLayout.LayoutParams(-1, dp(44));
        trp.setMargins(0, dp(20), 0, 0);
        c.addView(themeRow, trp);

        // 1.44: explicit language row (AR/EN) in Settings
        LinearLayout langRow = basePill(44);
        langRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView langLabel = tv(Lang.t(this, "language") + ": " + (Lang.isEn(this) ? "English" : "العربية"),
                TEXT, 14, true);
        langRow.addView(langLabel, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams lpLang = new LinearLayout.LayoutParams(-2, -2);
        lpLang.leftMargin = dp(6);
        langRow.addView(buildLangPill(), lpLang);
        LinearLayout.LayoutParams lrp = new LinearLayout.LayoutParams(-1, dp(44));
        lrp.setMargins(0, dp(10), 0, 0);
        c.addView(langRow, lrp);
        // 1.5.02: two separate token icons — Fox FM token and Anis FM token — each with its
        // own «جلب التوكن» button and its own get-token path.
        c.addView(tokenBlock(BRAND_FOX), margins(-1, -2, 12, 0, 0, 0));
        c.addView(tokenBlock(BRAND_ANIS), margins(-1, -2, 12, 0, 0, 0));

        // 1.5.38: the big update button moved next to the version line at the bottom.


        addFollowSection(c);

        // 1.5.09: the Fox FM logo and the explanatory lines were removed — only the version stays.
        // 1.5.38: version line with a small «تحديث» button right next to it.
        LinearLayout verRow = new LinearLayout(this);
        verRow.setOrientation(LinearLayout.HORIZONTAL);
        verRow.setGravity(Gravity.CENTER);
        verRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        verRow.setPadding(0, dp(24), 0, 0);
        TextView v = tv(versionLabel(), DIM, 15, false);
        v.setGravity(Gravity.CENTER);
        verRow.addView(v, new LinearLayout.LayoutParams(-2, -2));
        updateBtn = tv(Lang.t(this, "checkUpdate"), isDark ? 0xFFFFB067 : 0xFFD05A00, 12.5f, true);
        updateBtn.setGravity(Gravity.CENTER);
        updateBtn.setPadding(dp(12), dp(5), dp(12), dp(5));
        updateBtn.setBackground(borderBox(isDark ? 0xFF7A4A22 : 0xFFF0C9A4, isDark ? 0xFF1C130C : 0xFFFFF4E8, 1, 12));
        updateBtn.setOnClickListener(btn -> checkUpdateNow());
        LinearLayout.LayoutParams ublp = new LinearLayout.LayoutParams(-2, -2);
        ublp.setMargins(dp(10), 0, 0, 0);
        verRow.addView(updateBtn, ublp);
        c.addView(verRow, new LinearLayout.LayoutParams(-1, -2));
        // 1.5.29: designer credits under the version line.
        // 1.5.59: one credit line with the heart beside Yaman, in both languages
        TextView designed = tv("Designed by FoX FM & Yaman ❤️", DIM, 12.5f, false);
        designed.setGravity(Gravity.CENTER);
        designed.setPadding(0, dp(6), 0, 0);
        c.addView(designed);
    }

    /** 1.5.29: reads the real versionName so both languages always show the installed version. */
    private String versionLabel() {
        String vn = "";
        try {
            vn = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {}
        if (vn == null) vn = "";
        return Lang.isEn(this) ? ("FoX FM • " + vn) : ("FoX FM • الإصدار " + vn);
    }

    // ---------- updates (foxFM-updates repository) ----------

    /** Silent check on app open: at most once every 12 hours, no message when nothing is new. */
    private void checkUpdateSilently() {
        if (updateChecking || updateDownloading) return;
        if (!UpdateChecker.due(this)) return;
        updateChecking = true;
        new Thread(() -> {
            UpdateChecker.Info info = null;
            try { info = UpdateChecker.fetchLatest(); } catch (Exception ignored) { }
            UpdateChecker.markChecked(this);
            final UpdateChecker.Info found = info;
            runOnUiThread(() -> {
                updateChecking = false;
                if (isDestroyed() || found == null) return;
                if (found.versionCode <= UpdateChecker.currentVersionCode(this)) return;
                // 1.6.10 -> 1.6.11+: mandatory update gate; 1.6.10 itself remains optional.
                if (found.versionCode < 170) {
                    if (prefs().getInt("update_skip_code", 0) == found.versionCode) return;
                    showUpdateDialog(found);
                } else {
                    showForceUpdateDialog(found);
                }
            });
        }, "fox-update-check").start();
    }

    /** The «تحديث» button in Settings: checks now and reports the result. */
    private void checkUpdateNow() {
        if (updateDownloading) { toast("updateDownloading"); return; }
        if (updateChecking) { toast("updateChecking"); return; }
        updateChecking = true;
        Toast.makeText(this, Lang.t(this, "updateChecking"), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            UpdateChecker.Info info = null;
            try { info = UpdateChecker.fetchLatest(); } catch (Exception ignored) { }
            UpdateChecker.markChecked(this);
            final UpdateChecker.Info found = info;
            runOnUiThread(() -> {
                updateChecking = false;
                if (isDestroyed()) return;
                if (found == null) { toast("updateCheckFailed"); return; }
                if (found.versionCode <= UpdateChecker.currentVersionCode(this)) { toast("updateLatest"); return; }
                Toast.makeText(this, Lang.t(this, "updateFound"), Toast.LENGTH_SHORT).show();
                prefs().edit().remove("update_skip_code").apply();
                if (found.versionCode >= 170) showForceUpdateDialog(found);
                else showUpdateDialog(found);
            });
        }, "fox-update-check").start();
    }

    /** Mandatory update from 1.6.10 to 1.6.11+: single button, cannot be dismissed, blocks the app until updated. */
    private void showForceUpdateDialog(final UpdateChecker.Info info) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(18), dp(20), dp(14));
        box.setBackground(borderBox(isDark ? 0xFF3A2A1C : 0xFFEADBC8, isDark ? 0xFF17120E : 0xFFFFFFFF, 1, 18));
        TextView title = tv(Lang.t(this, "updateRequired"), TEXT, 16, true);
        box.addView(title);
        TextView line1 = tv(Lang.t(this, "updateNewVersion") + " " + info.versionName, ORANGE2, 14, true);
        line1.setPadding(0, dp(8), 0, 0);
        box.addView(line1);
        TextView line2 = tv(Lang.t(this, "youHaveVersion") + " " + UpdateChecker.currentVersionName(this), DIM, 12.5f, false);
        line2.setPadding(0, dp(3), 0, 0);
        box.addView(line2);
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.CENTER);
        btns.setPadding(0, dp(12), 0, 0);
        TextView now = tv(Lang.t(this, "updateNow"), isDark ? ORANGE2 : 0xFFD05A00, 14, true);
        now.setPadding(dp(18), dp(10), dp(18), dp(10));
        now.setOnClickListener(v -> downloadUpdate(info));
        btns.addView(now);
        box.addView(btns);
        Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dlg.setContentView(wrapDialogCard(box, 6, 6));
        dlg.setCancelable(false);
        dlg.setCanceledOnTouchOutside(false);
        android.view.Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.80f), android.view.WindowManager.LayoutParams.WRAP_CONTENT);
        }
        dlg.show();
    }

    private void showUpdateDialog(final UpdateChecker.Info info) {
        String msg = Lang.t(this, "updateNewVersion") + " " + info.versionName + "\n"
                + Lang.t(this, "youHaveVersion") + " " + UpdateChecker.currentVersionName(this);
        // 1.5.44: compact themed dialog — only the new version and the current one, no release notes.
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(18), dp(20), dp(14));
        box.setBackground(borderBox(isDark ? 0xFF3A2A1C : 0xFFEADBC8, isDark ? 0xFF17120E : 0xFFFFFFFF, 1, 18));
        TextView title = tv(Lang.t(this, "updateAvailable"), TEXT, 16, true);
        box.addView(title);
        TextView line1 = tv(Lang.t(this, "updateNewVersion") + " " + info.versionName, ORANGE2, 14, true);
        line1.setPadding(0, dp(8), 0, 0);
        box.addView(line1);
        TextView line2 = tv(Lang.t(this, "youHaveVersion") + " " + UpdateChecker.currentVersionName(this), DIM, 12.5f, false);
        line2.setPadding(0, dp(3), 0, 0);
        box.addView(line2);
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.END);
        btns.setPadding(0, dp(12), 0, 0);
        final Dialog[] holder = new Dialog[1];
        TextView later = tv(Lang.t(this, "updateLater"), DIM, 13, true);
        later.setPadding(dp(12), dp(8), dp(12), dp(8));
        later.setOnClickListener(v -> {
            prefs().edit().putInt("update_skip_code", info.versionCode).apply();
            if (holder[0] != null) holder[0].dismiss();
        });
        btns.addView(later);
        TextView now = tv(Lang.t(this, "updateNow"), isDark ? ORANGE2 : 0xFFD05A00, 13, true);
        now.setPadding(dp(12), dp(8), dp(12), dp(8));
        now.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            downloadUpdate(info);
        });
        btns.addView(now);
        box.addView(btns);
        Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dlg.setContentView(wrapDialogCard(box, 6, 6));
        android.view.Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.80f), android.view.WindowManager.LayoutParams.WRAP_CONTENT);
        }
        holder[0] = dlg;
        dlg.show();
    }

    private void downloadUpdate(final UpdateChecker.Info info) {
        if (updateDownloading) return;
        if (info.apkUrl == null || info.apkUrl.trim().isEmpty()) { toast("updateFailed"); return; }
        updateDownloading = true;
        final ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(0);
        final TextView msg = tv(Lang.t(this, "updateDownloading"), DIM, 13, false);
        LinearLayout boxv = new LinearLayout(this);
        boxv.setOrientation(LinearLayout.VERTICAL);
        boxv.setPadding(dp(20), dp(14), dp(20), dp(4));
        boxv.addView(msg);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.setMargins(0, dp(10), 0, 0);
        boxv.addView(bar, bp);
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(Lang.t(this, "updateDownloadingTitle"))
                .setView(boxv)
                .setCancelable(false)
                .create();
        dlg.show();
        new Thread(() -> {
            File file = null;
            try {
                file = UpdateChecker.download(this, info, (pct, done, total) ->
                        runOnUiThread(() -> {
                            if (isDestroyed()) return;
                            if (pct >= 0) bar.setProgress(pct);
                        }));
            } catch (Exception ignored) { }
            final File f = file;
            runOnUiThread(() -> {
                updateDownloading = false;
                try { if (dlg.isShowing()) dlg.dismiss(); } catch (Exception ignored) { }
                if (isDestroyed()) return;
                if (f == null || !f.exists()) { toast("updateFailed"); return; }
                installApk(f);
            });
        }, "fox-update-download").start();
    }

    /** Opens the Android installer; on Android 8+ first asks for the "install unknown apps" switch. */
    private void installApk(File apk) {
        if (UpdateChecker.needsInstallPermission(this)) {
            pendingInstallFile = apk;
            new AlertDialog.Builder(this)
                    .setTitle(Lang.t(this, "installPermTitle"))
                    .setMessage(Lang.t(this, "installPermText"))
                    .setNegativeButton(Lang.t(this, "cancel"), (d, w) -> pendingInstallFile = null)
                    .setPositiveButton(Lang.t(this, "openSettings"), (d, w) -> {
                        try { startActivity(UpdateChecker.installPermissionIntent(this)); }
                        catch (Exception e) { pendingInstallFile = null; toast("updateFailed"); }
                    })
                    .show();
            return;
        }
        try {
            UpdateChecker.install(this, apk);
            Toast.makeText(this, Lang.t(this, "updateInstallerOpened"), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            toast("updateFailed");
        }
    }

    // ---------- follow us (Telegram / Facebook) ----------

    /** Gradient button with a leading icon (used by «جلب التوكن»). */
    private LinearLayout iconActionRow(String iconKind, String text) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setGravity(Gravity.CENTER);
        row.setPadding(dp(12), dp(6), dp(12), dp(6));
        row.setMinimumHeight(dp(40));
        row.setBackground(gradientBox(ORANGE, ORANGE_LIGHT, 12));
        IconView ic = ico(iconKind, WHITE);
        row.addView(ic, new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView t = tv(text, WHITE, 13, true);
        t.setPadding(dp(8), 0, 0, 0);
        row.addView(t, new LinearLayout.LayoutParams(-2, -2));
        return row;
    }

    /** 1.45: shows where to get a token as two big tappable icons; 1.5.02 has one dialog
     *  for Fox FM (Telegram bot + vulpfm portal) and a separate one for Anis FM
     *  (@AnisFM_Tokens_bot + anisfm.pp.ua/get-token). */
    private void showGetTokenDialog() { try { showGetTokenDialog(BRAND_FOX); } catch (Throwable t) { logCrash(t); try { toast("tokenInvalid"); } catch (Throwable ignored) { } } }

    private void showGetTokenDialog(final int brand) {
        try {
            boolean anis = brand == BRAND_ANIS;
            int brandA = anis ? ANIS_BLUE_DEEP : ORANGE;
            int brandB = anis ? ANIS_BLUE : ORANGE2;
            int color = anis ? anisBlue() : ORANGE;
            LinearLayout wrap = new LinearLayout(this);
            wrap.setOrientation(LinearLayout.HORIZONTAL);
            wrap.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            wrap.setGravity(Gravity.CENTER);
            wrap.setPadding(dp(6), dp(8), dp(6), dp(4));

            LinearLayout left = tokenOption("telegram",
                    Lang.t(this, "getTokenBotLabel"),
                    anis ? Lang.t(this, "getTokenBotAnisHandle") : Lang.t(this, "getTokenBotHandle"),
                    anis ? "https://t.me/AnisFM_Tokens_bot" : "https://t.me/FoX_FM_Token_bot", color);
            LinearLayout.LayoutParams lpLeft = new LinearLayout.LayoutParams(0, -2, 1f);
            lpLeft.setMargins(0, 0, dp(5), 0);
            wrap.addView(left, lpLeft);

            LinearLayout right = tokenOption("globe",
                    Lang.t(this, "getTokenPortalLabel"),
                    anis ? Lang.t(this, "getTokenPortalAnisUrl") : Lang.t(this, "getTokenPortalUrl"),
                    anis ? "https://anisfm.pp.ua/get-token" : "https://vulpfm.cc/get-token", color);
            LinearLayout.LayoutParams lpRight = new LinearLayout.LayoutParams(0, -2, 1f);
            lpRight.setMargins(dp(5), 0, 0, 0);
            wrap.addView(right, lpRight);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(wrap);
            TextView note = tv(Lang.t(this, anis ? "getTokenNoteAnis" : "getTokenNote"), DIM, 12, false);
            note.setGravity(Gravity.CENTER);
            note.setPadding(dp(12), dp(2), dp(12), dp(8));
            col.addView(note, new LinearLayout.LayoutParams(-1, -2));

            final Dialog dialog = new Dialog(this);
            try { dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); } catch (Throwable ignored) { }
            LinearLayout root = new LinearLayout(this);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            root.setPadding(dp(16), dp(14), dp(16), dp(14));
            root.setBackground(box(CARD, 24));
            root.addView(tv(Lang.t(this, "getToken") + " — " + Lang.t(this, anis ? "tokenAnisTitle" : "tokenFoXTitle"), TEXT, 17, true), new LinearLayout.LayoutParams(-1, -2));
            root.addView(col, new LinearLayout.LayoutParams(-1, -2));
            TextView close = tv(Lang.t(this, "close"), WHITE, 13f, true);
            styleTokenBtn(close, brandA, brandB);
            close.setOnClickListener(v -> { try { dialog.dismiss(); } catch (Throwable ignored) { } });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, dp(42));
            clp.topMargin = dp(6);
            root.addView(close, clp);
            dialog.setContentView(wrapDialogCard(root, 12, 10));
            dialog.show();
            makeDialogFullWidth(dialog);
            try { if (dialog.getWindow() != null) dialog.getWindow().setDimAmount(0.65f); } catch (Throwable ignored) { }
        } catch (Throwable t) {
            logCrash(t);
            try { Toast.makeText(this, Lang.t(this, "tokenInvalid"), Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) { }
        }
    }

    private LinearLayout tokenOption(String iconKind, String label, String sub, final String url, int color) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(6), dp(14), dp(6), dp(12));
        box.setBackground(box(isDark ? 0xFF141A22 : 0xFFFFFFFF, 18));
        box.setClickable(true);
        box.setContentDescription(label + " " + sub);
        IconView ic = ico(iconKind, color);
        box.addView(ic, new LinearLayout.LayoutParams(dp(54), dp(54)));
        TextView t = tv(label, TEXT, 13.5f, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(8), 0, 0);
        box.addView(t, new LinearLayout.LayoutParams(-1, -2));
        TextView s = tv(sub, DIM, 10.5f, false);
        s.setGravity(Gravity.CENTER);
        s.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        s.setPadding(0, dp(2), 0, 0);
        box.addView(s, new LinearLayout.LayoutParams(-1, -2));
        box.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
            catch (android.content.ActivityNotFoundException ignored) { toast("mangoNoBrowser"); }
        });
        return box;
    }

    private void addFollowSection(LinearLayout c) {
        TextView title = sectTitle(Lang.t(this, "followUs"));
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.setMargins(0, dp(18), 0, 0);
        c.addView(title, tp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.setMargins(0, dp(4), 0, 0);
        c.addView(row, rp);

        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, dp(64), 1);
        left.setMargins(0, 0, dp(5), 0);
        row.addView(socialIcon("telegram", Lang.t(this, "telegram"), "https://t.me/FoXFmRadio"), left);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, dp(64), 1);
        right.setMargins(dp(5), 0, 0, 0);
        row.addView(socialIcon("facebook", Lang.t(this, "facebook"), "https://www.facebook.com/FoXFM/"), right);
    }

    /** 1.5.05: icon only — no platform name or handle text (same for both buttons). */
    private View socialIcon(String kind, String name, final String url) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setGravity(Gravity.CENTER);
        p.setBackground(borderBox(LINE, CARD, 1, 20));
        p.setContentDescription(name);
        p.setClickable(true);
        p.setFocusable(true);
        ImageView brand = new ImageView(this);
        brand.setImageResource("telegram".equals(kind) ? R.drawable.ic_telegram_brand : R.drawable.ic_facebook_brand);
        brand.setScaleType(ImageView.ScaleType.FIT_CENTER);
        p.addView(brand, new LinearLayout.LayoutParams(dp(42), dp(42)));
        p.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
            catch (android.content.ActivityNotFoundException ignored) { toast("mangoNoBrowser"); }
        });
        return p;
    }

    private void buildMango(LinearLayout p) {
        mangoBuilt = true;
        new MangoTab(this, session, isDark).build(p);
        p.setBackground(new HomeBackdropDrawable(isDark));
    }

    /** 1.42: MetaMango tab asks to jump to Settings when the listener token is missing. */
    void openSettingsTab() { selectTab(TAB_SETTINGS); }

    // ---------- token (Fox FM and Anis FM are two separate tokens/icons) ----------
    private View tokenBlock(final int brand) {
        boolean anis = brand == BRAND_ANIS;
        int color = anis ? anisBlue() : ORANGE;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = basePill(56);
        row.setMinimumHeight(dp(56));
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        ImageView icon = new ImageView(this);
        if (anis) icon.setImageResource(R.drawable.anis_logo_dark);
        else icon.setImageResource(isDark ? R.drawable.logo_dark : R.drawable.logo_light);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(icon, new LinearLayout.LayoutParams(dp(28), dp(28)));

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setGravity(Gravity.CENTER);
        mid.setPadding(dp(8), 0, dp(8), 0);
        // 1.5.21: brand name only (no «توكن», no audio count), big and centred.
        // 1.5.25: the small status line («تغيير التوكن»…) was removed too — the brand name alone.
        TextView title = tv(Lang.t(this, anis ? "tokenAnisTitle" : "tokenFoXTitle"), TEXT, 19f, true);
        title.setGravity(Gravity.CENTER);
        mid.addView(title, new LinearLayout.LayoutParams(-1, -2));
        row.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));
        if (anis) anisSettingsTokenLabel = null; else settingsTokenLabel = null;
        row.setOnClickListener(v -> { try { showTokenDialog(brand); } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); } });
        col.addView(row, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        // Row 1: «تفعيل التوكن» / «إزالة التوكن»
        TextView activate = anis ? actionLabelBlue(Lang.t(this, "tokenActivate")) : actionLabel(Lang.t(this, "tokenActivate"));
        activate.setOnClickListener(v -> { try { showTokenDialog(brand); } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); } });
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, dp(40), 1f);
        ap.setMargins(dp(2), dp(8), dp(4), 0);
        row1.addView(activate, ap);
        final String removeLabel = Lang.t(this, anis ? "tokenRemoveAnis" : "tokenRemoveFoX");
        TextView remove = anis ? actionLabelBlue(removeLabel) : actionLabel(removeLabel);
        remove.setOnClickListener(btn -> { try { showRemoveTokenDialog(brand); } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); } });
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        rp.setMargins(dp(4), dp(8), dp(2), 0);
        row1.addView(remove, rp);
        if (anis) anisRemoveTokenBtn = remove; else removeTokenBtn = remove;
        // Row 2: «جلب التوكن» / «تغيير التوكن»
        TextView fetch = anis ? actionLabelBlue(Lang.t(this, "getToken")) : actionLabel(Lang.t(this, "getToken"));
        fetch.setOnClickListener(v -> { try { showGetTokenDialog(brand); } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); } });
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        fp.setMargins(dp(2), dp(8), dp(4), 0);
        row2.addView(fetch, fp);
        TextView change = anis ? actionLabelBlue(Lang.t(this, "tokenChange")) : actionLabel(Lang.t(this, "tokenChange"));
        change.setOnClickListener(v -> { try { showTokenDialog(brand); } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); } });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        cp.setMargins(dp(4), dp(8), dp(2), 0);
        row2.addView(change, cp);
        actions.addView(row1, new LinearLayout.LayoutParams(-1, -2));
        actions.addView(row2, new LinearLayout.LayoutParams(-1, -2));
        col.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        return col;
    }

    /** 1.6.16: the «remove token» confirmation uses the same window style as the token window:
     *  brand colours, one-line buttons of equal width and a bottom margin that is never clipped. */
    private void showRemoveTokenDialog(final int brand) {
        final boolean anis = brand == BRAND_ANIS;
        final int brandA = anis ? ANIS_BLUE_DEEP : ORANGE;
        final int brandB = anis ? ANIS_BLUE : ORANGE2;
        final String removeLabel = Lang.t(this, anis ? "tokenRemoveAnis" : "tokenRemoveFoX");
        final Dialog confirm = new Dialog(this);
        try { confirm.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); } catch (Throwable ignored) { }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        box.setPadding(dp(14), dp(14), dp(14), dp(14));
        box.setBackground(borderBox(brandA, CARD, 1, 22));
        TextView title = tv(removeLabel, brandA, 18, true);
        title.setSingleLine(true);
        title.setMaxLines(1);
        title.setIncludeFontPadding(false);
        if (Build.VERSION.SDK_INT >= 26) {
            title.setAutoSizeTextTypeUniformWithConfiguration(10, 18, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        }
        box.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TextView note = tv(Lang.t(this, anis ? "tokenRemoveNoteAnis" : "tokenRemoveNote"), DIM, 13, false);
        note.setPadding(0, dp(8), 0, dp(4));
        box.addView(note, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        btns.setGravity(Gravity.CENTER_VERTICAL);
        final TextView cancelBtn = tv(Lang.t(this, "cancel"), DIM, 12f, true);
        cancelBtn.setSingleLine(true);
        cancelBtn.setMaxLines(1);
        cancelBtn.setIncludeFontPadding(false);
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setMinHeight(dp(44));
        cancelBtn.setPadding(dp(4), dp(4), dp(4), dp(4));
        cancelBtn.setBackground(borderBox(LINE, CARD, 1, 12));
        if (Build.VERSION.SDK_INT >= 26) {
            cancelBtn.setAutoSizeTextTypeUniformWithConfiguration(8, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        }
        cancelBtn.setOnClickListener(v -> { try { confirm.dismiss(); } catch (Throwable ignored) { } });
        final TextView okBtn = tv(removeLabel, WHITE, 12f, true);
        styleTokenBtn(okBtn, brandA, brandB);
        okBtn.setOnClickListener(v -> {
            try {
                if (anis) { anisSession.access.clear(); anisSessionChanged(); }
                else { session.access.clear(); sessionChanged(); }
            } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); }
            try { confirm.dismiss(); } catch (Throwable ignored) { }
        });
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        b1.setMargins(dp(4), dp(12), dp(4), 0);
        btns.addView(cancelBtn, b1);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        b2.setMargins(dp(4), dp(12), dp(4), 0);
        btns.addView(okBtn, b2);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.bottomMargin = dp(4);
        box.addView(btns, blp);
        confirm.setContentView(wrapDialogCard(box, 12, 10));
        confirm.show();
        makeDialogFullWidth(confirm);
    }

    private void refreshTokenBadges() {
        try {
            boolean active = foxHasToken();
            boolean anisActive = anisHasToken();
            if ((svc == null || svc.nowName() == null)) {
                if (nowName != null) nowName.setText(Lang.t(this, active ? "pickChannel" : "tokenActivate"));
                if (anisNowName != null) anisNowName.setText(Lang.t(this, anisActive ? "pickChannel" : "tokenActivate"));
            }
            if (homeTokenLabel != null) homeTokenLabel.setText(Lang.t(this, active ? "tokenActive" : "tokenActivate"));
            if (settingsTokenLabel != null) settingsTokenLabel.setText(Lang.t(this, active ? "tokenChange" : "tokenActivate"));
            if (anisSettingsTokenLabel != null) anisSettingsTokenLabel.setText(Lang.t(this, anisActive ? "tokenChange" : "tokenActivate"));
            if (removeTokenBtn != null) removeTokenBtn.setVisibility(active ? View.VISIBLE : View.GONE);
            if (anisRemoveTokenBtn != null) anisRemoveTokenBtn.setVisibility(anisActive ? View.VISIBLE : View.GONE);
        } catch (Throwable t) { logCrash(t); }
    }

    private boolean canUseTransport() { return canUseTransport(BRAND_FOX); }

    private boolean canUseTransport(int brand) {
        if (svc != null && (svc.getChannel() >= 0 || svc.getAnisChannel() >= 0 || svc.hasExternalStation()))
            return true;
        boolean anis = brand == BRAND_ANIS;
        boolean has = anis ? anisHasToken() : foxHasToken();
        if (has) return true;
        try {
            if (anis) {
                if (pendingAnisIdx < 0) pendingAnisIdx = anisTokenCheckChannel();
                showTokenDialog(BRAND_ANIS);
            } else {
                if (pendingPlayIdx < 0) pendingPlayIdx = tokenCheckChannel();
                showTokenDialog(BRAND_FOX);
            }
        } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); }
        return false;
    }

    private void toast(String key) { Toast.makeText(this, Lang.t(this, key), Toast.LENGTH_SHORT).show(); }

    /** Test hook: when set, token verification runs synchronously instead of over the network. */
    interface TokenVerifier { FoxTokenPath.State verify(String token, int channel); }
    interface AnisTokenVerifier { AnisTokenPath.State verify(String token, int channel); }
    static TokenVerifier tokenVerifier;
    static AnisTokenVerifier anisTokenVerifier;

    /** The audio the Fox dialog verifies against: the pressed one, else the current/last one. */
    private boolean foxHasToken() {
        try { return session.access.grant() != null; } catch (Throwable t) { logCrash(t); return false; }
    }

    private boolean anisHasToken() {
        try { return anisSession.access.grant() != null; } catch (Throwable t) { logCrash(t); return false; }
    }

    private int tokenCheckChannel() {
        if (pendingPlayIdx >= 0 && pendingPlayIdx < Channels.NAMES.length) return pendingPlayIdx;
        try {
            if (svc != null) {
                int ch = svc.getChannel();
                if (ch >= 0 && ch < Channels.NAMES.length) return ch;
            }
        } catch (Throwable t) { logCrash(t); }
        int last = prefs().getInt("lastCh", 0);
        return last >= 0 && last < Channels.NAMES.length ? last : 0;
    }

    private int anisTokenCheckChannel() {
        if (pendingAnisIdx >= 0 && pendingAnisIdx < AnisChannels.count()) return pendingAnisIdx;
        try {
            if (svc != null) {
                int ch = svc.getAnisChannel();
                if (ch >= 0 && ch < AnisChannels.count()) return ch;
            }
        } catch (Throwable t) { logCrash(t); }
        return anisLastChannel();
    }

    /** Wraps a dialog card in transparent outer padding so rounded borders and bottom
     *  edges are never clipped against the dialog window bounds or screen edges. */
    private FrameLayout wrapDialogCard(View content, int hPadDp, int vPadDp) {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        wrap.setPadding(dp(hPadDp), dp(vPadDp), dp(hPadDp), dp(vPadDp));
        wrap.setClipToPadding(false);
        wrap.setClipChildren(false);
        wrap.addView(content, new FrameLayout.LayoutParams(-1, -2));
        return wrap;
    }

    /** 1.6.20: full-width dialog window while respecting system/IME insets; outer spacing
     *  is applied by wrapDialogCard (or the ScrollView padding) so rounded borders never clip. */
    private void makeDialogFullWidth(Dialog dialog) {
        try {
            android.view.Window dw = dialog.getWindow();
            if (dw == null) return;
            dw.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            dw.setLayout(android.view.WindowManager.LayoutParams.MATCH_PARENT,
                    android.view.WindowManager.LayoutParams.WRAP_CONTENT);
            android.view.WindowManager.LayoutParams wlp = dw.getAttributes();
            wlp.width = android.view.WindowManager.LayoutParams.MATCH_PARENT;
            wlp.height = android.view.WindowManager.LayoutParams.WRAP_CONTENT;
            wlp.horizontalMargin = 0f;
            wlp.verticalMargin = 0f;
            dw.setAttributes(wlp);
            android.view.View decor = dw.getDecorView();
            if (decor != null) {
                decor.setPadding(0, 0, 0, 0);
                android.view.ViewGroup.LayoutParams dlp = decor.getLayoutParams();
                if (dlp instanceof android.view.ViewGroup.MarginLayoutParams) {
                    ((android.view.ViewGroup.MarginLayoutParams) dlp).setMargins(0, 0, 0, 0);
                    decor.setLayoutParams(dlp);
                } else if (dlp != null) {
                    dlp.width = android.view.WindowManager.LayoutParams.MATCH_PARENT;
                    decor.setLayoutParams(dlp);
                }
            }
        } catch (Throwable ignored) { }
    }

    private void showTokenDialog() { showTokenDialog(BRAND_FOX); }

    /** Fox/Anis token buttons: clean white text on the brand colour, fitted on one line. */
    private void styleTokenBtn(TextView btn, int c1, int c2) {
        try { btn.setSingleLine(true); btn.setMaxLines(1); btn.setIncludeFontPadding(false); btn.setPadding(dp(2), dp(2), dp(2), dp(2)); } catch (Throwable ignored) { }
        try {
            btn.setTextColor(android.graphics.Color.WHITE);
            btn.setSingleLine(true);
            btn.setMaxLines(1);
            btn.setGravity(Gravity.CENTER);
            btn.setIncludeFontPadding(false);
            btn.setPadding(dp(3), dp(2), dp(3), dp(2));
            btn.setMinHeight(dp(44));
            btn.setMinimumHeight(dp(44));
            btn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11f);
            if (Build.VERSION.SDK_INT >= 26) {
                btn.setAutoSizeTextTypeUniformWithConfiguration(7, 11, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            }
            btn.setBackground(gradientBox(c1, c2, 14));
        } catch (Throwable t) { logCrash(t); }
    }

    /** 1.5.02: «ادخل توكنك» with a «جلب التوكن» option beside the field. The token is checked
     *  (one preflight request on the pressed audio's route) before it is saved and playback
     *  starts. Never shown when that brand's token is already stored: presses play at once. */
    private void showTokenDialog(final int brand) {
        try {
            showTokenDialogUnsafe(brand);
        } catch (Throwable t) {
            logCrash(t);
            try {
                showTokenDialogFallback(brand);
            } catch (Throwable t2) {
                logCrash(t2);
                try { Toast.makeText(this, Lang.t(this, "tokenInvalid"), Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) { }
            }
        }
    }

    /** Minimal manual token dialog: always opens even if the richer dialog cannot be built. */
    private void showTokenDialogFallback(final int brand) {
        final boolean anis = brand == BRAND_ANIS;
        final Dialog dialog = new Dialog(this);
        try { dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); } catch (Throwable ignored) { }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(16), dp(14), dp(12));
        try { root.setBackground(box(CARD, 24)); } catch (Throwable ignored) { }
        root.addView(tv(Lang.t(this, "tokenEnterTitle"), TEXT, 18, true), new LinearLayout.LayoutParams(-1, -2));
        final EditText code = new EditText(this);
        code.setSingleLine(true);
        code.setHint(Lang.t(this, "tokenHint"));
        code.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        root.addView(code, new LinearLayout.LayoutParams(-1, -2));
        final TextView activate = tv(Lang.t(this, "tokenActivate"), WHITE, 13f, true);
        try { styleTokenBtn(activate, anis ? ANIS_BLUE_DEEP : ORANGE, anis ? ANIS_BLUE : ORANGE2); } catch (Throwable ignored) { }
        activate.setOnClickListener(v -> {
            try {
                String input = code.getText().toString().trim();
                if (!FoxAccess.wellFormed(input)) {
                    code.setError(Lang.t(this, "tokenInvalid"));
                    return;
                }
                activate.setEnabled(false);
                activate.setText(Lang.t(this, "tokenVerifying"));
                final String candidate = input;
                final int checkChannel = tokenCheckChannel();
                new Thread(() -> {
                    int out = 2;
                    try {
                        if (anis) {
                            AnisTokenPath.State st = AnisTokenPath.probe(candidate, checkChannel, AnisTokenPath.HTTP);
                            out = st == AnisTokenPath.State.AUDIO_RESPONSE ? 0 : st == AnisTokenPath.State.DENIED ? 1 : 2;
                        } else {
                            FoxTokenPath.State st = FoxTokenPath.probe(candidate, checkChannel, FoxTokenPath.HTTPS);
                            out = st == FoxTokenPath.State.AUDIO_RESPONSE ? 0 : st == FoxTokenPath.State.DENIED ? 1 : 2;
                        }
                    } catch (Throwable t) { logCrash(t); }
                    final int result = out;
                    runOnUiThread(() -> {
                        try {
                            if (isFinishing() || isDestroyed()) return;
                            handleTokenResult(++tokenDialogSeq, dialog, code, activate, activate, activate, candidate, checkChannel, brand, result);
                        } catch (Throwable t) { logCrash(t); }
                    });
                }, "token-check-fallback").start();
            } catch (Throwable t) {
                logCrash(t);
                try { activate.setEnabled(true); activate.setText(Lang.t(this, "tokenActivate")); } catch (Throwable ignored) { }
                try { Toast.makeText(this, Lang.t(this, "tokenInvalid"), Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) { }
            }
        });
        root.addView(activate, new LinearLayout.LayoutParams(-1, dp(44)));
        TextView cancel = tv(Lang.t(this, "cancel"), DIM, 13, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setOnClickListener(v -> { try { dialog.dismiss(); } catch (Throwable ignored) { } });
        root.addView(cancel, new LinearLayout.LayoutParams(-1, dp(40)));
        dialog.setContentView(wrapDialogCard(root, 12, 10));
        dialog.show();
        makeDialogFullWidth(dialog);
    }

    /** Manual token dialog (android.app.Dialog + TextView buttons): no AlertDialog.Builder,
     *  no framework button lookup and no secure-flag call; every callback is guarded with try/catch. */
    private void showTokenDialogUnsafe(final int brand) {
        final boolean anis = brand == BRAND_ANIS;
        final int brandA = anis ? ANIS_BLUE_DEEP : ORANGE;
        final int brandB = anis ? ANIS_BLUE : ORANGE2;
        boolean replacing = false;
        try { replacing = anis ? anisHasToken() : foxHasToken(); } catch (Throwable t) { logCrash(t); }
        final int seq = ++tokenDialogSeq;
        int checkChannelSafe = 0;
        try { checkChannelSafe = anis ? anisTokenCheckChannel() : tokenCheckChannel(); } catch (Throwable t) { logCrash(t); }
        final int checkChannel = checkChannelSafe;

        final Dialog dialog = new Dialog(this);
        try { dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); } catch (Throwable ignored) { }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        root.setPadding(dp(14), dp(14), dp(14), dp(14));
        root.setBackground(borderBox(brandA, CARD, 1, 22));

        TextView title = tv(Lang.t(this, replacing ? "tokenChange" : "tokenEnterTitle"), TEXT, 18, true);
        title.setTextColor(brandA);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView message = tv(Lang.t(this, anis ? "tokenHelpAnis" : "tokenHelp"), DIM, 13, false);
        message.setPadding(0, dp(8), 0, dp(8));
        root.addView(message, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setGravity(Gravity.CENTER_VERTICAL);

        final EditText code = new EditText(this);
        code.setSingleLine(true);
        code.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        code.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        code.setTextDirection(View.TEXT_DIRECTION_LTR);
        code.setHint(Lang.t(this, "tokenHint"));
        code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2048)});
        code.setSaveEnabled(false);
        if (Build.VERSION.SDK_INT >= 26) code.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        if (Build.VERSION.SDK_INT >= 30) code.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO);
        row.addView(code, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(row, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        buttons.setGravity(Gravity.CENTER_VERTICAL);

        final TextView fetch = tv(Lang.t(this, "getToken"), WHITE, 12f, true); styleTokenBtn(fetch, brandA, brandB);
        final TextView negative = tv(Lang.t(this, "cancel"), DIM, 12, true);
        negative.setPadding(dp(4), dp(4), dp(4), dp(4));
        negative.setSingleLine(true);
        negative.setMaxLines(1);
        negative.setGravity(Gravity.CENTER);
        negative.setIncludeFontPadding(false);
        if (Build.VERSION.SDK_INT >= 26) negative.setAutoSizeTextTypeUniformWithConfiguration(8, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        negative.setMinHeight(dp(44));
        negative.setGravity(Gravity.CENTER);
        negative.setBackground(borderBox(LINE, CARD, 1, 12));
        final TextView positive = tv(Lang.t(this, "tokenActivate"), WHITE, 12f, true); styleTokenBtn(positive, brandA, brandB);

        LinearLayout.LayoutParams bp1 = new LinearLayout.LayoutParams(0, dp(46), 1.25f);
        bp1.setMargins(dp(4), dp(10), dp(4), 0);
        buttons.addView(fetch, bp1);
        LinearLayout.LayoutParams bp2 = new LinearLayout.LayoutParams(0, dp(46), 0.85f);
        bp2.setMargins(dp(4), dp(10), dp(4), 0);
        buttons.addView(negative, bp2);
        LinearLayout.LayoutParams bp3 = new LinearLayout.LayoutParams(0, dp(46), 1.3f);
        bp3.setMargins(dp(4), dp(10), dp(4), 0);
        buttons.addView(positive, bp3);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(-1, -2);
        buttonsLp.bottomMargin = dp(16);
        root.addView(buttons, buttonsLp);

        fetch.setOnClickListener(v -> {
            try { showGetTokenDialog(brand); }
            catch (Throwable t) { logCrash(t); try { toast("tokenInvalid"); } catch (Throwable ignored) { } }
        });
        negative.setOnClickListener(v -> {
            try { dialog.dismiss(); } catch (Throwable ignored) { }
        });
        positive.setOnClickListener(v -> {
            try {
                String input = code.getText().toString().trim();
                if (!FoxAccess.wellFormed(input)) {
                    code.setError(Lang.t(this, "tokenInvalid"));
                    return;
                }
                positive.setEnabled(false);
                negative.setEnabled(false);
                fetch.setEnabled(false);
                code.setEnabled(false);
                positive.setText(Lang.t(this, "tokenVerifying"));
                final String candidate = input;
                if (anis) {
                    if (anisTokenVerifier != null) {
                        AnisTokenPath.State st = anisTokenVerifier.verify(candidate, checkChannel);
                        handleTokenResult(seq, dialog, code, positive, negative, fetch, candidate, checkChannel,
                                brand, st == AnisTokenPath.State.AUDIO_RESPONSE ? 0
                                        : st == AnisTokenPath.State.DENIED ? 1 : 2);
                    } else {
                        new Thread(() -> {
                            int outcome = 2;
                            try {
                                final AnisTokenPath.State st = AnisTokenPath.probe(candidate, checkChannel, AnisTokenPath.HTTP);
                                outcome = st == AnisTokenPath.State.AUDIO_RESPONSE ? 0
                                        : st == AnisTokenPath.State.DENIED ? 1 : 2;
                            } catch (Throwable t) { logCrash(t); }
                            final int out = outcome;
                            runOnUiThread(() -> {
                                try {
                                    if (isFinishing() || isDestroyed()) return;
                                    handleTokenResult(seq, dialog, code, positive, negative, fetch, candidate, checkChannel,
                                            brand, out);
                                } catch (Throwable t) { logCrash(t); }
                            });
                        }, "anis-token-check").start();
                    }
                } else if (tokenVerifier != null) {
                    FoxTokenPath.State st = tokenVerifier.verify(candidate, checkChannel);
                    handleTokenResult(seq, dialog, code, positive, negative, fetch, candidate, checkChannel,
                            brand, st == FoxTokenPath.State.AUDIO_RESPONSE ? 0
                                    : st == FoxTokenPath.State.DENIED ? 1 : 2);
                } else {
                    new Thread(() -> {
                        int outcome = 2;
                        try {
                            final FoxTokenPath.State st = FoxTokenPath.probe(candidate, checkChannel, FoxTokenPath.HTTPS);
                            outcome = st == FoxTokenPath.State.AUDIO_RESPONSE ? 0
                                    : st == FoxTokenPath.State.DENIED ? 1 : 2;
                        } catch (Throwable t) { logCrash(t); }
                        final int out = outcome;
                        runOnUiThread(() -> {
                            try {
                                if (isFinishing() || isDestroyed()) return;
                                handleTokenResult(seq, dialog, code, positive, negative, fetch, candidate, checkChannel,
                                        brand, out);
                            } catch (Throwable t) { logCrash(t); }
                        });
                    }, "fox-token-check").start();
                }
            } catch (Throwable t) {
                logCrash(t);
                try {
                    positive.setEnabled(true);
                    negative.setEnabled(true);
                    fetch.setEnabled(true);
                    code.setEnabled(true);
                    positive.setText(Lang.t(this, "tokenActivate"));
                } catch (Throwable ignored) { }
                try { Toast.makeText(this, Lang.t(this, "tokenInvalid"), Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) { }
            }
        });

        dialog.setOnDismissListener(d -> {
            try {
                tokenDialogSeq++;
                pendingPlayIdx = -1;
                pendingAnisIdx = -1;
                code.getText().clear();
            } catch (Throwable t) { logCrash(t); }
        });
        try {
            ScrollView dialogScroll = new ScrollView(this);
            dialogScroll.setFillViewport(false);
            dialogScroll.setVerticalScrollBarEnabled(false);
            dialogScroll.setPadding(dp(12), dp(10), dp(12), dp(10));
            dialogScroll.setClipToPadding(false);
            dialogScroll.setClipChildren(false);
            dialogScroll.addView(root, new ScrollView.LayoutParams(-1, -2));
            dialog.setContentView(dialogScroll);
            dialog.show();
            makeDialogFullWidth(dialog);
        } catch (Throwable t) {
            logCrash(t);
            try { showTokenDialogFallback(brand); } catch (Throwable t2) {
                logCrash(t2);
                try { Toast.makeText(this, Lang.t(this, "tokenInvalid"), Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) { }
            }
        }
    }

    /** Applies the preflight result: accepted → save + start the waiting audio; rejected or
     *  unreachable → keep the window open with the reason and nothing is saved. */
    private void handleTokenResult(int seq, Dialog dialog, EditText code,
                                   TextView positive, TextView negative,
                                   TextView fetch, String candidate, int checkChannel,
                                   int brand, int outcome) {
        try {
            handleTokenResultUnsafe(seq, dialog, code, positive, negative, fetch, candidate, checkChannel, brand, outcome);
        } catch (Throwable t) {
            logCrash(t);
            try { restoreTokenDialog(dialog, code, positive, negative, fetch, "tokenCheckFailed"); } catch (Throwable ignored) { }
            try { Toast.makeText(this, Lang.t(this, "tokenInvalid"), Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) { }
        }
    }

    private void handleTokenResultUnsafe(int seq, Dialog dialog, EditText code,
                                   TextView positive, TextView negative,
                                   TextView fetch, String candidate, int checkChannel,
                                   int brand, int outcome) {
        if (seq != tokenDialogSeq || !dialog.isShowing()) return;
        boolean anis = brand == BRAND_ANIS;
        if (outcome == 0) {
            // 1.5.09: on the very first token entry tell the listener it was accepted.
            boolean firstTime = anis ? !anisHasToken() : !foxHasToken();
            if (anis) {
                int revision = anisSession.access.revision();
                FoxAccess.Result result = anisSession.access.activate(candidate);
                if (result != FoxAccess.Result.ACCEPTED) {
                    restoreTokenDialog(dialog, code, positive, negative, fetch, "tokenInvalid");
                    return;
                }
                if (revision != anisSession.access.revision()) anisSessionChanged();
                if (firstTime) showWelcome(anis);
                final int playIdx = pendingAnisIdx;
                pendingAnisIdx = -1;
                dialog.dismiss();
                if (playIdx >= 0 && anisHasToken() && svc != null) {
                    try { svc.playAnis(playIdx); } catch (Throwable t) { toast("playUnavailable"); }
                    refreshAll();
                }
            } else {
                int revision = session.access.revision();
                FoxAccess.Result result = session.access.activate(candidate);
                if (result != FoxAccess.Result.ACCEPTED) {
                    restoreTokenDialog(dialog, code, positive, negative, fetch, "tokenInvalid");
                    return;
                }
                if (revision != session.access.revision()) sessionChanged();
                if (firstTime) showWelcome(anis);
                final int playIdx = pendingPlayIdx;
                pendingPlayIdx = -1;
                dialog.dismiss();
                if (playIdx >= 0 && foxHasToken() && svc != null) {
                    try { svc.play(playIdx); } catch (Throwable t) { toast("playUnavailable"); }
                    refreshAll();
                }
            }
            return;
        }
        if (outcome == 1) {
            final int b = brand;
            final String cand = candidate;
            final int ch = checkChannel;
            final int seq2 = seq;
            new Thread(() -> {
                boolean otherWorks;
                try {
                    if (b == BRAND_ANIS) {
                        otherWorks = FoxTokenPath.probe(cand, ch, FoxTokenPath.HTTPS) == FoxTokenPath.State.AUDIO_RESPONSE;
                    } else {
                        otherWorks = AnisTokenPath.probe(cand, ch, AnisTokenPath.HTTP) == AnisTokenPath.State.AUDIO_RESPONSE;
                    }
                } catch (Throwable t) { otherWorks = false; }
                final boolean other = otherWorks;
                runOnUiThread(() -> {
                    try {
                        if (isFinishing() || isDestroyed() || seq2 != tokenDialogSeq || !dialog.isShowing()) return;
                        String key = other ? (b == BRAND_ANIS ? "tokenUseFoX" : "tokenUseAnis") : "tokenWrong";
                        toast(key);
                        restoreTokenDialog(dialog, code, positive, negative, fetch, key);
                    } catch (Throwable t) { logCrash(t); }
                });
            }, "token-other-brand").start();
            return;
        }
        restoreTokenDialog(dialog, code, positive, negative, fetch, "tokenCheckFailed");
    }

    /** 1.5.13: a large, styled welcome badge after a token is accepted for the first time. */
    private void showWelcome(boolean anis) {
        String msg = Lang.t(this, anis ? "tokenWelcomeAnis" : "tokenWelcomeFoX");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(26), dp(16), dp(26), dp(16));
        GradientDrawable bg = anis
                ? gradientBox(isDark ? 0xFF0A7BFF : 0xFF0B63C5, isDark ? 0xFF2FC6FF : 0xFF2F9BFF, 26)
                : gradientBox(ORANGE2, ORANGE, 26);
        bg.setStroke(dp(2), isDark ? 0x55FFFFFF : 0x33FFFFFF);
        box.setBackground(bg);
        TextView t = tv(msg, WHITE, 18f, true);
        t.setGravity(Gravity.CENTER);
        box.addView(t);
        try {
            Toast toast = new Toast(this);
            toast.setDuration(Toast.LENGTH_LONG);
            toast.setView(box);
            toast.setGravity(Gravity.CENTER, 0, 0);
            toast.show();
        } catch (Throwable e) {
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        }
    }

    private void restoreTokenDialog(Dialog dialog, EditText code,
                                    TextView positive, TextView negative,
                                    TextView fetch, String errorKey) {
        try {
            positive.setEnabled(true);
            negative.setEnabled(true);
            fetch.setEnabled(true);
            code.setEnabled(true);
            positive.setText(Lang.t(this, "tokenActivate"));
            code.setError(Lang.t(this, errorKey));
            code.requestFocus();
        } catch (Throwable t) { logCrash(t); }
    }

    private void sessionChanged() {
        try {
            session.saveToken();
            if (svc != null) svc.stopFoxForGrantChange();
            refreshTokenBadges();
            if (linkHost != null) buildLinks(linkHost);
            refreshAll();
        } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); }
    }

    private void anisSessionChanged() {
        try {
            anisSession.saveToken();
            if (svc != null) svc.stopAnisForGrantChange();
            refreshTokenBadges();
            refreshAll();
        } catch (Throwable t) { logCrash(t); toast("tokenInvalid"); }
    }

    // ---------- state ----------
    private void refreshAll() {
        refreshListenPill();
        if (svc == null || homeList == null) return;
        rebuildLists();
        String e = svc.getError();
        if (e != null) { Toast.makeText(this, e, Toast.LENGTH_SHORT).show(); svc.clearError(); }
        refreshLight();
    }

    /** 1.5.05: delay steps in tenths of a second: 0, 0.5, 1, 1.5, 2.0, 2.5. */
    private static int[] buildDelaySteps() {
        int[] a = new int[121];
        a[0] = 0;
        for (int i = 0; i < 120; i++) a[i + 1] = 10 + 5 * i; // 1.0, 1.5, ... 60.0 s
        return a;
    }
    private static final int[] DELAY_STEPS = buildDelaySteps();

    private static int[] delaySteps() { return DELAY_STEPS; }

    private static int nextDelay(int cur) {
        for (int k = 0; k < DELAY_STEPS.length; k++)
            if (DELAY_STEPS[k] == cur) return DELAY_STEPS[(k + 1) % DELAY_STEPS.length];
        return DELAY_STEPS[0];
    }

    /** 10 → "1", 15 → "1.5", 20 → "2.0", 25 → "2.5", 5 → "0.5". */
    private static String delayAmount(int tenths) {
        if (tenths < 10) return String.format(Locale.US, "%.1f", tenths / 10f);
        return String.format(Locale.US, "%.1f", tenths / 10f);
    }

    private String delayOptionLabel(int tenths) {
        if (tenths <= 0) return Lang.t(this, "delayOff");
        return delayAmount(tenths) + " " + Lang.t(this, "delayUnit");
    }

    private String stateText(boolean paused, boolean buffering, boolean playing, boolean delayFilling, int dly) {
        if (paused) return Lang.t(this, "paused");
        if (buffering) return Lang.t(this, "connecting");
        if (playing && delayFilling) return Lang.t(this, "delayFilling") + " " + delayAmount(dly) + " " + Lang.t(this, "delayUnit");
        if (playing && dly > 0) return Lang.t(this, "delayed") + " " + delayAmount(dly) + " " + Lang.t(this, "delayUnit");
        if (playing) return Lang.t(this, "live");
        return "";
    }

    private void refreshLight() {
        refreshListenPill();
        if (svc == null || homeList == null) return;
        boolean playing = svc.isPlaying();
        boolean buffering = svc.isBuffering();
        boolean paused = svc.isPaused();
        boolean filling = svc.isDelayFilling();
        int dly = svc.getDelay();
        String nm = svc.nowName();
        int anisIdx = svc.getAnisChannel();
        int foxIdx = svc.getChannel();

        boolean foxActive = nm != null && anisIdx < 0;
        if (foxActive) {
            nowName.setText(nm);
            nowState.setText(stateText(paused, buffering, playing, filling, dly));
        } else {
            nowName.setText(Lang.t(this, !foxHasToken() ? "tokenActivate" : "pickChannel"));
            nowState.setText("");
        }
        String delayTxt = dly > 0
                ? Lang.t(this, "delay") + " " + delayAmount(dly) + " " + Lang.t(this, "delayUnit")
                : Lang.t(this, "delay");
        if (delayLabel != null) delayLabel.setText(delayTxt);
        if (anisDelayLabel != null) anisDelayLabel.setText(delayTxt);
        nowState.setVisibility(View.GONE); // 1.5.67: remove the paused/state line from the audio card
        playIco.setKind(playing && anisIdx < 0 ? "pause" : "play");
        float am = svc.amplitude();
        if (foxEq != null) { foxEq.setAmplitude(am); foxEq.setRunning(playing && anisIdx < 0); }
        if (anisEq != null) { anisEq.setAmplitude(am); anisEq.setRunning(playing && anisIdx >= 0); }
        if (playing != eqTicking) {
            eqTicking = playing;
            if (playing) eqH.post(eqTick); else eqH.removeCallbacks(eqTick);
        }
        if (bigWave != null) bigWave.setRunning(playing && anisIdx < 0);
        if (bigWaveRight != null) bigWaveRight.setRunning(playing && anisIdx < 0);

        boolean anisActive = nm != null && anisIdx >= 0;
        if (anisNowName != null) {
            if (anisActive) {
                anisNowName.setText(nm);
                anisNowState.setText(stateText(paused, buffering, playing, filling, dly));
            } else {
                anisNowName.setText(Lang.t(this, !anisHasToken() ? "tokenActivate" : "pickChannel"));
                anisNowState.setText("");
            }
            anisNowState.setVisibility(View.GONE); // 1.5.67: remove the paused/state line from the Anis card
        }
        if (anisPlayIco != null) anisPlayIco.setKind(playing && anisIdx >= 0 ? "pause" : "play");
        if (anisBigWave != null) anisBigWave.setRunning(playing && anisIdx >= 0);
        if (anisBigWaveRight != null) anisBigWaveRight.setRunning(playing && anisIdx >= 0);

        int sel = foxIdx >= 0 ? foxIdx : -1;
        if (sel != lastStationSel) styleStationCards(sel);
        int anisSel = anisIdx >= 0 ? anisIdx : -1;
        if (anisSel != lastAnisStationSel) styleAnisStationCards(anisSel);

        refreshSleepLabel();
        if (carDialog != null && carDialog.isShowing()) {
            if (carName != null) carName.setText(nm != null ? nm : Lang.t(this, "pickChannel"));
            if (carState != null) carState.setText(nowState.length() == 0
                    ? (playing ? Lang.t(this, "live") : "") : nowState.getText().toString());
            if (carPlayIco != null) carPlayIco.setKind(playing ? "pause" : "play");
        }
    }

    private void refreshRadioCatalog() { catalog.refresh(() -> { if (!isDestroyed()) fillRadioList(); }); }
    @Override protected void onResume() {
        super.onResume();
        boolean before = isDark;
        loadTheme();
        if (before != isDark) { recreate(); return; }
        refreshListenPill();
        refreshIpCountryOnNetworkChange();
        registerIpNetworkCallback();
        if (curTab == TAB_SCHED) refreshSchedule();
        refreshRadioCatalog();
        checkUpdateSilently();
        if (pendingInstallFile != null && !UpdateChecker.needsInstallPermission(this)) {
            File f = pendingInstallFile;
            pendingInstallFile = null;
            if (f.exists()) installApk(f);
        }
        h.post(tick);
    }
    @Override public void onBackPressed() {
        if (curTab != TAB_HOME) { selectTab(TAB_HOME); return; }
        super.onBackPressed();
    }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); unregisterIpNetworkCallback(); }
    @Override protected void onDestroy() {
        h.removeCallbacks(tick);
        eqH.removeCallbacks(eqTick);
        try { if (svc != null) svc.setDelay(0); } catch (Throwable ignored) { }
        super.onDestroy();
        if (bound && svc != null) {
            svc.setListener(null);
            try { unbindService(conn); } catch (Throwable ignored) { }
            bound = false;
        }
    }
}
