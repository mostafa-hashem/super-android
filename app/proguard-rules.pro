# ProGuard / R8 rules for Super Android
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep interface com.superandroid.core.privilege.ISuperPrivilegedService { *; }
-keep class com.superandroid.core.privilege.ISuperPrivilegedService$** { *; }
-keep class com.superandroid.core.privilege.ShizukuUserService { *; }
-keep class rikka.shizuku.** { *; }

# Keep enums persisted by name in Room and DataStore so valueOf() remains intact under R8.
-keep enum com.superandroid.** { *; }
-keepclassmembers enum com.superandroid.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
