# What R8 must keep in the Android app, beyond the rules the libraries bring themselves.

# Room finds the classes it generates by their name.
-keep class * extends androidx.room3.RoomDatabase { <init>(); }
-keep class **_Impl { *; }
-keep class **DatabaseConstructor { *; }
-keep class androidx.sqlite.driver.bundled.** { *; }

# Libraries that mention classes Android does not have; none is used on a phone.
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn java.awt.**
-dontwarn javax.swing.**

# Keychain Autofill & Agenda (@Serializable models)
-keep class com.melanoxy.noteelus.data.keychain.autofill.NoteelusAutofillService { *; }
-keep class com.melanoxy.noteelus.data.keychain.autofill.AutofillAuthActivity { *; }
-keep class com.melanoxy.noteelus.data.keychain.** { *; }
-keep class com.melanoxy.noteelus.data.agenda.** { *; }
# The same classes where the split into modules put them (tools/modularize/proguard_check.py)
-keep class com.melanoxy.noteelus.data.notes.keychain.** { *; }
-keep class com.melanoxy.noteelus.core.drive.GoogleScopesKt { *; }
-keep class com.melanoxy.noteelus.core.drive.GoogleScopesKt$* { *; }
-keep class com.melanoxy.noteelus.core.notee.whiteboard.** { *; }

# WorkManager background Drive sync & Agenda reminder workers
-keep class com.melanoxy.noteelus.data.drive.DriveSyncWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
-keep class com.melanoxy.noteelus.data.agenda.AgendaReminderWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }

# Zstandard JNI bindings (NBDZ update delta decompression)
-keep class com.github.luben.zstd.** { *; }
-dontwarn com.github.luben.zstd.**

# ML Kit, which reads the text of a picture, makes these by their name. Its own rule keeps the
# classes, but R8 no longer takes that for their constructor
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }

# Comic archive decoders (.cb7 Apache Commons Compress + Tukaani XZ, .cbr unrar5j RAR4/RAR5)
-keep class org.apache.commons.compress.archivers.sevenz.** { *; }
-keep class org.tukaani.xz.** { *; }
-keep class be.stef.** { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn org.brotli.**
-dontwarn org.osgi.**
-dontwarn org.objectweb.asm.**
