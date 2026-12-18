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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.capture.CaptureDestinationKind
import com.melanoxy.noteelus.data.capture.CaptureWriteResult
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.notee.NoteeWebClipMode
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.launch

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
        if (mode == NoteeWebClipMode.EASEL) {
            onSelectEaselRegion(url.trim(), title.trim(), destKind)
            return
        }
        isWorking = true
        errorMsg = null
        scope.launch {
            val res = onClipArticleOrBookmark(url, title, mode, destKind)
            isWorking = false
            when (res) {
                is CaptureWriteResult.Saved -> onDismiss()
                is CaptureWriteResult.RequiresAppUnlock,
                is CaptureWriteResult.RequiresVaultUnlock -> blockedLock = res
                is CaptureWriteResult.Error -> errorMsg = res.message
            }
        }
    }

    Window(
        onCloseRequest = onDismiss,
        visible = true,
        title = "Noteelus Webclip",
        undecorated = true,
        transparent = true,
        resizable = false,
        alwaysOnTop = true,
        state = windowState,
        onPreviewKeyEvent = { ev ->
            if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                onDismiss()
                true
            } else false
        },
    ) {
        androidx.compose.runtime.LaunchedEffect(window) {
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

                // Mode selector
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallActionChip("Carte visuelle", mode == NoteeWebClipMode.EASEL) {
                        mode = NoteeWebClipMode.EASEL
                    }
                    SmallActionChip("Article (Archive)", mode == NoteeWebClipMode.ARTICLE) {
                        mode = NoteeWebClipMode.ARTICLE
                    }
                    SmallActionChip("Signet", mode == NoteeWebClipMode.BOOKMARK) {
                        mode = NoteeWebClipMode.BOOKMARK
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

                // URL input
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Notee.colors.insetBg)
                        .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    if (url.isEmpty()) {
                        Text("https://…", style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textFaded))
                    }
                    BasicTextField(
                        value = url,
                        onValueChange = { url = it; errorMsg = null },
                        singleLine = true,
                        textStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                        cursorBrush = SolidColor(Notee.colors.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown &&
                                    (ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                                ) {
                                    submit()
                                    true
                                } else false
                            },
                    )
                }

                // Title input
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Notee.colors.insetBgSoft)
                        .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    if (title.isEmpty()) {
                        Text("Titre (auto si vide)…", style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textFaded))
                    }
                    BasicTextField(
                        value = title,
                        onValueChange = { title = it },
                        singleLine = true,
                        textStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                        cursorBrush = SolidColor(Notee.colors.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown &&
                                    (ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                                ) {
                                    submit()
                                    true
                                } else false
                            },
                    )
                }

                // Destination selector
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "Vers :",
                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textFaded),
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                    SmallActionChip("Inbox", destKind == CaptureDestinationKind.INBOX) { destKind = CaptureDestinationKind.INBOX }
                    SmallActionChip("Note active", destKind == CaptureDestinationKind.ACTIVE_NOTE) { destKind = CaptureDestinationKind.ACTIVE_NOTE }
                    SmallActionChip("Nouvelle", destKind == CaptureDestinationKind.NEW_NOTE) { destKind = CaptureDestinationKind.NEW_NOTE }
                    SmallActionChip("Presse-papiers", destKind == CaptureDestinationKind.CLIPBOARD) { destKind = CaptureDestinationKind.CLIPBOARD }
                }

                blockedLock?.let { lock ->
                    InlineCaptureUnlockBar(
                        blocked = lock,
                        password = password,
                        onPasswordChange = { password = it; errorMsg = null },
                        appLock = appLock,
                        vault = vault,
                        onUnlocked = { blockedLock = null; password = ""; submit() },
                        onUnlockFailed = { errorMsg = it },
                        onRedirectPlain = { destKind = CaptureDestinationKind.INBOX; blockedLock = null },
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
                            onClick = ::submit,
                        )
                    }
                }
            }
        }
    }
}
