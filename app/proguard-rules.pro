# kotlinx.serialization: keep generated serializers for the contract classes.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class io.github.xkazm04.dp.contract.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.xkazm04.dp.contract.**$$serializer { *; }
