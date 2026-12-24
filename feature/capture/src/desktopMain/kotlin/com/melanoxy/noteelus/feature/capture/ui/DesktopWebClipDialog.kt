package com.melanoxy.noteelus.feature.capture.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.feature.capture.data.CaptureDestinationKind
import com.melanoxy.noteelus.feature.capture.data.CaptureWriteResult
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.core.platform.isWebUrl
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.notee.NoteeWebClipMode
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import kotlinx.coroutines.launch
import java.net.URI

private val NON_HTTP_SCHEME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:(?!\\d).*")

internal fun normalizeWebClipUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        trimmed
    } else {
        "https://$trimmed"
    }
}

internal fun normalizeAndValidateWebClipUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.startsWith('-')) return null
    if (trimmed.any { it.code <= 0x20 || it.code == 0x7F }) return null
    val hasHttpScheme = trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
    if (!hasHttpScheme && ("://" in trimmed || NON_HTTP_SCHEME_REGEX.matches(trimmed))) {
        return null
    }
    val candidate = normalizeWebClipUrl(trimmed)
    if (!isWebUrl(candidate)) return null
    val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "http" && scheme != "https") return null
    val host = uri.host?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (host.startsWith('.') || host.endsWith('.') || host.startsWith('-') || ".." in host) return null
    if (!host.any { it.isLetterOrDigit() }) return null
    return candidate
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopWebClipDialog(
    visible: Boolean,
    initialUrl: String,
    initialTitle: String,
    initialDestKind: CaptureDestinationKind,
    appearance: UserPreferencesEntity,
    appLock: AppLock?,
    vault: ContainerVault?,
    onClipArticleOrBookmark: suspend (url: String, title: String, mode: NoteeWebClipMode, destKind: CaptureDestinationKind) -> CaptureWriteResult,
    onSelectEaselRegion: (url: String, title: String, destKind: CaptureDestinationKind) -> Unit,
    onConfigureWindow: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    if (!visible) return

    val windowState = rememberWindowState(
        position = WindowPosition(Alignment.Center),
        size = DpSize(520.dp, 360.dp),
    )
    var url by remember(visible, initialUrl) { mutableStateOf(initialUrl) }
    var title by remember(visible, initialTitle) { mutableStateOf(initialTitle) }
    var mode by remember(visible) { mutableStateOf(NoteeWebClipMode.EASEL) }
    var destKind by remember(visible, initialDestKind) { mutableStateOf(initialDestKind) }
    var isWorking by remember(visible) { mutableStateOf(false) }
    var errorMsg by remember(visible) { mutableStateOf<String?>(null) }
    var blockedLock by remember(visible) { mutableStateOf<CaptureWriteResult?>(null) }
    var password by remember(visible) { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun submit() {
        if (isWorking) return
        val cleanUrl = normalizeAndValidateWebClipUrl(url)
        if (cleanUrl == null) {
            errorMsg = "URL invalide"
            return
        }
        url = cleanUrl
        errorMsg = null
        if (mode == NoteeWebClipMode.EASEL) {
            onSelectEaselRegion(cleanUrl, title.trim(), destKind)
            return
        }
        isWorking = true
        scope.launch {
            val res = onClipArticleOrBookmark(cleanUrl, title, mode, destKind)
            isWorking = false
            when (res) {
                is CaptureWriteResult.Saved -> onDismiss()
                is CaptureWriteResult.RequiresAppUnlock,
                is CaptureWriteResult.RequiresVaultUnlock -> blockedLock = res
                is CaptureWriteResult.Error -> errorMsg = res.message
            }
        }
    }

    CaptureThemedWindow(
        title = "Noteelus Webclip",
        state = windowState,
        appearance = appearance,
        onCloseRequest = onDismiss,
        onConfigureWindow = onConfigureWindow,
    ) {
        DesktopWebClipContent(
            url = url,
            onUrlChange = { url = it; errorMsg = null },
            title = title,
            onTitleChange = { title = it },
            mode = mode,
            onModeChange = { mode = it; errorMsg = null },
            destKind = destKind,
            onDestKindChange = { destKind = it },
            isWorking = isWorking,
            errorMsg = errorMsg,
            blockedLock = blockedLock,
            password = password,
            onPasswordChange = { password = it; errorMsg = null },
            appLock = appLock,
            vault = vault,
            onSubmit = ::submit,
            onUnlockSuccess = { blockedLock = null; password = ""; submit() },
            onUnlockFailed = { errorMsg = it },
            onRedirectPlain = { destKind = CaptureDestinationKind.INBOX; blockedLock = null },
            onDismiss = onDismiss,
            modifier = Modifier.fillMaxSize().padding(10.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopWebClipContent(
    url: String,
    onUrlChange: (String) -> Unit,
    title: String,
    onTitleChange: (String) -> Unit,
    mode: NoteeWebClipMode,
    onModeChange: (NoteeWebClipMode) -> Unit,
    destKind: CaptureDestinationKind,
    onDestKindChange: (CaptureDestinationKind) -> Unit,
    isWorking: Boolean,
    errorMsg: String?,
    blockedLock: CaptureWriteResult?,
    password: String,
    onPasswordChange: (String) -> Unit,
    appLock: AppLock?,
    vault: ContainerVault?,
    onSubmit: () -> Unit,
    onUnlockSuccess: () -> Unit,
    onUnlockFailed: (String) -> Unit,
    onRedirectPlain: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .captureCardSurface(backgroundColor = Notee.colors.cardBg, borderColor = Notee.colors.borderSoft)
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                    onDismiss(); true
                } else false
            }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Webclip Noteelus",
            style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Notee.colors.text),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallActionChip("Carte visuelle", mode == NoteeWebClipMode.EASEL) {
                onModeChange(NoteeWebClipMode.EASEL)
            }
            SmallActionChip("Article (Archive)", mode == NoteeWebClipMode.ARTICLE) {
                onModeChange(NoteeWebClipMode.ARTICLE)
            }
            SmallActionChip("Signet", mode == NoteeWebClipMode.BOOKMARK) {
                onModeChange(NoteeWebClipMode.BOOKMARK)
            }
        }

        Text(
            text = when (mode) {
                NoteeWebClipMode.EASEL -> "Sélectionnez une zone de la page web : la carte est sauvegardée hors-ligne et actualisable en 1 clic."
                NoteeWebClipMode.ARTICLE -> "Extrait le contenu lisible en Markdown Notee avec images locales hors-ligne."
                NoteeWebClipMode.BOOKMARK -> "Enregistre une carte lien enrichie (titre, extrait, miniature)."
            },
            style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textFaded),
        )

        CaptureTextInputBox(
            value = url,
            onValueChange = onUrlChange,
            placeholder = "https://…",
            backgroundColor = Notee.colors.insetBg,
            borderColor = Notee.colors.borderSoft,
            onSubmit = onSubmit,
            modifier = Modifier.fillMaxWidth(),
        )

        CaptureTextInputBox(
            value = title,
            onValueChange = onTitleChange,
            placeholder = "Titre (auto si vide)…",
            backgroundColor = Notee.colors.insetBgSoft,
            borderColor = Notee.colors.borderSoft,
            onSubmit = onSubmit,
            modifier = Modifier.fillMaxWidth(),
        )

        CaptureDestinationSelectorChips(
            selectedKind = destKind,
            onSelect = onDestKindChange,
            labelStyle = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textFaded),
            newNoteLabel = "Nouvelle",
        )

        blockedLock?.let { lock ->
            InlineCaptureUnlockBar(
                blocked = lock,
                password = password,
                onPasswordChange = onPasswordChange,
                appLock = appLock,
                vault = vault,
                onUnlocked = onUnlockSuccess,
                onUnlockFailed = onUnlockFailed,
                onRedirectPlain = onRedirectPlain,
            )
        }

        errorMsg?.let { Text(it, style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.error)) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallActionChip("Annuler", isActive = false, onClick = onDismiss)
                SmallActionChip(
                    label = when {
                        isWorking -> "Clip en cours…"
                        mode == NoteeWebClipMode.EASEL -> "Choisir la zone"
                        else -> "Enregistrer"
                    },
                    isActive = true,
                    onClick = onSubmit,
                )
            }
        }
    }
}
