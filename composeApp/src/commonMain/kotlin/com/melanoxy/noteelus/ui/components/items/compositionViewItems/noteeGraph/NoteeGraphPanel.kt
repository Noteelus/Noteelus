package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.core.notee.NOTEE_GRAPH_COLORS
import com.melanoxy.noteelus.core.notee.NOTEE_GRAPH_HEIGHTS
import com.melanoxy.noteelus.core.notee.NOTEE_GRAPH_KINDS
import com.melanoxy.noteelus.core.designsystem.settings.SettingsAccentDots
import com.melanoxy.noteelus.core.designsystem.settings.SettingsAction
import com.melanoxy.noteelus.core.designsystem.settings.SettingsCard
import com.melanoxy.noteelus.core.designsystem.settings.SettingsRow
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSectionHeader
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSegmented
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSlider
import com.melanoxy.noteelus.core.designsystem.theme.BigElevation
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.common.normalizeHexColor
import com.melanoxy.noteelus.core.designsystem.theme.toNoteeColorCode
import kotlin.math.roundToInt
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_graph_color_blue
import com.melanoxy.noteelus.core.resources.composition_graph_color_gold
import com.melanoxy.noteelus.core.resources.composition_graph_color_green
import com.melanoxy.noteelus.core.resources.composition_graph_color_orange
import com.melanoxy.noteelus.core.resources.composition_graph_color_pink
import com.melanoxy.noteelus.core.resources.composition_graph_color_red
import com.melanoxy.noteelus.core.resources.composition_graph_color_teal
import com.melanoxy.noteelus.core.resources.composition_graph_color_violet
import com.melanoxy.noteelus.core.resources.composition_graph_colors
import com.melanoxy.noteelus.core.resources.composition_graph_edit_data
import com.melanoxy.noteelus.core.resources.composition_graph_height
import com.melanoxy.noteelus.core.resources.composition_graph_kind_bar
import com.melanoxy.noteelus.core.resources.composition_graph_kind_line
import com.melanoxy.noteelus.core.resources.composition_graph_kind_pie
import com.melanoxy.noteelus.core.resources.composition_graph_no_title
import com.melanoxy.noteelus.core.resources.composition_graph_series
import com.melanoxy.noteelus.core.resources.composition_graph_settings
import com.melanoxy.noteelus.core.resources.composition_graph_slice
import com.melanoxy.noteelus.core.resources.composition_graph_title
import com.melanoxy.noteelus.core.resources.composition_graph_type
import com.melanoxy.noteelus.core.resources.composition_menu_delete
import org.jetbrains.compose.resources.stringResource

// Below this window width the panel is a sheet at the bottom of the window, as wide as it: a phone
private val SheetWindowWidth = 600.dp
private val PanelWidth = 340.dp
private val PanelShape = RoundedCornerShape(12.dp)
private val SheetShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)

// The settings panel of a graph, anchored to the box it is placed in: under it, or over it when the
// window has no room below. It opens and closes as the app's menus do, fading and growing from its
// corner, or sliding up as a sheet on a phone. Esc and a click outside close it
@Composable
fun NoteeGraphPanel(
    isOpen: Boolean,
    settings: NoteeGraphSettingsUiState,
    onEditData: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onClose: () -> Unit,
) {
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = isOpen
    if (!visibility.currentState && !visibility.targetState) return

    val density = LocalDensity.current
    val isSheet = with(density) { LocalWindowInfo.current.containerSize.width.toDp() } < SheetWindowWidth
    // Clear of the ring drawn around the graph while its panel is open
    val gap = with(density) { 12.dp.roundToPx() }
    val panelFocus = remember { FocusRequester() }
    var isTitleFocused by remember { mutableStateOf(false) }
    var isPanelFocused by remember { mutableStateOf(false) }
    Popup(
        popupPositionProvider = if (isSheet) SheetPosition else BelowOrAbove(gap),
        onDismissRequest = onClose,
        properties = PopupProperties(focusable = true),
    ) {
        AnimatedVisibility(
            visibleState = visibility,
            enter = if (isSheet) slideInVertically(tween(220)) { it } + fadeIn(tween(220))
            else fadeIn(tween(120)) + scaleIn(tween(120), initialScale = 0.8f, transformOrigin = TransformOrigin(1f, 0f)),
            exit = if (isSheet) slideOutVertically(tween(160)) { it } + fadeOut(tween(160))
            else fadeOut(tween(75)) + scaleOut(tween(75), targetScale = 0.8f, transformOrigin = TransformOrigin(1f, 0f)),
        ) {
            val shape = if (isSheet) SheetShape else PanelShape
            Box(
                Modifier
                    .then(if (isSheet) Modifier.fillMaxWidth() else Modifier.width(PanelWidth))
                    .heightIn(max = with(density) { (LocalWindowInfo.current.containerSize.height * 0.85f).toDp() })
                    .padding(if (isSheet) 0.dp else 4.dp)
                    .shadow(BigElevation, shape)
                    .clip(shape)
                    .background(Notee.colors.screenBg)
                    .border(0.5.dp, Notee.colors.border, shape)
                    .onFocusChanged { isPanelFocused = it.hasFocus }
                    .focusRequester(panelFocus)
                    .focusTarget()
                    .onPreviewKeyEvent { event ->
                        when {
                            event.key == Key.Escape && event.type == KeyEventType.KeyDown -> {
                                onClose()
                                true
                            }
                            !isTitleFocused &&
                                !event.isCtrlPressed &&
                                !event.isMetaPressed &&
                                !event.isAltPressed &&
                                (event.key == Key.Backspace || event.key == Key.Delete) &&
                                onDelete != null -> {
                                if (event.type == KeyEventType.KeyDown) {
                                    onClose()
                                    onDelete()
                                }
                                true
                            }
                            else -> false
                        }
                    }
            ) {
                LaunchedEffect(Unit) {
                    if (!isPanelFocused && !isTitleFocused) runCatching { panelFocus.requestFocus() }
                    withFrameNanos { }
                    if (!isPanelFocused && !isTitleFocused) runCatching { panelFocus.requestFocus() }
                }
                // A sheet has the grip of one, and keeps clear of the phone's bars and keyboard
                Column(if (isSheet) Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)) else Modifier) {
                    if (isSheet) Box(
                        Modifier.align(Alignment.CenterHorizontally)
                            .padding(top = 8.dp)
                            .size(width = 36.dp, height = 4.dp)
                            .background(Notee.colors.textHint.copy(alpha = 0.5f), CircleShape)
                    )
                    GraphSettings(
                        settings = settings,
                        onEditData = onEditData,
                        onDelete = onDelete?.let { delete ->
                            {
                                onClose()
                                delete()
                            }
                        },
                        onTitleFocusChange = { isTitleFocused = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun GraphSettings(
    settings: NoteeGraphSettingsUiState,
    onEditData: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onTitleFocusChange: (Boolean) -> Unit = {},
) {
    Column(
        Modifier.verticalScroll(rememberScrollState())
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
    ) {
        SettingsSectionHeader(stringResource(Res.string.composition_graph_settings))
        SettingsCard(
            {
                SettingsRow(label = stringResource(Res.string.composition_graph_type), below = {
                    SettingsSegmented(
                        options = listOf(
                            stringResource(Res.string.composition_graph_kind_line),
                            stringResource(Res.string.composition_graph_kind_bar),
                            stringResource(Res.string.composition_graph_kind_pie),
                        ),
                        selectedIndex = NOTEE_GRAPH_KINDS.indexOf(settings.kind),
                        onSelect = { index -> settings.onKind(NOTEE_GRAPH_KINDS[index]) },
                    )
                })
            },
            {
                SettingsRow(label = stringResource(Res.string.composition_graph_title), below = {
                    TitleField(settings.title, settings.onTitle, onTitleFocusChange)
                })
            },
            { HeightRow(settings.height, settings.onHeight, NOTEE_GRAPH_HEIGHTS) },
        )

        if (settings.series.isNotEmpty()) {
            SettingsSectionHeader(stringResource(Res.string.composition_graph_colors))
            val swatches = NOTEE_GRAPH_COLORS.map { name -> noteeGraphColorOf(name)!! to stringResource(colorNameOf(name)) }
            val isPie = settings.kind == "pie"
            SettingsCard(*settings.series.mapIndexed { rank, series ->
                @Composable {
                    SettingsRow(
                        label = series.label.ifEmpty {
                            stringResource(if (isPie) Res.string.composition_graph_slice else Res.string.composition_graph_series, rank + 1)
                        },
                        trailing = {
                            SettingsAccentDots(
                                swatches = swatches,
                                selectedIndex = NOTEE_GRAPH_COLORS.indexOf(series.color),
                                onSelect = { index -> settings.onColor(rank, NOTEE_GRAPH_COLORS[index]) },
                                selectedCustomHex = normalizeHexColor(series.color),
                                onSelectCustomHex = { hex -> settings.onColor(rank, toNoteeColorCode(hex) ?: hex) },
                            )
                        },
                    )
                }
            }.toTypedArray())
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsAction(stringResource(Res.string.composition_graph_edit_data), onClick = onEditData)
            if (onDelete != null) {
                SettingsAction(
                    text = stringResource(Res.string.composition_menu_delete),
                    color = Notee.colors.error,
                    onClick = onDelete,
                )
            }
        }
    }
}

// The title, typed in place. While it has the focus it keeps what is typed, as written or not:
// the note's title comes back into it when it loses the focus, as after an Annuler
@Composable
internal fun TitleField(title: String, onTitle: (String) -> Unit, onFocusChange: ((Boolean) -> Unit)? = null) {
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    var value by remember { mutableStateOf(TextFieldValue(title, TextRange(title.length))) }
    LaunchedEffect(title, isFocused) {
        if (!isFocused && value.text != title) value = TextFieldValue(title, TextRange(title.length))
    }
    val shape = RoundedCornerShape(8.dp)
    val style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Normal, color = Notee.colors.text)
    BasicTextField(
        value = value,
        onValueChange = { typed ->
            // A backtick would make the fence line no fence at all: it is not typed
            if ('`' in typed.text) return@BasicTextField
            val isChanged = typed.text != value.text
            value = typed
            if (isChanged) onTitle(typed.text)
        },
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(Notee.colors.accent),
        interactionSource = interaction,
        modifier = Modifier.fillMaxWidth().then(
            if (onFocusChange != null) Modifier.onFocusChanged { onFocusChange(it.isFocused) } else Modifier
        ),
        decorationBox = { field ->
            Box(
                Modifier.fillMaxWidth()
                    .clip(shape)
                    .background(Notee.colors.insetBg)
                    .border(1.dp, if (isFocused) Notee.colors.focus else Notee.colors.border, shape)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                if (value.text.isEmpty()) Text(stringResource(Res.string.composition_graph_no_title), style = style.copy(color = Notee.colors.textHint))
                field()
            }
        },
    )
}

// The height, in steps of 10 dp. A drag is one burst of writes, so one step of Annuler
@Composable
internal fun HeightRow(height: Int, onHeight: (Int, Any) -> Unit, range: IntRange) {
    var burst by remember { mutableStateOf<Any?>(null) }
    // What the knob shows while it is dragged, ahead of the note
    var dragged by remember { mutableStateOf<Int?>(null) }
    val shown = dragged ?: height
    SettingsRow(
        label = stringResource(Res.string.composition_graph_height),
        trailing = {
            Text(
                "$shown",
                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
            )
        },
        below = {
            SettingsSlider(
                value = shown.toFloat(),
                range = range.first.toFloat()..range.last.toFloat(),
                onValueChangeFinished = {
                    burst = null
                    dragged = null
                },
            ) { value ->
                val stepped = ((value / 10f).roundToInt() * 10).coerceIn(range)
                if (stepped == shown) return@SettingsSlider
                dragged = stepped
                onHeight(stepped, burst ?: Any().also { burst = it })
            }
        },
    )
}

internal fun colorNameOf(name: String) = when (name) {
    "orange" -> Res.string.composition_graph_color_orange
    "blue" -> Res.string.composition_graph_color_blue
    "gold" -> Res.string.composition_graph_color_gold
    "green" -> Res.string.composition_graph_color_green
    "violet" -> Res.string.composition_graph_color_violet
    "pink" -> Res.string.composition_graph_color_pink
    "teal" -> Res.string.composition_graph_color_teal
    else -> Res.string.composition_graph_color_red
}

// Under the anchor, its right edges lined up, or over it when the window has no room below, or as
// low as the window lets it
internal class BelowOrAbove(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = (anchorBounds.right - popupContentSize.width).coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width))
        val below = anchorBounds.bottom + gap
        val above = anchorBounds.top - gap - popupContentSize.height
        val y = when {
            below + popupContentSize.height <= windowSize.height -> below
            above >= 0 -> above
            else -> maxOf(0, windowSize.height - popupContentSize.height)
        }
        return IntOffset(x, y)
    }
}

// At the bottom of the window, from its left edge
internal object SheetPosition : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
        IntOffset(0, maxOf(0, windowSize.height - popupContentSize.height))
}
