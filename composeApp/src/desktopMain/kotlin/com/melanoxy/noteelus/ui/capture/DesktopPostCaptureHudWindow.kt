package com.melanoxy.noteelus.ui.capture

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.VideoFrame
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.launch
import org.jetbrains.skia.Image as SkiaImage
import java.awt.GraphicsEnvironment
import java.awt.Toolkit

sealed class CapturedArtifact {
    abstract val fileName: String
    abstract val extension: String

    data class Image(
        val pngBytes: ByteArray,
        val width: Int,
        val height: Int,
        override val fileName: String,
        override val extension: String = "png",
        val isScrollCapture: Boolean = false,
    ) : CapturedArtifact()

    data class Video(
        val localPath: String,
        val durationSeconds: Int,
        val isGif: Boolean,
        override val fileName: String,
        override val extension: String = if (isGif) "gif" else "mp4",
    ) : CapturedArtifact()
}

data class SilentCaptureToast(
    val noteId: Long,
    val noteTitle: String,
    val summary: String,
)

@Composable
internal fun DesktopPostCaptureHudWindow(
    artifact: CapturedArtifact?,
    initialDestKind: CaptureDestinationKind,
    alreadyInClipboard: Boolean,
    appearance: UserPreferencesEntity,
    appLock: AppLock?,
    vault: ContainerVault?,
    onSave: suspend (artifact: CapturedArtifact, destKind: CaptureDestinationKind, caption: String) -> CaptureWriteResult,
    onCopy: (CapturedArtifact) -> Unit,
    onEdit: (CapturedArtifact) -> Unit,
    onDismiss: () -> Unit,
) {
    if (artifact == null) return

    var destKind by remember(artifact, initialDestKind) { mutableStateOf(initialDestKind) }
    var copiedToClipboard by remember(artifact, alreadyInClipboard) { mutableStateOf(alreadyInClipboard) }
    var caption by remember(artifact) { mutableStateOf("") }
    var blockedLock by remember(artifact) { mutableStateOf<CaptureWriteResult?>(null) }
    var password by remember(artifact) { mutableStateOf("") }
    var errorMsg by remember(artifact) { mutableStateOf<String?>(null) }
    var isSaving by remember(artifact) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val screenGeo = remember(artifact) {
        val ge = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment() }.getOrNull()
        val cfg = ge?.defaultScreenDevice?.defaultConfiguration
        val bounds = cfg?.bounds ?: java.awt.Rectangle(0, 0, 1440, 900)
        val insets = runCatching { if (cfg != null) Toolkit.getDefaultToolkit().getScreenInsets(cfg) else null }.getOrNull()
        bounds to (insets?.bottom ?: 20)
    }

    val cardW = 368.dp
    val baseCardH = if (destKind == CaptureDestinationKind.CLIPBOARD) 264.dp else 308.dp
    val extraH = (if (blockedLock != null) 112.dp else 0.dp) + (if (errorMsg != null) 22.dp else 0.dp)
    val cardH = baseCardH + extraH
    val winW = cardW + CaptureWindowShadowWidthExtra
    val winH = cardH + CaptureWindowShadowHeightExtra

    fun positionFor(wPx: Int, hPx: Int): WindowPosition {
        val (bounds, bottomInset) = screenGeo
        val x = (bounds.x + bounds.width - wPx - 4).coerceAtLeast(bounds.x + 8)
        val y = (bounds.y + bounds.height - hPx - bottomInset).coerceAtLeast(bounds.y + 32)
        return WindowPosition(x.dp, y.dp)
    }

    val windowState = rememberWindowState(
        position = positionFor(winW.value.toInt(), winH.value.toInt()),
        size = DpSize(winW, winH),
    )

    LaunchedEffect(winW, winH) {
        windowState.size = DpSize(winW, winH)
        windowState.position = positionFor(winW.value.toInt(), winH.value.toInt())
    }

    val previewBitmap = remember(artifact) {
        if (artifact is CapturedArtifact.Image) {
            runCatching { SkiaImage.makeFromEncoded(artifact.pngBytes).toComposeImageBitmap() }.getOrNull()
        } else null
    }

    fun doSave() {
        if (isSaving) return
        isSaving = true
        errorMsg = null
        scope.launch {
            val res = onSave(artifact, destKind, caption)
            isSaving = false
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
        title = "Aperçu capture",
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
        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            val shape = RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(CaptureWindowShadowPadding),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .captureWindowShadow(14.dp, Notee.colors.isDark)
                        .clip(shape)
                        .background(Notee.colors.cardBg)
                        .border(1.dp, Notee.colors.borderSoft, shape)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val subtitle = when (artifact) {
                            is CapturedArtifact.Image ->
                                (if (artifact.isScrollCapture) "Scroll " else "") + "${artifact.width}×${artifact.height}"
                            is CapturedArtifact.Video ->
                                (if (artifact.isGif) "GIF" else "MP4") + " · %02d:%02d".format(artifact.durationSeconds / 60, artifact.durationSeconds % 60)
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Capture prête · $subtitle",
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                            )
                            if (copiedToClipboard) {
                                Text(
                                    text = "Copié",
                                    style = EditorStyle().copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Notee.colors.accent,
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Notee.colors.accent.copy(alpha = 0.14f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        SmallActionChip(label = "✕", isActive = false, onClick = onDismiss)
                    }

                // Preview area
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Notee.colors.insetBg)
                        .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (artifact is CapturedArtifact.Video) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                imageVector = ActionbarIconPack.VideoFrame,
                                contentDescription = null,
                                tint = Notee.colors.accent,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = artifact.fileName,
                                style = EditorStyle().copy(fontSize = 11.sp, color = Notee.colors.textFaded),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Destination selector (single clean row)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SmallActionChip("Inbox", destKind == CaptureDestinationKind.INBOX) {
                        destKind = CaptureDestinationKind.INBOX; blockedLock = null
                    }
                    SmallActionChip("Note active", destKind == CaptureDestinationKind.ACTIVE_NOTE) {
                        destKind = CaptureDestinationKind.ACTIVE_NOTE; blockedLock = null
                    }
                    SmallActionChip("Nouvelle", destKind == CaptureDestinationKind.NEW_NOTE) {
                        destKind = CaptureDestinationKind.NEW_NOTE; blockedLock = null
                    }
                    SmallActionChip("Presse-papiers", destKind == CaptureDestinationKind.CLIPBOARD) {
                        destKind = CaptureDestinationKind.CLIPBOARD
                        blockedLock = null
                        if (!copiedToClipboard) {
                            onCopy(artifact)
                            copiedToClipboard = true
                        }
                    }
                }

                // Optional caption (only relevant when saving to a note)
                if (destKind != CaptureDestinationKind.CLIPBOARD) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Notee.colors.insetBgSoft)
                            .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        if (caption.isEmpty()) {
                            Text(
                                text = "Légende optionnelle…",
                                style = EditorStyle().copy(fontSize = 11.sp, color = Notee.colors.textFaded),
                            )
                        }
                        BasicTextField(
                            value = caption,
                            onValueChange = { caption = it },
                            singleLine = true,
                            textStyle = EditorStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                            cursorBrush = SolidColor(Notee.colors.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                blockedLock?.let { lock ->
                    InlineCaptureUnlockBar(
                        blocked = lock,
                        password = password,
                        onPasswordChange = { password = it; errorMsg = null },
                        appLock = appLock,
                        vault = vault,
                        onUnlocked = {
                            blockedLock = null
                            password = ""
                            doSave()
                        },
                        onUnlockFailed = { errorMsg = it },
                        onRedirectPlain = {
                            destKind = CaptureDestinationKind.INBOX
                            blockedLock = null
                        },
                    )
                }

                errorMsg?.let { err ->
                    Text(err, style = EditorStyle().copy(fontSize = 11.sp, color = Notee.colors.error), maxLines = 1)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (destKind != CaptureDestinationKind.CLIPBOARD) {
                            SmallActionChip(label = "Copier", isActive = false) {
                                onCopy(artifact)
                                copiedToClipboard = true
                            }
                        }
                        SmallActionChip(label = "Éditer", isActive = false) { onEdit(artifact) }
                    }
                    if (destKind == CaptureDestinationKind.CLIPBOARD) {
                        SmallActionChip(label = "OK", isActive = true) {
                            if (!copiedToClipboard) {
                                onCopy(artifact)
                                copiedToClipboard = true
                            }
                            onDismiss()
                        }
                    } else {
                        SmallActionChip(
                            label = if (isSaving) "Envoi…" else "Enregistrer",
                            isActive = true,
                        ) {
                            doSave()
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
internal fun DesktopSilentToastWindow(
    toast: SilentCaptureToast?,
    appearance: UserPreferencesEntity,
    onOpenNote: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    if (toast == null) return
    val toastPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 20.dp)
    val toastW = 364.dp
    val toastH = 88.dp
    val pos = remember(toast) {
        val bounds = runCatching {
            GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration.bounds
        }.getOrElse { java.awt.Rectangle(0, 0, 1440, 900) }
        WindowPosition((bounds.x + bounds.width - toastW.value.toInt() - 4).dp, (bounds.y + bounds.height - toastH.value.toInt() - 12).dp)
    }
    val state = rememberWindowState(position = pos, size = DpSize(toastW, toastH))
    Window(
        onCloseRequest = onDismiss,
        visible = true,
        title = "Noteelus Toast",
        undecorated = true,
        transparent = true,
        resizable = false,
        alwaysOnTop = true,
        focusable = false,
        state = state,
    ) {
        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            val shape = RoundedCornerShape(12.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(toastPadding),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .captureWindowShadow(
                            cornerRadius = 12.dp,
                            isDark = Notee.colors.isDark,
                            ambientSigma = 7.dp,
                            ambientOffsetY = 4.dp,
                            contactSigma = 2.5.dp,
                            contactOffsetY = 1.5.dp,
                        )
                        .clip(shape)
                        .background(Notee.colors.cardBg)
                        .border(1.dp, Notee.colors.borderSoft, shape)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = toast.summary,
                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (toast.noteId > 0L) {
                            SmallActionChip(label = "Ouvrir", isActive = true) { onOpenNote(toast.noteId) }
                        }
                        SmallActionChip(label = "✕", isActive = false, onClick = onDismiss)
                    }
                }
            }
        }
    }
}
