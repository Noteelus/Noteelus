package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.lock.secureRandomBytes
import com.melanoxy.noteelus.core.crypto.sha256
import io.ktor.http.decodeURLQueryComponent
import io.ktor.http.encodeURLParameter
import kotlin.io.encoding.Base64

private const val GOOGLE_AUTHORIZATION_URL = "https://accounts.google.com/o/oauth2/v2/auth"

// Where Google's page is shown. open returns the address Google sent the browser back to, or null
// when the owner closed the page or it could not be shown: neither is an error
fun interface SignInBrowser {
    suspend fun open(url: String): String?
}

private val urlSafeBase64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

// One sign-in with PKCE (RFC 7636), for a client that has no secret: only the verifier's challenge
// goes in the browser, so a code another app reads from the redirect is of no use to it. The state
// ties the redirect to this sign-in. Not a data class: its text would show the verifier
class PkceSignIn(private val clientId: String, val redirectUri: String) {
    val verifier: String = urlSafeBase64.encode(secureRandomBytes(32))
    private val state: String = urlSafeBase64.encode(secureRandomBytes(16))

    // loginHint picks the account again when it must reconnect; selectAccount asks Google to show
    // the account picker
    fun authorizationUrl(scopes: List<String>, loginHint: String?, selectAccount: Boolean): String {
        val parameters = buildList {
            add("client_id" to clientId)
            add("redirect_uri" to redirectUri)
            add("response_type" to "code")
            add("scope" to scopes.joinToString(" "))
            add("code_challenge" to urlSafeBase64.encode(sha256(verifier.encodeToByteArray())))
            add("code_challenge_method" to "S256")
            add("state" to state)
            if (loginHint != null) add("login_hint" to loginHint)
            else if (selectAccount) add("prompt" to "select_account")
        }
        return parameters.joinToString("&", prefix = "$GOOGLE_AUTHORIZATION_URL?") { (name, value) ->
            name + "=" + value.encodeURLParameter()
        }
    }

    // The code of a redirect, or null when it is not this sign-in's, or when Google gave an error,
    // as access_denied for an owner who said no
    fun codeOf(redirect: String): String? {
        if (redirect.substringBefore('?') != redirectUri) return null
        val query = redirect.substringAfter('?', "").substringBefore('#')
            .split('&')
            .filter { it.isNotEmpty() }
            .associate { it.substringBefore('=').decoded() to it.substringAfter('=', "").decoded() }
        if (query["state"] != state || "error" in query) return null
        return query["code"]?.takeIf { it.isNotEmpty() }
    }

    private fun String.decoded() = decodeURLQueryComponent(plusIsSpace = true)
}
