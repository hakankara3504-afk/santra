# Retrofit, OkHttp, Room, Hilt, Coil ve kotlinx.serialization kendi kurallarını taşır.
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-keep,includedescriptorclasses class com.santra.**$$serializer { *; }
-keepclassmembers class com.santra.** { *** Companion; }
-keepclasseswithmembers class com.santra.** { kotlinx.serialization.KSerializer serializer(...); }
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
