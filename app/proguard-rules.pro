# Keep Kotlinx Serialization classes
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.noagenda.archive.**$$serializer { *; }
-keepclassmembers class com.noagenda.archive.** {
    *** Companion;
}
-keepclasseswithmembers class com.noagenda.archive.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room entities, DAOs, and database implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# Keep WorkManager worker constructor
-keep class com.noagenda.archive.playback.EpisodeDownloadWorker { *; }

# Keep Media3 service and Home Screen Widget provider
-keep class com.noagenda.archive.playback.NoAgendaPlaybackService { *; }
-keep class com.noagenda.archive.widget.NoAgendaWidgetProvider { *; }

# OkHttp / Jsoup safe rules
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.jsoup.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
