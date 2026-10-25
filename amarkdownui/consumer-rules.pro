# Consumer Proguard rules for AMarkdownUI
-keep class com.amdui.entity.** { *; }
-keepclassmembers class * {
    @androidx.compose.runtime.Composable *;
}
