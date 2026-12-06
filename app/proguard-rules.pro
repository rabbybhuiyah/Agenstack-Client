# Hide source file names in stack traces
-renamesourcefileattribute SourceFile
# Remove line numbers from stack traces (optional for debugging)
-keepattributes Exceptions

# Enable shrinking, obfuscation, and optimization
-dontoptimize
-dontpreverify

-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider
-keep public class * extends android.app.Application

-keep class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}


-keep class kotlin.Metadata { *; }
-dontwarn kotlin.**

# If you use WebView with JS interfaces
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

-keepclassmembers class * {
    public *;
}

# If using Gson / Retrofit / serialization libraries:
-keepclassmembers class * {
    *** get*();
    void set*(***);
}

-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
    public static *** w(...);
    public static *** e(...);
}
