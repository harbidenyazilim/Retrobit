# Keep release mapping files private for retrace. Entry points, serializers and the
# native bridge retain their public contracts. UI and billing internals can be renamed.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve the data API and all members, but allow R8 to optimize method bodies.
# Retain the stricter barrier for persisted models and generated serializer entry points.
-keep,allowoptimization class com.retrobit.app.data.** { *; }
-keep @kotlinx.serialization.Serializable class com.retrobit.app.data.** { *; }
-keep class com.retrobit.app.data.**$$serializer { *; }
-keep class com.retrobit.app.data.**$Companion { *; }

# LibretroDroid's native bridge calls back into these classes by name over JNI and its AAR
# ships no consumer rules.
-keep class com.swordfish.libretrodroid.** { *; }
-keepclasseswithmembernames class * { native <methods>; }
