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

# Keep Media3 service, Android Auto legacy session/browser bridges, and Home Screen Widget provider
-keep class com.noagenda.archive.playback.NoAgendaPlaybackService { *; }
-keep class com.noagenda.archive.playback.AndroidAutoLibraryCallback { *; }
-keep class com.noagenda.archive.widget.NoAgendaWidgetProvider { *; }
-keep class androidx.media3.session.** { *; }
-keep class androidx.media.** { *; }
-keep class android.support.v4.media.** { *; }
-dontwarn androidx.media3.**
-dontwarn android.support.v4.media.**

# OkHttp / Jsoup safe rules
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.jsoup.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
