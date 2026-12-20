# Rust JNI Native Interface
-keep class com.meowcenzo.NativePlayer {
    native <methods>;
}

# Data Models & Metadata
-keep class com.meowcenzo.data.** { *; }

# Keep Compose UI & ViewModels
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * extends androidx.lifecycle.ViewModel { *; }
-keepclassmembers class * extends android.app.Service { *; }
