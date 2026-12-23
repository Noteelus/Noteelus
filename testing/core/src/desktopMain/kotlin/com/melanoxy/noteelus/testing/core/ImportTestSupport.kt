package com.melanoxy.noteelus.testing.core

import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.fail

internal object ImportTestSupport

data class TestZipEntry(
    val path: String,
    val bytes: ByteArray,
    val stored: Boolean = false,
)

private val ORACLE_LIST_PREFIX = Regex("^\\t\\S+\\t")
private val ORACLE_WORD_REGEX = Regex("[\\p{L}\\p{N}'’]+")

fun readFixtureResource(path: String): ByteArray =
    ImportTestSupport::class.java.getResourceAsStream(path)?.use { it.readBytes() }
        ?: error("Missing fixture resource: $path")

fun zipResourceFolder(resourceFolder: String, mimetypeFirstStored: Boolean = false): ByteArray {
    // Read in the repository: on the class path these documents are in this module's jar, where
    // a folder cannot be walked
    val root = RepoPaths.file("testing/core/src/desktopMain/resources$resourceFolder")
    if (!root.isDirectory) error("Missing resource folder: $resourceFolder")
    val files = root.walkTopDown()
        .filter { it.isFile }
        .map { file ->
            val rel = root.toPath().relativize(file.toPath()).toString().replace('\\', '/')
            rel to file.readBytes()
        }
        .sortedBy { it.first }
        .toList()

    val ordered = if (mimetypeFirstStored) {
        val mime = files.filter { it.first == "mimetype" }
        val rest = files.filterNot { it.first == "mimetype" }
        mime.map { TestZipEntry(it.first, it.second, stored = true) } +
            rest.map { TestZipEntry(it.first, it.second, stored = false) }
    } else {
        files.map { TestZipEntry(it.first, it.second, stored = false) }
    }
    return zipFromEntries(ordered)
}

fun zipFromEntries(entries: List<TestZipEntry>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zos ->
        for (item in entries) {
            val entry = ZipEntry(item.path)
            if (item.stored) {
                entry.method = ZipEntry.STORED
                entry.size = item.bytes.size.toLong()
                entry.compressedSize = item.bytes.size.toLong()
                val crc = CRC32()
                crc.update(item.bytes)
                entry.crc = crc.value
            } else {
                entry.method = ZipEntry.DEFLATED
            }
            zos.putNextEntry(entry)
            zos.write(item.bytes)
            zos.closeEntry()
        }
    }
    return out.toByteArray()
}

fun extractOracleWordsStrict(oracleText: String): List<String> =
    oracleText.replace("\r\n", "\n").replace('\r', '\n').replace('\u2028', '\n')
        .lines()
        .flatMap { rawLine ->
            val stripped = rawLine.replaceFirst(ORACLE_LIST_PREFIX, "")
            ORACLE_WORD_REGEX.findAll(stripped).map { it.value }.toList()
        }

fun extractNoteShownWordsStrict(noteText: String): List<String> =
    parseNoteeBlocks(noteText).flatMap { block ->
        val segments = when (block) {
            is NoteeBlock.Title -> listOf(parseNoteeInline(block.text).text)
            is NoteeBlock.Paragraph -> {
                val raw = noteText.substring(block.start, block.end)
                if (readNoteeEmbeds(raw) != null) emptyList() else listOf(parseNoteeInline(raw).text)
            }
            is NoteeBlock.ItemList -> block.items.map { parseNoteeInline(it.text).text }
            is NoteeBlock.Quote -> listOf(parseNoteeInline(block.text).text)
            is NoteeBlock.Code -> listOf(block.code)
            is NoteeBlock.Table -> buildList {
                block.columns.forEach { add(parseNoteeInline(it.header.text).text) }
                block.rows.forEach { row -> row.cells.forEach { add(parseNoteeInline(it.text).text) } }
            }
            else -> emptyList()
        }
        segments.flatMap { seg -> ORACLE_WORD_REGEX.findAll(seg).map { it.value }.toList() }
    }

fun <T> runBounded(timeoutMs: Long, block: () -> T): T {
    var result: Result<T>? = null
    val thread = Thread({
        result = runCatching(block)
    }, "import-bounded-test").apply {
        isDaemon = true
        start()
    }
    thread.join(timeoutMs)
    if (thread.isAlive) {
        thread.interrupt()
        fail("Operation exceeded ${timeoutMs}ms timeout")
    }
    return result!!.getOrThrow()
}
