package com.melanoxy.noteelus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.PhoneWithKeyboard
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.toolbar.DefaultResponsiveToolbarStyle
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbar
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbarStyle
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialogHost
import com.melanoxy.noteelus.ui.components.scroller.DefaultToolbarScrollbarStyle
import com.melanoxy.noteelus.ui.components.scroller.ThumbStyle
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.uuid.Uuid

// What the pass of 14 November on the owner's Pixel 6a found, drawn off screen, in French, in both
// themes, at a Retina density: written to docs/design/pixel-pass-14-nov/fixed, to look at before
// merging. Asserts nothing. The toolbars' pictures are made before the fix (PIXEL_PASS_PHASE=before) and
// after it (the default)
class PixelPassPicturesTest {

    private val folder = File("../docs/design/pixel-pass-14-nov/fixed").apply { mkdirs() }
    private val scale = 2f
    private val deviceLocale = Locale.getDefault()
    private val themes = listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)
    private val phase = System.getenv("PIXEL_PASS_PHASE") ?: "after"

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() = Locale.setDefault(deviceLocale)

    // keyboardDp: a keyboard under the picture, of that many dp, that the phone draws over its screen
    private fun write(scene: TestScene, name: String, keyboardDp: Int = 0, into: File = folder) {
        val image = ImageIO.read(ByteArrayInputStream(scene.png()))
        val extra = (keyboardDp * scale).toInt()
        val rgb = BufferedImage(image.width, image.height + extra, BufferedImage.TYPE_INT_RGB)
        rgb.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            drawImage(image, 0, 0, null)
            if (extra > 0) {
                color = java.awt.Color(0x1B1B1D)
                fillRect(0, image.height, image.width, extra)
            }
            dispose()
        }
        ImageIO.write(rgb, "png", File(into, "$name.png"))
    }

    private suspend fun settle(scene: TestScene) {
        repeat(4) { scene.renderFrame(); delay(150); scene.clockMillis += 3_000 }
        scene.renderFrame()
    }

    @Composable
    private fun Themed(mode: ThemeMode, widthDp: Int, heightDp: Int, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(widthDp.dp, heightDp.dp)) {
            NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) { content() }
            }
        }
    }

    // ---- 7: THE TOOLBARS ----

    // The explorer's tool row and the editor's toolbar as a phone draws them: its icon size, scrolling
    // sideways. The explorer's has the width of the drawer less its padding (a Pixel's 411 dp give it
    // 331), the editor's the whole width
    @Test
    fun theToolbarsAtThreeWidths() = runBlocking<Unit> {
        val app = EditorTestApp()
        try {
            val explorerItems = app.sharedComponentViewModel.actionBarUiState.explorerToolItem
            val editorItems = app.editorViewModel.editorUiState.toolbarItemList.value
            for ((theme, mode) in themes) for (width in listOf(360, 411, 430)) {
                val explorerWidth = (width * 331 / 411).dp
                val height = 150
                val scene = TestScene((width * scale).toInt(), (height * scale).toInt(), scale) {
                    Themed(mode, width, height) {
                        Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
                            Box(Modifier.padding(start = 12.dp).width(explorerWidth)) {
                                ResponsiveToolbar(
                                    modifier = Modifier.fillMaxWidth(),
                                    responsiveToolbarStyle = ResponsiveToolbarStyle(
                                        iconSize = PHONE_ICON,
                                        iconTint = Notee.colors.icon,
                                        spacerTint = MaterialTheme.colorScheme.outline,
                                        backgroundIconColor = Notee.colors.controlRestBg,
                                        iconTintAccent = Notee.colors.accent,
                                        backgroundIconAccentColor = Notee.colors.selectedBg,
                                        toolbarPadding = 2.dp,
                                        backgroundToolbarColor = Color.Transparent,
                                        scrollbarStyle = DefaultToolbarScrollbarStyle().copy(
                                            thumbStyle = ThumbStyle(RoundedCornerShape(4.dp), Notee.colors.accent, Notee.colors.accent)
                                        ),
                                    ),
                                    contentAlignment = Alignment.CenterEnd,
                                    items = explorerItems,
                                    isTouch = true,
                                )
                            }
                            Spacer(Modifier.height(24.dp))
                            ResponsiveToolbar(
                                modifier = Modifier.fillMaxWidth(),
                                responsiveToolbarStyle = DefaultResponsiveToolbarStyle().copy(iconSize = PHONE_ICON),
                                items = editorItems,
                                isFocusable = false,
                                isTouch = true,
                            )
                        }
                    }
                }
                scene.use {
                    settle(scene)
                    write(scene, "7-toolbars-$width-$phase-$theme")
                }
            }
        } finally {
            app.close()
        }
    }

    // ---- 1 AND 2: THE DIALOGS OF THE ENCRYPTED CONTAINERS WITH THE KEYBOARD UP ----

    private val password = "pain-et-lait"

    // The room the keyboard of the Pixel leaves, 914 dp less the keyboard: the dialog is drawn in it,
    // as the phone's window puts it above the keyboard, and write adds the keyboard under it
    private fun dialogScene(mode: ThemeMode, app: EditorTestApp, keyboardHeight: Int) =
        TestScene((411 * scale).toInt(), ((914 - keyboardHeight) * scale).toInt(), scale) {
            Themed(mode, 411, 914) {
                Box(Modifier.fillMaxSize().then(PhoneWithKeyboard(statusBarHeight = 50, keyboardHeight = 0))) {
                    ContainerDialogHost(checkNotNull(app.containerDialogs), null)
                }
            }
        }

    private suspend fun plain(app: EditorTestApp, name: String): ContainerEntity {
        val id = app.noteRepository.createContainer(name, ContainerColor.Violet)
        return checkNotNull(app.noteRepository.getContainerById(id).first())
    }

    private suspend fun locked(app: EditorTestApp, name: String): ContainerEntity {
        val vault = checkNotNull(app.vault)
        val id = app.noteRepository.createContainer(name, ContainerColor.Violet)
        app.noteRepository.createNote(NotePlace.Container(id), "Codes", "texte", Uuid.random().toString())
        vault.encrypt(id, password.toCharArray())
        vault.lock(id)
        return checkNotNull(app.noteRepository.getContainerById(id).first())
    }

    // Chiffrer with the keyboard up: both fields whole and the rule under them
    @Test
    fun theEncryptDialogWithTheKeyboardUp() = runBlocking<Unit> {
        for ((theme, mode) in themes) {
            val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
            try {
                val container = plain(app, "Test Pixel")
                dialogScene(mode, app, keyboardHeight = 440).use { scene ->
                    checkNotNull(app.containerDialogs).encrypt(container)
                    app.waitUntil("step 1", 10_000) { scene.textFields.size == 2 }
                    delay(600)
                    settle(scene)
                    write(scene, "1-encrypt-dialog-$theme", keyboardDp = 440)
                    scene.pressKey(Key.Tab)
                    delay(600)
                    settle(scene)
                    write(scene, "1-encrypt-dialog-next-$theme", keyboardDp = 440)
                }
            } finally {
                app.close()
            }
        }
    }

    // Déverrouiller, then a wrong password: the dialog is where it was, the line in its own room
    @Test
    fun theUnlockDialogWithAWrongPassword() = runBlocking<Unit> {
        for ((theme, mode) in themes) {
            val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
            try {
                val container = locked(app, "Test Pixel")
                dialogScene(mode, app, keyboardHeight = 363).use { scene ->
                    val dialogs = checkNotNull(app.containerDialogs)
                    dialogs.unlock(container)
                    app.waitUntil("the field", 10_000) { scene.textFields.size == 1 }
                    delay(300)
                    settle(scene)
                    write(scene, "2-unlock-dialog-$theme", keyboardDp = 363)
                    val center = scene.textFields.single().second
                    scene.clickAt(center.x, center.y)
                    scene.typeText("mauvais-mot")
                    app.waitUntil("typed", 10_000) { scene.textFields.single().first.length >= 11 }
                    scene.pressKey(Key.Enter)
                    app.waitUntil("said", 10_000) { scene.texts.any { it.first.startsWith("Mot de passe incorrect") } }
                    delay(300)
                    settle(scene)
                    write(scene, "2-unlock-dialog-wrong-$theme", keyboardDp = 363)
                }
            } finally {
                app.close()
            }
        }
    }

    // ---- 6: A NEW EMPTY NOTE ----

    private val emptyNoteFolder = File("../docs/design/empty-note").apply { mkdirs() }

    // The hint of an empty note, in the pane that is alone: a phone's, and a desktop's rendered view. Then
    // after the tap that makes its first paragraph, and with a word typed in it: the paragraph is where
    // the hint was
    @Test
    fun theEmptyNote() = runBlocking<Unit> {
        for ((theme, mode) in themes) for ((name, size, isTouch) in listOf(Triple("phone", 411 to 640, true), Triple("desktop", 800 to 520, false))) {
            val app = EditorTestApp()
            app.appearanceState.publish(if (mode == ThemeMode.Dark) darkNoteeColors(DarkBackground.Graphite) else lightNoteeColors())
            try {
                val (_, notes) = app.folder("Dossier", "Vide" to "")
                app.noteRepository.noteEditorSession.openNote(notes.single().id)
                val state = app.compositionViewModel.compositionUiState.copy(isFullScreenStateFlow = MutableStateFlow(true))
                val scene = TestScene((size.first * scale).toInt(), (size.second * scale).toInt(), scale) {
                    Themed(mode, size.first, size.second) { CompositionScreen(compositionUiState = state, isTouch = isTouch) }
                }
                scene.use {
                    app.waitUntil("the hint", 10_000) {
                        scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == com.melanoxy.noteelus.ui.screens.composition.PANE_EMPTY_HINT_TAG } != null
                    }
                    scene.hoverAt(1f, 1f)
                    settle(scene)
                    write(scene, "$name-$theme", into = emptyNoteFolder)
                    val at = scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == com.melanoxy.noteelus.ui.screens.composition.PANE_EMPTY_HINT_TAG }!!.center
                    scene.clickAt(at.x, at.y)
                    app.waitUntil("the first paragraph", 10_000) { scene.textFields.isNotEmpty() }
                    settle(scene)
                    write(scene, "$name-$theme-tapped", into = emptyNoteFolder)
                    scene.typeText("Bonjour")
                    app.waitForEditorText("Bonjour")
                    settle(scene)
                    write(scene, "$name-$theme-typed", into = emptyNoteFolder)
                }
            } finally {
                app.close()
            }
        }
    }
}

// The icon of a phone's toolbars: 28 dp times 1.2
private val PHONE_ICON = 33.6.dp
