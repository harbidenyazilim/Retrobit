# Release builds are optimized and shrunk but never renamed, keeping the GPL build auditable
# and crash traces readable.
-dontobfuscate

-keep class com.retrobit.app.data.** { *; }

# LibretroDroid's native bridge calls back into these classes by name over JNI and its AAR
# ships no consumer rules.
-keep class com.swordfish.libretrodroid.** { *; }
-keepclasseswithmembernames class * { native <methods>; }
