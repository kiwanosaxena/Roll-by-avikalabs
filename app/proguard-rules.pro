# Project specific ProGuard / R8 rules for Roll

# Preserve line numbers for debugging
-keepattributes SourceFile,LineNumberTable

# Room Database
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class * implements androidx.room.RoomDatabase
-keep class * extends androidx.room.RoomDatabase$Callback
-dontwarn androidx.room.paging.**

# Data Models
-keep class com.avikalabs.roll.data.model.** { *; }
-keep class com.avikalabs.roll.data.local.** { *; }

# WorkManager
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.Worker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class androidx.work.** { *; }

# Services, Receivers, and App Components
-keep class com.avikalabs.roll.RollApplication { *; }
-keep class com.avikalabs.roll.MainActivity { *; }
-keep class com.avikalabs.roll.service.** { *; }
-keep class com.avikalabs.roll.receiver.** { *; }
-keep class com.avikalabs.roll.wallpaper.** { *; }
-keep class com.avikalabs.roll.widget.** { *; }

# ---- Hardening for release ----
# Hide original .kt file names from stack traces (mapping file still de-obfuscates Play crash reports)
-renamesourcefileattribute SourceFile

# Flatten obfuscated classes into one package and let R8 rename more aggressively
-repackageclasses ''
-allowaccessmodification

# Strip debug logging from the release build
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
