package com.melanoxy.noteelus.ui.capture

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.capture.CaptureDestinationKind
import com.melanoxy.noteelus.data.capture.CaptureWriteResult
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.items.menu.NoteeDropdownMenu
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Download
import com.melanoxy.noteelus.ui.icons.actionbariconpack.VideoFrame
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    val previewBitmap by produceState<ImageBitmap?>(null, artifact) {
        value = if (artifact is CapturedArtifact.Image) {
            withContext(Dispatchers.IO) {
                runCatching { SkiaImage.makeFromEncoded(artifact.pngBytes).use { it.toComposeImageBitmap() } }.getOrNull()
            }
        } else null
    }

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
                if (destMenuOpen) destMenuOpen = false else onDismiss()
                true
            } else false
        },
    ) {
        LaunchedEffect(window, artifact) {
            onConfigureWindow()
            kotlinx.coroutines.delay(50L)
            onConfigureWindow()
        }
        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            val shape = RoundedCornerShape(12.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(CaptureWindowShadowPadding),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .captureWindowShadow(12.dp, Notee.colors.isDark)
                        .clip(shape)
                        .background(Notee.colors.menuBg)
                        .border(0.5.dp, Notee.colors.menuBorder, shape)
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
                        HudCloseButton(onClick = onDismiss)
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
                        val bmp = previewBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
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

                    // Destination dropdown row
                    val destLabel = when (destKind) {
                        CaptureDestinationKind.INBOX -> "Captures (Inbox)"
                        CaptureDestinationKind.ACTIVE_NOTE -> "Note active"
                        CaptureDestinationKind.NEW_NOTE -> "Nouvelle note"
                        CaptureDestinationKind.CLIPBOARD -> "Presse-papiers"
                        CaptureDestinationKind.SPECIFIC_NOTE -> specificNoteTitle?.takeIf { it.isNotBlank() } ?: "Note choisie"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Enregistrer dans",
                            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                        )
                        Box {
                            val pillInteraction = remember { MutableInteractionSource() }
                            val pillHovered by pillInteraction.collectIsHoveredAsState()
                            val pillBg = when {
                                destMenuOpen || pillHovered -> Notee.colors.menuLit
                                Notee.colors.isDark -> Notee.colors.windowBg.copy(alpha = 0.65f)
                                else -> Notee.colors.insetBg
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(pillBg)
                                    .border(0.5.dp, Notee.colors.border, RoundedCornerShape(6.dp))
                                    .hoverable(pillInteraction)
                                    .clickable { destMenuOpen = !destMenuOpen }
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = destLabel,
                                    style = NoteeStyle().copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Notee.colors.text,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "▾",
                                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                                )
                            }
                            NoteeDropdownMenu(
                                expanded = destMenuOpen,
                                onDismissRequest = { destMenuOpen = false },
                                properties = PopupProperties(focusable = false),
                                modifier = Modifier.widthIn(min = 176.dp, max = 216.dp),
                            ) {
                                buildList {
                                    add(CaptureDestinationKind.INBOX to "Captures (Inbox)")
                                    add(CaptureDestinationKind.ACTIVE_NOTE to "Note active")
                                    add(CaptureDestinationKind.NEW_NOTE to "Nouvelle note")
                                    add(CaptureDestinationKind.CLIPBOARD to "Presse-papiers")
                                    if (!specificNoteTitle.isNullOrBlank()) {
                                        add(CaptureDestinationKind.SPECIFIC_NOTE to specificNoteTitle)
                                    }
                                }.forEach { (kind, label) ->
                                    DestinationDropdownOption(
                                        label = label,
                                        selected = destKind == kind,
                                        onClick = {
                                            destMenuOpen = false
                                            destKind = kind
                                            blockedLock = null
                                            if (kind == CaptureDestinationKind.CLIPBOARD && !copiedToClipboard) {
                                                onCopy(artifact)
                                                copiedToClipboard = true
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // Optional caption (only when saving to a note; Enter submits immediately)
                    if (destKind != CaptureDestinationKind.CLIPBOARD) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(Notee.colors.insetBgSoft)
                                .border(0.5.dp, Notee.colors.border, RoundedCornerShape(7.dp))
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                        ) {
                            if (caption.isEmpty()) {
                                Text(
                                    text = "Légende optionnelle…",
                                    style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textFaded),
                                )
                            }
                            BasicTextField(
                                value = caption,
                                onValueChange = { caption = it },
                                singleLine = true,
                                textStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                                cursorBrush = SolidColor(Notee.colors.accent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onPreviewKeyEvent { ev ->
                                        if (ev.type == KeyEventType.KeyDown &&
                                            (ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                                        ) {
                                            doSave()
                                            true
                                        } else false
                                    },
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
                        Text(err, style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.error), maxLines = 1)
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.border)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                            HudTextActionButton("Éditer") { onEdit(artifact) }
                            if (destKind != CaptureDestinationKind.CLIPBOARD) {
                                HudTextActionButton("Copier") {
                                    onCopy(artifact)
                                    copiedToClipboard = true
                                }
                            }
                            HudIconActionButton(
                                icon = ActionbarIconPack.Download,
                                tooltip = "Enregistrer le fichier",
                                onClick = {
                                    scope.launch {
                                        if (onSaveToFile(artifact, window)) {
                                            onDismiss()
                                        }
                                    }
                                },
                            )
                        }

                        HudPrimaryActionButton(
                            label = when {
                                destKind == CaptureDestinationKind.CLIPBOARD -> "OK"
                                isSaving -> "Envoi…"
                                else -> "Enregistrer"
                            },
                            enabled = !isSaving,
                            onClick = ::doSave,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HudCloseButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "✕",
            style = NoteeStyle().copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (hovered) Notee.colors.text else Notee.colors.textMuted,
            ),
        )
    }
}

@Composable
private fun HudTextActionButton(label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (hovered) Notee.colors.text else Notee.colors.textMuted,
            ),
        )
    }
}

@Composable
private fun HudIconActionButton(
    icon: ImageVector,
    tooltip: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    NoteeTooltip(labelResourceId = null, label = tooltip) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
                .hoverable(interaction)
                .clickable(onClick = onClick)
                .pointerHoverIcon(PointerIcon.Hand),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (hovered) Notee.colors.text else Notee.colors.textMuted,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun HudPrimaryActionButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (enabled) Notee.colors.accent else Notee.colors.accent.copy(alpha = 0.5f))
            .clickable(enabled = enabled, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
            ),
        )
    }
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
        val bounds = cfg?.bounds ?: java.awt.Rectangle(0, 0, 1440, 900)
        WindowPosition((bounds.x + bounds.width - toastW.value.toInt() - 4).dp, (bounds.y + bounds.height - toastH.value.toInt() - 12).dp)
    }
    val state = rememberWindowState(position = pos, size = DpSize(toastW, toastH))
    LaunchedEffect(pos, toastW, toastH) {
        state.size = DpSize(toastW, toastH)
        state.position = pos
    }
    val thumbBitmap by produceState<ImageBitmap?>(null, toast.editableArtifact) {
        val img = toast.editableArtifact as? CapturedArtifact.Image
        value = if (img == null) null else withContext(Dispatchers.IO) {
            runCatching { SkiaImage.makeFromEncoded(img.pngBytes).use { it.toComposeImageBitmap() } }.getOrNull()
        }
    }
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
        LaunchedEffect(window, toast) {
            onConfigureWindow()
            kotlinx.coroutines.delay(50L)
            onConfigureWindow()
        }
        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(toast) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                when (event.type) {
                                    PointerEventType.Enter, PointerEventType.Move -> onHoverChanged(true)
                                    PointerEventType.Exit -> onHoverChanged(false)
                                }
                            }
                        }
                    }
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
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .captureWindowShadow(
                cornerRadius = 12.dp,
                isDark = Notee.colors.isDark,
                ambientSigma = 7.dp,
                ambientOffsetY = 4.dp,
                contactSigma = 2.5.dp,
                contactOffsetY = 1.5.dp,
            )
            .clip(shape)
            .background(Notee.colors.menuBg)
            .border(0.5.dp, Notee.colors.menuBorder, shape)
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
                ToastAccentActionButton("Éditer") { onEdit(artifact) }
            }
            if (toast.noteId > 0L) {
                HudTextActionButton("Ouvrir") { onOpenNote(toast.noteId) }
            }
            HudCloseButton(onClick = onDismiss)
        }
    }
}

@Composable
private fun ToastAccentActionButton(
    label: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Notee.colors.accent.copy(alpha = if (hovered) 0.20f else 0.12f))
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Notee.colors.accent,
            ),
        )
    }
}
