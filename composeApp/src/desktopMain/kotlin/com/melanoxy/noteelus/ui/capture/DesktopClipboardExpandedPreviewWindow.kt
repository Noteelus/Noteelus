package com.melanoxy.noteelus.ui.capture

import androidx.compose.foundation.Image
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardEntry
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ExternalLink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDownload
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pin
import com.melanoxy.noteelus.ui.icons.actionbariconpack.PinFilled
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.screens.composition.NoteeHighlightColor
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import java.awt.Rectangle
import java.io.File
import kotlin.math.roundToInt

internal const val EXPANDED_PREVIEW_MAX_CHARS = 250_000

internal fun computeExpandedPreviewSizeDp(
    entry: ClipboardEntry,
    screenBounds: Rectangle,
): Pair<Int, Int> {
    val maxW = (screenBounds.width * 0.82).roundToInt().coerceIn(520, 1180)
    val maxH = (screenBounds.height * 0.82).roundToInt().coerceIn(400, 820)

    return when (entry.kind) {
        ClipboardItemKind.IMAGE -> {
            if (entry.imageWidth > 0 && entry.imageHeight > 0) {
                val chromeW = 32
                val chromeH = 128 // top bar (52) + zoom bar (44) + margins (32)
                val availImgW = (maxW - chromeW).coerceAtLeast(320).toDouble()
                val availImgH = (maxH - chromeH).coerceAtLeast(240).toDouble()
                val scale = minOf(
                    availImgW / entry.imageWidth.toDouble(),
                    availImgH / entry.imageHeight.toDouble(),
                    1.0,
                )
                val fittedW = (entry.imageWidth * scale).roundToInt() + chromeW
                val fittedH = (entry.imageHeight * scale).roundToInt() + chromeH
                fittedW.coerceIn(540, maxW) to fittedH.coerceIn(420, maxH)
            } else {
                820.coerceAtMost(maxW) to 620.coerceAtMost(maxH)
            }
        }
        ClipboardItemKind.TEXT -> 760.coerceAtMost(maxW) to 640.coerceAtMost(maxH)
        ClipboardItemKind.URL -> 680.coerceAtMost(maxW) to 360.coerceAtMost(maxH)
        ClipboardItemKind.FILES -> 660.coerceAtMost(maxW) to 540.coerceAtMost(maxH)
    }
}

internal fun countSearchMatches(text: String, query: String): Int {
    val needle = query.trim()
    if (needle.isEmpty() || text.isEmpty()) return 0
    var count = 0
    var idx = 0
    while (idx < text.length) {
        val found = text.indexOf(needle, startIndex = idx, ignoreCase = true)
        if (found < 0) break
        count++
        idx = found + needle.length
    }
    return count
}

@Composable
internal fun DesktopClipboardExpandedPreviewWindow(
    entry: ClipboardEntry?,
    imageFileOf: (ClipboardEntry) -> File?,
    appearance: UserPreferencesEntity,
    onOpenUrl: (String) -> Unit,
    onRevealFile: (String) -> Unit,
    onCopyEntry: (ClipboardEntry, plainTextOnly: Boolean) -> Unit,
    onSendToNoteelus: (ClipboardEntry) -> Unit,
    onSaveImageToFile: suspend (ClipboardEntry, java.awt.Window?) -> Boolean,
    onTogglePin: (ClipboardEntry) -> Unit,
    onConfigureWindow: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    if (entry == null) return

    val scope = rememberCoroutineScope()
    val screenGeo = remember(entry.id) {
        activeScreenConfiguration()?.bounds ?: Rectangle(0, 0, 1440, 900)
    }
    val (cardW, cardH) = remember(entry.id, screenGeo) {
        computeExpandedPreviewSizeDp(entry, screenGeo)
    }
    val winW = cardW.dp + CaptureWindowShadowWidthExtra
    val winH = cardH.dp + CaptureWindowShadowHeightExtra

    val windowState = rememberWindowState(
        position = WindowPosition(
            x = (screenGeo.x + ((screenGeo.width - winW.value.toInt()) / 2)).dp,
            y = (screenGeo.y + ((screenGeo.height - winH.value.toInt()) / 2)).dp,
        ),
        size = DpSize(winW, winH),
    )

    LaunchedEffect(entry.id, winW, winH) {
        windowState.size = DpSize(winW, winH)
        windowState.position = WindowPosition(
            x = (screenGeo.x + ((screenGeo.width - winW.value.toInt()) / 2)).dp,
            y = (screenGeo.y + ((screenGeo.height - winH.value.toInt()) / 2)).dp,
        )
    }

    var searchQuery by remember(entry.id) { mutableStateOf("") }
    var useMonoFont by remember(entry.id) { mutableStateOf(false) }
    var justCopied by remember(entry.id) { mutableStateOf(false) }
    var fitToWindow by remember(entry.id) { mutableStateOf(true) }
    var zoom by remember(entry.id) { mutableFloatStateOf(1.0f) }
    var panOffset by remember(entry.id) { mutableStateOf(Offset.Zero) }
    val searchFocusRequester = remember(entry.id) { FocusRequester() }
    val scrollState = rememberScrollState()

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(1_500L)
            justCopied = false
        }
    }

    val imageFile = remember(entry.id) {
        if (entry.kind == ClipboardItemKind.IMAGE) imageFileOf(entry) else null
    }
    val bitmap by produceState<ImageBitmap?>(null, imageFile?.absolutePath) {
        value = if (imageFile == null) null else withContext(Dispatchers.IO) {
            runCatching { SkiaImage.makeFromEncoded(imageFile.readBytes()).toComposeImageBitmap() }.getOrNull()
        }
    }
    val imageSizeBytes = remember(imageFile?.absolutePath) {
        imageFile?.takeIf { it.isFile }?.length() ?: 0L
    }

    Window(
        onCloseRequest = onDismiss,
        visible = true,
        title = "Aperçu presse-papiers étendu",
        undecorated = true,
        transparent = true,
        resizable = true,
        alwaysOnTop = true,
        focusable = true,
        state = windowState,
        onPreviewKeyEvent = { ev ->
            if (ev.type != KeyEventType.KeyDown) {
                false
            } else {
                val primary = if (KeychainPlatformActions.isMacOs) ev.isMetaPressed else ev.isCtrlPressed
                when {
                    ev.key == Key.Escape -> {
                        if (searchQuery.isNotEmpty()) {
                            searchQuery = ""
                        } else {
                            onDismiss()
                        }
                        true
                    }
                    primary && ev.key == Key.F && (entry.kind == ClipboardItemKind.TEXT || entry.kind == ClipboardItemKind.URL) -> {
                        runCatching { searchFocusRequester.requestFocus() }
                        true
                    }
                    else -> false
                }
            }
        },
    ) {
        LaunchedEffect(window) {
            onConfigureWindow()
            delay(50L)
            onConfigureWindow()
        }
        val hostWindow = this.window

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
                        .border(0.5.dp, Notee.colors.menuBorder, shape)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val kindLabel = when (entry.kind) {
                        ClipboardItemKind.TEXT -> "Texte"
                        ClipboardItemKind.URL -> "Lien"
                        ClipboardItemKind.IMAGE -> "Image"
                        ClipboardItemKind.FILES -> "Fichiers (${entry.filePaths.size})"
                    }
                    val detailMetric = when (entry.kind) {
                        ClipboardItemKind.IMAGE -> listOfNotNull(
                            if (entry.imageWidth > 0 && entry.imageHeight > 0) "${entry.imageWidth}×${entry.imageHeight} px" else null,
                            formatBytesCompact(imageSizeBytes),
                        ).joinToString(" · ")
                        ClipboardItemKind.TEXT -> {
                            val txt = entry.text.orEmpty()
                            val lines = txt.count { it == '\n' } + 1
                            "${txt.length} car. · $lines ligne${if (lines > 1) "s" else ""}"
                        }
                        ClipboardItemKind.URL -> extractUrlHost(entry.text.orEmpty())
                        ClipboardItemKind.FILES -> "${entry.filePaths.size} élément${if (entry.filePaths.size > 1) "s" else ""}"
                    }
                    val headerMeta = listOfNotNull(
                        kindLabel,
                        entry.sourceApp?.takeIf { it.isNotBlank() },
                        formatRelativeAge(entry.createdAtMs),
                        detailMetric?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")

                    // Draggable header bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        WindowDraggableArea(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(end = 8.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = headerMeta,
                                    style = NoteeStyle().copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Notee.colors.textMuted,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ExpandedIconButton(
                                icon = if (entry.isPinned) ActionbarIconPack.PinFilled else ActionbarIconPack.Pin,
                                tint = if (entry.isPinned) Notee.colors.accent else Notee.colors.textMuted,
                                onClick = { onTogglePin(entry) },
                            )
                            if (entry.kind == ClipboardItemKind.URL) {
                                val normalized = normalizePreviewUrl(entry.text.orEmpty())
                                if (normalized != null) {
                                    ExpandedActionPill(
                                        label = "Ouvrir",
                                        icon = ActionbarIconPack.ExternalLink,
                                        tint = Notee.colors.link,
                                        onClick = { onOpenUrl(normalized) },
                                    )
                                }
                            }
                            if (entry.kind == ClipboardItemKind.IMAGE && imageFile != null) {
                                ExpandedIconButton(
                                    icon = ActionbarIconPack.FileDownload,
                                    tint = Notee.colors.textMuted,
                                    onClick = {
                                        scope.launch { onSaveImageToFile(entry, hostWindow) }
                                    },
                                )
                            }
                            ExpandedActionPill(
                                label = if (justCopied) "Copié" else "Copier",
                                highlighted = justCopied,
                                onClick = {
                                    onCopyEntry(entry, false)
                                    justCopied = true
                                },
                            )
                            ExpandedActionPill(
                                label = "Noteelus",
                                icon = ActionbarIconPack.Plus,
                                primary = true,
                                onClick = { onSendToNoteelus(entry) },
                            )
                            ExpandedIconButton(
                                icon = NoteeIconPack.X,
                                tint = Notee.colors.textMuted,
                                onClick = onDismiss,
                            )
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.border)

                    when (entry.kind) {
                        ClipboardItemKind.IMAGE -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Notee.colors.insetBg)
                                    .border(0.5.dp, Notee.colors.border, RoundedCornerShape(10.dp))
                                    .clipToBounds()
                                    .pointerInput(entry.id) {
                                        detectTapGestures(
                                            onDoubleTap = {
                                                if (fitToWindow) {
                                                    fitToWindow = false
                                                    zoom = 1.0f
                                                    panOffset = Offset.Zero
                                                } else {
                                                    fitToWindow = true
                                                    zoom = 1.0f
                                                    panOffset = Offset.Zero
                                                }
                                            },
                                        )
                                    }
                                    .then(
                                        if (!fitToWindow) {
                                            Modifier.pointerInput(entry.id, fitToWindow) {
                                                detectDragGestures { change, dragAmount ->
                                                    change.consume()
                                                    panOffset += dragAmount
                                                }
                                            }
                                        } else Modifier
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (bitmap != null) {
                                    Image(
                                        bitmap = bitmap!!,
                                        contentDescription = null,
                                        contentScale = if (fitToWindow) ContentScale.Fit else ContentScale.None,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer(
                                                scaleX = if (fitToWindow) 1f else zoom,
                                                scaleY = if (fitToWindow) 1f else zoom,
                                                translationX = if (fitToWindow) 0f else panOffset.x,
                                                translationY = if (fitToWindow) 0f else panOffset.y,
                                            ),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = listOfNotNull(
                                        if (entry.imageWidth > 0 && entry.imageHeight > 0) "${entry.imageWidth} × ${entry.imageHeight} px" else null,
                                        formatBytesCompact(imageSizeBytes),
                                        "Double-clic : ajuster / 100%",
                                    ).joinToString(" · "),
                                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ZoomChipButton(label = "−") {
                                        fitToWindow = false
                                        zoom = (zoom - 0.25f).coerceIn(0.25f, 4.0f)
                                    }
                                    ZoomChipButton(
                                        label = if (fitToWindow) "Ajuster" else "${(zoom * 100).roundToInt()}%",
                                        active = !fitToWindow,
                                    ) {
                                        fitToWindow = !fitToWindow
                                        zoom = 1.0f
                                        panOffset = Offset.Zero
                                    }
                                    ZoomChipButton(label = "+") {
                                        fitToWindow = false
                                        zoom = (zoom + 0.25f).coerceIn(0.25f, 4.0f)
                                    }
                                }
                            }
                        }

                        ClipboardItemKind.TEXT, ClipboardItemKind.URL -> {
                            val fullText = entry.text.orEmpty()
                            val isTruncated = fullText.length > EXPANDED_PREVIEW_MAX_CHARS
                            val shownText = if (isTruncated) fullText.substring(0, EXPANDED_PREVIEW_MAX_CHARS) else fullText
                            val matchCount = remember(shownText, searchQuery) {
                                countSearchMatches(shownText, searchQuery)
                            }
                            val linkColor = Notee.colors.link
                            val highlightBg = NoteeHighlightColor
                            val annotated = remember(shownText, searchQuery, linkColor, highlightBg) {
                                buildLinkifiedPreviewText(
                                    text = shownText,
                                    linkColor = linkColor,
                                    onOpenUrl = onOpenUrl,
                                    searchQuery = searchQuery,
                                    highlightBg = highlightBg,
                                )
                            }

                            // Slim search & font toolbar
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Notee.colors.insetBgSoft)
                                        .border(0.5.dp, Notee.colors.borderSoft, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = NoteeIconPack.Search,
                                        contentDescription = null,
                                        tint = Notee.colors.textHint,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = "Rechercher dans le texte…",
                                                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textHint),
                                            )
                                        }
                                        BasicTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            singleLine = true,
                                            textStyle = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.text),
                                            cursorBrush = SolidColor(Notee.colors.accent),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .focusRequester(searchFocusRequester),
                                        )
                                    }
                                    if (searchQuery.isNotBlank()) {
                                        Text(
                                            text = "$matchCount résultat${if (matchCount > 1) "s" else ""}",
                                            style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textMuted),
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .clickable { searchQuery = "" },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = NoteeIconPack.X,
                                                contentDescription = null,
                                                tint = Notee.colors.textMuted,
                                                modifier = Modifier.size(11.dp),
                                            )
                                        }
                                    }
                                }
                                ZoomChipButton(
                                    label = "Mono",
                                    active = useMonoFont,
                                ) {
                                    useMonoFont = !useMonoFont
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Notee.colors.insetBg)
                                    .border(0.5.dp, Notee.colors.border, RoundedCornerShape(8.dp))
                                    .padding(12.dp),
                            ) {
                                SelectionContainer(modifier = Modifier.fillMaxSize()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(scrollState)
                                            .padding(end = if (scrollState.maxValue > 0) 10.dp else 0.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = annotated,
                                            style = NoteeStyle().copy(
                                                fontSize = 13.sp,
                                                lineHeight = 19.sp,
                                                fontFamily = if (useMonoFont) FontFamily.Monospace else FontFamily.Default,
                                                color = if (entry.kind == ClipboardItemKind.URL) Notee.colors.link else Notee.colors.text,
                                            ),
                                        )
                                        if (isTruncated) {
                                            Text(
                                                text = "Affichage limité aux $EXPANDED_PREVIEW_MAX_CHARS premiers caractères.",
                                                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                                            )
                                        }
                                    }
                                }
                                if (scrollState.maxValue > 0) {
                                    VerticalScrollbar(
                                        adapter = rememberScrollbarAdapter(scrollState),
                                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                                    )
                                }
                            }
                        }

                        ClipboardItemKind.FILES -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Notee.colors.insetBg)
                                    .border(0.5.dp, Notee.colors.border, RoundedCornerShape(8.dp))
                                    .padding(8.dp),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(scrollState)
                                        .padding(end = if (scrollState.maxValue > 0) 10.dp else 0.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    entry.filePaths.forEach { path ->
                                        val file = File(path)
                                        val exists = remember(path) { file.exists() }
                                        val canReveal = remember(path) { exists || file.parentFile?.isDirectory == true }
                                        val sizeText = remember(path) {
                                            if (file.isFile) formatBytesCompact(file.length()) else if (!exists) "Introuvable" else null
                                        }
                                        val rowHover = remember { MutableInteractionSource() }
                                        val hovered by rowHover.collectIsHoveredAsState()
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (hovered && canReveal) Notee.colors.menuLit else Color.Transparent)
                                                .then(
                                                    if (canReveal) {
                                                        Modifier
                                                            .hoverable(rowHover)
                                                            .pointerHoverIcon(PointerIcon.Hand)
                                                            .clickable { onRevealFile(path) }
                                                    } else Modifier
                                                )
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                imageVector = ActionbarIconPack.Files,
                                                contentDescription = null,
                                                tint = if (hovered && canReveal) Notee.colors.accent else Notee.colors.textMuted,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = file.name.ifBlank { path },
                                                    style = NoteeStyle().copy(
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = if (exists) Notee.colors.text else Notee.colors.textMuted,
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                file.parent?.let { parent ->
                                                    Text(
                                                        text = parent,
                                                        style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textHint),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            sizeText?.let { label ->
                                                Text(
                                                    text = label,
                                                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                                                    modifier = Modifier.widthIn(min = 44.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                if (scrollState.maxValue > 0) {
                                    VerticalScrollbar(
                                        adapter = rememberScrollbarAdapter(scrollState),
                                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedIconButton(
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
            .hoverable(hoverSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (hovered && tint == Notee.colors.textMuted) Notee.colors.text else tint,
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun ExpandedActionPill(
    label: String,
    icon: ImageVector? = null,
    primary: Boolean = false,
    highlighted: Boolean = false,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    val bg = when {
        primary -> if (hovered) Notee.colors.accent.copy(alpha = 0.88f) else Notee.colors.accent
        highlighted -> Notee.colors.selectionRowBg
        hovered -> Notee.colors.menuLit
        else -> Notee.colors.controlRestBg
    }
    val fg = when {
        primary -> Notee.colors.onAccent
        tint != null -> tint
        else -> Notee.colors.text
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .then(
                if (!primary) Modifier.border(0.5.dp, Notee.colors.borderSoft, RoundedCornerShape(7.dp))
                else Modifier
            )
            .hoverable(hoverSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(12.dp),
            )
        }
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = fg),
        )
    }
}

@Composable
private fun ZoomChipButton(
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    val bg = when {
        active -> Notee.colors.selectedBg
        hovered -> Notee.colors.menuLit
        else -> Notee.colors.controlRestBg
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(0.5.dp, if (active) Notee.colors.accent.copy(alpha = 0.6f) else Notee.colors.borderSoft, RoundedCornerShape(6.dp))
            .hoverable(hoverSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = if (active) Notee.colors.accent else Notee.colors.text,
            ),
        )
    }
}
