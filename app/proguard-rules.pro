# RK DaVinci — Release R8 / ProGuard Rules
# Preserve crash stack trace line numbers safely
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod

# Keep all serialized Moshi project, timeline, color, audio, and export data models
-keep class com.example.model.** { *; }

# Keep Firebase Firestore DTOs and @Keep annotated documents
-keep @androidx.annotation.Keep class * { *; }
-keep class com.example.data.firebase.** { *; }

# Keep Room entities, summaries, and database definitions
-keep class com.example.data.local.** { *; }

# Keep Kotlin reflection metadata used by Moshi KotlinJsonAdapterFactory
-keep class kotlin.Metadata { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}

# Media3 / ExoPlayer / Transformer reflection safety
-dontwarn androidx.media3.**
-keep class androidx.media3.effect.** { *; }
-keep class androidx.media3.transformer.** { *; }

# Firebase AI Logic & App Check
-dontwarn com.google.firebase.**
