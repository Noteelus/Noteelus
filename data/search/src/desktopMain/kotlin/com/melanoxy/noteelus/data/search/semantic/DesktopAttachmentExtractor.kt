package com.melanoxy.noteelus.data.search.semantic

import org.apache.pdfbox.Loader
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.imageio.ImageIO
import kotlin.math.max

/**
 * Desktop-only rich document extractors for semantic indexing:
 * - Page-by-page PDF text extraction via bundled Apache PDFBox 3.0.4 (preserving 1-based page numbers).
 * - Scanned PDF fallback: renders up to [MAX_SCANNED_PDF_PAGES] pages to PNG bytes for the Vision encoder.
 * - Lightweight ZIP/XML text extraction for `.xlsx`, `.pptx`, `.ods`, `.odp` with strict decompression budgets.
 */
object DesktopAttachmentExtractor {

    const val MAX_PDF_TEXT_PAGES = 60
    const val MAX_SCANNED_PDF_PAGES = 3
    const val SCANNED_PDF_MIN_CHARS = 40
    private const val SCANNED_PDF_RENDER_MAX_PX = 1024
    private const val MAX_ZIP_UNCOMPRESSED_BYTES = 4 * 1024 * 1024
    private const val MAX_SINGLE_XML_ENTRY_BYTES = 1024 * 1024

    private val XML_TAG_RE = Regex("""<[^>]+>""")
    private val MULTI_WS_RE = Regex("""[ \t]{2,}""")
    private val SLIDE_NUM_RE = Regex("""ppt/slides/slide(\d+)\.xml$""", RegexOption.IGNORE_CASE)
    private val SHEET_NUM_RE = Regex("""xl/worksheets/sheet(\d+)\.xml$""", RegexOption.IGNORE_CASE)
    private val XML_T_TAG_RE = Regex("""<(?:[a-zA-Z0-9_-]+:)?t(?:\s[^>]*)?>(.*?)</(?:[a-zA-Z0-9_-]+:)?t>""", RegexOption.DOT_MATCHES_ALL)
    private val XML_SI_TAG_RE = Regex("""<si(?:\s[^>]*)?>(.*?)</si>""", RegexOption.DOT_MATCHES_ALL)
    private val XML_CELL_RE = Regex("""<c\b([^>]*)>(.*?)</c>""", RegexOption.DOT_MATCHES_ALL)
    private val XML_V_TAG_RE = Regex("""<v>(.*?)</v>""", RegexOption.DOT_MATCHES_ALL)
    private val XML_IS_TAG_RE = Regex("""<is>(.*?)</is>""", RegexOption.DOT_MATCHES_ALL)
    private val XML_ROW_RE = Regex("""<row\b[^>]*>(.*?)</row>""", RegexOption.DOT_MATCHES_ALL)
    private val XML_ODF_P_RE = Regex("""<text:(?:p|h)\b[^>]*>(.*?)</text:(?:p|h)>""", RegexOption.DOT_MATCHES_ALL)

    val OFFICE_ARCHIVE_EXTENSIONS: Set<String> = setOf("xlsx", "pptx", "ods", "odp")

    val PLAIN_CODE_AND_TEXT_EXTENSIONS: Set<String> = setOf(
        "txt", "md", "markdown", "json", "csv", "tsv", "xml", "yaml", "yml",
        "toml", "ini", "cfg", "conf", "properties", "log", "eml", "tex", "org", "rst",
        "kt", "kts", "java", "py", "js", "jsx", "ts", "tsx", "swift", "go", "rs",
        "c", "cc", "cpp", "h", "hpp", "cs", "rb", "php", "sql", "sh", "zsh", "bash",
        "css", "scss", "gradle",
    )

    /**
     * Extracts text page-by-page from a PDF byte array using Apache PDFBox.
     * Returns `(1-based pageNumber, text)` pairs for non-blank pages.
     */
    fun extractPdfPages(bytes: ByteArray, maxPages: Int = MAX_PDF_TEXT_PAGES): List<Pair<Int, String>> {
        if (bytes.isEmpty()) return emptyList()
        return runCatching {
            Loader.loadPDF(bytes).use { doc ->
                val total = minOf(doc.numberOfPages, maxPages)
                if (total <= 0) return@use emptyList()
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                }
                val pages = ArrayList<Pair<Int, String>>(total)
                for (p in 1..total) {
                    stripper.startPage = p
                    stripper.endPage = p
                    val text = runCatching { stripper.getText(doc) }.getOrNull()?.trim().orEmpty()
                    if (text.isNotEmpty()) {
                        pages += p to text
                    }
                }
                pages
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Renders the first [maxPages] pages of a scanned/image-only PDF into PNG byte arrays so they
     * can be embedded by the Vision encoder.
     */
    fun renderPdfPagesAsPng(
        bytes: ByteArray,
        maxPages: Int = MAX_SCANNED_PDF_PAGES,
        maxWidthPx: Int = SCANNED_PDF_RENDER_MAX_PX,
    ): List<Pair<Int, ByteArray>> {
        if (bytes.isEmpty()) return emptyList()
        return runCatching {
            Loader.loadPDF(bytes).use { doc ->
                val total = minOf(doc.numberOfPages, maxPages)
                if (total <= 0) return@use emptyList()
                val renderer = PDFRenderer(doc)
                val out = ArrayList<Pair<Int, ByteArray>>(total)
                for (idx in 0 until total) {
                    val page = doc.getPage(idx)
                    val box = page.cropBox ?: page.mediaBox ?: continue
                    val rot = ((page.rotation % 360) + 360) % 360
                    val pageW = if (rot == 90 || rot == 270) box.height else box.width
                    val pageH = if (rot == 90 || rot == 270) box.width else box.height
                    if (pageW <= 0f || pageH <= 0f) continue
                    val scale = (maxWidthPx / max(pageW, pageH)).coerceIn(0.2f, 2.5f)
                    val img = renderer.renderImage(idx, scale, ImageType.RGB)
                    val baos = ByteArrayOutputStream(32_768)
                    if (ImageIO.write(img, "png", baos)) {
                        out += (idx + 1) to baos.toByteArray()
                    }
                }
                out
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Extracts text slide-by-slide from a `.pptx` archive (`1-based slideNumber -> slide text`).
     */
    fun extractPptxSlides(bytes: ByteArray): List<Pair<Int, String>> {
        val xmlEntries = readBoundedZipXml(bytes) { name -> SLIDE_NUM_RE.containsMatchIn(name) }
        if (xmlEntries.isEmpty()) return emptyList()
        return xmlEntries.entries
            .mapNotNull { (name, xml) ->
                val num = SLIDE_NUM_RE.find(name)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
                val text = XML_T_TAG_RE.findAll(xml)
                    .map { unescapeXml(it.groupValues[1]).trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString("\n")
                if (text.isBlank()) null else num to text
            }
            .sortedBy { it.first }
    }

    /**
     * Extracts readable rows of cell values from a `.xlsx` archive.
     */
    fun extractXlsxText(bytes: ByteArray): String? {
        val xmlEntries = readBoundedZipXml(bytes) { name ->
            name.equals("xl/sharedStrings.xml", ignoreCase = true) || SHEET_NUM_RE.containsMatchIn(name)
        }
        if (xmlEntries.isEmpty()) return null

        val sharedStringsXml = xmlEntries.entries.firstOrNull { it.key.equals("xl/sharedStrings.xml", ignoreCase = true) }?.value
        val sharedStrings = if (sharedStringsXml != null) {
            XML_SI_TAG_RE.findAll(sharedStringsXml).map { match ->
                XML_T_TAG_RE.findAll(match.groupValues[1])
                    .joinToString("") { unescapeXml(it.groupValues[1]) }
                    .trim()
            }.toList()
        } else {
            emptyList()
        }

        val sheets = xmlEntries.entries
            .mapNotNull { (name, xml) ->
                val idx = SHEET_NUM_RE.find(name)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
                idx to xml
            }
            .sortedBy { it.first }

        val lines = ArrayList<String>()
        for ((_, sheetXml) in sheets) {
            for (rowMatch in XML_ROW_RE.findAll(sheetXml)) {
                val cells = ArrayList<String>()
                for (cellMatch in XML_CELL_RE.findAll(rowMatch.groupValues[1])) {
                    val attrs = cellMatch.groupValues[1]
                    val body = cellMatch.groupValues[2]
                    val isShared = """t="s"""" in attrs || """t='s'""" in attrs
                    val isInline = """t="inlineStr"""" in attrs || """t='inlineStr'""" in attrs
                    val value = when {
                        isShared -> {
                            val idx = XML_V_TAG_RE.find(body)?.groupValues?.getOrNull(1)?.trim()?.toIntOrNull()
                            idx?.let { sharedStrings.getOrNull(it) }
                        }
                        isInline -> {
                            val inlineBody = XML_IS_TAG_RE.find(body)?.groupValues?.getOrNull(1).orEmpty()
                            XML_T_TAG_RE.findAll(inlineBody).joinToString("") { unescapeXml(it.groupValues[1]) }
                        }
                        else -> XML_V_TAG_RE.find(body)?.groupValues?.getOrNull(1)?.let(::unescapeXml)
                    }?.trim()?.takeIf { it.isNotEmpty() }
                    if (value != null) cells += value
                }
                if (cells.isNotEmpty()) {
                    lines += cells.joinToString(" · ")
                }
                if (lines.size >= 4000) break
            }
        }
        return lines.joinToString("\n").takeIf { it.isNotBlank() }
    }

    /**
     * Extracts text paragraphs from an OpenDocument `.ods` or `.odp` archive (`content.xml`).
     */
    fun extractOdfText(bytes: ByteArray): String? {
        val xmlEntries = readBoundedZipXml(bytes) { name -> name.equals("content.xml", ignoreCase = true) }
        val contentXml = xmlEntries.values.firstOrNull() ?: return null
        val lines = XML_ODF_P_RE.findAll(contentXml)
            .map { match ->
                unescapeXml(XML_TAG_RE.replace(match.groupValues[1], " "))
                    .replace(MULTI_WS_RE, " ")
                    .trim()
            }
            .filter { it.isNotEmpty() }
            .take(4000)
            .toList()
        return lines.joinToString("\n").takeIf { it.isNotBlank() }
    }

    private fun readBoundedZipXml(
        bytes: ByteArray,
        accept: (String) -> Boolean,
    ): Map<String, String> = runCatching {
        val out = LinkedHashMap<String, String>()
        var totalRead = 0
        val buf = ByteArray(16_384)
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (totalRead < MAX_ZIP_UNCOMPRESSED_BYTES) {
                val entry = zis.nextEntry ?: break
                val name = entry.name
                if (!entry.isDirectory && accept(name)) {
                    val baos = ByteArrayOutputStream()
                    var entryRead = 0
                    while (true) {
                        val n = zis.read(buf)
                        if (n <= 0) break
                        entryRead += n
                        totalRead += n
                        if (entryRead > MAX_SINGLE_XML_ENTRY_BYTES || totalRead > MAX_ZIP_UNCOMPRESSED_BYTES) {
                            break
                        }
                        baos.write(buf, 0, n)
                    }
                    if (entryRead <= MAX_SINGLE_XML_ENTRY_BYTES) {
                        out[name] = baos.toString(Charsets.UTF_8.name())
                    }
                }
                zis.closeEntry()
            }
        }
        out
    }.getOrDefault(emptyMap())

    private fun unescapeXml(raw: String): String {
        if ('&' !in raw) return raw
        return raw
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#10;", "\n")
            .replace("&#13;", " ")
            .replace("&#9;", " ")
    }
}
