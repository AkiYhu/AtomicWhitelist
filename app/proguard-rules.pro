# libxposed API 101/102 entry keep rules
-dontwarn io.github.libxposed.annotation.**
-adaptresourcefilecontents META-INF/xposed/java_init.list
-keep,allowoptimization,allowobfuscation public class * extends io.github.libxposed.api.XposedModule {
    public <init>();
}
-keep class io.github.akiyhu.atomicwhitelist.XposedEntry { *; }

# Config model is parsed by name from JSON on both sides of the hook boundary.
-keep class io.github.akiyhu.atomicwhitelist.Config { *; }

# DexKit queries and native bindings are accessed from JNI / generated schema.
-keep class org.luckypray.dexkit.** { *; }
-keep class com.google.flatbuffers.** { *; }
