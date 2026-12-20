package com.melanoxy.noteelus.data.services

// Conservative memory ceiling for ZIP imports in a browser tab (64 MiB).
internal actual fun memoryForAnImport(): Long = 64L * 1024L * 1024L
