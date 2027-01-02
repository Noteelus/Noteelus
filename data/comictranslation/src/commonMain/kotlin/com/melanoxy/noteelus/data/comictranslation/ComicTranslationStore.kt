package com.melanoxy.noteelus.data.comictranslation

import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.platform.decodeDeflateWire
import com.melanoxy.noteelus.core.platform.encodeDeflateWire
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64

const val COMIC_TRANSLATIONS_DIR_NAME = "comic-translations"
const val COMIC_TRANSLATIONS_SEALED_DIR_NAME = "sealed"
const val NTRAD_WIRE_MAGIC = "NTRD0001:"

private val SAFE_TRANSLATION_KEY_REGEX = Regex("^[A-Za-z0-9._-]{1,160}$")
private val SAFE_PATCH_NAME_REGEX = Regex("^[A-Za-z0-9_-]{1,80}\\.png$")
private val SAFE_CONTAINER_UUID_REGEX = Regex("^[A-Za-z0-9-]{8,80}$")

private val translationJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/**
 * Validates that [key] is a safe sidecar folder name (`fp_<24-hex>` or plain alphanumeric key),
 * rejecting filesystem paths, separators, and traversal segments.
 */
fun isValidTranslationComicKey(key: String): Boolean {
    if (key.isBlank() || key == "." || key == ".." || key.contains("..")) return false
    if ('/' in key || '\\' in key || ':' in key || '\u0000' in key) return false
    return SAFE_TRANSLATION_KEY_REGEX.matches(key)
}

fun isValidTranslationPatchName(name: String): Boolean =
    SAFE_PATCH_NAME_REGEX.matches(name)

fun isValidSealedContainerUuid(uuid: String): Boolean =
    SAFE_CONTAINER_UUID_REGEX.matches(uuid) && !uuid.contains("..")

fun pageFileName(pageIndex: Int, encrypted: Boolean): String {
    val num = pageIndex.coerceAtLeast(0).toString().padStart(4, '0')
    return if (encrypted) "p$num.json.enc" else "p$num.json"
}

fun patchFileName(patchRef: String, encrypted: Boolean): String =
    if (encrypted) "$patchRef.enc" else patchRef

/**
 * Callback interface so `:data:comictranslation` encrypts sealed container sidecars via the app's
 * unlocked `ContainerCipher` without holding container keys itself.
 */
interface SealedTranslationCipher {
    suspend fun encrypt(containerUuid: String, plaintext: ByteArray, associatedData: String): ByteArray?
    suspend fun decrypt(containerUuid: String, ciphertext: ByteArray, associatedData: String): ByteArray?
}

/**
 * Minimal platform-agnostic atomic byte store backing [ComicTranslationStore].
 * Implemented with Okio `FileSystem.SYSTEM` on Desktop/Android/iOS and in-memory on WasmJs.
 */
interface TranslationByteStore {
    suspend fun readBytes(relativePath: String): ByteArray?
    suspend fun writeBytesAtomic(relativePath: String, data: ByteArray)
    suspend fun deletePath(relativePath: String)
    suspend fun listChildren(relativeDir: String): List<String>
    suspend fun totalSizeBytes(relativeDir: String = ""): Long
}

internal expect fun createPlatformTranslationByteStore(baseDirPath: String): TranslationByteStore

@Serializable
data class NtradBundlePayload(
    val schemaVersion: Int = COMIC_TRANSLATION_SCHEMA_VERSION,
    val manifest: ComicTranslationManifest,
    val pages: List<ComicPageTranslation> = emptyList(),
    val patchesBase64: Map<String, String> = emptyMap(),
)

/**
 * Encodes a complete non-sealed comic translation (manifest + pages + Tier-2 patches) as a compact
 * DEFLATE-compressed wire string for Drive sync and portable sharing.
 */
fun encodeNtradBundle(bundle: NtradBundlePayload): String {
    val json = translationJson.encodeToString(NtradBundlePayload.serializer(), bundle)
    return NTRAD_WIRE_MAGIC + encodeDeflateWire(json)
}

fun decodeNtradBundle(raw: String, maxOutputBytes: Long = 64L * 1024L * 1024L): NtradBundlePayload? {
    if (!raw.startsWith(NTRAD_WIRE_MAGIC)) return null
    val wire = raw.substring(NTRAD_WIRE_MAGIC.length)
    val json = decodeDeflateWire(wire, maxOutputBytes) ?: return null
    return runCatching {
        translationJson.decodeFromString(NtradBundlePayload.serializer(), json)
    }.getOrNull()
}

/**
 * Merges a freshly translated page with an existing persisted page so regions manually edited by
 * the user (`userEdited = true`) are preserved unless [resetUserEdits] is explicitly requested.
 */
fun preserveUserEdits(
    existing: ComicPageTranslation?,
    fresh: ComicPageTranslation,
    resetUserEdits: Boolean = false,
): ComicPageTranslation {
    if (existing == null || resetUserEdits) return fresh
    val keptEdits = existing.regions.filter { it.userEdited }
    if (keptEdits.isEmpty()) return fresh

    val usedIds = HashSet<String>()
    val merged = fresh.regions.map { candidate ->
        val exact = keptEdits.firstOrNull { it.id == candidate.id }
            ?: keptEdits.firstOrNull { it.textBox.iou(candidate.textBox) >= 0.45f }
        if (exact != null) {
            usedIds += exact.id
            exact
        } else {
            candidate
        }
    }.toMutableList()

    // Preserve any user-created manual regions that do not overlap a freshly detected box.
    for (edit in keptEdits) {
        if (edit.id !in usedIds) {
            merged += edit
        }
    }
    return fresh.copy(regions = merged)
}

/**
 * Persistent non-destructive sidecar store under `<storagePath>/comic-translations/`.
 *
 * Non-sealed layout:
 *   `<comicKey>/<targetLang>/manifest.json`
 *   `<comicKey>/<targetLang>/pages/p0000.json`
 *   `<comicKey>/<targetLang>/patches/p0000_r01.png`
 *
 * Sealed layout (AES-256-GCM via [SealedTranslationCipher], never plaintext on disk):
 *   `sealed/<containerUuid>/<comicKey>/<targetLang>/manifest.json.enc`
 *   `sealed/<containerUuid>/<comicKey>/<targetLang>/pages/p0000.json.enc`
 *   `sealed/<containerUuid>/<targetLang>/patches/p0000_r01.png.enc`
 */
class ComicTranslationStore(
    private val byteStore: TranslationByteStore,
    var sealedCipher: SealedTranslationCipher? = null,
) {
    private val mutex = Mutex()

    // In-memory LRU-like cache for decrypted sealed pages/patches; cleared immediately on lock.
    private val sealedPageCache = LinkedHashMap<String, ComicPageTranslation>()
    private val sealedPatchCache = LinkedHashMap<String, ByteArray>()

    constructor(storageRootPath: String, sealedCipher: SealedTranslationCipher? = null) : this(
        byteStore = createPlatformTranslationByteStore(
            storageRootPath.trimEnd('/', '\\') + "/" + COMIC_TRANSLATIONS_DIR_NAME,
        ),
        sealedCipher = sealedCipher,
    )

    fun purgeSealedMemoryCache(containerUuid: String? = null) {
        if (containerUuid == null) {
            sealedPageCache.clear()
            sealedPatchCache.clear()
        } else {
            val prefix = "$containerUuid|"
            sealedPageCache.keys.removeAll { it.startsWith(prefix) }
            sealedPatchCache.keys.removeAll { it.startsWith(prefix) }
        }
    }

    suspend fun listLanguages(
        comicKey: String,
        sealedContainerUuid: String? = null,
    ): List<String> = withContext(IoDispatcher) {
        if (!isValidTranslationComicKey(comicKey)) return@withContext emptyList()
        val dir = comicDir(comicKey, sealedContainerUuid) ?: return@withContext emptyList()
        byteStore.listChildren(dir).filter(::isValidTranslationLangCode).sorted()
    }

    suspend fun listAllTranslatedComicKeys(): List<String> = withContext(IoDispatcher) {
        byteStore.listChildren("")
            .filter { it != COMIC_TRANSLATIONS_SEALED_DIR_NAME && isValidTranslationComicKey(it) }
            .sorted()
    }

    suspend fun readManifest(
        comicKey: String,
        targetLang: String,
        sealedContainerUuid: String? = null,
    ): ComicTranslationManifest? = withContext(IoDispatcher) {
        val lang = normalizeTranslationLangCode(targetLang)
        if (!isValidTranslationComicKey(comicKey) || !isValidTranslationLangCode(lang)) return@withContext null
        val base = langDir(comicKey, lang, sealedContainerUuid) ?: return@withContext null
        val encrypted = sealedContainerUuid != null
        val relPath = "$base/" + if (encrypted) "manifest.json.enc" else "manifest.json"
        val raw = byteStore.readBytes(relPath) ?: return@withContext null
        val plain = if (encrypted) {
            val cipher = sealedCipher ?: return@withContext null
            cipher.decrypt(sealedContainerUuid, raw, aad(sealedContainerUuid, comicKey, lang, "manifest")) ?: return@withContext null
        } else {
            raw
        }
        runCatching {
            translationJson.decodeFromString(ComicTranslationManifest.serializer(), plain.decodeToString())
        }.getOrNull()
    }

    suspend fun writeManifest(
        manifest: ComicTranslationManifest,
        sealedContainerUuid: String? = null,
    ): Boolean = withContext(IoDispatcher) {
        val lang = normalizeTranslationLangCode(manifest.targetLang)
        if (!isValidTranslationComicKey(manifest.comicKey) || !isValidTranslationLangCode(lang)) return@withContext false
        val base = langDir(manifest.comicKey, lang, sealedContainerUuid) ?: return@withContext false
        val normalized = manifest.copy(
            targetLang = lang,
            completedPages = manifest.completedPages.distinct().sorted(),
        )
        val plain = translationJson.encodeToString(ComicTranslationManifest.serializer(), normalized).encodeToByteArray()
        val encrypted = sealedContainerUuid != null
        val bytesToWrite = if (encrypted) {
            val cipher = sealedCipher ?: return@withContext false
            cipher.encrypt(sealedContainerUuid, plain, aad(sealedContainerUuid, manifest.comicKey, lang, "manifest")) ?: return@withContext false
        } else {
            plain
        }
        val relPath = "$base/" + if (encrypted) "manifest.json.enc" else "manifest.json"
        byteStore.writeBytesAtomic(relPath, bytesToWrite)
        true
    }

    suspend fun readPage(
        comicKey: String,
        targetLang: String,
        pageIndex: Int,
        sealedContainerUuid: String? = null,
    ): ComicPageTranslation? = withContext(IoDispatcher) {
        val lang = normalizeTranslationLangCode(targetLang)
        if (!isValidTranslationComicKey(comicKey) || !isValidTranslationLangCode(lang) || pageIndex < 0) {
            return@withContext null
        }
        val encrypted = sealedContainerUuid != null
        if (encrypted) {
            val cacheKey = sealedCacheKey(sealedContainerUuid, comicKey, lang, "p$pageIndex")
            mutex.withLock { sealedPageCache[cacheKey] }?.let { return@withContext it }
        }
        val base = langDir(comicKey, lang, sealedContainerUuid) ?: return@withContext null
        val relPath = "$base/pages/${pageFileName(pageIndex, encrypted)}"
        val raw = byteStore.readBytes(relPath) ?: return@withContext null
        val plain = if (encrypted) {
            val cipher = sealedCipher ?: return@withContext null
            cipher.decrypt(sealedContainerUuid, raw, aad(sealedContainerUuid, comicKey, lang, "page:$pageIndex"))
                ?: return@withContext null
        } else {
            raw
        }
        val decoded = runCatching {
            translationJson.decodeFromString(ComicPageTranslation.serializer(), plain.decodeToString())
        }.getOrNull() ?: return@withContext null
        if (encrypted) {
            val cacheKey = sealedCacheKey(sealedContainerUuid, comicKey, lang, "p$pageIndex")
            mutex.withLock {
                putBounded(sealedPageCache, cacheKey, decoded, MAX_SEALED_PAGE_CACHE)
            }
        }
        decoded
    }

    suspend fun writePage(
        comicKey: String,
        targetLang: String,
        page: ComicPageTranslation,
        sourceLang: String = "auto",
        engine: ComicTranslationEngineKind = ComicTranslationEngineKind.ONNX_BUILTIN,
        modelId: String = "",
        pageCount: Int = 0,
        sealedContainerUuid: String? = null,
        resetUserEdits: Boolean = false,
        nowMillis: Long = page.updatedAtMillis,
    ): ComicPageTranslation? = withContext(IoDispatcher) {
        val lang = normalizeTranslationLangCode(targetLang)
        if (!isValidTranslationComicKey(comicKey) || !isValidTranslationLangCode(lang) || page.pageIndex < 0) {
            return@withContext null
        }
        mutex.withLock {
            val base = langDir(comicKey, lang, sealedContainerUuid) ?: return@withContext null
            val encrypted = sealedContainerUuid != null
            val existing = if (!resetUserEdits) {
                readPageUnlocked(base, comicKey, lang, page.pageIndex, sealedContainerUuid)
            } else {
                null
            }
            val merged = preserveUserEdits(existing, page.copy(updatedAtMillis = nowMillis), resetUserEdits)
            val plain = translationJson.encodeToString(ComicPageTranslation.serializer(), merged).encodeToByteArray()
            val bytesToWrite = if (encrypted) {
                val cipher = sealedCipher ?: return@withContext null
                cipher.encrypt(sealedContainerUuid, plain, aad(sealedContainerUuid, comicKey, lang, "page:${page.pageIndex}"))
                    ?: return@withContext null
            } else {
                plain
            }
            byteStore.writeBytesAtomic("$base/pages/${pageFileName(page.pageIndex, encrypted)}", bytesToWrite)
            if (encrypted) {
                putBounded(sealedPageCache, sealedCacheKey(sealedContainerUuid, comicKey, lang, "p${page.pageIndex}"), merged, MAX_SEALED_PAGE_CACHE)
            }

            // Update manifest atomically so completedPages always stays consistent.
            val prevManifest = readManifestUnlocked(base, comicKey, lang, sealedContainerUuid)
            val nextManifest = if (prevManifest != null) {
                prevManifest.copy(
                    sourceLang = if (sourceLang != "auto") sourceLang else prevManifest.sourceLang,
                    engine = engine,
                    modelId = modelId.ifBlank { prevManifest.modelId },
                    pageCount = maxOf(prevManifest.pageCount, pageCount, page.pageIndex + 1),
                    completedPages = (prevManifest.completedPages + page.pageIndex).distinct().sorted(),
                    updatedAtMillis = nowMillis,
                )
            } else {
                ComicTranslationManifest(
                    comicKey = comicKey,
                    sourceLang = sourceLang,
                    targetLang = lang,
                    engine = engine,
                    modelId = modelId,
                    pageCount = maxOf(pageCount, page.pageIndex + 1),
                    completedPages = listOf(page.pageIndex),
                    updatedAtMillis = nowMillis,
                )
            }
            val manPlain = translationJson.encodeToString(ComicTranslationManifest.serializer(), nextManifest).encodeToByteArray()
            val manBytes = if (encrypted) {
                val cipher = sealedCipher ?: return@withContext null
                cipher.encrypt(sealedContainerUuid, manPlain, aad(sealedContainerUuid, comicKey, lang, "manifest"))
                    ?: return@withContext null
            } else {
                manPlain
            }
            byteStore.writeBytesAtomic("$base/" + if (encrypted) "manifest.json.enc" else "manifest.json", manBytes)
            merged
        }
    }

    suspend fun writePatch(
        comicKey: String,
        targetLang: String,
        patchRef: String,
        pngBytes: ByteArray,
        sealedContainerUuid: String? = null,
    ): Boolean = withContext(IoDispatcher) {
        val lang = normalizeTranslationLangCode(targetLang)
        if (!isValidTranslationComicKey(comicKey) || !isValidTranslationLangCode(lang) || !isValidTranslationPatchName(patchRef)) {
            return@withContext false
        }
        val base = langDir(comicKey, lang, sealedContainerUuid) ?: return@withContext false
        val encrypted = sealedContainerUuid != null
        val bytesToWrite = if (encrypted) {
            val cipher = sealedCipher ?: return@withContext false
            cipher.encrypt(sealedContainerUuid, pngBytes, aad(sealedContainerUuid, comicKey, lang, "patch:$patchRef"))
                ?: return@withContext false
        } else {
            pngBytes
        }
        byteStore.writeBytesAtomic("$base/patches/${patchFileName(patchRef, encrypted)}", bytesToWrite)
        if (encrypted) {
            mutex.withLock {
                putBounded(sealedPatchCache, sealedCacheKey(sealedContainerUuid, comicKey, lang, "patch:$patchRef"), pngBytes, MAX_SEALED_PATCH_CACHE)
            }
        }
        true
    }

    suspend fun readPatch(
        comicKey: String,
        targetLang: String,
        patchRef: String,
        sealedContainerUuid: String? = null,
    ): ByteArray? = withContext(IoDispatcher) {
        val lang = normalizeTranslationLangCode(targetLang)
        if (!isValidTranslationComicKey(comicKey) || !isValidTranslationLangCode(lang) || !isValidTranslationPatchName(patchRef)) {
            return@withContext null
        }
        val encrypted = sealedContainerUuid != null
        if (encrypted) {
            val cacheKey = sealedCacheKey(sealedContainerUuid, comicKey, lang, "patch:$patchRef")
            mutex.withLock { sealedPatchCache[cacheKey] }?.let { return@withContext it }
        }
        val base = langDir(comicKey, lang, sealedContainerUuid) ?: return@withContext null
        val raw = byteStore.readBytes("$base/patches/${patchFileName(patchRef, encrypted)}") ?: return@withContext null
        val plain = if (encrypted) {
            val cipher = sealedCipher ?: return@withContext null
            cipher.decrypt(sealedContainerUuid, raw, aad(sealedContainerUuid, comicKey, lang, "patch:$patchRef"))
                ?: return@withContext null
        } else {
            raw
        }
        if (encrypted) {
            val cacheKey = sealedCacheKey(sealedContainerUuid, comicKey, lang, "patch:$patchRef")
            mutex.withLock {
                putBounded(sealedPatchCache, cacheKey, plain, MAX_SEALED_PATCH_CACHE)
            }
        }
        plain
    }

    suspend fun readRawManifestJson(comicKey: String, targetLang: String): ByteArray? = withContext(IoDispatcher) {
        val lang = normalizeTranslationLangCode(targetLang)
        if (!isValidTranslationComicKey(comicKey) || !isValidTranslationLangCode(lang)) return@withContext null
        byteStore.readBytes("$comicKey/$lang/manifest.json")
    }

    suspend fun readRawPageJson(comicKey: String, targetLang: String, pageIndex: Int): ByteArray? = withContext(IoDispatcher) {
        val lang = normalizeTranslationLangCode(targetLang)
        if (!isValidTranslationComicKey(comicKey) || !isValidTranslationLangCode(lang) || pageIndex < 0) return@withContext null
        byteStore.readBytes("$comicKey/$lang/pages/${pageFileName(pageIndex, encrypted = false)}")
    }

    suspend fun exportNtradBundle(comicKey: String, targetLang: String): String? = withContext(IoDispatcher) {
        val lang = normalizeTranslationLangCode(targetLang)
        val manifest = readManifest(comicKey, lang, sealedContainerUuid = null) ?: return@withContext null
        val pages = ArrayList<ComicPageTranslation>()
        val patches = LinkedHashMap<String, String>()
        for (pageIdx in manifest.completedPages) {
            val page = readPage(comicKey, lang, pageIdx, sealedContainerUuid = null) ?: continue
            pages += page
            for (region in page.regions) {
                val ref = region.patchRef ?: continue
                if (ref !in patches && isValidTranslationPatchName(ref)) {
                    readPatch(comicKey, lang, ref, sealedContainerUuid = null)?.let { bytes ->
                        patches[ref] = Base64.encode(bytes)
                    }
                }
            }
        }
        encodeNtradBundle(NtradBundlePayload(manifest = manifest, pages = pages, patchesBase64 = patches))
    }

    suspend fun importNtradBundle(raw: String): Boolean = withContext(IoDispatcher) {
        val bundle = decodeNtradBundle(raw) ?: return@withContext false
        val manifest = bundle.manifest
        val lang = normalizeTranslationLangCode(manifest.targetLang)
        if (!isValidTranslationComicKey(manifest.comicKey) || !isValidTranslationLangCode(lang)) return@withContext false
        for ((ref, b64) in bundle.patchesBase64) {
            if (!isValidTranslationPatchName(ref)) continue
            val bytes = runCatching { Base64.decode(b64) }.getOrNull() ?: continue
            writePatch(manifest.comicKey, lang, ref, bytes, sealedContainerUuid = null)
        }
        for (page in bundle.pages) {
            writePage(
                comicKey = manifest.comicKey,
                targetLang = lang,
                page = page,
                sourceLang = manifest.sourceLang,
                engine = manifest.engine,
                modelId = manifest.modelId,
                pageCount = manifest.pageCount,
                sealedContainerUuid = null,
            )
        }
        writeManifest(manifest, sealedContainerUuid = null)
        true
    }

    suspend fun updateGlossary(
        comicKey: String,
        targetLang: String,
        glossary: ComicSeriesGlossary,
        sealedContainerUuid: String? = null,
    ): Boolean = withContext(IoDispatcher) {
        val existing = readManifest(comicKey, targetLang, sealedContainerUuid)
            ?: ComicTranslationManifest(
                comicKey = comicKey,
                sourceLang = "auto",
                targetLang = normalizeTranslationLangCode(targetLang),
                engine = ComicTranslationEngineKind.ONNX_BUILTIN,
                modelId = "",
                pageCount = 0,
            )
        writeManifest(existing.copy(glossary = glossary), sealedContainerUuid)
    }

    suspend fun computeCacheSizeBytes(): Long = withContext(IoDispatcher) {
        byteStore.totalSizeBytes("")
    }

    suspend fun deleteTranslation(
        comicKey: String,
        targetLang: String? = null,
        sealedContainerUuid: String? = null,
    ): Boolean = withContext(IoDispatcher) {
        if (!isValidTranslationComicKey(comicKey)) return@withContext false
        val path = if (targetLang != null) {
            val lang = normalizeTranslationLangCode(targetLang)
            langDir(comicKey, lang, sealedContainerUuid) ?: return@withContext false
        } else {
            comicDir(comicKey, sealedContainerUuid) ?: return@withContext false
        }
        mutex.withLock {
            byteStore.deletePath(path)
            if (sealedContainerUuid != null) {
                val prefix = if (targetLang != null) {
                    "$sealedContainerUuid|$comicKey|${normalizeTranslationLangCode(targetLang)}|"
                } else {
                    "$sealedContainerUuid|$comicKey|"
                }
                sealedPageCache.keys.removeAll { it.startsWith(prefix) }
                sealedPatchCache.keys.removeAll { it.startsWith(prefix) }
            }
            true
        }
    }

    suspend fun clearCache(comicKey: String? = null, targetLang: String? = null) = withContext(IoDispatcher) {
        mutex.withLock {
            when {
                comicKey == null -> {
                    byteStore.deletePath("")
                    sealedPageCache.clear()
                    sealedPatchCache.clear()
                }
                isValidTranslationComicKey(comicKey) && targetLang != null -> {
                    val lang = normalizeTranslationLangCode(targetLang)
                    if (isValidTranslationLangCode(lang)) {
                        byteStore.deletePath("$comicKey/$lang")
                    }
                }
                isValidTranslationComicKey(comicKey) -> {
                    byteStore.deletePath(comicKey)
                }
            }
        }
    }

    private suspend fun readManifestUnlocked(
        base: String,
        comicKey: String,
        lang: String,
        sealedContainerUuid: String?,
    ): ComicTranslationManifest? {
        val encrypted = sealedContainerUuid != null
        val raw = byteStore.readBytes("$base/" + if (encrypted) "manifest.json.enc" else "manifest.json") ?: return null
        val plain = if (encrypted) {
            sealedCipher?.decrypt(sealedContainerUuid, raw, aad(sealedContainerUuid, comicKey, lang, "manifest")) ?: return null
        } else {
            raw
        }
        return runCatching {
            translationJson.decodeFromString(ComicTranslationManifest.serializer(), plain.decodeToString())
        }.getOrNull()
    }

    private suspend fun readPageUnlocked(
        base: String,
        comicKey: String,
        lang: String,
        pageIndex: Int,
        sealedContainerUuid: String?,
    ): ComicPageTranslation? {
        val encrypted = sealedContainerUuid != null
        val raw = byteStore.readBytes("$base/pages/${pageFileName(pageIndex, encrypted)}") ?: return null
        val plain = if (encrypted) {
            sealedCipher?.decrypt(sealedContainerUuid, raw, aad(sealedContainerUuid, comicKey, lang, "page:$pageIndex")) ?: return null
        } else {
            raw
        }
        return runCatching {
            translationJson.decodeFromString(ComicPageTranslation.serializer(), plain.decodeToString())
        }.getOrNull()
    }

    private fun comicDir(comicKey: String, sealedContainerUuid: String?): String? {
        if (!isValidTranslationComicKey(comicKey)) return null
        return if (sealedContainerUuid == null) {
            comicKey
        } else {
            if (!isValidSealedContainerUuid(sealedContainerUuid)) return null
            "$COMIC_TRANSLATIONS_SEALED_DIR_NAME/$sealedContainerUuid/$comicKey"
        }
    }

    private fun langDir(comicKey: String, lang: String, sealedContainerUuid: String?): String? {
        val cDir = comicDir(comicKey, sealedContainerUuid) ?: return null
        if (!isValidTranslationLangCode(lang)) return null
        return "$cDir/$lang"
    }

    private fun aad(containerUuid: String, comicKey: String, lang: String, entry: String): String =
        "comic-tr:$containerUuid:$comicKey:$lang:$entry"

    private fun sealedCacheKey(containerUuid: String, comicKey: String, lang: String, entry: String): String =
        "$containerUuid|$comicKey|$lang|$entry"

    private fun <V> putBounded(map: LinkedHashMap<String, V>, key: String, value: V, maxEntries: Int) {
        map.remove(key)
        map[key] = value
        while (map.size > maxEntries) {
            val first = map.entries.firstOrNull()?.key ?: break
            map.remove(first)
        }
    }

    private companion object {
        const val MAX_SEALED_PAGE_CACHE = 48
        const val MAX_SEALED_PATCH_CACHE = 96
    }
}

class InMemoryTranslationByteStore : TranslationByteStore {
    private val files = LinkedHashMap<String, ByteArray>()

    private fun norm(path: String): String = path.trim('/').replace('\\', '/')

    override suspend fun readBytes(relativePath: String): ByteArray? =
        files[norm(relativePath)]?.copyOf()

    override suspend fun writeBytesAtomic(relativePath: String, data: ByteArray) {
        files[norm(relativePath)] = data.copyOf()
    }

    override suspend fun deletePath(relativePath: String) {
        val target = norm(relativePath)
        if (target.isEmpty()) {
            files.clear()
            return
        }
        val prefix = "$target/"
        files.keys.removeAll { it == target || it.startsWith(prefix) }
    }

    override suspend fun listChildren(relativeDir: String): List<String> {
        val dir = norm(relativeDir)
        val prefix = if (dir.isEmpty()) "" else "$dir/"
        val children = LinkedHashSet<String>()
        for (key in files.keys) {
            if (!key.startsWith(prefix)) continue
            val rest = key.removePrefix(prefix)
            val seg = rest.substringBefore('/')
            if (seg.isNotEmpty()) children += seg
        }
        return children.toList()
    }

    override suspend fun totalSizeBytes(relativeDir: String): Long {
        val dir = norm(relativeDir)
        if (dir.isEmpty()) return files.values.sumOf { it.size.toLong() }
        val prefix = "$dir/"
        return files.entries
            .filter { it.key == dir || it.key.startsWith(prefix) }
            .sumOf { it.value.size.toLong() }
    }
}
