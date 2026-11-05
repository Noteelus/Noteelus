package com.melanoxy.noteelus.ui.screens.settings

import noteelus.composeapp.generated.resources.settings_trash_auto_empty
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.TEXT_SCALE_RANGE
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.local.domain.model.EDITOR_LINE_SPACING_RANGE
import com.melanoxy.noteelus.data.local.domain.model.EditorFont
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.data.local.domain.model.TrashedNote
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.clearCrashLog
import com.melanoxy.noteelus.data.services.localOffsetAt
import com.melanoxy.noteelus.data.services.readCrashLog
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.components.SharedComponentViewModel
import com.melanoxy.noteelus.ui.components.items.LeftRightSelector
import com.melanoxy.noteelus.ui.components.items.LeftRightSide
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.theme.AshGrayColor
import com.melanoxy.noteelus.ui.theme.BigElevation
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.DefaultTextSize
import com.melanoxy.noteelus.ui.theme.DefaultTitleTextSize
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.MediumTextSize
import com.melanoxy.noteelus.ui.theme.MediumTitleTextSize
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import com.melanoxy.noteelus.ui.theme.SteamyGrayColor
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.dialog_box_confirm_delete
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.settings_always_on_top
import noteelus.composeapp.generated.resources.settings_close
import noteelus.composeapp.generated.resources.settings_contact_support
import noteelus.composeapp.generated.resources.settings_editor_font
import noteelus.composeapp.generated.resources.settings_editor_line_spacing
import noteelus.composeapp.generated.resources.settings_editor_sample
import noteelus.composeapp.generated.resources.settings_export_all
import noteelus.composeapp.generated.resources.settings_line_numbers
import noteelus.composeapp.generated.resources.settings_reopen_last_note
import noteelus.composeapp.generated.resources.settings_sample_text
import noteelus.composeapp.generated.resources.settings_section_about
import noteelus.composeapp.generated.resources.settings_section_editor
import noteelus.composeapp.generated.resources.settings_section_general
import noteelus.composeapp.generated.resources.settings_section_notes_and_data
import noteelus.composeapp.generated.resources.settings_section_shortcuts
import noteelus.composeapp.generated.resources.settings_section_window
import noteelus.composeapp.generated.resources.settings_shortcut_bold
import noteelus.composeapp.generated.resources.settings_shortcut_find
import noteelus.composeapp.generated.resources.settings_shortcut_italic
import noteelus.composeapp.generated.resources.settings_shortcut_redo
import noteelus.composeapp.generated.resources.settings_shortcut_replace
import noteelus.composeapp.generated.resources.settings_shortcut_underline
import noteelus.composeapp.generated.resources.settings_shortcut_undo
import noteelus.composeapp.generated.resources.settings_start_in_minimalist_mode
import noteelus.composeapp.generated.resources.settings_text_size
import noteelus.composeapp.generated.resources.settings_title
import noteelus.composeapp.generated.resources.settings_trash_confirm_delete_message
import noteelus.composeapp.generated.resources.settings_trash_confirm_delete_title
import noteelus.composeapp.generated.resources.settings_trash_confirm_empty_message
import noteelus.composeapp.generated.resources.settings_trash_confirm_empty_title
import noteelus.composeapp.generated.resources.settings_trash_delete_forever
import noteelus.composeapp.generated.resources.settings_trash_empty
import noteelus.composeapp.generated.resources.settings_trash_empty_message
import noteelus.composeapp.generated.resources.settings_trash_restore
import noteelus.composeapp.generated.resources.settings_trash_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.currentKoinScope

@Composable
fun SettingsScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    userPreferencesRepository: UserPreferencesRepository = currentKoinScope().get(),
    noteRepository: NoteRepository = currentKoinScope().get(),
    sharedComponentViewModel: SharedComponentViewModel? = null,
    fileStorageManager: FileStorageManager = currentKoinScope().get(),
) {
    val coroutineScope = rememberCoroutineScope()
    val preferences by userPreferencesRepository.userPreferencesFlow.collectAsState(UserPreferencesEntity())
    val trashedNotes by noteRepository.getTrashFlow().collectAsState(emptyList())

    val clipboardManager = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current

    var crashLog by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        crashLog = fileStorageManager.readCrashLog()
    }

    var noteToDeleteForever by remember { mutableStateOf<TrashedNote?>(null) }
    var showEmptyTrashConfirmDialog by remember { mutableStateOf(false) }

    val isMac = getPlatform().platformOs == PlatformOs.MAC

    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = onClose
    )

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    val closeText = stringResource(Res.string.settings_close)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Escape && event.type == KeyEventType.KeyDown) {
                    onClose()
                    true
                } else {
                    false
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
        ) {
            // Header: Title and Close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = BigPadding, vertical = SmallPadding),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(Res.string.settings_title),
                    style = NoteeStyle().copy(
                        fontSize = DefaultTitleTextSize,
                        fontWeight = FontWeight.Bold,
                        color = RavenBlackColor
                    )
                )

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.semantics {
                        contentDescription = closeText
                    }
                ) {
                    Icon(
                        imageVector = NoteeIconPack.X,
                        contentDescription = closeText,
                        tint = RavenBlackColor
                    )
                }
            }

            HorizontalDivider(color = SteamyGrayColor.copy(alpha = 0.5f))

            // Body
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = BigPadding, vertical = SmallPadding),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // 1. GÉNÉRAL
                SectionHeader(stringResource(Res.string.settings_section_general))

                SettingsSwitchRow(
                    label = stringResource(Res.string.settings_reopen_last_note),
                    checked = preferences.reopenLastNoteAtLaunch,
                    onCheckedChange = { checked ->
                        coroutineScope.launch {
                            userPreferencesRepository.setReopenLastNoteAtLaunch(checked)
                        }
                    }
                )

                // 2. ÉDITEUR
                SectionHeader(stringResource(Res.string.settings_section_editor))

                SettingsSwitchRow(
                    label = stringResource(Res.string.settings_line_numbers),
                    checked = preferences.isEditorShowLineNumber,
                    onCheckedChange = { checked ->
                        coroutineScope.launch {
                            userPreferencesRepository.setEditorShowLineNumber(checked)
                        }
                    }
                )

                SettingsSwitchRow(
                    label = stringResource(Res.string.settings_start_in_minimalist_mode),
                    checked = preferences.isEditorStartInMinimalistMode,
                    onCheckedChange = { checked ->
                        coroutineScope.launch {
                            userPreferencesRepository.setEditorStartInMinimalistMode(checked)
                        }
                    }
                )

                // Taille du texte (slider)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SmallPadding)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(Res.string.settings_text_size),
                            style = NoteeStyle().copy(
                                fontSize = DefaultTextSize,
                                fontWeight = FontWeight.Medium,
                                color = RavenBlackColor
                            )
                        )
                        Text(
                            text = "${(preferences.textScale * 100).toInt()}%",
                            style = NoteeStyle().copy(
                                fontSize = SmallTextSize,
                                fontWeight = FontWeight.Normal,
                                color = AshGrayColor
                            )
                        )
                    }

                    Slider(
                        value = preferences.textScale,
                        onValueChange = { scale ->
                            coroutineScope.launch {
                                userPreferencesRepository.setTextScale(scale)
                            }
                        },
                        valueRange = TEXT_SCALE_RANGE,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Police de l'éditeur
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(Res.string.settings_editor_font),
                        style = NoteeStyle().copy(
                            fontSize = DefaultTextSize,
                            fontWeight = FontWeight.Medium,
                            color = RavenBlackColor
                        )
                    )
                    LeftRightSelector(
                        leftLabel = "JetBrains Mono",
                        rightLabel = "Inter",
                        activeSide = when (preferences.editorFont) {
                            EditorFont.Mono -> LeftRightSide.Left
                            EditorFont.Inter -> LeftRightSide.Right
                        },
                        onLeftClick = {
                            coroutineScope.launch {
                                userPreferencesRepository.setEditorFont(EditorFont.Mono)
                            }
                        },
                        onRightClick = {
                            coroutineScope.launch {
                                userPreferencesRepository.setEditorFont(EditorFont.Inter)
                            }
                        }
                    )
                }

                // Interligne (slider) and sample
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SmallPadding)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(Res.string.settings_editor_line_spacing),
                            style = NoteeStyle().copy(
                                fontSize = DefaultTextSize,
                                fontWeight = FontWeight.Medium,
                                color = RavenBlackColor
                            )
                        )
                        Text(
                            text = "${(preferences.editorLineSpacing * 100).toInt()}%",
                            style = NoteeStyle().copy(
                                fontSize = SmallTextSize,
                                fontWeight = FontWeight.Normal,
                                color = AshGrayColor
                            )
                        )
                    }

                    Slider(
                        value = preferences.editorLineSpacing,
                        onValueChange = { spacing ->
                            coroutineScope.launch {
                                userPreferencesRepository.setEditorLineSpacing(spacing)
                            }
                        },
                        valueRange = EDITOR_LINE_SPACING_RANGE,
                        modifier = Modifier.fillMaxWidth()
                    )

                    val currentDensity = LocalDensity.current
                    CompositionLocalProvider(
                        LocalDensity provides Density(
                            density = currentDensity.density,
                            fontScale = currentDensity.fontScale * preferences.textScale
                        )
                    ) {
                        Text(
                            text = stringResource(Res.string.settings_editor_sample),
                            style = EditorStyle(
                                font = preferences.editorFont,
                                lineSpacing = preferences.editorLineSpacing
                            ).copy(
                                color = RavenBlackColor
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SteamyGrayColor.copy(alpha = 0.2f), RoundedCornerShape(CornerShapeInSize))
                                .padding(MediumPadding)
                        )
                    }
                }



                // 3. FENÊTRE (Mac only)
                if (isMac) {
                    SectionHeader(stringResource(Res.string.settings_section_window))

                    SettingsSwitchRow(
                        label = stringResource(Res.string.settings_always_on_top),
                        checked = preferences.noteeIsAlwaysOnTop,
                        onCheckedChange = { checked ->
                            coroutineScope.launch {
                                userPreferencesRepository.setAlwaysOnTop(checked)
                            }
                        }
                    )
                }

                // 4. NOTES ET DONNÉES
                SectionHeader(stringResource(Res.string.settings_section_notes_and_data))

                // Corbeille
                Text(
                    text = stringResource(Res.string.settings_trash_title),
                    style = NoteeStyle().copy(
                        fontSize = MediumTextSize,
                        fontWeight = FontWeight.SemiBold,
                        color = RavenBlackColor
                    )
                )

                SettingsSwitchRow(
                    label = stringResource(Res.string.settings_trash_auto_empty),
                    checked = preferences.trashAutoEmpty,
                    onCheckedChange = { checked ->
                        coroutineScope.launch { userPreferencesRepository.setTrashAutoEmpty(checked) }
                    }
                )

                if (trashedNotes.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.settings_trash_empty_message),
                        style = NoteeStyle().copy(
                            fontSize = DefaultTextSize,
                            fontWeight = FontWeight.Normal,
                            color = AshGrayColor
                        )
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(MediumPadding)
                    ) {
                        trashedNotes.forEach { note ->
                            TrashedNoteRow(
                                note = note,
                                onRestore = {
                                    coroutineScope.launch {
                                        noteRepository.restoreNote(note.noteId)
                                    }
                                },
                                onDeleteForever = {
                                    noteToDeleteForever = note
                                }
                            )
                        }

                        Button(
                            onClick = { showEmptyTrashConfirmDialog = true },
                            shape = RoundedCornerShape(CornerShapeInSize),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        ) {
                            Text(
                                text = stringResource(Res.string.settings_trash_empty),
                                style = NoteeStyle().copy(color = MaterialTheme.colorScheme.onError)
                            )
                        }
                    }
                }

                // Tout exporter
                Button(
                    onClick = {
                        sharedComponentViewModel?.exportAllNotes()
                    },
                    shape = RoundedCornerShape(CornerShapeInSize)
                ) {
                    Text(
                        text = stringResource(Res.string.settings_export_all),
                        style = NoteeStyle()
                    )
                }

                // 5. RACCOURCIS
                SectionHeader(stringResource(Res.string.settings_section_shortcuts))

                val shortcuts = listOf(
                    Res.string.settings_shortcut_bold to shortcutLabel(KeyShortcut.BOLD, isMac),
                    Res.string.settings_shortcut_italic to shortcutLabel(KeyShortcut.ITALIC, isMac),
                    Res.string.settings_shortcut_underline to shortcutLabel(KeyShortcut.UNDERLINE, isMac),
                    Res.string.settings_shortcut_undo to shortcutLabel(KeyShortcut.UNDO, isMac),
                    Res.string.settings_shortcut_redo to shortcutLabel(KeyShortcut.REDO, isMac),
                    Res.string.settings_shortcut_find to shortcutLabel(KeyShortcut.FIND, isMac),
                    Res.string.settings_shortcut_replace to shortcutLabel(KeyShortcut.REPLACE, isMac)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SteamyGrayColor.copy(alpha = 0.2f), RoundedCornerShape(CornerShapeInSize))
                        .padding(MediumPadding),
                    verticalArrangement = Arrangement.spacedBy(SmallPadding)
                ) {
                    shortcuts.forEach { (labelRes, keyLabel) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = NoteeStyle().copy(
                                    fontSize = DefaultTextSize,
                                    color = RavenBlackColor
                                )
                            )
                            Text(
                                text = keyLabel,
                                style = EditorStyle().copy(
                                    fontSize = DefaultTextSize,
                                    fontWeight = FontWeight.Medium,
                                    color = AshGrayColor
                                )
                            )
                        }
                    }
                }

                // 6. À PROPOS
                SectionHeader(stringResource(Res.string.settings_section_about))

                AboutSection(
                    version = getAppVersion(),
                    crashLog = crashLog,
                    onCopy = { log ->
                        clipboardManager.setText(AnnotatedString(log))
                    },
                    onClear = {
                        coroutineScope.launch {
                            fileStorageManager.clearCrashLog()
                            crashLog = null
                        }
                    }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(CornerShapeInSize))
                        .background(SteamyGrayColor.copy(0.3f))
                        .clickable(role = Role.Button) {
                            uriHandler.openUri("mailto:noteelus-support@googlegroups.com")
                        }
                        .padding(MediumPadding),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(Res.string.settings_contact_support),
                        style = NoteeStyle().copy(
                            color = RavenBlackColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }

                Spacer(modifier = Modifier.height(BigPadding))
            }
        }

        // Confirm Delete Forever Dialog
        if (noteToDeleteForever != null) {
            AlertDialog(
                onDismissRequest = { noteToDeleteForever = null },
                title = { Text(stringResource(Res.string.settings_trash_confirm_delete_title)) },
                text = { Text(stringResource(Res.string.settings_trash_confirm_delete_message)) },
                confirmButton = {
                    Button(
                        onClick = {
                            val id = noteToDeleteForever?.noteId
                            noteToDeleteForever = null
                            if (id != null) {
                                coroutineScope.launch {
                                    noteRepository.deleteNoteForever(id)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text(stringResource(Res.string.dialog_box_confirm_delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { noteToDeleteForever = null }) {
                        Text(stringResource(Res.string.dialog_box_dismiss_button))
                    }
                }
            )
        }

        // Confirm Empty Trash Dialog
        if (showEmptyTrashConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showEmptyTrashConfirmDialog = false },
                title = { Text(stringResource(Res.string.settings_trash_confirm_empty_title)) },
                text = { Text(stringResource(Res.string.settings_trash_confirm_empty_message)) },
                confirmButton = {
                    Button(
                        onClick = {
                            showEmptyTrashConfirmDialog = false
                            coroutineScope.launch {
                                noteRepository.emptyTrash()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text(stringResource(Res.string.dialog_box_confirm_delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showEmptyTrashConfirmDialog = false }) {
                        Text(stringResource(Res.string.dialog_box_dismiss_button))
                    }
                }
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = NoteeStyle().copy(
            fontSize = MediumTitleTextSize,
            fontWeight = FontWeight.Bold,
            color = RavenBlackColor
        ),
        modifier = Modifier.padding(top = SmallPadding)
    )
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = SmallPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = DefaultTextSize,
                fontWeight = FontWeight.Normal,
                color = RavenBlackColor
            ),
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun TrashedNoteRow(
    note: TrashedNote,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dateStr = try {
        val local = (note.deletedAt + localOffsetAt(note.deletedAt)).toString()
        if (local.length >= 16) "${local.substring(0, 10)} ${local.substring(11, 16)}" else local
    } catch (_: Throwable) {
        note.deletedAt.toString()
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(CornerShapeInSize),
        colors = CardDefaults.cardColors(containerColor = SteamyGrayColor.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(MediumPadding),
            verticalArrangement = Arrangement.spacedBy(SmallPadding)
        ) {
            Text(
                text = note.title,
                style = NoteeStyle().copy(
                    fontSize = DefaultTextSize,
                    fontWeight = FontWeight.SemiBold,
                    color = RavenBlackColor
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = note.folderName,
                    style = NoteeStyle().copy(
                        fontSize = SmallTextSize,
                        color = AshGrayColor
                    )
                )
                Text(
                    text = dateStr,
                    style = NoteeStyle().copy(
                        fontSize = SmallTextSize,
                        color = AshGrayColor
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = onRestore,
                    shape = RoundedCornerShape(CornerShapeInSize)
                ) {
                    Text(
                        text = stringResource(Res.string.settings_trash_restore),
                        style = NoteeStyle().copy(fontSize = SmallTextSize)
                    )
                }
                Spacer(modifier = Modifier.width(SmallPadding))
                Button(
                    onClick = onDeleteForever,
                    shape = RoundedCornerShape(CornerShapeInSize),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(
                        text = stringResource(Res.string.settings_trash_delete_forever),
                        style = NoteeStyle().copy(
                            fontSize = SmallTextSize,
                            color = MaterialTheme.colorScheme.onError
                        )
                    )
                }
            }
        }
    }
}

private fun shortcutLabel(shortcut: KeyShortcut, isMac: Boolean): String {
    val mod = if (isMac) "Cmd" else "Ctrl"
    return when (shortcut) {
        KeyShortcut.BOLD -> "$mod+B"
        KeyShortcut.ITALIC -> "$mod+I"
        KeyShortcut.UNDERLINE -> "$mod+U"
        KeyShortcut.UNDO -> "$mod+Z"
        KeyShortcut.REDO -> if (isMac) "Shift+$mod+Z" else "$mod+Y"
        KeyShortcut.FIND -> "$mod+F"
        KeyShortcut.REPLACE -> if (isMac) "Option+$mod+F" else "$mod+H"
    }
}
