package com.melanoxy.noteelus.feature.editor.items.localai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melanoxy.noteelus.core.designsystem.icons.LocalAutoOrganizeIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalCleanOcrIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalExtractTasksIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalMeetingNotesIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalRewriteClearIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalRewriteConciseIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalRewriteFormalIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalSpellCheckIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalSummarizeIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalTranslateIcon
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.local_ai_apply_bilingual
import com.melanoxy.noteelus.core.resources.local_ai_apply_insert_below
import com.melanoxy.noteelus.core.resources.local_ai_apply_insert_top
import com.melanoxy.noteelus.core.resources.local_ai_apply_replace
import com.melanoxy.noteelus.core.resources.local_ai_auto_org_apply
import com.melanoxy.noteelus.core.resources.local_ai_auto_org_suggested_title
import com.melanoxy.noteelus.core.resources.local_ai_auto_org_summary
import com.melanoxy.noteelus.core.resources.local_ai_auto_org_tags
import com.melanoxy.noteelus.core.resources.local_ai_auto_org_title
import com.melanoxy.noteelus.core.resources.local_ai_clean_ocr
import com.melanoxy.noteelus.core.resources.local_ai_copy_action
import com.melanoxy.noteelus.core.resources.local_ai_create_copy_note
import com.melanoxy.noteelus.core.resources.local_ai_detected_lang
import com.melanoxy.noteelus.core.resources.local_ai_extract_tasks_add
import com.melanoxy.noteelus.core.resources.local_ai_extract_tasks_empty
import com.melanoxy.noteelus.core.resources.local_ai_extract_tasks_title
import com.melanoxy.noteelus.core.resources.local_ai_fix_spelling
import com.melanoxy.noteelus.core.resources.local_ai_generating
import com.melanoxy.noteelus.core.resources.local_ai_rewrite_clear
import com.melanoxy.noteelus.core.resources.local_ai_rewrite_concise
import com.melanoxy.noteelus.core.resources.local_ai_rewrite_formal
import com.melanoxy.noteelus.core.resources.local_ai_stop_action
import com.melanoxy.noteelus.core.resources.local_ai_structure_meeting
import com.melanoxy.noteelus.core.resources.local_ai_summarize_note
import com.melanoxy.noteelus.core.resources.local_ai_translate_action
import com.melanoxy.noteelus.core.resources.local_ai_translate_note
import com.melanoxy.noteelus.core.resources.local_ai_translate_selection
import com.melanoxy.noteelus.core.resources.local_ai_translating_block
import com.melanoxy.noteelus.core.resources.settings_close
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.localai.AutoOrgSuggestion
import com.melanoxy.noteelus.data.localai.ExtractedAgendaTask
import com.melanoxy.noteelus.data.localai.LOCAL_AI_LANGUAGES
import com.melanoxy.noteelus.data.localai.LOCAL_AI_TARGET_LANGUAGES
import com.melanoxy.noteelus.data.localai.LocalAiBridge
import com.melanoxy.noteelus.data.localai.LocalAiRequestOptions
import com.melanoxy.noteelus.data.localai.NoteeBlockTranslationProgress
import com.melanoxy.noteelus.data.localai.WritingAssistAction
import com.melanoxy.noteelus.data.localai.detectLanguageHeuristic
import com.melanoxy.noteelus.data.localai.localAiLanguageName
import com.melanoxy.noteelus.feature.shell.localai.LocalAiSetupBanner
import com.melanoxy.noteelus.feature.shell.localai.LocalLanguageSelector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Dialog to translate the current selection or paragraph in the editor:
 * Quick Popover view, Replace in place, Insert below in bilingual mode, or Copy.
 */
@Composable
fun EditorTranslateSelectionDialog(
    sourceText: String,
    isReadOnly: Boolean,
    isSealedContext: Boolean,
    onReplace: (String) -> Unit,
    onInsertBilingual: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val status by LocalAiBridge.statusFlow.collectAsState()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val detected = remember(sourceText) { detectLanguageHeuristic(sourceText) }
    var sourceLang by remember { mutableStateOf("auto") }
    var targetLang by remember(detected) { mutableStateOf(if (detected == "fr") "en" else "fr") }
    var translated by remember { mutableStateOf("") }
    var isStreaming by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    fun runTranslate(tgt: String = targetLang) {
        if (!status.isLlmReady || sourceText.isBlank()) return
        activeJob?.cancel()
        translated = ""
        errorMsg = null
        isStreaming = true
        activeJob = scope.launch {
            try {
                LocalAiBridge.service.translateStream(
                    text = sourceText,
                    sourceLang = if (sourceLang == "auto") detected else sourceLang,
                    targetLang = tgt,
                    preserveMarkdown = true,
                    options = LocalAiRequestOptions(
                        isSealedContext = isSealedContext,
                        maxNewTokens = (sourceText.length / 2 + 160).coerceIn(192, 768),
                    ),
                ).collect { chunk -> translated += chunk }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                errorMsg = t.message ?: "Translation failed"
            } finally {
                isStreaming = false
            }
        }
    }

    LaunchedEffect(status.isLlmReady) {
        if (status.isLlmReady && translated.isEmpty() && !isStreaming) {
            runTranslate()
        }
    }
    DisposableEffect(Unit) { onDispose { activeJob?.cancel() } }

    LocalAiModalFrame(
        icon = LocalTranslateIcon,
        title = stringResource(Res.string.local_ai_translate_selection),
        onDismiss = onDismiss,
    ) {
        LocalAiSetupBanner(status = status)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LocalLanguageSelector(
                selectedCode = sourceLang,
                options = LOCAL_AI_LANGUAGES,
                onSelect = { sourceLang = it },
            )
            if (sourceLang == "auto") {
                Text(
                    text = stringResource(Res.string.local_ai_detected_lang, localAiLanguageName(detected)),
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.accent),
                )
            }
            Text("→", style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted))
            LocalLanguageSelector(
                selectedCode = targetLang,
                options = LOCAL_AI_TARGET_LANGUAGES,
                onSelect = {
                    targetLang = it
                    runTranslate(it)
                },
            )
            Spacer(Modifier.weight(1f))
            if (isStreaming) {
                OutlinedButton(
                    onClick = { activeJob?.cancel(); isStreaming = false },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(stringResource(Res.string.local_ai_stop_action), style = NoteeStyle().copy(fontSize = 12.sp))
                }
            } else {
                OutlinedButton(
                    onClick = { runTranslate() },
                    enabled = status.isLlmReady,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(stringResource(Res.string.local_ai_translate_action), style = NoteeStyle().copy(fontSize = 12.sp))
                }
            }
        }

        // Source excerpt
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = Notee.colors.insetBg,
            border = BorderStroke(1.dp, Notee.colors.dividerSoft),
        ) {
            Text(
                text = sourceText.trim(),
                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted, lineHeight = 17.sp),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(10.dp),
            )
        }

        // Streaming result
        StreamingOutputBox(
            text = translated,
            isStreaming = isStreaming,
            errorMsg = errorMsg,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            OutlinedButton(
                onClick = {
                    if (translated.isNotBlank()) clipboard.setText(AnnotatedString(translated.trim()))
                },
                enabled = translated.isNotBlank(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(stringResource(Res.string.local_ai_copy_action), style = NoteeStyle().copy(fontSize = 12.sp))
            }
            if (!isReadOnly) {
                OutlinedButton(
                    onClick = {
                        onInsertBilingual(translated.trim())
                        onDismiss()
                    },
                    enabled = translated.isNotBlank() && !isStreaming,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(stringResource(Res.string.local_ai_apply_bilingual), style = NoteeStyle().copy(fontSize = 12.sp))
                }
                Button(
                    onClick = {
                        onReplace(translated.trim())
                        onDismiss()
                    },
                    enabled = translated.isNotBlank() && !isStreaming,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Notee.colors.accent,
                        contentColor = Notee.colors.onAccent,
                    ),
                ) {
                    Text(
                        text = stringResource(Res.string.local_ai_apply_replace),
                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.onAccent, fontWeight = FontWeight.Medium),
                    )
                }
            }
        }
    }
}

/**
 * Dialog to translate an entire `.notee` note block-by-block while preserving code blocks,
 * tables, directives, checkboxes, headings, quotes, attachments, and containers.
 */
@Composable
fun EditorTranslateNoteDialog(
    noteTitle: String,
    noteSource: String,
    isReadOnly: Boolean,
    isSealedContext: Boolean,
    onReplaceNote: (String) -> Unit,
    onCreateCopyNote: (title: String, body: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val status by LocalAiBridge.statusFlow.collectAsState()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val detected = remember(noteSource) { detectLanguageHeuristic(noteSource.take(600)) }
    var targetLang by remember(detected) { mutableStateOf(if (detected == "fr") "en" else "fr") }
    var bilingual by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<NoteeBlockTranslationProgress?>(null) }
    var resultSource by remember { mutableStateOf("") }
    var isRunning by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    fun startBlockTranslation() {
        if (!status.isLlmReady || noteSource.isBlank()) return
        activeJob?.cancel()
        isRunning = true
        resultSource = ""
        errorMsg = null
        progress = null
        activeJob = scope.launch {
            try {
                val res = LocalAiBridge.service.translateNoteeDocument(
                    source = noteSource,
                    sourceLang = detected,
                    targetLang = targetLang,
                    bilingual = bilingual,
                    options = LocalAiRequestOptions(isSealedContext = isSealedContext, maxNewTokens = 384),
                    onProgress = { p -> progress = p },
                )
                res.onSuccess { resultSource = it }.onFailure { errorMsg = it.message }
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                isRunning = false
            }
        }
    }

    DisposableEffect(Unit) { onDispose { activeJob?.cancel() } }

    LocalAiModalFrame(
        icon = LocalTranslateIcon,
        title = stringResource(Res.string.local_ai_translate_note),
        onDismiss = onDismiss,
    ) {
        LocalAiSetupBanner(status = status)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.local_ai_detected_lang, localAiLanguageName(detected)),
                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
            )
            Text("→", style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted))
            LocalLanguageSelector(
                selectedCode = targetLang,
                options = LOCAL_AI_TARGET_LANGUAGES,
                onSelect = { targetLang = it },
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = !isRunning) { bilingual = !bilingual }
                    .padding(horizontal = 4.dp),
            ) {
                Checkbox(checked = bilingual, onCheckedChange = { if (!isRunning) bilingual = it })
                Text(
                    text = stringResource(Res.string.local_ai_apply_bilingual),
                    style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textDefault),
                )
            }
            Spacer(Modifier.weight(1f))
            if (isRunning) {
                OutlinedButton(
                    onClick = { activeJob?.cancel(); isRunning = false },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(stringResource(Res.string.local_ai_stop_action), style = NoteeStyle().copy(fontSize = 12.sp))
                }
            } else {
                Button(
                    onClick = { startBlockTranslation() },
                    enabled = status.isLlmReady,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Notee.colors.accent,
                        contentColor = Notee.colors.onAccent,
                    ),
                ) {
                    Text(
                        text = stringResource(Res.string.local_ai_translate_action),
                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.onAccent, fontWeight = FontWeight.Medium),
                    )
                }
            }
        }

        progress?.let { p ->
            if (p.totalBlocks > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(Res.string.local_ai_translating_block, p.completedBlocks, p.totalBlocks),
                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.accent),
                    )
                    LinearProgressIndicator(
                        progress = { (p.completedBlocks.toFloat() / p.totalBlocks.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = Notee.colors.accent,
                        trackColor = Notee.colors.dividerSoft,
                    )
                }
            }
        }

        StreamingOutputBox(
            text = resultSource,
            isStreaming = isRunning,
            errorMsg = errorMsg,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            OutlinedButton(
                onClick = { if (resultSource.isNotBlank()) clipboard.setText(AnnotatedString(resultSource)) },
                enabled = resultSource.isNotBlank(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(stringResource(Res.string.local_ai_copy_action), style = NoteeStyle().copy(fontSize = 12.sp))
            }
            OutlinedButton(
                onClick = {
                    val tgtName = localAiLanguageName(targetLang)
                    val copyTitle = "${noteTitle.ifBlank { "Note" }} ($tgtName)"
                    onCreateCopyNote(copyTitle, resultSource)
                    onDismiss()
                },
                enabled = resultSource.isNotBlank() && !isRunning,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(stringResource(Res.string.local_ai_create_copy_note), style = NoteeStyle().copy(fontSize = 12.sp))
            }
            if (!isReadOnly) {
                Button(
                    onClick = {
                        onReplaceNote(resultSource)
                        onDismiss()
                    },
                    enabled = resultSource.isNotBlank() && !isRunning,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Notee.colors.accent,
                        contentColor = Notee.colors.onAccent,
                    ),
                ) {
                    Text(
                        text = stringResource(Res.string.local_ai_apply_replace),
                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.onAccent, fontWeight = FontWeight.Medium),
                    )
                }
            }
        }
    }
}

/**
 * Streaming Writing & Productivity Assistant dialog (Fix spelling/grammar, Concise, Clear, Formal,
 * Clean OCR/pasted text, Summarize key points, Structure meeting minutes).
 */
@Composable
fun EditorWritingAssistDialog(
    initialAction: WritingAssistAction,
    sourceText: String,
    isReadOnly: Boolean,
    isSealedContext: Boolean,
    onReplace: (String) -> Unit,
    onInsertTop: (String) -> Unit,
    onInsertBelow: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val status by LocalAiBridge.statusFlow.collectAsState()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var currentAction by remember(initialAction) { mutableStateOf(initialAction) }
    var output by remember { mutableStateOf("") }
    var isStreaming by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    fun runAction(act: WritingAssistAction) {
        currentAction = act
        if (!status.isLlmReady || sourceText.isBlank()) return
        activeJob?.cancel()
        output = ""
        errorMsg = null
        isStreaming = true
        activeJob = scope.launch {
            try {
                LocalAiBridge.service.writingAssistStream(
                    text = sourceText,
                    action = act,
                    options = LocalAiRequestOptions(
                        isSealedContext = isSealedContext,
                        maxNewTokens = (sourceText.length / 2 + 256).coerceIn(256, 896),
                    ),
                ).collect { chunk -> output += chunk }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                errorMsg = t.message ?: "Generation failed"
            } finally {
                isStreaming = false
            }
        }
    }

    LaunchedEffect(status.isLlmReady) {
        if (status.isLlmReady && output.isEmpty() && !isStreaming) {
            runAction(currentAction)
        }
    }
    DisposableEffect(Unit) { onDispose { activeJob?.cancel() } }

    LocalAiModalFrame(
        icon = writingActionIcon(currentAction),
        title = stringResource(writingActionLabelRes(currentAction)),
        onDismiss = onDismiss,
    ) {
        LocalAiSetupBanner(status = status)

        // Action switcher strip
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            WritingAssistAction.entries.forEach { act ->
                val active = act == currentAction
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Tab) { runAction(act) },
                    shape = RoundedCornerShape(7.dp),
                    color = if (active) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.insetBg,
                    border = BorderStroke(1.dp, if (active) Notee.colors.accent.copy(alpha = 0.6f) else Notee.colors.dividerSoft),
                ) {
                    Text(
                        text = stringResource(writingActionLabelRes(act)),
                        style = NoteeStyle().copy(
                            fontSize = 11.5.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) Notee.colors.accent else Notee.colors.textDefault,
                        ),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
            }
        }

        StreamingOutputBox(
            text = output,
            isStreaming = isStreaming,
            errorMsg = errorMsg,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            if (isStreaming) {
                OutlinedButton(
                    onClick = { activeJob?.cancel(); isStreaming = false },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(stringResource(Res.string.local_ai_stop_action), style = NoteeStyle().copy(fontSize = 12.sp))
                }
            }
            OutlinedButton(
                onClick = { if (output.isNotBlank()) clipboard.setText(AnnotatedString(output.trim())) },
                enabled = output.isNotBlank(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(stringResource(Res.string.local_ai_copy_action), style = NoteeStyle().copy(fontSize = 12.sp))
            }
            if (!isReadOnly) {
                if (currentAction == WritingAssistAction.SUMMARIZE_KEY_POINTS) {
                    OutlinedButton(
                        onClick = { onInsertTop(output.trim()); onDismiss() },
                        enabled = output.isNotBlank() && !isStreaming,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(stringResource(Res.string.local_ai_apply_insert_top), style = NoteeStyle().copy(fontSize = 12.sp))
                    }
                } else {
                    OutlinedButton(
                        onClick = { onInsertBelow(output.trim()); onDismiss() },
                        enabled = output.isNotBlank() && !isStreaming,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(stringResource(Res.string.local_ai_apply_insert_below), style = NoteeStyle().copy(fontSize = 12.sp))
                    }
                }
                Button(
                    onClick = { onReplace(output.trim()); onDismiss() },
                    enabled = output.isNotBlank() && !isStreaming,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Notee.colors.accent,
                        contentColor = Notee.colors.onAccent,
                    ),
                ) {
                    Text(
                        text = stringResource(Res.string.local_ai_apply_replace),
                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.onAccent, fontWeight = FontWeight.Medium),
                    )
                }
            }
        }
    }
}

/**
 * Extracts actionable tasks from the open note and lets the user add selected items directly
 * into the Noteelus Agenda (linked back to the source note).
 */
@Composable
fun EditorExtractTasksDialog(
    noteTitle: String,
    noteText: String,
    isSealedContext: Boolean,
    onAddTasksToAgenda: (List<ExtractedAgendaTask>) -> Unit,
    onDismiss: () -> Unit,
) {
    val status by LocalAiBridge.statusFlow.collectAsState()
    val tasks = remember { mutableStateListOf<ExtractedAgendaTask>() }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(status.isLlmReady) {
        if (!status.isLlmReady || noteText.isBlank()) return@LaunchedEffect
        isLoading = true
        errorMsg = null
        val res = LocalAiBridge.service.extractTasks(
            noteTitle = noteTitle,
            noteText = noteText,
            todayIso = AgendaDate.today().toIso(),
            options = LocalAiRequestOptions(isSealedContext = isSealedContext, maxNewTokens = 448),
        )
        res.onSuccess { list ->
            tasks.clear()
            tasks.addAll(list)
        }.onFailure { err ->
            errorMsg = err.message ?: "Task extraction failed"
        }
        isLoading = false
    }

    val selectedCount = tasks.count { it.selected && it.title.isNotBlank() }

    LocalAiModalFrame(
        icon = LocalExtractTasksIcon,
        title = stringResource(Res.string.local_ai_extract_tasks_title),
        onDismiss = onDismiss,
    ) {
        LocalAiSetupBanner(status = status)

        when {
            isLoading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(vertical = 16.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Notee.colors.accent)
                Text(stringResource(Res.string.local_ai_generating), style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted))
            }
            errorMsg != null -> Text(errorMsg.orEmpty(), style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.error))
            tasks.isEmpty() && status.isLlmReady -> Text(
                text = stringResource(Res.string.local_ai_extract_tasks_empty),
                style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
                modifier = Modifier.padding(vertical = 12.dp),
            )
            else -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tasks.forEachIndexed { idx, task ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = Notee.colors.insetBg,
                        border = BorderStroke(1.dp, Notee.colors.dividerSoft),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(
                                checked = task.selected,
                                onCheckedChange = { checked -> tasks[idx] = task.copy(selected = checked) },
                            )
                            BasicTextField(
                                value = task.title,
                                onValueChange = { next -> tasks[idx] = task.copy(title = next) },
                                textStyle = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textDefault),
                                cursorBrush = SolidColor(Notee.colors.accent),
                                modifier = Modifier.weight(1f),
                            )
                            if (!task.dueDateIso.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = Notee.colors.cardBg,
                                    border = BorderStroke(1.dp, Notee.colors.dividerSoft),
                                ) {
                                    Text(
                                        text = task.dueDateIso.orEmpty(),
                                        style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.accent),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Button(
                onClick = {
                    val chosen = tasks.filter { it.selected && it.title.isNotBlank() }
                    if (chosen.isNotEmpty()) {
                        onAddTasksToAgenda(chosen)
                        onDismiss()
                    }
                },
                enabled = selectedCount > 0 && !isLoading,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 7.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Notee.colors.accent,
                    contentColor = Notee.colors.onAccent,
                ),
            ) {
                Text(
                    text = stringResource(Res.string.local_ai_extract_tasks_add, selectedCount),
                    style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.onAccent, fontWeight = FontWeight.Medium),
                )
            }
        }
    }
}

/**
 * Auto-organizes a note by suggesting a concise Title, short Summary, and #tags locally.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorAutoOrganizeDialog(
    currentTitle: String,
    noteText: String,
    isReadOnly: Boolean,
    isSealedContext: Boolean,
    onApply: (newTitle: String?, summaryToPrepend: String?, tags: List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val status by LocalAiBridge.statusFlow.collectAsState()
    var suggestion by remember { mutableStateOf(AutoOrgSuggestion()) }
    var applyTitle by remember { mutableStateOf(true) }
    var applySummary by remember { mutableStateOf(true) }
    var applyTags by remember { mutableStateOf(true) }
    var editableTitle by remember { mutableStateOf("") }
    var editableSummary by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(status.isLlmReady) {
        if (!status.isLlmReady || noteText.isBlank()) return@LaunchedEffect
        isLoading = true
        errorMsg = null
        val res = LocalAiBridge.service.suggestOrganization(
            text = noteText,
            currentTitle = currentTitle,
            options = LocalAiRequestOptions(isSealedContext = isSealedContext, maxNewTokens = 256),
        )
        res.onSuccess { sug ->
            suggestion = sug
            editableTitle = sug.title
            editableSummary = sug.summary
        }.onFailure { err ->
            errorMsg = err.message ?: "Auto-organize failed"
        }
        isLoading = false
    }

    LocalAiModalFrame(
        icon = LocalAutoOrganizeIcon,
        title = stringResource(Res.string.local_ai_auto_org_title),
        onDismiss = onDismiss,
    ) {
        LocalAiSetupBanner(status = status)

        when {
            isLoading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(vertical = 16.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Notee.colors.accent)
                Text(stringResource(Res.string.local_ai_generating), style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted))
            }
            errorMsg != null -> Text(errorMsg.orEmpty(), style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.error))
            !suggestion.isEmpty -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (editableTitle.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = applyTitle, onCheckedChange = { applyTitle = it })
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = stringResource(Res.string.local_ai_auto_org_suggested_title),
                                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                            )
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(7.dp),
                                color = Notee.colors.insetBg,
                                border = BorderStroke(1.dp, Notee.colors.dividerSoft),
                            ) {
                                BasicTextField(
                                    value = editableTitle,
                                    onValueChange = { editableTitle = it },
                                    textStyle = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textDefault),
                                    cursorBrush = SolidColor(Notee.colors.accent),
                                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                                )
                            }
                        }
                    }
                }
                if (editableSummary.isNotBlank()) {
                    Row(verticalAlignment = Alignment.Top) {
                        Checkbox(checked = applySummary, onCheckedChange = { applySummary = it })
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = stringResource(Res.string.local_ai_auto_org_summary),
                                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                            )
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(7.dp),
                                color = Notee.colors.insetBg,
                                border = BorderStroke(1.dp, Notee.colors.dividerSoft),
                            ) {
                                BasicTextField(
                                    value = editableSummary,
                                    onValueChange = { editableSummary = it },
                                    textStyle = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.textDefault, lineHeight = 18.sp),
                                    cursorBrush = SolidColor(Notee.colors.accent),
                                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                                )
                            }
                        }
                    }
                }
                if (suggestion.tags.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.Top) {
                        Checkbox(checked = applyTags, onCheckedChange = { applyTags = it })
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = stringResource(Res.string.local_ai_auto_org_tags),
                                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                suggestion.tags.forEach { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Notee.colors.accent.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, Notee.colors.accent.copy(alpha = 0.35f)),
                                    ) {
                                        Text(
                                            text = "#$tag",
                                            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.accent, fontWeight = FontWeight.Medium),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!isReadOnly) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(
                    onClick = {
                        onApply(
                            editableTitle.trim().takeIf { applyTitle && it.isNotEmpty() },
                            editableSummary.trim().takeIf { applySummary && it.isNotEmpty() },
                            if (applyTags) suggestion.tags else emptyList(),
                        )
                        onDismiss()
                    },
                    enabled = !isLoading && !suggestion.isEmpty && (applyTitle || applySummary || applyTags),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 7.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Notee.colors.accent,
                        contentColor = Notee.colors.onAccent,
                    ),
                ) {
                    Text(
                        text = stringResource(Res.string.local_ai_auto_org_apply),
                        style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.onAccent, fontWeight = FontWeight.Medium),
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalAiModalFrame(
    icon: ImageVector,
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Card(
            modifier = Modifier
                .widthIn(min = 340.dp, max = 680.dp)
                .fillMaxWidth(0.9f),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Notee.colors.dialogBg),
            border = BorderStroke(1.dp, Notee.colors.cardBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Notee.colors.accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = Notee.colors.accent,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Text(
                        text = title,
                        style = NoteeStyle().copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textDefault),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button, onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = NoteeIconPack.X,
                            contentDescription = stringResource(Res.string.settings_close),
                            tint = Notee.colors.icon,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                HorizontalDivider(color = Notee.colors.dividerSoft)
                content()
            }
        }
    }
}

@Composable
private fun StreamingOutputBox(
    text: String,
    isStreaming: Boolean,
    errorMsg: String?,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 110.dp, max = 280.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(Notee.colors.cardBg)
            .border(1.dp, Notee.colors.dividerSoft, RoundedCornerShape(9.dp))
            .padding(12.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        when {
            errorMsg != null -> Text(
                text = errorMsg,
                style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.error),
            )
            text.isEmpty() && isStreaming -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Notee.colors.accent)
                Text(
                    text = stringResource(Res.string.local_ai_generating),
                    style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
                )
            }
            else -> SelectionContainer {
                Text(
                    text = text,
                    style = NoteeStyle().copy(fontSize = 13.sp, lineHeight = 19.sp, color = Notee.colors.textDefault),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

fun writingActionLabelRes(action: WritingAssistAction): StringResource = when (action) {
    WritingAssistAction.FIX_SPELLING_GRAMMAR -> Res.string.local_ai_fix_spelling
    WritingAssistAction.REWRITE_CONCISE -> Res.string.local_ai_rewrite_concise
    WritingAssistAction.REWRITE_CLEAR -> Res.string.local_ai_rewrite_clear
    WritingAssistAction.REWRITE_FORMAL -> Res.string.local_ai_rewrite_formal
    WritingAssistAction.CLEAN_OCR -> Res.string.local_ai_clean_ocr
    WritingAssistAction.SUMMARIZE_KEY_POINTS -> Res.string.local_ai_summarize_note
    WritingAssistAction.STRUCTURE_MEETING_NOTES -> Res.string.local_ai_structure_meeting
}

private fun writingActionIcon(action: WritingAssistAction): ImageVector = when (action) {
    WritingAssistAction.FIX_SPELLING_GRAMMAR -> LocalSpellCheckIcon
    WritingAssistAction.REWRITE_CONCISE -> LocalRewriteConciseIcon
    WritingAssistAction.REWRITE_CLEAR -> LocalRewriteClearIcon
    WritingAssistAction.REWRITE_FORMAL -> LocalRewriteFormalIcon
    WritingAssistAction.CLEAN_OCR -> LocalCleanOcrIcon
    WritingAssistAction.SUMMARIZE_KEY_POINTS -> LocalSummarizeIcon
    WritingAssistAction.STRUCTURE_MEETING_NOTES -> LocalMeetingNotesIcon
}
