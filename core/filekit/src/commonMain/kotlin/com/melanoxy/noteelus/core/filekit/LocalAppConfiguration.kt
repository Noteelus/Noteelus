package com.melanoxy.noteelus.core.filekit

import androidx.compose.runtime.getValue
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import androidx.compose.runtime.*

val LocalAppConfiguration = compositionLocalOf<AppConfiguration> {
    error("No Configuration provided")
}
