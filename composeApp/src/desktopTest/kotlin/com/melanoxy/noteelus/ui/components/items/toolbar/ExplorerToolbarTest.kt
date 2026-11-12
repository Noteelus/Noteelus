@file:OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.components.items.toolbar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.LeftRightSelector
import com.melanoxy.noteelus.ui.components.scroller.DefaultToolbarScrollbarStyle
import com.melanoxy.noteelus.ui.components.scroller.ThumbStyle
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.theme.CoralOrangeColor
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SnowWhiteColor
import com.melanoxy.noteelus.ui.theme.StormGrayColor
import kotlinx.coroutines.Dispatchers
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.explorer_sort_by_date
import noteelus.composeapp.generated.resources.explorer_sort_by_name
import org.jetbrains.compose.resources.stringResource
import java.util.Locale
import javax.swing.SwingUtilities
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ExplorerToolbarTest {

    private val defaultLocale = Locale.getDefault()
    private lateinit var app: EditorTestApp
    private lateinit var scene: ImageComposeScene
    private var frameNanos = 0L

    private val expectedFrenchButtons = listOf(
        "Nouveau conteneur",
        "Nouveau dossier",
        "Nouvelle note",
        "Copier",
        "Couper",
        "Coller",
        "Renommer",
        "Supprimer",
        "Monter",
        "Descendre",
        "Montrer la note ouverte",
        "Tout déplier",
        "Tout replier",
    )

    private val expectedEnglishButtons = listOf(
        "New container",
        "New folder",
        "New note",
        "Copy",
        "Cut",
        "Paste",
        "Rename",
        "Delete",
        "Move up",
        "Move down",
        "Show the open note",
        "Expand all",
        "Collapse all",
    )

    // A function, because the default scrollbar style is a composable
    @Composable
    private fun toolbarStyle() = ResponsiveToolbarStyle(
        iconSize = SmallIconSize,
        iconTint = StormGrayColor,
        spacerTint = Color.Gray,
        backgroundIconColor = SnowWhiteColor.copy(alpha = 0.4f),
        iconTintAccent = CoralOrangeColor,
        backgroundIconAccentColor = SnowWhiteColor,
        toolbarPadding = SmallPadding,
        backgroundToolbarColor = Color.Transparent,
        scrollbarStyle = DefaultToolbarScrollbarStyle().copy(
            thumbStyle = ThumbStyle(
                shape = RoundedCornerShape(4.dp),
                unhoverColor = CoralOrangeColor,
                hoverColor = CoralOrangeColor,
            )
        )
    )

    @BeforeTest
    fun setUp() {
        app = EditorTestApp()
    }

    @AfterTest
    fun tearDown() {
        closeScene()
        app.close()
        Locale.setDefault(defaultLocale)
    }

    private fun closeScene() {
        if (::scene.isInitialized) {
            SwingUtilities.invokeAndWait { scene.close() }
        }
    }

    private fun composeToolbar(locale: Locale) {
        closeScene()
        Locale.setDefault(locale)
        SwingUtilities.invokeAndWait {
            scene = ImageComposeScene(
                width = 1200,
                height = 200,
                density = Density(1f),
                coroutineContext = Dispatchers.Main
            ) {
                NoteeTheme {
                    Box(Modifier.fillMaxWidth().background(Color.White)) {
                        ResponsiveToolbar(
                            items = app.sharedComponentViewModel.actionBarUiState.explorerToolItem,
                            responsiveToolbarStyle = toolbarStyle()
                        )
                    }
                }
            }
        }
        render()
    }

    private fun composeSortSelector(locale: Locale) {
        closeScene()
        Locale.setDefault(locale)
        SwingUtilities.invokeAndWait {
            scene = ImageComposeScene(
                width = 400,
                height = 100,
                density = Density(1f),
                coroutineContext = Dispatchers.Main
            ) {
                NoteeTheme {
                    LeftRightSelector(
                        leftLabel = stringResource(Res.string.explorer_sort_by_name),
                        rightLabel = stringResource(Res.string.explorer_sort_by_date),
                        onLeftClick = {},
                        onRightClick = {}
                    )
                }
            }
        }
        render()
    }

    private fun render() = onUi {
        repeat(3) {
            frameNanos += 16_000_000L
            scene.render(frameNanos)
        }
    }

    private fun buttonContentDescriptions(): List<String> = onUi {
        scene.semanticsOwners.flatMap { allNodes(it.rootSemanticsNode) }
            .filter { it.config.getOrNull(SemanticsProperties.ContentDescription) != null }
            .sortedBy { it.boundsInRoot.left }
            .map { it.config[SemanticsProperties.ContentDescription].first() }
    }

    private fun selectorTexts(): List<String> = onUi {
        scene.semanticsOwners.flatMap { allNodes(it.rootSemanticsNode) }
            .filter { it.config.getOrNull(SemanticsProperties.Text) != null }
            .sortedBy { it.boundsInRoot.left }
            .map { it.config[SemanticsProperties.Text].first().text }
    }

    private fun allNodes(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.flatMap { allNodes(it) }

    private fun <T> onUi(block: () -> T): T {
        var result: Result<T>? = null
        SwingUtilities.invokeAndWait { result = runCatching(block) }
        return result!!.getOrThrow()
    }

    @Test
    fun nonSpacerButtonsHaveExpectedContentDescriptionInToolbarOrder() {
        composeToolbar(Locale.FRANCE)
        assertEquals(expectedFrenchButtons, buttonContentDescriptions())

        composeToolbar(Locale.US)
        assertEquals(expectedEnglishButtons, buttonContentDescriptions())
    }

    @Test
    fun sortSelectorReadsNomAndDateInFrenchAndNameAndDateInEnglish() {
        composeSortSelector(Locale.FRANCE)
        assertEquals(listOf("Nom", "Date"), selectorTexts())

        composeSortSelector(Locale.US)
        assertEquals(listOf("Name", "Date"), selectorTexts())
    }
}
