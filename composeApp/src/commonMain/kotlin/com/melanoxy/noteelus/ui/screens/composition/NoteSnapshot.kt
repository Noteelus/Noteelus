package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorState
import com.melanoxy.noteelus.data.services.PdfPage
import com.melanoxy.noteelus.data.services.a4PageHeightFor
import com.melanoxy.noteelus.data.services.pdfOf
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import coil3.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

// The picture of a note is 800 pixels wide at density 2: the pane of a phone, sharp when printed
const val NOTE_SNAPSHOT_WIDTH = 800
private const val NOTE_SNAPSHOT_DENSITY = 2f
// The note a PDF draws is laid out 700 dp wide: across an A4 page, its text is the size of a
// printed document's. It is drawn at density 2, as the icons Compose caches as pictures stay sharp,
// and its pixels, which only say where a page may end, are read at half that: one per dp
const val NOTE_PDF_WIDTH = 700
private const val NOTE_PDF_DENSITY = 2f
// An A4 page of such a PDF, in points, 72 to the inch: the note is drawn across it within a
// margin, which its own padding widens on the sides. A page holds a band of PDF_BAND_HEIGHT dp
internal const val PDF_PAGE_WIDTH = 595f
internal const val PDF_PAGE_HEIGHT = 842f
internal const val PDF_SIDE_MARGIN = 28f
internal const val PDF_TOP_MARGIN = 40f
internal const val PDF_SCALE = (PDF_PAGE_WIDTH - 2 * PDF_SIDE_MARGIN) / NOTE_PDF_WIDTH // points per dp
internal const val PDF_BAND_HEIGHT = ((PDF_PAGE_HEIGHT - 2 * PDF_TOP_MARGIN) / PDF_SCALE).toInt()
// A JPEG holds no more rows than this
private const val NOTE_SNAPSHOT_MAX_HEIGHT = 65_535
// The GPU of a phone draws a picture no higher than a few thousand pixels: a long note is read back
// in slices of this height
private const val SLICE_HEIGHT = 2_048
// The frames the note is given to lay itself out and draw what it loads, its attachments
private const val FRAMES_BEFORE_THE_PICTURE = 4
private const val SNAPSHOT_TIMEOUT_MILLIS = 30_000L
// How long an export waits for its pictures to decode, after which it draws them as they are
private const val PICTURES_TIMEOUT_MILLIS = 15_000L
// How far above the bottom of a page a page break may climb to stay out of a line or a table row,
// as a part of the page
private const val PAGE_BREAK_CLIMB = 5
private const val JPEG_QUALITY = 90

// The rendered pane of a whole note as pixels, ARGB, one Int per pixel and row after row, and the
// rows of pixels each table row covers, from its top to its bottom, where a page may not end
class NoteRaster(val width: Int, val height: Int, val pixels: IntArray, val tableRows: List<IntRange>)

// What the rendered pane needs to report where a page may not end: each row of a table. Null in
// the pane on the screen, where nothing is cut into pages
internal val LocalPageBreaks = staticCompositionLocalOf<((LayoutCoordinates) -> Unit)?> { null }

// The pictures of the note drawn for an export that are still decoding: the export waits until
// there are none, so that it draws them as the pane does. Null in the pane on the screen
internal val LocalPictureLoads = staticCompositionLocalOf<MutableStateFlow<Int>?> { null }

// True while the note is drawn for a PDF, whose code is drawn without ligatures: a ligature is one
// glyph for several characters, and the PDF could not say which
internal val LocalDrawsPdf = staticCompositionLocalOf { false }

// Asks the screen for the picture of a note, which only a composition can draw: the screen hosts
// NoteSnapshotHost, which draws the note out of sight and hands its pixels back
class NoteSnapshotter(private val timeoutMillis: Long = SNAPSHOT_TIMEOUT_MILLIS) {

    internal class Request(val open: NoteEditorState, val forPdf: Boolean, val result: CompletableDeferred<NoteCapture>)

    private val requestMutableStateFlow = MutableStateFlow<Request?>(null)
    internal val requestStateFlow: StateFlow<Request?> = requestMutableStateFlow.asStateFlow()

    // The hosts composed now: with none, nothing would ever draw the note
    internal val hosts = MutableStateFlow(0)

    // One at a time, as Télécharger: the screen draws the last request only. A screen that is not
    // there fails at once, and one that stops drawing, as the app in the background, after a while.
    // A timeout is thrown as an error, not as a cancellation, so that the export says it failed
    suspend fun snapshot(open: NoteEditorState): NoteRaster = capture(open, forPdf = false).raster

    // What writes the note as a PDF: of text and shapes where the platform draws one, else of
    // pictures of its pages, as where it failed to draw one
    suspend fun pdf(open: NoteEditorState): () -> ByteArray {
        if (DRAWS_PDF) capture(open, forPdf = true).pdf?.let { return { it } }
        val raster = snapshot(open)
        return { pdfOfNote(raster) }
    }

    internal suspend fun capture(open: NoteEditorState, forPdf: Boolean): NoteCapture {
        check(hosts.value > 0) { "No screen draws the note" }
        val request = Request(open, forPdf, CompletableDeferred())
        requestMutableStateFlow.value = request
        try {
            return withTimeoutOrNull(timeoutMillis) { request.result.await() } ?: error("The screen never drew the note")
        } finally {
            requestMutableStateFlow.compareAndSet(request, null)
        }
    }
}

// The pixels of the note, and the PDF drawn from it when one was asked for and could be drawn
internal class NoteCapture(val raster: NoteRaster, val pdf: ByteArray?)

// Draws the note of a request out of sight: its items as the pane shows them, one under the other
// at a fixed width, in the light theme on the pane's white, whatever the theme of the app. Neither
// shown, nor clicked, nor read out
@Composable
fun NoteSnapshotHost(snapshotter: NoteSnapshotter, itemsOf: suspend (NoteEditorState) -> List<CompositionItem>) {
    DisposableEffect(snapshotter) {
        snapshotter.hosts.update { it + 1 }
        onDispose { snapshotter.hosts.update { it - 1 } }
    }
    val request by snapshotter.requestStateFlow.collectAsState()
    request?.let { key(it) { NoteSnapshot(it, itemsOf) } }
}

@Composable
private fun NoteSnapshot(request: NoteSnapshotter.Request, itemsOf: suspend (NoteEditorState) -> List<CompositionItem>) {
    var items by remember { mutableStateOf<List<CompositionItem>?>(null) }
    LaunchedEffect(Unit) {
        try {
            items = itemsOf(request.open)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            request.result.completeExceptionally(e)
        }
    }
    val shown = items ?: return

    val content = rememberGraphicsLayer()
    val graphicsContext = LocalGraphicsContext.current
    val tableRows = remember { mutableSetOf<LayoutCoordinates>() }
    val pictureLoads = remember { MutableStateFlow(0) }
    var host by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // The last drawing the platform recorded for the PDF, not a state: reading it draws nothing again
    val recording = remember { PdfRecording() }
    // A part of the note drawn in its own layer, as a video's first picture once read, draws again
    // without the note: counted here, it makes the note draw again, and so record what it shows now
    var redraws by remember { mutableIntStateOf(0) }
    val density = Density(if (request.forPdf) NOTE_PDF_DENSITY else NOTE_SNAPSHOT_DENSITY)
    val width = if (request.forPdf) (NOTE_PDF_WIDTH * NOTE_PDF_DENSITY).roundToInt() else NOTE_SNAPSHOT_WIDTH // in pixels

    NoteeTheme(themeMode = ThemeMode.Light) {
        CompositionLocalProvider(
            LocalDensity provides density,
            LocalPageBreaks provides { tableRows += it },
            LocalDrawsPdf provides request.forPdf,
            LocalPictureLoads provides pictureLoads,
        ) {
            Column(
                modifier = Modifier
                    .clearAndSetSemantics {}
                    .outOfSight(width)
                    .onPlaced { host = it }
                    // Drawn into the layer only, never on the screen
                    .drawWithContent {
                        content.record { this@drawWithContent.drawContent() }
                        if (request.forPdf) {
                            redraws
                            recording.drawing = recordedForPdf()
                        }
                    }
                    .background(Notee.colors.cardBg)
                    .padding(BigPadding),
                verticalArrangement = Arrangement.spacedBy(MediumPadding)
            ) {
                shown.forEach { item -> key(item.key) { NoteeCompositionItem(item = item) } }
            }
        }
    }

    LaunchedEffect(shown) {
        try {
            repeat(FRAMES_BEFORE_THE_PICTURE) { withFrameNanos { } }
            if (pictureLoads.value > 0) {
                withTimeoutOrNull(PICTURES_TIMEOUT_MILLIS) { pictureLoads.first { it == 0 } }
                // The decoded pictures are laid out at their proportions, then drawn
                repeat(FRAMES_BEFORE_THE_PICTURE) { withFrameNanos { } }
            }
            if (request.forPdf) {
                redraws++
                repeat(2) { withFrameNanos { } }
            }
            val placed = checkNotNull(host) { "The note was not laid out" }
            // The pixels of a PDF's note are read at one per dp, its rows too
            val scale = if (request.forPdf) 1 / NOTE_PDF_DENSITY else 1f
            val rows = tableRows.filter { it.isAttached }.map {
                val top = placed.localPositionOf(it, Offset.Zero).y
                (top * scale).roundToInt()..((top + it.size.height) * scale).roundToInt()
            }
            val raster = rasterOf(content, graphicsContext, density, rows, scale)
            val pdf = if (request.forPdf) drawnPdfOf(content, recording.drawing, raster, pageEndsOf(raster, PDF_BAND_HEIGHT)) else null
            request.result.complete(NoteCapture(raster, pdf))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            request.result.completeExceptionally(e)
        }
    }
}

// Measured at its width and its whole height, but taking no room, and placed left of the screen
// where no finger reaches it
private fun Modifier.outOfSight(width: Int) = layout { measurable, _ ->
    val placeable = measurable.measure(Constraints(minWidth = width, maxWidth = width))
    layout(0, 0) { placeable.place(-2 * width, 0) }
}

// The pixels of what the layer holds at that scale, read back one slice after the other
private suspend fun rasterOf(
    content: GraphicsLayer, context: GraphicsContext, density: Density, tableRows: List<IntRange>, scale: Float,
): NoteRaster {
    val width = (content.size.width * scale).roundToInt()
    val height = (content.size.height * scale).roundToInt()
    check(width > 0 && height > 0) { "The note drew nothing" }
    check(height <= NOTE_SNAPSHOT_MAX_HEIGHT) { "The note is too long for one picture" }
    val pixels = IntArray(width * height)
    var top = 0
    while (top < height) {
        val sliceHeight = minOf(SLICE_HEIGHT, height - top)
        val slice = context.createGraphicsLayer()
        try {
            slice.record(density, LayoutDirection.Ltr, IntSize(width, sliceHeight)) {
                translate(top = -top.toFloat()) { scale(scale, pivot = Offset.Zero) { drawLayer(content) } }
            }
            slice.toImageBitmap().readArgb(pixels, offset = top * width)
        } finally {
            context.releaseGraphicsLayer(slice)
        }
        top += sliceHeight
    }
    return NoteRaster(width, height, pixels, tableRows)
}

// The note as one JPEG
fun jpegOfNote(raster: NoteRaster): ByteArray = jpegOf(raster.pixels, raster.width, raster.height, JPEG_QUALITY)

// The note as a PDF of A4 pages, each page a JPEG of its part of the picture
fun pdfOfNote(raster: NoteRaster): ByteArray {
    var top = 0
    val pages = pageEndsOf(raster, a4PageHeightFor(raster.width)).map { end ->
        val part = raster.pixels.copyOfRange(top * raster.width, end * raster.width)
        val page = PdfPage(jpegOf(part, raster.width, end - top, JPEG_QUALITY), raster.width, end - top)
        top = end
        page
    }
    return pdfOf(pages)
}

// Where each page ends, the last at the bottom of the note. A page ends higher than it could, by a
// fifth of a page at most, where it cuts neither a line of text nor a table row. With none so near,
// it ends full. A line of text, of code or of a quote changes from one row of pixels to the next;
// between two lines, the rows are the same, blank or crossed only by the sides of their block. The
// straight strokes of « l » or « d » make rows the same inside a line too, but they are as dark as
// the text, which the sides of a block never are. The borders of a table cross all its rows, so
// that it says where its rows are
internal fun pageEndsOf(raster: NoteRaster, pageHeight: Int): List<Int> {
    val width = raster.width
    fun isSameAsTheRowAbove(y: Int): Boolean {
        for (x in y * width until (y + 1) * width) {
            val pixel = raster.pixels[x]
            if (pixel != raster.pixels[x - width] || isAsDarkAsText(pixel)) return false
        }
        return true
    }
    fun canEndAt(y: Int) = raster.tableRows.none { y > it.first && y < it.last } &&
            (raster.tableRows.any { y == it.first || y == it.last } || isSameAsTheRowAbove(y))

    val ends = mutableListOf<Int>()
    var top = 0
    while (raster.height - top > pageHeight) {
        val full = top + pageHeight
        val end = (full downTo full - pageHeight / PAGE_BREAK_CLIMB).firstOrNull(::canEndAt) ?: full
        ends += end
        top = end
    }
    ends += raster.height
    return ends
}

// The text of the light theme is near black; the borders, backgrounds and bars of blocks are light
private fun isAsDarkAsText(pixel: Int) = maxOf(pixel shr 16 and 0xFF, pixel shr 8 and 0xFF, pixel and 0xFF) < 0x60

// A page of a note's PDF: the band of the note it draws, from top to end in dp, at the top of the
// A4 page within its margins, PDF_SCALE points to the dp. Every platform places its pages so
class PdfPageBand(val top: Int, val end: Int) {
    // Where a point of the note, in dp, lands on the page, in points from its top left corner
    fun xOnPage(x: Float) = PDF_SIDE_MARGIN + x * PDF_SCALE
    fun yOnPage(y: Float) = PDF_TOP_MARGIN + (y - top) * PDF_SCALE
}

internal fun pdfPageBandsOf(pageEnds: List<Int>): List<PdfPageBand> =
    pageEnds.mapIndexed { index, end -> PdfPageBand(if (index == 0) 0 else pageEnds[index - 1], end) }

// What a platform keeps of the note's drawing to write its PDF from, as Android's Picture
internal class PdfRecording {
    var drawing: Any? = null
}

// Whether the platform draws a PDF of text and shapes
internal expect val DRAWS_PDF: Boolean

// The drawing of the note recorded while it draws, for a platform that cannot draw the layer again
// outside its frame, as Android. Null where the layer is enough
internal expect fun ContentDrawScope.recordedForPdf(): Any?

// The note the layer holds as a PDF of A4 pages, each drawing its band of the note within the
// margins above: the raster is the note at one pixel per dp, and each page ends at its page end
// in it. Drawn now, while the layer is there, or from what recordedForPdf kept of it. Null where
// the platform could not draw the note
internal expect suspend fun drawnPdfOf(content: GraphicsLayer, recorded: Any?, raster: NoteRaster, pageEnds: List<Int>): ByteArray?

// A picture's request as the PDF can draw it: on Android not in the GPU's memory, which a PDF's
// canvas cannot read
internal expect fun ImageRequest.Builder.drawableInPdf(): ImageRequest.Builder

// Copies the pixels of a picture into the array, from that offset, as ARGB. A picture the GPU drew
// is copied where the CPU can read it first
internal expect fun ImageBitmap.readArgb(into: IntArray, offset: Int)

// An opaque picture as a JPEG
internal expect fun jpegOf(pixels: IntArray, width: Int, height: Int, quality: Int): ByteArray
