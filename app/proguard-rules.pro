# ProGuard / R8 rules for Super Android
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep interface com.superandroid.core.privilege.ISuperPrivilegedService { *; }
-keep class com.superandroid.core.privilege.ISuperPrivilegedService$** { *; }
-keep class com.superandroid.core.privilege.ShizukuUserService { *; }
-keep class rikka.shizuku.** { *; }
