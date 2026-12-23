package com.melanoxy.noteelus.data.notes.services

import com.melanoxy.noteelus.core.common.appDataDirectory
import com.melanoxy.noteelus.core.common.KEY_STORE_SWITCH
import com.melanoxy.noteelus.core.common.getAppVersion
import com.melanoxy.noteelus.core.platform.CRASH_LOG_FILE_NAME
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.FileStorageManagerImpl
import com.melanoxy.noteelus.core.platform.crashSystemSummary
import com.melanoxy.noteelus.core.platform.withoutMessages
import com.sun.jna.Native
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import org.koin.mp.KoinPlatform
import java.io.File
import java.util.Collections
import java.util.IdentityHashMap
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Clock

const val STARTUP_DIALOG_SWITCH = "noteelus.startupDialog"
private const val MAX_SUMMARY_CAUSES = 4
private const val MAX_SUMMARY_CHARS = 800

/**
 * Surfaces fatal desktop startup crashes in a native OS error dialog without touching AWT, Swing,
 * Skiko, or Compose, so a failure before the first window opens (or inside AWT/Skiko initialization)
 * is never silent.
 */
object StartupCrashGuard {

    private val windowOpened = AtomicBoolean(false)
    private val dialogShown = AtomicBoolean(false)
    private val dialogSuppressed = AtomicBoolean(false)

    fun markWindowOpened() {
        windowOpened.set(true)
    }

    fun suppressDialog() {
        dialogSuppressed.set(true)
    }

    internal fun resetForTests() {
        windowOpened.set(false)
        dialogShown.set(false)
        dialogSuppressed.set(false)
    }

    internal fun isDialogAllowed(getProperty: (String) -> String? = System::getProperty): Boolean {
        if (dialogSuppressed.get()) return false
        if (getProperty(STARTUP_DIALOG_SWITCH) == "off") return false
        if (getProperty("java.awt.headless") == "true") return false
        if (getProperty(KEY_STORE_SWITCH) == "memory") return false
        return true
    }

    fun onUncaughtException(throwable: Throwable, redactMessages: Boolean) {
        maybeShowDialog(throwable, redactMessages)
    }

    fun handleFatalStartupFailure(throwable: Throwable) {
        val crashNet = runCatching { KoinPlatform.getKoin().getOrNull<CrashNet>() }.getOrNull()
        if (crashNet != null) {
            runCatching { crashNet.record(throwable) }
        } else {
            recordWithoutKoin(throwable)
        }
        val redact = crashNet?.shouldRedactMessages() ?: false
        runCatching {
            if (redact) System.err.println(withoutMessages(throwable.stackTraceToString()))
            else throwable.printStackTrace(System.err)
        }
        maybeShowDialog(throwable, redactMessages = redact)
    }

    internal fun maybeShowDialog(
        throwable: Throwable,
        redactMessages: Boolean,
        getProperty: (String) -> String? = System::getProperty,
        crashLogPathProvider: () -> String? = ::defaultCrashLogPath,
        showDialog: (String, String) -> Unit = ::showNativeErrorDialog,
    ): Boolean {
        if (windowOpened.get()) return false
        if (!isDialogAllowed(getProperty)) return false
        if (!dialogShown.compareAndSet(false, true)) return false

        val crashLogPath = runCatching { crashLogPathProvider() }.getOrNull()
        val (title, body) = formatStartupErrorDialog(
            throwable = throwable,
            crashLogPath = crashLogPath,
            redactMessages = redactMessages,
        )
        runCatching { showDialog(title, body) }
        return true
    }

    internal fun recordWithoutKoin(
        throwable: Throwable,
        fileStorageManager: FileStorageManager = FileStorageManagerImpl(),
        appVersion: () -> String = { getAppVersion() },
        systemSummary: () -> String = { crashSystemSummary() },
    ) {
        val entry = runCatching {
            val trace = throwable.stackTraceToString()
            val version = runCatching { appVersion() }.getOrNull()?.takeIf { it.isNotBlank() } ?: "?"
            val system = runCatching { systemSummary() }.getOrNull()?.takeIf { it.isNotBlank() } ?: "?"
            "${Clock.System.now()}\nNoteelus $version — $system\n$trace\n"
        }.getOrNull() ?: return

        runCatching { fileStorageManager.appendToCrashLog(entry) }
        runCatching { fileStorageManager.writePendingCrashReport(entry) }
    }

    internal fun formatStartupErrorDialog(
        throwable: Throwable,
        crashLogPath: String?,
        redactMessages: Boolean,
        locale: Locale = Locale.getDefault(),
        isWindows: Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("win"),
    ): Pair<String, String> {
        val isFrench = locale.language == "fr"
        val title = if (isFrench) {
            "Noteelus — Erreur au démarrage"
        } else {
            "Noteelus — Startup error"
        }
        val summary = summarizeThrowable(throwable, redactMessages)
        val body = buildString {
            append(
                if (isFrench) {
                    "Noteelus n'a pas pu démarrer en raison d'une erreur technique."
                } else {
                    "Noteelus could not start due to a technical error."
                },
            )
            append("\n\n")
            append(summary)
            if (!crashLogPath.isNullOrBlank()) {
                append("\n\n")
                append(if (isFrench) "Journal de plantage :\n" else "Crash log:\n")
                append(crashLogPath)
            }
            if (isWindows) {
                append("\n\n")
                append(
                    if (isFrench) {
                        "Astuce : appuyez sur Ctrl+C pour copier ce message."
                    } else {
                        "Tip: press Ctrl+C to copy this message."
                    },
                )
            }
        }
        return title to body
    }

    internal fun summarizeThrowable(throwable: Throwable, redactMessages: Boolean): String {
        val seen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
        val parts = ArrayList<String>(MAX_SUMMARY_CAUSES)
        var current: Throwable? = throwable
        while (current != null && parts.size < MAX_SUMMARY_CAUSES && seen.add(current)) {
            val className = current::class.java.name
            val line = if (redactMessages) {
                className
            } else {
                val message = current.message?.trim()?.takeIf { it.isNotEmpty() }
                if (message != null) "$className: $message" else className
            }
            parts += if (parts.isEmpty()) line else "Caused by: $line"
            current = current.cause
        }
        val joined = parts.joinToString("\n")
        return if (joined.length <= MAX_SUMMARY_CHARS) {
            joined
        } else {
            joined.take(MAX_SUMMARY_CHARS - 1) + "…"
        }
    }

    private fun defaultCrashLogPath(): String = File(appDataDirectory(), CRASH_LOG_FILE_NAME).absolutePath

    private fun showNativeErrorDialog(title: String, body: String) {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        when {
            "win" in os -> {
                runCatching {
                    val flags = WinMessageBoxUser32.MB_OK or
                        WinMessageBoxUser32.MB_ICONERROR or
                        WinMessageBoxUser32.MB_SETFOREGROUND or
                        WinMessageBoxUser32.MB_TOPMOST
                    WinMessageBoxUser32.INSTANCE.MessageBoxW(null, body, title, flags)
                }
            }
            "mac" in os -> {
                runCatching {
                    ProcessBuilder(
                        "osascript",
                        "-e", "on run argv",
                        "-e", "display alert (item 1 of argv) message (item 2 of argv) as critical",
                        "-e", "end run",
                        title,
                        body,
                    ).redirectErrorStream(true).start().waitFor()
                }
            }
            else -> {
                val zenityOk = runCatching {
                    ProcessBuilder(
                        "zenity",
                        "--error",
                        "--no-markup",
                        "--title=$title",
                        "--text=$body",
                    ).redirectErrorStream(true).start().waitFor()
                }.isSuccess
                if (!zenityOk) {
                    runCatching {
                        ProcessBuilder(
                            "kdialog",
                            "--error",
                            body,
                            "--title",
                            title,
                        ).redirectErrorStream(true).start().waitFor()
                    }
                }
            }
        }
    }

    private interface WinMessageBoxUser32 : StdCallLibrary {
        fun MessageBoxW(
            hWnd: WinDef.HWND?,
            lpText: String,
            lpCaption: String,
            uType: Int,
        ): Int

        companion object {
            const val MB_OK = 0x00000000
            const val MB_ICONERROR = 0x00000010
            const val MB_SETFOREGROUND = 0x00010000
            const val MB_TOPMOST = 0x00040000

            val INSTANCE: WinMessageBoxUser32 by lazy {
                Native.load("user32", WinMessageBoxUser32::class.java, W32APIOptions.UNICODE_OPTIONS)
            }
        }
    }
}
