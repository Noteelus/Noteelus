package com.melanoxy.noteelus.ui.screens.agenda

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.NoteIcon
import com.melanoxy.noteelus.data.local.domain.model.noteIconOf
import com.melanoxy.noteelus.ui.icons.noteIconVector

private fun lineIcon(name: String, draw: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Transparent),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = draw,
        )
    }.build()

fun agendaNoteIconFor(key: String): NoteIcon =
    noteIconOf(key) ?: when (key) {
        "cart" -> NoteIcon.ShoppingCart
        "droplet" -> NoteIcon.Laundry
        else -> NoteIcon.Sparkles
    }

fun agendaIconFor(key: String): ImageVector = noteIconVector(agendaNoteIconFor(key))

val AgendaIconCheck: ImageVector by lazy {
    lineIcon("AgendaCheck") {
        moveTo(5f, 12.5f)
        lineTo(10f, 17.5f)
        lineTo(19f, 7f)
    }
}

val AgendaIconStar: ImageVector by lazy {
    lineIcon("AgendaStar") {
        moveTo(12f, 3.5f)
        lineTo(14.7f, 9f)
        lineTo(20.8f, 9.9f)
        lineTo(16.4f, 14.2f)
        lineTo(17.4f, 20.2f)
        lineTo(12f, 17.4f)
        lineTo(6.6f, 20.2f)
        lineTo(7.6f, 14.2f)
        lineTo(3.2f, 9.9f)
        lineTo(9.3f, 9f)
        close()
    }
}
