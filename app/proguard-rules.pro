# OkHttp / Okio 自带 consumer rules，保持其平台反射与 TLS 提供者。
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# 反射调用 WebView 的 JS 接口
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# 保留协程与 Kotlin 元数据
-keep class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**
