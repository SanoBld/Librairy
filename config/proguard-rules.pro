-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations

# kotlinx.serialization: keep the generated serializers of every @Serializable class of the suite.
-if @kotlinx.serialization.Serializable class com.sanobld.suite.**
-keepclassmembers class <1> {
    static <1>$Companion Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers @kotlinx.serialization.Serializable class com.sanobld.suite.** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# DataStore reads its fields by name.
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite { <fields>; }

# Libraries with optional platforms.
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**
-dontwarn io.ktor.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn java.lang.management.**

# Readable crash reports.
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

# Neural voices: the native library of sherpa-onnx reads these classes and their fields by name (JNI).
-keep class com.k2fsa.sherpa.onnx.** { *; }
# commons-compress knows other formats whose libraries are not included; only tar and bzip2 are used.
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**
-dontwarn org.objectweb.asm.**
