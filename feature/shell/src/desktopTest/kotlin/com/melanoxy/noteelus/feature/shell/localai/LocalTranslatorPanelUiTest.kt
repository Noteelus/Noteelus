package com.melanoxy.noteelus.feature.shell.localai

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.filekit.FilePicker
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.data.localai.LocalAiBridge
import com.melanoxy.noteelus.data.localai.LocalAiRequestOptions
import com.melanoxy.noteelus.data.localai.LocalAiService
import com.melanoxy.noteelus.data.localai.LocalAiStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import java.io.File
import java.nio.file.Files
import java.util.Locale
import javax.swing.SwingUtilities
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class LocalTranslatorPanelUiTest {

    private val defaultLocale = Locale.getDefault()
    private val tempFiles = mutableListOf<File>()

    @BeforeTest
    fun setUp() {
        Locale.setDefault(Locale.US)
        stopKoin()
    }

    @AfterTest
    fun tearDown() {
        LocalAiBridge.detach()
        stopKoin()
        Locale.setDefault(defaultLocale)
        tempFiles.forEach { runCatching { it.delete() } }
        tempFiles.clear()
    }

    private fun makeTempFile(name: String, bytes: ByteArray): File {
        val f = Files.createTempFile("noteelus_ocr_test_", "_$name").toFile()
        f.writeBytes(bytes)
        tempFiles += f
        return f
    }

    private fun collectNodes(node: SemanticsNode, out: MutableList<SemanticsNode>) {
        out += node
        node.children.forEach { collectNodes(it, out) }
    }

    private fun allNodes(scene: ImageComposeScene): List<SemanticsNode> {
        val out = mutableListOf<SemanticsNode>()
        SwingUtilities.invokeAndWait {
            scene.semanticsOwners.forEach { owner ->
                collectNodes(owner.rootSemanticsNode, out)
            }
        }
        return out
    }

    private fun allTexts(scene: ImageComposeScene): List<String> =
        allNodes(scene).mapNotNull { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
        }

    private fun findClickableByText(scene: ImageComposeScene, predicate: (String) -> Boolean): SemanticsNode? {
        val nodes = allNodes(scene)
        return nodes.firstOrNull { node ->
            val hasClick = node.config.getOrNull(SemanticsActions.OnClick) != null
            if (!hasClick) return@firstOrNull false
            val selfAndDesc = mutableListOf<SemanticsNode>()
            collectNodes(node, selfAndDesc)
            selfAndDesc.any { child ->
                val t = child.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                t != null && predicate(t)
            }
        }
    }

    private fun clickNode(scene: ImageComposeScene, predicate: (String) -> Boolean, label: String) {
        val node = findClickableByText(scene, predicate)
        assertNotNull(node, "Could not find clickable node matching '$label'. Texts=${allTexts(scene)}")
        SwingUtilities.invokeAndWait {
            node.config[SemanticsActions.OnClick].action?.invoke()
        }
    }

    private fun pumpFrames(scene: ImageComposeScene, count: Int = 8) {
        var now = System.nanoTime()
        repeat(count) {
            Thread.sleep(20L)
            now += 20_000_000L
            SwingUtilities.invokeAndWait { scene.render(now) }
        }
    }

    private fun waitUntil(scene: ImageComposeScene, timeoutMs: Long = 3_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        var now = System.nanoTime()
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(20L)
            now += 20_000_000L
            SwingUtilities.invokeAndWait { scene.render(now) }
        }
        assertTrue(condition(), "Timed out waiting for condition. Texts=${allTexts(scene)}")
    }

    private fun createScene(content: @androidx.compose.runtime.Composable () -> Unit): ImageComposeScene {
        lateinit var scene: ImageComposeScene
        SwingUtilities.invokeAndWait {
            scene = ImageComposeScene(width = 800, height = 560, density = Density(1f)) {
                CompositionLocalProvider(
                    LocalAppConfiguration provides AppConfiguration(
                        screenWidthInDp = 800.dp,
                        screenHeightInDp = 560.dp,
                    ),
                ) {
                    NoteeTheme {
                        content()
                    }
                }
            }
        }
        pumpFrames(scene, 4)
        return scene
    }

    @Test
    fun switchingTargetLanguageUsesExplicitOverrideImmediatelyAndHandlesInFlightCancellation() {
        val recordedCalls = mutableListOf<Triple<String, String, String>>()
        val firstGate = CompletableDeferred<Unit>()
        val secondGate = CompletableDeferred<Unit>()

        val fakeStatus = LocalAiStatus(isDesktopSupported = true, isLlmReady = true, isOcrReady = true)
        val fakeService = object : LocalAiService {
            override val statusFlow: StateFlow<LocalAiStatus> = MutableStateFlow(fakeStatus).asStateFlow()

            override fun translateStream(
                text: String,
                sourceLang: String,
                targetLang: String,
                preserveMarkdown: Boolean,
                options: LocalAiRequestOptions,
            ): Flow<String> = flow {
                synchronized(recordedCalls) {
                    recordedCalls += Triple(text, sourceLang, targetLang)
                }
                when (targetLang) {
                    "fr" -> {
                        emit("Début ")
                        firstGate.await()
                        emit("FR-stale")
                    }
                    "es" -> {
                        emit("Hola ")
                        secondGate.await()
                        emit("mundo")
                    }
                    "en" -> emit("English-explicit")
                    else -> emit("[$targetLang]$text")
                }
            }
        }
        LocalAiBridge.attach(fakeService, fakeStatus)

        val scene = createScene {
            LocalTranslatorPanel(
                initialSourceText = "Hello world",
                initialSourceLang = "auto",
                initialTargetLang = "fr",
                autoTranslateOnOpen = true,
            )
        }
        try {
            // 1. Auto-translate starts streaming to French and pauses at firstGate
            waitUntil(scene) { synchronized(recordedCalls) { recordedCalls.size >= 1 } }
            assertEquals("fr", synchronized(recordedCalls) { recordedCalls.first().third })

            // 2. Switch target language to Spanish while French stream is STILL in flight
            clickNode(scene, { it.startsWith("Français") }, "target language Français")
            pumpFrames(scene, 4)
            clickNode(scene, { it.startsWith("Español") }, "Español option")

            // Must invoke translateStream with targetLang="es" immediately on the same frame
            waitUntil(scene) { synchronized(recordedCalls) { recordedCalls.size >= 2 } }
            assertEquals("es", synchronized(recordedCalls) { recordedCalls[1].third })

            // Even after cancelled French job finishes its finally block, Spanish stream must still be streaming ("Stop" visible)
            pumpFrames(scene, 6)
            assertTrue(
                allTexts(scene).any { it.contains("Hola") },
                "Expected Spanish partial output while streaming. Texts=${allTexts(scene)}",
            )
            assertTrue(
                allTexts(scene).any { it == "Stop" },
                "Expected Stop button to remain visible while Spanish stream is still running (cancellation race guard). Texts=${allTexts(scene)}",
            )

            // Finish Spanish stream -> full Spanish text appears and stale French chunk never contaminates
            secondGate.complete(Unit)
            waitUntil(scene) { allTexts(scene).any { it == "Hola mundo" } }
            assertTrue(allTexts(scene).none { it.contains("FR-stale") })

            // 3. Explicitly choosing "English" for English input must NOT auto-flip back to "fr"
            clickNode(scene, { it.startsWith("Español") }, "target language Español")
            pumpFrames(scene, 4)
            clickNode(scene, { it.startsWith("English") }, "English option")
            waitUntil(scene) { synchronized(recordedCalls) { recordedCalls.size >= 3 } }
            assertEquals("en", synchronized(recordedCalls) { recordedCalls[2].third })
            waitUntil(scene) { allTexts(scene).any { it == "English-explicit" } }
        } finally {
            firstGate.complete(Unit)
            secondGate.complete(Unit)
            SwingUtilities.invokeAndWait { scene.close() }
        }
    }

    @Test
    fun ocrImagePickerDisplaysUserFeedbackOnEmptyBytesAndEmptyTextAndTranslatesWhenNonEmpty() {
        var nextPickedFile: File? = null
        var nextOcrResult: Result<String> = Result.success("")
        val translatedInputs = mutableListOf<String>()

        startKoin {
            modules(
                module {
                    single<FilePicker> {
                        object : FilePicker {
                            override suspend fun pickFiles(extensions: List<String>): List<PlatformFile> =
                                nextPickedFile?.let { listOf(PlatformFile(it)) } ?: emptyList()

                            override suspend fun pickFolder(): String? = null
                        }
                    }
                },
            )
        }

        val fakeStatus = LocalAiStatus(isDesktopSupported = true, isLlmReady = true, isOcrReady = true)
        val fakeService = object : LocalAiService {
            override val statusFlow: StateFlow<LocalAiStatus> = MutableStateFlow(fakeStatus).asStateFlow()

            override suspend fun extractTextFromImage(imageBytes: ByteArray, languageHint: String): Result<String> =
                nextOcrResult

            override fun translateStream(
                text: String,
                sourceLang: String,
                targetLang: String,
                preserveMarkdown: Boolean,
                options: LocalAiRequestOptions,
            ): Flow<String> = flow {
                synchronized(translatedInputs) { translatedInputs += text }
                emit("Traduit: $text")
            }
        }
        LocalAiBridge.attach(fakeService, fakeStatus)

        val scene = createScene {
            LocalTranslatorPanel(
                initialSourceText = "",
                initialSourceLang = "auto",
                initialTargetLang = "fr",
                autoTranslateOnOpen = false,
            )
        }
        try {
            // Case A: empty / 0-byte image file -> displays image_text_none feedback
            nextPickedFile = makeTempFile("empty.png", ByteArray(0))
            clickNode(scene, { it == "OCR image" }, "OCR image button (empty bytes)")
            waitUntil(scene) {
                allTexts(scene).any { it.contains("No text found", ignoreCase = true) }
            }
            assertTrue(synchronized(translatedInputs) { translatedInputs.isEmpty() })

            // Case B: valid bytes but OCR returns whitespace/empty text -> displays image_text_none feedback
            nextPickedFile = makeTempFile("blank.png", byteArrayOf(1, 2, 3, 4))
            nextOcrResult = Result.success("   \n  ")
            clickNode(scene, { it == "OCR image" }, "OCR image button (blank OCR)")
            waitUntil(scene) {
                allTexts(scene).any { it.contains("No text found", ignoreCase = true) }
            }
            assertTrue(synchronized(translatedInputs) { translatedInputs.isEmpty() })

            // Case C: valid bytes with extracted text -> clears error, sets source, translates immediately
            nextOcrResult = Result.success("Hello OCR world")
            clickNode(scene, { it == "OCR image" }, "OCR image button (valid OCR)")
            waitUntil(scene) {
                allTexts(scene).any { it == "Traduit: Hello OCR world" }
            }
            assertEquals(listOf("Hello OCR world"), synchronized(translatedInputs) { translatedInputs.toList() })
        } finally {
            SwingUtilities.invokeAndWait { scene.close() }
        }
    }
}
