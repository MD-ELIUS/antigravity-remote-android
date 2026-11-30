# Keep Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.umdahtech.antigravityremote.network.**$$serializer { *; }
-keepclassmembers class com.umdahtech.antigravityremote.network.** { *** Companion; }
-keep,includedescriptorclasses class com.umdahtech.antigravityremote.domain.**$$serializer { *; }
-keepclassmembers class com.umdahtech.antigravityremote.domain.** { *** Companion; }

# Keep JSch
-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**

# Keep ML Kit
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
