package com.melanoxy.noteelus.core.platform

// Conservative memory ceiling for ZIP imports in a browser tab (64 MiB).
actual fun memoryForAnImport(): Long = 64L * 1024L * 1024L
