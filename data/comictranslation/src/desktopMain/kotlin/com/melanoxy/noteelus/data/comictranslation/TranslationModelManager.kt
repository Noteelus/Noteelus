package com.melanoxy.noteelus.data.comictranslation

import io.ktor.client.HttpClient
import io.ktor.client.engine.java.Java
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

private const val PROGRESS_STEP_BYTES = 131_072L

fun translationModelHttpClient(): HttpClient = HttpClient(Java) {
    followRedirects = true
    expectSuccess = false
    install(HttpTimeout) {
        connectTimeoutMillis = 15_000L
        socketTimeoutMillis = 60_000L
        requestTimeoutMillis = 45L * 60 * 1000L
    }
}

class TranslationModelManager(
    private val modelsRootDir: File,
    private val settingsStore: ComicTranslationSettingsStore,
    private val manifest: TranslationModelManifest = EMBEDDED_TRANSLATION_MODEL_MANIFEST,
    private val httpClient: HttpClient = translationModelHttpClient(),
) {
    private val opMutex = Mutex()
    private val downloadJobs = ConcurrentHashMap<ComicTranslationPackKind, Job>()

    private val _packStates = MutableStateFlow<Map<ComicTranslationPackKind, ComicTranslationPackState>>(emptyMap())
    val packStatesFlow: StateFlow<Map<ComicTranslationPackKind, ComicTranslationPackState>> = _packStates.asStateFlow()

    fun packDir(pack: ComicTranslationPackKind): File =
        File(File(modelsRootDir, manifest.version), pack.id)

    fun resolveFile(pack: ComicTranslationPackKind, localName: String): File? {
        if ('/' in localName || '\\' in localName || localName.contains("..")) return null
        val f = File(packDir(pack), localName)
        return f.takeIf { it.isFile && it.length() > 0L }
    }

    fun isPackInstalled(pack: ComicTranslationPackKind): Boolean {
        val spec = manifest.packs[pack.id] ?: return false
        val dir = packDir(pack)
        return spec.files.isNotEmpty() && spec.files.all { fileSpec ->
            val f = File(dir, fileSpec.localName)
            f.isFile && f.length() == fileSpec.size
        }
    }

    fun packSizeBytes(pack: ComicTranslationPackKind): Long =
        manifest.packs[pack.id]?.totalSizeBytes ?: 0L

    fun refreshLocalStates(ignoreDownloadingFor: Set<ComicTranslationPackKind> = emptySet()) {
        val next = LinkedHashMap<ComicTranslationPackKind, ComicTranslationPackState>()
        for (pack in ComicTranslationPackKind.entries) {
            val current = _packStates.value[pack]
            if (pack !in ignoreDownloadingFor && current is ComicTranslationPackState.Downloading) {
                next[pack] = current
                continue
            }
            val spec = manifest.packs[pack.id]
            if (spec != null && isPackInstalled(pack)) {
                next[pack] = ComicTranslationPackState.Installed(
                    version = manifest.version,
                    sizeBytes = spec.totalSizeBytes,
                )
            } else {
                next[pack] = ComicTranslationPackState.NotInstalled
            }
        }
        _packStates.value = next
    }

    suspend fun downloadPack(pack: ComicTranslationPackKind): Result<Unit> = coroutineScope {
        val job = coroutineContext[Job]
        if (job != null) downloadJobs[pack] = job
        try {
            opMutex.withLock {
                val spec = manifest.packs[pack.id]
                    ?: return@withLock Result.failure(IllegalStateException("Unknown translation pack: ${pack.id}"))
                val dir = packDir(pack)
                withContext(Dispatchers.IO) { dir.mkdirs() }

                val totalBytes = spec.totalSizeBytes
                var completedBytes = 0L
                setPackState(pack, ComicTranslationPackState.Downloading(0L, totalBytes))

                for (fileSpec in spec.files) {
                    currentCoroutineContext().ensureActive()
                    if (!isTrustedTranslationModelUrl(fileSpec.url)) {
                        val err = "Untrusted model URL rejected: ${fileSpec.localName}"
                        setPackState(pack, ComicTranslationPackState.Error(err))
                        return@withLock Result.failure(SecurityException(err))
                    }
                    if (!isValidTranslationFileSha256(fileSpec.sha256)) {
                        val err = "Invalid SHA-256 metadata for ${fileSpec.localName}"
                        setPackState(pack, ComicTranslationPackState.Error(err))
                        return@withLock Result.failure(IllegalStateException(err))
                    }
                    val target = File(dir, fileSpec.localName)
                    if (target.isFile && target.length() == fileSpec.size && verifySha256(target, fileSpec.sha256)) {
                        completedBytes += fileSpec.size
                        setPackState(pack, ComicTranslationPackState.Downloading(completedBytes, totalBytes))
                        continue
                    }

                    val result = downloadAndVerifyFile(
                        fileSpec = fileSpec,
                        target = target,
                        onProgress = { fileBytes ->
                            setPackState(pack, ComicTranslationPackState.Downloading(completedBytes + fileBytes, totalBytes))
                        },
                    )
                    if (result.isFailure) {
                        val msg = result.exceptionOrNull()?.message ?: "Download failed"
                        setPackState(pack, ComicTranslationPackState.Error(msg))
                        return@withLock result
                    }
                    completedBytes += fileSpec.size
                    setPackState(pack, ComicTranslationPackState.Downloading(completedBytes, totalBytes))
                }

                settingsStore.setInstalledManifestVersion(manifest.version)
                setPackState(pack, ComicTranslationPackState.Installed(manifest.version, totalBytes))
                Result.success(Unit)
            }
        } catch (ce: CancellationException) {
            refreshLocalStates(ignoreDownloadingFor = setOf(pack))
            throw ce
        } finally {
            downloadJobs.remove(pack, job)
        }
    }

    fun cancelDownload(pack: ComicTranslationPackKind) {
        downloadJobs.remove(pack)?.cancel()
        refreshLocalStates(ignoreDownloadingFor = setOf(pack))
    }

    suspend fun removePack(pack: ComicTranslationPackKind) {
        cancelDownload(pack)
        opMutex.withLock {
            withContext(Dispatchers.IO) {
                packDir(pack).deleteRecursively()
            }
            refreshLocalStates(ignoreDownloadingFor = setOf(pack))
        }
    }

    private suspend fun downloadAndVerifyFile(
        fileSpec: TranslationModelFileSpec,
        target: File,
        onProgress: (Long) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val partFile = File(target.parentFile, "${target.name}.part")
        try {
            partFile.parentFile?.mkdirs()
            val digest = MessageDigest.getInstance("SHA-256")
            var written = 0L
            var lastReported = 0L
            httpClient.prepareGet(fileSpec.url).execute { response ->
                if (!response.status.isSuccess()) {
                    throw IllegalStateException("HTTP ${response.status.value} for ${fileSpec.localName}")
                }
                val channel = response.bodyAsChannel()
                val buffer = ByteArray(64 * 1024)
                partFile.outputStream().buffered(64 * 1024).use { out ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = channel.readAvailable(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        written += read
                        if (written > fileSpec.size) {
                            throw IllegalStateException("Downloaded file exceeds expected size: ${fileSpec.localName}")
                        }
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        if (written - lastReported >= PROGRESS_STEP_BYTES) {
                            lastReported = written
                            onProgress(written)
                        }
                    }
                }
            }
            if (written != fileSpec.size) {
                throw IllegalStateException("Size mismatch for ${fileSpec.localName}: got $written, expected ${fileSpec.size}")
            }
            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualSha.equals(fileSpec.sha256, ignoreCase = true)) {
                throw IllegalStateException("SHA-256 mismatch for ${fileSpec.localName}")
            }
            try {
                Files.move(partFile.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Exception) {
                Files.move(partFile.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            runCatching { partFile.delete() }
            throw ce
        } catch (t: Throwable) {
            runCatching { partFile.delete() }
            Result.failure(t)
        }
    }

    private fun verifySha256(file: File, expectedHex: String): Boolean = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        actual.equals(expectedHex, ignoreCase = true)
    }.getOrDefault(false)

    private fun setPackState(pack: ComicTranslationPackKind, state: ComicTranslationPackState) {
        val next = LinkedHashMap(_packStates.value)
        next[pack] = state
        _packStates.value = next
    }
}
