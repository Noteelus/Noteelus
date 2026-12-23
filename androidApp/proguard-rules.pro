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
-keep class com.melanoxy.noteelus.core.notee.whiteboard.** { *; }

# WorkManager background Drive sync & Agenda reminder workers
-keep class com.melanoxy.noteelus.data.drive.DriveSyncWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
-keep class com.melanoxy.noteelus.data.agenda.AgendaReminderWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }

# Zstandard JNI bindings (NBDZ update delta decompression)
-keep class com.github.luben.zstd.** { *; }
-dontwarn com.github.luben.zstd.**
