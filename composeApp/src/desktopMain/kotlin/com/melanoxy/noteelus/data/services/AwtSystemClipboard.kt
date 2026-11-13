package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.vault.SystemClipboard
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection

// The computer's clipboard, as the lock of an encrypted container reads and empties it
class AwtSystemClipboard : SystemClipboard {
    override fun text(): String? {
        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        return if (clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) clipboard.getData(DataFlavor.stringFlavor) as? String else null
    }

    override fun clear() {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(""), null)
    }

    override fun copy(text: String) {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }
}
