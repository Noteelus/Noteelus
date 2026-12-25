package com.melanoxy.noteelus.core.platform

import kotlinx.coroutines.suspendCancellableCoroutine
import okio.Path.Companion.toPath
import kotlin.coroutines.resume
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js

private const val MAX_WEB_COMIC_PAGE_BYTES = 64 * 1024 * 1024 // 64 MiB per image cap
private const val MAX_WEB_COMIC_INFO_BYTES = 2 * 1024 * 1024 // 2 MiB ComicInfo.xml cap

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsSevenZipListEntries(
    archiveBytes: JsAny,
    ext: String,
    onDone: (listing: String?) -> Unit,
): Unit = js(
    """
    (function() {
        (async function() {
            try {
                if (!window.__noteelusSevenZipLoader) {
                    window.__noteelusSevenZipLoader = (async function() {
                        var sevenZipUrl = './vendor/sevenzip/' + '7zz.es6.js';
                        var mod = await import(/* webpackIgnore: true */ sevenZipUrl);
                        var resp = await fetch('./vendor/sevenzip/7zz.wasm');
                        if (!resp.ok) throw new Error('7zz.wasm HTTP ' + resp.status);
                        var wasmBuf = await resp.arrayBuffer();
                        return { factory: mod.default, wasmBuf: wasmBuf };
                    })();
                }
                var loaded = await window.__noteelusSevenZipLoader;
                var lines = [];
                var sz = await loaded.factory({
                    wasmBinary: new Uint8Array(loaded.wasmBuf),
                    locateFile: function(p) { return './vendor/sevenzip/' + p; },
                    print: function(t) { lines.push(String(t)); },
                    printErr: function(_) {},
                });
                var arcPath = '/archive.' + ext;
                sz.FS.writeFile(arcPath, new Uint8Array(archiveBytes));
                sz.callMain(['l', '-slt', arcPath]);
                try { sz.FS.unlink(arcPath); } catch (_) {}
                onDone(lines.join('\n'));
            } catch (e) {
                onDone(null);
            }
        })();
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsSevenZipExtractEntry(
    archiveBytes: JsAny,
    ext: String,
    entryPath: String,
    maxBytes: Int,
    onDone: (bytes: JsAny?) -> Unit,
): Unit = js(
    """
    (function() {
        (async function() {
            try {
                if (!window.__noteelusSevenZipLoader) {
                    window.__noteelusSevenZipLoader = (async function() {
                        var sevenZipUrl = './vendor/sevenzip/' + '7zz.es6.js';
                        var mod = await import(/* webpackIgnore: true */ sevenZipUrl);
                        var resp = await fetch('./vendor/sevenzip/7zz.wasm');
                        if (!resp.ok) throw new Error('7zz.wasm HTTP ' + resp.status);
                        var wasmBuf = await resp.arrayBuffer();
                        return { factory: mod.default, wasmBuf: wasmBuf };
                    })();
                }
                var loaded = await window.__noteelusSevenZipLoader;
                var sz = await loaded.factory({
                    wasmBinary: new Uint8Array(loaded.wasmBuf),
                    locateFile: function(p) { return './vendor/sevenzip/' + p; },
                    print: function(_) {},
                    printErr: function(_) {},
                });
                var arcPath = '/archive.' + ext;
                sz.FS.writeFile(arcPath, new Uint8Array(archiveBytes));
                sz.FS.mkdir('/out');
                sz.callMain(['e', '-y', '-o/out', arcPath, '--', entryPath]);
                var names = sz.FS.readdir('/out').filter(function(n) { return n !== '.' && n !== '..'; });
                if (names.length === 0) {
                    onDone(null);
                    return;
                }
                var extracted = sz.FS.readFile('/out/' + names[0]);
                if (!extracted || extracted.byteLength > maxBytes) {
                    onDone(null);
                    return;
                }
                onDone(new Uint8Array(extracted));
            } catch (e) {
                onDone(null);
            }
        })();
    })()
    """
)

/**
 * Browser comic archive decoder backed by vendored `7z-wasm` (`./vendor/sevenzip/7zz.es6.js` +
 * `7zz.wasm`), handling both `.cbr` (RAR4 + RAR5) and `.cb7` (7-Zip) strictly inside Emscripten
 * `MEMFS` so encrypted archives never leave RAM.
 */
object WebNativeComicArchiveDriver : NativeComicArchiveDriver {

    override fun supportsFormat(format: ComicFormat): Boolean =
        format == ComicFormat.CBR || format == ComicFormat.CB7

    override suspend fun openPath(path: String, format: ComicFormat): ComicBookSession? {
        if (!supportsFormat(format) || path.isBlank()) return null
        val bytes = webInMemoryFileSystem.readBytesOrNull(path.toPath()) ?: return null
        return openBytes(bytes, format)
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    override suspend fun openBytes(bytes: ByteArray, format: ComicFormat): ComicBookSession? {
        if (!supportsFormat(format) || bytes.isEmpty()) return null
        val ext = if (format == ComicFormat.CBR) "rar" else "7z"
        val jsBytes = bytes.toJsUint8Array()
        val listing = suspendCancellableCoroutine<String?> { cont ->
            jsSevenZipListEntries(jsBytes, ext) { text ->
                if (cont.isActive) cont.resume(text)
            }
        } ?: return null

        val allEntries = parseSevenZipSltListing(listing)
        if (allEntries.isEmpty()) return null

        val infoEntry = allEntries.firstOrNull { isComicInfoXmlEntry(it) }
        val metadata = infoEntry?.let { entry ->
            val xmlBytes = extractEntry(jsBytes, ext, entry, MAX_WEB_COMIC_INFO_BYTES)
            xmlBytes?.let { runCatching { parseComicInfoXml(it) }.getOrNull() }
        }

        val imageEntries = allEntries
            .filter { isComicImageEntry(it) }
            .sortedWith(ComicEntryNaturalComparator)
        if (imageEntries.isEmpty()) return null

        val pages = buildComicPageEntries(imageEntries, metadata)
        return EntryComicBookSession(
            format = format,
            pages = pages,
            metadata = metadata,
            readEntryBytes = { idx ->
                extractEntry(jsBytes, ext, imageEntries[idx], MAX_WEB_COMIC_PAGE_BYTES)
            },
            closeArchive = {},
        )
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    private suspend fun extractEntry(
        archiveBytes: JsAny,
        ext: String,
        entryPath: String,
        maxBytes: Int,
    ): ByteArray? {
        val raw = suspendCancellableCoroutine<JsAny?> { cont ->
            jsSevenZipExtractEntry(archiveBytes, ext, entryPath, maxBytes) { data ->
                if (cont.isActive) cont.resume(data)
            }
        } ?: return null
        return raw.toKotlinByteArray()
    }
}

/**
 * Parses `7zz l -slt` technical listing output, returning all non-directory, non-encrypted file
 * entry paths after the `----------` section delimiter.
 */
internal fun parseSevenZipSltListing(listing: String): List<String> {
    val delimiterIdx = listing.indexOf("----------")
    if (delimiterIdx < 0) return emptyList()
    val body = listing.substring(delimiterIdx + "----------".length)
    val result = mutableListOf<String>()
    var currentPath: String? = null
    var isDir = false
    var isEncrypted = false

    fun flush() {
        val p = currentPath
        if (!p.isNullOrBlank() && !isDir && !isEncrypted) {
            result += p
        }
        currentPath = null
        isDir = false
        isEncrypted = false
    }

    for (rawLine in body.lineSequence()) {
        val line = rawLine.trimEnd('\r')
        if (line.isBlank()) {
            flush()
            continue
        }
        when {
            line.startsWith("Path = ") -> currentPath = line.removePrefix("Path = ")
            line.startsWith("Folder = +") -> isDir = true
            line.startsWith("Attributes = ") -> {
                val attrs = line.removePrefix("Attributes = ")
                if (attrs.startsWith("D") || attrs.contains(" d")) isDir = true
            }
            line.startsWith("Encrypted = +") -> isEncrypted = true
        }
    }
    flush()
    return result
}

actual fun createNativeComicArchiveDriver(): NativeComicArchiveDriver = WebNativeComicArchiveDriver
