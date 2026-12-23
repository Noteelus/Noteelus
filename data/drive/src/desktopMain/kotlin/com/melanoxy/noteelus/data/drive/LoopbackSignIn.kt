package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DRIVE_FILE_SCOPE
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import java.awt.Desktop
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale

private const val AUTHORIZATION_URL = "https://accounts.google.com/o/oauth2/v2/auth"

// A random value of this many bytes, as URL-safe Base64 without padding: the PKCE verifier and the
// state are made this way
internal fun randomUrlSafe(bytes: Int): String {
    val value = ByteArray(bytes).also { SecureRandom().nextBytes(it) }
    return Base64.getUrlEncoder().withoutPadding().encodeToString(value)
}

// PKCE's S256 challenge of a verifier (RFC 7636): only the challenge goes in the browser, so a code
// another program reads from the redirect is of no use without the verifier
internal fun pkceChallenge(verifier: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
    return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
}

// Google's consent page for the drive.file scope, answering on the loopback address. loginHint picks
// the account again when it must reconnect; selectAccount asks Google to show the account picker.
internal fun authorizationUrl(
    clientId: String,
    redirectUri: String,
    challenge: String,
    state: String,
    loginHint: String? = null,
    selectAccount: Boolean = false,
    scopes: List<String> = listOf(DRIVE_FILE_SCOPE),
    includeGrantedScopes: Boolean = false,
    forceConsent: Boolean = false,
): String {
    val parameters = buildList {
        add("client_id" to clientId)
        add("redirect_uri" to redirectUri)
        add("response_type" to "code")
        add("scope" to scopes.joinToString(" "))
        add("code_challenge" to challenge)
        add("code_challenge_method" to "S256")
        add("state" to state)
        loginHint?.let { add("login_hint" to it) }
        if (forceConsent) {
            add("access_type" to "offline")
            add("prompt" to if (selectAccount && loginHint == null) "select_account consent" else "consent")
        } else if (selectAccount && loginHint == null) {
            add("prompt" to "select_account")
        }
        if (includeGrantedScopes) add("include_granted_scopes" to "true")
    }
    return AUTHORIZATION_URL + "?" + parameters.joinToString("&") { (name, value) ->
        name + "=" + URLEncoder.encode(value, Charsets.UTF_8)
    }
}

// The query of a URL as names and values, decoded
internal fun queryOf(rawQuery: String?): Map<String, String> =
    rawQuery.orEmpty().split('&').filter { it.isNotEmpty() }.associate { pair ->
        val name = pair.substringBefore('=')
        val value = pair.substringAfter('=', "")
        URLDecoder.decode(name, Charsets.UTF_8) to URLDecoder.decode(value, Charsets.UTF_8)
    }

// How the browser came back to the app
internal sealed interface LoopbackRedirect {
    class Code(val code: String) : LoopbackRedirect {
        override fun toString() = "Code"
    }

    // The owner said no on Google's page, or Google gave an error
    data object Denied : LoopbackRedirect

    // Another sign-in started in place of this one
    data object Replaced : LoopbackRedirect
}

// The small web server on 127.0.0.1 that Google's page sends the browser back to, on a port the system
// picks. Only a redirect with this sign-in's state ends it: another page that calls the port, or an
// old tab, gets a 400 and the sign-in keeps waiting
internal class LoopbackReceiver(private val expectedState: String) : AutoCloseable {
    private val result = CompletableDeferred<LoopbackRedirect>()

    // By the address, never by a name to resolve: the redirect must reach this machine only
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), 0), 0)

    val redirectUri: String

    // Where the server listens, for the tests: it must be the loopback address only
    internal val boundAddress: InetAddress get() = server.address.address

    init {
        server.createContext("/") { exchange ->
            try {
                answer(exchange)
            } catch (_: Exception) {
                // A browser that went away before the page was sent: the sign-in goes on
            } finally {
                exchange.close()
            }
        }
        server.start()
        redirectUri = "http://127.0.0.1:${server.address.port}"
    }

    suspend fun await(): LoopbackRedirect = result.await()

    fun replace() {
        result.complete(LoopbackRedirect.Replaced)
    }

    override fun close() {
        server.stop(0)
    }

    private fun answer(exchange: HttpExchange) {
        // A browser also asks for /favicon.ico, which must not end the sign-in
        if (exchange.requestMethod != "GET" || exchange.requestURI.path != "/") {
            send(exchange, 404, "")
            return
        }
        val query = queryOf(exchange.requestURI.rawQuery)
        val state = query["state"]
        if (state == null || !MessageDigest.isEqual(state.toByteArray(), expectedState.toByteArray())) {
            send(exchange, 400, page(wrongState = true))
            return
        }
        // The page is sent before the sign-in goes on, so that closing the server cannot cut it
        send(exchange, 200, page(wrongState = false))
        result.complete(query["code"]?.takeIf { it.isNotEmpty() }?.let(LoopbackRedirect::Code) ?: LoopbackRedirect.Denied)
    }

    private fun send(exchange: HttpExchange, status: Int, html: String) {
        val bytes = html.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
        exchange.responseHeaders.add("Cache-Control", "no-store")
        exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) exchange.responseBody.use { it.write(bytes) }
    }
}

// The short page the browser shows at the end, in the language of the system: the app has no
// string resources on this side of the browser
private fun page(wrongState: Boolean): String {
    val french = Locale.getDefault().language == "fr"
    val text = when {
        wrongState && french -> "Cette page ne vient pas de la connexion en cours de Noteelus. Vous pouvez fermer cette fenêtre."
        wrongState -> "This page is not from the sign-in Noteelus is waiting for. You can close this window."
        french -> "Noteelus a reçu la réponse de Google. Vous pouvez fermer cette fenêtre et revenir à Noteelus."
        else -> "Noteelus has Google's answer. You can close this window and go back to Noteelus."
    }
    return "<!doctype html><html><head><meta charset=\"utf-8\"><title>Noteelus</title></head>" +
        "<body style=\"font-family: sans-serif; margin: 3em;\"><p>$text</p></body></html>"
}

// Opens a page in the system's browser, and says whether it could. On Windows, where Java's own
// way can fail without a reason given, the shell's URL handler opens it instead; on Linux, xdg-open
// handles desktops where AWT Desktop.browse is unavailable.
internal fun openInBrowser(url: String): Boolean {
    try {
        if (canBrowse()) {
            Desktop.getDesktop().browse(URI(url))
            return true
        }
    } catch (_: Exception) {
    }
    if (isWindows()) {
        return try {
            // No shell between: the address goes to the handler as one argument, & and all
            ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start()
            true
        } catch (_: Exception) {
            false
        }
    }
    if (isLinux()) {
        return try {
            ProcessBuilder("xdg-open", url)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            true
        } catch (_: Exception) {
            false
        }
    }
    return false
}

private fun canBrowse(): Boolean = Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)

private fun isWindows(): Boolean = System.getProperty("os.name").lowercase(Locale.ROOT).contains("win")

private fun isLinux(): Boolean = System.getProperty("os.name").lowercase(Locale.ROOT).contains("linux")

// Whether openInBrowser has a way here, for the self-test: nothing is opened
internal fun canOpenABrowser(): Boolean {
    val linuxXdg = isLinux() && com.melanoxy.noteelus.core.platform.isOnThePath("xdg-open")
    return try {
        canBrowse() || isWindows() || linuxXdg
    } catch (_: Exception) {
        isWindows() || linuxXdg
    }
}
