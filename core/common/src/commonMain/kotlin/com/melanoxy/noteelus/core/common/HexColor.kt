package com.melanoxy.noteelus.core.common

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
