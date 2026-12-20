# ============================================================================
# Meowcenzo R8 / ProGuard rules
# ============================================================================

# 1. JNI — Rust native audio engine (libmusic_core.so)
#    NativePlayer method names MUST NOT be renamed or JNI lookups fail at runtime.
-keep class com.meowcenzo.NativePlayer { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# 2. Data models — safe if reflection / JSON helpers are added later
-keep class com.meowcenzo.data.** { *; }

# 3. AndroidX Media / MediaSessionCompat used by PlaybackService
-keep class androidx.media.** { *; }
-keep class android.support.v4.media.** { *; }
-dontwarn androidx.media.**

# 4. Foreground service invoked via manifest + PendingIntents
-keep class com.meowcenzo.PlaybackService { *; }

# 5. Kotlin coroutines
-dontwarn kotlinx.coroutines.**
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# 6. Compose runtime / material icons
-dontwarn androidx.compose.**

# 7. Annotation / debug noise
-dontwarn org.jetbrains.annotations.**
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod, SourceFile, LineNumberTable