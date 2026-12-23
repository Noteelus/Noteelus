package com.melanoxy.noteelus.data.search.semantic

import io.ktor.http.URLProtocol
import io.ktor.http.Url
import kotlinx.serialization.Serializable

@Serializable
data class SemanticModelManifest(
    val schemaVersion: Int = 1,
    val defaultModelId: String = SEMANTIC_MODEL_ID,
    val models: List<SemanticModelEntry> = emptyList(),
)

@Serializable
data class SemanticModelEntry(
    val id: String,
    val version: String,
    val revision: String,
    val displayName: String,
    val license: String = "Apache-2.0",
    val dimensions: Int = SEMANTIC_DEFAULT_DIMS,
    val baseUrl: String,
    val packs: Map<String, List<SemanticModelFileSpec>> = emptyMap(),
)

@Serializable
data class SemanticModelFileSpec(
    val path: String,
    val size: Long,
    val sha256: String,
)

private val SHA256_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")

fun isValidModelFileSha256(value: String?): Boolean =
    value != null && SHA256_HEX_REGEX.matches(value.trim())

/**
 * Validates that a model download URL uses HTTPS on a trusted Hugging Face or Noteelus GitHub Releases host,
 * with no userinfo or path traversal segments.
 */
fun isTrustedModelUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return false
    val url = try {
        Url(trimmed)
    } catch (_: Exception) {
        return false
    }
    if (url.protocol != URLProtocol.HTTPS) return false
    if (url.user != null || url.password != null) return false
    val path = url.encodedPath
    if (hasPathTraversal(path)) return false
    val host = url.host.lowercase()
    return when (host) {
        "huggingface.co" -> path.startsWith("/onnx-community/embeddinggemma-2-ONNX/resolve/")
        "github.com" -> path.startsWith("/Noteelus/noteelus.github.io/releases/download/")
        else -> false
    }
}

fun isTrustedManifestUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return false
    val url = try {
        Url(trimmed)
    } catch (_: Exception) {
        return false
    }
    if (url.protocol != URLProtocol.HTTPS) return false
    if (url.user != null || url.password != null) return false
    val path = url.encodedPath
    if (hasPathTraversal(path)) return false
    val host = url.host.lowercase()
    return host == "noteelus.github.io" ||
        (host == "github.com" && path.startsWith("/Noteelus/noteelus.github.io/"))
}

private fun hasPathTraversal(encodedPath: String): Boolean =
    encodedPath.split('/').any { it == ".." || it == "." } || ('%' in encodedPath && (
        encodedPath.contains("%2e", ignoreCase = true) ||
            encodedPath.contains("%2f", ignoreCase = true) ||
            encodedPath.contains("%5c", ignoreCase = true)
        ))

/**
 * Embedded fallback manifest matching `site/models.json` so model downloads work even if
 * `https://noteelus.github.io/models.json` is unreachable or not yet published.
 */
val EMBEDDED_DEFAULT_MODEL_MANIFEST = SemanticModelManifest(
    schemaVersion = 1,
    defaultModelId = SEMANTIC_MODEL_ID,
    models = listOf(
        SemanticModelEntry(
            id = "embeddinggemma-2",
            version = "2026-10-06-q4",
            revision = "daa72c51243991dfcaf9f9137d2c573d8f7790c0",
            displayName = "EmbeddingGemma 2 (Q4)",
            license = "Apache-2.0",
            dimensions = SEMANTIC_DEFAULT_DIMS,
            baseUrl = "https://huggingface.co/onnx-community/embeddinggemma-2-ONNX/resolve/daa72c51243991dfcaf9f9137d2c573d8f7790c0",
            packs = mapOf(
                "text" to listOf(
                    SemanticModelFileSpec("config.json", 5031L, "8d011bfe08b5e345bbe0b81e5c6fd02c381920b345b986047bc2a33ce7b90d1d"),
                    SemanticModelFileSpec("processor_config.json", 1788L, "168f6a08522f3ce5dea596d94d003af2fd691742d4f41fe1f9d8cce76bfbf69c"),
                    SemanticModelFileSpec("tokenizer_config.json", 1599L, "17bd5d6e9364ca49a534e1502076593317c298d4a663623091ed45388f004874"),
                    SemanticModelFileSpec("config_sentence_transformers.json", 1565L, "031e56a498d33c349ab489a21885bcfe25b4fcba841149dc99e1e90d4a7c28f5"),
                    SemanticModelFileSpec("tokenizer.json", 32170510L, "4d777ef5bdc1aa36227abdfb77c3e49e7b9c892d16e1b6bda41c393504828be4"),
                    SemanticModelFileSpec("onnx/model_q4.onnx", 490742L, "f9eeba97acddf139b8ee2ddf04bc30dceafa88de93fadf74d7644e0d61a477a9"),
                    SemanticModelFileSpec("onnx/model_q4.onnx_data", 174028800L, "c3975f2d1ab7a1878ae31a7d7a9b7804a827aff3800b60dfceafce21cac3df49"),
                ),
                "vision" to listOf(
                    SemanticModelFileSpec("onnx/vision_encoder_q4.onnx", 159400L, "7ea284226d4938f0ad921ab091f1d80a9ca699aa802984ef5cd5eec4f4761d96"),
                    SemanticModelFileSpec("onnx/vision_encoder_q4.onnx_data", 108957696L, "0a9d6c927334f152a33dd90874f65d6ea5228999abe6a450d3f7813677fa704c"),
                ),
                "audio" to listOf(
                    SemanticModelFileSpec("onnx/audio_encoder_q4.onnx", 245543L, "c4cce3370e72262280d00293cac038896050a03a8e9a27e10b061ca97510296e"),
                    SemanticModelFileSpec("onnx/audio_encoder_q4.onnx_data", 189075968L, "ba9328e6341360974083085b44b2bba265003bda564740f7c4c23ed9928f17e2"),
                ),
            ),
        )
    ),
)
