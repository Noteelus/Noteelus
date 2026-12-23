package com.melanoxy.noteelus.data.services

import okio.FileSystem

internal val webInMemoryFileSystem = InMemoryFileSystem()

actual val platformFileSystem: FileSystem = webInMemoryFileSystem
