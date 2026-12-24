package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.filekit.core.platform.util.Platform
import com.melanoxy.noteelus.core.filekit.core.platform.util.PlatformUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import java.util.Locale

data class ImageTextBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val wordIndex: Int = 0,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

data class ImageTextLine(
    val bounds: ImageTextBox,
    val segments: List<ImageTextBox>,
)

class DesktopImageTextLayoutReader {

    private val tesseract: String? by lazy { resolveProgram("tesseract") }

    suspend fun readLayout(picture: ByteArray): List<ImageTextLine> = runCatching {
        when (PlatformUtil.current) {
            Platform.MacOS -> withContext(Dispatchers.IO) { readVisionLayout(picture) }
            Platform.Windows -> readWindowsLayout(picture)
            Platform.Linux -> readTesseractLayout(picture)
        }
    }.getOrDefault(emptyList())

    private fun readVisionLayout(picture: ByteArray): List<ImageTextLine> {
        val native = MacCaptureNativeLoader.lib ?: return emptyList()
        val out = ByteArray(MAX_LAYOUT_BYTES)
        val err = ByteArray(1024)
        if (native.ncap_ocr_image_layout(picture, picture.size, out, out.size, err, err.size) != 1) {
            return emptyList()
        }
        return parseVisionTextLayout(cStringOf(out))
    }

    private suspend fun readWindowsLayout(picture: ByteArray): List<ImageTextLine> {
        val png = DesktopImageTextReader().uprightPng(picture, WINDOWS_MAX_SIDE)
        val root = (System.getenv("SystemRoot") ?: "C:\\Windows").trimEnd('\\', '/')
        val powerShell = "$root\\System32\\WindowsPowerShell\\v1.0\\powershell.exe"
        val raw = runProgram(listOf(powerShell, "-NoProfile", "-NonInteractive", "-Command", WINDOWS_LAYOUT_SCRIPT), png)
        return parseWindowsOcrLayout(raw)
    }

    private suspend fun readTesseractLayout(picture: ByteArray): List<ImageTextLine> {
        val program = tesseract ?: return emptyList()
        val png = DesktopImageTextReader().uprightPng(picture, MAX_IMAGE_TEXT_SIDE)
        val dims = Image.makeFromEncoded(png).use { it.width to it.height }
        val installed = runProgram(listOf(program, "--list-langs"), ByteArray(0)).lines().map { it.trim() }.toSet()
        val languages = tesseractLanguages(Locale.getDefault().language, installed)
        val asked = if (languages.isEmpty()) emptyList() else listOf("-l", languages.joinToString("+"))
        val tsv = runProgram(listOf(program, "stdin", "stdout") + asked + "tsv", png)
        return parseTesseractTsvLayout(tsv, dims.first, dims.second)
    }

    private companion object {
        const val MAX_LAYOUT_BYTES = 512 * 1024
        const val WINDOWS_MAX_SIDE = 2600
    }
}

internal fun parseVisionTextLayout(raw: String): List<ImageTextLine> {
    if (raw.isBlank()) return emptyList()
    val lines = mutableListOf<ImageTextLine>()
    var curBounds: ImageTextBox? = null
    var curSegments = mutableListOf<ImageTextBox>()

    fun flush() {
        val bounds = curBounds ?: return
        val segments = if (curSegments.isNotEmpty()) curSegments.toList() else listOf(bounds)
        lines += ImageTextLine(bounds = bounds, segments = segments)
        curBounds = null
        curSegments = mutableListOf()
    }

    for (rawLine in raw.lineSequence()) {
        if (rawLine.isBlank()) continue
        val parts = rawLine.split('\t')
        when (parts[0]) {
            "L" -> {
                flush()
                if (parts.size < 5) continue
                val l = parts[1].toFloatOrNull()?.coerceIn(0f, 1f) ?: continue
                val t = parts[2].toFloatOrNull()?.coerceIn(0f, 1f) ?: continue
                val r = parts[3].toFloatOrNull()?.coerceIn(0f, 1f) ?: continue
                val b = parts[4].toFloatOrNull()?.coerceIn(0f, 1f) ?: continue
                if (r > l && b > t) {
                    curBounds = ImageTextBox(l, t, r, b)
                }
            }
            "C" -> {
                if (curBounds == null || parts.size < 6) continue
                val l = parts[1].toFloatOrNull()?.coerceIn(0f, 1f) ?: continue
                val t = parts[2].toFloatOrNull()?.coerceIn(0f, 1f) ?: continue
                val r = parts[3].toFloatOrNull()?.coerceIn(0f, 1f) ?: continue
                val b = parts[4].toFloatOrNull()?.coerceIn(0f, 1f) ?: continue
                val wordIdx = parts[5].toIntOrNull() ?: 0
                if (r > l && b > t) {
                    curSegments += ImageTextBox(l, t, r, b, wordIndex = wordIdx)
                }
            }
        }
    }
    flush()
    return lines
}

internal fun parseTesseractTsvLayout(tsv: String, imgW: Int, imgH: Int): List<ImageTextLine> {
    if (tsv.isBlank() || imgW <= 0 || imgH <= 0) return emptyList()
    val w = imgW.toFloat()
    val h = imgH.toFloat()
    data class LineKey(val page: Int, val block: Int, val par: Int, val line: Int)
    val wordsByLine = linkedMapOf<LineKey, MutableList<ImageTextBox>>()

    for ((idx, rawLine) in tsv.lineSequence().withIndex()) {
        if (idx == 0 && rawLine.startsWith("level\t")) continue
        val parts = rawLine.split('\t')
        if (parts.size < 12) continue
        val level = parts[0].toIntOrNull() ?: continue
        if (level != 5) continue
        val text = parts[11].trim()
        if (text.isEmpty()) continue
        val page = parts[1].toIntOrNull() ?: continue
        val block = parts[2].toIntOrNull() ?: continue
        val par = parts[3].toIntOrNull() ?: continue
        val line = parts[4].toIntOrNull() ?: continue
        val x = parts[6].toFloatOrNull() ?: continue
        val y = parts[7].toFloatOrNull() ?: continue
        val bw = parts[8].toFloatOrNull() ?: continue
        val bh = parts[9].toFloatOrNull() ?: continue
        if (bw <= 0f || bh <= 0f) continue
        val l = (x / w).coerceIn(0f, 1f)
        val t = (y / h).coerceIn(0f, 1f)
        val r = ((x + bw) / w).coerceIn(0f, 1f)
        val b = ((y + bh) / h).coerceIn(0f, 1f)
        if (r <= l || b <= t) continue
        val list = wordsByLine.getOrPut(LineKey(page, block, par, line)) { mutableListOf() }
        list += ImageTextBox(l, t, r, b, wordIndex = list.size)
    }

    return wordsByLine.values.mapNotNull { words ->
        if (words.isEmpty()) return@mapNotNull null
        val bounds = ImageTextBox(
            left = words.minOf { it.left },
            top = words.minOf { it.top },
            right = words.maxOf { it.right },
            bottom = words.maxOf { it.bottom },
        )
        ImageTextLine(bounds = bounds, segments = words)
    }
}

internal fun parseWindowsOcrLayout(raw: String): List<ImageTextLine> {
    if (raw.isBlank()) return emptyList()
    var imgW = 0f
    var imgH = 0f
    val lines = mutableListOf<ImageTextLine>()
    var curWords = mutableListOf<ImageTextBox>()

    fun flush() {
        if (curWords.isEmpty()) return
        val bounds = ImageTextBox(
            left = curWords.minOf { it.left },
            top = curWords.minOf { it.top },
            right = curWords.maxOf { it.right },
            bottom = curWords.maxOf { it.bottom },
        )
        lines += ImageTextLine(bounds = bounds, segments = curWords.toList())
        curWords = mutableListOf()
    }

    for (rawLine in raw.lineSequence()) {
        if (rawLine.isBlank()) continue
        val parts = rawLine.split('\t')
        when (parts[0]) {
            "D" -> {
                if (parts.size < 3) continue
                imgW = parts[1].toFloatOrNull() ?: 0f
                imgH = parts[2].toFloatOrNull() ?: 0f
            }
            "L" -> flush()
            "W" -> {
                if (imgW <= 0f || imgH <= 0f || parts.size < 5) continue
                val x = parts[1].toFloatOrNull() ?: continue
                val y = parts[2].toFloatOrNull() ?: continue
                val bw = parts[3].toFloatOrNull() ?: continue
                val bh = parts[4].toFloatOrNull() ?: continue
                if (bw <= 0f || bh <= 0f) continue
                val l = (x / imgW).coerceIn(0f, 1f)
                val t = (y / imgH).coerceIn(0f, 1f)
                val r = ((x + bw) / imgW).coerceIn(0f, 1f)
                val b = ((y + bh) / imgH).coerceIn(0f, 1f)
                if (r > l && b > t) {
                    curWords += ImageTextBox(l, t, r, b, wordIndex = curWords.size)
                }
            }
        }
    }
    flush()
    return lines
}

private val WINDOWS_LAYOUT_SCRIPT = """
    ${'$'}ErrorActionPreference = 'Stop'
    Add-Type -AssemblyName System.Runtime.WindowsRuntime
    ${'$'}null = [Windows.Graphics.Imaging.BitmapDecoder,Windows.Graphics.Imaging,ContentType=WindowsRuntime]
    ${'$'}null = [Windows.Media.Ocr.OcrEngine,Windows.Foundation,ContentType=WindowsRuntime]
    ${'$'}asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { ${'$'}_.Name -eq 'AsTask' -and ${'$'}_.GetParameters().Count -eq 1 -and ${'$'}_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
    function Await(${'$'}operation, ${'$'}type) {
        ${'$'}task = ${'$'}asTask.MakeGenericMethod(${'$'}type).Invoke(${'$'}null, @(${'$'}operation))
        ${'$'}task.Wait(-1) | Out-Null
        ${'$'}task.Result
    }
    ${'$'}picture = New-Object System.IO.MemoryStream
    [Console]::OpenStandardInput().CopyTo(${'$'}picture)
    ${'$'}picture.Position = 0
    ${'$'}stream = [System.IO.WindowsRuntimeStreamExtensions]::AsRandomAccessStream(${'$'}picture)
    ${'$'}decoder = Await ([Windows.Graphics.Imaging.BitmapDecoder]::CreateAsync(${'$'}stream)) ([Windows.Graphics.Imaging.BitmapDecoder])
    ${'$'}bitmap = Await (${'$'}decoder.GetSoftwareBitmapAsync()) ([Windows.Graphics.Imaging.SoftwareBitmap])
    ${'$'}engine = [Windows.Media.Ocr.OcrEngine]::TryCreateFromUserProfileLanguages()
    if (${'$'}null -eq ${'$'}engine) { exit 3 }
    ${'$'}result = Await (${'$'}engine.RecognizeAsync(${'$'}bitmap)) ([Windows.Media.Ocr.OcrResult])
    [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding ${'$'}false
    Write-Output ("D`t" + ${'$'}bitmap.PixelWidth + "`t" + ${'$'}bitmap.PixelHeight)
    foreach (${'$'}line in ${'$'}result.Lines) {
        Write-Output "L"
        foreach (${'$'}w in ${'$'}line.Words) {
            ${'$'}r = ${'$'}w.BoundingRect
            Write-Output ("W`t" + ${'$'}r.X + "`t" + ${'$'}r.Y + "`t" + ${'$'}r.Width + "`t" + ${'$'}r.Height)
        }
    }
""".trimIndent()
