package com.melanoxy.noteelus.data.services

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.melanoxy.noteelus.ui.components.items.vault.RecoveryKeyPrinter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.lang.ref.WeakReference

// The recovery key on one page through Android's print screen: a PrintedPdfDocument drawn for the
// print service, written to the descriptor it gives, never to a file of the app. The print screen
// needs the activity in front
class AndroidRecoveryKeyPrinter(context: Context) : RecoveryKeyPrinter {
    private var resumed: WeakReference<Activity>? = null

    init {
        (context.applicationContext as Application).registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                resumed = WeakReference(activity)
            }
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) {
                if (resumed?.get() === activity) resumed = null
            }
        })
    }

    override suspend fun print(jobName: String, lines: List<String>): Boolean = withContext(Dispatchers.Main) {
        val activity = resumed?.get() ?: return@withContext false
        runCatching {
            val manager = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
            manager.print(jobName, PageAdapter(activity, jobName, lines), PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
            true
        }.getOrDefault(false)
    }

    private class PageAdapter(private val context: Context, private val name: String, private val lines: List<String>) : PrintDocumentAdapter() {
        private var attributes: PrintAttributes? = null

        override fun onLayout(oldAttributes: PrintAttributes?, newAttributes: PrintAttributes, cancellationSignal: CancellationSignal?, callback: LayoutResultCallback, extras: Bundle?) {
            if (cancellationSignal?.isCanceled == true) return callback.onLayoutCancelled()
            attributes = newAttributes
            callback.onLayoutFinished(PrintDocumentInfo.Builder("$name.pdf").setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(1).build(), true)
        }

        override fun onWrite(pages: Array<out PageRange>?, destination: ParcelFileDescriptor, cancellationSignal: CancellationSignal?, callback: WriteResultCallback) {
            val document = PrintedPdfDocument(context, attributes ?: PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
            try {
                val page = document.startPage(0)
                val canvas = page.canvas
                val margin = 48f
                val width = (canvas.width - 2 * margin).toInt()
                val text = TextPaint().apply { isAntiAlias = true; textSize = 11f }
                val key = TextPaint().apply { isAntiAlias = true; textSize = 15f; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }
                var y = margin
                lines.forEachIndexed { index, line ->
                    val paint = if (index == lines.lastIndex) key else text
                    val layout = StaticLayout.Builder.obtain(line, 0, line.length, paint, width).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
                    canvas.save()
                    canvas.translate(margin, y)
                    layout.draw(canvas)
                    canvas.restore()
                    y += layout.height + if (line.isEmpty()) paint.textSize else 4f
                }
                document.finishPage(page)
                FileOutputStream(destination.fileDescriptor).use { document.writeTo(it) }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            } finally {
                document.close()
            }
        }
    }
}
