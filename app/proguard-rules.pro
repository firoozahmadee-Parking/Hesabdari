# Room entities and generated database accessors
-keep @androidx.room.Entity class * { *; }
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Dao interface * { *; }

# Preserve JSON model fields used by the local backup importer/exporter.
-keepclassmembers class com.firoozahmadee.hesabdari.data.** { *; }
