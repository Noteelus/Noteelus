package com.melanoxy.noteelus.core.notee

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.melanoxy.noteelus.core.resources.Res

// Hybrid city & country search engine for NoteeMap:
// 1) Local embedded index (places_index.bin: ~7 460 Natural Earth cities & countries, 0 ms offline).
// 2) On-demand free online Photon (Komoot/OSM) geocoding fallback via Noteelus's existing NoteeApiFetcher.

data class MapPlace(
    val name: String,
    val iso: String,
    val lat: Double,
    val lon: Double,
    val isCountry: Boolean = false,
    val isCapital: Boolean = false,
    val altNames: String = "",
    val countryLabel: String = "",
    val isOnlineResult: Boolean = false,
) {
    internal val normalizedName: String = normalizePlaceText(name)
    internal val normalizedAlts: List<String> =
        if (altNames.isEmpty()) emptyList() else altNames.split('|').map(::normalizePlaceText).filter { it.isNotEmpty() }
}

class MapPlaceIndex(val entries: List<MapPlace>) {
    private val exactByNorm: Map<String, MapPlace> = buildMap {
        // Entries are pre-sorted descending by relevance/population, so first hit wins.
        for (entry in this@MapPlaceIndex.entries) {
            if (entry.normalizedName.isNotEmpty() && entry.normalizedName !in this) {
                put(entry.normalizedName, entry)
            }
            for (alt in entry.normalizedAlts) {
                if (alt !in this) put(alt, entry)
            }
        }
    }

    // Resolves a hand-typed place name (e.g. "- Tokyo" or "- Japon") offline.
    fun resolveName(query: String): MapPlace? {
        val norm = normalizePlaceText(query)
        if (norm.isEmpty()) return null
        exactByNorm[norm]?.let { return it }
        // Fallback: prefix match on primary name when unambiguous (>= 3 chars)
        if (norm.length >= 3) {
            return entries.firstOrNull { it.normalizedName.startsWith(norm) }
        }
        return null
    }

    // Instant accent-folded search ranking exact -> prefix -> word-start -> substring.
    fun search(query: String, limit: Int = 8, countryNameOf: (String) -> String = { it }): List<MapPlace> {
        val norm = normalizePlaceText(query)
        if (norm.isEmpty()) {
            return entries.asSequence().filter { !it.isCountry || it.iso in FEATURED_DEFAULT_ISOS }.take(limit).toList()
        }
        val exact = ArrayList<MapPlace>(4)
        val prefix = ArrayList<MapPlace>(limit)
        val altPrefix = ArrayList<MapPlace>(limit)
        val contains = ArrayList<MapPlace>(limit)

        for (entry in entries) {
            val n = entry.normalizedName
            val cNorm = if (entry.iso.isNotEmpty()) normalizePlaceText(countryNameOf(entry.iso)) else ""
            when {
                n == norm || entry.normalizedAlts.any { it == norm } -> exact += entry
                n.startsWith(norm) -> if (prefix.size < limit) prefix += entry
                entry.normalizedAlts.any { it.startsWith(norm) } -> if (altPrefix.size < limit) altPrefix += entry
                n.contains(norm) || entry.normalizedAlts.any { it.contains(norm) } || (cNorm.isNotEmpty() && cNorm.startsWith(norm)) ->
                    if (contains.size < limit) contains += entry
            }
            if (exact.size + prefix.size >= limit * 2 && norm.length >= 2) {
                // Entries are already sorted by population/relevance; stop scanning once top buckets are full
                if (exact.size + prefix.size >= limit) break
            }
        }
        return (exact + prefix + altPrefix + contains).distinctBy { "${it.name}:${it.iso}:${it.isCountry}" }.take(limit)
    }

    companion object {
        val Empty = MapPlaceIndex(emptyList())
        private val FEATURED_DEFAULT_ISOS = setOf("FR", "JP", "IT", "ES", "GB", "US", "KR", "PT", "IS", "CA")
    }
}

object NoteeMapPlaces {
    private val mutex = Mutex()
    @kotlin.concurrent.Volatile
    private var cached: MapPlaceIndex? = null

    fun cachedOrNull(): MapPlaceIndex? = cached

    suspend fun load(): MapPlaceIndex {
        cached?.let { return it }
        return mutex.withLock {
            cached?.let { return it }
            val bytes = Res.readBytes("files/map/places_index.bin")
            decodeMapPlaceIndex(bytes).also { cached = it }
        }
    }
}

internal fun decodeMapPlaceIndex(bytes: ByteArray): MapPlaceIndex {
    if (bytes.size < 6 ||
        bytes[0] != 'N'.code.toByte() || bytes[1] != 'M'.code.toByte() ||
        bytes[2] != 'P'.code.toByte() || bytes[3] != '1'.code.toByte()
    ) return MapPlaceIndex.Empty

    val r = BinReader(bytes, 4)
    val count = r.u16()
    val entries = ArrayList<MapPlace>(count)
    repeat(count) {
        if (r.remaining < 13) return@repeat
        val flags = r.u8()
        val iso = r.ascii(2).trim().uppercase()
        val lat = r.i32() / 10000.0
        val lon = r.i32() / 10000.0
        val name = r.utf8(r.u8())
        val alt = r.utf8(r.u8())
        entries += MapPlace(
            name = name,
            iso = iso,
            lat = lat,
            lon = lon,
            isCountry = (flags and 1) != 0,
            isCapital = (flags and 2) != 0,
            altNames = alt,
        )
    }
    return MapPlaceIndex(entries)
}

// On-demand free online geocoder via Photon (Komoot / OpenStreetMap, no API key required).
// Reuses Noteelus's existing NoteeApiFetcher so it works across Desktop, Android, iOS & mock tests.
suspend fun searchOnlinePlaces(
    query: String,
    fetcher: NoteeApiFetcher,
    lang: String = "fr",
    limit: Int = 6,
): List<MapPlace> {
    val trimmed = query.trim()
    if (trimmed.length < 2) return emptyList()
    val encoded = percentEncodeQuery(trimmed)
    val photonLang = if (lang.startsWith("fr", ignoreCase = true)) "fr" else "en"
    val url = "https://photon.komoot.io/api/?q=$encoded&limit=$limit&lang=$photonLang"
    val request = NoteeApiRequest(
        name = "map_geocode",
        host = "photon.komoot.io",
        url = url,
        headers = listOf("User-Agent" to "Noteelus/1.0"),
    )
    val answer = fetcher.get(request) as? NoteeApiFetch.Answer ?: return emptyList()
    return parsePhotonResponse(answer.text)
}

internal fun parsePhotonResponse(jsonText: String): List<MapPlace> {
    val root = runCatching { Json.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return emptyList()
    val features = root["features"] as? JsonArray ?: return emptyList()
    val out = ArrayList<MapPlace>(features.size)
    val seen = HashSet<String>()
    for (el in features) {
        val obj = el as? JsonObject ?: continue
        val props = obj["properties"] as? JsonObject ?: continue
        val geom = obj["geometry"] as? JsonObject ?: continue
        val coords = geom["coordinates"] as? JsonArray ?: continue
        if (coords.size < 2) continue
        val lon = coords[0].jsonPrimitive.doubleOrNull ?: continue
        val lat = coords[1].jsonPrimitive.doubleOrNull ?: continue
        val name = props["name"]?.jsonPrimitive?.content?.trim().orEmpty()
        if (name.isEmpty()) continue
        val iso = props["countrycode"]?.jsonPrimitive?.content?.trim()?.uppercase().orEmpty()
        val country = props["country"]?.jsonPrimitive?.content?.trim().orEmpty()
        val state = props["state"]?.jsonPrimitive?.content?.trim().orEmpty()
        val type = props["type"]?.jsonPrimitive?.content?.trim().orEmpty()
        val dedup = "${name.lowercase()}:$iso:${(lat * 20).toInt()}:${(lon * 20).toInt()}"
        if (!seen.add(dedup)) continue
        val subtitle = listOfNotNull(state.takeIf { it.isNotEmpty() && !it.equals(name, ignoreCase = true) }, country.takeIf { it.isNotEmpty() }).joinToString(", ")
        out += MapPlace(
            name = name,
            iso = iso,
            lat = lat,
            lon = lon,
            isCountry = type == "country",
            countryLabel = subtitle,
            isOnlineResult = true,
        )
    }
    return out
}

private fun percentEncodeQuery(text: String): String {
    val bytes = text.encodeToByteArray()
    val sb = StringBuilder(bytes.size * 2)
    for (b in bytes) {
        val c = b.toInt() and 0xFF
        when {
            c in 'A'.code..'Z'.code || c in 'a'.code..'z'.code || c in '0'.code..'9'.code || c == '-'.code || c == '_'.code || c == '.'.code -> sb.append(c.toChar())
            c == ' '.code -> sb.append("%20")
            else -> {
                sb.append('%')
                sb.append("0123456789ABCDEF"[c shr 4])
                sb.append("0123456789ABCDEF"[c and 0x0F])
            }
        }
    }
    return sb.toString()
}

// Pure commonMain accent/diacritic folding for instant French & international city/country search.
internal fun normalizePlaceText(text: String): String {
    val sb = StringBuilder(text.length)
    var prevSpace = true
    for (ch in text.lowercase()) {
        val mapped = when (ch) {
            'à', 'á', 'â', 'ã', 'ä', 'å', 'ā', 'ă', 'ą' -> 'a'
            'ç', 'ć', 'č', 'ĉ' -> 'c'
            'è', 'é', 'ê', 'ë', 'ē', 'ĕ', 'ę', 'ě' -> 'e'
            'ì', 'í', 'î', 'ï', 'ī', 'ĭ', 'į', 'ı' -> 'i'
            'ñ', 'ń', 'ň', 'ņ' -> 'n'
            'ò', 'ó', 'ô', 'õ', 'ö', 'ø', 'ō', 'ŏ' -> 'o'
            'ù', 'ú', 'û', 'ü', 'ū', 'ŭ', 'ů' -> 'u'
            'ý', 'ÿ' -> 'y'
            'ž', 'ź', 'ż' -> 'z'
            'š', 'ś', 'ş' -> 's'
            'ł' -> 'l'
            'đ', 'ð' -> 'd'
            'œ' -> { sb.append("oe"); prevSpace = false; continue }
            'æ' -> { sb.append("ae"); prevSpace = false; continue }
            'ß' -> { sb.append("ss"); prevSpace = false; continue }
            '-', '\'', '’', ',', '.', '/', '_' -> ' '
            else -> ch
        }
        if (mapped.isWhitespace()) {
            if (!prevSpace) {
                sb.append(' ')
                prevSpace = true
            }
        } else {
            sb.append(mapped)
            prevSpace = false
        }
    }
    return sb.toString().trim()
}
