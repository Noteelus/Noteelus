package com.melanoxy.noteelus.ui.capture

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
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
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.icons.actionbariconpack.PinFilled
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import java.awt.Rectangle
import java.io.File
import kotlin.math.roundToInt

private val HoverPreviewShadowPad = PaddingValues(start = 18.dp, top = 12.dp, end = 18.dp, bottom = 22.dp)
private const val HOVER_PAD_START = 18
private const val HOVER_PAD_TOP = 12
private const val HOVER_PAD_END = 18
private const val HOVER_PAD_BOTTOM = 22

internal fun computeHoverPreviewPosition(
    hostCardBounds: Rectangle,
    previewCardW: Int,
    previewCardH: Int,
    screenBounds: Rectangle,
    shadowPadStart: Int = HOVER_PAD_START,
    shadowPadTop: Int = HOVER_PAD_TOP,
    shadowPadEnd: Int = HOVER_PAD_END,
    shadowPadBottom: Int = HOVER_PAD_BOTTOM,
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
    val clampedCardY = hostCardBounds.y.coerceIn(minCardY, maxCardY)

    return WindowPosition(
        x = (clampedCardX - shadowPadStart).dp,
        y = (clampedCardY - shadowPadTop).dp,
    )
}

@Composable
internal fun DesktopClipboardHoverPreviewWindow(
    entry: ClipboardEntry?,
    hostCardBounds: Rectangle?,
    imageFileOf: (ClipboardEntry) -> File?,
    appearance: UserPreferencesEntity,
) {
    var displayed by remember { mutableStateOf<ClipboardEntry?>(null) }
    LaunchedEffect(entry?.id) {
        if (entry == null) {
            delay(90L)
            displayed = null
        } else {
            if (displayed == null) delay(160L)
            displayed = entry
        }
    }

    val active = displayed ?: return
    val anchorBounds = hostCardBounds ?: return

    val cardW = 308
    val cardH = remember(active.id) { estimatePreviewHeightDp(active) }
    val winW = (cardW + HOVER_PAD_START + HOVER_PAD_END).dp
    val winH = (cardH + HOVER_PAD_TOP + HOVER_PAD_BOTTOM).dp

    val screenBounds = remember(anchorBounds) {
        val anchorCenter = TrayAnchorRect(
            x = anchorBounds.x.toDouble(),
            y = anchorBounds.y.toDouble(),
            width = anchorBounds.width.toDouble(),
            height = anchorBounds.height.toDouble(),
        )
        activeScreenConfiguration(anchorCenter)?.bounds ?: Rectangle(0, 0, 1440, 900)
    }

    val pos = remember(anchorBounds, cardH, screenBounds) {
        computeHoverPreviewPosition(
            hostCardBounds = anchorBounds,
            previewCardW = cardW,
            previewCardH = cardH,
            screenBounds = screenBounds,
        )
    }

    val windowState = rememberWindowState(position = pos, size = DpSize(winW, winH))
    LaunchedEffect(pos, winW, winH) {
        windowState.size = DpSize(winW, winH)
        windowState.position = pos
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
        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            val shape = RoundedCornerShape(12.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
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
                        if (active.isPinned) {
                            Icon(
                                imageVector = ActionbarIconPack.PinFilled,
                                contentDescription = null,
                                tint = Notee.colors.accent,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.border)

                    when (active.kind) {
                        ClipboardItemKind.IMAGE -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Notee.colors.insetBg)
                                    .border(0.5.dp, Notee.colors.border, RoundedCornerShape(7.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (previewBitmap != null) {
                                    Image(
                                        bitmap = previewBitmap!!,
                                        contentDescription = null,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            val sizeLabel = formatBytesCompact(imageSizeBytes)
                            val dimText = listOfNotNull(
                                if (active.imageWidth > 0 && active.imageHeight > 0) "${active.imageWidth} × ${active.imageHeight} px" else null,
                                sizeLabel,
                            ).joinToString(" · ")
                            if (dimText.isNotEmpty()) {
                                Text(
                                    text = dimText,
                                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                                    maxLines = 1,
                                )
                            }
                        }

                        ClipboardItemKind.URL -> {
                            val rawUrl = active.text.orEmpty().trim()
                            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                Text(
                                    text = rawUrl,
                                    style = NoteeStyle().copy(
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        color = Notee.colors.accent,
                                    ),
                                    maxLines = 7,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "${rawUrl.length} caractères",
                                style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textHint),
                            )
                        }

                        ClipboardItemKind.TEXT -> {
                            val fullText = active.text.orEmpty()
                            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                Text(
                                    text = fullText,
                                    style = NoteeStyle().copy(
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        color = Notee.colors.text,
                                    ),
                                    maxLines = 12,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            val lines = fullText.count { it == '\n' } + 1
                            Text(
                                text = "${fullText.length} car. · $lines ligne${if (lines > 1) "s" else ""}",
                                style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textHint),
                            )
                        }

                        ClipboardItemKind.FILES -> {
                            Column(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                active.filePaths.take(6).forEach { path ->
                                    val f = File(path)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = ActionbarIconPack.Files,
                                            contentDescription = null,
                                            tint = Notee.colors.textMuted,
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Column {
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
                                if (active.filePaths.size > 6) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "+${active.filePaths.size - 6} autres fichiers",
                                        style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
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

private fun estimatePreviewHeightDp(entry: ClipboardEntry): Int = when (entry.kind) {
    ClipboardItemKind.IMAGE -> 274
    ClipboardItemKind.URL -> {
        val len = entry.text.orEmpty().length
        (110 + (len / 42) * 18).coerceIn(124, 210)
    }
    ClipboardItemKind.TEXT -> {
        val txt = entry.text.orEmpty()
        val lines = maxOf(txt.count { it == '\n' } + 1, (txt.length + 43) / 44).coerceIn(1, 12)
        (82 + lines * 17).coerceIn(112, 290)
    }
    ClipboardItemKind.FILES -> {
        val count = entry.filePaths.size.coerceIn(1, 6)
        (84 + count * 30).coerceIn(124, 274)
    }
}

private fun formatBytesCompact(bytes: Long): String? = when {
    bytes <= 0L -> null
    bytes < 1024L -> "$bytes o"
    bytes < 1024L * 1024L -> "${(bytes / 1024.0).roundToInt()} Ko"
    else -> String.format("%.1f Mo", bytes / (1024.0 * 1024.0))
}
