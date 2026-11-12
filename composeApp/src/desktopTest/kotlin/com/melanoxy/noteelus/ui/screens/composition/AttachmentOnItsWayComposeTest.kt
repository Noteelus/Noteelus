package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.drive.AttachmentTransfer
import com.melanoxy.noteelus.data.drive.ConflictChoice
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_attachment_coming
import noteelus.composeapp.generated.resources.composition_attachment_not_on_drive
import org.jetbrains.compose.resources.getString
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

private const val BLOCK = "com.melanoxy.noteelus.ui.screens.composition.NoteeCompositionItem"

// While Drive brings a note's files the pane shows « Arrive de Google Drive… » and reads the note
// again as each one starts or comes: the other blocks of the pane are not composed again for it
@OptIn(InternalComposeTracingApi::class)
class AttachmentOnItsWayComposeTest {

    private class BringingDrive : DriveSync {
        override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
        override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
        override fun start() {}
        override suspend fun syncNow() {}
        override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
        override val attachments = MutableStateFlow<Map<String, AttachmentTransfer>>(emptyMap())
    }

    private val drive = BringingDrive()
    private val app = EditorTestApp(driveSync = drive)
    private val blocksComposed = AtomicInteger()

    init {
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = true
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                if (info.substringBefore(" (") == BLOCK) blocksComposed.incrementAndGet()
            }
            override fun traceEventEnd() {}
        })
    }

    @AfterTest
    fun close() {
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = false
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {}
            override fun traceEventEnd() {}
        })
        app.close()
    }

    @Test
    fun filesComingAndGoingComposeTheOtherBlocksOfThePaneNotAgain() = runBlocking {
        val note = (listOf("# Voyage", "![Le tram](p.png)") + (1..20).map { "Paragraphe $it, une ligne du voyage." }).joinToString("\n\n")
        val (folder, notes) = app.folder("Folder", "Note" to note)
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText(note)
            app.waitUntil("the pane shows the note") { screen.texts.any { it.first.startsWith("Paragraphe 3") } }
            app.waitUntil("the pane has the missing file") {
                app.renderedItems.filterIsInstance<CompositionItem.Attachment>().singleOrNull()?.uiState?.kind == NoteeAttachmentKind.Missing
            }
            app.settle()
            screen.clockMillis += 5_000
            app.settle()

            // The file starts to come; another one joins it, fails, and both leave
            drive.attachments.value = mapOf("p.png" to AttachmentTransfer.Coming)
            app.waitUntil("the pane says it comes") { screen.texts.any { it.first == runBlocking { getString(Res.string.composition_attachment_coming) } } }
            app.settle()
            // The count works: opening the note composed its blocks
            assertTrue(blocksComposed.get() >= 10, "the blocks composed are not counted: ${blocksComposed.get()}")
            blocksComposed.set(0)
            val steps = listOf(
                mapOf("p.png" to AttachmentTransfer.Coming, "q.png" to AttachmentTransfer.Coming),
                mapOf("p.png" to AttachmentTransfer.Coming, "q.png" to AttachmentTransfer.Failed),
                mapOf("p.png" to AttachmentTransfer.Coming),
                mapOf("p.png" to AttachmentTransfer.NotOnDrive),
                emptyMap(),
            )
            val notOnDrive = getString(Res.string.composition_attachment_not_on_drive)
            for (transfers in steps) {
                drive.attachments.value = transfers
                if (transfers["p.png"] == AttachmentTransfer.NotOnDrive) {
                    app.waitUntil("the pane says it is not on Drive yet") { screen.texts.any { it.first == notOnDrive } }
                }
                // Its breath runs meanwhile, frame after frame
                repeat(10) {
                    screen.clockMillis += 50
                    screen.renderFrame()
                    delay(20)
                }
                app.settle()
            }
            // At most the block of the file itself, once per step
            println("blocks composed again while files came: ${blocksComposed.get()}")
            assertTrue(blocksComposed.get() <= steps.size, "the pane composed ${blocksComposed.get()} blocks again for ${steps.size} changes of the transfers")
        }
    }
}
