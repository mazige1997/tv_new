-keep class com.lynx.** { *; }
-keep class com.newtv.core.NativeCore { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
