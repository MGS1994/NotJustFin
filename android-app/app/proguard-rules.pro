# ==============================================================================
# NotJustFin R8 Full-Mode Minification & Resource Shrinking Rules
# ==============================================================================

-repackageclasses 'njf'
-allowaccessmodification

# Preserve generic type signatures & annotations required by Gson, Retrofit & R8 Full Mode
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault

# Keep Kotlin Metadata for Gson/Retrofit reflection on data classes & suspend endpoints
-keep class kotlin.Metadata { *; }

# Keep NotJustFin data models, Retrofit service interfaces & SMB records
-keep class com.notjustfin.android.data.** { *; }
-keep class com.notjustfin.android.smb.** { *; }

# Keep AndroidX ViewModel / AndroidViewModel constructors invoked via reflection by ViewModelProvider
-keep class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}
-keep class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application);
}

# Keep Gson TypeToken subclasses (used for SMB cast JSON deserialization)
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# Keep FileProvider, TV Voice Search ContentProvider & Android TV / Google TV Play Next provider classes
-keep class androidx.core.content.FileProvider { *; }
-keep class com.notjustfin.android.tv.TvSearchContentProvider { *; }
-keep class androidx.tvprovider.** { *; }
-dontwarn androidx.tvprovider.**

# Keep Media3 ExoPlayer, OkHttpDataSource, HLS/DASH reflection factories & Jellyfin FFmpeg JNI native methods
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-keep class org.jellyfin.media3.** { *; }
-keep class androidx.media3.datasource.okhttp.** { *; }
-keep class androidx.media3.exoplayer.hls.** { *; }
-keep class androidx.media3.exoplayer.dash.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-dontwarn androidx.media3.decoder.ffmpeg.**
-dontwarn org.jellyfin.media3.**

# Keep embedded libmpv JNI bridge and native callback signatures (eventProperty, event, logMessage)
-keep class dev.jdtech.mpv.** { *; }
-dontwarn dev.jdtech.mpv.**

# Keep Google Cast OptionsProvider (instantiated via manifest reflection), Cast SDK, MediaRouter & MediaStyle
-keep class com.notjustfin.android.cast.NotJustFinCastOptionsProvider { *; }
-keep class com.google.android.gms.cast.** { *; }
-keep class androidx.mediarouter.** { *; }
-keep class androidx.media.** { *; }
-keep class android.support.v4.media.** { *; }
-dontwarn com.google.android.gms.cast.**
-dontwarn androidx.mediarouter.**
-dontwarn androidx.media.**

# Keep SMBJ, MBassador event bus & BouncyCastle classes used via reflection for SMB2/SMB3 negotiation & auth
-keep class com.hierynomus.** { *; }
-keep class net.engio.mbassy.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn com.hierynomus.**
-dontwarn net.engio.mbassy.**
-dontwarn com.rapid7.**
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**
-dontwarn javax.security.auth.kerberos.**
-dontwarn javax.security.sasl.**
-dontwarn org.ietf.jgss.**
-dontwarn java.beans.**
-dontwarn org.slf4j.**

# Keep Tink / AndroidX EncryptedSharedPreferences proto & key manager reflection
-keep class com.google.crypto.tink.** { *; }
-keep class androidx.security.crypto.** { *; }
-dontwarn com.google.crypto.tink.**
-dontwarn sun.misc.**

# Retrofit / OkHttp / Okio / Media3 optional platform & annotation classes
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn com.google.errorprone.**
-dontwarn org.checkerframework.**
-dontwarn javax.annotation.**

# Strip verbose debug/trace logging in release APKs
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
