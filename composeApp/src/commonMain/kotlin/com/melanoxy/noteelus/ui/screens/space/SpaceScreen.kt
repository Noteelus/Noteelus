package com.melanoxy.noteelus.ui.screens.space

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.ui.components.fileKit.PhotoItem
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKit
import com.melanoxy.noteelus.ui.components.fileKit.core.PickerMode
import com.melanoxy.noteelus.ui.components.fileKit.core.PickerType
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformDirectory
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.components.fileKit.core.baseName
import com.melanoxy.noteelus.ui.components.fileKit.core.extension
import com.melanoxy.noteelus.ui.components.fileKit.rememberDirectoryPickerLauncher
import com.melanoxy.noteelus.ui.components.fileKit.rememberFilePickerLauncher
import com.melanoxy.noteelus.ui.components.fileKit.rememberFileSaverLauncher
import com.melanoxy.noteelus.ui.components.scroller.DefaultMaterialScrollbarStyle
import com.melanoxy.noteelus.ui.components.scroller.VerticalScrollbar
import com.melanoxy.noteelus.ui.components.scroller.indicator.IndicatorConstants
import com.melanoxy.noteelus.ui.components.scroller.rememberScrollbarAdapter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun SpaceScreen(
    uiState: SpaceUiState,
    onNavigateToSecond: (Int) -> Unit,
) {

    var files: Set<PlatformFile> by remember { mutableStateOf(emptySet()) }
    var directory: PlatformDirectory? by remember { mutableStateOf(null) }
    val platformSettings = LocalAppConfiguration.current.platformSettings

    val singleFilePicker = rememberFilePickerLauncher(
        type = PickerType.Image,
        title = "Single file picker",
        initialDirectory = directory?.path,
        onResult = { file -> file?.let { files += it } },
        platformSettings = platformSettings
    )

    val multipleFilesPicker = rememberFilePickerLauncher(
        type = PickerType.Image,
        mode = PickerMode.Multiple(maxItems = 4),
        title = "Multiple files picker",
        initialDirectory = directory?.path,
        onResult = { file -> file?.let { files += it } },
        platformSettings = platformSettings
    )

    val filePicker = rememberFilePickerLauncher(
        type = PickerType.File(listOf("png")),
        title = "Single file picker, only png",
        initialDirectory = directory?.path,
        onResult = { file -> file?.let { files += it } },
        platformSettings = platformSettings
    )

    val filesPicker = rememberFilePickerLauncher(
        type = PickerType.File(listOf("png")),
        mode = PickerMode.Multiple(),
        title = "Multiple files picker, only png",
        initialDirectory = directory?.path,
        onResult = { file -> file?.let { files += it } },
        platformSettings = platformSettings
    )

    val directoryPicker = rememberDirectoryPickerLauncher(
        title = "Directory picker",
        initialDirectory = directory?.path,
        onResult = { dir -> directory = dir },
        platformSettings = platformSettings
    )

    val saver = rememberFileSaverLauncher { file ->
        file?.let { files += it }
    }

    val scope = rememberCoroutineScope()
    fun saveFile(file: PlatformFile) {
        scope.launch {
            saver.launch(
                bytes = file.readBytes(),
                baseName = file.baseName,
                extension = file.extension,
                initialDirectory = directory?.path
            )
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {

        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Button(
                onClick = { onNavigateToSecond(0) },
                modifier = Modifier
            ) {
                Text("Go to Editor Screen")
            }


            Button(
                onClick = { onNavigateToSecond(1) },
                modifier = Modifier
            ) {
                Text("Go to Notee Screen")
            }

            Button(onClick = { singleFilePicker.launch() }) {
                androidx.compose.material3.Text("Single file picker")
            }

            Button(onClick = { multipleFilesPicker.launch() }) {
                androidx.compose.material3.Text("Multiple files picker")
            }

            Button(onClick = { filePicker.launch() }) {
                androidx.compose.material3.Text("Single file picker, only png")
            }

            Button(onClick = { filesPicker.launch() }) {
                androidx.compose.material3.Text("Multiple files picker, only png")
            }

            Button(
                onClick = { directoryPicker.launch() },
                enabled = FileKit.isDirectoryPickerSupported()
            ) {
                androidx.compose.material3.Text("Directory picker")
            }

            if (FileKit.isDirectoryPickerSupported()) {
                androidx.compose.material3.Text("Selected directory: ${directory?.path ?: "None"}")
            } else {
                androidx.compose.material3.Text("Directory picker is not supported")
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 128.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(files.toList()) {
                    PhotoItem(file = it, onSaveFile = ::saveFile)
                }
            }

        }
    }

 /*   Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

       Text(
            text = uiState.title,
            style = MaterialTheme.typography.body1
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { onNavigateToSecond(0) },
            modifier = Modifier
        ) {
            Text("Go to Editor Screen")
        }


        Button(
            onClick = { onNavigateToSecond(1) },
            modifier = Modifier
        ) {
            Text("Go to Notee Screen")
        }


    }*/


}

