package com.melanoxy.noteelus.data.vault

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

internal val STORED_EXTENSION = Regex("[A-Za-z0-9]{1,16}")

// A name as storageFileName writes it: the uuid in lower case, then one plain extension or none.
// Nothing else of the data folder (the crash log, a .part, the api answers, the database) is ever a
// note's file
internal fun isAStoredName(name: String): Boolean {
    val part = name.substringBefore('.')
    return uuidPartOf(name) == part && (name == part || STORED_EXTENSION.matches(name.substring(part.length + 1)))
}

private val ANY_UUID = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

// Every uuid a text holds, in lower case, wherever it is: a file whose uuid a text holds in any way
// is named by it. More than the embeds alone, so that a clean-up never takes a file a text still
// points at
internal fun uuidsIn(text: String, into: MutableSet<String>) {
    if ('-' !in text) return
    ANY_UUID.findAll(text).forEach { into += it.value.lowercase() }
}

// The uuid a stored name begins with, as storageFileName writes it, lower case: the associated
// data of the file's seal. null for any other name
@OptIn(ExperimentalUuidApi::class)
internal fun uuidPartOf(storedName: String): String? {
    val part = storedName.substringBefore('.')
    val uuid = runCatching { Uuid.parse(part) }.getOrNull() ?: return null
    return uuid.toString().takeIf { it == part.lowercase() }
}
