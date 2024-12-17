package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteWithHooksEntity
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.data.repository.NoteRepository
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.ui.components.codeDetector.model.CodeLang
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeThemeType
import com.melanoxy.noteelus.ui.components.codeDetector.utils.highlightSearchText
import com.melanoxy.noteelus.ui.components.codeDetector.utils.parseCodeAsAnnotatedString
import com.melanoxy.noteelus.ui.components.items.noteeTab.AdditionalTabAction
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteTabStateItem
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTabUiState
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBarUiState
import com.melanoxy.noteelus.ui.components.items.searchBar.SearchBarEditorUiState
import com.melanoxy.noteelus.ui.components.items.searchBar.SearchOption
import com.melanoxy.noteelus.ui.components.items.searchBar.SearchOptionType
import com.melanoxy.noteelus.ui.components.items.toolbar.DropDownItem
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarColorSelection
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItem
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItemAction
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.navigation.Navigator
import com.melanoxy.noteelus.ui.icons.ToolbarIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ManageSearch
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ArrowBack
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ArrowForward
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Blockquote
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Bold
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ChartDots
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Checkbox
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ColorFilter
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ColorSwatch
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Eraser
import com.melanoxy.noteelus.ui.icons.toolbariconpack.InnerShadowBottomLeft
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Italic
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Paperclip
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Polaroid
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Prompt
import com.melanoxy.noteelus.ui.icons.toolbariconpack.SourceCode
import com.melanoxy.noteelus.ui.icons.toolbariconpack.TableRow
import com.melanoxy.noteelus.ui.icons.toolbariconpack.TextSize
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Underline
import com.melanoxy.noteelus.ui.theme.ElectricBlueColor
import com.melanoxy.noteelus.ui.theme.ForestGreenColor
import com.melanoxy.noteelus.ui.theme.PhoenixRedColor
import com.melanoxy.noteelus.utils.NativeText
import com.melanoxy.noteelus.utils.toIntRange
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.searchbar_option_contains
import noteelus.composeapp.generated.resources.searchbar_option_cycle_search
import noteelus.composeapp.generated.resources.searchbar_option_full_word
import noteelus.composeapp.generated.resources.searchbar_option_ignore_case
import noteelus.composeapp.generated.resources.searchbar_option_start_with
import noteelus.composeapp.generated.resources.searchbar_replace_hint
import noteelus.composeapp.generated.resources.searchbar_search_hint
import noteelus.composeapp.generated.resources.snackbar_editor_replace_failed
import noteelus.composeapp.generated.resources.snackbar_no_folder_selected
import noteelus.composeapp.generated.resources.toolbar_blockquote
import noteelus.composeapp.generated.resources.toolbar_bold
import noteelus.composeapp.generated.resources.toolbar_checkbox
import noteelus.composeapp.generated.resources.toolbar_code
import noteelus.composeapp.generated.resources.toolbar_collapsed_section
import noteelus.composeapp.generated.resources.toolbar_color_blue
import noteelus.composeapp.generated.resources.toolbar_color_green
import noteelus.composeapp.generated.resources.toolbar_color_red
import noteelus.composeapp.generated.resources.toolbar_graph
import noteelus.composeapp.generated.resources.toolbar_heading_1
import noteelus.composeapp.generated.resources.toolbar_heading_2
import noteelus.composeapp.generated.resources.toolbar_heading_3
import noteelus.composeapp.generated.resources.toolbar_heading_normal
import noteelus.composeapp.generated.resources.toolbar_highlight_color
import noteelus.composeapp.generated.resources.toolbar_italic
import noteelus.composeapp.generated.resources.toolbar_join_file
import noteelus.composeapp.generated.resources.toolbar_media
import noteelus.composeapp.generated.resources.toolbar_redo
import noteelus.composeapp.generated.resources.toolbar_remove_syntax
import noteelus.composeapp.generated.resources.toolbar_table
import noteelus.composeapp.generated.resources.toolbar_text_color
import noteelus.composeapp.generated.resources.toolbar_text_size
import noteelus.composeapp.generated.resources.toolbar_underline
import noteelus.composeapp.generated.resources.toolbar_undo
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class EditorViewModel : ViewModel(), KoinComponent {

    // ---- DI ----
    private val navigator: Navigator by inject()
    private val noteeManager: NoteeManager by inject()
    private val noteRepository: NoteRepository by inject()

    // ---- PRIVATE MEMBERS ----

    @OptIn(ExperimentalCoroutinesApi::class)
    val notesAssociatedWithSelectedFolder: StateFlow<List<NoteWithHooksEntity>> = noteRepository.selectedFolderIdStateFlow
        .flatMapLatest { folderId ->
            if (folderId != null) {
                noteRepository.getNotesAssociatedWithAFolderFlow(folderId)
                    .distinctUntilChanged { old, new ->
                        if (old.size != new.size) return@distinctUntilChanged false

                        old.zip(new).all { (oldNote, newNote) ->
                            // Only compare the properties we care about
                            oldNote.noteEntity.id == newNote.noteEntity.id &&
                                    oldNote.noteEntity.title == newNote.noteEntity.title &&
                                    oldNote.noteEntity.folderId == newNote.noteEntity.folderId
                        }
                    }
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(),
            initialValue = emptyList()
        )

    private val currentNoteIdEditedAndFolderNoteNumberMutableStateFlow = MutableStateFlow<Pair<Long,Int>?>(null)
    private val currentNoteIdEditedAndFolderNoteNumberStateFlow = currentNoteIdEditedAndFolderNoteNumberMutableStateFlow.asStateFlow()

    private val editorParser = PrettifyParser()
    private val editorTheme =
        if (noteeManager.isPlatformInDarkMode()) CodeThemeType.NoteeDark.theme else CodeThemeType.NoteeLight.theme

    /*val text = """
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
    """.trimIndent()*/
/*
    private var annotatedString = parseCodeAsAnnotatedString(
        parser = editorParser,
        theme = editorTheme,
        lang = CodeLang.Notee,
        code = ""
    )*/

    // ---- SEARCH ---
    private val isSearchBarForEditorVisibleMutableStateFlow = MutableStateFlow(false)
    private val isSearchBarForEditorVisibleStateFlow =
        isSearchBarForEditorVisibleMutableStateFlow.asStateFlow()

    private val leadingIconSearchOptionListMutableStateFlow = MutableStateFlow(
        listOf(
            SearchOption(
                optionType = SearchOptionType.IGNORE_CASE,
                searchOptionNameResourceId = Res.string.searchbar_option_ignore_case,
                isChecked = true,
                onCheckedChange = { onSearchOptionChange(SearchOptionType.IGNORE_CASE) }
            ),
            SearchOption(
                optionType = SearchOptionType.CYCLE_SEARCH,
                searchOptionNameResourceId = Res.string.searchbar_option_cycle_search,
                isChecked = true,
                onCheckedChange = { onSearchOptionChange(SearchOptionType.CYCLE_SEARCH) }
            ),
            SearchOption(
                optionType = SearchOptionType.CONTAINS,
                searchOptionNameResourceId = Res.string.searchbar_option_contains,
                isChecked = true,
                onCheckedChange = { onSearchOptionChange(SearchOptionType.CONTAINS) }
            ),
            SearchOption(
                optionType = SearchOptionType.START_WITH,
                searchOptionNameResourceId = Res.string.searchbar_option_start_with,
                isChecked = false,
                onCheckedChange = { onSearchOptionChange(SearchOptionType.START_WITH) }
            ),
            SearchOption(
                optionType = SearchOptionType.FULL_WORD,
                searchOptionNameResourceId = Res.string.searchbar_option_full_word,
                isChecked = false,
                onCheckedChange = { onSearchOptionChange(SearchOptionType.FULL_WORD) }
            )
        )
    )

    private fun onSearchOptionChange(searchOptionType: SearchOptionType) {

        leadingIconSearchOptionListMutableStateFlow.value = leadingIconSearchOptionListStateFlow.value.map {
            if (it.optionType == searchOptionType) {
                it.copy(isChecked = !it.isChecked)
            } else {
                it
            }
        }

        onSearchBarEditorTextFieldValueChange(searchOnEditorStringValueStateFlow.value)
    }

    private val leadingIconSearchOptionListStateFlow = leadingIconSearchOptionListMutableStateFlow.asStateFlow()

    private val searchOnEditorStringValueMutableStateFlow = MutableStateFlow("")
    private val searchOnEditorStringValueStateFlow =
        searchOnEditorStringValueMutableStateFlow.asStateFlow()

    private val currentFoundItemSelectedIndexMutableStateFlow = MutableStateFlow(0)
    private val currentFoundItemSelectedIndexStateFlow = currentFoundItemSelectedIndexMutableStateFlow.asStateFlow()

    private val searchOnEditorTextRangeListFoundMutableStateFlow = MutableStateFlow(emptyList<TextRange>())
    private val searchOnEditorTextRangeListFoundStateFlow = searchOnEditorTextRangeListFoundMutableStateFlow.asStateFlow()

    // ---- REPLACE ----
    private val replaceOnEditorStringValueMutableStateFlow = MutableStateFlow("")
    private val replaceOnEditorStringValueStateFlow =
        replaceOnEditorStringValueMutableStateFlow.asStateFlow()

    private val trailingMessageReplaceOnEditorMutableStateFlow = MutableStateFlow("")
    private val trailingMessageReplaceOnEditorStateFlow = trailingMessageReplaceOnEditorMutableStateFlow.asStateFlow()

    // ---- EDITOR
    private val editorTextValueMutableStateFlow = MutableStateFlow(
        TextFieldValue(
            parseCodeAsAnnotatedString(
            parser = editorParser,
            theme = editorTheme,
            lang = CodeLang.Notee,
            code = "test"
        )
        )
    )
    private val editorTextValueStateFlow = editorTextValueMutableStateFlow.asStateFlow()

    private val textSelectionMutableState = MutableStateFlow(TextRange(0, 0))
    private val textSelectionStateFlow = textSelectionMutableState.asStateFlow()

    private val tabListStateFlow = noteRepository.selectedNoteIdStateFlow.combine(notesAssociatedWithSelectedFolder) { selectedNoteId, notesInCurrentFolder ->

        if (selectedNoteId == null && notesInCurrentFolder.isNotEmpty()) {
            noteRepository.setSelectedNote(notesInCurrentFolder.last().noteEntity.id)
        }

        selectedNoteId?.let {
            editorTextValueMutableStateFlow.value = TextFieldValue(
                parseCodeAsAnnotatedString(
                    parser = editorParser,
                    theme = editorTheme,
                    lang = CodeLang.Notee,
                    code = noteRepository.getNoteById(it).first()?.content ?: ""
                )
            )
        }

        notesInCurrentFolder.mapIndexed { index, note ->
            NoteTabStateItem(
                index = index,
                noteId = note.noteEntity.id,
                title = note.noteEntity.title,
                selected = if (selectedNoteId != null) {
                    selectedNoteId == note.noteEntity.id
                } else {
                    index == (notesInCurrentFolder.size - 1)
                }
            )
        }
    }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(),
            initialValue = emptyList()
        )


    /*private val tabListStateFlow = noteRepository.selectedNoteStateFlow.combine(notesAssociatedWithSelectedFolder) { selectedNote, notesInCurrentFolder ->

        if( selectedNote == null && notesInCurrentFolder.isNotEmpty()) { // auto select last note if no note is selected
            noteRepository.setSelectedNote(selectedNote ?: notesInCurrentFolder.last().noteEntity)
        }

            notesInCurrentFolder.mapIndexed { index, note ->

                NoteTabStateItem(
                    index = index,
                    noteId = note.noteEntity.id,
                    title = note.noteEntity.title,
                    selected = if (selectedNote != null) {
                        selectedNote.id == note.noteEntity.id
                    } else {
                        index == (notesInCurrentFolder.size - 1)
                    }
                )

            }


    }.stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(), initialValue = emptyList())*/

    private val toolbarItems = listOf(

        ToolbarItem(
            icon = ToolbarIconPack.ArrowBack,
            labelResourceId = Res.string.toolbar_undo,
            action = { onToolbarItemAction(ToolbarItemAction.OnUndoButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.ArrowForward,
            labelResourceId = Res.string.toolbar_redo,
            action = { onToolbarItemAction(ToolbarItemAction.OnRedoButtonClicked) }
        ),
        ToolbarItem(
            isSpacer = true
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Bold,
            labelResourceId = Res.string.toolbar_bold,
            action = { onToolbarItemAction(ToolbarItemAction.OnBoldButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Italic,
            labelResourceId = Res.string.toolbar_italic,
            action = { onToolbarItemAction(ToolbarItemAction.OnItalicButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Underline,
            labelResourceId = Res.string.toolbar_underline,
            action = { onToolbarItemAction(ToolbarItemAction.OnUnderlineButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Eraser,
            labelResourceId = Res.string.toolbar_remove_syntax,
            action = { onToolbarItemAction(ToolbarItemAction.OnRemoveSyntaxClicked) }
        ),
        ToolbarItem(
            isSpacer = true
        ),
        ToolbarItem(
            icon = ToolbarIconPack.ColorFilter,
            labelResourceId = Res.string.toolbar_text_color,
            dropdownItems = listOf(
                DropDownItem(
                    icon = ToolbarIconPack.InnerShadowBottomLeft,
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
                    icon = ToolbarIconPack.InnerShadowBottomLeft,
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
                    icon = ToolbarIconPack.InnerShadowBottomLeft,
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
            icon = ToolbarIconPack.ColorSwatch,
            labelResourceId = Res.string.toolbar_highlight_color,
            dropdownItems = listOf(
                DropDownItem(
                    icon = ToolbarIconPack.InnerShadowBottomLeft,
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
                    icon = ToolbarIconPack.InnerShadowBottomLeft,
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
                    icon = ToolbarIconPack.InnerShadowBottomLeft,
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
            icon = ToolbarIconPack.TextSize,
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
            icon = ToolbarIconPack.Blockquote,
            labelResourceId = Res.string.toolbar_blockquote,
            action = { onToolbarItemAction(ToolbarItemAction.OnBlockquoteButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Checkbox,
            labelResourceId = Res.string.toolbar_checkbox,
            action = { onToolbarItemAction(ToolbarItemAction.OnCheckBoxButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.SourceCode,
            labelResourceId = Res.string.toolbar_collapsed_section,
            action = { onToolbarItemAction(ToolbarItemAction.OnCollapsedSectionButtonClicked) }
        ),
        ToolbarItem(
            isSpacer = true
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Polaroid,
            labelResourceId = Res.string.toolbar_media,
            action = { onToolbarItemAction(ToolbarItemAction.OnMediaButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Prompt,
            labelResourceId = Res.string.toolbar_code,
            action = { onToolbarItemAction(ToolbarItemAction.OnCodeButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.ChartDots,
            labelResourceId = Res.string.toolbar_graph,
            action = { onToolbarItemAction(ToolbarItemAction.OnGraphButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.TableRow,
            labelResourceId = Res.string.toolbar_table,
            action = { onToolbarItemAction(ToolbarItemAction.OnTableButtonClicked) }
        ),
        ToolbarItem(
            isSpacer = true
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Paperclip,
            labelResourceId = Res.string.toolbar_join_file,
            action = { onToolbarItemAction(ToolbarItemAction.OnJoinFileButtonClicked) }
        ),
    )


    // ---- SCREEN USE ----
    val uiState = EditorUiState(
        noteeTabUiState = NoteeTabUiState(
            tabListStateFlow = tabListStateFlow,
            onTabClick = ::selectNoteTab,
            onAdditionalTabAction = ::onAdditionalTabAction
        ),
        searchBarEditorUiState = SearchBarEditorUiState(
            isSearchBarEditorVisible = isSearchBarForEditorVisibleStateFlow,
            searchBarUiState = NoteeSearchBarUiState(
                leadingIcon = NoteeIconPack.ManageSearch,
                leadingIconSearchOptionListStateFlow = leadingIconSearchOptionListStateFlow,
                hintResourceId = Res.string.searchbar_search_hint,
                trailingHintStateFlow = currentFoundItemSelectedIndexStateFlow.combine(searchOnEditorTextRangeListFoundStateFlow){ index, fountList ->
                    if (fountList.isEmpty()) return@combine ""
                    "${index+1}/${fountList.size}"
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), ""),
                searchFieldValueStateFlow = searchOnEditorStringValueStateFlow,
                onSearchBarTextFieldValueChange = ::onSearchBarEditorTextFieldValueChange
            ),
            replaceBarUiState = NoteeSearchBarUiState(
                leadingIcon = null,
                hintResourceId = Res.string.searchbar_replace_hint,
                trailingHintStateFlow = trailingMessageReplaceOnEditorStateFlow,
                searchFieldValueStateFlow = replaceOnEditorStringValueStateFlow,
                onSearchBarTextFieldValueChange = ::onReplaceBarTextFieldValueChange
            ),
            onNavigateToNextOrPreviousFoundItemClicked =::onNavigateToNextOrPreviousFoundItemClicked,
            onReplaceClicked = ::onReplaceSelectedItemFoundClicked,
            onReplaceAllClicked = ::onReplaceAllItemFoundClicked,
        ),
        editorTextFieldValueStateFlow = editorTextValueStateFlow,
        toolbarItemList = MutableStateFlow(toolbarItems),

        )

    private fun onNavigateToNextOrPreviousFoundItemClicked(increment: Int) {

        currentFoundItemSelectedIndexMutableStateFlow.value = resolveFoundItemIndexToSelect(
            increment = increment,
            cycleBetweenItem = leadingIconSearchOptionListStateFlow.value.find { it.optionType == SearchOptionType.CYCLE_SEARCH }?.isChecked ?: true
            )

        val highlightAnnotatedResult = highlightSearchText(
            baseAnnotatedString = editorTextValueStateFlow.value.annotatedString,
            searchOptions = leadingIconSearchOptionListStateFlow.value,
            searchText = searchOnEditorStringValueStateFlow.value,
            theme = editorTheme,
            selectedMatchIndex = currentFoundItemSelectedIndexStateFlow.value
        )

        editorTextValueMutableStateFlow.value = editorTextValueStateFlow.value.copy(
            annotatedString = highlightAnnotatedResult.annotatedString,
            selection = highlightAnnotatedResult.matchPositions[currentFoundItemSelectedIndexStateFlow.value]
        )
    }

    private fun resolveFoundItemIndexToSelect(
        increment: Int,
        cycleBetweenItem: Boolean
    ): Int {
        val count = searchOnEditorTextRangeListFoundStateFlow.value.size
        if (count == 0) return -1

        val currentIndex = currentFoundItemSelectedIndexStateFlow.value
        return if (cycleBetweenItem) {
            (currentIndex + increment + count) % count
        } else {
            val newIndex = currentIndex + increment
            when {
                newIndex < 0 -> 0
                newIndex >= count -> count - 1
                else -> newIndex
            }
        }
    }

    private fun onReplaceAllItemFoundClicked() {

        if (
            searchOnEditorStringValueStateFlow.value.isNotEmpty()
            && replaceOnEditorStringValueStateFlow.value.isNotEmpty()
            && searchOnEditorTextRangeListFoundStateFlow.value.isNotEmpty()
        ) {
            val oldText = editorTextValueStateFlow.value
            var newText = oldText.text

            // Need to replace from last to first to keep indices valid
            searchOnEditorTextRangeListFoundStateFlow.value
                .sortedByDescending { it.start }
                .forEach { range ->
                    newText = newText.replaceRange(
                        range.toIntRange(),
                        replaceOnEditorStringValueStateFlow.value
                    )
                }

            editorTextValueMutableStateFlow.value = oldText.copy(
                annotatedString = parseCodeAsAnnotatedString(
                    parser = editorParser,
                    theme = editorTheme,
                    lang = CodeLang.Notee,
                    code = newText
                )
            )

            resetSearchOnEditor()
            trailingMessageReplaceOnEditorMutableStateFlow.value = "Ok" // todo StringManager ???
        } else {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_editor_replace_failed))
        }
    }

    private fun onReplaceSelectedItemFoundClicked() {

        if(
            searchOnEditorStringValueStateFlow.value.isNotEmpty()
            && replaceOnEditorStringValueStateFlow.value.isNotEmpty()
            && searchOnEditorTextRangeListFoundStateFlow.value.isNotEmpty()
            ){

            val oldText = editorTextValueStateFlow.value

            val newText = oldText.text.replaceRange(
                searchOnEditorTextRangeListFoundStateFlow.value[currentFoundItemSelectedIndexStateFlow.value].toIntRange(),
                replaceOnEditorStringValueStateFlow.value
            )


            editorTextValueMutableStateFlow.value = oldText.copy(
                annotatedString = parseCodeAsAnnotatedString(
                    parser = editorParser,
                    theme = editorTheme,
                    lang = CodeLang.Notee,
                    code = newText
                )
            )

            resetSearchOnEditor()

            trailingMessageReplaceOnEditorMutableStateFlow.value = "Ok" // todo StringManager ???


        }else{
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_editor_replace_failed))
        }

    }

    private fun resetSearchOnEditor() {
        searchOnEditorStringValueMutableStateFlow.value = ""
        currentFoundItemSelectedIndexMutableStateFlow.value = 0
    }

    private fun onAdditionalTabAction(additionalTabAction: AdditionalTabAction) {

        when (additionalTabAction) {
            is AdditionalTabAction.OnToggleMaximiseMinimiseEditorClicked -> noteeManager.toggleIsOnMinimalistVersion()
            is AdditionalTabAction.OnNextNoteClicked -> moveCurrentIndexNoteBy(1)
            is AdditionalTabAction.OnPreviousNoteClicked -> moveCurrentIndexNoteBy(-1)
            is AdditionalTabAction.OnToggleSearchBarForEditorClicked -> toggleSearchBarForEditor()
            is AdditionalTabAction.OnNewNoteClicked -> createNewNoteInCurrentFolder()
        }

    }

    private fun createNewNoteInCurrentFolder() {

        val selectedFolderId = noteRepository.selectedFolderIdStateFlow.value

        if(selectedFolderId != null) {

            viewModelScope.launch {
                noteRepository.createNote(
                    NoteEntity(
                        folderId = selectedFolderId,
                        title = "Notee ${notesAssociatedWithSelectedFolder.value.size +1}",
                        content = editorTextValueStateFlow.value.text // if there is already something written in the not we use it as content
                    )
                )
                noteRepository.setSelectedNote(null)
            }

        } else {

            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_no_folder_selected))

        }



    }


    private fun onSearchBarEditorTextFieldValueChange(valueToSearch: String) {

        searchOnEditorStringValueMutableStateFlow.value = valueToSearch

        val highlightAnnotatedResult = highlightSearchText(
            baseAnnotatedString = parseCodeAsAnnotatedString(
                parser = editorParser,
                theme = editorTheme,
                lang = CodeLang.Notee,
                code = editorTextValueStateFlow.value.text
            ) ,
            searchOptions = leadingIconSearchOptionListStateFlow.value,
            searchText = valueToSearch,
            theme = editorTheme
        )

        searchOnEditorTextRangeListFoundMutableStateFlow.value = highlightAnnotatedResult.matchPositions

        editorTextValueMutableStateFlow.value = editorTextValueStateFlow.value.copy(
            annotatedString = highlightAnnotatedResult.annotatedString,
            selection = highlightAnnotatedResult.matchPositions.getOrElse(currentFoundItemSelectedIndexStateFlow.value){
                editorTextValueStateFlow.value.selection
            }
        )

    }

    private fun onReplaceBarTextFieldValueChange(valueUsedForReplacement: String) {
        replaceOnEditorStringValueMutableStateFlow.value = valueUsedForReplacement
        if(trailingMessageReplaceOnEditorStateFlow.value.isNotEmpty()) {
            trailingMessageReplaceOnEditorMutableStateFlow.value = ""
        }
    }

    private fun toggleSearchBarForEditor() {
        isSearchBarForEditorVisibleMutableStateFlow.value =
            !isSearchBarForEditorVisibleStateFlow.value
    }

    private fun moveCurrentIndexNoteBy(value: Int) {
        val currentNoteIndex = tabListStateFlow.value.indexOfFirst { it.selected }

        if (currentNoteIndex != -1) {
            val nextNoteIndex =
                (currentNoteIndex + value + tabListStateFlow.value.size) % tabListStateFlow.value.size
            selectNoteTab(nextNoteIndex)
        }
    }

    private fun selectNoteTab(indexToSelect: Int) {

        val noteId = tabListStateFlow.value[indexToSelect].noteId

        noteRepository.setSelectedNote(
            notesAssociatedWithSelectedFolder.value.first {
                it.noteEntity.id == noteId
            }.noteEntity.id
        )

    }

    fun onBack() {}

    fun onEditorTextFieldValueChange(
        editorTextFieldValue: TextFieldValue,
    ) {

        editorTextValueMutableStateFlow.value = editorTextFieldValue.copy(
            annotatedString = parseCodeAsAnnotatedString(
                parser = editorParser,
                theme = editorTheme,
                lang = CodeLang.Notee,
                code = editorTextFieldValue.text
            )
        )
        noteRepository.selectedNoteIdStateFlow.value?.let{
            viewModelScope.launch {
                noteRepository.updateContentNote(it, editorTextFieldValue.text, Clock.System.now().toEpochMilliseconds())
            }

        }

    }

    private fun onToolbarItemAction(toolbarItemAction: ToolbarItemAction) {

        when (toolbarItemAction) {
            else -> {
                noteeManager.triggerNoteeSnackBar(NativeText.StringText(toolbarItemAction.toString()))
            }
        }

    }

    fun onKeyShortcutPressed(keyShortcut: KeyShortcut) {
        when (keyShortcut) {
            KeyShortcut.FIND -> toggleSearchBarForEditor()
            KeyShortcut.REPLACE -> toggleSearchBarForEditor()
            else -> {}
        }
    }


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


