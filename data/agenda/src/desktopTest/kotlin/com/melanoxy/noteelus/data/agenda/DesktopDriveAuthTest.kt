package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.core.drive.CALENDAR_EVENTS_SCOPE
import com.melanoxy.noteelus.core.drive.CALENDAR_LIST_READONLY_SCOPE
import com.melanoxy.noteelus.core.drive.DRIVE_FILE_SCOPE
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.GOOGLE_TASKS_SCOPE
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.data.agenda.CalendarAccountState
import com.melanoxy.noteelus.data.agenda.DesktopCalendarAuth
import com.melanoxy.noteelus.core.platform.MacFileNoteeKeyStore
import com.melanoxy.noteelus.core.platform.NOTEE_KEYS_SERVICE
import com.melanoxy.noteelus.core.platform.NoteeKeyInfo
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import com.melanoxy.noteelus.core.platform.SecretToolNoteeKeyStore
import com.melanoxy.noteelus.core.platform.WindowsNoteeKeyStore
import com.melanoxy.noteelus.core.notee.NoteeKey
import com.melanoxy.noteelus.data.drive.DRIVE_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.data.drive.DesktopDriveAuth
import com.melanoxy.noteelus.data.drive.LoopbackReceiver
import com.melanoxy.noteelus.data.drive.authorizationUrl
import com.melanoxy.noteelus.data.drive.driveKeyStore
import com.melanoxy.noteelus.data.drive.pkceChallenge
import com.melanoxy.noteelus.data.drive.queryOf
import com.melanoxy.noteelus.data.drive.randomUrlSafe
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.headersOf
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.net.ConnectException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.Collections
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val CLIENT_ID = "client-id.apps.googleusercontent.com"
private const val SECRET = "GOCSPX-test-secret-1234"
private const val CODE = "4/the-code-google-gave"
private const val ACCESS = "ya29.access-token-one"
private const val ACCESS_2 = "ya29.access-token-two"
private const val REFRESH = "1//refresh-token-kept"
private const val EMAIL = "owner@example.com"

class DesktopDriveAuthTest {

    // Google's endpoints, as the tests set them up
    private val tokenCalls = Collections.synchronizedList(mutableListOf<Parameters>())
    private val revokeCalls = Collections.synchronizedList(mutableListOf<Parameters>())
    private var tokenAnswer: MockRequestHandleScope.(Parameters) -> HttpResponseData = { form ->
        if (form["grant_type"] == "authorization_code") {
            json("""{"access_token":"$ACCESS","expires_in":3599,"refresh_token":"$REFRESH","scope":"$DRIVE_FILE_SCOPE","token_type":"Bearer"}""")
        } else {
            json("""{"access_token":"$ACCESS_2","expires_in":3599,"scope":"$DRIVE_FILE_SCOPE","token_type":"Bearer"}""")
        }
    }
    private var offline = false

    private val engine = MockEngine { request ->
        if (offline) throw ConnectException("no network")
        when (request.url.host + request.url.encodedPath) {
            "oauth2.googleapis.com/token" -> tokenAnswer(form(request).also { tokenCalls += it })
            "oauth2.googleapis.com/revoke" -> {
                revokeCalls += form(request)
                respond("", HttpStatusCode.OK)
            }
            "www.googleapis.com/drive/v3/about" -> json("""{"user":{"emailAddress":"$EMAIL"}}""")
            else -> respond("", HttpStatusCode.NotFound)
        }
    }

    private val store = MemoryStore()
    private val opened = Collections.synchronizedList(mutableListOf<String>())
    private val pages = Collections.synchronizedList(mutableListOf<Pair<Int, String>>())

    // The browser: it remembers the page it was asked to open and does what the test says there
    private var browse: (url: String) -> Unit = { url -> visit(url, "code" to CODE) }

    private var clock = 1_000_000L

    private fun auth(
        secret: String = SECRET,
        timeout: kotlin.time.Duration = 10.seconds,
        onCalendarGrant: (suspend (email: String, refreshToken: String, accessToken: String, expiresInSeconds: Long) -> Unit)? = null,
    ) = DesktopDriveAuth(
        clientId = CLIENT_ID,
        clientSecret = secret,
        http = driveHttpClient(engine),
        store = store,
        openBrowser = { url ->
            opened += url
            val action = browse
            thread { action(url) }
            true
        },
        timeout = timeout,
        now = { clock },
        onCalendarGrant = onCalendarGrant,
    )

    // signIn() returns as soon as the loopback server has what Google sent back; the browser's own thread
    // reads the server's answer a moment later, and only then is the page in the list
    private suspend fun waitForPages(count: Int) = withTimeout(10.seconds) {
        while (pages.size < count) kotlinx.coroutines.delay(10)
    }

    @Test
    fun theAuthorizationUrlAsksForDriveFileWithPkceAndAState() {
        val url = URI(authorizationUrl(CLIENT_ID, "http://127.0.0.1:5555", "challenge", "the-state"))
        assertEquals("accounts.google.com", url.host)
        assertEquals("/o/oauth2/v2/auth", url.path)
        assertEquals(
            mapOf(
                "client_id" to CLIENT_ID,
                "redirect_uri" to "http://127.0.0.1:5555",
                "response_type" to "code",
                "scope" to "https://www.googleapis.com/auth/drive.file",
                "code_challenge" to "challenge",
                "code_challenge_method" to "S256",
                "state" to "the-state",
            ),
            queryOf(url.rawQuery),
        )
        val again = URI(authorizationUrl(CLIENT_ID, "http://127.0.0.1:5555", "challenge", "the-state", loginHint = EMAIL))
        assertEquals(EMAIL, queryOf(again.rawQuery)["login_hint"])
        assertNull(queryOf(again.rawQuery)["prompt"])

        val reconnect = URI(
            authorizationUrl(
                clientId = CLIENT_ID,
                redirectUri = "http://127.0.0.1:5555",
                challenge = "challenge",
                state = "the-state",
                loginHint = EMAIL,
                includeGrantedScopes = true,
                forceConsent = true,
            )
        )
        val reconnectParams = queryOf(reconnect.rawQuery)
        assertEquals("offline", reconnectParams["access_type"])
        assertEquals("consent", reconnectParams["prompt"])
        assertEquals("true", reconnectParams["include_granted_scopes"])
    }

    @Test
    fun thePkceChallengeIsTheOneOfRfc7636() {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", pkceChallenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
        val verifier = randomUrlSafe(32)
        assertEquals(43, verifier.length)
        assertTrue(verifier.all { it.isLetterOrDigit() || it == '-' || it == '_' })
    }

    @Test
    fun aSignInExchangesTheCodeAndKeepsTheRefreshTokenInTheKeyStore() = runBlocking<Unit> {
        val auth = auth()
        assertEquals(DriveAccount.SignedOut, auth.account.value)
        auth.signIn()

        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)
        assertEquals(EMAIL, store.keys["google"]?.host)
        assertEquals(REFRESH, store.keys["google"]?.secret)
        val url = queryOf(URI(opened.single()).rawQuery)
        val exchange = tokenCalls.single()
        assertEquals("authorization_code", exchange["grant_type"])
        assertEquals(CODE, exchange["code"])
        assertEquals(CLIENT_ID, exchange["client_id"])
        assertEquals(SECRET, exchange["client_secret"])
        assertEquals(url["redirect_uri"], exchange["redirect_uri"])
        assertTrue(url["redirect_uri"]!!.startsWith("http://127.0.0.1:"))
        assertEquals(url["code_challenge"], pkceChallenge(exchange["code_verifier"]!!))
        waitForPages(1)
        assertEquals(200, pages.single().first)
        assertTrue(pages.single().second.contains("Noteelus"))

        // The token of the sign-in serves until it is about to end: no other call
        assertEquals(ACCESS, auth.accessToken())
        assertEquals(1, tokenCalls.size)
    }

    @Test
    fun aRedirectWithAnotherStateIsRefusedAndTheSignInKeepsWaiting() = runBlocking<Unit> {
        browse = { url ->
            visit(url, "code" to "4/someone-elses", state = "not-the-state")
            visit(url, "code" to "4/no-state", state = null)
            get(redirectOf(url) + "/favicon.ico")
            visit(url, "code" to CODE)
        }
        val auth = auth()
        auth.signIn()

        waitForPages(4)
        assertEquals(listOf(400, 400, 404, 200), pages.map { it.first })
        assertEquals(CODE, tokenCalls.single()["code"])
        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)
    }

    // Another machine on the network must not reach the server that waits for Google's code
    @Test
    fun theLoopbackServerListensOnTheLoopbackAddressOnly() {
        LoopbackReceiver("state").use { receiver ->
            assertTrue(receiver.boundAddress.isLoopbackAddress)
            assertTrue(receiver.redirectUri.startsWith("http://127.0.0.1:"))
        }
    }

    // The refresh token is never among the api keys: Réglages would list it and a note could ask for it
    @Test
    fun theDriveKeyStoreIsApartFromTheApiKeys() {
        assertEquals(DRIVE_KEYCHAIN_SERVICE, assertIs<MacFileNoteeKeyStore>(driveKeyStore("Mac OS X", hasSecretTool = false)).service)
        assertEquals(DRIVE_KEYCHAIN_SERVICE, assertIs<SecretToolNoteeKeyStore>(driveKeyStore("Linux", hasSecretTool = true)).service)
        assertEquals(DRIVE_KEYCHAIN_SERVICE, assertIs<WindowsNoteeKeyStore>(driveKeyStore("Windows 11", hasSecretTool = false)).service)
        assertTrue(DRIVE_KEYCHAIN_SERVICE != NOTEE_KEYS_SERVICE)
    }

    @Test
    fun aDeniedConsentLeavesTheAccountAsItWas() = runBlocking<Unit> {
        browse = { url -> visit(url, "error" to "access_denied") }
        val auth = auth()
        auth.signIn()

        assertEquals(DriveAccount.SignedOut, auth.account.value)
        assertTrue(tokenCalls.isEmpty())
        assertTrue(store.keys.isEmpty())
        waitForPages(1)
        assertEquals(200, pages.single().first)
    }

    @Test
    fun aConsentWithoutDriveIsNoSignIn() = runBlocking<Unit> {
        tokenAnswer = { json("""{"access_token":"$ACCESS","expires_in":3599,"refresh_token":"$REFRESH","scope":"openid","token_type":"Bearer"}""") }
        val auth = auth()
        auth.signIn()

        assertEquals(DriveAccount.SignedOut, auth.account.value)
        assertTrue(store.keys.isEmpty())
        assertEquals(REFRESH, revokeCalls.single()["token"])
    }

    @Test
    fun theSignInStopsAfterItsTimeoutAndClosesItsPort() = runBlocking<Unit> {
        browse = {}
        val auth = auth(timeout = 300.milliseconds)
        withTimeout(10.seconds) { auth.signIn() }

        assertEquals(DriveAccount.SignedOut, auth.account.value)
        assertTrue(tokenCalls.isEmpty())
        assertFailsWith<ConnectException> { get(redirectOf(opened.single()) + "/?state=x&code=y") }
    }

    @Test
    fun aSecondSignInReplacesTheOneStillWaiting() = runBlocking<Unit> {
        browse = {}
        val auth = auth(timeout = 30.seconds)
        val first = async { auth.signIn() }
        while (opened.isEmpty()) kotlinx.coroutines.delay(10)
        browse = { url -> visit(url, "code" to CODE) }
        auth.signIn()
        withTimeout(5.seconds) { first.await() }

        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)
        assertEquals(2, opened.size)
        assertEquals(1, tokenCalls.size)
    }

    @Test
    fun aRefreshTakesANewAccessTokenWithTheKeptRefreshToken() = runBlocking<Unit> {
        store.keys["google"] = NoteeKey(EMAIL, REFRESH)
        val auth = auth()
        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)

        assertEquals(ACCESS_2, auth.accessToken())
        assertEquals(ACCESS_2, auth.accessToken())
        val refresh = tokenCalls.single()
        assertEquals("refresh_token", refresh["grant_type"])
        assertEquals(REFRESH, refresh["refresh_token"])
        assertEquals(SECRET, refresh["client_secret"])
        assertNull(refresh["code"])

        // Drive refused the token: a fresh one
        auth.accessToken(forceRefresh = true)
        assertEquals(2, tokenCalls.size)
    }

    // Google gave 3599 seconds: the token serves until one minute before that, then a new one is taken
    @Test
    fun anAccessTokenAboutToEndIsTakenAgain() = runBlocking<Unit> {
        store.keys["google"] = NoteeKey(EMAIL, REFRESH)
        val auth = auth()
        auth.accessToken()
        clock += 3599_000L - 60_000L - 1
        auth.accessToken()
        assertEquals(1, tokenCalls.size)
        clock += 1
        auth.accessToken()
        assertEquals(2, tokenCalls.size)
    }

    // The keychain can refuse a later read (the owner said no to its question): the token read at
    // launch serves, and the one in the keychain is not overwritten as if Google had refused it
    @Test
    fun aKeychainReadRefusedAfterLaunchKeepsTheRefreshToken() = runBlocking<Unit> {
        store.keys["google"] = NoteeKey(EMAIL, REFRESH)
        val auth = auth()
        store.readable = false

        assertEquals(ACCESS_2, auth.accessToken())
        assertEquals(REFRESH, tokenCalls.single()["refresh_token"])
        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)
        store.readable = true
        assertEquals(REFRESH, store.keys["google"]?.secret)
    }

    @Test
    fun anInvalidGrantMustReconnectAndIsRememberedAtTheNextLaunch() = runBlocking<Unit> {
        store.keys["google"] = NoteeKey(EMAIL, REFRESH)
        tokenAnswer = { json("""{"error":"invalid_grant","error_description":"Token has been expired or revoked."}""", HttpStatusCode.BadRequest) }
        val auth = auth()

        assertNull(auth.accessToken())
        assertEquals(DriveAccount.MustReconnect(EMAIL), auth.account.value)
        assertEquals("", store.keys["google"]?.secret)
        assertNull(auth.accessToken())
        assertEquals(1, tokenCalls.size)
        assertEquals(DriveAccount.MustReconnect(EMAIL), auth().account.value)
    }

    @Test
    fun reconnectingAsksForTheSameAccount() = runBlocking<Unit> {
        store.keys["google"] = NoteeKey(EMAIL, "")
        val auth = auth()
        auth.signIn()

        assertEquals(EMAIL, queryOf(URI(opened.single()).rawQuery)["login_hint"])
        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)
        assertEquals(REFRESH, store.keys["google"]?.secret)
    }

    @Test
    fun noNetworkIsOfflineAndKeepsTheAccount() = runBlocking<Unit> {
        store.keys["google"] = NoteeKey(EMAIL, REFRESH)
        offline = true
        val auth = auth()

        assertFailsWith<DriveException.Offline> { auth.accessToken() }
        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)
        assertEquals(REFRESH, store.keys["google"]?.secret)
    }

    @Test
    fun withoutTheSecretDriveIsNotSetUp() = runBlocking<Unit> {
        store.keys["google"] = NoteeKey(EMAIL, REFRESH)
        val auth = auth(secret = "")

        assertEquals(DriveAccount.NotSetUp, auth.account.value)
        auth.signIn()
        assertTrue(opened.isEmpty())
        assertNull(auth.accessToken())
        assertTrue(tokenCalls.isEmpty())
    }

    @Test
    fun aSignOutForgetsTheTokenLocallyWithoutRevokingOtherDevices() = runBlocking<Unit> {
        store.keys["google"] = NoteeKey(EMAIL, REFRESH)
        val auth = auth()
        auth.signOut()

        assertTrue(revokeCalls.isEmpty(), "signOut must not revoke Google's OAuth grant across all devices")
        assertTrue(store.keys.isEmpty())
        assertEquals(DriveAccount.SignedOut, auth.account.value)
        assertNull(auth.accessToken())
    }

    @Test
    fun aSecondarySignOutForgetsOnlyThatSecondaryLocallyWithoutRevoking() = runBlocking<Unit> {
        val secondaryEmail = "sec@example.com"
        store.keys["google"] = NoteeKey(EMAIL, REFRESH)
        store.keys["secondary:${secondaryEmail.lowercase()}"] = NoteeKey(secondaryEmail, "1//sec-refresh")
        val auth = auth()
        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)
        assertEquals(listOf(secondaryEmail), auth.secondaryAccounts.value.map { it.email })

        auth.signOutSecondary(secondaryEmail)

        assertTrue(revokeCalls.isEmpty(), "signOutSecondary must not revoke Google's OAuth grant across all devices")
        assertEquals(DriveAccount.SignedIn(EMAIL), auth.account.value)
        assertEquals(REFRESH, store.keys["google"]?.secret)
        assertNull(store.keys["secondary:${secondaryEmail.lowercase()}"])
        assertTrue(auth.secondaryAccounts.value.isEmpty())
    }

    @Test
    fun aSignOutWithoutNetworkStillForgetsTheToken() = runBlocking<Unit> {
        store.keys["google"] = NoteeKey(EMAIL, REFRESH)
        offline = true
        val auth = auth()
        auth.signOut()

        assertTrue(store.keys.isEmpty())
        assertEquals(DriveAccount.SignedOut, auth.account.value)
    }

    @Test
    fun noSecretNorTokenGoesInALogOrAnErrorMessage() = runBlocking<Unit> {
        val output = ByteArrayOutputStream()
        val out = System.out
        val err = System.err
        val printed = PrintStream(output, true)
        System.setOut(printed)
        System.setErr(printed)
        val messages = mutableListOf<String>()
        try {
            val auth = auth()
            auth.signIn()
            auth.accessToken(forceRefresh = true)
            messages += auth.toString()

            tokenAnswer = { json("""{"error":"invalid_client","error_description":"The OAuth client was not found."}""", HttpStatusCode.Unauthorized) }
            val refused = assertFailsWith<DriveException.Http> { auth.accessToken(forceRefresh = true) }
            messages += refused.toString()
            messages += refused.message.orEmpty()

            offline = true
            val gone = assertFailsWith<DriveException.Offline> { auth.accessToken(forceRefresh = true) }
            messages += gone.toString()
            offline = false

            tokenAnswer = { json("""{"error":"invalid_grant"}""", HttpStatusCode.BadRequest) }
            auth.accessToken(forceRefresh = true)
            messages += auth.account.value.toString()
            auth.signOut()
        } finally {
            System.setOut(out)
            System.setErr(err)
        }
        val verifier = tokenCalls.first()["code_verifier"]!!
        val everything = output.toString() + messages.joinToString("\n") + pages.joinToString("\n") { it.second }
        listOf(SECRET, CODE, ACCESS, ACCESS_2, REFRESH, verifier).forEach { secret ->
            assertFalse(everything.contains(secret), "a secret is in what was printed")
        }
        assertTrue(messages.any { it.contains("invalid_client") })
    }

    @Test
    fun aSingleSignInWithCalendarCallbackRequestsBothScopesAndConnectsCalendar() = runBlocking<Unit> {
        val calStore = MemoryStore()
        val calendarAuth = DesktopCalendarAuth(
            clientId = CLIENT_ID,
            clientSecret = SECRET,
            http = driveHttpClient(engine),
            store = calStore,
            now = { clock },
        )
        tokenAnswer = {
            json("""{"access_token":"$ACCESS","expires_in":3599,"refresh_token":"$REFRESH","scope":"$DRIVE_FILE_SCOPE $CALENDAR_EVENTS_SCOPE $CALENDAR_LIST_READONLY_SCOPE $GOOGLE_TASKS_SCOPE","token_type":"Bearer"}""")
        }
        val driveAuth = auth(onCalendarGrant = { email, refresh, access, expires ->
            calendarAuth.adoptGrant(email, refresh, access, expires)
        })

        driveAuth.signIn()

        val requestedScopes = queryOf(URI(opened.single()).rawQuery)["scope"]?.split(' ').orEmpty().toSet()
        assertEquals(
            setOf(DRIVE_FILE_SCOPE, CALENDAR_EVENTS_SCOPE, CALENDAR_LIST_READONLY_SCOPE, GOOGLE_TASKS_SCOPE),
            requestedScopes,
        )
        assertEquals(DriveAccount.SignedIn(EMAIL), driveAuth.account.value)
        assertEquals(CalendarAccountState.Connected(EMAIL), calendarAuth.stateFor(EMAIL))
        assertEquals(ACCESS, calendarAuth.accessToken(EMAIL))
        assertEquals(1, tokenCalls.size)
    }

    @Test
    fun aSingleSignInWhereUserUnticksCalendarStillConnectsDriveOnly() = runBlocking<Unit> {
        val calStore = MemoryStore()
        val calendarAuth = DesktopCalendarAuth(
            clientId = CLIENT_ID,
            clientSecret = SECRET,
            http = driveHttpClient(engine),
            store = calStore,
            now = { clock },
        )
        tokenAnswer = {
            json("""{"access_token":"$ACCESS","expires_in":3599,"refresh_token":"$REFRESH","scope":"$DRIVE_FILE_SCOPE","token_type":"Bearer"}""")
        }
        val driveAuth = auth(onCalendarGrant = { email, refresh, access, expires ->
            calendarAuth.adoptGrant(email, refresh, access, expires)
        })

        driveAuth.signIn()

        assertEquals(DriveAccount.SignedIn(EMAIL), driveAuth.account.value)
        assertEquals(CalendarAccountState.Disconnected, calendarAuth.stateFor(EMAIL))
    }

    // The browser comes back to the app's loopback address with these values
    private fun visit(url: String, vararg values: Pair<String, String>, state: String? = stateOf(url)) {
        val query = (values.toList() + listOfNotNull(state?.let { "state" to it }))
            .joinToString("&") { (name, value) -> name + "=" + java.net.URLEncoder.encode(value, Charsets.UTF_8) }
        get(redirectOf(url) + "/?" + query)
    }

    private fun get(address: String) {
        val response = HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI(address)).GET().build(), HttpResponse.BodyHandlers.ofString())
        pages += response.statusCode() to response.body()
    }

    private fun redirectOf(url: String) = queryOf(URI(url).rawQuery).getValue("redirect_uri")
    private fun stateOf(url: String) = queryOf(URI(url).rawQuery).getValue("state")

    private fun form(request: HttpRequestData): Parameters = assertIs<FormDataContent>(request.body).formData

    private fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
}

// The key store of a test: the device's keychain is never touched
private class MemoryStore : NoteeKeyStore {
    val keys = Collections.synchronizedMap(mutableMapOf<String, NoteeKey>())
    var readable = true
    override fun keyOf(name: String) = if (readable) keys[name.lowercase()] else null
    override fun keys() = keys.map { (name, key) -> NoteeKeyInfo(name, key.host) }
    override fun save(name: String, key: NoteeKey): Boolean {
        keys[name.lowercase()] = key
        return true
    }
    override fun delete(name: String) {
        keys.remove(name.lowercase())
    }
}
