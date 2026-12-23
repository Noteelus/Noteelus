package com.melanoxy.noteelus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.drive.TakenOutElsewhere
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.DarkBackground
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialog
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialogHost
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.designsystem.settings.SettingsCard
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSectionHeader
import com.melanoxy.noteelus.ui.screens.settings.driveSettingsRows
import com.melanoxy.noteelus.core.designsystem.theme.MaxPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.designsystem.theme.darkNoteeColors
import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.drive_merge_button
import com.melanoxy.noteelus.core.resources.drive_taken_out_button
import com.melanoxy.noteelus.core.resources.drive_title
import com.melanoxy.noteelus.core.resources.drive_unsealed_button
import com.melanoxy.noteelus.core.resources.merge_other_device_password
import com.melanoxy.noteelus.core.resources.merge_this_device_password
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

private const val WAIT = 10_000L

// « Fusionner « Coffre » » (the owner's answer of 14 November) and the lines of Réglages that lead to
// it and to « Sortir aussi ici… »: what the dialog asks, locked or open here, and the box that must
// be ticked; drawn into docs/design/encrypted-containers/k7, both themes, a desktop's and a phone's
// width, in French
class MergeDialogTest {

    private val folder = File("build/test-pictures/encrypted-containers/k7").apply { mkdirs() }
    private val scale = 2f
    private val locale = Locale.getDefault()
    private val password = "pain-et-lait"
    private val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
    private val vault = checkNotNull(app.vault)
    private val dialogs = checkNotNull(app.containerDialogs)

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() {
        Locale.setDefault(locale)
        app.close()
    }

    private suspend fun coffre(): ContainerEntity {
        val id = app.noteRepository.createContainer("Coffre", ContainerColor.Violet)
        vault.encrypt(id, password.toCharArray())
        return checkNotNull(app.noteRepository.getContainerById(id).first())
    }

    private fun scene(width: Int, height: Int, mode: ThemeMode) = TestScene((width * scale).toInt(), (height * scale).toInt(), scale) {
        Themed(mode, width, height) { ContainerDialogHost(dialogs, null) }
    }

    // Open here: the other device's password alone; locked: this device's first, then the other's,
    // each labelled. Fusionner waits for the box
    @Test
    fun theDialogAsksThisDevicesPasswordOnlyWhenLockedAndWaitsForTheBox() = runBlocking<Unit> {
        val container = coffre()
        val here = getString(Res.string.merge_this_device_password)
        val other = getString(Res.string.merge_other_device_password)
        scene(800, 700, ThemeMode.Light).use { screen ->
            dialogs.show(ContainerDialog.Merge(container))
            app.waitUntil("the field", WAIT) { screen.textFields.size == 1 }
            screen.settle()
            assertTrue(screen.texts.any { it.first == other }, "${screen.texts.map { it.first }}")
            assertTrue(screen.texts.none { it.first == here })
            assertEquals(listOf(ToggleableState.Off), screen.toggles.map { it.first })
            // Typed and confirmed without the box ticked: nothing is tried, the dialog stays as it is
            screen.typeText("mot de passe de A")
            screen.pressKey(androidx.compose.ui.input.key.Key.Enter)
            screen.settle()
            assertEquals(ContainerDialog.Merge(container), dialogs.dialog.value)
            assertEquals(1, screen.textFields.size, "the merge was tried")
            // Esc closes it, nothing tried (the review: the merge's keys as the exit's)
            screen.pressKey(androidx.compose.ui.input.key.Key.Escape)
            app.waitUntil("Esc closes it", WAIT) { dialogs.dialog.value == null }
            assertEquals(null, vault.waitsUntil(container.uuid), "a password was tried")
            app.settle()

            vault.lock(container.id)
            dialogs.show(ContainerDialog.Merge(container))
            app.waitUntil("two fields", WAIT) { screen.textFields.size == 2 }
            screen.settle()
            val labels = screen.texts.map { it.first }
            assertTrue(here in labels && other in labels, "$labels")
            assertTrue(screen.texts.first { it.first == here }.second.top < screen.texts.first { it.first == other }.second.top, "this device's first")
        }
    }

    // The tallest of the new dialogs, locked here, on the owner's Pixel with its keyboard up: its two
    // fields whole above the keyboard
    @Test
    fun onAPhoneWithItsKeyboardUpTheMergesFieldsAreInSight() = runBlocking<Unit> {
        val container = coffre()
        vault.lock(container.id)
        TestScene(411, 914) {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(411.dp, 914.dp)) {
                NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg).then(com.melanoxy.noteelus.PhoneWithKeyboard(statusBarHeight = 50, keyboardHeight = 363))) {
                        ContainerDialogHost(dialogs, null)
                    }
                }
            }
        }.use { screen ->
            dialogs.show(ContainerDialog.Merge(container))
            app.waitUntil("two fields", WAIT) { screen.textFields.size == 2 }
            repeat(3) { screen.renderFrame(); Thread.sleep(200); screen.clockMillis += 5_000 }
            val fields = screen.allBoundsOf { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.EditableText) != null }
            assertEquals(2, fields.size)
            for (field in fields) assertTrue(field.height >= 55f && field.top >= 50f && field.bottom <= 914f - 363f, "a field is out of sight: $field")
        }
    }

    // ---- THE PICTURES ----

    @Test
    fun theMergeAndTheLinesOfReglagesAreDrawn() = runBlocking<Unit> {
        val container = coffre()
        val at = Instant.parse("2026-11-14T21:40:00Z")
        val taken = listOf(
            TakenOutElsewhere(container, 2, isWhole = false),
            TakenOutElsewhere(container.copy(name = "Santé"), 5, isWhole = true),
        )
        fun rows() = driveSettingsRows(
            account = DriveAccount.SignedIn("mathieu@example.com"),
            state = DriveSyncState.Synced(at),
            conflicts = emptyList(),
            onSignIn = {},
            onSyncNow = {},
            onSignOut = {},
            onOpenConflict = {},
            folderId = "dossier",
            keptOutOfDrive = listOf("Archives"),
            onMerge = {},
            takenOutElsewhere = taken,
        )
        val title = getString(Res.string.drive_title)
        for ((theme, mode) in listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)) for ((suffix, size) in listOf("" to (800 to 560), "-phone" to (380 to 900))) {
            TestScene((size.first * scale).toInt(), (size.second * scale).toInt(), scale) {
                Themed(mode, size.first, size.second) {
                    Column(Modifier.fillMaxSize().padding(horizontal = MaxPadding, vertical = 12.dp)) {
                        SettingsSectionHeader(title)
                        SettingsCard(*rows())
                    }
                }
            }.use { scene ->
                scene.settle()
                val said = scene.texts.map { it.first }
                assertTrue(getString(Res.string.drive_taken_out_button) in said && getString(Res.string.drive_unsealed_button) in said && getString(Res.string.drive_merge_button) in said, "$said")
                write(scene, "7-settings-lines$suffix-$theme")
            }
        }
        for ((theme, mode) in listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)) for ((suffix, size) in listOf("" to (800 to 760), "-phone" to (380 to 900))) {
            app.appearanceState.publish(if (mode == ThemeMode.Dark) darkNoteeColors(DarkBackground.Graphite) else lightNoteeColors())
            scene(size.first, size.second, mode).use { screen ->
                if (!vault.isOpen(container.uuid)) vault.unlock(container.id, password.toCharArray())
                dialogs.show(ContainerDialog.Merge(container))
                app.waitUntil("the field", WAIT) { screen.textFields.size == 1 }
                screen.hoverAt(1f, 1f)
                screen.settle()
                write(screen, "8-merge-open$suffix-$theme")
                screen.typeText("mot de passe de A")
                screen.toggles.first().second.let { screen.clickAt(it.x, it.y) }
                screen.hoverAt(1f, 1f)
                screen.settle()
                write(screen, "8-merge-open-ticked$suffix-$theme")
                dialogs.close()
                app.settle()
                vault.lock(container.id)
                dialogs.show(ContainerDialog.Merge(container))
                app.waitUntil("two fields", WAIT) { screen.textFields.size == 2 }
                screen.hoverAt(1f, 1f)
                screen.settle()
                write(screen, "9-merge-locked$suffix-$theme")
                dialogs.close()
                app.settle()
                dialogs.show(ContainerDialog.Merge(container, isWorking = true))
                screen.settle()
                write(screen, "9-merge-working$suffix-$theme")
                dialogs.close()
                app.settle()
            }
        }
    }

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
}
