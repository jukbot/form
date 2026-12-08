# SQLCipher Android (net.zetetic:sqlcipher-android) and kotlinx.serialization ship their own
# consumer R8 rules; avoid broad wildcard keeps so R8 can shrink unused library & model code.

# Guard enum name lookups (Room / SharedPreferences / kotlinx.serialization)
-keepclassmembers enum app.form.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# zip4j uses no reflection; only suppress optional JVM/POSIX warnings so R8 strips unused formats
-dontwarn net.lingala.zip4j.**

# Keep Android entrypoints
-keep class app.form.FormApplication { *; }
-keep class app.form.MainActivity { *; }
-keep class app.form.power.BootCompletedReceiver { *; }
-keep class app.form.power.FormDeviceAdminReceiver { *; }
