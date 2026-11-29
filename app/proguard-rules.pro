-dontwarn com.badlogic.gdx.**
-keep class com.badlogic.gdx.backends.android.** { *; }
-keep class com.badlogic.gdx.graphics.** { *; }
-keep class com.badlogic.gdx.utils.** { *; }
-keep class com.happypuppy.zonecapture.AndroidLauncher { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
