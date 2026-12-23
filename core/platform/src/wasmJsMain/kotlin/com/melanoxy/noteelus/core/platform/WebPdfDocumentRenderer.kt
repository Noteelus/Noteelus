package com.melanoxy.noteelus.data.services

import kotlinx.coroutines.suspendCancellableCoroutine
import okio.Path.Companion.toPath
import kotlin.coroutines.resume
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsPdfInfo(
    bytes: JsAny,
    onDone: (pageCount: Int, aspectRatio: Float) -> Unit,
): Unit = js(
    """
    (function() {
        (async function() {
            try {
                if (!window.__noteelusPdfJs) {
                    var mod = await import('./vendor/pdfjs/pdf.min.mjs');
                    mod.GlobalWorkerOptions.workerSrc = './vendor/pdfjs/pdf.worker.min.mjs';
                    window.__noteelusPdfJs = mod;
                }
                var pdfjs = window.__noteelusPdfJs;
                var copy = new Uint8Array(bytes);
                var doc = await pdfjs.getDocument({ data: copy }).promise;
                var pages = doc.numPages || 0;
                var ratio = 0;
                if (pages > 0) {
                    var page = await doc.getPage(1);
                    var vp = page.getViewport({ scale: 1 });
                    if (vp.height > 0) ratio = vp.width / vp.height;
                    page.cleanup();
                }
                await doc.destroy();
                onDone(pages, ratio);
            } catch (e) {
                onDone(0, 0);
            }
        })();
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsPdfRenderPage(
    bytes: JsAny,
    pageNumberOneBased: Int,
    maxWidthPx: Int,
    onDone: (rgba: JsAny?, width: Int, height: Int) -> Unit,
): Unit = js(
    """
    (function() {
        (async function() {
            try {
                if (!window.__noteelusPdfJs) {
                    var mod = await import('./vendor/pdfjs/pdf.min.mjs');
                    mod.GlobalWorkerOptions.workerSrc = './vendor/pdfjs/pdf.worker.min.mjs';
                    window.__noteelusPdfJs = mod;
                }
                var pdfjs = window.__noteelusPdfJs;
                var copy = new Uint8Array(bytes);
                var doc = await pdfjs.getDocument({ data: copy }).promise;
                if (pageNumberOneBased < 1 || pageNumberOneBased > doc.numPages) {
                    await doc.destroy();
                    onDone(null, 0, 0);
                    return;
                }
                var page = await doc.getPage(pageNumberOneBased);
                var baseVp = page.getViewport({ scale: 1 });
                var scale = (maxWidthPx > 0 && baseVp.width > 0) ? (maxWidthPx / baseVp.width) : 1.5;
                scale = Math.max(0.25, Math.min(3.0, scale));
                var vp = page.getViewport({ scale: scale });
                var w = Math.max(1, Math.round(vp.width));
                var h = Math.max(1, Math.round(vp.height));
                var canvas = document.createElement('canvas');
                canvas.width = w;
                canvas.height = h;
                var ctx = canvas.getContext('2d');
                ctx.fillStyle = '#ffffff';
                ctx.fillRect(0, 0, w, h);
                await page.render({ canvasContext: ctx, viewport: vp }).promise;
                var imgData = ctx.getImageData(0, 0, w, h);
                page.cleanup();
                await doc.destroy();
                onDone(new Uint8Array(imgData.data.buffer), w, h);
            } catch (e) {
                onDone(null, 0, 0);
            }
        })();
    })()
    """
)

/**
 * In-app PDF renderer backed by bundled `pdfjs-dist` (`./vendor/pdfjs/pdf.min.mjs`).
 * Supports rendering directly from in-memory bytes so encrypted PDFs never leave RAM.
 */
class WebPdfDocumentRenderer : PdfDocumentRenderer {
    override val isSupported: Boolean = true
    override val supportsBytes: Boolean = true

    override suspend fun infoOf(path: String): PdfDocumentInfo? {
        val bytes = webInMemoryFileSystem.readBytesOrNull(path.toPath()) ?: return null
        return infoOfBytes(bytes)
    }

    override suspend fun renderPage(path: String, pageIndex: Int, maxWidthPx: Int): PdfPageImage? {
        val bytes = webInMemoryFileSystem.readBytesOrNull(path.toPath()) ?: return null
        return renderPageBytes(bytes, pageIndex, maxWidthPx)
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    override suspend fun infoOfBytes(bytes: ByteArray): PdfDocumentInfo? {
        if (bytes.isEmpty()) return null
        val (count, ratio) = suspendCancellableCoroutine<Pair<Int, Float>> { cont ->
            jsPdfInfo(bytes.toJsUint8Array()) { pages, aspect ->
                if (cont.isActive) cont.resume(pages to aspect)
            }
        }
        if (count <= 0) return null
        return PdfDocumentInfo(
            pageCount = count,
            firstPageAspectRatio = ratio.takeIf { it > 0f },
        )
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    override suspend fun renderPageBytes(bytes: ByteArray, pageIndex: Int, maxWidthPx: Int): PdfPageImage? {
        if (bytes.isEmpty() || pageIndex < 0) return null
        val (rgba, w, h) = suspendCancellableCoroutine<Triple<JsAny?, Int, Int>> { cont ->
            jsPdfRenderPage(bytes.toJsUint8Array(), pageIndex + 1, maxWidthPx) { data, width, height ->
                if (cont.isActive) cont.resume(Triple(data, width, height))
            }
        }
        val raw = rgba ?: return null
        val bitmap = rgbaBytesToImageBitmap(raw.toKotlinByteArray(), w, h) ?: return null
        return PdfPageImage(picture = bitmap, width = w, height = h)
    }
}
