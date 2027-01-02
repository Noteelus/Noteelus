package com.melanoxy.noteelus.app.comictranslation

import com.melanoxy.noteelus.core.common.appDataDirectory
import com.melanoxy.noteelus.core.crypto.sha256Hex
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.data.comictranslation.ComicFontPreset
import com.melanoxy.noteelus.data.comictranslation.ComicPageTranslation
import com.melanoxy.noteelus.data.comictranslation.ComicSeriesGlossary
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationBridge
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationController
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationEngineKind
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationJobState
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationManifest
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationPackKind
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationPackState
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationPageUpdate
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationRequest
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationScheduler
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationService
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationSettingsSnapshot
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationSettingsStore
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationStore
import com.melanoxy.noteelus.data.comictranslation.DEFAULT_LM_STUDIO_ENDPOINT
import com.melanoxy.noteelus.data.comictranslation.DEFAULT_OLLAMA_ENDPOINT
import com.melanoxy.noteelus.data.comictranslation.DesktopComicTranslationPipeline
import com.melanoxy.noteelus.data.comictranslation.EMBEDDED_TRANSLATION_MODEL_MANIFEST
import com.melanoxy.noteelus.data.comictranslation.LocalLlmStatus
import com.melanoxy.noteelus.data.comictranslation.SealedTranslationCipher
import com.melanoxy.noteelus.data.comictranslation.SfxDisplayMode
import com.melanoxy.noteelus.data.comictranslation.TranslationModelManager
import com.melanoxy.noteelus.data.comictranslation.exportTranslatedComicCbz
import com.melanoxy.noteelus.data.comictranslation.pickBestComicTranslationModel
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.koin.core.Koin
import java.awt.GraphicsEnvironment
import java.io.File

private val BASE_BUNDLE_PACKS = listOf(
    ComicTranslationPackKind.VISION_CORE,
    ComicTranslationPackKind.OCR_LATIN,
    ComicTranslationPackKind.MT_LITE,
)

/**
 * Desktop orchestrator for Noteelus-native local comic translation (ONNX + Skia + Ollama/LM Studio).
 * Mirrors `DesktopSemanticCoordinator`: lazy ONNX lifecycle, SHA-256 verified optional packs,
 * AES-256-GCM sealed sidecars purged immediately on lock, and dedicated background volume sessions.
 */
class DesktopComicTranslationCoordinator(
    private val koin: Koin,
    private val scope: CoroutineScope,
) : ComicTranslationService, ComicTranslationController {

    private val settingsStore: ComicTranslationSettingsStore = koin.get()
    private val store: ComicTranslationStore = koin.get()
    private val comicOpener: ComicBookOpener? = koin.getOrNull()
    private val vault: ContainerVault? = koin.getOrNull()
    private val appLock: AppLock? = koin.getOrNull()

    internal val modelManager = TranslationModelManager(
        modelsRootDir = File(appDataDirectory(), "translation-models"),
        settingsStore = settingsStore,
    )
    internal val pipeline = DesktopComicTranslationPipeline(
        modelManager = modelManager,
        settingsStore = settingsStore,
        store = store,
        scope = scope,
    )

    private val _pageUpdates = MutableSharedFlow<ComicTranslationPageUpdate>(extraBufferCapacity = 32)
    override val pageUpdatesFlow: SharedFlow<ComicTranslationPageUpdate> = _pageUpdates.asSharedFlow()

    private val scheduler = ComicTranslationScheduler(
        opener = comicOpener,
        pipeline = pipeline,
        store = store,
        scope = scope,
        onPageReady = { upd ->
            _pageUpdates.tryEmit(upd)
            ComicTranslationBridge.emitPageUpdate(upd)
            refreshCacheSize()
        },
    )

    override val jobsFlow: StateFlow<Map<String, ComicTranslationJobState>> = scheduler.jobsFlow

    private val _cacheSize = MutableStateFlow(0L)
    private val _llmStatus = MutableStateFlow(LocalLlmStatus.UNKNOWN)
    private val _detectedProvider = MutableStateFlow<String?>(null)
    private val _detectedEndpoint = MutableStateFlow<String?>(null)
    private val _isBaseBundleInstalling = MutableStateFlow(false)
    private val _discoveredModels = MutableStateFlow<List<String>>(emptyList())
    private val _llmError = MutableStateFlow<String?>(null)
    private val _lastError = MutableStateFlow<String?>(null)
    private val _settings = MutableStateFlow(ComicTranslationSettingsSnapshot(isDesktopEngineSupported = true))
    override val settingsFlow: StateFlow<ComicTranslationSettingsSnapshot> = _settings.asStateFlow()

    @Volatile
    private var baseBundleJob: Job? = null
    @Volatile
    private var mangaBundleJob: Job? = null
    @Volatile
    private var autoDetectJob: Job? = null

    fun isEnabledEnvironment(): Boolean = !GraphicsEnvironment.isHeadless()

    private fun canonicalAuxUuid(associatedData: String): String {
        val h = sha256Hex(associatedData)
        return "${h.substring(0, 8)}-${h.substring(8, 12)}-${h.substring(12, 16)}-${h.substring(16, 20)}-${h.substring(20, 32)}"
    }

    fun start() {
        // Wire AES-256-GCM encryption for sealed containers using unlocked ContainerVault keys.
        store.sealedCipher = object : SealedTranslationCipher {
            override suspend fun encrypt(containerUuid: String, plaintext: ByteArray, associatedData: String): ByteArray? {
                val open = vault?.openContainer(containerUuid) ?: return null
                return runCatching { open.sealAuxiliary(canonicalAuxUuid(associatedData), plaintext) }.getOrNull()
            }

            override suspend fun decrypt(containerUuid: String, ciphertext: ByteArray, associatedData: String): ByteArray? {
                val open = vault?.openContainer(containerUuid) ?: return null
                return runCatching { open.openAuxiliary(canonicalAuxUuid(associatedData), ciphertext) }.getOrNull()
            }
        }

        // Purge decrypted sealed pages/patches immediately whenever the app or a container locks.
        scope.launch {
            val lockFlow = appLock?.state ?: MutableStateFlow(null)
            val vaultFlow = vault?.state ?: MutableStateFlow(null)
            combine(lockFlow, vaultFlow) { lock, _ -> lock }
                .collectLatest { lock ->
                    if (lock?.isLocked == true) {
                        store.purgeSealedMemoryCache()
                    } else {
                        store.purgeSealedMemoryCache()
                    }
                }
        }

        if (!isEnabledEnvironment()) return
        modelManager.refreshLocalStates()
        refreshCacheSize()
        ComicTranslationBridge.attach(this, this, _settings.value)

        scope.launch {
            val coreFlow = combine(
                settingsStore.configFlow,
                modelManager.packStatesFlow,
                scheduler.jobsFlow,
                _cacheSize,
                _isBaseBundleInstalling,
            ) { cfg, packs, jobs, cacheBytes, baseInstalling ->
                Triple(cfg to packs, jobs to cacheBytes, baseInstalling)
            }
            val llmFlow = combine(
                _llmStatus,
                _detectedProvider,
                _detectedEndpoint,
                _discoveredModels,
                _llmError,
            ) { llmStat, provider, endpoint, models, llmErr ->
                Triple(llmStat to provider, endpoint to models, llmErr)
            }
            combine(coreFlow, llmFlow) { core, llm ->
                val (cfg, packs) = core.first
                val (jobs, cacheBytes) = core.second
                val baseInstalling = core.third
                val (llmStat, provider) = llm.first
                val (endpoint, models) = llm.second
                val llmErr = llm.third
                ComicTranslationBridge.updateJobs(jobs)
                ComicTranslationSettingsSnapshot(
                    isDesktopEngineSupported = true,
                    config = cfg,
                    packs = packs,
                    baseBundleState = computeBaseBundleState(packs, baseInstalling),
                    activeJobs = jobs,
                    cacheSizeBytes = cacheBytes,
                    llmStatus = llmStat,
                    detectedLocalLlmProvider = provider,
                    detectedLocalLlmEndpoint = endpoint,
                    discoveredLlmModels = models,
                    llmError = llmErr,
                    lastError = _lastError.value,
                )
            }.collect { snap ->
                _settings.value = snap
                ComicTranslationBridge.updateSettingsSnapshot(snap)
            }
        }
    }

    fun stop() {
        store.purgeSealedMemoryCache()
        scheduler.close()
        pipeline.close()
        ComicTranslationBridge.detach()
    }

    // ---- ComicTranslationService ----

    override suspend fun getManifest(
        comicKey: String,
        targetLang: String,
        sealedContainerUuid: String?,
    ): ComicTranslationManifest? = store.readManifest(comicKey, targetLang, sealedContainerUuid)

    override suspend fun getTranslatedLanguages(
        comicKey: String,
        sealedContainerUuid: String?,
    ): List<String> = store.listLanguages(comicKey, sealedContainerUuid)

    override suspend fun getAllTranslatedComicKeys(): List<String> = store.listAllTranslatedComicKeys()

    override suspend fun getPage(
        comicKey: String,
        targetLang: String,
        pageIndex: Int,
        sealedContainerUuid: String?,
    ): ComicPageTranslation? = store.readPage(comicKey, targetLang, pageIndex, sealedContainerUuid)

    override suspend fun getPatchBytes(
        comicKey: String,
        targetLang: String,
        patchRef: String,
        sealedContainerUuid: String?,
    ): ByteArray? = store.readPatch(comicKey, targetLang, patchRef, sealedContainerUuid)

    override suspend fun translatePageNow(
        request: ComicTranslationRequest,
        pageIndex: Int,
        activeSession: ComicBookSession?,
    ): Result<ComicPageTranslation> {
        val ownSession = if (activeSession == null && !request.sourcePath.isNullOrBlank()) {
            comicOpener?.let { runCatching { it.open(request.sourcePath!!, request.fileName) }.getOrNull() }
        } else null
        val session = activeSession ?: ownSession
            ?: return Result.failure(IllegalStateException("Unable to open comic session"))
        return try {
            val res = pipeline.translatePage(session, request, pageIndex)
            res.onSuccess { page ->
                val upd = ComicTranslationPageUpdate(request.comicKey, request.targetLang, pageIndex, page)
                _pageUpdates.tryEmit(upd)
                ComicTranslationBridge.emitPageUpdate(upd)
                refreshCacheSize()
            }
            res
        } finally {
            ownSession?.runCatching { close() }
        }
    }

    override fun enqueuePages(request: ComicTranslationRequest) {
        scheduler.enqueue(request)
    }

    override fun prioritizePage(comicKey: String, targetLang: String, pageIndex: Int) {
        scheduler.prioritizePage(comicKey, targetLang, pageIndex)
    }

    override fun pauseJob(comicKey: String, targetLang: String) {
        scheduler.pause(comicKey, targetLang)
    }

    override fun resumeJob(comicKey: String, targetLang: String) {
        scheduler.resume(comicKey, targetLang)
    }

    override fun cancelJob(comicKey: String, targetLang: String) {
        scheduler.cancel(comicKey, targetLang)
    }

    override suspend fun saveEditedPage(
        comicKey: String,
        targetLang: String,
        page: ComicPageTranslation,
        sealedContainerUuid: String?,
    ): Boolean {
        val saved = store.writePage(
            comicKey = comicKey,
            targetLang = targetLang,
            page = page,
            sealedContainerUuid = sealedContainerUuid,
            resetUserEdits = true,
            nowMillis = System.currentTimeMillis(),
        ) ?: return false
        val upd = ComicTranslationPageUpdate(comicKey, targetLang, saved.pageIndex, saved)
        _pageUpdates.tryEmit(upd)
        ComicTranslationBridge.emitPageUpdate(upd)
        refreshCacheSize()
        return true
    }

    override suspend fun forceInpaintRegion(
        request: ComicTranslationRequest,
        pageIndex: Int,
        regionId: String,
        activeSession: ComicBookSession?,
    ): Result<ComicPageTranslation> {
        val ownSession = if (activeSession == null && !request.sourcePath.isNullOrBlank()) {
            comicOpener?.let { runCatching { it.open(request.sourcePath!!, request.fileName) }.getOrNull() }
        } else null
        val session = activeSession ?: ownSession
            ?: return Result.failure(IllegalStateException("Unable to open comic session"))
        return try {
            val res = pipeline.forceInpaintSingleRegion(session, request, pageIndex, regionId)
            res.onSuccess { page ->
                val upd = ComicTranslationPageUpdate(request.comicKey, request.targetLang, pageIndex, page)
                _pageUpdates.tryEmit(upd)
                ComicTranslationBridge.emitPageUpdate(upd)
                refreshCacheSize()
            }
            res
        } finally {
            ownSession?.runCatching { close() }
        }
    }

    override suspend fun updateGlossary(
        comicKey: String,
        targetLang: String,
        glossary: ComicSeriesGlossary,
        sealedContainerUuid: String?,
    ): Boolean = store.updateGlossary(comicKey, targetLang, glossary, sealedContainerUuid)

    override suspend fun deleteTranslation(
        comicKey: String,
        targetLang: String?,
        sealedContainerUuid: String?,
    ): Boolean {
        if (targetLang != null) {
            scheduler.cancel(comicKey, targetLang)
        }
        val ok = store.deleteTranslation(comicKey, targetLang, sealedContainerUuid)
        refreshCacheSize()
        return ok
    }

    override suspend fun exportTranslatedCbz(
        comicKey: String,
        targetLang: String,
        sourcePath: String?,
        fileName: String,
        outputPath: String,
        fontPreset: ComicFontPreset,
        sfxMode: SfxDisplayMode,
        sealedContainerUuid: String?,
        activeSession: ComicBookSession?,
    ): Result<Long> {
        val ownSession = if (activeSession == null && !sourcePath.isNullOrBlank()) {
            comicOpener?.let { runCatching { it.open(sourcePath, fileName) }.getOrNull() }
        } else null
        val session = activeSession ?: ownSession
            ?: return Result.failure(IllegalStateException("Unable to open comic session for export"))
        return try {
            exportTranslatedComicCbz(
                session = session,
                store = store,
                comicKey = comicKey,
                targetLang = targetLang,
                outputPath = outputPath,
                fontPreset = fontPreset,
                sfxMode = sfxMode,
                sealedContainerUuid = sealedContainerUuid,
            )
        } finally {
            ownSession?.runCatching { close() }
        }
    }

    // ---- ComicTranslationController ----

    override fun setEnabled(enabled: Boolean) {
        settingsStore.setEnabled(enabled)
    }
    override fun setEngineKind(kind: ComicTranslationEngineKind) { settingsStore.setEngineKind(kind) }
    override fun setDefaultSourceLang(lang: String) { settingsStore.setDefaultSourceLang(lang) }
    override fun setDefaultTargetLang(lang: String) { settingsStore.setDefaultTargetLang(lang) }
    override fun setDefaultSfxMode(mode: SfxDisplayMode) { settingsStore.setDefaultSfxMode(mode) }
    override fun setDefaultFontPreset(preset: ComicFontPreset) { settingsStore.setDefaultFontPreset(preset) }
    override fun setLocalLlmEndpoint(endpoint: String) { settingsStore.setLocalLlmEndpoint(endpoint) }
    override fun setLocalLlmModel(model: String) { settingsStore.setLocalLlmModel(model) }
    override fun setLocalLlmVisionEnabled(enabled: Boolean) { settingsStore.setLocalLlmVisionEnabled(enabled) }
    override fun setAllowNonLoopbackLlm(allow: Boolean) { settingsStore.setAllowNonLoopbackLlm(allow) }
    override fun setAllowLlmForSealedComics(allow: Boolean) { settingsStore.setAllowLlmForSealedComics(allow) }

    override fun downloadPack(pack: ComicTranslationPackKind) {
        scope.launch(Dispatchers.IO) {
            modelManager.downloadPack(pack)
        }
    }

    override fun cancelDownload(pack: ComicTranslationPackKind) {
        modelManager.cancelDownload(pack)
    }

    override fun removePack(pack: ComicTranslationPackKind) {
        scope.launch(Dispatchers.IO) {
            modelManager.removePack(pack)
        }
    }

    override fun installBaseBundle() {
        if (!settingsStore.current.enabled) {
            settingsStore.setEnabled(true)
        }
        if (baseBundleJob?.isActive == true) return
        baseBundleJob = scope.launch(Dispatchers.IO) {
            _isBaseBundleInstalling.value = true
            try {
                downloadMissingBasePacks()
            } finally {
                _isBaseBundleInstalling.value = false
                pushSnapshot()
            }
        }
    }

    override fun cancelBaseBundle() {
        baseBundleJob?.cancel()
        baseBundleJob = null
        _isBaseBundleInstalling.value = false
        for (pack in BASE_BUNDLE_PACKS) {
            modelManager.cancelDownload(pack)
        }
        modelManager.refreshLocalStates()
        pushSnapshot()
    }

    override fun removeBaseBundle() {
        cancelBaseBundle()
        scope.launch(Dispatchers.IO) {
            for (pack in BASE_BUNDLE_PACKS) {
                modelManager.removePack(pack)
            }
            pushSnapshot()
        }
    }

    override fun installMangaPack() {
        if (!settingsStore.current.enabled) {
            settingsStore.setEnabled(true)
        }
        if (mangaBundleJob?.isActive == true) return
        mangaBundleJob = scope.launch(Dispatchers.IO) {
            val missingBase = BASE_BUNDLE_PACKS.any { !modelManager.isPackInstalled(it) }
            if (missingBase) {
                _isBaseBundleInstalling.value = true
                val baseOk = try {
                    downloadMissingBasePacks()
                } finally {
                    _isBaseBundleInstalling.value = false
                    pushSnapshot()
                }
                if (!baseOk) return@launch
            }
            if (!modelManager.isPackInstalled(ComicTranslationPackKind.OCR_CJK)) {
                modelManager.downloadPack(ComicTranslationPackKind.OCR_CJK)
            }
            pushSnapshot()
        }
    }

    override fun cancelMangaPack() {
        mangaBundleJob?.cancel()
        mangaBundleJob = null
        _isBaseBundleInstalling.value = false
        modelManager.cancelDownload(ComicTranslationPackKind.OCR_CJK)
        for (pack in BASE_BUNDLE_PACKS) {
            modelManager.cancelDownload(pack)
        }
        modelManager.refreshLocalStates()
        pushSnapshot()
    }

    override fun removeMangaPack() {
        mangaBundleJob?.cancel()
        mangaBundleJob = null
        scope.launch(Dispatchers.IO) {
            modelManager.removePack(ComicTranslationPackKind.OCR_CJK)
            pushSnapshot()
        }
    }

    override fun autoDetectLocalLlm() {
        if (autoDetectJob?.isActive == true) return
        autoDetectJob = scope.launch(Dispatchers.IO) {
            val candidates = listOf(
                "Ollama" to DEFAULT_OLLAMA_ENDPOINT,
                "LM Studio" to DEFAULT_LM_STUDIO_ENDPOINT,
            )
            for ((provider, endpoint) in candidates) {
                val models = pipeline.llmClient.probeLocalServer(endpoint, timeoutMs = 1_200L)
                if (!models.isNullOrEmpty()) {
                    _detectedProvider.value = provider
                    _detectedEndpoint.value = endpoint
                    _discoveredModels.value = models
                    _llmStatus.value = LocalLlmStatus.REACHABLE
                    _llmError.value = null
                    pushSnapshot()
                    return@launch
                }
            }
            _detectedProvider.value = null
            _detectedEndpoint.value = null
            _llmError.value = null
            pushSnapshot()
        }
    }

    override fun setUseDetectedLocalLlm(enabled: Boolean) {
        if (enabled) {
            val cfg = settingsStore.current
            val targetEndpoint = _detectedEndpoint.value ?: cfg.localLlmEndpoint
            settingsStore.setLocalLlmEndpoint(targetEndpoint)
            val models = _discoveredModels.value
            if (cfg.localLlmModel.isBlank() || (models.isNotEmpty() && cfg.localLlmModel !in models)) {
                pickBestComicTranslationModel(models)?.let { settingsStore.setLocalLlmModel(it) }
            }
            settingsStore.setEngineKind(ComicTranslationEngineKind.LOCAL_LLM)
        } else {
            settingsStore.setEngineKind(ComicTranslationEngineKind.ONNX_BUILTIN)
        }
        pushSnapshot()
    }

    private suspend fun downloadMissingBasePacks(): Boolean {
        for (pack in BASE_BUNDLE_PACKS) {
            if (modelManager.isPackInstalled(pack)) continue
            val res = try {
                modelManager.downloadPack(pack)
            } catch (ce: CancellationException) {
                throw ce
            }
            if (res.isFailure) return false
        }
        return true
    }

    private fun computeBaseBundleState(
        packs: Map<ComicTranslationPackKind, ComicTranslationPackState>,
        isInstalling: Boolean,
    ): ComicTranslationPackState {
        val totalBytes = BASE_BUNDLE_PACKS.sumOf { modelManager.packSizeBytes(it) }
        val states = BASE_BUNDLE_PACKS.map { it to (packs[it] ?: ComicTranslationPackState.NotInstalled) }
        if (states.all { it.second is ComicTranslationPackState.Installed }) {
            return ComicTranslationPackState.Installed(
                version = EMBEDDED_TRANSLATION_MODEL_MANIFEST.version,
                sizeBytes = totalBytes,
            )
        }
        val anyDownloading = states.any { it.second is ComicTranslationPackState.Downloading }
        if (isInstalling || anyDownloading) {
            val downloadedBytes = states.sumOf { (pack, st) ->
                when (st) {
                    is ComicTranslationPackState.Installed -> modelManager.packSizeBytes(pack)
                    is ComicTranslationPackState.Downloading -> st.downloadedBytes
                    else -> 0L
                }
            }
            return ComicTranslationPackState.Downloading(
                downloadedBytes = downloadedBytes.coerceAtMost(totalBytes),
                totalBytes = totalBytes,
            )
        }
        val firstError = states.mapNotNull { it.second as? ComicTranslationPackState.Error }.firstOrNull()
        if (firstError != null) return firstError
        return ComicTranslationPackState.NotInstalled
    }

    override fun testAndDiscoverLocalLlm() {
        val cfg = settingsStore.current
        _llmStatus.value = LocalLlmStatus.CHECKING
        _llmError.value = null
        scope.launch(Dispatchers.IO) {
            val res = pipeline.llmClient.discoverModels(cfg.localLlmEndpoint, cfg.allowNonLoopbackLlm)
            res.onSuccess { models ->
                _discoveredModels.value = models
                _llmStatus.value = LocalLlmStatus.REACHABLE
                if (cfg.localLlmModel.isBlank() && models.isNotEmpty()) {
                    settingsStore.setLocalLlmModel(models.first())
                }
            }.onFailure { err ->
                _llmStatus.value = LocalLlmStatus.UNREACHABLE
                _llmError.value = err.message
            }
            pushSnapshot()
        }
    }

    override fun clearCache(comicKey: String?) {
        scope.launch(Dispatchers.IO) {
            store.clearCache(comicKey)
            refreshCacheSize()
        }
    }

    override fun refreshState() {
        modelManager.refreshLocalStates()
        refreshCacheSize()
    }

    private fun refreshCacheSize() {
        scope.launch(Dispatchers.IO) {
            _cacheSize.value = store.computeCacheSizeBytes()
        }
    }

    private fun pushSnapshot() {
        val packs = modelManager.packStatesFlow.value
        val snap = ComicTranslationSettingsSnapshot(
            isDesktopEngineSupported = true,
            config = settingsStore.current,
            packs = packs,
            baseBundleState = computeBaseBundleState(packs, _isBaseBundleInstalling.value),
            activeJobs = scheduler.jobsFlow.value,
            cacheSizeBytes = _cacheSize.value,
            llmStatus = _llmStatus.value,
            detectedLocalLlmProvider = _detectedProvider.value,
            detectedLocalLlmEndpoint = _detectedEndpoint.value,
            discoveredLlmModels = _discoveredModels.value,
            llmError = _llmError.value,
            lastError = _lastError.value,
        )
        _settings.value = snap
        ComicTranslationBridge.updateSettingsSnapshot(snap)
    }
}
