package com.melanoxy.noteelus.ui.screens.keychain

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.keychain.ClipboardClearStatus
import com.melanoxy.noteelus.data.keychain.KeychainEntry
import com.melanoxy.noteelus.data.keychain.KeychainEntryKind
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.data.keychain.KeychainRecord
import com.melanoxy.noteelus.data.keychain.KeychainRepository
import com.melanoxy.noteelus.data.keychain.KeychainUrlMatcher
import com.melanoxy.noteelus.data.keychain.SecureClipboardController
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialogs
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.KeychainIcons
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowLeft
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Menu2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import com.melanoxy.noteelus.utils.platformIsDesktop
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.container_lock
import noteelus.composeapp.generated.resources.container_unlock
import noteelus.composeapp.generated.resources.keychain_empty_entries
import noteelus.composeapp.generated.resources.keychain_filter_all
import noteelus.composeapp.generated.resources.keychain_import_csv
import noteelus.composeapp.generated.resources.keychain_kind_card
import noteelus.composeapp.generated.resources.keychain_kind_login
import noteelus.composeapp.generated.resources.keychain_kind_secret
import noteelus.composeapp.generated.resources.keychain_locked_subtitle
import noteelus.composeapp.generated.resources.keychain_locked_title
import noteelus.composeapp.generated.resources.keychain_new_entry
import noteelus.composeapp.generated.resources.keychain_search_placeholder
import noteelus.composeapp.generated.resources.keychain_security_audit
import noteelus.composeapp.generated.resources.keychain_select_entry_hint
import org.jetbrains.compose.resources.stringResource

sealed interface KeychainUiTrigger {
    data class CreateNewEntry(val containerId: Long, val folderId: Long? = null) : KeychainUiTrigger
    data class OpenAudit(val containerId: Long) : KeychainUiTrigger
    data class OpenImportCsv(val containerId: Long) : KeychainUiTrigger
}

@Composable
fun KeychainScreen(
    container: ContainerEntity,
    selectedNoteId: Long?,
    selectedFolderId: Long?,
    isLocked: Boolean,
    keychainRepository: KeychainRepository,
    vault: ContainerVault,
    containerDialogs: ContainerDialogs?,
    clipboardController: SecureClipboardController?,
    uiTrigger: KeychainUiTrigger? = null,
    onConsumeTrigger: () -> Unit = {},
    onSelectNoteId: (Long) -> Unit = {},
    onOpenDrawer: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val vaultChanges by vault.sealedChanges.collectAsState()
    val emptyClipboardStatus = remember { kotlinx.coroutines.flow.MutableStateFlow<ClipboardClearStatus?>(null) }
    val clipboardStatus by (clipboardController?.statusFlow ?: emptyClipboardStatus).collectAsState()

    var records by remember(container.id) { mutableStateOf<List<KeychainRecord>>(emptyList()) }
    var activeNoteId by remember(container.id, selectedNoteId) { mutableStateOf(selectedNoteId) }
    var isEditing by remember(container.id) { mutableStateOf(false) }
    var editingExistingId by remember(container.id) { mutableStateOf<Long?>(null) }
    var editingInitialEntry by remember(container.id) { mutableStateOf(KeychainEntry()) }
    var editingFolderId by remember(container.id) { mutableStateOf<Long?>(selectedFolderId) }
    var showAudit by remember(container.id) { mutableStateOf(false) }
    var showImport by remember(container.id) { mutableStateOf(false) }
    var kindFilter by remember { mutableStateOf<KeychainEntryKind?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(isLocked) {
        if (isLocked) {
            records = emptyList()
            activeNoteId = null
            isEditing = false
            editingExistingId = null
            editingInitialEntry = KeychainEntry()
            showAudit = false
            showImport = false
            searchQuery = ""
        }
    }

    LaunchedEffect(container.id, isLocked, vaultChanges) {
        records = if (isLocked) emptyList() else keychainRepository.entriesInContainer(container.id)
        if (activeNoteId == null && records.isNotEmpty() && !isEditing) {
            activeNoteId = records.first().noteId
        }
    }

    LaunchedEffect(uiTrigger, container.id, isLocked) {
        if (uiTrigger == null || isLocked) return@LaunchedEffect
        when (uiTrigger) {
            is KeychainUiTrigger.CreateNewEntry -> if (uiTrigger.containerId == container.id) {
                editingExistingId = null
                editingFolderId = uiTrigger.folderId
                editingInitialEntry = KeychainEntry(kind = KeychainEntryKind.LOGIN)
                isEditing = true
                onConsumeTrigger()
            }
            is KeychainUiTrigger.OpenAudit -> if (uiTrigger.containerId == container.id) {
                showAudit = true
                onConsumeTrigger()
            }
            is KeychainUiTrigger.OpenImportCsv -> if (uiTrigger.containerId == container.id) {
                showImport = true
                onConsumeTrigger()
            }
        }
    }

    if (isLocked) {
        KeychainLockedPane(
            container = container,
            onUnlock = { containerDialogs?.unlock(container) },
            onOpenDrawer = onOpenDrawer,
            modifier = modifier,
        )
        return
    }

    val filteredRecords = remember(records, kindFilter, searchQuery) {
        val byKind = if (kindFilter == null) records else records.filter { it.entry.kind == kindFilter }
        if (searchQuery.isBlank()) byKind
        else KeychainUrlMatcher.filterAndRank(byKind, query = searchQuery)
    }

    val activeRecord = remember(records, activeNoteId) {
        records.firstOrNull { it.noteId == activeNoteId }
    }

    KeychainContentPane(
        container = container,
        records = filteredRecords,
        allRecordsCount = records.size,
        activeRecord = activeRecord,
        isEditing = isEditing,
        editingInitialEntry = editingInitialEntry,
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        kindFilter = kindFilter,
        onKindFilterChange = { kindFilter = it },
        clipboardStatus = clipboardStatus,
        onSelectRecord = { rec ->
            isEditing = false
            activeNoteId = rec.noteId
            onSelectNoteId(rec.noteId)
        },
        onNewEntry = {
            editingExistingId = null
            editingFolderId = selectedFolderId
            editingInitialEntry = KeychainEntry(kind = kindFilter ?: KeychainEntryKind.LOGIN)
            isEditing = true
        },
        onStartEdit = { rec ->
            editingExistingId = rec.noteId
            editingFolderId = rec.folderId
            editingInitialEntry = rec.entry
            isEditing = true
        },
        onSaveEdit = { updated ->
            scope.launch {
                val savedId = keychainRepository.saveEntry(
                    containerId = container.id,
                    folderId = if (editingExistingId == null) editingFolderId else null,
                    existingNoteId = editingExistingId,
                    entry = updated,
                )
                isEditing = false
                if (savedId != null) {
                    activeNoteId = savedId
                    onSelectNoteId(savedId)
                    records = keychainRepository.entriesInContainer(container.id)
                }
            }
        },
        onCancelEdit = { isEditing = false },
        onDeleteRecord = { rec ->
            scope.launch {
                keychainRepository.deleteEntry(rec.noteId)
                isEditing = false
                records = keychainRepository.entriesInContainer(container.id)
                if (activeNoteId == rec.noteId) {
                    activeNoteId = records.firstOrNull()?.noteId
                }
            }
        },
        onCopyPublic = { v, label -> clipboardController?.copyPublic(v, label) },
        onCopySecret = { v, label -> clipboardController?.copySecret(v, label) },
        onAutoTypeCredentials = { user, pass -> KeychainPlatformActions.autoTypeCredentials(user, pass, pressEnter = false) },
        onAutoTypeText = { text -> KeychainPlatformActions.autoTypeText(text) },
        onOpenAudit = { showAudit = true },
        onOpenImport = { showImport = true },
        onLock = { scope.launch { vault.lock(container.id) } },
        onOpenDrawer = onOpenDrawer,
        modifier = modifier,
    )

    if (showAudit) {
        KeychainAuditDialog(
            records = records,
            onSelectRecord = { rec ->
                isEditing = false
                activeNoteId = rec.noteId
                onSelectNoteId(rec.noteId)
            },
            onDismiss = { showAudit = false },
        )
    }

    if (showImport) {
        KeychainImportDialog(
            onImportCsv = { csvText ->
                keychainRepository.importCsv(container.id, csvText, selectedFolderId)
                records = keychainRepository.entriesInContainer(container.id)
            },
            onDismiss = { showImport = false },
        )
    }
}

@Composable
internal fun KeychainContentPane(
    container: ContainerEntity,
    records: List<KeychainRecord>,
    allRecordsCount: Int,
    activeRecord: KeychainRecord?,
    isEditing: Boolean,
    editingInitialEntry: KeychainEntry,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    kindFilter: KeychainEntryKind?,
    onKindFilterChange: (KeychainEntryKind?) -> Unit,
    clipboardStatus: ClipboardClearStatus?,
    onSelectRecord: (KeychainRecord) -> Unit,
    onNewEntry: () -> Unit,
    onStartEdit: (KeychainRecord) -> Unit,
    onSaveEdit: (KeychainEntry) -> Unit,
    onCancelEdit: () -> Unit,
    onDeleteRecord: (KeychainRecord) -> Unit,
    onCopyPublic: (String, String) -> Unit,
    onCopySecret: (String, String) -> Unit,
    onAutoTypeCredentials: ((String, String) -> Unit)? = null,
    onAutoTypeText: ((String) -> Unit)? = null,
    onOpenAudit: () -> Unit,
    onOpenImport: () -> Unit,
    onLock: () -> Unit,
    onOpenDrawer: (() -> Unit)? = null,
    fixedEpochSeconds: Long? = null,
    initialGeneratorOpen: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val swatch = containerSwatchOf(container.color)

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(if (platformIsDesktop()) CornerShapeInSize else 0.dp))
            .background(Notee.colors.cardBg),
    ) {
        Column(Modifier.fillMaxSize()) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Notee.colors.headerBg)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onOpenDrawer != null && !platformIsDesktop()) {
                    IconButton(onClick = onOpenDrawer, modifier = Modifier.size(34.dp)) {
                        Icon(ActionbarIconPack.Menu2, contentDescription = null, tint = Notee.colors.icon, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Icon(
                    imageVector = KeychainIcons.ShieldKey,
                    contentDescription = null,
                    tint = swatch,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = container.name,
                    style = NoteeStyle().copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onOpenAudit, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = KeychainIcons.SecurityAudit,
                        contentDescription = stringResource(Res.string.keychain_security_audit),
                        tint = Notee.colors.icon,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onOpenImport, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = ActionbarIconPack.FileSymlink,
                        contentDescription = stringResource(Res.string.keychain_import_csv),
                        tint = Notee.colors.icon,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onLock, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = ActionbarIconPack.Lock,
                        contentDescription = stringResource(Res.string.container_lock),
                        tint = Notee.colors.icon,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = onNewEntry,
                    colors = ButtonDefaults.buttonColors(containerColor = Notee.colors.accent, contentColor = Notee.colors.onAccent),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Icon(ActionbarIconPack.Plus, contentDescription = null, tint = Notee.colors.onAccent, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(Res.string.keychain_new_entry),
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.onAccent),
                        maxLines = 1,
                    )
                }
            }

            HorizontalDivider(color = Notee.colors.dividerSoft)

            // Responsive split (wide) vs single pane (narrow)
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val isWide = maxWidth >= 660.dp
                var narrowShowDetail by remember(activeRecord?.noteId, isEditing) {
                    mutableStateOf(isEditing || activeRecord != null)
                }

                if (isWide) {
                    Row(Modifier.fillMaxSize()) {
                        KeychainEntryListColumn(
                            records = records,
                            allRecordsCount = allRecordsCount,
                            activeNoteId = activeRecord?.noteId,
                            searchQuery = searchQuery,
                            onSearchQueryChange = onSearchQueryChange,
                            kindFilter = kindFilter,
                            onKindFilterChange = onKindFilterChange,
                            onSelectRecord = onSelectRecord,
                            modifier = Modifier.width(270.dp).fillMaxHeight(),
                        )
                        VerticalDivider(color = Notee.colors.dividerSoft)
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            DetailOrEditorArea(
                                isEditing = isEditing,
                                initialEntry = editingInitialEntry,
                                initialGeneratorOpen = initialGeneratorOpen,
                                activeRecord = activeRecord,
                                onStartEdit = onStartEdit,
                                onSaveEdit = onSaveEdit,
                                onCancelEdit = onCancelEdit,
                                onDeleteRecord = onDeleteRecord,
                                onCopyPublic = onCopyPublic,
                                onCopySecret = onCopySecret,
                                onAutoTypeCredentials = onAutoTypeCredentials,
                                onAutoTypeText = onAutoTypeText,
                                fixedEpochSeconds = fixedEpochSeconds,
                            )
                        }
                    }
                } else {
                    if (isEditing || (narrowShowDetail && activeRecord != null)) {
                        Column(Modifier.fillMaxSize()) {
                            if (!isEditing) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { narrowShowDetail = false }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(ActionbarIconPack.ArrowLeft, contentDescription = null, tint = Notee.colors.accent, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = container.name,
                                        style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                                    )
                                }
                                HorizontalDivider(color = Notee.colors.dividerSoft)
                            }
                            DetailOrEditorArea(
                                isEditing = isEditing,
                                initialEntry = editingInitialEntry,
                                initialGeneratorOpen = initialGeneratorOpen,
                                activeRecord = activeRecord,
                                onStartEdit = onStartEdit,
                                onSaveEdit = onSaveEdit,
                                onCancelEdit = onCancelEdit,
                                onDeleteRecord = onDeleteRecord,
                                onCopyPublic = onCopyPublic,
                                onCopySecret = onCopySecret,
                                onAutoTypeCredentials = onAutoTypeCredentials,
                                onAutoTypeText = onAutoTypeText,
                                fixedEpochSeconds = fixedEpochSeconds,
                            )
                        }
                    } else {
                        KeychainEntryListColumn(
                            records = records,
                            allRecordsCount = allRecordsCount,
                            activeNoteId = activeRecord?.noteId,
                            searchQuery = searchQuery,
                            onSearchQueryChange = onSearchQueryChange,
                            kindFilter = kindFilter,
                            onKindFilterChange = onKindFilterChange,
                            onSelectRecord = { rec ->
                                onSelectRecord(rec)
                                narrowShowDetail = true
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        SecureClipboardBanner(
            status = clipboardStatus,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
        )
    }
}

@Composable
private fun DetailOrEditorArea(
    isEditing: Boolean,
    initialEntry: KeychainEntry,
    initialGeneratorOpen: Boolean,
    activeRecord: KeychainRecord?,
    onStartEdit: (KeychainRecord) -> Unit,
    onSaveEdit: (KeychainEntry) -> Unit,
    onCancelEdit: () -> Unit,
    onDeleteRecord: (KeychainRecord) -> Unit,
    onCopyPublic: (String, String) -> Unit,
    onCopySecret: (String, String) -> Unit,
    onAutoTypeCredentials: ((String, String) -> Unit)?,
    onAutoTypeText: ((String) -> Unit)?,
    fixedEpochSeconds: Long?,
) {
    when {
        isEditing -> KeychainEntryEditor(
            initialEntry = initialEntry,
            initialGeneratorOpen = initialGeneratorOpen,
            onSave = onSaveEdit,
            onCancel = onCancelEdit,
        )
        activeRecord != null -> KeychainEntryView(
            record = activeRecord,
            onEdit = { onStartEdit(activeRecord) },
            onDelete = { onDeleteRecord(activeRecord) },
            onCopyPublic = onCopyPublic,
            onCopySecret = onCopySecret,
            onAutoTypeCredentials = onAutoTypeCredentials,
            onAutoTypeText = onAutoTypeText,
            fixedEpochSeconds = fixedEpochSeconds,
        )
        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(Res.string.keychain_select_entry_hint),
                style = NoteeStyle().copy(fontSize = 14.sp, color = Notee.colors.textMuted),
            )
        }
    }
}

@Composable
private fun KeychainEntryListColumn(
    records: List<KeychainRecord>,
    allRecordsCount: Int,
    activeNoteId: Long?,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    kindFilter: KeychainEntryKind?,
    onKindFilterChange: (KeychainEntryKind?) -> Unit,
    onSelectRecord: (KeychainRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(Notee.colors.windowBg.copy(alpha = 0.5f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    text = stringResource(Res.string.keychain_search_placeholder),
                    style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
                )
            },
            singleLine = true,
            textStyle = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Notee.colors.accent,
                unfocusedBorderColor = Notee.colors.borderSoft,
            ),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FilterChipPill(
                label = stringResource(Res.string.keychain_filter_all),
                selected = kindFilter == null,
                onClick = { onKindFilterChange(null) },
            )
            FilterChipPill(
                label = stringResource(Res.string.keychain_kind_login),
                selected = kindFilter == KeychainEntryKind.LOGIN,
                onClick = { onKindFilterChange(KeychainEntryKind.LOGIN) },
            )
            FilterChipPill(
                label = stringResource(Res.string.keychain_kind_card),
                selected = kindFilter == KeychainEntryKind.CARD,
                onClick = { onKindFilterChange(KeychainEntryKind.CARD) },
            )
            FilterChipPill(
                label = stringResource(Res.string.keychain_kind_secret),
                selected = kindFilter == KeychainEntryKind.SECURE_NOTE,
                onClick = { onKindFilterChange(KeychainEntryKind.SECURE_NOTE) },
            )
        }

        if (records.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(Res.string.keychain_empty_entries),
                    style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(records, key = { it.noteId }) { rec ->
                    val isSelected = rec.noteId == activeNoteId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) Notee.colors.selectedBg else Color.Transparent)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) Notee.colors.accent.copy(alpha = 0.45f) else Color.Transparent,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .clickable { onSelectRecord(rec) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = entryKindIcon(rec.entry.kind),
                            contentDescription = null,
                            tint = if (isSelected) Notee.colors.accent else Notee.colors.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rec.entry.title,
                                style = NoteeStyle().copy(
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = Notee.colors.text,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val sub = when (rec.entry.kind) {
                                KeychainEntryKind.LOGIN -> rec.entry.username.ifBlank { rec.entry.urls.firstOrNull().orEmpty() }
                                KeychainEntryKind.CARD -> rec.entry.cardholderName.ifBlank { "•••• ${rec.entry.cardNumber.takeLast(4)}" }
                                KeychainEntryKind.SECURE_NOTE -> rec.entry.secretCategory
                            }
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (rec.entry.totpSecret.isNotBlank()) {
                            Icon(
                                imageVector = KeychainIcons.TotpTimer,
                                contentDescription = null,
                                tint = Notee.colors.accent,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = NoteeStyle().copy(
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Notee.colors.onAccent else Notee.colors.textMuted,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Notee.colors.accent else Notee.colors.insetBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun KeychainLockedPane(
    container: ContainerEntity,
    onUnlock: () -> Unit,
    onOpenDrawer: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(if (platformIsDesktop()) CornerShapeInSize else 0.dp))
            .background(Notee.colors.cardBg),
        contentAlignment = Alignment.Center,
    ) {
        if (onOpenDrawer != null && !platformIsDesktop()) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
            ) {
                Icon(ActionbarIconPack.Menu2, contentDescription = null, tint = Notee.colors.icon)
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            Icon(
                imageVector = KeychainIcons.ShieldKey,
                contentDescription = null,
                tint = containerSwatchOf(container.color),
                modifier = Modifier.size(44.dp),
            )
            Text(
                text = stringResource(Res.string.keychain_locked_title, container.name),
                style = NoteeStyle().copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
            )
            Text(
                text = stringResource(Res.string.keychain_locked_subtitle),
                style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
            )
            Button(
                onClick = onUnlock,
                colors = ButtonDefaults.buttonColors(containerColor = Notee.colors.accent, contentColor = Notee.colors.onAccent),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(
                    text = stringResource(Res.string.container_unlock),
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.onAccent),
                )
            }
        }
    }
}
