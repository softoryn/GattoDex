# TensorFlow Lite uses JNI + reflection internally.
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**
-keep class com.google.ai.edge.litert.** { *; }
-dontwarn com.google.ai.edge.litert.**
-dontwarn com.google.auto.value.**

# kotlinx.serialization (library ships its own rules; keep our models just in case)
-keep,includedescriptorclasses class com.gattodex.app.data.**$$serializer { *; }
-keepclassmembers class com.gattodex.app.data.** {
    *** Companion;
}
