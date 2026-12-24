package com.melanoxy.noteelus.feature.capture.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import com.melanoxy.noteelus.core.designsystem.window.captureWindowShadow
import com.melanoxy.noteelus.feature.capture.data.CaptureDestinationKind
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardEntry
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.menu.NoteeDropdownMenu
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Files
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Search
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import java.io.File

@Composable
internal fun CaptureThemedWindow(
    title: String,
    state: WindowState,
    appearance: UserPreferencesEntity,
    onCloseRequest: () -> Unit,
    visible: Boolean = true,
    resizable: Boolean = false,
    focusable: Boolean = true,
    configureKey: Any? = Unit,
    onConfigureWindow: (() -> Unit)? = null,
    onEscape: (() -> Unit)? = onCloseRequest,
    onPreviewKeyEvent: ((KeyEvent) -> Boolean)? = null,
    content: @Composable FrameWindowScope.() -> Unit,
) {
    val keyHandler: (KeyEvent) -> Boolean = when {
        onPreviewKeyEvent != null -> onPreviewKeyEvent
        onEscape != null -> { ev ->
            if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                onEscape()
                true
            } else false
        }
        else -> { _ -> false }
    }
    Window(
        onCloseRequest = onCloseRequest,
        visible = visible,
        title = title,
        undecorated = true,
        transparent = true,
        resizable = resizable,
        alwaysOnTop = true,
        focusable = focusable,
        state = state,
        onPreviewKeyEvent = keyHandler,
    ) {
        if (onConfigureWindow != null) {
            LaunchedEffect(window, configureKey) {
                onConfigureWindow()
                delay(50L)
                onConfigureWindow()
            }
        }
        NoteeTheme(appearance.themeMode, appearance.darkBackground, appearance.accentColor) {
            content()
        }
    }
}

internal fun configureUtilityWindowTypeIfNeeded(window: java.awt.Window) {
    if (!KeychainPlatformActions.isMacOs && !window.isDisplayable) {
        runCatching { window.type = java.awt.Window.Type.UTILITY }
    }
}

internal fun Modifier.captureCardSurface(
    cornerRadius: Dp = 14.dp,
    backgroundColor: Color,
    borderColor: Color,
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    return shadow(16.dp, shape)
        .clip(shape)
        .background(backgroundColor)
        .border(1.dp, borderColor, shape)
}

internal fun Modifier.captureFloatingCardSurface(
    cornerRadius: Dp,
    isDark: Boolean,
    backgroundColor: Color,
    borderColor: Color,
    ambientSigma: Dp = 9.dp,
    ambientOffsetY: Dp = 6.dp,
    contactSigma: Dp = 3.dp,
    contactOffsetY: Dp = 2.dp,
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    return captureWindowShadow(
        cornerRadius = cornerRadius,
        isDark = isDark,
        ambientSigma = ambientSigma,
        ambientOffsetY = ambientOffsetY,
        contactSigma = contactSigma,
        contactOffsetY = contactOffsetY,
    )
        .clip(shape)
        .background(backgroundColor)
        .border(0.5.dp, borderColor, shape)
}

internal fun Modifier.trackPointerHover(
    key: Any?,
    onHoverChanged: (Boolean) -> Unit,
): Modifier = pointerInput(key) {
    awaitPointerEventScope {
        while (true) {
            when (awaitPointerEvent().type) {
                PointerEventType.Enter, PointerEventType.Move -> onHoverChanged(true)
                PointerEventType.Exit -> onHoverChanged(false)
            }
        }
    }
}

@Composable
private fun rememberSkiaImageBitmapFrom(
    key: Any?,
    enabled: Boolean,
    readBytes: () -> ByteArray?,
): ImageBitmap? {
    val bitmap by produceState<ImageBitmap?>(null, key, enabled) {
        if (!enabled) {
            value = null
        } else {
            value = withContext(Dispatchers.IO) {
                runCatching { readBytes()?.let { SkiaImage.makeFromEncoded(it).use { img -> img.toComposeImageBitmap() } } }.getOrNull()
            }
        }
    }
    return bitmap
}

@Composable
internal fun rememberSkiaImageBitmap(file: File?): ImageBitmap? =
    rememberSkiaImageBitmapFrom(file?.absolutePath, file != null) { file?.readBytes() }

@Composable
internal fun rememberSkiaImageBitmap(bytes: ByteArray?, key: Any? = bytes): ImageBitmap? =
    rememberSkiaImageBitmapFrom(key, bytes != null) { bytes }

internal data class ClipboardImagePreviewData(
    val imageFile: File?,
    val bitmap: ImageBitmap?,
    val sizeBytes: Long,
)

@Composable
internal fun rememberClipboardImagePreview(
    entry: ClipboardEntry,
    imageFileOf: (ClipboardEntry) -> File?,
): ClipboardImagePreviewData {
    val imageFile = remember(entry.id) { if (entry.kind == ClipboardItemKind.IMAGE) imageFileOf(entry) else null }
    val bitmap = rememberSkiaImageBitmap(imageFile)
    val sizeBytes = remember(imageFile?.absolutePath) { imageFile?.takeIf { it.isFile }?.length() ?: 0L }
    return ClipboardImagePreviewData(imageFile, bitmap, sizeBytes)
}

@Composable
internal fun rememberFilteredClipboardEntries(
    allEntries: List<ClipboardEntry>,
    query: String,
    enabled: Boolean = true,
    searchEntries: (String, List<ClipboardEntry>) -> List<ClipboardEntry>,
    semanticSearch: (suspend (String, List<ClipboardEntry>) -> Map<String, Float>)?,
): Pair<List<ClipboardEntry>, Set<String>> {
    var semanticScores by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    LaunchedEffect(enabled, query, allEntries, semanticSearch) {
        semanticScores = emptyMap()
        val searchFn = semanticSearch
        val trimmed = query.trim()
        if (enabled && searchFn != null && trimmed.length >= 2) {
            delay(140L)
            semanticScores = searchFn(trimmed, allEntries)
        }
    }
    val lexicalEntries = remember(allEntries, query, searchEntries) { searchEntries(query, allEntries) }
    return remember(allEntries, query, lexicalEntries, semanticScores) {
        if (query.trim().length < 2 || semanticScores.isEmpty()) {
            lexicalEntries to emptySet()
        } else {
            val lexIds = lexicalEntries.mapTo(HashSet()) { it.id }
            val extra = allEntries
                .filter { it.id !in lexIds && it.id in semanticScores }
                .sortedByDescending { semanticScores[it.id] ?: 0f }
            (lexicalEntries + extra) to extra.mapTo(HashSet()) { it.id }
        }
    }
}

@Composable
internal fun CaptureTextInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    textStyle: TextStyle,
    placeholderStyle: TextStyle,
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    focusRequester: FocusRequester? = null,
    onSubmit: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        if (value.isEmpty()) {
            Text(placeholder, style = placeholderStyle, maxLines = if (singleLine) 1 else Int.MAX_VALUE)
        }
        val fieldModifier = (if (!singleLine) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .then(
                if (onSubmit != null) {
                    Modifier.onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                            onSubmit(); true
                        } else false
                    }
                } else Modifier
            )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            visualTransformation = visualTransformation,
            textStyle = textStyle,
            cursorBrush = SolidColor(Notee.colors.accent),
            modifier = fieldModifier,
        )
    }
}

@Composable
internal fun CaptureTextInputBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    backgroundColor: Color,
    borderColor: Color,
    borderWidth: Dp = 1.dp,
    cornerRadius: Dp = 8.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
    textStyle: TextStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
    placeholderStyle: TextStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textFaded),
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    focusRequester: FocusRequester? = null,
    onSubmit: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerRadius)
    CaptureTextInputField(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        textStyle = textStyle,
        placeholderStyle = placeholderStyle,
        singleLine = singleLine,
        visualTransformation = visualTransformation,
        focusRequester = focusRequester,
        onSubmit = onSubmit,
        modifier = modifier.clip(shape).background(backgroundColor).border(borderWidth, borderColor, shape).padding(contentPadding),
    )
}

@Composable
internal fun CaptureSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    backgroundColor: Color,
    borderColor: Color? = null,
    borderWidth: Dp = 1.dp,
    cornerRadius: Dp = 8.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
    iconSize: Dp = 13.dp,
    iconTint: Color = Notee.colors.textHint,
    fontSize: TextUnit = 12.sp,
    placeholderColor: Color = Notee.colors.textHint,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Row(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .then(if (borderColor != null) Modifier.border(borderWidth, borderColor, shape) else Modifier)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(NoteeIconPack.Search, contentDescription = null, tint = iconTint, modifier = Modifier.size(iconSize))
        CaptureTextInputField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = placeholder,
            textStyle = NoteeStyle().copy(fontSize = fontSize, color = Notee.colors.text),
            placeholderStyle = NoteeStyle().copy(fontSize = fontSize, color = placeholderColor),
            singleLine = true,
            focusRequester = focusRequester,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) trailing()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CaptureDestinationSelectorChips(
    selectedKind: CaptureDestinationKind,
    onSelect: (CaptureDestinationKind) -> Unit,
    labelStyle: TextStyle,
    newNoteLabel: String,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Vers :", style = labelStyle, modifier = Modifier.align(Alignment.CenterVertically))
        listOf(
            CaptureDestinationKind.INBOX to "Inbox",
            CaptureDestinationKind.ACTIVE_NOTE to "Note active",
            CaptureDestinationKind.NEW_NOTE to newNoteLabel,
            CaptureDestinationKind.CLIPBOARD to "Presse-papiers",
        ).forEach { (kind, label) ->
            SmallActionChip(label, selectedKind == kind) { onSelect(kind) }
        }
    }
}

internal fun captureDestinationLabel(kind: CaptureDestinationKind, specificNoteTitle: String? = null): String = when (kind) {
    CaptureDestinationKind.INBOX -> "Captures (Inbox)"
    CaptureDestinationKind.ACTIVE_NOTE -> "Note active"
    CaptureDestinationKind.NEW_NOTE -> "Nouvelle note"
    CaptureDestinationKind.CLIPBOARD -> "Presse-papiers"
    CaptureDestinationKind.SPECIFIC_NOTE -> specificNoteTitle?.takeIf { it.isNotBlank() } ?: "Note choisie"
}

@Composable
internal fun DestinationDropdownOption(label: String, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal, color = Notee.colors.text),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = Notee.colors.text, modifier = Modifier.size(14.dp))
    }
}

@Composable
internal fun CaptureDestinationDropdownRow(
    label: String,
    selectedKind: CaptureDestinationKind,
    specificNoteTitle: String?,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (CaptureDestinationKind) -> Unit,
    rowModifier: Modifier = Modifier,
    titleStyle: TextStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
    pillRestLightBg: Color = Notee.colors.insetBg,
    pillBorderColor: Color? = Notee.colors.border,
    pillSpacing: Dp = 5.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pillBg = when {
        expanded || hovered -> Notee.colors.menuLit
        Notee.colors.isDark -> Notee.colors.windowBg.copy(alpha = 0.65f)
        else -> pillRestLightBg
    }
    Row(
        modifier = rowModifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Enregistrer dans", style = titleStyle)
        Box {
            val pillShape = RoundedCornerShape(6.dp)
            Row(
                modifier = Modifier
                    .clip(pillShape)
                    .background(pillBg)
                    .then(if (pillBorderColor != null) Modifier.border(0.5.dp, pillBorderColor, pillShape) else Modifier)
                    .hoverable(interaction)
                    .clickable { onExpandedChange(!expanded) }
                    .pointerHoverIcon(PointerIcon.Hand)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(pillSpacing),
            ) {
                Text(label, style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("▾", style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint))
            }
            NoteeDropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) },
                properties = PopupProperties(focusable = false),
                modifier = Modifier.widthIn(min = 176.dp, max = 216.dp),
            ) {
                listOfNotNull(
                    CaptureDestinationKind.INBOX to "Captures (Inbox)",
                    CaptureDestinationKind.ACTIVE_NOTE to "Note active",
                    CaptureDestinationKind.NEW_NOTE to "Nouvelle note",
                    CaptureDestinationKind.CLIPBOARD to "Presse-papiers",
                    specificNoteTitle?.takeIf { it.isNotBlank() }?.let { CaptureDestinationKind.SPECIFIC_NOTE to it },
                ).forEach { (kind, optionLabel) ->
                    DestinationDropdownOption(optionLabel, selectedKind == kind) {
                        onExpandedChange(false)
                        onSelect(kind)
                    }
                }
            }
        }
    }
}

@Composable
internal fun CaptureCloseButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    CaptureHoverTextButton(
        label = "✕",
        onClick = onClick,
        fontSize = 11.sp,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier.size(22.dp),
    )
}

@Composable
internal fun CaptureHoverTextButton(
    label: String,
    onClick: () -> Unit,
    textColor: Color = Notee.colors.textMuted,
    hoverTextColor: Color = Notee.colors.text,
    restBg: Color = Color.Transparent,
    hoverBg: Color = Notee.colors.menuLit,
    fontWeight: FontWeight = FontWeight.Medium,
    fontSize: TextUnit = 12.sp,
    cornerRadius: Dp = 6.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
    modifier: Modifier = Modifier,
) {
    CapturePillButton(
        label = label,
        onClick = onClick,
        cornerRadius = cornerRadius,
        backgroundColor = restBg,
        hoverBackgroundColor = hoverBg,
        borderColor = null,
        contentColor = textColor,
        hoverContentColor = hoverTextColor,
        fontSize = fontSize,
        fontWeight = fontWeight,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier,
    )
}

@Composable
internal fun CaptureIconButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
    iconSize: Dp = 14.dp,
    cornerRadius: Dp = 6.dp,
    tint: Color = Notee.colors.textMuted,
    hoverTint: Color = if (tint == Notee.colors.textMuted) Notee.colors.text else tint,
    hoverBg: Color = Notee.colors.menuLit,
    tooltip: String? = null,
    testTag: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val button: @Composable () -> Unit = {
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
                .background(if (hovered && hoverBg != Color.Transparent) hoverBg else Color.Transparent)
                .hoverable(interaction)
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .clickable(onClick = onClick)
                .pointerHoverIcon(PointerIcon.Hand),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (hovered) hoverTint else tint, modifier = Modifier.size(iconSize))
        }
    }
    if (tooltip != null) NoteeTooltip(labelResourceId = null, label = tooltip) { button() } else button()
}

@Composable
internal fun CapturePrimaryPillButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    CapturePillButton(
        label = label,
        onClick = onClick,
        enabled = enabled,
        hoverable = false,
        backgroundColor = if (enabled) Notee.colors.accent else Notee.colors.accent.copy(alpha = 0.5f),
        borderColor = null,
        contentColor = Color.White,
        fontSize = 12.sp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
    )
}

@Composable
internal fun CapturePillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconSize: Dp = 12.dp,
    spacing: Dp = 4.dp,
    cornerRadius: Dp = 7.dp,
    enabled: Boolean = true,
    hoverable: Boolean = true,
    backgroundColor: Color = Notee.colors.controlRestBg,
    hoverBackgroundColor: Color = Notee.colors.menuLit,
    borderColor: Color? = Notee.colors.borderSoft,
    contentColor: Color = Notee.colors.text,
    hoverContentColor: Color = contentColor,
    fontSize: TextUnit = 11.5.sp,
    fontWeight: FontWeight = FontWeight.Medium,
    contentPadding: PaddingValues = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(spacing),
) {
    val hoverSource = remember { MutableInteractionSource() }
    val hovered = if (hoverable) hoverSource.collectIsHoveredAsState().value else false
    val shape = RoundedCornerShape(cornerRadius)
    val activeFg = if (hovered) hoverContentColor else contentColor
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (hovered) hoverBackgroundColor else backgroundColor)
            .then(if (borderColor != null) Modifier.border(0.5.dp, borderColor, shape) else Modifier)
            .then(if (hoverable) Modifier.hoverable(hoverSource) else Modifier)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(contentPadding),
        horizontalArrangement = horizontalArrangement,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = activeFg, modifier = Modifier.size(iconSize))
        Text(label, style = NoteeStyle().copy(fontSize = fontSize, fontWeight = fontWeight, color = activeFg))
    }
}

@Composable
internal fun ClipboardScrollableBox(
    scrollState: ScrollState = rememberScrollState(),
    scrollbarGap: Dp = 8.dp,
    verticalSpacing: Dp = 0.dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(end = if (scrollState.maxValue > 0) scrollbarGap else 0.dp),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing),
            content = content,
        )
        if (scrollState.maxValue > 0) {
            VerticalScrollbar(rememberScrollbarAdapter(scrollState), modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

@Composable
internal fun ClipboardFileEntryRow(
    path: String,
    cornerRadius: Dp,
    rowPadding: PaddingValues,
    spacing: Dp,
    iconSize: Dp,
    titleFontSize: TextUnit,
    parentFontSize: TextUnit,
    fadeMissingTitle: Boolean,
    showSizeText: Boolean,
    onRevealFile: (String) -> Unit,
) {
    val file = File(path)
    val exists = remember(path) { file.exists() }
    val canReveal = remember(path) { exists || file.parentFile?.isDirectory == true }
    val sizeText = if (showSizeText) {
        remember(path) { if (file.isFile) formatBytesCompact(file.length()) else if (!exists) "Introuvable" else null }
    } else null
    val rowHover = remember { MutableInteractionSource() }
    val hovered by rowHover.collectIsHoveredAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (hovered && canReveal) Notee.colors.menuLit else Color.Transparent)
            .then(if (canReveal) Modifier.hoverable(rowHover).pointerHoverIcon(PointerIcon.Hand).clickable { onRevealFile(path) } else Modifier)
            .padding(rowPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing),
    ) {
        Icon(ActionbarIconPack.Files, contentDescription = null, tint = if (hovered && canReveal) Notee.colors.accent else Notee.colors.textMuted, modifier = Modifier.size(iconSize))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name.ifBlank { path },
                style = NoteeStyle().copy(fontSize = titleFontSize, fontWeight = FontWeight.Medium, color = if (!fadeMissingTitle || exists) Notee.colors.text else Notee.colors.textMuted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            file.parent?.let { parent ->
                Text(parent, style = NoteeStyle().copy(fontSize = parentFontSize, color = Notee.colors.textHint), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        sizeText?.let { Text(it, style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint), modifier = Modifier.widthIn(min = 44.dp)) }
    }
}
