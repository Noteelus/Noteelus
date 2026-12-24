package com.melanoxy.noteelus.core.platform

// Reads the text of a picture with what the device itself holds: neither the picture nor its text
// leaves it. A picture of an encrypted container comes here opened, so no reader writes it to a file
interface ImageTextReader {
    // False where the device has nothing to read with, as a Linux without Tesseract
    val isAvailable: Boolean get() = true

    // The lines of an encoded picture (PNG, JPEG, WebP...), in the order they are read, empty when it
    // holds none. The picture is turned as its Exif says. Throws when it cannot be read
    suspend fun read(picture: ByteArray): String
}

// The longest side a picture is read at: enough for a page of small print, and under what the
// engines of the systems take
const val MAX_IMAGE_TEXT_SIDE = 4096
