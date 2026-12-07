package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.toolbar_media
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

// « Joindre des fichiers » at rest and while files are dragged over the window, in both themes, at a
// desktop window's width and a small one's, in French as the owner reads it: the dialog the toolbar's
// Média button asks for, drawn as the app draws it, into docs/design/attach-drop. Asserts that the
// dialog says what is dragged over it takes the files, for the rest it is there to be looked at
class AttachDropPicturesTest {

    private val folder = File("../docs/design/attach-drop").apply { mkdirs() }
    private val scale = 2f
    private val locale = Locale.getDefault()
    private val files = createTempDirectory().toFile()

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() {
        Locale.setDefault(locale)
        files.deleteRecursively()
    }

    private val themes = listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)
    private val sizes = listOf("" to (800 to 560), "-small" to (420 to 640))

    private fun write(scene: TestScene, name: String) {
        val image = ImageIO.read(ByteArrayInputStream(scene.png()))
        val rgb = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
        rgb.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            drawImage(image, 0, 0, null)
            dispose()
        }
        ImageIO.write(rgb, "png", File(folder, "$name.png"))
    }

    // Frames to the end of the animations, as a person looks at the window a moment later
    private fun TestScene.settle() {
        repeat(4) { renderFrame(); Thread.sleep(150); clockMillis += 3_000 }
        renderFrame()
    }

    @Composable
    private fun Themed(mode: ThemeMode, widthDp: Int, heightDp: Int, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(widthDp.dp, heightDp.dp)) {
            NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) { content() }
            }
        }
    }

    @Test
    fun theDialogAtRestAndWithFilesOverIt() = runBlocking {
        EditorTestApp().use { app ->
            app.ui { app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == Res.string.toolbar_media }.action!!() }
            app.waitUntil("the dialog is asked for") { app.noteeManager.dialogs.isNotEmpty() }
            val item = app.noteeManager.dialogs.last()
            val dragged = listOf(File(files, "devis.pdf").apply { writeText("pdf") }, File(files, "photo.png").apply { writeText("png") })
            for ((theme, mode) in themes) for ((suffix, size) in sizes) {
                TestScene((size.first * scale).toInt(), (size.second * scale).toInt(), scale) {
                    Themed(mode, size.first, size.second) {
                        NoteeDialogBox(
                            topCenterImageVector = item.topCenterImageVector,
                            dialogTitleResourceId = item.dialogTitleResourceId,
                            dialogTitleArgument = item.dialogTitleArgument,
                            dialogTextResourceId = item.dialogTextResourceId,
                            dialogTextArgument = item.dialogTextArgument,
                            dismissTextResourceId = item.dismissTextResourceId,
                            onDismissRequest = {},
                            confirmTextResourceId = item.confirmTextResourceId,
                            onConfirmation = {},
                            additionalButtonTextResourceId = item.additionalButtonTextResourceId,
                            onAdditionalButtonClicked = {},
                            sideBySideAdditionalButton = item.sideBySideAdditionalButton,
                            showCloseButton = item.showCloseButton ?: (item.dismissTextResourceId != null),
                            maxWidth = item.maxWidth,
                            additionalContent = item.additionalContent,
                            onFilesDropped = item.onFilesDropped,
                            dropTextResourceId = item.dropTextResourceId,
                        )
                    }
                }.use { scene ->
                    scene.settle()
                    write(scene, "1-rest$suffix-$theme")

                    // Over the dialog, then at the window's corner: the same, for the window takes them
                    scene.dragFilesTo(dragged, size.first * scale / 2, size.second * scale / 2)
                    scene.settle()
                    assertTrue(scene.texts.any { it.first == "Déposez les fichiers ici" }, "the dialog says it takes them")
                    write(scene, "2-over$suffix-$theme")
                    scene.dragLeaves()
                    scene.settle()
                    assertTrue(scene.texts.none { it.first == "Déposez les fichiers ici" }, "back as it was")
                }
            }
        }
    }
}
