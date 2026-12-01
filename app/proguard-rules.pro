# KokaZero release rules

# The JNI bridge is looked up by name, never shrink it.
-keep class com.zerotier.sdk.** { *; }
-keepclasseswithmembernames class com.zerotier.sdk.** {
    native <methods>;
}

# Keep the service/receiver entry points referenced from the manifest.
-keep class dev.koka.zerotier.vpn.KokaVpnService { *; }
-keep class dev.koka.zerotier.vpn.BootReceiver { *; }
-keep class dev.koka.zerotier.vpn.KokaTileService { *; }

# Kotlin coroutines internals used through reflection by kotlinx.coroutines.
-dontwarn kotlinx.coroutines.**
