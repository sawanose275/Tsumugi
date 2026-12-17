# ProGuard / R8 rules for Tsumugi (Android)
# Keep Kotlinx Serialization generated serializers & models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.tsumugi.app.**$$serializer { *; }
-keepclassmembers class com.tsumugi.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.tsumugi.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room database & generated implementations
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Keep extension compatibility interfaces loaded dynamically by external extensions
-keep class eu.kanade.tachiyomi.** { *; }
-keep class mihon.** { *; }
-keep class tachiyomi.** { *; }
-keep class org.koitharu.kotatsu.parsers.** { *; }
-keep class uy.kohesive.injekt.** { *; }

# Keep JS bridge methods exposed to WebView
-keepclassmembers class com.tsumugi.app.data.remote.NuvioJsEngine$* {
    @android.webkit.JavascriptInterface <methods>;
}
