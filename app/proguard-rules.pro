# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.hasid111.conduit.data.network.**$$serializer { *; }
-keepclassmembers class io.github.hasid111.conduit.data.network.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.hasid111.conduit.data.network.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**

# Android entry points — keep all components so obfuscation doesn't break them
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Application
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider
-keep public class * extends android.app.backup.BackupAgentHelper
-keep public class * extends android.preference.Preference
-keep public class * extends android.view.View

# Keep names of methods called from XML (onClick, etc.)
-keepclassmembers class * extends android.app.Activity {
   public void *(android.view.View);
}

# Keep Room entities, DAOs, and database
-keep class io.github.hasid111.conduit.data.local.** { *; }
-keep class io.github.hasid111.conduit.data.local.**$$** { *; }

# Keep ConduitApplication fields used via reflection
-keepclassmembers class io.github.hasid111.conduit.ConduitApplication {
    ** repository;
}

# Keep ConduitRepository public API
-keep class io.github.hasid111.conduit.data.repository.ConduitRepository {
    public <init>(...);
    public *;
}

# Keep data classes used by kotlinx serialization
-keep class io.github.hasid111.conduit.data.network.** { *; }

# Keep JNI methods
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep SafeParcelable implementations (AndroidX)
-keep class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}

# Keep native method names
-keepclasseswithmembers class * {
    native <methods>;
}
