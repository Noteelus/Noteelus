package com.melanoxy.noteelus.feature.shell.localai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.LocalAiSparklesIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalTranslateIcon
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.SwapLanguagesIcon
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.TextScan
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.filekit.core.PickerMode
import com.melanoxy.noteelus.core.filekit.core.PickerType
import com.melanoxy.noteelus.core.filekit.rememberFilePickerLauncher
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.image_text_none
import com.melanoxy.noteelus.core.resources.local_ai_copy_action
import com.melanoxy.noteelus.core.resources.local_ai_desktop_only
import com.melanoxy.noteelus.core.resources.local_ai_detected_lang
import com.melanoxy.noteelus.core.resources.local_ai_generating
import com.melanoxy.noteelus.core.resources.local_ai_ocr_image
import com.melanoxy.noteelus.core.resources.local_ai_paste_clipboard
import com.melanoxy.noteelus.core.resources.local_ai_save_as_note
import com.melanoxy.noteelus.core.resources.local_ai_saved_as_note
import com.melanoxy.noteelus.core.resources.local_ai_setup_download
import com.melanoxy.noteelus.core.resources.local_ai_setup_downloading
import com.melanoxy.noteelus.core.resources.local_ai_setup_needed
import com.melanoxy.noteelus.core.resources.local_ai_source_label
import com.melanoxy.noteelus.core.resources.local_ai_source_placeholder
import com.melanoxy.noteelus.core.resources.local_ai_stop_action
import com.melanoxy.noteelus.core.resources.local_ai_swap_languages
import com.melanoxy.noteelus.core.resources.local_ai_target_label
import com.melanoxy.noteelus.core.resources.local_ai_translate_action
import com.melanoxy.noteelus.core.resources.local_ai_translator_subtitle
import com.melanoxy.noteelus.core.resources.local_ai_translator_title
import com.melanoxy.noteelus.core.resources.settings_close
import com.melanoxy.noteelus.data.localai.LOCAL_AI_LANGUAGES
import com.melanoxy.noteelus.data.localai.LOCAL_AI_TARGET_LANGUAGES
import com.melanoxy.noteelus.data.localai.LocalAiBridge
import com.melanoxy.noteelus.data.localai.LocalAiLanguage
import com.melanoxy.noteelus.data.localai.LocalAiRequestOptions
import com.melanoxy.noteelus.data.localai.LocalAiStatus
import com.melanoxy.noteelus.data.localai.detectLanguageHeuristic
import com.melanoxy.noteelus.data.localai.localAiLanguageName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * Reusable setup banner displayed whenever Qwen3-1.7B / LaMa packs are not installed yet.
 */
@Composable
fun LocalAiSetupBanner(
    status: LocalAiStatus,
    modifier: Modifier = Modifier,
    requireLama: Boolean = false,
) {
    val isReady = if (requireLama) status.isLamaReady else status.isLlmReady
    if (isReady) return

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(CornerShapeInSize),
        color = Notee.colors.insetBg,
        border = BorderStroke(1.dp, Notee.colors.dividerSoft),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = LocalAiSparklesIcon,
                    contentDescription = null,
                    tint = Notee.colors.accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (!status.isDesktopSupported) {
                        stringResource(Res.string.local_ai_desktop_only)
                    } else if (status.isBaseBundleDownloading) {
                        stringResource(
                            Res.string.local_ai_setup_downloading,
                            (status.downloadProgress * 100f).roundToInt().coerceIn(0, 100),
                        )
                    } else {
                        stringResource(Res.string.local_ai_setup_needed)
                    },
                    style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.textDefault),
                    modifier = Modifier.weight(1f),
                )
                if (status.isDesktopSupported) {
                    if (status.isBaseBundleDownloading) {
                        TextButton(
                            onClick = { LocalAiBridge.cancelInstallModels() },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.dialog_box_dismiss_button),
                                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textFaded),
                            )
                        }
                    } else {
                        Button(
                            onClick = { LocalAiBridge.requestInstallModels() },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Notee.colors.accent,
                                contentColor = Notee.colors.onAccent,
                            ),
                        ) {
                            Text(
                                text = stringResource(Res.string.local_ai_setup_download),
                                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.onAccent, fontWeight = FontWeight.Medium),
                            )
                        }
                    }
                }
            }
            if (status.isBaseBundleDownloading) {
                LinearProgressIndicator(
                    progress = { status.downloadProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = Notee.colors.accent,
                    trackColor = Notee.colors.dividerSoft,
                )
            }
            if (!status.error.isNullOrBlank()) {
                Text(
                    text = status.error.orEmpty(),
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.error),
                )
            }
        }
    }
}

@Composable
fun LocalLanguageSelector(
    selectedCode: String,
    options: List<LocalAiLanguage>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = options.firstOrNull { it.code == selectedCode } ?: options.first()
    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(CornerShapeInSize))
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.DropdownList) { expanded = true },
            shape = RoundedCornerShape(CornerShapeInSize),
            color = Notee.colors.insetBg,
            border = BorderStroke(1.dp, Notee.colors.dividerSoft),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = selected.nativeName,
                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textDefault),
                    maxLines = 1,
                )
                Text(
                    text = "▾",
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Notee.colors.menuBg,
        ) {
            options.forEach { lang ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (lang.code == "auto") lang.nativeName else "${lang.nativeName} (${lang.code.uppercase()})",
                            style = NoteeStyle().copy(
                                fontSize = 12.5.sp,
                                fontWeight = if (lang.code == selectedCode) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (lang.code == selectedCode) Notee.colors.accent else Notee.colors.textDefault,
                            ),
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(lang.code)
                    },
                )
            }
        }
    }
}

/**
 * Mini "DeepL local" modal dialog (Source <-> Target, auto language detection, streaming Qwen3
 * output, clipboard paste, OCR image & translate, one-click Copy, and Save as Note).
 */
@Composable
fun LocalTranslatorDialog(
    initialSourceText: String = "",
    initialSourceLang: String = "auto",
    initialTargetLang: String = "fr",
    autoTranslateOnOpen: Boolean = false,
    isSealedContext: Boolean = false,
    onSaveAsNote: ((title: String, body: String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Card(
            modifier = Modifier
                .widthIn(min = 340.dp, max = 820.dp)
                .fillMaxWidth(0.92f)
                .heightIn(min = 380.dp, max = 640.dp),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Notee.colors.dialogBg),
            border = BorderStroke(1.dp, Notee.colors.cardBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        ) {
            LocalTranslatorPanel(
                initialSourceText = initialSourceText,
                initialSourceLang = initialSourceLang,
                initialTargetLang = initialTargetLang,
                autoTranslateOnOpen = autoTranslateOnOpen,
                isSealedContext = isSealedContext,
                onSaveAsNote = onSaveAsNote,
                onClose = onDismiss,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Embeddable Mini "DeepL local" panel reusable both in [LocalTranslatorDialog] and inside
 * Tiny Noteelus or quick capture utility windows.
 */
@Composable
fun LocalTranslatorPanel(
    initialSourceText: String = "",
    initialSourceLang: String = "auto",
    initialTargetLang: String = "fr",
    autoTranslateOnOpen: Boolean = false,
    isSealedContext: Boolean = false,
    onSaveAsNote: ((title: String, body: String) -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val status by LocalAiBridge.statusFlow.collectAsState()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var sourceText by remember(initialSourceText) { mutableStateOf(initialSourceText) }
    var targetText by remember { mutableStateOf("") }
    var sourceLang by remember(initialSourceLang) { mutableStateOf(initialSourceLang) }
    var targetLang by remember(initialTargetLang) { mutableStateOf(initialTargetLang) }
    var isStreaming by remember { mutableStateOf(false) }
    var isOcrBusy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var savedNotice by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    val activeRequestId = remember { longArrayOf(0L) }

    val detectedLang = remember(sourceText, sourceLang) {
        val trimmedSrc = sourceText.trim()
        val hasNonAscii = trimmedSrc.any { it.code > 0x7F }
        if (sourceLang == "auto" && (trimmedSrc.length >= 4 || (hasNonAscii && trimmedSrc.length >= 2))) {
            detectLanguageHeuristic(trimmedSrc)
        } else null
    }

    val noTextFoundMsg = stringResource(Res.string.image_text_none)

    fun runTranslation(
        textOverride: String? = null,
        targetLangOverride: String? = null,
    ) {
        val input = (textOverride ?: sourceText).trim()
        if (input.isEmpty() || !status.isLlmReady) return
        val reqId = ++activeRequestId[0]
        activeJob?.cancel()
        targetText = ""
        errorMsg = null
        savedNotice = false
        isStreaming = true
        // Detect directly on `input` so paste/OCR on the same frame never reads stale Compose state.
        val requestedTgt = targetLangOverride ?: targetLang
        val detectedNow = if (sourceLang == "auto") detectLanguageHeuristic(input) else sourceLang
        val effectiveTgt = if (targetLangOverride == null && detectedNow == requestedTgt && sourceLang == "auto") {
            if (requestedTgt == "en") "fr" else "en"
        } else {
            requestedTgt
        }
        if (effectiveTgt != targetLang) targetLang = effectiveTgt
        activeJob = scope.launch {
            try {
                LocalAiBridge.service.translateStream(
                    text = input,
                    sourceLang = detectedNow,
                    targetLang = effectiveTgt,
                    preserveMarkdown = true,
                    options = LocalAiRequestOptions(
                        isSealedContext = isSealedContext,
                        maxNewTokens = (input.length / 2 + 192).coerceIn(256, 896),
                    ),
                ).collect { chunk ->
                    if (activeRequestId[0] == reqId) {
                        targetText += chunk
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (activeRequestId[0] == reqId) {
                    errorMsg = t.message ?: "Translation failed"
                }
            } finally {
                if (activeRequestId[0] == reqId) {
                    isStreaming = false
                }
            }
        }
    }

    val imagePicker = rememberFilePickerLauncher(
        type = PickerType.Image,
        mode = PickerMode.Single,
        title = stringResource(Res.string.local_ai_ocr_image),
        initialDirectory = null,
        onResult = { picked ->
            if (picked == null) return@rememberFilePickerLauncher
            scope.launch {
                isOcrBusy = true
                errorMsg = null
                try {
                    val bytes = runCatching { picked.readBytes() }.getOrNull()
                    if (bytes == null || bytes.isEmpty()) {
                        activeRequestId[0]++
                        activeJob?.cancel()
                        isStreaming = false
                        errorMsg = noTextFoundMsg
                    } else {
                        val ocrRes = LocalAiBridge.service.extractTextFromImage(bytes, sourceLang)
                        ocrRes.onSuccess { extracted ->
                            val clean = extracted.trim()
                            if (clean.isNotEmpty()) {
                                sourceText = clean
                                if (status.isLlmReady) runTranslation(textOverride = clean)
                            } else {
                                activeRequestId[0]++
                                activeJob?.cancel()
                                isStreaming = false
                                errorMsg = noTextFoundMsg
                            }
                        }.onFailure { err ->
                            activeRequestId[0]++
                            activeJob?.cancel()
                            isStreaming = false
                            errorMsg = err.message?.takeIf { it.isNotBlank() } ?: noTextFoundMsg
                        }
                    }
                } finally {
                    isOcrBusy = false
                }
            }
        },
        platformSettings = LocalAppConfiguration.current.platformSettings,
    )

    LaunchedEffect(autoTranslateOnOpen, initialSourceText, status.isLlmReady) {
        if (autoTranslateOnOpen && initialSourceText.isNotBlank() && status.isLlmReady && targetText.isEmpty()) {
            runTranslation(initialSourceText)
        }
    }

    DisposableEffect(Unit) {
        onDispose { activeJob?.cancel() }
    }

    Column(
        modifier = modifier
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter && (ev.isMetaPressed || ev.isCtrlPressed)) {
                    runTranslation()
                    true
                } else false
            }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Notee.colors.accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LocalTranslateIcon,
                    contentDescription = null,
                    tint = Notee.colors.accent,
                    modifier = Modifier.size(19.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.local_ai_translator_title),
                    style = NoteeStyle().copy(fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textDefault),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.local_ai_translator_subtitle),
                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                    )
                    if (status.backendLabel.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Notee.colors.insetBg,
                            border = BorderStroke(1.dp, Notee.colors.dividerSoft),
                        ) {
                            Text(
                                text = status.backendLabel,
                                style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.accent, fontWeight = FontWeight.Medium),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            if (onClose != null) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button, onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NoteeIconPack.X,
                        contentDescription = stringResource(Res.string.settings_close),
                        tint = Notee.colors.icon,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        LocalAiSetupBanner(status = status)

        // Language controls row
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
            if (detectedLang != null) {
                Text(
                    text = stringResource(Res.string.local_ai_detected_lang, localAiLanguageName(detectedLang)),
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.accent),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.weight(1f))
            val swapDesc = stringResource(Res.string.local_ai_swap_languages)
            Surface(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(CornerShapeInSize))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button) {
                        val nextSrc = targetLang
                        val nextTgt = if (sourceLang == "auto") (detectedLang ?: "en") else sourceLang
                        sourceLang = nextSrc
                        targetLang = if (nextTgt == nextSrc) (if (nextSrc == "en") "fr" else "en") else nextTgt
                        if (targetText.isNotBlank()) {
                            val oldSrc = sourceText
                            sourceText = targetText
                            targetText = oldSrc
                        }
                    },
                shape = RoundedCornerShape(CornerShapeInSize),
                color = Notee.colors.insetBg,
                border = BorderStroke(1.dp, Notee.colors.dividerSoft),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = SwapLanguagesIcon,
                        contentDescription = swapDesc,
                        tint = Notee.colors.icon,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            LocalLanguageSelector(
                selectedCode = targetLang,
                options = LOCAL_AI_TARGET_LANGUAGES,
                onSelect = { chosen ->
                    targetLang = chosen
                    if (sourceText.isNotBlank() && status.isLlmReady) {
                        runTranslation(targetLangOverride = chosen)
                    }
                },
            )
        }

        // Dual Source <-> Translation panes
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val sideBySide = maxWidth >= 560.dp
            val sourcePane: @Composable (Modifier) -> Unit = { paneMod ->
                Column(
                    modifier = paneMod
                        .clip(RoundedCornerShape(10.dp))
                        .background(Notee.colors.insetBg)
                        .border(1.dp, Notee.colors.dividerSoft, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(Res.string.local_ai_source_label),
                            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MiniPillButton(
                                icon = ActionbarIconPack.ClipboardPaste,
                                label = stringResource(Res.string.local_ai_paste_clipboard),
                                onClick = {
                                    val pasted = clipboard.getText()?.text.orEmpty()
                                    if (pasted.isNotBlank()) {
                                        sourceText = pasted
                                        if (status.isLlmReady) runTranslation(pasted)
                                    }
                                },
                            )
                            if (status.isOcrReady) {
                                MiniPillButton(
                                    icon = ActionbarIconPack.TextScan,
                                    label = stringResource(Res.string.local_ai_ocr_image),
                                    enabled = !isOcrBusy,
                                    onClick = { imagePicker.launch() },
                                )
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                        BasicTextField(
                            value = sourceText,
                            onValueChange = { sourceText = it },
                            textStyle = NoteeStyle().copy(fontSize = 13.5.sp, lineHeight = 20.sp, color = Notee.colors.textDefault),
                            cursorBrush = SolidColor(Notee.colors.accent),
                            modifier = Modifier.fillMaxSize(),
                            decorationBox = { inner ->
                                if (sourceText.isEmpty()) {
                                    Text(
                                        text = stringResource(Res.string.local_ai_source_placeholder),
                                        style = NoteeStyle().copy(fontSize = 13.5.sp, color = Notee.colors.textHint),
                                    )
                                }
                                inner()
                            },
                        )
                    }
                }
            }

            val targetPane: @Composable (Modifier) -> Unit = { paneMod ->
                Column(
                    modifier = paneMod
                        .clip(RoundedCornerShape(10.dp))
                        .background(Notee.colors.cardBg)
                        .border(1.dp, Notee.colors.dividerSoft, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.local_ai_target_label),
                                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                            )
                            if (isStreaming || isOcrBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.8.dp,
                                    color = Notee.colors.accent,
                                )
                            }
                        }
                        if (savedNotice) {
                            Text(
                                text = stringResource(Res.string.local_ai_saved_as_note),
                                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.accent, fontWeight = FontWeight.Medium),
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                        when {
                            errorMsg != null -> Text(
                                text = errorMsg.orEmpty(),
                                style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.error),
                            )
                            targetText.isEmpty() && isStreaming -> Text(
                                text = stringResource(Res.string.local_ai_generating),
                                style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
                            )
                            else -> SelectionContainer {
                                Text(
                                    text = targetText,
                                    style = NoteeStyle().copy(fontSize = 13.5.sp, lineHeight = 20.sp, color = Notee.colors.textDefault),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            if (sideBySide) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    sourcePane(Modifier.weight(1f).fillMaxSize())
                    targetPane(Modifier.weight(1f).fillMaxSize())
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    sourcePane(Modifier.weight(1f).fillMaxWidth())
                    targetPane(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }

        HorizontalDivider(color = Notee.colors.dividerSoft)

        // Footer Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isStreaming) {
                    OutlinedButton(
                        onClick = {
                            activeRequestId[0]++
                            activeJob?.cancel()
                            isStreaming = false
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.local_ai_stop_action),
                            style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.textDefault),
                        )
                    }
                } else {
                    Button(
                        onClick = { runTranslation() },
                        enabled = status.isLlmReady && sourceText.isNotBlank() && !isOcrBusy,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 7.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Notee.colors.accent,
                            contentColor = Notee.colors.onAccent,
                        ),
                    ) {
                        Text(
                            text = stringResource(Res.string.local_ai_translate_action),
                            style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.onAccent, fontWeight = FontWeight.Medium),
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        if (targetText.isNotBlank()) {
                            clipboard.setText(AnnotatedString(targetText))
                        }
                    },
                    enabled = targetText.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.local_ai_copy_action),
                        style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.textDefault),
                    )
                }
                if (onSaveAsNote != null) {
                    OutlinedButton(
                        onClick = {
                            val srcCode = if (sourceLang == "auto") (detectedLang ?: detectLanguageHeuristic(sourceText)) else sourceLang
                            val srcName = localAiLanguageName(srcCode)
                            val tgtName = localAiLanguageName(targetLang)
                            val title = "${targetText.lineSequence().firstOrNull()?.take(42)?.trim().orEmpty().ifBlank { "Translation" }} ($tgtName)"
                            val body = buildString {
                                appendLine("# $title")
                                appendLine()
                                appendLine("## $tgtName")
                                appendLine(targetText.trim())
                                appendLine()
                                appendLine("## $srcName")
                                append(sourceText.trim())
                            }
                            onSaveAsNote(title, body)
                            savedNotice = true
                        },
                        enabled = targetText.isNotBlank() && !isStreaming,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.local_ai_save_as_note),
                            style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.textDefault),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(role = Role.Button, onClick = onClick) else Modifier),
        shape = RoundedCornerShape(6.dp),
        color = Notee.colors.cardBg,
        border = BorderStroke(1.dp, Notee.colors.dividerSoft),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) Notee.colors.icon else Notee.colors.textMuted,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                style = NoteeStyle().copy(
                    fontSize = 11.sp,
                    color = if (enabled) Notee.colors.textDefault else Notee.colors.textMuted,
                ),
                maxLines = 1,
            )
        }
    }
}
