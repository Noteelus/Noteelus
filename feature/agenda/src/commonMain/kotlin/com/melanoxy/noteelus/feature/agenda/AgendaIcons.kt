package com.melanoxy.noteelus.ui.screens.agenda

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.database.model.NoteIcon
import com.melanoxy.noteelus.core.database.model.noteIconOf
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.core.designsystem.icons.noteIconVector
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Paperclip
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Polaroid
import com.melanoxy.noteelus.core.common.FileType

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

internal fun agendaAttachmentIcon(extension: String): ImageVector {
    val ext = extension.trim().lowercase()
    return when {
        ext == "pdf" -> ActionbarIconPack.FileTypePdf
        FileType.fromExtension(ext) == FileType.PICTURE -> ToolbarIconPack.Polaroid
        else -> ToolbarIconPack.Paperclip
    }
}

val AgendaIconCheck: ImageVector by lazy {
    lineIcon("AgendaCheck") {
        moveTo(5f, 12.5f)
        lineTo(10f, 17.5f)
        lineTo(19f, 7f)
    }
}

val AgendaIconUrgent: ImageVector by lazy {
    lineIcon("AgendaUrgent") {
        moveTo(6.5f, 3.8f)
        lineTo(17.5f, 3.8f)
        quadTo(20.2f, 3.8f, 20.2f, 6.5f)
        lineTo(20.2f, 17.5f)
        quadTo(20.2f, 20.2f, 17.5f, 20.2f)
        lineTo(6.5f, 20.2f)
        quadTo(3.8f, 20.2f, 3.8f, 17.5f)
        lineTo(3.8f, 6.5f)
        quadTo(3.8f, 3.8f, 6.5f, 3.8f)
        close()
        moveTo(12f, 8f)
        lineTo(12f, 13f)
        moveTo(12f, 16.4f)
        lineTo(12.01f, 16.4f)
    }
}

val AgendaIconLink: ImageVector by lazy {
    lineIcon("AgendaLink") {
        moveTo(10f, 13f)
        arcTo(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 17.54f, 13.54f)
        lineTo(20.54f, 10.54f)
        arcTo(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 13.47f, 3.47f)
        lineTo(11.75f, 5.18f)
        moveTo(14f, 11f)
        arcTo(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 6.46f, 10.46f)
        lineTo(3.46f, 13.46f)
        arcTo(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 10.53f, 20.53f)
        lineTo(12.24f, 18.82f)
    }
}

val AgendaIconTaskLink: ImageVector by lazy {
    lineIcon("AgendaTaskLink") {
        moveTo(6.5f, 3.8f)
        lineTo(17.5f, 3.8f)
        quadTo(20.2f, 3.8f, 20.2f, 6.5f)
        lineTo(20.2f, 17.5f)
        quadTo(20.2f, 20.2f, 17.5f, 20.2f)
        lineTo(6.5f, 20.2f)
        quadTo(3.8f, 20.2f, 3.8f, 17.5f)
        lineTo(3.8f, 6.5f)
        quadTo(3.8f, 3.8f, 6.5f, 3.8f)
        close()
        moveTo(8f, 12.2f)
        lineTo(10.8f, 15f)
        lineTo(16.2f, 9.2f)
    }
}

val AgendaIconCalendar: ImageVector by lazy {
    lineIcon("AgendaCalendar") {
        moveTo(5f, 4f)
        lineTo(19f, 4f)
        quadTo(21f, 4f, 21f, 6f)
        lineTo(21f, 19f)
        quadTo(21f, 21f, 19f, 21f)
        lineTo(5f, 21f)
        quadTo(3f, 21f, 3f, 19f)
        lineTo(3f, 6f)
        quadTo(3f, 4f, 5f, 4f)
        moveTo(16f, 2f)
        lineTo(16f, 6f)
        moveTo(8f, 2f)
        lineTo(8f, 6f)
        moveTo(3f, 10f)
        lineTo(21f, 10f)
    }
}

val AgendaIconGrip: ImageVector by lazy {
    ImageVector.Builder(
        name = "AgendaGrip",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        val xs = listOf(9f, 15f)
        val ys = listOf(6f, 12f, 18f)
        for (x in xs) {
            for (y in ys) {
                path(fill = SolidColor(Color.Black)) {
                    moveTo(x + 1.35f, y)
                    arcTo(1.35f, 1.35f, 0f, isMoreThanHalf = true, isPositiveArc = true, x - 1.35f, y)
                    arcTo(1.35f, 1.35f, 0f, isMoreThanHalf = true, isPositiveArc = true, x + 1.35f, y)
                    close()
                }
            }
        }
    }.build()
}
