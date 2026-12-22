import os
import re
import subprocess
import sys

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
        raise SystemExit('MATCH COUNT %d (expected %d) in %s for: %r' % (c, count, rel, old[:120]))
    s = s.replace(old, new)
    write(rel, s)
    print('patched', rel)

def git(*args):
    subprocess.run(['git'] + list(args), cwd=ROOT, check=True)

# ---------------------------------------------------------------------------
# Commit 1: Android 6 / API 23 compatibility
# ---------------------------------------------------------------------------
rep('build.gradle', '        minSdk 24\n', '        minSdk 23\n')

MAIN = 'src/main/java/cc/vulpfm/app/MainActivity.java'
rep(MAIN,
    '            return channelNameByLogo.getOrDefault(logoPathKey(logo), "");',
    '            String hit = channelNameByLogo.get(logoPathKey(logo));\n            return hit == null ? "" : hit;')

rep(MAIN,
    '    private View epgFilterRow(String label, List<GuideKinds.Option> options, String selected,\n'
    '                              java.util.function.Consumer<String> onPick) {\n'
    '        return chipFilterRow(label, Lang.t(this, "epgAll"), options, selected, onPick);\n'
    '    }\n'
    '\n'
    '    /** Horizontal chip row: label + the all-option + one chip per option. */\n'
    '    private View chipFilterRow(String label, String allLabel, List<GuideKinds.Option> options, String selected,\n'
    '                               java.util.function.Consumer<String> onPick) {',
    '    private interface TextPick { void pick(String key); }\n'
    '\n'
    '    private View epgFilterRow(String label, List<GuideKinds.Option> options, String selected,\n'
    '                              TextPick onPick) {\n'
    '        return chipFilterRow(label, Lang.t(this, "epgAll"), options, selected, onPick);\n'
    '    }\n'
    '\n'
    '    /** Horizontal chip row: label + the all-option + one chip per option. */\n'
    '    private View chipFilterRow(String label, String allLabel, List<GuideKinds.Option> options, String selected,\n'
    '                               TextPick onPick) {')
rep(MAIN, '        all.setOnClickListener(v -> onPick.accept(""));',
    '        all.setOnClickListener(v -> onPick.pick(""));')
rep(MAIN, '            chip.setOnClickListener(v -> onPick.accept(o.key));',
    '            chip.setOnClickListener(v -> onPick.pick(o.key));')

rep(MAIN,
    '                PersistableBundle extras = new PersistableBundle();\n'
    '                extras.putBoolean("android.content.extra.IS_SENSITIVE", true);\n'
    '                clip.getDescription().setExtras(extras);',
    '                if (Build.VERSION.SDK_INT >= 24) {\n'
    '                    PersistableBundle extras = new PersistableBundle();\n'
    '                    extras.putBoolean("android.content.extra.IS_SENSITIVE", true);\n'
    '                    clip.getDescription().setExtras(extras);\n'
    '                }')

UPD = 'src/main/java/cc/vulpfm/app/UpdateChecker.java'
rep(UPD,
    '            long total = info.size > 0 ? info.size : conn.getContentLengthLong();',
    '            long total;\n'
    '            if (info.size > 0) total = info.size;\n'
    '            else if (Build.VERSION.SDK_INT >= 24) total = conn.getContentLengthLong();\n'
    '            else total = conn.getContentLength();')

FOX = 'src/main/java/cc/vulpfm/app/FoxTokenPath.java'
rep(FOX,
    'package cc.vulpfm.app;\n\nimport java.io.IOException;',
    'package cc.vulpfm.app;\n\nimport android.os.Build;\n\nimport java.io.IOException;')
rep(FOX,
    '                try { len = connection.getContentLengthLong(); } catch (RuntimeException ignored) { }',
    '                try { len = Build.VERSION.SDK_INT >= 24 ? connection.getContentLengthLong() : connection.getContentLength(); } catch (RuntimeException ignored) { }')

ANIS = 'src/main/java/cc/vulpfm/app/AnisTokenPath.java'
rep(ANIS,
    'package cc.vulpfm.app;\n\nimport java.io.Closeable;',
    'package cc.vulpfm.app;\n\nimport android.os.Build;\n\nimport java.io.Closeable;')
rep(ANIS,
    '                try { len = connection.getContentLengthLong(); } catch (RuntimeException ignored) { }',
    '                try { len = Build.VERSION.SDK_INT >= 24 ? connection.getContentLengthLong() : connection.getContentLength(); } catch (RuntimeException ignored) { }')

CACHE = 'src/main/java/cc/vulpfm/app/CacheCleaner.java'
rep(CACHE,
    'import android.content.SharedPreferences;\n',
    'import android.content.SharedPreferences;\nimport android.os.Build;\n')
rep(CACHE,
    '            if (js.getPendingJob(JOB_ID) != null) return;',
    '            if (Build.VERSION.SDK_INT >= 24 && js.getPendingJob(JOB_ID) != null) return;')

EPGAR = 'src/main/java/cc/vulpfm/app/EpgAr.java'
rep(EPGAR,
    'import java.util.ArrayList;\n',
    'import java.util.ArrayList;\nimport java.util.Collections;\n')
rep(EPGAR,
    '        te.sort((a, b) -> b.getKey().length() - a.getKey().length());',
    '        Collections.sort(te, (a, b) -> b.getKey().length() - a.getKey().length());')
rep(EPGAR,
    '        pe.sort((a, b) -> b.getKey().length() - a.getKey().length());',
    '        Collections.sort(pe, (a, b) -> b.getKey().length() - a.getKey().length());')

git('config', 'user.email', 'bot@example.com')
git('config', 'user.name', 'fox-bot')
git('add', 'build.gradle', MAIN, UPD, FOX, ANIS, CACHE, EPGAR)
git('commit', '-m', 'Android 6 (API 23): minSdk 23 + guards for API 24+ calls (List.sort, Clipboard extras, content length, JobScheduler, Map.getOrDefault, java.util.function)')
print('COMMIT1_OK')

# ---------------------------------------------------------------------------
# Commit 2: stability / foreground service / old WebView fallback
# ---------------------------------------------------------------------------
PLAYER = 'src/main/java/cc/vulpfm/app/PlayerService.java'
rep(PLAYER,
    '        NotificationManager nm = getSystemService(NotificationManager.class);\n'
    '        if (Build.VERSION.SDK_INT >= 26) {',
    '        NotificationManager nm = getSystemService(NotificationManager.class);\n'
    '        if (Build.VERSION.SDK_INT >= 26 && nm != null) {')
rep(PLAYER,
    '            try {\n'
    '                if (Build.VERSION.SDK_INT >= 29) {\n'
    '                    startForegroundService(i);\n'
    '                } else {\n'
    '                    startService(i);\n'
    '                }\n'
    '            } catch (Exception ignored) {}',
    '            try {\n'
    '                if (Build.VERSION.SDK_INT >= 26) {\n'
    '                    startForegroundService(i);\n'
    '                } else {\n'
    '                    startService(i);\n'
    '                }\n'
    '            } catch (Exception ignored) {}')
rep(PLAYER,
    '    @Override public int onStartCommand(Intent i, int f, int id) {\n'
    '        if (i != null && i.getAction() != null) {',
    '    @Override public int onStartCommand(Intent i, int f, int id) {\n'
    '        // API 26+: a startForegroundService() start must call startForeground() within 5 seconds.\n'
    '        if (Build.VERSION.SDK_INT >= 26) {\n'
    '            if (Build.VERSION.SDK_INT >= 34) {\n'
    '                startForeground(NOTIF_ID, buildStub(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);\n'
    '            } else {\n'
    '                startForeground(NOTIF_ID, buildStub());\n'
    '            }\n'
    '        }\n'
    '        if (i != null && i.getAction() != null) {')

rep(MAIN,
    '    private void buildSchedule(LinearLayout p) {\n'
    '        schedWebMode = true;',
    '    private void buildSchedule(LinearLayout p) {\n'
    '        // API 23: default to the native schedule; old stock WebViews cannot run the bundled React bundle.\n'
    '        schedWebMode = Build.VERSION.SDK_INT >= 24;')
rep(MAIN,
    '        schedWebMode = true;\n'
    '        schedWebHost = new LinearLayout(this);',
    '        schedWebMode = Build.VERSION.SDK_INT >= 24;\n'
    '        schedWebHost = new LinearLayout(this);')
rep(MAIN,
    '    @Override protected void onDestroy() {\n'
    '        try { if (svc != null) svc.setDelay(0); } catch (Throwable ignored) { }\n'
    '        super.onDestroy();\n'
    '        if (bound) { svc.setListener(null); unbindService(conn); bound = false; }\n'
    '    }',
    '    @Override protected void onDestroy() {\n'
    '        h.removeCallbacks(tick);\n'
    '        eqH.removeCallbacks(eqTick);\n'
    '        try { if (svc != null) svc.setDelay(0); } catch (Throwable ignored) { }\n'
    '        super.onDestroy();\n'
    '        if (bound && svc != null) {\n'
    '            svc.setListener(null);\n'
    '            try { unbindService(conn); } catch (Throwable ignored) { }\n'
    '            bound = false;\n'
    '        }\n'
    '    }')

git('add', PLAYER, MAIN)
git('commit', '-m', 'Stability: FGS startForeground contract (API 26+), notification null guard, native schedule fallback on API < 24, activity cleanup')
print('COMMIT2_OK')

# ---------------------------------------------------------------------------
# Commit 3: scan + report
# ---------------------------------------------------------------------------
PATTERNS = {
    'java.util.function': r'java\.util\.function',
    'java.util.stream': r'java\.util\.stream',
    'java.util.Optional': r'java\.util\.Optional',
    'java.nio.file': r'java\.nio\.file',
    'getOrDefault': r'\.getOrDefault\s*\(',
    'getContentLengthLong': r'getContentLengthLong\s*\(',
    'setExtras': r'\.setExtras\s*\(',
    'getPendingJob': r'getPendingJob\s*\(',
    'List.sort': r'(?<!Collections)(?<!Arrays)\.sort\s*\(',
    'Comparator.comparing': r'Comparator\.comparing',
    'List.of/Set.of/Map.of': r'\b(List|Set|Map)\.of\s*\(',
    'String.join': r'String\.join\s*\(',
    'java.time': r'java\.time\.',
    'Objects.': r'\bObjects\.',
    'computeIfAbsent/merge': r'\.(computeIfAbsent|computeIfPresent|putIfAbsent|merge)\s*\(',
    'removeIf': r'\.removeIf\s*\(',
    'forEach': r'\.forEach\s*\(',
    'java.util.Base64': r'java\.util\.Base64',
    'Files/Paths': r'\b(Files|Paths)\.',
    'setTooltipText': r'setTooltipText\s*\(',
    'Color.valueOf': r'Color\.valueOf\s*\(',
    'ImageDecoder': r'\bImageDecoder\b',
    'NotificationChannel': r'NotificationChannel',
    'startForegroundService': r'startForegroundService\s*\(',
    'requestPermissions': r'requestPermissions\s*\(',
}
lines = []
for base in ['src/main/java']:
    for dirpath, _, names in os.walk(p(base)):
        for n in sorted(names):
            if not n.endswith('.java'):
                continue
            fp = os.path.join(dirpath, n)
            rel = os.path.relpath(fp, ROOT)
            text = open(fp, encoding='utf-8').read().splitlines()
            for i, line in enumerate(text, 1):
                for label, pat in PATTERNS.items():
                    if re.search(pat, line):
                        lines.append('%s:%d [%s] %s' % (rel, i, label, line.strip()))
scan = '\n'.join(lines) + '\n'
write('tools/android6_api_scan.txt', scan)
print('SCAN_LINES', len(lines))

bad = [l for l in lines if '[java.util.function]' in l or '[getOrDefault]' in l or '[List.sort]' in l]
if bad:
    raise SystemExit('UNEXPECTED API 24+ USAGE AFTER PATCH:\n' + '\n'.join(bad))

report = '''# Fox FM - Android 6 (API 23) إلى Android 16 - تقرير فحص شامل

## الحالة النهائية
- minSdk: 23 (Android 6) - كان 24
- compileSdk: 34
- targetSdk: 34 (يعمل على Android 16 ضمن سلوك التوافق targetSdk 34؛ رفعه إلى 36 يحتاج AGP أحدث وplatform 36 وسلوك Edge-to-Edge الجديد)
- versionCode/versionName لم يُغيَّرا، latest.json و APK لم يُلمسا.

## مشاكل تم العثور عليها وإصلاحها
1. **minSdk 24** كان يمنع تثبيت التطبيق على Android 6 (API 23). خُفِّض إلى 23.
2. **EpgAr: List.sort()** (API 24) داخل Static initializer (ترتيب قاموس فرق/عبارات EPG) -> NoSuchMethodError عند فتح دليل EPG على Android 6. استُبدل بـ Collections.sort.
3. **UpdateChecker.getContentLengthLong()** (API 24) كان يُستدعى عند تنزيل التحديث على API 23 -> NoSuchMethodError أثناء التحديث. أصبح محروسًا بـ Build.VERSION.SDK_INT >= 24 مع getContentLength() على Android 6.
4. **FoxTokenPath.getContentLengthLong()** و **AnisTokenPath.getContentLengthLong()** (API 24) يُستدعيان عند فتح البث/فحص التوكن على API 23 -> انهيار محتمل. أصبحا محروسين بنفس الطريقة.
5. **CacheCleaner.getPendingJob()** (API 24) يُستدعى في onAppOpen -> scheduleWeekly عند كل تشغيل؛ كان سيُسقط التطبيق عند الإقلاع على Android 6. أصبح محروسًا بـ SDK_INT >= 24.
6. **MainActivity: Map.getOrDefault()** (API 24) في channelNameForLogo (تفاصيل المباراة/أسماء القنوات) -> NoSuchMethodError على API 23. استُبدل بفحص null عادي.
7. **MainActivity: java.util.function.Consumer** (API 24) في chipFilterRow/epgFilterRow -> NoClassDefFoundError/فشل تحميل عند بناء تبويب الجدول أو فلاتر الدوري/EPG على API 23. استُبدل بواجهة داخلية TextPick.
8. **MainActivity: ClipDescription.setExtras()** (API 24) في زر نسخ الرابط -> NoSuchMethodError على API 23. أصبح محروسًا بـ SDK_INT >= 24.
9. **جدول satair_web (WebView)** كان الوضع الافتراضي على API 23؛ WebView القديم المدمج في Android 6 لا يدعم حزمة React الحديثة. أصبح الوضع الافتراضي على API < 24 هو الجدول الأصلي (native) مع بقاء الضغط المطوّل على العنوان للتبديل إلى WebView.
10. **PlayerService**: كان notifyUi يستخدم startForegroundService من API 29 فقط، وonStartCommand قد لا يستدعي startForeground في 5 ثوانٍ إذا تغيّرت الحالة -> RemoteServiceException على Android 8+. الآن startForegroundService من API 26، وonStartCommand يستدعي startForeground فورًا لأي بدء على API 26+.
11. **PlayerService**: حماية null لـ NotificationManager قبل createNotificationChannel.
12. **MainActivity.onDestroy**: إزالة callbacks من h وeqH، وحماية unbindService.

## ما كان سليمًا أصلًا
- AndroidManifest: exported مضبوط على كل المكونات (Activity true للـ launcher، service/receiver/provider false)، FileProvider paths تشمل cache/updates، usesCleartextTraffic=true، أذونات FOREGROUND_SERVICE/FOREGROUND_SERVICE_MEDIA_PLAYBACK/POST_NOTIFICATIONS/RECEIVE_BOOT_COMPLETED موجودة، foregroundServiceType=mediaPlayback، لا صلاحيات تخزين خطرة.
- طلب POST_NOTIFICATIONS موجود وقت التشغيل على API 33+.
- JobScheduler (API 21) وWidget PendingIntent (getForegroundService من 26، FLAG_IMMUTABLE من 23) وFileProvider وتعيين النصوص/الألوان والأذونات: متوافقة مع API 23+.
- SharedPreferences: لا كسر للمفاتيح القديمة؛ favs/anis_favs محميّة بنسخ HashSet؛ Cache schemas (schedule v9, epg v6) كما هي.
- ProGuard/R8: إبقاء MainActivity/PlayerService/FoxWidget/CacheCleanJobService/Media3؛ لا استخدام reflection في كود التطبيق.
- الشبكة: HttpURLConnection على Threads منفصلة؛ لا شبكة على main thread في المسارات الأساسية.

## يحتاج اختبار جهاز
- Android 6 حقيقي: التثبيت والإقلاع، تشغيل صوتيات FoX/Anis، تنزيل تحديث (المسار المحمي getContentLength)، زر نسخ الرابط، تفاصيل المباراة وأسماء القنوات، فتح دليل EPG (EpgAr List.sort)، فلاتر الجدول/EPG، الجدول الافتراضي native على API 23، الويدجت.
- Android 13/14/15/16: إذن الإشعارات، التشغيل في الخلفية مع foregroundServiceType=mediaPlayback، إشعار المشغل، فتح التطبيق من الويدجت.
- Android 8-12: بدء الخدمة الأمامية من الويدجت وعدم ظهور RemoteServiceException.

## سجل الفحص الآلي (API 24+ patterns) موجود في tools/android6_api_scan.txt
'''
write('ANDROID6_AUDIT.md', report)
git('add', 'tools/android6_api_scan.txt', 'ANDROID6_AUDIT.md')
git('commit', '-m', 'Android 6 audit: add report and API 24+ scan log')
print('COMMIT3_OK')

git('push', 'origin', 'HEAD:main')
print('PUSHED')
