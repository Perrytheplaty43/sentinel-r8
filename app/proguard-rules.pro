# Sentinel R8 release (R8) rules.
#
# Libraries bring their own consumer rules: Compose, AndroidX (Room keeps its generated
# *_Impl classes, which RoomDatabase loads by name), kotlinx-coroutines and
# kotlinx-serialization (generated $serializer classes and Companion.serializer()).

# App code is small next to the libraries, so it is kept whole and unrenamed: no risk from the
# enum names persisted in Room / SharedPreferences, the @Serializable models used for JSON export,
# the Room entities and DAOs, or the activity class name handed to the SABRE plugin. Shrinking
# still removes the unused library code (most of material-icons-extended).
-keep class com.sentinelr8.** { *; }

# osmdroid ships no consumer rules. Its archive tile providers are created reflectively
# (ArchiveFileFactory -> Class.newInstance), so keep the library as is.
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**

# Readable stack traces from release builds.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
