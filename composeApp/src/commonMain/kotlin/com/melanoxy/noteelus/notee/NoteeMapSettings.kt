package com.melanoxy.noteelus.notee

import kotlin.math.abs
import kotlin.math.roundToInt

// Settings on the fence line of a ```map / ```map-3d / ```map-2d block:
//   ```map-3d Japon 2026 {height=440 style=dots color=orange unit=km timeline=on route=on visited=on graticule=on shadow=on view=35.2,135.8,2.4}
// Follows the exact surgical NoteeEdit philosophy of NoteeGraphSettings.kt so every panel control,
// camera move, or step edit rewrites only its own piece of the note and integrates seamlessly with Annuler.

const val NOTEE_MAP_HEIGHT = 440
val NOTEE_MAP_HEIGHTS = 280..680
val NOTEE_MAP_KINDS = listOf("3d", "2d")
val NOTEE_MAP_COLORS = NOTEE_GRAPH_COLORS

data class NoteeMapView(
    val lat: Float,
    val lon: Float,
    val zoom: Float,
    val panX: Float = 0f,
    val panY: Float = 0f,
)

fun normalizeNoteeMapView(view: NoteeMapView): NoteeMapView {
    val lat = ((view.lat.coerceIn(-72f, 72f) * 10f).roundToInt() / 10f).let { if (it == -0f) 0f else it }
    var normLon = ((view.lon + 180f) % 360f + 360f) % 360f - 180f
    if (normLon <= -180f) normLon += 360f
    val lon = ((normLon * 10f).roundToInt() / 10f).let { if (it == -0f || it == -180f) abs(it) else it }
    val zoom = ((view.zoom.coerceIn(0.50f, 14.0f) * 100f).roundToInt() / 100f)
    val panX = ((view.panX.coerceIn(-0.85f, 0.85f) * 100f).roundToInt() / 100f).let { if (it == -0f) 0f else it }
    val panY = ((view.panY.coerceIn(-0.85f, 0.85f) * 100f).roundToInt() / 100f).let { if (it == -0f) 0f else it }
    return NoteeMapView(lat = lat, lon = lon, zoom = zoom, panX = panX, panY = panY)
}

fun formatNoteeMapView(view: NoteeMapView): String {
    val n = normalizeNoteeMapView(view)
    val base = "${formatCompactFloat(n.lat, 1)},${formatCompactFloat(n.lon, 1)},${formatCompactFloat(n.zoom, 2)}"
    return if (n.panX == 0f && n.panY == 0f) {
        base
    } else {
        "$base,${formatCompactFloat(n.panX, 2)},${formatCompactFloat(n.panY, 2)}"
    }
}

private fun formatCompactFloat(value: Float, decimals: Int): String {
    val factor = if (decimals == 1) 10 else 100
    val scaled = (value * factor).roundToInt()
    val sign = if (scaled < 0) "-" else ""
    val mag = abs(scaled)
    val whole = mag / factor
    val frac = mag % factor
    if (frac == 0) return "$sign$whole"
    val fracStr = frac.toString().padStart(decimals, '0').trimEnd('0')
    return "$sign$whole.$fracStr"
}

data class NoteeMapSettings(
    val height: Int = NOTEE_MAP_HEIGHT,
    val style: NoteeMapStyle = NoteeMapStyle.Dots,
    val color: String = "orange",
    val unit: NoteeMapUnit = NoteeMapUnit.Km,
    // Null when omitted in fence header: auto-picks Minimal for bare short lists and Full for rich itineraries
    val timelineMode: NoteeMapTimelineMode? = null,
    val showRoute: Boolean = true,
    val showVisited: Boolean = true,
    val showGraticule: Boolean = true,
    val showShadow: Boolean = true,
    val view: NoteeMapView? = null,
) {
    val showTimeline: Boolean get() = timelineMode != NoteeMapTimelineMode.Off
}

fun readNoteeMapSettings(fenceTitle: String): NoteeMapSettings {
    val attributes = mapSettingsOf(fenceTitle) ?: return NoteeMapSettings()
    val height = attributes.valueOf("height")?.text?.toDoubleOrNull()?.takeIf { it.isFinite() }
        ?.roundToInt()?.coerceIn(NOTEE_MAP_HEIGHTS) ?: NOTEE_MAP_HEIGHT
    val style = NoteeMapStyle.fromToken(attributes.valueOf("style")?.text)
    val color = attributes.valueOf("color")?.text?.trimNoteeSpaces()?.lowercase()
        ?.takeIf { it in NOTEE_MAP_COLORS } ?: "orange"
    val unit = NoteeMapUnit.fromToken(attributes.valueOf("unit")?.text)
    val timelineMode = NoteeMapTimelineMode.fromToken(attributes.valueOf("timeline")?.text)
    val showRoute = attributes.boolOf("route", default = true)
    val showVisited = attributes.boolOf("visited", default = true)
    val showGraticule = attributes.boolOf("graticule", default = true)
    val showShadow = attributes.boolOfAny(listOf("shadow", "shadows", "ombre"), default = true)
    val view = parseNoteeMapView(attributes)
    return NoteeMapSettings(
        height = height,
        style = style,
        color = color,
        unit = unit,
        timelineMode = timelineMode,
        showRoute = showRoute,
        showVisited = showVisited,
        showGraticule = showGraticule,
        showShadow = showShadow,
        view = view,
    )
}

private fun parseNoteeMapView(attributes: List<NoteeAttribute>): NoteeMapView? {
    val rawView = attributes.valueOf("view")?.text?.trimNoteeSpaces()
    val rawZoom = attributes.valueOf("zoom")?.text?.trimNoteeSpaces()?.toFloatOrNull()?.takeIf { it.isFinite() }
    if (rawView == null) return null
    val parts = rawView.split(',').map { it.trim() }
    if (parts.size !in setOf(2, 3, 5)) return null
    val lat = parts[0].toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
    val lon = parts[1].toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
    val zoom = (parts.getOrNull(2)?.toFloatOrNull()?.takeIf { it.isFinite() } ?: rawZoom ?: 1.04f)
    val panX = if (parts.size == 5) parts[3].toFloatOrNull()?.takeIf { it.isFinite() } ?: return null else 0f
    val panY = if (parts.size == 5) parts[4].toFloatOrNull()?.takeIf { it.isFinite() } ?: return null else 0f
    return normalizeNoteeMapView(NoteeMapView(lat = lat, lon = lon, zoom = zoom, panX = panX, panY = panY))
}

// ---- FENCE LINE WRITERS ----

fun noteeMapKindWrite(fenceBlock: String, kind: String): List<NoteeEdit>? {
    val fence = mapFenceLineOf(fenceBlock) ?: return null
    if (kind !in NOTEE_MAP_KINDS || noteeMapKindOf(fence.word) == kind) return null
    return listOf(NoteeEdit(fence.wordStart, fence.wordEnd, "map-$kind"))
        .checked(fence) { it.kind == kind && it.title == fence.title }
}

fun noteeMapTitleWrite(fenceBlock: String, typed: String): List<NoteeEdit>? {
    val fence = mapFenceLineOf(fenceBlock) ?: return null
    val title = typed.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ').trimNoteeSpaces()
    if ('`' in title || title == fence.title) return null
    val edit = NoteeEdit(fence.wordEnd, fence.titleEnd, if (title.isEmpty()) "" else " $title")
    return listOf(edit).checked(fence) { it.title == title && it.kind == fence.kind && it.settings == fence.settings }
}

fun noteeMapHeightWrite(fenceBlock: String, height: Int): List<NoteeEdit>? {
    val fence = mapFenceLineOf(fenceBlock) ?: return null
    if (height !in NOTEE_MAP_HEIGHTS) return null
    return mapSettingWrite(fence, "height", height.toString()) { it.height == height }
}

fun noteeMapStyleWrite(fenceBlock: String, style: NoteeMapStyle): List<NoteeEdit>? {
    val fence = mapFenceLineOf(fenceBlock) ?: return null
    return mapSettingWrite(fence, "style", style.token) { it.style == style }
}

fun noteeMapColorWrite(fenceBlock: String, color: String): List<NoteeEdit>? {
    val fence = mapFenceLineOf(fenceBlock) ?: return null
    if (color !in NOTEE_MAP_COLORS) return null
    return mapSettingWrite(fence, "color", color) { it.color == color }
}

fun noteeMapUnitWrite(fenceBlock: String, unit: NoteeMapUnit): List<NoteeEdit>? {
    val fence = mapFenceLineOf(fenceBlock) ?: return null
    return mapSettingWrite(fence, "unit", unit.token) { it.unit == unit }
}

fun noteeMapTimelineWrite(fenceBlock: String, mode: NoteeMapTimelineMode): List<NoteeEdit>? {
    val fence = mapFenceLineOf(fenceBlock) ?: return null
    return mapSettingWrite(fence, "timeline", mode.token) { it.timelineMode == mode }
}

fun noteeMapFlagWrite(fenceBlock: String, name: String, enabled: Boolean): List<NoteeEdit>? {
    val fence = mapFenceLineOf(fenceBlock) ?: return null
    val value = if (enabled) "on" else "off"
    return mapSettingWrite(fence, name, value) { s ->
        when (name) {
            "timeline" -> s.showTimeline == enabled
            "route" -> s.showRoute == enabled
            "visited" -> s.showVisited == enabled
            "graticule" -> s.showGraticule == enabled
            "shadow" -> s.showShadow == enabled
            else -> false
        }
    }
}

fun noteeMapViewWrite(fenceBlock: String, view: NoteeMapView?): List<NoteeEdit>? {
    val fence = mapFenceLineOf(fenceBlock) ?: return null
    if (view == null) {
        return mapSettingRemove(fence, "view") { it.view == null }
    }
    val normalized = normalizeNoteeMapView(view)
    return mapSettingWrite(fence, "view", formatNoteeMapView(normalized)) { it.view == normalized }
}

// ---- BODY STEP WRITERS (add, update, delete, reorder, photos) ----

fun noteeMapAddStopWrite(fenceBlock: String, stop: NoteeMapStop): List<NoteeEdit>? {
    val body = mapBodyRangeOf(fenceBlock) ?: return null
    val nl = detectMapNewline(fenceBlock)
    val formatted = formatNoteeMapStopBlock(stop, newline = nl)
    val existing = fenceBlock.substring(body.first, body.last)
    val hasContent = existing.any { !it.isWhitespace() }
    val needsBlankSep = hasContent && ('\n' in formatted || '\r' in formatted)
    val insertText = when {
        !hasContent -> "$formatted$nl"
        existing.endsWith("$nl$nl") -> "$formatted$nl"
        existing.endsWith('\n') || existing.endsWith('\r') -> if (needsBlankSep) "$nl$formatted$nl" else "$formatted$nl"
        else -> if (needsBlankSep) "$nl$nl$formatted$nl" else "$nl$formatted$nl"
    }
    return listOf(NoteeEdit(body.last, body.last, insertText))
}

fun noteeMapUpdateStopWrite(fenceBlock: String, bodyLineIndex: Int, updated: NoteeMapStop): List<NoteeEdit>? {
    val span = mapBodyStepSpan(fenceBlock, bodyLineIndex) ?: return null
    val nl = detectMapNewline(fenceBlock)
    val replacement = formatNoteeMapStopBlock(updated, newline = nl)
    if (fenceBlock.substring(span.first, span.last) == replacement) return null
    return listOf(NoteeEdit(span.first, span.last, replacement))
}

fun noteeMapDeleteStopWrite(fenceBlock: String, bodyLineIndex: Int): List<NoteeEdit>? {
    val body = mapBodyRangeOf(fenceBlock) ?: return null
    val span = mapBodyStepSpan(fenceBlock, bodyLineIndex) ?: return null
    var removeStart = span.first
    var removeEnd = skipOneNewline(fenceBlock, span.last, body.last)
    // Collapse an adjacent blank separator line so deleting a YAML step never leaves double blank lines
    if (removeEnd < body.last && isBlankLineAt(fenceBlock, removeEnd, body.last)) {
        removeEnd = skipBlankLine(fenceBlock, removeEnd, body.last)
    } else if (removeStart > body.first && isPrecededByBlankLine(fenceBlock, removeStart, body.first)) {
        removeStart = backOverPrecedingBlankLine(fenceBlock, removeStart, body.first)
    }
    return listOf(NoteeEdit(removeStart, removeEnd, ""))
}

fun noteeMapReorderStopWrite(fenceBlock: String, fromBodyLineIndex: Int, toBodyLineIndex: Int): List<NoteeEdit>? {
    if (fromBodyLineIndex == toBodyLineIndex) return null
    val spanA = mapBodyStepSpan(fenceBlock, fromBodyLineIndex) ?: return null
    val spanB = mapBodyStepSpan(fenceBlock, toBodyLineIndex) ?: return null
    val textA = fenceBlock.substring(spanA.first, spanA.last)
    val textB = fenceBlock.substring(spanB.first, spanB.last)
    return if (spanA.first < spanB.first) {
        listOf(NoteeEdit(spanA.first, spanA.last, textB), NoteeEdit(spanB.first, spanB.last, textA))
    } else {
        listOf(NoteeEdit(spanB.first, spanB.last, textA), NoteeEdit(spanA.first, spanA.last, textB))
    }
}

// ---- INTERNAL HELPERS ----

internal fun mapBodyRangeOf(fenceBlock: String): IntRange? {
    if (mapFenceLineOf(fenceBlock) == null) return null
    var firstEnd = 0
    while (!isNoteeLineEnd(fenceBlock, firstEnd)) firstEnd++
    if (firstEnd >= fenceBlock.length) return null
    val bodyStart = if (fenceBlock.startsWith("\r\n", firstEnd)) firstEnd + 2 else firstEnd + 1
    // Find closing fence line (last line starting with ```)
    var lastLineStart = fenceBlock.length
    while (lastLineStart > bodyStart && (fenceBlock[lastLineStart - 1] == '\n' || fenceBlock[lastLineStart - 1] == '\r')) {
        lastLineStart--
    }
    while (lastLineStart > bodyStart && fenceBlock[lastLineStart - 1] != '\n' && fenceBlock[lastLineStart - 1] != '\r') {
        lastLineStart--
    }
    val closing = fenceBlock.substring(lastLineStart).trimNoteeSpaces()
    if (!closing.startsWith("```")) return null
    return bodyStart..lastLineStart
}

// Returns the exact char span (excluding trailing newline) of the step whose header sits at
// bodyLineIndex: single line for legacy pipe rows, or header + all indented child lines for YAML.
internal fun mapBodyStepSpan(fenceBlock: String, bodyLineIndex: Int): IntRange? {
    if (bodyLineIndex < 0) return null
    val body = mapBodyRangeOf(fenceBlock) ?: return null
    val lineSpans = ArrayList<IntRange>()
    var pos = body.first
    while (pos < body.last) {
        var lineEnd = pos
        while (lineEnd < body.last && !isNoteeLineEnd(fenceBlock, lineEnd)) lineEnd++
        lineSpans += pos..lineEnd
        pos = skipOneNewline(fenceBlock, lineEnd, body.last)
    }
    if (bodyLineIndex !in lineSpans.indices) return null
    val headerSpan = lineSpans[bodyLineIndex]
    val headerText = fenceBlock.substring(headerSpan.first, headerSpan.last)
    if (headerText.isBlank() || isMapIndentedLine(headerText)) return null
    // Legacy pipe step is always a single line
    val stripped = headerText.trimNoteeSpaces().removePrefix("- ").removePrefix("* ").removePrefix("• ")
    if (hasUnescapedPipeIn(stripped)) return headerSpan

    var stepEnd = headerSpan.last
    var i = bodyLineIndex + 1
    while (i < lineSpans.size) {
        val childSpan = lineSpans[i]
        val childText = fenceBlock.substring(childSpan.first, childSpan.last)
        if (!isMapIndentedLine(childText)) break
        if (childText.isNotBlank()) stepEnd = childSpan.last
        i++
    }
    return headerSpan.first..stepEnd
}

private fun hasUnescapedPipeIn(text: String): Boolean {
    var i = 0
    while (i < text.length) {
        val ch = text[i]
        if (ch == '\\' && i + 1 < text.length) { i += 2; continue }
        if (ch == '|') return true
        i++
    }
    return false
}

private fun skipOneNewline(text: String, pos: Int, limit: Int): Int = when {
    pos + 1 < limit && text[pos] == '\r' && text[pos + 1] == '\n' -> pos + 2
    pos < limit && (text[pos] == '\n' || text[pos] == '\r') -> pos + 1
    else -> pos
}

private fun isBlankLineAt(text: String, pos: Int, limit: Int): Boolean {
    var p = pos
    while (p < limit && !isNoteeLineEnd(text, p)) {
        if (!text[p].isWhitespace()) return false
        p++
    }
    return true
}

private fun skipBlankLine(text: String, pos: Int, limit: Int): Int {
    var p = pos
    while (p < limit && !isNoteeLineEnd(text, p)) p++
    return skipOneNewline(text, p, limit)
}

private fun isPrecededByBlankLine(text: String, pos: Int, minStart: Int): Boolean {
    if (pos <= minStart) return false
    var p = pos
    if (p > minStart && text[p - 1] == '\n') p--
    if (p > minStart && text[p - 1] == '\r') p--
    while (p > minStart && text[p - 1] != '\n' && text[p - 1] != '\r') {
        if (!text[p - 1].isWhitespace()) return false
        p--
    }
    return true
}

private fun backOverPrecedingBlankLine(text: String, pos: Int, minStart: Int): Int {
    var p = pos
    if (p > minStart && text[p - 1] == '\n') p--
    if (p > minStart && text[p - 1] == '\r') p--
    while (p > minStart && text[p - 1] != '\n' && text[p - 1] != '\r') p--
    return p
}

private fun detectMapNewline(text: String): String = if ("\r\n" in text) "\r\n" else "\n"

private fun mapSettingWrite(
    fence: MapFenceLine,
    name: String,
    value: String,
    isRead: (NoteeMapSettings) -> Boolean,
): List<NoteeEdit>? {
    val open = fence.settingsOpen
    val current = fence.attributes?.valueOf(name)
    val edit = when {
        current != null -> NoteeEdit(current.start, current.end, value)
        open != null -> {
            val close = fence.contentEnd - 1
            val isRightAfterAnother = fence.line[close - 1] != '{' && !fence.line[close - 1].isNoteeSpace()
            NoteeEdit(close, close, (if (isRightAfterAnother) " " else "") + "$name=$value")
        }
        else -> NoteeEdit(fence.contentEnd, fence.contentEnd, " {$name=$value}")
    }
    if (current?.typed == value) return null
    return listOf(edit).checked(fence) { isRead(it.settings) && it.kind == fence.kind && it.title == fence.title }
}

private fun mapSettingRemove(
    fence: MapFenceLine,
    name: String,
    isRead: (NoteeMapSettings) -> Boolean,
): List<NoteeEdit>? {
    val open = fence.settingsOpen ?: return null
    val attrs = fence.attributes ?: return null
    val target = attrs.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: return null
    val attrEnd = target.value?.end ?: (target.start + target.name.length)
    val close = fence.contentEnd - 1

    val edit = if (attrs.size == 1) {
        NoteeEdit(fence.titleEnd, fence.contentEnd, "")
    } else {
        var afterSpaces = attrEnd
        while (afterSpaces < close && fence.line[afterSpaces].isNoteeSpace()) afterSpaces++
        if (afterSpaces < close) {
            // Another attribute follows: remove this attribute and the trailing spaces before the next one
            NoteeEdit(target.start, afterSpaces, "")
        } else {
            // Last attribute before '}': also trim preceding spaces after the previous attribute
            var beforeSpaces = target.start
            while (beforeSpaces > open + 1 && fence.line[beforeSpaces - 1].isNoteeSpace()) beforeSpaces--
            NoteeEdit(beforeSpaces, attrEnd, "")
        }
    }
    return listOf(edit).checked(fence) { isRead(it.settings) && it.kind == fence.kind && it.title == fence.title }
}

private fun List<NoteeEdit>.checked(fence: MapFenceLine, isRead: (MapFenceLine) -> Boolean): List<NoteeEdit>? {
    val line = asReversed().fold(fence.line) { text, edit -> text.replaceRange(edit.start, edit.end, edit.text) }
    return takeIf { mapFenceLineOf(line)?.let(isRead) == true }
}

private class MapFenceLine(
    val line: String,
    val wordStart: Int,
    val wordEnd: Int,
    val titleEnd: Int,
    val contentEnd: Int,
    val settingsOpen: Int?,
    val attributes: List<NoteeAttribute>?,
) {
    val word get() = line.substring(wordStart, wordEnd)
    val kind get() = noteeMapKindOf(word)
    val title get() = noteeMapTitleOf(line.substring(wordEnd, contentEnd).trimNoteeSpaces())
    val settings get() = readNoteeMapSettings(line.substring(wordEnd, contentEnd).trimNoteeSpaces())
}

private fun mapFenceLineOf(block: String): MapFenceLine? {
    var lineEnd = 0
    while (!isNoteeLineEnd(block, lineEnd)) lineEnd++
    val line = block.substring(0, lineEnd)
    var wordStart = 0
    while (wordStart < line.length && line[wordStart] == '`') wordStart++
    if (wordStart < 3 || '`' in line.substring(wordStart)) return null
    while (wordStart < line.length && line[wordStart].isNoteeSpace()) wordStart++
    var wordEnd = wordStart
    while (wordEnd < line.length && !line[wordEnd].isNoteeSpace()) wordEnd++
    if (noteeMapKindOf(line.substring(wordStart, wordEnd)) == null) return null
    var contentEnd = line.length
    while (contentEnd > wordEnd && line[contentEnd - 1].isNoteeSpace()) contentEnd--

    val open = line.lastIndexOf('{', contentEnd - 1).takeIf { it > wordEnd && isNoteeAttributes(line, it, contentEnd) }
    var titleEnd = open ?: contentEnd
    while (titleEnd > wordEnd && line[titleEnd - 1].isNoteeSpace()) titleEnd--
    val attributes = open?.let { readNoteeAttributes(line, it, contentEnd) }
    return MapFenceLine(line, wordStart, wordEnd, titleEnd, contentEnd, open, attributes)
}

private fun mapSettingsOf(fenceTitle: String): List<NoteeAttribute>? {
    val open = fenceTitle.lastIndexOf('{')
    if (open < 0 || !isNoteeAttributes(fenceTitle, open, fenceTitle.length)) return null
    return readNoteeAttributes(fenceTitle, open, fenceTitle.length)
}

private fun List<NoteeAttribute>.valueOf(name: String): NoteeValue? =
    firstOrNull { it.value != null && it.name.equals(name, ignoreCase = true) }?.value

private fun List<NoteeAttribute>.boolOf(name: String, default: Boolean): Boolean =
    when (valueOf(name)?.text?.trimNoteeSpaces()?.lowercase()) {
        "on", "true", "1", "yes" -> true
        "off", "false", "0", "no" -> false
        else -> default
    }

private fun List<NoteeAttribute>.boolOfAny(names: List<String>, default: Boolean): Boolean {
    for (name in names) {
        val raw = valueOf(name)?.text?.trimNoteeSpaces()?.lowercase() ?: continue
        return when (raw) {
            "on", "true", "1", "yes" -> true
            "off", "false", "0", "no" -> false
            else -> default
        }
    }
    return default
}
