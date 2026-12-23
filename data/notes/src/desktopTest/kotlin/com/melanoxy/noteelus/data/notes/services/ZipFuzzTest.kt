package com.melanoxy.noteelus.data.notes.services

import com.melanoxy.noteelus.core.crypto.ByteSink
import com.melanoxy.noteelus.core.platform.InflateException
import com.melanoxy.noteelus.core.platform.ZipArchive
import com.melanoxy.noteelus.core.platform.ZipProblem
import com.melanoxy.noteelus.core.platform.inflate
import com.melanoxy.noteelus.data.notes.vault.contents
import com.melanoxy.noteelus.testing.core.deflated
import com.melanoxy.noteelus.testing.core.deflatedEntry
import com.melanoxy.noteelus.testing.core.rawZip
import com.melanoxy.noteelus.testing.core.stored
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.management.ManagementFactory
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.zip.CRC32
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import java.util.zip.ZipEntry as JdkZipEntry

// The check of K6: the zip reader and its inflater, written by hand in common code, fuzzed against
// the JDK's, which is the reference here. Zips made by java.util.zip and by hand at every level,
// then each mutated. For every input: the reader gives exactly the JDK's bytes or refuses; it never
// takes longer than a few seconds, never throws anything but ZipProblem, never allocates more than
// what the input really holds can make. A fixed seed: a red run is the same run again.
// `-PzipFuzz=4000` runs the big count (about 20,000 zips and 32,000 streams); the suite runs a few hundred
class ZipFuzzTest {

    private val bases = System.getProperty("noteelus.zipFuzz")?.toIntOrNull() ?: 120
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "zip-fuzz").apply { isDaemon = true } }
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    private val folder: File = Files.createTempDirectory("zip-fuzz").toFile()

    @AfterTest
    fun stop() {
        worker.shutdownNow()
        folder.deleteRecursively()
    }

    // ---- THE INFLATER AGAINST ZLIB ----

    @Test
    fun theInflaterGivesZlibsBytesOrRefusesWhereZlibRefuses() {
        val random = Random(20261114)
        val problems = mutableListOf<String>()
        val seen = mutableMapOf<String, Int>()
        repeat(bases * 8) { n ->
            val input = rawInput(random)
            val zlib = zlibInflate(input)
            val (ours, _) = timed("stream $n") { oursInflate(input) }
            val verdict = when {
                ours is Out.Threw -> "threw".also { problems += "stream $n: threw ${ours.error}" }
                ours is Out.TooBig || zlib is Out.TooBig -> "beyond the limit"
                ours is Out.Bytes && zlib is Out.Bytes ->
                    if (ours.bytes.contentEquals(zlib.bytes)) "same bytes" else "other bytes".also { problems += "stream $n: other bytes" }
                ours is Out.Bytes -> "read here only".also { problems += "stream $n: zlib refuses (${(zlib as Out.Refused).why}), read here" }
                zlib is Out.Bytes -> "refused here only".also { problems += "stream $n: zlib reads ${zlib.bytes.size} bytes, refused here (${(ours as Out.Refused).why})" }
                else -> "refused by both"
            }
            seen[verdict] = (seen[verdict] ?: 0) + 1
        }
        println("ZipFuzzTest streams: ${bases * 8} $seen ${kinds(problems)}")
        assertEquals(emptyList(), problems.take(20), "${problems.size} streams")
    }

    // zlib takes an incomplete code only when it is one code of one bit (inflate_table: « max != 1 »);
    // the first version took one code of any length. A dynamic block whose distance code is a single
    // code of two bits, then « A » and the end of the block: zlib refuses it, so must this
    @Test
    fun anIncompleteCodeOfOneSymbolLongerThanOneBitIsRefusedAsZlibRefusesIt() {
        for (distanceLength in 1..3) {
            val bits = BitWriter()
            bits.write(1, 1)
            bits.write(2, 2)
            bits.write(0, 5) // 257 literal and length codes
            bits.write(0, 5) // 1 distance code
            bits.write(14, 4) // 18 code length codes
            // In their order 16 17 18 0 8 7 9 6 10 5 11 4 12 3 13 2 14 1: 18, 0, 2 and 1 of two bits
            val lengthLengths = intArrayOf(0, 0, 2, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 2, 0, 2)
            lengthLengths.forEach { bits.write(it, 3) }
            // Their codes, first bit first: 0 → 00, 1 → 01, 2 → 10, 18 → 11
            fun code(symbol: Int) = when (symbol) { 0 -> "00"; 1 -> "01"; 2 -> "10"; else -> "11" }.forEach { bits.write(it - '0', 1) }
            fun zeros(count: Int) { code(18); bits.write(count - 11, 7) }
            zeros(65)
            code(1) // « A », one bit
            zeros(138)
            zeros(52)
            code(1) // the end of the block, one bit
            code(distanceLength) // the only distance code
            bits.write(0, 1) // « A »
            bits.write(1, 1) // the end of the block
            val stream = bits.bytes()
            val zlib = zlibInflate(stream)
            val ours = oursInflate(stream)
            if (distanceLength == 1) {
                assertEquals("A", (zlib as Out.Bytes).bytes.decodeToString())
                assertEquals("A", (ours as Out.Bytes).bytes.decodeToString())
            } else {
                kotlin.test.assertIs<Out.Refused>(zlib)
                kotlin.test.assertIs<Out.Refused>(ours, "a distance code of one symbol of $distanceLength bits")
            }
        }
    }

    // ---- THE ZIP READER AGAINST java.util.zip.ZipFile ----

    @Test
    fun everyZipGivesTheJdksBytesOrARefusalAndNothingElse() {
        val random = Random(1114)
        val problems = mutableListOf<String>()
        val seen = mutableMapOf<String, Int>()
        var inputs = 0
        fun check(label: String, zip: ByteArray, mustRead: Boolean) {
            inputs++
            val verdict = compare(label, zip, mustRead, problems)
            seen[verdict] = (seen[verdict] ?: 0) + 1
        }
        repeat(bases) { n ->
            val base = validZip(random, small = false)
            check("zip $n", base, mustRead = true)
            repeat(MUTANTS) { m -> check("zip $n.$m", mutateZip(base, random), mustRead = false) }
        }
        // A few small ones cut at every byte
        repeat(3) { n ->
            val base = validZip(random, small = true)
            check("small $n", base, mustRead = true)
            for (cut in 0 until base.size) check("small $n cut at $cut", base.copyOf(cut), mustRead = false)
        }
        println("ZipFuzzTest zips: $inputs $seen ${kinds(problems)}")
        assertEquals(emptyList(), problems.take(20), "${problems.size} zips")
    }

    private fun compare(label: String, zip: ByteArray, mustRead: Boolean, problems: MutableList<String>): String {
        val jdk = jdkRead(zip)
        val (ours, allocated) = timed(label) { oursRead(zip) }
        // What the input really holds: what the JDK could read of it, whatever it says it holds
        val really = jdk?.sumOf { it.made } ?: 0L
        if (allocated > 4 * really + 64L * zip.size + (4L shl 20)) problems += "$label: $allocated bytes allocated for a zip of ${zip.size} that holds $really"
        return when (ours) {
            is Zipped.Threw -> "threw".also { problems += "$label: threw ${ours.error.stackTraceToString().lines().take(4).joinToString(" | ")}" }
            is Zipped.Refused -> "refused whole".also { if (mustRead) problems += "$label: a valid zip refused (${ours.why})" }
            is Zipped.Read -> {
                val theirs = jdk?.filter { cleaned(it.name).isNotEmpty() }
                var read = 0
                var refused = 0
                if (theirs != null && theirs.size != ours.entries.size && ours.entries.any { it.bytes != null }) {
                    problems += "$label: ${ours.entries.size} entries here, ${theirs.size} for the JDK"
                }
                ours.entries.forEachIndexed { i, entry ->
                    if (entry.isDirectory) return@forEachIndexed
                    val bytes = entry.bytes
                    if (bytes == null) {
                        refused++
                        if (mustRead) problems += "$label: a valid entry ${entry.path} refused (${entry.why})"
                        return@forEachIndexed
                    }
                    read++
                    val their = theirs?.getOrNull(i)
                    when {
                        their == null -> problems += "$label: the JDK refuses the zip ($jdkWhy), read here"
                        their.bytes == null -> problems += "$label: the JDK cannot read ${their.name}, read here"
                        !their.bytes.contentEquals(bytes) -> problems += "$label: other bytes for ${entry.path}"
                        CRC32().also { it.update(bytes) }.value != their.crc -> problems += "$label: ${entry.path} read with a CRC-32 that does not hold"
                        their.name.all { it.code < 0x80 } && cleaned(their.name) != entry.path -> problems += "$label: ${entry.path} is ${their.name} for the JDK"
                    }
                }
                when {
                    read > 0 && refused > 0 -> "read in part"
                    read > 0 -> "read"
                    refused > 0 -> "every entry refused"
                    else -> "nothing to read"
                }
            }
        }
    }

    // ---- WHAT EACH SIDE MAKES OF AN INPUT ----

    private sealed interface Out {
        class Bytes(val bytes: ByteArray) : Out
        class Refused(val why: String?) : Out
        object TooBig : Out
        class Threw(val error: Throwable) : Out
    }

    private fun oursInflate(input: ByteArray): Out = try {
        val out = ByteArrayOutputStream()
        inflate(input, 0, input.size, RAW_LIMIT, ByteSink { buffer, offset, length -> out.write(buffer, offset, length) })
        Out.Bytes(out.toByteArray())
    } catch (e: InflateException) {
        if (e.message == "more than the size it said") Out.TooBig else Out.Refused(e.message)
    } catch (t: Throwable) {
        Out.Threw(t)
    }

    private fun zlibInflate(input: ByteArray): Out {
        val inflater = Inflater(true)
        return try {
            // The « dummy » byte zlib asks for in raw mode: a stream that needed it is cut
            inflater.setInput(input + 0)
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(65536)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0 && (inflater.needsInput() || inflater.needsDictionary())) return Out.Refused("cut")
                out.write(buffer, 0, count)
                if (out.size() > RAW_LIMIT) return Out.TooBig
            }
            if (inflater.remaining < 1) return Out.Refused("cut")
            Out.Bytes(out.toByteArray())
        } catch (e: DataFormatException) {
            Out.Refused(e.message)
        } finally {
            inflater.end()
        }
    }

    private class OurEntry(val path: String, val isDirectory: Boolean, val bytes: ByteArray?, val why: String?)

    private sealed interface Zipped {
        class Read(val entries: List<OurEntry>) : Zipped
        class Refused(val why: String?) : Zipped
        class Threw(val error: Throwable) : Zipped
    }

    private fun oursRead(zip: ByteArray): Zipped = try {
        val archive = ZipArchive.of(zip)
        archive.contents()
        Zipped.Read(archive.entries.map { entry ->
            if (entry.isDirectory) OurEntry(entry.path, true, null, null)
            else try {
                val whole = entry.bytes()
                val pieces = ByteArrayOutputStream()
                entry.copyTo { buffer, offset, length -> pieces.write(buffer, offset, length) }
                check(pieces.toByteArray().contentEquals(whole)) { "the pieces and the whole differ" }
                OurEntry(entry.path, false, whole, null)
            } catch (problem: ZipProblem) {
                OurEntry(entry.path, false, null, problem.message)
            }
        })
    } catch (problem: ZipProblem) {
        Zipped.Refused(problem.message)
    } catch (t: Throwable) {
        Zipped.Threw(t)
    }

    private class JdkRead(val name: String, val crc: Long, val bytes: ByteArray?, val made: Long)

    private var files = 0
    private var jdkWhy: String? = null

    // null when the JDK refuses the zip. Names not flagged UTF-8 are read one byte a letter
    private fun jdkRead(zip: ByteArray): List<JdkRead>? {
        val file = File(folder, "${files++}.zip")
        file.writeBytes(zip)
        return try {
            ZipFile(file, Charsets.ISO_8859_1).use { zipFile ->
                zipFile.entries().asSequence().map { entry ->
                    var made = 0L
                    val out = ByteArrayOutputStream()
                    val bytes = try {
                        zipFile.getInputStream(entry).use { stream ->
                            val buffer = ByteArray(65536)
                            while (true) {
                                val count = stream.read(buffer)
                                if (count < 0) break
                                made += count
                                if (made > RAW_LIMIT) throw IllegalStateException("beyond the limit")
                                out.write(buffer, 0, count)
                            }
                        }
                        out.toByteArray()
                    } catch (t: Throwable) {
                        null
                    }
                    JdkRead(entry.name, entry.crc, bytes, made)
                }.toList()
            }
        } catch (t: Throwable) {
            jdkWhy = t.message
            null
        } finally {
            file.delete()
        }
    }

    // On a thread of its own, at most a few seconds, and what it allocated
    private fun <T> timed(label: String, block: () -> T): Pair<T, Long> {
        val future = worker.submit<Pair<T, Long>> {
            @Suppress("DEPRECATION") val id = Thread.currentThread().id
            val before = threads.getThreadAllocatedBytes(id)
            val result = block()
            result to threads.getThreadAllocatedBytes(id) - before
        }
        return try {
            future.get(TIME_LIMIT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            throw AssertionError("$label: more than $TIME_LIMIT_SECONDS s")
        }
    }

    // ---- THE INPUTS ----

    private fun content(random: Random, small: Boolean): ByteArray {
        if (small) return when (random.nextInt(4)) {
            0 -> ByteArray(0)
            1 -> byteArrayOf(random.nextInt().toByte())
            2 -> "abcabcabc".repeat(random.nextInt(1, 20)).encodeToByteArray()
            else -> random.nextBytes(random.nextInt(1, 100))
        }
        return when (random.nextInt(10)) {
            0 -> ByteArray(0)
            1 -> byteArrayOf(random.nextInt().toByte())
            2 -> ByteArray(random.nextInt(1, 70_000)) { 'a'.code.toByte() }
            3 -> random.nextBytes(random.nextInt(1, 5_000))
            4 -> random.nextBytes(BOUNDARIES.random(random))
            5 -> ByteArray(BOUNDARIES.random(random)) { (it % 7).toByte() }
            6 -> "Une note, avec des accents : é à ç ; ".repeat(random.nextInt(1, 300)).encodeToByteArray()
            7 -> ByteArray(random.nextInt(1, 3_000)) { random.nextInt(4).toByte() }
            8 -> ByteArray(random.nextInt(258, 1_000)) { (it / 300).toByte() }
            else -> random.nextBytes(random.nextInt(1, 300))
        }
    }

    private fun nameOf(random: Random, cp437: Boolean, index: Int): String {
        val names = if (cp437) CP437_NAMES else NAMES
        val name = names.random(random)
        return if (random.nextInt(3) == 0) "dossier $index/$name" else "$index-$name"
    }

    // A zip as a program writes it: the JDK's writer (data descriptors after deflated entries, UTF-8
    // or CP437 names, comments, extra fields, folders, stored entries), or by hand (sizes in the
    // local header, no descriptor, as Noteelus's own and many tools write them)
    private fun validZip(random: Random, small: Boolean): ByteArray {
        if (random.nextInt(3) == 0) {
            val entries = List(random.nextInt(0, if (small) 3 else 6)) { i ->
                val bytes = content(random, small)
                val name = nameOf(random, cp437 = false, index = i)
                if (random.nextBoolean()) stored(name, bytes) else deflatedEntry(name, bytes, level = random.nextInt(0, 10))
            }
            val comment = if (random.nextInt(3) == 0) commentOf(random) else ""
            return rawZip(entries, comment.encodeToByteArray())
        }
        val cp437 = random.nextInt(4) == 0
        val out = ByteArrayOutputStream()
        ZipOutputStream(out, if (cp437) CP437 else Charsets.UTF_8).use { zip ->
            if (random.nextInt(3) == 0) zip.setComment(commentOf(random))
            repeat(random.nextInt(0, if (small) 3 else 6)) { i ->
                val isDirectory = random.nextInt(6) == 0
                val entry = JdkZipEntry(nameOf(random, cp437, i) + if (isDirectory) "/" else "")
                if (random.nextBoolean()) entry.setLastModifiedTime(FileTime.fromMillis(1_700_000_000_000L + random.nextLong(1_000_000_000L)))
                if (random.nextInt(4) == 0) entry.extra = extraOf(random)
                if (random.nextInt(5) == 0) entry.comment = "commentaire $i"
                val bytes = if (isDirectory) ByteArray(0) else content(random, small)
                if (isDirectory || random.nextInt(3) == 0) {
                    entry.method = JdkZipEntry.STORED
                    entry.size = bytes.size.toLong()
                    entry.compressedSize = bytes.size.toLong()
                    entry.crc = CRC32().also { it.update(bytes) }.value
                } else {
                    entry.method = JdkZipEntry.DEFLATED
                    zip.setLevel(random.nextInt(0, 10))
                }
                zip.putNextEntry(entry)
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun commentOf(random: Random) = if (random.nextBoolean()) "Sauvegarde de Noteelus" else "PK\u0005\u0006 un faux enregistrement de fin"

    private fun extraOf(random: Random): ByteArray {
        val data = random.nextBytes(random.nextInt(0, 12))
        val tag = listOf(0xCAFE, 0x7875, 0x000A).random(random)
        return byteArrayOf(tag.toByte(), (tag shr 8).toByte(), data.size.toByte(), 0) + data
    }

    // Where each header of a zip this test wrote is: the end record, each line of the directory and
    // the local header it names
    private class Layout(val end: Int, val lines: List<Int>, val locals: List<Int>)

    private fun layoutOf(zip: ByteArray): Layout? {
        val end = (zip.size - 22 downTo maxOf(0, zip.size - 22 - 0xFFFF)).firstOrNull { zip.i32(it) == 0x06054b50 && it + 22 + zip.u16(it + 20) == zip.size } ?: return null
        val count = zip.u16(end + 10)
        var at = zip.i32(end + 16)
        val lines = mutableListOf<Int>()
        val locals = mutableListOf<Int>()
        repeat(count) {
            lines += at
            locals += zip.i32(at + 42)
            at += 46 + zip.u16(at + 28) + zip.u16(at + 30) + zip.u16(at + 32)
        }
        return Layout(end, lines, locals)
    }

    private fun mutateZip(base: ByteArray, random: Random): ByteArray {
        var zip = base.copyOf()
        repeat(random.nextInt(1, 3)) {
            val layout = layoutOf(zip)
            val before = zip
            zip = try { when (random.nextInt(12)) {
                0 -> zip.also { flipBits(it, random) }
                1 -> zip.copyOf(random.nextInt(0, zip.size + 1))
                2, 3 -> zip.also { if (layout != null) setField(it, layout, random) }
                4 -> zip.also { if (layout != null && layout.lines.isNotEmpty()) lieAboutSize(it, layout, random) }
                5 -> zip.also { // two lines of the directory on one local header, or on the middle of one
                    if (layout != null && layout.lines.isNotEmpty()) {
                        val line = layout.lines.random(random)
                        val target = layout.locals.random(random) + if (random.nextBoolean()) 0 else random.nextInt(1, 40)
                        zip.put32(line + 42, target.toLong())
                    }
                }
                6 -> zip.also { // the local header that disagrees: its name, its method, its name's length
                    if (layout != null && layout.locals.isNotEmpty()) {
                        val local = layout.locals.random(random)
                        if (local + 30 < zip.size) when (random.nextInt(3)) {
                            0 -> if (local + 31 < zip.size) zip[local + 30] = (zip[local + 30].toInt() xor 0x20).toByte()
                            1 -> zip.put16(local + 8, 8 - zip.u16(local + 8))
                            else -> zip.put16(local + 26, zip.u16(local + 26) + 1)
                        }
                    }
                }
                7 -> random.nextBytes(random.nextInt(1, 100)) + zip // a prefix, as a self-extracting zip has
                8 -> zip + random.nextBytes(random.nextInt(1, 50))
                9 -> zip.also { // bytes overwritten
                    if (zip.isNotEmpty()) {
                        val from = random.nextInt(zip.size)
                        for (i in from until minOf(zip.size, from + random.nextInt(1, 16))) zip[i] = random.nextInt().toByte()
                    }
                }
                10 -> if (layout != null && layout.lines.isNotEmpty()) duplicateLine(zip, layout, random) else zip
                else -> zip.also { // a link, a device, a folder, as a Unix zip says them
                    if (layout != null && layout.lines.isNotEmpty()) {
                        val line = layout.lines.random(random)
                        zip.put16(line + 4, (listOf(3, 19, 0, 10).random(random) shl 8) or 20)
                        zip.put32(line + 38, listOf(0xA1FFL, 0x21B6L, 0x41EDL, 0x81A4L, 0x61B6L).random(random) shl 16)
                    }
                }
            } } catch (e: IndexOutOfBoundsException) { before } // a layout read from a zip mutated already
        }
        return zip
    }

    private fun flipBits(zip: ByteArray, random: Random) {
        if (zip.isEmpty()) return
        repeat(random.nextInt(1, 9)) {
            val at = random.nextInt(zip.size)
            zip[at] = (zip[at].toInt() xor (1 shl random.nextInt(8))).toByte()
        }
    }

    private fun extreme(random: Random, value: Long, width: Int): Long {
        val most = if (width == 2) 0xFFFFL else 0xFFFFFFFFL
        return when (random.nextInt(9)) {
            0 -> 0
            1 -> most
            2 -> most - 1
            3 -> if (width == 2) 0x7FFF else 0x7FFFFFFF
            4 -> if (width == 2) 0x8000 else 0x80000000L
            5 -> (value + 1) and most
            6 -> (value - 1) and most
            7 -> (value * 2) and most
            else -> random.nextLong(most + 1)
        }
    }

    // A length, an offset, a count, a flag or a method set to an extreme
    private fun setField(zip: ByteArray, layout: Layout, random: Random) {
        val at = when (random.nextInt(3)) {
            0 -> layout.end + listOf(8, 10, 12, 16, 20).random(random)
            1 -> if (layout.lines.isEmpty()) return else layout.lines.random(random) + listOf(4, 8, 10, 16, 20, 24, 28, 30, 32, 34, 38, 42).random(random)
            else -> if (layout.locals.isEmpty()) return else layout.locals.random(random) + listOf(6, 8, 14, 18, 22, 26, 28).random(random)
        }
        val wide = when {
            at - layout.end in listOf(12, 16) -> 4
            layout.lines.any { at - it in listOf(16, 20, 24, 38, 42) } -> 4
            layout.locals.any { at - it in listOf(14, 18, 22) } -> 4
            else -> 2
        }
        if (at < 0 || at + wide > zip.size) return
        if (wide == 2) zip.put16(at, extreme(random, zip.u16(at).toLong(), 2).toInt())
        else zip.put32(at, extreme(random, zip.i32(at).toLong() and 0xFFFFFFFFL, 4))
    }

    // The size an entry says, or its compressed size, that lies one way or the other
    private fun lieAboutSize(zip: ByteArray, layout: Layout, random: Random) {
        val line = layout.lines.random(random)
        val field = line + if (random.nextBoolean()) 24 else 20
        val said = zip.i32(field).toLong() and 0xFFFFFFFFL
        val lie = when (random.nextInt(7)) {
            0 -> said + 1
            1 -> maxOf(0, said - 1)
            2 -> said * 1000
            3 -> 0x80000000L // 2 GiB in a small file
            4 -> 64L shl 20
            5 -> said / 2
            else -> 0
        }
        zip.put32(field, lie and 0xFFFFFFFFL)
    }

    // One line of the directory twice, its count and size said again
    private fun duplicateLine(zip: ByteArray, layout: Layout, random: Random): ByteArray {
        val index = random.nextInt(layout.lines.size)
        val from = layout.lines[index]
        val to = layout.lines.getOrNull(index + 1) ?: layout.end
        if (from < 0 || to <= from || to > layout.end || layout.end + 22 > zip.size) return zip
        val line = zip.copyOfRange(from, to)
        val out = zip.copyOfRange(0, to) + line + zip.copyOfRange(to, zip.size)
        val end = layout.end + line.size
        out.put16(end + 8, out.u16(end + 8) + 1)
        out.put16(end + 10, out.u16(end + 10) + 1)
        out.put32(end + 12, (out.i32(end + 12).toLong() and 0xFFFFFFFFL) + line.size)
        return out
    }

    // A raw deflate stream: the JDK's at every level and strategy, a dynamic block's header of random
    // code lengths, or noise; most of them then mutated
    private fun rawInput(random: Random): ByteArray {
        val kind = random.nextInt(10)
        val base = when {
            kind < 2 -> random.nextBytes(random.nextInt(0, 64))
            kind < 4 -> craftedDynamic(random)
            else -> deflated(content(random, small = random.nextBoolean()), level = random.nextInt(0, 10), strategy = STRATEGIES.random(random))
        }
        return if (kind < 2 || random.nextInt(4) == 0) base else mutateStream(base, random)
    }

    private fun craftedDynamic(random: Random): ByteArray {
        val bits = BitWriter()
        bits.write(1, 1)
        bits.write(2, 2)
        bits.write(random.nextInt(0, 30), 5)
        bits.write(random.nextInt(0, 30), 5)
        val lengthCodes = random.nextInt(0, 16)
        bits.write(lengthCodes, 4)
        repeat(lengthCodes + 4) { bits.write(if (random.nextInt(3) == 0) 0 else random.nextInt(1, 8), 3) }
        repeat(random.nextInt(8, 400)) { bits.write(random.nextInt(2), 1) }
        return bits.bytes()
    }

    private fun mutateStream(base: ByteArray, random: Random): ByteArray {
        var stream = base.copyOf()
        repeat(random.nextInt(1, 3)) {
            stream = when (random.nextInt(4)) {
                0 -> stream.also { flipBits(it, random) }
                1 -> stream.copyOf(random.nextInt(0, stream.size + 1))
                2 -> stream.also {
                    if (it.isNotEmpty()) {
                        val from = random.nextInt(it.size)
                        for (i in from until minOf(it.size, from + random.nextInt(1, 8))) it[i] = random.nextInt().toByte()
                    }
                }
                else -> if (stream.isEmpty()) stream else {
                    val at = random.nextInt(stream.size)
                    stream.copyOfRange(0, at) + random.nextBytes(random.nextInt(1, 8)) + stream.copyOfRange(at, stream.size)
                }
            }
        }
        return stream
    }

    private class BitWriter {
        private val out = ByteArrayOutputStream()
        private var buffer = 0
        private var count = 0

        fun write(value: Int, bits: Int) {
            for (i in 0 until bits) {
                buffer = buffer or (((value shr i) and 1) shl count)
                count++
                if (count == 8) {
                    out.write(buffer)
                    buffer = 0
                    count = 0
                }
            }
        }

        fun bytes(): ByteArray {
            if (count > 0) out.write(buffer)
            return out.toByteArray()
        }
    }

    private companion object {
        const val MUTANTS = 5
        const val TIME_LIMIT_SECONDS = 10L
        const val RAW_LIMIT = 16L shl 20
        val CP437: Charset = Charset.forName("IBM437")
        val BOUNDARIES = listOf(32_767, 32_768, 32_769, 65_535, 65_536, 65_537, 131_072, 258, 259)
        val STRATEGIES = listOf(Deflater.DEFAULT_STRATEGY, Deflater.FILTERED, Deflater.HUFFMAN_ONLY)
        val NAMES = listOf("a.md", "Notes/b.txt", "Coffre (chiffré)/index.json", "x/y/z.nnote", "Café.md", "日本語.txt", "été.md", "README", "a\\b.txt", "./c.md", "d//e.md")
        val CP437_NAMES = listOf("a.md", "Café.md", "Été/b.txt", "ÄÖÜ.txt", "plain.txt")
    }
}

// The name as the reader cleans it: « \ » read as « / », empty and « . » parts dropped
private fun cleaned(name: String) = name.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }.joinToString("/")

private fun ByteArray.u16(at: Int): Int = if (at < 0 || at + 2 > size) 0 else (this[at].toInt() and 0xFF) or ((this[at + 1].toInt() and 0xFF) shl 8)

private fun ByteArray.i32(at: Int): Int = u16(at) or (u16(at + 2) shl 16)

private fun ByteArray.put16(at: Int, value: Int) {
    if (at < 0 || at + 2 > size) return
    this[at] = value.toByte()
    this[at + 1] = (value shr 8).toByte()
}

private fun ByteArray.put32(at: Int, value: Long) {
    put16(at, (value and 0xFFFF).toInt())
    put16(at + 2, ((value shr 16) and 0xFFFF).toInt())
}

// The problems by kind, their numbers taken out, for the line a run prints
private fun kinds(problems: List<String>) =
    problems.groupingBy { it.substringAfter(": ").replace(Regex("[0-9]+"), "#").take(70) }.eachCount()
