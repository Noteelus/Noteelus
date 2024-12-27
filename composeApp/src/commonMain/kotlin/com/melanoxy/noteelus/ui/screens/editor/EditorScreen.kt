package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.ui.components.fileKit.core.PickerMode
import com.melanoxy.noteelus.ui.components.fileKit.rememberFilePickerLauncher
import com.melanoxy.noteelus.ui.components.items.searchBar.SearchBarEditor
import com.melanoxy.noteelus.ui.components.items.TextFieldWithLineCount
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTabContent
import com.melanoxy.noteelus.ui.components.items.toolbar.DefaultResponsiveToolbarStyle
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbar
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.SmallPadding
import kotlinx.coroutines.flow.collectLatest

@Composable
fun EditorScreen(
    editorUiState: EditorUiState,
    onEditorTextFieldValueChange: (TextFieldValue) -> Unit,
    onKeyShortcutPressed: (KeyShortcut) -> Unit
) {

    // ---- FILE PICKER / SAVER ----

    val multipleFilesPicker = rememberFilePickerLauncher(
        mode = PickerMode.Multiple(),
        title = "Multiple files picker", // todo replace with StringResources
        initialDirectory = null,
        onResult = editorUiState.onSelectedNewFilesToJoin,
        platformSettings = LocalAppConfiguration.current.platformSettings
    )


    // ---- EDITOR EVENT ----



    LaunchedEffect(true) {

        editorUiState.editorEventSharedFlow.collectLatest { event ->
            when (event) {
                EditorEvent.OpenPickerFiles -> multipleFilesPicker.launch()
            }
        }

    }

    //val editorTextFieldValue by editorUiState.editorTextFieldValueStateFlow.collectAsStateWithLifecycle()
    val toolbarItemList by editorUiState.toolbarItemList.collectAsStateWithLifecycle()
    val isSearchBarForEditorVisible by editorUiState.searchBarEditorUiState.isSearchBarEditorVisible.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.padding(top = SmallPadding).fillMaxSize()
            .background(MaterialTheme.colorScheme.primaryContainer)
    ) {

        // ---- TAB NOTE SELECTION (IN THE CURRENT SPACE) ----

        NoteeTabContent(
            modifier = Modifier,
            noteeTabUiState = editorUiState.noteeTabUiState
        )

        // ---- SEARCH BAR & REPLACE BAR ----

        AnimatedVisibility(isSearchBarForEditorVisible) {
            SearchBarEditor(
                modifier = Modifier.padding(SmallPadding),
                searchBarEditorUiState = editorUiState.searchBarEditorUiState
            )
        }

        // ---- EDITOR ----

        TextFieldWithLineCount(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = DefaultPadding)
                .padding(start = MediumPadding, end = DefaultPadding),
            textFieldValueStateFlow = editorUiState.editorTextFieldValueStateFlow,
            onValueChange = onEditorTextFieldValueChange,
            onKeyShortcutPressed = onKeyShortcutPressed
        )

        // ---- TOOLBAR FOR EDITOR ----

        ResponsiveToolbar(
            modifier = Modifier.fillMaxWidth(),
            responsiveToolbarStyle = DefaultResponsiveToolbarStyle(),
            items = toolbarItemList,
        )

    }

}
