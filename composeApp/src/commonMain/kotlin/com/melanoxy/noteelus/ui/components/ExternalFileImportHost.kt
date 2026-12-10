package com.melanoxy.noteelus.ui.components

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
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.services.ExternalFileOpenQueue
import com.melanoxy.noteelus.data.services.NoteFiles
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Box
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDownload
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.utils.NativeText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.external_import_confirm
import noteelus.composeapp.generated.resources.external_import_default_folder
import noteelus.composeapp.generated.resources.external_import_destination_label
import noteelus.composeapp.generated.resources.external_import_files_label
import noteelus.composeapp.generated.resources.external_import_importing
import noteelus.composeapp.generated.resources.external_import_locked_hint
import noteelus.composeapp.generated.resources.external_import_title_multiple
import noteelus.composeapp.generated.resources.external_import_title_single
import noteelus.composeapp.generated.resources.external_import_unsupported
import org.jetbrains.compose.resources.stringResource

internal data class ExternalImportDestination(
    val spaceId: Long,
    val spaceName: String,
    val place: NotePlace,
    val label: String,
    val isContainer: Boolean,
    val isIndented: Boolean,
)

internal data class ExternalImportChoices(
    val destinations: List<ExternalImportDestination>,
    val hasLockedContainers: Boolean,
    val showSpaceHeaders: Boolean,
)

internal fun buildExternalImportChoices(spacesTree: SpacesTree): ExternalImportChoices {
    val activeBranch = spacesTree.activeBranch()
    val orderedBranches = if (activeBranch == null) {
        spacesTree.spaces
    } else {
        listOf(activeBranch) + spacesTree.spaces.filter { it.space.id != activeBranch.space.id }
    }

    var hasLockedContainers = false
    val destinations = mutableListOf<ExternalImportDestination>()
    val spacesWithDestinations = HashSet<Long>()

    for (spaceBranch in orderedBranches) {
        val spaceId = spaceBranch.space.id
        val spaceName = spaceBranch.space.name
        val tree = spaceBranch.tree

        for (containerBranch in tree.containers) {
            if (containerBranch.container.isKeychain) continue
            if (containerBranch.isLocked) {
                hasLockedContainers = true
                continue
            }
            spacesWithDestinations += spaceId
            destinations += ExternalImportDestination(
                spaceId = spaceId,
                spaceName = spaceName,
                place = NotePlace.Container(containerBranch.container.id),
                label = containerBranch.container.name,
                isContainer = true,
                isIndented = false,
            )
            for (folderBranch in containerBranch.folders) {
                destinations += ExternalImportDestination(
                    spaceId = spaceId,
                    spaceName = spaceName,
                    place = NotePlace.Folder(folderBranch.folder.id),
                    label = folderBranch.folder.name,
                    isContainer = false,
                    isIndented = true,
                )
            }
        }

        for (folderBranch in tree.folders) {
            spacesWithDestinations += spaceId
            destinations += ExternalImportDestination(
                spaceId = spaceId,
                spaceName = spaceName,
                place = NotePlace.Folder(folderBranch.folder.id),
                label = folderBranch.folder.name,
                isContainer = false,
                isIndented = false,
            )
        }
    }

    return ExternalImportChoices(
        destinations = destinations,
        hasLockedContainers = hasLockedContainers,
        showSpaceHeaders = spacesWithDestinations.size > 1,
    )
}

internal fun defaultExternalImportDestination(
    choices: ExternalImportChoices,
    activePlace: NotePlace?,
    activeSpaceId: Long?,
): ExternalImportDestination? {
    if (choices.destinations.isEmpty()) return null
    if (activePlace != null) {
        choices.destinations.firstOrNull { it.place == activePlace }?.let { return it }
    }
    if (activeSpaceId != null) {
        choices.destinations.firstOrNull { it.spaceId == activeSpaceId }?.let { return it }
    }
    return choices.destinations.firstOrNull()
}

internal suspend fun resolveAutoImportDestination(noteRepository: NoteRepository): Pair<Long?, NotePlace?> {
    val spacesTree = noteRepository.getSpacesTreeFlow().first()
    val activePlace = noteRepository.noteEditorSession.editorStateFlow.value.place
    val choices = buildExternalImportChoices(spacesTree)
    val chosen = defaultExternalImportDestination(choices, activePlace, spacesTree.activeSpaceId)
    return if (chosen != null) {
        chosen.spaceId to chosen.place
    } else {
        null to noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
    }
}

private suspend fun performExternalImport(
    batch: List<PlatformFile>,
    targetSpaceId: Long?,
    targetPlace: NotePlace?,
    queue: ExternalFileOpenQueue,
    noteRepository: NoteRepository,
    noteeManager: NoteeManager,
    noteFiles: NoteFiles?,
) {
    if (targetSpaceId != null && targetSpaceId != noteRepository.activeSpaceIdFlow.value) {
        noteRepository.selectSpace(targetSpaceId, reopenLastNote = false)
    }
    val resolvedPlace = targetPlace ?: noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
    val summary = importDocumentFiles(batch, resolvedPlace, noteRepository, noteFiles)
    summary.message?.let { text ->
        val nativeText = NativeText.StringText(text)
        if (summary.isSuccess) noteeManager.triggerNoteeSuccessSnackBar(nativeText)
        else noteeManager.triggerNoteeSnackBar(nativeText)
    }
    queue.removeBatch(batch)
}

@Composable
internal fun ExternalFileImportHost(
    queue: ExternalFileOpenQueue,
    noteRepository: NoteRepository,
    noteeManager: NoteeManager,
    noteFiles: NoteFiles?,
    askDestination: Boolean,
    isAppReady: Boolean,
) {
    val pendingFiles by queue.pendingFiles.collectAsState()
    var isImporting by remember { mutableStateOf(false) }

    LaunchedEffect(isAppReady, askDestination, pendingFiles, isImporting) {
        if (!isAppReady || askDestination || pendingFiles.isEmpty() || isImporting) return@LaunchedEffect
        val batch = pendingFiles
        isImporting = true
        try {
            val (targetSpaceId, targetPlace) = resolveAutoImportDestination(noteRepository)
            performExternalImport(
                batch = batch,
                targetSpaceId = targetSpaceId,
                targetPlace = targetPlace,
                queue = queue,
                noteRepository = noteRepository,
                noteeManager = noteeManager,
                noteFiles = noteFiles,
            )
        } finally {
            isImporting = false
        }
    }

    if (!isAppReady || !askDestination || pendingFiles.isEmpty()) return

    val spacesTree by noteRepository.getSpacesTreeFlow().collectAsState(initial = SpacesTree())
    val editorState by noteRepository.noteEditorSession.editorStateFlow.collectAsState()
    val choices = remember(spacesTree) { buildExternalImportChoices(spacesTree) }
    val defaultDestination = remember(choices, editorState.place, spacesTree.activeSpaceId) {
        defaultExternalImportDestination(choices, editorState.place, spacesTree.activeSpaceId)
    }

    var selectedPlace by remember { mutableStateOf<NotePlace?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(choices, defaultDestination) {
        val current = selectedPlace
        if (current == null || choices.destinations.none { it.place == current }) {
            selectedPlace = defaultDestination?.place
        }
    }

    val batch = pendingFiles
    val selectedDestination = choices.destinations.firstOrNull { it.place == selectedPlace } ?: defaultDestination
    val importingLabel = if (isImporting) stringResource(Res.string.external_import_importing) else null

    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.FileDownload,
        dialogTitleResourceId = if (batch.size == 1) {
            Res.string.external_import_title_single
        } else {
            Res.string.external_import_title_multiple
        },
        dialogTitleArgument = if (batch.size == 1) null else batch.size.toString(),
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = {
            if (!isImporting) {
                queue.removeBatch(batch)
            }
        },
        confirmTextResourceId = Res.string.external_import_confirm,
        confirmText = importingLabel,
        isConfirmEnabled = !isImporting,
        showCloseButton = !isImporting,
        onConfirmation = {
            if (isImporting) return@NoteeDialogBox
            isImporting = true
            scope.launch {
                try {
                    val chosen = selectedDestination
                    performExternalImport(
                        batch = batch,
                        targetSpaceId = chosen?.spaceId,
                        targetPlace = chosen?.place,
                        queue = queue,
                        noteRepository = noteRepository,
                        noteeManager = noteeManager,
                        noteFiles = noteFiles,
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
                    SectionLabel(stringResource(Res.string.external_import_files_label))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 150.dp)
                            .verticalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(8.dp))
                            .background(Notee.colors.insetBg)
                            .border(1.dp, Notee.colors.divider, RoundedCornerShape(8.dp))
                            .padding(vertical = 4.dp),
                    ) {
                        batch.forEach { file ->
                            val fileName = remember(file) { runCatching { file.name }.getOrDefault("?") }
                            val supported = remember(fileName) { isSupportedImportFileName(fileName) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.FileDescription,
                                    contentDescription = null,
                                    tint = Notee.colors.textMuted,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = fileName,
                                    style = NoteeStyle().copy(
                                        fontSize = 13.sp,
                                        color = Notee.colors.text,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (!supported) {
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(Res.string.external_import_unsupported),
                                        style = NoteeStyle().copy(
                                            fontSize = 11.sp,
                                            color = Notee.colors.error,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionLabel(stringResource(Res.string.external_import_destination_label))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(8.dp))
                            .background(Notee.colors.insetBg)
                            .border(1.dp, Notee.colors.divider, RoundedCornerShape(8.dp))
                            .padding(4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (choices.destinations.isEmpty()) {
                            DestinationRow(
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
                                DestinationRow(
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
            }
        },
    )
}

@Composable
private fun SectionLabel(text: String) {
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
private fun DestinationRow(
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
