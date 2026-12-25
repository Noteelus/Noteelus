package com.melanoxy.noteelus.feature.tiny

import com.melanoxy.noteelus.data.importing.ImportRefusal
import com.melanoxy.noteelus.data.importing.ImportRefused
import com.melanoxy.noteelus.data.importing.ImportVerbatim
import com.melanoxy.noteelus.data.importing.ImportedDocument
import com.melanoxy.noteelus.data.importing.ImportedNote
import com.melanoxy.noteelus.data.importing.readImportedFile
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.platform.ComicEntryNaturalComparator
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.core.platform.memoryForAnImport
import com.melanoxy.noteelus.core.platform.noteTitleFor
import com.melanoxy.noteelus.core.platform.platformFileSystem
import okio.Path.Companion.toPath
import com.melanoxy.noteelus.feature.explorer.DocumentImportSummary
import com.melanoxy.noteelus.feature.explorer.IMPORTED_EXTENSIONS
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.feature.explorer.importLostLine
import com.melanoxy.noteelus.feature.explorer.normalizeImportTitle
import com.melanoxy.noteelus.feature.explorer.saveAndSummarizeImportedNotes
import com.melanoxy.noteelus.feature.explorer.zipBytesAtMost
import com.melanoxy.noteelus.feature.explorer.lossWordResource
import com.melanoxy.noteelus.core.common.NativeText
import com.melanoxy.noteelus.core.common.getString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.space_default_name
import com.melanoxy.noteelus.core.resources.external_import_unsupported
import com.melanoxy.noteelus.core.resources.file_name_untitled
import com.melanoxy.noteelus.core.resources.import_file_too_big_here
import com.melanoxy.noteelus.core.resources.import_lost_line
import com.melanoxy.noteelus.core.resources.import_old_word
import com.melanoxy.noteelus.core.resources.import_pdf_encrypted
import com.melanoxy.noteelus.core.resources.import_pdf_nothing
import com.melanoxy.noteelus.core.resources.tiny_external_save_failed
import com.melanoxy.noteelus.core.resources.tiny_external_saved
import com.melanoxy.noteelus.data.importing.ImportLoss

enum class TinyViewMode {
    Rendered,
    Split,
    Source,
}

enum class TinyFileFormat {
    Markdown,
    PlainText,
    Json,
    RichDocument,
    Comic,
    Unsupported,
}

sealed interface TinyTabLoadState {
    data object Loading : TinyTabLoadState

    data class Ready(
        val title: String,
        val sourceText: String,
        val savedDiskText: String,
        val canSaveToDisk: Boolean,
        val isConvertedPreview: Boolean,
        val importedDocument: ImportedDocument? = null,
        // Maps temporary preview placeholder filename -> index in importedDocument.pictures
        val tempPictureBindings: Map<String, Int> = emptyMap(),
        // Maps temporary preview placeholder filename -> absolute path on disk for rendering
        val previewPicturePaths: Map<String, String> = emptyMap(),
        val lossNotice: String? = null,
    ) : TinyTabLoadState

    data class ComicReady(
        val title: String,
        val format: ComicFormat,
        val activePath: String?,
        val activeFileName: String,
        val folderSiblings: List<String> = emptyList(),
        val siblingIndex: Int = -1,
    ) : TinyTabLoadState {
        val hasPreviousSibling: Boolean
            get() = siblingIndex > 0 && siblingIndex < folderSiblings.size

        val hasNextSibling: Boolean
            get() = siblingIndex >= 0 && siblingIndex + 1 < folderSiblings.size

        val previousSiblingName: String?
            get() = if (hasPreviousSibling) tinyBasenameOf(folderSiblings[siblingIndex - 1]) else null

        val nextSiblingName: String?
            get() = if (hasNextSibling) tinyBasenameOf(folderSiblings[siblingIndex + 1]) else null
    }

    data class Error(val message: String) : TinyTabLoadState
}

data class TinyExternalTab(
    val id: Long,
    val file: PlatformFile,
    val fileName: String,
    val extension: String,
    val path: String?,
    val format: TinyFileFormat,
    val loadState: TinyTabLoadState = TinyTabLoadState.Loading,
    val viewMode: TinyViewMode = TinyViewMode.Rendered,
    val undoStack: List<String> = emptyList(),
    val redoStack: List<String> = emptyList(),
    val isSaving: Boolean = false,
    val statusMessage: String? = null,
    val isStatusError: Boolean = false,
) {
    val ready: TinyTabLoadState.Ready? get() = loadState as? TinyTabLoadState.Ready
    val comicReady: TinyTabLoadState.ComicReady? get() = loadState as? TinyTabLoadState.ComicReady

    val displayFileName: String get() = comicReady?.activeFileName ?: fileName
    val displayExtension: String get() = comicReady?.format?.extension ?: extension

    val isDirty: Boolean
        get() {
            val r = ready ?: return false
            return r.sourceText != r.savedDiskText
        }

    val canSaveNow: Boolean
        get() {
            val r = ready ?: return false
            return r.canSaveToDisk && isDirty && !isSaving
        }

    val canIntegrate: Boolean get() = ready != null || comicReady != null

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** The Notee/Markdown content shown in the Rendered pane (wraps JSON in a fenced ```json block). */
    fun renderedNoteeText(): String {
        val r = ready ?: return ""
        return when (format) {
            TinyFileFormat.Json -> wrapJsonFence(r.sourceText)
            else -> r.sourceText
        }
    }
}

data class TinyExternalSessionState(
    val tabs: List<TinyExternalTab> = emptyList(),
    val activeTabId: Long? = null,
) {
    val activeTab: TinyExternalTab? get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
    val hasOpenTabs: Boolean get() = tabs.isNotEmpty()
    val hasUnsavedDiskEdits: Boolean get() = tabs.any { it.canSaveNow }
    val integrableTabs: List<TinyExternalTab> get() = tabs.filter { it.canIntegrate }
}

private val DIRECT_TEXT_EXTENSIONS = setOf("md", "markdown", "txt", "json")
internal val COMIC_TINY_EXTENSIONS = listOf("cbz", "cbr", "cb7", "cbt")
private val TRIED_TINY_EXTENSIONS = (IMPORTED_EXTENSIONS + COMIC_TINY_EXTENSIONS + "doc").toSet()
private const val MAX_UNDO_HISTORY = 80

internal fun classifyTinyFormat(extension: String): TinyFileFormat = when (extension.lowercase()) {
    "md", "markdown" -> TinyFileFormat.Markdown
    "txt" -> TinyFileFormat.PlainText
    "json" -> TinyFileFormat.Json
    "docx", "odt", "rtf", "html", "htm", "pdf", "doc" -> TinyFileFormat.RichDocument
    "cbz", "cbr", "cb7", "cbt" -> TinyFileFormat.Comic
    else -> TinyFileFormat.Unsupported
}

private fun tinyBasenameOf(path: String): String {
    val norm = path.replace('\\', '/')
    return norm.substringAfterLast('/')
}

internal fun discoverComicFolderSiblings(filePath: String?): Pair<List<String>, Int> {
    if (filePath.isNullOrBlank()) return emptyList<String>() to -1
    return runCatching {
        val targetPath = filePath.toPath()
        val parent = targetPath.parent ?: return@runCatching emptyList<String>() to -1
        val children = platformFileSystem.list(parent)
        val siblings = children
            .filter { child ->
                val meta = runCatching { platformFileSystem.metadataOrNull(child) }.getOrNull()
                if (meta?.isDirectory == true) return@filter false
                val fmt = ComicFormat.fromFileName(child.name)
                fmt != null && fmt.isNativeComicArchive
            }
            .map { it.toString() }
            .sortedWith(ComicEntryNaturalComparator)
        val targetNorm = targetPath.toString().replace('\\', '/')
        val idx = siblings.indexOfFirst { it.replace('\\', '/').equals(targetNorm, ignoreCase = false) }
            .takeIf { it >= 0 }
            ?: siblings.indexOfFirst { tinyBasenameOf(it).equals(targetPath.name, ignoreCase = true) }
        siblings to idx
    }.getOrDefault(emptyList<String>() to -1)
}

internal fun wrapJsonFence(rawJson: String): String {
    val maxTicks = Regex("`+").findAll(rawJson).maxOfOrNull { it.value.length } ?: 0
    val fence = "`".repeat(maxOf(3, maxTicks + 1))
    return "$fence" + "json\n$rawJson\n$fence"
}

/**
 * Ephemeral multi-tab session for files opened from outside Noteelus ("Tiny Noteelus" mode).
 * Files stay completely outside the Noteelus database/library until the user explicitly chooses
 * to integrate one or more tabs.
 */
class TinyExternalSession(
    private val fileStorageManager: FileStorageManager? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val stateMutable = MutableStateFlow(TinyExternalSessionState())
    val state: StateFlow<TinyExternalSessionState> = stateMutable.asStateFlow()

    private var nextTabId = 1L

    val hasOpenTabs: Boolean get() = stateMutable.value.hasOpenTabs

    fun openFiles(files: List<PlatformFile>) {
        if (files.isEmpty()) return
        val tabsToLoad = mutableListOf<TinyExternalTab>()
        var selectId: Long? = null

        stateMutable.update { current ->
            val updatedTabs = current.tabs.toMutableList()
            for (file in files) {
                val path = runCatching { file.path }.getOrNull()
                val existing = if (path != null) updatedTabs.firstOrNull { it.path == path } else null
                if (existing != null) {
                    selectId = existing.id
                    continue
                }
                val fileName = runCatching { file.name }.getOrDefault("?")
                val ext = fileName.substringAfterLast('.', "").lowercase()
                val tab = TinyExternalTab(
                    id = nextTabId++,
                    file = file,
                    fileName = fileName,
                    extension = ext,
                    path = path,
                    format = classifyTinyFormat(ext),
                    loadState = TinyTabLoadState.Loading,
                )
                updatedTabs += tab
                tabsToLoad += tab
                selectId = tab.id
            }
            current.copy(
                tabs = updatedTabs,
                activeTabId = selectId ?: current.activeTabId ?: updatedTabs.firstOrNull()?.id,
            )
        }

        tabsToLoad.forEach { tab ->
            scope.launch { loadTab(tab) }
        }
    }

    fun selectTab(tabId: Long) {
        stateMutable.update { current ->
            if (current.tabs.none { it.id == tabId }) current else current.copy(activeTabId = tabId)
        }
    }

    fun selectRelativeTab(delta: Int) {
        stateMutable.update { current ->
            if (current.tabs.size < 2) return@update current
            val idx = current.tabs.indexOfFirst { it.id == current.activeTabId }.coerceAtLeast(0)
            val nextIdx = (idx + delta).mod(current.tabs.size)
            current.copy(activeTabId = current.tabs[nextIdx].id)
        }
    }

    fun setViewMode(tabId: Long, mode: TinyViewMode) {
        updateTab(tabId) { it.copy(viewMode = mode) }
    }

    fun navigateComicSibling(tabId: Long, delta: Int) {
        updateTab(tabId) { tab ->
            val comic = tab.comicReady ?: return@updateTab tab
            if (comic.folderSiblings.isEmpty() || comic.siblingIndex < 0) return@updateTab tab
            val nextIdx = comic.siblingIndex + delta
            if (nextIdx !in comic.folderSiblings.indices) return@updateTab tab
            val nextPath = comic.folderSiblings[nextIdx]
            val nextName = tinyBasenameOf(nextPath)
            val nextFormat = ComicFormat.fromFileName(nextName) ?: comic.format
            val nextTitle = normalizeImportTitle(noteTitleFor(nextName, comic.title)).ifEmpty { nextName.substringBeforeLast('.') }
            tab.copy(
                loadState = comic.copy(
                    title = nextTitle,
                    format = nextFormat,
                    activePath = nextPath,
                    activeFileName = nextName,
                    siblingIndex = nextIdx,
                ),
            )
        }
    }

    fun updateSourceText(tabId: Long, newText: String) {
        updateTab(tabId) { tab ->
            val ready = tab.ready ?: return@updateTab tab
            if (ready.sourceText == newText) return@updateTab tab
            val nextUndo = (tab.undoStack + ready.sourceText).takeLast(MAX_UNDO_HISTORY)
            tab.copy(
                loadState = ready.copy(sourceText = newText),
                undoStack = nextUndo,
                redoStack = emptyList(),
                statusMessage = null,
                isStatusError = false,
            )
        }
    }

    fun undo(tabId: Long) {
        updateTab(tabId) { tab ->
            val ready = tab.ready ?: return@updateTab tab
            val previous = tab.undoStack.lastOrNull() ?: return@updateTab tab
            tab.copy(
                loadState = ready.copy(sourceText = previous),
                undoStack = tab.undoStack.dropLast(1),
                redoStack = (tab.redoStack + ready.sourceText).takeLast(MAX_UNDO_HISTORY),
                statusMessage = null,
                isStatusError = false,
            )
        }
    }

    fun redo(tabId: Long) {
        updateTab(tabId) { tab ->
            val ready = tab.ready ?: return@updateTab tab
            val next = tab.redoStack.lastOrNull() ?: return@updateTab tab
            tab.copy(
                loadState = ready.copy(sourceText = next),
                undoStack = (tab.undoStack + ready.sourceText).takeLast(MAX_UNDO_HISTORY),
                redoStack = tab.redoStack.dropLast(1),
                statusMessage = null,
                isStatusError = false,
            )
        }
    }

    suspend fun saveToDisk(tabId: Long): Boolean {
        val tab = stateMutable.value.tabs.firstOrNull { it.id == tabId } ?: return false
        val ready = tab.ready ?: return false
        if (!ready.canSaveToDisk) return false

        updateTab(tabId) { it.copy(isSaving = true, statusMessage = null, isStatusError = false) }
        val ok = try {
            tab.file.writeText(ready.sourceText)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
        val msg = getString(if (ok) Res.string.tiny_external_saved else Res.string.tiny_external_save_failed)
        updateTab(tabId) { current ->
            val curReady = current.ready ?: return@updateTab current.copy(isSaving = false)
            current.copy(
                loadState = if (ok) curReady.copy(savedDiskText = ready.sourceText) else curReady,
                isSaving = false,
                statusMessage = msg,
                isStatusError = !ok,
            )
        }
        return ok
    }

    suspend fun saveAllDirtyToDisk(): Boolean {
        val dirtyIds = stateMutable.value.tabs.filter { it.canSaveNow }.map { it.id }
        var allOk = true
        for (id in dirtyIds) {
            if (!saveToDisk(id)) allOk = false
        }
        return allOk
    }

    fun clearStatus(tabId: Long) {
        updateTab(tabId) { it.copy(statusMessage = null, isStatusError = false) }
    }

    fun closeTab(tabId: Long) {
        var removed: TinyExternalTab? = null
        stateMutable.update { current ->
            val idx = current.tabs.indexOfFirst { it.id == tabId }
            if (idx < 0) return@update current
            removed = current.tabs[idx]
            val remaining = current.tabs.filterNot { it.id == tabId }
            val nextActive = when {
                remaining.isEmpty() -> null
                current.activeTabId != tabId -> current.activeTabId
                idx < remaining.size -> remaining[idx].id
                else -> remaining.last().id
            }
            current.copy(tabs = remaining, activeTabId = nextActive)
        }
        removed?.let(::cleanupTempPictures)
    }

    fun closeAll() {
        val oldTabs = stateMutable.value.tabs
        stateMutable.value = TinyExternalSessionState()
        oldTabs.forEach(::cleanupTempPictures)
    }

    /**
     * Integrates the selected open tab(s) permanently into Noteelus as notes in [targetPlace],
     * preserving any live edits made in Tiny Noteelus and persisting embedded rich-doc pictures
     * into [noteFiles]. Successfully integrated tabs are closed automatically.
     */
    suspend fun integrateTabs(
        tabIds: List<Long>,
        targetSpaceId: Long?,
        targetPlace: NotePlace?,
        noteRepository: NoteRepository,
        noteFiles: NoteFiles?,
        noteeManager: NoteeManager?,
    ): DocumentImportSummary {
        val targets = stateMutable.value.tabs.filter { it.id in tabIds && it.canIntegrate }
        if (targets.isEmpty()) {
            return DocumentImportSummary(importedNotes = 0, message = null, isSuccess = false)
        }

        if (noteRepository.activeSpaceIdFlow.value == null) {
            noteRepository.ensureDefaultSpace(
                defaultName = getString(Res.string.space_default_name),
                preferredSpaceId = null,
                reopenLastNote = false,
            )
        }
        if (targetSpaceId != null && targetSpaceId != noteRepository.activeSpaceIdFlow.value) {
            noteRepository.selectSpace(targetSpaceId, reopenLastNote = false)
        }
        val resolvedPlace = targetPlace ?: noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
        val pictureBatch = if (resolvedPlace != null) {
            noteFiles?.batch(noteId = null, draftPlace = resolvedPlace, openText = null)
        } else {
            null
        }

        val notes = mutableListOf<Pair<String, String>>()
        for (tab in targets) {
            val comic = tab.comicReady
            if (comic != null) {
                if (pictureBatch == null) continue
                val bytes = try {
                    withContext(Dispatchers.Default) {
                        val activePath = comic.activePath
                        if (!activePath.isNullOrBlank()) {
                            platformFileSystem.read(activePath.toPath()) { readByteArray() }
                        } else {
                            tab.file.readBytes()
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                } ?: continue
                val stored = try {
                    pictureBatch.store(comic.activeFileName, comic.format.extension, bytes)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                } ?: continue
                notes += comic.title to "![${comic.title}](${stored.storedName})"
                continue
            }

            val ready = tab.ready ?: continue
            var finalText = tab.renderedNoteeText()

            // Persist any embedded pictures from rich documents (DOCX/ODT) into the target vault/files
            val doc = ready.importedDocument
            if (doc != null && doc.pictures.isNotEmpty() && ready.tempPictureBindings.isNotEmpty() && pictureBatch != null) {
                for ((placeholderName, pictureIndex) in ready.tempPictureBindings) {
                    if (placeholderName !in finalText) continue
                    val picture = doc.pictures.getOrNull(pictureIndex) ?: continue
                    val storedName = try {
                        val ext = picture.name.substringAfterLast('.', "")
                        pictureBatch.store(picture.name, ext, picture.bytes).storedName
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        null
                    }
                    if (storedName != null) {
                        finalText = finalText.replace(placeholderName, storedName)
                    }
                }
            }
            notes += ready.title to finalText
        }

        val summary = saveAndSummarizeImportedNotes(
            notes = notes,
            place = resolvedPlace,
            noteRepository = noteRepository,
        )
        if (summary.isSuccess) {
            targets.forEach { closeTab(it.id) }
        }
        summary.message?.let { text ->
            val nativeText = NativeText.StringText(text)
            if (summary.isSuccess) noteeManager?.triggerNoteeSuccessSnackBar(nativeText)
            else noteeManager?.triggerNoteeSnackBar(nativeText)
        }
        return summary
    }

    private suspend fun loadTab(tab: TinyExternalTab) {
        val untitled = getString(Res.string.file_name_untitled)
        val ext = tab.extension
        if (ext !in TRIED_TINY_EXTENSIONS) {
            val msg = getString(Res.string.external_import_unsupported)
            updateTab(tab.id) { it.copy(loadState = TinyTabLoadState.Error(msg)) }
            return
        }

        if (tab.format == TinyFileFormat.Comic) {
            val comicFormat = ComicFormat.fromExtension(ext) ?: ComicFormat.CBZ
            val (siblings, idx) = withContext(Dispatchers.Default) {
                discoverComicFolderSiblings(tab.path)
            }
            val title = normalizeImportTitle(noteTitleFor(tab.fileName, untitled)).ifEmpty { untitled }
            updateTab(tab.id) {
                it.copy(
                    loadState = TinyTabLoadState.ComicReady(
                        title = title,
                        format = comicFormat,
                        activePath = tab.path,
                        activeFileName = tab.fileName,
                        folderSiblings = siblings,
                        siblingIndex = idx,
                    ),
                )
            }
            return
        }

        val loadedState: TinyTabLoadState = try {
            val room = memoryForAnImport()
            val bytes = withContext(Dispatchers.Default) { zipBytesAtMost(tab.file, room / 3L) }
            if (bytes == null) {
                val msg = getString(Res.string.import_file_too_big_here, tab.fileName)
                updateTab(tab.id) { it.copy(loadState = TinyTabLoadState.Error(msg)) }
                return
            }

            // Direct JSON files keep raw (or pretty) JSON in the editor so Cmd+S writes valid JSON back to disk
            if (ext == "json") {
                val outcome = withContext(Dispatchers.Default) { readImportedFile(bytes, tab.fileName, room) }
                when (outcome) {
                    is ImportRefused -> TinyTabLoadState.Error(refusalMessageOf(outcome.why, tab.fileName))
                    is ImportVerbatim -> TinyTabLoadState.Ready(
                        title = normalizeImportTitle(noteTitleFor(tab.fileName, untitled)).ifEmpty { untitled },
                        sourceText = outcome.text,
                        savedDiskText = outcome.text,
                        canSaveToDisk = tab.file.canWriteBack(),
                        isConvertedPreview = false,
                    )
                    is ImportedNote -> {
                        val rawDiskText = bytes.decodeToString().removePrefix("\uFEFF")
                        val prettyFromBlock = outcome.document.blocks
                            .filterIsInstance<com.melanoxy.noteelus.data.importing.ImportBlock.Code>()
                            .firstOrNull()?.text
                        val displayJson = prettyFromBlock ?: rawDiskText
                        TinyTabLoadState.Ready(
                            title = normalizeImportTitle(noteTitleFor(tab.fileName, untitled)).ifEmpty { untitled },
                            sourceText = displayJson,
                            savedDiskText = displayJson,
                            canSaveToDisk = tab.file.canWriteBack(),
                            isConvertedPreview = false,
                        )
                    }
                }
            } else {
                val outcome = withContext(Dispatchers.Default) { readImportedFile(bytes, tab.fileName, room) }
                when (outcome) {
                    is ImportVerbatim -> TinyTabLoadState.Ready(
                        title = normalizeImportTitle(noteTitleFor(tab.fileName, untitled)).ifEmpty { untitled },
                        sourceText = outcome.text,
                        savedDiskText = outcome.text,
                        canSaveToDisk = ext in DIRECT_TEXT_EXTENSIONS && tab.file.canWriteBack(),
                        isConvertedPreview = ext !in DIRECT_TEXT_EXTENSIONS,
                    )
                    is ImportRefused -> TinyTabLoadState.Error(refusalMessageOf(outcome.why, tab.fileName))
                    is ImportedNote -> if (ext == "txt") {
                        // Keep raw plain text verbatim so Cmd+S writes back untouched plain text
                        val rawText = bytes.decodeToString().removePrefix("\uFEFF")
                        TinyTabLoadState.Ready(
                            title = normalizeImportTitle(noteTitleFor(tab.fileName, untitled)).ifEmpty { untitled },
                            sourceText = rawText,
                            savedDiskText = rawText,
                            canSaveToDisk = tab.file.canWriteBack(),
                            isConvertedPreview = false,
                        )
                    } else {
                        renderEphemeralDocument(
                            tab = tab,
                            document = outcome.document,
                            untitled = untitled,
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            TinyTabLoadState.Error(getString(Res.string.external_import_unsupported))
        }

        updateTab(tab.id) { it.copy(loadState = loadedState) }
    }

    private suspend fun renderEphemeralDocument(
        tab: TinyExternalTab,
        document: ImportedDocument,
        untitled: String,
    ): TinyTabLoadState.Ready {
        val bindings = LinkedHashMap<String, Int>()
        val previewPaths = LinkedHashMap<String, String>()
        val placeholderNames = document.pictures.mapIndexed { idx, picture ->
            val picExt = picture.name.substringAfterLast('.', "png").lowercase().ifBlank { "png" }
            val tempName = "tiny_preview_${tab.id}_${idx}.$picExt"
            val savedPath = try {
                fileStorageManager?.saveTempFile(tempName, picture.bytes)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (savedPath != null) {
                bindings[tempName] = idx
                previewPaths[tempName] = savedPath
                tempName
            } else {
                null
            }
        }
        val rendered = withContext(Dispatchers.Default) {
            document.render { idx -> placeholderNames.getOrNull(idx) }
        }
        val lossNotice = buildTinyImportLostLine(rendered.losses)
        val title = document.title
            ?.let(::normalizeImportTitle)
            ?.takeIf { it.isNotEmpty() }
            ?: normalizeImportTitle(noteTitleFor(tab.fileName, untitled)).ifEmpty { untitled }
        val isPlainText = tab.extension == "txt"
        return TinyTabLoadState.Ready(
            title = title,
            sourceText = rendered.text,
            savedDiskText = rendered.text,
            canSaveToDisk = isPlainText && tab.file.canWriteBack(),
            isConvertedPreview = !isPlainText,
            importedDocument = document,
            tempPictureBindings = bindings,
            previewPicturePaths = previewPaths,
            lossNotice = lossNotice,
        )
    }

    private suspend fun refusalMessageOf(why: ImportRefusal, fileName: String): String = when (why) {
        ImportRefusal.OldWord -> getString(Res.string.import_old_word, fileName)
        ImportRefusal.TooBig -> getString(Res.string.import_file_too_big_here, fileName)
        ImportRefusal.Encrypted -> getString(Res.string.import_pdf_encrypted, fileName)
        ImportRefusal.NothingReadable -> getString(Res.string.import_pdf_nothing, fileName)
        ImportRefusal.Unreadable,
        ImportRefusal.Empty -> getString(Res.string.external_import_unsupported)
    }

    private fun cleanupTempPictures(tab: TinyExternalTab) {
        val names = tab.ready?.tempPictureBindings?.keys?.toList().orEmpty()
        if (names.isEmpty() || fileStorageManager == null) return
        scope.launch {
            names.forEach { name ->
                runCatching { fileStorageManager.deleteTempFile(name) }
            }
        }
    }

    private fun updateTab(tabId: Long, transform: (TinyExternalTab) -> TinyExternalTab) {
        stateMutable.update { current ->
            val idx = current.tabs.indexOfFirst { it.id == tabId }
            if (idx < 0) return@update current
            val next = current.tabs.toMutableList()
            next[idx] = transform(next[idx])
            current.copy(tabs = next)
        }
    }
}

private suspend fun buildTinyImportLostLine(losses: Map<ImportLoss, Int>): String? {
    if (losses.values.none { it > 0 }) return null
    val words = mutableMapOf<ImportLoss, String>()
    for (loss in ImportLoss.entries) {
        if ((losses[loss] ?: 0) > 0) {
            words[loss] = getString(lossWordResource(loss))
        }
    }
    val items = importLostLine(
        losses = losses,
        words = { loss -> words.getValue(loss) },
        line = { it },
    ) ?: return null
    return getString(Res.string.import_lost_line, items)
}
