import pathlib, re, sys

ROOT = pathlib.Path('.')


def read(p):
    return (ROOT / p).read_text(encoding='utf-8')


def write(p, t):
    (ROOT / p).write_text(t, encoding='utf-8')


def rep_if(p, marker, old, new, count=1):
    if marker in read(p):
        return
    rep(p, old, new, count)


def rep(p, old, new, count=1):
    t = read(p)
    if new in t:
        return
    if old not in t:
        print('MISSING', p, repr(old[:120]))
        sys.exit(1)
    write(p, t.replace(old, new, count))


MA = 'src/main/java/cc/vulpfm/app/MainActivity.java'
MT = 'src/main/java/cc/vulpfm/app/MangoTab.java'
PS = 'src/main/java/cc/vulpfm/app/PlayerService.java'
FP = 'src/main/assets/satair_web/static/js/fox-perf.js'

# ---------------- 1) token dialog padding + remove-token dialog style ----------------
rep(MA,
    r'''        root.setPadding(dp(14), dp(16), dp(14), dp(20));
''',
    r'''        root.setPadding(dp(14), dp(16), dp(14), dp(38));
''')
rep(MA,
    r'''        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(-1, -2);
        buttonsLp.bottomMargin = dp(6);
''',
    r'''        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(-1, -2);
        buttonsLp.bottomMargin = dp(16);
''')

ma = read(MA)
m = re.search(r'        remove\.setOnClickListener\(btn -> \{.*?\n        \}\);\n        LinearLayout\.LayoutParams rp = new LinearLayout\.LayoutParams\(0, dp\(40\), 1f\);',
              ma, re.S)
if m and 'showRemoveTokenDialog(brand)' not in m.group(0):
    new_click = ('        remove.setOnClickListener(btn -> { try { showRemoveTokenDialog(brand); } '
                 'catch (Throwable t) { logCrash(t); toast("tokenInvalid"); } });\n'
                 '        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, dp(40), 1f);')
    ma = ma[:m.start()] + new_click + ma[m.end():]
    write(MA, ma)
elif not m and 'showRemoveTokenDialog(brand)' not in ma:
    print('MISSING remove token confirm block')
    sys.exit(1)

REMOVE_METHOD = r'''    /** 1.6.16: the «remove token» confirmation uses the same window style as the token window:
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
        box.setPadding(dp(14), dp(16), dp(14), dp(38));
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
        blp.bottomMargin = dp(12);
        box.addView(btns, blp);
        confirm.setContentView(box);
        confirm.show();
        try {
            android.view.Window dw = confirm.getWindow();
            if (dw != null) {
                dw.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
                dw.setLayout(android.view.WindowManager.LayoutParams.MATCH_PARENT,
                        android.view.WindowManager.LayoutParams.WRAP_CONTENT);
                android.view.WindowManager.LayoutParams wlp = dw.getAttributes();
                wlp.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.94f);
                dw.setAttributes(wlp);
            }
        } catch (Throwable ignored) { }
    }

'''
if 'private void showRemoveTokenDialog(' not in read(MA):
    rep(MA, r'''    private void refreshTokenBadges() {
''', REMOVE_METHOD + r'''    private void refreshTokenBadges() {
''')

# ---------------- 3) "listening from": follow network / VPN changes ----------------
rep(MA,
    r'''    private static final long IP_TTL_MS = 12L * 60 * 60 * 1000;
''',
    r'''    // 1.6.16: short TTL — the IP country must follow network/VPN changes, not stay cached for hours.
    private static final long IP_TTL_MS = 2L * 60 * 1000;
    private String ipNetKey = "";
    private android.net.ConnectivityManager.NetworkCallback ipNetCallback;
''')

IP_HELPERS = r'''    /** 1.6.16: identity of the current network (handle + transport). Any change, such as turning a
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
'''
rep(MA,
    r'''    /** Refreshes the public-IP country in the background when the stored value is old or missing. */
    private void refreshIpCountryIfStale() {
        if (ipFetching) return;
''',
    IP_HELPERS)

rep(MA,
    r'''        refreshListenPill();
        refreshIpCountryIfStale();
        if (curTab == TAB_SCHED) refreshSchedule();
''',
    r'''        refreshListenPill();
        refreshIpCountryOnNetworkChange();
        registerIpNetworkCallback();
        if (curTab == TAB_SCHED) refreshSchedule();
''')
rep(MA,
    r'''    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); }
''',
    r'''    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); unregisterIpNetworkCallback(); }
''')

# ---------------- 5) WebView hardening + EN language flag ----------------
rep(MA,
    r'''            ws.setAllowFileAccess(true);
            ws.setAllowContentAccess(true);
''',
    r'''            // 1.6.16 security: the guide page needs no local file/content access.
            ws.setAllowFileAccess(false);
            ws.setAllowContentAccess(false);
''')

JS_THEME = r'''                    view.evaluateJavascript("(function(){try{var t='" + want + "';if(localStorage.getItem('theme')!==t){localStorage.setItem('theme',t);location.reload();}}catch(e){}})()", null);
'''
JS_THEME_LANG = r'''                    view.evaluateJavascript("(function(){try{var t='" + want + "';var l='" + wantLang + "';var c=false;if(localStorage.getItem('theme')!==t){localStorage.setItem('theme',t);c=true;}if(localStorage.getItem('lang')!==l){localStorage.setItem('lang',l);c=true;}if(c){location.reload();}}catch(e){}})()", null);
'''

OLD_FINISHED = ('                @Override\n'
                '                public void onPageFinished(android.webkit.WebView view, String url) {\n'
                '                    String want = isDark ? "dark" : "light";\n'
                + JS_THEME +
                '                }\n')
NEW_FINISHED = ('                @Override\n'
                '                public boolean shouldOverrideUrlLoading(android.webkit.WebView view, android.webkit.WebResourceRequest request) {\n'
                '                    try {\n'
                '                        Uri u = request.getUrl();\n'
                '                        String host = u == null || u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.US);\n'
                '                        boolean ok = host.equals("appassets.androidplatform.net") || host.equals("r2.dev") || host.endsWith(".r2.dev");\n'
                '                        return !ok;\n'
                '                    } catch (Throwable t) { return true; }\n'
                '                }\n'
                '                @Override\n'
                '                public void onPageFinished(android.webkit.WebView view, String url) {\n'
                '                    String want = isDark ? "dark" : "light";\n'
                '                    String wantLang = Lang.isEn(this) ? "en" : "ar";\n'
                + JS_THEME_LANG +
                '                }\n')
rep_if(MA, 'shouldOverrideUrlLoading', OLD_FINISHED, NEW_FINISHED)
# the evaluator inside the anonymous WebViewClient needs the activity instance
rep(MA,
    r'''                    String wantLang = Lang.isEn(this) ? "en" : "ar";
''',
    r'''                    String wantLang = Lang.isEn(MainActivity.this) ? "en" : "ar";
''')

# ---------------- 5) player: never downgrade https to http ----------------
rep(PS,
    r'''            for (int i = 0; i < out.length; i++) out[i] = Urls.http(external.urls.get(i));
''',
    r'''            for (int i = 0; i < out.length; i++) {
                // 1.6.16 security: keep every link's own scheme — never convert an https link to
                // http, and never force https on an original http link.
                String u = external.urls.get(i);
                out[i] = u == null ? "" : u.trim();
            }
''')

print('1.6.16 part 1 applied')
