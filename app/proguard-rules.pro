# LiquidMusic ProGuard / R8 rules
# LiquidDroid / Glasmio consumer keep rules are merged automatically from their AARs.

# NewPipeExtractor / Mozilla Rhino JS engine (GPL-3.0 / MPL-2.0)
-keep class org.mozilla.javascript.** { *; }

# Glasmio native optics JNI readback (libliquiddroid_optics.so)
-keep class io.github.neoruaa.glasmio.glass.render.LiquidDroidNativeReadback { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn org.jsoup.**
-dontwarn org.schabi.newpipe.extractor.**

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.amiami.liquidmusic.**$$serializer { *; }
-keepclassmembers class com.amiami.liquidmusic.** {
    *** Companion;
}
-keepclasseswithmembers class com.amiami.liquidmusic.** {
    kotlinx.serialization.KSerializer serializer(...);
}
