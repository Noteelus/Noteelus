package com.melanoxy.noteelus.ui.icons.actionbariconpack

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// A Tabler outline icon from its SVG paths: a 24 unit box, a 2 unit round stroke, no fill, as the
// pack's other icons are drawn
internal fun tablerOutline(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .apply {
            paths.forEach { path ->
                addPath(
                    pathData = addPathNodes(path),
                    fill = SolidColor(Color(0x00000000)),
                    stroke = SolidColor(Color(0xFF000000)),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                    strokeLineMiter = 4f,
                )
            }
        }
        .build()

// Tabler's « box », the owner's choice for a container
val com.melanoxy.noteelus.ui.icons.ActionbarIconPack.Box: ImageVector
    get() = box ?: tablerOutline(
        "Box",
        "M12 3l8 4.5l0 9l-8 4.5l-8 -4.5l0 -9l8 -4.5",
        "M12 12l8 -4.5",
        "M12 12l0 9",
        "M12 12l-8 -4.5",
    ).also { box = it }

private var box: ImageVector? = null

// The box with a plus at its lower right, as Tabler draws its « -plus » icons, for Nouveau conteneur
val com.melanoxy.noteelus.ui.icons.ActionbarIconPack.BoxPlus: ImageVector
    get() = boxPlus ?: tablerOutline(
        "BoxPlus",
        "M20 12v-4.5l-8 -4.5l-8 4.5v9l8 4.5",
        "M12 12l8 -4.5",
        "M12 12l0 9",
        "M12 12l-8 -4.5",
        "M16 18h6",
        "M19 15v6",
    ).also { boxPlus = it }

private var boxPlus: ImageVector? = null

// Tabler's « palette », for a container's Couleur
val com.melanoxy.noteelus.ui.icons.ActionbarIconPack.Palette: ImageVector
    get() = palette ?: tablerOutline(
        "Palette",
        "M12 21a9 9 0 0 1 0 -18c4.97 0 9 3.582 9 8c0 1.06 -.474 2.078 -1.318 2.828c-.844 .75 -1.989 1.172 -3.182 1.172h-2.5a2 2 0 0 0 -1 3.75a1.3 1.3 0 0 1 -1 2.25",
        "M7.5 10.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        "M11.5 7.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        "M15.5 10.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
    ).also { palette = it }

private var palette: ImageVector? = null

// Tabler's « chevron-left » and « chevron-right », for the tab bar's previous and next note
val com.melanoxy.noteelus.ui.icons.ActionbarIconPack.ChevronLeft: ImageVector
    get() = chevronLeft ?: tablerOutline("ChevronLeft", "M15 6l-6 6l6 6").also { chevronLeft = it }

private var chevronLeft: ImageVector? = null

val com.melanoxy.noteelus.ui.icons.ActionbarIconPack.ChevronRight: ImageVector
    get() = chevronRight ?: tablerOutline("ChevronRight", "M9 6l6 6l-6 6").also { chevronRight = it }

private var chevronRight: ImageVector? = null

// Tabler's « fingerprint »: the lock screen's button that asks the system again
val com.melanoxy.noteelus.ui.icons.ActionbarIconPack.Fingerprint: ImageVector
    get() = fingerprint ?: tablerOutline(
        "Fingerprint",
        "M18.9 7a8 8 0 0 1 1.1 5v1a6 6 0 0 0 .8 3",
        "M8 11a4 4 0 0 1 8 0v1a10.05 10.05 0 0 0 2 6",
        "M12 11v2a14 14 0 0 0 2.5 8",
        "M8 15a18 18 0 0 0 1.8 6",
        "M4.9 19a22 22 0 0 1 -.9 -7v-1a8 8 0 0 1 12 -6.95",
    ).also { fingerprint = it }

private var fingerprint: ImageVector? = null
