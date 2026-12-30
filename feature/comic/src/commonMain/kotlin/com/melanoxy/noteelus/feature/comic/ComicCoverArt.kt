package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.platform.ComicPageImage
import kotlin.math.abs

private val EDITORIAL_PALETTES = listOf(
    Pair(Color(0xFF28224A), Color(0xFF4B3782)), // Indigo / Plum
    Pair(Color(0xFF1A3A32), Color(0xFF2D6050)), // Forest
    Pair(Color(0xFF4A2226), Color(0xFF7D3A34)), // Terracotta
    Pair(Color(0xFF1D3140), Color(0xFF2F5368)), // Slate / Teal
    Pair(Color(0xFF3E2D1E), Color(0xFF6B4C2C)), // Ochre / Espresso
    Pair(Color(0xFF1C2747), Color(0xFF2E4374)), // Navy
)

/**
 * Smart comic cover box:
 * - Portrait images fill the `2:3` frame cleanly (`ContentScale.Crop`).
 * - Landscape images use ambient blurred backdrop + uncropped `ContentScale.Fit` foreground so
 *   banners like Pepper & Carrot are never zoomed into a few letters.
 * - Missing/cloud covers render a refined typographic editorial cloth cover with a deterministic
 *   gradient palette, hairline frame, serif monogram, clean title, and format pill.
 */
@Composable
internal fun ComicCoverArtBox(
    item: ComicLibraryItem,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    widthPx: Int,
    modifier: Modifier = Modifier,
    showFallbackTitle: Boolean = true,
    cornerRadius: Dp = 12.dp,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(cornerRadius)
    var renderedCover by remember(item.uniqueKey, item.path, item.coverPosterPath) { mutableStateOf<ComicPageImage?>(null) }
    var isLandscapePoster by remember(item.coverPosterPath) { mutableStateOf(false) }

    LaunchedEffect(item.uniqueKey, item.path, item.coverPosterPath) {
        if (item.coverPosterPath == null && item.path.isNotEmpty()) {
            renderedCover = loadCover(item, widthPx)
        }
    }

    Box(
        modifier = modifier
            .shadow(if (colors.isDark) 4.dp else 2.dp, shape)
            .clip(shape)
            .background(if (colors.isDark) Color(0xFF1F222C) else Color(0xFF282D3A))
            .border(1.dp, colors.cardBorder.copy(alpha = 0.65f), shape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            item.coverPosterPath != null -> {
                if (isLandscapePoster) {
                    AsyncImage(
                        model = item.coverPosterPath,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().blur(20.dp),
                    )
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.20f)))
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val framedShape = RoundedCornerShape(6.dp)
                        AsyncImage(
                            model = item.coverPosterPath,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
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
                        onSuccess = { state ->
                            val size = state.painter.intrinsicSize
                            if (size.width > 0f && size.height > 0f && size.width > size.height * 1.08f) {
                                isLandscapePoster = true
                            }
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
                        modifier = Modifier.fillMaxSize().blur(20.dp),
                    )
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.20f)))
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val framedShape = RoundedCornerShape(6.dp)
                        Image(
                            bitmap = img.picture,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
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
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            else -> {
                EditorialFallbackCover(
                    title = cleanComicDisplayTitle(item.effectiveTitle),
                    formatLabel = if (item.effectiveManga) "MANGA · ${item.format.badgeLabel}" else item.format.badgeLabel,
                    showTitle = showFallbackTitle,
                )
            }
        }

        // Subtle left comic book spine sheen
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(5.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.36f),
                            Color.White.copy(alpha = 0.16f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
    }
}

@Composable
internal fun EditorialFallbackCover(
    title: String,
    formatLabel: String,
    showTitle: Boolean,
) {
    val palette = EDITORIAL_PALETTES[abs(title.lowercase().hashCode()) % EDITORIAL_PALETTES.size]
    val monogram = title.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "B"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(palette.first, palette.second))),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (showTitle) 7.dp else 4.dp)
                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(4.dp))
                .padding(horizontal = if (showTitle) 8.dp else 2.dp, vertical = if (showTitle) 10.dp else 4.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (showTitle) Arrangement.SpaceBetween else Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(if (showTitle) 40.dp else 26.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = monogram,
                        color = Color.White.copy(alpha = 0.92f),
                        style = NoteeStyle().copy(
                            fontSize = if (showTitle) 22.sp else 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                }

                if (showTitle) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.38f)),
                        )
                        Text(
                            text = title,
                            color = Color.White.copy(alpha = 0.94f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            style = NoteeStyle().copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Serif,
                                lineHeight = 14.sp,
                            ),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = formatLabel,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                        )
                    }
                }
            }
        }
    }
}
