# What ProGuard must keep in the desktop app, beyond what Compose's own rules keep.
# ProGuard only follows the code it can read: everything below is reached another way, by a name
# in a text, by native code, or by a library that looks classes up while the app runs.

# No optimization, only shrinking: ProGuard's optimizer wrote bytecode the JVM refuses in the large
# methods Compose makes. With it the graphs of the rendered pane threw a VerifyError ("Inconsistent
# stackmap frames" in NoteeGraph), so no note with a graph could be shown or exported; without its
# reuse of variable slots, the theme's TypeKt threw a ClassFormatError (LocalVariableTable) and no
# screen could be drawn at all. Both were found by the self-test (tools/self-test.sh).
-dontoptimize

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

# JNA (the file dialogs, the Mac title bar, the Mac keychain, Windows's data protection and its
# DATA_BLOB): it reads the fields of structures and the methods of library interfaces by reflection.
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

# JavaFX Media, which plays the videos: JavaFX picks its graphics pipeline, its windowing toolkit
# and its media player by class name, and its native code calls back into its classes. It is kept
# whole, and the Windows app ships JavaFX's Windows jars as they are (windowsAppJars).
-keep class javafx.** { *; }
-keep class com.sun.javafx.** { *; }
-keep class com.sun.glass.** { *; }
-keep class com.sun.prism.** { *; }
-keep class com.sun.scenario.** { *; }
-keep class com.sun.media.** { *; }
-keep class com.sun.marlin.** { *; }
-keep class com.sun.pisces.** { *; }
-keep class com.sun.openpisces.** { *; }
-keep class com.sun.util.** { *; }
-dontwarn javafx.**
-dontwarn com.sun.javafx.**
-dontwarn com.sun.glass.**
-dontwarn com.sun.prism.**
-dontwarn com.sun.media.**

# Keychain & Agenda (@Serializable models + JNA Carbon/CoreGraphics/Win32 structures & callbacks)
-keep class com.melanoxy.noteelus.data.keychain.** { *; }
-keep class com.melanoxy.noteelus.data.agenda.** { *; }
-keep class com.melanoxy.noteelus.feature.capture.data.** { *; }
-keep class com.melanoxy.noteelus.data.mcp.** { *; }
-keep class com.melanoxy.noteelus.app.semantic.** { *; }
# The same classes where the split into modules put them: a pattern for a package that came
# whole from one kept above, a rule by class for a file that joined a package kept only in part.
# tools/modularize/proguard_check.py checks that nothing those patterns kept has fallen out
-keep class com.melanoxy.noteelus.data.search.semantic.** { *; }
-keep class com.melanoxy.noteelus.data.notes.keychain.** { *; }
-keep class com.melanoxy.noteelus.core.platform.clipboard.** { *; }
-keep class com.melanoxy.noteelus.core.platform.NoteelusCaptureLib { *; }
-keep class com.melanoxy.noteelus.core.platform.NoteelusCaptureLib$* { *; }
-keep class com.melanoxy.noteelus.core.platform.MacCaptureNativeLoader { *; }
-keep class com.melanoxy.noteelus.core.platform.MacCaptureNativeLoader$* { *; }
-keep class com.melanoxy.noteelus.core.platform.MacLoginItemNative { *; }
-keep class com.melanoxy.noteelus.core.platform.MacLoginItemNative$* { *; }
-keep class com.melanoxy.noteelus.core.platform.MacNativeLibraryKt { *; }
-keep class com.melanoxy.noteelus.core.platform.MacNativeLibraryKt$* { *; }
-keep class com.melanoxy.noteelus.core.platform.LinuxX11Hotkeys { *; }
-keep class com.melanoxy.noteelus.core.platform.LinuxX11Hotkeys$* { *; }
-keep class com.melanoxy.noteelus.core.platform.LinuxX11HotkeySpec { *; }
-keep class com.melanoxy.noteelus.core.platform.LinuxX11HotkeySpec$* { *; }
-keep class com.melanoxy.noteelus.core.platform.CaptureShortcutAction { *; }
-keep class com.melanoxy.noteelus.core.platform.CaptureShortcutAction$* { *; }
-keep class com.melanoxy.noteelus.core.platform.CaptureShortcutActionKt { *; }
-keep class com.melanoxy.noteelus.core.platform.CaptureShortcutActionKt$* { *; }
-keep class com.melanoxy.noteelus.core.platform.CaptureTempCleanup { *; }
-keep class com.melanoxy.noteelus.core.platform.CaptureTempCleanup$* { *; }
-keep class com.melanoxy.noteelus.core.drive.GoogleScopesKt { *; }
-keep class com.melanoxy.noteelus.core.drive.GoogleScopesKt$* { *; }
-keep class com.melanoxy.noteelus.core.notee.NoteeAgentSpecKt { *; }
-keep class com.melanoxy.noteelus.core.notee.NoteeAgentSpecKt$* { *; }
-keep class com.melanoxy.noteelus.data.search.AttachmentTextKt { *; }
-keep class com.melanoxy.noteelus.data.search.AttachmentTextKt$* { *; }
-keep class com.melanoxy.noteelus.core.platform.WebClipRefreshResult { *; }
-keep class com.melanoxy.noteelus.core.platform.WebClipRefreshResult$* { *; }
-keep class com.melanoxy.noteelus.core.platform.WebClipRefresher { *; }
-keep class com.melanoxy.noteelus.core.platform.WebClipRefresher$* { *; }
-keep class com.melanoxy.noteelus.core.platform.UnavailableWebClipRefresher { *; }
-keep class com.melanoxy.noteelus.core.platform.UnavailableWebClipRefresher$* { *; }
-keep class com.melanoxy.noteelus.feature.keychain.DesktopQuickFillWindowKt { *; }
-keep class com.melanoxy.noteelus.feature.keychain.DesktopQuickFillWindowKt$* { *; }
-keep class com.melanoxy.noteelus.core.notee.whiteboard.** { *; }
-keep class com.melanoxy.noteelus.app.services.AwtSystemClipboard$WinClipboardUser32 { *; }
-keep class com.melanoxy.noteelus.app.services.AwtSystemClipboard$WinClipboardKernel32 { *; }
-keep class com.melanoxy.noteelus.data.notes.services.StartupCrashGuard$WinMessageBoxUser32 { *; }

# ONNX Runtime (EmbeddingGemma 2 local semantic search & local comic translation)
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# Local comic translation models and serialization contracts
-keep class com.melanoxy.noteelus.data.localai.** { *; }
-keep class com.melanoxy.noteelus.data.comictranslation.** { *; }

# Apache PDFBox (in-app PDF page rendering on Desktop)
-keep class org.apache.pdfbox.** { *; }
-keep class org.apache.fontbox.** { *; }
-keep class org.apache.commons.logging.** { *; }
-dontwarn org.apache.pdfbox.**
-dontwarn org.apache.fontbox.**
-dontwarn org.apache.commons.logging.**
-dontwarn org.bouncycastle.**

# Zstandard JNI bindings (NBDZ update delta decompression)
-keep class com.github.luben.zstd.** { *; }
-dontwarn com.github.luben.zstd.**

# Comic archive decoders (.cb7 Apache Commons Compress + Tukaani XZ, .cbr unrar5j RAR4/RAR5)
-keep class org.apache.commons.compress.archivers.sevenz.** { *; }
-keep class org.tukaani.xz.** { *; }
-keep class be.stef.** { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn org.brotli.**
-dontwarn org.osgi.**
-dontwarn org.objectweb.asm.**
-dontwarn com.github.marschall.**
