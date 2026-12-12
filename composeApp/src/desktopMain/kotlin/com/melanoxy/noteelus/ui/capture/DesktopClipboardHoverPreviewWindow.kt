package com.melanoxy.noteelus.ui.capture

import androidx.compose.foundation.Image
import androidx.compose.foundation.VerticalScrollbar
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.capture.TrayAnchorRect
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardEntry
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowsDiagonal
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ExternalLink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.icons.actionbariconpack.PinFilled
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import java.awt.Desktop
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle
import java.io.File
import java.net.URI
import kotlin.math.roundToInt

private val HoverPreviewShadowPad = PaddingValues(start = 18.dp, top = 12.dp, end = 18.dp, bottom = 22.dp)
private const val HOVER_PAD_START = 18
private const val HOVER_PAD_TOP = 12
private const val HOVER_PAD_END = 18
private const val HOVER_PAD_BOTTOM = 22
internal const val PREVIEW_MAX_CHARS = 30_000

internal data class PreviewUrlSpan(
    val start: Int,
    val end: Int,
    val url: String,
)

private val URL_TOKEN_REGEX = Regex("""(?:https?://|www\.)[^\s<>"'`]+""", RegexOption.IGNORE_CASE)

internal fun normalizePreviewUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val withScheme = if (trimmed.startsWith("www.", ignoreCase = true)) "https://$trimmed" else trimmed
    val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "http" && scheme != "https") return null
    val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
    if ('.' !in host && !host.equals("localhost", ignoreCase = true)) return null
    return withScheme
}

internal fun extractUrlHost(url: String): String? {
    val normalized = normalizePreviewUrl(url) ?: return null
    val host = runCatching { URI(normalized).host }.getOrNull() ?: return null
    return host.removePrefix("www.").takeIf { it.isNotBlank() }
}

internal fun extractUrlSpans(text: String): List<PreviewUrlSpan> {
    if (text.isEmpty()) return emptyList()
    val spans = mutableListOf<PreviewUrlSpan>()
    for (match in URL_TOKEN_REGEX.findAll(text)) {
        val rawStart = match.range.first
        if (match.value.startsWith("www.", ignoreCase = true) && rawStart > 0) {
            val prev = text[rawStart - 1]
            if (!prev.isWhitespace() && prev !in charArrayOf('(', '[', '{', '<', '"', '\'')) {
                continue
            }
        }
        var end = match.range.last + 1
        while (end > rawStart) {
            val ch = text[end - 1]
            when (ch) {
                '.', ',', ';', ':', '!', '?' -> end--
                ')', ']', '}' -> {
                    val open = when (ch) {
                        ')' -> '('
                        ']' -> '['
                        else -> '{'
                    }
                    val sub = text.substring(rawStart, end)
                    if (sub.count { it == ch } > sub.count { it == open }) end-- else break
                }
                else -> break
            }
        }
        if (end <= rawStart) continue
        val candidate = text.substring(rawStart, end)
        val normalized = normalizePreviewUrl(candidate) ?: continue
        spans += PreviewUrlSpan(start = rawStart, end = end, url = normalized)
    }
    return spans
}

internal fun shouldOfferExpandInHover(
    entry: ClipboardEntry,
    hasScrollableOverflow: Boolean,
): Boolean = when (entry.kind) {
    ClipboardItemKind.IMAGE -> true
    ClipboardItemKind.TEXT -> {
        val txt = entry.text.orEmpty()
        hasScrollableOverflow || txt.length > 180 || txt.count { it == '\n' } >= 5
    }
    ClipboardItemKind.URL -> hasScrollableOverflow || entry.text.orEmpty().length > 120
    ClipboardItemKind.FILES -> hasScrollableOverflow || entry.filePaths.size > 3
}

internal fun buildLinkifiedPreviewText(
    text: String,
    linkColor: Color,
    onOpenUrl: (String) -> Unit,
    searchQuery: String = "",
    highlightBg: Color = Color.Unspecified,
): AnnotatedString = buildAnnotatedString {
    append(text)
    val linkStyles = TextLinkStyles(
        style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
    )
    for (span in extractUrlSpans(text)) {
        addLink(
            LinkAnnotation.Clickable(
                tag = "clipboard-url-${span.start}",
                styles = linkStyles,
                linkInteractionListener = { onOpenUrl(span.url) },
            ),
            start = span.start,
            end = span.end,
        )
    }
    val needle = searchQuery.trim()
    if (needle.isNotEmpty() && highlightBg != Color.Unspecified) {
        var idx = 0
        while (idx < text.length) {
            val found = text.indexOf(needle, startIndex = idx, ignoreCase = true)
            if (found < 0) break
            addStyle(SpanStyle(background = highlightBg), start = found, end = found + needle.length)
            idx = found + needle.length
        }
    }
}

internal fun openClipboardExternalUrl(url: String): Boolean {
    val normalized = normalizePreviewUrl(url) ?: return false
    val os = System.getProperty("os.name").orEmpty().lowercase()
    if ("mac" in os) {
        if (runCatching { ProcessBuilder("open", normalized).start(); true }.getOrDefault(false)) {
            return true
        }
    }
    val browsed = runCatching {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(URI(normalized))
            true
        } else false
    }.getOrDefault(false)
    if (browsed) return true
    return when {
        "win" in os -> runCatching { ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", normalized).start(); true }.getOrDefault(false)
        else -> runCatching { ProcessBuilder("xdg-open", normalized).start(); true }.getOrDefault(false)
    }
}

internal fun revealFileInFileManager(path: String): Boolean {
    val file = File(path)
    val parent = file.parentFile
    if (!file.exists() && (parent == null || !parent.isDirectory)) return false
    val os = System.getProperty("os.name").orEmpty().lowercase()
    return when {
        "mac" in os -> runCatching {
            if (file.exists()) {
                ProcessBuilder("open", "-R", file.absolutePath).start()
            } else {
                ProcessBuilder("open", parent!!.absolutePath).start()
            }
            true
        }.getOrDefault(false)
        "win" in os -> runCatching {
            if (file.exists()) {
                ProcessBuilder("explorer.exe", "/select,${file.absolutePath}").start()
            } else {
                ProcessBuilder("explorer.exe", parent!!.absolutePath).start()
            }
            true
        }.getOrDefault(false)
        else -> runCatching {
            val target = if (file.isDirectory) file else parent ?: file
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(target)
                true
            } else {
                ProcessBuilder("xdg-open", target.absolutePath).start()
                true
            }
        }.getOrDefault(false)
    }
}

internal fun computeHoverPreviewPosition(
    hostCardBounds: Rectangle,
    previewCardW: Int,
    previewCardH: Int,
    screenBounds: Rectangle,
    shadowPadStart: Int = HOVER_PAD_START,
    shadowPadTop: Int = HOVER_PAD_TOP,
    shadowPadEnd: Int = HOVER_PAD_END,
    shadowPadBottom: Int = HOVER_PAD_BOTTOM,
    anchorCenterY: Int? = null,
): WindowPosition {
    val gap = 8
    val leftCardX = hostCardBounds.x - previewCardW - gap
    val rightCardX = hostCardBounds.x + hostCardBounds.width + gap
    val preferredCardX = if (leftCardX >= screenBounds.x + 8 || rightCardX + previewCardW > screenBounds.x + screenBounds.width - 8) {
        leftCardX
    } else {
        rightCardX
    }
    val minCardX = screenBounds.x + 8
    val maxCardX = (screenBounds.x + screenBounds.width - previewCardW - 8).coerceAtLeast(minCardX)
    val clampedCardX = preferredCardX.coerceIn(minCardX, maxCardX)

    val minCardY = screenBounds.y + 8
    val maxCardY = (screenBounds.y + screenBounds.height - previewCardH - 8).coerceAtLeast(minCardY)
    val hostMaxY = (hostCardBounds.y + hostCardBounds.height - previewCardH).coerceAtLeast(hostCardBounds.y)
    val desiredCardY = anchorCenterY?.let { centerY ->
        (centerY - (previewCardH / 2)).coerceIn(hostCardBounds.y, hostMaxY)
    } ?: hostCardBounds.y
    val clampedCardY = desiredCardY.coerceIn(minCardY, maxCardY)

    return WindowPosition(
        x = (clampedCardX - shadowPadStart).dp,
        y = (clampedCardY - shadowPadTop).dp,
    )
}

internal fun isPointerInHoverPreviewOrBridge(
    pointer: Point?,
    previewCardBounds: Rectangle,
    hostCardBounds: Rectangle,
): Boolean {
    if (pointer == null) return false
    val insidePreview = pointer.x in (previewCardBounds.x - 8)..(previewCardBounds.x + previewCardBounds.width + 8) &&
        pointer.y in (previewCardBounds.y - 8)..(previewCardBounds.y + previewCardBounds.height + 8)
    if (insidePreview) return true

    val bridgeYRange = (previewCardBounds.y - 16)..(previewCardBounds.y + previewCardBounds.height + 16)
    if (pointer.y !in bridgeYRange) return false

    val previewOnLeft = previewCardBounds.x + previewCardBounds.width <= hostCardBounds.x
    val bridgeXRange = if (previewOnLeft) {
        (previewCardBounds.x + previewCardBounds.width - 6)..(hostCardBounds.x + 6)
    } else {
        (hostCardBounds.x + hostCardBounds.width - 6)..(previewCardBounds.x + 6)
    }
    return pointer.x in bridgeXRange
}

@Composable
internal fun DesktopClipboardHoverPreviewWindow(
    entry: ClipboardEntry?,
    hostCardBounds: Rectangle?,
    imageFileOf: (ClipboardEntry) -> File?,
    appearance: UserPreferencesEntity,
    anchorCenterY: Int? = null,
    onOpenUrl: (String) -> Unit = {},
    onExpandEntry: (ClipboardEntry) -> Unit = {},
    onRevealFile: (String) -> Unit = {},
    onConfigureWindow: () -> Unit = {},
) {
    var displayed by remember { mutableStateOf<ClipboardEntry?>(null) }
    var isPreviewHovered by remember { mutableStateOf(false) }
    var activePreviewCardBounds by remember { mutableStateOf<Rectangle?>(null) }
    val latestHostBounds by rememberUpdatedState(hostCardBounds)
    val latestPreviewBounds by rememberUpdatedState(activePreviewCardBounds)

    LaunchedEffect(entry?.id, isPreviewHovered) {
        if (entry != null) {
            if (displayed == null) delay(150L)
            displayed = entry
        } else if (!isPreviewHovered) {
            delay(420L)
            while (displayed != null) {
                val ptr = runCatching { MouseInfo.getPointerInfo()?.location }.getOrNull()
                val curPreview = latestPreviewBounds
                val curHost = latestHostBounds
                val stillInside = isPreviewHovered ||
                    (curPreview != null && curHost != null && isPointerInHoverPreviewOrBridge(ptr, curPreview, curHost))
                if (stillInside) {
                    delay(80L)
                } else {
                    delay(180L)
                    val retryPtr = runCatching { MouseInfo.getPointerInfo()?.location }.getOrNull()
                    val retryPreview = latestPreviewBounds
                    val retryHost = latestHostBounds
                    val retryInside = isPreviewHovered ||
                        (retryPreview != null && retryHost != null && isPointerInHoverPreviewOrBridge(retryPtr, retryPreview, retryHost))
                    if (!retryInside) break
                }
            }
            if (!isPreviewHovered) {
                displayed = null
                isPreviewHovered = false
            }
        }
    }

    val active = displayed ?: return
    val anchorBounds = hostCardBounds ?: return

    val screenBounds = remember(anchorBounds) {
        val anchorCenter = TrayAnchorRect(
            x = anchorBounds.x.toDouble(),
            y = anchorBounds.y.toDouble(),
            width = anchorBounds.width.toDouble(),
            height = anchorBounds.height.toDouble(),
        )
        activeScreenConfiguration(anchorCenter)?.bounds ?: Rectangle(0, 0, 1440, 900)
    }

    val (cardW, cardH) = remember(active.id, screenBounds, anchorBounds) {
        estimatePreviewSizeDp(active, screenBounds, anchorBounds)
    }
    val winW = (cardW + HOVER_PAD_START + HOVER_PAD_END).dp
    val winH = (cardH + HOVER_PAD_TOP + HOVER_PAD_BOTTOM).dp

    val pos = remember(anchorBounds, cardW, cardH, screenBounds, anchorCenterY) {
        computeHoverPreviewPosition(
            hostCardBounds = anchorBounds,
            previewCardW = cardW,
            previewCardH = cardH,
            screenBounds = screenBounds,
            anchorCenterY = anchorCenterY,
        )
    }
    activePreviewCardBounds = remember(pos, cardW, cardH) {
        Rectangle(
            pos.x.value.roundToInt() + HOVER_PAD_START,
            pos.y.value.roundToInt() + HOVER_PAD_TOP,
            cardW,
            cardH,
        )
    }

    val windowState = rememberWindowState(position = pos, size = DpSize(winW, winH))
    LaunchedEffect(pos, winW, winH) {
        windowState.size = DpSize(winW, winH)
        windowState.position = pos
    }

    val scrollState = rememberScrollState()
    LaunchedEffect(active.id) {
        scrollState.scrollTo(0)
    }

    val imageFile = remember(active.id) {
        if (active.kind == ClipboardItemKind.IMAGE) imageFileOf(active) else null
    }
    val previewBitmap by produceState<ImageBitmap?>(null, imageFile?.absolutePath) {
        value = if (imageFile == null) null else withContext(Dispatchers.IO) {
            runCatching { SkiaImage.makeFromEncoded(imageFile.readBytes()).toComposeImageBitmap() }.getOrNull()
        }
    }
    val imageSizeBytes = remember(imageFile?.absolutePath) {
        imageFile?.takeIf { it.isFile }?.length() ?: 0L
    }

    Window(
        onCloseRequest = {},
        visible = true,
        title = "Aperçu presse-papiers",
        undecorated = true,
        transparent = true,
        resizable = false,
        alwaysOnTop = true,
        focusable = false,
        state = windowState,
    ) {
        LaunchedEffect(window) {
            onConfigureWindow()
            delay(50L)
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
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                when (event.type) {
                                    PointerEventType.Enter, PointerEventType.Move -> isPreviewHovered = true
                                    PointerEventType.Exit -> isPreviewHovered = false
                                }
                            }
                        }
                    }
                    .padding(HoverPreviewShadowPad),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .captureWindowShadow(
                            cornerRadius = 12.dp,
                            isDark = Notee.colors.isDark,
                            ambientSigma = 8.dp,
                            ambientOffsetY = 5.dp,
                            contactSigma = 2.5.dp,
                            contactOffsetY = 1.5.dp,
                        )
                        .clip(shape)
                        .background(Notee.colors.menuBg)
                        .border(0.5.dp, Notee.colors.menuBorder, shape)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    val kindLabel = when (active.kind) {
                        ClipboardItemKind.TEXT -> "Texte"
                        ClipboardItemKind.URL -> "Lien"
                        ClipboardItemKind.IMAGE -> "Image"
                        ClipboardItemKind.FILES -> "Fichiers (${active.filePaths.size})"
                    }
                    val metaText = listOfNotNull(
                        kindLabel,
                        active.sourceApp?.takeIf { it.isNotBlank() },
                        formatRelativeAge(active.createdAtMs),
                    ).joinToString(" · ")
                    val offerExpand = shouldOfferExpandInHover(active, scrollState.maxValue > 0)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = metaText,
                            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (active.isPinned) {
                                Icon(
                                    imageVector = ActionbarIconPack.PinFilled,
                                    contentDescription = null,
                                    tint = Notee.colors.accent,
                                    modifier = Modifier.size(11.dp),
                                )
                            }
                            if (active.kind == ClipboardItemKind.URL) {
                                val normalized = normalizePreviewUrl(active.text.orEmpty())
                                if (normalized != null) {
                                    PreviewHeaderIconButton(
                                        icon = ActionbarIconPack.ExternalLink,
                                        onClick = { onOpenUrl(normalized) },
                                    )
                                }
                            }
                            if (offerExpand) {
                                PreviewHeaderIconButton(
                                    icon = ActionbarIconPack.ArrowsDiagonal,
                                    onClick = { onExpandEntry(active) },
                                )
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.border)

                    when (active.kind) {
                        ClipboardItemKind.IMAGE -> {
                            val imgHoverSource = remember { MutableInteractionSource() }
                            val isImgHovered by imgHoverSource.collectIsHoveredAsState()
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Notee.colors.insetBg)
                                    .border(0.5.dp, Notee.colors.border, RoundedCornerShape(7.dp))
                                    .hoverable(imgHoverSource)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(enabled = previewBitmap != null) { onExpandEntry(active) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (previewBitmap != null) {
                                    Image(
                                        bitmap = previewBitmap!!,
                                        contentDescription = null,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    if (isImgHovered) {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(6.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Notee.colors.cardBg.copy(alpha = 0.92f))
                                                .border(0.5.dp, Notee.colors.menuBorder, RoundedCornerShape(6.dp))
                                                .padding(horizontal = 7.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = ActionbarIconPack.ArrowsDiagonal,
                                                contentDescription = null,
                                                tint = Notee.colors.text,
                                                modifier = Modifier.size(11.dp),
                                            )
                                            Text(
                                                text = "Agrandir",
                                                style = NoteeStyle().copy(
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = Notee.colors.text,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                            val sizeLabel = formatBytesCompact(imageSizeBytes)
                            val dimText = listOfNotNull(
                                if (active.imageWidth > 0 && active.imageHeight > 0) "${active.imageWidth} × ${active.imageHeight} px" else null,
                                sizeLabel,
                            ).joinToString(" · ")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = dimText,
                                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f),
                                )
                                PreviewFooterActionLink(
                                    label = "Agrandir",
                                    icon = ActionbarIconPack.ArrowsDiagonal,
                                    onClick = { onExpandEntry(active) },
                                )
                            }
                        }

                        ClipboardItemKind.URL -> {
                            val rawUrl = active.text.orEmpty().trim()
                            val normalizedUrl = normalizePreviewUrl(rawUrl)
                            val urlHoverSource = remember { MutableInteractionSource() }
                            val isUrlHovered by urlHoverSource.collectIsHoveredAsState()
                            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(scrollState)
                                        .padding(end = if (scrollState.maxValue > 0) 8.dp else 0.dp),
                                ) {
                                    Text(
                                        text = rawUrl,
                                        style = NoteeStyle().copy(
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp,
                                            color = Notee.colors.link,
                                            textDecoration = if (isUrlHovered) TextDecoration.Underline else TextDecoration.None,
                                        ),
                                        modifier = if (normalizedUrl != null) {
                                            Modifier
                                                .fillMaxWidth()
                                                .hoverable(urlHoverSource)
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .clickable { onOpenUrl(normalizedUrl) }
                                        } else Modifier.fillMaxWidth(),
                                    )
                                }
                                if (scrollState.maxValue > 0) {
                                    VerticalScrollbar(
                                        adapter = rememberScrollbarAdapter(scrollState),
                                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val urlMeta = listOfNotNull(
                                    extractUrlHost(rawUrl),
                                    "${rawUrl.length} car.",
                                ).joinToString(" · ")
                                Text(
                                    text = urlMeta,
                                    style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textHint),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (offerExpand) {
                                        PreviewFooterActionLink(
                                            label = "Agrandir",
                                            icon = ActionbarIconPack.ArrowsDiagonal,
                                            onClick = { onExpandEntry(active) },
                                        )
                                    }
                                    if (normalizedUrl != null) {
                                        PreviewFooterActionLink(
                                            label = "Ouvrir",
                                            icon = ActionbarIconPack.ExternalLink,
                                            tint = Notee.colors.link,
                                            onClick = { onOpenUrl(normalizedUrl) },
                                        )
                                    }
                                }
                            }
                        }

                        ClipboardItemKind.TEXT -> {
                            val fullText = active.text.orEmpty()
                            val isTruncated = fullText.length > PREVIEW_MAX_CHARS
                            val shownText = if (isTruncated) fullText.substring(0, PREVIEW_MAX_CHARS) else fullText
                            val linkColor = Notee.colors.link
                            val linkedText = remember(shownText, linkColor) {
                                buildLinkifiedPreviewText(
                                    text = shownText,
                                    linkColor = linkColor,
                                    onOpenUrl = onOpenUrl,
                                )
                            }
                            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(scrollState)
                                        .padding(end = if (scrollState.maxValue > 0) 8.dp else 0.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = linkedText,
                                        style = NoteeStyle().copy(
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp,
                                            color = Notee.colors.text,
                                        ),
                                    )
                                    if (isTruncated) {
                                        Text(
                                            text = "Aperçu limité aux $PREVIEW_MAX_CHARS premiers caractères…",
                                            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                                        )
                                    }
                                }
                                if (scrollState.maxValue > 0) {
                                    VerticalScrollbar(
                                        adapter = rememberScrollbarAdapter(scrollState),
                                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                                    )
                                }
                            }
                            val lines = fullText.count { it == '\n' } + 1
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${fullText.length} car. · $lines ligne${if (lines > 1) "s" else ""}",
                                    style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textHint),
                                )
                                if (offerExpand) {
                                    PreviewFooterActionLink(
                                        label = "Agrandir",
                                        icon = ActionbarIconPack.ArrowsDiagonal,
                                        onClick = { onExpandEntry(active) },
                                    )
                                } else if (scrollState.maxValue > 0) {
                                    Text(
                                        text = "Défiler ↕",
                                        style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textHint),
                                    )
                                }
                            }
                        }

                        ClipboardItemKind.FILES -> {
                            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(scrollState)
                                        .padding(end = if (scrollState.maxValue > 0) 8.dp else 0.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    active.filePaths.take(100).forEach { path ->
                                        val f = File(path)
                                        val canReveal = remember(path) { f.exists() || f.parentFile?.isDirectory == true }
                                        val rowHover = remember { MutableInteractionSource() }
                                        val isRowHovered by rowHover.collectIsHoveredAsState()
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(5.dp))
                                                .then(
                                                    if (isRowHovered && canReveal) Modifier.background(Notee.colors.menuLit) else Modifier
                                                )
                                                .then(
                                                    if (canReveal) {
                                                        Modifier
                                                            .hoverable(rowHover)
                                                            .pointerHoverIcon(PointerIcon.Hand)
                                                            .clickable { onRevealFile(path) }
                                                    } else Modifier
                                                )
                                                .padding(horizontal = 4.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = ActionbarIconPack.Files,
                                                contentDescription = null,
                                                tint = if (isRowHovered && canReveal) Notee.colors.accent else Notee.colors.textMuted,
                                                modifier = Modifier.size(12.dp),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = f.name.ifBlank { path },
                                                    style = NoteeStyle().copy(
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = Notee.colors.text,
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                f.parent?.let { parent ->
                                                    Text(
                                                        text = parent,
                                                        style = NoteeStyle().copy(fontSize = 10.sp, color = Notee.colors.textHint),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (active.filePaths.size > 100) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "+${active.filePaths.size - 100} autres fichiers",
                                            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                                        )
                                    }
                                }
                                if (scrollState.maxValue > 0) {
                                    VerticalScrollbar(
                                        adapter = rememberScrollbarAdapter(scrollState),
                                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                                    )
                                }
                            }
                            if (offerExpand) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    PreviewFooterActionLink(
                                        label = "Agrandir",
                                        icon = ActionbarIconPack.ArrowsDiagonal,
                                        onClick = { onExpandEntry(active) },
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
private fun PreviewHeaderIconButton(
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
            .hoverable(hoverSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (hovered) Notee.colors.text else Notee.colors.textMuted,
            modifier = Modifier.size(13.dp),
        )
    }
}

@Composable
private fun PreviewFooterActionLink(
    label: String,
    icon: ImageVector,
    tint: Color = Notee.colors.textMuted,
    onClick: () -> Unit,
) {
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    val activeTint = if (hovered) Notee.colors.text else tint
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
            .hoverable(hoverSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = activeTint,
            modifier = Modifier.size(11.dp),
        )
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = activeTint,
            ),
        )
    }
}

internal fun estimatePreviewSizeDp(
    entry: ClipboardEntry,
    screenBounds: Rectangle,
    hostCardBounds: Rectangle,
): Pair<Int, Int> {
    val availLeft = (hostCardBounds.x - screenBounds.x - 16).coerceAtLeast(280)
    val availRight = (screenBounds.x + screenBounds.width - (hostCardBounds.x + hostCardBounds.width) - 16).coerceAtLeast(280)
    val maxCardW = maxOf(availLeft, availRight).coerceIn(308, 520)
    val maxCardH = (screenBounds.height - 64).coerceIn(260, 560)

    return when (entry.kind) {
        ClipboardItemKind.IMAGE -> 340.coerceAtMost(maxCardW) to 286.coerceAtMost(maxCardH)
        ClipboardItemKind.URL -> {
            val len = entry.text.orEmpty().length
            val cardW = 360.coerceAtMost(maxCardW)
            val lines = ((len + 45) / 46).coerceIn(1, 10)
            val cardH = (92 + lines * 17).coerceIn(116, 260.coerceAtMost(maxCardH))
            cardW to cardH
        }
        ClipboardItemKind.TEXT -> {
            val txt = entry.text.orEmpty()
            val len = txt.length
            val newlineLines = txt.count { it == '\n' } + 1
            val desiredW = when {
                len <= 240 && newlineLines <= 5 -> 320
                len <= 900 && newlineLines <= 16 -> 420
                else -> 500
            }
            val cardW = desiredW.coerceAtMost(maxCardW)
            val charsPerLine = ((cardW - 36) / 6.8).roundToInt().coerceAtLeast(36)
            var visualLines = 0
            for (line in txt.take(6_000).split('\n')) {
                visualLines += maxOf(1, (line.length + charsPerLine - 1) / charsPerLine)
            }
            if (txt.length > 6_000) visualLines += 10
            val cardH = (86 + visualLines * 17).coerceIn(112, maxCardH)
            cardW to cardH
        }
        ClipboardItemKind.FILES -> {
            val cardW = 340.coerceAtMost(maxCardW)
            val count = entry.filePaths.size.coerceIn(1, 12)
            val cardH = (86 + count * 32).coerceIn(124, 420.coerceAtMost(maxCardH))
            cardW to cardH
        }
    }
}

internal fun formatBytesCompact(bytes: Long): String? = when {
    bytes <= 0L -> null
    bytes < 1024L -> "$bytes o"
    bytes < 1024L * 1024L -> "${(bytes / 1024.0).roundToInt()} Ko"
    else -> String.format("%.1f Mo", bytes / (1024.0 * 1024.0))
}
