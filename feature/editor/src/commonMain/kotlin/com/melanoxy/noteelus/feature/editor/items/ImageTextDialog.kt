package com.melanoxy.noteelus.feature.editor.items

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.components.NoteeDialogTextField
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.TextScan
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.image_text_action
import com.melanoxy.noteelus.core.resources.image_text_failed
import com.melanoxy.noteelus.core.resources.image_text_hint
import com.melanoxy.noteelus.core.resources.image_text_insert
import com.melanoxy.noteelus.core.resources.image_text_label
import com.melanoxy.noteelus.core.resources.image_text_needs_tesseract
import com.melanoxy.noteelus.core.resources.image_text_none
import com.melanoxy.noteelus.core.resources.image_text_not_inserted
import com.melanoxy.noteelus.core.resources.image_text_reading
import com.melanoxy.noteelus.core.resources.local_ai_copy_action
import com.melanoxy.noteelus.core.resources.local_ai_ocr_insert_translation
import com.melanoxy.noteelus.core.resources.local_ai_ocr_translate_btn
import com.melanoxy.noteelus.core.resources.local_ai_stop_action
import com.melanoxy.noteelus.core.resources.menu_text_copy
import com.melanoxy.noteelus.core.resources.settings_close
import com.melanoxy.noteelus.data.localai.LOCAL_AI_TARGET_LANGUAGES
import com.melanoxy.noteelus.data.localai.LocalAiBridge
import com.melanoxy.noteelus.data.localai.LocalAiRequestOptions
import com.melanoxy.noteelus.data.localai.detectLanguageHeuristic
import com.melanoxy.noteelus.data.notes.vault.VaultState
import com.melanoxy.noteelus.feature.shell.localai.LocalLanguageSelector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// Where the reading of a picture stands
sealed interface ImageTextState {
    data object Reading : ImageTextState
    // Nothing on this computer reads a picture: a Linux without Tesseract
    data object NoReader : ImageTextState
    data object Failed : ImageTextState
    data class Read(val text: String) : ImageTextState
}

// Extraire le texte: the picture as it shows, and under it the text read in it, which can be
// corrected before anything is written. onInsert gives false when the note changed meanwhile and
// nothing was written: the text stays there to be copied. Null in a note that cannot be written
@Composable
fun ImageTextDialog(
    state: StateFlow<ImageTextState>,
    preview: StateFlow<ImageBitmap?>,
    vaultState: StateFlow<VaultState>?,
    onInsert: ((String) -> Boolean)?,
    onCopied: (String) -> Unit,
    onClose: () -> Unit,
    isSealedContext: Boolean = false,
    onReExtractWithLanguage: ((String) -> Unit)? = null,
) {
    // The text of a sealed picture goes with the lock of its container
    val close by rememberUpdatedState(onClose)
    if (vaultState != null) {
        val open = vaultState.collectAsState().value.open
        val atFirst = remember { open }
        LaunchedEffect(open) { if (!open.containsAll(atFirst)) close() }
    }

    val now by state.collectAsState()
    val picture by preview.collectAsState()
    val aiStatus by LocalAiBridge.statusFlow.collectAsState()
    val scope = rememberCoroutineScope()
    val read = (now as? ImageTextState.Read)?.text
    var text by remember(read) { mutableStateOf(read.orEmpty()) }
    var ocrLang by remember { mutableStateOf("auto") }
    var translateTargetLang by remember { mutableStateOf("fr") }
    var translatedText by remember(read) { mutableStateOf("") }
    var translateError by remember(read) { mutableStateOf<String?>(null) }
    var isTranslating by remember { mutableStateOf(false) }
    var translateJob by remember { mutableStateOf<Job?>(null) }
    var isNotInserted by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val hasText = !read.isNullOrBlank()
    DisposableEffect(Unit) { onDispose { translateJob?.cancel() } }
    val copy = {
        clipboard.setText(AnnotatedString(text))
        onCopied(text)
        onClose()
    }
    val insert = onInsert?.let { write -> { if (write(text)) onClose() else isNotInserted = true } }

    val confirm = if (insert != null) Res.string.image_text_insert else Res.string.menu_text_copy
    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.TextScan,
        dialogTitleResourceId = Res.string.image_text_action,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = if (hasText || now is ImageTextState.Reading) Res.string.dialog_box_dismiss_button else Res.string.settings_close,
        onDismissRequest = onClose,
        confirmTextResourceId = confirm.takeIf { hasText },
        confirmText = stringResource(confirm), // without the sign of Enter, which writes a line of the text
        isConfirmEnabled = text.isNotBlank(),
        onConfirmation = insert ?: copy,
        additionalButtonTextResourceId = if (hasText && insert != null) Res.string.menu_text_copy else null,
        onAdditionalButtonClicked = copy,
        sideBySideAdditionalButton = true,
        maxWidth = 560.dp,
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                picture?.let { PictureRead(it) }
                if (onReExtractWithLanguage != null && aiStatus.isOcrReady) {
                    val ocrChoices = listOf("auto" to "Auto", "en" to "Latin", "ja" to "日本語", "ko" to "한국어", "zh" to "中文")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ocrChoices.forEach { (code, label) ->
                            val active = ocrLang == code
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Tab) {
                                        if (ocrLang != code) {
                                            ocrLang = code
                                            onReExtractWithLanguage(code)
                                        }
                                    },
                                shape = RoundedCornerShape(6.dp),
                                color = if (active) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.insetBg,
                                border = BorderStroke(1.dp, if (active) Notee.colors.accent.copy(alpha = 0.5f) else Notee.colors.dividerSoft),
                            ) {
                                Text(
                                    text = label,
                                    style = NoteeStyle().copy(
                                        fontSize = 11.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) Notee.colors.accent else Notee.colors.textMuted,
                                    ),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
                when {
                    now is ImageTextState.Reading -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Notee.colors.accent)
                        Line(stringResource(Res.string.image_text_reading))
                    }
                    now is ImageTextState.NoReader -> Line(stringResource(Res.string.image_text_needs_tesseract))
                    now is ImageTextState.Failed -> Line(stringResource(Res.string.image_text_failed))
                    !hasText -> Line(stringResource(Res.string.image_text_none))
                    else -> {
                        if (insert != null) Line(stringResource(Res.string.image_text_hint))
                        NoteeDialogTextField(
                            value = text,
                            onValueChange = { text = it },
                            label = stringResource(Res.string.image_text_label),
                            singleLine = false,
                            minLines = 3,
                            maxLines = 10,
                        )
                        // Inline local Qwen3-1.7B image OCR translation
                        if (aiStatus.isLlmReady && text.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                LocalLanguageSelector(
                                    selectedCode = translateTargetLang,
                                    options = LOCAL_AI_TARGET_LANGUAGES,
                                    onSelect = { translateTargetLang = it },
                                )
                                if (isTranslating) {
                                    OutlinedButton(
                                        onClick = { translateJob?.cancel(); isTranslating = false },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                    ) {
                                        Text(stringResource(Res.string.local_ai_stop_action), style = NoteeStyle().copy(fontSize = 12.sp))
                                    }
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Notee.colors.accent)
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            translateJob?.cancel()
                                            translatedText = ""
                                            translateError = null
                                            isTranslating = true
                                            val detected = if (ocrLang == "auto") detectLanguageHeuristic(text) else ocrLang
                                            translateJob = scope.launch {
                                                try {
                                                    LocalAiBridge.service.translateStream(
                                                        text = text,
                                                        sourceLang = detected,
                                                        targetLang = translateTargetLang,
                                                        preserveMarkdown = false,
                                                        options = LocalAiRequestOptions(
                                                            isSealedContext = isSealedContext,
                                                            maxNewTokens = (text.length / 2 + 160).coerceIn(192, 640),
                                                        ),
                                                    ).collect { chunk -> translatedText += chunk }
                                                } catch (ce: CancellationException) {
                                                    throw ce
                                                } catch (t: Throwable) {
                                                    translateError = t.message ?: "Translation failed"
                                                } finally {
                                                    isTranslating = false
                                                }
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                    ) {
                                        Text(stringResource(Res.string.local_ai_ocr_translate_btn), style = NoteeStyle().copy(fontSize = 12.sp))
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                if (translatedText.isNotBlank() && !isTranslating) {
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(translatedText.trim()))
                                            onCopied(translatedText.trim())
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                                    ) {
                                        Text(stringResource(Res.string.local_ai_copy_action), style = NoteeStyle().copy(fontSize = 11.5.sp))
                                    }
                                    if (onInsert != null) {
                                        OutlinedButton(
                                            onClick = {
                                                if (onInsert(translatedText.trim())) onClose() else isNotInserted = true
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                                        ) {
                                            Text(stringResource(Res.string.local_ai_ocr_insert_translation), style = NoteeStyle().copy(fontSize = 11.5.sp))
                                        }
                                    }
                                }
                            }
                            if (!translateError.isNullOrBlank()) {
                                Line(translateError.orEmpty(), Notee.colors.error)
                            }
                            if (translatedText.isNotBlank()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 120.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    color = Notee.colors.insetBg,
                                    border = BorderStroke(1.dp, Notee.colors.accent.copy(alpha = 0.35f)),
                                ) {
                                    Box(modifier = Modifier.padding(9.dp).verticalScroll(rememberScrollState())) {
                                        SelectionContainer {
                                            Text(
                                                text = translatedText,
                                                style = NoteeStyle().copy(fontSize = 12.5.sp, lineHeight = 18.sp, color = Notee.colors.textDefault),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (isNotInserted) Line(stringResource(Res.string.image_text_not_inserted), Notee.colors.error)
                    }
                }
            }
        },
    )
}

@Composable
private fun PictureRead(picture: ImageBitmap) {
    val shape = RoundedCornerShape(8.dp)
    // Smaller in a low window, as a small phone's: the text and the buttons come first
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val maxHeight = if (windowHeight < 720.dp) 96.dp else 180.dp
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Notee.colors.headerBg)
            .border(1.dp, Notee.colors.divider, shape)
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = picture,
            contentDescription = null, // its text is what the dialog shows
            modifier = Modifier.heightIn(max = maxHeight).clip(RoundedCornerShape(4.dp)),
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
private fun Line(text: String, color: Color = Notee.colors.textMuted) =
    Text(text = text, style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 19.sp, color = color))
