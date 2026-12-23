package com.melanoxy.noteelus.ui.capture

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.core.designsystem.window.CaptureWindowShadowHeightExtra
import com.melanoxy.noteelus.core.designsystem.window.CaptureWindowShadowPadding
import com.melanoxy.noteelus.core.designsystem.window.CaptureWindowShadowWidthExtra
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardEntry
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Download
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ExternalLink
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pin
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.PinFilled
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.screens.composition.NoteeHighlightColor
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    onEditImage: (ClipboardEntry) -> Unit = {},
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
    val searchFocusRequester = remember(entry.id) { FocusRequester() }

    val imagePreview = rememberClipboardImagePreview(entry, imageFileOf)

    CaptureThemedWindow(
        title = "Aperçu presse-papiers étendu",
        state = windowState,
        appearance = appearance,
        onCloseRequest = onDismiss,
        resizable = true,
        onConfigureWindow = onConfigureWindow,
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
        val hostWindow = this.window
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(CaptureWindowShadowPadding),
        ) {
            DesktopClipboardExpandedPreviewContent(
                entry = entry,
                bitmap = imagePreview.bitmap,
                imageSizeBytes = imagePreview.sizeBytes,
                hasImageFile = imagePreview.imageFile != null,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                searchFocusRequester = searchFocusRequester,
                onOpenUrl = onOpenUrl,
                onRevealFile = onRevealFile,
                onCopyEntry = onCopyEntry,
                onSendToNoteelus = onSendToNoteelus,
                onSaveImageToFile = { scope.launch { onSaveImageToFile(entry, hostWindow) } },
                onEditImage = { onEditImage(entry) },
                onTogglePin = onTogglePin,
                onDismiss = onDismiss,
                headerDragWrapper = { content ->
                    WindowDraggableArea(modifier = Modifier.weight(1f)) {
                        content()
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun DesktopClipboardExpandedPreviewContent(
    entry: ClipboardEntry,
    bitmap: ImageBitmap? = null,
    imageSizeBytes: Long = 0L,
    hasImageFile: Boolean = bitmap != null,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    searchFocusRequester: FocusRequester = remember(entry.id) { FocusRequester() },
    onOpenUrl: (String) -> Unit = {},
    onRevealFile: (String) -> Unit = {},
    onCopyEntry: (ClipboardEntry, plainTextOnly: Boolean) -> Unit = { _, _ -> },
    onSendToNoteelus: (ClipboardEntry) -> Unit = {},
    onSaveImageToFile: () -> Unit = {},
    onEditImage: () -> Unit = {},
    onTogglePin: (ClipboardEntry) -> Unit = {},
    onDismiss: () -> Unit = {},
    headerDragWrapper: @Composable RowScope.(content: @Composable () -> Unit) -> Unit = { content ->
        Box(modifier = Modifier.weight(1f)) { content() }
    },
    modifier: Modifier = Modifier,
) {
    var useMonoFont by remember(entry.id) { mutableStateOf(false) }
    var justCopied by remember(entry.id) { mutableStateOf(false) }
    var fitToWindow by remember(entry.id) { mutableStateOf(true) }
    var zoom by remember(entry.id) { mutableFloatStateOf(1.0f) }
    var panOffset by remember(entry.id) { mutableStateOf(Offset.Zero) }
    val scrollState = rememberScrollState()

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(1_500L)
            justCopied = false
        }
    }

    Column(
        modifier = modifier
            .captureFloatingCardSurface(14.dp, Notee.colors.isDark, Notee.colors.cardBg, Notee.colors.menuBorder)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val detailMetrics = when (entry.kind) {
            ClipboardItemKind.IMAGE, ClipboardItemKind.FILES -> emptyList()
            ClipboardItemKind.TEXT -> {
                val txt = entry.text.orEmpty()
                val lines = txt.count { it == '\n' } + 1
                listOf("${txt.length} car.", "$lines ligne${if (lines > 1) "s" else ""}")
            }
            ClipboardItemKind.URL -> listOfNotNull(extractUrlHost(entry.text.orEmpty()))
        }
        val headerMetaItems = buildList {
            entry.sourceApp?.takeIf { it.isNotBlank() }?.let { add(it) }
            add(formatRelativeAge(entry.createdAtMs))
            addAll(detailMetrics)
        }

        // Draggable header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            headerDragWrapper {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp, top = 2.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ClipboardKindBadge(kind = entry.kind, label = clipboardKindLabel(entry), fontSize = 11.sp)
                    PreviewMetaInlineRow(
                        items = headerMetaItems,
                        color = Notee.colors.textMuted,
                        fontSize = 11.5.sp,
                        flexIndex = 0,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CaptureIconButton(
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
                if (entry.kind == ClipboardItemKind.IMAGE && hasImageFile) {
                    CaptureIconButton(
                        icon = ActionbarIconPack.Download,
                        tint = Notee.colors.textMuted,
                        tooltip = "Enregistrer le fichier",
                        onClick = onSaveImageToFile,
                    )
                    ExpandedActionPill(
                        label = "Éditer",
                        icon = ActionbarIconPack.Pencil,
                        onClick = onEditImage,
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
                CaptureIconButton(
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
                                    fitToWindow = !fitToWindow
                                    zoom = 1.0f
                                    panOffset = Offset.Zero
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
                            bitmap = bitmap,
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
                    val footerItems = listOfNotNull(
                        if (entry.imageWidth > 0 && entry.imageHeight > 0) "${entry.imageWidth} × ${entry.imageHeight} px" else null,
                        formatBytesCompact(imageSizeBytes),
                        "Double-clic : ajuster / 100%",
                    )
                    PreviewMetaInlineRow(
                        items = footerItems,
                        color = Notee.colors.textHint,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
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
                    CaptureSearchBar(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChange,
                        placeholder = "Rechercher dans le texte…",
                        backgroundColor = Notee.colors.insetBgSoft,
                        borderColor = Notee.colors.borderSoft,
                        borderWidth = 0.5.dp,
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                        fontSize = 11.5.sp,
                        focusRequester = searchFocusRequester,
                        modifier = Modifier.weight(1f),
                        trailing = if (searchQuery.isNotBlank()) {
                            {
                                Text(
                                    text = "$matchCount résultat${if (matchCount > 1) "s" else ""}",
                                    style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textMuted),
                                )
                                CaptureIconButton(
                                    icon = NoteeIconPack.X,
                                    size = 16.dp,
                                    iconSize = 11.dp,
                                    cornerRadius = 4.dp,
                                    tint = Notee.colors.textMuted,
                                    hoverTint = Notee.colors.textMuted,
                                    hoverBg = Color.Transparent,
                                    onClick = { onSearchQueryChange("") },
                                )
                            }
                        } else null,
                    )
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
                        ClipboardScrollableBox(
                            scrollState = scrollState,
                            scrollbarGap = 10.dp,
                            verticalSpacing = 8.dp,
                            modifier = Modifier.fillMaxSize(),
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
                }
            }

            ClipboardItemKind.FILES -> {
                ClipboardScrollableBox(
                    scrollState = scrollState,
                    scrollbarGap = 10.dp,
                    verticalSpacing = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Notee.colors.insetBg)
                        .border(0.5.dp, Notee.colors.border, RoundedCornerShape(8.dp))
                        .padding(8.dp),
                ) {
                    entry.filePaths.forEach { path ->
                        ClipboardFileEntryRow(
                            path = path,
                            cornerRadius = 6.dp,
                            rowPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            spacing = 8.dp,
                            iconSize = 14.dp,
                            titleFontSize = 12.5.sp,
                            parentFontSize = 10.5.sp,
                            fadeMissingTitle = true,
                            showSizeText = true,
                            onRevealFile = onRevealFile,
                        )
                    }
                }
            }
        }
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
    val bg = when {
        primary -> Notee.colors.accent
        highlighted -> Notee.colors.selectionRowBg
        else -> Notee.colors.controlRestBg
    }
    val hoverBg = when {
        primary -> Notee.colors.accent.copy(alpha = 0.88f)
        highlighted -> Notee.colors.selectionRowBg
        else -> Notee.colors.menuLit
    }
    val fg = when {
        primary -> Notee.colors.onAccent
        tint != null -> tint
        else -> Notee.colors.text
    }
    CapturePillButton(
        label = label,
        onClick = onClick,
        icon = icon,
        backgroundColor = bg,
        hoverBackgroundColor = hoverBg,
        borderColor = if (primary) null else Notee.colors.borderSoft,
        contentColor = fg,
    )
}

@Composable
private fun ZoomChipButton(
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    CapturePillButton(
        label = label,
        onClick = onClick,
        cornerRadius = 6.dp,
        backgroundColor = if (active) Notee.colors.selectedBg else Notee.colors.controlRestBg,
        hoverBackgroundColor = if (active) Notee.colors.selectedBg else Notee.colors.menuLit,
        borderColor = if (active) Notee.colors.accent.copy(alpha = 0.6f) else Notee.colors.borderSoft,
        contentColor = if (active) Notee.colors.accent else Notee.colors.text,
        fontSize = 11.sp,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
    )
}
