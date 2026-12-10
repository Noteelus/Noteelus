package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.data.importing.ImportLoss
import com.melanoxy.noteelus.data.importing.ImportRefusal
import com.melanoxy.noteelus.data.importing.ImportRefused
import com.melanoxy.noteelus.data.importing.ImportVerbatim
import com.melanoxy.noteelus.data.importing.ImportedDocument
import com.melanoxy.noteelus.data.importing.ImportedNote
import com.melanoxy.noteelus.data.importing.readImportedFile
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.services.NoteFiles
import com.melanoxy.noteelus.data.services.memoryForAnImport
import com.melanoxy.noteelus.data.services.noteTitleFor
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.utils.getString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.file_name_untitled
import noteelus.composeapp.generated.resources.import_file_too_big_here
import noteelus.composeapp.generated.resources.import_lost_active_content
import noteelus.composeapp.generated.resources.import_lost_annotations
import noteelus.composeapp.generated.resources.import_lost_colours
import noteelus.composeapp.generated.resources.import_lost_comments
import noteelus.composeapp.generated.resources.import_lost_cut_short
import noteelus.composeapp.generated.resources.import_lost_drawings
import noteelus.composeapp.generated.resources.import_lost_fonts
import noteelus.composeapp.generated.resources.import_lost_footnotes
import noteelus.composeapp.generated.resources.import_lost_formulas
import noteelus.composeapp.generated.resources.import_lost_headers_footers
import noteelus.composeapp.generated.resources.import_lost_line
import noteelus.composeapp.generated.resources.import_lost_links
import noteelus.composeapp.generated.resources.import_lost_merged_cells
import noteelus.composeapp.generated.resources.import_lost_nested_tables
import noteelus.composeapp.generated.resources.import_lost_page_layout
import noteelus.composeapp.generated.resources.import_lost_pages_no_text
import noteelus.composeapp.generated.resources.import_lost_pictures
import noteelus.composeapp.generated.resources.import_lost_remote_pictures
import noteelus.composeapp.generated.resources.import_lost_styles
import noteelus.composeapp.generated.resources.import_lost_tables_flattened
import noteelus.composeapp.generated.resources.import_lost_text_boxes
import noteelus.composeapp.generated.resources.import_lost_text_not_read
import noteelus.composeapp.generated.resources.import_lost_tracked_changes
import noteelus.composeapp.generated.resources.import_old_word
import noteelus.composeapp.generated.resources.import_pdf_encrypted
import noteelus.composeapp.generated.resources.import_pdf_nothing
import noteelus.composeapp.generated.resources.snackbar_files_not_imported
import noteelus.composeapp.generated.resources.snackbar_import_folder_deleted
import noteelus.composeapp.generated.resources.snackbar_no_folder_selected
import noteelus.composeapp.generated.resources.snackbar_notes_imported
import org.jetbrains.compose.resources.StringResource

// What Importer offers in the picker dialog (the zip reader is added beside it).
internal val IMPORTED_EXTENSIONS = listOf("md", "markdown", "txt", "json", "docx", "odt", "rtf", "html", "htm", "pdf")

// Android's picker shows every file; .doc is tried alongside IMPORTED_EXTENSIONS so picking an old Word file tells why it is refused.
private val TRIED_EXTENSIONS = IMPORTED_EXTENSIONS + "doc"
private const val MAX_IMPORT_TITLE_LENGTH = 120

internal fun isSupportedImportFileName(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase() in TRIED_EXTENSIONS

internal data class DocumentImportSummary(
    val importedNotes: Int,
    val message: String?,
    val isSuccess: Boolean,
)

internal suspend fun importDocumentFiles(
    files: List<PlatformFile>,
    place: NotePlace?,
    noteRepository: NoteRepository,
    noteFiles: NoteFiles?,
): DocumentImportSummary {
    val untitled = getString(Res.string.file_name_untitled)
    val documents = ImportedDocuments(place, noteFiles)
    val notes = mutableListOf<Pair<String, String>>()
    val leftOutNames = mutableListOf<String>()
    val refusalLines = mutableListOf<String>()

    files.forEach { file ->
        val name = runCatching { file.name }.getOrDefault("?")
        when (val imported = documents.readOne(file, name, untitled)) {
            is SingleFileImport.Note -> notes += imported.title to imported.text
            is SingleFileImport.RefusalLine -> refusalLines += imported.message
            SingleFileImport.LeftOut -> leftOutNames += name
        }
    }

    return saveAndSummarizeImportedNotes(
        notes = notes,
        place = place,
        noteRepository = noteRepository,
        extraLines = refusalLines,
        leftOutNames = leftOutNames,
    )
}

internal suspend fun saveAndSummarizeImportedNotes(
    notes: List<Pair<String, String>>,
    place: NotePlace?,
    noteRepository: NoteRepository,
    extraLines: List<String> = emptyList(),
    leftOutNames: List<String> = emptyList(),
    initialImportedNotes: Int = 0,
    containersCameBack: Int = 0,
): DocumentImportSummary {
    val lines = mutableListOf<String>()
    var importedNotes = initialImportedNotes
    var folderPlaceUnavailable = false
    var folderPlaceDeleted = false
    if (notes.isNotEmpty()) {
        when {
            place == null -> folderPlaceUnavailable = true
            !noteRepository.importNotes(place, notes) -> folderPlaceDeleted = true
            else -> importedNotes += notes.size
        }
    }
    if (importedNotes > 0) lines += getString(Res.string.snackbar_notes_imported, importedNotes)
    if (folderPlaceUnavailable) lines += getString(Res.string.snackbar_no_folder_selected)
    if (folderPlaceDeleted) lines += getString(Res.string.snackbar_import_folder_deleted)
    lines += extraLines
    if (leftOutNames.isNotEmpty()) lines += getString(Res.string.snackbar_files_not_imported, leftOutNames.joinToString(", "))
    val message = if (lines.isEmpty()) null else lines.joinToString(". ")
    return DocumentImportSummary(
        importedNotes = importedNotes,
        message = message,
        isSuccess = importedNotes > 0 || containersCameBack > 0,
    )
}

internal sealed interface SingleFileImport {
    data class Note(val title: String, val text: String) : SingleFileImport
    data class RefusalLine(val message: String) : SingleFileImport
    data object LeftOut : SingleFileImport
}

internal class ImportedDocuments(
    place: NotePlace?,
    noteFiles: NoteFiles?,
) {
    // Share one batch across all picked files so identical pictures inside one import reuse a single stored copy.
    private val pictureBatch = if (place != null) {
        noteFiles?.batch(noteId = null, draftPlace = place, openText = null)
    } else {
        null
    }

    suspend fun readOne(file: PlatformFile, name: String, untitled: String): SingleFileImport {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext !in TRIED_EXTENSIONS) return SingleFileImport.LeftOut
        return try {
            val room = memoryForAnImport()
            val outcome = withContext(Dispatchers.Default) {
                val bytes = zipBytesAtMost(file, room / 3L) ?: return@withContext null
                readImportedFile(bytes, name, room)
            } ?: return SingleFileImport.RefusalLine(getString(Res.string.import_file_too_big_here, name))

            when (outcome) {
                is ImportVerbatim -> SingleFileImport.Note(
                    title = noteTitleFor(name, untitled),
                    text = outcome.text,
                )
                is ImportRefused -> when (outcome.why) {
                    ImportRefusal.OldWord -> SingleFileImport.RefusalLine(getString(Res.string.import_old_word, name))
                    ImportRefusal.TooBig -> SingleFileImport.RefusalLine(getString(Res.string.import_file_too_big_here, name))
                    ImportRefusal.Encrypted -> SingleFileImport.RefusalLine(getString(Res.string.import_pdf_encrypted, name))
                    ImportRefusal.NothingReadable -> SingleFileImport.RefusalLine(getString(Res.string.import_pdf_nothing, name))
                    ImportRefusal.Unreadable,
                    ImportRefusal.Empty -> SingleFileImport.LeftOut
                }
                is ImportedNote -> renderDocument(outcome.document, name, untitled)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            SingleFileImport.LeftOut
        }
    }

    private suspend fun renderDocument(
        document: ImportedDocument,
        name: String,
        untitled: String,
    ): SingleFileImport.Note {
        val storedNames = if (pictureBatch == null || document.pictures.isEmpty()) {
            List(document.pictures.size) { null }
        } else {
            document.pictures.map { picture ->
                try {
                    val extension = picture.name.substringAfterLast('.', "")
                    pictureBatch.store(picture.name, extension, picture.bytes).storedName
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
            }
        }
        val rendered = withContext(Dispatchers.Default) {
            document.render { index -> storedNames.getOrNull(index) }
        }
        val lostSentence = buildImportLostLine(rendered.losses)
        val noteText = when {
            lostSentence == null -> rendered.text
            rendered.text.isEmpty() -> "*$lostSentence*"
            else -> "${rendered.text}\n\n*$lostSentence*"
        }
        val title = document.title
            ?.let(::normalizeImportTitle)
            ?.takeIf { it.isNotEmpty() }
            ?: normalizeImportTitle(noteTitleFor(name, untitled)).ifEmpty { untitled }
        return SingleFileImport.Note(title = title, text = noteText)
    }
}

internal fun importLostLine(
    losses: Map<ImportLoss, Int>,
    words: (ImportLoss) -> String,
    line: (String) -> String,
): String? {
    val parts = ImportLoss.entries.mapNotNull { loss ->
        val count = losses[loss] ?: 0
        when {
            count <= 0 -> null
            count == 1 -> words(loss)
            else -> "${words(loss)} ($count)"
        }
    }
    if (parts.isEmpty()) return null
    return line(parts.joinToString(", "))
}

internal fun normalizeImportTitle(raw: String): String {
    val singleLine = buildString {
        var needSpace = false
        for (ch in raw) {
            if (ch == '\r' || ch == '\n' || ch.isWhitespace()) {
                if (isNotEmpty()) needSpace = true
            } else {
                if (needSpace) {
                    append(' ')
                    needSpace = false
                }
                append(ch)
            }
        }
    }
    if (singleLine.length <= MAX_IMPORT_TITLE_LENGTH) return singleLine
    var cut = MAX_IMPORT_TITLE_LENGTH
    if (cut > 0 && singleLine[cut - 1].isHighSurrogate() && singleLine[cut].isLowSurrogate()) {
        cut--
    }
    return singleLine.substring(0, cut).trimEnd()
}

private suspend fun buildImportLostLine(losses: Map<ImportLoss, Int>): String? {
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

private fun lossWordResource(loss: ImportLoss): StringResource = when (loss) {
    ImportLoss.Footnotes -> Res.string.import_lost_footnotes
    ImportLoss.Comments -> Res.string.import_lost_comments
    ImportLoss.TextBoxes -> Res.string.import_lost_text_boxes
    ImportLoss.TrackedChanges -> Res.string.import_lost_tracked_changes
    ImportLoss.HeadersAndFooters -> Res.string.import_lost_headers_footers
    ImportLoss.Formulas -> Res.string.import_lost_formulas
    ImportLoss.RemotePictures -> Res.string.import_lost_remote_pictures
    ImportLoss.PicturesNotKept -> Res.string.import_lost_pictures
    ImportLoss.FontsAndSizes -> Res.string.import_lost_fonts
    ImportLoss.PageLayout -> Res.string.import_lost_page_layout
    ImportLoss.MergedCells -> Res.string.import_lost_merged_cells
    ImportLoss.StylesNotKept -> Res.string.import_lost_styles
    ImportLoss.Colours -> Res.string.import_lost_colours
    ImportLoss.ActiveContent -> Res.string.import_lost_active_content
    ImportLoss.Drawings -> Res.string.import_lost_drawings
    ImportLoss.LinksNotKept -> Res.string.import_lost_links
    ImportLoss.NestedTables -> Res.string.import_lost_nested_tables
    ImportLoss.PagesWithoutText -> Res.string.import_lost_pages_no_text
    ImportLoss.TextNotRead -> Res.string.import_lost_text_not_read
    ImportLoss.Annotations -> Res.string.import_lost_annotations
    ImportLoss.TablesFlattened -> Res.string.import_lost_tables_flattened
    ImportLoss.CutShort -> Res.string.import_lost_cut_short
}
