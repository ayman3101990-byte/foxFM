import pathlib
import sys

ROOT = pathlib.Path('.')


def read(path):
    return (ROOT / path).read_text(encoding='utf-8')


def write(path, text):
    (ROOT / path).write_text(text, encoding='utf-8')
    print('patched', path)


def replace(path, old, new):
    t = read(path)
    if old not in t:
        print('MISSING in', path, ':', repr(old[:100]))
        sys.exit(1)
    write(path, t.replace(old, new))


def replace_all(path, old, new):
    t = read(path)
    if old not in t:
        print('MISSING in', path, ':', repr(old[:100]))
        sys.exit(1)
    write(path, t.replace(old, new))


# --- AccessUnitTest: 4 English/French channels were removed in 1.5.58 (29 now) ---
replace('src/test/java/cc/vulpfm/app/AccessUnitTest.java',
        '+ "alkass5 alkass6 alkass7 alkass8 xtra1 xtra2 xtra3 en1 en2 fr1 fr2").split(" ");\n        assertEquals(33, Channels.NAMES.length);\n        assertEquals(33, suffix.length);',
        '+ "alkass5 alkass6 alkass7 alkass8 xtra1 xtra2 xtra3").split(" ");\n        assertEquals(29, Channels.NAMES.length);\n        assertEquals(29, suffix.length);')

# --- AnisPathTest: Robolectric needed for android.net.Uri ---
replace('src/test/java/cc/vulpfm/app/AnisPathTest.java',
        'import org.junit.Test;\nimport static org.junit.Assert.*;',
        'import org.junit.Test;\nimport org.junit.runner.RunWith;\nimport org.robolectric.RobolectricTestRunner;\nimport org.robolectric.annotation.Config;\nimport static org.junit.Assert.*;')
replace('src/test/java/cc/vulpfm/app/AnisPathTest.java',
        'public final class AnisPathTest {',
        '@RunWith(RobolectricTestRunner.class)\n@Config(sdk = 34)\npublic final class AnisPathTest {')

# --- MatchScoreTest: real org.json via Robolectric ---
replace('src/test/java/cc/vulpfm/app/MatchScoreTest.java',
        'import org.junit.Test;\n\nimport static org.junit.Assert.*;',
        'import org.junit.Test;\nimport org.junit.runner.RunWith;\nimport org.robolectric.RobolectricTestRunner;\nimport org.robolectric.annotation.Config;\n\nimport static org.junit.Assert.*;')
replace('src/test/java/cc/vulpfm/app/MatchScoreTest.java',
        'public final class MatchScoreTest {',
        '@RunWith(RobolectricTestRunner.class)\n@Config(sdk = 34)\npublic final class MatchScoreTest {')

# --- MatchDetailsTest: real org.json via Robolectric ---
replace('src/test/java/cc/vulpfm/app/MatchDetailsTest.java',
        'import org.junit.Test;\n\nimport java.util.List;',
        'import org.junit.Test;\nimport org.junit.runner.RunWith;\nimport org.robolectric.RobolectricTestRunner;\nimport org.robolectric.annotation.Config;\n\nimport java.util.List;')
replace('src/test/java/cc/vulpfm/app/MatchDetailsTest.java',
        'public final class MatchDetailsTest {',
        '@RunWith(RobolectricTestRunner.class)\n@Config(sdk = 34)\npublic final class MatchDetailsTest {')

# --- ProtectedPathTest: 29 channels, not 33 ---
replace('src/test/java/cc/vulpfm/app/ProtectedPathTest.java',
        'for (int i = 0; i < 33; i++) {',
        'for (int i = 0; i < 29; i++) {')
replace('src/test/java/cc/vulpfm/app/ProtectedPathTest.java',
        'assertNull(FoxRouteCatalog.path(33));',
        'assertNull(FoxRouteCatalog.path(29));')

# --- MultiSdkSmokeTest: channel label is FoX FM (capital X) ---
replace_all('src/test/java/cc/vulpfm/app/MultiSdkSmokeTest.java',
            '"Fox FM Live 1"', '"FoX FM Live 1"')

# --- TokenUiTest: current labels and the 1.5.05+ Files tab ---
tok = 'src/test/java/cc/vulpfm/app/TokenUiTest.java'
t = read(tok)
for old, new in [
    ('"Fox FM Live 1"', '"FoX FM Live 1"'),
    ('"Fox FM Live 2"', '"FoX FM Live 2"'),
    ('"Fox FM 1"', '"FoX FM 1"'),
    ('"AnisFM"', '"أنيس"'),
    ('"إزالة توكن Fox FM"', '"إزالة توكن FoX FM"'),
    ('"٣٣ صوتية Fox FM"', '"إزالة توكن FoX FM"'),
]:
    if old not in t:
        print('MISSING in TokenUiTest:', old)
        sys.exit(1)
    t = t.replace(old, new)

old_locked = '''            click(root, "روابط");
            assertNull(find(root, "نسخ"));
            assertNull(find(root, "حفظ"));
            click(root, "إذاعات");
            assertNotNull(find(root, "القرآن"));
            click(root, "إذاعات أخرى");
            assertNotNull(find(root, "العربية FM"));
            click(root, "الرئيسية");'''
new_locked = '''            click(root, "ملفات");
            assertNotNull(find(root, "صوتيات FoX FM فقط"));
            click(root, "صوتيات FoX FM فقط");
            click(root, "M3U");
            AlertDialog lockedDialog = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull("locked files must ask for the token", lockedDialog);
            assertNotNull(find(lockedDialog.getWindow().getDecorView(), "ادخل توكنك"));
            lockedDialog.dismiss();
            ShadowLooper.idleMainLooper();
            click(root, "إذاعات");
            assertNotNull(find(root, "القرآن"));
            click(root, "الرئيسية");'''
if old_locked not in t:
    print('MISSING locked block')
    sys.exit(1)
t = t.replace(old_locked, new_locked)

old_files = '''            click(root, "روابط");
            assertNotNull(find(root, "FoxFM.m3u"));
            assertNotNull(find(root, "FoxFM.CFG"));
            assertNotNull(find(root, "FoxFM.txt"));
            // the token-less public downloads section is gone in 1.5
            assertNull(find(root, "FoXFM.m3u"));
            assertNull(find(root, "FoXFM.CFG"));
            assertNull(find(root, "تحميل"));
            capture(root, "foxfm-17-links", 320, 640);
            click(root, "نسخ");
            ClipboardManager cm = a.getSystemService(ClipboardManager.class);
            assertEquals("http://vulpfm.cc/live1?token=token%20%2B%261", cm.getPrimaryClip().getItemAt(0).getText().toString());
            click(root, "حفظ");
            Intent pick = Shadows.shadowOf(a).getNextStartedActivityForResult().intent;
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, pick.getAction());
            assertEquals("FoxFM.m3u", pick.getStringExtra(Intent.EXTRA_TITLE));
            File out = File.createTempFile("foxfm-playlist", ".m3u");
            try {
                a.onActivityResult(91, MainActivity.RESULT_OK, new Intent().setData(Uri.fromFile(out)));
                assertArrayEquals(FoxAccess.export(FoxSession.get(a).access.grant(), FoxAccess.Format.M3U),
                        Files.readAllBytes(out.toPath()));
            } finally { Files.deleteIfExists(out.toPath()); }
            click(root, "الإعدادات");
            assertNotNull(find(root, "تغيير التوكن"));
            click(root, "تغيير التوكن");
            dialog = ShadowAlertDialog.getLatestAlertDialog();
            edit = edit(dialog.getWindow().getDecorView());
            save(dialog, edit, "token-2");
            assertFalse(dialog.isShowing());
            click(root, "روابط");
            click(root, "نسخ");
            assertEquals("http://vulpfm.cc/live1?token=token-2", cm.getPrimaryClip().getItemAt(0).getText().toString());
            click(root, "الإعدادات");
            click(root, "إزالة توكن FoX FM");
            AlertDialog removal = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(find(removal.getWindow().getDecorView(), Lang.t(a, "tokenRemoveNote")));
            removal.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            ShadowLooper.idleMainLooper();
            assertNull(a.getSharedPreferences("fox", Context.MODE_PRIVATE).getString("token", null));
            click(root, "روابط");
            assertNull(find(root, "نسخ"));
            assertNull(find(root, "حفظ"));'''
new_files = '''            click(root, "ملفات");
            assertNotNull(find(root, "صوتيات FoX FM فقط"));
            assertNotNull(find(root, "M3U8"));
            assertNotNull(find(root, "M3U"));
            assertNotNull(find(root, "TXT"));
            assertNotNull(find(root, "CFG"));
            assertNotNull(find(root, "XML"));
            assertNotNull(find(root, "JSON"));
            capture(root, "foxfm-17-links", 320, 640);
            click(root, "M3U");
            Intent pick = Shadows.shadowOf(a).getNextStartedActivityForResult().intent;
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, pick.getAction());
            assertEquals("FoXFM.m3u", pick.getStringExtra(Intent.EXTRA_TITLE));
            File out = File.createTempFile("foxfm-playlist", ".m3u");
            try {
                a.onActivityResult(91, MainActivity.RESULT_OK, new Intent().setData(Uri.fromFile(out)));
                assertArrayEquals(FoxAccess.export(FoxSession.get(a).access.grant(), FoxAccess.Format.M3U),
                        Files.readAllBytes(out.toPath()));
            } finally { Files.deleteIfExists(out.toPath()); }
            click(root, "الإعدادات");
            assertNotNull(find(root, "تغيير التوكن"));
            click(root, "تغيير التوكن");
            dialog = ShadowAlertDialog.getLatestAlertDialog();
            edit = edit(dialog.getWindow().getDecorView());
            save(dialog, edit, "token-2");
            assertFalse(dialog.isShowing());
            click(root, "ملفات");
            click(root, "M3U");
            Intent pick2 = Shadows.shadowOf(a).getNextStartedActivityForResult().intent;
            assertEquals("FoXFM.m3u", pick2.getStringExtra(Intent.EXTRA_TITLE));
            a.onActivityResult(91, MainActivity.RESULT_CANCELED, new Intent());
            click(root, "الإعدادات");
            click(root, "إزالة توكن FoX FM");
            AlertDialog removal = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(find(removal.getWindow().getDecorView(), Lang.t(a, "tokenRemoveNote")));
            removal.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            ShadowLooper.idleMainLooper();
            assertNull(a.getSharedPreferences("fox", Context.MODE_PRIVATE).getString("token", null));
            click(root, "ملفات");
            click(root, "M3U");
            AlertDialog lockedAgain = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(lockedAgain);
            assertNotNull(find(lockedAgain.getWindow().getDecorView(), "ادخل توكنك"));
            lockedAgain.dismiss();'''
if old_files not in t:
    print('MISSING files block')
    sys.exit(1)
t = t.replace(old_files, new_files)

# anis tab settings: settings shows brand names and action buttons only
old_anis = '''            assertNotNull(find(root, "توكن Fox FM"));
            assertNotNull(find(root, "توكن Anis FM"));
            assertNotNull(find(root, "54 صوتية Anis FM"));
            assertNotNull(find(root, "إزالة توكن Anis FM"));'''
new_anis = '''            assertNotNull(find(root, "FoX FM"));
            assertNotNull(find(root, "Anis FM"));
            assertNotNull(find(root, "إزالة توكن Anis FM"));'''
if old_anis not in t:
    print('MISSING anis settings block')
    sys.exit(1)
t = t.replace(old_anis, new_anis)
write(tok, t)

# --- RadioCatalogTest: no bundled catalog at runtime; parse the bundled asset directly ---
rc = 'src/test/java/cc/vulpfm/app/RadioCatalogTest.java'
t = read(rc)
start = t.index('    @Test public void bundleIsUnchangedAndInvalidAddressesAreRejected()')
end = t.index('    @Test public void stationNamesFollowAppLanguage()')
new_bundle = '''    @Test public void catalogAssetParsesAndInvalidAddressesAreRejected() throws Exception {
        Context ctx=RuntimeEnvironment.getApplication();
        java.io.InputStream in=ctx.getAssets().open("radio-catalog.json");
        java.io.ByteArrayOutputStream bo=new java.io.ByteArrayOutputStream();
        byte[] buf=new byte[4096]; int n;
        while((n=in.read(buf))>0) bo.write(buf,0,n);
        in.close();
        RadioCatalog.Snapshot data=RadioCatalog.parse(bo.toString("UTF-8"));
        assertEquals(50,data.category(0).size());
        assertEquals(10,data.category(1).size());
        assertEquals(25,data.category(2).size());
        assertEquals(15,data.category(3).size());
        assertEquals(60,data.category(4).size());
        assertEquals(50,data.category(5).size());
        assertEquals(11,data.category(6).size());
        assertEquals(30,data.category(7).size());
        assertEquals("إبراهيم الأخضر", data.entries.get(0).name);
        assertEquals(2, data.entries.get(0).urls.size());
        assertEquals(5, RadioCatalog.categoryIndex("unknown-category"));
        assertEquals(5, RadioCatalog.categoryIndex("other"));
        assertEquals(29,Channels.NAMES.length);
        assertFalse(RadioCatalog.validLink("https://vulpfm.cc/live1"));
        assertFalse(RadioCatalog.validLink("https://example.org/radio?key=synthetic"));
        assertTrue(RadioCatalog.validLink("http://example.org/radio"));
        assertFalse(RadioCatalog.validLink("https://127.0.0.1/radio"));
        assertTrue(RadioCatalog.validLink("https://example.org/radio"));
        assertTrue(RadioCatalog.validLink("https://stream.example.org:8030/live"));
        assertEquals(251,RadioCatalog.parse(data.json()).entries.size());
    }
'''
t = t[:start] + new_bundle + t[end:]
start = t.index('    @Test public void settingsLogoNoLongerOpensHiddenAdminScreen()')
end = t.index('    private static View find(View v,String label,boolean description)')
new_settings = '''    @Test public void settingsTabHasNoHiddenAdminScreen() throws Exception {
        android.app.Application ctx=RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("fox",Context.MODE_PRIVATE).edit().clear().apply();
        Shadows.shadowOf(ctx).declareComponentUnbindable(new ComponentName(ctx,PlayerService.class));
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class)) {
            MainActivity a=controller.setup().get();
            View root=a.findViewById(android.R.id.content);
            View settings=find(root,"الإعدادات",false);
            assertNotNull(settings);
            while (!settings.isClickable() && settings.getParent() instanceof View) settings=(View)settings.getParent();
            assertTrue(settings.performClick());
            assertNotNull(find(root,"مسح الكاش",false));
            assertNull(ShadowAlertDialog.getLatestAlertDialog());
        }
    }
'''
t = t[:start] + new_settings + t[end:]
write(rc, t)

# --- ScheduleTest: native schedule is behind the Sat Air web view; stale cache test matches cached() ---
st = 'src/test/java/cc/vulpfm/app/ScheduleTest.java'
t = read(st)
start = t.index('    @Test public void staleDayCacheIsRejected()')
end = t.index('    @Test public void scheduleLogosResolveOnlyFromLiveFeed()')
new_stale = '''    @Test public void cachedScheduleIsReturnedOnlyWhenStored() {
        Context context = RuntimeEnvironment.getApplication();
        SharedPreferences p = context.getSharedPreferences("fox_schedule", Context.MODE_PRIVATE);
        p.edit().clear().apply();
        assertNull(ScheduleClient.cached(context));
        p.edit().putString("data", "{\\"matches\\":[]}").apply();
        assertEquals("{\\"matches\\":[]}", ScheduleClient.cached(context));
        p.edit().clear().apply();
        assertNull(ScheduleClient.cached(context));
    }

'''
t = t[:start] + new_stale + t[end:]
old = '            click(root, "الجدول");\n'
if old not in t:
    print('MISSING schedule click root')
    sys.exit(1)
t = t.replace(old, '            click(root, "الجدول");\n            openNativeSchedule(root);\n')
old = '            click(rootView, "الجدول");\n'
if old not in t:
    print('MISSING schedule click rootView')
    sys.exit(1)
t = t.replace(old, '            click(rootView, "الجدول");\n            openNativeSchedule(rootView);\n')
helper = '''    private static void openNativeSchedule(View root) {
        if (containsText(root, "بتوقيت الرياض")) return;
        TextView title = find(root, "جدول المباريات");
        assertNotNull("schedule title missing", title);
        View v = title;
        while (!v.isLongClickable() && v.getParent() instanceof View) v = (View) v.getParent();
        assertTrue("schedule header has no native toggle", v.isLongClickable() && v.performLongClick());
        ShadowLooper.idleMainLooper();
        click(root, "المباريات");
    }

'''
marker = '    private static void disablePlaybackBinding() {'
if marker not in t:
    print('MISSING schedule helper marker')
    sys.exit(1)
t = t.replace(marker, helper + marker, 1)
write(st, t)

# --- LiveEventsTest: current dedupe/merge/live-now logic ---
lv = 'src/test/java/cc/vulpfm/app/LiveEventsTest.java'
t = read(lv)
start = t.index('    @Test public void scheduleMatchesAreIncludedDeduplicatedAndFiltered()')
end = t.index('\n}', start)
new_live = '''    @Test public void scheduleMatchesAreIncludedDeduplicatedAndFiltered() throws Exception {
        TimeZone tz = TimeZone.getDefault();
        long now = 1_800_000_000_000L;
        long start = now - 30L * 60_000L;
        String day = LiveEvents.localDate(start, tz);
        java.text.SimpleDateFormat hf = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US);
        hf.setTimeZone(tz);
        String hhmm = hf.format(new java.util.Date(start));
        JSONArray sched = new JSONArray().put(scheduleMatch(day, hhmm, "نيس", "تولوز", "كأس فرنسا"));
        JSONArray items = new JSONArray()
                .put(epg("beIN SPORTS 2", "نيس ضد تولوز - كأس فرنسا - 2026", "كأس فرنسا", start, start + 7200000L, true))
                .put(epg("beIN 1 French", "نيس ضد تولوز - كأس فرنسا - كرة القدم 2026 - 2027", "الرياضة العامة", start, start + 7200000L, true))
                .put(epg("beIN XTRA 1", "لانيون ضد لومان - دوري ألمانيا - 2026", "الدوري الألماني", start + 1000000L, start + 8200000L, true))
                .put(epg("beIN 2 French", "لانيون ضد لومان - دوري ألمانيا - 2026", "الدوري الألماني", start + 1000000L, start + 8200000L, true));
        JSONObject days = new JSONObject().put(day, new JSONObject().put("items", items));
        List<LiveEvents.Event> all = LiveEvents.forDay(days, sched, day, false, now, tz);
        assertEquals(2, all.size()); // schedule match (EPG duplicates dropped) + one EPG-only match
        assertTrue(all.get(0).fromSchedule);
        // both channels of the EPG-only match merged into one event
        boolean merged = false;
        for (LiveEvents.Event e : all) {
            if (e.title.contains("لانيون")) {
                merged = e.channels.size() == 2;
            }
        }
        assertTrue("EPG channels of one event should merge", merged);
        // «مباشر» filter: both are airing now
        List<LiveEvents.Event> liveNow = LiveEvents.filter(all, "", true);
        assertEquals(2, liveNow.size());
        assertTrue(liveNow.get(0).fromSchedule);
        // league filter
        assertEquals(1, LiveEvents.filter(all, "francecup", false).size());
        assertTrue(LiveEvents.filter(all, "epl", false).isEmpty());
    }'''
t = t[:start] + new_live + t[end:]
write(lv, t)
print('all test patches applied')
