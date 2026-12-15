package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.notee.NoteeBlock
import com.melanoxy.noteelus.notee.parseNoteeBlocks
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItemAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_menu_edit_in_editor
import noteelus.composeapp.generated.resources.composition_menu_insert
import noteelus.composeapp.generated.resources.composition_menu_move_down
import noteelus.composeapp.generated.resources.composition_menu_move_up
import noteelus.composeapp.generated.resources.toolbar_word_column_1
import noteelus.composeapp.generated.resources.toolbar_word_column_2
import noteelus.composeapp.generated.resources.toolbar_word_title
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// « Insérer » in the menu of a block of the rendered pane (the backlog's row R): what the + under the
// block offers, every block the toolbar writes, written under the block that was clicked, in one
// step of Annuler
class PaneInsertTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private var isTouch by mutableStateOf(false)
    private val isFullScreenFlow = MutableStateFlow(false)

    private val scene = TestScene {
        CompositionLocalProvider(LocalPaneIsTouch provides isTouch) {
            NoteeTheme {
                CompositionScreen(
                    compositionUiState = app.compositionViewModel.compositionUiState.copy(
                        isFullScreenStateFlow = isFullScreenFlow,
                    ),
                )
            }
        }
    }

    private val insert = runBlocking { getString(Res.string.composition_menu_insert) }
    private val up = runBlocking { getString(Res.string.composition_menu_move_up) }
    private val down = runBlocking { getString(Res.string.composition_menu_move_down) }
    private val editInEditor = runBlocking { getString(Res.string.composition_menu_edit_in_editor) }
    private fun label(kind: PaneInsertKind) = runBlocking { getString(kind.label) }
    private fun label(family: PaneInsertFamily) = runBlocking { getString(family.label) }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private val note = listOf(
        "# Courses",
        "",
        "Un paragraphe",
        "",
        "- [ ] pain",
        "- [ ] lait",
        "",
        "| a | b |",
        "|---|---|",
        "| 1 | 2 |",
        "",
        ":::details[Section]{open}",
        "",
        "Dedans un",
        "",
        "Dedans deux",
        "",
        ":::",
        "",
        "Fin",
    ).joinToString("\n")

    private suspend fun open(text: String = note) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        val last = text.lines().last { it.isNotBlank() && !it.startsWith(":") && !it.startsWith("|") }.trimStart('#', ' ')
        app.waitUntil("the pane shows '$last', it shows ${scene.texts.map { it.first }}") { scene.renderFrame(); scene.texts.any { it.first == last } }
    }

    private fun isText(label: String) = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
    private fun boundsOfText(text: String): Rect = scene.texts.first { it.first == text }.second
    private fun menuLabels(): List<String> = scene.popupTexts.map { it.first }
    private fun undo() = app.ui { session.undo(app.bufferId) }

    // Wait until a popup matches ready and its open animation has stopped moving entries across two rendered frames
    private suspend fun waitForMenu(what: String, ready: () -> Boolean) {
        var settled: List<Rect>? = null
        app.waitUntil(what) {
            scene.clockMillis += 100
            scene.renderFrame()
            if (!ready()) {
                settled = null
                return@waitUntil false
            }
            val bounds = scene.popupNodeBounds
            val done = bounds.isNotEmpty() && bounds == settled
            settled = bounds
            done
        }
    }

    private suspend fun openMenuOn(text: String) {
        val bounds = boundsOfText(text)
        if (isTouch) scene.touch(listOf(Offset(bounds.left + 4f, bounds.center.y)), isLongPress = true)
        else scene.rightClickAt(bounds.left + 4f, bounds.center.y)
        waitForMenu("the menu of '$text' is open, it shows ${menuLabels()}") { scene.popupCount == 1 && menuLabels().isNotEmpty() }
    }

    // Insérer, then the kind, under its family when it has one
    private suspend fun insertUnder(text: String, kind: PaneInsertKind) {
        openMenuOn(text)
        waitForMenu("the menu of '$text' offers $insert, it shows ${menuLabels()}") { insert in menuLabels() }
        scene.clickOn(isText(insert))
        val family = kind.family
        if (family != null) {
            waitForMenu("the list shows ${label(family)}") { label(family) in menuLabels() }
            scene.clickOn(isText(label(family)))
        }
        waitForMenu("the list shows ${label(kind)}, it shows ${menuLabels()}") { label(kind) in menuLabels() }
        // The title's « Titre » is in its family too, of the same word: the last one is the kind
        val entry = scene.popupTexts.last { it.first == label(kind) }.second
        scene.clickAt(entry.center.x, entry.center.y)
        app.waitUntil("the menus are closed") { scene.renderFrame(); scene.clockMillis += 1_000; scene.popupCount == 0 }
    }

    @Test
    fun insererIsAGroupOfItsOwnBetweenTheMovesAndTheEditor() = runBlocking {
        open()
        openMenuOn("Un paragraphe")
        assertEquals(listOf(up, down, insert, editInEditor), menuLabels())
    }

    @Test
    fun itsListIsTheOneOfThePlusWithTheTitlesAndTheListsUnderOneEntryEach() = runBlocking {
        open()
        openMenuOn("Un paragraphe")
        scene.clickOn(isText(insert))
        val alone = PaneInsertKind.entries.filter { it.family == null }.map(::label)
        waitForMenu("the list is open, it shows ${menuLabels()}") { menuLabels().containsAll(alone) }
        val list = menuLabels() - listOf(up, down, insert, editInEditor).toSet()
        assertEquals(listOf(label(PaneInsertKind.Text), label(PaneInsertFamily.Title), label(PaneInsertFamily.List)) + (alone - label(PaneInsertKind.Text)), list)

        scene.clickOn(isText(label(PaneInsertFamily.List)))
        val lists = PaneInsertKind.entries.filter { it.family == PaneInsertFamily.List }.map(::label)
        waitForMenu("the lists show, the menus show ${menuLabels()}") { menuLabels().containsAll(lists) }
        assertEquals(3, lists.size)
    }

    @Test
    fun aKindChosenIsWrittenUnderTheBlockInOneStepOfAnnuler() = runBlocking {
        open()
        insertUnder("Un paragraphe", PaneInsertKind.Divider)
        val written = note.replace("Un paragraphe\n\n", "Un paragraphe\n\n---\n\n")
        app.waitForEditorText(written)
        undo()
        app.waitForEditorText(note)
        app.ui { session.redo(app.bufferId) }
        app.waitForEditorText(written)
    }

    @Test
    fun aKindOfAFamilyIsWrittenFromUnderItsEntry() = runBlocking {
        open()
        insertUnder("Un paragraphe", PaneInsertKind.Heading2)
        app.waitForEditorText(note.replace("Un paragraphe\n\n", "Un paragraphe\n\n## ${getString(Res.string.toolbar_word_title)}\n\n"))
        undo()
        app.waitForEditorText(note)
        insertUnder("Un paragraphe", PaneInsertKind.NumberedList)
        app.waitForEditorText(note.replace("Un paragraphe\n\n", "Un paragraphe\n\n1. \n\n"))
    }

    // On an item of a list the block is the whole list: what is inserted goes under it, never
    // inside it
    @Test
    fun onAnItemOfAListTheBlockGoesUnderTheWholeList() = runBlocking {
        open()
        insertUnder("pain", PaneInsertKind.Quote)
        app.waitForEditorText(note.replace("- [ ] lait\n\n", "- [ ] lait\n\n>\n\n"))
        undo()
        app.waitForEditorText(note)
    }

    // A cell's menu is the table's own, its rows and its columns, as before, with the table's
    // Insérer last: written under the table (PaneGapInsertTest writes it)
    @Test
    fun aCellOfATableKeepsTheTablesOwnMenu() = runBlocking {
        open()
        openMenuOn("1")
        waitForMenu("the cell's menu offers $insert, it shows ${menuLabels()}") { insert in menuLabels() }
        assertEquals(insert, menuLabels().last(), "the menu shows ${menuLabels()}")
        assertFalse(up in menuLabels(), "the table's menu has the block's entries now: ${menuLabels()}")
    }

    @Test
    fun inASectionTheBlockGoesUnderTheOneClickedInsideTheSection() = runBlocking {
        open()
        insertUnder("Dedans un", PaneInsertKind.Code)
        app.waitForEditorText(note.replace("Dedans un\n\n", "Dedans un\n\n```\n```\n\n"))
        val section = parseNoteeBlocks(app.editorText).filterIsInstance<NoteeBlock.Container>().single()
        assertEquals(3, section.blocks.count { it !is NoteeBlock.Blank }, "the code is inside the section: ${section.blocks}")
    }

    @Test
    fun underTheLastBlockOfTheNoteTheBlockIsItsNewEnd() = runBlocking {
        open()
        insertUnder("Fin", PaneInsertKind.Table)
        val (first, second) = listOf(Res.string.toolbar_word_column_1, Res.string.toolbar_word_column_2).map { getString(it) }
        app.waitForEditorText("$note\n\n| $first | $second |\n|---|---|\n|  |  |")
        undo()
        app.waitForEditorText(note)
    }

    @Test
    fun aLongPressOffersItToAFinger() = runBlocking {
        isTouch = true
        open()
        insertUnder("Un paragraphe", PaneInsertKind.Divider)
        app.waitForEditorText(note.replace("Un paragraphe\n\n", "Un paragraphe\n\n---\n\n"))
    }

    // The list as it is drawn: a divider between two groups, a family under its one entry, the
    // titles in their words alone as a title's own « Niveau », the lists with their icons
    @Test
    fun theListIsInFiveGroupsWithTheTitlesAndTheListsUnderOneEntryEach() {
        val labels = PaneInsertLabels("Insérer", PaneInsertKind.entries.map { it.name }, PaneInsertFamily.entries.map { "${it.name} ▸" })
        val chosen = mutableListOf<PaneInsertKind>()
        val entries = paneInsertMenuEntries(labels) { chosen += it }
        fun shape(entries: List<NoteeMenuEntry>): List<String> = entries.map { entry ->
            when (entry) {
                is NoteeMenuEntry.Divider -> "|"
                is NoteeMenuEntry.Action -> entry.label
                is NoteeMenuEntry.SubMenu -> entry.label + shape(entry.entries)
                else -> error("no such entry in this list: $entry")
            }
        }
        assertEquals(
            listOf(
                "Text", "Title ▸[Heading1, Heading2, Heading3]", "List ▸[BulletList, NumberedList, Checklist]", "|",
                "Quote", "Code", "|",
                "Table", "Graph", "Map", "Field", "|",
                "Picture", "File", "NoteLink", "|",
                "Section", "Divider",
            ),
            shape(entries),
        )
        val (titles, lists) = entries.filterIsInstance<NoteeMenuEntry.SubMenu>()
        fun iconsOf(menu: NoteeMenuEntry.SubMenu) = menu.entries.filterIsInstance<NoteeMenuEntry.Action>().map { it.icon }
        assertTrue(iconsOf(titles).all { it == null }, "the sizes of a title are words alone")
        assertEquals(3, iconsOf(lists).filterNotNull().toSet().size, "the three lists are told apart by their icons")
        assertTrue(entries.filterIsInstance<NoteeMenuEntry.Action>().all { it.icon != null })
        // Each entry writes its own kind
        (entries + titles.entries + lists.entries).filterIsInstance<NoteeMenuEntry.Action>().forEach { it.onClick() }
        assertEquals(PaneInsertKind.entries.toSet(), chosen.toSet())
        assertEquals(PaneInsertKind.entries.size, chosen.size)
    }

    // An empty line of the note offers Insérer too, writing directly on that line
    @Test
    fun anEmptyLineOffersInserer() = runBlocking {
        open("Un paragraphe\n\n\n\nFin")
        val emptyLine = app.renderedItems.first { it.isAnEmptyLine }
        val paragraph = app.renderedItems.first { !it.isAnEmptyLine }
        val blocks = PaneBlocks(isTouch = false).apply { insertLabels = PaneInsertLabels(insert, PaneInsertKind.entries.map { it.name }, PaneInsertFamily.entries.map { it.name }) }
        var ofTheEmptyLine = emptyList<NoteeMenuEntry>()
        var ofTheParagraph = emptyList<NoteeMenuEntry>()
        var ofAPaneThatOnlyReads = emptyList<NoteeMenuEntry>()
        TestScene {
            CompositionLocalProvider(LocalPaneBlocks provides blocks) {
                ofTheEmptyLine = paneItemMenuEntries(emptyLine, onEditInEditor = {})
                ofTheParagraph = paneItemMenuEntries(paragraph, onEditInEditor = {})
            }
            ofAPaneThatOnlyReads = paneItemMenuEntries(paragraph, onEditInEditor = {})
        }.use { it.renderFrame() }
        fun offers(entries: List<NoteeMenuEntry>) = entries.any { it is NoteeMenuEntry.SubMenu && it.label == insert }
        assertTrue(offers(ofTheParagraph))
        assertTrue(offers(ofTheEmptyLine))
        assertFalse(offers(ofAPaneThatOnlyReads))
    }

    @Test
    fun rightClickOnFocusedEmptyLineBetweenListAndHeadingInsertsWidget() = runBlocking {
        val text = "### Bugs\n\n- un\n- deux\n\n\n### Inspiration"
        open(text)
        val deux = boundsOfText("deux")
        val inspiration = boundsOfText("Inspiration")
        val emptyCenter = Offset(deux.left + 40f, (deux.bottom + inspiration.top) / 2f)

        suspend fun insertAtEmptyLine(kind: PaneInsertKind) {
            scene.clickAt(emptyCenter.x, emptyCenter.y)
            app.waitUntil("the empty line takes the caret") { scene.renderFrame(); scene.focusedFieldText == "" }
            scene.rightClickAt(emptyCenter.x, emptyCenter.y)
            waitForMenu("the empty line's menu offers $insert, it shows ${menuLabels()}") { insert in menuLabels() }
            scene.clickOn(isText(insert))
            waitForMenu("the list shows ${label(kind)}, it shows ${menuLabels()}") { label(kind) in menuLabels() }
            val entry = scene.popupTexts.last { it.first == label(kind) }.second
            scene.clickAt(entry.center.x, entry.center.y)
            app.waitUntil("the menus are closed") { scene.renderFrame(); scene.clockMillis += 1_000; scene.popupCount == 0 }
        }

        insertAtEmptyLine(PaneInsertKind.Divider)
        app.waitForEditorText("### Bugs\n\n- un\n- deux\n\n---\n\n### Inspiration")
        undo()
        app.waitForEditorText(text)
        app.waitUntil("the empty line is back") { scene.renderFrame(); app.renderedItems.any { it.isAnEmptyLine } }

        insertAtEmptyLine(PaneInsertKind.Graph)
        val graph = blocksOf(app.editorText).filterIsInstance<NoteeBlock.Code>().singleOrNull { it.language.startsWith("graph") }
        assertTrue(graph != null && app.editorText.endsWith("\n\n### Inspiration"), "unexpected note: '${app.editorText}'")
        undo()
        app.waitForEditorText(text)
    }

    // A note of a newer Notee is only read by the pane: nothing is written into it
    @Test
    fun aNoteOfANewerNoteeOffersNoInserer() = runBlocking {
        open("::notee{v=99}\n\nUn paragraphe\n\nFin")
        openMenuOn("Un paragraphe")
        assertFalse(insert in menuLabels(), "the menu shows ${menuLabels()}")
    }

    // ---- WHAT EACH KIND WRITES, WHEREVER THE BLOCK IS ----

    // The kinds written at once; the three others first ask which picture, file or note
    private val written = PaneInsertKind.entries.filter { it != PaneInsertKind.Picture && it != PaneInsertKind.File && it != PaneInsertKind.NoteLink }

    // The blocks of a note in the order they are read, those of a section after it, and its sections
    private fun blocksOf(text: String): List<NoteeBlock> {
        fun flat(blocks: List<NoteeBlock>): List<NoteeBlock> = blocks.filter { it !is NoteeBlock.Blank }.flatMap { block ->
            if (block is NoteeBlock.Container) listOf(block) + flat(block.blocks) else listOf(block)
        }
        return flat(parseNoteeBlocks(text))
    }

    // What the pane then shows for the kind: the block Notee reads there
    private fun isTheBlockOf(kind: PaneInsertKind, block: NoteeBlock): Boolean = when (kind) {
        PaneInsertKind.Heading1 -> block is NoteeBlock.Title && block.level == 1
        PaneInsertKind.Heading2 -> block is NoteeBlock.Title && block.level == 2
        PaneInsertKind.Heading3 -> block is NoteeBlock.Title && block.level == 3
        PaneInsertKind.BulletList, PaneInsertKind.NumberedList, PaneInsertKind.Checklist -> block is NoteeBlock.ItemList && block.items.size == 1
        PaneInsertKind.Quote -> block is NoteeBlock.Quote
        PaneInsertKind.Code -> block is NoteeBlock.Code && block.language == ""
        PaneInsertKind.Table -> block is NoteeBlock.Table && block.columns.size == 2
        PaneInsertKind.Graph -> block is NoteeBlock.Code && block.language.startsWith("graph")
        PaneInsertKind.Map -> block is NoteeBlock.Code && block.language.startsWith("map")
        PaneInsertKind.Whiteboard -> block is NoteeBlock.Code && block.language.startsWith("board")
        PaneInsertKind.Field -> block is NoteeBlock.Directive && block.name.startsWith("var")
        PaneInsertKind.Section -> block is NoteeBlock.Container && block.name == "details"
        PaneInsertKind.Divider -> block is NoteeBlock.Divider
        // An empty line, where the cursor waits: no block yet
        PaneInsertKind.Text -> false
        PaneInsertKind.Picture, PaneInsertKind.File, PaneInsertKind.NoteLink -> false
    }

    // Every kind, after each block of notes of every shape: the note keeps all its blocks as they
    // were, gets exactly the one block of the kind right under the block chosen, the cursor in it,
    // and Annuler gives the note back in one step
    @Test
    fun eachKindWritesOneValidBlockRightUnderTheBlockChosenAndNothingElse() = runBlocking {
        val notes = listOf(
            "Seul",
            "Seul\n",
            "Un\n\nDeux\n",
            "Un\nDeux",
            "Un\r\n\r\nDeux\r\n",
            "# Titre\n- a\n- b\n> citation\n\n---\n\n| a |\n|---|\n| 1 |\n\n```\ncode\n```\n\n::var[Age]{champ=4}\n",
            ":::details[Section]{open}\n\nDedans un\n\nDedans deux\n\n:::\n\nAprès",
        )
        for ((index, text) in notes.withIndex()) {
            val (_, opened) = app.folder("Folder $index", "Note" to text)
            session.openNote(opened.single().id)
            app.waitForEditorText(text)
            val before = blocksOf(text)
            // The blocks that hold no other, as they are written
            fun leavesOf(blocks: List<NoteeBlock>, note: String) = blocks.filter { it !is NoteeBlock.Container }.map { note.substring(it.start, it.end) }
            for (kind in written) for (anchor in before) {
                val what = "$kind after '${text.substring(anchor.start, anchor.end).take(20)}' of note $index"
                val place = PanePlace(app.bufferId, text, anchor.start until anchor.end)
                val words = kind.words.map { getString(it) }
                var isWritten = false
                app.ui { isWritten = session.writePaneInsert(place, kind.toolbarWrite(words)!!) }
                assertTrue(isWritten, "nothing was written: $what")
                val after = app.editorText
                val blocks = blocksOf(after)
                val leaves = blocks.filter { it !is NoteeBlock.Container }
                // How many blocks start before the end of the one chosen: the new one comes next
                val at = before.count { it !is NoteeBlock.Container && it.start < anchor.end }
                val added = when (kind) {
                    PaneInsertKind.Text -> null
                    // An empty section is no block that holds no other: found among the sections
                    PaneInsertKind.Section -> blocks.filterIsInstance<NoteeBlock.Container>().singleOrNull { it.start >= anchor.end && it.blocks.none { inside -> inside !is NoteeBlock.Blank } }
                    else -> leaves.getOrNull(at)
                }
                if (kind != PaneInsertKind.Text) {
                    assertTrue(added != null && isTheBlockOf(kind, added), "$what: no such block under it, the note is '$after'")
                    assertEquals(before.size + 1, blocks.size, "$what gave other blocks: '$after'")
                    // The cursor is in the new block, where the toolbar leaves it
                    val cursor = session.editorStateFlow.value.textFieldValue.selection
                    assertTrue(cursor.min >= added.start && cursor.max <= added.end, "$what: the cursor is at $cursor, the block at ${added.start}..${added.end}")
                } else {
                    assertEquals(before.size, blocks.size, "$what gave a block: '$after'")
                    assertTrue(after.length > text.length, "$what wrote no line")
                }
                // Every block of the note is as it was, around the new one
                val others = if (added == null || added is NoteeBlock.Container) leavesOf(blocks, after) else leavesOf(blocks, after).filterIndexed { i, _ -> i != at }
                assertEquals(leavesOf(before, text), others, "$what changed the note: '$after'")
                app.ui { session.undo(app.bufferId) }
                assertEquals(text, app.editorText, "Annuler after $what")
            }
        }
    }

    // A place chosen in a text the note no longer is writes nothing
    @Test
    fun aPlaceOfAnOlderTextWritesNothing() = runBlocking {
        open("Un\n\nDeux")
        val place = PanePlace(app.bufferId, "Un\n\nDeuz", 0 until 2)
        var isWritten = true
        app.ui { isWritten = session.writePaneInsert(place, PaneInsertKind.Divider.toolbarWrite(emptyList())!!) }
        assertFalse(isWritten)
        assertEquals("Un\n\nDeux", app.editorText)
    }

    // ---- THE TOOLBAR AND THE LIST NEVER FALL BEHIND EACH OTHER ----

    // What « Insérer » offers for a button of the editor's toolbar; none for what is no block: the
    // marks of a text, a link in a text, Annuler and Rétablir. The when has no else: a new button of
    // the toolbar does not compile until it is given its kinds here, or the reason it has none
    private fun kindsOf(action: ToolbarItemAction): List<PaneInsertKind> = when (action) {
        is ToolbarItemAction.OnHeadingButtonClicked -> when (action.level) {
            1 -> listOf(PaneInsertKind.Heading1)
            2 -> listOf(PaneInsertKind.Heading2)
            3 -> listOf(PaneInsertKind.Heading3)
            else -> listOf(PaneInsertKind.Text) // « Normal »: a paragraph
        }
        ToolbarItemAction.OnCheckBoxButtonClicked -> listOf(PaneInsertKind.Checklist)
        ToolbarItemAction.OnBlockquoteButtonClicked -> listOf(PaneInsertKind.Quote)
        ToolbarItemAction.OnCodeButtonClicked -> listOf(PaneInsertKind.Code)
        ToolbarItemAction.OnTableButtonClicked -> listOf(PaneInsertKind.Table)
        ToolbarItemAction.OnGraphButtonClicked -> listOf(PaneInsertKind.Graph)
        ToolbarItemAction.OnMapButtonClicked -> listOf(PaneInsertKind.Map)
        ToolbarItemAction.OnInsertNewWhiteboardClicked -> listOf(PaneInsertKind.Whiteboard)
        ToolbarItemAction.OnEmbedExistingWhiteboardClicked -> emptyList()
        ToolbarItemAction.OnFieldButtonClicked -> listOf(PaneInsertKind.Field)
        ToolbarItemAction.OnMediaButtonClicked -> listOf(PaneInsertKind.Picture)
        ToolbarItemAction.OnJoinFileButtonClicked -> listOf(PaneInsertKind.File)
        ToolbarItemAction.OnNoteLinkButtonClicked -> listOf(PaneInsertKind.NoteLink)
        ToolbarItemAction.OnCollapsedSectionButtonClicked -> listOf(PaneInsertKind.Section)
        // Marks of the text selected, and the link of a text: no block
        ToolbarItemAction.OnBoldButtonClicked, ToolbarItemAction.OnItalicButtonClicked, ToolbarItemAction.OnUnderlineButtonClicked,
        ToolbarItemAction.OnStrikethroughButtonClicked, is ToolbarItemAction.OnColorTextButtonClicked,
        ToolbarItemAction.OnHighlightTextButtonClicked, ToolbarItemAction.OnRemoveSyntaxClicked, ToolbarItemAction.OnLinkButtonClicked -> emptyList()
        ToolbarItemAction.OnUndoButtonClicked, ToolbarItemAction.OnRedoButtonClicked -> emptyList()
    }

    @Test
    fun insererOffersEveryBlockTheToolbarWritesAndNamesItAsTheToolbarDoes() = runBlocking {
        val toolbar = app.editorViewModel.editorUiState.toolbarItemList.first { it.isNotEmpty() }
        val buttons = toolbar.flatMap { item -> item.dropdownItems?.map { it.labelResourceId } ?: listOfNotNull(item.labelResourceId) }
        // Every action of the toolbar, the headings at each of their sizes
        val actions = ToolbarItemAction::class.java.declaredClasses.flatMap { type ->
            when (type) {
                ToolbarItemAction.OnHeadingButtonClicked::class.java -> (0..3).map { ToolbarItemAction.OnHeadingButtonClicked(it) }
                ToolbarItemAction.OnColorTextButtonClicked::class.java -> emptyList()
                // An object: the action itself
                else -> listOf(type.getDeclaredField("INSTANCE").get(null) as ToolbarItemAction)
            }
        }
        assertTrue(actions.size > 20, "the actions of the toolbar were not found: $actions")
        val offered = actions.flatMap(::kindsOf).toSet()
        // What the list has that the toolbar has no button for: the two lists with no box, the divider
        assertEquals(setOf(PaneInsertKind.BulletList, PaneInsertKind.NumberedList, PaneInsertKind.Divider), PaneInsertKind.entries.toSet() - offered)
        // In the toolbar's own words, except the paragraph, which the + always named so
        (offered - PaneInsertKind.Text).forEach { kind ->
            assertTrue(kind.label in buttons, "$kind is not named as a button of the toolbar is")
        }
        // Each of them is written by the toolbar's own function: PaneBlockWritesTest reads what it writes
    }

    // ---- RIGHT-CLICK INSERTION OF MAP WIDGET IN PRETTY VIEW ----

    private suspend fun rightClickPointAndInsertKind(at: Offset, kind: PaneInsertKind, hoverInsertSubMenu: Boolean = false) {
        scene.rightClickAt(at.x, at.y)
        waitForMenu("the context menu is open, it shows ${menuLabels()}") { scene.popupCount == 1 && insert in menuLabels() }
        if (hoverInsertSubMenu) {
            val insertEntry = scene.popupTexts.first { it.first == insert }.second
            scene.hoverAt(insertEntry.center.x, insertEntry.center.y)
        } else {
            scene.clickOn(isText(insert))
        }
        val family = kind.family
        if (family != null) {
            waitForMenu("the list shows ${label(family)}") { label(family) in menuLabels() }
            scene.clickOn(isText(label(family)))
        }
        waitForMenu("the list shows ${label(kind)}, it shows ${menuLabels()}") { label(kind) in menuLabels() }
        val entry = scene.popupTexts.last { it.first == label(kind) }.second
        scene.clickAt(entry.center.x, entry.center.y)
        app.waitUntil("the menus are closed") { scene.renderFrame(); scene.clockMillis += 1_000; scene.popupCount == 0 }
    }

    private suspend fun rightClickGapAndInsertKind(at: Offset, kind: PaneInsertKind) {
        scene.rightClickAt(at.x, at.y)
        waitForMenu("the gap menu is open, it shows ${menuLabels()}") { scene.popupCount == 1 && label(kind) in menuLabels() }
        val entry = scene.popupTexts.last { it.first == label(kind) }.second
        scene.clickAt(entry.center.x, entry.center.y)
        app.waitUntil("the gap menu is closed") { scene.renderFrame(); scene.clockMillis += 1_000; scene.popupCount == 0 }
    }

    @Test
    fun rightClickInsertsMapWidgetUnderABlockByClickAndByHover() = runBlocking {
        open()
        val title = getString(Res.string.toolbar_word_title)
        insertUnder("Un paragraphe", PaneInsertKind.Map)
        val underParagraph = note.replace("Un paragraphe\n\n", "Un paragraphe\n\n```map-3d $title\n```\n\n")
        app.waitForEditorText(underParagraph)
        app.waitUntil("the map widget is rendered") {
            scene.renderFrame()
            app.renderedItems.any { it is CompositionItem.Map }
        }
        undo()
        app.waitForEditorText(note)
        app.waitUntil("the pane shows Fin again") {
            scene.renderFrame()
            scene.texts.any { it.first == "Fin" }
        }

        val finBounds = boundsOfText("Fin")
        rightClickPointAndInsertKind(Offset(finBounds.left + 4f, finBounds.center.y), PaneInsertKind.Map, hoverInsertSubMenu = true)
        app.waitForEditorText("$note\n\n```map-3d $title\n```")
        app.waitUntil("the map widget is rendered after hovering Insérer") {
            scene.renderFrame()
            app.renderedItems.any { it is CompositionItem.Map }
        }
    }

    @Test
    fun rightClickOnAutoOpenedEndParagraphInEmptyNoteInsertsMapWidget() = runBlocking {
        isFullScreenFlow.value = true
        val (folder, notes) = app.folder("EmptyAuto", "Vide" to "")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("")
        app.waitUntil("the auto-opened end paragraph is focused") {
            scene.renderFrame()
            scene.textFields.isNotEmpty()
        }
        val title = getString(Res.string.toolbar_word_title)
        val fieldCenter = scene.textFields.first().second
        rightClickPointAndInsertKind(fieldCenter, PaneInsertKind.Map)
        app.waitForEditorText("```map-3d $title\n```")
        app.waitUntil("the map widget is rendered and endParagraph is cleared") {
            scene.renderFrame()
            app.renderedItems.singleOrNull() is CompositionItem.Map && scene.textFields.isEmpty()
        }
        undo()
        app.waitForEditorText("")
    }

    @Test
    fun rightClickOnEndParagraphBelowLastBlockInsertsMapWidget() = runBlocking {
        val text = "Premier paragraphe"
        open(text)
        val bounds = boundsOfText(text)
        scene.clickAt(bounds.center.x, bounds.bottom + 60f)
        app.waitUntil("endParagraph opens below the last block") {
            scene.renderFrame()
            scene.textFields.isNotEmpty()
        }
        val title = getString(Res.string.toolbar_word_title)
        val fieldCenter = scene.textFields.first().second
        rightClickPointAndInsertKind(fieldCenter, PaneInsertKind.Map)
        app.waitForEditorText("$text\n\n```map-3d $title\n```")
        app.waitUntil("the map widget is rendered below the last block") {
            scene.renderFrame()
            app.renderedItems.any { it is CompositionItem.Map }
        }
    }

    @Test
    fun rightClickOnPlacedParagraphInGapAboveFirstBlockAndInEmptySectionInsertsMapWidget() = runBlocking {
        val title = getString(Res.string.toolbar_word_title)

        // 1. Gap between two blocks
        val betweenText = "Un\n\nDeux"
        val (f1, n1) = app.folder("PlacedBetween", "Note" to betweenText)
        app.ui { app.clickNote(f1, n1[0]) }
        app.waitForEditorText(betweenText)
        app.waitUntil("pane shows Deux") { scene.renderFrame(); scene.texts.any { it.first == "Deux" } }
        val unBounds = boundsOfText("Un")
        scene.clickAt(unBounds.center.x, unBounds.bottom + 4f)
        app.waitUntil("placedParagraph opens in gap") { scene.renderFrame(); scene.textFields.isNotEmpty() }
        rightClickPointAndInsertKind(scene.textFields.first().second, PaneInsertKind.Map)
        app.waitForEditorText("Un\n\n```map-3d $title\n```\n\nDeux")

        // 2. Above the first block (top gap, e.g. above a leading block)
        val aboveText = "Premier\n\nFin"
        val (f2, n2) = app.folder("PlacedAbove", "Note" to aboveText)
        app.ui { app.clickNote(f2, n2[0]) }
        app.waitForEditorText(aboveText)
        app.waitUntil("pane shows Fin") { scene.renderFrame(); scene.texts.any { it.first == "Fin" } }
        val premierBounds = boundsOfText("Premier")
        scene.clickAt(premierBounds.center.x, premierBounds.top - 4f)
        app.waitUntil("placedParagraph opens above first block") { scene.renderFrame(); scene.textFields.isNotEmpty() }
        rightClickPointAndInsertKind(scene.textFields.first().second, PaneInsertKind.Map)
        app.waitForEditorText("```map-3d $title\n```\n\n$aboveText")

        // 3. Inside an empty open :::details section
        val sectionText = ":::details[Section]{open}\n:::\n\nAprès"
        val (f3, n3) = app.folder("PlacedSection", "Note" to sectionText)
        app.ui { app.clickNote(f3, n3[0]) }
        app.waitForEditorText(sectionText)
        app.waitUntil("pane shows Après") { scene.renderFrame(); scene.texts.any { it.first == "Après" } }
        val sectionBounds = boundsOfText("Section")
        scene.clickAt(sectionBounds.center.x, sectionBounds.bottom + 12f)
        app.waitUntil("placedParagraph opens inside empty section") { scene.renderFrame(); scene.textFields.isNotEmpty() }
        rightClickPointAndInsertKind(scene.textFields.first().second, PaneInsertKind.Map)
        app.waitUntil("map widget is inserted inside the section") {
            val container = parseNoteeBlocks(app.editorText).filterIsInstance<NoteeBlock.Container>().singleOrNull()
            container?.blocks?.any { it is NoteeBlock.Code && it.language == "map-3d" } == true
        }
    }

    @Test
    fun rightClickOnAndBelowFocusedPinnedSpanParagraphInsertsMapWidget() = runBlocking {
        isFullScreenFlow.value = true
        val title = getString(Res.string.toolbar_word_title)

        // 1. Empty note after pressing Enter ("\n"): right-click ON it, then undo and right-click BELOW it
        val (f1, n1) = app.folder("PinnedBlank", "Vide" to "")
        app.ui { app.clickNote(f1, n1[0]) }
        app.waitForEditorText("")
        app.waitUntil("empty note focuses") { scene.renderFrame(); scene.textFields.isNotEmpty() }
        scene.pressKey(Key.Enter)
        app.waitForEditorText("\n")
        app.settle()
        scene.renderFrame()
        rightClickPointAndInsertKind(scene.textFields.first().second, PaneInsertKind.Map)
        app.waitUntil("map inserted from right-click ON blank-only pinnedSpan") {
            parseNoteeBlocks(app.editorText).any { it is NoteeBlock.Code && it.language == "map-3d" }
        }
        app.waitUntil("map widget renders") { scene.renderFrame(); app.renderedItems.any { it is CompositionItem.Map } }

        val (f1b, n1b) = app.folder("PinnedBlankBelow", "Vide" to "")
        app.ui { app.clickNote(f1b, n1b[0]) }
        app.waitForEditorText("")
        app.waitUntil("empty note 2 focuses") { scene.renderFrame(); scene.textFields.isNotEmpty() }
        scene.pressKey(Key.Enter)
        app.waitForEditorText("\n")
        app.settle()
        scene.renderFrame()
        val blankBounds = scene.focusedBounds!!
        rightClickGapAndInsertKind(Offset(blankBounds.left + 40f, blankBounds.bottom + 60f), PaneInsertKind.Map)
        app.waitUntil("map inserted from right-click BELOW blank-only pinnedSpan") {
            parseNoteeBlocks(app.editorText).any { it is NoteeBlock.Code && it.language == "map-3d" }
        }

        // 2. Empty note after Enter + typing ("\nBonjour"): right-click ON and BELOW it
        val (f2, n2) = app.folder("PinnedLeadingBlank", "Vide" to "")
        app.ui { app.clickNote(f2, n2[0]) }
        app.waitForEditorText("")
        app.waitUntil("empty note 3 focuses") { scene.renderFrame(); scene.textFields.isNotEmpty() }
        scene.pressKey(Key.Enter)
        scene.typeText("Bonjour")
        app.waitForEditorText("\nBonjour")
        app.settle()
        scene.renderFrame()
        rightClickPointAndInsertKind(scene.textFields.first().second, PaneInsertKind.Map)
        app.waitUntil("map inserted after Bonjour from right-click ON it") {
            app.editorText.contains("Bonjour") && app.editorText.contains("```map-3d $title\n```")
        }
        undo()
        app.waitForEditorText("\nBonjour")
        app.settle()
        scene.renderFrame()
        val bonjourBounds = scene.focusedBounds ?: boundsOfText("Bonjour")
        rightClickGapAndInsertKind(Offset(bonjourBounds.left + 40f, bonjourBounds.bottom + 60f), PaneInsertKind.Map)
        app.waitUntil("map inserted after Bonjour from right-click BELOW it") {
            app.editorText.contains("Bonjour") && app.editorText.contains("```map-3d $title\n```")
        }

        // 3. Multi-paragraph focused pinnedSpan ("Un\n\nDeux")
        val (f3, n3) = app.folder("PinnedMulti", "Multi" to "Un")
        app.ui { app.clickNote(f3, n3[0]) }
        app.waitForEditorText("Un")
        app.waitUntil("pane shows Un") { scene.renderFrame(); scene.texts.any { it.first == "Un" } }
        val un = boundsOfText("Un")
        scene.clickAt(un.right - 2f, un.center.y)
        app.waitUntil("Un is focused") { scene.renderFrame(); scene.focusedFieldText == "Un" }
        scene.pressKey(Key.Enter)
        scene.pressKey(Key.Enter)
        scene.typeText("Deux")
        app.waitForEditorText("Un\n\nDeux")
        app.settle()
        scene.renderFrame()
        rightClickPointAndInsertKind(scene.textFields.first().second, PaneInsertKind.Map)
        app.waitForEditorText("Un\n\nDeux\n\n```map-3d $title\n```")
        app.waitUntil("map widget renders after multi-paragraph pinnedSpan") {
            scene.renderFrame()
            app.renderedItems.any { it is CompositionItem.Map }
        }
    }
}
