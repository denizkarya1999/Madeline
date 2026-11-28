# Madeline needs no project-specific rules: AppCompat, Material and Preference ship their own
# consumer rules, and the app uses no reflection of its own.

# Keep line numbers so Logcat stack traces from the release build stay readable.
-keepattributes SourceFile,LineNumberTable

# PyTorch Mobile and its JNI helpers are called by name from native code.
-keep class org.pytorch.** { *; }
-keep class com.facebook.jni.** { *; }
-keep class com.facebook.soloader.** { *; }
# Annotations those libraries were compiled with; they are not needed at run time.
-dontwarn javax.annotation.**
