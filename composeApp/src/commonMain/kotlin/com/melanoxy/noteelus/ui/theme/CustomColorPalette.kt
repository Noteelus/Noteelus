package com.melanoxy.noteelus.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val CUSTOM_COLORS_KEY = "custom_colors_palette"
private const val MAX_CUSTOM_COLORS = 24

/**
 * Normalizes a color token (e.g. `#ff5733`, `ff5733`, `c-ff5733`, `C-FF5733`) into canonical
 * uppercase `#RRGGBB`, or returns null if it is not a 6-digit hex RGB color.
 */
fun normalizeHexColor(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val trimmed = raw.trim()
    val digits = when {
        trimmed.startsWith("#") -> trimmed.substring(1)
        trimmed.startsWith("c-", ignoreCase = true) -> trimmed.substring(2)
        else -> trimmed
    }
    if (digits.length != 6) return null
    if (!digits.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    return "#${digits.uppercase()}"
}

/**
 * Converts a hex color into the Notee directive/attribute-safe code `c-rrggbb`.
 */
fun toNoteeColorCode(hex: String): String? =
    normalizeHexColor(hex)?.let { "c-${it.removePrefix("#").lowercase()}" }

fun hexToArgb(raw: String?): Int? {
    val norm = normalizeHexColor(raw) ?: return null
    val rgb = norm.substring(1).toIntOrNull(16) ?: return null
    return (0xFF shl 24) or rgb
}

fun parseHexColor(raw: String?): Color? = hexToArgb(raw)?.let(::Color)

fun argbToHex(argb: Int): String {
    val rgb = argb and 0xFFFFFF
    return "#" + rgb.toString(16).uppercase().padStart(6, '0')
}

fun colorToHex(color: Color): String {
    val r = (color.red * 255f).roundToInt().coerceIn(0, 255)
    val g = (color.green * 255f).roundToInt().coerceIn(0, 255)
    val b = (color.blue * 255f).roundToInt().coerceIn(0, 255)
    return argbToHex((0xFF shl 24) or (r shl 16) or (g shl 8) or b)
}

fun colorLuminance(argb: Int): Double {
    val r = (argb ushr 16) and 0xFF
    val g = (argb ushr 8) and 0xFF
    val b = argb and 0xFF
    return 0.299 * r + 0.587 * g + 0.114 * b
}

fun swatchBorderColor(argb: Int): Color =
    if (colorLuminance(argb) > 195.0) Color.Black.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.24f)

fun swatchRingColor(argb: Int, fallbackNeutral: Color): Color {
    val lum = colorLuminance(argb)
    return if (lum > 225.0 || lum < 40.0) fallbackNeutral.copy(alpha = 0.45f) else Color(argb).copy(alpha = 0.45f)
}

fun argbToHsv(argb: Int): Triple<Float, Float, Float> {
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val delta = maxC - minC
    val h = when {
        delta == 0f -> 0f
        maxC == r -> 60f * (((g - b) / delta) % 6f)
        maxC == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val s = if (maxC == 0f) 0f else delta / maxC
    return Triple(h, s, maxC)
}

fun hsvToArgb(h: Float, s: Float, v: Float): Int {
    val hue = ((h % 360f) + 360f) % 360f
    val sat = s.coerceIn(0f, 1f)
    val valC = v.coerceIn(0f, 1f)
    val c = valC * sat
    val x = c * (1f - abs((hue / 60f) % 2f - 1f))
    val m = valC - c
    val (r1, g1, b1) = when {
        hue < 60f -> Triple(c, x, 0f)
        hue < 120f -> Triple(x, c, 0f)
        hue < 180f -> Triple(0f, c, x)
        hue < 240f -> Triple(0f, x, c)
        hue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val ri = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
    val gi = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
    val bi = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
}

/**
 * Persists user-created custom colors in [DeviceSettings] so they appear everywhere colors are
 * offered across the app without requiring a Room database migration.
 */
class CustomColorPaletteStore(private val settings: DeviceSettings) {
    private val _colors = MutableStateFlow(loadColors())
    val colors: StateFlow<List<String>> = _colors.asStateFlow()

    private fun loadColors(): List<String> {
        val raw = settings.string(CUSTOM_COLORS_KEY).orEmpty()
        if (raw.isBlank()) return emptyList()
        val seen = LinkedHashSet<String>()
        raw.split(',').forEach { token ->
            normalizeHexColor(token)?.let { seen.add(it) }
        }
        return seen.toList().takeLast(MAX_CUSTOM_COLORS)
    }

    fun addColor(rawHex: String): String? {
        val normalized = normalizeHexColor(rawHex) ?: return null
        val current = _colors.value
        if (normalized in current) return normalized
        val updated = (current + normalized).takeLast(MAX_CUSTOM_COLORS)
        _colors.value = updated
        settings.setString(CUSTOM_COLORS_KEY, updated.joinToString(","))
        return normalized
    }

    fun removeColor(rawHex: String) {
        val normalized = normalizeHexColor(rawHex) ?: return
        val current = _colors.value
        if (normalized !in current) return
        val updated = current.filterNot { it == normalized }
        _colors.value = updated
        settings.setString(CUSTOM_COLORS_KEY, updated.joinToString(","))
    }
}

@Immutable
data class CustomColorPaletteController(
    val colors: List<String>,
    val addColor: (String) -> String?,
    val removeColor: (String) -> Unit,
)

val LocalCustomColorPalette = staticCompositionLocalOf {
    CustomColorPaletteController(
        colors = emptyList(),
        addColor = { normalizeHexColor(it) },
        removeColor = {},
    )
}
