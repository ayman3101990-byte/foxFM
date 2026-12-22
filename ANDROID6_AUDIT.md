# Fox FM - Android 6 (API 23) إلى Android 16 - تقرير فحص شامل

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
