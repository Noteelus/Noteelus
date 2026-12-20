package com.melanoxy.noteelus.data.lan

/**
 * Default save destination for files received directly over LAN.
 */
enum class LanReceiveDestination(val key: String) {
    ASK("ask"),
    DISK("disk"),
    CURRENT_NOTE("current_note"),
    NEW_NOTE("new_note");

    companion object {
        fun fromKey(raw: String?): LanReceiveDestination =
            entries.firstOrNull { it.key == raw } ?: ASK
    }
}
