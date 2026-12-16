# Keep Android components & custom services/receivers/providers
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.appwidget.AppWidgetProvider

# Keep Room entities & DAOs
-keep class com.example.wallpaperchanger.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase

# Keep kotlinx.coroutines
-dontwarn kotlinx.coroutines.**
