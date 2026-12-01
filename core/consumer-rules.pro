# Keep the JNI bridge and everything it reflects into.
-keep class com.zerotier.sdk.** { *; }
-keepclasseswithmembernames class com.zerotier.sdk.** {
    native <methods>;
}
