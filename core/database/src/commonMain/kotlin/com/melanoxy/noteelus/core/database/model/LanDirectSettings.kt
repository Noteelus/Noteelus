package com.melanoxy.noteelus.core.database.model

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
