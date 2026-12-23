package com.melanoxy.noteelus.ui.components.fileKit

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKit

@Composable
internal actual fun InitFileKit() {
    if (!LocalInspectionMode.current) {
        val context = LocalContext.current
        val registry = LocalActivityResultRegistryOwner.current?.activityResultRegistry

        // if null then MainActivity is not an Activity that implements ActivityResultRegistryOwner e.g. ComponentActivity
        // This should not generally happen
        // Calls to launcher should fail with FileKitNotInitializedException if it wasn't previously initialized
        if (registry != null) {
            LaunchedEffect(Unit) {
                FileKit.init(context, registry)
            }
        }
    }
}
