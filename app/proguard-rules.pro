# Keep youtubedl-android, common ZipUtils, commons-compress reflection, and Jackson JSON models
-keep class com.yausername.youtubedl_android.** { *; }
-keep class com.yausername.youtubedl_common.** { *; }
-keep class com.yausername.ffmpeg.** { *; }
-keep class io.github.junkfood02.** { *; }
-keep class org.apache.commons.compress.** { *; }
-keep class org.apache.commons.io.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @com.fasterxml.jackson.annotation.* <fields>;
    @com.fasterxml.jackson.annotation.* <methods>;
}
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.io.**
-dontwarn org.apache.commons.compress.**

# Keep Media3 ExoPlayer reflection & player view hooks
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
