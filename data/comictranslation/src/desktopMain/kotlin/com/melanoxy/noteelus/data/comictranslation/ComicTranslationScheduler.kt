package com.melanoxy.noteelus.data.comictranslation

import com.melanoxy.noteelus.core.platform.ComicBookOpener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages background comic volume translation jobs using each job's OWN dedicated
 * `ComicBookSession` (never borrowing the reader UI's session which closes when exiting the reader).
 * Supports interactive page preemption, pause/resume, cancel, and rolling 2-page dialogue context.
 */
class ComicTranslationScheduler(
    private val opener: ComicBookOpener?,
    private val pipeline: DesktopComicTranslationPipeline,
    private val store: ComicTranslationStore,
    private val scope: CoroutineScope,
    private val onPageReady: (ComicTranslationPageUpdate) -> Unit,
) : AutoCloseable {

    private class ActiveJob(
        val key: String,
        val request: ComicTranslationRequest,
        val pending: ArrayDeque<Int>,
        var paused: Boolean = false,
        var job: Job? = null,
    )

    private val active = ConcurrentHashMap<String, ActiveJob>()
    private val _jobsFlow = MutableStateFlow<Map<String, ComicTranslationJobState>>(emptyMap())
    val jobsFlow: StateFlow<Map<String, ComicTranslationJobState>> = _jobsFlow.asStateFlow()

    private fun jobKey(comicKey: String, targetLang: String): String =
        "$comicKey::${normalizeTranslationLangCode(targetLang)}"

    fun enqueue(request: ComicTranslationRequest) {
        val lang = normalizeTranslationLangCode(request.targetLang).takeIf { it != "auto" } ?: "fr"
        val key = jobKey(request.comicKey, lang)
        val existing = active[key]
        if (existing != null) {
            synchronized(existing.pending) {
                for (p in request.pageIndices) {
                    if (p !in existing.pending) existing.pending.addLast(p)
                }
            }
            existing.paused = false
            updateSnapshot(key, existing.request, doneDelta = 0, total = maxOf(request.pageCount, existing.pending.size), currentPage = existing.pending.firstOrNull() ?: 0, running = true, paused = false, error = null)
            return
        }

        val queue = ArrayDeque(request.pageIndices.distinct())
        val entry = ActiveJob(key, request.copy(targetLang = lang), queue)
        active[key] = entry
        entry.job = scope.launch(Dispatchers.IO) {
            runJob(entry)
        }
    }

    fun prioritizePage(comicKey: String, targetLang: String, pageIndex: Int) {
        val key = jobKey(comicKey, targetLang)
        val entry = active[key] ?: return
        synchronized(entry.pending) {
            entry.pending.remove(pageIndex + 1)
            entry.pending.remove(pageIndex)
            if (pageIndex + 1 in 0 until entry.request.pageCount) {
                entry.pending.addFirst(pageIndex + 1)
            }
            if (pageIndex >= 0) {
                entry.pending.addFirst(pageIndex)
            }
        }
    }

    fun pause(comicKey: String, targetLang: String) {
        val key = jobKey(comicKey, targetLang)
        val entry = active[key] ?: return
        entry.paused = true
        _jobsFlow.value[key]?.let { st ->
            _jobsFlow.value = _jobsFlow.value + (key to st.copy(isPaused = true))
        }
    }

    fun resume(comicKey: String, targetLang: String) {
        val key = jobKey(comicKey, targetLang)
        val entry = active[key] ?: return
        entry.paused = false
        _jobsFlow.value[key]?.let { st ->
            _jobsFlow.value = _jobsFlow.value + (key to st.copy(isPaused = false))
        }
    }

    fun cancel(comicKey: String, targetLang: String) {
        val key = jobKey(comicKey, targetLang)
        val entry = active.remove(key) ?: return
        entry.job?.cancel()
        _jobsFlow.value = _jobsFlow.value - key
    }

    private suspend fun runJob(entry: ActiveJob) {
        val req = entry.request
        val sourcePath = req.sourcePath
        val openOpener = opener
        if (openOpener == null || sourcePath.isNullOrBlank()) {
            updateSnapshot(entry.key, req, 0, req.pageCount, 0, running = false, paused = false, error = "Source file unavailable for background job")
            active.remove(entry.key)
            return
        }
        val session = runCatching { openOpener.open(sourcePath, req.fileName.ifBlank { sourcePath.substringAfterLast('/') }) }.getOrNull()
        if (session == null) {
            updateSnapshot(entry.key, req, 0, req.pageCount, 0, running = false, paused = false, error = "Failed to open comic archive")
            active.remove(entry.key)
            return
        }
        try {
            val total = maxOf(req.pageCount, session.pageCount)
            val prevManifest = store.readManifest(req.comicKey, req.targetLang, req.sealedContainerUuid)
            val completedSet = prevManifest?.completedPages?.toMutableSet() ?: mutableSetOf()
            val rollingContext = ArrayDeque<String>()

            while (true) {
                while (entry.paused) {
                    delay(250L)
                }
                val nextPage = synchronized(entry.pending) { entry.pending.removeFirstOrNull() } ?: break
                if (nextPage in completedSet && !req.resetUserEdits) continue
                updateSnapshot(entry.key, req, completedSet.size, total, nextPage, running = true, paused = false, error = null)

                val result = pipeline.translatePage(
                    session = session,
                    request = req.copy(pageCount = total),
                    pageIndex = nextPage,
                    previousPagesContext = rollingContext.toList(),
                )
                val page = result.getOrElse { err ->
                    if (err is CancellationException) throw err
                    updateSnapshot(entry.key, req, completedSet.size, total, nextPage, running = false, paused = false, error = err.message)
                    active.remove(entry.key)
                    return
                }
                completedSet += nextPage
                val summary = page.regions
                    .filter { it.kind != RegionKind.SFX_DRAWN }
                    .joinToString(" | ") { "${it.sourceText} -> ${it.translatedText}" }
                    .take(600)
                if (summary.isNotBlank()) {
                    rollingContext.addLast(summary)
                    while (rollingContext.size > 2) rollingContext.removeFirst()
                }
                onPageReady(ComicTranslationPageUpdate(req.comicKey, req.targetLang, nextPage, page))
                updateSnapshot(entry.key, req, completedSet.size, total, nextPage, running = true, paused = false, error = null)
            }
            updateSnapshot(entry.key, req, completedSet.size, total, total, running = false, paused = false, error = null)
        } finally {
            runCatching { session.close() }
            active.remove(entry.key)
        }
    }

    private fun updateSnapshot(
        key: String,
        req: ComicTranslationRequest,
        doneDelta: Int,
        total: Int,
        currentPage: Int,
        running: Boolean,
        paused: Boolean,
        error: String?,
    ) {
        val st = ComicTranslationJobState(
            comicKey = req.comicKey,
            targetLang = req.targetLang,
            completedPages = doneDelta,
            totalPages = total,
            currentPage = currentPage,
            isRunning = running,
            isPaused = paused,
            errorMessage = error,
        )
        _jobsFlow.value = _jobsFlow.value + (key to st)
    }

    override fun close() {
        for (entry in active.values) {
            entry.job?.cancel()
        }
        active.clear()
        _jobsFlow.value = emptyMap()
    }
}
