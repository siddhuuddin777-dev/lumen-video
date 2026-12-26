# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.lumen.video.**$$serializer { *; }
-keepclassmembers class com.lumen.video.** { *** Companion; }

# Media3 & FFmpeg Audio Decoder
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-keep class androidx.media3.exoplayer.** { *; }
-dontwarn androidx.media3.**

# youtubedl-android & Jackson mapper
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keepattributes Signature,EnclosingMethod
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.io.**
-dontwarn org.apache.commons.compress.**

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**

# Hilt / WorkManager
-keep class com.lumen.video.downloads.DownloadWorker { *; }
-keep class com.lumen.video.engine.PlaybackService { *; }

# Keep Room entities & DAOs safely under R8 full mode
-keep class com.lumen.video.data.db.** { *; }
