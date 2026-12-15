# ElectroCalc release-правила. Debug не минифицируется; release (minify) требует keep
# для kotlinx.serialization (сериализаторы генерируются компилятором) и моделей.

-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations, RuntimeVisibleTypeAnnotations

# kotlinx.serialization core/json
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Наши @Serializable модели и seed-строки: сохраняем классы, Companion и serializer(...)
-keep,includedescriptorclasses class ru.electrocalc.app.data.model.** { *; }
-keepclassmembers class ru.electrocalc.app.data.model.** { *** Companion; }
-keepclasseswithmembers class ru.electrocalc.app.data.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class ru.electrocalc.app.data.** { *; }
-keepclassmembers class ru.electrocalc.app.data.** { *** Companion; }
-keepclasseswithmembers class ru.electrocalc.app.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room entity/DAO и Hilt-генерации (частично покрыто consumer-rules, дублируем явно)
-keep class ru.electrocalc.app.data.db.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Compose / kotlin metadata
-dontwarn org.jetbrains.annotations.**
-keep class kotlin.Metadata { *; }