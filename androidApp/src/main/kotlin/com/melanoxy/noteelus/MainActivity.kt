package com.melanoxy.noteelus

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.melanoxy.noteelus.core.platform.AndroidUiFreezeWatchdog
import com.melanoxy.noteelus.data.agenda.AgendaPreferences
import com.melanoxy.noteelus.data.agenda.AgendaReminderService
import com.melanoxy.noteelus.data.agenda.EXTRA_AGENDA_REMINDER_CALENDAR_ID
import com.melanoxy.noteelus.data.agenda.EXTRA_AGENDA_REMINDER_DATE
import com.melanoxy.noteelus.data.agenda.EXTRA_AGENDA_REMINDER_EVENT_ID
import com.melanoxy.noteelus.data.agenda.EXTRA_AGENDA_REMINDER_SUBTASK_ID
import com.melanoxy.noteelus.data.agenda.EXTRA_AGENDA_REMINDER_TASK_UUID
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.keepWindowSecure
import com.melanoxy.noteelus.core.platform.ExternalFileOpenQueue
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.feature.shell.vault.ContainerDialogs
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.filekit.core.PlatformDirectory
import com.melanoxy.noteelus.core.designsystem.utils.ProvideSoftKeyboard
import com.melanoxy.noteelus.core.designsystem.theme.LocalNavigationBarBackdrop
import com.melanoxy.noteelus.core.designsystem.theme.NavigationBarBackdrop

// A FragmentActivity, which BiometricPrompt needs to show the lock's system prompt
class MainActivity : FragmentActivity() {
    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val uiFreezeWatchdog = AndroidUiFreezeWatchdog()
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                uiFreezeWatchdog.start()
            }

            override fun onPause(owner: LifecycleOwner) {
                uiFreezeWatchdog.stop()
            }
        })

        // Draw behind the system bars, as Android 15 does anyway: below it, the window keeps
        // the keyboard's insets to itself and the app never sees the keyboard. App pads its content.
        // The app is light only: the bars keep dark icons in system dark mode too, and let its
        // light background show through them
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )

        // With a lock password the window is secure: Recents shows no picture of the note and no
        // screenshot is taken, until the password is removed. Set before the first frame, and
        // followed as the password is created or removed, with no restart
        // While an encrypted container is open too, whether a password exists or not
        KoinPlatform.getKoin().getOrNull<AppLock>()?.let { lock ->
            val vault = KoinPlatform.getKoin().getOrNull<ContainerVault>()
            // And while a recovery key is on the screen: its container is still plain at that step
            val dialogs = KoinPlatform.getKoin().getOrNull<ContainerDialogs>()
            val isOpen = vault?.state?.map { it.open.isNotEmpty() } ?: flowOf(false)
            val showsAKey = dialogs?.showsARecoveryKey ?: flowOf(false)
            lifecycleScope.launch {
                lock.keepWindowSecure(alsoWhile = isOpen.combine(showsAKey) { open, key -> open || key }) { secure ->
                    if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }
        maybeRequestAgendaNotificationPermission()

        setContent {

            val configuration = LocalConfiguration.current

            // The strip under the navigation bar takes the colour the screen shows at its bottom edge
            // (the bottom bar's), asked for by the screens, read by the activity's drawing and by
            // SystemAppearance for the bar's icons
            // and, for how far the bottom bar slides down into it under a gesture bar, what is pressed
            // in the strip (buttons) and the keyboard
            val navigationBars = WindowInsets.navigationBars
            val tappableElement = WindowInsets.tappableElement
            val ime = WindowInsets.ime
            val statusBars = WindowInsets.statusBars
            val navigationBarBackdrop = remember(navigationBars, tappableElement, ime, statusBars) {
                NavigationBarBackdrop(navigationBars, tappableElement, ime, statusBars)
            }

            val defaultUriHandler = LocalUriHandler.current
            val uriHandler = remember(defaultUriHandler) {
                object : UriHandler {
                    override fun openUri(uri: String) {
                        if (uri.startsWith("mailto:", ignoreCase = true)) {
                            try {
                                startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse(uri)))
                                return
                            } catch (_: ActivityNotFoundException) {
                                // Fall through to default ACTION_VIEW handler, which also throws if no app handles it
                            }
                        }
                        defaultUriHandler.openUri(uri)
                    }
                }
            }

            // A phone has a soft keyboard: the editor keeps its focus only while it is open.
            // Judged by where it is going: a note opened while it slides down after Back would
            // take the focus and bring it back up. The system names the keyboard in use: it has
            // already changed when a switch to another one closes the first
            CompositionLocalProvider(
                LocalNavigationBarBackdrop provides navigationBarBackdrop,
                LocalUriHandler provides uriHandler,
            ) {
            ProvideSoftKeyboard(
                ime = WindowInsets.imeAnimationTarget,
                keyboardInUse = { Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) }
            ) {
                App(
                    appConfiguration = AppConfiguration(
                        screenWidthInDp = configuration.screenWidthDp.dp,
                        screenHeightInDp = configuration.screenHeightDp.dp,
                    ),
                    // Back at the root goes home as Home does: closing the activity lost the view
                    // the user was in, the editor or the rendered pane
                    onBackAtTheRoot = { moveTaskToBack(true) },
                )
            }
            }

        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return

        val reminderDate = intent.getStringExtra(EXTRA_AGENDA_REMINDER_DATE)
        if (!reminderDate.isNullOrBlank() && !intent.getBooleanExtra(EXTRA_HANDLED_AGENDA_REMINDER, false)) {
            intent.putExtra(EXTRA_HANDLED_AGENDA_REMINDER, true)
            KoinPlatform.getKoin().getOrNull<AgendaReminderService>()?.requestOpenFromExternal(
                dateIso = reminderDate,
                calendarId = intent.getStringExtra(EXTRA_AGENDA_REMINDER_CALENDAR_ID),
                eventId = intent.getStringExtra(EXTRA_AGENDA_REMINDER_EVENT_ID),
                taskUuid = intent.getStringExtra(EXTRA_AGENDA_REMINDER_TASK_UUID),
                subtaskId = intent.getStringExtra(EXTRA_AGENDA_REMINDER_SUBTASK_ID),
            )
            return
        }

        if (intent.getBooleanExtra(EXTRA_HANDLED_EXTERNAL_OPEN, false)) return

        val uris = extractIncomingUris(intent).filterNot(::isInternalPrivateUri)
        if (uris.isEmpty()) return

        intent.putExtra(EXTRA_HANDLED_EXTERNAL_OPEN, true)
        val queue = KoinPlatform.getKoin().getOrNull<ExternalFileOpenQueue>() ?: return
        queue.enqueue(uris.map { uri -> PlatformFile(uri, applicationContext) })
    }

    private fun isInternalPrivateUri(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme == "file") {
            val rawPath = uri.path ?: return true
            val canonical = runCatching { java.io.File(rawPath).canonicalPath }.getOrNull() ?: return true
            val dataDir = runCatching { java.io.File(applicationInfo.dataDir).canonicalPath }.getOrNull() ?: return true
            return canonical == dataDir || canonical.startsWith("$dataDir/")
        }
        if (scheme == "content") {
            val auth = uri.authority?.lowercase().orEmpty()
            if (auth == "${packageName}.fileprovider".lowercase()) return true
        }
        return false
    }

    private fun maybeRequestAgendaNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val prefs = KoinPlatform.getKoin().getOrNull<AgendaPreferences>() ?: return
        if (!prefs.appRemindersEnabledFlow.value || prefs.wasAndroidNotificationPermissionAsked()) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        prefs.markAndroidNotificationPermissionAsked()
        if (!granted) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_POST_NOTIFICATIONS)
        }
    }

    private fun extractIncomingUris(intent: Intent): List<Uri> {
        val collected = LinkedHashSet<Uri>()
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.let { collected += it }
            Intent.ACTION_SEND -> {
                parcelableUriExtra(intent, Intent.EXTRA_STREAM)?.let { collected += it }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                parcelableUriListExtra(intent, Intent.EXTRA_STREAM).forEach { collected += it }
            }
        }
        val clipData = intent.clipData
        if (collected.isEmpty() && clipData != null) {
            for (i in 0 until clipData.itemCount) {
                clipData.getItemAt(i).uri?.let { collected += it }
            }
        }
        return collected.toList()
    }

    @Suppress("DEPRECATION")
    private fun parcelableUriExtra(intent: Intent, name: String): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(name, Uri::class.java)
        } else {
            intent.getParcelableExtra(name)
        }

    @Suppress("DEPRECATION")
    private fun parcelableUriListExtra(intent: Intent, name: String): List<Uri> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(name, Uri::class.java).orEmpty()
        } else {
            intent.getParcelableArrayListExtra<Uri>(name).orEmpty()
        }

    private companion object {
        const val EXTRA_HANDLED_EXTERNAL_OPEN = "com.melanoxy.noteelus.HANDLED_EXTERNAL_OPEN"
        const val EXTRA_HANDLED_AGENDA_REMINDER = "com.melanoxy.noteelus.HANDLED_AGENDA_REMINDER"
        const val REQ_POST_NOTIFICATIONS = 4102
    }
}
