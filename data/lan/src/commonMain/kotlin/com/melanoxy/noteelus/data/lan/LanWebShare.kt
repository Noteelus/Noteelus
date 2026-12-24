package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// Gives files to someone on the same network who does not have Noteelus: a link, opened in any
// browser, to a page this device serves itself while the share is open. Nothing goes through
// another computer, and nothing is left behind once the share is closed.
interface LanWebShare {
    val isSupported: Boolean

    suspend fun open(files: List<LanSharedFile>, texts: LanSharePageTexts): LanWebShareSession
}

// A file offered on the page. It is read piece by piece from open(), once per download, so its size
// is not limited by the memory. open() gives null when the file can no longer be read
class LanSharedFile(
    val displayName: String,
    val sizeBytes: Long,
    val open: suspend () -> RandomAccessByteSource?,
)

// The words of the page, in the app's language. title: the note's, over its files; null for files
// alone, whose names say enough. sizeOf writes a number of bytes for a reader
class LanSharePageTexts(
    val languageTag: String,
    val title: String?,
    val download: String,
    val keepOpen: String,
    val askCode: String,
    val enterCode: String,
    val wrongCode: String,
    val blockedCode: String,
    val sizeOf: (Long) -> String,
)

const val LAN_SHARE_CODE_LENGTH = 4

// A code of four figures is only worth something if nobody can try them all
const val LAN_SHARE_CODE_TRIES = 5

interface LanWebShareSession {
    val offer: LanWebShareOffer
    val state: StateFlow<LanWebShareState>

    // The page asks for a code before it shows the files. A new one each time it is turned on: who
    // had entered the one before must enter this one; a download already running goes on
    fun askForCode(isAsked: Boolean)
    fun close()
}

sealed interface LanWebShareOffer {
    // This device is on no local network, or cannot listen on it
    data object NoNetwork : LanWebShareOffer

    data class Serving(val url: String) : LanWebShareOffer
}

data class LanWebShareState(
    val isOpen: Boolean,
    val runningDownloads: Int = 0,
    val finishedDownloads: Int = 0,
    // What the owner tells the other person; null when the link is enough
    val code: String? = null,
    // Too many wrong codes were entered: only a new one opens the page
    val isCodeBlocked: Boolean = false,
)

// The browser version of Noteelus: a page cannot listen for connections
object UnavailableLanWebShare : LanWebShare {
    override val isSupported: Boolean = false

    override suspend fun open(files: List<LanSharedFile>, texts: LanSharePageTexts): LanWebShareSession =
        ClosedLanWebShareSession
}

internal object ClosedLanWebShareSession : LanWebShareSession {
    override val offer: LanWebShareOffer = LanWebShareOffer.NoNetwork
    override val state: StateFlow<LanWebShareState> = MutableStateFlow(LanWebShareState(isOpen = false))
    override fun askForCode(isAsked: Boolean) = Unit
    override fun close() = Unit
}
