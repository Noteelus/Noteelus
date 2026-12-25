package com.melanoxy.noteelus.core.platform

// What the lock reads and empties of the system's clipboard: its text, where the system lets the
// app read it. Android does not while the app is in the background
interface SystemClipboard {
    fun text(): String?
    fun clear()

    // The recovery key's Copier (lot K3), marked as sensitive where the system hides such a text
    // from its own preview of what was copied (Android 13 and later)
    fun copy(text: String)

    // Copies a keychain secret with platform-concealed / transient markers when supported
    fun copySensitive(text: String) = copy(text)

    // Copies plain text alongside an HTML representation so pasting into rich editors (Notes, Mail,
    // Docs, Word, Slack) preserves formatting while plain-text targets read text().
    // Returns true if the platform clipboard was updated with both representations.
    fun copyRich(text: String, html: String): Boolean = false

    // Read only by the app in front (Android 10 and later): text() is then null in the background,
    // whatever the clipboard holds. Elsewhere null means it holds no text
    val isReadOnlyInFront: Boolean get() = false

    // What the lock compares: the text, but only when it was copied at or after that moment, where
    // the system tells when (Android, without announcing it). Older, it cannot hold anything of a
    // container opened since, and is not read at all: on Android 12 and later every read of a text
    // another app copied shows « Noteelus a collé depuis le presse-papiers »
    fun textCopiedSince(millis: Long): String? = text()

    // Observes clipboard writes without reading the clipboard (avoids Android 12+ paste toasts).
    // Returns an unsubscribe callback.
    fun addOnChangedListener(listener: () -> Unit): () -> Unit = {}
}
