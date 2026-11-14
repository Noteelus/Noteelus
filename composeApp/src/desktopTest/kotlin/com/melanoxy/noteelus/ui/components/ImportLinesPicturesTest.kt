package com.melanoxy.noteelus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.CustomSnackbar
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.MaxPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.import_sealed_clash
import noteelus.composeapp.generated.resources.import_sealed_done
import noteelus.composeapp.generated.resources.import_sealed_here
import noteelus.composeapp.generated.resources.import_sealed_incomplete
import noteelus.composeapp.generated.resources.import_sealed_key_damaged
import noteelus.composeapp.generated.resources.import_sealed_newer
import noteelus.composeapp.generated.resources.import_sealed_no_key
import noteelus.composeapp.generated.resources.import_sealed_no_room
import noteelus.composeapp.generated.resources.import_zip_too_big
import noteelus.composeapp.generated.resources.import_zip_unreadable
import noteelus.composeapp.generated.resources.import_zip_unsafe
import noteelus.composeapp.generated.resources.snackbar_notes_imported
import org.jetbrains.compose.resources.getString
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

// The lines Importer says for a zip with an encrypted container (docs/design/encrypted-containers.md,
// lot K6), drawn as the snackbar shows them, in French, in both themes, at a desktop's and a phone's
// width: asserts nothing, the pictures in docs/design/encrypted-containers/k6/ are what it makes
class ImportLinesPicturesTest {

    private val folder = File("../docs/design/encrypted-containers/k6").apply { mkdirs() }
    private val scale = 2f
    private val locale = Locale.getDefault()
    private val themes = listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)

    @BeforeTest
    fun inFrench() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun back() = Locale.setDefault(locale)

    @Test
    fun theLinesOfAnImportAreDrawn() = runBlocking<Unit> {
        val name = "Coffre"
        val lines = listOf(
            "${getString(Res.string.snackbar_notes_imported, 1)}. ${getString(Res.string.import_sealed_done, name)}" to true,
            getString(Res.string.import_sealed_done, name) to true,
            getString(Res.string.import_sealed_here, name) to false,
            getString(Res.string.import_sealed_no_key, name) to false,
            getString(Res.string.import_sealed_key_damaged, name) to false,
            getString(Res.string.import_sealed_newer, name) to false,
            getString(Res.string.import_sealed_incomplete, name) to false,
            getString(Res.string.import_sealed_clash, name) to false,
            getString(Res.string.import_sealed_no_room, name) to false,
            getString(Res.string.import_zip_unreadable, "Sauvegarde.zip") to false,
            getString(Res.string.import_zip_unsafe, "Sauvegarde.zip") to false,
            getString(Res.string.import_zip_too_big, "Sauvegarde.zip") to false,
        )
        // Two pictures of six lines each: all twelve do not fit one phone's screen
        val groups = listOf("1-lines" to lines.take(6), "2-lines" to lines.drop(6))
        for ((picture, group) in groups) for ((theme, mode) in themes) for ((suffix, size) in listOf("" to (800 to 600), "-phone" to (380 to 1_000))) {
            val scene = TestScene((size.first * scale).toInt(), (size.second * scale).toInt(), scale) {
                CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(size.first.dp, size.second.dp)) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            Column(
                                Modifier.fillMaxSize().padding(horizontal = MaxPadding, vertical = 12.dp),
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                group.forEach { (line, isSuccess) -> CustomSnackbar(message = line, isSuccess = isSuccess) }
                            }
                        }
                    }
                }
            }
            scene.use {
                repeat(4) { scene.renderFrame(); Thread.sleep(150); scene.clockMillis += 3_000 }
                scene.renderFrame()
                val image = ImageIO.read(ByteArrayInputStream(scene.png()))
                val rgb = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
                rgb.createGraphics().apply {
                    setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                    drawImage(image, 0, 0, null)
                    dispose()
                }
                ImageIO.write(rgb, "png", File(folder, "$picture$suffix-$theme.png"))
            }
        }
    }
}
