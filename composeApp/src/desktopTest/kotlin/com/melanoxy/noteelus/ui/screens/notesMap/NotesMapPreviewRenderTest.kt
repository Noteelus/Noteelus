package com.melanoxy.noteelus.ui.screens.notesMap

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.semantic.NotesMapChunkInfo
import com.melanoxy.noteelus.data.semantic.NotesMapCluster
import com.melanoxy.noteelus.data.semantic.NotesMapCoverage
import com.melanoxy.noteelus.data.semantic.NotesMapEdge
import com.melanoxy.noteelus.data.semantic.NotesMapEdgeKind
import com.melanoxy.noteelus.data.semantic.NotesMapGraph
import com.melanoxy.noteelus.data.semantic.NotesMapNode
import com.melanoxy.noteelus.data.semantic.NotesMapNodeKind
import com.melanoxy.noteelus.data.semantic.SemanticModality
import com.melanoxy.noteelus.data.semantic.SemanticPackKind
import com.melanoxy.noteelus.data.semantic.SemanticPackState
import com.melanoxy.noteelus.data.semantic.SemanticSettingsSnapshot
import com.melanoxy.noteelus.ui.components.items.actionBar.AgendaEntrySign
import com.melanoxy.noteelus.ui.components.items.actionBar.FilesEntrySign
import com.melanoxy.noteelus.ui.components.items.actionBar.NotesMapEntrySign
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotesMapPreviewRenderTest {

    private fun spectrum64(seed: Int): List<Float> = List(64) { i ->
        val raw = kotlin.math.sin((i + 1) * (seed * 0.37 + 1.13)) +
            0.6 * kotlin.math.cos((i + 3) * (seed * 0.71 + 0.41)) -
            0.35 * kotlin.math.sin((i + 5) * 2.17)
        (raw / 1.95).toFloat().coerceIn(-1f, 1f)
    }

    private fun sampleGraph(): NotesMapGraph {
        val nodes = listOf(
            // Cluster A: Travail / IA
            NotesMapNode("n1", NotesMapNodeKind.NOTE, 1L, "u1", "Architecture ONNX", "cpu", 1L, "Travail", AccentColor.Blue, ContainerColor.Blue, "Projets / IA", "Pipeline EmbeddingGemma 2 Q4 en 256 dimensions quantifiées int8.", true, false, true, 4, 2, 3, -0.52f, -0.34f, spectrum64(1), listOf(NotesMapChunkInfo(3, "EmbeddingGemma 2 ONNX Runtime Q4 + Matryoshka 256D", SemanticModality.TEXT)), listOf("onnx", "embedding", "vecteurs", "runtime")),
            NotesMapNode("n2", NotesMapNodeKind.NOTE, 2L, "u2", "Sync Drive Vecteurs", "cloud", 1L, "Travail", AccentColor.Blue, ContainerColor.Blue, "Projets / IA", "Index différentiel compact synchronisé vers Android sans modèle local.", true, false, false, 3, 1, 2, -0.72f, -0.14f, spectrum64(2), emptyList(), listOf("drive", "android", "vecteurs")),
            NotesMapNode("n3", NotesMapNodeKind.NOTE, 3L, "u3", "Notes coffre chiffrement", "lock", 1L, "Travail", AccentColor.Blue, ContainerColor.Violet, "Coffre / Sécurité", "Vecteurs scellés AES-GCM déverrouillés en mémoire vive uniquement.", true, true, false, 2, 1, 2, -0.30f, -0.44f, spectrum64(3), emptyList(), listOf("aes-gcm", "coffre", "chiffrement")),
            NotesMapNode("n4", NotesMapNodeKind.NOTE, 4L, "u4", "Benchmark latence CPU", "chart", 1L, "Travail", AccentColor.Blue, ContainerColor.Blue, "Projets / IA", "Inférence sub-50 ms par requête sur Apple Silicon.", true, false, false, 2, 0, 2, -0.58f, -0.58f, spectrum64(4), emptyList(), listOf("benchmark", "latence", "cpu")),

            // Cluster B: Voyages / Lisbonne + Média
            NotesMapNode(
                id = "n5",
                kind = NotesMapNodeKind.NOTE,
                noteId = 5L,
                noteUuid = "u5",
                title = "Escapade Lisbonne",
                icon = "plane",
                spaceId = 2L,
                spaceName = "Perso",
                spaceAccentColor = AccentColor.Coral,
                containerColor = ContainerColor.Coral,
                pathLabel = "Voyages / Europe",
                snippet = "Tram 28, Alfama au coucher du soleil et pastéis de nata.",
                isIndexed = true,
                isEncryptedUnlocked = false,
                isFavorite = true,
                chunkCount = 4,
                explicitLinkCount = 2,
                semanticNeighborCount = 4,
                x = 0.44f,
                y = -0.18f,
                vectorFingerprint = spectrum64(5),
                chunks = listOf(
                    NotesMapChunkInfo(1, "Itinéraire Lisbonne : arrivée à Baixa, montée en tram 28 vers Alfama.", SemanticModality.TEXT),
                    NotesMapChunkInfo(14, "Coucher de soleil depuis le miradouro de Santa Luzia et Belém.", SemanticModality.TEXT),
                    NotesMapChunkInfo(28, "Adresses : Pastéis de Belém, café A Brasileira, fado acoustique.", SemanticModality.TEXT),
                    NotesMapChunkInfo(41, "Billets train Porto Aller/Retour réservés.", SemanticModality.TEXT),
                ),
                concepts = listOf("lisbonne", "alfama", "tram", "portugal", "belém"),
            ),
            NotesMapNode("n6", NotesMapNodeKind.NOTE, 6L, "u6", "Hôtels & cafés Alfama", "coffee", 2L, "Perso", AccentColor.Coral, ContainerColor.Coral, "Voyages / Europe", "Sélection de miradouros et petites adresses calmes.", true, false, false, 2, 1, 2, 0.64f, -0.42f, spectrum64(6), emptyList(), listOf("alfama", "cafés", "hôtels")),
            NotesMapNode("n7", NotesMapNodeKind.NOTE, 7L, "u7", "Carnet Porto octobre", "compass", 2L, "Perso", AccentColor.Coral, ContainerColor.Gold, "Voyages / Europe", "Librairie Lello, pont Dom-Luís et vallée du Douro.", true, false, false, 3, 1, 2, 0.72f, 0.04f, spectrum64(7), emptyList(), listOf("porto", "douro", "portugal")),
            NotesMapNode("n13", NotesMapNodeKind.NOTE, 13L, "u13", "Itinéraire train Côte", "train", 2L, "Perso", AccentColor.Coral, ContainerColor.Coral, "Voyages / Europe", "Correspondances Lisbonne -> Sintra -> Cascais.", true, false, false, 2, 0, 2, 0.24f, 0.02f, spectrum64(13), emptyList(), listOf("train", "sintra", "lisbonne")),
            NotesMapNode("f1", NotesMapNodeKind.IMAGE, 5L, "u5", "coucher-soleil-tage.jpg", null, 2L, "Perso", AccentColor.Coral, ContainerColor.Coral, "Voyages / Europe · Escapade Lisbonne", "Vue dorée sur le Tage depuis Santa Luzia.", true, false, false, 1, 0, 1, 0.30f, -0.38f, spectrum64(15)),

            // Cluster C: Cuisine / Maison
            NotesMapNode("n8", NotesMapNodeKind.NOTE, 8L, "u8", "Tarte aux pommes caramélisée", "recipe", 3L, "Maison", AccentColor.Green, ContainerColor.Green, "Cuisine / Desserts", "Pâte sablée maison, pommes Golden et pointe de cannelle.", true, false, false, 2, 1, 2, 0.06f, 0.50f, spectrum64(8), emptyList(), listOf("pommes", "tarte", "cannelle")),
            NotesMapNode("n9", NotesMapNodeKind.NOTE, 9L, "u9", "Crêpes bretonnes", "utensils", 3L, "Maison", AccentColor.Green, ContainerColor.Green, "Cuisine / Desserts", "Repos de pâte 1h, beurre demi-sel.", true, false, false, 2, 1, 2, -0.16f, 0.62f, spectrum64(9), emptyList(), listOf("crêpes", "beurre", "pâte")),
            NotesMapNode("n10", NotesMapNodeKind.NOTE, 10L, "u10", "Menu dîner samedi", "book", 3L, "Maison", AccentColor.Green, ContainerColor.Green, "Cuisine / Repas", "Entrée légère + tarte aux pommes en dessert.", true, false, false, 1, 1, 2, 0.28f, 0.64f, spectrum64(10), emptyList(), listOf("menu", "dîner", "dessert")),

            // Unindexed outer notes
            NotesMapNode("n11", NotesMapNodeKind.NOTE, 11L, "u11", "Idées rapides vrac", "pencil", 1L, "Travail", AccentColor.Blue, null, "Inbox", "À trier plus tard", false, false, false, 0, 1, 0, -0.82f, 0.42f),
            NotesMapNode("n12", NotesMapNodeKind.NOTE, 12L, "u12", "Liste courses bricolage", "shopping_cart", 3L, "Maison", AccentColor.Green, null, "Atelier", "Visserie et vernis mat", false, false, false, 0, 0, 0, 0.78f, 0.56f),
        )

        val edges = listOf(
            NotesMapEdge("n1", "n2", NotesMapEdgeKind.SEMANTIC, 0.84f),
            NotesMapEdge("n1", "n3", NotesMapEdgeKind.SEMANTIC, 0.78f),
            NotesMapEdge("n1", "n4", NotesMapEdgeKind.SEMANTIC, 0.76f),
            NotesMapEdge("n2", "n4", NotesMapEdgeKind.SEMANTIC, 0.69f),
            NotesMapEdge("n1", "n2", NotesMapEdgeKind.EXPLICIT_LINK, 1f),
            NotesMapEdge("n1", "n11", NotesMapEdgeKind.EXPLICIT_LINK, 1f),

            NotesMapEdge("n5", "n6", NotesMapEdgeKind.SEMANTIC, 0.86f),
            NotesMapEdge("n5", "n13", NotesMapEdgeKind.SEMANTIC, 0.79f),
            NotesMapEdge("n5", "n7", NotesMapEdgeKind.SEMANTIC, 0.72f),
            NotesMapEdge("n6", "n7", NotesMapEdgeKind.SEMANTIC, 0.66f),
            NotesMapEdge("n5", "n6", NotesMapEdgeKind.EXPLICIT_LINK, 1f),
            NotesMapEdge("n5", "n13", NotesMapEdgeKind.EXPLICIT_LINK, 1f),
            NotesMapEdge("n5", "f1", NotesMapEdgeKind.ATTACHMENT, 1f),
            NotesMapEdge("n6", "f1", NotesMapEdgeKind.SEMANTIC, 0.64f),

            NotesMapEdge("n8", "n9", NotesMapEdgeKind.SEMANTIC, 0.81f),
            NotesMapEdge("n8", "n10", NotesMapEdgeKind.SEMANTIC, 0.73f),
            NotesMapEdge("n8", "n10", NotesMapEdgeKind.EXPLICIT_LINK, 1f),
        )

        val clusters = listOf(
            NotesMapCluster("c0", "Architecture · ONNX", listOf("n1", "n2", "n3", "n4"), -0.53f, -0.37f, 0.34f, AccentColor.Blue, ContainerColor.Blue),
            NotesMapCluster("c1", "Voyages · Lisbonne", listOf("n5", "n6", "n7", "n13", "f1"), 0.47f, -0.18f, 0.36f, AccentColor.Coral, ContainerColor.Coral),
            NotesMapCluster("c2", "Cuisine · Desserts", listOf("n8", "n9", "n10"), 0.06f, 0.59f, 0.29f, AccentColor.Green, ContainerColor.Green),
        )

        val coverage = NotesMapCoverage(
            totalAccessibleNotes = 13,
            indexedNotes = 11,
            unindexedNotes = 2,
            indexedVectorRows = 31,
            indexedMediaNodes = 1,
            indexedSealedNotes = 1,
            lockedContainerCount = 1,
            modelVersion = "2026.03",
            explicitLinkCount = 4,
            semanticEdgeCount = 12,
        )
        return NotesMapGraph(nodes, edges, coverage, clusters)
    }

    private fun frenchLabels(): NotesMapLabels = NotesMapLabels(
        title = "Carte des notes",
        searchHint = "Surligner une note…",
        clearSearchA11y = "Effacer la recherche",
        modeGlobal = "Tout",
        modeLocal = "Local",
        allSpaces = "Tous les espaces",
        filtersButton = "Filtres",
        closeA11y = "Fermer la carte des notes",
        coverageBadge = { i, t -> "$i / $t indexées" },
        coverageIndexingProgress = { d, t -> "Indexation $d / $t…" },
        diagTitle = "État de l’indexation",
        diagIndexedNotes = { i, t -> "$i note(s) indexée(s) sur $t accessibles" },
        diagVectorsRow = { c -> "Vecteurs stockés : $c" },
        diagMediaRow = { c -> "Médias indexés : $c" },
        diagSealedRow = { c -> "Notes de coffre ouvertes : $c" },
        diagLockedNotice = { c -> "$c conteneur(s) chiffré(s) verrouillé(s) masqué(s)" },
        diagModelRow = { v -> "EmbeddingGemma 2 · $v" },
        diagModelNone = "Aucun index vectoriel actif",
        diagReindexAction = "Réindexer",
        diagOpenSettingsAction = "Activer la recherche sémantique",
        diagMobileSyncHint = "Synchronisé automatiquement depuis l’ordinateur via Google Drive.",
        filterSimilarityLabel = { p -> "Seuil sémantique : $p%" },
        filterSemanticEdges = "Liens sémantiques",
        filterExplicitLinks = "Liens explicites ::note",
        filterMediaNodes = "Médias joints indexés",
        filterUnindexedNotes = "Notes non indexées (anneau externe)",
        inspectorIndexedChip = { c -> "Indexée · $c bloc(s)" },
        inspectorUnindexedChip = "Pas encore indexée",
        inspectorMediaChip = "Média indexé",
        inspectorLinksStat = { e, s -> "$e ::note · $s sémantiques" },
        inspectorConceptsTitle = "Concepts clés",
        inspectorVectorLabel = "Empreinte vecteur 256D",
        inspectorNeighborsTitle = "Notes les plus proches",
        inspectorChunksTitle = { c -> "Blocs vectorisés ($c)" },
        inspectorChunksMore = { c -> "+$c de plus" },
        inspectorShowAll = "Tout voir",
        inspectorOpenNote = "Ouvrir la note",
        inspectorCenterLocal = "Vue locale",
        inspectorEncryptedBadge = "Coffre ouvert",
        legendIndexed = "Indexée",
        legendUnindexed = "Non indexée",
        legendSemantic = "Sémantique",
        legendExplicit = "::note",
        zoomInA11y = "Zoom avant",
        zoomOutA11y = "Zoom arrière",
        zoomFitA11y = "Réinitialiser la vue",
    )

    @Test
    fun runtimeShadersCompileCleanlyOnDesktopSkia() {
        val kit = NotesMapShaderKit()
        assertTrue(kit.isAvailable, "Swiss Topographic SkSL shader must compile cleanly on Desktop Skia")
        assertTrue(
            kit.topographicClusterBrush(
                color = Color(0xFFFF6B57),
                isDark = true,
                focusBoost = 1f,
                density = 1f,
                focusPos = Offset(240f, 180f),
                lobes = listOf(
                    TopographicLobe(Offset(240f, 180f), 1f / (64f * 64f), 1.4f),
                    TopographicLobe(Offset(310f, 140f), 1f / (64f * 64f), 1.0f),
                    TopographicLobe(Offset(275f, 160f), 1f / (100f * 100f), 0.9f),
                ),
            ) != null,
            "Topographic cluster shader must produce a valid ShaderBrush",
        )
    }

    @Test
    fun inspectorOnlyOpensOnSelectionNotHover() {
        val centerNode = NotesMapNode(
            id = "n-center",
            kind = NotesMapNodeKind.NOTE,
            noteId = 10L,
            noteUuid = "u-center",
            title = "Note centrale",
            icon = "cpu",
            spaceId = 1L,
            spaceName = "Travail",
            spaceAccentColor = AccentColor.Blue,
            containerColor = ContainerColor.Blue,
            pathLabel = "Projets",
            snippet = "Aperçu",
            isIndexed = true,
            isEncryptedUnlocked = false,
            isFavorite = false,
            chunkCount = 2,
            explicitLinkCount = 0,
            semanticNeighborCount = 2,
            x = 0f,
            y = 0f,
            concepts = listOf("test", "carte"),
        )
        val graph = NotesMapGraph(
            nodes = listOf(
                NotesMapNode("n-left", NotesMapNodeKind.NOTE, 11L, "u-left", "Note gauche", null, 1L, "Travail", AccentColor.Blue, null, "Projets", null, true, false, false, 1, 0, 1, -0.4f, -0.2f),
                centerNode,
                NotesMapNode("n-right", NotesMapNodeKind.NOTE, 12L, "u-right", "Note droite", null, 1L, "Travail", AccentColor.Blue, null, "Projets", null, true, false, false, 1, 0, 1, 0.4f, 0.2f),
            ),
            edges = emptyList(),
            coverage = NotesMapCoverage(totalAccessibleNotes = 3, indexedNotes = 3),
            clusters = emptyList(),
        )
        val spaces = listOf(NotesMapSpaceOption(1L, "Travail", AccentColor.Blue))
        val snapshot = SemanticSettingsSnapshot(isDesktopEngineSupported = true, enabled = true, indexedNoteVectors = 3)
        var observedSelection: String? = null
        var openedNoteId: Long? = null

        TestScene(width = 1000, height = 700, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                var selectedId by remember { mutableStateOf<String?>(null) }
                NotesMapContent(
                    graph = graph,
                    filterState = NotesMapFilterState(),
                    onFilterChange = {},
                    spaces = spaces,
                    openNoteId = null,
                    selectedNodeId = selectedId,
                    onSelectNode = {
                        selectedId = it
                        observedSelection = it
                    },
                    semanticSnapshot = snapshot,
                    defaultAccent = AccentColor.Coral,
                    labels = frenchLabels(),
                    onOpenNote = { openedNoteId = it },
                    onOpenSettings = {},
                    onReindexNow = {},
                    onClose = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }.use { scene ->
            scene.renderFrame()
            assertFalse(scene.texts.any { it.first == "Ouvrir la note" }, "Inspector must remain closed initially")

            // Exact center of symmetric bounds: width/2 = 500, topReserved(56) + usableH(602)/2 = 357
            scene.hoverAt(500f, 357f)
            scene.renderFrame()
            assertNull(observedSelection, "Hovering a node must not select it")
            assertFalse(scene.texts.any { it.first == "Ouvrir la note" }, "Hovering a node must not open the inspector")

            scene.clickAt(500f, 357f)
            scene.renderFrame()
            assertEquals("n-center", observedSelection, "Clicking the center node must select it immediately")
            assertTrue(scene.texts.any { it.first == "Ouvrir la note" }, "Selecting a node must open the inspector")

            // Second rapid click opens the note even while the inspector is animating in
            scene.clickAt(500f, 357f)
            scene.renderFrame()
            assertEquals(10L, openedNoteId, "Rapid second click must trigger opening the note")
        }
    }

    @Test
    fun panningGraphDoesNotOverflowLeftSidebarOrTopBar() {
        val sentinel = Color(0xFFFF00FF)
        val graph = sampleGraph()
        val spaces = listOf(
            NotesMapSpaceOption(1L, "Travail", AccentColor.Blue),
            NotesMapSpaceOption(2L, "Perso", AccentColor.Coral),
            NotesMapSpaceOption(3L, "Maison", AccentColor.Green),
        )
        val snapshot = SemanticSettingsSnapshot(isDesktopEngineSupported = true, enabled = true, indexedNoteVectors = 30)

        TestScene(width = 1000, height = 700, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Simulated left sidebar / ActionBar drawn before the NotesMap pane
                    Box(
                        modifier = Modifier
                            .width(240.dp)
                            .fillMaxHeight()
                            .background(sentinel),
                    )
                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        // Simulated top bar drawn before the NotesMap pane
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .background(sentinel),
                        )
                        NotesMapContent(
                            graph = graph,
                            filterState = NotesMapFilterState(),
                            onFilterChange = {},
                            spaces = spaces,
                            openNoteId = 1L,
                            selectedNodeId = null,
                            onSelectNode = {},
                            semanticSnapshot = snapshot,
                            defaultAccent = AccentColor.Coral,
                            labels = frenchLabels(),
                            onOpenNote = {},
                            onOpenSettings = {},
                            onReindexNow = {},
                            onClose = {},
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                    }
                }
            }
        }.use { scene ->
            scene.renderFrame()
            // Pan strongly left and up so nodes and edges cross past x < 0 and y < 0 of the map canvas
            scene.touch(listOf(Offset(760f, 460f), Offset(280f, 120f)), steps = 16)
            scene.renderFrame()

            val bmp = Image.makeFromEncoded(scene.pngAtTheClock()).toComposeImageBitmap().toPixelMap()
            for (y in 0 until bmp.height step 4) {
                for (x in 0 until 240 step 4) {
                    assertEquals(
                        sentinel,
                        bmp[x, y],
                        "NotesMap canvas bled over left sidebar at ($x, $y)",
                    )
                }
            }
            for (y in 0 until 48 step 4) {
                for (x in 240 until bmp.width step 4) {
                    assertEquals(
                        sentinel,
                        bmp[x, y],
                        "NotesMap canvas bled over top bar at ($x, $y)",
                    )
                }
            }
        }
    }

    @Test
    fun filtersPanelAndOpenNoteInspectorDoNotOverlap() {
        val graph = sampleGraph()
        val spaces = listOf(
            NotesMapSpaceOption(1L, "Travail", AccentColor.Blue),
            NotesMapSpaceOption(2L, "Perso", AccentColor.Coral),
            NotesMapSpaceOption(3L, "Maison", AccentColor.Green),
        )
        val snapshot = SemanticSettingsSnapshot(isDesktopEngineSupported = true, enabled = true, indexedNoteVectors = 30)
        var latestFilter = NotesMapFilterState(showFiltersPopover = true)

        TestScene(width = 1100, height = 760, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                var filter by remember { mutableStateOf(latestFilter) }
                NotesMapContent(
                    graph = graph,
                    filterState = filter,
                    onFilterChange = {
                        filter = it
                        latestFilter = it
                    },
                    spaces = spaces,
                    openNoteId = 1L,
                    selectedNodeId = "n5",
                    onSelectNode = {},
                    semanticSnapshot = snapshot,
                    defaultAccent = AccentColor.Coral,
                    labels = frenchLabels(),
                    onOpenNote = {},
                    onOpenSettings = {},
                    onReindexNow = {},
                    onClose = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }.use { scene ->
            scene.renderFrame()

            val lastFilterRow = scene.texts.firstOrNull { it.first == "Notes non indexées (anneau externe)" }?.second
            val inspectorTitle = scene.texts.firstOrNull { it.first == "Escapade Lisbonne" }?.second
            val inspectorOpenBtn = scene.texts.firstOrNull { it.first == "Ouvrir la note" }?.second

            assertTrue(lastFilterRow != null, "Filters panel must be visible alongside the inspector")
            assertTrue(inspectorTitle != null, "Inspector title must be visible alongside the filters panel")
            assertTrue(inspectorOpenBtn != null, "Inspector action button must be visible alongside the filters panel")
            assertTrue(
                lastFilterRow.bottom < inspectorTitle.top,
                "Filters panel (bottom=${lastFilterRow.bottom}) must sit strictly above the inspector (top=${inspectorTitle.top})",
            )

            // Verify clicking a filter row is NOT blocked by the inspector
            assertTrue(latestFilter.showSemanticEdges)
            val semanticRow = scene.texts.first { it.first == "Liens sémantiques" }.second
            scene.clickAt(semanticRow.center.x, semanticRow.center.y)
            scene.renderFrame()
            assertFalse(latestFilter.showSemanticEdges, "Filter checkbox must remain clickable while inspector is open")
        }
    }

    @Test
    fun renderLightDarkAndLocalRadarPreviewsWithSideRailPlacesCapsule() {
        val outPath = System.getProperty("noteelus.previewOutDir")?.takeIf { it.isNotBlank() }
            ?: System.getenv("NOTEELUS_PREVIEW_OUT_DIR")?.takeIf { it.isNotBlank() }
        val outDir = outPath?.let(::File)
        outDir?.mkdirs()

        renderVariant("notes-map-preview-light.png", ThemeMode.Light, DarkBackground.Graphite, NotesMapViewMode.GLOBAL, outDir)
        renderVariant("notes-map-preview-dark.png", ThemeMode.Dark, DarkBackground.Graphite, NotesMapViewMode.GLOBAL, outDir)
        renderVariant("notes-map-local-dark.png", ThemeMode.Dark, DarkBackground.Graphite, NotesMapViewMode.LOCAL, outDir)
        renderMobileVariant("notes-map-mobile-dark.png", ThemeMode.Dark, sampleGraph(), indexedSnapshot(), outDir)
        renderMobileVariant("notes-map-mobile-light.png", ThemeMode.Light, sampleGraph(), indexedSnapshot(), outDir)
        renderMobileVariant(
            "notes-map-mobile-unindexed-dark.png",
            ThemeMode.Dark,
            sampleUnindexedMobileGraph(),
            SemanticSettingsSnapshot(isDesktopEngineSupported = false, enabled = false, indexedNoteVectors = 0),
            outDir,
        )
    }

    @Test
    fun mobileCompactLayoutFitsAllControlsAndPreventsLegendOverlap() {
        val spaces = listOf(
            NotesMapSpaceOption(1L, "Travail", AccentColor.Blue),
            NotesMapSpaceOption(2L, "Perso", AccentColor.Coral),
            NotesMapSpaceOption(3L, "Maison", AccentColor.Green),
        )
        val unindexedSnapshot = SemanticSettingsSnapshot(isDesktopEngineSupported = false, enabled = false, indexedNoteVectors = 0)
        var closeClicks = 0

        TestScene(width = 390, height = 844, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                NotesMapContent(
                    graph = sampleUnindexedMobileGraph(),
                    filterState = NotesMapFilterState(viewMode = NotesMapViewMode.GLOBAL),
                    onFilterChange = {},
                    spaces = spaces,
                    openNoteId = null,
                    selectedNodeId = null,
                    onSelectNode = {},
                    semanticSnapshot = unindexedSnapshot,
                    defaultAccent = AccentColor.Coral,
                    labels = frenchLabels(),
                    onOpenNote = {},
                    onOpenSettings = {},
                    onReindexNow = {},
                    onClose = { closeClicks++ },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }.use { scene ->
            scene.renderFrame()

            val titleBox = scene.texts.firstOrNull { it.first == "Carte des notes" }?.second
            val coverageBox = scene.texts.firstOrNull { it.first == "0 / 29 indexées" }?.second
            val filtersBox = scene.texts.firstOrNull { it.first == "Filtres" }?.second
            val spacesBox = scene.texts.firstOrNull { it.first == "Tous les espaces" }?.second
            val explicitLegendBox = scene.texts.firstOrNull { it.first == "::note" }?.second
            val zoomMinusBox = scene.texts.firstOrNull { it.first == "−" }?.second

            assertTrue(titleBox != null && coverageBox != null, "Header title and coverage badge must render")
            assertTrue(spacesBox != null && filtersBox != null, "Mobile second toolbar row must render spaces and filters actions")
            assertTrue(filtersBox.right <= 376f, "Filters action must stay unclipped inside 390px viewport (right=${filtersBox.right})")
            assertTrue(filtersBox.top > titleBox.bottom, "Toolbar controls row must sit cleanly below header row")
            assertTrue(explicitLegendBox != null && zoomMinusBox != null, "Legend and zoom controls must render")
            assertTrue(
                explicitLegendBox.right <= 286f && explicitLegendBox.right < zoomMinusBox.left,
                "Bottom legend right (${explicitLegendBox.right}) must fit unclipped before zoom capsule left (${zoomMinusBox.left})",
            )

            // Verify standalone top-right close capsule is visible and clickable inside viewport
            scene.clickAt(390f - 14f - 17f, 10f + 17f)
            scene.renderFrame()
            assertEquals(1, closeClicks, "Top-right close capsule must be exposed and clickable on compact mobile widths")

            // Verify unindexed ring places labels on both left and right halves of canvas
            val bmp = Image.makeFromEncoded(scene.pngAtTheClock()).toComposeImageBitmap().toPixelMap()
            val bg = bmp[20, 200]
            var rightLabelPixels = 0
            for (y in 260..580 step 2) {
                for (x in 215..365 step 2) {
                    val c = bmp[x, y]
                    val lumDiff = kotlin.math.abs(c.red - bg.red) + kotlin.math.abs(c.green - bg.green) + kotlin.math.abs(c.blue - bg.blue)
                    if (lumDiff > 0.45f) rightLabelPixels++
                }
            }
            assertTrue(
                rightLabelPixels >= 40,
                "Expected readable note labels on right half of unindexed 0/29 ring, found $rightLabelPixels bright pixels",
            )
        }
    }

    private fun indexedSnapshot() = SemanticSettingsSnapshot(
        isDesktopEngineSupported = true,
        enabled = true,
        installedVersion = "2026.03",
        textPack = SemanticPackState.Installed("2026.03", 206L * 1024 * 1024),
        indexedNoteVectors = 30,
        indexedFileVectors = 1,
        indexedSealedVectors = 2,
    )

    private fun sampleUnindexedMobileGraph(): NotesMapGraph {
        val titles = listOf(
            "Bienvenue",
            "Budget du voyage",
            "La valise",
            "Lisbonne : le programme",
            "Liste de lecture",
            "Menu de la semaine",
            "Notes sur « Le Comte de Monte-Cristo »",
            "Notes techniques",
            "Projet Atlas : suivi",
            "Réunion du 10 novembre",
            "Tarte aux pommes",
            "Syntaxe en un coup d’œil",
            "Idées de cadeaux",
            "Brouillon article",
            "Recette ramen",
            "Checklist départ",
            "Architecture sync",
            "Journal de bord",
            "Livres à acheter",
            "Rendez-vous dentiste",
            "Cours de piano",
            "Plan week-end",
            "Citations favorites",
            "Révisions Kotlin",
            "Design system",
            "Playlist été",
            "Appels à passer",
            "Maintenance vélo",
            "Objectifs trimestre",
        )
        val accents = listOf(AccentColor.Coral, AccentColor.Blue, AccentColor.Green, AccentColor.Violet)
        val nodes = titles.mapIndexed { idx, title ->
            val angle = Math.PI * 0.42 + (2.0 * Math.PI * idx / titles.size)
            val x = (0.72 * kotlin.math.cos(angle)).toFloat()
            val y = (0.72 * kotlin.math.sin(angle)).toFloat()
            val hasExplicit = idx in 0..11
            NotesMapNode(
                id = "u$idx",
                kind = NotesMapNodeKind.NOTE,
                noteId = (idx + 1).toLong(),
                noteUuid = "uuid-u$idx",
                title = title,
                icon = null,
                spaceId = ((idx % 3) + 1).toLong(),
                spaceName = "Perso",
                spaceAccentColor = accents[idx % accents.size],
                containerColor = null,
                pathLabel = "Racine",
                snippet = null,
                isIndexed = false,
                isEncryptedUnlocked = false,
                isFavorite = false,
                chunkCount = 0,
                explicitLinkCount = if (idx == 0) 11 else if (hasExplicit) 1 else 0,
                semanticNeighborCount = 0,
                x = x,
                y = y,
            )
        }
        val edges = (1..11).map { targetIdx ->
            NotesMapEdge(
                sourceId = "u0",
                targetId = "u$targetIdx",
                kind = NotesMapEdgeKind.EXPLICIT_LINK,
                weight = 1f,
            )
        }
        return NotesMapGraph(
            nodes = nodes,
            edges = edges,
            coverage = NotesMapCoverage(totalAccessibleNotes = titles.size, indexedNotes = 0),
            clusters = emptyList(),
        )
    }

    private fun renderMobileVariant(
        fileName: String,
        themeMode: ThemeMode,
        graph: NotesMapGraph,
        snapshot: SemanticSettingsSnapshot,
        outDir: File?,
    ) {
        val spaces = listOf(
            NotesMapSpaceOption(1L, "Travail", AccentColor.Blue),
            NotesMapSpaceOption(2L, "Perso", AccentColor.Coral),
            NotesMapSpaceOption(3L, "Maison", AccentColor.Green),
        )
        TestScene(width = 780, height = 1688, density = 2f, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = themeMode, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                NotesMapContent(
                    graph = graph,
                    filterState = NotesMapFilterState(viewMode = NotesMapViewMode.GLOBAL),
                    onFilterChange = {},
                    spaces = spaces,
                    openNoteId = 1L,
                    selectedNodeId = if (graph.coverage.indexedNotes > 0) "n5" else null,
                    onSelectNode = {},
                    semanticSnapshot = snapshot,
                    defaultAccent = AccentColor.Coral,
                    labels = frenchLabels(),
                    onOpenNote = {},
                    onOpenSettings = {},
                    onReindexNow = {},
                    onClose = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }.use { scene ->
            scene.renderFrame()
            val pngBytes = scene.pngAtTheClock()
            assertTrue(pngBytes.isNotEmpty())
            if (outDir != null) {
                File(outDir, fileName).writeBytes(pngBytes)
            }
        }
    }

    private fun renderVariant(
        fileName: String,
        themeMode: ThemeMode,
        darkBg: DarkBackground,
        viewMode: NotesMapViewMode,
        outDir: File?,
    ) {
        val graph = sampleGraph()
        val spaces = listOf(
            NotesMapSpaceOption(1L, "Travail", AccentColor.Blue),
            NotesMapSpaceOption(2L, "Perso", AccentColor.Coral),
            NotesMapSpaceOption(3L, "Maison", AccentColor.Green),
        )
        val snapshot = SemanticSettingsSnapshot(
            isDesktopEngineSupported = true,
            enabled = true,
            installedVersion = "2026.03",
            textPack = SemanticPackState.Installed("2026.03", 206L * 1024 * 1024),
            indexedNoteVectors = 30,
            indexedFileVectors = 1,
            indexedSealedVectors = 2,
        )

        TestScene(width = 2560, height = 1600, density = 2f, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = themeMode, darkBackground = darkBg, accent = AccentColor.Coral) {
                Row(
                    modifier = Modifier.fillMaxSize().background(Notee.colors.windowBg),
                ) {
                    // Simulated Desktop side-rail bottom Places capsule for icon review
                    Column(
                        modifier = Modifier
                            .padding(start = 10.dp, end = 6.dp, top = 74.dp, bottom = 14.dp)
                            .align(Alignment.Bottom),
                        verticalArrangement = Arrangement.Bottom,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        SideRailPlacesPreviewCard()
                    }

                    NotesMapContent(
                        graph = graph,
                        filterState = NotesMapFilterState(viewMode = viewMode),
                        onFilterChange = {},
                        spaces = spaces,
                        openNoteId = 1L,
                        selectedNodeId = "n5",
                        onSelectNode = {},
                        semanticSnapshot = snapshot,
                        defaultAccent = AccentColor.Coral,
                        labels = frenchLabels(),
                        onOpenNote = {},
                        onOpenSettings = {},
                        onReindexNow = {},
                        onClose = {},
                        modifier = Modifier.weight(1f).fillMaxSize(),
                    )
                }
            }
        }.use { scene ->
            scene.renderFrame()
            val pngBytes = scene.pngAtTheClock()
            assertTrue(pngBytes.isNotEmpty())
            val bmp = Image.makeFromEncoded(pngBytes).toComposeImageBitmap().toPixelMap()
            val distinctSampled = buildSet {
                for (y in 0 until bmp.height step 24) {
                    for (x in 0 until bmp.width step 24) {
                        add(bmp[x, y])
                    }
                }
            }
            assertTrue(distinctSampled.size > 8, "Expected rich visual detail in $fileName, found ${distinctSampled.size} distinct colors")
            if (outDir != null) {
                File(outDir, fileName).writeBytes(pngBytes)
            }
        }
    }

    @Composable
    private fun SideRailPlacesPreviewCard() {
        val cardBg = if (Notee.colors.isDark) Notee.colors.menuBg else Notee.colors.cardBg
        val idleTint = if (Notee.colors.isDark) Notee.colors.icon.copy(alpha = 0.88f) else Color(0xFF475569)
        Column(
            modifier = Modifier
                .shadow(3.dp, RoundedCornerShape(10.dp), clip = false)
                .background(cardBg, RoundedCornerShape(10.dp))
                .border(0.75.dp, Notee.colors.border, RoundedCornerShape(10.dp))
                .padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                Icon(AgendaEntrySign, contentDescription = null, modifier = Modifier.size(16.dp), tint = idleTint)
            }
            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                Icon(FilesEntrySign, contentDescription = null, modifier = Modifier.size(16.dp), tint = idleTint)
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(Notee.colors.accent.copy(alpha = 0.14f), RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(NotesMapEntrySign, contentDescription = null, modifier = Modifier.size(16.dp), tint = Notee.colors.accent)
            }
        }
    }
}
