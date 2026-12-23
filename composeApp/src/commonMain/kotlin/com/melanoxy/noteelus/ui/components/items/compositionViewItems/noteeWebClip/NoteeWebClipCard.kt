package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWebClip

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.platform.isWebUrl
import com.melanoxy.noteelus.core.notee.NoteeWebClipMeta
import com.melanoxy.noteelus.core.notee.NoteeWebClipMode
import com.melanoxy.noteelus.core.common.formatLocalDate
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButtonBox
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.ForestGreenColor
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.webclip_auto_resync_label
import com.melanoxy.noteelus.core.resources.webclip_auto_resync_off
import com.melanoxy.noteelus.core.resources.webclip_auto_resync_on
import com.melanoxy.noteelus.core.resources.webclip_mode_article
import com.melanoxy.noteelus.core.resources.webclip_mode_bookmark
import com.melanoxy.noteelus.core.resources.webclip_mode_easel
import com.melanoxy.noteelus.core.resources.webclip_open_url
import com.melanoxy.noteelus.core.resources.webclip_refresh
import com.melanoxy.noteelus.core.resources.webclip_refreshing
import com.melanoxy.noteelus.core.resources.webclip_updated_at
import org.jetbrains.compose.resources.stringResource

data class NoteeWebClipUiState(
    val meta: NoteeWebClipMeta,
    val isRefreshing: Boolean = false,
    val canRefresh: Boolean = false,
    val refreshError: String? = null,
    val onRefresh: (() -> Unit)? = null,
    val isAutoResyncEnabled: Boolean = false,
    val onToggleAutoResync: (() -> Unit)? = null,
)

private val WebClipIconRefresh: ImageVector by lazy {
    ImageVector.Builder(
        name = "WebClipRefresh",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(20f, 11f)
            arcTo(8.1f, 8.1f, 0f, false, false, 4.5f, 9f)
            moveTo(4f, 5f)
            verticalLineTo(9f)
            horizontalLineTo(8f)
        }
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(4f, 13f)
            arcTo(8.1f, 8.1f, 0f, false, false, 19.5f, 15f)
            moveTo(20f, 19f)
            verticalLineTo(15f)
            horizontalLineTo(16f)
        }
    }.build()
}

private val WebClipIconExternalLink: ImageVector by lazy {
    ImageVector.Builder(
        name = "WebClipExternalLink",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(15f, 3f)
            horizontalLineTo(21f)
            verticalLineTo(9f)
            moveTo(10f, 14f)
            lineTo(21f, 3f)
            moveTo(18f, 13f)
            verticalLineTo(19f)
            arcTo(2f, 2f, 0f, false, true, 16f, 21f)
            horizontalLineTo(5f)
            arcTo(2f, 2f, 0f, false, true, 3f, 19f)
            verticalLineTo(8f)
            arcTo(2f, 2f, 0f, false, true, 5f, 6f)
            horizontalLineTo(11f)
        }
    }.build()
}

private fun webClipDisplayPath(url: String): String? {
    val cleaned = url.trim()
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("www.")
        .trimEnd('/')
    return cleaned.takeIf { it.isNotBlank() }
}

private fun webClipMonogram(domain: String?, title: String): String {
    val source = domain?.takeIf { it.isNotBlank() } ?: title
    val letter = source.firstOrNull { it.isLetterOrDigit() } ?: 'W'
    return letter.uppercaseChar().toString()
}

private fun formatWebClipUpdatedLabel(raw: String): String {
    val parsed = runCatching { kotlin.time.Instant.parse(raw.trim()) }.getOrNull()
    return if (parsed != null) formatLocalDate(parsed.toEpochMilliseconds(), "yyyy-MM-dd HH:mm")
    else raw.replace('T', ' ').take(16)
}

@Composable
fun NoteeWebClipCard(
    modifier: Modifier = Modifier,
    uiState: NoteeWebClipUiState,
    content: @Composable () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val meta = uiState.meta
    val shape = RoundedCornerShape(11.dp)
    val canOpenUrl = isWebUrl(meta.url)
    val openLabel = stringResource(Res.string.webclip_open_url)
    val refreshTooltip = if (uiState.isRefreshing) Res.string.webclip_refreshing else Res.string.webclip_refresh
    val modeLabel = stringResource(
        when (meta.mode) {
            NoteeWebClipMode.EASEL -> Res.string.webclip_mode_easel
            NoteeWebClipMode.BOOKMARK -> Res.string.webclip_mode_bookmark
            NoteeWebClipMode.ARTICLE -> Res.string.webclip_mode_article
        }
    )
    val modeTint = when (meta.mode) {
        NoteeWebClipMode.BOOKMARK -> Notee.colors.link
        NoteeWebClipMode.EASEL -> if (Notee.colors.isDark) ForestGreenColor else Color(0xFF4B9E51)
        NoteeWebClipMode.ARTICLE -> Notee.colors.accent
    }
    val chromeBg = if (Notee.colors.isDark) {
        Notee.colors.windowBg.copy(alpha = 0.55f).compositeOver(Notee.colors.cardBg)
    } else {
        Notee.colors.headerBg.copy(alpha = 0.72f).compositeOver(Notee.colors.cardBg)
    }
    val omniboxBg = if (Notee.colors.isDark) Notee.colors.windowBg else Notee.colors.cardBg
    val domain = meta.domain?.takeIf { it.isNotBlank() }
    val displayPath = webClipDisplayPath(meta.url)
    val monogram = webClipMonogram(domain, meta.title)
    val omniboxInteraction = remember { MutableInteractionSource() }
    val omniboxHovered by omniboxInteraction.collectIsHoveredAsState()

    val omniboxText = buildAnnotatedString {
        if (domain != null) {
            withStyle(SpanStyle(color = Notee.colors.text, fontWeight = FontWeight.SemiBold)) {
                append(domain)
            }
            if (meta.title.isNotBlank() && !meta.title.equals(domain, ignoreCase = true)) {
                withStyle(SpanStyle(color = Notee.colors.textHint)) {
                    append(" · ")
                }
                withStyle(SpanStyle(color = Notee.colors.textMuted)) {
                    append(meta.title)
                }
            }
        } else {
            withStyle(SpanStyle(color = Notee.colors.text, fontWeight = FontWeight.SemiBold)) {
                append(meta.title.ifBlank { meta.url })
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, Notee.colors.cardBorder, shape)
            .background(Notee.colors.cardBg),
    ) {
        // Compact single-row browser address bar
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(chromeBg)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (uiState.canRefresh && uiState.onRefresh != null) {
                        NoteeIconButtonBox(
                            onClick = if (uiState.isRefreshing) null else uiState.onRefresh,
                            size = 26.dp,
                            cornerRadius = 7.dp,
                            tooltip = refreshTooltip,
                            modifier = Modifier.testTag("webclip_refresh_button"),
                        ) {
                            if (uiState.isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 1.6.dp,
                                    color = Notee.colors.accent,
                                )
                            } else {
                                Icon(
                                    imageVector = WebClipIconRefresh,
                                    contentDescription = null,
                                    tint = Notee.colors.textMuted,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }

                    if (uiState.canRefresh && uiState.onToggleAutoResync != null) {
                        val autoResyncTooltip = if (uiState.isAutoResyncEnabled) {
                            Res.string.webclip_auto_resync_on
                        } else {
                            Res.string.webclip_auto_resync_off
                        }
                        val autoResyncTooltipText = stringResource(autoResyncTooltip)
                        val autoResyncShape = RoundedCornerShape(7.dp)
                        val autoResyncBorder = if (uiState.isAutoResyncEnabled) {
                            Notee.colors.accent.copy(alpha = 0.45f)
                        } else {
                            Notee.colors.cardBorder
                        }
                        val autoResyncBg = if (uiState.isAutoResyncEnabled) {
                            Notee.colors.accent.copy(alpha = 0.14f)
                        } else {
                            Color.Transparent
                        }
                        val autoResyncTextColor = if (uiState.isAutoResyncEnabled) {
                            Notee.colors.accent
                        } else {
                            Notee.colors.textMuted
                        }
                        NoteeTooltip(labelResourceId = autoResyncTooltip) {
                            Box(
                                modifier = Modifier
                                    .testTag("webclip_auto_resync_button")
                                    .height(26.dp)
                                    .clip(autoResyncShape)
                                    .border(1.dp, autoResyncBorder, autoResyncShape)
                                    .background(autoResyncBg)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics { contentDescription = autoResyncTooltipText }
                                    .clickable(role = Role.Switch) { uiState.onToggleAutoResync.invoke() }
                                    .padding(horizontal = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(Res.string.webclip_auto_resync_label),
                                    maxLines = 1,
                                    softWrap = false,
                                    style = EditorStyle().copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = autoResyncTextColor,
                                    ),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(omniboxBg)
                            .border(
                                width = 1.dp,
                                color = if (omniboxHovered && canOpenUrl) Notee.colors.border else Notee.colors.cardBorder,
                                shape = RoundedCornerShape(999.dp),
                            )
                            .hoverable(omniboxInteraction)
                            .testTag("webclip_omnibox")
                            .then(
                                if (canOpenUrl) {
                                    Modifier
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .semantics { contentDescription = openLabel }
                                        .clickable(role = Role.Button) {
                                            runCatching { uriHandler.openUri(meta.url) }
                                        }
                                } else Modifier
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(modeTint.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = monogram,
                                style = NoteeStyle().copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = modeTint,
                                ),
                            )
                        }

                        Text(
                            text = omniboxText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                            style = NoteeStyle().copy(fontSize = 12.sp),
                        )

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(modeTint.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 1.5.dp),
                        ) {
                            Text(
                                text = modeLabel,
                                maxLines = 1,
                                softWrap = false,
                                style = EditorStyle().copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = modeTint,
                                ),
                            )
                        }
                    }

                    if (canOpenUrl) {
                        NoteeIconButton(
                            icon = WebClipIconExternalLink,
                            onClick = { runCatching { uriHandler.openUri(meta.url) } },
                            tooltip = Res.string.webclip_open_url,
                            size = 26.dp,
                            cornerRadius = 7.dp,
                            iconSize = 14.dp,
                            tint = Notee.colors.textMuted,
                            modifier = Modifier.testTag("webclip_open_button"),
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = Notee.colors.divider)
            }

            if (uiState.isRefreshing) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .align(Alignment.BottomCenter),
                    color = Notee.colors.accent,
                    trackColor = Color.Transparent,
                )
            }
        }

        // Optional excerpt strip (hidden in Article mode where full content is shown)
        meta.excerpt?.takeIf { it.isNotBlank() && meta.mode != NoteeWebClipMode.ARTICLE }?.let { excerpt ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = excerpt,
                    style = NoteeStyle().copy(fontSize = SmallTextSize, color = Notee.colors.textMuted),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.divider)
        }

        // Embedded page viewport
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(SmallPadding),
        ) {
            content()
        }

        // Slim browser status bar
        val footerError = uiState.refreshError?.takeIf { it.isNotBlank() }
        val updated = meta.updatedIso?.takeIf { it.isNotBlank() }
        if (footerError != null || updated != null) {
            HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.divider)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(chromeBg)
                    .padding(horizontal = 11.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (updated != null) {
                    Text(
                        text = stringResource(Res.string.webclip_updated_at, formatWebClipUpdatedLabel(updated)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                        style = EditorStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                    )
                } else {
                    Spacer(Modifier.width(1.dp).weight(1f))
                }
                if (footerError != null) {
                    Text(
                        text = footerError,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = EditorStyle().copy(fontSize = 11.sp, color = Notee.colors.error),
                    )
                } else if (displayPath != null) {
                    Text(
                        text = displayPath,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = EditorStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                    )
                }
            }
        }
    }
}
