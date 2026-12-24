package com.melanoxy.noteelus.data.lan

class IosLanDirectDiskWriter : LanDirectDiskWriter {
    override val canChooseFolder: Boolean = false
    override fun defaultFolderLabel(): String = "Files"
    override suspend fun createFile(fileName: String, customFolder: String?): LanDiskFile? = null
}
