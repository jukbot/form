# Keep SQLCipher JNI & Room support classes
-keep class net.zetetic.** { *; }
-keep class net.sqlcipher.** { *; }
-keep class androidx.sqlite.** { *; }

# Keep kotlinx.serialization models & generated serializers for encrypted backup payloads and Room JSON
-keepattributes *Annotation*,InnerClasses,Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep,includedescriptorclasses class app.form.model.**$$serializer { *; }
-keepclassmembers class app.form.model.** {
    *** Companion;
}
-keep class app.form.model.** { *; }

# Keep zip4j AES-256 backup/restore classes
-keep class net.lingala.zip4j.** { *; }
-dontwarn net.lingala.zip4j.**

# Keep Android entrypoints & BuildConfig
-keep class app.form.FormApplication { *; }
-keep class app.form.MainActivity { *; }
-keep class app.form.power.BootCompletedReceiver { *; }
-keep class app.form.BuildConfig { *; }
