package com.melanoxy.noteelus.data.comictranslation

import com.melanoxy.noteelus.data.localai.ThinkingTagFilter
import io.ktor.client.HttpClient
import io.ktor.client.engine.java.Java
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.io.encoding.Base64

private val llmJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

data class LlmTranslationInputRegion(
    val id: String,
    val kind: RegionKind,
    val sourceText: String,
    val charBudget: Int,
    val isShouting: Boolean,
    val isCaption: Boolean,
)

data class LlmTranslationOutputItem(
    val id: String,
    val translation: String,
    val sfxGloss: String? = null,
)

/**
 * Validates that [rawEndpoint] uses HTTP/HTTPS and strictly targets loopback unless
 * [allowNonLoopback] is explicitly enabled by the user.
 */
fun isAllowedLocalLlmEndpoint(rawEndpoint: String, allowNonLoopback: Boolean): Boolean {
    val parsed = try {
        Url(rawEndpoint.trim())
    } catch (_: Exception) {
        return false
    }
    if (parsed.protocol != URLProtocol.HTTP && parsed.protocol != URLProtocol.HTTPS) return false
    if (parsed.user != null || parsed.password != null) return false
    val host = parsed.host.lowercase().trim('[', ']')
    val isLoopback = host == "127.0.0.1" || host == "localhost" || host == "::1" || host == "0:0:0:0:0:0:0:1"
    return isLoopback || allowNonLoopback
}

fun normalizeOpenAiBaseUrl(rawEndpoint: String): String =
    rawEndpoint.trim().trimEnd('/')

fun localLlmHttpClient(): HttpClient = HttpClient(Java) {
    expectSuccess = false
    install(HttpTimeout) {
        connectTimeoutMillis = 5_000L
        socketTimeoutMillis = 120_000L
        requestTimeoutMillis = 180_000L
    }
}

class LocalLlmTranslationClient(
    private val httpClient: HttpClient = localLlmHttpClient(),
) : AutoCloseable {

    suspend fun discoverModels(
        endpoint: String,
        allowNonLoopback: Boolean = false,
    ): Result<List<String>> {
        if (!isAllowedLocalLlmEndpoint(endpoint, allowNonLoopback)) {
            return Result.failure(SecurityException("Blocked non-loopback LLM endpoint: $endpoint"))
        }
        return runCatching {
            val base = normalizeOpenAiBaseUrl(endpoint)
            val resp = httpClient.get("$base/models")
            if (!resp.status.isSuccess()) {
                throw IllegalStateException("LLM server returned HTTP ${resp.status.value}")
            }
            val root = llmJson.parseToJsonElement(resp.bodyAsText()).jsonObject
            root["data"]?.jsonArray.orEmpty()
                .mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank) }
                .distinct()
                .sorted()
        }
    }

    suspend fun probeLocalServer(
        endpoint: String,
        timeoutMs: Long = 1_200L,
    ): List<String>? = withTimeoutOrNull(timeoutMs) {
        discoverModels(endpoint, allowNonLoopback = false).getOrNull()
    }

    suspend fun translatePage(
        config: ComicTranslationConfig,
        sourceLang: String,
        targetLang: String,
        regions: List<LlmTranslationInputRegion>,
        previousPagesContext: List<String>,
        glossary: ComicSeriesGlossary?,
        isSealedComic: Boolean,
        annotatedPageJpeg: ByteArray? = null,
    ): Result<List<LlmTranslationOutputItem>> {
        if (regions.isEmpty()) return Result.success(emptyList())
        if (isSealedComic && !config.allowLlmForSealedComics) {
            return Result.failure(
                SecurityException("Local LLM is disabled for sealed containers by default."),
            )
        }
        // Sealed comics are strictly restricted to loopback even when explicitly allowed.
        val allowNonLoopback = config.allowNonLoopbackLlm && !isSealedComic
        if (!isAllowedLocalLlmEndpoint(config.localLlmEndpoint, allowNonLoopback)) {
            return Result.failure(
                SecurityException("Blocked non-loopback LLM endpoint: ${config.localLlmEndpoint}"),
            )
        }
        if (config.localLlmModel.isBlank()) {
            return Result.failure(IllegalStateException("No local LLM model selected."))
        }

        val promptText = buildPageTranslationPrompt(
            sourceLang = sourceLang,
            targetLang = targetLang,
            regions = regions,
            previousPagesContext = previousPagesContext,
            glossary = glossary,
        )

        val userContentJson = if (config.localLlmVisionEnabled && annotatedPageJpeg != null && annotatedPageJpeg.isNotEmpty()) {
            val b64 = Base64.encode(annotatedPageJpeg)
            """[{"type":"text","text":${llmJson.encodeToString(kotlinx.serialization.serializer<String>(), promptText)}},{"type":"image_url","image_url":{"url":"data:image/jpeg;base64,$b64"}}]"""
        } else {
            llmJson.encodeToString(kotlinx.serialization.serializer<String>(), promptText)
        }

        val systemMsg = "You are an expert comic book, BD, manga, and webtoon translator. " +
            "Translate naturally and concisely so text fits speech bubbles. " +
            "Respond ONLY with a valid JSON array matching the requested schema, no markdown fences or commentary."

        val body = """
            {
              "model": ${llmJson.encodeToString(kotlinx.serialization.serializer<String>(), config.localLlmModel)},
              "temperature": 0.25,
              "messages": [
                {"role": "system", "content": ${llmJson.encodeToString(kotlinx.serialization.serializer<String>(), systemMsg)}},
                {"role": "user", "content": $userContentJson}
              ]
            }
        """.trimIndent()

        return runCatching {
            val base = normalizeOpenAiBaseUrl(config.localLlmEndpoint)
            val resp = httpClient.post("$base/chat/completions") {
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (!resp.status.isSuccess()) {
                throw IllegalStateException("LLM translation failed (HTTP ${resp.status.value})")
            }
            val parsed = llmJson.parseToJsonElement(resp.bodyAsText()).jsonObject
            val content = parsed["choices"]?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
                .orEmpty()
            parseLlmTranslationJson(content)
                ?: throw IllegalStateException("Local LLM returned invalid JSON payload")
        }
    }

    /**
     * Streams a general-purpose chat completion from an OpenAI-compatible local LLM server
     * (Ollama / LM Studio), strictly enforcing loopback unless [allowNonLoopback] is true.
     */
    fun chatCompletionStream(
        endpoint: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        allowNonLoopback: Boolean = false,
        maxTokens: Int = 768,
    ): Flow<String> = flow {
        if (!isAllowedLocalLlmEndpoint(endpoint, allowNonLoopback)) {
            throw SecurityException("Blocked non-loopback LLM endpoint: $endpoint")
        }
        if (model.isBlank()) {
            throw IllegalStateException("No local LLM model selected.")
        }
        val body = """
            {
              "model": ${llmJson.encodeToString(kotlinx.serialization.serializer<String>(), model)},
              "temperature": 0.25,
              "max_tokens": ${maxTokens.coerceIn(32, 2048)},
              "stream": true,
              "messages": [
                {"role": "system", "content": ${llmJson.encodeToString(kotlinx.serialization.serializer<String>(), systemPrompt)}},
                {"role": "user", "content": ${llmJson.encodeToString(kotlinx.serialization.serializer<String>(), userPrompt)}}
              ]
            }
        """.trimIndent()
        val base = normalizeOpenAiBaseUrl(endpoint)
        val thinkFilter = ThinkingTagFilter()
        var sawSse = false
        val rawFallback = StringBuilder()

        httpClient.preparePost("$base/chat/completions") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.execute { response ->
            if (!response.status.isSuccess()) {
                throw IllegalStateException("Local LLM request failed (HTTP ${response.status.value})")
            }
            val channel = response.bodyAsChannel()
            while (true) {
                currentCoroutineContext().ensureActive()
                val line = channel.readUTF8Line() ?: break
                val trimmed = line.trim()
                if (trimmed.isEmpty()) continue
                if (trimmed.startsWith("data:")) {
                    sawSse = true
                    val payload = trimmed.removePrefix("data:").trim()
                    if (payload == "[DONE]") break
                    val delta = runCatching {
                        val obj = llmJson.parseToJsonElement(payload).jsonObject
                        val choice = obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                        choice?.get("delta")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                            ?: choice?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                    }.getOrNull()
                    if (!delta.isNullOrEmpty()) {
                        val clean = thinkFilter.push(delta)
                        if (clean.isNotEmpty()) emit(clean)
                    }
                } else if (!sawSse) {
                    rawFallback.append(line)
                }
            }
        }
        if (!sawSse && rawFallback.isNotEmpty()) {
            val content = runCatching {
                val parsed = llmJson.parseToJsonElement(rawFallback.toString()).jsonObject
                parsed["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("message")?.jsonObject
                    ?.get("content")?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            if (!content.isNullOrEmpty()) {
                val clean = thinkFilter.push(content)
                if (clean.isNotEmpty()) emit(clean)
            }
        }
        val tail = thinkFilter.finish()
        if (tail.isNotEmpty()) emit(tail)
    }.flowOn(Dispatchers.IO)

    override fun close() {
        runCatching { httpClient.close() }
    }
}

fun buildPageTranslationPrompt(
    sourceLang: String,
    targetLang: String,
    regions: List<LlmTranslationInputRegion>,
    previousPagesContext: List<String>,
    glossary: ComicSeriesGlossary?,
): String = buildString {
    appendLine("Translate all comic regions from '$sourceLang' to '$targetLang' preserving reading order, tone, pronouns, and bubble length budgets.")
    appendLine("For SFX_DRAWN items, provide a short localized sound gloss in `sfxGloss` (and leave `translation` equal to the same short gloss).")
    if (glossary != null && (glossary.characterNames.isNotEmpty() || glossary.terms.isNotEmpty() || glossary.formalityNotes.isNotBlank())) {
        appendLine()
        appendLine("Series glossary:")
        if (glossary.characterNames.isNotEmpty()) appendLine("- Names: ${glossary.characterNames}")
        if (glossary.terms.isNotEmpty()) appendLine("- Terms: ${glossary.terms}")
        if (glossary.formalityNotes.isNotBlank()) appendLine("- Formality/Tone: ${glossary.formalityNotes}")
    }
    if (previousPagesContext.isNotEmpty()) {
        appendLine()
        appendLine("Previous pages dialogue context (for continuity only, do NOT re-output):")
        previousPagesContext.takeLast(2).forEachIndexed { idx, line ->
            appendLine("[Prev-${previousPagesContext.takeLast(2).size - idx}] ${line.take(900)}")
        }
    }
    appendLine()
    appendLine("Regions JSON:")
    appendLine(
        llmJson.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(LlmRegionWire.serializer()),
            regions.map {
                LlmRegionWire(
                    id = it.id,
                    kind = it.kind.name,
                    sourceText = it.sourceText,
                    charBudget = it.charBudget,
                    isShouting = it.isShouting,
                    isCaption = it.isCaption,
                )
            },
        ),
    )
    appendLine()
    appendLine("""Output strictly as a JSON array: [{"id":"r00","translation":"...","sfxGloss":null}]""")
}

@Serializable
private data class LlmRegionWire(
    val id: String,
    val kind: String,
    val sourceText: String,
    val charBudget: Int,
    val isShouting: Boolean,
    val isCaption: Boolean,
)

/**
 * Extracts and parses a JSON array of translated regions even if a local LLM wraps it in
 * markdown code fences or thinking text.
 */
fun parseLlmTranslationJson(raw: String): List<LlmTranslationOutputItem>? {
    val trimmed = raw.trim()
        .replace(Regex("(?s)<think>.*?</think>"), "")
        .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*```$"), "")
        .trim()
    val start = trimmed.indexOf('[')
    val end = trimmed.lastIndexOf(']')
    if (start < 0 || end <= start) return null
    val slice = trimmed.substring(start, end + 1)
    return runCatching {
        val arr: JsonArray = llmJson.parseToJsonElement(slice).jsonArray
        arr.mapNotNull { el ->
            val obj: JsonObject = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val tr = obj["translation"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            val gloss = obj["sfxGloss"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
            LlmTranslationOutputItem(id = id, translation = tr, sfxGloss = gloss)
        }
    }.getOrNull()
}

private val EMBEDDING_MODEL_MARKERS = listOf("embed", "bge", "e5-", "minilm", "rerank")
private val PREFERRED_CHAT_MARKERS = listOf("qwen", "gemma", "llama", "mistral", "deepseek", "phi", "claude", "gpt")

/**
 * Picks a sensible default model for comic translation from a discovered local LLM model list,
 * filtering out obvious embedding-only models when alternatives exist.
 */
fun pickBestComicTranslationModel(models: List<String>): String? {
    if (models.isEmpty()) return null
    val candidates = models.filterNot { model ->
        val lower = model.lowercase()
        EMBEDDING_MODEL_MARKERS.any { lower.contains(it) }
    }.ifEmpty { models }
    return candidates.firstOrNull { model ->
        val lower = model.lowercase()
        PREFERRED_CHAT_MARKERS.any { lower.contains(it) }
    } ?: candidates.firstOrNull()
}
