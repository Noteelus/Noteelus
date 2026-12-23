package com.melanoxy.noteelus.data.local.domain.entities.userPreferences

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.ColumnTypeConverters
import com.melanoxy.noteelus.core.common.Platform
import com.melanoxy.noteelus.data.local.database.converters.EditorFontConverter
import com.melanoxy.noteelus.data.local.database.converters.PlatformConverter
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.AppLanguage
import com.melanoxy.noteelus.data.local.domain.model.EDITOR_LINE_SPACING_DEFAULT
import com.melanoxy.noteelus.data.local.domain.model.EditorFont
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.DesktopLayout
import com.melanoxy.noteelus.data.local.domain.model.LayoutMode

const val USER_PREFERENCES_TABLE_NAME = "userPreferences"
const val USER_PREFERENCES_ID_ALIAS_FK = "userPreferencesId"

// The size of the text, as a factor of the size it has today: what the slider of Réglages offers
const val TEXT_SCALE_DEFAULT = 1.0f
val TEXT_SCALE_RANGE = 0.8f..1.6f

@Entity(tableName = USER_PREFERENCES_TABLE_NAME)
@ColumnTypeConverters(
    PlatformConverter::class,
    EditorFontConverter::class,
)
data class UserPreferencesEntity (
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val noteeIsAlwaysOnTop: Boolean = false,
    // The desktop layout the window was left in, a LayoutMode's number. The column of the setting
    // « Ouverture d'une note », whose 0 and 1 meant Avancé and Minimal as they do now: so the schema
    // stays at 7. No @ColumnInfo default, which would change it; a stored row keeps the value it had
    @ColumnInfo(name = "isEditorStartInMinimalistMode")
    val layoutMode: Int = LayoutMode.Default.stored,
    val isEditorShowLineNumber: Boolean = true,
    // The raw editor shows its tables as they are typed, their columns not lined up: off by default.
    // Kept in the column of a setting the app never used, 0 in every row, so that the schema stays
    // that of version 7 and no device starts empty for it
    @ColumnInfo(name = "grantRecordingPermissionTimeAsked")
    val editorTablesAsTyped: Boolean = false,
    val platform: Platform? = null,
    val appVersionName:String? = null,
    val appVersionCode: Int = 0,
    // The desktop window's split, panels and sizes, a DesktopLayout's line. In the column of an id
    // that no version ever wrote, so that the schema stays at 7
    @ColumnInfo(name = "uniqueId")
    val desktopLayout: String? = null,
    // The defaults are those of a fresh install, and of the migration to version 3
    @ColumnInfo(defaultValue = "Manual")
    val sortMode: SortMode = SortMode.Manual,
    @ColumnInfo(defaultValue = "1")
    val reopenLastNoteAtLaunch: Boolean = true,
    val lastOpenNoteId: Long? = null, // may name a note deleted since
    // On this device only. The default is that of the migration to version 4
    @ColumnInfo(defaultValue = "1.0")
    val textScale: Float = TEXT_SCALE_DEFAULT,
    // Réglages version 2, on this device only. The defaults are those of the migration to version 5,
    // the app as it was before them
    @ColumnInfo(defaultValue = "Light")
    val themeMode: ThemeMode = ThemeMode.Light,
    @ColumnInfo(defaultValue = "Graphite")
    val darkBackground: DarkBackground = DarkBackground.Graphite,
    @ColumnInfo(defaultValue = "Coral")
    val accentColor: AccentColor = AccentColor.Coral,
    @ColumnInfo(defaultValue = "System")
    val language: AppLanguage = AppLanguage.System,
    @ColumnInfo(defaultValue = "0")
    val trashAutoEmpty: Boolean = false,
    @ColumnInfo(defaultValue = "Mono")
    val editorFont: EditorFont = EditorFont.Mono,
    @ColumnInfo(defaultValue = "1.0")
    val editorLineSpacing: Float = EDITOR_LINE_SPACING_DEFAULT,
    @ColumnInfo(defaultValue = "0")
    val typewriterMode: Boolean = false,
    @ColumnInfo(defaultValue = "1")
    val scrollSync: Boolean = true, // the editor and the pane scroll together
    @ColumnInfo(defaultValue = "0")
    val autoBackupEnabled: Boolean = false,
    val autoBackupFolder: String? = null, // where the user chose, as the platform names it
    val lastAutoBackupMillis: Long? = null,
    @ColumnInfo(defaultValue = "0")
    val explorerFavouritesOnly: Boolean = false,
    @ColumnInfo(defaultValue = "")
    val explorerOpenFolderIds: String = "", // the ids of the open folders, then « c » and the id of each open container, comma separated
) {
    // The raw editor lines up its tables' columns, on the screen only. A getter with no field of its
    // own: Room makes no column of it (the schema test holds it at version 7)
    val alignEditorTables: Boolean get() = !editorTablesAsTyped
}

// Outside the entity: Room would take a property inside it for a column
val UserPreferencesEntity.keptLayoutMode: LayoutMode get() = LayoutMode.ofStored(layoutMode)
val UserPreferencesEntity.keptDesktopLayout: DesktopLayout get() = DesktopLayout.decode(desktopLayout, keptLayoutMode)
