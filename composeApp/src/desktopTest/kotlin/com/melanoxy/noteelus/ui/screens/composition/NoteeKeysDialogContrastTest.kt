@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.services.NoteeKeyInfo
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeKeys.NoteeKeysDialog
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeKeys.NoteeKeysUiState
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_keys_host
import noteelus.composeapp.generated.resources.composition_keys_key
import noteelus.composeapp.generated.resources.composition_keys_name
import noteelus.composeapp.generated.resources.composition_keys_sent_to
import org.jetbrains.compose.resources.getString
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertTrue

// Every field label, typed value and key line of the keys dialog must have a WCAG contrast ratio of
// at least 4.5 against the dialog background in both light and dark themes
class NoteeKeysDialogContrastTest {

    private fun nodesOf(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.flatMap(::nodesOf)

    private fun allNodes(scene: ImageComposeScene): List<SemanticsNode> =
        scene.semanticsOwners.flatMap { nodesOf(it.unmergedRootSemanticsNode) }

    private fun contrastRatio(a: Color, b: Color): Double {
        val l1 = maxOf(a.luminance(), b.luminance()).toDouble()
        val l2 = minOf(a.luminance(), b.luminance()).toDouble()
        return (l1 + 0.05) / (l2 + 0.05)
    }

    private fun textLayoutColor(node: SemanticsNode): Color {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.first().layoutInput.style.color
    }

    // The background colour inside a box is its most frequent pixel colour; the ink colour drawn
    // inside it is the pixel with the highest contrast against that background
    private fun drawnContrastIn(pixels: PixelMap, bounds: Rect, insetPx: Int = 0): Double {
        val left = (bounds.left.roundToInt() + insetPx).coerceIn(0, pixels.width - 1)
        val right = (bounds.right.roundToInt() - insetPx).coerceIn(left + 1, pixels.width)
        val top = (bounds.top.roundToInt() + insetPx).coerceIn(0, pixels.height - 1)
        val bottom = (bounds.bottom.roundToInt() - insetPx).coerceIn(top + 1, pixels.height)

        val counts = HashMap<Color, Int>()
        for (y in top until bottom) {
            for (x in left until right) {
                val c = pixels[x, y]
                counts[c] = (counts[c] ?: 0) + 1
            }
        }
        val background = counts.maxBy { it.value }.key
        var maxContrast = 1.0
        for (y in top until bottom) {
            for (x in left until right) {
                val c = contrastRatio(pixels[x, y], background)
                if (c > maxContrast) maxContrast = c
            }
        }
        return maxContrast
    }

    @Test
    fun labelsTypedTextAndKeyLinesReachMinimumContrastInLightAndDarkThemes() = runBlocking {
        val nameLabel = getString(Res.string.composition_keys_name)
        val hostLabel = getString(Res.string.composition_keys_host)
        val keyLabel = getString(Res.string.composition_keys_key)
        val sentTo = getString(Res.string.composition_keys_sent_to, "github", "api.github.com")

        val uiState = NoteeKeysUiState(
            canKeepKeys = true,
            keys = listOf(NoteeKeyInfo("github", "api.github.com")),
            name = "gitlab",
            host = "gitlab.com",
            onSave = { _, _, _ -> },
            onDelete = {},
            onDismiss = {}
        )

        listOf(ThemeMode.Light, ThemeMode.Dark).forEach { themeMode ->
            val dialogBg = if (themeMode == ThemeMode.Light) {
                lightNoteeColors().cardBg
            } else {
                darkNoteeColors(DarkBackground.Graphite).cardBg
            }

            val scene = ImageComposeScene(width = 800, height = 600, density = Density(1f)) {
                NoteeTheme(themeMode = themeMode, darkBackground = DarkBackground.Graphite) {
                    NoteeKeysDialog(uiState = uiState)
                }
            }
            try {
                fun checkContrast(stateLabel: String) {
                    val pixels = scene.render().toComposeImageBitmap().toPixelMap()
                    val nodes = allNodes(scene)

                    // Labels read from semantics layout style
                    listOf(nameLabel, hostLabel, keyLabel).forEach { labelText ->
                        val node = nodes.first { n ->
                            n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == labelText } == true
                        }
                        val color = textLayoutColor(node)
                        val ratio = contrastRatio(color, dialogBg)
                        assertTrue(
                            ratio >= 4.5,
                            "$themeMode ($stateLabel): label '$labelText' layout color $color has contrast $ratio < 4.5 against dialog background $dialogBg"
                        )
                    }

                    // Key line read from semantics layout style
                    val keyLineNode = nodes.first { n ->
                        n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == sentTo } == true
                    }
                    val keyLineColor = textLayoutColor(keyLineNode)
                    val keyLineRatio = contrastRatio(keyLineColor, dialogBg)
                    assertTrue(
                        keyLineRatio >= 4.5,
                        "$themeMode ($stateLabel): key line layout color $keyLineColor has contrast $keyLineRatio < 4.5 against dialog background $dialogBg"
                    )

                    // Resting label pixel contrast (the key field is empty, so its label rests in the field box)
                    val restingKeyNode = nodes.first { n ->
                        n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == keyLabel } == true
                    }
                    val restingRatio = drawnContrastIn(pixels, restingKeyNode.boundsInRoot)
                    assertTrue(
                        restingRatio >= 4.5,
                        "$themeMode ($stateLabel): resting label '$keyLabel' drawn contrast $restingRatio < 4.5"
                    )

                    // Typed values read from semantics layout style and rendered pixels
                    listOf("gitlab", "gitlab.com").forEach { value ->
                        val node = nodes.first { n ->
                            n.config.getOrNull(SemanticsProperties.EditableText)?.text == value
                        }
                        val color = textLayoutColor(node)
                        val layoutRatio = contrastRatio(color, dialogBg)
                        assertTrue(
                            layoutRatio >= 4.5,
                            "$themeMode ($stateLabel): typed value '$value' layout color $color has contrast $layoutRatio < 4.5 against dialog background $dialogBg"
                        )

                        // Inset past the OutlinedTextField border so only the interior text is read
                        val pixelRatio = drawnContrastIn(pixels, node.boundsInRoot, insetPx = 6)
                        assertTrue(
                            pixelRatio >= 4.5,
                            "$themeMode ($stateLabel): typed value '$value' drawn contrast $pixelRatio < 4.5"
                        )
                    }
                }

                checkContrast("unfocused")

                // Focus the first field so the focused label colour is also checked
                val firstField = allNodes(scene).first { n ->
                    n.config.getOrNull(SemanticsProperties.EditableText)?.text == "gitlab"
                }
                firstField.config.getOrNull(SemanticsActions.RequestFocus)?.action?.invoke()
                checkContrast("focused")
            } finally {
                scene.close()
            }
        }
    }
}
