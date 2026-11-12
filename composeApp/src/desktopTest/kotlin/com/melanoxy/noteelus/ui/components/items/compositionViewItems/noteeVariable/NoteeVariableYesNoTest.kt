package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// A yes/no field with a long description at a phone's width: the description wraps and the
// Oui | Non control is whole, inside the screen
class NoteeVariableYesNoTest {

    private fun check(widthDp: Int, description: String) {
        TestScene(widthDp, 300) {
            NoteeTheme {
                NoteeVariable(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    uiState = NoteeVariableUiState(
                        editType = "edit",
                        inputType = "bool",
                        onValueChange = {},
                        name = "budget",
                        label = AnnotatedString(description),
                        value = "true",
                    ),
                )
            }
        }.use { scene ->
            scene.renderFrame()
            Thread.sleep(200)
            scene.renderFrame()
            val yes = assertNotNull(scene.texts.firstOrNull { it.first == "Oui" || it.first == "Yes" }, "no Oui at $widthDp")
            val no = assertNotNull(scene.texts.firstOrNull { it.first == "Non" || it.first == "No" }, "no Non at $widthDp")
            assertTrue(no.second.right <= widthDp - 16f, "Non is cut at $widthDp: ${no.second}")
            // Whole words, side by side: a control squeezed to nothing still has its texts, without room
            assertTrue(yes.second.width >= 12f && no.second.width >= 12f, "the control is squeezed at $widthDp: ${yes.second}, ${no.second}")
            assertTrue(yes.second.right <= no.second.left, "Oui runs into Non at $widthDp")
            val description = assertNotNull(scene.texts.firstOrNull { it.first.contains("?") }, "no description at $widthDp")
            assertTrue(description.second.right <= yes.second.left, "the description runs under the control at $widthDp")
            assertEquals(yes.second.center.y.toInt() / 10, no.second.center.y.toInt() / 10, "the control is in two lines")
        }
    }

    private val long = "Budget validé par le client après la réunion de cadrage de novembre ?"

    @Test
    fun at360() = check(360, long)

    @Test
    fun at400() = check(400, long)

    @Test
    fun theShortDescriptionIsWholeToo() = check(400, "Billets réservés ?")
}
