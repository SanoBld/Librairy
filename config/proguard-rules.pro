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
