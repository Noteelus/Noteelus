package com.melanoxy.noteelus.feature.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Coffee
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.CoffeeHeart
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.core.designsystem.theme.BigPadding
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultTextSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultTitleTextSize
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.MediumTextSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallIconSize
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.about_app_name
import com.melanoxy.noteelus.core.resources.about_crash_log
import com.melanoxy.noteelus.core.resources.about_crash_log_clear
import com.melanoxy.noteelus.core.resources.about_crash_log_copy
import com.melanoxy.noteelus.core.resources.about_crash_log_report
import com.melanoxy.noteelus.core.resources.about_graphics_engine
import com.melanoxy.noteelus.core.resources.about_licences
import com.melanoxy.noteelus.core.resources.about_no_crash
import com.melanoxy.noteelus.core.resources.about_support_kofi
import org.jetbrains.compose.resources.stringResource

@Composable
fun AboutSection(
    version: String,
    crashLog: String?,
    onCopy: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    onReportGitHub: ((String) -> Unit)? = null,
    graphicsSummary: String? = null,
    onOpenSupport: (() -> Unit)? = null,
) {
    var isLicencesOpen by remember { mutableStateOf(false) }
    var noticesText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isLicencesOpen) {
        if (isLicencesOpen && noticesText == null) {
            noticesText = Res.readBytes("files/third_party_notices.md").decodeToString()
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(BigPadding)
    ) {
        // 1. « Noteelus » and the version
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(MediumPadding),
            ) {
                Text(
                    text = stringResource(Res.string.about_app_name),
                    style = NoteeStyle().copy(
                        fontSize = DefaultTitleTextSize,
                        fontWeight = FontWeight.Bold,
                        color = Notee.colors.text
                    )
                )
                Text(
                    text = version,
                    style = NoteeStyle().copy(
                        fontSize = MediumTextSize,
                        fontWeight = FontWeight.Medium,
                        color = Notee.colors.textMuted
                    )
                )
            }
            if (onOpenSupport != null) {
                val interactionSource = remember { MutableInteractionSource() }
                val isHovered by interactionSource.collectIsHoveredAsState()
                val buttonBg by animateColorAsState(if (isHovered) Notee.colors.menuLit else Color.Transparent)
                val cupColor by animateColorAsState(if (isHovered) Notee.colors.accent else Notee.colors.textMuted)
                NoteeTooltip(labelResourceId = Res.string.about_support_kofi) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(CornerShapeInSize))
                            .background(buttonBg)
                            .hoverable(interactionSource = interactionSource)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button, onClick = onOpenSupport),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.Coffee,
                            contentDescription = stringResource(Res.string.about_support_kofi),
                            tint = cupColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Icon(
                            imageVector = ActionbarIconPack.CoffeeHeart,
                            contentDescription = null,
                            tint = Notee.colors.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        if (!graphicsSummary.isNullOrBlank()) {
            Text(
                text = stringResource(Res.string.about_graphics_engine, graphicsSummary),
                style = NoteeStyle().copy(
                    fontSize = SmallTextSize,
                    fontWeight = FontWeight.Normal,
                    color = Notee.colors.textMuted
                )
            )
        }

        // 2. « Licences » / « Licences »: a row that opens and closes the notices text
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornerShapeInSize))
                    .background(Notee.colors.insetBg)
                    .clickable(role = Role.Button) { isLicencesOpen = !isLicencesOpen }
                    .padding(MediumPadding),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    modifier = Modifier.size(SmallIconSize).rotate(if (isLicencesOpen) 90f else 0f),
                    imageVector = NoteeIconPack.CaretRight,
                    contentDescription = null,
                    tint = Notee.colors.text
                )
                Spacer(modifier = Modifier.width(MediumPadding))
                Text(
                    text = stringResource(Res.string.about_licences),
                    style = NoteeStyle().copy(
                        color = Notee.colors.text,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }

            if (isLicencesOpen && noticesText != null) {
                SelectionContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = MediumPadding)
                ) {
                    Text(
                        text = noticesText!!,
                        style = EditorStyle().copy(
                            fontWeight = FontWeight.Normal,
                            color = Notee.colors.text
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState())
                            .background(Notee.colors.insetBg, RoundedCornerShape(CornerShapeInSize))
                            .padding(MediumPadding)
                    )
                }
            }
        }

        // 3. « Journal de plantage » / « Crash log »
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(MediumPadding)
        ) {
            Text(
                text = stringResource(Res.string.about_crash_log),
                style = NoteeStyle().copy(
                    fontSize = MediumTextSize,
                    fontWeight = FontWeight.SemiBold,
                    color = Notee.colors.text
                )
            )

            if (crashLog.isNullOrBlank()) {
                Text(
                    text = stringResource(Res.string.about_no_crash),
                    style = NoteeStyle().copy(
                        fontSize = DefaultTextSize,
                        fontWeight = FontWeight.Normal,
                        color = Notee.colors.textMuted
                    )
                )
            } else {
                val displayedLog = crashLog.takeLast(4000)
                SelectionContainer(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = displayedLog,
                        style = EditorStyle().copy(
                            fontWeight = FontWeight.Normal,
                            color = Notee.colors.text
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState())
                            .background(Notee.colors.insetBg, RoundedCornerShape(CornerShapeInSize))
                            .padding(MediumPadding)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CrashLogActionButton(
                        text = stringResource(Res.string.about_crash_log_copy),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        onClick = { onCopy(crashLog) },
                    )

                    if (onReportGitHub != null) {
                        CrashLogActionButton(
                            text = stringResource(Res.string.about_crash_log_report),
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                            onClick = { onReportGitHub(crashLog) },
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }

                    CrashLogActionButton(
                        text = stringResource(Res.string.about_crash_log_clear),
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                        onClick = onClear,
                    )
                }
            }
        }
    }
}

@Composable
private fun CrashLogActionButton(
    text: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(CornerShapeInSize),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.pointerHoverIcon(PointerIcon.Hand),
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = 32.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = contentColor,
                ),
            )
        }
    }
}
