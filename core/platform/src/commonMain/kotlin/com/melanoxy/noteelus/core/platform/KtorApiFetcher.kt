package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.notee.NoteeApiFetch
import com.melanoxy.noteelus.core.notee.NoteeApiFetcher
import com.melanoxy.noteelus.core.notee.NoteeApiRequest
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.readByteArray

// The most of an answer that is read: 1 MB and one byte more, so that the JSON reader sees it is too large
private const val MAX_ANSWER_BYTES = 1_048_576L + 1
private const val API_TIMEOUT_MILLIS = 10_000L

// The client of an engine for the api fences: no redirect is followed (it would carry the headers,
// which can hold a key, to another host), a status is read and not thrown, and a call ends at the timeout
fun noteeApiClient(engine: HttpClientEngine, timeoutMillis: Long = API_TIMEOUT_MILLIS): HttpClient =
    HttpClient(engine) { configureNoteeApi(timeoutMillis) }

fun <T : HttpClientEngineConfig> noteeApiClient(engineFactory: HttpClientEngineFactory<T>, timeoutMillis: Long = API_TIMEOUT_MILLIS): HttpClient =
    HttpClient(engineFactory) { configureNoteeApi(timeoutMillis) }

private fun <T : HttpClientEngineConfig> HttpClientConfig<T>.configureNoteeApi(timeoutMillis: Long) {
    followRedirects = false
    expectSuccess = false
    install(HttpTimeout) { requestTimeoutMillis = timeoutMillis }
}

// Asks an api with Ktor: one GET, https only, to the host of the request and to no other
class KtorApiFetcher(private val client: HttpClient) : NoteeApiFetcher {

    override suspend fun get(request: NoteeApiRequest): NoteeApiFetch {
        // The host as Ktor reads the url is the one that is connected to: it must be the host of the
        // request, the only one its keys are for
        val url = try {
            Url(request.url)
        } catch (_: Exception) {
            return NoteeApiFetch.NoAnswer
        }
        if (url.protocol != URLProtocol.HTTPS || !url.host.equals(request.host, ignoreCase = true)) return NoteeApiFetch.NoAnswer

        return try {
            client.prepareGet(url) {
                request.headers.forEach { (name, value) -> header(name, value) }
            }.execute { response ->
                if (!response.status.isSuccess()) return@execute NoteeApiFetch.HttpError(response.status.value)
                // Reads at most 1 MB and one byte: a larger body is never read to its end
                val channel = response.bodyAsChannel()
                val bytes = channel.readRemaining(MAX_ANSWER_BYTES).readByteArray()
                channel.cancel(null)
                NoteeApiFetch.Answer(bytes.decodeToString())
            }
        } catch (_: CancellationException) {
            // A call cancelled by its caller ends; one that a timeout cancelled is just no answer
            currentCoroutineContext().ensureActive()
            NoteeApiFetch.NoAnswer
        } catch (_: Exception) {
            // Never its message: an exception of the engine can hold the url, and a url can hold a key
            NoteeApiFetch.NoAnswer
        }
    }
}
