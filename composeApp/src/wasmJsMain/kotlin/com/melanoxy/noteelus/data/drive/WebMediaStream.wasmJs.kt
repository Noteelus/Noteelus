package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.cipher.FILE_LABEL
import com.melanoxy.noteelus.data.cipher.PIECE_FORMAT
import com.melanoxy.noteelus.data.cipher.canonicalUuid
import com.melanoxy.noteelus.data.services.mimeTypeForFileName
import com.melanoxy.noteelus.data.services.toJsUint8Array
import com.melanoxy.noteelus.core.common.randomUUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js
import kotlin.math.roundToLong

private val webStreamRefreshScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
private val activeTokenProviders = linkedMapOf<String, suspend (forceRefresh: Boolean) -> String?>()
private var refreshListenerInstalled = false

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsInstallSwTokenRefreshListener(
    onRefreshRequest: (streamId: String, replyPort: JsAny) -> Unit,
): Unit = js(
    """
    (function() {
        try {
            if (typeof navigator === 'undefined' || !navigator.serviceWorker) return;
            if (window.__noteelusSwRefreshListenerInstalled) return;
            window.__noteelusSwRefreshListenerInstalled = true;
            navigator.serviceWorker.addEventListener('message', function(event) {
                var data = event && event.data;
                if (!data || data.type !== 'noteelus-refresh-stream-token') return;
                var port = event.ports && event.ports[0];
                if (!port) return;
                try {
                    onRefreshRequest(String(data.streamId || ''), port);
                } catch (_) {
                    try { port.postMessage({ token: null }); } catch (__) {}
                }
            });
        } catch (_) {}
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsPostTokenReply(port: JsAny, token: String): Unit = js(
    "(function() { try { port.postMessage({ token: token || null }); } catch (_) {} })()"
)

private fun ensureTokenRefreshListener() {
    if (refreshListenerInstalled) return
    refreshListenerInstalled = true
    jsInstallSwTokenRefreshListener { streamId, replyPort ->
        val provider = activeTokenProviders[streamId]
        if (provider == null) {
            jsPostTokenReply(replyPort, "")
        } else {
            webStreamRefreshScope.launch {
                val fresh = runCatching { provider(true) }.getOrNull().orEmpty()
                jsPostTokenReply(replyPort, fresh)
            }
        }
    }
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsEnsureStreamWorkerReady(onDone: (Boolean) -> Unit): Unit = js(
    """
    (function() {
        try {
            if (typeof navigator === 'undefined' || !navigator.serviceWorker) {
                onDone(false);
                return;
            }
            var waitCtrl = function() {
                if (navigator.serviceWorker.controller) {
                    onDone(true);
                    return;
                }
                var finished = false;
                var finish = function(ok) {
                    if (finished) return;
                    finished = true;
                    onDone(ok);
                };
                var onChange = function() {
                    navigator.serviceWorker.removeEventListener('controllerchange', onChange);
                    finish(!!navigator.serviceWorker.controller);
                };
                navigator.serviceWorker.addEventListener('controllerchange', onChange);
                setTimeout(function() {
                    navigator.serviceWorker.removeEventListener('controllerchange', onChange);
                    finish(!!navigator.serviceWorker.controller);
                }, 2500);
            };
            var readyP = window.__noteelusStreamSwReady || navigator.serviceWorker
                .register('./stream-worker.js?v=2', { scope: './', updateViaCache: 'none' })
                .then(function(reg) {
                    return navigator.serviceWorker.ready.then(function() { return reg; });
                });
            Promise.resolve(readyP).then(function(reg) {
                if (!reg) { onDone(false); return; }
                waitCtrl();
            }).catch(function() {
                onDone(false);
            });
        } catch (_) {
            onDone(false);
        }
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsRegisterPlainStream(
    id: String,
    fileId: String,
    size: Double,
    mimeType: String,
    token: String,
    onDone: (Boolean, Double) -> Unit,
): Unit = js(
    """
    (function() {
        try {
            var ctrl = navigator.serviceWorker && navigator.serviceWorker.controller;
            if (!ctrl) { onDone(false, 0); return; }
            var ch = new MessageChannel();
            var timer = setTimeout(function() { onDone(false, 0); }, 6000);
            ch.port1.onmessage = function(ev) {
                clearTimeout(timer);
                var d = ev && ev.data;
                if (d && d.ok) onDone(true, Number(d.plainSize) || 0);
                else onDone(false, 0);
            };
            ctrl.postMessage({
                type: 'register-plain',
                id: id,
                fileId: fileId,
                size: size,
                mimeType: mimeType,
                token: token
            }, [ch.port2]);
        } catch (_) {
            onDone(false, 0);
        }
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsRegisterSealedStream(
    id: String,
    fileId: String,
    sealedSize: Double,
    mimeType: String,
    token: String,
    containerUuid: String,
    binding: String,
    keyBytes: JsAny,
    onDone: (Boolean, Double) -> Unit,
): Unit = js(
    """
    (function() {
        try {
            var ctrl = navigator.serviceWorker && navigator.serviceWorker.controller;
            if (!ctrl) { onDone(false, 0); return; }
            var ch = new MessageChannel();
            var timer = setTimeout(function() { onDone(false, 0); }, 15000);
            ch.port1.onmessage = function(ev) {
                clearTimeout(timer);
                var d = ev && ev.data;
                if (d && d.ok) onDone(true, Number(d.plainSize) || 0);
                else {
                    try { console.warn('[Noteelus Stream] register-sealed rejected:', d && d.error); } catch (_) {}
                    onDone(false, 0);
                }
            };
            ctrl.postMessage({
                type: 'register-sealed',
                id: id,
                fileId: fileId,
                sealedSize: sealedSize,
                mimeType: mimeType,
                token: token,
                containerUuid: containerUuid,
                binding: binding,
                keyBytes: keyBytes
            }, [ch.port2]);
            try { if (keyBytes && keyBytes.fill) keyBytes.fill(0); } catch (_) {}
        } catch (_) {
            try { if (keyBytes && keyBytes.fill) keyBytes.fill(0); } catch (__) {}
            onDone(false, 0);
        }
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsRevokeStream(id: String): Unit = js(
    """
    (function() {
        try {
            var ctrl = navigator.serviceWorker && navigator.serviceWorker.controller;
            if (ctrl) ctrl.postMessage({ type: 'revoke-stream', id: id });
        } catch (_) {}
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsRevokeContainerStreams(containerUuid: String): Unit = js(
    """
    (function() {
        try {
            var ctrl = navigator.serviceWorker && navigator.serviceWorker.controller;
            if (ctrl) ctrl.postMessage({ type: 'revoke-container', containerUuid: containerUuid });
        } catch (_) {}
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsClearAllStreams(): Unit = js(
    """
    (function() {
        try {
            var ctrl = navigator.serviceWorker && navigator.serviceWorker.controller;
            if (ctrl) ctrl.postMessage({ type: 'clear-all' });
        } catch (_) {}
    })()
    """
)

private suspend fun ensureWorkerReady(): Boolean = suspendCancellableCoroutine { cont ->
    jsEnsureStreamWorkerReady { ok ->
        if (cont.isActive) cont.resume(ok)
    }
}

private fun safeUrlSegment(storedName: String): String {
    val ext = storedName.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(8)
    return if (ext.isNotEmpty()) "media.$ext" else "media.bin"
}

private class WebServiceWorkerStreamSource(
    private val id: String,
    override val streamUrl: String,
    override val size: Long,
) : DirectUrlByteSource {
    private var closed = false

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        throw UnsupportedOperationException("DirectUrlByteSource streams natively via HTMLMediaElement")
    }

    override fun close() {
        if (closed) return
        closed = true
        activeTokenProviders.remove(id)
        jsRevokeStream(id)
    }
}

internal actual suspend fun openWebPlainDriveStream(
    fileId: String,
    storedName: String,
    size: Long,
    tokenProvider: suspend (forceRefresh: Boolean) -> String?,
): DirectUrlByteSource? {
    if (size <= 0L) return null
    if (!ensureWorkerReady()) return null
    ensureTokenRefreshListener()
    val token = tokenProvider(false)?.takeIf { it.isNotBlank() } ?: return null
    val id = randomUUID
    val mimeType = mimeTypeForFileName(storedName)
    activeTokenProviders[id] = tokenProvider
    val (ok, plainSize) = suspendCancellableCoroutine<Pair<Boolean, Long>> { cont ->
        jsRegisterPlainStream(id, fileId, size.toDouble(), mimeType, token) { success, reported ->
            if (cont.isActive) cont.resume(success to reported.roundToLong())
        }
    }
    if (!ok) {
        activeTokenProviders.remove(id)
        return null
    }
    return WebServiceWorkerStreamSource(
        id = id,
        streamUrl = "./__noteelus_stream/$id/${safeUrlSegment(storedName)}",
        size = plainSize.coerceAtLeast(size),
    )
}

@OptIn(ExperimentalWasmJsInterop::class)
internal actual suspend fun openWebSealedDriveStream(
    fileId: String,
    storedName: String,
    sealedSize: Long,
    containerUuid: String,
    fileUuid: String,
    keyBytesProvider: suspend () -> ByteArray?,
    tokenProvider: suspend (forceRefresh: Boolean) -> String?,
): DirectUrlByteSource? {
    if (sealedSize <= 0L) return null
    if (!ensureWorkerReady()) return null
    ensureTokenRefreshListener()
    val token = tokenProvider(false)?.takeIf { it.isNotBlank() } ?: return null
    val keyBytes = keyBytesProvider() ?: return null
    val jsKeyBytes = try {
        keyBytes.toJsUint8Array()
    } finally {
        keyBytes.fill(0)
    }
    val id = randomUUID
    val mimeType = mimeTypeForFileName(storedName)
    val binding = "noteelus/$PIECE_FORMAT/${canonicalUuid(containerUuid)}/$FILE_LABEL/${canonicalUuid(fileUuid)}"
    activeTokenProviders[id] = tokenProvider
    val (ok, plainSize) = suspendCancellableCoroutine<Pair<Boolean, Long>> { cont ->
        jsRegisterSealedStream(
            id = id,
            fileId = fileId,
            sealedSize = sealedSize.toDouble(),
            mimeType = mimeType,
            token = token,
            containerUuid = containerUuid,
            binding = binding,
            keyBytes = jsKeyBytes,
        ) { success, reported ->
            if (cont.isActive) cont.resume(success to reported.roundToLong())
        }
    }
    if (!ok) {
        activeTokenProviders.remove(id)
        return null
    }
    return WebServiceWorkerStreamSource(
        id = id,
        streamUrl = "./__noteelus_stream/$id/${safeUrlSegment(storedName)}",
        size = plainSize.coerceAtLeast(0L),
    )
}

internal actual fun revokeWebSealedStreams(containerUuid: String) {
    jsRevokeContainerStreams(containerUuid)
}

internal actual fun clearAllWebStreams() {
    activeTokenProviders.clear()
    jsClearAllStreams()
}
