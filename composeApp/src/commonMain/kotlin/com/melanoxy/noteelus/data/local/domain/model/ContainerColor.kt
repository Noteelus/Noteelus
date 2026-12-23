package com.melanoxy.noteelus.data.local.domain.model

import com.melanoxy.noteelus.core.common.normalizeHexColor

// A container's colour: the app's accent colours, by the same names, a neutral grey, or a custom
// #RRGGBB hex string. Stored and sent to Drive by its name.
sealed class ContainerColor(val name: String) {
    data object Coral : ContainerColor("Coral")
    data object Blue : ContainerColor("Blue")
    data object Green : ContainerColor("Green")
    data object Violet : ContainerColor("Violet")
    data object Gold : ContainerColor("Gold")
    data object Grey : ContainerColor("Grey")
    data class Custom(val hex: String) : ContainerColor(normalizeHexColor(hex) ?: "#999999") {
        override fun equals(other: Any?): Boolean =
            other is Custom && name.equals(other.name, ignoreCase = true)

        override fun hashCode(): Int = name.uppercase().hashCode()
    }

    companion object {
        val entries: List<ContainerColor> by lazy { listOf(Coral, Blue, Green, Violet, Gold, Grey) }

        fun fromWire(raw: String?): ContainerColor {
            if (raw.isNullOrBlank()) return Grey
            val trimmed = raw.trim()
            entries.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }?.let { return it }
            return normalizeHexColor(trimmed)?.let(::Custom) ?: Grey
        }
    }
}

// A name read back from Drive. One this version does not know is grey
fun containerColorOf(name: String?): ContainerColor = ContainerColor.fromWire(name)
