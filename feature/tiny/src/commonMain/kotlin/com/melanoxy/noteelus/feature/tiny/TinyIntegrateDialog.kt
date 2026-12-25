package com.melanoxy.noteelus.feature.tiny

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.SpacesTree
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.AppLockState
import com.melanoxy.noteelus.data.notes.lock.PasswordCheck
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.feature.explorer.buildExternalImportChoices
import com.melanoxy.noteelus.feature.explorer.defaultExternalImportDestination
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Box
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Download
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.space_default_name
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.external_import_confirm
import com.melanoxy.noteelus.core.resources.external_import_default_folder
import com.melanoxy.noteelus.core.resources.external_import_destination_label
import com.melanoxy.noteelus.core.resources.external_import_files_label
import com.melanoxy.noteelus.core.resources.external_import_importing
import com.melanoxy.noteelus.core.resources.external_import_locked_hint
import com.melanoxy.noteelus.core.resources.tiny_integrate_open_after
import com.melanoxy.noteelus.core.resources.tiny_integrate_title_multiple
import com.melanoxy.noteelus.core.resources.tiny_integrate_title_single
import com.melanoxy.noteelus.core.resources.tiny_unlock_button
import com.melanoxy.noteelus.core.resources.tiny_unlock_password_hint
import com.melanoxy.noteelus.core.resources.tiny_unlock_subtitle
import com.melanoxy.noteelus.core.resources.tiny_unlock_system_button
import com.melanoxy.noteelus.core.resources.tiny_unlock_title
import com.melanoxy.noteelus.core.resources.tiny_unlock_wrong_password
import com.melanoxy.noteelus.core.resources.tiny_unsaved_discard
import com.melanoxy.noteelus.core.resources.tiny_unsaved_message
import com.melanoxy.noteelus.core.resources.tiny_unsaved_save
import com.melanoxy.noteelus.core.resources.tiny_unsaved_title
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun TinyIntegrateDialog(
    tabsToIntegrate: List<TinyExternalTab>,
    totalOpenTabCount: Int,
    noteRepository: NoteRepository,
    appLock: AppLock?,
    showOpenAfterOption: Boolean,
    onDismiss: () -> Unit,
    onConfirmIntegrate: suspend (targetSpaceId: Long?, targetPlace: NotePlace?, openMainAfter: Boolean) -> Unit,
) {
    if (tabsToIntegrate.isEmpty()) return
    val lockState by remember(appLock) { appLock?.state ?: MutableStateFlow(AppLockState()) }.collectAsState()
    val isLocked = appLock != null && lockState.isLocked

    if (isLocked) {
        TinyUnlockBeforeIntegrateDialog(
            appLock = appLock,
            lockState = lockState,
            onDismiss = onDismiss,
        )
        return
    }

    val defaultSpaceName = stringResource(Res.string.space_default_name)
    LaunchedEffect(noteRepository) {
        if (noteRepository.activeSpaceIdFlow.value == null) {
            noteRepository.ensureDefaultSpace(
                defaultName = defaultSpaceName,
                preferredSpaceId = null,
                reopenLastNote = false,
            )
        }
    }

    val spacesTree by noteRepository.getSpacesTreeFlow().collectAsState(initial = SpacesTree())
    val editorState by noteRepository.noteEditorSession.editorStateFlow.collectAsState()
    val choices = remember(spacesTree) { buildExternalImportChoices(spacesTree) }
    val defaultDestination = remember(choices, editorState.place, spacesTree.activeSpaceId) {
        defaultExternalImportDestination(choices, editorState.place, spacesTree.activeSpaceId)
    }

    var selectedPlace by remember { mutableStateOf<NotePlace?>(null) }
    var openMainAfter by remember(tabsToIntegrate.size, totalOpenTabCount) {
        mutableStateOf(tabsToIntegrate.size >= totalOpenTabCount)
    }
    var isImporting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(choices, defaultDestination) {
        val current = selectedPlace
        if (current == null || choices.destinations.none { it.place == current }) {
            selectedPlace = defaultDestination?.place
        }
    }

    val selectedDestination = choices.destinations.firstOrNull { it.place == selectedPlace } ?: defaultDestination
    val importingLabel = if (isImporting) stringResource(Res.string.external_import_importing) else null

    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.Download,
        dialogTitleResourceId = if (tabsToIntegrate.size == 1) {
            Res.string.tiny_integrate_title_single
        } else {
            Res.string.tiny_integrate_title_multiple
        },
        dialogTitleArgument = if (tabsToIntegrate.size == 1) null else tabsToIntegrate.size.toString(),
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = { if (!isImporting) onDismiss() },
        confirmTextResourceId = Res.string.external_import_confirm,
        confirmText = importingLabel,
        isConfirmEnabled = !isImporting,
        showCloseButton = !isImporting,
        onConfirmation = {
            if (isImporting) return@NoteeDialogBox
            isImporting = true
            scope.launch {
                try {
                    onConfirmIntegrate(
                        selectedDestination?.spaceId,
                        selectedDestination?.place,
                        showOpenAfterOption && openMainAfter,
                    )
                } finally {
                    isImporting = false
                }
            }
        },
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        maxWidth = 460.dp,
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TinyDialogSectionLabel(stringResource(Res.string.external_import_files_label))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 130.dp)
                            .verticalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(8.dp))
                            .background(Notee.colors.insetBg)
                            .border(1.dp, Notee.colors.divider, RoundedCornerShape(8.dp))
                            .padding(vertical = 4.dp),
                    ) {
                        tabsToIntegrate.forEach { tab ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.FileDescription,
                                    contentDescription = null,
                                    tint = tinyFormatAccent(tab.format),
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = tab.displayFileName,
                                    style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TinyDialogSectionLabel(stringResource(Res.string.external_import_destination_label))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 210.dp)
                            .verticalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(8.dp))
                            .background(Notee.colors.insetBg)
                            .border(1.dp, Notee.colors.divider, RoundedCornerShape(8.dp))
                            .padding(4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (choices.destinations.isEmpty()) {
                            TinyDestinationRow(
                                label = stringResource(Res.string.external_import_default_folder),
                                isContainer = false,
                                isIndented = false,
                                isSelected = true,
                                enabled = !isImporting,
                                onClick = {},
                            )
                        } else {
                            var lastSpaceId: Long? = null
                            choices.destinations.forEach { destination ->
                                if (choices.showSpaceHeaders && destination.spaceId != lastSpaceId) {
                                    lastSpaceId = destination.spaceId
                                    Text(
                                        text = destination.spaceName,
                                        style = NoteeStyle().copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Notee.colors.textFaded,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                                TinyDestinationRow(
                                    label = destination.label,
                                    isContainer = destination.isContainer,
                                    isIndented = destination.isIndented,
                                    isSelected = destination.place == selectedDestination?.place,
                                    enabled = !isImporting,
                                    onClick = { selectedPlace = destination.place },
                                )
                            }
                        }
                    }
                    if (choices.hasLockedContainers) {
                        Text(
                            text = stringResource(Res.string.external_import_locked_hint),
                            style = NoteeStyle().copy(
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = Notee.colors.textFaded,
                            ),
                        )
                    }
                }

                if (showOpenAfterOption) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(enabled = !isImporting, role = Role.Checkbox) {
                                openMainAfter = !openMainAfter
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = openMainAfter,
                            onCheckedChange = null,
                            colors = CheckboxDefaults.colors(
                                checkedColor = Notee.colors.accent,
                                uncheckedColor = Notee.colors.textMuted,
                                checkmarkColor = Notee.colors.onAccent,
                            ),
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(Res.string.tiny_integrate_open_after),
                            style = NoteeStyle().copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Normal,
                                color = Notee.colors.text,
                            ),
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun TinyUnlockBeforeIntegrateDialog(
    appLock: AppLock,
    lockState: AppLockState,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val wrongLabel = stringResource(Res.string.tiny_unlock_wrong_password)
    val unlockReason = stringResource(Res.string.tiny_unlock_title)

    fun submitPassword() {
        if (busy || password.isEmpty()) return
        busy = true
        errorText = null
        scope.launch {
            try {
                when (appLock.unlock(password)) {
                    PasswordCheck.Right -> password = ""
                    is PasswordCheck.Wrong,
                    is PasswordCheck.Waiting -> errorText = wrongLabel
                }
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(lockState.hasPassword) {
        if (lockState.hasPassword) runCatching { focusRequester.requestFocus() }
    }

    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.Lock,
        dialogTitleResourceId = Res.string.tiny_unlock_title,
        dialogTextResourceId = Res.string.tiny_unlock_subtitle,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = { if (!busy) onDismiss() },
        confirmTextResourceId = if (lockState.hasPassword) Res.string.tiny_unlock_button else Res.string.tiny_unlock_system_button,
        isConfirmEnabled = !busy && (!lockState.hasPassword || password.isNotEmpty()),
        onConfirmation = {
            if (lockState.hasPassword) {
                submitPassword()
            } else if (lockState.systemUnlock) {
                busy = true
                scope.launch {
                    try {
                        appLock.unlockWithSystem(unlockReason)
                    } finally {
                        busy = false
                    }
                }
            }
        },
        additionalButtonTextResourceId = if (lockState.hasPassword && lockState.systemUnlock) Res.string.tiny_unlock_system_button else null,
        onAdditionalButtonClicked = {
            if (busy) return@NoteeDialogBox
            busy = true
            scope.launch {
                try {
                    appLock.unlockWithSystem(unlockReason)
                } finally {
                    busy = false
                }
            }
        },
        maxWidth = 420.dp,
        additionalContent = {
            if (lockState.hasPassword) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val shape = RoundedCornerShape(8.dp)
                    val style = NoteeStyle().copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Normal,
                        color = Notee.colors.text,
                    )
                    BasicTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorText = null
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        textStyle = style,
                        cursorBrush = SolidColor(Notee.colors.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter) {
                                    submitPassword()
                                    true
                                } else false
                            },
                        decorationBox = { field ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(Notee.colors.insetBg)
                                    .border(1.dp, Notee.colors.border, shape)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                            ) {
                                if (password.isEmpty()) {
                                    Text(
                                        text = stringResource(Res.string.tiny_unlock_password_hint),
                                        style = style.copy(color = Notee.colors.textHint),
                                    )
                                }
                                field()
                            }
                        },
                    )
                    if (errorText != null) {
                        Text(
                            text = errorText!!,
                            style = NoteeStyle().copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Notee.colors.error,
                            ),
                        )
                    }
                }
            }
        },
    )
}

@Composable
fun TinyUnsavedCloseDialog(
    onSaveAndClose: () -> Unit,
    onDiscardAndClose: () -> Unit,
    onCancel: () -> Unit,
) {
    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.AlertTriangle,
        dialogTitleResourceId = Res.string.tiny_unsaved_title,
        dialogTextResourceId = Res.string.tiny_unsaved_message,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onCancel,
        confirmTextResourceId = Res.string.tiny_unsaved_save,
        onConfirmation = onSaveAndClose,
        additionalButtonTextResourceId = Res.string.tiny_unsaved_discard,
        onAdditionalButtonClicked = onDiscardAndClose,
        sideBySideAdditionalButton = true,
        maxWidth = 440.dp,
        additionalContent = null,
    )
}

@Composable
private fun TinyDialogSectionLabel(text: String) {
    Text(
        text = text,
        style = NoteeStyle().copy(
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = Notee.colors.textMuted,
        ),
    )
}

@Composable
private fun TinyDestinationRow(
    label: String,
    isContainer: Boolean,
    isIndented: Boolean,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val rowBg = if (isSelected) Notee.colors.accent.copy(alpha = 0.12f) else Color.Transparent
    val contentColor = if (isSelected) Notee.colors.accent else Notee.colors.text
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(rowBg)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(
                start = if (isIndented) 26.dp else 10.dp,
                end = 10.dp,
                top = 7.dp,
                bottom = 7.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (isContainer) ActionbarIconPack.Box else ActionbarIconPack.Folder,
            contentDescription = null,
            tint = if (isSelected) Notee.colors.accent else Notee.colors.textMuted,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 13.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (isSelected) {
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Notee.colors.accent),
            )
        }
    }
}
