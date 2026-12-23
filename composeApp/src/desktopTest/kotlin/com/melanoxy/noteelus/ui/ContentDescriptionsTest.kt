package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import com.melanoxy.noteelus.ui.components.items.CustomSnackbar
import com.melanoxy.noteelus.ui.components.items.toolbar.DefaultResponsiveToolbarStyle
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbar
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItem
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// What a screen reader says of an icon is in the language of the app: French on a French phone. The
// pass of 14 November on the owner's Pixel heard « Expand node », « Collapse node », « Bookmark »,
// « ALERT » and « Search »
class ContentDescriptionsTest {

    private val deviceLocale = Locale.getDefault()

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() = Locale.setDefault(deviceLocale)

    // The words those icons had, and the names of the animations and the drawings they were read from
    private val englishLiterals = setOf(
        "Expand node", "Collapse node", "Bookmark", "ALERT", "Search", "Clear search", "More options",
        "MENU", "SETTINGS", "MAXIMIZE_MINIMIZE", "Save", "icon", "iconShadow",
    )

    // The source: a description is a string of the resources, never a literal
    @Test
    fun noDescriptionInTheSourceIsALiteral() {
        val comments = Regex("""/\*.*?\*/|//[^\n]*""", RegexOption.DOT_MATCHES_ALL)
        val literalDescription = Regex("""contentDescription\s*=\s*([^\n]*)""")
        val positionalDescription = Regex("""\bIcon\(\s*[\w.]+(?:\([^)]*\))?\s*,\s*"""")
        val found = mutableListOf<String>()
        RepoPaths.kotlinFiles("commonMain").forEach { file ->
            val code = comments.replace(file.readText(), "")
            literalDescription.findAll(code).forEach { match ->
                val value = match.groupValues[1]
                if ('"' in value && "stringResource" !in value) found += "${file.name}: contentDescription = ${value.trim()}"
            }
            positionalDescription.findAll(code).forEach { found += "${file.name}: ${it.value.trim()}…" }
            // A drawing's or an animation's own name is English
            if (Regex("""contentDescription\s*=\s*(?:animatedIconAnimation|item\.icon)\.name""").containsMatchIn(code)) {
                found += "${file.name}: a description read from an enum's or a drawing's name"
            }
        }
        assertEquals(emptyList(), found, "descriptions that are not words of the app's resources")
    }

    private fun TestScene.descriptions(): List<String> {
        val found = mutableListOf<String>()
        allBoundsOf { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.let { found += it }
            false
        }
        return found
    }

    // The window as it is composed, in French: a folder closed then open, a favourite note, the
    // search bar, the bars with their menu and their gear; the toolbar's overflow, the snackbar's
    // alert. None of the descriptions is one of those words, and the French ones are there
    @Test
    fun theComposedAppDescribesItsIconsInFrench() = runBlocking<Unit> {
        val app = EditorTestApp()
        try {
            val (_, notes) = app.folder("Voyages", "Favorite" to "texte", "Simple" to "texte")
            app.noteRepository.setFavorite(notes[0].id, true)
            app.settle()
            val all = mutableListOf<String>()

            TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
                // The menu button opens the explorer, at the left of the notes
                val menu: (androidx.compose.ui.semantics.SemanticsNode) -> Boolean = {
                    it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Ouvrir ou fermer l'explorateur") == true
                }
                app.waitUntil("the menu button is there") { screen.boundsOf(menu) != null }
                screen.clickOn(menu)
                app.waitUntil("the explorer shows the folder") { screen.descriptions().contains("Déplier") }
                all += screen.descriptions()
                // The row of the explorer, on the left: the tabs show the same titles
                // Once the panel has opened to its end
                app.settle()
                screen.clockMillis += 5_000
                app.settle()
                val row = screen.texts.filter { it.first == "Voyages" }.minBy { it.second.left }.second
                screen.clickAt(row.center.x, row.center.y)
                try {
                    app.waitUntil("the folder is open") { screen.descriptions().contains("Note en favori") }
                } catch (e: AssertionError) {
                    throw AssertionError("${e.message}; described: ${screen.descriptions().distinct()}; texts: ${screen.texts.map { it.first }.distinct()}")
                }
                app.settle()
                screen.clockMillis += 5_000
                app.settle()
                all += screen.descriptions()
            }

            // The toolbar's overflow: too narrow for its items, the rest is behind « ⋮ »
            TestScene {
                NoteeTheme {
                    Column(Modifier.fillMaxSize()) {
                        ResponsiveToolbar(
                            modifier = Modifier.width(60.dp),
                            items = List(6) { ToolbarItem(icon = ActionbarIconPack.Trash, action = {}) } +
                                ToolbarItem(icon = ActionbarIconPack.Bookmark, action = {}),
                            responsiveToolbarStyle = DefaultResponsiveToolbarStyle(),
                        )
                    }
                }
            }.use { screen ->
                app.settle()
                all += screen.descriptions()
            }

            // The snackbar that says something went wrong, with its animated alert
            TestScene { NoteeTheme { CustomSnackbar(message = "Un message") } }.use { screen ->
                app.settle()
                all += screen.descriptions()
            }

            val english = all.filter { it in englishLiterals }
            assertTrue(english.isEmpty(), "English words read to a French phone: $english")
            listOf("Déplier", "Replier", "Note en favori", "Rechercher", "Plus d'options", "Alerte", "Ouvrir ou fermer l'explorateur").forEach { word ->
                assertTrue(word in all, "« $word » is not described anywhere (found: ${all.distinct().sorted()})")
            }
        } finally {
            app.close()
        }
    }
}
