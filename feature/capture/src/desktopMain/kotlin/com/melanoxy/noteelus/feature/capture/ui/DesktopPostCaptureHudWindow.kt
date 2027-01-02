package com.melanoxy.noteelus.feature.capture.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.core.designsystem.window.CaptureWindowShadowHeightExtra
import com.melanoxy.noteelus.core.designsystem.window.CaptureWindowShadowPadding
import com.melanoxy.noteelus.core.designsystem.window.CaptureWindowShadowWidthExtra
import com.melanoxy.noteelus.feature.capture.data.CaptureDestinationKind
import com.melanoxy.noteelus.feature.capture.data.CaptureWriteResult
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.LocalTranslateIcon
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Download
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.VideoFrame
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import kotlinx.coroutines.launch
import java.awt.Insets
import java.awt.Rectangle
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
    val editableArtifact: CapturedArtifact? = null,
)

@Composable
internal fun DesktopPostCaptureHudWindow(
    artifact: CapturedArtifact?,
    initialDestKind: CaptureDestinationKind,
    specificNoteTitle: String? = null,
    alreadyInClipboard: Boolean,
    appearance: UserPreferencesEntity,
    appLock: AppLock?,
    vault: ContainerVault?,
    onSave: suspend (artifact: CapturedArtifact, destKind: CaptureDestinationKind, caption: String) -> CaptureWriteResult,
    onSaveToFile: suspend (artifact: CapturedArtifact, parentWindow: java.awt.Window?) -> Boolean,
    onCopy: (CapturedArtifact) -> Unit,
    onEdit: (CapturedArtifact) -> Unit,
    onOcrTranslate: ((CapturedArtifact.Image) -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfigureWindow: () -> Unit = {},
) {
    if (artifact == null) return

    var destKind by remember(artifact, initialDestKind) { mutableStateOf(initialDestKind) }
    var destMenuOpen by remember(artifact) { mutableStateOf(false) }
    var copiedToClipboard by remember(artifact, alreadyInClipboard) { mutableStateOf(alreadyInClipboard) }
    var caption by remember(artifact) { mutableStateOf("") }
    var blockedLock by remember(artifact) { mutableStateOf<CaptureWriteResult?>(null) }
    var password by remember(artifact) { mutableStateOf("") }
    var errorMsg by remember(artifact) { mutableStateOf<String?>(null) }
    var isSaving by remember(artifact) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val screenGeo = remember(artifact) {
        val cfg = activeScreenConfiguration()
        val bounds = cfg?.bounds ?: java.awt.Rectangle(0, 0, 1440, 900)
        val insets = runCatching { if (cfg != null) Toolkit.getDefaultToolkit().getScreenInsets(cfg) else null }.getOrNull()
        bounds to (insets?.bottom ?: 20)
    }

    val cardW = 356.dp
    val baseCardH = if (destKind == CaptureDestinationKind.CLIPBOARD) 276.dp else 318.dp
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

    LaunchedEffect(winW, winH, screenGeo) {
        windowState.size = DpSize(winW, winH)
        windowState.position = positionFor(winW.value.toInt(), winH.value.toInt())
    }

    val previewBitmap = rememberSkiaImageBitmap((artifact as? CapturedArtifact.Image)?.pngBytes, key = artifact)

    fun doSave() {
        if (isSaving) return
        if (destKind == CaptureDestinationKind.CLIPBOARD) {
            if (!copiedToClipboard) {
                onCopy(artifact)
                copiedToClipboard = true
            }
            onDismiss()
            return
        }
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

    CaptureThemedWindow(
        title = "Aperçu capture",
        state = windowState,
        appearance = appearance,
        onCloseRequest = onDismiss,
        configureKey = artifact,
        onConfigureWindow = onConfigureWindow,
        onEscape = { if (destMenuOpen) destMenuOpen = false else onDismiss() },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(CaptureWindowShadowPadding),
        ) {
            DesktopPostCaptureHudContent(
                artifact = artifact,
                previewBitmap = previewBitmap,
                destKind = destKind,
                onSelectDestination = { kind ->
                    destMenuOpen = false
                    destKind = kind
                    blockedLock = null
                    if (kind == CaptureDestinationKind.CLIPBOARD && !copiedToClipboard) {
                        onCopy(artifact)
                        copiedToClipboard = true
                    }
                },
                destMenuOpen = destMenuOpen,
                onDestMenuOpenChange = { destMenuOpen = it },
                specificNoteTitle = specificNoteTitle,
                copiedToClipboard = copiedToClipboard,
                caption = caption,
                onCaptionChange = { caption = it },
                blockedLock = blockedLock,
                password = password,
                onPasswordChange = { password = it; errorMsg = null },
                errorMsg = errorMsg,
                isSaving = isSaving,
                appLock = appLock,
                vault = vault,
                onUnlockSuccess = {
                    blockedLock = null
                    password = ""
                    doSave()
                },
                onUnlockFailed = { errorMsg = it },
                onRedirectPlain = {
                    destKind = CaptureDestinationKind.INBOX
                    blockedLock = null
                },
                onEdit = onEdit,
                onOcrTranslate = onOcrTranslate,
                onCopyClick = {
                    onCopy(artifact)
                    copiedToClipboard = true
                },
                onSaveToFileClick = {
                    scope.launch {
                        if (onSaveToFile(artifact, window)) {
                            onDismiss()
                        }
                    }
                },
                onSaveClick = ::doSave,
                onDismiss = onDismiss,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun DesktopPostCaptureHudContent(
    artifact: CapturedArtifact,
    previewBitmap: ImageBitmap?,
    destKind: CaptureDestinationKind,
    onSelectDestination: (CaptureDestinationKind) -> Unit,
    destMenuOpen: Boolean,
    onDestMenuOpenChange: (Boolean) -> Unit,
    specificNoteTitle: String? = null,
    copiedToClipboard: Boolean,
    caption: String,
    onCaptionChange: (String) -> Unit,
    blockedLock: CaptureWriteResult?,
    password: String,
    onPasswordChange: (String) -> Unit,
    errorMsg: String?,
    isSaving: Boolean,
    appLock: AppLock?,
    vault: ContainerVault?,
    onUnlockSuccess: () -> Unit,
    onUnlockFailed: (String) -> Unit,
    onRedirectPlain: () -> Unit,
    onEdit: (CapturedArtifact) -> Unit,
    onOcrTranslate: ((CapturedArtifact.Image) -> Unit)? = null,
    onCopyClick: () -> Unit,
    onSaveToFileClick: () -> Unit,
    onSaveClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .captureFloatingCardSurface(12.dp, Notee.colors.isDark, Notee.colors.menuBg, Notee.colors.menuBorder)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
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
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Capture · $subtitle",
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                )
                if (copiedToClipboard) {
                    Text(
                        text = "· Copié",
                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                    )
                }
            }
            CaptureCloseButton(onClick = onDismiss)
        }

        // Preview area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Notee.colors.insetBg)
                .border(0.5.dp, Notee.colors.border, RoundedCornerShape(8.dp)),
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
                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textFaded),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        CaptureDestinationDropdownRow(
            label = captureDestinationLabel(destKind, specificNoteTitle),
            selectedKind = destKind,
            specificNoteTitle = specificNoteTitle,
            expanded = destMenuOpen,
            onExpandedChange = onDestMenuOpenChange,
            onSelect = onSelectDestination,
            rowModifier = Modifier.padding(horizontal = 2.dp),
        )

        if (destKind != CaptureDestinationKind.CLIPBOARD) {
            CaptureTextInputBox(
                value = caption,
                onValueChange = onCaptionChange,
                placeholder = "Légende optionnelle…",
                backgroundColor = Notee.colors.insetBgSoft,
                borderColor = Notee.colors.border,
                borderWidth = 0.5.dp,
                cornerRadius = 7.dp,
                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
                onSubmit = onSaveClick,
                modifier = Modifier.fillMaxWidth(),
            )
        }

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

        errorMsg?.let { err ->
            Text(err, style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.error), maxLines = 1)
        }

        HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.border)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                CaptureHoverTextButton(label = "Éditer", onClick = { onEdit(artifact) })
                if (artifact is CapturedArtifact.Image && onOcrTranslate != null) {
                    CaptureIconButton(
                        icon = LocalTranslateIcon,
                        iconSize = 15.dp,
                        tooltip = "OCR & Traduire",
                        onClick = { onOcrTranslate(artifact) },
                    )
                }
                if (destKind != CaptureDestinationKind.CLIPBOARD) {
                    CaptureHoverTextButton(label = "Copier", onClick = onCopyClick)
                }
                CaptureIconButton(
                    icon = ActionbarIconPack.Download,
                    iconSize = 16.dp,
                    tooltip = "Enregistrer le fichier",
                    onClick = onSaveToFileClick,
                )
            }

            CapturePrimaryPillButton(
                label = when {
                    destKind == CaptureDestinationKind.CLIPBOARD -> "OK"
                    isSaving -> "Envoi…"
                    else -> "Enregistrer"
                },
                enabled = !isSaving,
                onClick = onSaveClick,
            )
        }
    }
}

internal fun computeSilentToastPosition(
    bounds: Rectangle,
    insets: Insets?,
    windowWidth: Int,
    windowHeight: Int,
    margin: Int = 20,
): Pair<Int, Int> {
    val rightOffset = maxOf(insets?.right ?: 0, 4)
    val bottomOffset = maxOf(insets?.bottom ?: 0, margin)
    val leftMin = bounds.x + (insets?.left ?: 0) + 8
    val topMin = bounds.y + maxOf(insets?.top ?: 0, 32)
    val x = (bounds.x + bounds.width - windowWidth - rightOffset).coerceAtLeast(leftMin)
    val y = (bounds.y + bounds.height - windowHeight - bottomOffset).coerceAtLeast(topMin)
    return x to y
}

@Composable
internal fun DesktopSilentToastWindow(
    toast: SilentCaptureToast?,
    appearance: UserPreferencesEntity,
    onOpenNote: (Long) -> Unit,
    onEdit: (CapturedArtifact) -> Unit = {},
    onHoverChanged: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
    onConfigureWindow: () -> Unit = {},
) {
    if (toast == null) return
    val toastPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 20.dp)
    val toastW = when {
        toast.editableArtifact != null && toast.noteId > 0L -> 436.dp
        toast.editableArtifact != null -> 396.dp
        else -> 364.dp
    }
    val toastH = 88.dp
    val pos = remember(toast, toastW) {
        val cfg = activeScreenConfiguration()
        val bounds = cfg?.bounds ?: Rectangle(0, 0, 1440, 900)
        val insets = runCatching { if (cfg != null) Toolkit.getDefaultToolkit().getScreenInsets(cfg) else null }.getOrNull()
        val (x, y) = computeSilentToastPosition(
            bounds = bounds,
            insets = insets,
            windowWidth = toastW.value.toInt(),
            windowHeight = toastH.value.toInt(),
        )
        WindowPosition(x.dp, y.dp)
    }
    val state = rememberWindowState(position = pos, size = DpSize(toastW, toastH))
    LaunchedEffect(pos, toastW, toastH) {
        state.size = DpSize(toastW, toastH)
        state.position = pos
    }
    val thumbBitmap = rememberSkiaImageBitmap(
        bytes = (toast.editableArtifact as? CapturedArtifact.Image)?.pngBytes,
        key = toast.editableArtifact,
    )
    CaptureThemedWindow(
        title = "Noteelus Toast",
        state = state,
        appearance = appearance,
        onCloseRequest = onDismiss,
        focusable = false,
        configureKey = toast,
        onConfigureWindow = onConfigureWindow,
        onEscape = null,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .trackPointerHover(toast, onHoverChanged)
                .padding(toastPadding),
        ) {
            SilentCaptureToastCard(
                toast = toast,
                thumbnail = thumbBitmap,
                onOpenNote = onOpenNote,
                onEdit = onEdit,
                onDismiss = onDismiss,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun SilentCaptureToastCard(
    toast: SilentCaptureToast,
    thumbnail: ImageBitmap? = null,
    onOpenNote: (Long) -> Unit = {},
    onEdit: (CapturedArtifact) -> Unit = {},
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .captureFloatingCardSurface(
                cornerRadius = 12.dp,
                isDark = Notee.colors.isDark,
                backgroundColor = Notee.colors.menuBg,
                borderColor = Notee.colors.menuBorder,
                ambientSigma = 7.dp,
                ambientOffsetY = 4.dp,
                contactSigma = 2.5.dp,
                contactOffsetY = 1.5.dp,
            )
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .border(0.5.dp, Notee.colors.border, RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable {
                        toast.editableArtifact?.let(onEdit)
                    },
            )
        }
        Text(
            text = toast.summary,
            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            toast.editableArtifact?.let { artifact ->
                CaptureHoverTextButton(
                    label = "Éditer",
                    textColor = Notee.colors.accent,
                    hoverTextColor = Notee.colors.accent,
                    restBg = Notee.colors.accent.copy(alpha = 0.12f),
                    hoverBg = Notee.colors.accent.copy(alpha = 0.20f),
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                    onClick = { onEdit(artifact) },
                )
            }
            if (toast.noteId > 0L) {
                CaptureHoverTextButton(label = "Ouvrir", onClick = { onOpenNote(toast.noteId) })
            }
            CaptureCloseButton(onClick = onDismiss)
        }
    }
}
