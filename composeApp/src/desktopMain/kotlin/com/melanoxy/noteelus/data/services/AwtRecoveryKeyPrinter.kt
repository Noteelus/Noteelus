package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.ui.components.items.vault.RecoveryKeyPrinter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Font
import java.awt.FontMetrics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.print.Printable
import java.awt.print.PrinterJob

// The recovery key on one page, through the system's print dialog (the Mac's, Windows'): Java's
// PrinterJob draws it straight to the printer, no file is written. The last line, the key, in a
// fixed-width font and larger
class AwtRecoveryKeyPrinter : RecoveryKeyPrinter {
    override suspend fun print(jobName: String, lines: List<String>): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val job = PrinterJob.getPrinterJob()
            job.jobName = jobName
            job.setPrintable { graphics, format, page ->
                if (page > 0) return@setPrintable Printable.NO_SUCH_PAGE
                val g = graphics as Graphics2D
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
                g.translate(format.imageableX + 24, format.imageableY + 36)
                val width = (format.imageableWidth - 48).toFloat()
                val text = Font(Font.SANS_SERIF, Font.PLAIN, 11)
                val key = Font(Font.MONOSPACED, Font.BOLD, 15)
                var y = 0f
                lines.forEachIndexed { index, line ->
                    g.font = if (index == lines.lastIndex) key else text
                    val metrics = g.fontMetrics
                    if (line.isEmpty()) y += metrics.height
                    for (part in wrapped(line, metrics, width)) {
                        y += metrics.height
                        g.drawString(part, 0f, y)
                    }
                }
                Printable.PAGE_EXISTS
            }
            if (!job.printDialog()) return@runCatching false
            job.print()
            true
        }.getOrDefault(false)
    }

    // The words of a line in as many lines as the page's width needs
    private fun wrapped(line: String, metrics: FontMetrics, width: Float): List<String> {
        val out = mutableListOf<String>()
        var current = ""
        for (word in line.split(' ')) {
            val tried = if (current.isEmpty()) word else "$current $word"
            if (metrics.stringWidth(tried) <= width || current.isEmpty()) current = tried
            else {
                out += current
                current = word
            }
        }
        if (current.isNotEmpty()) out += current
        return out
    }
}
