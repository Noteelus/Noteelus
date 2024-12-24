package com.melanoxy.noteelus.ui.components.fileKit.core

expect object FileKit {
    suspend fun <Out> pickFile(
        type: PickerType = PickerType.File(),
        mode: PickerMode<Out>,
        title: String? = null,
        initialDirectory: String? = null,
        platformSettings: FileKitPlatformSettings? = null,
    ): Out?

    suspend fun pickDirectory(
        title: String? = null,
        initialDirectory: String? = null,
        platformSettings: FileKitPlatformSettings? = null,
    ): PlatformDirectory?

    fun isDirectoryPickerSupported(): Boolean

    suspend fun saveFile(
        bytes: ByteArray? = null,
        baseName: String = "file",
        extension: String,
        initialDirectory: String? = null,
        platformSettings: FileKitPlatformSettings? = null,
    ): PlatformFile?

    suspend fun isSaveFileWithoutBytesSupported(): Boolean
}

suspend fun FileKit.pickFile(
    type: PickerType = PickerType.File(),
    title: String? = null,
    initialDirectory: String? = null,
    platformSettings: FileKitPlatformSettings? = null,
): PlatformFile? {
    return pickFile(
        type = type,
        mode = PickerMode.Single,
        title = title,
        initialDirectory = initialDirectory,
        platformSettings = platformSettings,
    )
}
