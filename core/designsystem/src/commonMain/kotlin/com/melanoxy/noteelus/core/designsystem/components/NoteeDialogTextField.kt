package com.melanoxy.noteelus.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Eye
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.EyeOff
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_hide_password
import com.melanoxy.noteelus.core.resources.a11y_show_password
import org.jetbrains.compose.resources.stringResource

/**
 * Swiss Sheet dialog input field with optional top label, crisp bordered box,
 * subtle focus halo, and built-in password visibility toggle.
 */
@Composable
fun NoteeDialogTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    isError: Boolean = false,
    isPassword: Boolean = false,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    textStyle: TextStyle? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    onEnter: (() -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    DialogTextFieldSetup(
        isEmpty = value.isEmpty(),
        modifier = modifier,
        label = label,
        placeholder = placeholder,
        enabled = enabled,
        isError = isError,
        isPassword = isPassword,
        singleLine = singleLine,
        textStyle = textStyle,
        onEnter = onEnter,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
    ) { setup ->
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = setup.modifier,
            enabled = enabled,
            readOnly = readOnly,
            singleLine = singleLine,
            maxLines = maxLines,
            minLines = minLines,
            textStyle = setup.textStyle,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            interactionSource = setup.interactionSource,
            cursorBrush = SolidColor(Notee.colors.accent),
            visualTransformation = setup.visualTransformation,
            decorationBox = setup.decorationBox,
        )
    }
}

/**
 * [TextFieldValue] overload of [NoteeDialogTextField] for cursor-preserving inputs such as formatted keys.
 */
@Composable
fun NoteeDialogTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    isError: Boolean = false,
    isPassword: Boolean = false,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    textStyle: TextStyle? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    onEnter: (() -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    DialogTextFieldSetup(
        isEmpty = value.text.isEmpty(),
        modifier = modifier,
        label = label,
        placeholder = placeholder,
        enabled = enabled,
        isError = isError,
        isPassword = isPassword,
        singleLine = singleLine,
        textStyle = textStyle,
        onEnter = onEnter,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
    ) { setup ->
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = setup.modifier,
            enabled = enabled,
            readOnly = readOnly,
            singleLine = singleLine,
            maxLines = maxLines,
            minLines = minLines,
            textStyle = setup.textStyle,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            interactionSource = setup.interactionSource,
            cursorBrush = SolidColor(Notee.colors.accent),
            visualTransformation = setup.visualTransformation,
            decorationBox = setup.decorationBox,
        )
    }
}

/** What the two [NoteeDialogTextField] overloads hand to their `BasicTextField`. */
private class DialogTextFieldParts(
    val modifier: Modifier,
    val textStyle: TextStyle,
    val interactionSource: MutableInteractionSource,
    val visualTransformation: VisualTransformation,
    val decorationBox: @Composable (innerTextField: @Composable () -> Unit) -> Unit,
)

@Composable
private fun DialogTextFieldSetup(
    isEmpty: Boolean,
    modifier: Modifier,
    label: String?,
    placeholder: String?,
    enabled: Boolean,
    isError: Boolean,
    isPassword: Boolean,
    singleLine: Boolean,
    textStyle: TextStyle?,
    onEnter: (() -> Unit)?,
    leadingIcon: (@Composable () -> Unit)?,
    trailingIcon: (@Composable () -> Unit)?,
    field: @Composable (DialogTextFieldParts) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    var passwordVisible by remember { mutableStateOf(false) }
    LaunchedEffect(isEmpty) {
        if (isEmpty) passwordVisible = false
    }

    val effectiveStyle = (textStyle ?: NoteeStyle().copy(
        fontSize = 14.sp,
        lineHeight = if (singleLine) 18.sp else 20.sp,
        fontWeight = FontWeight.Normal,
    )).copy(color = if (enabled) Notee.colors.text else Notee.colors.textMuted)
    val visualTransformation = if (isPassword && !passwordVisible) PasswordVisualTransformation() else VisualTransformation.None

    field(
        DialogTextFieldParts(
            modifier = modifier
                .fillMaxWidth()
                .hoverable(interactionSource)
                .enterKeyModifier(onEnter),
            textStyle = effectiveStyle,
            interactionSource = interactionSource,
            visualTransformation = visualTransformation,
            decorationBox = { innerTextField ->
                DialogTextFieldFrame(
                    label = label,
                    placeholder = placeholder,
                    isEmpty = isEmpty,
                    enabled = enabled,
                    isFocused = isFocused,
                    isHovered = isHovered,
                    isError = isError,
                    isPassword = isPassword,
                    passwordVisible = passwordVisible,
                    onTogglePassword = { passwordVisible = !passwordVisible },
                    leadingIcon = leadingIcon,
                    trailingIcon = trailingIcon,
                    innerTextField = innerTextField,
                )
            },
        )
    )
}

private fun Modifier.enterKeyModifier(onEnter: (() -> Unit)?): Modifier {
    if (onEnter == null) return this
    return onPreviewKeyEvent { event ->
        val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
        if (isEnter && !event.isShiftPressed && !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed) {
            if (event.type == KeyEventType.KeyDown) onEnter()
            true
        } else {
            false
        }
    }
}

@Composable
private fun DialogTextFieldFrame(
    label: String?,
    placeholder: String?,
    isEmpty: Boolean,
    enabled: Boolean,
    isFocused: Boolean,
    isHovered: Boolean,
    isError: Boolean,
    isPassword: Boolean,
    passwordVisible: Boolean,
    onTogglePassword: () -> Unit,
    leadingIcon: (@Composable () -> Unit)?,
    trailingIcon: (@Composable () -> Unit)?,
    innerTextField: @Composable () -> Unit,
) {
    val labelColor = when {
        isError -> Notee.colors.error
        isFocused -> Notee.colors.accent
        Notee.colors.isDark -> Notee.colors.text
        else -> Notee.colors.textSecondary
    }
    val borderColor = when {
        isError -> Notee.colors.error
        isFocused -> Notee.colors.accent
        isHovered && enabled -> Notee.colors.textMuted.copy(alpha = 0.45f)
        else -> Notee.colors.border
    }
    val haloColor = if (isError) Notee.colors.error.copy(alpha = 0.22f) else Notee.colors.accent.copy(alpha = 0.22f)
    val boxBackground = when {
        !enabled -> Notee.colors.insetBg
        isFocused -> Notee.colors.dialogBg
        else -> Notee.colors.insetBgSoft
    }
    val shape = RoundedCornerShape(8.dp)

    Column(modifier = Modifier.fillMaxWidth()) {
        if (label != null) {
            Text(
                text = label,
                style = NoteeStyle().copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = labelColor,
                ),
            )
            Spacer(Modifier.height(5.dp))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 38.dp)
                .then(
                    if (isFocused || isError) {
                        Modifier.drawBehind {
                            val expand = 2.5.dp.toPx()
                            val radius = 10.5.dp.toPx()
                            drawRoundRect(
                                color = haloColor,
                                topLeft = Offset(-expand, -expand),
                                size = Size(size.width + expand * 2f, size.height + expand * 2f),
                                cornerRadius = CornerRadius(radius, radius),
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .clip(shape)
                .background(boxBackground)
                .border(if (isFocused || isError) 1.5.dp else 1.dp, borderColor, shape)
                .padding(
                    start = if (leadingIcon != null) 9.dp else 11.dp,
                    end = if (isPassword || trailingIcon != null) 6.dp else 11.dp,
                    top = 8.dp,
                    bottom = 8.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Box(modifier = Modifier.padding(end = 7.dp)) {
                    leadingIcon()
                }
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (isEmpty && placeholder != null) {
                    Text(
                        text = placeholder,
                        style = NoteeStyle().copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Normal,
                            color = Notee.colors.textHint,
                        ),
                    )
                }
                innerTextField()
            }
            if (isPassword) {
                val eyeInteraction = remember { MutableInteractionSource() }
                val eyeHovered by eyeInteraction.collectIsHoveredAsState()
                Box(
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .size(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (eyeHovered) Notee.colors.menuLit else Color.Transparent)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .hoverable(eyeInteraction)
                        .clickable(
                            interactionSource = eyeInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = onTogglePassword,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (passwordVisible) ActionbarIconPack.EyeOff else ActionbarIconPack.Eye,
                        contentDescription = stringResource(
                            if (passwordVisible) Res.string.a11y_hide_password else Res.string.a11y_show_password
                        ),
                        tint = Notee.colors.textMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            } else if (trailingIcon != null) {
                Box(modifier = Modifier.padding(start = 6.dp, end = 4.dp)) {
                    trailingIcon()
                }
            }
        }
    }
}
