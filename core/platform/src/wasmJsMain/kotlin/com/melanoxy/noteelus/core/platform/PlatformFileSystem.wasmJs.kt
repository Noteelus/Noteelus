package com.melanoxy.noteelus.core.platform

import okio.FileSystem

val webInMemoryFileSystem = InMemoryFileSystem()

actual val platformFileSystem: FileSystem = webInMemoryFileSystem
