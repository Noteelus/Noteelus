package com.melanoxy.noteelus.ui.components.items

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimatedIcon
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimatedIconAnimation
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimationType
import com.melanoxy.noteelus.ui.components.utils.brighten
import com.melanoxy.noteelus.ui.theme.BigElevation
import com.melanoxy.noteelus.ui.theme.BigIconSize
import com.melanoxy.noteelus.ui.theme.MaxPadding
import com.melanoxy.noteelus.ui.theme.BigTextSize
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.CornerShapeOutSize
import com.melanoxy.noteelus.ui.theme.DefaultBorderSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.DefaultTextSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.utils.platformIsDesktop

// What a snackbar says and whether it is good news: the sign in front of it depends on that
class NoteeSnackbarVisuals(
    override val message: String,
    val isSuccess: Boolean = false,
) : SnackbarVisuals {
    override val actionLabel: String? = null
    override val withDismissAction: Boolean = false
    override val duration: SnackbarDuration = SnackbarDuration.Short
}

@Composable
fun NoteeSnackbar(snackBarData: SnackbarData) {

    Box(
        modifier = Modifier
            .padding(top = MaxPadding / 2)
            .padding(horizontal = MaxPadding)
            .fillMaxWidth()

    ) {

        CustomSnackbar(
            modifier = Modifier.let {
                if (platformIsDesktop()) it.align(
                    Alignment.TopEnd
                ) else it.align(Alignment.BottomCenter).padding(bottom = 72.dp) // clear of the bottom bar, and of the title and close button of Réglages
            },
            message = snackBarData.visuals.message,
            actionLabel = snackBarData.visuals.actionLabel,
            isSuccess = (snackBarData.visuals as? NoteeSnackbarVisuals)?.isSuccess == true,
            onActionClicked = { snackBarData.performAction() },
        )

    }
}

@Composable
fun CustomSnackbar(
    modifier: Modifier = Modifier,
    message: String,
    actionLabel: String? = null,
    onActionClicked: () -> Unit = {},
    actionTextColor: Color = Color.Black,
    isSuccess: Boolean = false,
) {

    Card(
        modifier = modifier.padding(1.dp),
        shape = RoundedCornerShape(CornerShapeOutSize),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primary.brighten(0.1f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = BigElevation),
    ) {

        Card(
            modifier = modifier.padding(DefaultPadding),
            shape = RoundedCornerShape(CornerShapeInSize),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primary,
            ),
            border = BorderStroke(DefaultBorderSize, MaterialTheme.colorScheme.onPrimary),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {

            Row(
                modifier = Modifier.padding(
                    horizontal = MaxPadding,
                    vertical = MediumPadding
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {

                if (isSuccess) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(BigIconSize).padding(end = MediumPadding),
                    )
                } else AnimatedIcon(
                    animatedIconAnimation = AnimatedIconAnimation.ALERT,
                    iconColor = MaterialTheme.colorScheme.onPrimary,
                    animationType = AnimationType.INFINITE,
                    withReverseAnimation = false,
                    modifier = Modifier.size(BigIconSize).padding(end = MediumPadding),
                )

                Text(
                    modifier = Modifier,
                    text = message,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = DefaultTextSize * 1.3f,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )

                if (actionLabel != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = onActionClicked,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                        content = {
                            Text(
                                text = actionLabel,
                                color = actionTextColor,
                                fontSize = BigTextSize,
                                style = TextStyle(textDecoration = TextDecoration.Underline)
                            )
                        })
                }

            }
        }
    }
}