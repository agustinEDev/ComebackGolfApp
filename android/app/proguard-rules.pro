# R8 rules of the app (release build). Every library brings its own (Capacitor keeps
# every Plugin subclass and its annotated methods; Firebase, AndroidX and the
# FileProvider theirs; the manifest keeps its activity, service and provider). These
# are the app's, each with why.

# Readable stack traces in Play Console, with the mapping.txt of the build
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Capacitor reads @CapacitorPlugin and @PluginMethod at run time, by reflection
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Our plugins (and the blocking ones), by package: the bridge finds them by name and
# calls their methods by the names the web app sends
-keep @com.getcapacitor.annotation.CapacitorPlugin class com.comebackgolf.app.** { *; }

# The bridge's JavaScript interface (Capacitor's MessageHandler.postMessage), called
# by name from the page
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
