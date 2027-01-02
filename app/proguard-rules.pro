# Project ProGuard / R8 Rules
# Keep shrinking dead code & resources while avoiding R8 symbol obfuscation false positives on sideloaded APKs
-dontobfuscate
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Room Database & Entities
-keep class * extends androidx.room.RoomDatabase
-keepclassmembers class * {
    @androidx.room.* *;
}
-keep class com.erumi.nativeapp.core.database.entity.** { *; }
-keep class com.erumi.nativeapp.manga.data.local.*Entity { *; }

# Gson TypeTokens & Serialized Models
-keep class * extends com.google.gson.reflect.TypeToken
-keep class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.erumi.nativeapp.domain.model.** { *; }
-keep class com.erumi.nativeapp.manga.domain.models.** { *; }
-keep class com.erumi.nativeapp.core.updater.UpdateManifest { *; }
-keep class com.erumi.nativeapp.core.sync.Sync* { *; }

# Media3 / ExoPlayer & Custom DataSources / Services
-keep class com.erumi.nativeapp.core.network.DisguiseHeaderDataSource { *; }
-keep class com.erumi.nativeapp.core.network.ErumiDataSourceFactory { *; }
-keep class com.erumi.nativeapp.core.download.ErumiDownloadService { *; }
-keep class com.erumi.nativeapp.manga.data.download.MangaDownloadWorker { *; }

# Preserve source/line numbers for readable release crash stack traces
-keepattributes SourceFile,LineNumberTable

# Suppress benign third-party reflection / platform warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.jsoup.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
