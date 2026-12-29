# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keep,includedescriptorclasses class app.strata.**$$serializer { *; }
-keepclassmembers class app.strata.** {
    *** Companion;
}
-keepclasseswithmembers class app.strata.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room & WorkManager
-keep class * extends androidx.room.RoomDatabase
-keep class androidx.work.** { *; }

# SQLCipher JNI bindings
-keep class net.zetetic.database.** { *; }

# Glance Widgets, NotificationListener, BroadcastReceiver, TileService
-keep class * implements androidx.glance.appwidget.action.ActionCallback { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class * extends android.service.notification.NotificationListenerService { *; }
-keep class * extends android.service.quicksettings.TileService { *; }
-keep class app.strata.feature.pushcapture.DraftNotificationActionReceiver { *; }

# OkHttp / Ktor
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.slf4j.**
