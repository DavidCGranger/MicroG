# (As before Android's plugin 9: what R8 makes faster it also moves about, and Android 1.5 is particular.)
-dontoptimize

# We're referencing stuff that is unknown to the system
#-libraryjar ../unifiednlp-compat/build/classes/java/main
-dontwarn java.awt.**
-dontwarn javax.annotation.**

# External libs
-dontwarn okio.**
-dontwarn com.squareup.okhttp.**
-dontwarn org.oscim.tiling.source.OkHttpEngine
-dontwarn org.oscim.tiling.source.OkHttpEngine$OkHttpFactory
-dontwarn com.caverock.androidsvg.**
-dontwarn org.slf4j.**
-dontwarn org.codehaus.jackson.**
-dontwarn com.android.location.provider.**
-dontwarn java.lang.instrument.ClassFileTransformer
-dontwarn sun.misc.SignalHandler
-dontwarn com.android.org.conscrypt.**
-dontwarn org.apache.harmony.xnet.provider.jsse.**
-dontwarn dalvik.system.**
-dontwarn org.apache.harmony.xnet.provider.jsse.SSLParametersImpl

# Disable ProGuard Notes, they won't help here
-dontnote

# Keep dynamically loaded GMS classes
-keep public class com.google.android.gms.common.security.ProviderInstallerImpl { public *; }
-keep public class com.google.android.gms.cast.framework.internal.CastDynamiteModuleImpl { public *; }

# Keep AutoSafeParcelables
-keep,allowshrinking public class * extends org.microg.safeparcel.AutoSafeParcelable {
    @org.microg.safeparcel.SafeParceled *;
}

# Keep form data
-keepclassmembers class * {
    @org.microg.gms.common.HttpFormClient$* *;
}

# Keep our stuff
# (Under their names, as far as anything uses them: the API has the interfaces of many services that are not in this app.)
-keep,allowshrinking class org.microg.** { *; }
-keep,allowshrinking class com.google.android.gms.** { *; }
-keep,allowshrinking class com.mgoogle.** { *; }

# What apps load by name (Dynamite, ProviderInstaller, cast framework), and Conscrypt, whose native library and
# provider name its classes
-keep class com.google.android.gms.chimera.** { *; }
-keep class com.google.android.gms.dynamite.** { *; }
-keep class com.google.android.gms.common.GoogleCertificatesImpl { *; }
-keep class com.google.android.gms.common.security.** { *; }
-keep class com.google.android.gms.common.ui.** { *; }
-keep class com.google.android.gms.cast.framework.** { *; }
-keep class com.google.android.gms.measurement.internal.AppMeasurementDynamiteService { *; }
-keep class com.google.android.gms.org.conscrypt.** { *; }

# Keep asInterface method cause it's accessed from SafeParcel
-keepattributes InnerClasses
-keepclassmembers interface * extends android.os.IInterface {
    public static class *;
}
-keepclassmembers public class * extends android.os.Binder { public static *; }

# Found by name (org.microg.gms.common.Froyo.Services)
-keep class kotlinx.coroutines.android.AndroidDispatcherFactory { <init>(); }
-keep class * implements kotlinx.coroutines.CoroutineExceptionHandler { <init>(); }

# Keep library info
-keep class **.BuildConfig { *; }

# Keep protobuf class builders
-keep,allowshrinking public class com.squareup.wire.Message
-keep,allowshrinking public class * extends com.squareup.wire.Message
-keep,allowshrinking public class * extends com.squareup.wire.Message$Builder { public <init>(...); }

# Proguard configuration for Jackson 1.x
-keepclassmembers class * {
     @org.codehaus.jackson.annotate.* *;
}
