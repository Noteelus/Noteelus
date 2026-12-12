package com.melanoxy.noteelus.ui.screens.agenda

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

data class AgendaIconOption(
    val key: String,
    val imageVector: ImageVector,
)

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

private val IconRun by lazy {
    lineIcon("AgendaRun") {
        moveTo(14.5f, 4f)
        arcTo(1.5f, 1.5f, 0f, true, true, 11.5f, 4f)
        arcTo(1.5f, 1.5f, 0f, true, true, 14.5f, 4f)
        moveTo(7f, 17f); lineTo(10f, 13f); lineTo(13f, 14f); lineTo(16f, 10f)
        moveTo(10f, 13f); lineTo(9f, 9f); lineTo(13f, 7f); lineTo(16f, 10f)
        moveTo(6f, 21f); lineTo(9f, 17f)
        moveTo(15f, 21f); lineTo(14f, 16f)
    }
}

private val IconCart by lazy {
    lineIcon("AgendaCart") {
        moveTo(10.5f, 19f); arcTo(1.5f, 1.5f, 0f, true, true, 7.5f, 19f); arcTo(1.5f, 1.5f, 0f, true, true, 10.5f, 19f)
        moveTo(18.5f, 19f); arcTo(1.5f, 1.5f, 0f, true, true, 15.5f, 19f); arcTo(1.5f, 1.5f, 0f, true, true, 18.5f, 19f)
        moveTo(3f, 4f); lineTo(5f, 4f); lineTo(7.5f, 15f); lineTo(17.5f, 15f); lineTo(19.5f, 8f); lineTo(6f, 8f)
    }
}

private val IconHome by lazy {
    lineIcon("AgendaHome") {
        moveTo(4f, 11f); lineTo(12f, 4f); lineTo(20f, 11f)
        moveTo(6f, 10f); lineTo(6f, 19f); lineTo(18f, 19f); lineTo(18f, 10f)
    }
}

private val IconHeart by lazy {
    lineIcon("AgendaHeart") {
        moveTo(12f, 20f)
        curveTo(12f, 20f, 5f, 15.5f, 5f, 10f)
        arcTo(4f, 4f, 0f, false, true, 12f, 7.5f)
        arcTo(4f, 4f, 0f, false, true, 19f, 10f)
        curveTo(19f, 15.5f, 12f, 20f, 12f, 20f)
        close()
    }
}

private val IconDroplet by lazy {
    lineIcon("AgendaDroplet") {
        moveTo(12f, 3f)
        curveTo(12f, 3f, 18f, 9.5f, 18f, 14f)
        arcTo(6f, 6f, 0f, false, true, 6f, 14f)
        curveTo(6f, 9.5f, 12f, 3f, 12f, 3f)
        close()
    }
}

private val IconUtensils by lazy {
    lineIcon("AgendaUtensils") {
        moveTo(7f, 4f); lineTo(7f, 20f)
        moveTo(4f, 4f); lineTo(4f, 9f); arcTo(3f, 3f, 0f, false, false, 10f, 9f); lineTo(10f, 4f)
        moveTo(16f, 4f); lineTo(16f, 11f); arcTo(3f, 3f, 0f, false, false, 19f, 14f); lineTo(19f, 20f)
    }
}

private val IconTarget by lazy {
    lineIcon("AgendaTarget") {
        moveTo(20f, 12f); arcTo(8f, 8f, 0f, true, true, 4f, 12f); arcTo(8f, 8f, 0f, true, true, 20f, 12f)
        moveTo(16f, 12f); arcTo(4f, 4f, 0f, true, true, 8f, 12f); arcTo(4f, 4f, 0f, true, true, 16f, 12f)
        moveTo(13f, 12f); arcTo(1f, 1f, 0f, true, true, 11f, 12f); arcTo(1f, 1f, 0f, true, true, 13f, 12f)
    }
}

private val IconSparkles by lazy {
    lineIcon("AgendaSparkles") {
        moveTo(12f, 3f); lineTo(13.8f, 7.2f); lineTo(18f, 9f); lineTo(13.8f, 10.8f)
        lineTo(12f, 15f); lineTo(10.2f, 10.8f); lineTo(6f, 9f); lineTo(10.2f, 7.2f); close()
        moveTo(18f, 16f); lineTo(18.8f, 17.8f); lineTo(20.5f, 18.5f); lineTo(18.8f, 19.2f)
        lineTo(18f, 21f); lineTo(17.2f, 19.2f); lineTo(15.5f, 18.5f); lineTo(17.2f, 17.8f); close()
    }
}

private val IconBook by lazy {
    lineIcon("AgendaBook") {
        moveTo(4f, 5f); lineTo(12f, 6.5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(12f, 20.5f); lineTo(4f, 19f); close()
        moveTo(12f, 6.5f); lineTo(12f, 20.5f)
    }
}

private val IconCar by lazy {
    lineIcon("AgendaCar") {
        moveTo(5f, 16f); lineTo(5f, 12f); lineTo(7.5f, 7f); lineTo(16.5f, 7f); lineTo(19f, 12f); lineTo(19f, 16f); close()
        moveTo(5f, 12f); lineTo(19f, 12f)
        moveTo(7f, 16f); lineTo(7f, 18f)
        moveTo(17f, 16f); lineTo(17f, 18f)
    }
}

private val IconBriefcase by lazy {
    lineIcon("AgendaBriefcase") {
        moveTo(4f, 8f); lineTo(20f, 8f); lineTo(20f, 19f); lineTo(4f, 19f); close()
        moveTo(9f, 8f); lineTo(9f, 5f); lineTo(15f, 5f); lineTo(15f, 8f)
        moveTo(4f, 13f); lineTo(20f, 13f)
    }
}

private val IconSun by lazy {
    lineIcon("AgendaSun") {
        moveTo(16f, 12f); arcTo(4f, 4f, 0f, true, true, 8f, 12f); arcTo(4f, 4f, 0f, true, true, 16f, 12f)
        moveTo(12f, 3f); lineTo(12f, 5f); moveTo(12f, 19f); lineTo(12f, 21f)
        moveTo(3f, 12f); lineTo(5f, 12f); moveTo(19f, 12f); lineTo(21f, 12f)
    }
}

val AGENDA_ICON_OPTIONS: List<AgendaIconOption> by lazy {
    listOf(
        AgendaIconOption("run", IconRun),
        AgendaIconOption("cart", IconCart),
        AgendaIconOption("home", IconHome),
        AgendaIconOption("heart", IconHeart),
        AgendaIconOption("droplet", IconDroplet),
        AgendaIconOption("utensils", IconUtensils),
        AgendaIconOption("target", IconTarget),
        AgendaIconOption("sparkles", IconSparkles),
        AgendaIconOption("book", IconBook),
        AgendaIconOption("car", IconCar),
        AgendaIconOption("briefcase", IconBriefcase),
        AgendaIconOption("sun", IconSun),
    )
}

fun agendaIconFor(key: String): ImageVector =
    AGENDA_ICON_OPTIONS.firstOrNull { it.key == key }?.imageVector ?: IconSparkles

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
