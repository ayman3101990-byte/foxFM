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

# ---------------- 2 + 4) Mango tab: country flags/names, device card ----------------
rep(MT,
    '        if (!loadingDevices) loadDevices();\n',
    '        // 1.6.16: load once — re-rendering after a fetch used to start another fetch in a loop.\n'
    '        if (!loadingDevices && !devicesLoaded) loadDevices();\n')
rep(MT,
    '    private void showDevices() {\n',
    '    private void showDevices() {\n        if (!devices.isEmpty()) devicesLoaded = true;\n')
rep(MT,
    '            c.setOnClickListener(v -> {\n'
    '                currentDevice = d;\n'
    '                resetScrollNext = true;\n'
    '                audios = new ArrayList<>();\n'
    '                channelsLoaded = false;\n'
    '                loadingAudios = false;\n'
    '                channelsError = "";\n'
    '                render();\n'
    '                loadAudios();\n'
    '            });\n'
    '            TextView name = tv(deviceName(d), cText(), 17, true);\n'
    '            name.setGravity(Gravity.CENTER);\n'
    '            c.addView(name);\n'
    '            TextView sn = tv(s("الرقم التسلسلي: ", "Serial: ") + (d.stbId == null ? "" : d.stbId.trim()), cDim(), 12.5f, false);\n'
    '            sn.setGravity(Gravity.CENTER);\n'
    '            sn.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);\n'
    '            sn.setPadding(0, dp(4), 0, 0);\n'
    '            c.addView(sn);\n',
    '            // 1.6.16: the whole card is one tap target (children never take the click) and the\n'
    '            // device screen opens at once while its audios load in the background.\n'
    '            c.setClickable(true);\n'
    '            c.setFocusable(true);\n'
    '            c.setOnClickListener(v -> {\n'
    '                currentDevice = d;\n'
    '                resetScrollNext = true;\n'
    '                audios = new ArrayList<>();\n'
    '                channelsLoaded = false;\n'
    '                channelsError = "";\n'
    '                loadAudios();\n'
    '                render();\n'
    '            });\n'
    '            TextView name = tv(deviceName(d), cText(), 17, true);\n'
    '            name.setGravity(Gravity.CENTER);\n'
    '            name.setClickable(false);\n'
    '            name.setFocusable(false);\n'
    '            c.addView(name);\n'
    '            TextView sn = tv(s("الرقم التسلسلي: ", "Serial: ") + (d.stbId == null ? "" : d.stbId.trim()), cDim(), 12.5f, false);\n'
    '            sn.setGravity(Gravity.CENTER);\n'
    '            sn.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);\n'
    '            sn.setPadding(0, dp(4), 0, 0);\n'
    '            sn.setClickable(false);\n'
    '            sn.setFocusable(false);\n'
    '            c.addView(sn);\n')

_mt = read(MT)
_m = re.search(r'        phoneCodeBtn = tv\\("[^"]*\\+967", cText\\(\\), 18f, true\\);\\n', _mt)
if _m and 'YE +967' not in _m.group(0):
    _mt = _mt[:_m.start()] + '        phoneCodeBtn = tv("YE +967", cText(), 18f, true);\n' + _mt[_m.end():]
    write(MT, _mt)

FLAG_HELPERS = '''    /** 1.6.16: Android has no flag emoji (the pair renders as two letters), so the picker paints
     *  each flag itself; countries without painted stripes get a clean ISO-code badge. */
    private static final class FlagView extends View {
        private final String iso;
        private final int[] bars;
        private final boolean vertical;
        private final boolean saudi;
        FlagView(Activity a, String iso, int[] bars, boolean vertical, boolean saudi) {
            super(a);
            this.iso = iso;
            this.bars = bars;
            this.vertical = vertical;
            this.saudi = saudi;
        }
        @Override protected void onDraw(android.graphics.Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float r = Math.min(w, h) * 0.22f;
            android.graphics.Path clip = new android.graphics.Path();
            clip.addRoundRect(new android.graphics.RectF(0, 0, w, h), r, r, android.graphics.Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            if (bars != null && bars.length > 0) {
                int n = bars.length;
                for (int i = 0; i < n; i++) {
                    p.setColor(bars[i]);
                    if (vertical) c.drawRect(w * i / (float) n, 0, w * (i + 1) / (float) n, h, p);
                    else c.drawRect(0, h * i / (float) n, w, h * (i + 1) / (float) n, p);
                }
                if (saudi) {
                    p.setColor(0xFFFFFFFF);
                    float bw = w * 0.56f, cx = w / 2f;
                    c.drawRect(cx - bw / 2f, h * 0.27f, cx + bw / 2f, h * 0.36f, p);
                    c.drawRect(cx - bw / 2f, h * 0.61f, cx + bw / 2f, h * 0.69f, p);
                }
            } else {
                p.setColor(0xFF2A2F3A);
                c.drawRect(0, 0, w, h, p);
                p.setColor(0xFFFFFFFF);
                p.setTextAlign(android.graphics.Paint.Align.CENTER);
                p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                p.setTextSize(h * 0.44f);
                android.graphics.Paint.FontMetrics fm = p.getFontMetrics();
                float baseline = h / 2f - (fm.ascent + fm.descent) / 2f;
                c.drawText(iso == null ? "" : iso, w / 2f, baseline, p);
            }
            c.restore();
        }
    }

    private static String flagIso(String flag) {
        try {
            if (flag == null || flag.length() < 4) return "";
            int a = Character.codePointAt(flag, 0);
            int b = Character.codePointAt(flag, 2);
            if (a >= 0x1F1E6 && a <= 0x1F1FF && b >= 0x1F1E6 && b <= 0x1F1FF) {
                return "" + (char) ('A' + (a - 0x1F1E6)) + (char) ('A' + (b - 0x1F1E6));
            }
        } catch (Throwable ignored) { }
        return "";
    }

    private static String shortCountry(String name, boolean en) {
        if (name == null) return "";
        String n = name.trim();
        if ("المملكة العربية السعودية".equals(n)) return "السعودية";
        if ("الإمارات العربية المتحدة".equals(n)) return "الإمارات";
        if ("الولايات المتحدة".equals(n)) return "أمريكا";
        if ("المملكة المتحدة".equals(n)) return "بريطانيا";
        int max = en ? 22 : 18;
        if (n.length() > max) {
            int sp = n.lastIndexOf(' ', max);
            if (sp > 6) n = n.substring(0, sp) + "…";
            else n = n.substring(0, max - 1) + "…";
        }
        return n;
    }

    private static int[] flagStripes(String iso, boolean[] vertical, boolean[] saudi) {
        if (iso == null) return null;
        switch (iso) {
            case "SA": saudi[0] = true; return new int[]{0xFF006C35};
            case "YE": return new int[]{0xFFCE1126, 0xFFFFFFFF, 0xFF000000};
            case "EG": return new int[]{0xFFCE1126, 0xFFFFFFFF, 0xFF000000};
            case "SY": return new int[]{0xFFCE1126, 0xFFFFFFFF, 0xFF000000};
            case "IQ": return new int[]{0xFFCE1126, 0xFFFFFFFF, 0xFF000000};
            case "SD": return new int[]{0xFFD21034, 0xFFFFFFFF, 0xFF000000};
            case "LY": return new int[]{0xFFE70013, 0xFFFFFFFF, 0xFF239E46};
            case "JO": vertical[0] = true; return new int[]{0xFF007A3D, 0xFFFFFFFF, 0xFF000000};
            case "KW": return new int[]{0xFF007A3D, 0xFFFFFFFF, 0xFFCE1126};
            case "QA": vertical[0] = true; return new int[]{0xFFFFFFFF, 0xFF8A1538};
            case "BH": vertical[0] = true; return new int[]{0xFFFFFFFF, 0xFFCE1126};
            case "OM": vertical[0] = true; return new int[]{0xFFFFFFFF, 0xFFDB161B, 0xFF008000};
            case "AE": vertical[0] = true; return new int[]{0xFFCE1126, 0xFF00732F, 0xFFFFFFFF, 0xFF000000};
            case "PS": return new int[]{0xFF000000, 0xFFFFFFFF, 0xFF007A3D};
            case "LB": return new int[]{0xFFEE161F, 0xFFFFFFFF, 0xFFEE161F};
            case "MR": return new int[]{0xFF006233, 0xFFFFC400, 0xFF006233};
            case "DJ": return new int[]{0xFF6AB2E7, 0xFFFFFFFF, 0xFF12AD2B};
            case "SO": return new int[]{0xFF4189DD};
            case "TN": return new int[]{0xFFE70013};
            case "MA": return new int[]{0xFFC1272D};
            case "DZ": vertical[0] = true; return new int[]{0xFF006233, 0xFFFFFFFF};
            case "TR": return new int[]{0xFFE30A17};
            case "IR": return new int[]{0xFF239F40, 0xFFFFFFFF, 0xFFDA0000};
            case "AF": vertical[0] = true; return new int[]{0xFF000000, 0xFFD32011, 0xFF007A36};
            case "PK": vertical[0] = true; return new int[]{0xFFFFFFFF, 0xFF00401A};
            case "IN": return new int[]{0xFFFF9933, 0xFFFFFFFF, 0xFF138808};
            case "BD": return new int[]{0xFF006A4E};
            case "ID": return new int[]{0xFFCE1126, 0xFFFFFFFF};
            case "MY": return new int[]{0xFFCC0001, 0xFFFFFFFF, 0xFF010066};
            case "GB": return new int[]{0xFF012169, 0xFFFFFFFF, 0xFFC8102E};
            case "US": return new int[]{0xFFB22234, 0xFFFFFFFF, 0xFFB22234};
            case "FR": vertical[0] = true; return new int[]{0xFF0055A4, 0xFFFFFFFF, 0xFFEF4135};
            case "DE": return new int[]{0xFF000000, 0xFFDD0000, 0xFFFFCE00};
            case "IT": vertical[0] = true; return new int[]{0xFF009246, 0xFFFFFFFF, 0xFFCE2B37};
            case "ES": return new int[]{0xFFAA151B, 0xFFF1BF00, 0xFFAA151B};
            case "NL": return new int[]{0xFFAE1C28, 0xFFFFFFFF, 0xFF21468B};
            case "BE": vertical[0] = true; return new int[]{0xFF000000, 0xFFFAE042, 0xFFED2939};
            case "RU": return new int[]{0xFFFFFFFF, 0xFF0039A6, 0xFFD52B1E};
            case "UA": return new int[]{0xFF0057B7, 0xFFFFD700};
            case "SE": return new int[]{0xFF006AA7, 0xFFFECC00, 0xFF006AA7};
            case "NO": return new int[]{0xFFBA0C2F, 0xFFFFFFFF, 0xFF00205B};
            case "DK": return new int[]{0xFFC8102E};
            case "FI": return new int[]{0xFFFFFFFF, 0xFF003580, 0xFFFFFFFF};
            case "PL": return new int[]{0xFFFFFFFF, 0xFFDC143C};
            case "AT": return new int[]{0xFFED2939, 0xFFFFFFFF, 0xFFED2939};
            case "CH": return new int[]{0xFFD52B1E};
            case "GR": return new int[]{0xFF0D5EAF, 0xFFFFFFFF, 0xFF0D5EAF};
            case "PT": vertical[0] = true; return new int[]{0xFF006600, 0xFFFF0000};
            case "RO": vertical[0] = true; return new int[]{0xFF002B7F, 0xFFFCD116, 0xFFCE1126};
            case "CN": return new int[]{0xFFDE2910};
            case "JP": return new int[]{0xFFFFFFFF};
            case "KR": return new int[]{0xFFFFFFFF};
            case "TH": return new int[]{0xFFA51931, 0xFFFFFFFF, 0xFF2D2A4A};
            case "VN": return new int[]{0xFFDA251D};
            case "PH": return new int[]{0xFF0038A8, 0xFFCE1126};
            case "NG": vertical[0] = true; return new int[]{0xFF008751, 0xFFFFFFFF, 0xFF008751};
            case "KE": return new int[]{0xFF000000, 0xFFBB0000, 0xFF006600};
            case "ET": return new int[]{0xFF078930, 0xFFFCDD09, 0xFFDA121A};
            case "ZA": return new int[]{0xFF007749, 0xFFFFFFFF, 0xFFDE3831};
            case "BR": return new int[]{0xFF009C3B, 0xFFFFDF00, 0xFF002776};
            case "AR": return new int[]{0xFF74ACDF, 0xFFFFFFFF, 0xFF74ACDF};
            case "MX": vertical[0] = true; return new int[]{0xFF006847, 0xFFFFFFFF, 0xFFCE1126};
            case "CA": vertical[0] = true; return new int[]{0xFFD80621, 0xFFFFFFFF, 0xFFD80621};
            case "AU": return new int[]{0xFF00008B};
            case "NZ": return new int[]{0xFF00247D};
            default: return null;
        }
    }

'''

MANGO_PICK = '''    private void pickCountryCode() {
        final boolean en = Lang.isEn(a);
        final String[] labels = new String[COUNTRIES.length];
        final String[] isos = new String[COUNTRIES.length];
        for (int i = 0; i < COUNTRIES.length; i++) {
            isos[i] = flagIso(COUNTRIES[i][1]);
            labels[i] = "+" + COUNTRIES[i][0] + "  " + shortCountry(en ? COUNTRIES[i][3] : COUNTRIES[i][2], en);
        }
        android.widget.ListView lv = new android.widget.ListView(a);
        lv.setAdapter(new android.widget.BaseAdapter() {
            @Override public int getCount() { return COUNTRIES.length; }
            @Override public Object getItem(int position) { return COUNTRIES[position]; }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View convertView, android.view.ViewGroup parent) {
                LinearLayout row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
                row.setPadding(dp(20), dp(12), dp(20), dp(12));
                boolean[] vert = new boolean[1];
                boolean[] saudi = new boolean[1];
                int[] bars = flagStripes(isos[position], vert, saudi);
                FlagView fv = new FlagView(a, isos[position], bars, vert[0], saudi[0]);
                LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(dp(36), dp(24));
                flp.setMargins(0, 0, dp(12), 0);
                row.addView(fv, flp);
                TextView tvv = tv(labels[position], cText(), 17f, true);
                tvv.setSingleLine(true);
                tvv.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(tvv, new LinearLayout.LayoutParams(0, -2, 1));
                return row;
            }
        });
        AlertDialog dlg = new AlertDialog.Builder(a)
                .setTitle(s("اختر مفتاح الدولة", "Choose country code"))
                .setView(lv)
                .create();
        lv.setOnItemClickListener((parent, view, which, id) -> {
            phoneCode = COUNTRIES[which][0];
            if (phoneCodeBtn != null) phoneCodeBtn.setText(isos[which] + " +" + phoneCode);
            dlg.dismiss();
        });
        dlg.show();
    }

'''

mt = read(MT)
m = re.search(r'    private void pickCountryCode\(\) \{.*?\n    \}\n\n    /\*\* Switches the account field',
              mt, re.S)
if m and 'FlagView' not in m.group(0):
    mt = mt[:m.start()] + MANGO_PICK + '    /** Switches the account field' + mt[m.end():]
    write(MT, mt)
elif not m and 'FlagView' not in mt:
    print('MISSING pickCountryCode block')
    sys.exit(1)

if 'private static final class FlagView' not in read(MT):
    rep(MT, '    private void pickCountryCode() {\n', FLAG_HELPERS + '    private void pickCountryCode() {\n')

print('1.6.16 part 2 applied')
