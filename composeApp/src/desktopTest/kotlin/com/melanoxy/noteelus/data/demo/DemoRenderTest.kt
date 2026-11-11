package com.melanoxy.noteelus.data.demo

import androidx.compose.runtime.LaunchedEffect
import com.melanoxy.noteelus.data.local.domain.model.AppLanguage
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.selftest.OffScreenScene
import com.melanoxy.noteelus.selftest.Picture
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeApi.NoteeApiStatus
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.theme.AppLanguageEnvironment
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

// The reference note and two others drawn off screen as the pane draws them, in both themes, on a
// wide window and at a phone's width, the pictures decoded from their files. The frames are written
// to build/demo-renders for a person to look at: a showcase has to look good, which no assert says
class DemoRenderTest {

    private val folder = Files.createTempDirectory("demo-files").toFile()
    private val app = EditorTestApp().apply { fileStorageManager.folder = folder.path }
    private val out = File("build/demo-renders").apply { mkdirs() }

    @AfterTest
    fun closeApp() {
        app.close()
        folder.deleteRecursively()
    }

    @Test
    fun threeNotesLookRightInBothThemesAndWidths() = runBlocking {
        app.apiFetcher.answers["api.open-meteo.com"] =
            """{"current":{"time":"2026-11-11T21:00","interval":900,"temperature_2m":16.4,"wind_speed_10m":12.6}}"""
        DemoContent.create(app.noteRepository, app.fileStorageManager)
        // The picture library reads the files from the disk
        app.fileStorageManager.files.forEach { (path, bytes) -> File(path).apply { parentFile.mkdirs() }.writeBytes(bytes) }

        val notes = app.noteRepository.getNotesTreeFlow().first().allNotes
        listOf("Syntaxe en un coup d'œil" to "syntaxe", "Lisbonne : le programme" to "lisbonne", "Budget du mois" to "budget").forEach { (title, name) ->
            val note = notes.single { it.title == title }
            app.noteRepository.noteEditorSession.openNote(note.id)
            app.waitUntil("$title is in the pane") {
                app.renderedItems.isNotEmpty() && app.renderedItems.all { it.key.startsWith("${app.bufferId}:") }
            }
            app.renderedItems.filterIsInstance<CompositionItem.Api>().forEach { app.ui { it.uiState.onRefresh() } }
            app.waitUntil("$title's apis answered", 10_000) {
                app.renderedItems.filterIsInstance<CompositionItem.Api>().all { it.uiState.status == NoteeApiStatus.Answered }
            }
            for (theme in listOf(ThemeMode.Light, ThemeMode.Dark)) for (width in listOf(800, 400)) {
                val picture = write(drawn(title, width, theme), "$name-$width-${theme.name.lowercase()}")
                val inked = picture.inkedShare()
                val brightness = picture.brightness()
                assertTrue(inked > 0.02 && picture.colourCount() > 32, "$title at $width is blank")
                if (theme == ThemeMode.Dark) assertTrue(brightness < 0.4, "$title at $width: the dark pane is light ($brightness)")
                else assertTrue(brightness > 0.6, "$title at $width: the light pane is dark ($brightness)")
            }
        }
    }

    // The whole note, once its title is drawn and its pictures had time to decode
    private suspend fun drawn(title: String, width: Int, theme: ThemeMode): Picture =
        OffScreenScene(width, 9_000) {
            AppLanguageEnvironment(AppLanguage.French) {
                NoteeTheme(themeMode = theme) {
                    val colors = Notee.colors
                    LaunchedEffect(colors) { app.appearanceState.publish(colors) }
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
        }.use { scene ->
            app.waitUntil("the pane shows « $title »'s first title", 10_000) { scene.texts.isNotEmpty() }
            Thread.sleep(2_500)
            scene.picture()
        }

    // Writes the frame without the empty pane under the note, whole and in slices a reader can open,
    // and gives that part. The pane's frame runs down both sides: the rows are read inside it
    private fun write(picture: Picture, name: String): Picture {
        val inside = 16 until picture.width - 16
        val background = picture.pixels[(picture.height - 1) * picture.width + picture.width / 2]
        var bottom = picture.height - 1
        while (bottom > 0 && inside.all { picture.pixels[bottom * picture.width + it] == background }) bottom--
        val height = minOf(picture.height, bottom + 24)
        val image = BufferedImage(picture.width, height, BufferedImage.TYPE_INT_ARGB)
        image.setRGB(0, 0, picture.width, height, picture.pixels, 0, picture.width)
        ImageIO.write(image, "png", File(out, "$name.png"))
        val slice = 1_100
        (0 until height step slice).forEachIndexed { index, top ->
            ImageIO.write(image.getSubimage(0, top, picture.width, minOf(slice, height - top)), "png", File(out, "$name-${index + 1}.png"))
        }
        return Picture(picture.width, height, picture.pixels.copyOf(picture.width * height))
    }
}
