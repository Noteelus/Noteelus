package com.melanoxy.noteelus.core.filekit.exif

internal expect fun readPlatformPhotoExif(bytes: ByteArray): MapPhotoExif
