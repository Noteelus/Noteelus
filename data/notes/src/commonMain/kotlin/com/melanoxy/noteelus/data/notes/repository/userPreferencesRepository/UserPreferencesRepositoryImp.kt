package com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository

import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.database.model.LanReceiveDestination
import com.melanoxy.noteelus.core.database.dao.UserPreferencesDao
import com.melanoxy.noteelus.core.database.entities.userPreferences.TEXT_SCALE_RANGE
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.core.database.model.SortMode
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.AppLanguage
import com.melanoxy.noteelus.core.database.model.EDITOR_LINE_SPACING_DEFAULT
import com.melanoxy.noteelus.core.database.model.EDITOR_LINE_SPACING_RANGE
import com.melanoxy.noteelus.core.database.model.EditorFont
import com.melanoxy.noteelus.core.database.model.PaneFont
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.core.database.model.DarkBackground
import com.melanoxy.noteelus.core.database.model.DesktopLayout
import com.melanoxy.noteelus.core.database.model.LayoutMode
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.database.model.noteMediaStorageOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

// The settings in DeviceSettings' store
private const val ANIMATE_GIFS_KEY = "animateGifs"
private const val SHOW_IDENTIFIERS_KEY = "showIdentifiers"
private const val ACTIVE_SPACE_ID_KEY = "activeSpaceId"
private const val PANE_LINE_SPACING_KEY = "paneLineSpacing"
private const val PANE_FONT_KEY = "paneFont"
private const val DEFAULT_NOTE_MEDIA_STORAGE_KEY = "default_note_media_storage"
private const val ASK_EXTERNAL_IMPORT_DESTINATION_KEY = "askExternalImportDestination"
private const val LAN_RECEIVE_ASK_CONFIRM_KEY = "lan.direct.ask_confirm"
private const val LAN_RECEIVE_DESTINATION_KEY = "lan.direct.destination"
private const val LAN_RECEIVE_DISK_FOLDER_KEY = "lan.direct.disk_folder"

class UserPreferencesRepositoryImp(
    private val userPreferencesDao: UserPreferencesDao,
    // In memory unless the app's graph gives the platform's store: a test never writes the owner's
    private val deviceSettings: DeviceSettings = InMemoryDeviceSettings(),
) : UserPreferencesRepository {

    override val userPreferencesFlow: Flow<UserPreferencesEntity> =
        userPreferencesDao.getUserPreferences().map { it ?: UserPreferencesEntity() }

    override fun getUserPreferences(): Flow<UserPreferencesEntity?> =
        userPreferencesDao.getUserPreferences()

    override suspend fun upsertUserPreferences(userPreferencesEntity: UserPreferencesEntity) {
        userPreferencesDao.upsert(userPreferencesEntity)
    }

    private val animateGifs = MutableStateFlow(deviceSettings.boolean(ANIMATE_GIFS_KEY) ?: true)
    override val animateGifsFlow: StateFlow<Boolean> = animateGifs.asStateFlow()

    // Shown at once, written off the main thread
    override suspend fun setAnimateGifs(enabled: Boolean) {
        animateGifs.value = enabled
        withContext(Dispatchers.Default) { deviceSettings.setBoolean(ANIMATE_GIFS_KEY, enabled) }
    }

    private val showIdentifiers = MutableStateFlow(deviceSettings.boolean(SHOW_IDENTIFIERS_KEY) ?: false)
    override val showIdentifiersFlow: StateFlow<Boolean> = showIdentifiers.asStateFlow()

    override suspend fun setShowIdentifiers(enabled: Boolean) {
        showIdentifiers.value = enabled
        withContext(Dispatchers.Default) { deviceSettings.setBoolean(SHOW_IDENTIFIERS_KEY, enabled) }
    }

    private val activeSpaceId = MutableStateFlow(deviceSettings.int(ACTIVE_SPACE_ID_KEY)?.takeIf { it > 0 }?.toLong())
    override val activeSpaceIdFlow: StateFlow<Long?> = activeSpaceId.asStateFlow()

    override suspend fun setActiveSpaceId(spaceId: Long?) {
        activeSpaceId.value = spaceId
        withContext(Dispatchers.Default) { deviceSettings.setInt(ACTIVE_SPACE_ID_KEY, spaceId?.toInt() ?: 0) }
    }

    private val paneLineSpacing = MutableStateFlow(
        deviceSettings.float(PANE_LINE_SPACING_KEY)?.takeIf { !it.isNaN() }?.coerceIn(EDITOR_LINE_SPACING_RANGE)
            ?: EDITOR_LINE_SPACING_DEFAULT
    )
    override val paneLineSpacingFlow: StateFlow<Float> = paneLineSpacing.asStateFlow()

    override suspend fun setPaneLineSpacing(spacing: Float) {
        if (spacing.isNaN()) return
        val coerced = spacing.coerceIn(EDITOR_LINE_SPACING_RANGE)
        paneLineSpacing.value = coerced
        withContext(Dispatchers.Default) { deviceSettings.setFloat(PANE_LINE_SPACING_KEY, coerced) }
    }

    private val paneFont = MutableStateFlow(PaneFont.fromWire(deviceSettings.string(PANE_FONT_KEY)))
    override val paneFontFlow: StateFlow<PaneFont> = paneFont.asStateFlow()

    override suspend fun setPaneFont(paneFont: PaneFont) {
        this.paneFont.value = paneFont
        withContext(Dispatchers.Default) { deviceSettings.setString(PANE_FONT_KEY, paneFont.wireValue) }
    }

    private val defaultNoteMediaStorage = MutableStateFlow(
        deviceSettings.string(DEFAULT_NOTE_MEDIA_STORAGE_KEY)?.let(::noteMediaStorageOf)
            ?: NoteMediaStorage.ONLINE_ONLY_LARGE
    )
    override val defaultNoteMediaStorageFlow: StateFlow<NoteMediaStorage> = defaultNoteMediaStorage.asStateFlow()

    override suspend fun setDefaultNoteMediaStorage(mode: NoteMediaStorage) {
        defaultNoteMediaStorage.value = mode
        withContext(Dispatchers.Default) { deviceSettings.setString(DEFAULT_NOTE_MEDIA_STORAGE_KEY, mode.wireValue) }
    }

    private val askExternalImportDestination = MutableStateFlow(
        deviceSettings.boolean(ASK_EXTERNAL_IMPORT_DESTINATION_KEY) ?: false
    )
    override val askExternalImportDestinationFlow: StateFlow<Boolean> = askExternalImportDestination.asStateFlow()

    override suspend fun setAskExternalImportDestination(ask: Boolean) {
        askExternalImportDestination.value = ask
        withContext(Dispatchers.Default) { deviceSettings.setBoolean(ASK_EXTERNAL_IMPORT_DESTINATION_KEY, ask) }
    }

    private val lanReceiveAskConfirmation = MutableStateFlow(
        deviceSettings.boolean(LAN_RECEIVE_ASK_CONFIRM_KEY) ?: true
    )
    override val lanReceiveAskConfirmationFlow: StateFlow<Boolean> = lanReceiveAskConfirmation.asStateFlow()

    private val lanReceiveDestination = MutableStateFlow(
        LanReceiveDestination.fromKey(deviceSettings.string(LAN_RECEIVE_DESTINATION_KEY))
    )
    override val lanReceiveDestinationFlow: StateFlow<LanReceiveDestination> = lanReceiveDestination.asStateFlow()

    private val lanReceiveDiskFolder = MutableStateFlow(
        deviceSettings.string(LAN_RECEIVE_DISK_FOLDER_KEY)?.takeIf { it.isNotBlank() }
    )
    override val lanReceiveDiskFolderFlow: StateFlow<String?> = lanReceiveDiskFolder.asStateFlow()

    override suspend fun setLanReceiveAskConfirmation(ask: Boolean) {
        lanReceiveAskConfirmation.value = ask
        val adjustedDestination = if (!ask && lanReceiveDestination.value == LanReceiveDestination.ASK) {
            LanReceiveDestination.DISK.also { lanReceiveDestination.value = it }
        } else null
        withContext(Dispatchers.Default) {
            deviceSettings.batch {
                setBoolean(LAN_RECEIVE_ASK_CONFIRM_KEY, ask)
                if (adjustedDestination != null) {
                    setString(LAN_RECEIVE_DESTINATION_KEY, adjustedDestination.key)
                }
            }
        }
    }

    override suspend fun setLanReceiveDestination(destination: LanReceiveDestination) {
        lanReceiveDestination.value = destination
        val forceAsk = if (destination == LanReceiveDestination.ASK && !lanReceiveAskConfirmation.value) {
            true.also { lanReceiveAskConfirmation.value = true }
        } else null
        withContext(Dispatchers.Default) {
            deviceSettings.batch {
                setString(LAN_RECEIVE_DESTINATION_KEY, destination.key)
                if (forceAsk != null) {
                    setBoolean(LAN_RECEIVE_ASK_CONFIRM_KEY, forceAsk)
                }
            }
        }
    }

    override suspend fun setLanReceiveDiskFolder(folder: String?) {
        val normalized = folder?.trim()?.takeIf { it.isNotEmpty() }
        lanReceiveDiskFolder.value = normalized
        withContext(Dispatchers.Default) {
            deviceSettings.setString(LAN_RECEIVE_DISK_FOLDER_KEY, normalized.orEmpty())
        }
    }

    override suspend fun setSortMode(sortMode: SortMode) {
        userPreferencesDao.update { it.copy(sortMode = sortMode) }
    }

    override suspend fun setReopenLastNoteAtLaunch(reopen: Boolean) {
        userPreferencesDao.update { it.copy(reopenLastNoteAtLaunch = reopen) }
    }

    override suspend fun setLastOpenNoteId(noteId: Long?) {
        userPreferencesDao.update { it.copy(lastOpenNoteId = noteId) }
    }

    override suspend fun setEditorShowLineNumber(show: Boolean) {
        userPreferencesDao.update { it.copy(isEditorShowLineNumber = show) }
    }

    override suspend fun setLayout(mode: LayoutMode, layout: DesktopLayout) {
        userPreferencesDao.update { it.copy(layoutMode = mode.stored, desktopLayout = layout.encode()) }
    }

    override suspend fun setAlwaysOnTop(alwaysOnTop: Boolean) {
        userPreferencesDao.update { it.copy(noteeIsAlwaysOnTop = alwaysOnTop) }
    }

    // NaN is no size, and SQLite would store it as NULL: the setting stays as it was
    override suspend fun setTextScale(scale: Float) {
        if (scale.isNaN()) return
        userPreferencesDao.update { it.copy(textScale = scale.coerceIn(TEXT_SCALE_RANGE)) }
    }

    override suspend fun setThemeMode(themeMode: ThemeMode) {
        userPreferencesDao.update { it.copy(themeMode = themeMode) }
    }

    override suspend fun setDarkBackground(darkBackground: DarkBackground) {
        userPreferencesDao.update { it.copy(darkBackground = darkBackground) }
    }

    override suspend fun setAccentColor(accentColor: AccentColor) {
        userPreferencesDao.update { it.copy(accentColor = accentColor) }
    }

    override suspend fun setLanguage(language: AppLanguage) {
        userPreferencesDao.update { it.copy(language = language) }
    }

    override suspend fun setTrashAutoEmpty(enabled: Boolean) {
        userPreferencesDao.update { it.copy(trashAutoEmpty = enabled) }
    }

    override suspend fun setEditorFont(editorFont: EditorFont) {
        userPreferencesDao.update { it.copy(editorFont = editorFont) }
    }

    override suspend fun setEditorLineSpacing(spacing: Float) {
        if (spacing.isNaN()) return
        userPreferencesDao.update { it.copy(editorLineSpacing = spacing.coerceIn(EDITOR_LINE_SPACING_RANGE)) }
    }

    override suspend fun setScrollSync(enabled: Boolean) {
        userPreferencesDao.update { it.copy(scrollSync = enabled) }
    }

    override suspend fun setAlignEditorTables(enabled: Boolean) {
        userPreferencesDao.update { it.copy(editorTablesAsTyped = !enabled) }
    }

    // Off forgets nothing: the folder stays for the next time the switch goes on
    override suspend fun setAutoBackup(enabled: Boolean, folder: String?) {
        userPreferencesDao.update { it.copy(autoBackupEnabled = enabled, autoBackupFolder = folder ?: it.autoBackupFolder) }
    }

    override suspend fun setLastAutoBackupMillis(millis: Long) {
        userPreferencesDao.update { it.copy(lastAutoBackupMillis = millis) }
    }

    override suspend fun setExplorerFavouritesOnly(favouritesOnly: Boolean) {
        userPreferencesDao.update { it.copy(explorerFavouritesOnly = favouritesOnly) }
    }

    override suspend fun setExplorerOpenFolderIds(folderIds: Set<Long>, containerIds: Set<Long>) {
        val keys = folderIds.sorted().map { "$it" } + containerIds.sorted().map { "c$it" }
        userPreferencesDao.update { it.copy(explorerOpenFolderIds = keys.joinToString(",")) }
    }
}
