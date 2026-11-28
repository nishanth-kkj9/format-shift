# Keep kotlinx.serialization classes
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.SerializationKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}

# Room entities and DAOs
-keep class com.example.storage.HistoryEntity { *; }
-keep class com.example.storage.TaskJournalEntity { *; }
-keep class com.example.storage.FormatShiftDatabase_Impl { *; }

# AndroidSVG reflection/parser keep rules
-keep class com.caverock.androidsvg.** { *; }
-dontwarn com.caverock.androidsvg.**

# Optional locally bundled FFmpegKitNext AAR (invoked via reflection adapter)
-keep class com.arthenica.ffmpegkit.** { *; }
-dontwarn com.arthenica.ffmpegkit.**
