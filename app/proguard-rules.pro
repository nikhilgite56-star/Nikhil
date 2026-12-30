# Add project specific ProGuard rules here.
# Preserve LiteRT-LM ToolSet annotations and reflection signatures for release builds
-keep class com.example.tools.** { *; }
-keep interface com.google.ai.edge.litertlm.ToolSet { *; }
-keep @interface com.google.ai.edge.litertlm.Tool { *; }
-keep @interface com.google.ai.edge.litertlm.ToolParam { *; }
-keepclassmembers class * implements com.google.ai.edge.litertlm.ToolSet {
    @com.google.ai.edge.litertlm.Tool <methods>;
}
-keepattributes *Annotation*,Signature,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Preserve Room database & entities
-keep class com.example.data.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}
