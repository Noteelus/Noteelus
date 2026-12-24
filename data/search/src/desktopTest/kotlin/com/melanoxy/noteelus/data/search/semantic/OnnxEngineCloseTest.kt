package com.melanoxy.noteelus.data.search.semantic

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.io.path.createTempDirectory
import kotlin.system.exitProcess
import kotlin.test.Test
import kotlin.test.assertEquals

// Quitting while the search reads a picture: the model was freed under the run, and the native
// crash took the app down with whatever it was still saving. Each way to quit runs in a JVM of its
// own, since a crash ends the JVM
class OnnxEngineCloseTest {

    @Test
    fun closingDuringARunEndsItWithoutACrash() = assertEquals("run ended at once, then refused, exit 0", quitDuringARun("close"))

    @Test
    fun quittingDuringARunDoesNotCrash() = assertEquals("exit 0", quitDuringARun("hook"))

    private fun quitDuringARun(way: String): String {
        val folder = createTempDirectory("noteelus-onnx-close").toFile()
        try {
            File(folder, "onnx").mkdirs()
            File(folder, "onnx/vision_encoder_q4.onnx").writeBytes(slowVisionModel())
            val java = File(System.getProperty("java.home"), "bin/java").path
            val process = ProcessBuilder(java, "-cp", System.getProperty("java.class.path"), QuitDuringARun::class.java.name, way, folder.path)
                .directory(folder).redirectError(ProcessBuilder.Redirect.DISCARD).start()
            val said = process.inputStream.bufferedReader().readLines().filter { it.startsWith("> ") }.joinToString("") { it.drop(2) + ", " }
            check(process.waitFor(60, TimeUnit.SECONDS))
            return said + "exit ${process.exitValue()}"
        } finally {
            folder.deleteRecursively()
        }
    }
}

internal object QuitDuringARun {
    @JvmStatic
    fun main(args: Array<String>) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val engine = OnnxEmbeddingGemmaEngine({ File(args[1]) }, { true }, { false }, scope)
        val picture = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()
        val run = scope.async { runCatching { engine.embedImage(picture) } }
        // Long enough to be within the run, which takes many times that
        Thread.sleep(1_500)
        check(!run.isCompleted)
        if (args[0] == "hook") {
            Runtime.getRuntime().addShutdownHook(Thread { engine.close() })
            exitProcess(0)
        }
        val closing = System.nanoTime()
        engine.close()
        runBlocking {
            val isCancelled = run.await().exceptionOrNull() is CancellationException
            if (isCancelled && System.nanoTime() - closing < 1_000_000_000) println("> run ended at once")
            if (runCatching { engine.embedImage(picture) }.isFailure) println("> then refused")
        }
        exitProcess(0)
    }
}

// The inputs of the real encoder, and a long chain of products of large matrices behind them
private fun slowVisionModel(): ByteArray {
    val products = 400
    val nodes = buildList {
        add(node("Transpose", listOf("pixel_values"), "t", bytes(5, bytes(1, "perm") + number(8, 0) + number(8, 2) + number(8, 1) + number(20, 7))))
        add(node("MatMul", listOf("pixel_values", "t"), "m0"))
        for (i in 1..products) add(node("MatMul", listOf("m${i - 1}", "m0"), "m$i"))
    }
    val graph = nodes.fold(ByteArray(0)) { all, node -> all + bytes(1, node) } + bytes(2, "slow") +
        bytes(11, tensor("pixel_values", 1, 3)) + bytes(11, tensor("pixel_position_ids", 7, 3)) + bytes(12, tensor("m$products", 1, 3))
    return number(1, 8) + bytes(8, bytes(1, "") + number(2, 13)) + bytes(7, graph)
}

private fun node(type: String, inputs: List<String>, output: String, attribute: ByteArray = ByteArray(0)) =
    inputs.fold(ByteArray(0)) { all, input -> all + bytes(1, input) } + bytes(2, output) + bytes(4, type) + attribute

private fun tensor(name: String, elementType: Int, dimensions: Int): ByteArray {
    val shape = (1..dimensions).fold(ByteArray(0)) { all, i -> all + bytes(1, bytes(2, "$name$i")) }
    return bytes(1, name) + bytes(2, bytes(1, number(1, elementType) + bytes(2, shape)))
}

// Protocol buffers, as an .onnx file is written
private fun number(field: Int, value: Int) = varint(field shl 3) + varint(value)
private fun bytes(field: Int, value: ByteArray) = varint((field shl 3) or 2) + varint(value.size) + value
private fun bytes(field: Int, value: String) = bytes(field, value.encodeToByteArray())
private fun varint(value: Int): ByteArray =
    if (value < 0x80) byteArrayOf(value.toByte()) else byteArrayOf((value and 0x7f or 0x80).toByte()) + varint(value ushr 7)
