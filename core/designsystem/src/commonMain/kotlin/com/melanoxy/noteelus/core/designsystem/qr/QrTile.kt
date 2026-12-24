package com.melanoxy.noteelus.core.designsystem.qr

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import kotlin.math.floor
import kotlin.math.round

val QrTileSize = 188.dp

// A scanner needs a dark code on a light ground with a margin of four modules, whatever the theme:
// these two colours are the code's own and do not follow it
private val QrLight = Color.White
private val QrDark = Color.Black
private const val QuietModules = 4

// description: what a screen reader says of the code, which it cannot read
@Composable
fun QrTile(matrix: QrMatrix, description: String, modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .size(QrTileSize)
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(QrLight)
            .semantics { contentDescription = description },
    ) {
        // Whole pixels per module: a fractional one leaves light seams between dark modules
        val modules = matrix.size + 2 * QuietModules
        val module = floor(size.minDimension / modules).coerceAtLeast(1f)
        val origin = round((size.minDimension - module * matrix.size) / 2)
        for (y in 0 until matrix.size) for (x in 0 until matrix.size) {
            if (matrix[x, y]) {
                drawRect(QrDark, Offset(origin + x * module, origin + y * module), Size(module, module))
            }
        }
    }
}
