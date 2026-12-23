# R8 full mode is on. Add rules here only when a release build shows a real problem.

# kotlinx.serialization: keep the generated serializers of @Serializable classes (nav keys, DTOs).
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class com.hypergrapher.flove.**
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class com.hypergrapher.flove.** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class com.hypergrapher.flove.** {
    public static ** INSTANCE;
}
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# Hilt and Dagger ship their own consumer rules.

# The heart on the feeling widget (M18): Glance creates the callback by its name. Its own rule keeps the class but not
# the constructor, which R8 no longer keeps by itself.
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    <init>();
}
