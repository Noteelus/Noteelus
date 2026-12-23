package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.notee.NoteeApiFetch
import com.melanoxy.noteelus.core.notee.NoteeApiRequest
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class KtorApiFetcherTest {

    private val secret = "s3cr3t-token"

    private fun request(
        url: String = "https://api.example.com/v1/items?x=1",
        host: String = "api.example.com",
    ) = NoteeApiRequest("items", host, url, listOf("Authorization" to "Bearer $secret", "Accept" to "application/json"))

    private class Rig(val sent: MutableList<HttpRequestData>, val fetcher: KtorApiFetcher)

    // A fetcher over an engine that records what it is asked and answers with the handler
    private fun rig(timeoutMillis: Long = 10_000, handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): Rig {
        val sent = mutableListOf<HttpRequestData>()
        val engine = MockEngine { data ->
            sent += data
            handler(data)
        }
        return Rig(sent, KtorApiFetcher(noteeApiClient(engine, timeoutMillis)))
    }

    @Test
    fun `sends one GET of the url with the headers`() = runBlocking {
        val rig = rig { respond("{}") }
        assertEquals(NoteeApiFetch.Answer("{}"), rig.fetcher.get(request()))
        assertEquals(1, rig.sent.size)
        val sent = rig.sent[0]
        assertEquals(HttpMethod.Get, sent.method)
        assertEquals("https://api.example.com/v1/items?x=1", sent.url.toString())
        assertEquals("Bearer $secret", sent.headers[HttpHeaders.Authorization])
        assertEquals("application/json", sent.headers[HttpHeaders.Accept])
    }

    @Test
    fun `a url of another host than the request sends nothing`() = runBlocking {
        val rig = rig { respond("{}") }
        assertEquals(NoteeApiFetch.NoAnswer, rig.fetcher.get(request(url = "https://evil.example.org/v1")))
        assertEquals(NoteeApiFetch.NoAnswer, rig.fetcher.get(request(url = "https://api.example.com@evil.example.org/v1")))
        assertTrue(rig.sent.isEmpty())
    }

    @Test
    fun `an http url sends nothing`() = runBlocking {
        val rig = rig { respond("{}") }
        assertEquals(NoteeApiFetch.NoAnswer, rig.fetcher.get(request(url = "http://api.example.com/v1")))
        assertTrue(rig.sent.isEmpty())
    }

    @Test
    fun `a redirect is an http error and is not followed`() = runBlocking {
        val rig = rig { respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://evil.example.org/")) }
        assertEquals(NoteeApiFetch.HttpError(302), rig.fetcher.get(request()))
        assertEquals(1, rig.sent.size)
    }

    @Test
    fun `a 404 is an http error`() = runBlocking {
        val rig = rig { respondError(HttpStatusCode.NotFound) }
        assertEquals(NoteeApiFetch.HttpError(404), rig.fetcher.get(request()))
    }

    @Test
    fun `a body of 2 MB is read to 1 MB and one more byte at most`() = runBlocking {
        val rig = rig { respond("a".repeat(2 * 1024 * 1024)) }
        val fetch = rig.fetcher.get(request())
        assertIs<NoteeApiFetch.Answer>(fetch)
        assertEquals(1_048_577, fetch.text.length)
    }

    @Test
    fun `an exception of the engine is no answer and does not show the key`() = runBlocking {
        val rig = rig { throw java.io.IOException("asking ${it.url} with $secret failed") }
        val fetch = rig.fetcher.get(request())
        assertEquals(NoteeApiFetch.NoAnswer, fetch)
        assertTrue(secret !in fetch.toString())
    }

    @Test
    fun `an answer slower than the timeout is no answer`() = runBlocking {
        val rig = rig(timeoutMillis = 100) {
            delay(5_000)
            respond("{}")
        }
        assertEquals(NoteeApiFetch.NoAnswer, rig.fetcher.get(request()))
    }

    @Test
    fun `a cancelled get throws the cancellation`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val rig = rig {
            started.complete(Unit)
            awaitCancellation()
        }
        // The get itself must end with the cancellation: a value returned would hide it from the caller
        val outcome = CompletableDeferred<Result<NoteeApiFetch>>()
        val call = launch(start = CoroutineStart.UNDISPATCHED) { outcome.complete(runCatching { rig.fetcher.get(request()) }) }
        started.await()
        call.cancel()
        assertIs<CancellationException>(outcome.await().exceptionOrNull())
        Unit
    }
}
