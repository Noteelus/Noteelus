package com.melanoxy.noteelus.feature.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.melanoxy.noteelus.core.common.getAppVersion
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.common.platformIsWeb
import com.melanoxy.noteelus.core.common.window.TabletModePreference
import com.melanoxy.noteelus.core.common.window.TabletSettings
import com.melanoxy.noteelus.core.common.window.WindowClass
import com.melanoxy.noteelus.core.designsystem.window.LocalWindowClass
import com.melanoxy.noteelus.core.common.window.platformFollowsTheWindow
import com.melanoxy.noteelus.core.resources.settings_tablet_mode_auto
import com.melanoxy.noteelus.core.resources.settings_tablet_mode_description
import com.melanoxy.noteelus.core.resources.settings_tablet_mode_phone
import com.melanoxy.noteelus.core.resources.settings_tablet_mode_tablet
import com.melanoxy.noteelus.core.resources.settings_tablet_mode_title
import com.melanoxy.noteelus.core.designsystem.settings.CollapsibleSettingsSection
import com.melanoxy.noteelus.core.designsystem.settings.FontChoiceOption
import com.melanoxy.noteelus.core.designsystem.settings.SettingsAccentDots
import com.melanoxy.noteelus.core.designsystem.settings.SettingsAction
import com.melanoxy.noteelus.core.designsystem.settings.SettingsCard
import com.melanoxy.noteelus.core.designsystem.settings.SettingsDropdownRow
import com.melanoxy.noteelus.core.designsystem.settings.SettingsEmptyNoticeCard
import com.melanoxy.noteelus.core.designsystem.settings.SettingsFilterInput
import com.melanoxy.noteelus.core.designsystem.settings.SettingsFontPicker
import com.melanoxy.noteelus.core.designsystem.settings.SettingsGroupCard
import com.melanoxy.noteelus.core.designsystem.settings.SettingsRow
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSectionIcons
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSegmented
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSlider
import com.melanoxy.noteelus.core.designsystem.settings.SettingsStatusAmber
import com.melanoxy.noteelus.core.designsystem.settings.SettingsStatusGreen
import com.melanoxy.noteelus.core.designsystem.settings.SettingsStatusPill
import com.melanoxy.noteelus.core.designsystem.settings.SettingsStatusRed
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSubGroupHeader
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSwitchRow
import com.melanoxy.noteelus.core.designsystem.settings.rememberSettingsInsetGroupColors
import com.melanoxy.noteelus.core.designsystem.utils.formatDriveDateTime
import com.melanoxy.noteelus.data.update.install.PhoneInstaller
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.data.update.AppUpdateState
import com.melanoxy.noteelus.data.update.AppUpdater
import com.melanoxy.noteelus.data.update.UpdateErrorKind
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.melanoxy.noteelus.data.keychain.SecureClipboardController
import com.melanoxy.noteelus.data.drive.SharedDriveService
import com.melanoxy.noteelus.data.lan.LanDirectDiskWriter
import com.melanoxy.noteelus.core.database.model.LanReceiveDestination
import com.melanoxy.noteelus.data.lan.LanSpaceService
import com.melanoxy.noteelus.core.database.entities.space.isLanSpace
import com.melanoxy.noteelus.core.database.model.SpacesTree
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LanWifi
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Share
import com.melanoxy.noteelus.feature.shell.update.AppUpdateDialog
import com.melanoxy.noteelus.feature.shell.update.SuppressAppUpdateBanner
import com.melanoxy.noteelus.feature.keychain.KeychainSettingsSection
import com.melanoxy.noteelus.core.resources.settings_section_sharing
import com.melanoxy.noteelus.core.resources.settings_lan_ask_confirm
import com.melanoxy.noteelus.core.resources.settings_lan_ask_confirm_desc
import com.melanoxy.noteelus.core.resources.settings_lan_default_dest
import com.melanoxy.noteelus.core.resources.settings_lan_default_dest_desc
import com.melanoxy.noteelus.core.resources.settings_lan_dest_ask
import com.melanoxy.noteelus.core.resources.settings_lan_dest_current_note
import com.melanoxy.noteelus.core.resources.settings_lan_dest_disk
import com.melanoxy.noteelus.core.resources.settings_lan_dest_new_note
import com.melanoxy.noteelus.core.resources.settings_lan_disk_folder
import com.melanoxy.noteelus.core.resources.settings_lan_disk_folder_android_hint
import com.melanoxy.noteelus.core.resources.settings_lan_disk_folder_choose
import com.melanoxy.noteelus.core.resources.settings_lan_disk_folder_default
import com.melanoxy.noteelus.core.resources.settings_lan_disk_folder_reset
import com.melanoxy.noteelus.core.resources.settings_section_lan
import com.melanoxy.noteelus.core.resources.settings_subtitle_lan
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.feature.shell.vault.ContainerDialogs
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.designsystem.theme.containerSwatchOf
import com.melanoxy.noteelus.core.resources.trash_locked_detail
import com.melanoxy.noteelus.core.resources.trash_locked_line
import com.melanoxy.noteelus.core.resources.unlock_button
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureBridge
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.mcp.DesktopMcpBridge
import com.melanoxy.noteelus.data.mcp.McpServerRunState
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationBridge
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationPackKind
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationPackState
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchBridge
import com.melanoxy.noteelus.feature.shell.drive.LocalDriveConflictQueue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.snapshotFlow
import com.melanoxy.noteelus.core.database.entities.userPreferences.TEXT_SCALE_RANGE
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.AppLanguage
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.DarkBackground
import com.melanoxy.noteelus.core.database.model.EDITOR_LINE_SPACING_RANGE
import com.melanoxy.noteelus.core.database.model.EditorFont
import com.melanoxy.noteelus.core.database.model.PaneFont
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.core.database.model.TrashedNote
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.data.notes.services.BackupFolder
import com.melanoxy.noteelus.core.platform.CrashEventReporter
import com.melanoxy.noteelus.core.platform.DesktopGraphicsBridge
import com.melanoxy.noteelus.core.platform.DesktopRenderApiMode
import com.melanoxy.noteelus.core.platform.DesktopVsyncMode
import com.melanoxy.noteelus.core.filekit.FilePicker
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.NoteSharer
import com.melanoxy.noteelus.core.platform.buildGitHubCrashIssueUrl
import com.melanoxy.noteelus.core.platform.clearCrashLog
import com.melanoxy.noteelus.core.platform.readCrashLog
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.feature.explorer.SharedComponentViewModel
import com.melanoxy.noteelus.core.common.explorerDateLabel
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Search
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.EditorFontFamily
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeFontFamily
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.accentColorOf
import com.melanoxy.noteelus.core.designsystem.theme.darkNoteeColors
import kotlin.math.roundToInt
import com.melanoxy.noteelus.core.resources.settings_crash_auto_send
import com.melanoxy.noteelus.core.resources.settings_crash_auto_send_desc
import com.melanoxy.noteelus.core.resources.settings_export_action
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import com.melanoxy.noteelus.data.notes.demo.DemoContent
import com.melanoxy.noteelus.core.common.NativeText
import com.melanoxy.noteelus.core.common.getString
import com.melanoxy.noteelus.core.resources.semantic_badge_text
import com.melanoxy.noteelus.core.resources.settings_search_clear_a11y
import com.melanoxy.noteelus.core.resources.settings_search_empty
import com.melanoxy.noteelus.core.resources.settings_search_placeholder
import com.melanoxy.noteelus.core.resources.settings_demo_notes
import com.melanoxy.noteelus.core.resources.settings_demo_notes_action
import com.melanoxy.noteelus.core.resources.settings_desktop_install
import com.melanoxy.noteelus.core.resources.settings_desktop_install_action
import com.melanoxy.noteelus.core.resources.settings_desktop_install_detail
import com.melanoxy.noteelus.core.resources.settings_phone_install
import com.melanoxy.noteelus.core.resources.settings_desktop_install
import com.melanoxy.noteelus.core.resources.settings_desktop_install_action
import com.melanoxy.noteelus.core.resources.settings_desktop_install_detail
import com.melanoxy.noteelus.core.resources.settings_phone_install_action
import com.melanoxy.noteelus.core.resources.settings_desktop_install
import com.melanoxy.noteelus.core.resources.settings_desktop_install_action
import com.melanoxy.noteelus.core.resources.settings_desktop_install_detail
import com.melanoxy.noteelus.core.resources.settings_phone_install_detail
import com.melanoxy.noteelus.core.resources.settings_demo_notes_detail
import com.melanoxy.noteelus.core.resources.web_session_ephemeral_notice
import com.melanoxy.noteelus.core.resources.web_session_sign_out_action
import com.melanoxy.noteelus.core.resources.web_session_sign_out_desc
import com.melanoxy.noteelus.core.resources.web_session_sign_out_title
import com.melanoxy.noteelus.core.resources.snackbar_demo_notes_already_there
import com.melanoxy.noteelus.core.resources.snackbar_demo_notes_created
import com.melanoxy.noteelus.core.resources.snackbar_demo_notes_failed
import com.melanoxy.noteelus.core.resources.snackbar_demo_notes_in_trash
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.dialog_box_confirm_delete
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.settings_accent
import com.melanoxy.noteelus.core.resources.settings_accent_blue
import com.melanoxy.noteelus.core.resources.settings_accent_coral
import com.melanoxy.noteelus.core.resources.settings_accent_gold
import com.melanoxy.noteelus.core.resources.settings_accent_green
import com.melanoxy.noteelus.core.resources.settings_accent_violet
import com.melanoxy.noteelus.core.resources.settings_always_on_top
import com.melanoxy.noteelus.core.resources.settings_animate_gifs
import com.melanoxy.noteelus.core.resources.settings_animate_gifs_off
import com.melanoxy.noteelus.core.resources.settings_animate_gifs_on
import com.melanoxy.noteelus.core.resources.settings_auto_backup
import com.melanoxy.noteelus.core.resources.settings_auto_backup_choose
import com.melanoxy.noteelus.core.resources.settings_auto_backup_detail
import com.melanoxy.noteelus.core.resources.settings_auto_backup_folder
import com.melanoxy.noteelus.core.resources.settings_auto_backup_last
import com.melanoxy.noteelus.core.resources.settings_auto_backup_no_folder
import com.melanoxy.noteelus.core.resources.settings_auto_backup_where_android
import com.melanoxy.noteelus.core.resources.settings_auto_backup_where_android_app
import com.melanoxy.noteelus.core.resources.settings_auto_backup_where_ios
import com.melanoxy.noteelus.core.resources.settings_close
import com.melanoxy.noteelus.core.resources.settings_contact_support
import com.melanoxy.noteelus.core.resources.settings_contact_support_copied
import com.melanoxy.noteelus.core.resources.settings_user_guide
import com.melanoxy.noteelus.core.resources.settings_user_guide_copied
import com.melanoxy.noteelus.core.resources.settings_updates
import com.melanoxy.noteelus.core.resources.settings_updates_auto_check
import com.melanoxy.noteelus.core.resources.settings_updates_auto_check_detail
import com.melanoxy.noteelus.core.resources.settings_updates_beta_channel
import com.melanoxy.noteelus.core.resources.settings_updates_beta_channel_detail
import com.melanoxy.noteelus.core.resources.settings_updates_available
import com.melanoxy.noteelus.core.resources.settings_updates_check
import com.melanoxy.noteelus.core.resources.settings_updates_checking
import com.melanoxy.noteelus.core.resources.settings_updates_open_action
import com.melanoxy.noteelus.core.resources.settings_updates_ready
import com.melanoxy.noteelus.core.resources.settings_updates_up_to_date
import com.melanoxy.noteelus.core.resources.update_banner_restart
import com.melanoxy.noteelus.core.resources.update_error_check
import com.melanoxy.noteelus.core.resources.settings_dark_background
import com.melanoxy.noteelus.core.resources.settings_dark_graphite
import com.melanoxy.noteelus.core.resources.settings_dark_ink
import com.melanoxy.noteelus.core.resources.settings_dark_moka
import com.melanoxy.noteelus.core.resources.settings_editor_font
import com.melanoxy.noteelus.core.resources.settings_editor_group_editor
import com.melanoxy.noteelus.core.resources.settings_editor_group_rendered
import com.melanoxy.noteelus.core.resources.settings_editor_group_shared
import com.melanoxy.noteelus.core.resources.settings_editor_line_spacing
import com.melanoxy.noteelus.core.resources.settings_editor_sample
import com.melanoxy.noteelus.core.resources.settings_font
import com.melanoxy.noteelus.core.resources.settings_line_spacing
import com.melanoxy.noteelus.core.resources.settings_pretty_font
import com.melanoxy.noteelus.core.resources.settings_pretty_line_spacing
import com.melanoxy.noteelus.core.resources.settings_export_all
import com.melanoxy.noteelus.core.resources.settings_language
import com.melanoxy.noteelus.core.resources.settings_language_chinese
import com.melanoxy.noteelus.core.resources.settings_language_english
import com.melanoxy.noteelus.core.resources.settings_language_french
import com.melanoxy.noteelus.core.resources.settings_language_portuguese
import com.melanoxy.noteelus.core.resources.settings_language_russian
import com.melanoxy.noteelus.core.resources.settings_language_spanish
import com.melanoxy.noteelus.core.resources.settings_language_system
import com.melanoxy.noteelus.core.resources.settings_language_turkish
import com.melanoxy.noteelus.core.resources.settings_line_numbers
import com.melanoxy.noteelus.core.resources.settings_ask_import_destination
import com.melanoxy.noteelus.core.resources.settings_ask_import_destination_description
import com.melanoxy.noteelus.core.resources.settings_launch_at_startup
import com.melanoxy.noteelus.core.resources.settings_launch_at_startup_desc
import com.melanoxy.noteelus.core.resources.settings_graphics_renderer
import com.melanoxy.noteelus.core.resources.settings_graphics_renderer_active
import com.melanoxy.noteelus.core.resources.settings_graphics_renderer_auto
import com.melanoxy.noteelus.core.resources.settings_graphics_renderer_desc
import com.melanoxy.noteelus.core.resources.settings_graphics_renderer_direct3d
import com.melanoxy.noteelus.core.resources.settings_graphics_renderer_opengl
import com.melanoxy.noteelus.core.resources.settings_graphics_renderer_restart
import com.melanoxy.noteelus.core.resources.settings_graphics_renderer_software
import com.melanoxy.noteelus.core.resources.settings_graphics_vsync
import com.melanoxy.noteelus.core.resources.settings_graphics_vsync_auto
import com.melanoxy.noteelus.core.resources.settings_graphics_vsync_desc
import com.melanoxy.noteelus.core.resources.settings_graphics_vsync_off
import com.melanoxy.noteelus.core.resources.settings_graphics_vsync_on
import com.melanoxy.noteelus.core.resources.settings_reopen_last_note
import com.melanoxy.noteelus.core.resources.keychain_settings_section_title
import com.melanoxy.noteelus.core.resources.mcp_settings_status_error
import com.melanoxy.noteelus.core.resources.mcp_settings_status_listening
import com.melanoxy.noteelus.core.resources.mcp_settings_status_locked
import com.melanoxy.noteelus.core.resources.mcp_settings_status_stopped
import com.melanoxy.noteelus.core.resources.settings_group_data_app
import com.melanoxy.noteelus.core.resources.settings_group_general
import com.melanoxy.noteelus.core.resources.settings_group_security_tools
import com.melanoxy.noteelus.core.resources.settings_group_workspace
import com.melanoxy.noteelus.core.resources.settings_section_about
import com.melanoxy.noteelus.core.resources.settings_section_appearance
import com.melanoxy.noteelus.core.resources.settings_section_capture
import com.melanoxy.noteelus.core.resources.settings_section_editor
import com.melanoxy.noteelus.core.resources.settings_section_general
import com.melanoxy.noteelus.core.resources.settings_section_google
import com.melanoxy.noteelus.core.resources.settings_section_local_ai
import com.melanoxy.noteelus.core.resources.settings_section_lock
import com.melanoxy.noteelus.core.resources.settings_section_mcp
import com.melanoxy.noteelus.core.resources.settings_section_notes_and_data
import com.melanoxy.noteelus.core.resources.settings_section_shortcuts
import com.melanoxy.noteelus.core.resources.settings_section_window
import com.melanoxy.noteelus.core.resources.settings_subtitle_about
import com.melanoxy.noteelus.core.resources.settings_subtitle_capture
import com.melanoxy.noteelus.core.resources.settings_subtitle_general
import com.melanoxy.noteelus.core.resources.settings_subtitle_google
import com.melanoxy.noteelus.core.resources.settings_subtitle_keychain
import com.melanoxy.noteelus.core.resources.settings_subtitle_local_ai
import com.melanoxy.noteelus.core.resources.settings_subtitle_lock
import com.melanoxy.noteelus.core.resources.settings_subtitle_mcp
import com.melanoxy.noteelus.core.resources.settings_subtitle_notes_data
import com.melanoxy.noteelus.core.resources.settings_subtitle_shortcuts
import com.melanoxy.noteelus.core.resources.settings_subtitle_window
import com.melanoxy.noteelus.core.resources.settings_shortcut_agenda
import com.melanoxy.noteelus.core.resources.settings_shortcut_comic_library
import com.melanoxy.noteelus.core.resources.settings_shortcut_notes_map
import com.melanoxy.noteelus.core.resources.settings_shortcut_back
import com.melanoxy.noteelus.core.resources.settings_shortcut_bold
import com.melanoxy.noteelus.core.resources.settings_shortcut_forward
import com.melanoxy.noteelus.core.resources.settings_shortcut_files
import com.melanoxy.noteelus.core.resources.settings_shortcut_find
import com.melanoxy.noteelus.core.resources.settings_shortcut_italic
import com.melanoxy.noteelus.core.resources.settings_shortcut_redo
import com.melanoxy.noteelus.core.resources.settings_shortcut_replace
import com.melanoxy.noteelus.core.resources.settings_shortcut_underline
import com.melanoxy.noteelus.core.resources.settings_shortcut_undo
import com.melanoxy.noteelus.core.resources.settings_text_size
import com.melanoxy.noteelus.core.resources.settings_theme
import com.melanoxy.noteelus.core.resources.settings_theme_dark
import com.melanoxy.noteelus.core.resources.settings_theme_light
import com.melanoxy.noteelus.core.resources.settings_theme_system
import com.melanoxy.noteelus.core.resources.settings_title
import com.melanoxy.noteelus.core.resources.settings_trash_auto_empty
import com.melanoxy.noteelus.core.resources.settings_trash_confirm_delete_message
import com.melanoxy.noteelus.core.resources.settings_trash_confirm_delete_title
import com.melanoxy.noteelus.core.resources.settings_trash_confirm_empty_message
import com.melanoxy.noteelus.core.resources.settings_trash_confirm_empty_title
import com.melanoxy.noteelus.core.resources.settings_trash_delete_forever
import com.melanoxy.noteelus.core.resources.settings_trash_empty
import com.melanoxy.noteelus.core.resources.settings_trash_empty_message
import com.melanoxy.noteelus.core.resources.settings_trash_filter_empty
import com.melanoxy.noteelus.core.resources.settings_trash_filter_placeholder
import com.melanoxy.noteelus.core.resources.settings_trash_restore
import com.melanoxy.noteelus.core.resources.settings_trash_title
import com.melanoxy.noteelus.core.resources.settings_scroll_sync
import com.melanoxy.noteelus.core.resources.settings_align_tables
import com.melanoxy.noteelus.core.resources.settings_align_tables_detail
import com.melanoxy.noteelus.core.resources.settings_show_identifiers
import com.melanoxy.noteelus.core.resources.settings_show_identifiers_detail
import com.melanoxy.noteelus.core.resources.settings_scroll_sync_detail
import com.melanoxy.noteelus.core.resources.space_default_name
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.currentKoinScope
import com.melanoxy.noteelus.data.notes.lock.AppLock

private const val SUPPORT_EMAIL = "noteelus-support@googlegroups.com"
private const val USER_GUIDE_URL = "https://noteelus.github.io/guide/"
private const val KOFI_URL = "https://ko-fi.com/noteelus"

enum class SettingsSection {
    GENERAL,
    GOOGLE,
    LAN,
    SHARING,
    LOCK,
    KEYCHAIN,
    CAPTURE,
    MCP,
    LOCAL_AI,
    APPEARANCE,
    EDITOR,
    WINDOW,
    NOTES_AND_DATA,
    SHORTCUTS,
    ABOUT,
}

@Composable
fun SettingsScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    userPreferencesRepository: UserPreferencesRepository = currentKoinScope().get(),
    noteRepository: NoteRepository = currentKoinScope().get(),
    sharedComponentViewModel: SharedComponentViewModel? = null,
    fileStorageManager: FileStorageManager = currentKoinScope().get(),
    filePicker: FilePicker = currentKoinScope().get(),
    backupFolder: BackupFolder? = currentKoinScope().getOrNull(),
    driveAuth: DriveAuth? = currentKoinScope().getOrNull(),
    driveSync: DriveSync? = currentKoinScope().getOrNull(),
    appLock: AppLock? = currentKoinScope().getOrNull(),
    containerVault: ContainerVault? = currentKoinScope().getOrNull(),
    containerDialogs: ContainerDialogs? = currentKoinScope().getOrNull(),
    phoneInstaller: PhoneInstaller? = currentKoinScope().getOrNull(),
    noteSharer: NoteSharer? = currentKoinScope().getOrNull(),
    showDesktopInstall: Boolean = !platformIsDesktop() || platformIsWeb(),
    appUpdater: AppUpdater? = currentKoinScope().getOrNull(),
    crashEventReporter: CrashEventReporter? = currentKoinScope().getOrNull(),
    clipboardController: SecureClipboardController? = currentKoinScope().getOrNull(),
    tabletSettings: TabletSettings? = currentKoinScope().getOrNull(),
    lanDiskWriter: LanDirectDiskWriter? = currentKoinScope().getOrNull(),
    sharedDriveService: SharedDriveService? = currentKoinScope().getOrNull(),
    lanSpaceService: LanSpaceService? = currentKoinScope().getOrNull(),
    background: Color = Notee.colors.windowBg, // transparent in the Mac's left panel, which has its own
    inSidePanel: Boolean = false,
    initialExpandedSections: Set<SettingsSection> = emptySet(),
    initialSearchQuery: String = "",
) {
    SuppressAppUpdateBanner(active = !platformIsDesktop())
    val coroutineScope = rememberCoroutineScope()
    fun launchPref(block: suspend UserPreferencesRepository.() -> Unit) {
        coroutineScope.launch { userPreferencesRepository.block() }
    }
    var isPhoneGuideOpen by remember { mutableStateOf(false) }
    var isDesktopGuideOpen by remember { mutableStateOf(false) }
    var isUpdateDialogOpen by remember { mutableStateOf(false) }
    val preferences by userPreferencesRepository.userPreferencesFlow.collectAsState(UserPreferencesEntity())
    val animateGifs by userPreferencesRepository.animateGifsFlow.collectAsState()
    val showIdentifiers by userPreferencesRepository.showIdentifiersFlow.collectAsState()
    val paneLineSpacing by userPreferencesRepository.paneLineSpacingFlow.collectAsState()
    val paneFont by userPreferencesRepository.paneFontFlow.collectAsState()
    val defaultNoteMediaStorage by userPreferencesRepository.defaultNoteMediaStorageFlow.collectAsState()
    val askExternalImportDestination by userPreferencesRepository.askExternalImportDestinationFlow.collectAsState()
    val lanReceiveAskConfirmation by userPreferencesRepository.lanReceiveAskConfirmationFlow.collectAsState()
    val lanReceiveDestination by userPreferencesRepository.lanReceiveDestinationFlow.collectAsState()
    val lanReceiveDiskFolder by userPreferencesRepository.lanReceiveDiskFolderFlow.collectAsState()
    val trashedNotes by remember(noteRepository) { noteRepository.getTrashFlow() }.collectAsState(emptyList())
    val spaces by remember(noteRepository) { noteRepository.spacesFlow }.collectAsState(emptyList())
    val spacesTree by remember(noteRepository) { noteRepository.getSpacesTreeFlow() }.collectAsState(SpacesTree())
    val sharedOutItems by remember(sharedDriveService) {
        sharedDriveService?.sharedOutFlow ?: flowOf(emptyList())
    }.collectAsState(emptyList())
    val sharedLinks by remember(sharedDriveService) {
        sharedDriveService?.sharedLinksFlow ?: flowOf(emptyList())
    }.collectAsState(emptyList())
    val isSyncingShared by remember(sharedDriveService) {
        sharedDriveService?.syncingSharedFlow ?: MutableStateFlow(false)
    }.collectAsState()
    val lanRoomStatuses by remember(lanSpaceService) {
        lanSpaceService?.roomStatusByUuidFlow ?: MutableStateFlow(emptyMap())
    }.collectAsState()
    val lanProtectedRoomUuids by remember(lanSpaceService) {
        lanSpaceService?.protectedRoomUuidsFlow ?: MutableStateFlow(emptySet())
    }.collectAsState()
    val discoveredLanPeers by remember(lanSpaceService) {
        lanSpaceService?.discoveredPeersFlow ?: MutableStateFlow(emptyList())
    }.collectAsState()
    val lanSpaces = remember(spaces) { spaces.filter { it.isLanSpace } }
    val showSpaceInTrash = spaces.size >= 2
    // One line per locked encrypted container, deleted or not, whatever it holds (§4)
    val lockedContainers by remember(noteRepository) { noteRepository.getLockedContainersFlow() }.collectAsState(emptyList())
    val hasDeletedEmptyParents by remember(noteRepository) { noteRepository.hasDeletedEmptyParentsFlow() }.collectAsState(false)

    val clipboardManager = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current

    // Without Drive in the container the section says it is not set up
    val multiDriveSync = driveSync as? com.melanoxy.noteelus.data.drive.MultiAccountDriveSync
    val driveAccount by remember(driveAuth) { driveAuth?.account ?: MutableStateFlow<DriveAccount>(DriveAccount.NotSetUp) }.collectAsState()
    val driveState by remember(driveSync, multiDriveSync) {
        (multiDriveSync?.primaryState ?: driveSync?.state) ?: MutableStateFlow<DriveSyncState>(DriveSyncState.Off)
    }.collectAsState()
    val secondaryDriveStatuses by remember(multiDriveSync) {
        multiDriveSync?.secondaryStatuses ?: MutableStateFlow(emptyList())
    }.collectAsState()
    val driveQuota by remember(driveSync) { driveSync?.quota ?: MutableStateFlow(null) }.collectAsState()
    val driveConflicts by remember(driveSync) { driveSync?.conflicts ?: flowOf(emptyList()) }.collectAsState(emptyList())
    val driveConflictQueue = LocalDriveConflictQueue.current
    val driveFolderId by remember(driveSync) { driveSync?.folderId ?: flowOf(null) }.collectAsState(null)
    val keptOutOfDrive by remember(driveSync) { driveSync?.keptOutOfDrive ?: MutableStateFlow(emptyList()) }.collectAsState()
    val takenOutElsewhere by remember(driveSync) { driveSync?.takenOutElsewhere ?: MutableStateFlow(emptyList()) }.collectAsState()

    // The Drive warning of the window opens Réglages here: auto-expand and scroll to the Drive section
    val scrollState = rememberScrollState()
    var expandedSections by remember { mutableStateOf(initialExpandedSections) }
    fun toggleSection(section: SettingsSection) {
        expandedSections = if (section in expandedSections) expandedSections - section else expandedSections + section
    }
    var driveTop by remember { mutableStateOf(0f) }
    val noteeManager = currentKoinScope().getOrNull<NoteeManager>()
    val driveSectionRequested by remember(noteeManager) { noteeManager?.driveSectionRequestedStateFlow ?: MutableStateFlow(false) }.collectAsState()
    val captureSectionRequested by remember(noteeManager) { noteeManager?.captureSectionRequestedStateFlow ?: MutableStateFlow(false) }.collectAsState()

    var crashLog by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        crashLog = fileStorageManager.readCrashLog()
    }

    var noteToDeleteForever by remember { mutableStateOf<TrashedNote?>(null) }
    var showEmptyTrashConfirmDialog by remember { mutableStateOf(false) }
    var trashExpanded by remember { mutableStateOf(false) }
    var secondaryToDisconnect by remember { mutableStateOf<com.melanoxy.noteelus.data.drive.SecondaryDriveStatus?>(null) }

    val isMac = getPlatform().platformOs == PlatformOs.MAC
    // Cmd+F or Ctrl+F for the search: a keyboard on an iPad has Cmd, as a Mac's
    val searchWithCommand = getPlatform().platformOs.let { it == PlatformOs.MAC || it == PlatformOs.IOS }
    val captureState by DesktopCaptureBridge.settingsFlow.collectAsState()
    val graphicsState by DesktopGraphicsBridge.stateFlow.collectAsState()
    val hasVaultLock = containerVault?.isAvailable == true
    val showLockSection = (appLock != null && !platformIsWeb()) || hasVaultLock
    val showKeychainSection = clipboardController != null
    val showCaptureSection = platformIsDesktop() && !platformIsWeb() && captureState.isAvailable && DesktopCaptureBridge.controller != null
    val mcpState by DesktopMcpBridge.settingsFlow.collectAsState()
    val showMcpSection = platformIsDesktop() && !platformIsWeb() && mcpState.isAvailable && DesktopMcpBridge.controller != null
    val semanticState by SemanticSearchBridge.settingsFlow.collectAsState()
    val showSemanticSection = !platformIsWeb() && SemanticSearchBridge.controller != null
    val comicTrState by ComicTranslationBridge.settingsFlow.collectAsState()
    val showComicTrSection = !platformIsWeb() && ComicTranslationBridge.controller != null
    val showLocalAiSection = showSemanticSection || showComicTrSection

    var searchQuery by remember { mutableStateOf(initialSearchQuery) }
    val trimmedSearchQuery = searchQuery.trim()
    val isSearching = trimmedSearchQuery.isNotEmpty()
    var semanticScores by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var highlightedSection by remember { mutableStateOf<SettingsSection?>(null) }
    var scrollViewportCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val sectionTops = remember { mutableStateMapOf<SettingsSection, Float>() }
    var preSearchExpandedSections by remember { mutableStateOf<Set<SettingsSection>?>(null) }
    val searchFocusRequester = remember { FocusRequester() }

    val catalogEntries = rememberSettingsSearchEntries(
        isDesktop = platformIsDesktop(),
        isWindows = graphicsState.isWindows,
        isMac = isMac,
        showLaunchAtStartup = platformIsDesktop() && captureState.isAvailable && DesktopCaptureBridge.controller != null,
        showLockSection = showLockSection,
        showKeychainSection = showKeychainSection,
        showCaptureSection = showCaptureSection,
        showMcpSection = showMcpSection,
        showSemanticSection = showLocalAiSection,
        hasPhoneInstaller = phoneInstaller != null && platformIsDesktop(),
        showDesktopInstall = showDesktopInstall,
        hasAppUpdater = appUpdater != null,
    )
    val searchIndex = remember(catalogEntries) { PrecomputedSettingsIndex(catalogEntries) }
    val searchResults = remember(searchIndex, trimmedSearchQuery, semanticScores) {
        if (trimmedSearchQuery.isEmpty()) emptyList()
        else searchIndex.search(trimmedSearchQuery, semanticScores = semanticScores, limit = 8)
    }
    val orderedMatchedSections = remember(searchResults) { searchResults.map { it.entry.section }.distinct() }
    val matchedSections = remember(orderedMatchedSections) { orderedMatchedSections.toSet() }

    LaunchedEffect(semanticState.isTextReady, semanticState.installedVersion, searchIndex.cacheFingerprint) {
        if (semanticState.isTextReady) {
            SemanticSearchBridge.prepareSettingsIndex(
                documents = searchIndex.semanticDocuments(),
                cacheFingerprint = searchIndex.cacheFingerprint,
            )
        }
    }

    LaunchedEffect(trimmedSearchQuery, semanticState.isTextReady, searchIndex.cacheFingerprint) {
        if (trimmedSearchQuery.length < 3 || !semanticState.isTextReady) {
            semanticScores = emptyMap()
            return@LaunchedEffect
        }
        delay(140L)
        semanticScores = SemanticSearchBridge.searchSettings(
            query = trimmedSearchQuery,
            documents = searchIndex.semanticDocuments(),
            cacheFingerprint = searchIndex.cacheFingerprint,
        )
    }

    LaunchedEffect(trimmedSearchQuery, orderedMatchedSections) {
        if (trimmedSearchQuery.isEmpty()) {
            preSearchExpandedSections?.let { saved ->
                expandedSections = saved
                preSearchExpandedSections = null
            }
            highlightedSection = null
            return@LaunchedEffect
        }
        if (preSearchExpandedSections == null) {
            preSearchExpandedSections = expandedSections
        }
        if (orderedMatchedSections.isNotEmpty()) {
            val autoOpen = orderedMatchedSections.take(if (orderedMatchedSections.size <= 2) 2 else 1).toSet()
            expandedSections = expandedSections + autoOpen
            if (searchResults.firstOrNull()?.entry?.autoExpandTrash == true) {
                trashExpanded = true
            }
        }
    }

    LaunchedEffect(highlightedSection) {
        val sec = highlightedSection ?: return@LaunchedEffect
        delay(1400L)
        if (highlightedSection == sec) highlightedSection = null
    }

    fun jumpToSearchResult(result: SettingsSearchResult) {
        val section = result.entry.section
        expandedSections = expandedSections + section
        if (result.entry.autoExpandTrash) trashExpanded = true
        highlightedSection = section
        coroutineScope.launch {
            delay(40L)
            val targetY = sectionTops[section]
            if (targetY != null) {
                scrollState.animateScrollTo(targetY.toInt().coerceAtLeast(0))
            }
        }
    }

    fun isSectionVisible(section: SettingsSection, available: Boolean = true): Boolean =
        available && (!isSearching || section in matchedSections)

    fun hasLaterVisibleSection(vararg checks: Pair<SettingsSection, Boolean>): Boolean =
        checks.any { (sec, avail) -> isSectionVisible(sec, avail) }

    fun Modifier.sectionAnchor(section: SettingsSection): Modifier = this.onGloballyPositioned { coords ->
        val root = scrollViewportCoords
        if (root != null && root.isAttached && coords.isAttached) {
            sectionTops[section] = (root.localPositionOf(coords, Offset.Zero).y + scrollState.value).coerceAtLeast(0f)
        }
    }

    @Composable
    fun SectionBlock(
        section: SettingsSection,
        title: String,
        subtitle: String?,
        icon: ImageVector,
        showDivider: Boolean,
        badgeDotColor: Color? = null,
        summary: String? = null,
        extraModifier: Modifier = Modifier,
        content: @Composable () -> Unit,
    ) {
        CollapsibleSettingsSection(
            title = title,
            subtitle = subtitle,
            icon = icon,
            expanded = section in expandedSections,
            onToggle = { toggleSection(section) },
            summary = summary,
            badgeDotColor = badgeDotColor,
            showDivider = showDivider,
            highlighted = highlightedSection == section,
            modifier = extraModifier.sectionAnchor(section),
            content = content,
        )
    }

    LaunchedEffect(driveSectionRequested) {
        if (!driveSectionRequested) return@LaunchedEffect
        if (searchQuery.isNotBlank()) searchQuery = ""
        expandedSections = expandedSections + SettingsSection.GOOGLE
        // Réglages opened by the request have not been laid out yet: wait for the section's place
        val top = snapshotFlow { driveTop }.first { it > 0f }
        scrollState.animateScrollTo(top.toInt())
        noteeManager?.driveSectionShown()
    }

    LaunchedEffect(captureSectionRequested, showCaptureSection) {
        if (!captureSectionRequested) return@LaunchedEffect
        if (!showCaptureSection) {
            noteeManager?.captureSectionShown()
            return@LaunchedEffect
        }
        if (searchQuery.isNotBlank()) searchQuery = ""
        expandedSections = expandedSections + SettingsSection.CAPTURE
        highlightedSection = SettingsSection.CAPTURE
        val top = withTimeoutOrNull(1500L) {
            snapshotFlow { sectionTops[SettingsSection.CAPTURE] }.first { it != null }
        }
        if (top != null) {
            scrollState.animateScrollTo(top.toInt().coerceAtLeast(0))
        }
        noteeManager?.captureSectionShown()
    }

    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = onClose
    )

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    val isTabletWindow = LocalWindowClass.current == WindowClass.Tablet

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(background)
            .onPreviewKeyEvent { event ->
                if (DesktopCaptureBridge.isRecordingShortcut || event.type != KeyEventType.KeyDown) {
                    false
                } else if (event.key == Key.F && ((searchWithCommand && event.isMetaPressed) || (!searchWithCommand && event.isCtrlPressed))) {
                    searchFocusRequester.requestFocus()
                    true
                } else if (event.key == Key.Escape) {
                    if (searchQuery.isNotEmpty()) {
                        searchQuery = ""
                    } else {
                        onClose()
                    }
                    true
                } else {
                    false
                }
            }
            .focusRequester(focusRequester)
            .focusable()
    ) {
        // The screen's own width, not the window's: a tablet's wide screen takes two columns of groups
        val twoColumns = isTabletWindow && !inSidePanel && maxWidth >= 840.dp
        Column(modifier = Modifier.fillMaxSize()) {
            // The title, and the way out
            Row(
                modifier = Modifier.fillMaxWidth().padding(
                    start = if (inSidePanel) 4.dp else 16.dp,
                    end = 4.dp,
                    top = 6.dp,
                    bottom = 2.dp,
                ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(Res.string.settings_title),
                    style = NoteeStyle().copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text)
                )
                val closeText = stringResource(Res.string.settings_close)
                IconButton(onClick = onClose, modifier = Modifier.semantics { contentDescription = closeText }) {
                    Icon(imageVector = NoteeIconPack.X, contentDescription = closeText, tint = Notee.colors.icon, modifier = Modifier.size(18.dp))
                }
            }

            // Pinned Settings Search Bar above all sections
            SettingsSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                focusRequester = searchFocusRequester,
                onSubmit = {
                    searchResults.firstOrNull()?.let(::jumpToSearchResult)
                },
                inSidePanel = inSidePanel,
                modifier = Modifier.padding(
                    start = if (inSidePanel) 4.dp else 12.dp,
                    end = if (inSidePanel) 4.dp else 12.dp,
                    top = 2.dp,
                    bottom = 6.dp,
                ),
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { scrollViewportCoords = it }
                    .verticalScroll(scrollState)
                    .padding(
                        start = if (inSidePanel) 0.dp else 12.dp,
                        end = if (inSidePanel) 0.dp else 12.dp,
                        top = 4.dp,
                        bottom = 24.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (isSearching) {
                    if (searchResults.isEmpty()) {
                        SettingsGroupCard(inSidePanel = inSidePanel) {
                            Text(
                                text = stringResource(Res.string.settings_search_empty, trimmedSearchQuery),
                                style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.textMuted),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            )
                        }
                    } else {
                        SettingsSearchQuickMatchesCard(
                            results = searchResults.take(4),
                            semanticBadgeLabel = stringResource(Res.string.semantic_badge_text),
                            inSidePanel = inSidePanel,
                            onSelect = ::jumpToSearchResult,
                        )
                    }
                }

                // Group 1: Général + Google Drive & Agenda
                val generalGroup: @Composable () -> Unit = {
                val googleBadgeColor = when {
                    driveConflicts.isNotEmpty() -> SettingsStatusAmber
                    driveAccount is DriveAccount.SignedIn -> SettingsStatusGreen
                    else -> null
                }
                val googleSubtitle = when (val acc = driveAccount) {
                    is DriveAccount.SignedIn -> acc.email
                    else -> stringResource(Res.string.settings_subtitle_google)
                }
                if (hasLaterVisibleSection(
                        SettingsSection.GENERAL to true,
                        SettingsSection.GOOGLE to true,
                        SettingsSection.LAN to true,
                        SettingsSection.SHARING to true,
                    )
                ) {
                SettingsGroupCard(
                    label = stringResource(Res.string.settings_group_general),
                    inSidePanel = inSidePanel,
                ) {
                    // GÉNÉRAL
                    if (isSectionVisible(SettingsSection.GENERAL)) {
                    SectionBlock(
                        section = SettingsSection.GENERAL,
                        title = stringResource(Res.string.settings_section_general),
                        subtitle = stringResource(Res.string.settings_subtitle_general),
                        icon = SettingsSectionIcons.General,
                        showDivider = hasLaterVisibleSection(
                            SettingsSection.GOOGLE to true,
                            SettingsSection.LAN to true,
                            SettingsSection.SHARING to true,
                        ),
                    ) {
                        SettingsCard(
                            {
                                SettingsSwitchRow(
                                    label = stringResource(Res.string.settings_reopen_last_note),
                                    checked = preferences.reopenLastNoteAtLaunch,
                                    onCheckedChange = { checked -> launchPref { setReopenLastNoteAtLaunch(checked) } },
                                )
                            },
                            if (platformIsDesktop() && captureState.isAvailable && DesktopCaptureBridge.controller != null) {
                                {
                                    SettingsSwitchRow(
                                        label = stringResource(Res.string.settings_launch_at_startup),
                                        description = stringResource(Res.string.settings_launch_at_startup_desc),
                                        checked = captureState.launchAtStartup,
                                        onCheckedChange = { checked ->
                                            DesktopCaptureBridge.controller?.setLaunchAtStartup(checked)
                                        },
                                    )
                                }
                            } else null,
                            {
                                SettingsSwitchRow(
                                    label = stringResource(Res.string.settings_ask_import_destination),
                                    description = stringResource(Res.string.settings_ask_import_destination_description),
                                    checked = askExternalImportDestination,
                                    onCheckedChange = { checked -> launchPref { setAskExternalImportDestination(checked) } },
                                )
                            },
                            // How the desktop opens is not chosen here: it opens in the layout it was left in
                            {
                                // The app's language, at once
                                SettingsDropdownRow(
                                    label = stringResource(Res.string.settings_language),
                                    options = listOf(
                                        stringResource(Res.string.settings_language_system),
                                        stringResource(Res.string.settings_language_french),
                                        stringResource(Res.string.settings_language_english),
                                        stringResource(Res.string.settings_language_spanish),
                                        stringResource(Res.string.settings_language_portuguese),
                                        stringResource(Res.string.settings_language_russian),
                                        stringResource(Res.string.settings_language_turkish),
                                        stringResource(Res.string.settings_language_chinese),
                                    ),
                                    selectedIndex = AppLanguage.entries.indexOf(preferences.language),
                                    onSelect = { index -> launchPref { setLanguage(AppLanguage.entries[index]) } },
                                )
                            },
                            if (platformIsDesktop() && graphicsState.isWindows && DesktopGraphicsBridge.controller != null) {
                                {
                                    val activeSummary = graphicsState.runtimeSummary()
                                    val rendererDesc = buildString {
                                        if (graphicsState.restartRequired) {
                                            append(stringResource(Res.string.settings_graphics_renderer_restart))
                                        } else {
                                            if (activeSummary != null) {
                                                append(stringResource(Res.string.settings_graphics_renderer_active, activeSummary))
                                                append('\n')
                                            }
                                            append(stringResource(Res.string.settings_graphics_renderer_desc))
                                        }
                                    }
                                    SettingsDropdownRow(
                                        label = stringResource(Res.string.settings_graphics_renderer),
                                        description = rendererDesc,
                                        options = listOf(
                                            stringResource(Res.string.settings_graphics_renderer_auto),
                                            stringResource(Res.string.settings_graphics_renderer_direct3d),
                                            stringResource(Res.string.settings_graphics_renderer_opengl),
                                            stringResource(Res.string.settings_graphics_renderer_software),
                                        ),
                                        selectedIndex = DesktopRenderApiMode.entries.indexOf(graphicsState.configuredRenderApi),
                                        onSelect = { index ->
                                            DesktopGraphicsBridge.controller?.setRenderApiMode(DesktopRenderApiMode.entries[index])
                                        },
                                    )
                                }
                            } else null,
                            if (platformIsDesktop() && graphicsState.isWindows && DesktopGraphicsBridge.controller != null) {
                                {
                                    SettingsDropdownRow(
                                        label = stringResource(Res.string.settings_graphics_vsync),
                                        description = stringResource(Res.string.settings_graphics_vsync_desc),
                                        options = listOf(
                                            stringResource(Res.string.settings_graphics_vsync_auto),
                                            stringResource(Res.string.settings_graphics_vsync_on),
                                            stringResource(Res.string.settings_graphics_vsync_off),
                                        ),
                                        selectedIndex = DesktopVsyncMode.entries.indexOf(graphicsState.configuredVsync),
                                        onSelect = { index ->
                                            DesktopGraphicsBridge.controller?.setVsyncMode(DesktopVsyncMode.entries[index])
                                        },
                                    )
                                }
                            } else null,
                        )
                    }
                    }

                    // GOOGLE DRIVE & AGENDA
                    if (isSectionVisible(SettingsSection.GOOGLE)) {
                    SectionBlock(
                        section = SettingsSection.GOOGLE,
                        title = stringResource(Res.string.settings_section_google),
                        subtitle = googleSubtitle,
                        icon = SettingsSectionIcons.GoogleSync,
                        badgeDotColor = googleBadgeColor,
                        showDivider = hasLaterVisibleSection(
                            SettingsSection.LAN to true,
                            SettingsSection.SHARING to true,
                        ),
                        extraModifier = Modifier.onGloballyPositioned { driveTop = it.positionInParent().y },
                    ) {
                        val defaultSpaceName = stringResource(Res.string.space_default_name)
                        val primarySpaceCount = if (spaces.size >= 2 || secondaryDriveStatuses.isNotEmpty()) {
                            spaces.count { it.driveAccountEmail.isNullOrBlank() }
                        } else null
                        val calendarSettings = rememberAgendaCalendarSettingsState(spaces = spaces)
                        SettingsCard(*driveSettingsRows(
                            account = driveAccount,
                            state = driveState,
                            conflicts = driveConflicts,
                            onSignIn = { coroutineScope.launch { driveAuth?.signIn() } },
                            onSyncNow = { coroutineScope.launch { driveSync?.syncNow() } },
                            onSignOut = { deleteLocalWorkspace ->
                                coroutineScope.launch {
                                    withContext(NonCancellable) {
                                        if (multiDriveSync != null) {
                                            multiDriveSync.disconnectPrimaryAccount(
                                                deleteLocalWorkspace = deleteLocalWorkspace,
                                                defaultSpaceName = defaultSpaceName,
                                            )
                                        } else {
                                            driveAuth?.signOut()
                                        }
                                    }
                                }
                            },
                            onOpenConflict = { conflict -> driveConflictQueue.reopen(conflict.noteUuid) },
                            onOpenAllConflicts = { list -> driveConflictQueue.reopenAll(list.map { it.noteUuid }, applyToAll = true) },
                            folderId = driveFolderId?.takeIf { it.isNotBlank() },
                            onOpenFolder = { id -> runCatching { uriHandler.openUri("https://drive.google.com/drive/folders/$id") } },
                            keptOutOfDrive = keptOutOfDrive,
                            onMerge = containerDialogs?.let { dialogs -> { name -> dialogs.mergeByName(name) } },
                            takenOutElsewhere = takenOutElsewhere,
                            onFollowOut = { taken -> containerDialogs?.followOutHere(taken) },
                            quota = driveQuota,
                            primarySpaceCount = primarySpaceCount,
                            secondaryAccounts = secondaryDriveStatuses,
                            onSyncSecondaryNow = { email -> coroutineScope.launch { multiDriveSync?.syncSecondaryNow(email) } },
                            onReconnectSecondary = { email ->
                                coroutineScope.launch {
                                    driveAuth?.authForSecondary(email)?.signIn()
                                    multiDriveSync?.syncSecondaryNow(email)
                                }
                            },
                            onRequestDisconnectSecondary = { status -> secondaryToDisconnect = status },
                            onAddSecondaryAccount = if (driveAuth != null && driveAccount !is DriveAccount.NotSetUp) {
                                {
                                    coroutineScope.launch {
                                        val added = driveAuth.signInSecondary()
                                        if (!added.isNullOrBlank()) {
                                            multiDriveSync?.syncSecondaryNow(added)
                                        }
                                    }
                                }
                            } else null,
                            defaultMediaStorage = defaultNoteMediaStorage,
                            onDefaultMediaStorageChange = { mode -> launchPref { setDefaultNoteMediaStorage(mode) } },
                            calendarSettings = calendarSettings,
                        ), *agendaReminderSettingsRows(showGoogleRemindersToggle = calendarSettings != null))
                    }
                    }

                    // RÉSEAU LOCAL (LAN)
                    if (isSectionVisible(SettingsSection.LAN)) {
                    SectionBlock(
                        section = SettingsSection.LAN,
                        title = stringResource(Res.string.settings_section_lan),
                        subtitle = stringResource(Res.string.settings_subtitle_lan),
                        icon = ActionbarIconPack.LanWifi,
                        showDivider = isSectionVisible(SettingsSection.SHARING),
                    ) {
                        LanReceiveSettingsCard(
                            askConfirmation = lanReceiveAskConfirmation,
                            destination = lanReceiveDestination,
                            customDiskFolder = lanReceiveDiskFolder,
                            diskWriter = lanDiskWriter,
                            onAskConfirmationChange = { checked -> launchPref { setLanReceiveAskConfirmation(checked) } },
                            onDestinationChange = { dest -> launchPref { setLanReceiveDestination(dest) } },
                            onChooseDiskFolder = {
                                coroutineScope.launch {
                                    val picked = filePicker.pickFolder() ?: return@launch
                                    userPreferencesRepository.setLanReceiveDiskFolder(picked)
                                }
                            },
                            onResetDiskFolder = { launchPref { setLanReceiveDiskFolder(null) } },
                        )
                    }
                    }

                    // PARTAGES
                    if (isSectionVisible(SettingsSection.SHARING)) {
                    val sharingCallbacks = rememberSharingSettingsCallbacks(
                        coroutineScope = coroutineScope,
                        sharedComponentViewModel = sharedComponentViewModel,
                        sharedDriveService = sharedDriveService,
                        lanSpaceService = lanSpaceService,
                        noteRepository = noteRepository,
                        clipboardManager = clipboardManager,
                        onClose = onClose,
                    )
                    SectionBlock(
                        section = SettingsSection.SHARING,
                        title = stringResource(Res.string.settings_section_sharing),
                        subtitle = sharingSectionSubtitle(
                            outCount = sharedOutItems.size,
                            inCount = sharedLinks.size,
                            lanSpacesCount = lanSpaces.size,
                            detectedPeersCount = discoveredLanPeers.size,
                        ),
                        icon = ActionbarIconPack.Share,
                        showDivider = false,
                    ) {
                        SharingSettingsPanel(
                            sharedOutItems = sharedOutItems,
                            sharedLinks = sharedLinks,
                            lanSpaces = lanSpaces,
                            lanRoomStatuses = lanRoomStatuses,
                            lanProtectedRoomUuids = lanProtectedRoomUuids,
                            discoveredLanPeers = discoveredLanPeers,
                            spacesTree = spacesTree,
                            isSyncing = isSyncingShared,
                            callbacks = sharingCallbacks,
                        )
                    }
                    }
                }
                }

                }

                // Group 2: Sécurité & Outils (Verrouillage, Trousseau, Captures, MCP)
                val securityGroup: @Composable () -> Unit = {
                if (hasLaterVisibleSection(
                        SettingsSection.LOCK to showLockSection,
                        SettingsSection.KEYCHAIN to showKeychainSection,
                        SettingsSection.CAPTURE to showCaptureSection,
                        SettingsSection.MCP to showMcpSection,
                        SettingsSection.LOCAL_AI to showLocalAiSection,
                    )
                ) {
                    SettingsGroupCard(
                        label = stringResource(Res.string.settings_group_security_tools),
                        inSidePanel = inSidePanel,
                    ) {
                        if (isSectionVisible(SettingsSection.LOCK, showLockSection)) {
                            val lockState by remember(appLock) { appLock?.state ?: MutableStateFlow(null) }.collectAsState()
                            SectionBlock(
                                section = SettingsSection.LOCK,
                                title = stringResource(Res.string.settings_section_lock),
                                subtitle = stringResource(Res.string.settings_subtitle_lock),
                                icon = SettingsSectionIcons.Lock,
                                badgeDotColor = if (lockState?.isEnabled == true) SettingsStatusGreen else null,
                                showDivider = hasLaterVisibleSection(
                                    SettingsSection.KEYCHAIN to showKeychainSection,
                                    SettingsSection.CAPTURE to showCaptureSection,
                                    SettingsSection.MCP to showMcpSection,
                                    SettingsSection.LOCAL_AI to showLocalAiSection,
                                ),
                            ) {
                                if (appLock != null) LockSection(appLock, showHeader = false)
                                // The encrypted containers' time away, where the system can open them
                                containerVault?.takeIf { it.isAvailable }?.let {
                                    ContainersLockCard(it, withHeader = false, topSpacing = appLock != null)
                                }
                            }
                        }

                        if (isSectionVisible(SettingsSection.KEYCHAIN, showKeychainSection)) {
                            SectionBlock(
                                section = SettingsSection.KEYCHAIN,
                                title = stringResource(Res.string.keychain_settings_section_title),
                                subtitle = stringResource(Res.string.settings_subtitle_keychain),
                                icon = SettingsSectionIcons.Keychain,
                                showDivider = hasLaterVisibleSection(
                                    SettingsSection.CAPTURE to showCaptureSection,
                                    SettingsSection.MCP to showMcpSection,
                                    SettingsSection.LOCAL_AI to showLocalAiSection,
                                ),
                            ) {
                                KeychainSettingsSection(clipboardController!!, showHeader = false)
                            }
                        }

                        if (isSectionVisible(SettingsSection.CAPTURE, showCaptureSection)) {
                            SectionBlock(
                                section = SettingsSection.CAPTURE,
                                title = stringResource(Res.string.settings_section_capture),
                                subtitle = stringResource(Res.string.settings_subtitle_capture),
                                icon = SettingsSectionIcons.Capture,
                                showDivider = hasLaterVisibleSection(
                                    SettingsSection.MCP to showMcpSection,
                                    SettingsSection.LOCAL_AI to showLocalAiSection,
                                ),
                            ) {
                                CaptureSettingsSection(showHeader = false)
                            }
                        }

                        if (isSectionVisible(SettingsSection.MCP, showMcpSection)) {
                            val mcpBadgeColor = when {
                                !mcpState.enabled -> null
                                mcpState.runState == McpServerRunState.LISTENING -> SettingsStatusGreen
                                mcpState.runState == McpServerRunState.LOCKED -> SettingsStatusAmber
                                mcpState.runState == McpServerRunState.ERROR -> SettingsStatusRed
                                else -> null
                            }
                            val mcpSubtitle = when {
                                !mcpState.enabled -> stringResource(Res.string.settings_subtitle_mcp)
                                mcpState.runState == McpServerRunState.LISTENING -> stringResource(
                                    Res.string.mcp_settings_status_listening,
                                    "127.0.0.1:${mcpState.activePort}",
                                )
                                mcpState.runState == McpServerRunState.LOCKED -> stringResource(Res.string.mcp_settings_status_locked)
                                mcpState.runState == McpServerRunState.ERROR -> stringResource(
                                    Res.string.mcp_settings_status_error,
                                    mcpState.errorMessage.orEmpty(),
                                )
                                else -> stringResource(Res.string.mcp_settings_status_stopped)
                            }
                            SectionBlock(
                                section = SettingsSection.MCP,
                                title = stringResource(Res.string.settings_section_mcp),
                                subtitle = mcpSubtitle,
                                icon = SettingsSectionIcons.Mcp,
                                badgeDotColor = mcpBadgeColor,
                                showDivider = isSectionVisible(SettingsSection.LOCAL_AI, showLocalAiSection),
                            ) {
                                McpSettingsSection(showHeader = false)
                            }
                        }

                        if (isSectionVisible(SettingsSection.LOCAL_AI, showLocalAiSection)) {
                            val comicDownloading = comicTrState.isBaseBundleDownloading ||
                                comicTrState.packs[ComicTranslationPackKind.OCR_CJK] is ComicTranslationPackState.Downloading
                            val localAiBadgeColor = when {
                                semanticState.indexProgress.isIndexing || comicDownloading -> SettingsStatusAmber
                                semanticState.isTextReady ||
                                    (!semanticState.isDesktopEngineSupported && semanticState.totalVectors > 0) ||
                                    comicTrState.canTranslateOnDevice -> SettingsStatusGreen
                                else -> null
                            }
                            SectionBlock(
                                section = SettingsSection.LOCAL_AI,
                                title = stringResource(Res.string.settings_section_local_ai),
                                subtitle = stringResource(Res.string.settings_subtitle_local_ai),
                                icon = SettingsSectionIcons.LocalInference,
                                badgeDotColor = localAiBadgeColor,
                                showDivider = false,
                            ) {
                                if (showSemanticSection) {
                                    SemanticSettingsSection(showHeader = true)
                                }
                                if (showSemanticSection && showComicTrSection) {
                                    androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
                                }
                                if (showComicTrSection) {
                                    ComicTranslationSettingsSection(showHeader = true)
                                }
                            }
                        }
                    }
                }
                }

                // Group 3: Interface & Édition (Apparence, Éditeur, Fenêtre)
                val interfaceGroup: @Composable () -> Unit = {
                val themeOptions = listOf(
                    stringResource(Res.string.settings_theme_system),
                    stringResource(Res.string.settings_theme_light),
                    stringResource(Res.string.settings_theme_dark),
                )
                val accentSwatches = listOf(
                    accentColorOf(AccentColor.Coral) to stringResource(Res.string.settings_accent_coral),
                    accentColorOf(AccentColor.Blue) to stringResource(Res.string.settings_accent_blue),
                    accentColorOf(AccentColor.Green) to stringResource(Res.string.settings_accent_green),
                    accentColorOf(AccentColor.Violet) to stringResource(Res.string.settings_accent_violet),
                    accentColorOf(AccentColor.Gold) to stringResource(Res.string.settings_accent_gold),
                )
                val themeSubtitlePart = themeOptions[ThemeMode.entries.indexOf(preferences.themeMode)]
                val accentSubtitlePart = when (val accent = preferences.accentColor) {
                    is AccentColor.Custom -> accent.hex
                    else -> accentSwatches[AccentColor.entries.indexOf(accent).coerceAtLeast(0)].second
                }
                val editorSubtitle = "${preferences.editorFont.displayName} · ${paneFont.displayName} · ${(preferences.textScale * 100f).roundToInt()} %"

                if (hasLaterVisibleSection(
                        SettingsSection.APPEARANCE to true,
                        SettingsSection.EDITOR to true,
                        SettingsSection.WINDOW to platformIsDesktop(),
                    )
                ) {
                SettingsGroupCard(
                    label = stringResource(Res.string.settings_group_workspace),
                    inSidePanel = inSidePanel,
                ) {
                    // APPARENCE
                    if (isSectionVisible(SettingsSection.APPEARANCE)) {
                    SectionBlock(
                        section = SettingsSection.APPEARANCE,
                        title = stringResource(Res.string.settings_section_appearance),
                        subtitle = "$themeSubtitlePart · $accentSubtitlePart",
                        icon = SettingsSectionIcons.Appearance,
                        showDivider = hasLaterVisibleSection(
                            SettingsSection.EDITOR to true,
                            SettingsSection.WINDOW to platformIsDesktop(),
                        ),
                    ) {
                        SettingsCard(
                            {
                                SettingsRow(label = stringResource(Res.string.settings_theme), below = {
                                    SettingsSegmented(
                                        options = themeOptions,
                                        selectedIndex = ThemeMode.entries.indexOf(preferences.themeMode),
                                        onSelect = { index -> launchPref { setThemeMode(ThemeMode.entries[index]) } },
                                    )
                                })
                            },
                            {
                                // Kept for when the theme is dark, so it can be chosen in light too
                                SettingsRow(label = stringResource(Res.string.settings_dark_background), below = {
                                    SettingsSegmented(
                                        options = listOf(
                                            stringResource(Res.string.settings_dark_graphite),
                                            stringResource(Res.string.settings_dark_ink),
                                            stringResource(Res.string.settings_dark_moka),
                                        ),
                                        dots = DarkBackground.entries.map { darkNoteeColors(it).windowBg },
                                        selectedIndex = DarkBackground.entries.indexOf(preferences.darkBackground),
                                        onSelect = { index -> launchPref { setDarkBackground(DarkBackground.entries[index]) } },
                                    )
                                })
                            },
                            {
                                SettingsRow(label = stringResource(Res.string.settings_accent), trailing = {
                                    SettingsAccentDots(
                                        swatches = accentSwatches,
                                        selectedIndex = AccentColor.entries.indexOf(preferences.accentColor),
                                        onSelect = { index -> launchPref { setAccentColor(AccentColor.entries[index]) } },
                                        selectedCustomHex = (preferences.accentColor as? AccentColor.Custom)?.hex,
                                        onSelectCustomHex = { hex -> launchPref { setAccentColor(AccentColor.Custom(hex)) } },
                                    )
                                })
                            },
                            {
                                SettingsSwitchRow(
                                    label = stringResource(Res.string.settings_animate_gifs),
                                    // The state it is in: the line is read beside the switch, not as the rule for one position
                                    description = stringResource(if (animateGifs) Res.string.settings_animate_gifs_on else Res.string.settings_animate_gifs_off),
                                    checked = animateGifs,
                                    onCheckedChange = { checked -> launchPref { setAnimateGifs(checked) } },
                                )
                            },
                            // Only the Android and iOS apps arrange their screens from the window's size
                            if (tabletSettings == null || !platformFollowsTheWindow()) null else {
                                { TabletModeRow(tabletSettings) }
                            },
                        )
                    }
                    }

                    // ÉDITEUR ET RENDU
                    if (isSectionVisible(SettingsSection.EDITOR)) {
                    SectionBlock(
                        section = SettingsSection.EDITOR,
                        title = stringResource(Res.string.settings_section_editor),
                        subtitle = editorSubtitle,
                        icon = SettingsSectionIcons.Editor,
                        showDivider = isSectionVisible(SettingsSection.WINDOW, platformIsDesktop()),
                    ) {
                        SettingsSubGroupHeader(stringResource(Res.string.settings_editor_group_shared), first = true)
                        SettingsCard(
                            {
                                SettingsRow(
                                    label = stringResource(Res.string.settings_text_size),
                                    trailing = { PercentText(preferences.textScale) },
                                    below = {
                                        SettingsSlider(preferences.textScale, TEXT_SCALE_RANGE) { scale ->
                                            launchPref { setTextScale(scale) }
                                        }
                                    },
                                )
                            },
                            // A phone shows one pane at a time: nothing to scroll together
                            if (!platformIsDesktop()) null else {
                                {
                                    SettingsSwitchRow(
                                        label = stringResource(Res.string.settings_scroll_sync),
                                        description = stringResource(Res.string.settings_scroll_sync_detail),
                                        checked = preferences.scrollSync,
                                        onCheckedChange = { checked -> launchPref { setScrollSync(checked) } },
                                    )
                                }
                            },
                        )

                        SettingsSubGroupHeader(stringResource(Res.string.settings_editor_group_editor))
                        SettingsCard(
                            {
                                val editorFontOptions = EditorFont.entries.map { font ->
                                    FontChoiceOption(
                                        shortLabel = font.shortLabel,
                                        fullName = font.displayName,
                                        fontFamily = EditorFontFamily(font),
                                        sampleWeight = FontWeight.Normal,
                                    )
                                }
                                SettingsRow(
                                    label = stringResource(Res.string.settings_font),
                                    trailing = { ValueLabel(preferences.editorFont.displayName) },
                                    below = {
                                        SettingsFontPicker(
                                            options = editorFontOptions,
                                            selectedIndex = EditorFont.entries.indexOf(preferences.editorFont),
                                            onSelect = { index -> launchPref { setEditorFont(EditorFont.entries[index]) } },
                                        )
                                    },
                                )
                            },
                            {
                                SettingsRow(
                                    label = stringResource(Res.string.settings_line_spacing),
                                    trailing = { PercentText(preferences.editorLineSpacing) },
                                    below = {
                                        SettingsSlider(preferences.editorLineSpacing, EDITOR_LINE_SPACING_RANGE) { spacing ->
                                            launchPref { setEditorLineSpacing(spacing) }
                                        }
                                    },
                                )
                            },
                            {
                                // The size, the font and the spacing together, as the editor will show them
                                EditorSamplePreview(
                                    textScale = preferences.textScale,
                                    style = EditorStyle(font = preferences.editorFont, lineSpacing = preferences.editorLineSpacing)
                                        .copy(color = Notee.colors.text),
                                )
                            },
                            {
                                SettingsSwitchRow(
                                    label = stringResource(Res.string.settings_line_numbers),
                                    checked = preferences.isEditorShowLineNumber,
                                    onCheckedChange = { checked -> launchPref { setEditorShowLineNumber(checked) } },
                                )
                            },
                            {
                                SettingsSwitchRow(
                                    label = stringResource(Res.string.settings_align_tables),
                                    description = stringResource(Res.string.settings_align_tables_detail),
                                    checked = preferences.alignEditorTables,
                                    onCheckedChange = { checked -> launchPref { setAlignEditorTables(checked) } },
                                )
                            },
                            {
                                SettingsSwitchRow(
                                    label = stringResource(Res.string.settings_show_identifiers),
                                    description = stringResource(Res.string.settings_show_identifiers_detail),
                                    checked = showIdentifiers,
                                    onCheckedChange = { checked -> launchPref { setShowIdentifiers(checked) } },
                                )
                            },
                        )

                        SettingsSubGroupHeader(stringResource(Res.string.settings_editor_group_rendered))
                        SettingsCard(
                            {
                                val paneFontOptions = PaneFont.entries.map { font ->
                                    FontChoiceOption(
                                        shortLabel = font.shortLabel,
                                        fullName = font.displayName,
                                        fontFamily = NoteeFontFamily(font),
                                        sampleWeight = FontWeight.SemiBold,
                                    )
                                }
                                SettingsRow(
                                    label = stringResource(Res.string.settings_font),
                                    trailing = { ValueLabel(paneFont.displayName) },
                                    below = {
                                        SettingsFontPicker(
                                            options = paneFontOptions,
                                            selectedIndex = PaneFont.entries.indexOf(paneFont),
                                            onSelect = { index -> launchPref { setPaneFont(PaneFont.entries[index]) } },
                                        )
                                    },
                                )
                            },
                            {
                                SettingsRow(
                                    label = stringResource(Res.string.settings_line_spacing),
                                    trailing = { PercentText(paneLineSpacing) },
                                    below = {
                                        SettingsSlider(paneLineSpacing, EDITOR_LINE_SPACING_RANGE) { spacing ->
                                            launchPref { setPaneLineSpacing(spacing) }
                                        }
                                    },
                                )
                            },
                            {
                                // The size, the font and the spacing together, as the rendered pane will show them
                                EditorSamplePreview(
                                    textScale = preferences.textScale,
                                    style = NoteeStyle(lineSpacing = paneLineSpacing, font = paneFont)
                                        .copy(fontWeight = FontWeight.Normal, color = Notee.colors.text),
                                )
                            },
                        )
                    }
                    }

                    // FENÊTRE, desktop
                    if (isSectionVisible(SettingsSection.WINDOW, platformIsDesktop())) {
                        SectionBlock(
                            section = SettingsSection.WINDOW,
                            title = stringResource(Res.string.settings_section_window),
                            subtitle = stringResource(Res.string.settings_subtitle_window),
                            icon = SettingsSectionIcons.Window,
                            showDivider = false,
                        ) {
                            SettingsCard({
                                SettingsSwitchRow(
                                    label = stringResource(Res.string.settings_always_on_top),
                                    checked = preferences.noteeIsAlwaysOnTop,
                                    onCheckedChange = { checked -> launchPref { setAlwaysOnTop(checked) } },
                                )
                            })
                        }
                    }
                }
                }
                }

                // Group 4: Données & Application (Notes et données, Raccourcis, À propos)
                val dataGroup: @Composable () -> Unit = {
                if (hasLaterVisibleSection(
                        SettingsSection.NOTES_AND_DATA to true,
                        SettingsSection.SHORTCUTS to platformIsDesktop(),
                        SettingsSection.ABOUT to true,
                    )
                ) {
                SettingsGroupCard(
                    label = stringResource(Res.string.settings_group_data_app),
                    inSidePanel = inSidePanel,
                ) {
                    // NOTES ET DONNÉES
                    if (isSectionVisible(SettingsSection.NOTES_AND_DATA)) {
                    SectionBlock(
                        section = SettingsSection.NOTES_AND_DATA,
                        title = stringResource(Res.string.settings_section_notes_and_data),
                        subtitle = stringResource(Res.string.settings_subtitle_notes_data),
                        icon = SettingsSectionIcons.NotesData,
                        showDivider = hasLaterVisibleSection(
                            SettingsSection.SHORTCUTS to platformIsDesktop(),
                            SettingsSection.ABOUT to true,
                        ),
                    ) {
                        SettingsCard(
                            {
                                SettingsSwitchRow(
                                    label = stringResource(Res.string.settings_trash_auto_empty),
                                    checked = preferences.trashAutoEmpty,
                                    onCheckedChange = { checked -> launchPref { setTrashAutoEmpty(checked) } },
                                )
                            },
                            {
                                TrashSectionContent(
                                    trashedNotes = trashedNotes,
                                    lockedContainers = lockedContainers,
                                    hasDeletedEmptyParents = hasDeletedEmptyParents,
                                    showSpaceInTrash = showSpaceInTrash,
                                    trashExpanded = trashExpanded,
                                    onToggleExpanded = { trashExpanded = !trashExpanded },
                                    onRequestEmptyTrash = { showEmptyTrashConfirmDialog = true },
                                    onUnlockContainer = { container -> containerDialogs?.unlock(container) },
                                    onRestoreNote = { note -> coroutineScope.launch { noteRepository.restoreNote(note.noteId) } },
                                    onDeleteForever = { note -> noteToDeleteForever = note },
                                )
                            },
                            if (!platformIsWeb()) {
                                {
                                    // Sauvegarde automatique: on the Mac in a folder the user chooses, the switch
                                    // asking for one first; on the phones in a fixed folder the Files app shows
                                    SettingsSwitchRow(
                                        label = stringResource(Res.string.settings_auto_backup),
                                        description = listOfNotNull(
                                            stringResource(Res.string.settings_auto_backup_detail),
                                            when (getPlatform().platformOs) {
                                                PlatformOs.IOS -> stringResource(Res.string.settings_auto_backup_where_ios)
                                                PlatformOs.ANDROID -> stringResource(
                                                    if (backupFolder?.isInTheAppsOwnFolder == true) Res.string.settings_auto_backup_where_android_app
                                                    else Res.string.settings_auto_backup_where_android
                                                )
                                                else -> null
                                            },
                                            preferences.lastAutoBackupMillis?.let {
                                                stringResource(Res.string.settings_auto_backup_last, explorerDateLabel(Instant.fromEpochMilliseconds(it)))
                                            },
                                        ).joinToString("\n"),
                                        checked = preferences.autoBackupEnabled,
                                        onCheckedChange = { checked ->
                                            coroutineScope.launch {
                                                if (checked && isMac && preferences.autoBackupFolder == null) {
                                                    val folder = filePicker.pickFolder() ?: return@launch
                                                    userPreferencesRepository.setAutoBackup(true, folder)
                                                } else {
                                                    userPreferencesRepository.setAutoBackup(checked, null)
                                                }
                                            }
                                        },
                                    )
                                }
                            } else null,
                            if (isMac && !platformIsWeb()) {
                                {
                                    SettingsRow(
                                        label = preferences.autoBackupFolder?.let { stringResource(Res.string.settings_auto_backup_folder, it) }
                                            ?: stringResource(Res.string.settings_auto_backup_no_folder),
                                        labelColor = Notee.colors.textMuted,
                                        trailing = {
                                            SettingsAction(stringResource(Res.string.settings_auto_backup_choose)) {
                                                coroutineScope.launch {
                                                    val folder = filePicker.pickFolder() ?: return@launch
                                                    userPreferencesRepository.setAutoBackup(preferences.autoBackupEnabled, folder)
                                                }
                                            }
                                        },
                                    )
                                }
                            } else null,
                            {
                                // Tout exporter: the whole row exports
                                SettingsRow(
                                    label = stringResource(Res.string.settings_export_all),
                                    modifier = Modifier.clickable(role = Role.Button) { sharedComponentViewModel?.exportAllNotes() },
                                    trailing = { SettingsAction(stringResource(Res.string.settings_export_action)) { sharedComponentViewModel?.exportAllNotes() } },
                                )
                            },
                            if (platformIsWeb()) {
                                {
                                    SettingsRow(
                                        label = stringResource(Res.string.web_session_sign_out_title),
                                        description = stringResource(Res.string.web_session_sign_out_desc) + "\n" + stringResource(Res.string.web_session_ephemeral_notice),
                                        trailing = {
                                            SettingsAction(stringResource(Res.string.web_session_sign_out_action)) {
                                                coroutineScope.launch {
                                                    runCatching { driveSync?.flush() }
                                                    driveAuth?.signOut()
                                                }
                                            }
                                        },
                                    )
                                }
                            } else {
                                {
                                    // Notes de démonstration: the demo's tree, then its first note opens. Closing
                                    // Réglages meanwhile must not leave half a tree
                                    val createDemoNotes = {
                                        coroutineScope.launch {
                                            val (message, isGood) = withContext(NonCancellable) { createDemoNotes(noteRepository, fileStorageManager) }
                                            if (isGood) noteeManager?.triggerNoteeSuccessSnackBar(NativeText.StringText(message))
                                            else noteeManager?.triggerNoteeSnackBar(NativeText.StringText(message))
                                        }
                                        Unit
                                    }
                                    SettingsRow(
                                        label = stringResource(Res.string.settings_demo_notes),
                                        description = stringResource(Res.string.settings_demo_notes_detail),
                                        trailing = { SettingsAction(stringResource(Res.string.settings_demo_notes_action), onClick = createDemoNotes) },
                                    )
                                }
                            },
                            // Installer sur mon téléphone: only a desktop app carries the phone's app to hand over
                            if (phoneInstaller == null || !platformIsDesktop()) null else {
                                {
                                    SettingsRow(
                                        label = stringResource(Res.string.settings_phone_install),
                                        description = stringResource(Res.string.settings_phone_install_detail),
                                        modifier = Modifier.clickable(role = Role.Button) { isPhoneGuideOpen = true },
                                        trailing = { SettingsAction(stringResource(Res.string.settings_phone_install_action)) { isPhoneGuideOpen = true } },
                                    )
                                }
                            },
                            // Installer sur mon ordinateur: counterpart on mobile (and web) to get the desktop app
                            if (!showDesktopInstall) null else {
                                {
                                    SettingsRow(
                                        label = stringResource(Res.string.settings_desktop_install),
                                        description = stringResource(Res.string.settings_desktop_install_detail),
                                        modifier = Modifier.clickable(role = Role.Button) { isDesktopGuideOpen = true },
                                        trailing = { SettingsAction(stringResource(Res.string.settings_desktop_install_action)) { isDesktopGuideOpen = true } },
                                    )
                                }
                            },
                        )
                    }
                    }

                    // RACCOURCIS: keys of a keyboard, none on a phone
                    if (isSectionVisible(SettingsSection.SHORTCUTS, platformIsDesktop())) {
                        SectionBlock(
                            section = SettingsSection.SHORTCUTS,
                            title = stringResource(Res.string.settings_section_shortcuts),
                            subtitle = stringResource(Res.string.settings_subtitle_shortcuts),
                            icon = SettingsSectionIcons.Shortcuts,
                            showDivider = isSectionVisible(SettingsSection.ABOUT),
                        ) {
                            ShortcutsSettingsCard(isMac = isMac)
                        }
                    }

                    // À PROPOS
                    if (isSectionVisible(SettingsSection.ABOUT)) {
                    val aboutUpdateState by remember(appUpdater) {
                        appUpdater?.state ?: MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
                    }.collectAsState()
                    val hasPendingUpdate = aboutUpdateState is AppUpdateState.Available ||
                        aboutUpdateState is AppUpdateState.Downloading ||
                        aboutUpdateState is AppUpdateState.ReadyToInstall
                    SectionBlock(
                        section = SettingsSection.ABOUT,
                        title = stringResource(Res.string.settings_section_about),
                        subtitle = stringResource(Res.string.settings_subtitle_about),
                        icon = SettingsSectionIcons.About,
                        summary = getAppVersion(),
                        badgeDotColor = if (hasPendingUpdate) Notee.colors.accent else null,
                        showDivider = false,
                    ) {
                        SettingsCard(
                            {
                                AboutSection(
                                    version = getAppVersion(),
                                    crashLog = crashLog,
                                    onCopy = { log -> clipboardManager.setText(AnnotatedString(log)) },
                                    onClear = {
                                        coroutineScope.launch {
                                            fileStorageManager.clearCrashLog()
                                            crashLog = null
                                        }
                                    },
                                    modifier = Modifier.padding(12.dp),
                                    onReportGitHub = { log ->
                                        runCatching {
                                            uriHandler.openUri(
                                                buildGitHubCrashIssueUrl(log, version = getAppVersion(), keepEnd = true)
                                            )
                                        }
                                    },
                                    graphicsSummary = graphicsState.runtimeSummary(),
                                    onOpenSupport = { runCatching { uriHandler.openUri(KOFI_URL) } },
                                )
                            },
                            if (appUpdater == null) null else {
                                { AboutUpdateRow(appUpdater = appUpdater, onOpenUpdateDialog = { isUpdateDialogOpen = true }) }
                            },
                            if (appUpdater == null) null else {
                                {
                                    val autoCheck by appUpdater.autoCheckEnabled.collectAsState()
                                    SettingsSwitchRow(
                                        label = stringResource(Res.string.settings_updates_auto_check),
                                        description = stringResource(Res.string.settings_updates_auto_check_detail),
                                        checked = autoCheck,
                                        onCheckedChange = { appUpdater.setAutoCheckEnabled(it) },
                                    )
                                }
                            },
                            if (appUpdater == null) null else {
                                {
                                    val betaChannel by appUpdater.betaChannelEnabled.collectAsState()
                                    SettingsSwitchRow(
                                        label = stringResource(Res.string.settings_updates_beta_channel),
                                        description = stringResource(Res.string.settings_updates_beta_channel_detail),
                                        checked = betaChannel,
                                        onCheckedChange = { appUpdater.setBetaChannelEnabled(it) },
                                    )
                                }
                            },
                            if (crashEventReporter?.isAvailable != true) null else {
                                {
                                    val autoSendCrashes by crashEventReporter.autoSendEnabled.collectAsState()
                                    SettingsSwitchRow(
                                        label = stringResource(Res.string.settings_crash_auto_send),
                                        description = stringResource(Res.string.settings_crash_auto_send_desc),
                                        checked = autoSendCrashes,
                                        onCheckedChange = { crashEventReporter.setAutoSendEnabled(it) },
                                    )
                                }
                            },
                            {
                                SettingsUriActionRow(
                                    label = stringResource(Res.string.settings_user_guide),
                                    uri = USER_GUIDE_URL,
                                    clipboardText = USER_GUIDE_URL,
                                    copiedMessage = stringResource(Res.string.settings_user_guide_copied, USER_GUIDE_URL),
                                    noteeManager = noteeManager,
                                    uriHandler = uriHandler,
                                    clipboardManager = clipboardManager,
                                )
                            },
                            {
                                SettingsUriActionRow(
                                    label = stringResource(Res.string.settings_contact_support),
                                    uri = "mailto:$SUPPORT_EMAIL",
                                    clipboardText = SUPPORT_EMAIL,
                                    copiedMessage = stringResource(Res.string.settings_contact_support_copied, SUPPORT_EMAIL),
                                    noteeManager = noteeManager,
                                    uriHandler = uriHandler,
                                    clipboardManager = clipboardManager,
                                )
                            },
                        )
                    }
                    }
                }
                }
                }

                if (twoColumns) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            generalGroup()
                            securityGroup()
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            interfaceGroup()
                            dataGroup()
                        }
                    }
                } else {
                    generalGroup()
                    securityGroup()
                    interfaceGroup()
                    dataGroup()
                }
            }
        }

        if (isPhoneGuideOpen && phoneInstaller != null) PhoneInstallDialog(phoneInstaller, driveConnected = driveAccount is DriveAccount.SignedIn) { isPhoneGuideOpen = false }
        if (isDesktopGuideOpen) {
            DesktopInstallDialog(
                driveConnected = driveAccount is DriveAccount.SignedIn,
                noteSharer = noteSharer,
                noteeManager = noteeManager,
            ) { isDesktopGuideOpen = false }
        }
        if (isUpdateDialogOpen && appUpdater != null) AppUpdateDialog(appUpdater) { isUpdateDialogOpen = false }

        secondaryToDisconnect?.let { status ->
            DisconnectSecondaryAccountDialog(
                status = status,
                onDismiss = { secondaryToDisconnect = null },
                onConfirm = { deleteOnDrive ->
                    val email = status.email
                    secondaryToDisconnect = null
                    coroutineScope.launch {
                        withContext(NonCancellable) {
                            if (multiDriveSync != null) {
                                multiDriveSync.disconnectSecondaryAccount(email, deleteOnDrive = deleteOnDrive)
                            } else {
                                driveAuth?.signOutSecondary(email)
                            }
                        }
                    }
                },
            )
        }

        // Confirm Delete Forever Dialog
        noteToDeleteForever?.let { target ->
            ConfirmTrashDeleteDialog(
                titleRes = Res.string.settings_trash_confirm_delete_title,
                messageRes = Res.string.settings_trash_confirm_delete_message,
                onDismiss = { noteToDeleteForever = null },
                onConfirm = {
                    noteToDeleteForever = null
                    coroutineScope.launch { noteRepository.deleteNoteForever(target.noteId) }
                },
            )
        }

        // Confirm Empty Trash Dialog
        if (showEmptyTrashConfirmDialog) {
            ConfirmTrashDeleteDialog(
                titleRes = Res.string.settings_trash_confirm_empty_title,
                messageRes = Res.string.settings_trash_confirm_empty_message,
                onDismiss = { showEmptyTrashConfirmDialog = false },
                onConfirm = {
                    showEmptyTrashConfirmDialog = false
                    coroutineScope.launch { noteRepository.emptyTrash() }
                },
            )
        }
    }
}

@Composable
private fun rememberSharingSettingsCallbacks(
    coroutineScope: CoroutineScope,
    sharedComponentViewModel: SharedComponentViewModel?,
    sharedDriveService: SharedDriveService?,
    lanSpaceService: LanSpaceService?,
    noteRepository: NoteRepository,
    clipboardManager: ClipboardManager,
    onClose: () -> Unit,
): SharingSettingsCallbacks = remember(
    sharedComponentViewModel,
    sharedDriveService,
    lanSpaceService,
    noteRepository,
    clipboardManager,
    onClose,
) {
    fun dispatchOrRun(action: ActionBarAction, onAfter: (() -> Unit)? = null, fallback: suspend () -> Unit) {
        if (sharedComponentViewModel != null) {
            sharedComponentViewModel.onActionClick(action)
            onAfter?.invoke()
        } else {
            coroutineScope.launch {
                fallback()
                onAfter?.invoke()
            }
        }
    }
    SharingSettingsCallbacks(
        onCopyShareUrl = { url ->
            if (sharedComponentViewModel != null) {
                sharedComponentViewModel.onActionClick(ActionBarAction.CopyPublicShareUrl(url))
            } else {
                clipboardManager.setText(AnnotatedString(url))
            }
        },
        onOpenLocalNote = { spaceId, noteId ->
            dispatchOrRun(
                ActionBarAction.SelectSpaceAndOpenNote(spaceId, noteId),
                onAfter = { if (!platformIsDesktop()) onClose() },
            ) {
                noteRepository.selectSpace(spaceId, reopenLastNote = false)
                noteRepository.noteEditorSession.openNote(noteId)
            }
        },
        onOpenSpace = { spaceId ->
            dispatchOrRun(
                ActionBarAction.SelectSpace(spaceId),
                onAfter = { if (!platformIsDesktop()) onClose() },
            ) {
                noteRepository.selectSpace(spaceId, reopenLastNote = false)
            }
        },
        onSetPublicShareMode = { out, mode ->
            dispatchOrRun(ActionBarAction.SetPublicShareMode(out, mode)) { sharedDriveService?.setPublicShareMode(out, mode) }
        },
        onOpenAddCollaborator = { out ->
            sharedComponentViewModel?.onActionClick(ActionBarAction.OpenAddCollaboratorDialog(out))
        },
        onRemoveCollaborator = { out, collabManifestId ->
            coroutineScope.launch { sharedDriveService?.removeCollaboratorLink(out, collabManifestId) }
        },
        onStopPublicSharing = { out ->
            dispatchOrRun(ActionBarAction.StopPublicSharing(out)) { sharedDriveService?.stopPublicSharing(out) }
        },
        onSyncSharedLink = { linkId ->
            dispatchOrRun(ActionBarAction.SyncSharedLink(linkId)) { sharedDriveService?.syncSharedLink(linkId) }
        },
        onCopyCollaboratorReturnLink = { linkId ->
            sharedComponentViewModel?.onActionClick(ActionBarAction.CopyCollaboratorReturnLink(linkId))
        },
        onDuplicateSharedLink = { linkId ->
            dispatchOrRun(ActionBarAction.DuplicateSharedItemToSpace(linkId)) { sharedDriveService?.duplicateSharedItemLocally(linkId) }
        },
        onDisconnectSharedLink = { linkId ->
            dispatchOrRun(ActionBarAction.DisconnectSharedLink(linkId)) { sharedDriveService?.disconnectSharedLink(linkId) }
        },
        onOpenConnectSharedLink = {
            sharedComponentViewModel?.onActionClick(ActionBarAction.OpenConnectSharedLinkDialog)
        },
        onRefreshAll = {
            dispatchOrRun(ActionBarAction.SyncAllSharedLinks) { sharedDriveService?.syncAllSharedLinks() }
            coroutineScope.launch { sharedDriveService?.refreshAllSharedOutManifests() }
        },
        onLeaveLanSpace = { spaceId ->
            dispatchOrRun(ActionBarAction.LeaveLanSpace(spaceId)) { lanSpaceService?.leaveLanSpace(spaceId) }
        },
        onJoinLanRoom = { room, peer ->
            dispatchOrRun(ActionBarAction.JoinLanRoom(room, peer)) { lanSpaceService?.joinLanRoom(room, peer) }
        },
    )
}

// Réglages > Apparence, on Android and iOS: two panes side by side, or the phone's one
@Composable
private fun TabletModeRow(tabletSettings: TabletSettings) {
    val mode by tabletSettings.mode.collectAsState()
    SettingsRow(
        label = stringResource(Res.string.settings_tablet_mode_title),
        description = stringResource(Res.string.settings_tablet_mode_description),
        below = {
            SettingsSegmented(
                options = TabletModePreference.entries.map { option ->
                    stringResource(
                        when (option) {
                            TabletModePreference.Auto -> Res.string.settings_tablet_mode_auto
                            TabletModePreference.Tablet -> Res.string.settings_tablet_mode_tablet
                            TabletModePreference.Phone -> Res.string.settings_tablet_mode_phone
                        }
                    )
                },
                selectedIndex = TabletModePreference.entries.indexOf(mode),
                onSelect = { index -> tabletSettings.setMode(TabletModePreference.entries[index]) },
            )
        },
    )
}

@Composable
private fun ValueLabel(text: String) {
    Text(
        text = text,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        style = NoteeStyle(font = PaneFont.Inter).copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
    )
}

@Composable
private fun EditorSamplePreview(textScale: Float, style: TextStyle) {
    val currentDensity = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density = currentDensity.density, fontScale = currentDensity.fontScale * textScale)
    ) {
        Text(
            text = stringResource(Res.string.settings_editor_sample),
            style = style,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)
                .background(Notee.colors.insetBg, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun TrashSectionContent(
    trashedNotes: List<TrashedNote>,
    lockedContainers: List<ContainerEntity>,
    hasDeletedEmptyParents: Boolean,
    showSpaceInTrash: Boolean,
    trashExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onRequestEmptyTrash: () -> Unit,
    onUnlockContainer: (ContainerEntity) -> Unit,
    onRestoreNote: (TrashedNote) -> Unit,
    onDeleteForever: (TrashedNote) -> Unit,
) {
    // The Corbeille: collapsed by default with item count, expands to show each note and empty-all action
    val hasTrashItems = trashedNotes.isNotEmpty() || lockedContainers.isNotEmpty() || hasDeletedEmptyParents
    if (!hasTrashItems) {
        SettingsRow(
            label = stringResource(Res.string.settings_trash_title),
            description = stringResource(Res.string.settings_trash_empty_message),
        )
        return
    }
    val trashItemCount = trashedNotes.size + lockedContainers.size
    var trashFilter by remember { mutableStateOf("") }
    LaunchedEffect(trashExpanded, trashedNotes.isEmpty()) {
        if (!trashExpanded || trashedNotes.isEmpty()) trashFilter = ""
    }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onToggleExpanded)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (trashExpanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Notee.colors.textMuted,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(Res.string.settings_trash_title),
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                )
                if (trashItemCount > 0) {
                    SettingsStatusPill(
                        text = trashItemCount.toString(),
                        textColor = Notee.colors.textMuted,
                        backgroundColor = Notee.colors.insetBg,
                        fontSize = 11.sp,
                    )
                }
            }
            if (trashExpanded && (trashedNotes.isNotEmpty() || hasDeletedEmptyParents)) {
                SettingsAction(stringResource(Res.string.settings_trash_empty), color = MaterialTheme.colorScheme.error, onClick = onRequestEmptyTrash)
            }
        }
        if (trashExpanded) {
            HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.divider)
            val normalizedQuery = trashFilter.trim().lowercase()
            val filteredNotes = if (normalizedQuery.isEmpty()) {
                trashedNotes
            } else {
                trashedNotes.filter { note ->
                    note.title.lowercase().contains(normalizedQuery) ||
                        note.cameFrom.lowercase().contains(normalizedQuery) ||
                        note.spaceName.orEmpty().lowercase().contains(normalizedQuery)
                }
            }
            val groupedNotes = remember(filteredNotes, showSpaceInTrash) {
                val map = LinkedHashMap<Pair<String?, String>, MutableList<TrashedNote>>()
                for (note in filteredNotes) {
                    val spaceKey = if (showSpaceInTrash) note.spaceName?.takeIf { it.isNotBlank() } else null
                    map.getOrPut(spaceKey to note.cameFrom) { mutableListOf() }.add(note)
                }
                map.entries.toList()
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (trashedNotes.size >= 4 || trashFilter.isNotEmpty()) {
                    SettingsFilterInput(
                        value = trashFilter,
                        onValueChange = { trashFilter = it },
                        placeholder = stringResource(Res.string.settings_trash_filter_placeholder),
                    )
                }
                // A locked container's line tells nothing of what it holds:
                // its password shows it here. « Vider la corbeille » leaves it
                lockedContainers.forEach { container ->
                    LockedContainerTrashRow(container) { onUnlockContainer(container) }
                }
                if (trashedNotes.isNotEmpty() && filteredNotes.isEmpty()) {
                    SettingsEmptyNoticeCard(text = stringResource(Res.string.settings_trash_filter_empty))
                } else {
                    groupedNotes.forEach { (originKey, groupItems) ->
                        TrashedNoteGroup(
                            spaceLabel = originKey.first,
                            originLabel = originKey.second,
                            notes = groupItems,
                            onRestore = onRestoreNote,
                            onDeleteForever = onDeleteForever,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutsSettingsCard(isMac: Boolean) {
    val shortcuts = listOf(
        Res.string.settings_shortcut_bold to shortcutLabel(KeyShortcut.BOLD, isMac),
        Res.string.settings_shortcut_italic to shortcutLabel(KeyShortcut.ITALIC, isMac),
        Res.string.settings_shortcut_underline to shortcutLabel(KeyShortcut.UNDERLINE, isMac),
        Res.string.settings_shortcut_undo to shortcutLabel(KeyShortcut.UNDO, isMac),
        Res.string.settings_shortcut_redo to shortcutLabel(KeyShortcut.REDO, isMac),
        Res.string.settings_shortcut_find to shortcutLabel(KeyShortcut.FIND, isMac),
        Res.string.settings_shortcut_replace to shortcutLabel(KeyShortcut.REPLACE, isMac),
        Res.string.settings_shortcut_back to shortcutLabel(KeyShortcut.NAVIGATE_BACK, isMac),
        Res.string.settings_shortcut_forward to shortcutLabel(KeyShortcut.NAVIGATE_FORWARD, isMac),
        Res.string.settings_shortcut_agenda to shortcutLabel(KeyShortcut.AGENDA, isMac),
        Res.string.settings_shortcut_files to shortcutLabel(KeyShortcut.FILES, isMac),
        Res.string.settings_shortcut_notes_map to shortcutLabel(KeyShortcut.NOTES_MAP, isMac),
        Res.string.settings_shortcut_comic_library to shortcutLabel(KeyShortcut.COMIC_LIBRARY, isMac),
    )
    SettingsCard(*shortcuts.map { (labelRes, keyLabel) ->
        @Composable {
            SettingsRow(label = stringResource(labelRes), trailing = {
                Text(
                    text = keyLabel,
                    style = EditorStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted)
                )
            })
        }
    }.toTypedArray())
}

@Composable
private fun AboutUpdateRow(
    appUpdater: AppUpdater,
    onOpenUpdateDialog: () -> Unit,
) {
    val updateState by appUpdater.state.collectAsState()
    val activeUpdate = when (val s = updateState) {
        is AppUpdateState.Available -> s.update
        is AppUpdateState.Downloading -> s.update
        is AppUpdateState.ReadyToInstall -> s.update
        is AppUpdateState.Installing -> s.update
        is AppUpdateState.Error -> s.update
        else -> null
    }
    val statusText = when (val s = updateState) {
        AppUpdateState.Idle -> null
        AppUpdateState.Checking -> stringResource(Res.string.settings_updates_checking)
        is AppUpdateState.UpToDate -> stringResource(Res.string.settings_updates_up_to_date)
        is AppUpdateState.Available -> stringResource(Res.string.settings_updates_available, s.update.version)
        is AppUpdateState.Downloading -> stringResource(Res.string.settings_updates_available, s.update.version)
        is AppUpdateState.ReadyToInstall -> stringResource(
            if (s.isSilentInstallReady) Res.string.settings_updates_ready else Res.string.settings_updates_available,
            s.update.version,
        )
        is AppUpdateState.Installing -> stringResource(Res.string.settings_updates_available, s.update.version)
        is AppUpdateState.Error -> if (s.kind == UpdateErrorKind.CheckFailed) {
            stringResource(Res.string.update_error_check)
        } else {
            s.update?.let { stringResource(Res.string.settings_updates_available, it.version) }
        }
    }
    SettingsRow(
        label = stringResource(Res.string.settings_updates),
        description = statusText,
        modifier = if (activeUpdate != null) Modifier.clickable(role = Role.Button, onClick = onOpenUpdateDialog) else Modifier,
        trailing = {
            when {
                (updateState as? AppUpdateState.ReadyToInstall)?.isSilentInstallReady == true -> {
                    SettingsAction(stringResource(Res.string.update_banner_restart)) { appUpdater.installDownloaded() }
                }
                activeUpdate != null -> {
                    SettingsAction(stringResource(Res.string.settings_updates_open_action), onClick = onOpenUpdateDialog)
                }
                updateState is AppUpdateState.Checking -> {
                    Text(
                        text = stringResource(Res.string.settings_updates_checking),
                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                    )
                }
                else -> {
                    SettingsAction(stringResource(Res.string.settings_updates_check)) { appUpdater.checkNow() }
                }
            }
        },
    )
}

@Composable
private fun SettingsUriActionRow(
    label: String,
    uri: String,
    clipboardText: String,
    copiedMessage: String,
    noteeManager: NoteeManager?,
    uriHandler: UriHandler,
    clipboardManager: ClipboardManager,
) {
    var copied by remember { mutableStateOf(false) }
    SettingsRow(
        label = label,
        description = if (copied) copiedMessage else null,
        modifier = Modifier.clickable(role = Role.Button) {
            val opened = runCatching { uriHandler.openUri(uri) }.isSuccess
            if (!opened) {
                clipboardManager.setText(AnnotatedString(clipboardText))
                copied = true
                noteeManager?.triggerNoteeSnackBar(NativeText.StringText(copiedMessage))
            }
        },
        trailing = { Text("›", style = NoteeStyle().copy(fontSize = 16.sp, color = Notee.colors.textMuted)) },
    )
}

@Composable
private fun ConfirmTrashDeleteDialog(
    titleRes: StringResource,
    messageRes: StringResource,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.Trash,
        dialogTitleResourceId = titleRes,
        dialogTextResourceId = messageRes,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.dialog_box_confirm_delete,
        isConfirmDestructive = true,
        onConfirmation = onConfirm,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = null,
    )
}

// « 125 % », beside a slider
@Composable
private fun PercentText(value: Float) {
    Text(
        text = "${(value * 100).roundToInt()} %",
        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted)
    )
}

private val TrashIconRestore: ImageVector by lazy {
    ImageVector.Builder(
        name = "TrashRestore",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(9f, 14f)
            lineTo(4f, 9f)
            lineTo(9f, 4f)
            moveTo(4f, 9f)
            horizontalLineTo(14.5f)
            arcTo(5.5f, 5.5f, 0f, false, true, 14.5f, 20f)
            horizontalLineTo(11f)
        }
    }.build()
}

// « Coffre · verrouillé », the closed padlock in its colour, and Déverrouiller: nothing of its notes
@Composable
private fun LockedContainerTrashRow(container: ContainerEntity, onUnlock: () -> Unit) {
    val lockTint = container.color.takeIf { it != ContainerColor.Grey }?.let { containerSwatchOf(it) } ?: Notee.colors.link
    val insetColors = rememberSettingsInsetGroupColors()
    val shape = RoundedCornerShape(9.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(insetColors.bg)
            .border(0.75.dp, insetColors.border, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = ActionbarIconPack.Lock,
            contentDescription = null,
            tint = lockTint,
            modifier = Modifier.size(15.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.trash_locked_line, container.name),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
            )
            Text(
                text = stringResource(Res.string.trash_locked_detail),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(lockTint.copy(alpha = 0.14f))
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button, onClick = onUnlock)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(
                text = stringResource(Res.string.unlock_button),
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = lockTint),
            )
        }
    }
}

@Composable
private fun TrashedNoteGroup(
    spaceLabel: String?,
    originLabel: String,
    notes: List<TrashedNote>,
    onRestore: (TrashedNote) -> Unit,
    onDeleteForever: (TrashedNote) -> Unit,
) {
    val first = notes.first()
    val groupTint = first.containerColor?.takeIf { it != ContainerColor.Grey }?.let { containerSwatchOf(it) }
        ?: first.spaceAccentColor?.let { accentColorOf(it) }
        ?: Notee.colors.accent
    val insetColors = rememberSettingsInsetGroupColors()
    val shape = RoundedCornerShape(9.dp)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (originLabel.isNotBlank() || spaceLabel != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Folder,
                        contentDescription = null,
                        tint = groupTint,
                        modifier = Modifier.size(12.5.dp),
                    )
                    Text(
                        text = originLabel.ifBlank { spaceLabel.orEmpty() },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                        style = NoteeStyle().copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Notee.colors.textMuted,
                        ),
                    )
                    if (originLabel.isNotBlank() && spaceLabel != null) {
                        Text(
                            text = "· $spaceLabel",
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                        )
                    }
                }
                SettingsStatusPill(
                    text = notes.size.toString(),
                    textColor = Notee.colors.textMuted,
                    backgroundColor = insetColors.badgeBg,
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(insetColors.bg)
                .border(0.75.dp, insetColors.border, shape),
        ) {
            notes.forEachIndexed { idx, note ->
                if (idx > 0) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = insetColors.divider,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
                TrashedNoteRow(
                    note = note,
                    onRestore = { onRestore(note) },
                    onDeleteForever = { onDeleteForever(note) },
                )
            }
        }
    }
}

@Composable
private fun TrashedNoteRow(
    note: TrashedNote,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val dateStr = formatDriveDateTime(note.deletedAt)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = note.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
            )
            Text(
                text = dateStr,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            NoteeIconButton(
                icon = TrashIconRestore,
                onClick = onRestore,
                tooltip = Res.string.settings_trash_restore,
                size = 28.dp,
                iconSize = 15.dp,
                tint = Notee.colors.link,
            )
            NoteeIconButton(
                icon = ActionbarIconPack.Trash,
                onClick = onDeleteForever,
                tooltip = Res.string.settings_trash_delete_forever,
                size = 28.dp,
                iconSize = 15.dp,
                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.78f),
            )
        }
    }
}

// Makes the demo notes and opens « Bienvenue », or says why it added nothing: what the snackbar says
private suspend fun createDemoNotes(noteRepository: NoteRepository, storage: FileStorageManager): Pair<String, Boolean> = try {
    when (val outcome = DemoContent.create(noteRepository, storage)) {
        is DemoContent.Outcome.Created -> {
            noteRepository.noteEditorSession.openNote(outcome.welcomeNoteId)
            getString(Res.string.snackbar_demo_notes_created, outcome.notes) to true
        }
        is DemoContent.Outcome.AlreadyThere ->
            getString(if (outcome.inTrash) Res.string.snackbar_demo_notes_in_trash else Res.string.snackbar_demo_notes_already_there) to false
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    e.printStackTrace()
    getString(Res.string.snackbar_demo_notes_failed) to false
}

private fun shortcutLabel(shortcut: KeyShortcut, isMac: Boolean): String {
    val mod = if (isMac) "Cmd" else "Ctrl"
    return when (shortcut) {
        KeyShortcut.BOLD -> "$mod+B"
        KeyShortcut.ITALIC -> "$mod+I"
        KeyShortcut.UNDERLINE -> "$mod+U"
        KeyShortcut.LINK -> "$mod+K"
        KeyShortcut.UNDO -> "$mod+Z"
        KeyShortcut.REDO -> if (isMac) "Shift+$mod+Z" else "$mod+Y"
        KeyShortcut.FIND -> "$mod+F"
        KeyShortcut.FILES -> "Shift+$mod+F"
        KeyShortcut.AGENDA -> "Shift+$mod+J"
        KeyShortcut.NOTES_MAP -> "Shift+$mod+G"
        KeyShortcut.COMIC_LIBRARY -> "Shift+$mod+D"
        KeyShortcut.REPLACE -> if (isMac) "Option+$mod+F" else "$mod+H"
        KeyShortcut.NAVIGATE_BACK -> if (isMac) "$mod+[" else "Alt+←"
        KeyShortcut.NAVIGATE_FORWARD -> if (isMac) "$mod+]" else "Alt+→"
    }
}

@Composable
internal fun SettingsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onSubmit: () -> Unit,
    inSidePanel: Boolean,
    modifier: Modifier = Modifier,
) {
    val isDark = Notee.colors.isDark
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val containerBg = if (inSidePanel && isDark) Notee.colors.menuBg else Notee.colors.insetBg
    val borderColor = when {
        isFocused -> Notee.colors.accent
        isDark -> Notee.colors.border.copy(alpha = 0.72f)
        else -> Notee.colors.cardBorder
    }
    val shape = RoundedCornerShape(8.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(shape)
            .background(containerBg)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = NoteeIconPack.Search,
            contentDescription = null,
            tint = if (isFocused) Notee.colors.accent else Notee.colors.textMuted,
            modifier = Modifier.size(14.dp),
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(Res.string.settings_search_placeholder),
                    style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.textHint),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.text),
                cursorBrush = SolidColor(Notee.colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                interactionSource = interactionSource,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        if (query.isNotEmpty()) {
            val clearDesc = stringResource(Res.string.settings_search_clear_a11y)
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = clearDesc }
                    .clickable(role = Role.Button) { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NoteeIconPack.X,
                    contentDescription = null,
                    tint = Notee.colors.textMuted,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

@Composable
internal fun SettingsSearchQuickMatchesCard(
    results: List<SettingsSearchResult>,
    semanticBadgeLabel: String,
    inSidePanel: Boolean,
    onSelect: (SettingsSearchResult) -> Unit,
) {
    SettingsGroupCard(inSidePanel = inSidePanel) {
        results.forEachIndexed { idx, item ->
            val interactionSource = remember { MutableInteractionSource() }
            val hovered by interactionSource.collectIsHoveredAsState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
                    .hoverable(interactionSource)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button) { onSelect(item) }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = iconForSettingsSection(item.entry.section),
                    contentDescription = null,
                    tint = Notee.colors.accent,
                    modifier = Modifier.size(13.5.dp),
                )
                Text(
                    text = item.entry.title,
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (item.isSemanticMatch) {
                    SettingsStatusPill(
                        text = semanticBadgeLabel,
                        textColor = Notee.colors.accent,
                        backgroundColor = Notee.colors.accent.copy(alpha = 0.14f),
                        cornerRadius = 4.dp,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        padding = PaddingValues(horizontal = 5.dp, vertical = 1.5.dp),
                    )
                }
                SettingsStatusPill(
                    text = item.entry.sectionTitle,
                    textColor = Notee.colors.textMuted,
                    backgroundColor = Notee.colors.insetBg,
                    cornerRadius = 4.dp,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Normal,
                    padding = PaddingValues(horizontal = 6.dp, vertical = 1.5.dp),
                )
            }
            if (idx < results.lastIndex) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = Notee.colors.cardBorder,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun LanReceiveSettingsCard(
    askConfirmation: Boolean,
    destination: LanReceiveDestination,
    customDiskFolder: String?,
    diskWriter: LanDirectDiskWriter?,
    onAskConfirmationChange: (Boolean) -> Unit,
    onDestinationChange: (LanReceiveDestination) -> Unit,
    onChooseDiskFolder: () -> Unit,
    onResetDiskFolder: () -> Unit,
) {
    val destChoices = if (askConfirmation) {
        listOf(
            LanReceiveDestination.ASK,
            LanReceiveDestination.DISK,
            LanReceiveDestination.CURRENT_NOTE,
            LanReceiveDestination.NEW_NOTE,
        )
    } else {
        listOf(
            LanReceiveDestination.DISK,
            LanReceiveDestination.CURRENT_NOTE,
            LanReceiveDestination.NEW_NOTE,
        )
    }
    val destLabels = destChoices.map { dest ->
        when (dest) {
            LanReceiveDestination.ASK -> stringResource(Res.string.settings_lan_dest_ask)
            LanReceiveDestination.DISK -> stringResource(Res.string.settings_lan_dest_disk)
            LanReceiveDestination.CURRENT_NOTE -> stringResource(Res.string.settings_lan_dest_current_note)
            LanReceiveDestination.NEW_NOTE -> stringResource(Res.string.settings_lan_dest_new_note)
        }
    }
    val showDiskRow = destination == LanReceiveDestination.DISK || destination == LanReceiveDestination.ASK
    SettingsCard(
        {
            SettingsSwitchRow(
                label = stringResource(Res.string.settings_lan_ask_confirm),
                description = stringResource(Res.string.settings_lan_ask_confirm_desc),
                checked = askConfirmation,
                onCheckedChange = onAskConfirmationChange,
            )
        },
        {
            SettingsDropdownRow(
                label = stringResource(Res.string.settings_lan_default_dest),
                description = stringResource(Res.string.settings_lan_default_dest_desc),
                options = destLabels,
                selectedIndex = destChoices.indexOf(destination).coerceAtLeast(0),
                onSelect = { index -> onDestinationChange(destChoices[index]) },
            )
        },
        if (showDiskRow && diskWriter?.canChooseFolder == true) {
            {
                val label = if (!customDiskFolder.isNullOrBlank()) {
                    stringResource(Res.string.settings_lan_disk_folder, customDiskFolder)
                } else {
                    stringResource(Res.string.settings_lan_disk_folder_default, diskWriter.defaultFolderLabel())
                }
                SettingsRow(
                    label = label,
                    labelColor = Notee.colors.textMuted,
                    trailingGoesUnderWhenNarrow = true,
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!customDiskFolder.isNullOrBlank()) {
                                SettingsAction(stringResource(Res.string.settings_lan_disk_folder_reset), onClick = onResetDiskFolder)
                            }
                            SettingsAction(stringResource(Res.string.settings_lan_disk_folder_choose), onClick = onChooseDiskFolder)
                        }
                    },
                )
            }
        } else if (showDiskRow) {
            {
                SettingsRow(
                    label = stringResource(Res.string.settings_lan_disk_folder_android_hint),
                    labelColor = Notee.colors.textMuted,
                )
            }
        } else null,
    )
}

private fun iconForSettingsSection(section: SettingsSection) = when (section) {
    SettingsSection.GENERAL -> SettingsSectionIcons.General
    SettingsSection.GOOGLE -> SettingsSectionIcons.GoogleSync
    SettingsSection.LAN -> ActionbarIconPack.LanWifi
    SettingsSection.SHARING -> ActionbarIconPack.Share
    SettingsSection.LOCK -> SettingsSectionIcons.Lock
    SettingsSection.KEYCHAIN -> SettingsSectionIcons.Keychain
    SettingsSection.CAPTURE -> SettingsSectionIcons.Capture
    SettingsSection.MCP -> SettingsSectionIcons.Mcp
    SettingsSection.LOCAL_AI -> SettingsSectionIcons.LocalInference
    SettingsSection.APPEARANCE -> SettingsSectionIcons.Appearance
    SettingsSection.EDITOR -> SettingsSectionIcons.Editor
    SettingsSection.WINDOW -> SettingsSectionIcons.Window
    SettingsSection.NOTES_AND_DATA -> SettingsSectionIcons.NotesData
    SettingsSection.SHORTCUTS -> SettingsSectionIcons.Shortcuts
    SettingsSection.ABOUT -> SettingsSectionIcons.About
}
