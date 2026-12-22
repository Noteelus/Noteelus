package com.melanoxy.noteelus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeDetails.NoteeDetails
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteTabStateItem
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTabContent
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTabUiState
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.window.MacTitleBar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.lock_padlock
import org.jetbrains.compose.resources.getString
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

// The bars' small elements drawn off screen in both themes, at a Retina density, for their design
// (docs/design/menus.md): the padlock's hover and tooltip, the tab bar, a :::details section. Written
// to build/bar-pictures, to look at. Asserts nothing
class BarPicturesTest {

    private val folder = File("build/bar-pictures").apply { mkdirs() }
    private val scale = 2f

    private fun hasDescription(words: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(words) == true
    }

    // Draws one picture in each theme, cut to x, y, width, height in dp
    private fun shoot(
        name: String,
        widthDp: Int,
        heightDp: Int,
        crop: IntArray? = null,
        act: TestScene.() -> Unit = {},
        content: @Composable () -> Unit,
    ) {
        for ((theme, mode) in listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)) {
            val scene = TestScene((widthDp * scale).toInt(), (heightDp * scale).toInt(), scale) {
                NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) { content() }
            }
            try {
                scene.renderFrame()
                Thread.sleep(300)
                scene.clockMillis += 5_000
                scene.renderFrame()
                scene.act()
                scene.clockMillis += 5_000
                scene.renderFrame()
                Thread.sleep(100)
                scene.renderFrame()
                val image = ImageIO.read(ByteArrayInputStream(scene.png()))
                val out = if (crop == null) image else image.getSubimage(
                    (crop[0] * scale).toInt(), (crop[1] * scale).toInt(), (crop[2] * scale).toInt(), (crop[3] * scale).toInt(),
                )
                val rgb = BufferedImage(out.width, out.height, BufferedImage.TYPE_INT_RGB)
                rgb.createGraphics().apply {
                    setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                    drawImage(out, 0, 0, null)
                    dispose()
                }
                ImageIO.write(rgb, "png", File(folder, "$name-$theme.png"))
            } finally {
                scene.close()
            }
        }
    }

    // The pointer rests on the padlock of the Mac's title band, near the window's right edge, until
    // its tooltip shows
    @Test
    fun padlock() = shoot("bar-01-padlock", 800, 160, crop = intArrayOf(500, 0, 300, 100), act = {
        val label = runBlocking { getString(Res.string.lock_padlock) }
        val padlock = boundsOf(hasDescription(label))!!
        hoverAt(padlock.center.x, padlock.center.y)
        renderFrame()
        Thread.sleep(1_500)
        clockMillis += 5_000
        renderFrame()
        Thread.sleep(200)
    }) {
        Box(Modifier.fillMaxSize().background(Notee.colors.cardBg)) {
            MacTitleBar(isAlwaysOnTop = false, onTogglePin = {}, onLock = {})
        }
    }

    private val tabs = listOf("Courses", "Idées", "Projets").mapIndexed { index, title ->
        NoteTabStateItem(index = index, noteId = index + 1L, title = title, selected = index == 1)
    }

    @Composable
    private fun TabBar() {
        val state = remember {
            NoteeTabUiState(
                tabListStateFlow = MutableStateFlow(tabs),
                onTabClick = {},
                onAdditionalTabAction = {},
            )
        }
        Column(Modifier.fillMaxSize().background(Notee.colors.cardBg)) {
            NoteeTabContent(noteeTabUiState = state, withDriveWarning = false)
        }
    }

    // The tab bar, the pointer after the last tab where the « + » shows
    @Test
    fun tabBarNewNote() = shoot("bar-02-tabs-new-note", 800, 120, crop = intArrayOf(0, 0, 800, 64), act = {
        val last = boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Projets" } == true }!!
        hoverAt(last.right + 16f * 2, last.center.y)
        renderFrame()
        Thread.sleep(1_200)
        renderFrame()
    }) { TabBar() }

    // Narrow tab bar with overflowing tabs beside the maximize/minimize icon
    @Test
    fun tabBarOverflowFade() = shoot("bar-03-tabs-overflow", 360, 80, crop = intArrayOf(0, 0, 360, 48), act = {
        val clipped = boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Finaliser la validation" } == true }
        if (clipped != null) {
            hoverAt(clipped.left + 20f * scale, clipped.center.y)
            renderFrame()
            Thread.sleep(300)
            renderFrame()
        }
    }) {
        val overflowTabs = listOf(
            "Idées rapides",
            "Notes de réunion",
            "Finaliser la validation",
            "Archivage",
        ).mapIndexed { index, title ->
            NoteTabStateItem(index = index, noteId = index + 1L, title = title, selected = index == 2)
        }
        val state = remember {
            NoteeTabUiState(
                tabListStateFlow = MutableStateFlow(overflowTabs),
                onTabClick = {},
                onAdditionalTabAction = {},
            )
        }
        Column(Modifier.width(340.dp).background(Notee.colors.cardBg)) {
            NoteeTabContent(noteeTabUiState = state, withDriveWarning = false)
        }
    }

    // The menu of a tab that is not the open one, on a right click
    @Test
    fun tabMenu() = shoot("bar-04-tab-menu", 800, 300, crop = intArrayOf(0, 0, 360, 220), act = {
        val tab = boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Courses" } == true }!!
        rightClickAt(tab.center.x, tab.center.y)
        renderFrame()
        Thread.sleep(300)
        repeat(3) { renderFrame(); clockMillis += 2_000 }
    }) {
        val state = remember {
            NoteeTabUiState(tabListStateFlow = MutableStateFlow(tabs), onTabClick = {}, onAdditionalTabAction = {})
        }
        Column(Modifier.fillMaxSize().background(Notee.colors.cardBg)) {
            NoteeTabContent(noteeTabUiState = state, withDriveWarning = false, onTabMenuAction = { _, _ -> })
        }
    }

    // A :::details section in the rendered pane, open, with a section inside it
    @Composable
    private fun Section(isOpenAtFirst: Boolean) {
        var isOpen by remember { mutableStateOf(isOpenAtFirst) }
        var isInnerOpen by remember { mutableStateOf(true) }
        val body = NoteeStyle().copy(fontWeight = FontWeight.Normal, fontSize = 14.sp, color = Notee.colors.text)
        Column(Modifier.fillMaxSize().background(Notee.colors.cardBg).padding(20.dp)) {
            Text("Avant la section, un paragraphe de la note.", style = body, modifier = Modifier.padding(bottom = 12.dp))
            NoteeDetails(title = AnnotatedString("Collapse this"), isOpen = isOpen, onOpenChange = { isOpen = it }) {
                Column {
                    Text("Ce que la section garde, sur deux lignes au moins pour voir où elle s'arrête quand elle est ouverte.", style = body)
                    Text("- une ligne de liste", style = body, modifier = Modifier.padding(top = 8.dp))
                    Box(Modifier.padding(top = 10.dp)) {
                        NoteeDetails(title = AnnotatedString("Une section dedans"), isOpen = isInnerOpen, onOpenChange = { isInnerOpen = it }) {
                            Text("Ce que garde la section intérieure.", style = body)
                        }
                    }
                }
            }
            Text("Après la section, la note continue.", style = body, modifier = Modifier.padding(top = 12.dp).fillMaxWidth())
        }
    }

    @Test
    fun sectionOpen() = shoot("details-01-open", 800, 360, crop = intArrayOf(0, 0, 800, 330)) { Section(isOpenAtFirst = true) }

    @Test
    fun sectionClosed() = shoot("details-02-closed", 800, 160, crop = intArrayOf(0, 0, 800, 150)) { Section(isOpenAtFirst = false) }

    @Test
    fun sectionAtAPhonesWidth() = shoot("details-03-phone", 400, 420) { Section(isOpenAtFirst = true) }

    // The phone's bottom bar: its long part and its menu sign must stand out of the bar in both themes
    @Test
    fun thePhonesBottomBar() = shoot("bar-05-phone-bottom-bar", 400, 50) {
        com.melanoxy.noteelus.ui.components.items.actionBar.MobileActionBar(
            modifier = Modifier.fillMaxSize(),
            actionBarUiState = com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState(
                actionStateItems = emptyList(),
                explorerToolItem = emptyList(),
                onActionClick = {},
                explorerEventSharedFlow = kotlinx.coroutines.flow.MutableSharedFlow(),
            ),
        )
    }
}
