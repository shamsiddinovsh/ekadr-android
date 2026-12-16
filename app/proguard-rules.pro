# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class uz.ekadr.employee.** {
    *** Companion;
}
-keepclasseswithmembers class uz.ekadr.employee.** {
    kotlinx.serialization.KSerializer serializer(...);
}
