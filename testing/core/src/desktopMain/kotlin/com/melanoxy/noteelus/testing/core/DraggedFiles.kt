@file:OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.geometry.Offset
import com.melanoxy.noteelus.testing.core.TestScene
import java.awt.Point
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.io.File
import javax.swing.SwingUtilities

// Files dragged from the Finder or the Explorer onto the window, which a test cannot do: these send
// the scene what the window's drop target sends it for such a drag, event by event as
// AwtDragAndDropManager does, with the transferable AWT would give (a list of files) and the
// pointer where the test says. Nothing here knows what takes the files: it is the scene's own drop
// handling that answers, the modifier of the element under the pointer, or the dialog's
//
// A drag goes on from dragFilesTo to the next, and ends with dropFilesAt or dragLeaves

private class DraggedFilesTransferable(val files: List<File>) : Transferable {
    override fun getTransferDataFlavors() = arrayOf(DataFlavor.javaFileListFlavor)
    override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.javaFileListFlavor
    override fun getTransferData(flavor: DataFlavor): Any = files
}

// The event as the window makes it from AWT's: the pointer in pixels of the scene
private fun TestScene.eventOf(native: Any?, at: Offset): DragAndDropEvent {
    val constructor = DragAndDropEvent::class.java.declaredConstructors.single { it.parameterCount == 3 }
    constructor.isAccessible = true
    return constructor.newInstance(null, native, at.packedValue) as DragAndDropEvent
}

private fun TestScene.dragEventOf(files: List<File>, at: Offset): DropTargetDragEvent {
    val transferable = DraggedFilesTransferable(files)
    val point = Point((at.x / density).toInt(), (at.y / density).toInt())
    return object : DropTargetDragEvent(DropTarget().dropTargetContext, point, DnDConstants.ACTION_COPY, DnDConstants.ACTION_COPY_OR_MOVE) {
        override fun getTransferable() = transferable
    }
}

private fun TestScene.dropEventOf(files: List<File>, at: Offset): DropTargetDropEvent {
    val transferable = DraggedFilesTransferable(files)
    val point = Point((at.x / density).toInt(), (at.y / density).toInt())
    return object : DropTargetDropEvent(DropTarget().dropTargetContext, point, DnDConstants.ACTION_COPY, DnDConstants.ACTION_COPY_OR_MOVE) {
        override fun getTransferable() = transferable
    }
}

private val drags = java.util.WeakHashMap<TestScene, Boolean>()

// The files come in, or move, to where the pointer is. True when something there takes them: the
// window then shows the copy cursor, and refuses with the « not here » one otherwise
fun TestScene.dragFilesTo(files: List<File>, x: Float, y: Float): Boolean {
    var isTaken = false
    SwingUtilities.invokeAndWait {
        val root = composeScene.rootDragAndDropNode
        val event = eventOf(dragEventOf(files, Offset(x, y)), Offset(x, y))
        if (drags[this] != true && root.acceptDragAndDropTransfer(event)) {
            drags[this] = true
            root.onStarted(event)
            root.onEntered(event)
        }
        // AWT tells where the pointer is right after the files come in, and goes on telling: it is
        // there that an element under the pointer is entered
        if (drags[this] == true) root.onMoved(event)
        isTaken = drags[this] == true && root.hasEligibleDropTarget
    }
    return isTaken
}

// The files are dropped there, after coming in if they had not: true when the drop was taken
fun TestScene.dropFilesAt(files: List<File>, x: Float, y: Float): Boolean {
    dragFilesTo(files, x, y)
    var isTaken = false
    SwingUtilities.invokeAndWait {
        val root = composeScene.rootDragAndDropNode
        val event = eventOf(dropEventOf(files, Offset(x, y)), Offset(x, y))
        isTaken = drags[this] == true && root.onDrop(event)
        root.onEnded(event)
        drags.remove(this)
    }
    return isTaken
}

// The files go back out of the window, the drag ends
fun TestScene.dragLeaves() {
    SwingUtilities.invokeAndWait {
        val root = composeScene.rootDragAndDropNode
        val event = eventOf(null, Offset.Zero)
        root.onExited(event)
        root.onEnded(event)
        drags.remove(this)
    }
}
