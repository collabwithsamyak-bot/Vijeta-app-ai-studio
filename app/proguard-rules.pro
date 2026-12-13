# Preserve line numbers and source names for crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlin & Coroutines
-keepclassmembers class kotlinx.coroutines.android.** { *; }
-dontwarn kotlinx.coroutines.**

# Keep Retrofit / OkHttp / Gson DTOs & Firestore models
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class com.example.data.remote.api.** { *; }
-keepclassmembers class com.example.data.remote.* { *; }
-keepclassmembers class com.example.data.local.* { *; }

# Gson reflection & generic signatures
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod
-keepattributes InnerClasses
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# Retrofit
-dontwarn retrofit2.**
-keep class retrofit2.** { *; }
-keepclasseswithmembers class * {
    @retrofit2.http.* <methods>;
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**

# Firebase Firestore / Auth / AppCheck
-keepclassmembers class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**

# Credential Manager & Google Identity
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Google Mobile Ads (AdMob)
-keep class com.google.android.gms.ads.** { *; }
-dontwarn com.google.android.gms.ads.**

# Room entities & database
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
