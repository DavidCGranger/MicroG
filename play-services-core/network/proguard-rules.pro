# The native library calls and names these.
-keep class oldandroid.http3.** { *; }
# What is not in this app, or not in this Android.
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn kotlin.**
-dontwarn oldandroid.**
