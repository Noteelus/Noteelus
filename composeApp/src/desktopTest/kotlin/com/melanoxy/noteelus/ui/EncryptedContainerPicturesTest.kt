package com.melanoxy.noteelus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.fileTree.ContainerElement
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerEncryption
import com.melanoxy.noteelus.ui.components.fileTree.explorerMenuEntries
import com.melanoxy.noteelus.ui.components.items.menu.LocalNoteeMenuSizes
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.components.items.menu.PointerMenuSizes
import com.melanoxy.noteelus.ui.components.items.menu.TouchMenuSizes
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialog
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialogHost
import com.melanoxy.noteelus.ui.components.items.vault.EncryptStep
import com.melanoxy.noteelus.ui.components.items.noteLinkPicker.NoteLinkChoice
import com.melanoxy.noteelus.ui.components.items.noteLinkPicker.NoteLinkPicker
import com.melanoxy.noteelus.ui.components.items.noteLinkPicker.NoteLinkPickerState
import com.melanoxy.noteelus.ui.icons.ToolbarIconPack
import com.melanoxy.noteelus.ui.icons.toolbariconpack.NoteLink
import noteelus.composeapp.generated.resources.note_link_picker_confirm
import noteelus.composeapp.generated.resources.note_link_picker_title
import com.melanoxy.noteelus.ui.components.items.vault.EncryptProgressBox
import com.melanoxy.noteelus.ui.components.items.vault.copyOutQuestion
import com.melanoxy.noteelus.ui.components.items.vault.moveOutQuestion
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.screens.settings.SettingsScreen
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.dialog_box_confirm_delete
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.delete_locked_text
import noteelus.composeapp.generated.resources.delete_locked_title
import noteelus.composeapp.generated.resources.settings_containers
import noteelus.composeapp.generated.resources.settings_trash_title
import noteelus.composeapp.generated.resources.encrypt_conflicts_first
import noteelus.composeapp.generated.resources.encrypt_needs_drive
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
import kotlin.uuid.Uuid

// The encrypted containers' UI drawn off screen, in both themes, at a desktop's and a phone's width,
// at a Retina density and in French as the owner reads them: written to
// docs/design/encrypted-containers/k3, to look at before merging. Asserts nothing
class EncryptedContainerPicturesTest {

    private val folder = File("../docs/design/encrypted-containers/k3").apply { mkdirs() }
    private val scale = 2f
    private val locale = Locale.getDefault()
    private val password = "pain-et-lait"

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() = Locale.setDefault(locale)

    private val themes = listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)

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

    // Travail plain, Personnel encrypted and open, Coffre encrypted and locked
    private class Containers(val travail: ContainerEntity, val personnel: ContainerEntity, val coffre: ContainerEntity)

    private suspend fun EditorTestApp.threeContainers(): Containers {
        val repository = noteRepository
        val vault = checkNotNull(vault)
        val travail = repository.createContainer("Travail", ContainerColor.Blue)
        val projets = repository.createFolder(FolderEntity(name = "Projets", containerId = travail))
        repository.createNote(NotePlace.Folder(projets), "Feuille de route", "texte", Uuid.random().toString())
        repository.createNote(NotePlace.Container(travail), "Réunion de lundi", "texte", Uuid.random().toString())
        val personnel = repository.createContainer("Personnel", ContainerColor.Green)
        val sante = repository.createFolder(FolderEntity(name = "Santé", containerId = personnel))
        repository.createNote(NotePlace.Folder(sante), "Ordonnance", "texte", Uuid.random().toString())
        repository.createNote(NotePlace.Container(personnel), "Idées de cadeaux", "texte", Uuid.random().toString())
        val coffre = repository.createContainer("Coffre", ContainerColor.Violet)
        repository.createNote(NotePlace.Container(coffre), "Codes", "texte", Uuid.random().toString())
        vault.encrypt(personnel, password.toCharArray())
        vault.encrypt(coffre, password.toCharArray())
        vault.lock(coffre)
        userPreferencesRepository.setExplorerOpenFolderIds(setOf(projets, sante), setOf(travail, personnel))
        return Containers(
            checkNotNull(repository.getContainerById(travail).first()),
            checkNotNull(repository.getContainerById(personnel).first()),
            checkNotNull(repository.getContainerById(coffre).first()),
        )
    }

    private fun appIn(mode: ThemeMode): EditorTestApp = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000).also {
        it.appearanceState.publish(if (mode == ThemeMode.Dark) darkNoteeColors(DarkBackground.Graphite) else lightNoteeColors())
    }

    @Composable
    private fun Themed(mode: ThemeMode, widthDp: Int, heightDp: Int, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(widthDp.dp, heightDp.dp)) {
            NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) { content() }
            }
        }
    }

    // ---- THE EXPLORER ----

    @Test
    fun theExplorerWithAPlainAnOpenAndALockedContainer() = runBlocking<Unit> {
        for ((theme, mode) in themes) for ((suffix, size) in listOf("" to (300 to 430), "-phone" to (380 to 520))) {
            val app = appIn(mode)
            try {
                app.threeContainers()
                val scene = TestScene((size.first * scale).toInt(), (size.second * scale).toInt(), scale) {
                    Themed(mode, size.first, size.second) {
                        Column(Modifier.fillMaxSize().background(Notee.colors.cardBg).padding(8.dp)) {
                            ExplorerContent(app.sharedComponentViewModel.actionBarUiState)
                        }
                    }
                }
                scene.use {
                    app.settle()
                    scene.settle()
                    write(scene, "explorer$suffix-$theme")
                }
            } finally {
                app.close()
            }
        }
    }

    // ---- THE MENUS ----

    @Composable
    private fun OpenMenu(entries: List<NoteeMenuEntry>) {
        var isOpen by remember { mutableStateOf(true) }
        NoteeMenu(expanded = isOpen, onDismissRequest = { isOpen = false }, entries = entries, at = Offset(24f * scale, 16f * scale))
    }

    @Test
    fun theMenusOfAPlainAnOpenAndALockedContainer() = runBlocking<Unit> {
        val app = appIn(ThemeMode.Light)
        val containers = try {
            app.threeContainers()
        } finally {
            app.close()
        }
        val encryption = ExplorerEncryption(canEncrypt = true, filesPaused = mapOf(containers.personnel.uuid to 12))
        val rows = listOf(
            "plain" to ContainerElement(containers.travail.id, "Travail", emptyList(), containers.travail),
            "open" to ContainerElement(containers.personnel.id, "Personnel", emptyList(), containers.personnel),
            "locked" to ContainerElement(containers.coffre.id, "Coffre", emptyList(), containers.coffre, isLocked = true),
        )
        for ((name, element) in rows) for ((theme, mode) in themes) for ((suffix, isTouch) in listOf("" to false, "-phone" to true)) {
            val (width, height) = if (isTouch) 340 to 820 else 330 to 600
            val scene = TestScene((width * scale).toInt(), (height * scale).toInt(), scale) {
                Themed(mode, width, height) {
                    CompositionLocalProvider(LocalNoteeMenuSizes provides if (isTouch) TouchMenuSizes else PointerMenuSizes) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.cardBg)) {
                            OpenMenu(explorerMenuEntries(element, hasSomethingToPaste = true, onAction = {}, onSelect = if (isTouch) ({}) else null, encryption = encryption))
                        }
                    }
                }
            }
            scene.use {
                scene.settle()
                write(scene, "menu-$name$suffix-$theme")
            }
        }
    }

    // ---- THE DIALOGS ----

    // Each step of each dialog, as the owner gets there: typed, clicked, its errors shown
    @Test
    fun theFiveDialogsAndTheirErrors() = runBlocking<Unit> {
        for ((theme, mode) in themes) for ((suffix, size) in listOf("" to (800 to 600), "-phone" to (380 to 780))) {
            val app = appIn(mode)
            try {
                val containers = app.threeContainers()
                val dialogs = checkNotNull(app.containerDialogs)
                val scene = TestScene((size.first * scale).toInt(), (size.second * scale).toInt(), scale) {
                    Themed(mode, size.first, size.second) { ContainerDialogHost(dialogs, null) }
                }
                scene.use {
                    suspend fun shoot(name: String) {
                        // The pointer away: the last click would leave a button drawn hovered
                        scene.hoverAt(1f, 1f)
                        app.settle()
                        scene.settle()
                        write(scene, "$name$suffix-$theme")
                    }
                    suspend fun type(fromTheEnd: Int, text: String) {
                        val center = scene.textFields.reversed()[fromTheEnd].second
                        scene.clickAt(center.x, center.y)
                        scene.typeText(text)
                        app.waitUntil("typed", 10_000) { scene.textFields.reversed()[fromTheEnd].first.length >= text.length }
                    }

                    // Chiffrer: step 1 with two passwords that differ, step 2, step 3
                    dialogs.encrypt(containers.travail)
                    app.waitUntil("step 1", 10_000) { scene.textFields.size == 2 }
                    shoot("1-encrypt-password")
                    type(1, password)
                    type(0, "pain-et-lai")
                    shoot("1-encrypt-password-differ")
                    type(0, "t")
                    scene.pressKey(Key.Enter)
                    app.waitUntil("step 2", 10_000) { scene.textFields.isEmpty() }
                    shoot("2-encrypt-recovery-key")
                    scene.toggles.first().second.let { scene.clickAt(it.x, it.y) }
                    shoot("2-encrypt-recovery-key-ticked")
                    dialogs.dismiss()
                    dialogs.show(ContainerDialog.Encrypt(containers.travail, EncryptStep.Sealing))
                    shoot("3-encrypt-progress")
                    dialogs.show(ContainerDialog.Encrypt(containers.travail, EncryptStep.Checking(isSyncing = true)))
                    shoot("1-encrypt-sync-first")
                    dialogs.show(ContainerDialog.Encrypt(containers.travail, EncryptStep.Refused(Res.string.encrypt_needs_drive)))
                    shoot("1-encrypt-needs-drive")
                    dialogs.close()

                    // Déverrouiller: empty, then a wrong password and its wait
                    dialogs.unlock(containers.coffre)
                    app.waitUntil("unlock", 10_000) { scene.textFields.size == 1 }
                    shoot("4-unlock")
                    type(0, "mauvais-mot")
                    scene.pressKey(Key.Enter)
                    app.waitUntil("wrong", 10_000) { scene.textFields.single().first.isEmpty() }
                    shoot("4-unlock-wrong-wait")
                    dialogs.close()

                    // La clé de secours: a group mistyped, a key too short, then the new password
                    dialogs.useRecoveryKey(containers.coffre, toChange = false)
                    app.waitUntil("the key's field", 10_000) { scene.textFields.size == 1 }
                    shoot("5-recovery-key")
                    type(0, "7KQ2M9XD4RAB3CDXYZ12")
                    scene.pressKey(Key.Enter)
                    app.settle()
                    shoot("5-recovery-key-too-short")
                    repeat(30) { scene.pressKey(Key.Backspace) }
                    type(0, "7KQ2M9XD4RAB3CDXYZ12QWERTPLKJHMNBVCXZ123")
                    scene.pressKey(Key.Enter)
                    app.settle()
                    shoot("5-recovery-key-group-wrong")
                    dialogs.close()

                    // Changer le mot de passe, with « Mot de passe oublié ? »
                    dialogs.changePassword(containers.personnel)
                    app.waitUntil("change", 10_000) { scene.textFields.size == 3 }
                    type(2, password)
                    type(1, "nouveau-mot")
                    type(0, "nouveau-mot")
                    shoot("6-change-password")
                    dialogs.close()

                    // Retirer le chiffrement, then its progress
                    dialogs.removeEncryption(containers.personnel)
                    app.waitUntil("remove", 10_000) { scene.textFields.size == 1 }
                    type(0, password)
                    shoot("7-remove-encryption")
                    dialogs.show(ContainerDialog.RemoveEncryption(containers.personnel, isRemoving = true))
                    shoot("7-remove-encryption-progress")
                    dialogs.close()

                    // Chiffrer refused while a Drive conflict of it waits: Annuler alone
                    dialogs.show(ContainerDialog.Encrypt(containers.travail, EncryptStep.Refused(Res.string.encrypt_conflicts_first)))
                    shoot("8-encrypt-conflicts-first")
                    dialogs.close()
                }
            } finally {
                app.close()
            }
        }
    }

    // Step 3 with files left to seal: the bar, the count, Arrêter
    @Test
    fun theFilesOfAnEncryption() = runBlocking<Unit> {
        for ((theme, mode) in themes) for ((suffix, size) in listOf("" to (800 to 600), "-phone" to (380 to 780))) {
            val scene = TestScene((size.first * scale).toInt(), (size.second * scale).toInt(), scale) {
                Themed(mode, size.first, size.second) {
                    EncryptProgressBox(name = "Coffre", line = null, done = 12, total = 40, isSyncing = false, onStop = {}, onDismiss = null, onDismissRequest = {})
                }
            }
            scene.use {
                scene.settle()
                write(scene, "3-encrypt-files$suffix-$theme")
            }
        }
    }

    // Supprimer of a locked container: no count, no password
    @Test
    fun deletingALockedContainerAndTheQuestionsAtTheBorder() = runBlocking<Unit> {
        val questions = listOf(
            "9-delete-locked" to NoteeDialogBoxStateItem(
                topCenterImageVector = ActionbarIconPack.Trash,
                dialogTitleResourceId = Res.string.delete_locked_title,
                dialogTitleArgument = "Coffre",
                dialogTextResourceId = Res.string.delete_locked_text,
                dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                confirmTextResourceId = Res.string.dialog_box_confirm_delete,
            ),
            // Lot K4's, built here
            "10-move-out" to moveOutQuestion("Coffre", leaving = 3, moved = 3) {},
            "10-move-out-some" to moveOutQuestion("Coffre", leaving = 2, moved = 5) {},
            "10-copy-out" to copyOutQuestion("Coffre") {},
        )
        for ((name, item) in questions) for ((theme, mode) in themes) {
            val scene = TestScene((800 * scale).toInt(), (600 * scale).toInt(), scale) {
                Themed(mode, 800, 600) {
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
                        additionalButtonTextResourceId = null,
                        onAdditionalButtonClicked = {},
                        additionalContent = null,
                    )
                }
            }
            scene.use {
                scene.settle()
                write(scene, "$name-$theme")
            }
        }
    }

    // « Lier une note »: the notes of the open containers, then a locked container's row
    @Test
    fun lierUneNoteWithALockedContainer() = runBlocking<Unit> {
        val app = appIn(ThemeMode.Light)
        val containers = try {
            app.threeContainers()
        } finally {
            app.close()
        }
        val choices = listOf(
            NoteLinkChoice(1, "a", "Feuille de route", "Travail / Projets"),
            NoteLinkChoice(2, "b", "Réunion de lundi", "Travail"),
            NoteLinkChoice(3, "c", "Ordonnance", "Personnel / Santé"),
        )
        for ((theme, mode) in themes) for ((suffix, size) in listOf("" to (800 to 600), "-phone" to (380 to 780))) {
            val state = NoteLinkPickerState(choices, lockedContainers = listOf(containers.coffre))
            val scene = TestScene((size.first * scale).toInt(), (size.second * scale).toInt(), scale) {
                Themed(mode, size.first, size.second) {
                    NoteeDialogBox(
                        topCenterImageVector = ToolbarIconPack.NoteLink,
                        dialogTitleResourceId = Res.string.note_link_picker_title,
                        dialogTextResourceId = null,
                        dialogTextArgument = null,
                        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                        onDismissRequest = {},
                        confirmTextResourceId = Res.string.note_link_picker_confirm,
                        onConfirmation = {},
                        additionalButtonTextResourceId = null,
                        onAdditionalButtonClicked = {},
                        additionalContent = { NoteLinkPicker(state) },
                    )
                }
            }
            scene.use {
                scene.settle()
                write(scene, "link-picker$suffix-$theme")
            }
        }
    }

    // ---- RÉGLAGES AND THE CORBEILLE ----

    @Test
    fun reglagesRowAndTheCorbeilleLine() = runBlocking<Unit> {
        for ((theme, mode) in themes) {
            val app = appIn(mode)
            try {
                app.threeContainers()
                val scene = TestScene((400 * scale).toInt(), (720 * scale).toInt(), scale) {
                    Themed(mode, 400, 720) { SettingsScreen(onClose = {}) }
                }
                scene.use {
                    for ((name, title) in listOf("settings-containers" to Res.string.settings_containers, "trash-locked-line" to Res.string.settings_trash_title)) {
                        val label = getString(title)
                        app.settle()
                        scene.scrollIntoView { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
                        scene.scrollBy({ node -> node.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) != null }, 160f * scale)
                        scene.clockMillis += 5_000
                        scene.settle()
                        write(scene, "$name-$theme")
                    }
                }
            } finally {
                app.close()
            }
        }
    }

    // ---- A LINK TO A NOTE OF A LOCKED CONTAINER ----

    @Test
    fun aLinkToALockedNote() = runBlocking<Unit> {
        for ((theme, mode) in themes) for ((suffix, width) in listOf("" to 560, "-phone" to 380)) {
            val app = appIn(mode)
            try {
                val repository = app.noteRepository
                val vault = checkNotNull(app.vault)
                val coffre = repository.createContainer("Coffre", ContainerColor.Violet)
                val uuid = Uuid.random().toString()
                repository.createNote(NotePlace.Container(coffre), "Codes", "| a | b |\n|---|---|\n| 1 | 2 |", uuid)
                vault.encrypt(coffre, password.toCharArray())
                vault.lock(coffre)
                val travail = repository.createContainer("Travail", ContainerColor.Blue)
                val from = repository.createNote(
                    NotePlace.Container(travail), "Voyage",
                    "# Voyage\n\nLes codes du coffre :\n\n::note[Codes du coffre]{codes=$uuid}\n", Uuid.random().toString(),
                )
                repository.noteEditorSession.openNote(from)
                val scene = TestScene((width * scale).toInt(), (360 * scale).toInt(), scale) {
                    Themed(mode, width, 360) { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
                }
                scene.use {
                    app.settle()
                    app.settle()
                    scene.settle()
                    write(scene, "link-locked$suffix-$theme")
                }
            } finally {
                app.close()
            }
        }
    }
}
