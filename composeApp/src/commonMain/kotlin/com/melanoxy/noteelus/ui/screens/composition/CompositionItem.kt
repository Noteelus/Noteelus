package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.core.notee.NoteeCalloutType
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeApi.NoteeApiUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.isVideoCard
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList.NoteeListUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap.NoteeMapUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeNoteLink.NoteeNoteLinkUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.NoteeTableUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeVariableUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWebClip.NoteeWebClipUiState
import org.jetbrains.compose.resources.StringResource

sealed class CompositionItem {

    // Kept while the note is typed in, so that the rendered pane keeps the item and what it holds
    abstract val key: String

    data class Title(
        override val key: String,
        val uiState: NoteeTitleUiState
    ) : CompositionItem ()

    // editing is null when it is read-only, as in a note of a newer version
    data class Quote(
        override val key: String,
        val quote: AnnotatedString,
        val editing: NoteeShownEditing? = null,
    ) : CompositionItem ()

    // A quote whose first line is [!tip]: its title is null when that line gives none
    data class Callout(
        override val key: String,
        val type: NoteeCalloutType,
        val title: AnnotatedString?,
        val text: AnnotatedString,
        // What typing in its title and in its lines writes, and what its menu's types write
        val titleEditing: NoteeShownEditing? = null,
        val textEditing: NoteeShownEditing? = null,
        val onType: ((NoteeCalloutType) -> Unit)? = null,
    ) : CompositionItem ()

    // onDelete takes its line out, null when it is read-only
    data class Divider(
        override val key: String,
        val onDelete: (() -> Unit)? = null,
    ) : CompositionItem ()

    // A paragraph. editing is null when it is read-only, as in a note of a newer version
    data class Text(
        override val key: String,
        val text: AnnotatedString,
        val editing: NoteeShownEditing? = null,
        // A paragraph opened below the last block, empty until a key is typed: it takes the focus
        val isNew: Boolean = false,
        // An empty line of the note that shows (4.2, line for line): one line of the body text high,
        // the gap around it included. Typing on it starts a paragraph on that line, on the same key
        val isEmptyLine: Boolean = false,
        // How many lines of the note's paragraph it shows, each with a handle of its own; 0 when it
        // shows no whole paragraph, as the text beside a picture: its block's handle alone then
        val lineCount: Int = 0,
    ) : CompositionItem ()

    // The lines of a list, with their bullets, numbers or boxes
    data class ItemList(
        override val key: String,
        val uiState: NoteeListUiState
    ) : CompositionItem ()

    // A table with its caption, its header and its rows, each cell read for its marks
    data class Table(
        override val key: String,
        val uiState: NoteeTableUiState
    ) : CompositionItem ()

    // A gallery of pictures, a sound, a file chip, or a file that is not on this device
    data class Attachment(
        override val key: String,
        val uiState: NoteeAttachmentUiState
    ) : CompositionItem ()

    data class Graph(
        override val key: String,
        val uiState: NoteeGraphUiState
    ) : CompositionItem ()

    data class Map(
        override val key: String,
        val uiState: NoteeMapUiState
    ) : CompositionItem ()

    data class Whiteboard(
        override val key: String,
        val uiState: com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWhiteboard.NoteeWhiteboardUiState
    ) : CompositionItem ()

    data class Variable(
        override val key: String,
        val uiState: NoteeVariableUiState
    ) : CompositionItem ()

    // A :::details section: its title, null when it gives none, and the items inside it, shown only
    // while it is open. Opening or closing it is kept on this device, never written into the note
    data class Details(
        override val key: String,
        val title: AnnotatedString?,
        val isOpen: Boolean,
        val onOpenChange: (Boolean) -> Unit,
        val items: List<CompositionItem>,
        // What typing in its title writes, null when it is read-only
        val titleEditing: NoteeShownEditing? = null,
    ) : CompositionItem ()

    // A ::note line: a chip that names the other note, and opens it
    data class NoteLink(
        override val key: String,
        val uiState: NoteeNoteLinkUiState
    ) : CompositionItem ()

    // A ```api fence: its name, its host and its last answer, with ↻
    data class Api(
        override val key: String,
        val uiState: NoteeApiUiState
    ) : CompositionItem ()

    // A ::: container of a newer version of Notee: the items inside it, in a frame named after it,
    // with the hint it may have
    data class Frame(
        override val key: String,
        val name: String,
        val items: List<CompositionItem>,
        val hint: StringResource? = null,
        val hintArgs: List<String> = emptyList()
    ) : CompositionItem ()

    data class WebClip(
        override val key: String,
        val uiState: NoteeWebClipUiState,
        val items: List<CompositionItem>,
    ) : CompositionItem ()

    // A ``` block: language is the word after the opening ```, empty when there is none. The hint
    // says what it may be when the note is not only code to it
    data class Code(
        override val key: String,
        val language: String,
        val code: AnnotatedString,
        val hint: StringResource? = null,
        // What typing in its lines writes, null when it is read-only, as a component of a newer version
        val editing: NoteeShownEditing? = null,
    ) : CompositionItem ()

    // A line across the top of the pane, as the one of a note written for a newer version of Notee
    data class Banner(
        override val key: String,
        val text: StringResource
    ) : CompositionItem ()

    // A part of a newer version of Notee, as a ::name line this app does not know: its text as
    // typed, in grey, with the hint it may have and what the hint names
    data class Unknown(
        override val key: String,
        val raw: String,
        val hint: StringResource? = null,
        val hintArgs: List<String> = emptyList()
    ) : CompositionItem ()

    // A part of the note that could not be shown: its text as typed, and why in a few words, with
    // what the reason names, as the - of nb-personnes
    data class Error(
        override val key: String,
        val raw: String,
        val reason: StringResource,
        val reasonArgs: List<String> = emptyList(),
        // What can be done about it, as entering the key a note asks for
        val action: CompositionAction? = null,
    ) : CompositionItem ()

}

// Whether the block's first line is no line of text: pictures, a video, a graph, a table, a section
internal val CompositionItem.isTallBlock: Boolean
    get() = when (this) {
        is CompositionItem.Attachment -> uiState.kind == NoteeAttachmentKind.Gallery || uiState.isVideoCard
        is CompositionItem.Graph, is CompositionItem.Map, is CompositionItem.Whiteboard, is CompositionItem.Table, is CompositionItem.Details, is CompositionItem.WebClip -> true
        else -> false
    }

// A button under a card: its words, and what a tap on it does
data class CompositionAction(val label: StringResource, val onClick: () -> Unit)
