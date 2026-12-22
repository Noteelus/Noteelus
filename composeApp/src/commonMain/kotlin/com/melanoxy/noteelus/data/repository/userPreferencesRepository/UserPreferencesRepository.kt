package com.melanoxy.noteelus.data.repository.userPreferencesRepository

import com.melanoxy.noteelus.data.lan.LanReceiveDestination
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.AppLanguage
import com.melanoxy.noteelus.data.local.domain.model.EditorFont
import com.melanoxy.noteelus.data.local.domain.model.PaneFont
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.DesktopLayout
import com.melanoxy.noteelus.data.local.domain.model.LayoutMode
import com.melanoxy.noteelus.data.local.domain.model.NoteMediaStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

// The settings of this device. The database never leaves it, so none of them goes to Drive
interface UserPreferencesRepository {
    // The defaults of a fresh install until the first write
    val userPreferencesFlow: Flow<UserPreferencesEntity>
    fun getUserPreferences(): Flow<UserPreferencesEntity?>
    suspend fun upsertUserPreferences(userPreferencesEntity: UserPreferencesEntity)
    suspend fun setSortMode(sortMode: SortMode) // Nom or Date sorts again and leaves manual mode
    suspend fun setReopenLastNoteAtLaunch(reopen: Boolean)
    suspend fun setLastOpenNoteId(noteId: Long?) // null for a draft
    suspend fun setEditorShowLineNumber(show: Boolean)
    // The desktop window's layout, as it was left: the mode with its split, panels and windows
    suspend fun setLayout(mode: LayoutMode, layout: DesktopLayout)
    suspend fun setAlwaysOnTop(alwaysOnTop: Boolean)
    // Reads the stored value when acting, rather than the one last composed on screen
    suspend fun toggleAlwaysOnTop() = setAlwaysOnTop(!userPreferencesFlow.first().noteeIsAlwaysOnTop)
    suspend fun setTextScale(scale: Float) // brought into TEXT_SCALE_RANGE, NaN is ignored
    // Réglages version 2
    suspend fun setThemeMode(themeMode: ThemeMode)
    suspend fun setDarkBackground(darkBackground: DarkBackground)
    suspend fun setAccentColor(accentColor: AccentColor)
    suspend fun setLanguage(language: AppLanguage)
    suspend fun setTrashAutoEmpty(enabled: Boolean)
    suspend fun setEditorFont(editorFont: EditorFont)
    suspend fun setEditorLineSpacing(spacing: Float) // brought into EDITOR_LINE_SPACING_RANGE, NaN is ignored
    suspend fun setScrollSync(enabled: Boolean)
    suspend fun setAlignEditorTables(enabled: Boolean)
    suspend fun setAutoBackup(enabled: Boolean, folder: String?)
    suspend fun setLastAutoBackupMillis(millis: Long)
    suspend fun setExplorerFavouritesOnly(favouritesOnly: Boolean)
    // A container's id is written after a « c », since its ids and the folders' can be equal
    suspend fun setExplorerOpenFolderIds(folderIds: Set<Long>, containerIds: Set<Long> = emptySet())
    // « Animer les GIF », on by default: off, a gif shows its first frame. Kept in DeviceSettings,
    // out of the database, so that its schema stays as it is
    val animateGifsFlow: StateFlow<Boolean>
    suspend fun setAnimateGifs(enabled: Boolean)
    // « Afficher les identifiants », off by default: on, the editor shows the uuids of the links and
    // the files as the note holds them. Kept in DeviceSettings too
    val showIdentifiersFlow: StateFlow<Boolean>
    suspend fun setShowIdentifiers(enabled: Boolean)
    // Last active Space on this device, stored in DeviceSettings so Room schema stays untouched
    val activeSpaceIdFlow: StateFlow<Long?>
    suspend fun setActiveSpaceId(spaceId: Long?)
    // « Interligne du rendu », independent from the editor's line spacing. Kept in DeviceSettings
    // so that the Room database schema stays untouched
    val paneLineSpacingFlow: StateFlow<Float>
    suspend fun setPaneLineSpacing(spacing: Float) // brought into EDITOR_LINE_SPACING_RANGE, NaN is ignored
    // « Police du rendu », independent from the editor's monospace font. Kept in DeviceSettings
    val paneFontFlow: StateFlow<PaneFont>
        get() = paneFontFallback
    suspend fun setPaneFont(paneFont: PaneFont) = Unit
    // Default Google Drive attachment storage policy for newly created notes.
    val defaultNoteMediaStorageFlow: StateFlow<NoteMediaStorage>
        get() = defaultMediaStorageFallback
    suspend fun setDefaultNoteMediaStorage(mode: NoteMediaStorage) = Unit
    // Off by default: files opened from the OS import immediately into the active folder unless enabled.
    val askExternalImportDestinationFlow: StateFlow<Boolean>
        get() = askExternalImportDestinationFallback
    suspend fun setAskExternalImportDestination(ask: Boolean) = Unit
    // Direct LAN transfer receive preferences (kept in DeviceSettings; no DB schema change).
    val lanReceiveAskConfirmationFlow: StateFlow<Boolean>
        get() = lanReceiveAskConfirmationFallback
    suspend fun setLanReceiveAskConfirmation(ask: Boolean) = Unit
    val lanReceiveDestinationFlow: StateFlow<LanReceiveDestination>
        get() = lanReceiveDestinationFallback
    suspend fun setLanReceiveDestination(destination: LanReceiveDestination) = Unit
    val lanReceiveDiskFolderFlow: StateFlow<String?>
        get() = lanReceiveDiskFolderFallback
    suspend fun setLanReceiveDiskFolder(folder: String?) = Unit
}

private val paneFontFallback = MutableStateFlow(PaneFont.Inter)
private val defaultMediaStorageFallback = MutableStateFlow(NoteMediaStorage.ONLINE_ONLY_LARGE)
private val askExternalImportDestinationFallback = MutableStateFlow(false)
private val lanReceiveAskConfirmationFallback = MutableStateFlow(true)
private val lanReceiveDestinationFallback = MutableStateFlow(LanReceiveDestination.ASK)
private val lanReceiveDiskFolderFallback = MutableStateFlow<String?>(null)
