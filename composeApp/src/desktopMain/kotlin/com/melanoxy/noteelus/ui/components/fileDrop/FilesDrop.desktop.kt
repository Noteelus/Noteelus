package com.melanoxy.noteelus.ui.components.fileDrop

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import javax.imageio.ImageIO
import javax.swing.ImageIcon

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
actual fun Modifier.filesDropTarget(
    canDrop: () -> Boolean,
    onMove: (Offset) -> Unit,
    onExit: () -> Unit,
    onDrop: (files: List<PlatformFile>, at: Offset) -> Unit,
): Modifier = composed {
    val canDropNow by rememberUpdatedState(canDrop)
    val onMoveNow by rememberUpdatedState(onMove)
    val onExitNow by rememberUpdatedState(onExit)
    val onDropNow by rememberUpdatedState(onDrop)
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val density = LocalDensity.current.density
    // AWT gives the pointer in points of the window, which Compose's own drop turns into pixels so
    fun local(event: DragAndDropEvent): Offset {
        val coordinates = place[0]?.takeIf { it.isAttached } ?: return Offset.Zero
        val point = when (val native = event.nativeEvent) {
            is DropTargetDragEvent -> native.location
            is DropTargetDropEvent -> native.location
            else -> return Offset.Zero
        }
        return coordinates.windowToLocal(Offset(point.x * density, point.y * density))
    }
    val target = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) = onMoveNow(local(event))
            override fun onMoved(event: DragAndDropEvent) = onMoveNow(local(event))
            override fun onExited(event: DragAndDropEvent) = onExitNow()
            override fun onEnded(event: DragAndDropEvent) = onExitNow()
            override fun onDrop(event: DragAndDropEvent): Boolean {
                // The list is read only now: some systems give nothing while the drag goes on
                val files = runCatching { filesOf(event.awtTransferable) }.getOrNull()
                val at = local(event)
                val isTaken = !files.isNullOrEmpty() && canDropNow()
                if (isTaken) onDropNow(files.map { PlatformFile(it) }, at)
                onExitNow()
                return isTaken
            }
        }
    }
    onGloballyPositioned { place[0] = it }.dragAndDropTarget(
        shouldStartDragAndDrop = { event ->
            canDropNow() && event.awtTransferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)
        },
        target = target,
    )
}

private fun filesOf(transferable: Transferable): List<File> =
    (transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>).orEmpty().filterIsInstance<File>()

// The Mac's and Windows' clipboard. Files come first, as the Finder also gives their names as text
// and their icons as a picture. Text stays text, but a browser's picture that carries its address
class AwtClipboardAttachments : ClipboardAttachments {
    override fun read(): ClipboardPaste? {
        val contents = runCatching { Toolkit.getDefaultToolkit().systemClipboard.getContents(null) }.getOrNull() ?: return null
        return pasteOf(contents)
    }
}

// What a clipboard's contents paste as in a note, null for text
internal fun pasteOf(contents: Transferable): ClipboardPaste? {
        return runCatching {
            if (contents.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                val files = filesOf(contents)
                if (files.isNotEmpty()) return@runCatching ClipboardPaste.Files(files.map { PlatformFile(it) })
            }
            val text = if (contents.isDataFlavorSupported(DataFlavor.stringFlavor)) contents.getTransferData(DataFlavor.stringFlavor) as? String else null
            val isAnAddressOnly = text != null && ADDRESS.matches(text.trim())
            if (!contents.isDataFlavorSupported(DataFlavor.imageFlavor) || !text.isNullOrBlank() && !isAnAddressOnly) return@runCatching null
            val image = contents.getTransferData(DataFlavor.imageFlavor) as? Image ?: return@runCatching null
            ClipboardPaste.Picture("${SimpleDateFormat("yyyy-MM-dd HH.mm.ss").format(Date())}.png", pngOf(image))
        }.getOrNull()
}

private val ADDRESS = Regex("https?://\\S+")

// A clipboard's picture is not always drawn yet, nor a BufferedImage: ImageIcon waits for it
private fun pngOf(image: Image): ByteArray {
    val loaded = (image as? BufferedImage) ?: ImageIcon(image).image.let { drawn ->
        BufferedImage(drawn.getWidth(null).coerceAtLeast(1), drawn.getHeight(null).coerceAtLeast(1), BufferedImage.TYPE_INT_ARGB).also {
            val graphics = it.createGraphics()
            graphics.drawImage(drawn, 0, 0, null)
            graphics.dispose()
        }
    }
    return ByteArrayOutputStream().also { ImageIO.write(loaded, "png", it) }.toByteArray()
}
