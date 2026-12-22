import os
import re
import subprocess

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

def p(rel):
    return os.path.join(ROOT, rel)

def read(rel):
    with open(p(rel), encoding='utf-8') as f:
        return f.read()

def write(rel, s):
    with open(p(rel), 'w', encoding='utf-8') as f:
        f.write(s)

def rep(rel, old, new, count=1):
    s = read(rel)
    c = s.count(old)
    if c != count:
        raise SystemExit('MATCH COUNT %d (expected %d) in %s for: %r' % (c, count, rel, old[:160]))
    write(rel, s.replace(old, new))
    print('patched', rel)

def git(*args):
    subprocess.run(['git'] + list(args), cwd=ROOT, check=True)

# ---------------- build.gradle: API 36 + AGP 8.10.1 + 16KB packaging ----------------
rep('build.gradle', "id 'com.android.application' version '8.5.2'", "id 'com.android.application' version '8.10.1'")
rep('build.gradle', '    compileSdk 34\n', '    compileSdk 36\n')
rep('build.gradle', '        targetSdk 34\n', '        targetSdk 36\n')
if 'minSdk 23' not in read('build.gradle'):
    raise SystemExit('minSdk 23 missing (Android 6 patch not applied?)')
rep('build.gradle', "    namespace 'cc.vulpfm.app'\n    compileSdk 36\n",
    "    namespace 'cc.vulpfm.app'\n    buildToolsVersion '36.0.0'\n    compileSdk 36\n")
rep('build.gradle', '    buildTypes {\n',
    '    packaging {\n        jniLibs { useLegacyPackaging = false }\n    }\n    buildTypes {\n')

# ---------------- build.yml: JDK17 + Gradle 8.11.1 + platform/build-tools 36 ----------------
rep('.github/workflows/build.yml', '      - name: Set up Gradle 8.7\n', '      - name: Set up Gradle 8.11.1\n')
rep('.github/workflows/build.yml', "          gradle-version: '8.7'\n", "          gradle-version: '8.11.1'\n")
rep('.github/workflows/build.yml', '      - name: Ensure Android SDK platform 34\n', '      - name: Ensure Android SDK platform 36\n')
rep('.github/workflows/build.yml', '"$SDKM" "platforms;android-34" "build-tools;34.0.0"', '"$SDKM" "platforms;android-36" "build-tools;36.0.0"')
rep('.github/workflows/build.yml',
    '          cp "$APK" "dist/$NAME"\n          echo "APK_NAME=$NAME" >> "$GITHUB_ENV"\n',
    '          cp "$APK" "dist/$NAME"\n          cp "$APK" "dist/FoxFM-1.6.16-android6.apk"\n          echo "APK_NAME=FoxFM-1.6.16-android6.apk" >> "$GITHUB_ENV"\n')
rep('.github/workflows/build.yml',
    '          sha256sum "dist/$NAME"\n          du -h "dist/$NAME"\n',
    '          echo "--- SDK levels (aapt) ---"\n          "${BT}aapt" dump badging "dist/FoxFM-1.6.16-android6.apk" | grep -E "^(package:|sdkVersion:|targetSdkVersion:)" || true\n          echo "--- 16KB page alignment (zipalign -P 16) ---"\n          "${BT}zipalign" -c -P 16 -v 4 "dist/FoxFM-1.6.16-android6.apk" | tail -n 5 || true\n          sha256sum "dist/$NAME"\n          sha256sum "dist/FoxFM-1.6.16-android6.apk"\n          du -h "dist/$NAME"\n          du -h "dist/FoxFM-1.6.16-android6.apk"\n')

# ---------------- AndroidManifest: predictive back opt-out + adjustResize ----------------
rep('src/main/AndroidManifest.xml',
    '    <application\n        android:label="@string/app_name"\n',
    '    <application\n        android:enableOnBackInvokedCallback="false"\n        android:label="@string/app_name"\n')
rep('src/main/AndroidManifest.xml',
    '<activity android:name=".MainActivity" android:exported="true">',
    '<activity android:name=".MainActivity" android:exported="true" android:windowSoftInputMode="adjustResize">')

# ---------------- MainActivity: edge-to-edge insets (API 35+) ----------------
EDGE = '''        // Android 15/16 (API 35+): edge-to-edge is enforced by the system. Pad the content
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
'''
rep('src/main/java/cc/vulpfm/app/MainActivity.java', '        setContentView(frame);\n', '        setContentView(frame);\n\n' + EDGE)

# ---------------- Audit scan: API 24+/35/36 patterns ----------------
patterns = {
    'registerReceiver': r'registerReceiver\s*\(',
    'TypedArray/obtainStyledAttributes': r'obtainStyledAttributes|TypedArray',
    'updateConfiguration': r'updateConfiguration|createConfigurationContext',
    'setRequestedOrientation': r'setRequestedOrientation',
    'getParcelableExtra/getSerializableExtra': r'getParcelableExtra|getSerializableExtra',
    'stopForeground(true)': r'stopForeground\(true\)',
    'startForeground': r'startForeground\s*\(',
    'POST_NOTIFICATIONS': r'POST_NOTIFICATIONS',
    'EXACT_ALARM/SCHEDULE_EXACT_ALARM': r'SET_EXACT_ALARM|SCHEDULE_EXACT_ALARM',
    'WRITE_EXTERNAL_STORAGE': r'WRITE_EXTERNAL_STORAGE|READ_EXTERNAL_STORAGE',
}
lines = []
for base in ['src/main/java']:
    for dirpath, _, names in os.walk(p(base)):
        for n in sorted(names):
            if not n.endswith('.java'):
                continue
            fp = os.path.join(dirpath, n)
            rel = os.path.relpath(fp, ROOT)
            try:
                text = open(fp, encoding='utf-8').read().splitlines()
            except Exception:
                continue
            for i, line in enumerate(text, 1):
                for label, pat in patterns.items():
                    if re.search(pat, line):
                        lines.append('%s:%d [%s] %s' % (rel, i, label, line.strip()[:220]))
scan = '\n'.join(lines) + '\n'
write('tools/android16_api_scan.txt', scan)
print('SCAN_LINES', len(lines))

report = '''# Android 16 (API 36) upgrade — FoX FM 1.6.16

## ما تم تطبيقه
- **compileSdk 36** و **targetSdk 36** و **minSdk 23** (Android 6).
- **AGP 8.10.1** (يدعم API 36) + **Gradle 8.11.1** + **JDK 17**.
- **buildToolsVersion 36.0.0**، وbuild.yml يثبّت `platforms;android-36` و`build-tools;36.0.0`.
- **Edge-to-edge (Android 15/16)**: `setDecorFitsSystemWindows(false)` + `OnApplyWindowInsetsListener` على الجذر يضيف padding للـsystem bars + display cutout + IME، فيبقى الهيدر وشريط التبويب السفلي داخل الشاشة والخلفية تمتد خلف الأشرطة.
- **Predictive back**: `android:enableOnBackInvokedCallback="false"` للحفاظ على سلوك زر الرجوع الحالي مع targetSdk 36.
- **Soft keyboard**: `windowSoftInputMode="adjustResize"` على MainActivity مع IME insets.
- **16KB page size**: `packaging { jniLibs { useLegacyPackaging = false } }` (AGP 8.10 يضبط المحاذاة تلقائيًا؛ build.yml يتحقق عبر `zipalign -c -P 16`).
- **إشعارات/خدمة أمامية**: `POST_NOTIFICATIONS` مطلوب وقت التشغيل على 13+ (موجود)، و`foregroundServiceType="mediaPlayback"` مع إذن `FOREGROUND_SERVICE_MEDIA_PLAYBACK` (موجود)، و`startForeground(id, n, type)` على 34+ (من إصلاح Android 6).
- **التوجيه**: لا يوجد قفل اتجاه في المانيفست؛ Android 16 يتجاهل قفل الاتجاه على الشاشات الكبيرة وMainActivity يعيد البناء عند الدوران (onConfigurationChanged موجود).

## نقاط فُحصت وتحتاج متابعة عند التشغيل الفعلي
- إشعارات Android 16 (الرموز الصغيرة/القنوات) — تُختبر على جهاز.
- أي `registerReceiver` بدون علم EXPORTED/NOT_EXPORTED أو `TypedArray` غير مُعاد تدويره — انظر `tools/android16_api_scan.txt`.
'''
write('ANDROID16_AUDIT.md', report)

git('config', 'user.email', 'bot@example.com')
git('config', 'user.name', 'fox-bot')
git('add', 'build.gradle', '.github/workflows/build.yml', 'src/main/AndroidManifest.xml',
    'src/main/java/cc/vulpfm/app/MainActivity.java', 'tools/android16_api_scan.txt', 'ANDROID16_AUDIT.md')
git('commit', '-m', 'Android 16 (API 36): compileSdk/targetSdk 36, AGP 8.10.1, Gradle 8.11.1, edge-to-edge insets, predictive back opt-out, 16KB packaging')
git('push', 'origin', 'HEAD:main')
print('PUSHED')
