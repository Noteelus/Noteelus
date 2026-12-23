package com.melanoxy.noteelus.ui

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.testing.data.FakeLanTransport
import com.melanoxy.noteelus.testing.data.InMemoryLanNetwork
import com.melanoxy.noteelus.data.lan.LanSpaceService
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.allNotes
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.AppearanceState
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LanRemoteCursorUiTest {

    private fun isText(label: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true ||
            node.config.getOrNull(SemanticsProperties.EditableText)?.text == label
    }

    private fun createPeerBackend(
        network: InMemoryLanNetwork,
        deviceId: String,
        deviceName: String,
        port: Int,
        storage: InMemoryFileStorageManager = InMemoryFileStorageManager(),
    ): Triple<LanSpaceService, NoteRepositoryImp, () -> Unit> {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val db = inMemoryNoteeDatabase()
        val repo = NoteRepositoryImp(
            folderDao = db.folderDao(),
            noteDao = db.noteDao(),
            explorerOrderDao = db.explorerOrderDao(),
            trashDao = db.trashDao(),
            containerDao = db.containerDao(),
            applicationScope = scope,
            autosaveDebounceMillis = 60_000,
            appearanceState = AppearanceState(),
            spaceDao = db.spaceDao(),
        )
        val transport = FakeLanTransport(network, deviceId, deviceName, port)
        val service = LanSpaceService(transport, db, repo, scope, storage)
        service.start()
        return Triple(service, repo) {
            service.stop()
            scope.cancel()
            db.close()
        }
    }

    @Test
    fun sourceEditorRendersRemoteCursorAndRebasesConcurrentInput(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val app1 = EditorTestApp(
            lanSpaceServiceFactory = { db, repo, scope ->
                LanSpaceService(FakeLanTransport(network, "ui-src-1", "MacBook", 6201), db, repo, scope).also { it.start() }
            }
        )
        val (bobService, bobRepo, closeBob) = createPeerBackend(network, "ui-src-2", "Pixel 9", 6202)
        try {
            app1.noteRepository.ensureDefaultSpace("Personal")
            bobRepo.ensureDefaultSpace("Personal")
            app1.waitUntil("peer discovered") {
                app1.lanSpaceService!!.discoveredPeersFlow.value.any { it.deviceId == "ui-src-2" }
            }
            val bobPeer = app1.lanSpaceService!!.discoveredPeersFlow.value.single { it.deviceId == "ui-src-2" }
            val spaceId = app1.lanSpaceService!!.createLanSpace("LAN Source", invitePeer = bobPeer)

            app1.waitUntil("bob invited") { bobService.pendingInvitesFlow.value.isNotEmpty() }
            val bobSpaceId = bobService.acceptInvite(bobService.pendingInvitesFlow.value.single())
            app1.waitUntil("bob default folder") {
                bobRepo.getSpacesTreeFlow().first().spaces.any { it.space.id == bobSpaceId && it.tree.folders.isNotEmpty() }
            }

            val folderId = app1.noteRepository.getSpacesTreeFlow().first().spaces
                .first { it.space.id == spaceId }.tree.folders.first().folder.id
            val noteId = app1.noteRepository.createNote(
                place = NotePlace.Folder(folderId),
                title = "Source Note",
                content = "Hello Noteelus",
                uuid = "ui-note-src-1",
            )
            app1.noteRepository.openNoteAcrossSpaces(noteId)
            app1.waitUntil("bob gets note") {
                bobRepo.getSpacesTreeFlow().first().spaces
                    .firstOrNull { it.space.id == bobSpaceId }?.tree?.allNotes()?.any { it.uuid == "ui-note-src-1" } == true
            }
            val bobNote = bobRepo.getSpacesTreeFlow().first().spaces
                .first { it.space.id == bobSpaceId }.tree.allNotes().first { it.uuid == "ui-note-src-1" }
            bobRepo.openNoteAcrossSpaces(bobNote.id)

            val scene = TestScene {
                NoteeTheme {
                    EditorScreen(
                        editorUiState = app1.editorViewModel.editorUiState,
                        onEditorTextFieldValueChange = app1.editorViewModel::onEditorTextFieldValueChange,
                        onKeyShortcutPressed = app1.editorViewModel::onKeyShortcutPressed,
                    )
                }
            }
            try {
                // Bob selects "Hello" (0..5) -> Alice's EditorUiState receives Bob's cursor and renders cleanly
                val bobBuf = bobRepo.noteEditorSession.editorStateFlow.value.bufferId
                bobRepo.noteEditorSession.edit(bobBuf) { it.copy(selection = TextRange(0, 5)) }
                app1.waitUntil("alice editor gets bob cursor") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    app1.editorViewModel.editorUiState.remoteCursorsStateFlow.value.any {
                        it.deviceId == "ui-src-2" && it.selectionStart == 0 && it.selectionEnd == 5
                    }
                }
                scene.renderFrame()

                // Simulate stale-frame rebase: Bob inserts ">>> " at start, and Alice's frame still holds "Hello Noteelus"
                val aliceBuf = app1.bufferId!!
                val staleBase = app1.editorText
                assertEquals("Hello Noteelus", staleBase)
                bobRepo.noteEditorSession.edit(bobBuf) {
                    val updated = ">>> Hello Noteelus"
                    it.copy(text = updated, selection = TextRange(4))
                }
                app1.waitUntil("alice receives bob insertion") {
                    app1.editorText == ">>> Hello Noteelus"
                }
                // Stale pre-remote selection callback ("Noteelus", 6..14) even with already-updated baseText preserves Bob's insertion
                app1.ui {
                    app1.editorViewModel.editorUiState.onFieldValueChange!!.invoke(
                        aliceBuf,
                        ">>> Hello Noteelus",
                        TextFieldValue("Hello Noteelus", TextRange(6, 14)),
                    )
                }
                assertEquals(">>> Hello Noteelus", app1.editorText)
                assertEquals(TextRange(10, 18), app1.selection)

                // Now Alice types "!" at the end of her stale frame ("Hello Noteelus!")
                app1.ui {
                    app1.editorViewModel.editorUiState.onFieldValueChange!!.invoke(
                        aliceBuf,
                        staleBase,
                        TextFieldValue("Hello Noteelus!", TextRange("Hello Noteelus!".length)),
                    )
                }
                assertEquals(">>> Hello Noteelus!", app1.editorText)
                assertEquals(TextRange(">>> Hello Noteelus!".length), app1.selection)
            } finally {
                scene.close()
            }
        } finally {
            closeBob()
            app1.lanSpaceService?.stop()
            app1.close()
        }
    }

    @Test
    fun renderedPanePreservesFocusAndKeystrokesWhenRemoteInsertsBlocksAboveAndRendersRemoteCursor(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val app1 = EditorTestApp(
            lanSpaceServiceFactory = { db, repo, scope ->
                LanSpaceService(FakeLanTransport(network, "ui-pane-1", "MacBook", 6211), db, repo, scope).also { it.start() }
            }
        )
        val (bobService, bobRepo, closeBob) = createPeerBackend(network, "ui-pane-2", "Pixel 9", 6212)
        try {
            app1.noteRepository.ensureDefaultSpace("Personal")
            bobRepo.ensureDefaultSpace("Personal")
            app1.waitUntil("peer discovered") {
                app1.lanSpaceService!!.discoveredPeersFlow.value.any { it.deviceId == "ui-pane-2" }
            }
            val bobPeer = app1.lanSpaceService!!.discoveredPeersFlow.value.single { it.deviceId == "ui-pane-2" }
            val spaceId = app1.lanSpaceService!!.createLanSpace("LAN Pane", invitePeer = bobPeer)

            app1.waitUntil("bob invited") { bobService.pendingInvitesFlow.value.isNotEmpty() }
            val bobSpaceId = bobService.acceptInvite(bobService.pendingInvitesFlow.value.single())
            app1.waitUntil("bob default folder") {
                bobRepo.getSpacesTreeFlow().first().spaces.any { it.space.id == bobSpaceId && it.tree.folders.isNotEmpty() }
            }

            val folderId = app1.noteRepository.getSpacesTreeFlow().first().spaces
                .first { it.space.id == spaceId }.tree.folders.first().folder.id
            val noteId = app1.noteRepository.createNote(
                place = NotePlace.Folder(folderId),
                title = "Pane Note",
                content = "# Title One\n\nSecond paragraph",
                uuid = "ui-note-pane-1",
            )
            app1.noteRepository.openNoteAcrossSpaces(noteId)
            app1.waitUntil("bob gets note") {
                bobRepo.getSpacesTreeFlow().first().spaces
                    .firstOrNull { it.space.id == bobSpaceId }?.tree?.allNotes()?.any { it.uuid == "ui-note-pane-1" } == true
            }
            val bobNote = bobRepo.getSpacesTreeFlow().first().spaces
                .first { it.space.id == bobSpaceId }.tree.allNotes().first { it.uuid == "ui-note-pane-1" }
            bobRepo.openNoteAcrossSpaces(bobNote.id)

            val scene = TestScene {
                ProvideNoteeContextMenus {
                    NoteeTheme {
                        CompositionScreen(compositionUiState = app1.compositionViewModel.compositionUiState)
                    }
                }
            }
            try {
                app1.waitUntil("pane rendered") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    scene.texts.any { it.first == "Title One" } && scene.texts.any { it.first == "Second paragraph" }
                }

                // Alice clicks the right edge of "Title One" to edit at the end of the title in the rendered pane
                val titleBounds = scene.texts.first { it.first == "Title One" }.second
                scene.clickAt(titleBounds.right - 1f, titleBounds.center.y)
                app1.waitUntil("title is focused") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    scene.textFields.any { it.first == "Title One" } &&
                        app1.noteRepository.noteEditorSession.paneFocus != null
                }

                // Bob inserts a new heading & paragraph ABOVE Alice's focused Title, and leaves his cursor in "New intro"
                val bobBuf = bobRepo.noteEditorSession.editorStateFlow.value.bufferId
                val updatedNote = "# Inserted Heading\n\nNew intro\n\n# Title One\n\nSecond paragraph"
                bobRepo.noteEditorSession.edit(bobBuf) {
                    it.copy(text = updatedNote, selection = TextRange(24))
                }

                app1.waitUntil("alice receives updatedNote (got='${app1.editorText}')") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    app1.editorText == updatedNote
                }
                app1.waitUntil("alice pane builds Inserted Heading while keeping Title One focused") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    app1.renderedItems.filterIsInstance<com.melanoxy.noteelus.ui.screens.composition.CompositionItem.Title>()
                        .any { it.uiState.title.text == "Inserted Heading" } &&
                        scene.textFields.any { it.first == "Title One" }
                }
                app1.waitUntil("alice pane receives bob cursor 24 (got=${app1.compositionViewModel.compositionUiState.remoteCursorsStateFlow.value})") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    app1.compositionViewModel.compositionUiState.remoteCursorsStateFlow.value.any {
                        it.deviceId == "ui-pane-2" && it.selectionEnd == 24
                    }
                }

                // Alice's Title field MUST still have focus and typing a key must append cleanly into "# Title One"
                assertTrue(app1.noteRepository.noteEditorSession.paneFocus != null)
                assertTrue(scene.textFields.any { it.first == "Title One" })
                scene.typeText("!")
                app1.waitUntil("alice keystroke lands in Title One without losing focus (text='${app1.editorText}')") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    val titleLine = app1.editorText.lines().firstOrNull { it.startsWith("# Title") }
                    titleLine != null && '!' in titleLine
                }
                assertTrue(app1.noteRepository.noteEditorSession.paneFocus != null)
            } finally {
                scene.close()
            }
        } finally {
            closeBob()
            app1.lanSpaceService?.stop()
            app1.close()
        }
    }

    @Test
    fun compositionPaneRefreshesMissingLanAttachmentWhenBytesArriveOverLan(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val aliceStorage = InMemoryFileStorageManager()
        val bobStorage = InMemoryFileStorageManager()
        val app1 = EditorTestApp(
            fileStorageManager = aliceStorage,
            lanSpaceServiceFactory = { db, repo, scope ->
                LanSpaceService(
                    FakeLanTransport(network, "ui-att-1", "MacBook", 6221),
                    db,
                    repo,
                    scope,
                    aliceStorage,
                ).also { it.start() }
            }
        )
        val (bobService, bobRepo, closeBob) = createPeerBackend(network, "ui-att-2", "Pixel 9", 6222, storage = bobStorage)
        try {
            app1.noteRepository.ensureDefaultSpace("Personal")
            bobRepo.ensureDefaultSpace("Personal")
            app1.waitUntil("peer discovered") {
                app1.lanSpaceService!!.discoveredPeersFlow.value.any { it.deviceId == "ui-att-2" }
            }
            val bobPeer = app1.lanSpaceService!!.discoveredPeersFlow.value.single { it.deviceId == "ui-att-2" }
            val spaceId = app1.lanSpaceService!!.createLanSpace("LAN Media", invitePeer = bobPeer)

            app1.waitUntil("bob invited") { bobService.pendingInvitesFlow.value.isNotEmpty() }
            val bobSpaceId = bobService.acceptInvite(bobService.pendingInvitesFlow.value.single())
            app1.waitUntil("bob default folder") {
                bobRepo.getSpacesTreeFlow().first().spaces.any { it.space.id == bobSpaceId && it.tree.folders.isNotEmpty() }
            }

            val picName = "cccccccc-1111-2222-3333-444444444444.png"
            val picBytes = byteArrayOf(137.toByte(), 80, 78, 71, 13, 10, 26, 10)
            val bobFolderId = bobRepo.getSpacesTreeFlow().first().spaces
                .first { it.space.id == bobSpaceId }.tree.folders.first().folder.id
            bobRepo.createNote(
                place = NotePlace.Folder(bobFolderId),
                title = "Image Note",
                content = "![pic]($picName)",
                uuid = "ui-note-att-1",
            )

            app1.waitUntil("alice gets note") {
                app1.noteRepository.getSpacesTreeFlow().first().spaces
                    .firstOrNull { it.space.id == spaceId }?.tree?.allNotes()?.any { it.uuid == "ui-note-att-1" } == true
            }
            val aliceNote = app1.noteRepository.getSpacesTreeFlow().first().spaces
                .first { it.space.id == spaceId }.tree.allNotes().first { it.uuid == "ui-note-att-1" }
            app1.noteRepository.openNoteAcrossSpaces(aliceNote.id)

            val scene = TestScene {
                ProvideNoteeContextMenus {
                    NoteeTheme {
                        CompositionScreen(compositionUiState = app1.compositionViewModel.compositionUiState)
                    }
                }
            }
            try {
                app1.waitUntil("pane shows missing attachment") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    app1.renderedItems.filterIsInstance<CompositionItem.Attachment>()
                        .any { it.uiState.kind == NoteeAttachmentKind.Missing && it.uiState.isLanSpace }
                }

                // Bob gets the bytes and Alice retries -> pane automatically refreshes to Gallery!
                bobStorage.saveFileNamed(picName, picBytes)
                val missingItem = app1.renderedItems.filterIsInstance<CompositionItem.Attachment>()
                    .first { it.uiState.kind == NoteeAttachmentKind.Missing }
                missingItem.uiState.onRetry?.invoke(missingItem.uiState.files.first())

                app1.waitUntil("pane refreshes to Gallery once LAN attachment arrives") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    app1.renderedItems.filterIsInstance<CompositionItem.Attachment>()
                        .any { it.uiState.kind == NoteeAttachmentKind.Gallery && it.uiState.files.any { f -> f.name == picName } }
                }
            } finally {
                scene.close()
            }
        } finally {
            closeBob()
            app1.lanSpaceService?.stop()
            app1.close()
        }
    }

    @Test
    fun selectingPeerTextAddedInsideParagraphOrAboveInPrettyViewPreservesPeerText(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val app1 = EditorTestApp(
            lanSpaceServiceFactory = { db, repo, scope ->
                LanSpaceService(FakeLanTransport(network, "ui-sel-1", "MacBook", 6231), db, repo, scope).also { it.start() }
            }
        )
        val (bobService, bobRepo, closeBob) = createPeerBackend(network, "ui-sel-2", "Pixel 9", 6232)
        try {
            app1.noteRepository.ensureDefaultSpace("Personal")
            bobRepo.ensureDefaultSpace("Personal")
            app1.waitUntil("peer discovered") {
                app1.lanSpaceService!!.discoveredPeersFlow.value.any { it.deviceId == "ui-sel-2" }
            }
            val bobPeer = app1.lanSpaceService!!.discoveredPeersFlow.value.single { it.deviceId == "ui-sel-2" }
            val spaceId = app1.lanSpaceService!!.createLanSpace("LAN Select", invitePeer = bobPeer)

            app1.waitUntil("bob invited") { bobService.pendingInvitesFlow.value.isNotEmpty() }
            val bobSpaceId = bobService.acceptInvite(bobService.pendingInvitesFlow.value.single())
            app1.waitUntil("bob default folder") {
                bobRepo.getSpacesTreeFlow().first().spaces.any { it.space.id == bobSpaceId && it.tree.folders.isNotEmpty() }
            }

            val folderId = app1.noteRepository.getSpacesTreeFlow().first().spaces
                .first { it.space.id == spaceId }.tree.folders.first().folder.id
            val noteId = app1.noteRepository.createNote(
                place = NotePlace.Folder(folderId),
                title = "Select Peer Note",
                content = "Bonjour",
                uuid = "ui-note-sel-1",
            )
            app1.noteRepository.openNoteAcrossSpaces(noteId)
            app1.waitUntil("bob gets note") {
                bobRepo.getSpacesTreeFlow().first().spaces
                    .firstOrNull { it.space.id == bobSpaceId }?.tree?.allNotes()?.any { it.uuid == "ui-note-sel-1" } == true
            }
            val bobNote = bobRepo.getSpacesTreeFlow().first().spaces
                .first { it.space.id == bobSpaceId }.tree.allNotes().first { it.uuid == "ui-note-sel-1" }
            bobRepo.openNoteAcrossSpaces(bobNote.id)

            val scene = TestScene {
                ProvideNoteeContextMenus {
                    NoteeTheme {
                        CompositionScreen(compositionUiState = app1.compositionViewModel.compositionUiState)
                    }
                }
            }
            try {
                app1.waitUntil("pane rendered initial Bonjour") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    scene.texts.any { it.first == "Bonjour" }
                }

                // Case 1: Bob appends a second line to the same paragraph ("Bonjour\nTexte de Bob")
                val bobBuf = bobRepo.noteEditorSession.editorStateFlow.value.bufferId
                val withAppendedLine = "Bonjour\nTexte de Bob"
                bobRepo.noteEditorSession.edit(bobBuf) {
                    it.copy(text = withAppendedLine, selection = TextRange(withAppendedLine.length))
                }
                app1.waitUntil("alice pane renders Bob line") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    scene.texts.any { it.first == withAppendedLine }
                }

                // Alice clicks/drags on "Texte de Bob" inside that paragraph
                val appendedBounds = scene.texts.first { it.first == withAppendedLine }.second
                scene.drag(
                    appendedBounds.left + 8f,
                    appendedBounds.bottom - 6f,
                    appendedBounds.right - 6f,
                    appendedBounds.bottom - 6f,
                )
                app1.waitUntil("focused field preserves Bob appended line") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    scene.textFields.any { it.first == withAppendedLine }
                }
                assertEquals(withAppendedLine, app1.editorText)

                // Move focus away from the field before Bob inserts a paragraph above
                app1.ui {
                    app1.noteRepository.noteEditorSession.edit(app1.bufferId!!) {
                        it.copy(selection = TextRange(0))
                    }
                }
                // Click outside or reopen so no text field holds the pinned focus, or keep at rest
                // Clicking empty space below the block resets field editing to rest
                scene.clickAt(400f, appendedBounds.bottom + 80f)
                app1.waitUntil("field returns to rest") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    scene.texts.any { it.first == withAppendedLine }
                }

                // Case 2: Bob inserts a new paragraph ABOVE ("Bob paragraph\n\nBonjour\nTexte de Bob")
                val withParagraphAbove = "Bob paragraph\n\n$withAppendedLine"
                bobRepo.noteEditorSession.edit(bobBuf) {
                    it.copy(text = withParagraphAbove, selection = TextRange("Bob paragraph".length))
                }
                app1.waitUntil("alice pane renders Bob paragraph above") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    scene.texts.any { it.first == "Bob paragraph" }
                }

                // Alice clicks/drags inside Bob's new paragraph -> must show "Bob paragraph", never old slot 0 text!
                val bobParaBounds = scene.texts.first { it.first == "Bob paragraph" }.second
                scene.drag(
                    bobParaBounds.left + 4f,
                    bobParaBounds.center.y,
                    bobParaBounds.right - 4f,
                    bobParaBounds.center.y,
                )
                app1.waitUntil("focused field shows Bob paragraph") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    scene.textFields.any { it.first == "Bob paragraph" }
                }
                assertEquals(withParagraphAbove, app1.editorText)
                assertEquals(withParagraphAbove, bobRepo.noteEditorSession.editorStateFlow.value.textFieldValue.text)
            } finally {
                scene.close()
            }
        } finally {
            closeBob()
            app1.lanSpaceService?.stop()
            app1.close()
        }
    }
}
