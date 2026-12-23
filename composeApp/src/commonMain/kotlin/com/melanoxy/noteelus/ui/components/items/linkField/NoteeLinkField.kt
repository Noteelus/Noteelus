package com.melanoxy.noteelus.ui.components.items.linkField

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Link
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.MathFunction
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Pilcrow
import com.melanoxy.noteelus.core.designsystem.theme.BigPadding
import com.melanoxy.noteelus.core.designsystem.theme.DefaultBarSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.formula_field_hint
import com.melanoxy.noteelus.core.resources.link_field_address_hint
import com.melanoxy.noteelus.core.resources.link_field_text_hint
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// The link field: a small card at the selection, under it or above it near the bottom of the
// window, that asks for a link's address, and for its text when there is no selection or the caret
// is on a link. Enter writes, Esc and a click outside write nothing. Its two inputs are drawn as the
// search bar is, on the card of the app's menus. It opens in the box it is called in, the box of the
// selection's line. onConfirm says whether it wrote: when it did not, the card stays open
@Composable
fun NoteeLinkField(
    label: String,
    address: String,
    asksText: Boolean,
    onConfirm: (label: String, address: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var labelValue by remember { mutableStateOf(TextFieldValue(label, TextRange(label.length))) }
    var addressValue by remember { mutableStateOf(TextFieldValue(address, TextRange(address.length))) }
    val labelFocus = remember { FocusRequester() }
    val addressFocus = remember { FocusRequester() }
    val confirm = { onConfirm(labelValue.text, addressValue.text) }
    // Which input has the focus, for Tab to go to the other one
    var isOnTheText by remember { mutableStateOf(false) }
    val margin = with(LocalDensity.current) { BigPadding.roundToPx() }

    Popup(
        popupPositionProvider = remember(margin) { UnderOrAboveTheLine(margin) },
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            modifier = Modifier
                .width(LINK_FIELD_WIDTH)
                .onPreviewKeyEvent { event ->
                    when {
                        event.key == Key.Tab -> {
                            if (asksText && event.type == KeyEventType.KeyDown) (if (isOnTheText) addressFocus else labelFocus).requestFocus()
                            true
                        }
                        event.key != Key.Enter && event.key != Key.NumPadEnter && event.key != Key.Escape -> false
                        event.type != KeyEventType.KeyDown -> true
                        event.key == Key.Escape -> { onDismiss(); true }
                        else -> { confirm(); true }
                    }
                },
            shape = MenuDefaults.shape,
            color = MaterialTheme.colorScheme.primaryContainer,
            tonalElevation = MenuDefaults.TonalElevation,
            shadowElevation = MenuDefaults.ShadowElevation,
        ) {
            Column(
                modifier = Modifier.padding(MediumPadding),
                verticalArrangement = Arrangement.spacedBy(MediumPadding),
            ) {
                if (asksText) LinkInput(
                    value = labelValue,
                    onValueChange = { labelValue = it },
                    icon = ToolbarIconPack.Pilcrow,
                    hint = Res.string.link_field_text_hint,
                    focusRequester = labelFocus,
                    onFocused = { isOnTheText = it },
                    imeAction = ImeAction.Next,
                    onImeAction = { addressFocus.requestFocus() },
                )
                LinkInput(
                    value = addressValue,
                    onValueChange = { addressValue = it },
                    icon = ToolbarIconPack.Link,
                    hint = Res.string.link_field_address_hint,
                    focusRequester = addressFocus,
                    imeAction = ImeAction.Done,
                    onImeAction = confirm,
                    keyboardType = KeyboardType.Uri,
                )
            }
        }
    }

    // A new link with no text yet asks for its text first, else the address is what is typed
    LaunchedEffect(Unit) {
        if (asksText && label.isEmpty()) labelFocus.requestFocus() else addressFocus.requestFocus()
    }
}

// The formula card: the link field's card with one input, that asks for a formula written ${…} at
// the caret of a text of the pane, which shows its value. Enter writes, Esc and a click outside
// write nothing. onConfirm says whether it wrote: when it did not, the card stays open
@Composable
fun NoteeFormulaField(
    onConfirm: (formula: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var formulaValue by remember { mutableStateOf(TextFieldValue("")) }
    val formulaFocus = remember { FocusRequester() }
    val confirm = { onConfirm(formulaValue.text) }
    val margin = with(LocalDensity.current) { BigPadding.roundToPx() }

    Popup(
        popupPositionProvider = remember(margin) { UnderOrAboveTheLine(margin) },
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            modifier = Modifier
                .width(LINK_FIELD_WIDTH)
                .onPreviewKeyEvent { event ->
                    when {
                        event.key != Key.Enter && event.key != Key.NumPadEnter && event.key != Key.Escape -> false
                        event.type != KeyEventType.KeyDown -> true
                        event.key == Key.Escape -> { onDismiss(); true }
                        else -> { confirm(); true }
                    }
                },
            shape = MenuDefaults.shape,
            color = MaterialTheme.colorScheme.primaryContainer,
            tonalElevation = MenuDefaults.TonalElevation,
            shadowElevation = MenuDefaults.ShadowElevation,
        ) {
            Column(modifier = Modifier.padding(MediumPadding)) {
                LinkInput(
                    value = formulaValue,
                    onValueChange = { formulaValue = it },
                    icon = ToolbarIconPack.MathFunction,
                    hint = Res.string.formula_field_hint,
                    focusRequester = formulaFocus,
                    imeAction = ImeAction.Done,
                    onImeAction = confirm,
                )
            }
        }
    }

    LaunchedEffect(Unit) { formulaFocus.requestFocus() }
}

// One line of the card, as the search bar draws its field: its icon, the hint while it is empty,
// the accent border while it has the focus
@Composable
private fun LinkInput(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    icon: ImageVector,
    hint: StringResource,
    focusRequester: FocusRequester,
    onFocused: (Boolean) -> Unit = {},
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    LaunchedEffect(isFocused) { onFocused(isFocused) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(DefaultBarSize)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceTint,
                shape = shape,
            )
            .background(MaterialTheme.colorScheme.surfaceVariant, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(16.dp),
        )
        Box(
            modifier = Modifier.weight(1f).padding(start = MediumPadding, end = DefaultPadding),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                singleLine = true,
                textStyle = EditorStyle().copy(color = Notee.colors.textDefault),
                cursorBrush = SolidColor(Notee.colors.textDefault),
                interactionSource = interactionSource,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = keyboardType, imeAction = imeAction),
                keyboardActions = KeyboardActions(onAny = { onImeAction() }),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.text.isEmpty()) Text(
                            text = stringResource(hint),
                            color = MaterialTheme.colorScheme.surfaceTint,
                            style = EditorStyle(),
                            maxLines = 1,
                        )
                        field()
                    }
                },
            )
        }
    }
}

// The card under the box it opens in, its left edge at the box's, kept a margin inside the window;
// above the box when there is no room under it
private class UnderOrAboveTheLine(private val margin: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = anchorBounds.left.coerceAtMost(windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
            .coerceAtMost(maxOf(0, windowSize.width - popupContentSize.width))
        val below = anchorBounds.bottom + LINE_GAP
        val y = if (below + popupContentSize.height <= windowSize.height) below else maxOf(0, anchorBounds.top - LINE_GAP - popupContentSize.height)
        return IntOffset(x, y)
    }
}

// The card is as wide as a menu with room for an address, narrower on a phone only when the
// window is
private val LINK_FIELD_WIDTH = 320.dp

private const val LINE_GAP = 4
