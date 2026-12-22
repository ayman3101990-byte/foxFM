import pathlib
import sys

ROOT = pathlib.Path('.')

def read(p): return (ROOT / p).read_text(encoding='utf-8')
def write(p, t): (ROOT / p).write_text(t, encoding='utf-8')
def rep(p, old, new, count=1):
    t = read(p)
    if old not in t:
        print('MISSING', p, repr(old[:90])); sys.exit(1)
    write(p, t.replace(old, new, count))

# AccessUnitTest: playback URI changed, 29 channels only
rep('src/test/java/cc/vulpfm/app/AccessUnitTest.java',
    'assertEquals("foxfm-protected:///channel-0", s.grant().playback(0));',
    'assertEquals("foxfm-protected://rdo.vulpfm.cc/hls/live1/playlist.m3u8", s.grant().playback(0));')
rep('src/test/java/cc/vulpfm/app/AccessUnitTest.java',
    'assertNull(s.grant().shareable(33));',
    'assertNull(s.grant().shareable(29));')
rep('src/test/java/cc/vulpfm/app/AccessUnitTest.java',
    'for (int i = 0; i < 33; i++) {',
    'for (int i = 0; i < 29; i++) {')

# MultiSdkSmokeTest: token window is a plain android.app.Dialog now
p = 'src/test/java/cc/vulpfm/app/MultiSdkSmokeTest.java'
rep(p, 'import android.app.AlertDialog;\n', 'import android.app.AlertDialog;\nimport android.app.Dialog;\n')
rep(p, 'import org.robolectric.shadows.ShadowAlertDialog;',
    'import org.robolectric.shadows.ShadowAlertDialog;\nimport org.robolectric.shadows.ShadowDialog;')
rep(p,
'''            click(root, "FoX FM Live 1");
            AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull("token dialog did not open", dialog);''',
'''            click(root, "تفعيل التوكن");
            Dialog dialog = ShadowDialog.getLatestDialog();
            assertNotNull("token dialog did not open", dialog);''')

# RadioCatalogTest: settings tab shows the token controls
rep('src/test/java/cc/vulpfm/app/RadioCatalogTest.java',
    'assertNotNull(find(root,"مسح الكاش",false));',
    'assertNotNull(find(root,"تغيير التوكن",false));')

# ScheduleTest: placeholder/masked channel names are filtered now; use a real second channel
rep('src/test/java/cc/vulpfm/app/ScheduleTest.java',
    '.put(new JSONObject().put("name", "•••").put("commentator", "فهد العتيبي")',
    '.put(new JSONObject().put("name", "beIN Sports 2").put("commentator", "فهد العتيبي")')
rep('src/test/java/cc/vulpfm/app/ScheduleTest.java',
    'assertContainsAnywhere(decor, "قناة 2");',
    'assertContainsAnywhere(decor, "beIN Sports 2");')
print('round 2 patches applied')
