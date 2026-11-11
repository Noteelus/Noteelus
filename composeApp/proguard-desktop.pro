# What ProGuard must keep in the desktop app, beyond what Compose's own rules keep.
# ProGuard only follows the code it can read: everything below is reached another way, by a name
# in a text, by native code, or by a library that looks classes up while the app runs.

# Native code calls back into these methods by their exact names.
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# The database: SQLite's native driver, and the classes Room generates and finds by name.
-keep class androidx.sqlite.driver.bundled.** { *; }
-keep class * extends androidx.room3.RoomDatabase { <init>(); }
-keep class **_Impl { *; }
-keep class **DatabaseConstructor { *; }

# JNA (the file dialogs, the Mac title bar): it reads the fields of structures and the methods
# of library interfaces by reflection.
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-dontwarn java.awt.**

# D-Bus (Linux file dialogs): messages and interfaces are built by reflection.
-keep class org.freedesktop.dbus.** { *; }
-keep class * implements org.freedesktop.dbus.interfaces.DBusInterface { *; }
-keep class * extends org.freedesktop.dbus.messages.DBusSignal { *; }

# Ktor finds its network engine through a service file.
-keep class io.ktor.client.engine.java.** { *; }
-keep class * implements io.ktor.client.HttpClientEngineContainer
-keep class io.ktor.serialization.** { *; }
-dontwarn org.slf4j.**

# ProGuard 9.2 fails to optimize the long suspending syncNote of Drive sync: its code is kept as it is
-keep,includecode class com.melanoxy.noteelus.data.drive.DriveSyncEngine { *; }
