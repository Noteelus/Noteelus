package com.melanoxy.noteelus.feature.capture.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.collectAsState
import com.melanoxy.noteelus.data.localai.AutoOrgSuggestion
import com.melanoxy.noteelus.data.localai.LocalAiBridge
import com.melanoxy.noteelus.data.localai.LocalAiRequestOptions
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.FocusRequester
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
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.feature.capture.data.CaptureDestinationKind
import com.melanoxy.noteelus.feature.capture.data.CaptureWriteResult
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.PasswordCheck
import com.melanoxy.noteelus.data.notes.lock.SystemAnswer
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.SystemVaultAnswer
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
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
    onTranslateText: ((String) -> Unit)? = null,
    onSave: suspend (title: String, body: String, destKind: CaptureDestinationKind) -> CaptureWriteResult,
    onDismiss: () -> Unit,
    onConfigureWindow: () -> Unit = {},
    hiddenForOcr: Boolean = false,
    pendingOcrText: String? = null,
    onConsumePendingOcrText: () -> Unit = {},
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

    LaunchedEffect(pendingOcrText) {
        val ocr = pendingOcrText ?: return@LaunchedEffect
        if (ocr.isNotBlank()) {
            body = if (body.isBlank()) ocr else "$body\n\n$ocr"
            statusError = null
        }
        onConsumePendingOcrText()
    }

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

    CaptureThemedWindow(
        title = "Capture texte Noteelus",
        state = windowState,
        appearance = appearance,
        onCloseRequest = onDismiss,
        visible = !hiddenForOcr,
        resizable = true,
        configureKey = !hiddenForOcr,
        onConfigureWindow = onConfigureWindow,
    ) {
        LaunchedEffect(visible, hiddenForOcr) {
            if (!hiddenForOcr) {
                runCatching { bodyFocus.requestFocus() }
            }
        }
        DesktopQuickTextCaptureContent(
            title = title,
            onTitleChange = { title = it },
            body = body,
            onBodyChange = { body = it },
            destKind = destKind,
            onDestKindChange = {
                destKind = it
                blockedLock = null
            },
            statusError = statusError,
            blockedLock = blockedLock,
            unlockPassword = unlockPassword,
            onUnlockPasswordChange = { unlockPassword = it; statusError = null },
            isSaving = isSaving,
            appLock = appLock,
            vault = vault,
            onPrefillSelection = {
                scope.launch {
                    val sel = onPrefillSelection()
                    if (!sel.isNullOrBlank()) {
                        body = if (body.isBlank()) sel else "$body\n\n$sel"
                    } else {
                        statusError = "Aucune sélection récupérée"
                    }
                }
            },
            onPickOcrRegion = onPickOcrRegion,
            onTranslateText = onTranslateText?.let { cb ->
                {
                    if (body.isNotBlank()) {
                        onDismiss()
                        cb(body)
                    }
                }
            },
            onSubmitSave = ::submitSave,
            onUnlockSuccess = {
                blockedLock = null
                unlockPassword = ""
                submitSave()
            },
            onUnlockFailed = { msg -> statusError = msg },
            onRedirectPlain = {
                destKind = CaptureDestinationKind.INBOX
                blockedLock = null
            },
            onDismiss = onDismiss,
            bodyFocus = bodyFocus,
            modifier = Modifier.fillMaxSize().padding(10.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopQuickTextCaptureContent(
    title: String,
    onTitleChange: (String) -> Unit,
    body: String,
    onBodyChange: (String) -> Unit,
    destKind: CaptureDestinationKind,
    onDestKindChange: (CaptureDestinationKind) -> Unit,
    statusError: String?,
    blockedLock: CaptureWriteResult?,
    unlockPassword: String,
    onUnlockPasswordChange: (String) -> Unit,
    isSaving: Boolean,
    appLock: AppLock?,
    vault: ContainerVault?,
    onPrefillSelection: () -> Unit,
    onPickOcrRegion: () -> Unit,
    onTranslateText: (() -> Unit)? = null,
    onSubmitSave: () -> Unit,
    onUnlockSuccess: () -> Unit,
    onUnlockFailed: (String) -> Unit,
    onRedirectPlain: () -> Unit,
    onDismiss: () -> Unit,
    bodyFocus: FocusRequester = remember { FocusRequester() },
    modifier: Modifier = Modifier,
) {
    val aiStatus by LocalAiBridge.statusFlow.collectAsState()
    val aiScope = rememberCoroutineScope()
    var isAutoOrganizing by remember { mutableStateOf(false) }
    var autoOrgSuggestion by remember { mutableStateOf<AutoOrgSuggestion?>(null) }
    var autoOrgError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .captureCardSurface(backgroundColor = Notee.colors.cardBg, borderColor = Notee.colors.borderSoft)
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val primary = if (KeychainPlatformActions.isMacOs) ev.isMetaPressed else ev.isCtrlPressed
                when {
                    ev.key == Key.Escape -> { onDismiss(); true }
                    ev.key == Key.Enter && primary -> { onSubmitSave(); true }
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
                SmallActionChip(label = "Sélection", isActive = false, onClick = onPrefillSelection)
                SmallActionChip(label = "OCR écran", isActive = false, onClick = onPickOcrRegion)
                if (aiStatus.isLlmReady && body.isNotBlank()) {
                    SmallActionChip(
                        label = if (isAutoOrganizing) "IA…" else "✨ Auto-organiser",
                        isActive = autoOrgSuggestion != null,
                        onClick = {
                            if (isAutoOrganizing || body.isBlank()) return@SmallActionChip
                            isAutoOrganizing = true
                            autoOrgError = null
                            aiScope.launch {
                                val res = LocalAiBridge.service.suggestOrganization(
                                    text = body,
                                    currentTitle = title,
                                    options = LocalAiRequestOptions(
                                        isSealedContext = blockedLock is CaptureWriteResult.RequiresVaultUnlock,
                                    ),
                                )
                                res.onSuccess { sug ->
                                    if (!sug.isEmpty) {
                                        autoOrgSuggestion = sug
                                        if (title.isBlank() && sug.title.isNotBlank()) {
                                            onTitleChange(sug.title)
                                        }
                                    }
                                }.onFailure { err ->
                                    autoOrgError = err.message ?: "Échec de l'analyse locale"
                                }
                                isAutoOrganizing = false
                            }
                        },
                    )
                }
                if (onTranslateText != null && body.isNotBlank()) {
                    SmallActionChip(label = "Traduire", isActive = false, onClick = onTranslateText)
                }
            }
        }

        if (!autoOrgError.isNullOrBlank()) {
            Text(
                text = autoOrgError.orEmpty(),
                style = EditorStyle().copy(fontSize = 11.sp, color = Notee.colors.error),
            )
        }

        autoOrgSuggestion?.takeIf { !it.isEmpty }?.let { sug ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Notee.colors.insetBg)
                    .border(0.5.dp, Notee.colors.accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (sug.summary.isNotBlank()) {
                    Text(
                        text = sug.summary,
                        style = EditorStyle().copy(fontSize = 11.5.sp, color = Notee.colors.text),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        sug.tags.forEach { tag ->
                            SmallActionChip(
                                label = "#$tag",
                                isActive = true,
                                onClick = {
                                    if (!body.contains("#$tag")) {
                                        onBodyChange("$body\n#$tag")
                                    }
                                },
                            )
                        }
                    }
                    SmallActionChip(
                        label = "Appliquer",
                        isActive = true,
                        onClick = {
                            if (sug.title.isNotBlank()) onTitleChange(sug.title)
                            val header = buildString {
                                if (sug.summary.isNotBlank()) appendLine("> ${sug.summary}")
                                if (sug.tags.isNotEmpty()) appendLine(sug.tags.joinToString(" ") { "#$it" })
                                appendLine()
                            }
                            if (header.isNotBlank()) onBodyChange(header + body)
                            autoOrgSuggestion = null
                        },
                    )
                }
            }
        }

        CaptureDestinationSelectorChips(
            selectedKind = destKind,
            onSelect = onDestKindChange,
            labelStyle = EditorStyle().copy(fontSize = 11.sp, color = Notee.colors.textFaded),
            newNoteLabel = "Nouvelle note",
        )

        CaptureTextInputBox(
            value = title,
            onValueChange = onTitleChange,
            placeholder = "Titre optionnel…",
            backgroundColor = Notee.colors.insetBg,
            borderColor = Notee.colors.borderSoft,
            placeholderStyle = EditorStyle().copy(fontSize = 12.sp, color = Notee.colors.textFaded),
            textStyle = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
            onSubmit = onSubmitSave,
            modifier = Modifier.fillMaxWidth(),
        )

        CaptureTextInputBox(
            value = body,
            onValueChange = onBodyChange,
            placeholder = "Écrire ou coller du texte Notee / Markdown…",
            backgroundColor = Notee.colors.insetBgSoft,
            borderColor = Notee.colors.borderSoft,
            contentPadding = PaddingValues(10.dp),
            placeholderStyle = EditorStyle().copy(fontSize = 13.sp, color = Notee.colors.textFaded),
            textStyle = EditorStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
            singleLine = false,
            focusRequester = bodyFocus,
            modifier = Modifier.fillMaxWidth().weight(1f).heightIn(min = 120.dp),
        )

        if (blockedLock != null) {
            InlineCaptureUnlockBar(
                blocked = blockedLock,
                password = unlockPassword,
                onPasswordChange = onUnlockPasswordChange,
                appLock = appLock,
                vault = vault,
                onUnlocked = onUnlockSuccess,
                onUnlockFailed = onUnlockFailed,
                onRedirectPlain = onRedirectPlain,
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
                SmallActionChip(label = if (isSaving) "Enregistrement…" else "Enregistrer", isActive = true, onClick = onSubmitSave)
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
            CaptureTextInputBox(
                value = password,
                onValueChange = onPasswordChange,
                placeholder = "Mot de passe…",
                backgroundColor = Notee.colors.cardBg,
                borderColor = Notee.colors.borderSoft,
                cornerRadius = 6.dp,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                placeholderStyle = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textFaded),
                textStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                visualTransformation = PasswordVisualTransformation(),
                onSubmit = { submitUnlock() },
                modifier = Modifier.weight(1f),
            )
            SmallActionChip(label = "Déverrouiller", isActive = true) { submitUnlock() }
            val canBiometric = blocked is CaptureWriteResult.RequiresAppUnlock &&
                appLock?.state?.value?.systemUnlock == true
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
