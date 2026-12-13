# --- PROJECT CODE (The most safe way) ---
-keep class com.simorgh.** { *; }

# --- Hilt / Dagger ---
-keep class dagger.hilt.** { *; }
-keep class androidx.hilt.** { *; }
-keep @dagger.hilt.EntryPoint class *
-keep class * implements dagger.hilt.internal.GeneratedComponent
-keep class * implements dagger.hilt.internal.ComponentEntryPoint
-keep class * implements dagger.hilt.internal.GeneratedComponentManager

# --- Protobuf Lite ---
-keep class com.google.protobuf.** { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
  <fields>;
}

# --- Kotlin Serialization ---
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class ** {
    @kotlinx.serialization.SerialName <fields>;
}
-keep class kotlinx.serialization.** { *; }

# --- Moshi / JSON ---
-keepclassmembers class * {
    @com.squareup.moshi.Json *;
}
-keep class com.squareup.moshi.** { *; }

# --- LiteRT / TensorFlow Lite ---
-keep class org.tensorflow.lite.** { *; }
-keep class com.google.ai.edge.litert.** { *; }
-keep class com.google.ai.edge.litertlm.** { *; }

# --- Ktor & OkHttp ---
-keep class io.ktor.** { *; }
-keep class okhttp3.** { *; }

# --- General ---
-keepattributes Signature, EnclosingMethod, SourceFile, LineNumberTable
-dontwarn **

