package com.melanoxy.noteelus.ui.components.fileKit.core

import java.awt.Window

public actual class FileKitPlatformSettings(
    public val parentWindow: Window? = null,
    public val macOS: FileKitMacOSSettings? = null,
)

public class FileKitMacOSSettings(
    public val resolvesAliases: Boolean? = null,
)
