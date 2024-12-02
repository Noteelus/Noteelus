package com.melanoxy.noteelus.ui.components.utils

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

fun Color.brighten(factor: Float): Color {
    return Color(
        red = (red + (1 - red) * factor).coerceIn(0f, 1f),
        green = (green + (1 - green) * factor).coerceIn(0f, 1f),
        blue = (blue + (1 - blue) * factor).coerceIn(0f, 1f),
        alpha = alpha
    )
}

fun Modifier.clickable(
    interactionSource: MutableInteractionSource? = null,
    enabled: Boolean = true,
    showRipple: Boolean = false,
    onClickLabel: String? = null,
    role: Role? = null,
    onClick: () -> Unit,
): Modifier = composed {
    clickable(
        interactionSource = interactionSource ?: remember { MutableInteractionSource() },
        indication = if (showRipple) LocalIndication.current else null,
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
        onClick = onClick,
    )
}

// Custom shape border

class RoundedCutoutShape(private val cornerRadius: Float = 16f) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {

        val cutoutX = size.width * 0.7f  // 75% of width, clearer than 0.7

        return Outline.Generic(
            Path().apply {
                // Starting point
                moveTo(0f, cornerRadius)

                // Top-left corner
                quadraticTo(
                    0f, 0f,
                    cornerRadius, 0f
                )

                // Top line to cutout
                lineTo(cutoutX - cornerRadius, 0f)

                // Cutout top-right corner
                quadraticTo(
                    cutoutX, 0f,
                    cutoutX, cornerRadius
                )

                // Vertical line down
                lineTo(cutoutX, size.height / 1.2f - cornerRadius)

                // Cutout bottom corner
                quadraticTo(
                    cutoutX, size.height / 1.2f,
                    cutoutX + cornerRadius, size.height / 1.2f
                )

                // Horizontal line to right edge
                lineTo(size.width - cornerRadius, size.height / 1.2f)

                // Right curve
                quadraticTo(
                    size.width, size.height / 1.2f,
                    size.width, size.height / 1.2f + cornerRadius
                )

                // Right side vertical
                lineTo(size.width, size.height - cornerRadius)

                // Bottom-right corner
                quadraticTo(
                    size.width, size.height,
                    size.width - cornerRadius, size.height
                )

                // Bottom line
                lineTo(cornerRadius, size.height)

                // Bottom-left corner
                quadraticTo(
                    0f, size.height,
                    0f, size.height - cornerRadius
                )

                // Left side
                lineTo(0f, cornerRadius)

                close()
            }
        )
    }
}