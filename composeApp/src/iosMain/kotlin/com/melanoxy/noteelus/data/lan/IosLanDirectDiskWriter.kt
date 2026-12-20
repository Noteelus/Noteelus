package com.melanoxy.noteelus.data.lan

class IosLanDirectDiskWriter : LanDirectDiskWriter {
    override val canChooseFolder: Boolean = false
    override fun defaultFolderLabel(): String = "Files"
    override suspend fun saveFile(fileName: String, bytes: ByteArray, customFolder: String?): LanDiskSaveResult? = null
}
