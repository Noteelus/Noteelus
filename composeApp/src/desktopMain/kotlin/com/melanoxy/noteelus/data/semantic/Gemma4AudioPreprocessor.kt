package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource
import com.melanoxy.noteelus.data.services.LocalVideoStreamServer
import com.melanoxy.noteelus.data.services.resolveDesktopBinary
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.Platform
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.PlatformUtil
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class Gemma4AudioInputs(
    val inputFeatures: FloatArray,      // [1 * numFrames * 128]
    val inputFeaturesMask: BooleanArray, // [1 * numFrames]
    val numFrames: Int,
    val numFeatures: Int,
    val numSoftTokens: Int,
)

/**
 * Exact port of Hugging Face `Gemma4AudioFeatureExtractor`:
 * - 16 kHz mono float waveform in `[-1f, 1f]`
 * - Truncate/split to max 30s (`480_000` samples), right-pad to multiple of 128
 * - Semicausal left-pad of `frame_length / 2` (160 zeros)
 * - Periodic Hann window (`frame_length = 320`, `hop_length = 160`, `fft_length = 512`)
 * - 128-bin HTK Mel filterbank (`0..8000 Hz`, `norm = null`, `triangularize_in_mel_space = false`)
 * - Additive `mel_floor = 0.001` then `ln(...)`
 * - Frame-aware `input_features_mask` + zeroing invalid frames; `numSoftTokens` counts every 4th valid frame.
 */
object Gemma4AudioPreprocessor {

    const val SAMPLING_RATE = 16_000
    const val FRAME_LENGTH = 320
    const val HOP_LENGTH = 160
    const val FFT_LENGTH = 512
    const val NUM_FREQUENCY_BINS = FFT_LENGTH / 2 + 1 // 257
    const val NUM_MEL_FILTERS = 128
    const val MEL_FLOOR = 0.001f
    const val MAX_SAMPLES = 480_000 // 30 seconds at 16 kHz
    const val PAD_MULTIPLE = 128
    const val MAX_AUDIO_WINDOWS = 8

    private val hannWindow: DoubleArray by lazy {
        DoubleArray(FRAME_LENGTH) { n ->
            0.5 * (1.0 - cos(2.0 * PI * n / FRAME_LENGTH.toDouble()))
        }
    }

    private val melFilterBank: Array<DoubleArray> by lazy {
        createHtkMelFilterBank(
            numFrequencyBins = NUM_FREQUENCY_BINS,
            numMelFilters = NUM_MEL_FILTERS,
            minFreq = 0.0,
            maxFreq = 8000.0,
            samplingRate = SAMPLING_RATE.toDouble(),
        )
    }

    private val ffmpegPath: String? by lazy { resolveDesktopBinary("ffmpeg") }
    private val afconvertPath: String? by lazy {
        if (PlatformUtil.current == Platform.MacOS && File("/usr/bin/afconvert").canExecute()) "/usr/bin/afconvert" else null
    }

    fun extractFeatures(waveform16kMono: FloatArray, maxSamples: Int = MAX_SAMPLES): Gemma4AudioInputs {
        val truncated = if (waveform16kMono.size > maxSamples) {
            waveform16kMono.copyOf(maxSamples)
        } else {
            waveform16kMono
        }
        val origLen = truncated.size
        val rem = origLen % PAD_MULTIPLE
        val rightPad = if (rem == 0) 0 else PAD_MULTIPLE - rem
        val paddedAudioLen = origLen + rightPad

        val padLeft = FRAME_LENGTH / 2 // 160
        val semicausalLen = padLeft + paddedAudioLen
        val semicausal = DoubleArray(semicausalLen)
        for (i in 0 until origLen) {
            semicausal[padLeft + i] = truncated[i].toDouble()
        }

        val numFrames = ((paddedAudioLen + padLeft - (FRAME_LENGTH + 1)) / HOP_LENGTH) + 1
        val safeNumFrames = numFrames.coerceAtLeast(1)

        // Frame-aware validity mask matching feature_extraction_gemma4.py:
        // sample_mask[pad_left .. pad_left + original_length) = 1
        // frame_mask[i] = sample_mask[i * hop_length + frame_length] (frame_size_for_unfold = frame_length + 1)
        val frameMask = BooleanArray(safeNumFrames)
        val validSampleEnd = padLeft + origLen
        for (i in 0 until safeNumFrames) {
            val endSampleIdx = i * HOP_LENGTH + FRAME_LENGTH
            frameMask[i] = endSampleIdx in padLeft until validSampleEnd
        }

        val features = FloatArray(safeNumFrames * NUM_MEL_FILTERS)
        val fftRe = DoubleArray(FFT_LENGTH)
        val fftIm = DoubleArray(FFT_LENGTH)
        val magnitudeBins = DoubleArray(NUM_FREQUENCY_BINS)
        val window = hannWindow
        val melFilters = melFilterBank

        for (i in 0 until safeNumFrames) {
            if (!frameMask[i]) {
                // Invalid frame remains zeroed out
                continue
            }
            val offset = i * HOP_LENGTH
            val bufSize = min(semicausalLen - offset, FRAME_LENGTH)
            fftRe.fill(0.0)
            fftIm.fill(0.0)
            for (j in 0 until bufSize) {
                fftRe[j] = semicausal[offset + j] * window[j]
            }
            radix2Fft(fftRe, fftIm)
            for (k in 0 until NUM_FREQUENCY_BINS) {
                val re = fftRe[k]
                val im = fftIm[k]
                magnitudeBins[k] = sqrt(re * re + im * im)
            }
            val rowBase = i * NUM_MEL_FILTERS
            for (m in 0 until NUM_MEL_FILTERS) {
                val weights = melFilters[m]
                var melEnergy = 0.0
                for (k in 0 until NUM_FREQUENCY_BINS) {
                    melEnergy += weights[k] * magnitudeBins[k]
                }
                features[rowBase + m] = ln(melEnergy.toFloat() + MEL_FLOOR)
            }
        }

        var softTokens = 0
        var idx = 0
        while (idx < safeNumFrames) {
            if (frameMask[idx]) softTokens++
            idx += 4
        }

        return Gemma4AudioInputs(
            inputFeatures = features,
            inputFeaturesMask = frameMask,
            numFrames = safeNumFrames,
            numFeatures = NUM_MEL_FILTERS,
            numSoftTokens = softTokens.coerceAtLeast(1),
        )
    }

    /**
     * Splits a 16 kHz mono waveform into sequential 30-second windows (up to [maxWindows] = 4 minutes)
     * so spoken or long audio attachments beyond 30 seconds stay searchable.
     */
    fun extractFeatureWindows(
        waveform16kMono: FloatArray,
        maxWindows: Int = MAX_AUDIO_WINDOWS,
    ): List<Gemma4AudioInputs> {
        if (waveform16kMono.size < HOP_LENGTH || maxWindows <= 0) return emptyList()
        val windows = ArrayList<Gemma4AudioInputs>(min(maxWindows, (waveform16kMono.size + MAX_SAMPLES - 1) / MAX_SAMPLES))
        var offset = 0
        var count = 0
        while (offset < waveform16kMono.size && count < maxWindows) {
            val end = min(waveform16kMono.size, offset + MAX_SAMPLES)
            if (end - offset < HOP_LENGTH) break
            val slice = if (offset == 0 && end == waveform16kMono.size) {
                waveform16kMono
            } else {
                waveform16kMono.copyOfRange(offset, end)
            }
            windows += extractFeatures(slice)
            offset = end
            count++
        }
        return windows
    }

    /**
     * Decodes audio bytes, a plain disk file, or a [RandomAccessByteSource] (using a loopback
     * HTTP Range server for encrypted audio/video so sealed containers never touch disk, and
     * direct disk path for plain files so non-faststart MP4/M4A containers seek cleanly via ffmpeg)
     * into 16 kHz mono float samples in `[-1f, 1f]`.
     */
    fun decodeTo16kMono(
        audioBytes: ByteArray,
        extension: String,
        allowTempFile: Boolean = true,
        sourceFile: File? = null,
        randomAccessSource: RandomAccessByteSource? = null,
        maxDurationSeconds: Int? = null,
    ): FloatArray? {
        if (audioBytes.isEmpty() && (sourceFile == null || !sourceFile.isFile) && randomAccessSource == null) return null
        val ext = extension.lowercase()
        if (ext in setOf("wav", "wave", "aif", "aiff", "au")) {
            if (audioBytes.isNotEmpty()) {
                decodeViaJavaSoundStream(ByteArrayInputStream(audioBytes), maxDurationSeconds)?.let { return it }
            }
            if (sourceFile != null && sourceFile.isFile) {
                runCatching {
                    BufferedInputStream(FileInputStream(sourceFile)).use { stream ->
                        decodeViaJavaSoundStream(stream, maxDurationSeconds)
                    }
                }.getOrNull()?.let { return it }
            }
            if (randomAccessSource != null) {
                runCatching {
                    BufferedInputStream(RandomAccessInputStream(randomAccessSource)).use { stream ->
                        decodeViaJavaSoundStream(stream, maxDurationSeconds)
                    }
                }.getOrNull()?.let { return it }
            }
        }
        if (sourceFile != null && sourceFile.isFile) {
            decodeViaFfmpegInput(sourceFile.absolutePath, maxDurationSeconds)?.let { return it }
        }
        if (randomAccessSource != null && ffmpegPath != null) {
            runCatching {
                LocalVideoStreamServer(
                    name = "audio.${ext.ifBlank { "bin" }}",
                    source = NonClosingRandomAccessSource(randomAccessSource),
                ).use { server ->
                    decodeViaFfmpegInput(server.url, maxDurationSeconds)
                }
            }.getOrNull()?.let { return it }
        }
        if (audioBytes.isNotEmpty()) {
            decodeViaFfmpegPipe(audioBytes, maxDurationSeconds)?.let { return it }
        }
        if (allowTempFile && afconvertPath != null && ext in setOf("m4a", "mp3", "aac", "caf", "mp4", "mov", "wav", "aif", "aiff")) {
            if (sourceFile != null && sourceFile.isFile) {
                decodeViaAfconvertFile(sourceFile)?.let { return it }
            } else if (audioBytes.isNotEmpty()) {
                decodeViaAfconvert(audioBytes, ext)?.let { return it }
            }
        }
        return null
    }

    internal fun decodeViaJavaSound(wavBytes: ByteArray): FloatArray? =
        decodeViaJavaSoundStream(ByteArrayInputStream(wavBytes), null)

    private fun decodeViaJavaSoundStream(stream: InputStream, maxDurationSeconds: Int?): FloatArray? = runCatching {
        AudioSystem.getAudioInputStream(stream).use { srcStream ->
            val srcFmt = srcStream.format
            val targetPcm = AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                srcFmt.sampleRate,
                16,
                srcFmt.channels,
                srcFmt.channels * 2,
                srcFmt.sampleRate,
                false,
            )
            val pcmStream = if (srcFmt.encoding == AudioFormat.Encoding.PCM_SIGNED && srcFmt.sampleSizeInBits == 16 && !srcFmt.isBigEndian) {
                srcStream
            } else {
                AudioSystem.getAudioInputStream(targetPcm, srcStream)
            }
            val channels = targetPcm.channels.coerceAtLeast(1)
            val raw = pcmStream.use { input ->
                if (maxDurationSeconds == null) {
                    input.readAllBytes()
                } else {
                    val maxRawBytes = (maxDurationSeconds.toLong() * targetPcm.sampleRate.toLong() * channels * 2L)
                        .coerceIn(0L, Int.MAX_VALUE.toLong())
                        .toInt()
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(65_536)
                    var remaining = maxRawBytes
                    while (remaining > 0) {
                        val n = input.read(buf, 0, min(buf.size, remaining))
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        remaining -= n
                    }
                    out.toByteArray()
                }
            }
            val totalSamples = raw.size / (2 * channels)
            val mono = FloatArray(totalSamples)
            val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until totalSamples) {
                var sum = 0f
                for (c in 0 until channels) {
                    sum += bb.getShort().toFloat() / 32768f
                }
                mono[i] = sum / channels
            }
            resampleLinear(mono, targetPcm.sampleRate.toInt(), SAMPLING_RATE)
        }
    }.getOrNull()

    private fun decodeViaFfmpegInput(inputArg: String, maxDurationSeconds: Int?): FloatArray? {
        val ffmpeg = ffmpegPath ?: return null
        var proc: Process? = null
        return runCatching {
            val cmd = buildList {
                add(ffmpeg)
                add("-hide_banner")
                add("-loglevel"); add("error")
                add("-i"); add(inputArg)
                if (maxDurationSeconds != null) {
                    add("-t"); add(maxDurationSeconds.toString())
                }
                add("-vn")
                add("-ac"); add("1")
                add("-ar"); add(SAMPLING_RATE.toString())
                add("-f"); add("f32le")
                add("pipe:1")
            }
            proc = ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start()
            val p = proc!!
            val pcmBytes = p.inputStream.use { it.readAllBytes() }
            if (!p.waitFor(20, TimeUnit.SECONDS)) {
                p.destroyForcibly()
                return@runCatching null
            }
            if (p.exitValue() != 0 || pcmBytes.size < 4) return@runCatching null
            val n = pcmBytes.size / 4
            val out = FloatArray(n)
            ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(out)
            out
        }.getOrElse {
            proc?.destroyForcibly()
            null
        }
    }

    private fun decodeViaFfmpegPipe(inputBytes: ByteArray, maxDurationSeconds: Int?): FloatArray? {
        val ffmpeg = ffmpegPath ?: return null
        var proc: Process? = null
        return runCatching {
            val cmd = buildList {
                add(ffmpeg)
                add("-hide_banner")
                add("-loglevel"); add("error")
                add("-i"); add("pipe:0")
                if (maxDurationSeconds != null) {
                    add("-t"); add(maxDurationSeconds.toString())
                }
                add("-vn")
                add("-ac"); add("1")
                add("-ar"); add(SAMPLING_RATE.toString())
                add("-f"); add("f32le")
                add("pipe:1")
            }
            proc = ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start()
            val p = proc!!
            val writer = Thread {
                runCatching {
                    p.outputStream.use { it.write(inputBytes) }
                }
            }.apply { isDaemon = true; start() }
            val pcmBytes = p.inputStream.use { it.readAllBytes() }
            writer.join(5_000)
            if (!p.waitFor(20, TimeUnit.SECONDS)) {
                p.destroyForcibly()
                return@runCatching null
            }
            if (p.exitValue() != 0 || pcmBytes.size < 4) return@runCatching null
            val n = pcmBytes.size / 4
            val out = FloatArray(n)
            ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(out)
            out
        }.getOrElse {
            proc?.destroyForcibly()
            null
        }
    }

    private fun decodeViaAfconvertFile(sourceFile: File): FloatArray? {
        val afconvert = afconvertPath ?: return null
        val outTmp = File.createTempFile("noteelus_aud_out_", ".wav")
        return try {
            val proc = ProcessBuilder(
                afconvert,
                "-f", "WAVE",
                "-d", "LEI16@$SAMPLING_RATE",
                "-c", "1",
                sourceFile.absolutePath,
                outTmp.absolutePath,
            ).redirectError(ProcessBuilder.Redirect.DISCARD)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start()
            if (!proc.waitFor(20, TimeUnit.SECONDS)) {
                proc.destroyForcibly()
                return null
            }
            if (proc.exitValue() != 0 || !outTmp.isFile) return null
            decodeViaJavaSound(outTmp.readBytes())
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { outTmp.delete() }
        }
    }

    private class RandomAccessInputStream(
        private val source: RandomAccessByteSource,
    ) : InputStream() {
        private var pos = 0L
        private val single = ByteArray(1)

        override fun read(): Int {
            val n = read(single, 0, 1)
            return if (n <= 0) -1 else single[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (pos >= source.size) return -1
            val want = minOf(len.toLong(), source.size - pos).toInt()
            val n = source.readAt(pos, b, off, want)
            if (n <= 0) return -1
            pos += n
            return n
        }
    }

    private class NonClosingRandomAccessSource(
        private val delegate: RandomAccessByteSource,
    ) : RandomAccessByteSource by delegate {
        override fun close() = Unit
    }

    private fun decodeViaAfconvert(inputBytes: ByteArray, ext: String): FloatArray? {
        val afconvert = afconvertPath ?: return null
        val inTmp = File.createTempFile("noteelus_aud_in_", ".$ext")
        val outTmp = File.createTempFile("noteelus_aud_out_", ".wav")
        return try {
            inTmp.writeBytes(inputBytes)
            val proc = ProcessBuilder(
                afconvert,
                "-f", "WAVE",
                "-d", "LEI16@$SAMPLING_RATE",
                "-c", "1",
                inTmp.absolutePath,
                outTmp.absolutePath,
            ).redirectError(ProcessBuilder.Redirect.DISCARD)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start()
            if (!proc.waitFor(20, TimeUnit.SECONDS)) {
                proc.destroyForcibly()
                return null
            }
            if (proc.exitValue() != 0 || !outTmp.isFile) return null
            decodeViaJavaSound(outTmp.readBytes())
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { inTmp.delete() }
            runCatching { outTmp.delete() }
        }
    }

    internal fun resampleLinear(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (input.isEmpty() || srcRate <= 0 || srcRate == dstRate) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = max(1, (input.size / ratio).toInt())
        val out = FloatArray(outLen)
        for (i in 0 until outLen) {
            val pos = i * ratio
            val idx = pos.toInt().coerceIn(0, input.lastIndex)
            val next = (idx + 1).coerceAtMost(input.lastIndex)
            val frac = (pos - idx).toFloat()
            out[i] = input[idx] * (1f - frac) + input[next] * frac
        }
        return out
    }

    private fun createHtkMelFilterBank(
        numFrequencyBins: Int,
        numMelFilters: Int,
        minFreq: Double,
        maxFreq: Double,
        samplingRate: Double,
    ): Array<DoubleArray> {
        fun hzToMelHtk(f: Double) = 2595.0 * log10(1.0 + f / 700.0)
        fun melToHzHtk(m: Double) = 700.0 * (10.0.pow(m / 2595.0) - 1.0)

        val melMin = hzToMelHtk(minFreq)
        val melMax = hzToMelHtk(maxFreq)
        val melFreqs = DoubleArray(numMelFilters + 2) { i ->
            melMin + (melMax - melMin) * i / (numMelFilters + 1).toDouble()
        }
        val filterFreqs = DoubleArray(melFreqs.size) { i -> melToHzHtk(melFreqs[i]) }
        val maxFftHz = floor(samplingRate / 2.0)
        val fftFreqs = DoubleArray(numFrequencyBins) { j ->
            maxFftHz * j / (numFrequencyBins - 1).toDouble()
        }

        val filters = Array(numMelFilters) { DoubleArray(numFrequencyBins) }
        for (i in 0 until numMelFilters) {
            val diffLeft = filterFreqs[i + 1] - filterFreqs[i]
            val diffRight = filterFreqs[i + 2] - filterFreqs[i + 1]
            for (j in 0 until numFrequencyBins) {
                val f = fftFreqs[j]
                val up = (f - filterFreqs[i]) / diffLeft
                val down = (filterFreqs[i + 2] - f) / diffRight
                filters[i][j] = max(0.0, min(up, down))
            }
        }
        return filters
    }

    /**
     * In-place radix-2 Cooley-Tukey FFT (size must be power of 2, here 512).
     */
    internal fun radix2Fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n ushr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit ushr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val half = len ushr 1
            val ang = -2.0 * PI / len
            val wLenRe = cos(ang)
            val wLenIm = sin(ang)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until half) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val idx2 = i + k + half
                    val vRe = re[idx2] * wRe - im[idx2] * wIm
                    val vIm = re[idx2] * wIm + im[idx2] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[idx2] = uRe - vRe
                    im[idx2] = uIm - vIm
                    val nextWRe = wRe * wLenRe - wIm * wLenIm
                    wIm = wRe * wLenIm + wIm * wLenRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}
