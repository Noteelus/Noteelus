package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.AppLanguage
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

// Réglages' Langue, Thème, Fond sombre and Couleur d'accent each store what is clicked
class SettingsAppearanceTest {

    private val app = EditorTestApp()
    private val deviceLocale = Locale.getDefault()

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun tearDown() {
        app.close()
        Locale.setDefault(deviceLocale)
    }

    private fun text(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == value } == true
    }

    private fun described(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(value) == true
    }

    private fun TestScene.tap(matches: (SemanticsNode) -> Boolean) {
        scrollIntoView(matches)
        clickOn(matches)
    }

    @Test
    fun eachChoiceIsStored() = runBlocking {
        val preferences = app.userPreferencesRepository
        TestScene {
            NoteeTheme {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = preferences,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                )
            }
        }.use { screen ->
            app.settle()
            // Sections start collapsed by default
            assertTrue(screen.boundsOf(text("Sombre")) == null, "Apparence should start collapsed")
            assertTrue(screen.boundsOf(text("Langue")) == null, "Général should start collapsed")

            // Expand Apparence and store choices
            screen.tap(text("Apparence"))
            app.waitUntil("Apparence expands") {
                screen.clockMillis += 100L
                screen.renderFrame()
                screen.boundsOf(text("Sombre"))?.height?.let { it > 10f } == true
            }
            repeat(5) {
                screen.clockMillis += 100L
                screen.renderFrame()
            }
            screen.tap(text("Sombre"))
            app.waitUntil("Sombre is stored") { preferences.userPreferencesFlow.first().themeMode == ThemeMode.Dark }

            screen.tap(text("Encre"))
            app.waitUntil("Encre is stored") { preferences.userPreferencesFlow.first().darkBackground == DarkBackground.Ink }

            screen.tap(described("Violet"))
            app.waitUntil("Violet is stored") { preferences.userPreferencesFlow.first().accentColor == AccentColor.Violet }

            // Collapse Apparence again and verify it hides
            screen.tap(text("Apparence"))
            app.waitUntil("Apparence collapses") {
                screen.clockMillis += 100L
                screen.renderFrame()
                screen.boundsOf(text("Sombre")) == null
            }

            // Expand Général and change language
            screen.tap(text("Général"))
            app.waitUntil("Général expands") {
                screen.clockMillis += 100L
                screen.renderFrame()
                screen.boundsOf(text("Langue"))?.height?.let { it > 10f } == true
            }
            repeat(5) {
                screen.clockMillis += 100L
                screen.renderFrame()
            }
            screen.tap(text("Langue"))
            app.waitUntil("language dropdown opens") { screen.boundsOf(text("English")) != null }
            screen.clickOn(text("English"))
            app.waitUntil("English is stored") { preferences.userPreferencesFlow.first().language == AppLanguage.English }
            preferences.setLanguage(AppLanguage.System)
        }
    }

    // « Animer les GIF »: the line under it says the state the switch is in, not one position's
    // rule. On, it read « Désactivé, … » (the Pixel pass, 14 November)
    @Test
    fun theLineUnderAnimerLesGifSaysTheStateItIsIn() = runBlocking<Unit> {
        val preferences = app.userPreferencesRepository
        val on = "Activé, un GIF s'anime dans la note"
        val off = "Désactivé, un GIF montre sa première image"
        TestScene {
            NoteeTheme {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = preferences,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                )
            }
        }.use { screen ->
            preferences.setAnimateGifs(true)
            app.settle()
            screen.tap(text("Apparence"))
            app.waitUntil("Apparence expands for GIF row") { screen.boundsOf(text("Animer les GIF")) != null }
            screen.scrollIntoView(text("Animer les GIF"))
            app.waitUntil("the line of the switch on") { screen.allBoundsOf(text(on)).isNotEmpty() }
            assertTrue(screen.allBoundsOf(text(off)).isEmpty(), "a switch that is on says it is off")

            preferences.setAnimateGifs(false)
            app.waitUntil("the line of the switch off") { screen.allBoundsOf(text(off)).isNotEmpty() }
            assertTrue(screen.allBoundsOf(text(on)).isEmpty(), "a switch that is off says it is on")
            preferences.setAnimateGifs(true)
        }
    }

    @Test
    fun renderCollapsibleSettingsPreviewWhenRequested() {
        if (System.getenv("NOTEELUS_CAPTURE_SETTINGS_PREVIEW") != "1") return
        val out = File("build/settings-preview").apply { mkdirs() }
        for ((suffix, mode) in listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)) {
            TestScene(width = 1480, height = 1480, density = 2f) {
                NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                    val sidePanelBg = if (Notee.colors.isDark) Notee.colors.headerBg else androidx.compose.ui.graphics.Color(0xFFF4F5F8)
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Notee.colors.windowBg)
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        // Left: all sections collapsed inside the Mac side panel surface
                        Box(
                            Modifier
                                .width(320.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                                .background(sidePanelBg)
                                .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(14.dp))
                                .padding(horizontal = 8.dp),
                        ) {
                            SettingsScreen(
                                onClose = {},
                                userPreferencesRepository = app.userPreferencesRepository,
                                noteRepository = app.noteRepository,
                                sharedComponentViewModel = app.sharedComponentViewModel,
                                fileStorageManager = app.fileStorageManager,
                                background = androidx.compose.ui.graphics.Color.Transparent,
                                inSidePanel = true,
                            )
                        }
                        // Right: Apparence expanded inside the Mac side panel surface
                        Box(
                            Modifier
                                .width(320.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                                .background(sidePanelBg)
                                .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(14.dp))
                                .padding(horizontal = 8.dp),
                        ) {
                            SettingsScreen(
                                onClose = {},
                                userPreferencesRepository = app.userPreferencesRepository,
                                noteRepository = app.noteRepository,
                                sharedComponentViewModel = app.sharedComponentViewModel,
                                fileStorageManager = app.fileStorageManager,
                                background = androidx.compose.ui.graphics.Color.Transparent,
                                inSidePanel = true,
                                initialExpandedSections = setOf(SettingsSection.APPEARANCE),
                            )
                        }
                    }
                }
            }.use { scene ->
                repeat(15) {
                    scene.clockMillis += 24L
                    scene.renderFrame()
                }
                File(out, "settings-collapsible-$suffix.png").writeBytes(scene.png())
            }
        }
    }
}
