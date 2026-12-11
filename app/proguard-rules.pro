# R2 PRO ProGuard / R8 rules (Stage 7).
#
# Conservative on purpose: the release build must behave exactly like debug.
# Only surfaces that are actually reached reflectively or from the framework
# are kept. Library consumer rules (Compose, Media3, DataStore, coroutines)
# already ship with those AARs; the rules below cover app-level surfaces.

# --- App entry points -------------------------------------------------------
-keep class com.gyan.r2pro.MainActivity { *; }
-keep class com.gyan.r2pro.** { *; }

# --- Kotlin / coroutines ----------------------------------------------------
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes *Annotation*
-keep class kotlin.Metadata { *; }
-dontwarn kotlinx.coroutines.**
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# --- Jetpack Compose ---------------------------------------------------------
# Compose runtime + material3 ship consumer rules; these guard composition
# internals accessed reflectively on some paths.
-dontwarn androidx.compose.**
-keep class androidx.compose.runtime.** { *; }
-keep class androidx.compose.ui.platform.** { *; }

# --- Media3 ExoPlayer --------------------------------------------------------
# Media3 ships consumer rules; these guard the reflective track/renderer
# loading paths used by HLS/DASH extractors.
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-keep class androidx.media3.exoplayer.source.** { *; }
-keep class androidx.media3.extractor.** { *; }

# --- DataStore ---------------------------------------------------------------
-keep class androidx.datastore.** { *; }
-dontwarn androidx.datastore.**
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

# --- org.json (framework) ----------------------------------------------------
# Persistence uses org.json directly; no reflection, but keep names stable
# for stack traces in the playback error log.
-keep class org.json.** { *; }

# --- Enums persisted by name -------------------------------------------------
# AdminRole, HomeSection, Availability, ContentType, PlanId etc. are stored
# in the local JSON by enum name (valueOf), so names must never be obfuscated.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keep enum com.gyan.r2pro.** { *; }

# --- Android framework callbacks ---------------------------------------------
-keepclassmembers class * extends android.app.Activity {
    public void *(android.view.View);
}
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# Keep source file/line info so release crash reports stay readable.
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
