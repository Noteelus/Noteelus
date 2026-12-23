package com.melanoxy.noteelus.core.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Dedicated Tabler-outline icons for Keychain ("Trousseau") containers, entry kinds,
 * TOTP 2FA timer, password generator, concealed copy, and desktop Auto-Type.
 */
object KeychainIcons {

    private fun outline(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            paths.forEach { path ->
                addPath(
                    pathData = addPathNodes(path),
                    fill = SolidColor(Color.Transparent),
                    stroke = SolidColor(Color(0xFF000000)),
                    strokeLineWidth = 1.85f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                    strokeLineMiter = 4f,
                )
            }
        }.build()

    // Rounded keyhole badge icon for Trousseau / Keychain containers
    val ShieldKey: ImageVector by lazy {
        ImageVector.Builder(
            name = "KeychainShieldKey",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = addPathNodes(
                    "M3 8 a5 5 0 0 1 5 -5 h8 a5 5 0 0 1 5 5 v8 a5 5 0 0 1 -5 5 h-8 a5 5 0 0 1 -5 -5 Z " +
                        "M10.35 12.54 A3.2 3.2 0 1 1 13.65 12.54 L13.65 16.05 A1.65 1.65 0 0 1 10.35 16.05 Z"
                ),
                pathFillType = PathFillType.EvenOdd,
                fill = SolidColor(Color(0xFF000000)),
            )
        }.build()
    }

    // Globe / web login badge
    val KeychainLogin: ImageVector by lazy {
        outline(
            "KeychainLogin",
            "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0",
            "M3.6 9h16.8",
            "M3.6 15h16.8",
            "M11.5 3a17 17 0 0 0 0 18",
            "M12.5 3a17 17 0 0 1 0 18",
        )
    }

    // Credit / bank card
    val KeychainCard: ImageVector by lazy {
        outline(
            "KeychainCard",
            "M3 5m0 3a3 3 0 0 1 3 -3h12a3 3 0 0 1 3 3v8a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3z",
            "M3 10l18 0",
            "M7 15l.01 0",
            "M11 15l2 0",
        )
    }

    // Secure note / API key document
    val KeychainSecret: ImageVector by lazy {
        outline(
            "KeychainSecret",
            "M14 3v4a1 1 0 0 0 1 1h4",
            "M17 21h-10a2 2 0 0 1 -2 -2v-14a2 2 0 0 1 2 -2h7l5 5v11a2 2 0 0 1 -2 2z",
            "M9 13h6",
            "M9 17h4",
        )
    }

    // Clock / TOTP 2FA timer
    val TotpTimer: ImageVector by lazy {
        outline(
            "KeychainTotpTimer",
            "M12 12m-9 0a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
            "M12 7v5l3 3",
        )
    }

    // Sparkles / wand for password generator
    val PasswordDice: ImageVector by lazy {
        outline(
            "KeychainPasswordDice",
            "M16 18a2 2 0 0 1 2 2a2 2 0 0 1 2 -2a2 2 0 0 1 -2 -2a2 2 0 0 1 -2 2zm0 -12a2 2 0 0 1 2 2a2 2 0 0 1 2 -2a2 2 0 0 1 -2 -2a2 2 0 0 1 -2 2zm-7 12a6 6 0 0 1 6 -6a6 6 0 0 1 -6 -6a6 6 0 0 1 -6 6a6 6 0 0 1 6 6z",
        )
    }

    // Copy secret to clipboard
    val CopySecret: ImageVector by lazy {
        outline(
            "KeychainCopySecret",
            "M7 7m0 2.667a2.667 2.667 0 0 1 2.667 -2.667h8.666a2.667 2.667 0 0 1 2.667 2.667v8.666a2.667 2.667 0 0 1 -2.667 2.667h-8.666a2.667 2.667 0 0 1 -2.667 -2.667z",
            "M4.012 16.737a2.005 2.005 0 0 1 -1.012 -1.737v-10c0 -1.1 .9 -2 2 -2h10c.75 0 1.158 .385 1.5 1",
        )
    }

    // Keyboard icon for Auto-Type
    val AutoTypeKeyboard: ImageVector by lazy {
        outline(
            "KeychainAutoTypeKeyboard",
            "M2 6m0 2a2 2 0 0 1 2 -2h16a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-16a2 2 0 0 1 -2 -2z",
            "M6 10l0 .01",
            "M10 10l0 .01",
            "M14 10l0 .01",
            "M18 10l0 .01",
            "M6 14l0 .01",
            "M18 14l0 .01",
            "M10 14l4 .01",
        )
    }

    // Shield check for Security Audit
    val SecurityAudit: ImageVector by lazy {
        outline(
            "KeychainSecurityAudit",
            "M11.46 20.846a12 12 0 0 1 -7.96 -14.846a12 12 0 0 0 8.5 -3a12 12 0 0 0 8.5 3a12 12 0 0 1 -.09 7.06",
            "M15 19l2 2l4 -4",
        )
    }

    // External link / open URL
    val ExternalUrl: ImageVector by lazy {
        outline(
            "KeychainExternalUrl",
            "M12 6h-6a2 2 0 0 0 -2 2v10a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-6",
            "M11 13l9 -9",
            "M15 4h5v5",
        )
    }

    // Refresh / regenerate
    val Refresh: ImageVector by lazy {
        outline(
            "KeychainRefresh",
            "M20 11a8.1 8.1 0 0 0 -15.5 -2m-.5 -4v4h4",
            "M4 13a8.1 8.1 0 0 0 15.5 2m.5 4v-4h-4",
        )
    }
}
