package com.melanoxy.noteelus.data.services

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

private const val MAX_ANDROID_PDF_RENDER_PX = 2048

class AndroidPdfDocumentRenderer : PdfDocumentRenderer {

    override val isSupported: Boolean = true
    override val supportsBytes: Boolean = false

    override suspend fun infoOf(path: String): PdfDocumentInfo? = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.isFile) return@withContext null
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = renderer.pageCount
                    if (count <= 0) return@runCatching null
                    val ratio = renderer.openPage(0).use { page ->
                        if (page.width > 0 && page.height > 0) page.width.toFloat() / page.height.toFloat() else null
                    }
                    PdfDocumentInfo(pageCount = count, firstPageAspectRatio = ratio)
                }
            }
        }.getOrNull()
    }

    override suspend fun renderPage(path: String, pageIndex: Int, maxWidthPx: Int): PdfPageImage? =
        withContext(Dispatchers.IO) {
            val file = File(path)
            if (!file.isFile) return@withContext null
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@runCatching null
                        renderer.openPage(pageIndex).use { page ->
                            val rawW = page.width
                            val rawH = page.height
                            if (rawW <= 0 || rawH <= 0) return@runCatching null
                            val targetMax = maxWidthPx.coerceIn(64, MAX_ANDROID_PDF_RENDER_PX)
                            val scale = (targetMax.toFloat() / max(rawW, rawH).toFloat()).coerceIn(0.15f, 4f)
                            val outW = (rawW * scale).roundToInt().coerceAtLeast(1)
                            val outH = (rawH * scale).roundToInt().coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            PdfPageImage(
                                picture = bitmap.asImageBitmap(),
                                width = outW,
                                height = outH,
                            )
                        }
                    }
                }
            }.getOrNull()
        }
}
