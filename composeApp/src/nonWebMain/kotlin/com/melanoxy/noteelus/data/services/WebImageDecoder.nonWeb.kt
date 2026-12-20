package com.melanoxy.noteelus.data.services

import coil3.ComponentRegistry
import coil3.ImageLoader

internal actual fun ComponentRegistry.Builder.addWebImageDecoder() = Unit

internal actual fun ImageLoader.Builder.configureWebImageLoader() = Unit

internal actual fun platformLogMediaDiagnostic(message: String) = Unit
