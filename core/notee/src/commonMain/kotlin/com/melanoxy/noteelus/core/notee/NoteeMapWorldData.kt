package com.melanoxy.noteelus.core.notee

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.melanoxy.noteelus.core.resources.Res
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot

// Embedded offline Natural Earth 50m vector atlas decoded from composeResources/files/map/world_geo.bin.
// Holds smooth outer coastlines (for 2D Blueprint & 3D Wireframe), per-country polygons & EN/FR names
// (for ISO lookup & visited-country tint), and precomputed uniform Fibonacci sphere dots (for 3D Points).

data class WorldRing(
    // Flat pairs [lon0, lat0, lon1, lat1, ...] in degrees
    val raw: FloatArray,
    // Subdivided for clean 3D spherical projection (edges <= ~3.4 deg)
    val subdivided: FloatArray,
    val minLon: Float,
    val maxLon: Float,
    val minLat: Float,
    val maxLat: Float,
)

data class WorldCountry(
    val iso: String,
    val nameEn: String,
    val nameFr: String,
    val centroidLon: Float,
    val centroidLat: Float,
    val rings: List<WorldRing>,
)

data class WorldDot(
    val lon: Float,
    val lat: Float,
    val countryIndex: Int, // index into WorldAtlas.countries, or -1
)

class WorldAtlas(
    val landRings: List<WorldRing>,
    val countries: List<WorldCountry>,
    val dots: List<WorldDot>,
) {
    private val byIso: Map<String, WorldCountry> = buildMap {
        countries.forEach { country ->
            val key = country.iso.uppercase()
            if (key.isNotEmpty() && key !in this) put(key, country)
        }
    }

    fun countryByIso(iso: String): WorldCountry? = byIso[iso.uppercase()]

    fun countryName(iso: String, french: Boolean): String {
        val c = countryByIso(iso) ?: return iso
        return if (french) c.nameFr.ifEmpty { c.nameEn } else c.nameEn.ifEmpty { c.nameFr }
    }

    fun findCountryIso(lon: Float, lat: Float): String {
        for (country in countries) {
            for (ring in country.rings) {
                if (lon < ring.minLon || lon > ring.maxLon || lat < ring.minLat || lat > ring.maxLat) continue
                if (pointInWorldRing(lon, lat, ring.raw)) return country.iso
            }
        }
        return ""
    }

    companion object {
        val Empty = WorldAtlas(emptyList(), emptyList(), emptyList())
    }
}

object NoteeMapWorldData {
    private val mutex = Mutex()
    @kotlin.concurrent.Volatile
    private var cached: WorldAtlas? = null

    fun cachedOrNull(): WorldAtlas? = cached

    suspend fun load(): WorldAtlas {
        cached?.let { return it }
        return mutex.withLock {
            cached?.let { return it }
            val bytes = Res.readBytes("files/map/world_geo.bin")
            decodeWorldAtlas(bytes).also { cached = it }
        }
    }
}

internal fun decodeWorldAtlas(bytes: ByteArray): WorldAtlas {
    if (bytes.size < 8 ||
        bytes[0] != 'N'.code.toByte() || bytes[1] != 'M'.code.toByte() ||
        bytes[2] != 'W'.code.toByte() || bytes[3] != '1'.code.toByte()
    ) return WorldAtlas.Empty

    val r = BinReader(bytes, 4)
    val numLand = r.u16()
    val landQuant = r.u8().coerceAtLeast(1).toFloat()
    val landRings = ArrayList<WorldRing>(numLand)
    repeat(numLand) {
        landRings += readRing(r, landQuant, maxStepDeg = 3.4f)
    }

    val numCountries = r.u16()
    val countryQuant = r.u8().coerceAtLeast(1).toFloat()
    val countries = ArrayList<WorldCountry>(numCountries)
    repeat(numCountries) {
        val iso = r.ascii(2).trim().uppercase()
        val nameEn = r.utf8(r.u8())
        val nameFr = r.utf8(r.u8())
        val centroidLon = r.i16() / 100f
        val centroidLat = r.i16() / 100f
        val numRings = r.u8()
        val rings = ArrayList<WorldRing>(numRings)
        repeat(numRings) {
            rings += readRing(r, countryQuant, maxStepDeg = 3.6f)
        }
        countries += WorldCountry(iso, nameEn, nameFr, centroidLon, centroidLat, rings)
    }

    val numDots = if (r.remaining >= 2) r.u16() else 0
    val dots = ArrayList<WorldDot>(numDots)
    repeat(numDots) {
        if (r.remaining < 6) return@repeat
        val lon = r.i16() / 100f
        val lat = r.i16() / 100f
        val cIdx = r.u16()
        dots += WorldDot(lon, lat, if (cIdx == 0xFFFF || cIdx >= countries.size) -1 else cIdx)
    }

    return WorldAtlas(landRings, countries, dots)
}

private fun readRing(r: BinReader, quant: Float, maxStepDeg: Float): WorldRing {
    val n = r.u16()
    val raw = FloatArray(n * 2)
    var plon = 0
    var plat = 0
    var minLon = 180f
    var maxLon = -180f
    var minLat = 90f
    var maxLat = -90f
    for (i in 0 until n) {
        plon += r.i16()
        plat += r.i16()
        val lon = plon / quant
        val lat = plat / quant
        raw[i * 2] = lon
        raw[i * 2 + 1] = lat
        if (lon < minLon) minLon = lon
        if (lon > maxLon) maxLon = lon
        if (lat < minLat) minLat = lat
        if (lat > maxLat) maxLat = lat
    }
    return WorldRing(
        raw = raw,
        subdivided = subdivideWorldRing(raw, maxStepDeg),
        minLon = minLon,
        maxLon = maxLon,
        minLat = minLat,
        maxLat = maxLat,
    )
}

private fun subdivideWorldRing(raw: FloatArray, maxStepDeg: Float): FloatArray {
    val n = raw.size / 2
    if (n < 3) return raw
    val out = ArrayList<Float>(raw.size + 32)
    for (i in 0 until n) {
        val next = (i + 1) % n
        val lon1 = raw[i * 2]
        val lat1 = raw[i * 2 + 1]
        val lon2 = raw[next * 2]
        val lat2 = raw[next * 2 + 1]
        out.add(lon1)
        out.add(lat1)
        val dlon = lon2 - lon1
        val dlat = lat2 - lat1
        if (abs(dlon) > 180f) continue
        val dist = hypot(dlon, dlat)
        if (dist > maxStepDeg) {
            val steps = ceil(dist / maxStepDeg).toInt()
            for (s in 1 until steps) {
                val t = s.toFloat() / steps
                out.add(lon1 + dlon * t)
                out.add(lat1 + dlat * t)
            }
        }
    }
    return out.toFloatArray()
}

internal fun pointInWorldRing(lon: Float, lat: Float, ring: FloatArray): Boolean {
    val n = ring.size / 2
    if (n < 3) return false
    var inside = false
    var j = n - 1
    for (i in 0 until n) {
        val xi = ring[i * 2]
        val yi = ring[i * 2 + 1]
        val xj = ring[j * 2]
        val yj = ring[j * 2 + 1]
        val crosses = (yi > lat) != (yj > lat)
        if (crosses) {
            val denom = (yj - yi).let { if (abs(it) < 1e-7f) 1e-7f else it }
            if (lon < (xj - xi) * (lat - yi) / denom + xi) inside = !inside
        }
        j = i
    }
    return inside
}

internal class BinReader(private val bytes: ByteArray, start: Int = 0) {
    var pos: Int = start
        private set

    val remaining: Int get() = (bytes.size - pos).coerceAtLeast(0)

    fun u8(): Int = bytes[pos++].toInt() and 0xFF

    fun u16(): Int {
        val b0 = bytes[pos++].toInt() and 0xFF
        val b1 = bytes[pos++].toInt() and 0xFF
        return b0 or (b1 shl 8)
    }

    fun i16(): Int {
        val v = u16()
        return if (v >= 0x8000) v - 0x10000 else v
    }

    fun i32(): Int {
        val b0 = bytes[pos++].toInt() and 0xFF
        val b1 = bytes[pos++].toInt() and 0xFF
        val b2 = bytes[pos++].toInt() and 0xFF
        val b3 = bytes[pos++].toInt() and 0xFF
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    fun ascii(len: Int): String {
        val chars = CharArray(len) { (bytes[pos + it].toInt() and 0xFF).toChar() }
        pos += len
        return chars.concatToString()
    }

    fun utf8(len: Int): String {
        if (len <= 0) return ""
        val s = bytes.decodeToString(pos, pos + len)
        pos += len
        return s
    }
}
