package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SemanticModelManagerTest {

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    @Test
    fun trustedUrlAllowlistRejectsArbitraryHostsHttpAndTraversal() {
        assertTrue(isTrustedManifestUrl("https://noteelus.github.io/models.json"))
        assertTrue(isTrustedModelUrl("https://huggingface.co/onnx-community/embeddinggemma-2-ONNX/resolve/abc123/onnx/model_q4.onnx"))
        assertTrue(isTrustedModelUrl("https://github.com/Noteelus/noteelus.github.io/releases/download/v1/model_q4.onnx"))

        assertFalse(isTrustedManifestUrl("http://noteelus.github.io/models.json"))
        assertFalse(isTrustedManifestUrl("https://evil.example.com/models.json"))
        assertFalse(isTrustedModelUrl("https://user@huggingface.co/onnx-community/embeddinggemma-2-ONNX/resolve/abc/a"))
        assertFalse(isTrustedModelUrl("https://huggingface.co/other-org/model/resolve/main/model.onnx"))
        assertFalse(isTrustedModelUrl("https://huggingface.co/onnx-community/embeddinggemma-2-ONNX/resolve/main/../secret"))
        assertFalse(isTrustedModelUrl("https://huggingface.co/onnx-community/embeddinggemma-2-ONNX/resolve/main/%2e%2e/secret"))
    }

    @OptIn(ExperimentalPathApi::class)
    @Test
    fun downloadPackVerifiesSha256AndDetectsModelUpdates() = runTest {
        val dir = Files.createTempDirectory("noteelus-model-mgr")
        try {
            val payload = "onnx-test-payload-123".encodeToByteArray()
            val goodSha = sha256(payload)
            val manifest = SemanticModelManifest(
                schemaVersion = 1,
                defaultModelId = SEMANTIC_MODEL_ID,
                models = listOf(
                    SemanticModelEntry(
                        id = SEMANTIC_MODEL_ID,
                        version = "2026-10-06-q4",
                        revision = "rev1",
                        displayName = "EmbeddingGemma 2",
                        baseUrl = "https://huggingface.co/onnx-community/embeddinggemma-2-ONNX/resolve/rev1",
                        packs = mapOf(
                            "text" to listOf(
                                SemanticModelFileSpec("tokenizer.json", payload.size.toLong(), goodSha),
                            ),
                            "vision" to listOf(
                                SemanticModelFileSpec("onnx/vision_encoder_q4.onnx", payload.size.toLong(), "0".repeat(64)),
                            ),
                        ),
                    )
                ),
            )
            val jsonStr = Json { encodeDefaults = true }.encodeToString(SemanticModelManifest.serializer(), manifest)

            var servedVersion = "2026-10-06-q4"
            val client = HttpClient(MockEngine { request ->
                val url = request.url.toString()
                when {
                    url.endsWith("/models.json") -> {
                        val dynamicManifest = manifest.copy(
                            models = listOf(manifest.models.first().copy(version = servedVersion))
                        )
                        respond(
                            content = Json { encodeDefaults = true }.encodeToString(SemanticModelManifest.serializer(), dynamicManifest),
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json"),
                        )
                    }
                    url.endsWith("/tokenizer.json") || url.endsWith("/vision_encoder_q4.onnx") -> {
                        respond(content = payload, status = HttpStatusCode.OK)
                    }
                    else -> respond("not found", HttpStatusCode.NotFound)
                }
            })

            val settings = SemanticSettingsStore(InMemoryDeviceSettings())
            val mgr = SemanticModelManager(dir.toFile(), settings, httpClient = client)

            // Valid text download succeeds & installs files atomically
            val textRes = mgr.downloadPack(SemanticPackKind.TEXT)
            assertTrue(textRes.isSuccess)
            assertTrue(mgr.packStatesFlow.value[SemanticPackKind.TEXT] is SemanticPackState.Installed)
            assertTrue(File(mgr.activeVersionDir(), "tokenizer.json").isFile)

            // Corrupt SHA-256 on vision pack fails & cleans up
            val badVisionRes = mgr.downloadPack(SemanticPackKind.VISION)
            assertTrue(badVisionRes.isFailure)
            assertFalse(File(mgr.activeVersionDir(), "onnx/vision_encoder_q4.onnx").exists())
            assertFalse(File(mgr.activeVersionDir(), "onnx/vision_encoder_q4.onnx.part").exists())

            // Update check detects new remote version
            servedVersion = "2026-11-01-q4"
            val update = assertNotNull(mgr.checkForUpdatesIfDue(force = true))
            assertEquals("2026-11-01-q4", update.availableVersion)
            assertFalse(update.isDismissed)

            mgr.dismissUpdate()
            assertTrue(mgr.availableUpdateFlow.value?.isDismissed == true)

            mgr.removePack(SemanticPackKind.TEXT)
            assertNull(mgr.activeVersionDir())
            assertTrue(mgr.packStatesFlow.value[SemanticPackKind.TEXT] is SemanticPackState.NotInstalled)
        } finally {
            dir.deleteRecursively()
        }
    }
}
