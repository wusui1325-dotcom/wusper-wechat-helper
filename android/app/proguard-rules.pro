-keepattributes JavascriptInterface
-keepclassmembers class com.wusper.wechathelper.collector.HiddenWeChatEngine$WeChatJsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
