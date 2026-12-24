package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DRIVE_FILE_SCOPE
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.SecondaryDriveAccount
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.core.notee.NoteeKey
import com.melanoxy.noteelus.core.platform.NoteeKeyInfo
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import java.net.ConnectException
import java.net.URI
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val CLIENT_ID = "1234-abc.apps.googleusercontent.com"
private const val REDIRECT = "com.googleusercontent.apps.1234-abc:/oauth2redirect"
private const val CODE = "4/the+code google&gave"
private const val EMAIL = "owner@example.com"
private const val OTHER = "other@example.com"
private const val HOUR = 3_600_000L

// The sign-in of iOS, on the JVM: Google is a mock engine, the browser a function of the test
class PkceDriveAuthTest {

    private val tokenCalls = Collections.synchronizedList(mutableListOf<Parameters>())
    private val revokeCalls = Collections.synchronizedList(mutableListOf<Parameters>())
    private var refused: String? = null
    private var offline = false
    private var scope = DRIVE_FILE_SCOPE
    private var email = EMAIL
    private var aboutStatus = HttpStatusCode.OK

    // A server error of Google's token endpoint, a page and not its JSON
    private var tokenPageError: HttpStatusCode? = null

    // Holds Google's token answers back until the test completes it
    private var gate: CompletableDeferred<Unit>? = null

    // Each token answered is a new one: access-1, access-2...
    private val engine = MockEngine { request ->
        if (offline) throw ConnectException("no network")
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        when (request.url.host + request.url.encodedPath) {
            "oauth2.googleapis.com/token" -> {
                assertEquals("", request.url.encodedQuery, "nothing goes in the URL")
                val form = (request.body as FormDataContent).formData
                tokenCalls += form
                val count = tokenCalls.size
                gate?.await()
                val refresh = if (form["grant_type"] == "authorization_code") ""","refresh_token":"refresh-$count"""" else ""
                tokenPageError?.let { respond("<html>Error</html>", it) }
                    ?: refused?.let { respond("""{"error":"$it"}""", HttpStatusCode.BadRequest, json) }
                    ?: respond("""{"access_token":"access-$count","expires_in":3600,"scope":"$scope"$refresh}""", headers = json)
            }
            "oauth2.googleapis.com/revoke" -> {
                revokeCalls += (request.body as FormDataContent).formData
                respond("")
            }
            "www.googleapis.com/drive/v3/about" -> respond("""{"user":{"emailAddress":"$email"}}""", aboutStatus, json)
            else -> respond("", HttpStatusCode.NotFound)
        }
    }

    private val store = MemoryKeys()
    private val opened = mutableListOf<String>()
    private var browse: suspend (url: String) -> String? = { url -> redirect(url, "code" to CODE) }
    private var clock = 1_000_000L

    private fun auth() = PkceDriveAuth(
        clientId = CLIENT_ID,
        redirectUri = REDIRECT,
        http = driveHttpClient(engine),
        store = store,
        browser = { url ->
            opened += url
            browse(url)
        },
        now = { clock },
    )

    private fun queryOfPage(url: String) = queryOf(URI(url).rawQuery)

    // Google's redirect for the page at url, with its state unless the test gives another
    private fun redirect(url: String, vararg values: Pair<String, String>, state: String? = queryOfPage(url)["state"]) =
        REDIRECT + "?" + (listOf("state" to state.orEmpty()) + values)
            .joinToString("&") { (name, value) -> name + "=" + java.net.URLEncoder.encode(value, Charsets.UTF_8) }

    @Test
    fun aSignInSendsTheChallengeThenItsVerifierAndNoSecret() = runBlocking {
        val auth = auth()
        assertEquals(DriveAccount.SignedOut, auth.account.value)

        auth.signIn()

        assertTrue(opened.single().startsWith("https://accounts.google.com/o/oauth2/v2/auth?"))
        val page = queryOfPage(opened.single())
        assertEquals(
            setOf("client_id", "redirect_uri", "response_type", "scope", "code_challenge", "code_challenge_method", "state"),
            page.keys,
        )
        assertEquals(CLIENT_ID, page["client_id"])
        assertEquals(REDIRECT, page["redirect_uri"])
        assertEquals("code", page["response_type"])
        assertEquals(DRIVE_FILE_SCOPE, page["scope"])
        assertEquals("S256", page["code_challenge_method"])
        assertTrue(page.getValue("state").length >= 22)

        val exchange = tokenCalls.single()
        assertEquals(setOf("client_id", "code", "code_verifier", "redirect_uri", "grant_type"), exchange.names())
        assertEquals(CLIENT_ID, exchange["client_id"])
        assertEquals(CODE, exchange["code"])
        assertEquals(REDIRECT, exchange["redirect_uri"])
        assertEquals("authorization_code", exchange["grant_type"])
        val verifier = exchange["code_verifier"]!!
        assertTrue(Regex("[A-Za-z0-9_-]{43}").matches(verifier))
        // The desktop's own challenge, checked on the RFC's example by DesktopDriveAuthTest
        assertEquals(pkceChallenge(verifier), page["code_challenge"])

        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)
        assertEquals(EMAIL to "refresh-1", store.keyOf("google")?.let { it.host to it.secret })
        assertEquals("access-1", auth.accessToken())
        assertEquals(1, tokenCalls.size, "the token of the sign-in is used")
    }

    @Test
    fun eachSignInHasItsOwnStateAndVerifier() = runBlocking {
        val auth = auth()
        auth.signIn()
        auth.signIn()
        assertNotEquals(queryOfPage(opened[0])["state"], queryOfPage(opened[1])["state"])
        assertNotEquals(tokenCalls[0]["code_verifier"], tokenCalls[1]["code_verifier"])
    }

    @Test
    fun aRedirectThatIsNotThisSignInsIsRefused() = runBlocking {
        val auth = auth()
        val answers = listOf<(String) -> String>(
            { redirect(it, "code" to CODE, state = "another") },
            { "$REDIRECT?code=abc" },
            { redirect(it, "code" to CODE).replace(REDIRECT, "com.example:/oauth2redirect") },
            { redirect(it) },
            { REDIRECT },
        )
        answers.forEach { answer ->
            browse = { answer(it) }
            auth.signIn()
            assertEquals(DriveAccount.SignedOut, auth.account.value)
        }
        assertEquals(answers.size, opened.size)
        assertTrue(tokenCalls.isEmpty(), "no code goes to Google")
    }

    @Test
    fun anOwnerWhoSaysNoOrClosesThePageStaysSignedOut() = runBlocking {
        val auth = auth()
        browse = { redirect(it, "error" to "access_denied") }
        auth.signIn()
        assertEquals(DriveAccount.SignedOut, auth.account.value)
        browse = { null }
        auth.signIn()
        assertEquals(DriveAccount.SignedOut, auth.account.value)
        assertTrue(tokenCalls.isEmpty())
        assertTrue(store.kept.isEmpty())

        // And the next sign-in works
        browse = { redirect(it, "code" to CODE) }
        auth.signIn()
        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)
    }

    @Test
    fun aSignInWithNoNetworkOrARefusedCodeLeavesTheAccountAsItWas() = runBlocking {
        val auth = auth()
        offline = true
        auth.signIn()
        assertEquals(DriveAccount.SignedOut, auth.account.value)
        offline = false
        refused = "invalid_grant"
        auth.signIn()
        assertEquals(DriveAccount.SignedOut, auth.account.value)
        assertTrue(store.kept.isEmpty())
    }

    @Test
    fun aGrantWithoutDriveIsNotKeptNorRevoked() = runBlocking {
        val auth = auth()
        scope = "openid"
        auth.signIn()
        assertEquals(DriveAccount.SignedOut, auth.account.value)
        assertEquals(1, tokenCalls.size)
        assertTrue(revokeCalls.isEmpty(), "revoking would sign the other devices out")
        assertTrue(store.kept.isEmpty())
    }

    @Test
    fun aSignInWhoseAddressDriveCannotGiveForNowRevokesNothing() = runBlocking {
        val auth = auth()
        aboutStatus = HttpStatusCode.ServiceUnavailable
        auth.signIn()
        assertNull(auth.signInSecondary())
        assertEquals(2, tokenCalls.size)
        assertEquals(DriveAccount.SignedOut, auth.account.value)
        assertTrue(revokeCalls.isEmpty(), "revoking would sign the other devices out")
        assertTrue(store.kept.isEmpty())

        aboutStatus = HttpStatusCode.OK
        auth.signIn()
        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)
    }

    @Test
    fun aTokenAboutToExpireIsRenewedWithoutASecret() = runBlocking {
        val auth = auth()
        auth.signIn()
        clock += HOUR - 61_000
        assertEquals("access-1", auth.accessToken())
        clock += 2_000
        assertEquals("access-2", auth.accessToken())
        val refresh = tokenCalls.last()
        assertEquals(setOf("client_id", "refresh_token", "grant_type"), refresh.names())
        assertEquals("refresh-1", refresh["refresh_token"])
        assertEquals("refresh_token", refresh["grant_type"])
        assertEquals("access-2", auth.accessToken())
        assertEquals("access-3", auth.accessToken(forceRefresh = true))
        // The answer to a refresh has no new refresh token: the one kept stays
        assertEquals(EMAIL to "refresh-1", store.keyOf("google")?.let { it.host to it.secret })
    }

    @Test
    fun aRefreshRefusedForGoodForgetsTheTokenAndAsksToReconnect() = runBlocking {
        val auth = auth()
        auth.signIn()
        refused = "invalid_grant"
        assertNull(auth.accessToken(forceRefresh = true))
        assertEquals(DriveAccount.MustReconnect(EMAIL), auth.account.value)
        assertEquals("", store.keyOf("google")?.secret)
        val calls = tokenCalls.size
        assertNull(auth.accessToken())
        assertEquals(calls, tokenCalls.size, "no token is left to try")

        // Known at the next launch, and Google's page then opens on that account
        val next = auth()
        next.reconnectQuietly()
        assertEquals(DriveAccount.MustReconnect(EMAIL), next.account.value)
        refused = null
        next.signIn()
        assertEquals(EMAIL, queryOfPage(opened.last())["login_hint"])
        assertEquals(DriveAccount.SignedIn(EMAIL), next.account.value)
    }

    @Test
    fun aRefreshThatFailsForNowKeepsTheAccount() = runBlocking {
        val auth = auth()
        auth.signIn()
        clock += HOUR
        offline = true
        assertFailsWith<DriveException.Offline> { auth.accessToken() }
        offline = false
        refused = "temporarily_unavailable"
        assertFailsWith<DriveException.Http> { auth.accessToken() }
        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)
        refused = null
        tokenPageError = HttpStatusCode.BadGateway
        assertFailsWith<DriveException.Http> { auth.accessToken() }
        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)
        assertEquals("refresh-1", store.keyOf("google")?.secret)
        tokenPageError = null
        assertEquals("access-4", auth.accessToken())
    }

    // The caller is cancelled while the key store is written, as a sync that stops
    @Test
    fun aCancelledCallerLeavesTheAccountAndItsTokensInStep() = runBlocking {
        val auth = auth()
        suspend fun cancelledInTheStore(call: suspend () -> Unit) = coroutineScope {
            val caller = launch(start = CoroutineStart.LAZY) { call() }
            store.onChange = { caller.cancel() }
            caller.join()
            store.onChange = {}
            assertTrue(caller.isCancelled)
        }

        cancelledInTheStore { auth.signIn() }
        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)
        assertEquals("access-1", auth.accessToken())

        refused = "invalid_grant"
        cancelledInTheStore { auth.accessToken(forceRefresh = true) }
        assertEquals(DriveAccount.MustReconnect(EMAIL), auth.account.value)
        assertEquals("", store.keyOf("google")?.secret)

        refused = null
        auth.signIn()
        cancelledInTheStore { auth.signOut() }
        assertEquals(DriveAccount.SignedOut, auth.account.value)
        assertTrue(store.kept.isEmpty())
    }

    @Test
    fun callsThatArriveTogetherShareOneRefresh() = runBlocking {
        for (force in listOf(false, true)) {
            val auth = auth()
            auth.signIn()
            if (!force) clock += HOUR
            val before = tokenCalls.size
            val held = CompletableDeferred<Unit>().also { gate = it }
            val calls = List(8) { async { auth.accessToken(forceRefresh = force) } }
            while (tokenCalls.size == before) yield()
            repeat(20) { yield() }
            held.complete(Unit)
            assertEquals(1, calls.awaitAll().toSet().size, "forced: $force")
            assertEquals(before + 1, tokenCalls.size, "forced: $force")
            gate = null
        }
    }

    @Test
    fun aStoredSignInComesBackAtLaunchWithoutAPage() = runBlocking {
        auth().signIn()
        opened.clear()
        val next = auth()
        next.reconnectQuietly()
        assertEquals(DriveAccount.SignedIn(EMAIL), next.account.value)
        assertEquals("access-2", next.accessToken())
        assertEquals("refresh-1", tokenCalls.last()["refresh_token"])
        assertTrue(opened.isEmpty())
    }

    @Test
    fun aKeyStoreUnreadableAtFirstIsReadAgainAtLaunch() = runBlocking {
        auth().signIn()
        store.locked = true
        val next = auth()
        assertEquals(DriveAccount.SignedOut, next.account.value)
        store.locked = false
        next.reconnectQuietly()
        assertEquals(DriveAccount.SignedIn(EMAIL), next.account.value)
        // Locked again: the token in memory still renews the access
        store.locked = true
        assertEquals("access-2", next.accessToken())
    }

    @Test
    fun withNothingStoredTheLaunchAsksNothing() = runBlocking {
        val auth = auth()
        auth.reconnectQuietly()
        assertEquals(DriveAccount.SignedOut, auth.account.value)
        assertNull(auth.accessToken())
        assertTrue(opened.isEmpty() && tokenCalls.isEmpty())
    }

    @Test
    fun signingOutForgetsTheTokensHereOnly() = runBlocking {
        val auth = auth()
        auth.signIn()
        auth.signOut()
        assertEquals(DriveAccount.SignedOut, auth.account.value)
        assertNull(auth.accessToken())
        assertTrue(store.kept.isEmpty())
        assertTrue(revokeCalls.isEmpty(), "revoking would sign the other devices out")
        auth.reconnectQuietly()
        assertEquals(DriveAccount.SignedOut, auth.account.value)
        assertEquals(DriveAccount.SignedOut, auth().account.value)
    }

    @Test
    fun aSecondTapWhileThePageIsShownDoesNothing() = runBlocking {
        val auth = auth()
        val closed = CompletableDeferred<Unit>()
        browse = { url -> closed.await(); redirect(url, "code" to CODE) }
        val first = async { auth.signIn() }
        while (opened.isEmpty()) yield()
        auth.signIn()
        assertEquals(1, opened.size)
        closed.complete(Unit)
        first.await()
        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)
    }

    @Test
    fun aSecondaryAccountHasItsOwnTokensAndStays() = runBlocking {
        val auth = auth()
        auth.signIn()
        email = OTHER
        assertEquals(OTHER, auth.signInSecondary())
        assertEquals("select_account", queryOfPage(opened.last())["prompt"])
        assertEquals("access-2", auth.authForSecondary("Other@Example.com")?.accessToken())
        assertEquals("access-1", auth.accessToken())

        val next = auth()
        assertEquals(listOf(OTHER), next.secondaryAccounts.value.map { it.email })
        next.signOutSecondary(OTHER)
        assertTrue(next.secondaryAccounts.value.isEmpty())
        assertNull(next.authForSecondary(OTHER))
        assertEquals(setOf("google"), store.kept.keys.toSet())
        assertEquals(DriveAccount.SignedIn(EMAIL), next.account.value)
    }

    @Test
    fun aSecondaryAccountRefusedReconnectsOnItsOwnAddressOnly() = runBlocking {
        val auth = auth()
        auth.signIn()
        email = OTHER
        auth.signInSecondary()
        val secondary = auth.authForSecondary(OTHER)!!
        refused = "invalid_grant"
        assertNull(secondary.accessToken(forceRefresh = true))
        assertEquals(listOf(SecondaryDriveAccount(OTHER, DriveAccount.MustReconnect(OTHER))), auth.secondaryAccounts.value)
        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)

        refused = null
        email = "third@example.com"
        secondary.signIn()
        assertEquals(OTHER, queryOfPage(opened.last())["login_hint"])
        assertEquals(DriveAccount.MustReconnect(OTHER), secondary.account.value)

        email = OTHER
        secondary.signIn()
        assertEquals(listOf(SecondaryDriveAccount(OTHER, DriveAccount.SignedIn(OTHER))), auth.secondaryAccounts.value)
    }

    @Test
    fun aSecondaryAccountListedBeforeItsSecretCanBeReadComesBack() = runBlocking {
        val first = auth()
        first.signIn()
        email = OTHER
        first.signInSecondary()
        store.secretsLocked = true
        val next = auth()
        assertTrue(next.secondaryAccounts.value.isEmpty())
        store.secretsLocked = false
        next.reconnectQuietly()
        assertEquals(listOf(SecondaryDriveAccount(OTHER, DriveAccount.SignedIn(OTHER))), next.secondaryAccounts.value)
        assertEquals("access-3", next.authForSecondary(OTHER)?.accessToken())
    }

    @Test
    fun theMainAccountIsNeverASecondaryOneToo() = runBlocking {
        val auth = auth()
        auth.signIn()
        assertNull(auth.signInSecondary())
        assertTrue(auth.secondaryAccounts.value.isEmpty())

        email = OTHER
        auth.signInSecondary()
        auth.signIn()
        assertEquals(DriveAccount.SignedIn(OTHER), auth.account.value)
        assertTrue(auth.secondaryAccounts.value.isEmpty())
        assertFalse("secondary:$OTHER" in store.kept)
    }
}

private class MemoryKeys : NoteeKeyStore {
    val kept: MutableMap<String, NoteeKey> = ConcurrentHashMap()
    var locked = false

    // The names can be listed, the secrets not read
    var secretsLocked = false
    var onChange: () -> Unit = {}

    override fun keyOf(name: String): NoteeKey? = if (locked || secretsLocked) null else kept[name.lowercase()]
    override fun keys(): List<NoteeKeyInfo> = if (locked) emptyList() else kept.map { (name, key) -> NoteeKeyInfo(name, key.host) }
    override fun save(name: String, key: NoteeKey): Boolean {
        if (locked) return false
        kept[name.lowercase()] = key
        onChange()
        return true
    }
    override fun delete(name: String) {
        kept.remove(name.lowercase())
        onChange()
    }
}
