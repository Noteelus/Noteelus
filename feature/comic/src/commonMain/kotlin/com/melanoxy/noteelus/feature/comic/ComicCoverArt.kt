package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Scale
import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.platform.blurComicImageBitmap
import com.melanoxy.noteelus.core.platform.decodeComicImageBitmap
import com.melanoxy.noteelus.core.platform.platformFileSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath
import kotlin.math.roundToInt

internal val LocalComicCoverMemoryCache = compositionLocalOf<ComicCoverMemoryCache?> { null }

private val OFFLINE_COLOR_FILTER = ColorFilter.colorMatrix(
    ColorMatrix().apply { setToSaturation(0.32f) },
)

private fun isLocalFilePath(path: String): Boolean =
    path.isNotBlank() &&
        !path.startsWith("http://") &&
        !path.startsWith("https://") &&
        !path.startsWith("content://") &&
        !path.startsWith("file://")

/**
 * Opaque matte placeholder surface so stacked/staggered covers never alpha-blend over dark
 * cavities or other covers underneath.
 */
internal fun comicPlaceholderSurface(isDark: Boolean): Color =
    if (isDark) Color(0xFF262932) else Color(0xFFE9ECF1)

internal fun shouldTriggerComicCoverLoad(item: ComicLibraryItem): Boolean =
    item.coverPosterPath == null &&
        (item.path.isNotEmpty() || (item.isExternal && !item.isOfflineUnavailable))

private suspend fun loadCoverDeduped(
    item: ComicLibraryItem,
    widthPx: Int,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    coverCache: ComicCoverMemoryCache?,
): ComicPageImage? {
    if (coverCache == null) return loadCover(item, widthPx)
    coverCache.getIfSufficient(item.storedName, widthPx, item.coverPosterPath)?.let { return it }
    // External items (e.g. ComicLanLibraryManager.fetchAndDecodeCover) already deduplicate through
    // coverCache.getOrLoadCoverWithSourcePath; calling it again for the same key would self-await.
    if (item.isExternal) {
        val loaded = loadCover(item, widthPx)
        if (loaded != null &&
            (item.coverPosterPath != null ||
                coverCache.getIfSufficient(item.storedName, widthPx, item.coverPosterPath) == null)
        ) {
            coverCache.putCover(item.storedName, loaded, widthPx, item.coverPosterPath)
        }
        return loaded
    }
    return coverCache.getOrLoadCover(
        storedName = item.storedName,
        requestedWidthPx = widthPx,
        sourcePath = item.coverPosterPath,
    ) { decodeW ->
        loadCover(item, decodeW)
    }
}

/**
 * Pre-blurred ambient cover wash backed by [ComicCoverMemoryCache] + [blurComicImageBitmap].
 * Avoids live per-frame Gaussian blur shaders on Skia/Metal while falling back cleanly to
 * `Modifier.blur(blurRadius)` on platforms where [blurComicImageBitmap] returns `null`.
 */
@Composable
internal fun ComicBlurredCoverBackdrop(
    item: ComicLibraryItem,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    blurRadius: Dp,
    targetAspect: Float = 0f,
    alpha: Float = 1f,
    widthPx: Int = 180,
    targetDisplayWidthPx: Float = 0f,
    isOffline: Boolean = false,
    knownBitmap: ImageBitmap? = null,
    modifier: Modifier = Modifier,
    coverCache: ComicCoverMemoryCache? = LocalComicCoverMemoryCache.current,
) {
    val colorFilter = if (isOffline) OFFLINE_COLOR_FILTER else null
    val density = LocalDensity.current
    val radiusPx = with(density) { blurRadius.toPx() }
    val radiusKey = ComicCoverMemoryCache.blurRadiusKey(radiusPx)

    BoxWithConstraints(modifier = modifier) {
        val measuredWidthPx = if (constraints.hasBoundedWidth && constraints.maxWidth > 0) {
            constraints.maxWidth.toFloat()
        } else {
            0f
        }
        val effectiveDisplayWidthPx = when {
            targetDisplayWidthPx > 0f -> targetDisplayWidthPx
            measuredWidthPx > 0f -> (((measuredWidthPx.roundToInt() + 63) / 64) * 64).toFloat()
            else -> 0f
        }
        val effectiveAspect = if (
            targetAspect <= 0f &&
            constraints.hasBoundedWidth &&
            constraints.hasBoundedHeight &&
            constraints.maxWidth > 0 &&
            constraints.maxHeight > 0
        ) {
            constraints.maxWidth.toFloat() / constraints.maxHeight.toFloat()
        } else {
            targetAspect
        }
        val widthBucket = if (effectiveDisplayWidthPx > 0f) {
            (effectiveDisplayWidthPx.roundToInt() + 63) / 64
        } else {
            0
        }
        val cacheRadiusKey = radiusKey * 1024 + (widthBucket and 1023)
        val aspectKey = ComicCoverMemoryCache.blurAspectKey(effectiveAspect)

        val syncWash = remember(
            item.storedName,
            item.coverPosterPath,
            cacheRadiusKey,
            aspectKey,
            knownBitmap,
            coverCache,
        ) {
            coverCache?.getBlurredWash(item.storedName, cacheRadiusKey, aspectKey, item.coverPosterPath)?.let {
                return@remember it
            }
            if (knownBitmap != null) {
                val blurred = blurComicImageBitmap(
                    bitmap = knownBitmap,
                    radiusPx = radiusPx,
                    targetAspect = effectiveAspect,
                    targetDisplayWidthPx = effectiveDisplayWidthPx,
                )
                if (blurred != null) {
                    coverCache?.putBlurredWash(item.storedName, cacheRadiusKey, aspectKey, item.coverPosterPath, blurred)
                    return@remember blurred
                }
            }
            null
        }

        var asyncWash by remember(item.storedName, item.coverPosterPath, cacheRadiusKey, aspectKey, coverCache) {
            mutableStateOf<ImageBitmap?>(null)
        }
        var fallbackBitmap by remember(item.storedName, item.coverPosterPath, cacheRadiusKey, aspectKey) {
            mutableStateOf<ImageBitmap?>(null)
        }

        val effectiveWash = syncWash ?: asyncWash

        LaunchedEffect(
            item.uniqueKey,
            item.path,
            item.coverPosterPath,
            item.isOfflineUnavailable,
            cacheRadiusKey,
            aspectKey,
            widthPx,
            effectiveDisplayWidthPx,
            knownBitmap,
            coverCache,
        ) {
            if (syncWash != null) return@LaunchedEffect
            coverCache?.getBlurredWash(item.storedName, cacheRadiusKey, aspectKey, item.coverPosterPath)?.let {
                asyncWash = it
                return@LaunchedEffect
            }

            val srcBitmap: ImageBitmap? = knownBitmap
                ?: coverCache?.getIfSufficient(item.storedName, widthPx, item.coverPosterPath)?.picture
                ?: run {
                    val posterPath = item.coverPosterPath
                    if (posterPath != null && isLocalFilePath(posterPath)) {
                        val loader: suspend (Int) -> Pair<ComicPageImage, String?>? = { reqW ->
                            withContext(IoDispatcher) {
                                val bytes = runCatching {
                                    platformFileSystem.read(posterPath.toPath()) { readByteArray() }
                                }.getOrNull() ?: return@withContext null
                                val img = decodeComicImageBitmap(bytes, reqW) ?: return@withContext null
                                img to posterPath
                            }
                        }
                        if (coverCache != null) {
                            coverCache.getOrLoadCoverWithSourcePath(
                                storedName = item.storedName,
                                requestedWidthPx = widthPx,
                                sourcePath = posterPath,
                                loader = loader,
                            )?.picture
                        } else {
                            loader(widthPx)?.first?.picture
                        }
                    } else if (shouldTriggerComicCoverLoad(item)) {
                        loadCoverDeduped(item, widthPx, loadCover, coverCache)?.picture
                    } else {
                        null
                    }
                }

            if (srcBitmap != null) {
                val blurred = withContext(Dispatchers.Default) {
                    blurComicImageBitmap(
                        bitmap = srcBitmap,
                        radiusPx = radiusPx,
                        targetAspect = effectiveAspect,
                        targetDisplayWidthPx = effectiveDisplayWidthPx,
                    )
                }
                if (blurred != null) {
                    coverCache?.putBlurredWash(item.storedName, cacheRadiusKey, aspectKey, item.coverPosterPath, blurred)
                    asyncWash = blurred
                } else {
                    fallbackBitmap = srcBitmap
                }
            }
        }

        when {
            effectiveWash != null -> {
                Image(
                    bitmap = effectiveWash,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = colorFilter,
                    alpha = alpha,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            fallbackBitmap != null -> {
                Image(
                    bitmap = fallbackBitmap!!,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = colorFilter,
                    alpha = alpha,
                    modifier = Modifier.fillMaxSize().blur(blurRadius),
                )
            }
            item.coverPosterPath != null -> {
                val context = LocalPlatformContext.current
                val reqW = widthPx.coerceAtLeast(1)
                val reqH = (reqW * 1.5f).toInt().coerceAtLeast(1)
                val request = remember(context, item.coverPosterPath, reqW, reqH) {
                    ImageRequest.Builder(context)
                        .data(item.coverPosterPath)
                        .size(reqW, reqH)
                        .scale(Scale.FIT)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = colorFilter,
                    alpha = alpha,
                    modifier = Modifier.fillMaxSize().blur(blurRadius),
                )
            }
        }
    }
}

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
    coverCache: ComicCoverMemoryCache? = LocalComicCoverMemoryCache.current,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(cornerRadius)
    val offlineFilter = if (isOffline) OFFLINE_COLOR_FILTER else null
    val cachedCover = remember(item.storedName, widthPx, item.coverPosterPath, coverCache) {
        coverCache?.getIfSufficient(item.storedName, widthPx, item.coverPosterPath)
    }
    var renderedCover by remember(item.uniqueKey, item.path, item.coverPosterPath) {
        mutableStateOf<ComicPageImage?>(null)
    }
    var isLandscapePoster by remember(item.coverPosterPath) { mutableStateOf(false) }

    val activeCover = cachedCover ?: renderedCover

    if (activeCover == null && shouldTriggerComicCoverLoad(item)) {
        LaunchedEffect(
            item.uniqueKey,
            item.path,
            item.coverPosterPath,
            item.isOfflineUnavailable,
            widthPx,
            coverCache,
        ) {
            renderedCover = loadCoverDeduped(item, widthPx, loadCover, coverCache)
        }
    }

    val hasCover = item.coverPosterPath != null || activeCover != null

    val placeholderBg = comicPlaceholderSurface(colors.isDark)

    Box(
        modifier = modifier
            .clip(shape)
            .background(placeholderBg)
            .border(1.dp, colors.cardBorder.copy(alpha = if (hasCover) 0.72f else 0.85f), shape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            activeCover != null -> {
                val isLandscape = activeCover.width > activeCover.height * 1.08f
                if (isLandscape) {
                    ComicBlurredCoverBackdrop(
                        item = item,
                        loadCover = loadCover,
                        blurRadius = 20.dp,
                        targetAspect = 2f / 3f,
                        widthPx = widthPx.coerceAtMost(180),
                        isOffline = isOffline,
                        knownBitmap = activeCover.picture,
                        coverCache = coverCache,
                        modifier = Modifier.fillMaxSize(),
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
                            bitmap = activeCover.picture,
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
                        bitmap = activeCover.picture,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = offlineFilter,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            item.coverPosterPath != null -> {
                val context = LocalPlatformContext.current
                val reqW = widthPx.coerceAtLeast(1)
                val reqH = (reqW * 1.5f).toInt().coerceAtLeast(1)
                val request = remember(context, item.coverPosterPath, reqW, reqH) {
                    ImageRequest.Builder(context)
                        .data(item.coverPosterPath)
                        .size(reqW, reqH)
                        .scale(Scale.FIT)
                        .build()
                }
                if (isLandscapePoster) {
                    ComicBlurredCoverBackdrop(
                        item = item,
                        loadCover = loadCover,
                        blurRadius = 20.dp,
                        targetAspect = 2f / 3f,
                        widthPx = widthPx.coerceAtMost(180),
                        isOffline = isOffline,
                        coverCache = coverCache,
                        modifier = Modifier.fillMaxSize(),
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
                            model = request,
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
                        model = request,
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
            else -> {
                NeutralMattePlaceholder(largeIcon = showFallbackTitle)
            }
        }

        if (hasCover && showPaperBevel) {
            val isDark = colors.isDark
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val topH = 14.dp.toPx().coerceAtMost(size.height)
                        val sideW = 3.dp.toPx().coerceAtMost(size.width)
                        val topBrush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.11f else 0.18f),
                                Color.Transparent,
                            ),
                            startY = 0f,
                            endY = topH,
                        )
                        val leftBrush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.08f else 0.14f),
                                Color.Transparent,
                            ),
                            startX = 0f,
                            endX = sideW,
                        )
                        val rightStart = (size.width - sideW).coerceAtLeast(0f)
                        val rightBrush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = if (isDark) 0.26f else 0.14f),
                            ),
                            startX = rightStart,
                            endX = size.width,
                        )
                        onDrawBehind {
                            drawRect(brush = topBrush, topLeft = Offset.Zero, size = Size(size.width, topH))
                            drawRect(brush = leftBrush, topLeft = Offset.Zero, size = Size(sideW, size.height))
                            drawRect(brush = rightBrush, topLeft = Offset(rightStart, 0f), size = Size(sideW, size.height))
                        }
                    },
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
