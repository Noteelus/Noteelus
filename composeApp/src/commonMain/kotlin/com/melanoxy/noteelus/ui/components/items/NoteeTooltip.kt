package com.melanoxy.noteelus.ui.components.items

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RichTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.SmallPadding
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteeTooltip(
    modifier: Modifier = Modifier,
    labelResourceId: StringResource?,
    contentAffectedByTooltip: @Composable () -> Unit,
) {

    val tooltipState = rememberTooltipState(isPersistent = true)



    TooltipBox(
        modifier = modifier,
        positionProvider = TooltipDefaults.rememberRichTooltipPositionProvider(
            spacingBetweenTooltipAndAnchor = DefaultPadding * 1.5f
        ),
        tooltip = {

            labelResourceId?.let {
                RichTooltip(
                    colors = TooltipDefaults.richTooltipColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                    shape = TooltipDefaults.plainTooltipContainerShape,
                    caretSize = TooltipDefaults.caretSize
                ) {

                    Text(
                        text = stringResource(it),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(horizontal = DefaultPadding, vertical = SmallPadding),
                    )
                }

            }

        },
        state = tooltipState
    ) {

        contentAffectedByTooltip()

    }
}