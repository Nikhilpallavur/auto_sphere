# kotlinx.serialization keeps its generated serializers via @Serializable; R8 needs
# the companion/serializer members retained for every @Serializable class.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.autosphere.app.**$$serializer { *; }
-keepclassmembers class com.autosphere.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.autosphere.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit interfaces are reflected on at runtime.
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation

# Room generated implementations.
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# Tink (pulled in by androidx.security:security-crypto, which backs
# EncryptedPrefsSecureStorage) is annotated with Error Prone annotations that are
# compile-time only and deliberately not packaged. R8 treats the dangling
# references as a hard error, which failed every release build outright.
# Suppressing the warning is the documented fix — nothing is ever resolved at
# runtime, so there is nothing to keep.
-dontwarn com.google.errorprone.annotations.**

# OkHttp reaches for Conscrypt/BouncyCastle/OpenJSSE if present and falls back
# to the platform provider when they are not. None of them are dependencies
# here, so the references are expected to be absent.
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
