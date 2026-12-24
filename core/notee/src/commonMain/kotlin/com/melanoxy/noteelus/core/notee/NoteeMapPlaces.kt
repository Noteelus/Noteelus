package com.melanoxy.noteelus.core.notee

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.melanoxy.noteelus.core.resources.Res
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

// Hybrid city & country search engine for NoteeMap:
// 1) Local embedded index (places_index.bin, built by tools/map/build_places_index.py): the Natural Earth
//    cities & countries, then the GeoNames towns of 5,000 inhabitants and more (CC BY 4.0) and the French
//    communes of 2,000 and more (official list, Licence Ouverte).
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
    // A town of the second list, which older versions of the app do not have: a note always carries its
    // coordinates, or the stop would be missing on a device that is not up to date
    val isExtended: Boolean = false,
) {
    internal val normalizedName: String = normalizePlaceText(name)
    internal val normalizedAlts: List<String> =
        if (altNames.isEmpty()) emptyList() else altNames.split('|').map(::normalizePlaceText).filter { it.isNotEmpty() }
}

class MapPlaceIndex(val entries: List<MapPlace>) {
    private val core: List<MapPlace> = entries.filter { !it.isExtended }
    private val isos: Set<String> = entries.mapNotNullTo(HashSet()) { it.iso.ifEmpty { null } }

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

    // Resolves a hand-typed place name (e.g. "- Tokyo" or "- Japon") offline. The first list answers
    // before the second, whole words included ("Washington" is Washington, D.C.), so that a stop already
    // in a note stays where it is. Only the first list completes a name: a town of 5,000 inhabitants
    // that happens to start with the same letters would be a wrong guess.
    fun resolveName(query: String): MapPlace? {
        val norm = normalizePlaceText(query)
        if (norm.isEmpty()) return null
        val exact = exactByNorm[norm]
        if (norm.length < 3 || exact?.isExtended == false) return exact
        val words = "$norm "
        return core.firstOrNull { it.normalizedName.startsWith(words) }
            ?: exact
            ?: core.firstOrNull { it.normalizedName.startsWith(norm) }
    }

    // Instant accent-folded search ranking exact -> prefix -> other name -> substring or country.
    fun search(query: String, limit: Int = 8, countryNameOf: (String) -> String = { it }): List<MapPlace> {
        val norm = normalizePlaceText(query)
        if (norm.isEmpty()) {
            return entries.asSequence().filter { !it.isCountry || it.iso in FEATURED_DEFAULT_ISOS }.take(limit).toList()
        }
        val exact = ArrayList<MapPlace>(4)
        val prefix = ArrayList<MapPlace>(limit)
        val altPrefix = ArrayList<MapPlace>(limit)
        val contains = ArrayList<MapPlace>(limit)
        // Read once per search and not once per town: this runs at each key, on 66,000 towns
        val isosNamed = isos.filterTo(HashSet()) { normalizePlaceText(countryNameOf(it)).startsWith(norm) }

        // Entries are sorted by relevance, and all of them are read: the town whose name is exactly
        // what was typed can stand far behind the ones that only start with it
        for (entry in entries) {
            val name = entry.normalizedName
            val alts = entry.normalizedAlts
            when {
                name == norm || alts.any { it == norm } -> exact += entry
                name.startsWith(norm) -> if (prefix.size < limit) prefix += entry
                alts.any { it.startsWith(norm) } -> if (altPrefix.size < limit) altPrefix += entry
                contains.size < limit ->
                    if (entry.iso in isosNamed || name.contains(norm) || alts.any { it.contains(norm) }) contains += entry
            }
        }
        return (exact + prefix + altPrefix + contains).distinctBy { "${it.name}:${it.iso}:${it.isCountry}" }.take(limit)
    }

    // The town a point of the map or a photo is named after. A city of the first list stands for its
    // suburbs (a photo of Montmartre is of Paris, though Saint-Ouen is closer); elsewhere, the closest town.
    fun nearestCity(lat: Double, lon: Double, withinKm: Double): MapPlace? {
        val maxLat = withinKm / 110.0
        val maxLon = maxLat / cos(lat * PI / 180.0).coerceAtLeast(0.05)
        var best: MapPlace? = null
        var bestKm = withinKm
        var city: MapPlace? = null
        var cityKm = SUBURBS_KM
        for (entry in entries) {
            if (entry.isCountry || abs(entry.lat - lat) > maxLat || abs(entry.lon - lon) > maxLon) continue
            val km = haversineDistanceKm(lat, lon, entry.lat, entry.lon)
            if (km < bestKm) {
                bestKm = km
                best = entry
            }
            if (!entry.isExtended && km < cityKm) {
                cityKm = km
                city = entry
            }
        }
        return city ?: best
    }

    companion object {
        val Empty = MapPlaceIndex(emptyList())
        private const val SUBURBS_KM = 8.0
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
            withContext(Dispatchers.Default) { decodeMapPlaceIndex(bytes) }.also { cached = it }
        }
    }
}

// Format NMP2, written by tools/map/build_places_index.py: one column after the other
internal fun decodeMapPlaceIndex(bytes: ByteArray): MapPlaceIndex {
    if (bytes.size < 8 || bytes.decodeToString(0, 4) != "NMP2") return MapPlaceIndex.Empty

    val r = BinReader(bytes, 4)
    val count = r.i32()
    val flags = IntArray(count) { r.u8() }
    val isos = HashMap<String, String>() // one text per country, and not one per town
    val iso = Array(count) { r.ascii(2).trim().let { code -> isos.getOrPut(code) { code } } }
    val lat = IntArray(count) { r.i32() }
    val lon = IntArray(count) { r.i32() }
    val names = r.utf8(r.i32()).split('\n')
    val altNames = r.utf8(r.i32()).split('\n')
    return MapPlaceIndex(
        List(count) { i ->
            MapPlace(
                name = names[i],
                iso = iso[i],
                lat = lat[i] / 10000.0,
                lon = lon[i] / 10000.0,
                isCountry = (flags[i] and 1) != 0,
                isCapital = (flags[i] and 2) != 0,
                altNames = altNames[i],
                isExtended = (flags[i] and 4) != 0,
            )
        },
    )
}

// On-demand free online geocoder via Photon (Komoot / OpenStreetMap, no API key required).
// Reuses Noteelus's existing NoteeApiFetcher so it works across Desktop, Android, iOS & mock tests.
// Null when Photon gave no answer, which is not the same as a place it does not know.
suspend fun searchOnlinePlaces(
    query: String,
    fetcher: NoteeApiFetcher,
    lang: String = "fr",
    limit: Int = 6,
): List<MapPlace>? {
    val trimmed = query.trim()
    if (trimmed.length < 2) return emptyList()
    val encoded = percentEncodeQuery(trimmed)
    val photonLang = if (lang.startsWith("fr", ignoreCase = true)) "fr" else "en"
    // More than are shown: the streets and the bus stops of the same name often come first
    val url = "https://photon.komoot.io/api/?q=$encoded&limit=${limit * 3}&lang=$photonLang"
    val request = NoteeApiRequest(
        name = "map_geocode",
        host = "photon.komoot.io",
        url = url,
        headers = listOf("User-Agent" to "Noteelus/1.0"),
    )
    val answer = fetcher.get(request) as? NoteeApiFetch.Answer ?: return null
    return parsePhotonResponse(answer.text)?.take(limit)
}

// The places of the answer in Photon's order, the ones one travels to before the streets, shops and stops
internal fun parsePhotonResponse(jsonText: String): List<MapPlace>? {
    val root = runCatching { Json.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return null
    val features = root["features"] as? JsonArray ?: return null
    val places = ArrayList<MapPlace>(features.size)
    val others = ArrayList<MapPlace>(features.size)
    for (el in features) {
        val obj = el as? JsonObject ?: continue
        val props = obj["properties"] as? JsonObject ?: continue
        val geom = obj["geometry"] as? JsonObject ?: continue
        val coords = geom["coordinates"] as? JsonArray ?: continue
        if (coords.size < 2) continue
        val lon = coords[0].jsonPrimitive.doubleOrNull ?: continue
        val lat = coords[1].jsonPrimitive.doubleOrNull ?: continue
        fun text(key: String) = props[key]?.jsonPrimitive?.content?.trim().orEmpty()
        val name = text("name")
        if (name.isEmpty()) continue
        val state = text("state").ifEmpty { text("county") } // no state in Norway or Iceland
        val subtitle = listOfNotNull(
            state.takeIf { it.isNotEmpty() && !it.equals(name, ignoreCase = true) },
            text("country").takeIf { it.isNotEmpty() },
        ).joinToString(", ")
        val place = MapPlace(
            name = name,
            iso = text("countrycode").uppercase(),
            lat = lat,
            lon = lon,
            isCountry = text("type") == "country",
            countryLabel = subtitle,
            isOnlineResult = true,
        )
        if (isPlaceToVisit(text("osm_key"), text("osm_value"))) places += place else others += place
    }
    return mergeMapPlaces(places, others)
}

private fun isPlaceToVisit(key: String, value: String): Boolean = when (key) {
    "place", "boundary", "natural", "historic", "waterway", "aeroway" -> true
    "tourism" -> value in setOf("attraction", "museum", "viewpoint", "theme_park", "zoo", "gallery", "aquarium")
    "leisure" -> value in setOf("park", "nature_reserve", "garden")
    "" -> true // an answer without the kind of the place
    else -> false
}

// The two lists one after the other. A place of the same name a few kilometers away is the same place:
// Photon gives a town and its district, and the embedded index knows it too.
fun mergeMapPlaces(first: List<MapPlace>, second: List<MapPlace>): List<MapPlace> {
    val merged = ArrayList<MapPlace>(first.size + second.size)
    for (place in first.asSequence() + second.asSequence()) {
        val known = merged.any {
            it.normalizedName == place.normalizedName && it.iso == place.iso && it.isCountry == place.isCountry &&
                (it.isCountry || haversineDistanceKm(it.lat, it.lon, place.lat, place.lon) < SAME_PLACE_KM)
        }
        if (!known) merged += place
    }
    return merged
}

private const val SAME_PLACE_KM = 15.0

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

private val FoldedLetters: Map<Char, Char> = buildMap {
    fun fold(letters: String, to: Char) = letters.forEach { put(it, to) }
    fold("àáâãäåāăąǎảạấầẩẫậắằẳẵặə", 'a')
    fold("çćčĉċ", 'c')
    fold("đðďḍḏ", 'd')
    fold("èéêëēĕęěėẹẻẽếềểễệḗ", 'e')
    fold("ğģġĝǧ", 'g')
    fold("ħḩḥḫẖĥ", 'h')
    fold("ìíîïīĭįıǐĩỉịḯ", 'i')
    fold("ĵ", 'j')
    fold("ķḳḵ", 'k')
    fold("łļľĺḷḻ", 'l')
    fold("ṃ", 'm')
    fold("ñńňņṅṇṉ", 'n')
    fold("òóôõöøōŏőơǒọỏốồổỗộớờởỡợ", 'o')
    fold("ŕřŗṛṟ", 'r')
    fold("šśşșŝṣ", 's')
    fold("ťţțŧṭṯ", 't')
    fold("ùúûüūŭůűųưǔũụủứừửữự", 'u')
    fold("ŵ", 'w')
    fold("ýÿŷỳỷỹỵ", 'y')
    fold("žźżẓẕ", 'z')
}

// Pure commonMain accent/diacritic folding for instant French & international city/country search.
internal fun normalizePlaceText(text: String): String {
    val sb = StringBuilder(text.length)
    var prevSpace = true
    for (ch in text.lowercase()) {
        val mapped = when (ch) {
            in FoldedLetters -> FoldedLetters.getValue(ch)
            'œ' -> { sb.append("oe"); prevSpace = false; continue }
            'æ' -> { sb.append("ae"); prevSpace = false; continue }
            'ß' -> { sb.append("ss"); prevSpace = false; continue }
            '-', '–', '\'', '’', ',', '.', '/', '_' -> ' '
            // An Arabic or Hawaiian letter nobody types, a mark left by lowercase() (İ) or by a paste
            '‘', 'ʻ', 'ʼ', 'ʿ', 'ʾ', in '\u0300'..'\u036F', '\u200E', '\u200F' -> continue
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
