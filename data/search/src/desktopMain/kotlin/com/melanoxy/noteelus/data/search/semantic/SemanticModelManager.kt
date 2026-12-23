package com.melanoxy.noteelus.data.search.semantic

import io.ktor.client.HttpClient
import io.ktor.client.engine.java.Java
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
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
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Clock

private const val UPDATE_CHECK_INTERVAL_MILLIS = 24L * 60 * 60 * 1000L
private const val PROGRESS_STEP_BYTES = 131_072L

private val manifestJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

fun semanticModelDownloadHttpClient(): HttpClient = HttpClient(Java) {
    followRedirects = true
    expectSuccess = false
    install(HttpTimeout) {
        connectTimeoutMillis = 15_000L
        socketTimeoutMillis = 60_000L
        requestTimeoutMillis = 30L * 60 * 1000L
    }
}

class SemanticModelManager(
    private val modelsRootDir: File,
    private val settingsStore: SemanticSettingsStore,
    private val httpClient: HttpClient = semanticModelDownloadHttpClient(),
    private val clock: Clock = Clock.System,
) {
    private val opMutex = Mutex()
    private val downloadJobs = ConcurrentHashMap<SemanticPackKind, Job>()

    private val _packStates = MutableStateFlow<Map<SemanticPackKind, SemanticPackState>>(emptyMap())
    val packStatesFlow: StateFlow<Map<SemanticPackKind, SemanticPackState>> = _packStates.asStateFlow()

    private val _availableUpdate = MutableStateFlow<SemanticModelUpdateInfo?>(null)
    val availableUpdateFlow: StateFlow<SemanticModelUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _checkingUpdate = MutableStateFlow(false)
    val checkingUpdateFlow: StateFlow<Boolean> = _checkingUpdate.asStateFlow()

    private var cachedManifest: SemanticModelManifest = EMBEDDED_DEFAULT_MODEL_MANIFEST

    fun activeVersionDir(): File? {
        val version = settingsStore.current.installedVersion ?: detectInstalledVersion() ?: return null
        return File(File(modelsRootDir, SEMANTIC_MODEL_ID), version).takeIf { it.isDirectory }
    }

    fun refreshLocalStates(ignoreDownloadingFor: Set<SemanticPackKind> = emptySet()) {
        val manifest = cachedManifest
        val entry = manifest.models.firstOrNull { it.id == SEMANTIC_MODEL_ID }
            ?: EMBEDDED_DEFAULT_MODEL_MANIFEST.models.first()
        val version = settingsStore.current.installedVersion ?: detectInstalledVersion()
        if (version != null && settingsStore.current.installedVersion == null) {
            settingsStore.setInstalledVersion(version)
        }
        val dir = version?.let { File(File(modelsRootDir, SEMANTIC_MODEL_ID), it) }
        val next = LinkedHashMap<SemanticPackKind, SemanticPackState>()
        for (pack in SemanticPackKind.entries) {
            val current = _packStates.value[pack]
            if (pack !in ignoreDownloadingFor && current is SemanticPackState.Downloading) {
                next[pack] = current
                continue
            }
            val specs = entry.packs[pack.id].orEmpty()
            if (dir != null && specs.isNotEmpty() && isPackComplete(dir, specs)) {
                next[pack] = SemanticPackState.Installed(
                    version = version,
                    sizeBytes = specs.sumOf { it.size },
                )
            } else {
                next[pack] = SemanticPackState.NotInstalled
            }
        }
        _packStates.value = next
    }

    suspend fun fetchRemoteManifest(): SemanticModelManifest {
        val url = settingsStore.current.manifestUrl
        if (!isTrustedManifestUrl(url)) return cachedManifest
        val fetched = runCatching {
            val resp = httpClient.get(url)
            if (!resp.status.isSuccess()) return@runCatching null
            val body = resp.bodyAsText()
            if (body.length > 512_000) return@runCatching null
            manifestJson.decodeFromString<SemanticModelManifest>(body)
        }.getOrNull()
        if (fetched != null && fetched.models.any { it.id == SEMANTIC_MODEL_ID }) {
            cachedManifest = fetched
        }
        return cachedManifest
    }

    suspend fun checkForUpdatesIfDue(force: Boolean = false): SemanticModelUpdateInfo? {
        val cfg = settingsStore.current
        val now = clock.now().toEpochMilliseconds()
        if (!force && now - cfg.lastUpdateCheckMillis < UPDATE_CHECK_INTERVAL_MILLIS) {
            return _availableUpdate.value
        }
        _checkingUpdate.value = true
        return try {
            val manifest = fetchRemoteManifest()
            settingsStore.setLastUpdateCheckMillis(now)
            val remoteEntry = manifest.models.firstOrNull { it.id == SEMANTIC_MODEL_ID }
            val installedVer = cfg.installedVersion ?: detectInstalledVersion()
            val update = if (remoteEntry != null && installedVer != null && remoteEntry.version != installedVer) {
                SemanticModelUpdateInfo(
                    currentVersion = installedVer,
                    availableVersion = remoteEntry.version,
                    displayName = remoteEntry.displayName,
                    isDismissed = cfg.dismissedUpdateVersion == remoteEntry.version,
                )
            } else null
            _availableUpdate.value = update
            update
        } finally {
            _checkingUpdate.value = false
        }
    }

    fun dismissUpdate() {
        val cur = _availableUpdate.value ?: return
        settingsStore.setDismissedUpdateVersion(cur.availableVersion)
        _availableUpdate.value = cur.copy(isDismissed = true)
    }

    suspend fun downloadPack(pack: SemanticPackKind): Result<Unit> = coroutineScope {
        val job = coroutineContext[Job]
        if (job != null) downloadJobs[pack] = job
        try {
            opMutex.withLock {
                val manifest = fetchRemoteManifest()
                val entry = manifest.models.firstOrNull { it.id == SEMANTIC_MODEL_ID }
                    ?: return@withLock Result.failure(IllegalStateException("Missing model manifest entry"))
                val targetVersion = settingsStore.current.installedVersion?.takeIf {
                    File(File(modelsRootDir, SEMANTIC_MODEL_ID), it).isDirectory &&
                        pack != SemanticPackKind.TEXT
                } ?: entry.version
                val targetEntry = if (targetVersion == entry.version) entry else {
                    EMBEDDED_DEFAULT_MODEL_MANIFEST.models.firstOrNull { it.version == targetVersion } ?: entry
                }
                val specs = targetEntry.packs[pack.id].orEmpty()
                if (specs.isEmpty()) {
                    return@withLock Result.failure(IllegalStateException("No files listed for pack ${pack.id}"))
                }
                val versionDir = File(File(modelsRootDir, SEMANTIC_MODEL_ID), targetEntry.version)
                downloadPackFiles(targetEntry.baseUrl, versionDir, pack, specs)
                settingsStore.setInstalledVersion(targetEntry.version)
                refreshLocalStates(ignoreDownloadingFor = setOf(pack))
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            setPackState(pack, SemanticPackState.NotInstalled)
            throw e
        } catch (t: Throwable) {
            setPackState(pack, SemanticPackState.Error(t.message ?: "Download failed"))
            Result.failure(t)
        } finally {
            downloadJobs.remove(pack)
        }
    }

    suspend fun updateInstalledPacks(): Result<String> = opMutex.withLock {
        val manifest = fetchRemoteManifest()
        val entry = manifest.models.firstOrNull { it.id == SEMANTIC_MODEL_ID }
            ?: return@withLock Result.failure(IllegalStateException("Missing model manifest entry"))
        val oldVersion = settingsStore.current.installedVersion ?: detectInstalledVersion()
        if (oldVersion == entry.version) {
            _availableUpdate.value = null
            return@withLock Result.success(entry.version)
        }
        val installedPacks = SemanticPackKind.entries.filter { pack ->
            _packStates.value[pack] is SemanticPackState.Installed || pack == SemanticPackKind.TEXT
        }
        val newDir = File(File(modelsRootDir, SEMANTIC_MODEL_ID), entry.version)
        for (pack in installedPacks) {
            val specs = entry.packs[pack.id].orEmpty()
            if (specs.isNotEmpty()) {
                downloadPackFiles(entry.baseUrl, newDir, pack, specs)
            }
        }
        settingsStore.setInstalledVersion(entry.version)
        settingsStore.setDismissedUpdateVersion(null)
        _availableUpdate.value = null
        refreshLocalStates(ignoreDownloadingFor = installedPacks.toSet())
        if (oldVersion != null && oldVersion != entry.version) {
            runCatching { File(File(modelsRootDir, SEMANTIC_MODEL_ID), oldVersion).deleteRecursively() }
        }
        Result.success(entry.version)
    }

    fun cancelDownload(pack: SemanticPackKind) {
        downloadJobs.remove(pack)?.cancel()
    }

    suspend fun removePack(pack: SemanticPackKind) {
        cancelDownload(pack)
        opMutex.withLock {
            val version = settingsStore.current.installedVersion ?: detectInstalledVersion() ?: return@withLock
            val dir = File(File(modelsRootDir, SEMANTIC_MODEL_ID), version)
            if (pack == SemanticPackKind.TEXT) {
                runCatching { dir.deleteRecursively() }
                settingsStore.setInstalledVersion(null)
                settingsStore.setEnabled(false)
            } else {
                val entry = cachedManifest.models.firstOrNull { it.id == SEMANTIC_MODEL_ID }
                    ?: EMBEDDED_DEFAULT_MODEL_MANIFEST.models.first()
                for (spec in entry.packs[pack.id].orEmpty()) {
                    runCatching {
                        File(dir, spec.path).delete()
                        File(dir, "${spec.path}.part").delete()
                    }
                }
            }
            refreshLocalStates()
        }
    }

    private suspend fun downloadPackFiles(
        baseUrl: String,
        targetDir: File,
        pack: SemanticPackKind,
        specs: List<SemanticModelFileSpec>,
    ) {
        val totalBytes = specs.sumOf { it.size }.coerceAtLeast(1L)
        var completedBytes = 0L
        for (spec in specs) {
            val dest = safeTargetFile(targetDir, spec.path)
            if (dest.isFile && dest.length() == spec.size && sha256File(dest).equals(spec.sha256, ignoreCase = true)) {
                completedBytes += spec.size
                setPackState(pack, SemanticPackState.Downloading(completedBytes, totalBytes))
                continue
            }
            val url = "${baseUrl.trimEnd('/')}/${spec.path.trimStart('/')}"
            require(isTrustedModelUrl(url)) { "Untrusted model URL: $url" }
            require(isValidModelFileSha256(spec.sha256)) { "Invalid SHA-256 in manifest for ${spec.path}" }
            dest.parentFile?.mkdirs()
            val part = File(dest.parentFile, "${dest.name}.part")
            try {
                streamVerifiedFile(url, part, spec.sha256, spec.size) { fileDownloaded ->
                    setPackState(
                        pack,
                        SemanticPackState.Downloading((completedBytes + fileDownloaded).coerceAtMost(totalBytes), totalBytes),
                    )
                }
                if (dest.exists()) dest.delete()
                check(part.renameTo(dest)) { "Failed to move ${part.name} to ${dest.name}" }
                completedBytes += spec.size
                setPackState(pack, SemanticPackState.Downloading(completedBytes, totalBytes))
            } catch (t: Throwable) {
                runCatching { part.delete() }
                throw t
            }
        }
    }

    private suspend fun streamVerifiedFile(
        url: String,
        partFile: File,
        expectedSha256: String,
        expectedSize: Long,
        onProgress: (Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        var totalRead = 0L
        var lastEmit = 0L
        httpClient.prepareGet(url).execute { response ->
            check(response.status.isSuccess()) { "HTTP ${response.status.value} downloading ${partFile.name}" }
            val channel = response.bodyAsChannel()
            val buffer = ByteArray(65_536)
            partFile.outputStream().buffered().use { out ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = channel.readAvailable(buffer, 0, buffer.size)
                    if (read <= 0) {
                        if (channel.isClosedForRead) break
                        continue
                    }
                    out.write(buffer, 0, read)
                    digest.update(buffer, 0, read)
                    totalRead += read
                    if (totalRead - lastEmit >= PROGRESS_STEP_BYTES) {
                        lastEmit = totalRead
                        onProgress(totalRead)
                    }
                }
            }
        }
        onProgress(totalRead)
        if (expectedSize > 0) {
            check(totalRead == expectedSize) { "Size mismatch for ${partFile.name}: got $totalRead, expected $expectedSize" }
        }
        val actualSha = digest.digest().joinToString("") { b -> "%02x".format(b.toInt() and 0xFF) }
        check(actualSha.equals(expectedSha256, ignoreCase = true)) {
            "SHA-256 mismatch for ${partFile.name}"
        }
    }

    private fun safeTargetFile(baseDir: File, relativePath: String): File {
        val cleanRel = relativePath.trimStart('/')
        require(!cleanRel.contains("..") && !cleanRel.contains('\\')) { "Invalid model file path: $relativePath" }
        val baseCanonical = baseDir.canonicalFile
        val resolved = File(baseCanonical, cleanRel).canonicalFile
        require(resolved.toPath().startsWith(baseCanonical.toPath())) { "Path escapes model directory: $relativePath" }
        return resolved
    }

    private fun isPackComplete(versionDir: File, specs: List<SemanticModelFileSpec>): Boolean =
        specs.all { spec ->
            val f = runCatching { safeTargetFile(versionDir, spec.path) }.getOrNull() ?: return@all false
            f.isFile && f.length() == spec.size
        }

    private fun detectInstalledVersion(): String? {
        val modelDir = File(modelsRootDir, SEMANTIC_MODEL_ID)
        if (!modelDir.isDirectory) return null
        val entry = cachedManifest.models.firstOrNull { it.id == SEMANTIC_MODEL_ID }
            ?: EMBEDDED_DEFAULT_MODEL_MANIFEST.models.first()
        val textSpecs = entry.packs[SemanticPackKind.TEXT.id].orEmpty()
        return modelDir.listFiles()
            ?.filter { it.isDirectory && isPackComplete(it, textSpecs) }
            ?.maxByOrNull { it.lastModified() }
            ?.name
    }

    private fun setPackState(pack: SemanticPackKind, state: SemanticPackState) {
        _packStates.value = _packStates.value + (pack to state)
    }

    private fun sha256File(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(65_536)
        file.inputStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { b -> "%02x".format(b.toInt() and 0xFF) }
    }
}
