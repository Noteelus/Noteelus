package com.melanoxy.noteelus.core.notee

// An api fence (4.13): ```api name, then GET https://host… and its headers. The host is read from the
// typed text, before anything is filled in, so that no value and no key can choose where a key goes.
// ${…} and {{key}} are then filled in once, from left to right: what is filled in is never read
// again, so a value that holds {{github}} sends those 10 characters, never the key. A $name stays
// as typed, so ?$top=10 is sent as written

// What an api fence asks for, or the card that says why it asks for nothing
sealed interface NoteeApiRequestOrCard

data class NoteeApiRequest(
    val name: String,
    val host: String, // in small letters: where the request goes, the only host its keys are sent to
    val url: String, // https://, the host, its port, then the path and query filled in
    val headers: List<Pair<String, String>>, // each name and value, filled in
) : NoteeApiRequestOrCard {
    // Never a key: a request is shown or logged without what its headers and its address hold
    override fun toString() = "NoteeApiRequest($name, $host)"
}

data class NoteeApiCard(val problem: NoteeApiProblem, val args: List<String> = emptyList()) : NoteeApiRequestOrCard

enum class NoteeApiProblem {
    NameExpected, // the fence line names no single name, as ```api Météo Clermont
    GetExpected, // the first line is no GET https://<site>/…, or the site goes on into a $ or a @
    HttpsOnly, // http://
    HeaderExpected, // [the line]: a line under the request that is no header
    ControlInHeader, // [the header]: a value filled in holds a line break or another control character
    NoValue, // [the ${…}]: a value filled in that gives a chip, a list or an object
    KeyForAnotherHost, // [the key, its host]
    KeyMissing, // [the key, the host of the request]
}

// A key of this device, bound to the one host it is sent to (M8). It is never written into a note,
// and never shown: its text is only in what is sent
class NoteeKey(val host: String, val secret: String) {
    override fun toString() = "NoteeKey($host)"
}

// The keys of this device, by name
fun interface NoteeKeyVault {
    fun keyOf(name: String): NoteeKey?
}

// The name of the api of a fence, from what follows ```api, or null when it is no single name
fun noteeApiNameOf(fenceTitle: String): String? {
    val name = fenceTitle.withoutNoteeSettings().trimNoteeSpaces()
    val isAName = name.isNotEmpty() && (name[0].isLetter() || name[0] == '_') && name.all { it.isLetterOrDigit() || it == '_' }
    return name.takeIf { isAName }
}

// The request of an api fence: its fence line after ```api, and its body. valueOf computes a ${…}
// with the names of the note, and keys holds the keys of this device
fun readNoteeApiRequest(fenceTitle: String, body: String, valueOf: (String) -> NoteeData, keys: NoteeKeyVault): NoteeApiRequestOrCard {
    val name = noteeApiNameOf(fenceTitle) ?: return NoteeApiCard(NoteeApiProblem.NameExpected)
    val lines = body.lines().map { it.trimNoteeSpaces() }.filter { it.isNotEmpty() }
    val requestLine = lines.firstOrNull() ?: return NoteeApiCard(NoteeApiProblem.GetExpected)

    // GET https://host[:port], then the rest, which starts at / ? or # and holds no space
    var afterGet = 3
    while (afterGet < requestLine.length && requestLine[afterGet].isNoteeSpace()) afterGet++
    if (!requestLine.startsWith("GET") || afterGet == 3) return NoteeApiCard(NoteeApiProblem.GetExpected)
    val address = requestLine.substring(afterGet)
    if (address.startsWith("http://", ignoreCase = true)) return NoteeApiCard(NoteeApiProblem.HttpsOnly)
    if (!address.startsWith("https://")) return NoteeApiCard(NoteeApiProblem.GetExpected)
    var hostEnd = "https://".length
    while (hostEnd < address.length && (address[hostEnd].isAsciiLetterOrDigit() || address[hostEnd] == '-' || address[hostEnd] == '.')) hostEnd++
    if (hostEnd == "https://".length) return NoteeApiCard(NoteeApiProblem.GetExpected)
    var restStart = hostEnd
    if (address.getOrNull(hostEnd) == ':') {
        var digits = hostEnd + 1
        while (digits < address.length && address[digits] in '0'..'9') digits++
        if (digits - hostEnd - 1 !in 1..5) return NoteeApiCard(NoteeApiProblem.GetExpected)
        restStart = digits
    }
    val rest = address.substring(restStart)
    if (rest.isNotEmpty() && (rest[0] !in "/?#" || rest.any { it.isNoteeSpace() })) return NoteeApiCard(NoteeApiProblem.GetExpected)
    val host = address.substring("https://".length, hostEnd).lowercase()

    val filler = Filler(host, valueOf, keys)
    val path = filler.fill(rest, isInTheAddress = true) ?: return filler.card!!
    val headers = lines.drop(1).map { line ->
        val colon = line.indexOf(':')
        val headerName = if (colon > 0) line.substring(0, colon) else ""
        val isAName = headerName.isNotEmpty() && headerName[0].isAsciiLetter() && headerName.all { it.isAsciiLetterOrDigit() || it == '-' }
        if (!isAName || headerName.lowercase() in RESTRICTED_API_HEADERS) return NoteeApiCard(NoteeApiProblem.HeaderExpected, listOf(line))
        val value = filler.fill(line.substring(colon + 1).trimNoteeSpaces(), isInTheAddress = false, header = headerName)
            ?: return filler.card!!
        headerName to value
    }
    return NoteeApiRequest(name, host, address.substring(0, restStart) + path, headers)
}

private val RESTRICTED_API_HEADERS = setOf("host", "connection", "transfer-encoding", "content-length", "upgrade", "proxy-authorization")

private fun Char.isAsciiLetterOrDigit() = this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'

// Fills in the ${…} and the {{key}} of the parts of one request, each part in one pass from left to
// right. card says why a part cannot be filled in
private class Filler(private val host: String, private val valueOf: (String) -> NoteeData, private val keys: NoteeKeyVault) {

    var card: NoteeApiCard? = null

    // The part with its values and keys, URL-encoded in the address. In a header, a value is put as
    // it is, but none may hold a line break, which would make another header
    fun fill(part: String, isInTheAddress: Boolean, header: String = ""): String? {
        val filled = StringBuilder()
        var index = 0
        while (index < part.length) {
            val inserted: String
            val end: Int
            when {
                part.startsWith("\${", index) -> {
                    end = noteeFormulaEnd(part, index + 1) ?: return filled.append(part, index, part.length).toString()
                    val source = part.substring(index + 2, end - 1)
                    inserted = textOf(valueOf(source)) ?: return fail(NoteeApiProblem.NoValue, part.substring(index, end))
                }
                part.startsWith("{{", index) && part.indexOf("}}", index + 2) > index + 2 -> {
                    end = part.indexOf("}}", index + 2) + 2
                    val name = part.substring(index + 2, end - 2)
                    val key = keys.keyOf(name) ?: return fail(NoteeApiProblem.KeyMissing, name, host)
                    if (key.host != host) return fail(NoteeApiProblem.KeyForAnotherHost, name, key.host)
                    inserted = key.secret
                }
                else -> {
                    filled.append(part[index])
                    index++
                    continue
                }
            }
            if (!isInTheAddress && inserted.any { it < ' ' || it == '\u007F' }) return fail(NoteeApiProblem.ControlInHeader, header)
            filled.append(if (isInTheAddress) percentEncoded(inserted) else inserted)
            index = end
        }
        return filled.toString()
    }

    private fun fail(problem: NoteeApiProblem, vararg args: String): String? {
        card = NoteeApiCard(problem, args.toList())
        return null
    }
}

// Just after the } that closes the ${ whose { is at open: braces counted, strings skipped. null when
// the part never closes it, and the ${ is then text
internal fun noteeFormulaEnd(part: String, open: Int): Int? {
    var depth = 0
    var index = open
    while (index < part.length) {
        when (part[index]) {
            in NOTEE_OPENING_QUOTES -> index = (readNoteeString(part, index)?.second ?: return null) - 1
            '{' -> depth++
            '}' -> if (--depth == 0) return index + 1
        }
        index++
    }
    return null
}

// A value as a request writes it: a number with a point, as typed when typed. None for a chip, a
// list or an object
private fun textOf(value: NoteeData): String? = when (value) {
    is NoteeData.Number -> value.typed ?: if (value.value == kotlin.math.floor(value.value) && kotlin.math.abs(value.value) < 1e15) value.value.toLong().toString() else value.value.toString()
    is NoteeData.Text -> value.text
    is NoteeData.Bool -> value.value.toString()
    NoteeData.Empty -> ""
    else -> null
}

// Every byte of the text but A-Z, a-z, 0-9, -, ., _ and ~ written %XX: a value can never add a / or
// a ? of its own to the address
private fun percentEncoded(text: String): String = buildString {
    text.encodeToByteArray().forEach { byte ->
        val char = (byte.toInt() and 0xFF).toChar()
        if (char.isAsciiLetterOrDigit() || char in "-._~") append(char)
        else append('%').append("0123456789ABCDEF"[(byte.toInt() and 0xF0) shr 4]).append("0123456789ABCDEF"[byte.toInt() and 0x0F])
    }
}

// How the app asks an api for its answer: one GET of request.url with its headers, 10 s at most.
// An engine connects to request.host and to no other: it refuses a url its own reading gives
// another host, never follows a redirect to another host with these headers, which can hold a key,
// and stops reading the answer past 1 MB.
// This version has no engine: the one of the app answers that it has no network, so no request
// leaves the device. A test gives its own
interface NoteeApiFetcher {
    suspend fun get(request: NoteeApiRequest): NoteeApiFetch
}

// What asking an api gave: the text of its answer, or why there is none
sealed interface NoteeApiFetch {
    data class Answer(val text: String) : NoteeApiFetch
    data object NoNetwork : NoteeApiFetch
    data object NoAnswer : NoteeApiFetch
    data class HttpError(val code: Int) : NoteeApiFetch // the api answered with a status that is not 2xx
}

object NoteeNoNetwork : NoteeApiFetcher {
    override suspend fun get(request: NoteeApiRequest): NoteeApiFetch = NoteeApiFetch.NoNetwork
}
