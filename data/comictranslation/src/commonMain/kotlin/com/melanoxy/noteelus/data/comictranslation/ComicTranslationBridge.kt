package com.melanoxy.noteelus.data.comictranslation

import com.melanoxy.noteelus.core.platform.ComicBookSession
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.concurrent.Volatile

data class ComicTranslationRequest(
    val comicKey: String,
    val sourcePath: String? = null,
    val fileName: String = "",
    val sealedContainerUuid: String? = null,
    val sourceLang: String = "auto",
    val targetLang: String = "fr",
    val readingOrder: ComicTranslationReadingOrder = ComicTranslationReadingOrder.LTR,
    val pageIndices: List<Int> = emptyList(),
    val pageCount: Int = 0,
    val resetUserEdits: Boolean = false,
)

interface ComicTranslationService {
    val settingsFlow: StateFlow<ComicTranslationSettingsSnapshot>
    val jobsFlow: StateFlow<Map<String, ComicTranslationJobState>>
    val pageUpdatesFlow: SharedFlow<ComicTranslationPageUpdate>

    suspend fun getManifest(
        comicKey: String,
        targetLang: String,
        sealedContainerUuid: String? = null,
    ): ComicTranslationManifest? = null

    suspend fun getTranslatedLanguages(
        comicKey: String,
        sealedContainerUuid: String? = null,
    ): List<String> = emptyList()

    suspend fun getAllTranslatedComicKeys(): List<String> = emptyList()

    suspend fun getPage(
        comicKey: String,
        targetLang: String,
        pageIndex: Int,
        sealedContainerUuid: String? = null,
    ): ComicPageTranslation? = null

    suspend fun getPatchBytes(
        comicKey: String,
        targetLang: String,
        patchRef: String,
        sealedContainerUuid: String? = null,
    ): ByteArray? = null

    /**
     * Translates a single page immediately (optionally reusing [activeSession] so an already-open
     * archive does not have to be reopened). Persists results atomically and emits [pageUpdatesFlow].
     */
    suspend fun translatePageNow(
        request: ComicTranslationRequest,
        pageIndex: Int,
        activeSession: ComicBookSession? = null,
    ): Result<ComicPageTranslation> = Result.failure(UnsupportedOperationException("Desktop engine required"))

    /**
     * Starts or updates a background post-processing job (opens its own dedicated session).
     */
    fun enqueuePages(request: ComicTranslationRequest) {}

    /**
     * Moves [pageIndex] (and the following page) to the head of an active background job.
     */
    fun prioritizePage(comicKey: String, targetLang: String, pageIndex: Int) {}

    fun pauseJob(comicKey: String, targetLang: String) {}
    fun resumeJob(comicKey: String, targetLang: String) {}
    fun cancelJob(comicKey: String, targetLang: String) {}

    suspend fun saveEditedPage(
        comicKey: String,
        targetLang: String,
        page: ComicPageTranslation,
        sealedContainerUuid: String? = null,
    ): Boolean = false

    /**
     * Runs targeted Tier-2 LaMa crop inpainting on a single region (e.g. converting an SFX_DRAWN
     * into an inpainted translated region) and persists the updated page + patch.
     */
    suspend fun forceInpaintRegion(
        request: ComicTranslationRequest,
        pageIndex: Int,
        regionId: String,
        activeSession: ComicBookSession? = null,
    ): Result<ComicPageTranslation> = Result.failure(UnsupportedOperationException("Desktop engine required"))

    suspend fun updateGlossary(
        comicKey: String,
        targetLang: String,
        glossary: ComicSeriesGlossary,
        sealedContainerUuid: String? = null,
    ): Boolean = false

    suspend fun deleteTranslation(
        comicKey: String,
        targetLang: String?,
        sealedContainerUuid: String? = null,
    ): Boolean = false

    suspend fun exportTranslatedCbz(
        comicKey: String,
        targetLang: String,
        sourcePath: String?,
        fileName: String,
        outputPath: String,
        fontPreset: ComicFontPreset,
        sfxMode: SfxDisplayMode,
        sealedContainerUuid: String? = null,
        activeSession: ComicBookSession? = null,
    ): Result<Long> = Result.failure(UnsupportedOperationException("Desktop export required"))
}

interface ComicTranslationController {
    fun setEnabled(enabled: Boolean)
    fun setEngineKind(kind: ComicTranslationEngineKind)
    fun setDefaultSourceLang(lang: String)
    fun setDefaultTargetLang(lang: String)
    fun setDefaultSfxMode(mode: SfxDisplayMode)
    fun setDefaultFontPreset(preset: ComicFontPreset)
    fun setLocalLlmEndpoint(endpoint: String)
    fun setLocalLlmModel(model: String)
    fun setLocalLlmVisionEnabled(enabled: Boolean)
    fun setAllowNonLoopbackLlm(allow: Boolean)
    fun setAllowLlmForSealedComics(allow: Boolean)
    fun downloadPack(pack: ComicTranslationPackKind)
    fun cancelDownload(pack: ComicTranslationPackKind)
    fun removePack(pack: ComicTranslationPackKind)
    fun installBaseBundle() {}
    fun cancelBaseBundle() {}
    fun removeBaseBundle() {}
    fun installMangaPack() { downloadPack(ComicTranslationPackKind.OCR_CJK) }
    fun cancelMangaPack() { cancelDownload(ComicTranslationPackKind.OCR_CJK) }
    fun removeMangaPack() { removePack(ComicTranslationPackKind.OCR_CJK) }
    fun autoDetectLocalLlm() {}
    fun setUseDetectedLocalLlm(enabled: Boolean) {}
    fun testAndDiscoverLocalLlm()
    fun clearCache(comicKey: String? = null)
    fun refreshState()
}

object NoOpComicTranslationService : ComicTranslationService {
    private val emptySettings = MutableStateFlow(ComicTranslationSettingsSnapshot())
    private val emptyJobs = MutableStateFlow<Map<String, ComicTranslationJobState>>(emptyMap())
    private val emptyUpdates = MutableSharedFlow<ComicTranslationPageUpdate>(extraBufferCapacity = 1)
    override val settingsFlow: StateFlow<ComicTranslationSettingsSnapshot> = emptySettings.asStateFlow()
    override val jobsFlow: StateFlow<Map<String, ComicTranslationJobState>> = emptyJobs.asStateFlow()
    override val pageUpdatesFlow: SharedFlow<ComicTranslationPageUpdate> = emptyUpdates.asSharedFlow()
}

/**
 * KMP singleton bridge allowing `:feature:comic` and `:feature:settings` to consume translation
 * services without depending on Desktop ONNX Runtime or Ktor client implementations.
 */
object ComicTranslationBridge {
    private val _settings = MutableStateFlow(ComicTranslationSettingsSnapshot())
    val settingsFlow: StateFlow<ComicTranslationSettingsSnapshot> = _settings.asStateFlow()

    private val _jobs = MutableStateFlow<Map<String, ComicTranslationJobState>>(emptyMap())
    val jobsFlow: StateFlow<Map<String, ComicTranslationJobState>> = _jobs.asStateFlow()

    private val _pageUpdates = MutableSharedFlow<ComicTranslationPageUpdate>(extraBufferCapacity = 32)
    val pageUpdatesFlow: SharedFlow<ComicTranslationPageUpdate> = _pageUpdates.asSharedFlow()

    @Volatile
    var service: ComicTranslationService = NoOpComicTranslationService
        private set

    @Volatile
    var controller: ComicTranslationController? = null
        private set

    /**
     * Optional fallback read-only store attached on mobile/web platforms so LAN/Drive-synced
     * translations can be rendered without any Desktop ML engine.
     */
    @Volatile
    var readOnlyStore: ComicTranslationStore? = null

    fun attach(
        service: ComicTranslationService,
        controller: ComicTranslationController?,
        initialSettings: ComicTranslationSettingsSnapshot = service.settingsFlow.value,
    ) {
        this.service = service
        this.controller = controller
        _settings.value = initialSettings
        _jobs.value = service.jobsFlow.value
    }

    fun updateSettingsSnapshot(snapshot: ComicTranslationSettingsSnapshot) {
        _settings.value = snapshot
    }

    fun updateJobs(jobs: Map<String, ComicTranslationJobState>) {
        _jobs.value = jobs
    }

    fun emitPageUpdate(update: ComicTranslationPageUpdate) {
        _pageUpdates.tryEmit(update)
    }

    fun detach() {
        service = NoOpComicTranslationService
        controller = null
        _settings.value = ComicTranslationSettingsSnapshot()
        _jobs.value = emptyMap()
    }
}
