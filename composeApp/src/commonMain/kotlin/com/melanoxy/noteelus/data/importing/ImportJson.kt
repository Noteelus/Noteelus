package com.melanoxy.noteelus.data.importing

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

private const val MAX_PRETTY_JSON_CHARS = 2_000_000
private const val JSON_NOTE_FENCE_RESERVE = 32

@OptIn(ExperimentalSerializationApi::class)
private val prettyJson = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
}

/** Wraps decoded JSON text in a fenced ```json code block, pretty-printing valid payloads when within memory and note size limits. */
internal fun readJsonDocument(text: String, room: Long): ImportOutcome {
    if (text.isBlank()) return ImportRefused(ImportRefusal.Empty)
    if (text.encodeToByteArray().size > MAX_NOTE_BYTES - JSON_NOTE_FENCE_RESERVE) {
        return ImportRefused(ImportRefusal.TooBig)
    }

    val body = tryPrettyPrintJson(text, room) ?: text
    return ImportedNote(
        ImportedDocument(
            title = null,
            pictures = emptyList(),
            readerLosses = emptyMap(),
            blocks = listOf(ImportBlock.Code(body, language = "json")),
        )
    )
}

private fun tryPrettyPrintJson(text: String, room: Long): String? {
    if (text.length > MAX_PRETTY_JSON_CHARS || text.length.toLong() * 6L > room) return null
    return try {
        val element = Json.parseToJsonElement(text)
        val formatted = prettyJson.encodeToString(JsonElement.serializer(), element)
        if (formatted.encodeToByteArray().size <= MAX_NOTE_BYTES - JSON_NOTE_FENCE_RESERVE) formatted else null
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        null
    }
}
