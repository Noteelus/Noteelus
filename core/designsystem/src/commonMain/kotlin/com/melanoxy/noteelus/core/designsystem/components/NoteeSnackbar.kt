package com.melanoxy.noteelus.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.animatedIcon.AnimatedIcon
import com.melanoxy.noteelus.core.designsystem.animatedIcon.AnimatedIconAnimation
import com.melanoxy.noteelus.core.designsystem.animatedIcon.AnimationType
import com.melanoxy.noteelus.core.designsystem.utils.brighten
import com.melanoxy.noteelus.core.designsystem.theme.BigElevation
import com.melanoxy.noteelus.core.designsystem.theme.BigPadding
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeOutSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultBorderSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.DefaultTextSize
import com.melanoxy.noteelus.core.designsystem.theme.MaxPadding
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.MediumTextSize
import com.melanoxy.noteelus.core.common.platformIsDesktop

private const val LONG_MESSAGE_DURATION_THRESHOLD = 80

// What a snackbar says and whether it is good news: the sign in front of it depends on that
class NoteeSnackbarVisuals(
    override val message: String,
    val isSuccess: Boolean = false,
) : SnackbarVisuals {
    override val actionLabel: String? = null
    override val withDismissAction: Boolean = false
    override val duration: SnackbarDuration =
        if (message.length > LONG_MESSAGE_DURATION_THRESHOLD) SnackbarDuration.Long else SnackbarDuration.Short
}

@Composable
fun NoteeSnackbar(
    snackBarData: SnackbarData,
    isDesktop: Boolean = platformIsDesktop(),
) {
    NoteeSnackbarContainer(isDesktop = isDesktop) { alignment ->
        CustomSnackbar(
            modifier = Modifier.align(alignment),
            message = snackBarData.visuals.message,
            actionLabel = snackBarData.visuals.actionLabel,
            isSuccess = (snackBarData.visuals as? NoteeSnackbarVisuals)?.isSuccess == true,
            isDesktop = isDesktop,
            onActionClicked = { snackBarData.performAction() },
            onDismiss = { snackBarData.dismiss() },
        )
    }
}

@Composable
fun NoteeLoadingSnackbar(
    message: String,
    isDesktop: Boolean = platformIsDesktop(),
) {
    NoteeSnackbarContainer(isDesktop = isDesktop) { alignment ->
        CustomSnackbar(
            modifier = Modifier.align(alignment),
            message = message,
            isLoading = true,
            isDesktop = isDesktop,
            onDismiss = null,
        )
    }
}

@Composable
private fun NoteeSnackbarContainer(
    isDesktop: Boolean,
    content: @Composable androidx.compose.foundation.layout.BoxScope.(Alignment) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = if (isDesktop) MaxPadding else BigPadding,
                end = if (isDesktop) MaxPadding else BigPadding,
                top = if (isDesktop) MaxPadding / 2 else MediumPadding,
                bottom = if (isDesktop) MediumPadding else 72.dp, // clear of the bottom bar, and of the title and close button of Réglages
            ),
    ) {
        content(if (isDesktop) Alignment.TopEnd else Alignment.BottomCenter)
    }
}

@Composable
fun CustomSnackbar(
    modifier: Modifier = Modifier,
    message: String,
    actionLabel: String? = null,
    onActionClicked: () -> Unit = {},
    actionTextColor: Color = Color.Unspecified,
    isSuccess: Boolean = false,
    isLoading: Boolean = false,
    isDesktop: Boolean = platformIsDesktop(),
    onDismiss: (() -> Unit)? = null,
) {
    val maxCardWidth = if (isDesktop) 520.dp else 400.dp
    val cardElevation = if (isDesktop) BigElevation else 4.dp
    val framePadding = if (isDesktop) DefaultPadding else 3.dp
    val borderWidth = if (isDesktop) DefaultBorderSize else 1.5.dp
    val rowHorizontalPadding = if (isDesktop) BigPadding else 12.dp
    val rowVerticalPadding = if (isDesktop) MediumPadding else 7.dp
    val iconSize = if (isDesktop) 36.dp else 22.dp
    val itemGap = if (isDesktop) 10.dp else 8.dp
    val messageFontSize = if (isDesktop) DefaultTextSize * 1.3f else DefaultTextSize
    val messageLineHeight = if (isDesktop) DefaultTextSize * 1.65f else 18.sp
    val messageFontWeight = if (isDesktop) FontWeight.Bold else FontWeight.SemiBold
    val maxLines = 4
    val resolvedActionTextColor =
        if (actionTextColor == Color.Unspecified) MaterialTheme.colorScheme.onPrimary else actionTextColor

    Card(
        modifier = modifier
            .widthIn(max = maxCardWidth)
            .padding(1.dp)
            .then(
                if (onDismiss != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(CornerShapeOutSize),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primary.brighten(0.1f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = cardElevation),
    ) {
        Card(
            modifier = Modifier.padding(framePadding),
            shape = RoundedCornerShape(CornerShapeInSize),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primary,
            ),
            border = BorderStroke(borderWidth, MaterialTheme.colorScheme.onPrimary),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = rowHorizontalPadding,
                    vertical = rowVerticalPadding,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(itemGap),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(if (isDesktop) 24.dp else 18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = if (isDesktop) 2.5.dp else 2.dp,
                    )
                } else if (isSuccess) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(iconSize),
                    )
                } else {
                    AnimatedIcon(
                        animatedIconAnimation = AnimatedIconAnimation.ALERT,
                        iconColor = MaterialTheme.colorScheme.onPrimary,
                        animationType = AnimationType.INFINITE,
                        withReverseAnimation = false,
                        modifier = Modifier.size(iconSize),
                    )
                }

                Text(
                    modifier = Modifier.weight(1f, fill = false),
                    text = message,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = messageFontSize,
                    lineHeight = messageLineHeight,
                    fontWeight = messageFontWeight,
                    textAlign = TextAlign.Start,
                    softWrap = true,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis,
                )

                if (actionLabel != null) {
                    TextButton(
                        onClick = onActionClicked,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = resolvedActionTextColor),
                    ) {
                        Text(
                            text = actionLabel,
                            color = resolvedActionTextColor,
                            fontSize = if (isDesktop) MediumTextSize else DefaultTextSize,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(textDecoration = TextDecoration.Underline),
                        )
                    }
                }
            }
        }
    }
}
