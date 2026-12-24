package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.graphics.asSkiaBitmap
import com.melanoxy.noteelus.core.filekit.core.platform.util.Platform
import com.melanoxy.noteelus.core.filekit.core.platform.util.PlatformUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

// The text of a picture, read by what the system holds: Vision on a Mac, Windows' own reader, and
// Tesseract on a Linux that has it. The picture goes to them in memory or through a pipe, never
// through a file
class DesktopImageTextReader : ImageTextReader {

    private val tesseract: String? by lazy { resolveProgram("tesseract") }

    override val isAvailable: Boolean
        get() = when (PlatformUtil.current) {
            Platform.MacOS -> MacCaptureNativeLoader.lib != null
            Platform.Windows -> true
            Platform.Linux -> tesseract != null
        }

    override suspend fun read(picture: ByteArray): String = when (PlatformUtil.current) {
        Platform.MacOS -> withContext(Dispatchers.IO) { readWithVision(picture) }
        Platform.Windows -> readWithWindows(uprightPng(picture, WINDOWS_MAX_SIDE))
        Platform.Linux -> readWithTesseract(uprightPng(picture, MAX_IMAGE_TEXT_SIDE))
    }

    private fun readWithVision(picture: ByteArray): String {
        val native = checkNotNull(MacCaptureNativeLoader.lib) { "Vision is not available" }
        val text = ByteArray(MAX_TEXT_BYTES)
        val error = ByteArray(1024)
        check(native.ncap_ocr_image(picture, picture.size, text, text.size, error, error.size) == 1) { cStringOf(error) }
        return cStringOf(text)
    }

    private suspend fun readWithWindows(png: ByteArray): String {
        val root = (System.getenv("SystemRoot") ?: "C:\\Windows").trimEnd('\\', '/')
        val powerShell = "$root\\System32\\WindowsPowerShell\\v1.0\\powershell.exe"
        return runProgram(listOf(powerShell, "-NoProfile", "-NonInteractive", "-Command", WINDOWS_SCRIPT), png)
    }

    private suspend fun readWithTesseract(png: ByteArray): String {
        val program = checkNotNull(tesseract) { "Tesseract is not installed" }
        val installed = runProgram(listOf(program, "--list-langs"), ByteArray(0)).lines().map { it.trim() }.toSet()
        val languages = tesseractLanguages(Locale.getDefault().language, installed)
        val asked = if (languages.isEmpty()) emptyList() else listOf("-l", languages.joinToString("+"))
        return runProgram(listOf(program, "stdin", "stdout") + asked, png)
    }

    // The picture as its Exif turns it, no side longer than maxSide, as a PNG that every reader takes
    internal suspend fun uprightPng(picture: ByteArray, maxSide: Int): ByteArray {
        val upright = checkNotNull(DesktopMediaEditorEngine().decodeImagePreview(picture, maxSide)) { "The picture does not decode" }
        return withContext(Dispatchers.Default) {
            Image.makeFromBitmap(upright.bitmap.asSkiaBitmap()).use { image ->
                checkNotNull(image.encodeToData(EncodedImageFormat.PNG)) { "The picture does not encode" }.use { it.bytes }
            }
        }
    }

    private companion object {
        const val MAX_TEXT_BYTES = 1024 * 1024
        // OcrEngine.MaxImageDimension of the first Windows 10
        const val WINDOWS_MAX_SIDE = 2600
    }
}

// The languages Tesseract reads a picture in: the app's, English and French, those it has
internal fun tesseractLanguages(appLanguage: String, installed: Set<String>): List<String> {
    val names = mapOf("fr" to "fra", "en" to "eng", "es" to "spa", "pt" to "por", "ru" to "rus", "tr" to "tur", "zh" to "chi_sim")
    return listOfNotNull(names[appLanguage], "eng", "fra").distinct().filter { it in installed }
}

internal fun cStringOf(bytes: ByteArray): String {
    val end = bytes.indexOf(0)
    return String(bytes, 0, if (end < 0) bytes.size else end, Charsets.UTF_8)
}

internal fun resolveProgram(name: String): String? =
    (listOf("/usr/local/bin", "/usr/bin", "/snap/bin") + System.getenv("PATH").orEmpty().split(java.io.File.pathSeparator))
        .filter { it.isNotBlank() }
        .map { java.io.File(it, name) }
        .firstOrNull { it.isFile && it.canExecute() }
        ?.absolutePath

// What a program writes on its standard output once it has read input, its text in UTF-8. The
// program is stopped when the reading is given up, or after a minute
internal suspend fun runProgram(command: List<String>, input: ByteArray): String = runInterruptible(Dispatchers.IO) {
    val process = ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    try {
        val output = ByteArrayOutputStream()
        val reader = thread(isDaemon = true) {
            try {
                process.inputStream.copyTo(output)
            } catch (_: IOException) {
                // The program was stopped
            }
        }
        val writer = thread(isDaemon = true) {
            try {
                process.outputStream.use { it.write(input) }
            } catch (_: IOException) {
                // The program ended without reading it all
            }
        }
        check(process.waitFor(60, TimeUnit.SECONDS)) { "The reader did not answer" }
        writer.join()
        reader.join()
        check(process.exitValue() == 0) { "The reader failed (${process.exitValue()})" }
        output.toString(Charsets.UTF_8.name())
    } finally {
        if (process.isAlive) process.destroyForcibly()
    }
}

// Windows' reader, asked from the PowerShell every Windows 10 and 11 has. The picture comes on the
// standard input
private val WINDOWS_SCRIPT = """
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
    ${'$'}result.Lines | ForEach-Object { Write-Output ${'$'}_.Text }
""".trimIndent()
