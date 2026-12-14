package com.melanoxy.noteelus.ui.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.capture.CaptureDestinationKind
import com.melanoxy.noteelus.data.capture.CaptureWriteResult
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.PasswordCheck
import com.melanoxy.noteelus.data.lock.SystemAnswer
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.SystemVaultAnswer
import com.melanoxy.noteelus.data.vault.VaultAnswer
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopQuickTextCaptureWindow(
    visible: Boolean,
    initialText: String,
    initialDestKind: CaptureDestinationKind,
    appearance: UserPreferencesEntity,
    appLock: AppLock?,
    vault: ContainerVault?,
    onPrefillSelection: suspend () -> String?,
    onPickOcrRegion: () -> Unit,
    onSave: suspend (title: String, body: String, destKind: CaptureDestinationKind) -> CaptureWriteResult,
    onDismiss: () -> Unit,
    onConfigureWindow: () -> Unit = {},
) {
    if (!visible) return

    val windowState = rememberWindowState(
        position = WindowPosition(Alignment.Center),
        size = DpSize(560.dp, 400.dp),
    )
    var title by remember(visible) { mutableStateOf("") }
    var body by remember(visible, initialText) { mutableStateOf(initialText) }
    var destKind by remember(visible, initialDestKind) { mutableStateOf(initialDestKind) }
    var statusError by remember(visible) { mutableStateOf<String?>(null) }
    var blockedLock by remember(visible) { mutableStateOf<CaptureWriteResult?>(null) }
    var unlockPassword by remember(visible) { mutableStateOf("") }
    var isSaving by remember(visible) { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val bodyFocus = remember { FocusRequester() }

    fun submitSave() {
        if (isSaving || body.isBlank()) return
        isSaving = true
        statusError = null
        scope.launch {
            val result = onSave(title, body, destKind)
            isSaving = false
            when (result) {
                is CaptureWriteResult.Saved -> onDismiss()
                is CaptureWriteResult.RequiresAppUnlock,
                is CaptureWriteResult.RequiresVaultUnlock -> blockedLock = result
                is CaptureWriteResult.Error -> statusError = result.message
            }
        }
    }

    Window(
        onCloseRequest = onDismiss,
        visible = true,
        title = "Capture texte Noteelus",
        undecorated = true,
        transparent = true,
        resizable = true,
        alwaysOnTop = true,
        state = windowState,
        onPreviewKeyEvent = { ev ->
            if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                onDismiss()
                true
            } else false
        },
    ) {
        LaunchedEffect(visible) {
            runCatching { bodyFocus.requestFocus() }
        }
        LaunchedEffect(window) {
            onConfigureWindow()
            kotlinx.coroutines.delay(50L)
            onConfigureWindow()
        }

        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            val shape = RoundedCornerShape(14.dp)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp)
                    .shadow(16.dp, shape)
                    .clip(shape)
                    .background(Notee.colors.cardBg)
                    .border(1.dp, Notee.colors.borderSoft, shape)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val primary = if (KeychainPlatformActions.isMacOs) ev.isMetaPressed else ev.isCtrlPressed
                        when {
                            ev.key == Key.Escape -> { onDismiss(); true }
                            ev.key == Key.Enter && primary -> { submitSave(); true }
                            else -> false
                        }
                    }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Capture texte rapide",
                        style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Notee.colors.text),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallActionChip(label = "Sélection", isActive = false) {
                            scope.launch {
                                val sel = onPrefillSelection()
                                if (!sel.isNullOrBlank()) {
                                    body = if (body.isBlank()) sel else "$body\n\n$sel"
                                } else {
                                    statusError = "Aucune sélection récupérée"
                                }
                            }
                        }
                        SmallActionChip(label = "OCR écran", isActive = false) {
                            onPickOcrRegion()
                        }
                    }
                }

                // Destination selector
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "Vers :",
                        style = EditorStyle().copy(fontSize = 11.sp, color = Notee.colors.textFaded),
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                    SmallActionChip("Inbox", destKind == CaptureDestinationKind.INBOX) {
                        destKind = CaptureDestinationKind.INBOX
                        blockedLock = null
                    }
                    SmallActionChip("Note active", destKind == CaptureDestinationKind.ACTIVE_NOTE) {
                        destKind = CaptureDestinationKind.ACTIVE_NOTE
                        blockedLock = null
                    }
                    SmallActionChip("Nouvelle note", destKind == CaptureDestinationKind.NEW_NOTE) {
                        destKind = CaptureDestinationKind.NEW_NOTE
                        blockedLock = null
                    }
                    SmallActionChip("Presse-papiers", destKind == CaptureDestinationKind.CLIPBOARD) {
                        destKind = CaptureDestinationKind.CLIPBOARD
                        blockedLock = null
                    }
                }

                // Optional title
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Notee.colors.insetBg)
                        .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    if (title.isEmpty()) {
                        Text(
                            text = "Titre optionnel…",
                            style = EditorStyle().copy(fontSize = 12.sp, color = Notee.colors.textFaded),
                        )
                    }
                    BasicTextField(
                        value = title,
                        onValueChange = { title = it },
                        singleLine = true,
                        textStyle = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                        cursorBrush = SolidColor(Notee.colors.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown &&
                                    (ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                                ) {
                                    submitSave()
                                    true
                                } else false
                            },
                    )
                }

                // Markdown / Notee body
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .heightIn(min = 120.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Notee.colors.insetBgSoft)
                        .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                ) {
                    if (body.isEmpty()) {
                        Text(
                            text = "Écrire ou coller du texte Notee / Markdown…",
                            style = EditorStyle().copy(fontSize = 13.sp, color = Notee.colors.textFaded),
                        )
                    }
                    BasicTextField(
                        value = body,
                        onValueChange = { body = it },
                        textStyle = EditorStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
                        cursorBrush = SolidColor(Notee.colors.accent),
                        modifier = Modifier.fillMaxSize().focusRequester(bodyFocus),
                    )
                }

                // Inline lock prompt if blocked
                val lockPrompt = blockedLock
                if (lockPrompt != null) {
                    InlineCaptureUnlockBar(
                        blocked = lockPrompt,
                        password = unlockPassword,
                        onPasswordChange = { unlockPassword = it; statusError = null },
                        appLock = appLock,
                        vault = vault,
                        onUnlocked = {
                            blockedLock = null
                            unlockPassword = ""
                            submitSave()
                        },
                        onUnlockFailed = { msg -> statusError = msg },
                        onRedirectPlain = {
                            destKind = CaptureDestinationKind.INBOX
                            blockedLock = null
                        },
                    )
                }

                statusError?.let { err ->
                    Text(err, style = EditorStyle().copy(fontSize = 11.sp, color = Notee.colors.error))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${if (KeychainPlatformActions.isMacOs) "Cmd" else "Ctrl"}+Entrée pour enregistrer · Échap",
                        style = EditorStyle().copy(fontSize = 10.sp, color = Notee.colors.textFaded),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallActionChip(label = "Annuler", isActive = false, onClick = onDismiss)
                        SmallActionChip(label = if (isSaving) "Enregistrement…" else "Enregistrer", isActive = true) {
                            submitSave()
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun InlineCaptureUnlockBar(
    blocked: CaptureWriteResult,
    password: String,
    onPasswordChange: (String) -> Unit,
    appLock: AppLock?,
    vault: ContainerVault?,
    onUnlocked: () -> Unit,
    onUnlockFailed: (String) -> Unit,
    onRedirectPlain: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val title = when (blocked) {
        is CaptureWriteResult.RequiresAppUnlock -> "Noteelus est verrouillé"
        is CaptureWriteResult.RequiresVaultUnlock -> "Coffre « ${blocked.containerName} » verrouillé"
        else -> return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.insetBg)
            .border(1.dp, Notee.colors.accent.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text))
            if (blocked is CaptureWriteResult.RequiresVaultUnlock) {
                SmallActionChip(label = "Vers Inbox clair", isActive = false, onClick = onRedirectPlain)
            }
        }
        fun submitUnlock() {
            scope.launch {
                when (blocked) {
                    is CaptureWriteResult.RequiresAppUnlock -> {
                        val lock = appLock ?: return@launch
                        if (lock.unlock(password) is PasswordCheck.Right) onUnlocked()
                        else onUnlockFailed("Mot de passe incorrect")
                    }
                    is CaptureWriteResult.RequiresVaultUnlock -> {
                        val v = vault ?: return@launch
                        val chars = password.toCharArray()
                        val res = v.unlock(blocked.containerId, chars)
                        chars.fill(' ')
                        if (res == VaultAnswer.Done) onUnlocked()
                        else onUnlockFailed("Mot de passe du coffre incorrect")
                    }
                    else -> Unit
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Notee.colors.cardBg)
                    .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            ) {
                if (password.isEmpty()) {
                    Text("Mot de passe…", style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textFaded))
                }
                BasicTextField(
                    value = password,
                    onValueChange = onPasswordChange,
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    textStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                    cursorBrush = SolidColor(Notee.colors.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown &&
                                (ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                            ) {
                                submitUnlock()
                                true
                            } else false
                        },
                )
            }
            SmallActionChip(label = "Déverrouiller", isActive = true) { submitUnlock() }
            val canBiometric = when (blocked) {
                is CaptureWriteResult.RequiresAppUnlock -> appLock?.state?.value?.systemUnlock == true
                is CaptureWriteResult.RequiresVaultUnlock -> false
                else -> false
            }
            if (canBiometric) {
                SmallActionChip(label = "Biométrie", isActive = false) {
                    scope.launch {
                        val lock = appLock ?: return@launch
                        if (lock.unlockWithSystem("Noteelus") == SystemAnswer.Verified) onUnlocked()
                    }
                }
            } else if (blocked is CaptureWriteResult.RequiresVaultUnlock && vault != null) {
                SmallActionChip(label = "Système", isActive = false) {
                    scope.launch {
                        val res = vault.unlockWithSystem(blocked.containerId, blocked.containerName)
                        if (res is SystemVaultAnswer.Done) onUnlocked()
                    }
                }
            }
        }
    }
}
