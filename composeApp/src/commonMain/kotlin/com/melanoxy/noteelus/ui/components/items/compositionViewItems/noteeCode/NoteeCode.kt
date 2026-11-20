package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeCode

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.ui.components.codeDetector.utils.highlightSearchText
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneSearch
import com.melanoxy.noteelus.ui.screens.composition.NoteeShownEditing
import com.melanoxy.noteelus.ui.screens.composition.NoteeShownTextField
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.LocalPaneLineSpacing
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// A ``` block of the note: its lines as typed, in the font of the editor, and under them the hint
// it may have
@Composable
fun NoteeCode(
    modifier: Modifier = Modifier,
    code: AnnotatedString,
    hint: StringResource? = null,
    // What typing in it writes, null when it is read-only, as a component of a newer version
    editing: NoteeShownEditing? = null,
    menuKey: String? = null,
) {
    val lineSpacing = LocalPaneLineSpacing.current

    if (editing != null) {
        // Typed in as plain text, in the same box and font as at rest
        NoteeShownTextField(
            modifier = modifier.fillMaxWidth()
                .background(Notee.colors.insetBg, RoundedCornerShape(CornerShapeInSize))
                .padding(MediumPadding),
            text = code,
            style = EditorStyle(lineSpacing = lineSpacing).copy(color = Notee.colors.text, fontWeight = FontWeight.Normal),
            editing = editing,
            menuKey = menuKey,
        )
        return
    }

    val activeSearch = LocalPaneSearch.current?.activeSearch
    val displayed = if (activeSearch == null || activeSearch.searchText.isBlank()) code else remember(code, activeSearch) {
        highlightSearchText(
            baseAnnotatedString = code,
            searchOptions = activeSearch.searchOptions,
            searchText = activeSearch.searchText,
            theme = activeSearch.theme,
            selectedMatchIndex = -1,
        ).annotatedString
    }

    Column(modifier = modifier.fillMaxWidth()) {

        SelectionContainer {
            Column {
                Text(
                    modifier = Modifier.fillMaxWidth()
                        .background(Notee.colors.insetBg, RoundedCornerShape(CornerShapeInSize))
                        .padding(MediumPadding),
                    text = displayed,
                    style = EditorStyle(lineSpacing = lineSpacing).copy(
                        color = Notee.colors.text,
                        fontWeight = FontWeight.Normal
                    )
                )

                if (hint != null) Text(
                    modifier = Modifier.padding(horizontal = MediumPadding),
                    text = stringResource(hint),
                    style = NoteeStyle().copy(
                        color = Notee.colors.textFaded,
                        fontSize = SmallTextSize,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Normal
                    )
                )
            }
        }

    }

}
