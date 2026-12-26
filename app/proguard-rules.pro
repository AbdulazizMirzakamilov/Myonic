# Keep Kotlinx Serialization generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.myonic.app.data.backup.**$$serializer { *; }
-keepclassmembers class com.myonic.app.data.backup.** {
    *** Companion;
}
-keepclasseswithmembers class com.myonic.app.data.backup.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.myonic.app.domain.program.**$$serializer { *; }
-keepclassmembers class com.myonic.app.domain.program.** {
    *** Companion;
}
-keepclasseswithmembers class com.myonic.app.domain.program.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.myonic.app.ui.navigation.**$$serializer { *; }
-keepclassmembers class com.myonic.app.ui.navigation.** {
    *** Companion;
    public static final ** INSTANCE;
}
-keepclasseswithmembers class com.myonic.app.ui.navigation.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.myonic.app.core.update.**$$serializer { *; }
-keepclassmembers class com.myonic.app.core.update.** {
    *** Companion;
}
-keepclasseswithmembers class com.myonic.app.core.update.** {
    kotlinx.serialization.KSerializer serializer(...);
}
