package com.melanoxy.noteelus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.PhoneWithKeyboard
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialogHost
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

private const val WAIT = 10_000L

// The dialogs of the encrypted containers on the owner's Pixel 6a with its keyboard up (the pass of
// 14 November, docs/design/pixel-pass-14-nov): 411 by 914 dp, the keyboard from 551 dp down, the top
// 50 dp taken by the status bar and the camera
class PixelPassDialogsTest {

    private val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
    private val vault = checkNotNull(app.vault)
    private val dialogs = checkNotNull(app.containerDialogs)
    private val password = "pain-et-lait"
    private val deviceLocale = Locale.getDefault()

    // The Pixel's own keyboard, which leaves the unlock and the key dialogs their room
    private val pixel = PhoneWithKeyboard(statusBarHeight = 50, keyboardHeight = 363)

    // The dialog of Chiffrer is taller than that room on the Pixel (its texts are set in a larger
    // font there than here): a keyboard as much taller as it takes to leave the same shortage
    private val tight = PhoneWithKeyboard(statusBarHeight = 50, keyboardHeight = 440)

    // No keyboard in the way: the dialog is as tall as it is
    private val roomy = PhoneWithKeyboard(statusBarHeight = 50, keyboardHeight = 0)

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun close() {
        app.close()
        Locale.setDefault(deviceLocale)
    }

    private fun pixelScene(phone: PhoneWithKeyboard = pixel) = TestScene(411, 914) {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(411.dp, 914.dp)) {
            NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                Box(Modifier.fillMaxSize().background(Notee.colors.windowBg).then(phone)) { ContainerDialogHost(dialogs, null) }
            }
        }
    }

    private suspend fun plain(name: String): ContainerEntity {
        val id = app.noteRepository.createContainer(name)
        return checkNotNull(app.noteRepository.getContainerById(id).first())
    }

    // Encrypted with the password, then locked: what the dialogs of Déverrouiller and of the key ask for
    private suspend fun locked(name: String): ContainerEntity {
        val id = app.noteRepository.createContainer(name)
        app.noteRepository.createNote(NotePlace.Container(id), "Codes", "texte", Uuid.random().toString())
        vault.encrypt(id, password.toCharArray())
        vault.lock(id)
        return checkNotNull(app.noteRepository.getContainerById(id).first())
    }

    // The animations to their end and the dialog's scroll to what it asks for, which waits for the
    // keyboard to have settled
    private suspend fun settle(screen: TestScene) {
        delay(450)
        screen.clockMillis += 5_000
        delay(250)
        screen.clockMillis += 5_000
        delay(100)
    }

    private fun hasText(label: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true }

    private fun startsWith(label: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text.startsWith(label) } == true }

    private fun isEditable(): (SemanticsNode) -> Boolean = { it.config.getOrNull(SemanticsProperties.EditableText) != null }

    private suspend fun type(screen: TestScene, fromTheEnd: Int, text: String) {
        val center = screen.textFields.reversed()[fromTheEnd].second
        screen.clickAt(center.x, center.y)
        screen.typeText(text)
        app.waitUntil("typed", WAIT) { screen.textFields.reversed()[fromTheEnd].first.length >= text.length }
    }

    // ---- CHIFFRER, WITH THE KEYBOARD UP ----

    // Both fields whole, and the line under them, above the keyboard: at the start, and with the focus
    // gone to the second field by Next. Before, the second field's bottom border was cut and the line
    // stayed hidden until both fields were filled
    @Test
    fun theEncryptDialogShowsItsTwoFieldsWholeAndItsRuleAboveTheKeyboard() = runBlocking<Unit> {
        val container = plain("Test Pixel")
        pixelScene(tight).use { screen ->
            dialogs.encrypt(container)
            app.waitUntil("step 1", WAIT) { screen.textFields.size == 2 }
            settle(screen)
            assertTheFieldsAndTheRuleAreShown(screen, "at the start")

            screen.pressKey(Key.Tab)
            settle(screen)
            assertTheFieldsAndTheRuleAreShown(screen, "with the second field focused")
        }
    }

    // The same on the emulator of a small phone, 360 by 640 dp, whose keyboard leaves 288 dp: too little
    // for the buttons with the fields, so all of the dialog scrolls; the buttons are under them
    @Test
    fun theEncryptDialogOfASmallPhoneShowsItsTwoFieldsAndItsRuleAboveTheKeyboard() = runBlocking<Unit> {
        val container = plain("Test Pixel")
        val small = PhoneWithKeyboard(statusBarHeight = 24, keyboardHeight = 328)
        TestScene(360, 640) {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(360.dp, 640.dp)) {
                NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg).then(small)) { ContainerDialogHost(dialogs, null) }
                }
            }
        }.use { screen ->
            dialogs.encrypt(container)
            app.waitUntil("step 1", WAIT) { screen.textFields.size == 2 }
            settle(screen)
            val fields = screen.allBoundsOf(isEditable())
            assertEquals(2, fields.size)
            fields.forEachIndexed { index, bounds -> assertTrue(bounds.height >= 55f, "field ${index + 1} is cut ($bounds)") }
            val rule = startsWith("8 caractères au moins")
            val shown = screen.boundsOf(rule)
            assertNotNull(shown, "the rule line is not on the screen")
            assertEquals(screen.fullBoundsOf(rule), shown, "the rule line is cut")
        }
    }

    private fun assertTheFieldsAndTheRuleAreShown(screen: TestScene, when_: String) {
        val fields = screen.allBoundsOf(isEditable())
        assertEquals(2, fields.size, "the two fields, $when_")
        fields.forEachIndexed { index, bounds ->
            assertTrue(bounds.height >= 55f, "field ${index + 1} is cut ($bounds), $when_")
        }
        val rule = startsWith("8 caractères au moins")
        val shown = screen.boundsOf(rule)
        assertNotNull(shown, "the rule line is not on the screen, $when_")
        assertEquals(screen.fullBoundsOf(rule), shown, "the rule line is cut, $when_")
        // The buttons stay in sight under it
        listOf("Continuer", "Annuler").forEach { label ->
            val bounds = screen.boundsOf(hasText(label))
            assertNotNull(bounds, "« $label » is not on the screen, $when_")
            assertEquals(screen.fullBoundsOf(hasText(label)), bounds, "« $label » is cut, $when_")
        }
    }

    // ---- THE LINE UNDER A FIELD KEEPS ITS ROOM ----

    private fun TestScene.marks(labels: List<String>): List<Rect?> = labels.map { boundsOf(hasText(it)) }

    // Nothing moved by more than a pixel or two: a field takes its label's place when it is typed
    // in, and that is all the dialog shows of it. The line is 17 pixels high at least, and the
    // dialog, centred, moved by half of it at each end before
    private fun assertNothingMoved(before: List<Rect?>, after: List<Rect?>, message: String) {
        assertEquals(before.size, after.size)
        before.zip(after).forEach { (was, now) ->
            assertNotNull(was, message)
            assertNotNull(now, message)
            val moved = maxOf(abs(was.top - now.top), abs(was.bottom - now.bottom), abs(was.left - now.left), abs(was.right - now.right))
            assertTrue(moved <= 3f, "$message: $was became $now")
        }
    }

    // A wrong password says so under its field: the dialog's content stays where it was, whatever
    // the line says (it moved by 86 px, the pass of 14 November)
    @Test
    fun aWrongPasswordMovesNothingInTheUnlockDialog() = runBlocking<Unit> {
        val container = locked("Coffre")
        pixelScene().use { screen ->
            dialogs.unlock(container)
            app.waitUntil("the password's field", WAIT) { screen.textFields.size == 1 }
            settle(screen)
            val labels = listOf("Annuler", "Déverrouiller", "Utiliser la clé de secours")
            val before = screen.marks(labels)
            assertTrue(before.all { it != null }, "the dialog's buttons are not all there: $before")

            type(screen, 0, "mauvais-mot")
            screen.pressKey(Key.Enter)
            app.waitUntil("the wrong password is said", WAIT) { screen.texts.any { it.first.startsWith("Mot de passe incorrect") } }
            settle(screen)
            assertNothingMoved(before, screen.marks(labels), "the unlock dialog moved when the line came")
        }
    }

    @Test
    fun aWrongPasswordMovesNothingInTheChangePasswordDialog() = runBlocking<Unit> {
        val container = locked("Coffre")
        pixelScene(roomy).use { screen ->
            dialogs.changePassword(container)
            app.waitUntil("the three fields", WAIT) { screen.textFields.size == 3 }
            settle(screen)
            val labels = listOf("Annuler", "Mot de passe oublié ?")
            val before = screen.marks(labels)
            assertTrue(before.all { it != null }, "the dialog's buttons are not all there: $before")

            type(screen, 2, "mauvais-mot")
            type(screen, 1, "nouveau-mot")
            type(screen, 0, "nouveau-mot")
            screen.pressKey(Key.Enter)
            app.waitUntil("the wrong password is said", WAIT) { screen.texts.any { it.first.startsWith("Mot de passe incorrect") } }
            settle(screen)
            assertNothingMoved(before, screen.marks(labels), "the change password dialog moved when the line came")
        }
    }

    @Test
    fun aKeyThatDoesNotFitMovesNothingInTheRecoveryKeyDialog() = runBlocking<Unit> {
        val container = locked("Coffre")
        pixelScene().use { screen ->
            dialogs.useRecoveryKey(container, toChange = false)
            app.waitUntil("the key's field", WAIT) { screen.textFields.size == 1 }
            settle(screen)
            val labels = listOf("Annuler", "Continuer")
            val before = screen.marks(labels)
            assertTrue(before.all { it != null }, "the dialog's buttons are not all there: $before")

            type(screen, 0, "7KQ2M9XD4RAB3CDXYZ12")
            screen.pressKey(Key.Enter)
            app.waitUntil("the key is said too short", WAIT) { screen.texts.any { it.first.startsWith("La clé a") } }
            settle(screen)
            assertNothingMoved(before, screen.marks(labels), "the recovery key dialog moved when the line came")
        }
    }

    // The two passwords that differ are said under the second field without moving the dialog either
    @Test
    fun twoPasswordsThatDifferMoveNothingInTheEncryptDialog() = runBlocking<Unit> {
        val container = plain("Test Pixel")
        pixelScene(roomy).use { screen ->
            dialogs.encrypt(container)
            app.waitUntil("step 1", WAIT) { screen.textFields.size == 2 }
            settle(screen)
            val labels = listOf("Annuler", "Continuer")
            val before = screen.marks(labels)
            assertTrue(before.all { it != null }, "the dialog's buttons are not all there: $before")

            type(screen, 1, password)
            type(screen, 0, "pain-et-lai")
            app.waitUntil("the difference is said", WAIT) { screen.texts.any { it.first.startsWith("Les deux mots de passe") } }
            settle(screen)
            assertNothingMoved(before, screen.marks(labels), "the encrypt dialog moved when the line came")
        }
    }
}
