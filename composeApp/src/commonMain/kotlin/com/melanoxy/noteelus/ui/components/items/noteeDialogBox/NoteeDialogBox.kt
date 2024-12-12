package com.melanoxy.noteelus.ui.components.items.noteeDialogBox

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.melanoxy.noteelus.LocalAppConfiguration
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun NoteeDialogBox(
    topCenterImageVector: ImageVector?,
    dialogTitleResourceId: StringResource?,
    dialogTextResourceId: StringResource?,
    dismissTextResourceId: StringResource?,
    onDismissRequest: () -> Unit,
    confirmTextResourceId: StringResource,
    onConfirmation: () -> Unit,
    additionalButtonTextResourceId: StringResource?,
    onAdditionalButtonClicked: () -> Unit,
    additionalContent: (@Composable () -> Unit)?
) {
    Dialog(
        onDismissRequest = { onDismissRequest() },
    ) {
        Card(
            modifier = Modifier
                .height(LocalAppConfiguration.current.screenHeightInDp * 0.6f)
                .width(LocalAppConfiguration.current.screenWidthInDp * 0.8f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(2.dp, Color.DarkGray),
            colors = CardDefaults.cardColors(
                containerColor = Color.White
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Image (if provided)
                topCenterImageVector?.let { imageVector ->
                    Icon(
                        imageVector = imageVector,
                        contentDescription = null,
                        modifier = Modifier
                            .size(48.dp)
                            .padding(bottom = 16.dp),
                        tint = Color.DarkGray
                    )
                }

                // Dialog Title
                dialogTitleResourceId?.let { titleResource ->
                    Text(
                        text = stringResource(titleResource),
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                // Dialog Text
                dialogTextResourceId?.let { textResource ->
                    Text(
                        text = stringResource(textResource),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                }

                // Additional Content
                additionalContent?.let { content ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        content()
                    }
                }

                // Buttons
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Confirm Button
                    Button(
                        onClick = { onConfirmation() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(text = stringResource(confirmTextResourceId))
                    }

                    // Additional Button (if provided)
                    additionalButtonTextResourceId?.let { buttonText ->
                        Button(
                            onClick = { onAdditionalButtonClicked() },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(text = stringResource(buttonText))
                        }
                    }

                    // Dismiss Button (if provided)
                    dismissTextResourceId?.let { dismissText ->
                        TextButton(
                            onClick = { onDismissRequest() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(text = stringResource(dismissText))
                        }
                    }
                }
            }
        }
    }
}