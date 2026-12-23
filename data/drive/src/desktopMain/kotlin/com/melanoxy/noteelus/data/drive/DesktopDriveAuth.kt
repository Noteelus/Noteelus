package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.CALENDAR_EVENTS_SCOPE
import com.melanoxy.noteelus.core.drive.CALENDAR_LIST_READONLY_SCOPE
import com.melanoxy.noteelus.core.drive.DRIVE_FILE_SCOPE
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.GOOGLE_TASKS_SCOPE
import com.melanoxy.noteelus.core.drive.SecondaryDriveAccount
import com.melanoxy.noteelus.core.drive.driveAccountEmail
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import com.melanoxy.noteelus.core.platform.desktopNoteeKeyStore
import com.melanoxy.noteelus.core.platform.isOnThePath
import com.melanoxy.noteelus.core.notee.NoteeKey
import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.parameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

// The Desktop client of the Noteelus Google project (docs/design/google-oauth-ids.md). Not a secret
const val GOOGLE_DESKTOP_CLIENT_ID = "242726323767-beg5e5bpjj5l7fm3rs3k45c7cp27ncgu.apps.googleusercontent.com"

// The keychain service of the Drive sign-in, apart from the api keys': the list of keys never shows
// its token, and no note can ask for it
const val DRIVE_KEYCHAIN_SERVICE = "com.melanoxy.noteelus.drive"

// The device's key store under that service, as the app builds it for the Drive sign-in
fun driveKeyStore(
    osName: String = System.getProperty("os.name"),
    hasSecretTool: Boolean = isOnThePath("secret-tool"),
): NoteeKeyStore = desktopNoteeKeyStore(osName, hasSecretTool, DRIVE_KEYCHAIN_SERVICE)

private const val TOKEN_URL = "https://oauth2.googleapis.com/token"
private const val REVOKE_URL = "https://oauth2.googleapis.com/revoke"

// The one item of the Drive service: its host is the account's address, its secret the refresh
// token, empty once Google refused it, so that the app knows at launch the account must reconnect
private const val ACCOUNT_KEY = "google"
private const val SECONDARY_KEY_PREFIX = "secondary:"

// A token is taken again this long before Google says it ends, so that no call starts with one
// about to expire
private const val EARLY_MILLIS = 60_000L

// The sign-in of the Mac and of Windows: Google's installed-app flow, the consent page in the
// system's browser, back to a loopback address with PKCE. The refresh token is kept in the
// device's key store, never readable in a file. Where the device has none it is kept in memory
// only, and the owner signs in again at each launch. Without the client's secret, which the
// build gives, Drive is not set up. No token, no code and no secret goes in a message or a log
class DesktopDriveAuth(
    private val clientId: String,
    private val clientSecret: String,
    private val http: HttpClient,
    private val store: NoteeKeyStore,
    private val openBrowser: (String) -> Boolean = ::openInBrowser,
    private val timeout: Duration = 5.minutes,
    private val now: () -> Long = System::currentTimeMillis,
    private val onCalendarGrant: (suspend (email: String, refreshToken: String, accessToken: String, expiresInSeconds: Long) -> Unit)? = null,
) : DriveAuth {

    private class BrowserSignInResult(
        val email: String,
        val grant: TokenGrant,
        val refreshToken: String,
    )

    private inner class AccountSlot(
        private val storeKey: String,
        private val fixedEmail: String? = null,
        private val onChanged: () -> Unit = {},
    ) : DriveAuth {
        private val tokens = Mutex()
        private var refreshToken: String? = null
        private var accessToken: String? = null
        private var expiresAt = 0L

        val accountState = MutableStateFlow(firstAccount())
        override val account: StateFlow<DriveAccount> = accountState.asStateFlow()

        private fun firstAccount(): DriveAccount {
            if (clientSecret.isEmpty()) return DriveAccount.NotSetUp
            val kept = store.keyOf(storeKey) ?: return DriveAccount.SignedOut
            // Kept in memory at once: a later keychain read that fails must not look like a lost token
            refreshToken = kept.secret.takeIf { it.isNotEmpty() }
            val email = kept.host.ifEmpty { fixedEmail.orEmpty() }
            return if (kept.secret.isEmpty()) DriveAccount.MustReconnect(email) else DriveAccount.SignedIn(email)
        }

        val currentEmail: String
            get() = when (val acc = accountState.value) {
                is DriveAccount.SignedIn -> acc.email
                is DriveAccount.MustReconnect -> acc.email
                else -> fixedEmail.orEmpty()
            }

        override suspend fun accessToken(forceRefresh: Boolean): String? = tokens.withLock {
            val signedIn = accountState.value as? DriveAccount.SignedIn ?: return@withLock null
            val current = accessToken
            if (!forceRefresh && current != null && now() < expiresAt - EARLY_MILLIS) return@withLock current
            val refresh = refreshToken ?: withContext(Dispatchers.IO) { store.keyOf(storeKey) }?.secret?.takeIf { it.isNotEmpty() }
            if (refresh == null) {
                mustReconnect(signedIn.email)
                return@withLock null
            }
            when (val answer = tokenCall("refresh_token" to refresh, "grant_type" to "refresh_token")) {
                is TokenAnswer.Granted -> {
                    refreshToken = refresh
                    keep(answer.grant)
                    answer.grant.accessToken
                }
                TokenAnswer.InvalidGrant -> {
                    mustReconnect(signedIn.email)
                    null
                }
            }
        }

        override suspend fun signIn() {
            if (clientSecret.isEmpty()) return
            val hint = (accountState.value as? DriveAccount.MustReconnect)?.email ?: fixedEmail
            val signedIn = runBrowserSignIn(loginHint = hint, selectAccount = false) ?: return
            if (fixedEmail != null && !signedIn.email.equals(fixedEmail, ignoreCase = true)) return
            applyGrant(signedIn.email, signedIn.grant, signedIn.refreshToken)
        }

        suspend fun applyGrant(email: String, grant: TokenGrant, refresh: String) {
            tokens.withLock {
                refreshToken = refresh
                keep(grant)
                withContext(Dispatchers.IO) { store.save(storeKey, NoteeKey(email, refresh)) }
                accountState.value = DriveAccount.SignedIn(email)
            }
            onChanged()
            if (CALENDAR_EVENTS_SCOPE in grant.scopes) {
                onCalendarGrant?.invoke(email, refresh, grant.accessToken, grant.expiresInSeconds)
            }
        }

        // Forgets the token on this device without calling Google's /revoke endpoint, because
        // Google OAuth revocation invalidates the entire grant across all devices using this app.
        override suspend fun signOut() {
            if (clientSecret.isEmpty()) return
            tokens.withLock {
                forgetTokens()
                withContext(Dispatchers.IO) { store.delete(storeKey) }
                accountState.value = DriveAccount.SignedOut
            }
            onChanged()
        }

        // Called with tokens held
        private fun mustReconnect(email: String) {
            forgetTokens()
            store.save(storeKey, NoteeKey(email, ""))
            accountState.value = DriveAccount.MustReconnect(email)
            onChanged()
        }

        private fun forgetTokens() {
            refreshToken = null
            accessToken = null
            expiresAt = 0L
        }

        private fun keep(grant: TokenGrant) {
            accessToken = grant.accessToken
            expiresAt = now() + grant.expiresInSeconds * 1000
        }
    }

    private val pendingSignIn = AtomicReference<LoopbackReceiver?>(null)
    private val primarySlot = AccountSlot(ACCOUNT_KEY)
    private val secondarySlots = ConcurrentHashMap<String, AccountSlot>()
    private val secondaryAccountsState = MutableStateFlow<List<SecondaryDriveAccount>>(emptyList())

    override val account: StateFlow<DriveAccount> = primarySlot.account
    override val secondaryAccounts: StateFlow<List<SecondaryDriveAccount>> = secondaryAccountsState.asStateFlow()

    init {
        if (clientSecret.isNotEmpty()) {
            store.keys()
                .filter { it.name.lowercase().startsWith(SECONDARY_KEY_PREFIX) }
                .forEach { info ->
                    val key = info.name.lowercase()
                    val fallbackEmail = key.removePrefix(SECONDARY_KEY_PREFIX)
                    secondarySlots.computeIfAbsent(key) {
                        AccountSlot(key, info.host.ifEmpty { fallbackEmail }, ::refreshSecondaryAccounts)
                    }
                }
            refreshSecondaryAccounts()
        }
    }

    private fun secondaryStoreKey(email: String): String = "$SECONDARY_KEY_PREFIX${email.lowercase()}"

    private fun refreshSecondaryAccounts() {
        secondaryAccountsState.value = secondarySlots.values
            .filter { it.accountState.value !is DriveAccount.SignedOut }
            .sortedBy { it.currentEmail.lowercase() }
            .map { SecondaryDriveAccount(it.currentEmail, it.accountState.value) }
    }

    override suspend fun accessToken(forceRefresh: Boolean): String? = primarySlot.accessToken(forceRefresh)

    // A second sign-in replaces the one still waiting, so that an owner who closed the tab is not
    // kept waiting for the timeout
    override suspend fun signIn() {
        primarySlot.signIn()
        val email = when (val acc = primarySlot.accountState.value) {
            is DriveAccount.SignedIn -> acc.email
            is DriveAccount.MustReconnect -> acc.email
            else -> null
        }
        if (!email.isNullOrBlank() && secondarySlots.containsKey(secondaryStoreKey(email))) {
            signOutSecondary(email)
        }
    }

    override suspend fun signInSecondary(): String? {
        if (clientSecret.isEmpty()) return null
        val signedIn = runBrowserSignIn(loginHint = null, selectAccount = true) ?: return null
        val primaryEmail = when (val acc = primarySlot.accountState.value) {
            is DriveAccount.SignedIn -> acc.email
            is DriveAccount.MustReconnect -> acc.email
            else -> null
        }
        if (primaryEmail != null && primaryEmail.equals(signedIn.email, ignoreCase = true)) {
            primarySlot.applyGrant(signedIn.email, signedIn.grant, signedIn.refreshToken)
            return null
        }
        val key = secondaryStoreKey(signedIn.email)
        val slot = secondarySlots.computeIfAbsent(key) { AccountSlot(key, signedIn.email, ::refreshSecondaryAccounts) }
        slot.applyGrant(signedIn.email, signedIn.grant, signedIn.refreshToken)
        refreshSecondaryAccounts()
        return signedIn.email
    }

    override fun authForSecondary(email: String): DriveAuth? = secondarySlots[secondaryStoreKey(email)]

    override suspend fun signOut() = primarySlot.signOut()

    override suspend fun signOutSecondary(email: String) {
        if (clientSecret.isEmpty()) return
        val key = secondaryStoreKey(email)
        val slot = secondarySlots.remove(key)
        if (slot != null) {
            slot.signOut()
        } else {
            withContext(Dispatchers.IO) { store.delete(key) }
        }
        refreshSecondaryAccounts()
    }

    private suspend fun runBrowserSignIn(loginHint: String?, selectAccount: Boolean): BrowserSignInResult? =
        withContext(Dispatchers.IO) {
            val verifier = randomUrlSafe(32)
            val state = randomUrlSafe(16)
            val receiver = try {
                LoopbackReceiver(state)
            } catch (_: java.io.IOException) {
                return@withContext null
            }
            pendingSignIn.getAndSet(receiver)?.replace()
            try {
                val scopes = if (onCalendarGrant != null) {
                    listOf(DRIVE_FILE_SCOPE, CALENDAR_EVENTS_SCOPE, CALENDAR_LIST_READONLY_SCOPE, GOOGLE_TASKS_SCOPE)
                } else {
                    listOf(DRIVE_FILE_SCOPE)
                }
                if (!openBrowser(authorizationUrl(clientId, receiver.redirectUri, pkceChallenge(verifier), state, loginHint, selectAccount, scopes = scopes))) {
                    return@withContext null
                }
                val redirect = withTimeoutOrNull(timeout) { receiver.await() }
                val code = (redirect as? LoopbackRedirect.Code)?.code ?: return@withContext null
                receiver.close()
                exchangeCodeForGrant(code, verifier, receiver.redirectUri)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // No network, or Google refused the code: the account stays as it was
                null
            } finally {
                receiver.close()
                pendingSignIn.compareAndSet(receiver, null)
            }
        }

    private suspend fun exchangeCodeForGrant(code: String, verifier: String, redirectUri: String): BrowserSignInResult? {
        val answer = tokenCall(
            "code" to code,
            "code_verifier" to verifier,
            "redirect_uri" to redirectUri,
            "grant_type" to "authorization_code",
        )
        val grant = (answer as? TokenAnswer.Granted)?.grant ?: return null
        val refresh = grant.refreshToken
        // The owner can untick Drive on Google's page: without it the app can do nothing
        val email = if (refresh != null && DRIVE_FILE_SCOPE in grant.scopes) driveAccountEmail(http, grant.accessToken) else null
        if (refresh == null || email == null) {
            revoke(refresh ?: grant.accessToken)
            return null
        }
        return BrowserSignInResult(email, grant, refresh)
    }

    // A call to Google's token endpoint, its values in the form's body, never in the URL. Google
    // refusing the grant for good is an answer; no network throws Offline, another refusal Http
    private suspend fun tokenCall(vararg values: Pair<String, String>): TokenAnswer {
        val (status, body) = try {
            val response = http.submitForm(
                TOKEN_URL,
                parameters {
                    append("client_id", clientId)
                    append("client_secret", clientSecret)
                    values.forEach { (name, value) -> append(name, value) }
                },
            )
            response.status.value to response.bodyAsText()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            throw DriveException.Offline()
        }
        if (status in 200..299) {
            val token = try {
                json.decodeFromString<TokenJson>(body)
            } catch (_: Exception) {
                throw DriveException.Http(status, null)
            }
            if (token.access_token.isEmpty()) throw DriveException.Http(status, null)
            return TokenAnswer.Granted(
                TokenGrant(token.access_token, token.expires_in, token.refresh_token, token.scope.split(' ').toSet())
            )
        }
        val error = try {
            json.decodeFromString<TokenErrorJson>(body).error
        } catch (_: Exception) {
            null
        }
        if (error == "invalid_grant") return TokenAnswer.InvalidGrant
        // Only Google's error code, as invalid_client for a build with a wrong secret
        throw DriveException.Http(status, error)
    }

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

private sealed interface TokenAnswer {
    class Granted(val grant: TokenGrant) : TokenAnswer
    data object InvalidGrant : TokenAnswer
}

// Not a data class: its text would show the tokens
private class TokenGrant(val accessToken: String, val expiresInSeconds: Long, val refreshToken: String?, val scopes: Set<String>) {
    override fun toString() = "TokenGrant"
}

private val json = Json { ignoreUnknownKeys = true }

@Suppress("PropertyName")
@Serializable
private class TokenJson(
    val access_token: String = "",
    val expires_in: Long = 3600,
    val refresh_token: String? = null,
    val scope: String = "",
)

@Serializable
private class TokenErrorJson(val error: String? = null)
