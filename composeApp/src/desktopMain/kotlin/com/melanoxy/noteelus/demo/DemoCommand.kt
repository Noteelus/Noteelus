package com.melanoxy.noteelus.demo

import com.melanoxy.noteelus.data.demo.DEMO_CONTAINERS
import com.melanoxy.noteelus.data.demo.DEMO_ROOT_FOLDERS
import com.melanoxy.noteelus.data.demo.DemoContent
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.lock.LOCK_STORE_SWITCH
import com.melanoxy.noteelus.data.services.appDataDirectory
import com.melanoxy.noteelus.di.DRIVE_SWITCH
import com.melanoxy.noteelus.di.KEY_STORE_SWITCH
import com.melanoxy.noteelus.di.initKoin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.koin.core.context.stopKoin
import org.koin.mp.KoinPlatform
import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.StandardOpenOption

// Noteelus --demo: the demonstration notes in this computer's notes, as Réglages > Notes de
// démonstration makes them, with no window. Then the process ends
const val DEMO_ARGUMENT = "--demo"

// The process that holds it keeps its data folder: the window, or a --demo run. Never released: the
// system lets it go when the process ends, however it ends
private var heldLock: FileLock? = null

// Whether this process now holds the lock of the data folder: false when another process does,
// null when the system cannot say (a folder that refuses a lock), which stops nothing
fun holdTheDataFolder(): Boolean? = try {
    val channel = FileChannel.open(File(appDataDirectory(), "noteelus.lock").toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE)
    channel.tryLock()?.also { heldLock = it } != null
} catch (_: OverlappingFileLockException) {
    true
} catch (_: IOException) {
    null
}

// Writes what it made, or why it made nothing, and gives the exit code: 0 when the demo is there
// afterwards, 1 when it could not be made, 2 when the app is open
fun runDemo(): Int {
    // As the self-test does: this run reads no keychain item, never meets the owner's lock and never
    // reaches Drive. The notes it makes go to Drive at the window's next sync
    System.setProperty(DRIVE_SWITCH, "off")
    System.setProperty(KEY_STORE_SWITCH, "memory")
    System.setProperty(LOCK_STORE_SWITCH, "memory")
    // No Dock icon on the Mac while it runs
    System.setProperty("apple.awt.UIElement", "true")

    // The window would not see notes written by another process until it starts again
    if (holdTheDataFolder() == false) {
        println("Noteelus is open: quit it, then run Noteelus --demo again. Nothing was written.")
        return 2
    }
    initKoin()
    val koin = KoinPlatform.getKoin()
    return try {
        when (val outcome = runBlocking { DemoContent.create(koin.get(), koin.get()) }) {
            is DemoContent.Outcome.Created -> {
                println("Demo notes created in ${appDataDirectory()}:")
                DEMO_CONTAINERS.forEach { container ->
                    println("  ${container.name} (container, ${container.color.name.lowercase()})")
                    container.folders.forEach { folder -> println("    ${folder.name}: ${folder.notes.joinToString { it.title }}") }
                    container.notes.forEach { println("    ${it.title}") }
                }
                DEMO_ROOT_FOLDERS.forEach { folder -> println("  ${folder.name}: ${folder.notes.joinToString { it.title }}") }
                println("${outcome.containers} containers, ${outcome.folders} folders, ${outcome.notes} notes, ${outcome.files} attached files.")
                0
            }
            is DemoContent.Outcome.AlreadyThere -> {
                println(
                    if (outcome.inTrash) "The demo notes are in the Trash: restore them, or empty the Trash to create them again. Nothing was written."
                    else "The demo notes are already here. Nothing was written."
                )
                0
            }
        }
    } catch (e: Exception) {
        println("The demo notes could not be created: $e")
        1
    } finally {
        runCatching { koin.getOrNull<CoroutineScope>()?.cancel() }
        runCatching { koin.getOrNull<NoteeDatabase>()?.close() }
        stopKoin()
    }
}
