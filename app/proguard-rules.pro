# The code is public, so hiding the names would only make the crash reports of the users useless.
-dontobfuscate

# The line of a crash.
-keepattributes SourceFile,LineNumberTable

# Annotations of Guava, which comes with CameraX, for translating it to another language.
-dontwarn com.google.j2objc.annotations.**
