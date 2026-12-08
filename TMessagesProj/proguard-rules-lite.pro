-dontwarn javax.script.**
-dontwarn io.nekohasekai.**
-keep class io.nekohasekai.libbox.** { *; }
-keep interface io.nekohasekai.libbox.** { *; }
-keep class go.** { *; }
-keep class com.exteragram.messenger.updater.** { *; }
-keep interface com.exteragram.messenger.updater.** { *; }
-keep class com.exteragram.messenger.vpn.** { *; }
-keep interface com.exteragram.messenger.vpn.** { *; }
-keep class com.exteragram.messenger.preferences.TgConfig {
    public *;
}