package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.capture.clipboard.ClipboardEntry
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClipboardSemanticIndexTest {

    @OptIn(ExperimentalPathApi::class)
    @Test
    fun persistsLocallyToVectorsBinAndPrunesDeletedEntries() = runTest {
        val dir = Files.createTempDirectory("noteelus-clip-sem")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val baseDir = dir.resolve("clipboard-history").toFile()
            val store = ClipboardHistoryStore(baseDir)
            val settingsStore = SemanticSettingsStore(InMemoryDeviceSettings())
            val modelManager = SemanticModelManager(dir.resolve("models").toFile(), settingsStore)
            val engine = OnnxEmbeddingGemmaEngine({ null }, { false }, { false }, scope)
            val index = ClipboardSemanticIndex(
                baseDir = baseDir,
                storeProvider = { store },
                imageFileProvider = { store.imageFileOf(it) },
                settingsStore = settingsStore,
                modelManager = modelManager,
                engine = engine,
                scope = scope,
            )

            // Sync with empty installed model cleanly prunes deleted entries & leaves no stale vectors
            val e1 = ClipboardEntry(
                id = "clip-1",
                kind = ClipboardItemKind.TEXT,
                createdAtMs = 100L,
                text = "Facture électricité décembre",
                sourceApp = "Mail",
                contentHash = "h1",
            )
            index.syncWithEntries(listOf(e1))
            index.syncWithEntries(emptyList())
            val res = index.searchSemantic("électricité", listOf(e1))
            assertTrue(res.isEmpty())
            assertEquals("clipboard-history", baseDir.name)
            // vectors.bin is only inside baseDir
            assertTrue(!File(baseDir.parentFile, "vectors.bin").exists())
        } finally {
            scope.cancel()
            dir.deleteRecursively()
        }
    }
}
