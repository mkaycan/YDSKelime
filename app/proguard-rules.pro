# YDS Kelime Release ProGuard / R8 Rules
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep class com.ydskelime.app.data.** { *; }
-keep class com.ydskelime.app.domain.** { *; }
-dontwarn org.robolectric.**
