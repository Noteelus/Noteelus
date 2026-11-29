@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneIsTouch
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NoteeVariableLayoutTest {

    private fun nodesOf(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.flatMap(::nodesOf)

    private fun allNodes(scene: ImageComposeScene): List<SemanticsNode> =
        scene.semanticsOwners.flatMap { nodesOf(it.unmergedRootSemanticsNode) }

    private fun textNode(scene: ImageComposeScene, text: String): SemanticsNode =
        assertNotNull(
            allNodes(scene).firstOrNull { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            },
            "Missing text node '$text'"
        )

    private fun editableNode(scene: ImageComposeScene, text: String): SemanticsNode =
        assertNotNull(
            allNodes(scene).firstOrNull { node ->
                node.config.getOrNull(SemanticsProperties.EditableText)?.text == text
            },
            "Missing editable node '$text'"
        )

    private fun textLayoutOf(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.first()
    }

    private fun renderVariable(
        widthDp: Int,
        isTouch: Boolean,
        uiState: NoteeVariableUiState,
        inspect: (ImageComposeScene) -> Unit,
    ) {
        val scene = ImageComposeScene(width = widthDp, height = 600, density = Density(1f)) {
            CompositionLocalProvider(LocalPaneIsTouch provides isTouch) {
                NoteeTheme {
                    NoteeVariable(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        uiState = uiState,
                    )
                }
            }
        }
        try {
            scene.render()
            scene.render()
            inspect(scene)
        } finally {
            scene.close()
        }
    }

    @Test
    fun mobilePortraitWidthsStackAndAlignFlushAcrossAllVariableTypes() {
        val widths = listOf(360, 393, 412, 430)
        val names = listOf("age", "budget_mensuel_vacances")

        for (widthDp in widths) {
            for (name in names) {
                val expectedHeader = "${name.uppercase()} :"

                // String field
                renderVariable(
                    widthDp = widthDp,
                    isTouch = true,
                    uiState = NoteeVariableUiState(
                        editType = "edit",
                        inputType = "str",
                        onValueChange = {},
                        name = name,
                        label = AnnotatedString("Montant prévu"),
                        value = "42",
                    ),
                ) { scene ->
                    val nameNode = textNode(scene, expectedHeader)
                    val nameBounds = nameNode.boundsInRoot
                    val nameLayout = textLayoutOf(nameNode)
                    val inputBounds = editableNode(scene, "42").boundsInRoot

                    assertTrue(
                        inputBounds.top >= nameBounds.bottom - 1f,
                        "str '$name' at ${widthDp}dp should stack: input=$inputBounds name=$nameBounds"
                    )
                    assertTrue(
                        inputBounds.left <= nameBounds.left + 18f,
                        "str '$name' at ${widthDp}dp should align flush left: input=$inputBounds name=$nameBounds"
                    )
                    assertTrue(
                        inputBounds.width >= (widthDp - 32f) - 40f,
                        "str '$name' at ${widthDp}dp should take full pane width: input=$inputBounds"
                    )
                    assertTrue(
                        inputBounds.right <= widthDp - 16f,
                        "str '$name' at ${widthDp}dp overflows right padding: input=$inputBounds"
                    )
                    assertFalse(nameLayout.multiParagraph.didExceedMaxLines, "str '$name' at ${widthDp}dp truncated")
                    assertTrue(
                        nameLayout.layoutInput.style.lineHeight.value >= nameLayout.layoutInput.style.fontSize.value,
                        "str '$name' at ${widthDp}dp lineHeight < fontSize: ${nameLayout.layoutInput.style}"
                    )
                }

                // Choice field
                renderVariable(
                    widthDp = widthDp,
                    isTouch = true,
                    uiState = NoteeVariableUiState(
                        editType = "edit",
                        inputType = "choice",
                        onValueChange = {},
                        name = name,
                        label = AnnotatedString("Magasin"),
                        value = "marché",
                        options = listOf("marché", "supérette"),
                    ),
                ) { scene ->
                    val nameNode = textNode(scene, expectedHeader)
                    val nameBounds = nameNode.boundsInRoot
                    val nameLayout = textLayoutOf(nameNode)
                    val inputBounds = editableNode(scene, "marché").boundsInRoot

                    assertTrue(
                        inputBounds.top >= nameBounds.bottom - 1f,
                        "choice '$name' at ${widthDp}dp should stack: input=$inputBounds name=$nameBounds"
                    )
                    assertTrue(
                        inputBounds.left <= nameBounds.left + 18f,
                        "choice '$name' at ${widthDp}dp should align flush left: input=$inputBounds name=$nameBounds"
                    )
                    assertTrue(
                        inputBounds.width >= (widthDp - 32f) - 40f,
                        "choice '$name' at ${widthDp}dp should take full pane width: input=$inputBounds"
                    )
                    assertTrue(
                        inputBounds.right <= widthDp - 16f,
                        "choice '$name' at ${widthDp}dp overflows right padding: input=$inputBounds"
                    )
                    assertFalse(nameLayout.multiParagraph.didExceedMaxLines, "choice '$name' at ${widthDp}dp truncated")
                    assertTrue(
                        nameLayout.layoutInput.style.lineHeight.value >= nameLayout.layoutInput.style.fontSize.value,
                        "choice '$name' at ${widthDp}dp lineHeight < fontSize"
                    )
                }

                // Bool field
                renderVariable(
                    widthDp = widthDp,
                    isTouch = true,
                    uiState = NoteeVariableUiState(
                        editType = "edit",
                        inputType = "bool",
                        onValueChange = {},
                        name = name,
                        label = AnnotatedString("Courses faites ?"),
                        value = "true",
                    ),
                ) { scene ->
                    val nameNode = textNode(scene, expectedHeader)
                    val nameBounds = nameNode.boundsInRoot
                    val labelBounds = textNode(scene, "Courses faites ?").boundsInRoot
                    val yesBounds = textNode(scene, "Oui").boundsInRoot
                    val noBounds = textNode(scene, "Non").boundsInRoot

                    assertTrue(
                        labelBounds.top >= nameBounds.bottom - 1f,
                        "bool '$name' at ${widthDp}dp should stack: label=$labelBounds name=$nameBounds"
                    )
                    assertTrue(
                        abs(labelBounds.left - nameBounds.left) <= 2f,
                        "bool '$name' at ${widthDp}dp label should align flush with name: label=$labelBounds name=$nameBounds"
                    )
                    assertTrue(
                        yesBounds.top >= nameBounds.bottom - 1f && noBounds.right <= widthDp - 16f,
                        "bool '$name' at ${widthDp}dp control out of bounds: yes=$yesBounds no=$noBounds"
                    )
                    assertTrue(yesBounds.width >= 12f && noBounds.width >= 12f, "bool '$name' at ${widthDp}dp squeezed")
                }
            }
        }
    }

    @Test
    fun mediumDesktopPaneWithLongNameStacksAutomaticallySoInputIsNotCrushed() {
        val longName = "nom_de_variable_tres_long"
        val expectedHeader = "${longName.uppercase()} :"

        renderVariable(
            widthDp = 420,
            isTouch = false,
            uiState = NoteeVariableUiState(
                editType = "edit",
                inputType = "str",
                onValueChange = {},
                name = longName,
                label = AnnotatedString("Libellé"),
                value = "valeur",
            ),
        ) { scene ->
            val nameNode = textNode(scene, expectedHeader)
            val nameBounds = nameNode.boundsInRoot
            val nameLayout = textLayoutOf(nameNode)
            val inputBounds = editableNode(scene, "valeur").boundsInRoot

            assertTrue(inputBounds.top >= nameBounds.bottom - 1f, "str should stack at 420dp with long name")
            assertTrue(inputBounds.width >= 200f, "str input was crushed: $inputBounds")
            assertTrue(inputBounds.right <= 420f - 16f, "str input overflows right edge: $inputBounds")
            assertTrue(
                nameLayout.layoutInput.style.lineHeight.value >= nameLayout.layoutInput.style.fontSize.value,
                "wrapped long name lines overlap: ${nameLayout.layoutInput.style}"
            )
        }

        renderVariable(
            widthDp = 420,
            isTouch = false,
            uiState = NoteeVariableUiState(
                editType = "edit",
                inputType = "choice",
                onValueChange = {},
                name = longName,
                label = AnnotatedString("Choix"),
                value = "option A",
                options = listOf("option A", "option B"),
            ),
        ) { scene ->
            val nameBounds = textNode(scene, expectedHeader).boundsInRoot
            val inputBounds = editableNode(scene, "option A").boundsInRoot

            assertTrue(inputBounds.top >= nameBounds.bottom - 1f, "choice should stack at 420dp with long name")
            assertTrue(inputBounds.width >= 200f, "choice input was crushed: $inputBounds")
            assertTrue(inputBounds.right <= 420f - 16f, "choice input overflows right edge: $inputBounds")
        }

        renderVariable(
            widthDp = 420,
            isTouch = false,
            uiState = NoteeVariableUiState(
                editType = "edit",
                inputType = "bool",
                onValueChange = {},
                name = longName,
                label = AnnotatedString("Activer l'option ?"),
                value = "true",
            ),
        ) { scene ->
            val nameBounds = textNode(scene, expectedHeader).boundsInRoot
            val labelBounds = textNode(scene, "Activer l'option ?").boundsInRoot
            val yesBounds = textNode(scene, "Oui").boundsInRoot
            val noBounds = textNode(scene, "Non").boundsInRoot

            assertTrue(labelBounds.top >= nameBounds.bottom - 1f, "bool should stack at 420dp with long name")
            assertTrue(labelBounds.width >= 100f, "bool label was crushed: $labelBounds")
            assertTrue(yesBounds.width >= 12f && noBounds.width >= 12f && noBounds.right <= 420f - 16f)
        }
    }

    @Test
    fun ultraNarrowWidthStacksBoolDescriptionAboveWholeSwitch() {
        val widthDp = 200
        renderVariable(
            widthDp = widthDp,
            isTouch = true,
            uiState = NoteeVariableUiState(
                editType = "edit",
                inputType = "bool",
                onValueChange = {},
                name = "budget",
                label = AnnotatedString("Budget validé par le client après la réunion ?"),
                value = "true",
            ),
        ) { scene ->
            val description = textNode(scene, "Budget validé par le client après la réunion ?").boundsInRoot
            val yes = textNode(scene, "Oui").boundsInRoot
            val no = textNode(scene, "Non").boundsInRoot

            assertTrue(yes.top >= description.bottom - 1f, "switch should stack under description at 200dp")
            assertTrue(yes.width >= 12f && no.width >= 12f, "switch squeezed at 200dp: yes=$yes no=$no")
            assertTrue(yes.right <= no.left, "Oui overlaps Non at 200dp")
            assertTrue(no.right <= widthDp.toFloat(), "Non overflows 200dp: $no")
            assertEquals(yes.center.y.toInt() / 10, no.center.y.toInt() / 10, "Oui and Non must stay on one line")
        }
    }

    @Test
    fun emptyBoolLabelInStackedModeStartsFlushWithName() {
        renderVariable(
            widthDp = 360,
            isTouch = true,
            uiState = NoteeVariableUiState(
                editType = "edit",
                inputType = "bool",
                onValueChange = {},
                name = "fait",
                label = AnnotatedString(""),
                value = "false",
            ),
        ) { scene ->
            val nameBounds = textNode(scene, "FAIT :").boundsInRoot
            val yesBounds = textNode(scene, "Oui").boundsInRoot

            assertTrue(yesBounds.top >= nameBounds.bottom - 1f, "bool control should stack below name")
            assertTrue(
                yesBounds.left <= nameBounds.left + 20f,
                "empty-label bool should start flush near name.left: yes=$yesBounds name=$nameBounds"
            )
        }
    }

    @Test
    fun wideDesktopRemainsSideBySideForStandardNames() {
        renderVariable(
            widthDp = 800,
            isTouch = false,
            uiState = NoteeVariableUiState(
                editType = "edit",
                inputType = "str",
                onValueChange = {},
                name = "budget",
                label = AnnotatedString("Budget (€)"),
                value = "80",
            ),
        ) { scene ->
            val nameBounds = textNode(scene, "BUDGET :").boundsInRoot
            val inputBounds = editableNode(scene, "80").boundsInRoot
            assertTrue(inputBounds.left >= nameBounds.right - 1f, "str at 800dp should be side-by-side")
        }

        renderVariable(
            widthDp = 800,
            isTouch = false,
            uiState = NoteeVariableUiState(
                editType = "edit",
                inputType = "choice",
                onValueChange = {},
                name = "magasin",
                label = AnnotatedString("Magasin"),
                value = "marché",
                options = listOf("marché", "supérette"),
            ),
        ) { scene ->
            val nameBounds = textNode(scene, "MAGASIN :").boundsInRoot
            val inputBounds = editableNode(scene, "marché").boundsInRoot
            assertTrue(inputBounds.left >= nameBounds.right - 1f, "choice at 800dp should be side-by-side")
        }

        renderVariable(
            widthDp = 800,
            isTouch = false,
            uiState = NoteeVariableUiState(
                editType = "edit",
                inputType = "bool",
                onValueChange = {},
                name = "fait",
                label = AnnotatedString("Courses faites ?"),
                value = "true",
            ),
        ) { scene ->
            val nameBounds = textNode(scene, "FAIT :").boundsInRoot
            val labelBounds = textNode(scene, "Courses faites ?").boundsInRoot
            assertTrue(labelBounds.left >= nameBounds.right - 1f, "bool at 800dp should be side-by-side")
        }
    }
}
