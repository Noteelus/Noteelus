package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.drive.DRIVE_FILE_SCOPE
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.SecondaryDriveAccount
import com.melanoxy.noteelus.core.drive.driveAccountEmail
import com.melanoxy.noteelus.core.notee.NoteeKey
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.parameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock

private const val TOKEN_URL = "https://oauth2.googleapis.com/token"
private const val REVOKE_URL = "https://oauth2.googleapis.com/revoke"

// The items of the Drive sign-in in the key store, named and filled as the desktop's: the host is
// the account's address, the secret the refresh token, empty once Google refused it, so that the
// app knows at launch the account must reconnect
private const val ACCOUNT_KEY = "google"
private const val SECONDARY_KEY_PREFIX = "secondary:"

// A token is taken again this long before Google says it ends, so that no call starts with one
// about to expire
private const val EARLY_MILLIS = 60_000L

// The sign-in of a client that has no secret, as Google's iOS clients: the consent page in the
// browser it is given, PKCE in place of the secret, the refresh token in the device's key store.
// Only iOS uses it; the desktop and Android keep their own. It asks for drive.file alone, as the
// desktop does when it has no calendar. No token and no code goes in a message or a log
class PkceDriveAuth(
    private val clientId: String,
    private val redirectUri: String,
    private val http: HttpClient,
    private val store: NoteeKeyStore,
    private val browser: SignInBrowser,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : DriveAuth {

    // Not a data class: its text would show the tokens
    private class Grant(val accessToken: String, val expiresInSeconds: Long, val refreshToken: String?, val scopes: Set<String>)

    private class SignedInAccount(val email: String, val grant: Grant, val refreshToken: String)

    // One account and its tokens. SignedIn always goes with a refresh token in memory: a key store
    // that cannot be read later on, as when the device is locked, never looks like a lost token
    private inner class AccountSlot(private val storeKey: String, private val fixedEmail: String? = null) : DriveAuth {
        private val tokens = Mutex()
        private var refreshToken: String? = null
        private var accessToken: String? = null
        private var expiresAt = 0L

        private val accountState = MutableStateFlow(storedAccount())
        override val account: StateFlow<DriveAccount> = accountState.asStateFlow()

        val email: String? get() = account.value.email ?: fixedEmail

        private fun storedAccount(): DriveAccount {
            val kept = store.keyOf(storeKey) ?: return DriveAccount.SignedOut
            val email = kept.host.ifEmpty { fixedEmail.orEmpty() }
            if (kept.secret.isEmpty()) return DriveAccount.MustReconnect(email)
            refreshToken = kept.secret
            return DriveAccount.SignedIn(email)
        }

        // The lock makes calls that arrive together share one refresh
        override suspend fun accessToken(forceRefresh: Boolean): String? {
            val seen = accessToken
            return tokens.withLock {
                val signedIn = accountState.value as? DriveAccount.SignedIn ?: return@withLock null
                val refresh = refreshToken ?: return@withLock null
                // A call that waited while another one renewed the token it saw takes the new one
                val renewedMeanwhile = accessToken != seen
                accessToken?.takeIf { (!forceRefresh || renewedMeanwhile) && now() < expiresAt - EARLY_MILLIS }
                    ?.let { return@withLock it }
                val grant = tokenCall("refresh_token" to refresh, "grant_type" to "refresh_token")
                if (grant == null) {
                    forgetTokens()
                    withContext(IoDispatcher) { store.save(storeKey, NoteeKey(signedIn.email, "")) }
                    accountState.value = DriveAccount.MustReconnect(signedIn.email)
                    showSecondaryAccounts()
                    return@withLock null
                }
                keep(grant)
                grant.accessToken
            }
        }

        override suspend fun signIn() {
            val hint = (account.value as? DriveAccount.MustReconnect)?.email ?: fixedEmail
            val signedIn = askGoogle(hint, selectAccount = false) ?: return
            if (fixedEmail != null && !signedIn.email.equals(fixedEmail, ignoreCase = true)) return
            take(signedIn)
        }

        suspend fun take(signedIn: SignedInAccount) {
            tokens.withLock {
                refreshToken = signedIn.refreshToken
                keep(signedIn.grant)
                // Not kept when the store fails: the account then lasts until the app is closed
                withContext(IoDispatcher) { store.save(storeKey, NoteeKey(signedIn.email, signedIn.refreshToken)) }
                accountState.value = DriveAccount.SignedIn(signedIn.email)
            }
            showSecondaryAccounts()
        }

        // Google is not asked to revoke: it would end the grant of the owner's other devices too
        override suspend fun signOut() {
            tokens.withLock {
                forgetTokens()
                withContext(IoDispatcher) { store.delete(storeKey) }
                accountState.value = DriveAccount.SignedOut
            }
            showSecondaryAccounts()
        }

        // The key store could not be read when the app was built, as on a device still locked
        override suspend fun reconnectQuietly() = tokens.withLock {
            if (accountState.value == DriveAccount.SignedOut) {
                accountState.value = withContext(IoDispatcher) { storedAccount() }
            }
        }

        private fun forgetTokens() {
            refreshToken = null
            accessToken = null
            expiresAt = 0L
        }

        private fun keep(grant: Grant) {
            accessToken = grant.accessToken
            expiresAt = now() + grant.expiresInSeconds * 1000
        }
    }

    private val signingIn = Mutex()
    private val primary = AccountSlot(ACCOUNT_KEY)
    private val secondaries = MutableStateFlow<Map<String, AccountSlot>>(emptyMap())
    private val secondaryAccountsState = MutableStateFlow<List<SecondaryDriveAccount>>(emptyList())

    override val account: StateFlow<DriveAccount> = primary.account
    override val secondaryAccounts: StateFlow<List<SecondaryDriveAccount>> = secondaryAccountsState.asStateFlow()

    init {
        readSecondaries()
    }

    private fun readSecondaries() {
        val stored = store.keys().map { it.name.lowercase() }.filter { it.startsWith(SECONDARY_KEY_PREFIX) }
        val missing = (stored - secondaries.value.keys).associateWith { AccountSlot(it, it.removePrefix(SECONDARY_KEY_PREFIX)) }
        secondaries.update { missing + it }
        showSecondaryAccounts()
    }

    private fun showSecondaryAccounts() {
        secondaryAccountsState.value = secondaries.value.values
            .filter { it.account.value != DriveAccount.SignedOut }
            .map { SecondaryDriveAccount(it.email.orEmpty(), it.account.value) }
            .sortedBy { it.email.lowercase() }
    }

    private fun secondaryKey(email: String) = SECONDARY_KEY_PREFIX + email.lowercase()

    override suspend fun accessToken(forceRefresh: Boolean): String? = primary.accessToken(forceRefresh)

    override suspend fun signIn() {
        primary.signIn()
        // An account is the main one or a secondary one, never both
        primary.email?.let { if (secondaryKey(it) in secondaries.value) signOutSecondary(it) }
    }

    override suspend fun signInSecondary(): String? {
        val signedIn = askGoogle(loginHint = null, selectAccount = true) ?: return null
        if (signedIn.email.equals(primary.email, ignoreCase = true)) {
            primary.take(signedIn)
            return null
        }
        val key = secondaryKey(signedIn.email)
        val slot = secondaries.value[key] ?: AccountSlot(key, signedIn.email)
        secondaries.update { it + (key to slot) }
        slot.take(signedIn)
        return signedIn.email
    }

    override fun authForSecondary(email: String): DriveAuth? = secondaries.value[secondaryKey(email)]

    override suspend fun signOut() = primary.signOut()

    override suspend fun signOutSecondary(email: String) {
        val key = secondaryKey(email)
        secondaries.getAndUpdate { it - key }[key]?.signOut()
    }

    override suspend fun reconnectQuietly() {
        primary.reconnectQuietly()
        withContext(IoDispatcher) { readSecondaries() }
    }

    // Google's page, then the account it gave, or null when there is none: the owner closed the page
    // or said no, the redirect was not this sign-in's, no network. The account then stays as it was.
    // A second tap while a page is shown does nothing
    private suspend fun askGoogle(loginHint: String?, selectAccount: Boolean): SignedInAccount? {
        if (!signingIn.tryLock()) return null
        try {
            val attempt = PkceSignIn(clientId, redirectUri)
            val redirect = browser.open(attempt.authorizationUrl(listOf(DRIVE_FILE_SCOPE), loginHint, selectAccount)) ?: return null
            val code = attempt.codeOf(redirect) ?: return null
            return accountOf(code, attempt)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return null
        } finally {
            signingIn.unlock()
        }
    }

    private suspend fun accountOf(code: String, attempt: PkceSignIn): SignedInAccount? {
        val grant = tokenCall(
            "code" to code,
            "code_verifier" to attempt.verifier,
            "redirect_uri" to attempt.redirectUri,
            "grant_type" to "authorization_code",
        ) ?: return null
        val refresh = grant.refreshToken
        // The owner can untick Drive on Google's page: without it the app can do nothing
        val email = if (refresh != null && DRIVE_FILE_SCOPE in grant.scopes) driveAccountEmail(http, grant.accessToken) else null
        if (refresh == null || email == null) {
            revoke(refresh ?: grant.accessToken)
            return null
        }
        return SignedInAccount(email, grant, refresh)
    }

    // A call to Google's token endpoint, its values in the form's body, never in the URL. Null when
    // Google refuses the grant for good; no network throws Offline, another refusal Http
    private suspend fun tokenCall(vararg values: Pair<String, String>): Grant? {
        val (status, body) = try {
            val response = http.submitForm(
                TOKEN_URL,
                parameters {
                    append("client_id", clientId)
                    values.forEach { (name, value) -> append(name, value) }
                },
            )
            response.status.value to response.bodyAsText()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            throw DriveException.Offline()
        }
        val answer = try {
            pkceJson.decodeFromString<PkceTokenJson>(body)
        } catch (_: Exception) {
            throw DriveException.Http(status, null)
        }
        if (status !in 200..299) {
            if (answer.error == "invalid_grant") return null
            // Only Google's error code, as invalid_client for a client id it does not know
            throw DriveException.Http(status, answer.error)
        }
        if (answer.access_token.isEmpty()) throw DriveException.Http(status, null)
        return Grant(answer.access_token, answer.expires_in, answer.refresh_token, answer.scope.split(' ').toSet())
    }

    // Only for a grant the app cannot use, never at sign-out
    private suspend fun revoke(token: String) {
        try {
            http.submitForm(REVOKE_URL, parameters { append("token", token) })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Offline: the token dies anyway after six months unused
        }
    }
}

private val DriveAccount.email: String?
    get() = when (this) {
        is DriveAccount.SignedIn -> email
        is DriveAccount.MustReconnect -> email
        else -> null
    }

private val pkceJson = Json { ignoreUnknownKeys = true }

// Google's answer, a token or an error
@Suppress("PropertyName")
@Serializable
private class PkceTokenJson(
    val access_token: String = "",
    val expires_in: Long = 3600,
    val refresh_token: String? = null,
    val scope: String = "",
    val error: String? = null,
)
