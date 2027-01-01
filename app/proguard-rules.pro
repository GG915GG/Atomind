# Keep kotlinx.serialization generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.atomind.chat.data.model.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.atomind.chat.data.model.**$$serializer { *; }
-keep class com.atomind.chat.data.model.** { *; }

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
