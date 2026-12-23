package com.melanoxy.noteelus.core.platform

import coil3.ComponentRegistry
import coil3.ImageLoader

expect fun ComponentRegistry.Builder.addWebImageDecoder()

expect fun ImageLoader.Builder.configureWebImageLoader()

expect fun platformLogMediaDiagnostic(message: String)
