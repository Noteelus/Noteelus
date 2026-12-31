package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.platform.ComicPageImage

/**
 * Opaque matte placeholder surface so stacked/staggered covers never alpha-blend over dark
 * cavities or other covers underneath.
 */
internal fun comicPlaceholderSurface(isDark: Boolean): Color =
    if (isDark) Color(0xFF262932) else Color(0xFFE9ECF1)

internal fun shouldTriggerComicCoverLoad(item: ComicLibraryItem): Boolean =
    item.coverPosterPath == null &&
        (item.path.isNotEmpty() || (item.isExternal && !item.isOfflineUnavailable))

/**
 * Tactile 3D comic cover box:
 * - Portrait images fill the frame cleanly (`ContentScale.Crop`).
 * - Landscape images use ambient blurred backdrop + uncropped `ContentScale.Fit` foreground.
 * - Loaded covers receive subtle physical paper-edge lighting (never a heavy dark spine bar).
 * - Missing covers render a calm flat opaque matte surface with a clean open-book outline icon.
 */
@Composable
internal fun ComicCoverArtBox(
    item: ComicLibraryItem,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    widthPx: Int,
    modifier: Modifier = Modifier,
    showFallbackTitle: Boolean = true,
    cornerRadius: Dp = 6.dp,
    dimOverlayAlpha: Float = 0f,
    showPaperBevel: Boolean = true,
    isOffline: Boolean = false,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(cornerRadius)
    val offlineFilter = remember(isOffline) {
        if (isOffline) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.32f) }) else null
    }
    var renderedCover by remember(item.uniqueKey, item.path) { mutableStateOf<ComicPageImage?>(null) }
    var isLandscapePoster by remember(item.coverPosterPath) { mutableStateOf(false) }

    LaunchedEffect(item.uniqueKey, item.path, item.coverPosterPath, item.isOfflineUnavailable) {
        if (renderedCover == null && shouldTriggerComicCoverLoad(item)) {
            renderedCover = loadCover(item, widthPx)
        }
    }

    val hasCover = item.coverPosterPath != null || renderedCover != null

    val placeholderBg = comicPlaceholderSurface(colors.isDark)

    Box(
        modifier = modifier
            .clip(shape)
            .background(placeholderBg)
            .border(1.dp, colors.cardBorder.copy(alpha = if (hasCover) 0.72f else 0.85f), shape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            item.coverPosterPath != null -> {
                val fallbackImg = renderedCover
                if (fallbackImg != null && !isLandscapePoster) {
                    val isFallbackLandscape = fallbackImg.width > fallbackImg.height * 1.08f
                    Image(
                        bitmap = fallbackImg.picture,
                        contentDescription = null,
                        contentScale = if (isFallbackLandscape) ContentScale.Fit else ContentScale.Crop,
                        colorFilter = offlineFilter,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (isLandscapePoster) {
                    AsyncImage(
                        model = item.coverPosterPath,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = offlineFilter,
                        onSuccess = {
                            if (renderedCover != null) renderedCover = null
                        },
                        modifier = Modifier.fillMaxSize().blur(20.dp),
                    )
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.20f)))
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val framedShape = RoundedCornerShape(4.dp)
                        AsyncImage(
                            model = item.coverPosterPath,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            colorFilter = offlineFilter,
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(4.dp, framedShape)
                                .clip(framedShape),
                        )
                    }
                } else {
                    AsyncImage(
                        model = item.coverPosterPath,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = offlineFilter,
                        onSuccess = { state ->
                            val size = state.painter.intrinsicSize
                            if (size.width > 0f && size.height > 0f && size.width > size.height * 1.08f) {
                                isLandscapePoster = true
                            }
                            if (renderedCover != null) renderedCover = null
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            renderedCover != null -> {
                val img = renderedCover!!
                val isLandscape = img.width > img.height * 1.08f
                if (isLandscape) {
                    Image(
                        bitmap = img.picture,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = offlineFilter,
                        modifier = Modifier.fillMaxSize().blur(20.dp),
                    )
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.20f)))
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val framedShape = RoundedCornerShape(4.dp)
                        Image(
                            bitmap = img.picture,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            colorFilter = offlineFilter,
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(4.dp, framedShape)
                                .clip(framedShape),
                        )
                    }
                } else {
                    Image(
                        bitmap = img.picture,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = offlineFilter,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            else -> {
                NeutralMattePlaceholder(largeIcon = showFallbackTitle)
            }
        }

        if (hasCover && showPaperBevel) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(14.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (colors.isDark) 0.11f else 0.18f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(3.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.White.copy(alpha = if (colors.isDark) 0.08f else 0.14f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(3.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = if (colors.isDark) 0.26f else 0.14f),
                            ),
                        ),
                    ),
            )
        }

        if (dimOverlayAlpha > 0f) {
            val alpha = if (hasCover) {
                dimOverlayAlpha
            } else {
                dimOverlayAlpha * (if (colors.isDark) 0.55f else 0.18f)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = alpha)),
            )
        }

        if (isOffline && hasCover) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.insetBg.copy(alpha = if (colors.isDark) 0.28f else 0.22f)),
            )
        }
    }
}

/**
 * Calm matte placeholder matching Noteelus's theme surface (zero gradient, zero metallic sheen,
 * zero monogram, zero repeated text).
 */
@Composable
internal fun NeutralMattePlaceholder(largeIcon: Boolean = true) {
    val colors = Notee.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(comicPlaceholderSurface(colors.isDark)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = ComicOpenBookIcon,
            contentDescription = null,
            tint = colors.textHint.copy(alpha = if (colors.isDark) 0.72f else 0.80f),
            modifier = Modifier.size(if (largeIcon) 38.dp else 22.dp),
        )
    }
}
