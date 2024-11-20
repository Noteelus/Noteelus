package com.melanoxy.noteelus.ui.components.screens.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.ui.components.codeDetector.model.CodeLang
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeThemeType
import com.melanoxy.noteelus.ui.components.codeDetector.utils.parseCodeAsAnnotatedString
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItem
import com.melanoxy.noteelus.ui.components.navigation.Navigator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class EditorViewModel : ViewModel(), KoinComponent {

    // ---- DI ----
    private val navigator: Navigator by inject()
    private val noteeManager: NoteeManager by inject()

    // ---- TEST ----


    // ---- PRIVATE MEMBERS ----

    private val editorParser = PrettifyParser()
    private val editorTheme = if(noteeManager.isPlatformInDarkMode()) CodeThemeType.NoteeDark.theme else CodeThemeType.NoteeLight.theme

    val text = """
    # Big Title
    ## Medium Title
    ### Default Title
    ---
    |My Quote
    @var-edit-str{val1 = "initiale value"}
    @graph-xy{"My title";"My label" = "xUnitLabel"=[0,1,2,3] & "yUnitLabel"=[1,2,3,4]}
    @media-img{"My legend" = c:/myfolder/myfile.jpg}
    this is my ${'$'}val1 !!
    the total is ${'$'}{2 * 4}
    <red::my colored text>
    -> this is a symbol - > but this is not
    /* strikethrough text */
    """.trimIndent()

    private var annotatedString = parseCodeAsAnnotatedString(
        parser = editorParser,
        theme = editorTheme,
        lang = CodeLang.Notee,
        code = text
    )

    private val editorTextValueMutableStateFlow = MutableStateFlow(TextFieldValue(annotatedString))

    private val editorTextValueStateFlow = editorTextValueMutableStateFlow.asStateFlow()

    private val textSelectionMutableState = MutableStateFlow(TextRange(0, 0))
    private val textSelectionStateFlow = textSelectionMutableState.asStateFlow()

    private val toolbarItems = emptyList<ToolbarItem>() /*listOf(

        ToolbarItem(
            icon = NoteeIconPack.ArrowBack,
            labelResourceId = Res.string.toolbar_undo,
            action = { onToolbarItemAction(ToolbarItemAction.OnUndoButtonClicked) }
        ),
        ToolbarItem(
            icon = NoteeIconPack.ArrowForward,
            labelResourceId = Res.string.toolbar_redo,
            action = { onToolbarItemAction(ToolbarItemAction.OnRedoButtonClicked) }
        ),
        ToolbarItem(
            isSpacer = true
        ),
        ToolbarItem(
            icon = NoteeIconPack.Bold,
            labelResourceId = Res.string.toolbar_bold,
            action = { onToolbarItemAction(ToolbarItemAction.OnBoldButtonClicked) }
        ),
        ToolbarItem(
            icon = NoteeIconPack.Italic,
            labelResourceId = Res.string.toolbar_italic,
            action = { onToolbarItemAction(ToolbarItemAction.OnItalicButtonClicked) }
        ),
        ToolbarItem(
            icon = NoteeIconPack.Underline,
            labelResourceId = Res.string.toolbar_underline,
            action = { onToolbarItemAction(ToolbarItemAction.OnUnderlineButtonClicked) }
        ),
        ToolbarItem(
            icon = NoteeIconPack.Eraser,
            labelResourceId = Res.string.toolbar_remove_syntax,
            action = { onToolbarItemAction(ToolbarItemAction.OnRemoveSyntaxClicked) }
        ),
        ToolbarItem(
            isSpacer = true
        ),
        ToolbarItem(
            icon = NoteeIconPack.ColorFilter,
            labelResourceId = Res.string.toolbar_text_color,
            dropdownItems = listOf(
                DropDownItem(
                    icon = NoteeIconPack.InnerShadowBottomLeft,
                    iconTint = PhoenixRedColor,
                    labelResourceId = Res.string.toolbar_color_red,
                    action = {
                        onToolbarItemAction(
                            ToolbarItemAction.OnColorTextButtonClicked(
                                ToolbarColorSelection.Red
                            )
                        )
                    }
                ),
                DropDownItem(
                    icon = NoteeIconPack.InnerShadowBottomLeft,
                    iconTint = ForestGreenColor,
                    labelResourceId = Res.string.toolbar_color_green,
                    action = {
                        onToolbarItemAction(
                            ToolbarItemAction.OnColorTextButtonClicked(
                                ToolbarColorSelection.Green
                            )
                        )
                    }
                ),
                DropDownItem(
                    icon = NoteeIconPack.InnerShadowBottomLeft,
                    iconTint = ElectricBlueColor,
                    labelResourceId = Res.string.toolbar_color_blue,
                    action = {
                        onToolbarItemAction(
                            ToolbarItemAction.OnColorTextButtonClicked(
                                ToolbarColorSelection.Blue
                            )
                        )
                    }
                )
            )
        ),
        ToolbarItem(
            icon = NoteeIconPack.ColorSwatch,
            labelResourceId = Res.string.toolbar_highlight_color,
            dropdownItems = listOf(
                DropDownItem(
                    icon = NoteeIconPack.InnerShadowBottomLeft,
                    iconTint = PhoenixRedColor,
                    labelResourceId = Res.string.toolbar_color_red,
                    action = {
                        onToolbarItemAction(
                            ToolbarItemAction.OnHighlightTextButtonClicked(
                                ToolbarColorSelection.Red
                            )
                        )
                    }
                ),
                DropDownItem(
                    icon = NoteeIconPack.InnerShadowBottomLeft,
                    iconTint = ForestGreenColor,
                    labelResourceId = Res.string.toolbar_color_green,
                    action = {
                        onToolbarItemAction(
                            ToolbarItemAction.OnHighlightTextButtonClicked(
                                ToolbarColorSelection.Green
                            )
                        )
                    }
                ),
                DropDownItem(
                    icon = NoteeIconPack.InnerShadowBottomLeft,
                    iconTint = ElectricBlueColor,
                    labelResourceId = Res.string.toolbar_color_blue,
                    action = {
                        onToolbarItemAction(
                            ToolbarItemAction.OnHighlightTextButtonClicked(
                                ToolbarColorSelection.Blue
                            )
                        )
                    }
                )
            )
        ),
        ToolbarItem(
            isSpacer = true
        ),
        ToolbarItem(
            icon = NoteeIconPack.TextSize,
            labelResourceId = Res.string.toolbar_text_size,
            dropdownItems = listOf(
                DropDownItem(
                    labelResourceId = Res.string.toolbar_heading_1,
                    action = { onToolbarItemAction(ToolbarItemAction.OnHeadingButtonClicked(1)) }
                ),
                DropDownItem(
                    labelResourceId = Res.string.toolbar_heading_2,
                    action = { onToolbarItemAction(ToolbarItemAction.OnHeadingButtonClicked(2)) }
                ),
                DropDownItem(
                    labelResourceId = Res.string.toolbar_heading_3,
                    action = { onToolbarItemAction(ToolbarItemAction.OnHeadingButtonClicked(3)) }
                ),
                DropDownItem(
                    labelResourceId = Res.string.toolbar_heading_normal,
                    action = { onToolbarItemAction(ToolbarItemAction.OnHeadingButtonClicked(0)) }
                ),
            )
        ),
        ToolbarItem(
            icon = NoteeIconPack.Blockquote,
            labelResourceId = Res.string.toolbar_blockquote,
            action = { onToolbarItemAction(ToolbarItemAction.OnBlockquoteButtonClicked) }
        ),
        ToolbarItem(
            icon = NoteeIconPack.Checkbox,
            labelResourceId = Res.string.toolbar_checkbox,
            action = { onToolbarItemAction(ToolbarItemAction.OnCheckBoxButtonClicked) }
        ),
        ToolbarItem(
            icon = NoteeIconPack.SourceCode,
            labelResourceId = Res.string.toolbar_collapsed_section,
            action = { onToolbarItemAction(ToolbarItemAction.OnCollapsedSectionButtonClicked) }
        ),
        ToolbarItem(
            isSpacer = true
        ),
        ToolbarItem(
            icon = NoteeIconPack.Polaroid,
            labelResourceId = Res.string.toolbar_media,
            action = { onToolbarItemAction(ToolbarItemAction.OnMediaButtonClicked) }
        ),
        ToolbarItem(
            icon = NoteeIconPack.Prompt,
            labelResourceId = Res.string.toolbar_code,
            action = { onToolbarItemAction(ToolbarItemAction.OnCodeButtonClicked) }
        ),
        ToolbarItem(
            icon = NoteeIconPack.ChartDots,
            labelResourceId = Res.string.toolbar_graph,
            action = { onToolbarItemAction(ToolbarItemAction.OnGraphButtonClicked) }
        ),
        ToolbarItem(
            icon = NoteeIconPack.TableRow,
            labelResourceId = Res.string.toolbar_table,
            action = { onToolbarItemAction(ToolbarItemAction.OnTableButtonClicked) }
        ),
        ToolbarItem(
            isSpacer = true
        ),
        ToolbarItem(
            icon = NoteeIconPack.Paperclip,
            labelResourceId = Res.string.toolbar_join_file,
            action = { onToolbarItemAction(ToolbarItemAction.OnJoinFileButtonClicked) }
        ),
    )*/

    // ---- SCREEN USE ----
    val uiState = EditorUiState(
        editorTextFieldValueStateFlow = editorTextValueStateFlow,
        toolbarItemList = MutableStateFlow(toolbarItems)
    )

    fun onBack() {

        /*viewModelScope.launch {
            navigator.navigateBack()
        }*/

        /*editorTextValueMutableStateFlow.value = editorTextValueStateFlow.value.copy(
            selection = textSelectionStateFlow.value,
            annotatedString = parseCodeAsAnnotatedString(
                parser = editorParser,
                theme = editorTheme,
                lang = CodeLang.Notee,
                code = insertSymbolsAtRange(
                    text = text,
                    overrideSelectionMode = OverrideSelectionMode.BETWEEN_RANGE,
                    noteeSyntaxType = NoteeSyntaxType.AngleBrackets,
                    range = textSelectionStateFlow.value
                )
            )
        )*/

    }

    fun onEditorTextFieldValueChange(editorTextFieldValue: TextFieldValue) {

       annotatedString = parseCodeAsAnnotatedString(
            parser = editorParser,
            theme = editorTheme,
            lang = CodeLang.Notee,
            code = editorTextFieldValue.text
        )

        editorTextValueMutableStateFlow.value = editorTextFieldValue.copy(
            annotatedString = annotatedString
        )

    }

    /*private fun onToolbarItemAction(toolbarItemAction: ToolbarItemAction) {

        when (toolbarItemAction) {
            else -> {
                println(toolbarItemAction.toString())
                //viewModelScope.launch {
                noteeManager.triggerCogTelSnackBar(toolbarItemAction.toString())
                // }

            }
        }

    }*/


    //Inserts symbols at specified range in text
    /*private fun insertSymbolsAtRange(
        text: String,
        overrideSelectionMode: OverrideSelectionMode,
        noteeSyntaxType: NoteeSyntaxType,
        range: TextRange,
        parameter: String = ""
    ): String {
        require(range.min >= 0 && range.max <= text.length) {
            "Range indices out of bounds: min=${range.min}, max=${range.max}, text length=${text.length}"
        }

        return when (overrideSelectionMode) {
            OverrideSelectionMode.AT_SINGLE_POSITION -> {
                require(range.start == range.end) {
                    "Single position marking requires start and end to be the same: start=${range.start}, end=${range.end}"
                }
                text.substring(0, range.start) +
                        noteeSyntaxType.getOpenSymbol(parameter) +
                        text.substring(range.start)
            }

            OverrideSelectionMode.BETWEEN_RANGE -> {
                text.substring(0, range.min) +
                        noteeSyntaxType.getOpenSymbol(parameter) +
                        text.substring(range.min, range.max) +
                        noteeSyntaxType.getCloseSymbol(parameter) +
                        text.substring(range.max)
            }
        }
    }*/


}