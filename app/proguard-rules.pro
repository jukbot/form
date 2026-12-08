# SQLCipher Android (net.zetetic:sqlcipher-android) and kotlinx.serialization ship their own
# consumer R8 rules; avoid broad wildcard keeps so R8 can shrink unused library & model code.

# Guard enum name lookups (Room / SharedPreferences / kotlinx.serialization)
-keepclassmembers enum app.form.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# zip4j uses no reflection; only suppress optional JVM/POSIX warnings so R8 strips unused formats
-dontwarn net.lingala.zip4j.**

# Strip verbose/debug log calls in release (keep Log.i / Log.w / Log.e for field diagnostics)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}

# Strip Kotlin compiler-generated null-check assertion strings in release for smaller DEX & faster calls
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void checkNotNullParameter(java.lang.Object, java.lang.String);
    public static void checkNotNullExpressionValue(java.lang.Object, java.lang.String);
    public static void checkParameterIsNotNull(java.lang.Object, java.lang.String);
    public static void checkExpressionValueIsNotNull(java.lang.Object, java.lang.String);
}

# Keep Android entrypoints
-keep class app.form.FormApplication { *; }
-keep class app.form.MainActivity { *; }
-keep class app.form.power.BootCompletedReceiver { *; }
-keep class app.form.power.FormDeviceAdminReceiver { *; }
