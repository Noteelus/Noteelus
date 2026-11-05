package com.melanoxy.noteelus.ui.screens.composition

import kotlinx.coroutines.launch
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.repository.noteRepository.EditKind
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.notee.NOTEE_CONTAINER_DIRECTIVES
import com.melanoxy.noteelus.notee.NOTEE_INLINE_DIRECTIVES
import com.melanoxy.noteelus.notee.NOTEE_LINE_DIRECTIVES
import com.melanoxy.noteelus.notee.NOTEE_VERSION
import com.melanoxy.noteelus.notee.NoteeBlock
import com.melanoxy.noteelus.notee.NoteeContainerProblem
import com.melanoxy.noteelus.notee.NoteeDirectiveProblem
import com.melanoxy.noteelus.notee.NoteeField
import com.melanoxy.noteelus.notee.NoteeFieldCard
import com.melanoxy.noteelus.notee.NoteeGraphChipKind
import com.melanoxy.noteelus.notee.isNamedAsASetting
import com.melanoxy.noteelus.notee.isNoteeBoxMark
import com.melanoxy.noteelus.notee.isNoteeLineEnd
import com.melanoxy.noteelus.notee.isNoteeLineStart
import com.melanoxy.noteelus.notee.isNoteeOfANewerVersion
import com.melanoxy.noteelus.notee.isUnknownNoteeComponent
import com.melanoxy.noteelus.notee.noteeDirectiveAt
import com.melanoxy.noteelus.notee.noteeFieldValueOf
import com.melanoxy.noteelus.notee.noteeFirstLineStart
import com.melanoxy.noteelus.notee.noteeGraphKindOf
import com.melanoxy.noteelus.notee.noteeGraphTitleOf
import com.melanoxy.noteelus.notee.noteeVersionOf
import com.melanoxy.noteelus.notee.parseNoteeBlocks
import com.melanoxy.noteelus.notee.readNoteeCallout
import com.melanoxy.noteelus.notee.readNoteeField
import com.melanoxy.noteelus.notee.readNoteeGraph
import com.melanoxy.noteelus.notee.withoutNoteeSettings
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeThemeType
import com.melanoxy.noteelus.ui.components.codeDetector.utils.parseCodeAsAnnotatedString
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphChipUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphItem
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList.NoteeListItemUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList.NoteeListUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.NoteeTableColumnUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.NoteeTableUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.NoteeTableWarning
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleSize
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeVariableUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeVariableWarning
import com.melanoxy.noteelus.ui.components.items.trafficLightControls.WindowControlAction
import com.melanoxy.noteelus.ui.components.items.trafficLightControls.WindowControlButtonStateItem
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ExpandTraffic
import com.melanoxy.noteelus.ui.icons.noteeiconpack.MinimizeTraffic
import com.melanoxy.noteelus.ui.theme.AmberGoldColor
import com.melanoxy.noteelus.ui.theme.CoralOrangeColor
import com.melanoxy.noteelus.ui.theme.TitaniumGrayColor
import com.melanoxy.noteelus.utils.generateDistinctNoteeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_banner_newer_version
import noteelus.composeapp.generated.resources.composition_error_cannot_show
import noteelus.composeapp.generated.resources.composition_error_container_never_closed
import noteelus.composeapp.generated.resources.composition_error_container_nothing_to_close
import noteelus.composeapp.generated.resources.composition_error_container_too_deep
import noteelus.composeapp.generated.resources.composition_error_directive_not_a_name
import noteelus.composeapp.generated.resources.composition_error_directive_not_in_a_name
import noteelus.composeapp.generated.resources.composition_error_directive_not_in_a_value
import noteelus.composeapp.generated.resources.composition_error_directive_text_after
import noteelus.composeapp.generated.resources.composition_error_directive_unclosed_attributes
import noteelus.composeapp.generated.resources.composition_error_directive_unclosed_label
import noteelus.composeapp.generated.resources.composition_error_directive_unclosed_quote
import noteelus.composeapp.generated.resources.composition_error_field_quotes_inside_value
import noteelus.composeapp.generated.resources.composition_error_field_without_value
import noteelus.composeapp.generated.resources.composition_error_unclosed_fence
import noteelus.composeapp.generated.resources.composition_graph_chip_decimal_comma
import noteelus.composeapp.generated.resources.composition_graph_chip_different_lengths
import noteelus.composeapp.generated.resources.composition_graph_chip_list_expected
import noteelus.composeapp.generated.resources.composition_graph_chip_no_x_line
import noteelus.composeapp.generated.resources.composition_graph_chip_no_y_line
import noteelus.composeapp.generated.resources.composition_graph_chip_not_a_number
import noteelus.composeapp.generated.resources.composition_graph_chip_other_line
import noteelus.composeapp.generated.resources.composition_graph_chip_second_x_line
import noteelus.composeapp.generated.resources.composition_graph_chip_unclosed_list
import noteelus.composeapp.generated.resources.composition_hint_container_directive
import noteelus.composeapp.generated.resources.composition_hint_inline_directive
import noteelus.composeapp.generated.resources.composition_hint_line_directive
import noteelus.composeapp.generated.resources.composition_hint_unknown_component
import noteelus.composeapp.generated.resources.composition_warning_setting_first
import noteelus.composeapp.generated.resources.composition_warning_table_without_name
import noteelus.composeapp.generated.resources.composition_warning_word_ignored
import noteelus.composeapp.generated.resources.window_control_button_collapse_composition_screen
import noteelus.composeapp.generated.resources.window_control_button_maximize_minimize_composition_screen
import org.jetbrains.compose.resources.StringResource
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class CompositionViewModel(
    // How a note is read into its parts, for a test to slow it down
    private val parseNote: (String) -> List<NoteeBlock> = ::parseNoteeBlocks
) : ViewModel(), KoinComponent {

    // ---- DI ----
    private val noteRepository: NoteRepository by inject()
    private val noteeManager: NoteeManager by inject()
    private val userPreferencesRepository: UserPreferencesRepository by inject()
    private val noteEditorSession = noteRepository.noteEditorSession

    // The Mac's pin, kept on this device with the other settings
    private val alwaysOnTopStateFlow = userPreferencesRepository.userPreferencesFlow
        .map { it.noteeIsAlwaysOnTop }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // Colours the code blocks, off the main thread: the editor keeps its own parser for itself
    private val codeParser by lazy { PrettifyParser() }

    private val windowControlButtonListInitial = listOf(

        WindowControlButtonStateItem(color = CoralOrangeColor.copy(alpha = 0.7f),
            colorHover = CoralOrangeColor,
            iconImageVector = NoteeIconPack.CaretRight,
            contentDescriptionResourceId = Res.string.window_control_button_collapse_composition_screen,
            onClick = { onWindowControlActionClick(WindowControlAction.OnFoldCompositionScreenClick) }),

        WindowControlButtonStateItem(color = AmberGoldColor.copy(alpha = 0.7f),
            colorHover = AmberGoldColor,
            iconImageVector = NoteeIconPack.ExpandTraffic,
            contentDescriptionResourceId = Res.string.window_control_button_maximize_minimize_composition_screen,
            onClick = { onWindowControlActionClick(WindowControlAction.OnToggleCompositionScreenExpansionClick) }),

        )

    private fun onWindowControlActionClick(windowCtrlActionClick: WindowControlAction) {

        when (windowCtrlActionClick) {
            WindowControlAction.OnToggleCompositionScreenExpansionClick -> {
                noteeManager.toggleIsCompositionScreenMaximized()
            }

            WindowControlAction.OnFoldCompositionScreenClick -> {
                noteeManager.toggleIsSecondScreenToFold()
            }

        }

    }

    // Esc on the desktop. It only leaves: a second Esc before the screen follows must not come back
    private fun onLeaveFullScreen() {
        if (noteeManager.isCompositionScreenMaximizedStateFlow.value) {
            noteeManager.toggleIsCompositionScreenMaximized()
        }
    }

    // The :::details sections opened or closed in the pane, each by the note it is in and its rank
    // among the sections of that note. Kept on this device only, never written into the note
    private val sectionsOpenedOrClosed = MutableStateFlow<Map<String, Boolean>>(emptyMap())

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val compositionUiState = CompositionUiState(
        compositionItemListStateFlow = noteEditorSession.editorStateFlow
            //.debounce(150) // Add debounce to be less aggressive
            .distinctUntilChangedBy { it.bufferId to it.textFieldValue.text }
            .combine(sectionsOpenedOrClosed) { editorState, sections -> editorState to sections }
            // Off the main thread, so that the editor never waits for it. A newer text cancels the
            // parse of an older one: a parse that ends late can never replace a newer one
            .mapLatest { (editorState, sections) ->
                withContext(Dispatchers.Default) {
                    compositionItemsOf(
                        bufferId = editorState.bufferId,
                        // A draft has no id yet: its sections are known by its buffer
                        note = editorState.noteId?.toString() ?: "draft ${editorState.bufferId}",
                        text = editorState.textFieldValue.text,
                        sections = sections
                    )
                }
            }
            //.distinctUntilChanged() // Only emit if the result actually changed
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList()),
        windowControlButtonsStateFlow = noteeManager.isCompositionScreenMaximizedStateFlow.map { isMaximized ->

            windowControlButtonListInitial.let { windowControlButtonStateItems ->

                if (isMaximized) windowControlButtonStateItems.subList(1, 2).map {
                    it.copy( // only one remaining
                        iconImageVector = NoteeIconPack.MinimizeTraffic,
                        color = TitaniumGrayColor,
                        colorHover = Color(0xFFFF5F57)
                    )
                } else windowControlButtonStateItems

            }

        }.stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(), windowControlButtonListInitial
        ),
        isFullScreenStateFlow = noteeManager.isCompositionScreenMaximizedStateFlow,
        onLeaveFullScreen = ::onLeaveFullScreen,
        isAlwaysOnTopStateFlow = alwaysOnTopStateFlow,
        onToggleAlwaysOnTop = {
            viewModelScope.launch { userPreferencesRepository.setAlwaysOnTop(!alwaysOnTopStateFlow.value) }
        },
    )

    // One item per part of the note, but for a hidden field. A part that fails is shown as an error
    // line, the rest of the note as usual. sections holds the :::details sections opened or closed
    // on this device, by note and rank
    private fun compositionItemsOf(
        bufferId: Long, note: String, text: String, sections: Map<String, Boolean>
    ): List<CompositionItem> = try {

        // The key of an item is the n-th part of its kind in this note: typing inside a part, or
        // adding a part of another kind before it, keeps it. The parts inside a container count too
        val partsOfKind = mutableMapOf<String, Int>()
        // The :::details sections read so far
        var sectionRank = 0

        // The items of these parts. Blank lines keep the other parts apart, they are not shown. A
        // container holds the items of its own parts: the parser puts 8 containers at most one inside
        // the other, so that this calls itself 8 times deep at most
        fun itemsOf(blocks: List<NoteeBlock>): List<CompositionItem> = blocks.filter { it !is NoteeBlock.Blank }.mapNotNull { block ->

            val raw = text.substring(block.start, block.end)
            val kind = kindOf(block)
            val key = "$bufferId:$kind:${partsOfKind[kind] ?: 0}"
            partsOfKind[kind] = (partsOfKind[kind] ?: 0) + 1

            compositionItemOrError(key = key, raw = raw) {

                when (block) {

                    is NoteeBlock.Title -> CompositionItem.Title(
                        key = key, uiState = NoteeTitleUiState(
                            title = noteeStyledText(block.text),
                            // #### and more take the smallest size there is
                            size = NoteeTitleSize.entries.getOrElse(block.level - 1) { NoteeTitleSize.entries.last() }
                        )
                    )

                    is NoteeBlock.Divider -> CompositionItem.Divider(key = key)

                    // A quote whose first line is [!tip] is a callout
                    is NoteeBlock.Quote -> readNoteeCallout(block.text)?.let { callout ->
                        CompositionItem.Callout(
                            key = key, type = callout.type, title = callout.title?.let(::noteeStyledText),
                            text = noteeStyledText(callout.text)
                        )
                    } ?: CompositionItem.Quote(key = key, quote = noteeStyledText(block.text))

                    is NoteeBlock.Directive -> directiveItemOf(
                        bufferId = bufferId, key = key, directive = block, raw = raw,
                        isOnTheFirstLine = block.start == noteeFirstLineStart(text)
                    )

                    is NoteeBlock.DirectiveError -> CompositionItem.Error(
                        key = key, raw = raw, reason = problemTextOf(block.problem), reasonArgs = block.args
                    )

                    // A ```graph fence is a graph, any other a code block
                    is NoteeBlock.Code -> noteeGraphKindOf(block.language)?.let { kind ->
                        CompositionItem.Graph(key = key, uiState = graphUiStateOf(kind, block))
                    } ?: CompositionItem.Code(
                        key = key, language = block.language, code = coloredCode(block.language, block.code),
                        hint = Res.string.composition_hint_unknown_component.takeIf { isUnknownNoteeComponent(block.language) }
                    )

                    is NoteeBlock.UnclosedFence -> CompositionItem.Error(
                        key = key, raw = raw, reason = Res.string.composition_error_unclosed_fence
                    )

                    // A :::details section, open or closed as it was left on this device, or open
                    // when its opener says {open}. Any other container is of a newer version
                    is NoteeBlock.Container -> if (block.name.substringBefore('-') in NOTEE_CONTAINER_DIRECTIVES) {
                        val section = "$note:${sectionRank++}"
                        CompositionItem.Details(
                            key = key,
                            title = block.label?.takeIf { it.isNotBlank() }?.let(::noteeStyledText),
                            isOpen = sections[section] ?: block.attributes.any { it.name.equals("open", ignoreCase = true) && it.value == null },
                            onOpenChange = { isOpen -> sectionsOpenedOrClosed.update { it + (section to isOpen) } },
                            items = itemsOf(block.blocks)
                        )
                    } else {
                        frameItemOf(key = key, container = block, items = itemsOf(block.blocks))
                    }

                    is NoteeBlock.ContainerCard -> CompositionItem.Error(
                        key = key, raw = raw, reason = containerProblemTextOf(block.problem), reasonArgs = listOf(block.mark)
                    )

                    is NoteeBlock.ItemList -> CompositionItem.ItemList(
                        key = key, uiState = NoteeListUiState(
                            items = block.items.map { item ->
                                val line = text.substring(item.start, item.end)
                                NoteeListItemUiState(
                                    level = item.level,
                                    number = item.number,
                                    isChecked = item.isChecked.takeIf { item.box != null },
                                    text = noteeStyledText(item.text),
                                    onCheckedChange = { isChecked ->
                                        item.box?.let { box ->
                                            replaceTaskBoxInCurrentNote(bufferId, item.start, line, box, isChecked)
                                        }
                                    }
                                )
                            }
                        )
                    )

                    is NoteeBlock.Paragraph -> CompositionItem.Text(key = key, text = noteeStyledText(raw))

                    is NoteeBlock.Table -> CompositionItem.Table(key = key, uiState = tableUiStateOf(block))

                    is NoteeBlock.Blank -> CompositionItem.Text(key = key, text = AnnotatedString(raw))

                }

            }

        }

        itemsOf(parseNote(text))

    } catch (e: Exception) {
        // Only a note that cannot be parsed at all gets here: it is shown as one error line
        listOf(CompositionItem.Error(key = "$bufferId:note", raw = text, reason = Res.string.composition_error_cannot_show))
    }

    // A ``` block coloured by the prettify language its fence names, plain when it names none
    // prettify knows
    private fun coloredCode(language: String, code: String): AnnotatedString {
        val name = language.lowercase().let { prettifyNameOf[it] ?: it }
        if (!codeParser.knowsLanguage(name)) return AnnotatedString(code)
        return parseCodeAsAnnotatedString(
            parser = codeParser, theme = CodeThemeType.NoteeLight.theme, lang = name, code = code
        )
    }

    // A graph, its series in colours of their own, the labels under its points, and a chip for each
    // line it cannot draw. A graph that draws nothing still shows its title and its chips
    private fun graphUiStateOf(kind: String, block: NoteeBlock.Code): NoteeGraphUiState {
        val graph = readNoteeGraph(block.code)
        val colors = generateDistinctNoteeColors(graph.series.size)
        return NoteeGraphUiState(
            title = noteeGraphTitleOf(block.title),
            graphType = kind,
            // A list has no name: the legend shows its colour alone
            graphItems = graph.series.mapIndexedNotNull { index, yValues ->
                if (yValues == null) null else NoteeGraphItem(
                    label = "", color = colors[index], xUnitLabel = "", yUnitLabel = "",
                    xValues = graph.xValues.take(yValues.size), yValues = yValues
                )
            },
            xLabels = graph.xLabels,
            chips = graph.chips.map { chip -> NoteeGraphChipUiState(chipTextOf(chip.kind), chip.args) }
        )
    }

    // A table: its caption, its header without the {settings} that may end a cell of it, and its
    // rows, each cell read for its marks. A cell that starts with = holds a formula, shown as typed
    // until formulas come with M4. A footer, the row of the totals, shows as any other row
    private fun tableUiStateOf(table: NoteeBlock.Table): NoteeTableUiState {
        val caption = table.caption
        return NoteeTableUiState(
            caption = caption?.let { noteeStyledText(it.text) },
            name = caption?.name,
            // Table: € names nothing
            warning = caption?.takeIf { it.name == null }?.let { NoteeTableWarning(Res.string.composition_warning_table_without_name, listOf(it.text)) },
            columns = table.columns.map { column ->
                NoteeTableColumnUiState(header = noteeStyledText(column.header.text.withoutNoteeSettings()), alignment = column.alignment)
            },
            rows = table.rows.map { row ->
                row.cells.map { cell -> if (cell.isFormula) AnnotatedString(cell.text) else noteeStyledText(cell.text) }
            }
        )
    }

    // A directive that does not read yet, or an unclosed fence, is a directive or a code block being
    // typed: it keeps the key it will have once it reads. A graph is a code block too
    private fun kindOf(block: NoteeBlock): String = when (block) {
        is NoteeBlock.Title -> "title"
        is NoteeBlock.Divider -> "divider"
        is NoteeBlock.Quote -> "quote"
        is NoteeBlock.Table -> "table"
        is NoteeBlock.Directive, is NoteeBlock.DirectiveError -> "directive"
        is NoteeBlock.Code, is NoteeBlock.UnclosedFence -> "code"
        is NoteeBlock.Container, is NoteeBlock.ContainerCard -> "section"
        is NoteeBlock.ItemList -> "list"
        is NoteeBlock.Paragraph -> "paragraph"
        is NoteeBlock.Blank -> "blank"
    }

    // A directive by its name: ::var is a field, ::notee on the first line the version of Notee the
    // note is written for, and any other name one of a newer version, shown as typed. A directive
    // Notee 1 writes inside a line says so
    private fun directiveItemOf(
        bufferId: Long, key: String, directive: NoteeBlock.Directive, raw: String, isOnTheFirstLine: Boolean
    ): CompositionItem? =
        when (val name = directive.name.substringBefore('-')) {
            "var" -> fieldItemOf(bufferId = bufferId, key = key, directive = directive, raw = raw)
            "notee" -> versionItemOf(key = key, directive = directive, raw = raw, isOnTheFirstLine = isOnTheFirstLine)
            in NOTEE_INLINE_DIRECTIVES -> CompositionItem.Unknown(
                key = key, raw = raw, hint = Res.string.composition_hint_inline_directive, hintArgs = listOf(name)
            )
            in NOTEE_CONTAINER_DIRECTIVES -> CompositionItem.Unknown(
                key = key, raw = raw, hint = Res.string.composition_hint_container_directive, hintArgs = listOf(name)
            )
            else -> CompositionItem.Unknown(key = key, raw = raw)
        }

    // A container whose name Notee 1 does not write around lines: its items in a frame named after
    // it. A directive Notee 1 writes inside a line or alone on its line says so
    private fun frameItemOf(key: String, container: NoteeBlock.Container, items: List<CompositionItem>): CompositionItem {
        val name = container.name.substringBefore('-')
        val hint = when (name) {
            in NOTEE_INLINE_DIRECTIVES -> Res.string.composition_hint_inline_directive
            in NOTEE_LINE_DIRECTIVES -> Res.string.composition_hint_line_directive
            else -> null
        }
        return CompositionItem.Frame(
            key = key, name = container.name, items = items, hint = hint, hintArgs = listOfNotNull(name.takeIf { hint != null })
        )
    }

    // The version of Notee the note is written for, on its first line: a banner when it is newer than
    // this app, nothing for this one. Anywhere else, or without a version, it is a line as typed
    private fun versionItemOf(key: String, directive: NoteeBlock.Directive, raw: String, isOnTheFirstLine: Boolean): CompositionItem? {
        val version = noteeVersionOf(directive)?.takeIf { isOnTheFirstLine } ?: return CompositionItem.Unknown(key = key, raw = raw)
        return if (version > NOTEE_VERSION) CompositionItem.Banner(key = key, text = Res.string.composition_banner_newer_version) else null
    }

    // A field writes what is typed in it into its ::var line. A line that holds no field is a card
    // that says why, and a hidden field shows nothing
    private fun fieldItemOf(bufferId: Long, key: String, directive: NoteeBlock.Directive, raw: String): CompositionItem? {
        val field = when (val reading = readNoteeField(directive)) {
            is NoteeFieldCard -> return CompositionItem.Error(
                key = key, raw = raw, reason = problemTextOf(reading.problem), reasonArgs = reading.args
            )
            is NoteeField -> reading
        }
        if (field.mode == "hide") return null

        // What the field finds again in the note before it writes
        val lineWithoutValue = raw.withoutValueOf(field, directive.start)
        return CompositionItem.Variable(
            key = key, uiState = NoteeVariableUiState(
                editType = field.mode,
                inputType = field.type,
                onValueChange = { typed ->
                    replaceVariableValueInCurrentNote(bufferId, directive.start, lineWithoutValue, typed)
                },
                accepts = { typed -> noteeFieldValueOf(raw, typed) != null },
                name = field.name,
                label = noteeStyledText(field.label),
                value = field.value.text,
                warnings = listOfNotNull(
                    // {nom=Jean Paul} is Jean, then a flag Paul
                    NoteeVariableWarning(
                        Res.string.composition_warning_word_ignored,
                        listOf(field.ignoredWords.joinToString(" "), (listOf(field.value.text) + field.ignoredWords).joinToString(" "))
                    ).takeIf { field.ignoredWords.isNotEmpty() },
                    // ::var{options=a,b m=a} is a field named options
                    NoteeVariableWarning(Res.string.composition_warning_setting_first, listOf(field.name))
                        .takeIf { field.isNamedAsASetting() },
                ),
                options = field.options,
            )
        )
    }

    // A field can outlive the parse it came from: it writes only into the ::var line that starts
    // where its own did in the current text, and only if that line is still the same apart from its
    // value. Only the value changes, as typed: the rest of the line and of the note stays as it is
    private fun replaceVariableValueInCurrentNote(bufferId: Long, lineStart: Int, lineWithoutValue: String, typed: String) {

        noteEditorSession.edit(bufferId, EditKind.FieldKeys) { textFieldValue ->

            val text = textFieldValue.text
            if (isNoteeOfANewerVersion(text)) return@edit textFieldValue
            // Read again: an earlier write may have made the value longer or shorter
            val directive = noteeDirectiveAt(text, lineStart) ?: return@edit textFieldValue
            val field = readNoteeField(directive) as? NoteeField ?: return@edit textFieldValue
            val line = text.substring(directive.start, directive.end)
            if (line.withoutValueOf(field, lineStart) != lineWithoutValue) return@edit textFieldValue

            val value = noteeFieldValueOf(line, typed) ?: return@edit textFieldValue
            textFieldValue.replaceKeepingSelection(field.value.start, field.value.end, value)
        }
    }

    // A box can outlive the parse it came from, as a field can: it writes only if its line is
    // still there in the current text, the same apart from what is between its [ ]. Neither writes
    // into a note of a newer version of Notee, so that nothing this app does not know is lost
    private fun replaceTaskBoxInCurrentNote(bufferId: Long, lineStart: Int, line: String, box: Int, isChecked: Boolean) {

        noteEditorSession.edit(bufferId) { textFieldValue ->

            val text = textFieldValue.text
            val lineEnd = lineStart + line.length
            val isTheSameLine = !isNoteeOfANewerVersion(text) && lineEnd <= text.length &&
                isNoteeLineStart(text, lineStart) && isNoteeLineEnd(text, lineEnd) &&
                text[box].isNoteeBoxMark() &&
                text.substring(lineStart, lineEnd).withEmptyBox(box - lineStart) == line.withEmptyBox(box - lineStart)

            if (isTheSameLine) {
                textFieldValue.replaceKeepingSelection(box, box + 1, if (isChecked) "x" else " ")
            } else {
                textFieldValue
            }
        }
    }
}

// A part of the note that fails to become an item is shown as an error line, with its text as typed,
// so that it does not take the rest of the rendered pane with it
internal inline fun compositionItemOrError(key: String, raw: String, build: () -> CompositionItem?): CompositionItem? {
    return try {
        build()
    } catch (e: Exception) {
        CompositionItem.Error(key = key, raw = raw, reason = Res.string.composition_error_cannot_show)
    }
}

// The reason a card gives for a ::name line that does not read
private fun problemTextOf(problem: NoteeDirectiveProblem): StringResource = when (problem) {
    NoteeDirectiveProblem.UnclosedLabel -> Res.string.composition_error_directive_unclosed_label
    NoteeDirectiveProblem.UnclosedAttributes -> Res.string.composition_error_directive_unclosed_attributes
    NoteeDirectiveProblem.UnclosedQuote -> Res.string.composition_error_directive_unclosed_quote
    NoteeDirectiveProblem.TextAfter -> Res.string.composition_error_directive_text_after
    NoteeDirectiveProblem.NotInAName -> Res.string.composition_error_directive_not_in_a_name
    NoteeDirectiveProblem.NotAName -> Res.string.composition_error_directive_not_a_name
    NoteeDirectiveProblem.NotInAValue -> Res.string.composition_error_directive_not_in_a_value
    NoteeDirectiveProblem.QuotesInsideValue -> Res.string.composition_error_field_quotes_inside_value
    NoteeDirectiveProblem.NoField -> Res.string.composition_error_field_without_value
}

// The reason a card gives for a ::: line that opens or closes nothing
private fun containerProblemTextOf(problem: NoteeContainerProblem): StringResource = when (problem) {
    NoteeContainerProblem.NeverClosed -> Res.string.composition_error_container_never_closed
    NoteeContainerProblem.TooDeep -> Res.string.composition_error_container_too_deep
    NoteeContainerProblem.NothingToClose -> Res.string.composition_error_container_nothing_to_close
}

// The text of each chip of a graph
private fun chipTextOf(kind: NoteeGraphChipKind): StringResource = when (kind) {
    NoteeGraphChipKind.DecimalComma -> Res.string.composition_graph_chip_decimal_comma
    NoteeGraphChipKind.UnclosedList -> Res.string.composition_graph_chip_unclosed_list
    NoteeGraphChipKind.NotANumber -> Res.string.composition_graph_chip_not_a_number
    NoteeGraphChipKind.ListExpected -> Res.string.composition_graph_chip_list_expected
    NoteeGraphChipKind.DifferentLengths -> Res.string.composition_graph_chip_different_lengths
    NoteeGraphChipKind.SecondXLine -> Res.string.composition_graph_chip_second_x_line
    NoteeGraphChipKind.OtherLine -> Res.string.composition_graph_chip_other_line
    NoteeGraphChipKind.NoXLine -> Res.string.composition_graph_chip_no_x_line
    NoteeGraphChipKind.NoYLine -> Res.string.composition_graph_chip_no_y_line
}

// Kotlin is no language of its own in prettify: its words are in the one it uses by default
private val prettifyNameOf = mapOf("kotlin" to "default-code", "kt" to "default-code", "kts" to "default-code")

// The text with start until end replaced. The cursor and the selection of the editor stay where they
// were in the rest of the text, and one that was inside the replaced range stays inside it
private fun TextFieldValue.replaceKeepingSelection(start: Int, end: Int, replacement: String): TextFieldValue {
    val newEnd = start + replacement.length
    fun moved(offset: Int) = when {
        offset <= start -> offset
        offset >= end -> offset + newEnd - end
        else -> minOf(offset, newEnd)
    }
    return TextFieldValue(
        text = text.replaceRange(start, end, replacement),
        selection = TextRange(moved(selection.start), moved(selection.end)),
        composition = null // what the keyboard was composing has moved
    )
}

// The line with a space between the [ ] of its box, so that two lines are compared apart from it
private fun String.withEmptyBox(box: Int) = replaceRange(box, box + 1, " ")

// The ::var line of a field without its value, so that two lines are compared apart from it. lineStart
// is where the line is in the note
private fun String.withoutValueOf(field: NoteeField, lineStart: Int) =
    removeRange(field.value.start - lineStart, field.value.end - lineStart)
