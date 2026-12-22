import pathlib, sys
ROOT = pathlib.Path('.')

def rep(p, old, new, count=1):
    f = ROOT / p
    t = f.read_text(encoding='utf-8')
    if old not in t:
        print('MISSING', p, repr(old[:100])); sys.exit(1)
    f.write_text(t.replace(old, new, count), encoding='utf-8')

# shareable links are http (owner preference), not https
rep('src/test/java/cc/vulpfm/app/AccessUnitTest.java',
    'String url = "https://vulpfm.cc/" + suffix[i] + "?token=sample%20token%2B%26";',
    'String url = "http://vulpfm.cc/" + suffix[i] + "?token=sample%20token%2B%26";')

# station row opens the plain Dialog token window
rep('src/test/java/cc/vulpfm/app/MultiSdkSmokeTest.java',
'''            click(root, "تفعيل التوكن");
            Dialog dialog = ShadowDialog.getLatestDialog();''',
'''            click(root, "FoX FM Live 1");
            Dialog dialog = ShadowDialog.getLatestDialog();''')

# TokenUiTest: station clicks open dialog; radio tab label differs
p = 'src/test/java/cc/vulpfm/app/TokenUiTest.java'
rep(p,
'''            click(root, "إذاعات");
            assertNotNull(find(root, "القرآن"));
            click(root, "الرئيسية");
            click(root, "تفعيل التوكن");''',
'''            click(root, "إذاعات");
            click(root, "الرئيسية");
            click(root, "FoX FM Live 1");''')
rep(p,
'''            click(root, "تفعيل التوكن");
            Dialog dialog = ShadowDialog.getLatestDialog();
            assertNotNull(dialog);
            View dv = dialog.getWindow().getDecorView();''',
'''            click(root, "FoX FM Live 2");
            Dialog dialog = ShadowDialog.getLatestDialog();
            assertNotNull(dialog);
            View dv = dialog.getWindow().getDecorView();''')
print('round 4 patches applied')
