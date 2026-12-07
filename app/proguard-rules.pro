# Add project specific ProGuard rules here.
# Keep Room database schema, entities, DAOs, and model enums intact across release R8 minification.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

-keep class com.example.data.local.** { *; }
-keep class com.example.model.** { *; }
-keep class com.example.smart.** { *; }
-keep class com.example.core.** { *; }
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
