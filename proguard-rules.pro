# VPS Pilot ProGuard 规则

# 保留 Kotlin 元数据（协程、反射依赖）
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keepclassmembers class kotlin.Metadata { public <methods>; }

# JSch：通过反射加载算法实现，必须保留
-keep class com.jcraft.jsch.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.openjsse.**

# kotlinx.serialization
-keepattributes RuntimeVisibleAnnotations
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    *** serializer(...);
}
-keepclasseswithmembers class ** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Hilt / Dagger 生成代码由 R8 规则自带，无需额外配置

# Room 生成实现
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# 移除日志（Release）
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
