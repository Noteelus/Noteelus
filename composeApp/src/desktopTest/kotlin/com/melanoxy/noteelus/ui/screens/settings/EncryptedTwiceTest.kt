package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.settings.SettingsCard
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSectionHeader
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.DarkBackground
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.MaxPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.drive_encrypted_twice_description
import com.melanoxy.noteelus.core.resources.drive_encrypted_twice_title
import com.melanoxy.noteelus.core.resources.drive_title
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
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

// Two devices encrypted the same container (docs/design/encrypted-containers.md, « What the review
// of the crossing on Drive changed »): the second one keeps its own out of Drive, and Réglages says
// so under the account, by the container's name. Drawn in both themes, at a desktop's and a phone's
// width, in French, into docs/design/encrypted-containers/k5
class EncryptedTwiceTest {

    private val folder = File("build/test-pictures/encrypted-containers/k5").apply { mkdirs() }
    private val scale = 2f
    private val locale = Locale.getDefault()
    private val at = Instant.parse("2026-11-13T21:40:00Z")

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() = Locale.setDefault(locale)

    private fun rows(keptOut: List<String>) = driveSettingsRows(
        account = DriveAccount.SignedIn("mathieu@example.com"),
        state = DriveSyncState.Synced(at),
        conflicts = emptyList(),
        onSignIn = {},
        onSyncNow = {},
        onSignOut = {},
        onOpenConflict = {},
        folderId = "dossier",
        keptOutOfDrive = keptOut,
    )

    @Test
    fun theSectionNamesEachContainerKeptOutOfDriveAndSaysWhatBecomesOfIt() = runBlocking<Unit> {
        TestScene { NoteeTheme { SettingsCard(*rows(listOf("Coffre", "Santé"))) } }.use { scene ->
            val said = scene.texts.map { it.first }
            assertTrue(getString(Res.string.drive_encrypted_twice_title, "Coffre") in said, "$said")
            assertTrue(getString(Res.string.drive_encrypted_twice_title, "Santé") in said, "$said")
            assertEquals(2, said.count { it == getString(Res.string.drive_encrypted_twice_description) })
        }
        TestScene { NoteeTheme { SettingsCard(*rows(emptyList())) } }.use { scene ->
            assertEquals(0, scene.texts.count { it.first == getString(Res.string.drive_encrypted_twice_description) })
        }
    }

    @Test
    fun theSectionIsDrawn() = runBlocking<Unit> {
        val title = getString(Res.string.drive_title)
        for ((theme, mode) in listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)) for ((suffix, size) in listOf("" to (800 to 420), "-phone" to (380 to 520))) {
            val scene = TestScene((size.first * scale).toInt(), (size.second * scale).toInt(), scale) {
                Themed(mode, size.first, size.second) {
                    Column(Modifier.fillMaxSize().padding(horizontal = MaxPadding, vertical = 12.dp)) {
                        SettingsSectionHeader(title)
                        SettingsCard(*rows(listOf("Coffre")))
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
                ImageIO.write(rgb, "png", File(folder, "1-encrypted-twice$suffix-$theme.png"))
            }
        }
    }

    @Composable
    private fun Themed(mode: ThemeMode, widthDp: Int, heightDp: Int, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(widthDp.dp, heightDp.dp)) {
            NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) { content() }
            }
        }
    }
}
