package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWebClip

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.services.isWebUrl
import com.melanoxy.noteelus.notee.NoteeWebClipMeta
import com.melanoxy.noteelus.notee.NoteeWebClipMode
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.webclip_mode_article
import noteelus.composeapp.generated.resources.webclip_mode_bookmark
import noteelus.composeapp.generated.resources.webclip_mode_easel
import noteelus.composeapp.generated.resources.webclip_open_url
import noteelus.composeapp.generated.resources.webclip_refresh
import noteelus.composeapp.generated.resources.webclip_refreshing
import noteelus.composeapp.generated.resources.webclip_updated_at
import org.jetbrains.compose.resources.stringResource

data class NoteeWebClipUiState(
    val meta: NoteeWebClipMeta,
    val isRefreshing: Boolean = false,
    val canRefresh: Boolean = false,
    val refreshError: String? = null,
    val onRefresh: (() -> Unit)? = null,
)

@Composable
fun NoteeWebClipCard(
    modifier: Modifier = Modifier,
    uiState: NoteeWebClipUiState,
    content: @Composable () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val meta = uiState.meta
    val shape = RoundedCornerShape(CornerShapeInSize)
    val openLabel = stringResource(Res.string.webclip_open_url)
    val refreshLabel = stringResource(
        if (uiState.isRefreshing) Res.string.webclip_refreshing else Res.string.webclip_refresh
    )
    val modeLabel = stringResource(
        when (meta.mode) {
            NoteeWebClipMode.EASEL -> Res.string.webclip_mode_easel
            NoteeWebClipMode.BOOKMARK -> Res.string.webclip_mode_bookmark
            NoteeWebClipMode.ARTICLE -> Res.string.webclip_mode_article
        }
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, Notee.colors.borderSoft, shape)
            .background(Notee.colors.insetBgSoft),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Notee.colors.insetBg)
                .padding(horizontal = MediumPadding, vertical = SmallPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SmallPadding),
        ) {
            Icon(
                imageVector = if (meta.mode == NoteeWebClipMode.BOOKMARK) ActionbarIconPack.Bookmark else ActionbarIconPack.FileDescription,
                contentDescription = null,
                tint = Notee.colors.accent,
                modifier = Modifier.size(SmallIconSize),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = meta.title.ifBlank { meta.domain ?: meta.url },
                    style = NoteeStyle().copy(fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = modeLabel,
                        style = EditorStyle().copy(fontSize = SmallTextSize, color = Notee.colors.accent),
                        maxLines = 1,
                    )
                    meta.domain?.takeIf { it.isNotBlank() }?.let { domain ->
                        Text(
                            text = "· $domain",
                            style = EditorStyle().copy(fontSize = SmallTextSize, color = Notee.colors.textFaded),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (uiState.canRefresh && uiState.onRefresh != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(
                            enabled = !uiState.isRefreshing,
                            role = Role.Button,
                            onClick = uiState.onRefresh,
                        )
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { contentDescription = refreshLabel }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (uiState.isRefreshing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 1.5.dp,
                                color = Notee.colors.accent,
                            )
                            Text(
                                text = refreshLabel,
                                style = EditorStyle().copy(fontSize = SmallTextSize, color = Notee.colors.textFaded),
                            )
                        }
                    } else {
                        Text(
                            text = "↻ $refreshLabel",
                            style = EditorStyle().copy(fontSize = SmallTextSize, color = Notee.colors.text),
                        )
                    }
                }
            }

            if (isWebUrl(meta.url)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(role = Role.Button) {
                            runCatching { uriHandler.openUri(meta.url) }
                        }
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { contentDescription = openLabel }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.FileSymlink,
                        contentDescription = null,
                        tint = Notee.colors.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = openLabel,
                        style = EditorStyle().copy(fontSize = SmallTextSize, color = Notee.colors.accent),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MediumPadding),
            verticalArrangement = Arrangement.spacedBy(SmallPadding),
        ) {
            meta.excerpt?.takeIf { it.isNotBlank() && meta.mode != NoteeWebClipMode.ARTICLE }?.let { excerpt ->
                Text(
                    text = excerpt,
                    style = NoteeStyle().copy(fontSize = SmallTextSize, color = Notee.colors.textFaded),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            content()
            val footerError = uiState.refreshError?.takeIf { it.isNotBlank() }
            val updated = meta.updatedIso?.takeIf { it.isNotBlank() }
            if (footerError != null || updated != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (updated != null) {
                        Text(
                            text = stringResource(Res.string.webclip_updated_at, updated.replace('T', ' ').take(16)),
                            style = EditorStyle().copy(fontSize = SmallTextSize, color = Notee.colors.textFaded),
                        )
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    if (footerError != null) {
                        Text(
                            text = footerError,
                            style = EditorStyle().copy(fontSize = SmallTextSize, color = Notee.colors.error),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
