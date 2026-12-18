package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.cipher.ContainerCipher
import com.melanoxy.noteelus.data.cipher.platformCipherSuite
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_MODALITY_IMAGE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_MODALITY_SEALED
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_MODALITY_TEXT
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_FILE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_SEALED_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerBranch
import com.melanoxy.noteelus.data.local.domain.model.FolderBranch
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.data.local.domain.model.SpaceBranch
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.data.search.DeepSearchAttachment
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchDocument
import com.melanoxy.noteelus.data.search.DeepSearchEngine
import com.melanoxy.noteelus.data.search.DeepSearchResultKind
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.data.search.buildDeepSearchCorpus
import com.melanoxy.noteelus.data.services.GalleryFile
import com.melanoxy.noteelus.data.services.GalleryKind
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.Encryption
import com.melanoxy.noteelus.data.vault.VaultFixture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SemanticUpgradeAuditTest {

    private fun qVec(vararg axisWeights: Pair<Int, Float>): ByteArray {
        val raw = FloatArray(SEMANTIC_DEFAULT_DIMS) { 0.005f }
        for ((axis, weight) in axisWeights) raw[axis] = weight
        return SemanticVectorCodec.quantizeInt8(
            SemanticVectorCodec.truncateAndNormalize(raw, SEMANTIC_DEFAULT_DIMS)
        )
    }

    @Test
    fun chunkerExtractsWebClipExcerptHeadingContinuationPathAndCleanAttachmentTitle() {
        val raw = buildString {
            appendLine("# Voyage Portugal")
            appendLine("## Jour 1")
            for (i in 1..8) appendLine("Visite détaillée du quartier historique numéro $i avec tramways et azulejos.")
            appendLine("## Jour 2")
            for (i in 1..8) appendLine("Excursion à Sintra et palais coloré numéro $i dans la montagne.")
            appendLine(""":::webclip[Guide Lisbonne]{url="https://visitlisboa.example.com/guide" mode="bookmark" domain="visitlisboa.example.com" excerpt="Meilleurs belvédères et horaires du tram 28"}""")
            appendLine(":::")
        }

        val cleaned = SemanticTextChunker.cleanNoteeText(raw).joinToString("\n") { it.second }
        assertTrue("Meilleurs belvédères et horaires du tram 28" in cleaned)
        assertTrue("visitlisboa.example.com" in cleaned)

        val chunks = SemanticTextChunker.chunkNote("Lisbonne", raw, maxChars = 420, overlapChars = 60, maxChunks = 10)
        assertTrue(chunks.size >= 3)
        // Continuation chunks preserve active section heading context
        assertTrue(chunks.drop(1).any { it.text.startsWith("[Voyage Portugal › Jour ") })

        // Path context formatting + query task detection
        assertEquals(
            "title: La valise · Perso / Voyages | text: passeport",
            SemanticTextChunker.formatDocument("La valise", "passeport", pathContext = "Perso / Voyages"),
        )
        assertEquals(SemanticQueryTask.SEARCH, SemanticTextChunker.detectQueryTask("lisbonne"))
        assertEquals(SemanticQueryTask.QA, SemanticTextChunker.detectQueryTask("Quand part mon train pour Lyon ?"))
        assertEquals(SemanticQueryTask.CODE, SemanticTextChunker.detectQueryTask("fun embedQuery mutex"))

        // Clean attachment title strips CleanShot / IMG / UUID noise while keeping semantic legends
        assertNull(
            SemanticTextChunker.cleanSemanticAttachmentTitle(
                displayName = "CleanShot 2026-11-16 at 13.09.56@2x.png",
                legends = listOf("IMG_20261218_142233.jpg"),
            )
        )
        assertEquals(
            "Facture plombier · Réparation douche · Dégâts des eaux",
            SemanticTextChunker.cleanSemanticAttachmentTitle(
                displayName = "CleanShot 2026-11-16 at 13.09.56@2x.png",
                legends = listOf("Facture plombier"),
                description = "Réparation douche",
                hostNoteTitles = listOf("Dégâts des eaux"),
            ),
        )
    }

    @Test
    fun plainAndPagedDocumentChunkersPreserveCodeAndPdfPageNumbers() {
        val csv = "id,name,amount\n1,::notee-like,120\n2,Plombier,181.50"
        val plainChunks = SemanticTextChunker.chunkPlainDocument("budget.csv", csv)
        assertEquals(1, plainChunks.size)
        assertTrue("::notee-like" in plainChunks.single().text)

        val pages = listOf(
            1 to "Page une résumé de la facture plomberie " + "a ".repeat(220),
            2 to "Page deux détails des travaux et garantie décennale",
        )
        val pagedChunks = SemanticTextChunker.chunkPagedDocument("facture.pdf", pages, maxChars = 300, overlapChars = 40)
        assertTrue(pagedChunks.size >= 2)
        assertEquals(1, pagedChunks.first().lineNumber)
        assertEquals(2, pagedChunks.last().lineNumber)
    }

    @Test
    fun deepSearchAndIndexerExtractWhiteboardAndInlineImageAttachments() {
        val boardImg = "11111111-2222-4333-8444-555555555555.png"
        val inlineImg = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee.jpg"
        val content = """
            # Architecture
            - Voir schéma inline ![Schéma inline]($inlineImg) ici
            ```board Architecture {file=99999999-8888-4777-8666-555555555555.noteeboard}
            - ![Diagramme réseau]($boardImg)
            - [el_1] Sync engine
            ```
        """.trimIndent()

        // DeepSearchEngine fix: board images are now captured in DeepSearchCorpus
        val note = NoteEntity(id = 1L, folderId = 1L, title = "Architecture", content = content)
        val tree = SpacesTree(
            spaces = listOf(
                SpaceBranch(
                    space = SpaceEntity(id = 1L, uuid = "s1", name = "Travail", accentColor = AccentColor.Blue),
                    tree = NotesTree(folders = listOf(FolderBranch(FolderEntity(id = 1L, name = "Docs"), listOf(note))), containers = emptyList()),
                )
            ),
            activeSpaceId = 1L,
        )
        val corpus = buildDeepSearchCorpus(tree)
        val corpusAtts = corpus.documents.single().attachments.map { it.storedName }.toSet()
        assertTrue(boardImg in corpusAtts, "Expected whiteboard image in DeepSearchCorpus, got $corpusAtts")

        // DesktopSemanticIndexer extracts both whiteboard and inline embeds
        VaultFixture().use { fixture ->
            val settingsStore = SemanticSettingsStore(com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings())
            val modelManager = SemanticModelManager(File(fixture.folder, "models"), settingsStore)
            val engine = OnnxEmbeddingGemmaEngine({ null }, { false }, { false }, fixture.scope)
            val indexer = DesktopSemanticIndexer(
                noteRepository = fixture.repository,
                vectorDao = fixture.database.semanticVectorDao(),
                documentFileDao = fixture.database.documentFileDao(),
                storage = com.melanoxy.noteelus.data.services.FolderFileStorageManager(fixture.folder),
                vault = fixture.vault,
                appLock = null,
                mediaEditorEngine = null,
                settingsStore = settingsStore,
                modelManager = modelManager,
                engine = engine,
                driveSyncService = null,
                scope = fixture.scope,
            )
            val extracted = indexer.extractAttachmentsFromContent(content).map { it.first }.toSet()
            assertTrue(boardImg in extracted, "Expected whiteboard image extracted: $extracted")
            assertTrue(inlineImg in extracted, "Expected inline image extracted: $extracted")
        }
    }

    @Test
    fun adaptiveSearchCutoffRejectsAnisotropicNoiseAndPreservesSmallPools() {
        // Small pool (< 8): returns baseFloor unchanged
        assertEquals(0.62f, SemanticRanking.adaptiveSearchCutoff(listOf(0.80f, 0.65f, 0.55f), baseFloor = 0.62f))

        // Anisotropic pool mimicking EmbeddingGemma 2 (18 noise notes around 0.58..0.66 + 1 target at 0.81)
        val anisotropic = listOf(
            0.81f, 0.66f, 0.65f, 0.64f, 0.63f, 0.63f, 0.62f, 0.62f, 0.61f,
            0.61f, 0.60f, 0.60f, 0.59f, 0.59f, 0.58f, 0.58f, 0.57f, 0.56f, 0.55f,
        )
        val cutoff = SemanticRanking.adaptiveSearchCutoff(anisotropic)
        assertTrue(cutoff > 0.70f && cutoff <= 0.75f, "Expected cutoff in (0.70, 0.75], got $cutoff")
        val kept = anisotropic.filter { it >= cutoff }
        assertEquals(listOf(0.81f), kept)

        // Pure gibberish query (all noise 0.56..0.65): 0 kept!
        val gibberish = List(15) { i -> 0.56f + i * 0.006f }
        val gibCutoff = SemanticRanking.adaptiveSearchCutoff(gibberish)
        assertTrue(gibberish.none { it >= gibCutoff }, "Expected zero matches on pure noise, cutoff=$gibCutoff")
    }

    @Test
    fun similarNotesAndFilesRemoveAnisotropyAndNotesMapClassifiesDocumentsSeparately() = runTest {
        val db = inMemoryNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val folder = FolderEntity(id = 1L, name = "Inbox")
            val notes = List(10) { idx ->
                NoteEntity(id = (idx + 1).toLong(), folderId = 1L, title = "Note $idx", content = if (idx == 0) "![Facture](doc1.pdf)" else "")
            }
            // Shared dominant cone on axis 0 (raw cosine > 0.75 across every pair!),
            // only notes 0 & 1 share topical axis 10.
            val noteRows = notes.mapIndexed { idx, note ->
                val vec = when (idx) {
                    0, 1 -> qVec(0 to 10f, 10 to 4.5f)
                    else -> qVec(0 to 10f, (20 + idx) to 4.5f)
                }
                SemanticVectorEntity("note:${note.uuid}:0", SEMANTIC_OWNER_NOTE, note.uuid, null, "s1", SEMANTIC_MODALITY_TEXT, SEMANTIC_MODEL_ID, "v1", 256, "h$idx", vec, "Note $idx", 1, null, 1L, null)
            }
            val fileRows = listOf(
                SemanticVectorEntity("file:doc1.pdf:0", SEMANTIC_OWNER_FILE, "doc1.pdf", null, "s1", SEMANTIC_MODALITY_TEXT, SEMANTIC_MODEL_ID, "v1", 256, "fd1", qVec(0 to 10f, 10 to 4.5f), "Facture plombier", 1, null, 1L, null),
                SemanticVectorEntity("file:doc2.pdf:0", SEMANTIC_OWNER_FILE, "doc2.pdf", null, "s1", SEMANTIC_MODALITY_TEXT, SEMANTIC_MODEL_ID, "v1", 256, "fd2", qVec(0 to 10f, 10 to 4.2f), "Devis plombier", 1, null, 1L, null),
                SemanticVectorEntity("file:img1.png:0", SEMANTIC_OWNER_FILE, "img1.png", null, "s1", SEMANTIC_MODALITY_IMAGE, SEMANTIC_MODEL_ID, "v1", 256, "fi1", qVec(0 to 10f, 90 to 4.5f), "Plage", null, null, 1L, null),
            )
            db.semanticVectorDao().upsertAll(noteRows + fileRows)

            val tree = SpacesTree(
                spaces = listOf(
                    SpaceBranch(
                        space = SpaceEntity(id = 1L, uuid = "s1", name = "Perso", accentColor = AccentColor.Blue),
                        tree = NotesTree(folders = listOf(FolderBranch(folder, notes)), containers = emptyList()),
                    )
                ),
                activeSpaceId = 1L,
            )

            // SimilarNotesEngine rejects cone noise (notes 2..9) and returns ONLY Note 1!
            val engine = SimilarNotesEngine(db.semanticVectorDao())
            val similar = engine.findSimilarNotes(notes[0].uuid, tree, limit = 5)
            assertEquals(listOf(notes[1].uuid), similar.map { it.noteUuid })

            // Similar files finds doc2.pdf as closest to doc1.pdf
            val gallery = listOf(
                GalleryFile("doc1.pdf", "/doc1.pdf", GalleryKind.Other, "facture.pdf", null, emptyList(), 100L, 1, 1L, false),
                GalleryFile("doc2.pdf", "/doc2.pdf", GalleryKind.Other, "devis.pdf", null, emptyList(), 100L, 1, 1L, false),
                GalleryFile("img1.png", "/img1.png", GalleryKind.Picture, "plage.png", null, emptyList(), 100L, 1, 1L, false),
            )
            val simFiles = engine.findSimilarFiles("doc1.pdf", gallery)
            assertTrue("doc2.pdf" in simFiles)
            assertEquals(SemanticModality.TEXT, simFiles["doc2.pdf"]?.second)

            // NotesMapEngine classifies PDF TEXT attachment as NotesMapNodeKind.DOCUMENT, not IMAGE!
            val corpus = DeepSearchCorpus(
                documents = listOf(
                    DeepSearchDocument(
                        spaceId = 1L, spaceName = "Perso", isSharedWithMe = false, isActiveSpace = true,
                        spaceAccentColor = AccentColor.Blue, noteId = notes[0].id, title = notes[0].title,
                        icon = null, pathLabel = "Inbox", content = notes[0].content, isUnlockedEncrypted = false,
                        attachments = listOf(DeepSearchAttachment("doc1.pdf", "facture.pdf", null, 1, 0, 20)),
                    )
                ),
            )
            val graph = NotesMapEngine(db.semanticVectorDao()).buildGraph(tree, corpus, includeMedia = true)
            val docNode = assertNotNull(graph.nodes.firstOrNull { it.id == NotesMapEngine.fileNodeId("doc1.pdf") })
            assertEquals(NotesMapNodeKind.DOCUMENT, docNode.kind)
        } finally {
            scope.coroutineContext[Job]?.cancelAndJoin()
            db.close()
        }
    }

    @Test
    fun vectorMemoryCachePurgesSealedVectorsImmediatelyOnContainerLock() = runTest {
        val db = inMemoryNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val vault = ContainerVault(ContainerCipher(checkNotNull(platformCipherSuite()), 1_000), db, scope)
        try {
            val cont = ContainerEntity(name = "Coffre", isEncrypted = false)
            val contId = db.containerDao().insertLast(cont)
            assertTrue(vault.encrypt(contId, "pw".toCharArray()) is Encryption.Encrypted)

            val plainItemKey = "note:plain-1:0"
            val sealedItemKey = "sealed-note:${cont.uuid}:sec-1:0"
            val sealedPlain = SemanticVectorCodec.encodeSealedPayload(
                SealedSemanticPayload(SemanticModality.TEXT, 256, qVec(5 to 10f), "secret", 1)
            )
            val sealedBytes = checkNotNull(
                vault.sealSemanticPiece(cont.uuid, SemanticVectorCodec.semanticPieceUuid(sealedItemKey), sealedPlain)
            )
            db.semanticVectorDao().upsertAll(
                listOf(
                    SemanticVectorEntity(plainItemKey, SEMANTIC_OWNER_NOTE, "plain-1", null, "s1", SEMANTIC_MODALITY_TEXT, SEMANTIC_MODEL_ID, "v1", 256, "hp", qVec(1 to 10f), "public", 1, null, 1L, null),
                    SemanticVectorEntity(sealedItemKey, SEMANTIC_OWNER_SEALED_NOTE, "sec-1", cont.uuid, null, SEMANTIC_MODALITY_SEALED, SEMANTIC_MODEL_ID, "v1", 256, "hs", null, null, null, sealedBytes, 1L, null),
                )
            )

            val cache = SemanticVectorMemoryCache(db.semanticVectorDao(), vault)
            val openRows = cache.getLiveForModel(SEMANTIC_MODEL_ID, "v1")
            assertEquals(2, openRows.size)
            val sealedCached = assertNotNull(openRows.firstOrNull { it.itemKey == sealedItemKey })
            val vecRef = sealedCached.vectorBytes

            // Locking the container immediately evicts and zeroes sealed vectors!
            assertTrue(vault.lock(contId))
            cache.purgeLockedContainers()
            assertTrue(vecRef.all { it == 0.toByte() }, "Sealed vector bytes must be zeroed on lock")
            val lockedRows = cache.getLiveForModel(SEMANTIC_MODEL_ID, "v1")
            assertEquals(listOf(plainItemKey), lockedRows.map { it.itemKey })
        } finally {
            scope.coroutineContext[Job]?.cancelAndJoin()
            db.close()
        }
    }

    @Test
    fun desktopAttachmentExtractorHandlesPdfPagesScannedPdfXlsxPptxAndOds() {
        // 1. Real 2-page PDF via PDFBox
        val pdfBytes = ByteArrayOutputStream().use { baos ->
            PDDocument().use { doc ->
                val font = PDType1Font(Standard14Fonts.FontName.HELVETICA)
                for (p in 1..2) {
                    val page = PDPage()
                    doc.addPage(page)
                    PDPageContentStream(doc, page).use { cs ->
                        cs.beginText()
                        cs.setFont(font, 12f)
                        cs.newLineAtOffset(50f, 700f)
                        cs.showText(if (p == 1) "Facture plombier Aviva Boulogne 181 EUR" else "Page deux garantie travaux")
                        cs.endText()
                    }
                }
                doc.save(baos)
            }
            baos.toByteArray()
        }
        val pages = DesktopAttachmentExtractor.extractPdfPages(pdfBytes)
        assertEquals(2, pages.size)
        assertEquals(1, pages[0].first)
        assertTrue("Aviva" in pages[0].second)
        assertEquals(2, pages[1].first)
        assertTrue("garantie" in pages[1].second)

        // 2. Scanned/blank PDF rendered to PNG for Vision fallback
        val pngPages = DesktopAttachmentExtractor.renderPdfPagesAsPng(pdfBytes, maxPages = 2)
        assertEquals(2, pngPages.size)
        assertTrue(pngPages[0].second.size > 100)

        // 3. Synthetic XLSX
        fun zipBytes(entries: Map<String, String>): ByteArray = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                for ((name, body) in entries) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(body.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
            }
            baos.toByteArray()
        }
        val xlsx = zipBytes(
            mapOf(
                "xl/sharedStrings.xml" to """<sst><si><t>Budget Vacances</t></si><si><t>Lisbonne</t></si></sst>""",
                "xl/worksheets/sheet1.xml" to """<worksheet><sheetData><row><c t="s"><v>0</v></c><c t="s"><v>1</v></c><c><v>1250</v></c></row></sheetData></worksheet>""",
            )
        )
        val xlsxText = assertNotNull(DesktopAttachmentExtractor.extractXlsxText(xlsx))
        assertTrue("Budget Vacances" in xlsxText && "Lisbonne" in xlsxText && "1250" in xlsxText)

        // 4. Synthetic PPTX
        val pptx = zipBytes(
            mapOf(
                "ppt/slides/slide1.xml" to """<p:sld><a:t>Architecture ONNX</a:t></p:sld>""",
                "ppt/slides/slide2.xml" to """<p:sld><a:t>Benchmarks latence</a:t></p:sld>""",
            )
        )
        val slides = DesktopAttachmentExtractor.extractPptxSlides(pptx)
        assertEquals(listOf(1 to "Architecture ONNX", 2 to "Benchmarks latence"), slides)

        // 5. Synthetic ODS
        val ods = zipBytes(
            mapOf("content.xml" to """<office:document-content><text:p>Ligne comptable 2026</text:p></office:document-content>""")
        )
        assertEquals("Ligne comptable 2026", DesktopAttachmentExtractor.extractOdfText(ods))
    }

    @Test
    fun tokenizerBinaryCacheAndDocumentMultimodalPromptsRoundTrip() {
        val dir = Files.createTempDirectory("tok-cache-test").toFile()
        try {
            val tokJson = """
                {
                  "added_tokens": [
                    {"id": 0, "content": "<pad>", "special": true},
                    {"id": 1, "content": "<eos>", "special": true},
                    {"id": 2, "content": "<bos>", "special": true}
                  ],
                  "model": {
                    "vocab": {
                      "<pad>": 0, "<eos>": 1, "<bos>": 2, "<unk>": 3,
                      "title:": 10, "▁none": 11, "▁|": 12, "▁text:": 13, "▁": 14,
                      "▁Lisbonne": 15, "hello": 16, "▁world": 17
                    },
                    "merges": []
                  }
                }
            """.trimIndent()
            val file = File(dir, "tokenizer.json").apply { writeText(tokJson) }
            val first = Gemma4BpeTokenizer.fromFile(file)
            val cacheFile = File(dir, "tokenizer.json.nbt")
            assertTrue(cacheFile.isFile, "Expected binary cache tokenizer.json.nbt to be created")

            val second = Gemma4BpeTokenizer.fromFile(file)
            assertContentEquals(first.encode("hello world"), second.encode("hello world"))

            val vidIds = second.encodeVideoDocument(frameCount = 2, softTokensPerFrame = 3, title = "Lisbonne")
            assertEquals(Gemma4BpeTokenizer.BOS_TOKEN_ID, vidIds.first())
            assertEquals(Gemma4BpeTokenizer.EOS_TOKEN_ID, vidIds.last())
            assertTrue(Gemma4BpeTokenizer.VIDEO_TOKEN_ID in vidIds)
            assertTrue(15L in vidIds) // "▁Lisbonne" in prefix

            val audIds = second.encodeAudioDocument(numSoftTokens = 4, title = "Lisbonne")
            assertEquals(Gemma4BpeTokenizer.BOS_TOKEN_ID, audIds.first())
            assertEquals(Gemma4BpeTokenizer.EOS_TOKEN_ID, audIds.last())
            assertTrue(Gemma4BpeTokenizer.AUDIO_TOKEN_ID in audIds)
            assertTrue(15L in audIds)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun driveSnapshotCompressionShrinksPayloadAndSupportsPlainJsonFallback() {
        val sampleJson = buildString {
            append("""{"schemaVersion":1,"scopeUuid":"space-1","entries":[""")
            repeat(20) { i ->
                if (i > 0) append(',')
                append("""{"itemKey":"note:u-$i:0","ownerKind":"NOTE","ownerUuid":"u-$i","modality":"TEXT","modelId":"embeddinggemma-2","modelVersion":"2026-10-06-q4","dims":256,"contentHash":"abcdef0123456789","snippet":"Passage détaillé sur les notes locales","lineNumber":1}""")
            }
            append("]}")
        }
        val wire = encodeSemanticSnapshotWire(sampleJson)
        assertTrue(wire.startsWith("DEFLATE1:"), "Expected compressed DEFLATE1 wire format")
        assertTrue(wire.length < sampleJson.length / 2, "Expected >50% compression, got ${wire.length} vs ${sampleJson.length}")
        assertEquals(sampleJson, decodeSemanticSnapshotWire(wire))
        // Legacy plain JSON decodes transparently
        assertEquals(sampleJson, decodeSemanticSnapshotWire(sampleJson))
    }

    @Test
    fun hybridMergerPreservesPdfPageNumberAndPreviewLine() {
        val doc = DeepSearchDocument(
            spaceId = 1L, spaceName = "Perso", isSharedWithMe = false, isActiveSpace = true,
            spaceAccentColor = AccentColor.Blue, noteId = 42L, title = "Dégâts des eaux",
            icon = null, pathLabel = "Maison", isUnlockedEncrypted = false,
            content = "![Facture](11111111-1111-4111-8111-111111111111.pdf)",
            attachments = listOf(
                DeepSearchAttachment("11111111-1111-4111-8111-111111111111.pdf", "facture.pdf", "Facture", 1, 0, 50)
            ),
        )
        val corpus = DeepSearchCorpus(listOf(doc), 0, 0)
        val lexical = DeepSearchEngine.search(corpus, "plomberie", DeepSearchScope.ALL_SPACES)
        val hit = SemanticSearchHit(
            ownerKind = SEMANTIC_OWNER_FILE,
            ownerUuid = "11111111-1111-4111-8111-111111111111.pdf",
            itemKey = "file:11111111-1111-4111-8111-111111111111.pdf:2",
            modality = SemanticModality.TEXT,
            score = 0.79f,
            snippet = "Remplacement joint silicone douche 181 EUR",
            lineNumber = 3,
        )
        val merged = DeepSearchHybridMerger.merge(lexical, listOf(hit), corpus, mapOf(42L to "note-42"))
        val fileOcc = assertNotNull(merged.groups.single().occurrences.firstOrNull { it.kind == DeepSearchResultKind.FILE })
        assertEquals(3, fileOcc.filePageNumber)
        assertEquals(1, fileOcc.previewLines.size)
        assertTrue("181 EUR" in fileOcc.previewLines.single().text)
    }
}
