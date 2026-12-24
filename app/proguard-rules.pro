-keepattributes SourceFile,LineNumberTable,*Annotation*
-renamesourcefileattribute SourceFile

# MediaPipe reads these classes from native code
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.protobuf.**
-dontwarn javax.lang.model.**
-dontwarn autovalue.shaded.**
-dontwarn com.google.auto.value.**
# MediaPipe's logger is looked up by name. Without these classes the body tracker cannot start in the release app
-keep class com.google.common.flogger.** { *; }
-dontwarn com.google.common.flogger.**

# The 3D trainer calls this from JavaScript
-keepclassmembers class com.kopanathi.fitx.trainer.TrainerWeb$Bridge { @android.webkit.JavascriptInterface <methods>; }

-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
