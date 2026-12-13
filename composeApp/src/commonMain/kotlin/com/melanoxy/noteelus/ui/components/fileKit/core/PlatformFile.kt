package com.melanoxy.noteelus.ui.components.fileKit.core

expect class PlatformFile {
    val name: String
    val path: String?

    suspend fun readBytes(): ByteArray
    fun getStream(): PlatformInputStream
    fun getSize(): Long?

    fun supportsStreams(): Boolean

    fun canWriteBack(): Boolean
    suspend fun writeText(text: String): Boolean
}

val PlatformFile.baseName: String
    get() = name.substringBeforeLast(".", name)

public val PlatformFile.extension: String
    get() = name.substringAfterLast(".")

expect class PlatformDirectory {
    public val path: String?
}

public typealias PlatformFiles = List<PlatformFile>
