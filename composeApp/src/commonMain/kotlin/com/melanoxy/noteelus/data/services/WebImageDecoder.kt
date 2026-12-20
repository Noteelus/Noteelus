package com.melanoxy.noteelus.data.services

import coil3.ComponentRegistry
import coil3.ImageLoader

internal expect fun ComponentRegistry.Builder.addWebImageDecoder()

internal expect fun ImageLoader.Builder.configureWebImageLoader()

internal expect fun platformLogMediaDiagnostic(message: String)
