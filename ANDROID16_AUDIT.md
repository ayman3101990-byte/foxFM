# Android 16 (API 36) upgrade — FoX FM 1.6.16

## ما تم تطبيقه
- **compileSdk 36** و **targetSdk 36** و **minSdk 23** (Android 6).
- **AGP 8.10.1** (يدعم API 36) + **Gradle 8.11.1** + **JDK 17** (في build.yml).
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
