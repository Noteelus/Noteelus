package com.melanoxy.noteelus.feature.pane.items.noteeAttachment

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cloud
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Download
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ExternalLink
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Maximize
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.resources.comic_streaming_range
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.designsystem.utils.driveSizeText
import com.melanoxy.noteelus.core.platform.ComicBookInfo
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_open_external
import com.melanoxy.noteelus.core.resources.comic_progress_page
import com.melanoxy.noteelus.core.resources.comic_read_badge
import com.melanoxy.noteelus.core.resources.composition_large_fullscreen
import com.melanoxy.noteelus.core.resources.composition_pdf_pages
import com.melanoxy.noteelus.core.resources.note_details_action_save_copy
import com.melanoxy.noteelus.feature.comic.ComicBookIcon
import com.melanoxy.noteelus.feature.pane.LocalPaneSelection
import com.melanoxy.noteelus.feature.pane.LocalPictureLoads
import com.melanoxy.noteelus.feature.pane.items.noteePictureCollage.PictureLoad
import com.melanoxy.noteelus.feature.pane.suppressPaneBlockClick
import com.melanoxy.noteelus.feature.shell.drive.AttachmentShareIconButton
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val COMIC_CARD_CORNER = 12.dp
private val COMIC_THUMB_WIDTH = 72.dp
private val COMIC_THUMB_CORNER = 6.dp
private const val DEFAULT_COMIC_ASPECT_RATIO = 0.72f

@Composable
internal fun NoteeComicCard(
    file: NoteeAttachedFile,
    uiState: NoteeAttachmentUiState,
    isOnlineOnly: Boolean = false,
    onOpenReader: (() -> Unit)? = null,
    onOpenFullScreen: (() -> Unit)? = null,
) {
    val colors = Notee.colors
    val forExport = LocalPictureLoads.current != null
    val density = LocalDensity.current
    val previewWidthPx = remember(density.density) { with(density) { 240.dp.roundToPx() } }

    var comicInfo by remember(file.playbackKey, file.path) { mutableStateOf<ComicBookInfo?>(null) }
    var coverImage by remember(file.playbackKey, file.path) { mutableStateOf<ComicPageImage?>(null) }
    var onlinePosterPath by remember(file.playbackKey, file.path, isOnlineOnly) { mutableStateOf<String?>(null) }
    var isLoadingPreview by remember(file.playbackKey, file.path, uiState.viewsComicItself, isOnlineOnly) {
        mutableStateOf(uiState.viewsComicItself && (file.path.isNotEmpty() || isOnlineOnly))
    }

    LaunchedEffect(file.playbackKey, file.path, uiState.viewsComicItself, previewWidthPx, isOnlineOnly) {
        if (!uiState.viewsComicItself) {
            isLoadingPreview = false
            return@LaunchedEffect
        }
        isLoadingPreview = true
        try {
            if (isOnlineOnly && file.path.isEmpty()) {
                onlinePosterPath = uiState.onlinePosterPathOf?.invoke(file)
            } else if (file.path.isNotEmpty()) {
                comicInfo = uiState.comicInfoOf(file)
                coverImage = uiState.comicCoverOf(file, previewWidthPx)
            }
        } finally {
            isLoadingPreview = false
        }
    }
    PictureLoad(isLoading = isLoadingPreview)

    val progress = uiState.comicProgressOf(file)
    val aspectRatio = (
        coverImage?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width / it.height.toFloat() }
            ?: comicInfo?.firstPageAspectRatio
            ?: DEFAULT_COMIC_ASPECT_RATIO
        ).coerceIn(0.60f, 1.40f)

    val totalPages = comicInfo?.pageCount?.takeIf { it > 0 } ?: progress?.pageCount?.takeIf { it > 0 }
    val pageCountText = totalPages?.let { count ->
        pluralStringResource(Res.plurals.composition_pdf_pages, count, count)
    }
    val sizeText = file.sizeBytes?.let { driveSizeText(it) }
    val progressText = if (progress != null && !progress.isRead && progress.currentPage > 0 && totalPages != null && totalPages > 0) {
        stringResource(Res.string.comic_progress_page, (progress.currentPage + 1).coerceAtMost(totalPages), totalPages)
    } else null

    val format = ComicFormat.fromFileName(file.name)
    val streamHint = if (isOnlineOnly && (format == ComicFormat.CBZ || format == ComicFormat.CBT)) {
        stringResource(Res.string.comic_streaming_range)
    } else null
    val detailsText = listOfNotNull(pageCountText, sizeText, streamHint).joinToString(" · ")
    val metadataSubtitle = comicInfo?.metadata?.displaySubtitle

    val primaryOpen: () -> Unit = {
        when {
            onOpenReader != null && uiState.viewsComicItself -> onOpenReader()
            uiState.onOpenComicReader != null && uiState.viewsComicItself -> uiState.onOpenComicReader.invoke(file, false)
            else -> uiState.onOpen(file)
        }
    }

    val extStyle = attachmentExtensionStyleOf(file.name)
    val chrome = attachmentCardChrome(colors, extStyle)
    val comicAccent = chrome.accent ?: colors.accent
    val thumbShape = RoundedCornerShape(COMIC_THUMB_CORNER)
    var isEditingName by remember(file.playbackKey) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val paneSelection = LocalPaneSelection.current
    val readBadgeColor = if (colors.isDark) Color(0xFF55C484) else Color(0xFF1E7E4B)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .attachmentCardSurface(chrome, cornerRadius = COMIC_CARD_CORNER)
            .then(
                when {
                    forExport -> Modifier
                    isEditingName -> Modifier
                        .suppressPaneBlockClick(paneSelection)
                        .pointerInput(focusManager) {
                            detectTapGestures { focusManager.clearFocus() }
                        }
                    else -> Modifier
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button, onClick = primaryOpen)
                }
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Cover thumbnail with subtle comic-book spine sheen & bottom progress bar
        val thumbBg = if (coverImage != null || !colors.isDark) Color(0xFF1B1D24) else colors.cardBg
        Box(
            modifier = Modifier
                .width(COMIC_THUMB_WIDTH)
                .aspectRatio(aspectRatio)
                .shadow(
                    elevation = if (colors.isDark) 4.dp else 3.dp,
                    shape = thumbShape,
                    ambientColor = Color.Black.copy(alpha = 0.28f),
                    spotColor = Color.Black.copy(alpha = 0.28f),
                )
                .clip(thumbShape)
                .background(thumbBg)
                .border(1.dp, colors.cardBorder, thumbShape),
            contentAlignment = Alignment.Center,
        ) {
            val rendered = coverImage
            val poster = onlinePosterPath
            when {
                rendered != null -> Image(
                    bitmap = rendered.picture,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                poster != null -> AsyncImage(
                    model = poster,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                else -> Icon(
                    imageVector = ComicBookIcon,
                    contentDescription = null,
                    tint = comicAccent,
                    modifier = Modifier.size(28.dp),
                )
            }
            if (isOnlineOnly) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.7f))
                        .padding(3.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Cloud,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(10.dp),
                    )
                }
            }
            // Subtle book spine shadow on left edge
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(5.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.34f),
                                Color.White.copy(alpha = 0.16f),
                                Color.Transparent,
                            )
                        )
                    )
            )
            // Reading progress bar along bottom edge of cover
            val fraction = progress?.progressFraction ?: 0f
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.Black.copy(alpha = 0.45f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fraction)
                            .background(if (progress?.isRead == true) readBadgeColor else colors.accent),
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            NoteeAttachmentEditableName(
                file = file,
                onRename = uiState.onRenameCaption,
                modifier = Modifier.fillMaxWidth(),
                maxLines = 2,
                style = NoteeStyle().copy(fontWeight = FontWeight.Medium),
                showExtension = true,
                onEditingChange = { isEditingName = it },
            )
            if (!metadataSubtitle.isNullOrEmpty()) {
                Text(
                    text = metadataSubtitle,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AttachmentExtensionBadge(
                    label = extStyle.badgeLabel.ifEmpty { "CBZ" },
                    accent = chrome.accent,
                )
                if (progress?.isRead == true) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(readBadgeColor.copy(alpha = if (colors.isDark) 0.18f else 0.12f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.comic_read_badge),
                            color = readBadgeColor,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, lineHeight = 13.sp),
                        )
                    }
                }
                if (detailsText.isNotEmpty()) {
                    Text(
                        text = detailsText,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal),
                    )
                }
                if (progressText != null) {
                    Text(
                        text = "· $progressText",
                        color = colors.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Medium),
                    )
                }
            }
        }

        if (!forExport) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                NoteeIconButton(
                    icon = ActionbarIconPack.ExternalLink,
                    onClick = { uiState.onOpen(file) },
                    tooltip = Res.string.comic_open_external,
                    size = 28.dp,
                    iconSize = 15.dp,
                    tint = colors.textMuted,
                )
                AttachmentShareIconButton(
                    lanPeers = uiState.lanPeers,
                    onSystemShare = uiState.onShareSystem?.let { share -> { share(file) } },
                    onEmail = uiState.onEmailAttachment?.let { email -> { email(file) } },
                    onSendLanPeer = uiState.onSendToLanPeer?.let { send -> { peer -> send(file, peer) } },
                    onShareByLink = uiState.onShareByLink?.let { share -> { share(file) } },
                    tint = colors.textMuted,
                    size = 28.dp,
                )
                if (uiState.onSaveCopy != null) {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Download,
                        onClick = { uiState.onSaveCopy.invoke(file) },
                        tooltip = Res.string.note_details_action_save_copy,
                        size = 28.dp,
                        iconSize = 15.dp,
                        tint = colors.textMuted,
                    )
                }
                val openFs = onOpenFullScreen ?: uiState.onOpenComicReader?.let { open -> { open(file, true) } }
                if (openFs != null && uiState.viewsComicItself) {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Maximize,
                        onClick = openFs,
                        tooltip = Res.string.composition_large_fullscreen,
                        size = 28.dp,
                        iconSize = 15.dp,
                        tint = colors.icon,
                    )
                }
            }
        }
    }
}
