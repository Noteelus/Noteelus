package com.melanoxy.noteelus.core.designsystem.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Dedicated 24dp thin-stroke outline icons for collapsible Réglages section headers. */
object SettingsSectionIcons {

    val ChevronRight: ImageVector by lazy {
        strokeIcon("SettingsChevronRight", strokeWidth = 1.9f) {
            moveTo(9.5f, 6.5f)
            lineTo(15f, 12f)
            lineTo(9.5f, 17.5f)
        }
    }

    val General: ImageVector by lazy {
        strokeIcon("SettingsGeneral") {
            // Top slider track + knob
            moveTo(4f, 8f); horizontalLineTo(12f)
            moveTo(16f, 8f); horizontalLineTo(20f)
            circle(14f, 8f, 2f)
            // Bottom slider track + knob
            moveTo(4f, 16f); horizontalLineTo(8f)
            moveTo(12f, 16f); horizontalLineTo(20f)
            circle(10f, 16f, 2f)
        }
    }

    val GoogleSync: ImageVector by lazy {
        strokeIcon("SettingsGoogleSync") {
            moveTo(7f, 18f)
            horizontalLineTo(17.5f)
            curveTo(19.71f, 18f, 21.5f, 16.21f, 21.5f, 14f)
            curveTo(21.5f, 11.95f, 19.95f, 10.27f, 17.95f, 10.04f)
            curveTo(17.42f, 7.18f, 14.92f, 5f, 11.9f, 5f)
            curveTo(8.62f, 5f, 5.93f, 7.56f, 5.76f, 10.8f)
            curveTo(3.9f, 11.2f, 2.5f, 12.86f, 2.5f, 14.85f)
            curveTo(2.5f, 16.59f, 3.91f, 18f, 5.65f, 18f)
            horizontalLineTo(7f)
            close()
        }
    }

    val Lock: ImageVector by lazy {
        strokeIcon("SettingsLock") {
            // Body
            roundedRect(5f, 11f, 14f, 9f, 2.2f)
            // Shackle
            moveTo(8.5f, 11f)
            verticalLineTo(8f)
            curveTo(8.5f, 6.07f, 10.07f, 4.5f, 12f, 4.5f)
            curveTo(13.93f, 4.5f, 15.5f, 6.07f, 15.5f, 8f)
            verticalLineTo(11f)
        }
    }

    val Keychain: ImageVector by lazy {
        strokeIcon("SettingsKeychain") {
            circle(8f, 12f, 3.5f)
            moveTo(11.5f, 12f)
            horizontalLineTo(20f)
            moveTo(17f, 12f)
            verticalLineTo(15f)
            moveTo(20f, 12f)
            verticalLineTo(14.5f)
        }
    }

    val Capture: ImageVector by lazy {
        strokeIcon("SettingsCapture") {
            // Four corner viewfinder brackets + center dot
            moveTo(4f, 8.5f); verticalLineTo(6f); quadTo(4f, 4f, 6f, 4f); horizontalLineTo(8.5f)
            moveTo(15.5f, 4f); horizontalLineTo(18f); quadTo(20f, 4f, 20f, 6f); verticalLineTo(8.5f)
            moveTo(20f, 15.5f); verticalLineTo(18f); quadTo(20f, 20f, 18f, 20f); horizontalLineTo(15.5f)
            moveTo(8.5f, 20f); horizontalLineTo(6f); quadTo(4f, 20f, 4f, 18f); verticalLineTo(15.5f)
            circle(12f, 12f, 2.2f)
        }
    }

    val Mcp: ImageVector by lazy {
        strokeIcon("SettingsMcp") {
            // Hub and connected endpoints
            circle(6f, 6.5f, 2f)
            circle(18f, 6.5f, 2f)
            circle(12f, 17.5f, 2f)
            moveTo(7.7f, 7.7f); lineTo(10.8f, 15.7f)
            moveTo(16.3f, 7.7f); lineTo(13.2f, 15.7f)
            moveTo(8f, 6.5f); horizontalLineTo(16f)
        }
    }

    val LocalInference: ImageVector by lazy {
        strokeIcon("SettingsLocalInference") {
            // Outer chip package + inner compute die
            roundedRect(6.5f, 6.5f, 11f, 11f, 2f)
            roundedRect(9.8f, 9.8f, 4.4f, 4.4f, 0.8f)
            // Top & bottom pins
            moveTo(9.5f, 3.5f); verticalLineTo(6.5f)
            moveTo(14.5f, 3.5f); verticalLineTo(6.5f)
            moveTo(9.5f, 17.5f); verticalLineTo(20.5f)
            moveTo(14.5f, 17.5f); verticalLineTo(20.5f)
            // Left & right pins
            moveTo(3.5f, 9.5f); horizontalLineTo(6.5f)
            moveTo(3.5f, 14.5f); horizontalLineTo(6.5f)
            moveTo(17.5f, 9.5f); horizontalLineTo(20.5f)
            moveTo(17.5f, 14.5f); horizontalLineTo(20.5f)
        }
    }

    val Semantic: ImageVector get() = LocalInference

    val Appearance: ImageVector by lazy {
        strokeIcon("SettingsAppearance") {
            // Sun outline
            circle(12f, 12f, 3.6f)
            moveTo(12f, 3.5f); verticalLineTo(5.5f)
            moveTo(12f, 18.5f); verticalLineTo(20.5f)
            moveTo(3.5f, 12f); horizontalLineTo(5.5f)
            moveTo(18.5f, 12f); horizontalLineTo(20.5f)
            moveTo(5.9f, 5.9f); lineTo(7.3f, 7.3f)
            moveTo(16.7f, 16.7f); lineTo(18.1f, 18.1f)
            moveTo(18.1f, 5.9f); lineTo(16.7f, 7.3f)
            moveTo(7.3f, 16.7f); lineTo(5.9f, 18.1f)
        }
    }

    val Editor: ImageVector by lazy {
        strokeIcon("SettingsEditor") {
            // Clean document lines + pen stroke
            moveTo(4.5f, 6.5f); horizontalLineTo(19.5f)
            moveTo(4.5f, 12f); horizontalLineTo(15.5f)
            moveTo(4.5f, 17.5f); horizontalLineTo(12f)
        }
    }

    val Window: ImageVector by lazy {
        strokeIcon("SettingsWindow") {
            roundedRect(3.5f, 4.5f, 17f, 15f, 2.4f)
            moveTo(3.5f, 9.5f); horizontalLineTo(20.5f)
        }
    }

    val NotesData: ImageVector by lazy {
        strokeIcon("SettingsNotesData") {
            // Clean folder outline
            moveTo(3.5f, 7f)
            curveTo(3.5f, 5.9f, 4.4f, 5f, 5.5f, 5f)
            horizontalLineTo(9.4f)
            lineTo(11.3f, 7.2f)
            horizontalLineTo(18.5f)
            curveTo(19.6f, 7.2f, 20.5f, 8.1f, 20.5f, 9.2f)
            verticalLineTo(17f)
            curveTo(20.5f, 18.1f, 19.6f, 19f, 18.5f, 19f)
            horizontalLineTo(5.5f)
            curveTo(4.4f, 19f, 3.5f, 18.1f, 3.5f, 17f)
            close()
        }
    }

    val Shortcuts: ImageVector by lazy {
        strokeIcon("SettingsShortcuts") {
            // Classic Command symbol (⌘)
            moveTo(9f, 9f); horizontalLineTo(15f); verticalLineTo(15f); horizontalLineTo(9f); close()
            moveTo(9f, 9f); verticalLineTo(6.75f); curveTo(9f, 5.51f, 7.99f, 4.5f, 6.75f, 4.5f)
            curveTo(5.51f, 4.5f, 4.5f, 5.51f, 4.5f, 6.75f); curveTo(4.5f, 7.99f, 5.51f, 9f, 6.75f, 9f); horizontalLineTo(9f)
            moveTo(15f, 9f); horizontalLineTo(17.25f); curveTo(18.49f, 9f, 19.5f, 7.99f, 19.5f, 6.75f)
            curveTo(19.5f, 5.51f, 18.49f, 4.5f, 17.25f, 4.5f); curveTo(16.01f, 4.5f, 15f, 5.51f, 15f, 6.75f); verticalLineTo(9f)
            moveTo(15f, 15f); verticalLineTo(17.25f); curveTo(15f, 18.49f, 16.01f, 19.5f, 17.25f, 19.5f)
            curveTo(18.49f, 19.5f, 19.5f, 18.49f, 19.5f, 17.25f); curveTo(19.5f, 16.01f, 18.49f, 15f, 17.25f, 15f); horizontalLineTo(15f)
            moveTo(9f, 15f); horizontalLineTo(6.75f); curveTo(5.51f, 15f, 4.5f, 16.01f, 4.5f, 17.25f)
            curveTo(4.5f, 18.49f, 5.51f, 19.5f, 6.75f, 19.5f); curveTo(7.99f, 19.5f, 9f, 18.49f, 9f, 17.25f); verticalLineTo(15f)
        }
    }

    val About: ImageVector by lazy {
        strokeIcon("SettingsAbout") {
            circle(12f, 12f, 8.2f)
            moveTo(12f, 11.3f); verticalLineTo(16f)
            moveTo(12f, 8.2f); verticalLineTo(8.3f)
        }
    }
}

private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    val k = r * 0.5522848f
    moveTo(cx, cy - r)
    curveTo(cx + k, cy - r, cx + r, cy - k, cx + r, cy)
    curveTo(cx + r, cy + k, cx + k, cy + r, cx, cy + r)
    curveTo(cx - k, cy + r, cx - r, cy + k, cx - r, cy)
    curveTo(cx - r, cy - k, cx - k, cy - r, cx, cy - r)
    close()
}

private fun PathBuilder.roundedRect(x: Float, y: Float, w: Float, h: Float, r: Float) {
    moveTo(x + r, y)
    horizontalLineTo(x + w - r)
    quadTo(x + w, y, x + w, y + r)
    verticalLineTo(y + h - r)
    quadTo(x + w, y + h, x + w - r, y + h)
    horizontalLineTo(x + r)
    quadTo(x, y + h, x, y + h - r)
    verticalLineTo(y + r)
    quadTo(x, y, x + r, y)
    close()
}

private inline fun strokeIcon(
    name: String,
    strokeWidth: Float = 1.75f,
    crossinline draw: PathBuilder.() -> Unit,
): ImageVector =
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
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = { draw() },
        )
    }.build()
