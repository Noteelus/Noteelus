package com.melanoxy.noteelus.notee

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

// A ```map, ```map-3d or ```map-2d fence: the title and {settings} on its fence line, then journey
// steps in light YAML outline syntax (canonical):
//   - Kyoto
//     date: 2026-04-07
//     mode: land
//     Fushimi Inari au lever du jour.
//     ![Torii](uuid.jpg)
// Also accepts the legacy single-line pipe syntax for full backward compatibility:
//   - Kyoto | 35.0116, 135.7681 | JP | 2026-04-07 | land | Fushimi Inari | ![Torii](uuid.jpg)
// Hand-typed minimal lines such as "- Tokyo" resolve their coordinates offline via MapPlaceIndex.

val NOTEE_MAP_FENCES = setOf("map", "map-3d", "map-2d")

fun noteeMapKindOf(language: String): String? = when (language.lowercase()) {
    "map", "map-3d" -> "3d"
    "map-2d" -> "2d"
    else -> null
}

fun noteeMapTitleOf(fenceTitle: String): String = fenceTitle.withoutNoteeSettings()

enum class NoteeMapStyle(val token: String) {
    Dots("dots"),
    Wireframe("wireframe");

    companion object {
        fun fromToken(value: String?): NoteeMapStyle = when (value?.lowercase()) {
            "wireframe", "filaire", "blueprint" -> Wireframe
            else -> Dots
        }
    }
}

enum class NoteeMapTransport(val token: String) {
    Auto("auto"),
    Flight("flight"),
    Land("land"),
    Boat("boat"),
    Walk("walk");

    companion object {
        fun fromToken(value: String?): NoteeMapTransport? = when (value?.trim()?.lowercase()) {
            "auto" -> Auto
            "flight", "plane", "avion", "air" -> Flight
            "land", "car", "train", "bus", "voiture", "route", "road", "rail" -> Land
            "boat", "ferry", "ship", "bateau", "sea" -> Boat
            "walk", "hike", "foot", "marche", "pied", "bike", "velo", "vélo" -> Walk
            else -> null
        }
    }
}

enum class NoteeMapUnit(val token: String) {
    Km("km"),
    Mi("mi");

    companion object {
        fun fromToken(value: String?): NoteeMapUnit =
            if (value.equals("mi", ignoreCase = true) || value.equals("miles", ignoreCase = true)) Mi else Km
    }
}

enum class NoteeMapTimelineMode(val token: String) {
    Full("full"),
    Minimal("minimal"),
    Off("off");

    val isVisible: Boolean get() = this != Off

    companion object {
        fun fromToken(value: String?): NoteeMapTimelineMode? = when (value?.trim()?.lowercase()) {
            "off", "false", "0", "no", "none", "hidden" -> Off
            "minimal", "compact", "side", "mini" -> Minimal
            "full", "editorial", "cards", "on", "true", "1", "yes" -> Full
            else -> null
        }
    }
}

data class NoteeMapPhotoRef(
    val alt: String,
    val dest: String,
)

data class NoteeMapStop(
    val name: String,
    val lat: Double,
    val lon: Double,
    val iso: String = "",
    val date: String = "",
    val transport: NoteeMapTransport = NoteeMapTransport.Auto,
    val note: String = "",
    val photos: List<NoteeMapPhotoRef> = emptyList(),
    // 0-based line range inside the fence body, used for surgical step edits
    val bodyLineIndex: Int = -1,
    val bodyEndLineIndex: Int = bodyLineIndex,
    val isAutoResolved: Boolean = false,
)

data class NoteeMapUnresolved(
    val name: String,
    val bodyLineIndex: Int,
    val bodyEndLineIndex: Int = bodyLineIndex,
)

data class NoteeMapStats(
    val totalKm: Double,
    val legKm: List<Double>,
    val cumulativeKm: List<Double>,
    val visitedCountryIsos: List<String>,
    val durationDays: Int?,
)

data class NoteeMapParsed(
    val stops: List<NoteeMapStop>,
    val unresolved: List<NoteeMapUnresolved>,
    val stats: NoteeMapStats,
)

private val COORD_PAIR = Regex("""^\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*$""")
private val ISO_A2 = Regex("""^[A-Z]{2}$""")
private val ISO_DATE = Regex("""^(\d{4})-(\d{2})-(\d{2})$""")

internal val NOTEE_MAP_YAML_KEYS = setOf(
    "date", "mode", "transport", "coords", "coord", "gps", "latlon", "pays", "country", "iso", "note", "desc", "description",
)

internal fun isMapIndentedLine(rawLine: String): Boolean =
    rawLine.isNotEmpty() && (rawLine[0] == ' ' || rawLine[0] == '\t')

internal fun isMapStepHeaderLine(rawLine: String): Boolean {
    if (rawLine.isBlank()) return false
    if (isMapIndentedLine(rawLine)) return false
    return true
}

internal fun parseMapYamlKeyValue(trimmedContent: String): Pair<String, String>? {
    val colon = trimmedContent.indexOf(':')
    if (colon <= 0) return null
    val key = trimmedContent.substring(0, colon).trim().lowercase()
    if (key !in NOTEE_MAP_YAML_KEYS) return null
    val value = trimmedContent.substring(colon + 1).trimNoteeSpaces()
    return key to value
}

fun readNoteeMap(
    body: String,
    resolvePlace: (String) -> MapPlace? = { NoteeMapPlaces.cachedOrNull()?.resolveName(it) },
    findCountryIso: (lon: Double, lat: Double) -> String = { lon, lat ->
        NoteeMapWorldData.cachedOrNull()?.findCountryIso(lon.toFloat(), lat.toFloat()).orEmpty()
    },
): NoteeMapParsed {
    val stops = mutableListOf<NoteeMapStop>()
    val unresolved = mutableListOf<NoteeMapUnresolved>()
    val lines = body.lines()

    var lineIdx = 0
    while (lineIdx < lines.size) {
        val rawLine = lines[lineIdx]
        val trimmed = rawLine.trimNoteeSpaces()
        if (trimmed.isEmpty()) {
            lineIdx++
            continue
        }
        // Orphan indented lines with no preceding step are ignored gracefully
        if (isMapIndentedLine(rawLine)) {
            lineIdx++
            continue
        }
        val stripped = stripMapBullet(trimmed)
        if (stripped.isEmpty()) {
            lineIdx++
            continue
        }

        val startIdx = lineIdx
        var endIdx = lineIdx

        var lat: Double? = null
        var lon: Double? = null
        var iso = ""
        var date = ""
        var transport = NoteeMapTransport.Auto
        val notes = mutableListOf<String>()
        val photos = mutableListOf<NoteeMapPhotoRef>()
        val name: String

        if (hasUnescapedPipe(stripped)) {
            // Legacy single-line pipe format: - Kyoto | 35.0116, 135.7681 | JP | 2026-04-07 | land | Note | ![alt](dest)
            val parts = splitMapFields(stripped)
            name = parts.firstOrNull()?.trimNoteeSpaces().orEmpty()
            for (i in 1 until parts.size) {
                val part = parts[i].trimNoteeSpaces()
                if (part.isEmpty()) continue
                val coordMatch = COORD_PAIR.matchEntire(part)
                if (lat == null && coordMatch != null) {
                    val parsedLat = coordMatch.groupValues[1].toDoubleOrNull()
                    val parsedLon = coordMatch.groupValues[2].toDoubleOrNull()
                    if (parsedLat != null && parsedLon != null && parsedLat in -90.0..90.0 && parsedLon in -180.0..180.0) {
                        lat = parsedLat
                        lon = parsedLon
                        continue
                    }
                }
                if (iso.isEmpty() && ISO_A2.matches(part)) {
                    iso = part
                    continue
                }
                if (date.isEmpty() && isValidIsoDate(part)) {
                    date = part
                    continue
                }
                val parsedTransport = NoteeMapTransport.fromToken(part)
                if (parsedTransport != null && transport == NoteeMapTransport.Auto) {
                    transport = parsedTransport
                    continue
                }
                val embeds = if ("![" in part) readNoteeEmbeds(part) else null
                if (embeds != null) {
                    embeds.forEach { embed ->
                        photos += NoteeMapPhotoRef(alt = embed.alt, dest = embed.dest)
                    }
                    continue
                }
                notes += part
            }
            lineIdx++
        } else {
            // Canonical Light YAML multi-line format:
            //   - Tokyo
            //     date: 2026-04-02
            //     mode: flight
            //     Free note text
            //     ![Alt](uuid.jpg)
            name = stripped
            lineIdx++
            while (lineIdx < lines.size) {
                val childRaw = lines[lineIdx]
                if (!isMapIndentedLine(childRaw)) break
                val content = childRaw.trimNoteeSpaces()
                if (content.isEmpty()) {
                    lineIdx++
                    continue
                }
                endIdx = lineIdx
                val kv = parseMapYamlKeyValue(content)
                if (kv != null) {
                    val (key, value) = kv
                    when (key) {
                        "date" -> if (date.isEmpty() && isValidIsoDate(value)) date = value
                        "mode", "transport" -> NoteeMapTransport.fromToken(value)?.let { transport = it }
                        "coords", "coord", "gps", "latlon" -> {
                            val coordMatch = COORD_PAIR.matchEntire(value)
                            if (coordMatch != null) {
                                val parsedLat = coordMatch.groupValues[1].toDoubleOrNull()
                                val parsedLon = coordMatch.groupValues[2].toDoubleOrNull()
                                if (parsedLat != null && parsedLon != null && parsedLat in -90.0..90.0 && parsedLon in -180.0..180.0) {
                                    lat = parsedLat
                                    lon = parsedLon
                                }
                            }
                        }
                        "pays", "country", "iso" -> {
                            val upper = value.uppercase()
                            if (ISO_A2.matches(upper)) iso = upper
                        }
                        "note", "desc", "description" -> if (value.isNotEmpty()) notes += value
                    }
                } else {
                    val embeds = if ("![" in content) readNoteeEmbeds(content) else null
                    if (embeds != null) {
                        embeds.forEach { embed ->
                            photos += NoteeMapPhotoRef(alt = embed.alt, dest = embed.dest)
                        }
                    } else {
                        notes += content
                    }
                }
                lineIdx++
            }
        }

        if (name.isEmpty()) continue

        var autoResolved = false
        if (lat == null || lon == null) {
            val place = resolvePlace(name)
            if (place != null) {
                lat = place.lat
                lon = place.lon
                if (iso.isEmpty()) iso = place.iso
                autoResolved = true
            } else {
                unresolved += NoteeMapUnresolved(name = name, bodyLineIndex = startIdx, bodyEndLineIndex = endIdx)
                continue
            }
        }
        if (iso.isEmpty()) {
            iso = findCountryIso(lon, lat)
        }
        val joinedNote = if (hasUnescapedPipe(stripped)) notes.joinToString(" · ") else notes.joinToString("\n")
        stops += NoteeMapStop(
            name = name,
            lat = lat,
            lon = lon,
            iso = iso,
            date = date,
            transport = transport,
            note = joinedNote,
            photos = photos,
            bodyLineIndex = startIdx,
            bodyEndLineIndex = endIdx,
            isAutoResolved = autoResolved,
        )
    }

    return NoteeMapParsed(
        stops = stops,
        unresolved = unresolved,
        stats = computeNoteeMapStats(stops),
    )
}

fun formatNoteeMapStopBlock(
    stop: NoteeMapStop,
    newline: String = "\n",
    omitResolvedCoords: Boolean = true,
    resolvePlace: (String) -> MapPlace? = { NoteeMapPlaces.cachedOrNull()?.resolveName(it) },
): String {
    val lines = mutableListOf<String>()
    val cleanName = stop.name.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ').replace("`", "").trim()
    lines += "- $cleanName"

    if (stop.date.isNotBlank()) {
        lines += "  date: ${stop.date.trim()}"
    }
    if (stop.transport != NoteeMapTransport.Auto) {
        lines += "  mode: ${stop.transport.token}"
    }

    val resolved = if (omitResolvedCoords && cleanName.isNotEmpty()) resolvePlace(cleanName) else null
    val matchesOfflineIndex = resolved != null &&
        haversineDistanceKm(resolved.lat, resolved.lon, stop.lat, stop.lon) <= 8.0
    if (!matchesOfflineIndex) {
        lines += "  coords: ${formatCoord(stop.lat)}, ${formatCoord(stop.lon)}"
        if (stop.iso.isNotBlank() && (resolved == null || !resolved.iso.equals(stop.iso.trim(), ignoreCase = true))) {
            lines += "  pays: ${stop.iso.trim().uppercase()}"
        }
    }

    if (stop.note.isNotBlank()) {
        stop.note.replace("\r\n", "\n").replace('\r', '\n').lines().forEach { rawNoteLine ->
            val trimmedNote = rawNoteLine.replace("`", "").trim()
            if (trimmedNote.isNotEmpty()) {
                val safeLine = if (parseMapYamlKeyValue(trimmedNote) != null || trimmedNote.startsWith("![")) {
                    "note: $trimmedNote"
                } else {
                    trimmedNote
                }
                lines += "  $safeLine"
            }
        }
    }
    stop.photos.forEach { photo ->
        lines += "  ![${noteeEscapedAlt(photo.alt)}](${photo.dest})"
    }
    return lines.joinToString(newline)
}

fun formatNoteeMapStopLine(stop: NoteeMapStop): String = formatNoteeMapStopBlock(stop)

private fun stripMapBullet(trimmed: String): String = when {
    trimmed.startsWith("- ") -> trimmed.substring(2).trimNoteeSpaces()
    trimmed.startsWith("* ") -> trimmed.substring(2).trimNoteeSpaces()
    trimmed.startsWith("• ") -> trimmed.substring(2).trimNoteeSpaces()
    else -> trimmed
}

private fun hasUnescapedPipe(text: String): Boolean {
    var i = 0
    while (i < text.length) {
        val ch = text[i]
        if (ch == '\\' && i + 1 < text.length) {
            i += 2
            continue
        }
        if (ch == '|') return true
        i++
    }
    return false
}

fun computeNoteeMapStats(stops: List<NoteeMapStop>): NoteeMapStats {
    if (stops.isEmpty()) {
        return NoteeMapStats(0.0, emptyList(), emptyList(), emptyList(), null)
    }
    val legs = ArrayList<Double>(stops.size)
    val cumulative = ArrayList<Double>(stops.size)
    legs += 0.0
    cumulative += 0.0
    var total = 0.0
    for (i in 1 until stops.size) {
        val d = haversineDistanceKm(stops[i - 1].lat, stops[i - 1].lon, stops[i].lat, stops[i].lon)
        total += d
        legs += d
        cumulative += total
    }
    val countries = LinkedHashSet<String>()
    stops.forEach { if (it.iso.isNotBlank()) countries += it.iso.uppercase() }

    val epochDays = stops.mapNotNull { parseIsoDateToEpochDay(it.date) }
    val duration = if (epochDays.isEmpty()) null else ((epochDays.max() - epochDays.min()).toInt() + 1).coerceAtLeast(1)

    return NoteeMapStats(
        totalKm = total,
        legKm = legs,
        cumulativeKm = cumulative,
        visitedCountryIsos = countries.toList(),
        durationDays = duration,
    )
}

fun haversineDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val dLat = (lat2 - lat1) * PI / 180.0
    val dLon = (lon2 - lon1) * PI / 180.0
    val s1 = sin(dLat / 2.0)
    val s2 = sin(dLon / 2.0)
    val h = s1 * s1 + cos(lat1 * PI / 180.0) * cos(lat2 * PI / 180.0) * s2 * s2
    return 6371.0 * 2.0 * atan2(sqrt(h.coerceIn(0.0, 1.0)), sqrt((1.0 - h).coerceIn(0.0, 1.0)))
}

fun formatMapDistance(km: Double, unit: NoteeMapUnit): String {
    val raw = if (unit == NoteeMapUnit.Mi) km * 0.621371 else km
    val rounded = round(raw).toLong().coerceAtLeast(0L)
    val digits = rounded.toString()
    if (digits.length <= 3) return digits
    val sb = StringBuilder(digits.length + 2)
    val firstGroup = digits.length % 3
    for (i in digits.indices) {
        if (i > 0 && (i - firstGroup) % 3 == 0) sb.append('\u202F')
        sb.append(digits[i])
    }
    return sb.toString()
}

// Extracts all photo embeds referenced inside ```map / ```map-3d / ```map-2d blocks in a note.
// Used by DriveAttachments (Drive sync, Vault encryption, ContainerBorder) and NoteFilesGallery
// so photos inside map widgets are never treated as orphaned.
fun noteeMapEmbedsIn(content: String): List<NoteeEmbed> {
    if ("![" !in content || "```" !in content) return emptyList()
    val result = mutableListOf<NoteeEmbed>()
    var inMapFence = false
    var fenceTicks = 0
    for (rawLine in content.lineSequence()) {
        val line = rawLine.removeSuffix("\r")
        val trimmed = line.trimStart { it.isNoteeSpace() }
        if (!inMapFence) {
            if (trimmed.startsWith("```")) {
                var ticks = 0
                while (ticks < trimmed.length && trimmed[ticks] == '`') ticks++
                val rest = trimmed.substring(ticks).trimStart { it.isNoteeSpace() }
                val lang = rest.takeWhile { !it.isNoteeSpace() }
                if (noteeMapKindOf(lang) != null) {
                    inMapFence = true
                    fenceTicks = ticks
                }
            }
        } else {
            if (trimmed.startsWith("```")) {
                var ticks = 0
                while (ticks < trimmed.length && trimmed[ticks] == '`') ticks++
                if (ticks >= fenceTicks && trimmed.substring(ticks).trimNoteeSpaces().isEmpty()) {
                    inMapFence = false
                    continue
                }
            }
            if ("![" !in line) continue
            val stripped = trimmed.removePrefix("- ").removePrefix("* ").removePrefix("• ")
            for (part in splitMapFields(stripped)) {
                val p = part.trimNoteeSpaces()
                if ("![" in p) {
                    readNoteeEmbeds(p)?.let { result += it }
                }
            }
        }
    }
    return result
}

private fun splitMapFields(line: String): List<String> {
    val fields = mutableListOf<String>()
    val cur = StringBuilder()
    var i = 0
    while (i < line.length) {
        val ch = line[i]
        if (ch == '\\' && i + 1 < line.length && line[i + 1] == '|') {
            cur.append('|')
            i += 2
            continue
        }
        if (ch == '|') {
            fields += cur.toString()
            cur.setLength(0)
            i++
            continue
        }
        cur.append(ch)
        i++
    }
    fields += cur.toString()
    return fields
}

private fun formatCoord(value: Double): String {
    val scaled = round(value * 10000.0).toLong()
    val neg = scaled < 0
    val absVal = if (neg) -scaled else scaled
    val whole = absVal / 10000L
    val frac = (absVal % 10000L).toString().padStart(4, '0')
    return "${if (neg) "-" else ""}$whole.$frac"
}

private fun isValidIsoDate(text: String): Boolean = parseIsoDateToEpochDay(text) != null

// Pure Julian Day conversion for exact calendar duration in commonMain (no platform Date API needed)
internal fun parseIsoDateToEpochDay(text: String): Long? {
    val m = ISO_DATE.matchEntire(text.trim()) ?: return null
    val y = m.groupValues[1].toIntOrNull() ?: return null
    val mo = m.groupValues[2].toIntOrNull() ?: return null
    val d = m.groupValues[3].toIntOrNull() ?: return null
    if (y !in 1900..2200 || mo !in 1..12 || d !in 1..31) return null
    val a = (14 - mo) / 12
    val yy = y + 4800 - a
    val mm = mo + 12 * a - 3
    return d.toLong() + (153L * mm + 2L) / 5L + 365L * yy + yy / 4L - yy / 100L + yy / 400L - 32045L
}
