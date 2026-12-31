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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.melanoxy.noteelus.core.platform.PdfDocumentInfo
import com.melanoxy.noteelus.core.platform.PdfPageImage
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.feature.shell.drive.AttachmentShareIconButton
import com.melanoxy.noteelus.feature.pane.items.noteePictureCollage.PictureLoad
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ExternalLink
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Download
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Maximize
import com.melanoxy.noteelus.feature.pane.LocalPaneSelection
import com.melanoxy.noteelus.feature.pane.LocalPictureLoads
import com.melanoxy.noteelus.feature.pane.suppressPaneBlockClick
import com.melanoxy.noteelus.core.designsystem.utils.driveSizeText
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_add_to_library
import com.melanoxy.noteelus.core.resources.comic_open_reader
import com.melanoxy.noteelus.core.resources.comic_remove_from_library
import com.melanoxy.noteelus.core.resources.composition_large_fullscreen
import com.melanoxy.noteelus.core.resources.composition_pdf_open_external
import com.melanoxy.noteelus.core.resources.composition_pdf_pages
import com.melanoxy.noteelus.core.resources.note_details_action_save_copy
import com.melanoxy.noteelus.feature.comic.ComicBookIcon
import org.jetbrains.compose.resources.pluralStringResource

private val PDF_CARD_CORNER = 12.dp
private val PDF_THUMB_WIDTH = 76.dp
private val PDF_THUMB_CORNER = 6.dp
private const val DEFAULT_PDF_ASPECT_RATIO = 0.73f

@Composable
internal fun NoteePdfCard(
    file: NoteeAttachedFile,
    uiState: NoteeAttachmentUiState,
    onOpenViewer: (() -> Unit)? = null,
    onOpenFullScreen: (() -> Unit)? = null,
    onOpenAsComic: (() -> Unit)? = null,
) {
    val colors = Notee.colors
    val forExport = LocalPictureLoads.current != null
    val density = LocalDensity.current
    val previewWidthPx = remember(density.density) { with(density) { 240.dp.roundToPx() } }

    var pdfInfo by remember(file.playbackKey, file.path) { mutableStateOf<PdfDocumentInfo?>(null) }
    var firstPage by remember(file.playbackKey, file.path) { mutableStateOf<PdfPageImage?>(null) }
    var isLoadingPreview by remember(file.playbackKey, file.path, uiState.viewsPdfItself) {
        mutableStateOf(uiState.viewsPdfItself && file.path.isNotEmpty())
    }

    LaunchedEffect(file.playbackKey, file.path, uiState.viewsPdfItself, previewWidthPx) {
        if (!uiState.viewsPdfItself || file.path.isEmpty()) {
            isLoadingPreview = false
            return@LaunchedEffect
        }
        isLoadingPreview = true
        try {
            pdfInfo = uiState.pdfInfoOf(file)
            firstPage = uiState.pdfPageOf(file, 0, previewWidthPx)
        } finally {
            isLoadingPreview = false
        }
    }
    PictureLoad(isLoading = isLoadingPreview)

    val aspectRatio = (
        firstPage?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width / it.height.toFloat() }
            ?: pdfInfo?.firstPageAspectRatio
            ?: DEFAULT_PDF_ASPECT_RATIO
        ).coerceIn(0.62f, 1.45f)

    val pageCountText = pdfInfo?.pageCount?.takeIf { it > 0 }?.let { count ->
        pluralStringResource(Res.plurals.composition_pdf_pages, count, count)
    }
    val sizeText = file.sizeBytes?.let { driveSizeText(it) }
    val detailsText = listOfNotNull(pageCountText, sizeText).joinToString(" · ")

    val primaryOpen: () -> Unit = {
        if (onOpenViewer != null && uiState.viewsPdfItself) {
            onOpenViewer()
        } else {
            uiState.onOpen(file)
        }
    }

    val extStyle = attachmentExtensionStyleOf(file.name)
    val chrome = attachmentCardChrome(colors, extStyle)
    val pdfAccent = chrome.accent ?: colors.accent
    val thumbShape = RoundedCornerShape(PDF_THUMB_CORNER)
    var isEditingName by remember(file.playbackKey) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val paneSelection = LocalPaneSelection.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .attachmentCardSurface(chrome, cornerRadius = PDF_CARD_CORNER)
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
        val thumbBg = if (firstPage != null || !colors.isDark) Color.White else colors.cardBg
        val thumbBorder = colors.cardBorder
        Box(
            modifier = Modifier
                .width(PDF_THUMB_WIDTH)
                .aspectRatio(aspectRatio)
                .then(
                    if (!colors.isDark) {
                        Modifier.shadow(
                            elevation = 2.dp,
                            shape = thumbShape,
                            ambientColor = Color.Black.copy(alpha = 0.2f),
                            spotColor = Color.Black.copy(alpha = 0.2f),
                        )
                    } else Modifier
                )
                .clip(thumbShape)
                .background(thumbBg)
                .border(1.dp, thumbBorder, thumbShape),
            contentAlignment = Alignment.Center,
        ) {
            val rendered = firstPage
            if (rendered != null) {
                Image(
                    bitmap = rendered.picture,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    imageVector = ActionbarIconPack.FileTypePdf,
                    contentDescription = null,
                    tint = pdfAccent,
                    modifier = Modifier.size(28.dp),
                )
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
                onClick = if (forExport) null else primaryOpen,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AttachmentExtensionBadge(
                    label = extStyle.badgeLabel.ifEmpty { "PDF" },
                    accent = chrome.accent,
                )
                if (detailsText.isNotEmpty()) {
                    Text(
                        text = detailsText,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal),
                    )
                }
            }
        }

        if (!forExport) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val openComicAction = onOpenAsComic ?: uiState.onOpenComicReader?.let { open -> { open(file, false) } }
                if (uiState.viewsComicItself && openComicAction != null) {
                    NoteeIconButton(
                        icon = ComicBookIcon,
                        onClick = openComicAction,
                        tooltip = Res.string.comic_open_reader,
                        size = 28.dp,
                        iconSize = 15.dp,
                        tint = if (colors.isDark) Color(0xFF818CF8) else Color(0xFF4338CA),
                    )
                }
                val toggleComicLibrary = uiState.onTogglePdfInComicLibrary
                if (toggleComicLibrary != null) {
                    val isInComicLib = uiState.comicProgressOf(file)?.isComicPdf == true
                    NoteeIconButton(
                        icon = if (isInComicLib) ActionbarIconPack.BookmarkFilled else ActionbarIconPack.Bookmark,
                        onClick = { toggleComicLibrary(file) },
                        tooltip = if (isInComicLib) Res.string.comic_remove_from_library else Res.string.comic_add_to_library,
                        size = 28.dp,
                        iconSize = 15.dp,
                        tint = if (isInComicLib) (if (colors.isDark) Color(0xFF818CF8) else Color(0xFF4338CA)) else colors.textMuted,
                    )
                }
                NoteeIconButton(
                    icon = ActionbarIconPack.ExternalLink,
                    onClick = { uiState.onOpen(file) },
                    tooltip = Res.string.composition_pdf_open_external,
                    size = 28.dp,
                    iconSize = 15.dp,
                    tint = colors.textMuted,
                )
                if (!forExport) {
                    AttachmentShareIconButton(
                        lanPeers = uiState.lanPeers,
                        onSystemShare = uiState.onShareSystem?.let { share -> { share(file) } },
                        onEmail = uiState.onEmailAttachment?.let { email -> { email(file) } },
                        onSendLanPeer = uiState.onSendToLanPeer?.let { send -> { peer -> send(file, peer) } },
                        onShareByLink = uiState.onShareByLink?.let { share -> { share(file) } },
                        tint = colors.textMuted,
                        size = 28.dp,
                    )
                }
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
                if (onOpenFullScreen != null && uiState.viewsPdfItself) {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Maximize,
                        onClick = onOpenFullScreen,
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
