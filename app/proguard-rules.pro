# Second Space — R8 / ProGuard Rules

# Preserve line numbers and anonymized source file name for crash reporting & Play Console de-obfuscation
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# ---------------------------------------------------------------------------
# DeviceAdminReceiver & Android Work Profile (Managed Profile) APIs
# ---------------------------------------------------------------------------
-keep public class * extends android.app.admin.DeviceAdminReceiver {
    public <init>();
}
-keep class com.example.admin.MyDeviceAdminReceiver {
    public <init>();
    public void onProfileProvisioningComplete(android.content.Context, android.content.Intent);
    public void onEnabled(android.content.Context, android.content.Intent);
    public void onDisabled(android.content.Context, android.content.Intent);
}
-keepclassmembers class * extends android.app.admin.DeviceAdminReceiver {
    public void on*(android.content.Context, android.content.Intent);
}

# Keep Work Profile Manager & domain models intact for diagnostics/stack traces
-keep class com.example.work.** { *; }

# ---------------------------------------------------------------------------
# ViewModels & Lifecycle (instantiated via reflection by ViewModelProvider)
# ---------------------------------------------------------------------------
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application, ...);
}

# ---------------------------------------------------------------------------
# Jetpack Compose & Material 3 Expressive
# ---------------------------------------------------------------------------
-keepclassmembers class * implements androidx.compose.runtime.State { *; }
-keep @androidx.compose.runtime.Immutable class *
-keep @androidx.compose.runtime.Stable class *
-dontwarn androidx.compose.**

# ---------------------------------------------------------------------------
# Kotlinx Serialization (type-safe Navigation Compose @Serializable routes)
# ---------------------------------------------------------------------------
-keepattributes *Annotation*,InnerClasses
-dontnote kotlinx.serialization.Annotations.**

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Navigation route objects
-keep class com.example.SetupRoute { *; }
-keep class com.example.DashboardRoute { *; }
-keep class com.example.SettingsRoute { *; }

# ---------------------------------------------------------------------------
# Kotlin Coroutines
# ---------------------------------------------------------------------------
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn kotlinx.coroutines.flow.**

# ---------------------------------------------------------------------------
# Android R resources referenced dynamically or by system XML
# ---------------------------------------------------------------------------
-keepclassmembers class com.example.R$* {
    public static <fields>;
}
