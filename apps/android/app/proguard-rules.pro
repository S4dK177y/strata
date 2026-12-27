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

# OkHttp / Ktor
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.slf4j.**
