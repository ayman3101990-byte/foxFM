# Fox FM 1.36 — R8 keep rules (minify + shrinkResources are on for release)
-keepattributes SourceFile,LineNumberTable
-keep class cc.vulpfm.app.FoxWidget { *; }
-keep class cc.vulpfm.app.PlayerService { *; }
-keep class cc.vulpfm.app.MainActivity { *; }
-keep class cc.vulpfm.app.CacheCleanJobService { *; }
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
