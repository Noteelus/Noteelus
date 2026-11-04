package com.melanoxy.noteelus.ui.components.items

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RichTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    backgroundColor:Color = MaterialTheme.colorScheme.primaryContainer,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    isWithCaret: Boolean = true,
    shortcut: String? = null, // the keys that do the same, said after the label
    contentAffectedByTooltip: @Composable () -> Unit,
) {

    if(labelResourceId == null) {

        contentAffectedByTooltip()

        return
    }

    val tooltipState = rememberTooltipState(isPersistent = true)

    TooltipBox(
        modifier = modifier,
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
            positioning = TooltipAnchorPosition.Above,
            spacingBetweenTooltipAndAnchor = DefaultPadding * 1.5f
        ),
        tooltip = {

                RichTooltip(
                    colors = TooltipDefaults.richTooltipColors(
                        containerColor = backgroundColor,
                    ),
                    shape = TooltipDefaults.plainTooltipContainerShape,
                    caretShape = if(isWithCaret) TooltipDefaults.caretShape() else null,
                ) {

                    val label = stringResource(labelResourceId)
                    Text(
                        text = if (shortcut == null) label else "$label ($shortcut)",
                        color = textColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(horizontal = DefaultPadding, vertical = SmallPadding),
                    )
                }


        },
        state = tooltipState
    ) {

        contentAffectedByTooltip()

    }
}