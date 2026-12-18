-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class com.tvclean.app.data.* { *; }
-keep class com.tvclean.core.adb.* { *; }
-dontwarn javax.net.ssl.**
