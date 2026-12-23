package com.melanoxy.noteelus.ui.components.fileKit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.melanoxy.noteelus.data.services.FilePicker
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKit
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKitPlatformSettings
import com.melanoxy.noteelus.ui.components.fileKit.core.PickerMode
import com.melanoxy.noteelus.ui.components.fileKit.core.PickerType
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform

@Composable
fun <Out> rememberFilePickerLauncher(
    type: PickerType = PickerType.File(),
    mode: PickerMode<Out>,
    title: String? = null,
    initialDirectory: String? = null,
    platformSettings: FileKitPlatformSettings? = null,
    onResult: (Out?) -> Unit,
): PickerResultLauncher {
    // Init FileKit
    InitFileKit()

    // Coroutine
    val coroutineScope = rememberCoroutineScope()

    // Updated state
    val currentType by rememberUpdatedState(type)
    val currentMode by rememberUpdatedState(mode)
    val currentTitle by rememberUpdatedState(title)
    val currentInitialDirectory by rememberUpdatedState(initialDirectory)
    val currentPlatformSettings by rememberUpdatedState(platformSettings)
    val currentOnResult by rememberUpdatedState(onResult)

    // FileKit launcher
    val returnedLauncher = remember {
        PickerResultLauncher {
            coroutineScope.launch {
                val picker = KoinPlatform.getKoinOrNull()?.getOrNull<FilePicker>()
                val result = if (picker != null) {
                    picker.pick(
                        type = currentType,
                        mode = currentMode,
                        title = currentTitle,
                        initialDirectory = currentInitialDirectory,
                        platformSettings = currentPlatformSettings,
                    )
                } else {
                    FileKit.pickFile(
                        type = currentType,
                        mode = currentMode,
                        title = currentTitle,
                        initialDirectory = currentInitialDirectory,
                        platformSettings = currentPlatformSettings,
                    )
                }
                currentOnResult(result)
            }
        }
    }

    return returnedLauncher
}

@Composable
internal expect fun InitFileKit()
