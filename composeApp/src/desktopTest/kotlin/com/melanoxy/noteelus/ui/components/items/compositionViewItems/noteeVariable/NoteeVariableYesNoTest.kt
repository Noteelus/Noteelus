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
