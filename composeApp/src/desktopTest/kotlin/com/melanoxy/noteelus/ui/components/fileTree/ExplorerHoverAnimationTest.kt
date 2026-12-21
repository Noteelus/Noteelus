package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class ExplorerHoverAnimationTest {

    private val defaultLocale = Locale.getDefault()

    @BeforeTest
    fun setFrench() {
        Locale.setDefault(Locale.FRANCE)
    }

    @AfterTest
    fun restoreLocale() {
        Locale.setDefault(defaultLocale)
    }

    private fun TestScene.advance(ms: Long, stepMs: Long = 16L) {
        var remaining = ms
        while (remaining > 0L) {
            val step = minOf(remaining, stepMs)
            clockMillis += step
            renderFrame()
            remaining -= step
        }
    }

    private fun colorDistance(a: Color, b: Color): Float =
        abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue)

    private fun maxBlueMinusRed(screen: TestScene, xRange: IntRange, yRange: IntRange): Float {
        var best = -1f
        for (y in yRange) {
            for (x in xRange) {
                val c = screen.colorAt(x, y)
                val v = c.blue - c.red
                if (v > best) best = v
            }
        }
        return best
    }

    private fun maxRedMinusBlue(screen: TestScene, xRange: IntRange, yRange: IntRange): Float {
        var best = -1f
        for (y in yRange) {
            for (x in xRange) {
                val c = screen.colorAt(x, y)
                val v = c.red - c.blue
                if (v > best) best = v
            }
        }
        return best
    }

    private fun averageBg(screen: TestScene, xRange: IntRange, y: Int): Color {
        var r = 0f
        var g = 0f
        var b = 0f
        var count = 0
        for (x in xRange) {
            val c = screen.colorAt(x, y)
            r += c.red
            g += c.green
            b += c.blue
            count++
        }
        return Color(r / count, g / count, b / count, 1f)
    }

    @Test
    fun hoverAnimatesContainerGradientPillAndTrailingIconWake(): Unit = runBlocking {
        val app = EditorTestApp(defaultSpaceName = null)
        try {
            app.userPreferencesRepository.setThemeMode(ThemeMode.Dark)
            app.userPreferencesRepository.setDarkBackground(DarkBackground.Graphite)
            app.noteRepository.ensureDefaultSpace("Personnel")

            val containerId = app.noteRepository.createContainer("Inbox", ContainerColor.Blue)
            val folderId = app.noteRepository.createFolder(FolderEntity(name = "Travail", containerId = containerId))
            app.noteRepository.createNote(NotePlace.Folder(folderId), "AlphaNote", "one", Uuid.random().toString())
            app.noteRepository.createNote(NotePlace.Folder(folderId), "BetaNote", "two", Uuid.random().toString())
            val gammaId = app.noteRepository.createNote(NotePlace.Folder(folderId), "GammaNote", "three", Uuid.random().toString())
            val rootFolderId = app.noteRepository.createFolder(FolderEntity(name = "HorsConteneur", containerId = null))
            app.noteRepository.createNote(NotePlace.Folder(rootFolderId), "RootNote", "outside", Uuid.random().toString())

            app.userPreferencesRepository.setExplorerOpenFolderIds(
                folderIds = setOf(folderId, rootFolderId),
                containerIds = setOf(containerId),
            )
            // Keep GammaNote open so AlphaNote and BetaNote are unselected
            app.noteRepository.noteEditorSession.openNote(gammaId)

            TestScene(width = 320, height = 500, isDrawnByTheTestOnlyAtFirst = true) {
                NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite) {
                    Column(Modifier.fillMaxSize().background(Notee.colors.cardBg)) {
                        ExplorerContent(app.sharedComponentViewModel.actionBarUiState)
                    }
                }
            }.use { screen ->
                app.waitUntil("tree rows rendered") {
                    screen.renderFrame()
                    screen.texts.any { it.first == "AlphaNote" } &&
                        screen.texts.any { it.first == "BetaNote" } &&
                        screen.texts.any { it.first == "GammaNote" } &&
                        screen.texts.any { it.first == "RootNote" }
                }

                fun bounds(title: String) = screen.texts.first { it.first == title }.second
                val alpha = bounds("AlphaNote")
                val beta = bounds("BetaNote")
                val gamma = bounds("GammaNote")
                val rootNote = bounds("RootNote")

                // Find the container vertical bar X so we sample strictly to the right of it
                val barRightX = (8 until alpha.left.toInt()).last { x ->
                    val c = screen.colorAt(x, alpha.center.y.toInt())
                    c.blue - c.red > 0.15f
                }

                val alphaIconX = (barRightX + 20) until (alpha.left.toInt() + 2)
                val alphaIconY = (alpha.top.toInt() - 2)..(alpha.bottom.toInt() + 2)
                val betaIconX = (barRightX + 20) until (beta.left.toInt() + 2)
                val betaIconY = (beta.top.toInt() - 2)..(beta.bottom.toInt() + 2)
                val rootIconX = (rootNote.left.toInt() - 24) until (rootNote.left.toInt() + 2)
                val rootIconY = (rootNote.top.toInt() - 2)..(rootNote.bottom.toInt() + 2)

                fun iconCentroidX(xRange: IntRange, yRange: IntRange, bg: Color): Float {
                    var weightSum = 0f
                    var xWeightSum = 0f
                    for (y in yRange) {
                        for (x in xRange) {
                            val d = colorDistance(screen.colorAt(x, y), bg)
                            if (d > 0.25f) {
                                weightSum += d
                                xWeightSum += x * d
                            }
                        }
                    }
                    return if (weightSum > 0f) xWeightSum / weightSum else 0f
                }

                val alphaIconSampleX = (alpha.left.toInt() - 22) until (alpha.left.toInt() - 1)

                // Rest state baseline (no hover)
                screen.hoverAt(5f, 5f)
                screen.advance(300L)
                val restPanelBg = screen.colorAt(300, alpha.center.y.toInt())
                val restAlphaIndentBg = screen.colorAt(barRightX + 8, alpha.center.y.toInt())
                val restAlphaRightBg = screen.colorAt(308, alpha.center.y.toInt())
                val restAlphaIconX = iconCentroidX(alphaIconSampleX, alphaIconY, restPanelBg)
                val restAlphaIconBlue = maxBlueMinusRed(screen, alphaIconSampleX, alphaIconY)
                val restGammaBarBlue = maxBlueMinusRed(screen, (barRightX + 2) until (barRightX + 12), gamma.top.toInt()..gamma.bottom.toInt())
                val restGammaBg = screen.colorAt(240, gamma.center.y.toInt())
                assertTrue(restAlphaIconBlue < 0.08f, "AlphaNote icon should be neutral at rest, got $restAlphaIconBlue")

                // 1. Hover AlphaNote inside Blue container and settle
                screen.hoverAt(alpha.center.x, alpha.center.y)
                screen.renderFrame()
                screen.advance(260L)

                val hoveredAlphaIconBlue = maxBlueMinusRed(screen, alphaIconSampleX, alphaIconY)
                val hoveredAlphaIconX = iconCentroidX(alphaIconSampleX, alphaIconY, screen.colorAt(alpha.right.toInt() + 14, alpha.top.toInt() - 2))
                assertTrue(
                    hoveredAlphaIconBlue > restAlphaIconBlue + 0.15f,
                    "Hovered AlphaNote icon should tint toward container Blue (rest=$restAlphaIconBlue, hovered=$hoveredAlphaIconBlue)",
                )
                assertTrue(
                    hoveredAlphaIconX - restAlphaIconX >= 1.2f,
                    "Hovered AlphaNote icon should slide right by at least 1.2px (rest=$restAlphaIconX, hovered=$hoveredAlphaIconX)",
                )

                // Pill should be visibly stronger near the left/title than at the far right edge (fade gradient),
                // and leave the indent whitespace between the container bar and the pill unshaded.
                val hoveredAlphaIndentBg = screen.colorAt(barRightX + 8, alpha.center.y.toInt())
                val hoveredAlphaPillMidBg = averageBg(screen, (alpha.right.toInt() + 12)..(alpha.right.toInt() + 36), alpha.top.toInt() - 2)
                val hoveredAlphaRightBg = screen.colorAt(310, alpha.top.toInt() - 2)
                val midDiff = colorDistance(hoveredAlphaPillMidBg, restPanelBg)
                val rightDiff = colorDistance(hoveredAlphaRightBg, restPanelBg)
                val indentDiff = colorDistance(hoveredAlphaIndentBg, restAlphaIndentBg)
                assertTrue(
                    midDiff > 0.05f,
                    "Hovered pill near the row text should be visibly tinted (midDiff=$midDiff, mid=$hoveredAlphaPillMidBg, rest=$restPanelBg)",
                )
                assertTrue(
                    rightDiff < midDiff * 0.45f,
                    "Hover pill should fade smoothly toward transparent on the right edge (midDiff=$midDiff, rightDiff=$rightDiff)",
                )
                assertTrue(
                    indentDiff < 0.02f,
                    "Indent whitespace left of the pill should stay unshaded (indentDiff=$indentDiff, " +
                        "barRightX=$barRightX, alphaLeft=${alpha.left}, rest=$restAlphaIndentBg, hovered=$hoveredAlphaIndentBg)",
                )

                // 2. Move pointer from AlphaNote to BetaNote: mid-transition wake should keep partial tint on AlphaNote
                screen.hoverAt(beta.center.x, beta.center.y)
                screen.renderFrame()
                screen.advance(48L)

                val wakeAlphaIconBlue = maxBlueMinusRed(screen, alphaIconX, alphaIconY)
                val risingBetaIconBlue = maxBlueMinusRed(screen, betaIconX, betaIconY)
                assertTrue(
                    wakeAlphaIconBlue > restAlphaIconBlue + 0.05f && wakeAlphaIconBlue < hoveredAlphaIconBlue,
                    "AlphaNote icon should retain a fading trailing wake ~48ms after pointer exit " +
                        "(rest=$restAlphaIconBlue, wake=$wakeAlphaIconBlue, hovered=$hoveredAlphaIconBlue)",
                )
                assertTrue(
                    risingBetaIconBlue > 0.05f,
                    "BetaNote icon should already be ramping toward container Blue ~48ms after pointer enter (got $risingBetaIconBlue)",
                )

                // After full exit + enter settle, AlphaNote returns cleanly to rest and BetaNote is tinted
                screen.advance(360L)
                val afterAlphaIconBlue = maxBlueMinusRed(screen, alphaIconSampleX, alphaIconY)
                val afterAlphaIconX = iconCentroidX(alphaIconSampleX, alphaIconY, restPanelBg)
                val afterAlphaPillMidBg = averageBg(screen, (alpha.right.toInt() + 12)..(alpha.right.toInt() + 36), alpha.top.toInt() - 2)
                assertTrue(
                    abs(afterAlphaIconBlue - restAlphaIconBlue) < 0.02f,
                    "AlphaNote icon should return cleanly to rest (rest=$restAlphaIconBlue, after=$afterAlphaIconBlue)",
                )
                assertTrue(
                    abs(afterAlphaIconX - restAlphaIconX) < 0.5f,
                    "AlphaNote icon should slide cleanly back to rest (rest=$restAlphaIconX, after=$afterAlphaIconX)",
                )
                assertTrue(
                    colorDistance(afterAlphaPillMidBg, restAlphaRightBg) < 0.02f,
                    "AlphaNote hover pill should fade completely back to panel background",
                )

                // 3. Hover RootNote outside any container: icon tints toward Coral app accent
                val restRootIconRed = maxRedMinusBlue(screen, rootIconX, rootIconY)
                screen.hoverAt(rootNote.center.x, rootNote.center.y)
                screen.renderFrame()
                screen.advance(260L)
                val hoveredRootIconRed = maxRedMinusBlue(screen, rootIconX, rootIconY)
                assertTrue(
                    hoveredRootIconRed > restRootIconRed + 0.15f,
                    "Hovered RootNote outside container should tint toward Coral accent (rest=$restRootIconRed, hovered=$hoveredRootIconRed)",
                )

                // 4. Hover the already-open/selected note (GammaNote): selection bg and accent bar stay intact
                screen.hoverAt(gamma.center.x, gamma.center.y)
                screen.renderFrame()
                screen.advance(260L)
                val hoveredGammaBarBlue = maxBlueMinusRed(screen, (barRightX + 2) until (barRightX + 12), gamma.top.toInt()..gamma.bottom.toInt())
                val hoveredGammaBg = screen.colorAt(240, gamma.center.y.toInt())
                assertTrue(
                    hoveredGammaBarBlue > 0.15f && abs(hoveredGammaBarBlue - restGammaBarBlue) < 0.05f,
                    "Selected note accent bar must stay intact while hovered (rest=$restGammaBarBlue, hovered=$hoveredGammaBarBlue)",
                )
                assertEquals(restGammaBg, hoveredGammaBg, "Selected note background must stay intact while hovered")
            }
        } finally {
            app.close()
        }
    }

    @Test
    fun renderLightAndDarkHoverPreviews(): Unit = runBlocking {
        val outDir = File("build").apply { mkdirs() }
        for ((name, mode) in listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)) {
            val app = EditorTestApp(withVault = true, defaultSpaceName = null)
            try {
                app.userPreferencesRepository.setThemeMode(mode)
                app.userPreferencesRepository.setDarkBackground(DarkBackground.Graphite)
                app.noteRepository.ensureDefaultSpace("Personnel")

                val myNoteId = app.noteRepository.createContainer("myNote", ContainerColor.Coral)
                app.noteRepository.createNote(NotePlace.Container(myNoteId), "Favoris web", "Liens utiles", Uuid.random().toString())
                app.noteRepository.createNote(NotePlace.Container(myNoteId), "Idea Noteelus", "Studio C", Uuid.random().toString())

                val exemplesId = app.noteRepository.createContainer("Exemples", ContainerColor.Green)
                val voyagesId = app.noteRepository.createFolder(FolderEntity(name = "Voyages", containerId = exemplesId))
                app.noteRepository.createNote(NotePlace.Folder(voyagesId), "Lisbonne : le programme", "Jour 1", Uuid.random().toString())
                val japonId = app.noteRepository.createNote(NotePlace.Folder(voyagesId), "Carnet de voyage", "Tokyo", Uuid.random().toString())
                app.noteRepository.createNote(NotePlace.Folder(voyagesId), "La valise", "Adaptateur", Uuid.random().toString())
                app.noteRepository.createNote(NotePlace.Folder(voyagesId), "Budget du voyage", "Vols", Uuid.random().toString())

                val rootFolderId = app.noteRepository.createFolder(FolderEntity(name = "HorsConteneur", containerId = null))
                app.noteRepository.createNote(NotePlace.Folder(rootFolderId), "Note libre", "Texte", Uuid.random().toString())

                app.userPreferencesRepository.setExplorerOpenFolderIds(
                    folderIds = setOf(voyagesId, rootFolderId),
                    containerIds = setOf(myNoteId, exemplesId),
                )
                app.noteRepository.noteEditorSession.openNote(japonId)

                TestScene(width = 640, height = 1080, density = 2f, isDrawnByTheTestOnlyAtFirst = true) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Column(Modifier.fillMaxSize().background(Notee.colors.cardBg)) {
                            ExplorerContent(app.sharedComponentViewModel.actionBarUiState)
                        }
                    }
                }.use { screen ->
                    app.waitUntil("preview rows rendered") {
                        screen.renderFrame()
                        screen.texts.any { it.first == "La valise" } &&
                            screen.texts.any { it.first == "Budget du voyage" } &&
                            screen.texts.any { it.first == "Note libre" }
                    }
                    val valise = screen.texts.first { it.first == "La valise" }.second
                    val budget = screen.texts.first { it.first == "Budget du voyage" }.second

                    // Hover "La valise" to full settle, then glide to "Budget du voyage" and capture mid-wake
                    screen.hoverAt(valise.center.x, valise.center.y)
                    screen.renderFrame()
                    screen.advance(260L)
                    screen.hoverAt(budget.center.x, budget.center.y)
                    screen.renderFrame()
                    screen.advance(64L)

                    val png = screen.pngAtTheClock()
                    File(outDir, "explorer-hover-preview-$name.png").writeBytes(png)
                }
            } finally {
                app.close()
            }
        }
    }
}
