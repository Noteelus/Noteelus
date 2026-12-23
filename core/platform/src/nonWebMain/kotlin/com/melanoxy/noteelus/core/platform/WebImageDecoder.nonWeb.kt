package com.melanoxy.noteelus.core.platform

import coil3.ComponentRegistry
import coil3.ImageLoader

actual fun ComponentRegistry.Builder.addWebImageDecoder() = Unit

actual fun ImageLoader.Builder.configureWebImageLoader() = Unit

actual fun platformLogMediaDiagnostic(message: String) = Unit
