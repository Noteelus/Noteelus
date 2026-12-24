package com.melanoxy.noteelus.ui.components.items.whiteboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.services.WhiteboardStorageService
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.notee.whiteboard.BoardElement
import com.melanoxy.noteelus.core.notee.whiteboard.BoardPoint
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.formatNoteeBoardFence
import com.melanoxy.noteelus.core.notee.noteeBoardKindOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocksUnprobed
import com.melanoxy.noteelus.core.notee.parseNoteeBoardFence
import com.melanoxy.noteelus.core.filekit.core.PickerMode
import com.melanoxy.noteelus.core.filekit.core.PickerType
import com.melanoxy.noteelus.core.filekit.rememberFilePickerLauncher
import com.melanoxy.noteelus.feature.whiteboard.WhiteboardEditor
import com.melanoxy.noteelus.feature.whiteboard.WhiteboardEditorState
import com.melanoxy.noteelus.feature.whiteboard.WhiteboardNoteCardDisplay
import com.melanoxy.noteelus.feature.whiteboard.WhiteboardPalette
import com.melanoxy.noteelus.feature.whiteboard.WhiteboardPeekNote
import com.melanoxy.noteelus.feature.whiteboard.WhiteboardPickableNote
import com.melanoxy.noteelus.feature.whiteboard.WhiteboardSidePeekPanel
import com.melanoxy.noteelus.feature.whiteboard.extractWhiteboardCardExcerpt
import com.melanoxy.noteelus.feature.whiteboard.whiteboardPickableNotesOf
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWhiteboard.WhiteboardPeekHost
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWhiteboard.rememberWhiteboardRenderAssets
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteTabMenuAction
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteeTabContent
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteeTabUiState
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.common.platformIsDesktop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Clock

@Composable
fun StandaloneWhiteboardWorkspace(
    noteId: Long?,
    noteUuid: String?,
    bufferId: Long,
    noteTitle: String,
    noteContent: String,
    openPlace: NotePlace?,
    isReadOnly: Boolean,
    noteeTabUiState: NoteeTabUiState,
    onTabMenuAction: (Long, NoteTabMenuAction) -> Unit,
    onRenameNote: (Long, String) -> Unit,
    onWriteNoteContent: (bufferId: Long, newContent: String) -> Unit,
    storageService: WhiteboardStorageService?,
    noteRepository: NoteRepository,
    vault: ContainerVault?,
    peekHost: WhiteboardPeekHost,
    focusedElementId: String?,
    onConsumeFocusedElement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val scope = rememberCoroutineScope()
    val isDesktop = platformIsDesktop()
    val tabs by noteeTabUiState.tabListStateFlow.collectAsStateWithLifecycle()
    val selectedTabIndex = tabs.indexOfFirst { it.selected }

    val parsedSpec = remember(noteContent) {
        parseNoteeBlocksUnprobed(noteContent)
            .filterIsInstance<NoteeBlock.Code>()
            .firstOrNull { noteeBoardKindOf(it.language) != null }
            ?.let(::parseNoteeBoardFence)
    }

    var dirtyDoc by remember(bufferId) { mutableStateOf<WhiteboardDocument?>(null) }
    var lastSavedDoc by remember(bufferId) { mutableStateOf<WhiteboardDocument?>(null) }
    var saveNonce by remember(bufferId) { mutableIntStateOf(0) }
    var loadedImages by remember(bufferId) { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    var noteCardsByUuid by remember(bufferId) { mutableStateOf<Map<String, WhiteboardNoteCardDisplay>>(emptyMap()) }
    var pickableNotes by remember(bufferId) { mutableStateOf<List<WhiteboardPickableNote>>(emptyList()) }

    val editorState = remember(bufferId) {
        WhiteboardEditorState(
            initialDocument = WhiteboardDocument(),
            isReadOnly = isReadOnly,
            onCommitDocument = { nextDoc ->
                dirtyDoc = nextDoc
                saveNonce++
            },
        )
    }

    // Load document, images & referenced note cards whenever note or storedFileName changes
    LaunchedEffect(noteId, parsedSpec?.storedFileName, storageService) {
        val storedFile = parsedSpec?.storedFileName
        val doc = if (storedFile != null && storageService != null) {
            storageService.loadBoard(noteId, storedFile) ?: WhiteboardDocument()
        } else {
            WhiteboardDocument()
        }
        if (dirtyDoc == null && doc != lastSavedDoc) {
            lastSavedDoc = doc
            editorState.syncExternalDocument(doc)
        }
        if (storageService != null && doc.elements.isNotEmpty()) {
            loadedImages = storageService.loadCanvasImages(noteId, doc)
        } else {
            loadedImages = emptyMap()
        }
    }

    // Resolve pickable notes & live Note Card previews cleanly
    LaunchedEffect(noteId, editorState.document.elements) {
        val spacesTree = runCatching { noteRepository.getSpacesTreeFlow().first() }.getOrNull()
        if (spacesTree != null) {
            pickableNotes = whiteboardPickableNotesOf(spacesTree, excludeNoteId = noteId, excludeNoteUuid = noteUuid)
        }
        val cards = editorState.document.elements.filterIsInstance<BoardElement.NoteCard>()
        if (cards.isEmpty()) {
            noteCardsByUuid = emptyMap()
            return@LaunchedEffect
        }
        val noteIndex = HashMap<String, Pair<NoteEntity, ContainerColor?>>()
        val lockedIds = HashSet<String>()
        if (spacesTree != null) {
            for (spaceBranch in spacesTree.spaces) {
                for (c in spaceBranch.tree.containers) {
                    if (c.container.isKeychain) continue
                    for (f in c.folders) {
                        for (n in f.notes) {
                            noteIndex[n.uuid.lowercase()] = n to c.container.color
                            if (c.isLocked) lockedIds += n.uuid.lowercase()
                        }
                    }
                    for (n in c.notes) {
                        noteIndex[n.uuid.lowercase()] = n to c.container.color
                        if (c.isLocked) lockedIds += n.uuid.lowercase()
                    }
                }
                for (f in spaceBranch.tree.folders) {
                    for (n in f.notes) noteIndex[n.uuid.lowercase()] = n to null
                }
            }
        }
        val missingUuids = cards.map { it.noteUuid.lowercase() }.filter { it !in noteIndex }.distinct()
        val extra = if (missingUuids.isNotEmpty()) {
            runCatching { noteRepository.getNotesByUuidsFlow(missingUuids).first() }.getOrElse { emptyList() }
                .associateBy { it.uuid.lowercase() }
        } else emptyMap()
        val map = HashMap<String, WhiteboardNoteCardDisplay>(cards.size)
        for (card in cards) {
            val uuid = card.noteUuid.lowercase()
            if (uuid in map) continue
            val lockedElsewhere = vault?.lockedNoteOf(uuid) != null || uuid in lockedIds
            val found = noteIndex[uuid]?.first ?: extra[uuid]
            val cColor = noteIndex[uuid]?.second
            when {
                lockedElsewhere -> map[uuid] = WhiteboardNoteCardDisplay(
                    noteUuid = uuid,
                    noteId = found?.id,
                    title = found?.title ?: card.cachedTitle,
                    excerpt = "",
                    iconRaw = found?.icon,
                    containerColor = cColor,
                    isLocked = true,
                )
                found == null || found.deletedAt != null -> map[uuid] = WhiteboardNoteCardDisplay(
                    noteUuid = uuid,
                    title = card.cachedTitle,
                    excerpt = card.cachedExcerpt,
                    isMissing = true,
                )
                else -> map[uuid] = WhiteboardNoteCardDisplay(
                    noteUuid = uuid,
                    noteId = found.id,
                    title = found.title,
                    excerpt = extractWhiteboardCardExcerpt(found.content),
                    iconRaw = found.icon,
                    containerColor = cColor,
                )
            }
        }
        noteCardsByUuid = map
    }

    // Search jump focus
    LaunchedEffect(focusedElementId, editorState.document.elements) {
        val target = focusedElementId ?: return@LaunchedEffect
        if (editorState.document.elements.any { it.id == target || (it is BoardElement.NoteCard && target == "note:${it.noteUuid.lowercase()}") }) {
            editorState.focusElement(target)
            onConsumeFocusedElement()
        }
    }

    suspend fun persistDocument(doc: WhiteboardDocument) {
        if (isReadOnly || storageService == null) return
        val newStored = storageService.saveBoard(
            noteId = noteId,
            draftPlace = openPlace,
            openText = noteContent,
            boardTitle = noteTitle,
            doc = doc,
        )
        val updatedContent = formatNoteeBoardFence(
            isStandalone = true,
            title = noteTitle,
            storedFileName = newStored,
            linkedNoteUuid = null,
            doc = doc,
        )
        onWriteNoteContent(bufferId, updatedContent)
        if (noteUuid != null) {
            storageService.recordVersionSnapshotIfNeeded(
                noteUuid = noteUuid,
                title = noteTitle,
                content = updatedContent,
                noteUpdatedMillis = Clock.System.now().toEpochMilliseconds(),
                noteId = noteId,
            )
        }
    }

    // Debounced auto-save (450ms)
    LaunchedEffect(saveNonce) {
        if (saveNonce == 0) return@LaunchedEffect
        delay(450)
        val pending = dirtyDoc ?: return@LaunchedEffect
        dirtyDoc = null
        lastSavedDoc = pending
        persistDocument(pending)
    }

    // Flush unsaved edits synchronously when switching tabs / leaving workspace
    DisposableEffect(bufferId) {
        onDispose {
            editorState.commitInlineTextEditIfAny()
            val pending = dirtyDoc ?: if (lastSavedDoc != null && editorState.document != lastSavedDoc) editorState.document else null
            if (pending != null && !isReadOnly && storageService != null) {
                dirtyDoc = null
                lastSavedDoc = pending
                scope.launch { persistDocument(pending) }
            }
        }
    }

    var pendingImagePos by remember(bufferId) { mutableStateOf<BoardPoint?>(null) }
    val appConfig = LocalAppConfiguration.current
    val imagePicker = rememberFilePickerLauncher(
        type = PickerType.Image,
        mode = PickerMode.Single,
        platformSettings = appConfig.platformSettings,
    ) { picked ->
        if (picked == null || isReadOnly || storageService == null) return@rememberFilePickerLauncher
        val worldPos = pendingImagePos
        pendingImagePos = null
        scope.launch {
            val bytes = runCatching { picked.readBytes() }.getOrNull() ?: return@launch
            val res = storageService.storeCanvasImage(noteId, openPlace, noteContent, picked.name, bytes) ?: return@launch
            val bmp = decodeWhiteboardImageBitmapOrNull(bytes)
            if (bmp != null) {
                loadedImages = loadedImages + (res.first to bmp)
            }
            editorState.placeImageElement(
                storedName = res.first,
                caption = picked.name,
                pixelWidth = res.second,
                pixelHeight = res.third,
                worldPos = worldPos,
            )
        }
    }

    var peekedNoteUuid by remember(bufferId) { mutableStateOf<String?>(null) }
    var peekedNote by remember(bufferId) { mutableStateOf<WhiteboardPeekNote?>(null) }
    LaunchedEffect(peekedNoteUuid, peekHost) {
        val uuid = peekedNoteUuid
        peekedNote = if (uuid != null) peekHost.loadNote(uuid) else null
    }

    val cardShape = if (isDesktop) {
        RoundedCornerShape(
            topStart = if (selectedTabIndex == 0) 0.dp else 10.dp,
            topEnd = 10.dp,
            bottomEnd = 10.dp,
            bottomStart = 10.dp,
        )
    } else {
        RoundedCornerShape(0.dp)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isDesktop) colors.windowBg else colors.cardBg)
            .padding(horizontal = if (isDesktop) DefaultPadding else 0.dp),
    ) {
        NoteeTabContent(
            noteeTabUiState = noteeTabUiState,
            onTabMenuAction = onTabMenuAction,
            showAdditionalOptions = true,
            showNewNoteButton = true,
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(bottom = if (isDesktop) DefaultPadding else 0.dp)
                .clip(cardShape)
                .background(WhiteboardPalette.canvasBackground(colors), cardShape)
                .then(
                    if (isDesktop) Modifier.border(1.dp, colors.border, cardShape)
                    else Modifier
                ),
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    WhiteboardEditor(
                        state = editorState,
                        title = noteTitle,
                        pickableNotes = pickableNotes,
                        assets = rememberWhiteboardRenderAssets(loadedImages, noteCardsByUuid),
                        onTitleChange = if (!isReadOnly && noteId != null) {
                            { nextTitle -> onRenameNote(noteId, nextTitle) }
                        } else null,
                        onOpenNoteCard = { uuid -> peekedNoteUuid = uuid },
                        onPickImage = { worldPos ->
                            if (!isReadOnly) {
                                pendingImagePos = worldPos
                                imagePicker.launch()
                            }
                        },
                        onDropFiles = { files, worldPos ->
                            if (isReadOnly || storageService == null) return@WhiteboardEditor
                            scope.launch {
                                files.forEachIndexed { idx, file ->
                                    val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@forEachIndexed
                                    val res = storageService.storeCanvasImage(noteId, openPlace, noteContent, file.name, bytes)
                                        ?: return@forEachIndexed
                                    val bmp = decodeWhiteboardImageBitmapOrNull(bytes)
                                    if (bmp != null) {
                                        loadedImages = loadedImages + (res.first to bmp)
                                    }
                                    editorState.placeImageElement(
                                        storedName = res.first,
                                        caption = file.name,
                                        pixelWidth = res.second,
                                        pixelHeight = res.third,
                                        worldPos = BoardPoint(worldPos.x + idx * 24f, worldPos.y + idx * 24f),
                                    )
                                }
                            }
                        },
                        hasSidePeek = peekedNote != null,
                        isSidePeekOpen = peekedNote != null,
                        onToggleSidePeek = {
                            if (peekedNote != null) peekedNoteUuid = null
                        },
                    )
                }

                AnimatedVisibility(
                    visible = peekedNote != null,
                    enter = expandHorizontally(tween(180)) + fadeIn(tween(150)),
                    exit = shrinkHorizontally(tween(150)) + fadeOut(tween(120)),
                ) {
                    peekedNote?.let { note ->
                        WhiteboardSidePeekPanel(
                            note = note,
                            onSaveContent = { targetId, newText -> peekHost.saveNoteContent(targetId, newText) },
                            onOpenFullNote = { peekHost.openFullNote(note.noteUuid) },
                            onClose = { peekedNoteUuid = null },
                        )
                    }
                }
            }
        }
    }
}

private fun decodeWhiteboardImageBitmapOrNull(bytes: ByteArray): ImageBitmap? =
    com.melanoxy.noteelus.core.notee.whiteboard.decodeWhiteboardImageBitmap(bytes)
