package com.melanoxy.noteelus.data.repository.noteRepository

import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.data.local.dao.FolderDao
import com.melanoxy.noteelus.data.local.dao.HookDao
import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteWithHooksEntity
import com.melanoxy.noteelus.ui.components.codeDetector.model.CodeLang
import com.melanoxy.noteelus.ui.components.codeDetector.parser.ParseResult
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeTheme
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeThemeType
import com.melanoxy.noteelus.ui.components.codeDetector.utils.parseCodeAsAnnotatedString
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlin.time.Clock

class NoteRepositoryImp(
    private val folderDao: FolderDao,
    private val noteDao: NoteDao,
    private val hookDao: HookDao,
) : NoteRepository {


    // ---- FOLDER ----

    private val selectedFolderMutableStateFlow = MutableStateFlow<Long?>(null)

    override fun setSelectedFolder(folderId: Long?) {
        setSelectedNote(null)
        selectedFolderMutableStateFlow.value = folderId
    }

    override val selectedFolderIdStateFlow = selectedFolderMutableStateFlow.asStateFlow()

    // ---- CRUD ----

    override suspend fun createFolder(folder: FolderEntity): Long {
        return folderDao.upsert(folder)
    }

    override suspend fun updateFolder(folder: FolderEntity) {
        folderDao.upsert(folder)
    }

    override suspend fun deleteFolder(folderId: Long) {
        setSelectedFolder(null)
        setSelectedNote(null)
        folderDao.softDelete(folderId, Clock.System.now().toEpochMilliseconds())
    }

    override fun getAllFoldersFlow(): Flow<List<FolderEntity>> {
        return folderDao.getAllFoldersFlow()
    }

    override fun getFolderById(folderId: Long): Flow<FolderEntity?> {
        return folderDao.getFolderById(folderId)
    }


    // ---- NOTE ----

    private val editorParser = PrettifyParser()
    private val editorTheme = CodeThemeType.NoteeLight.theme
        //if (noteeManager.isPlatformInDarkMode()) CodeThemeType.NoteeDark.theme else CodeThemeType.NoteeLight.theme todo fix theme on codeEditor
    private val editorLang = CodeLang.Notee


    private val selectedNoteMutableStateFlow = MutableStateFlow<Long?>(null)
    override val selectedNoteIdStateFlow = selectedNoteMutableStateFlow.asStateFlow()

    override fun setCurrentEditorNoteContent(noteContent: String) {
        currentNoteContentMutableStateFlow.value = TextFieldValue(
            parseCodeAsAnnotatedString(
                parser = editorParser,
                theme = editorTheme,
                lang = editorLang,
                code = noteContent,
            )
        )
    }

    override fun insertContentAtCursorPosition(content: String) {
        currentNoteContentMutableStateFlow.value = currentNoteContentStateFlow.value.copy(
            text = currentNoteContentMutableStateFlow.value.text.substring(0, currentNoteContentMutableStateFlow.value.selection.start) + content + currentNoteContentMutableStateFlow.value.text.substring(
                currentNoteContentMutableStateFlow.value.selection.start ))
    }


    override fun updateCurrentTextFieldEditorNote(textFieldValue: TextFieldValue) {
        currentNoteContentMutableStateFlow.value = textFieldValue.copy(
            annotatedString = parseCodeAsAnnotatedString(
                parser = editorParser,
                theme = editorTheme,
                lang = editorLang,
                code = textFieldValue.text,
            )
        )
    }

    override fun setCurrentTextFieldEditorNote(textFieldValue: TextFieldValue) {
        currentNoteContentMutableStateFlow.value = textFieldValue
    }


    private val currentNoteContentMutableStateFlow = MutableStateFlow(
        TextFieldValue(
            parseCodeAsAnnotatedString(
                parser = editorParser,
                theme = editorTheme,
                lang = editorLang,
                code = ""
            )
        )
    )
    override val currentNoteContentStateFlow = currentNoteContentMutableStateFlow.asStateFlow()

    private val parseResultListMutableStateFlow = MutableStateFlow<List<ParseResult>>(emptyList())
    override val parseResultListStateFlow = parseResultListMutableStateFlow.asStateFlow()
    override fun setParseResultList(parseResultList: List<ParseResult>) {
        parseResultListMutableStateFlow.value = parseResultList
    }

    override fun provideEditorThemeForNote(): CodeTheme {
        return editorTheme
    }

    override fun provideEditorParserForNote(): PrettifyParser {
        return editorParser
    }


    override fun setSelectedNote(noteId: Long?) {
        selectedNoteMutableStateFlow.value = noteId
    }

    // ---- CRUD ----
/*    override suspend fun createNote(note: NoteEntity): Long {
        val newNoteId= noteDao.upsert(note)
        setTempNoteContent("")
        setSelectedNote(null)
        return newNoteId
    }*/

    override suspend fun createNewNote(selectedFolderId: Long):Long {
        val newNoteId = noteDao.upsert(
            NoteEntity(
                folderId = selectedFolderId,
                title = "Notee ${getNotesAssociatedWithAFolderFlow(selectedFolderId).first().size + 1}",
                content = if(selectedNoteIdStateFlow.value == null) currentNoteContentStateFlow.value.text else "" // if there is already something written in the editor we use it as content
            )
        )
        setCurrentEditorNoteContent("")
        setSelectedNote(null)
        return newNoteId
    }

    override suspend fun updateNote(note: NoteEntity) {
        noteDao.upsert(note)
    }

    override suspend fun updateContentNote(noteId: Long, content: String, instant: Long) {
        noteDao.updateContentNote(noteId, content, instant)
    }

    override suspend fun deleteNote(noteId: Long) {
        setSelectedNote(null)
        noteDao.softDelete(noteId, Clock.System.now().toEpochMilliseconds())
        val selectedFolderId = selectedFolderIdStateFlow.value
        if (selectedFolderId != null) {
            setSelectedNote(
                getNotesAssociatedWithAFolderFlow(selectedFolderId).first().first().noteEntity.id
            )
        }

    }

    override fun getNotesAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteWithHooksEntity>> {
        return noteDao.getNotesAssociatedWithAFolderFlow(folderId)
    }

    override fun getNoteById(noteId: Long): Flow<NoteEntity?> {
        return noteDao.getNoteById(noteId)
    }


    // ---- HOOK ----


}