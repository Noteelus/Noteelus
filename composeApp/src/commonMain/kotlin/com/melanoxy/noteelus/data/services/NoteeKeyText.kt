package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.notee.NoteeKey
import kotlin.io.encoding.Base64

// A key as one text, for a store that keeps one value per name: its host and its secret, each in
// Base64, with a space between. The text holds no line break and no control character, whatever
// the secret holds
fun noteeKeyText(key: NoteeKey): String =
    Base64.encode(key.host.encodeToByteArray()) + " " + Base64.encode(key.secret.encodeToByteArray())

// The key such a text holds, or null when it holds none. Nothing is thrown, as a message would
// carry a part of the text, which can be a secret
fun noteeKeyOfText(text: String): NoteeKey? {
    val parts = text.split(' ')
    if (parts.size != 2) return null
    return try {
        NoteeKey(Base64.decode(parts[0]).decodeToString(), Base64.decode(parts[1]).decodeToString())
    } catch (_: IllegalArgumentException) {
        null
    }
}
