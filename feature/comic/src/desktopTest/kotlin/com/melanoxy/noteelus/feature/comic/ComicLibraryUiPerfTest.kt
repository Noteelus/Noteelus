package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicMangaMode
import com.melanoxy.noteelus.core.platform.ComicPageEntry
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.platform.ComicPageType
import com.melanoxy.noteelus.core.platform.decodeComicImageBitmap
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicHiddenRuleDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderEntryDto
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.CompletableDeferred
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ComicLibraryUiPerfTest {

    private fun createCoverImage(seed: Int, width: Int = 180, height: Int = 260): ComicPageImage {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.paint = GradientPaint(
                0f, 0f, Color((40 + seed * 37) % 255, (90 + seed * 53) % 255, 190),
                width.toFloat(), height.toFloat(), Color(220, (60 + seed * 29) % 255, (80 + seed * 41) % 255),
            )
            g.fillRect(0, 0, width, height)
            g.color = Color.WHITE
            g.fillRect(width / 6, height / 6, width / 3, height / 4)
        } finally {
            g.dispose()
        }
        val raw = ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
        return requireNotNull(decodeComicImageBitmap(raw))
    }

    private fun fakeItem(
        idx: Int,
        series: String = "Elfes",
        isRead: Boolean = false,
    ): ComicLibraryItem = ComicLibraryItem(
        storedName = "fp_${idx.toString().padStart(24, '0')}",
        path = "/fake/$series/T$idx.cbz",
        fileName = "$series T${idx.toString().padStart(2, '0')}.cbz",
        displayCaption = null,
        format = ComicFormat.CBZ,
        sizeBytes = 25_000_000L,
        isOnlineOnly = false,
        isSealed = false,
        sealedContainerUuid = null,
        originLabel = "BD",
        noteTitleForGrouping = series,
        coverPosterPath = null,
        progress = ComicCardProgress(
            currentPage = if (isRead) 55 else 0,
            pageCount = 56,
            isRead = isRead,
            seriesOverride = series,
            issueNumberOverride = idx.toString(),
            titleOverride = "$series Tome $idx",
        ),
    )

    private fun assertNonBlankPng(pngBytes: ByteArray, label: String) {
        assertTrue(pngBytes.isNotEmpty(), "$label PNG must not be empty")
        val img = ImageIO.read(ByteArrayInputStream(pngBytes))
        assertTrue(img != null && img.width > 0 && img.height > 0, "$label image must decode")
        val distinctColors = HashSet<Int>()
        val stepX = (img.width / 16).coerceAtLeast(1)
        val stepY = (img.height / 16).coerceAtLeast(1)
        for (y in 0 until img.height step stepY) {
            for (x in 0 until img.width step stepX) {
                distinctColors += img.getRGB(x, y)
            }
        }
        assertTrue(distinctColors.size >= 8, "$label rendered frame looks blank (distinctColors=${distinctColors.size})")
    }

    private fun stepFramesAndMeasureMs(scene: TestScene, count: Int = 40): Double {
        val startNs = System.nanoTime()
        repeat(count) {
            scene.clockMillis += 16L
            scene.renderFrame()
        }
        return (System.nanoTime() - startNs) / 1_000_000.0
    }

    @Test
    fun benchmarksFolderBannerAndCollectorTileHoverLightAndDark() {
        val covers = (0 until 6).map { createCoverImage(it) }
        val items = (1..12).map { idx -> fakeItem(idx, series = "Elfes", isRead = idx <= 4) }
        val order = ComicReadingOrderDto(
            id = "ro_elfes",
            title = "Terres d'Arran",
            entries = items.mapIndexed { idx, it ->
                ComicReadingOrderEntryDto(
                    uid = "e_$idx",
                    comicKey = it.storedName,
                    seriesName = "Elfes",
                    tomeNumber = "${idx + 1}",
                    title = "Tome ${idx + 1}",
                    releaseDateIso = "2020-01-01",
                    markedRead = idx < 4,
                    manualOrder = idx,
                )
            },
        )
        val resolved = resolveReadingOrderEntries(order, items)
        val bannerItem = FolderReadingOrderItem(
            order = order,
            resolvedItems = resolved,
            frontierItem = resolved[4],
            readCount = 4,
            totalCount = 12,
            coverItems = items.take(3),
        )
        val folderNode = ComicFolderNode(
            path = listOf("Terres d'Arran"),
            name = "Terres d'Arran",
            directSubfolderCount = 4,
            items = items,
        )
        val loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage? = { item, _ ->
            val idx = item.storedName.removePrefix("fp_").toIntOrNull() ?: 0
            covers[idx % covers.size]
        }

        for (themeMode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val tag = if (themeMode == ThemeMode.Dark) "dark" else "light"

            // 1. ComicFolderReadingOrderBanner hover
            var bannerRecompositions = 0
            TestScene(width = 960, height = 260, isDrawnByTheTestOnlyAtFirst = true) {
                NoteeTheme(themeMode = themeMode) {
                    val coverCache = remember { ComicCoverMemoryCache() }
                    CompositionLocalProvider(LocalComicCoverMemoryCache provides coverCache) {
                        Box(Modifier.fillMaxSize().padding(16.dp)) {
                            SideEffect { bannerRecompositions++ }
                            ComicFolderReadingOrderBanner(
                                item = bannerItem,
                                compact = false,
                                loadCover = loadCover,
                                onClick = {},
                                onContinue = {},
                                onEdit = {},
                            )
                        }
                    }
                }
            }.use { scene ->
                repeat(6) {
                    Thread.sleep(10L)
                    scene.clockMillis += 16L
                    scene.renderFrame()
                }
                val beforeRecomp = bannerRecompositions
                scene.hoverAt(480f, 110f)
                val hoverMs = stepFramesAndMeasureMs(scene, 40)
                val hoverRecomp = bannerRecompositions - beforeRecomp
                assertEquals(0, hoverRecomp, "Banner hover must not trigger parent recompositions")
                assertNonBlankPng(scene.pngAtTheClock(), "banner_$tag")
                println("[BENCH] ui_banner_hover_${tag}_40_frames_ms=$hoverMs")
                println("[BENCH] ui_banner_hover_${tag}_recompositions=$hoverRecomp")
            }

            // 2. ComicSubfolderCollectorTile hover
            var tileRecompositions = 0
            TestScene(width = 300, height = 340, isDrawnByTheTestOnlyAtFirst = true) {
                NoteeTheme(themeMode = themeMode) {
                    val coverCache = remember { ComicCoverMemoryCache() }
                    CompositionLocalProvider(LocalComicCoverMemoryCache provides coverCache) {
                        Box(Modifier.width(240.dp).padding(16.dp)) {
                            SideEffect { tileRecompositions++ }
                            ComicSubfolderCollectorTile(
                                node = folderNode,
                                compact = false,
                                loadCover = loadCover,
                                onClick = {},
                            )
                        }
                    }
                }
            }.use { scene ->
                repeat(6) {
                    Thread.sleep(10L)
                    scene.clockMillis += 16L
                    scene.renderFrame()
                }
                val beforeRecomp = tileRecompositions
                scene.hoverAt(120f, 150f)
                val hoverMs = stepFramesAndMeasureMs(scene, 40)
                val hoverRecomp = tileRecompositions - beforeRecomp
                assertEquals(0, hoverRecomp, "Collector tile hover must not trigger parent recompositions")
                assertNonBlankPng(scene.pngAtTheClock(), "collector_tile_$tag")
                println("[BENCH] ui_collector_tile_hover_${tag}_40_frames_ms=$hoverMs")
                println("[BENCH] ui_collector_tile_hover_${tag}_recompositions=$hoverRecomp")
            }
        }
    }

    @Test
    fun benchmarksBrowseMosaicHoverLightAndDark() {
        val pageImages = (0 until 4).map { createCoverImage(it, width = 300, height = 420) }
        val fakeSession = object : ComicBookSession {
            override val format: ComicFormat = ComicFormat.CBZ
            override val pageCount: Int = 48
            override val pages: List<ComicPageEntry> = List(48) { idx ->
                ComicPageEntry(idx, "p${idx + 1}.jpg", if (idx == 0) ComicPageType.FRONT_COVER else ComicPageType.STORY, false, 300, 420)
            }
            override val metadata = ComicBookMetadata(title = "Browse Test", manga = ComicMangaMode.NO)
            override suspend fun readPageBytes(pageIndex: Int): ByteArray? = null
            override suspend fun renderPage(pageIndex: Int, maxWidthPx: Int): ComicPageImage? =
                pageImages[pageIndex % pageImages.size]
            override suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int> = 300 to 420
            override fun close() = Unit
        }
        val item = fakeItem(1)

        for (themeMode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val tag = if (themeMode == ThemeMode.Dark) "dark" else "light"
            var rootRecompositions = 0
            TestScene(width = 1000, height = 700, isDrawnByTheTestOnlyAtFirst = true) {
                NoteeTheme(themeMode = themeMode) {
                    Box(Modifier.fillMaxSize().padding(16.dp)) {
                        SideEffect { rootRecompositions++ }
                        ComicBrowseMosaicView(
                            item = item,
                            isCompact = false,
                            openComicSession = { _, _ -> fakeSession },
                            onOpenComicAtPage = { _, _ -> },
                        )
                    }
                }
            }.use { scene ->
                // Let session open and sample pages decode
                repeat(12) {
                    Thread.sleep(20L)
                    scene.clockMillis += 16L
                    scene.renderFrame()
                }
                val beforeRecomp = rootRecompositions
                // Hover across 2 tiles in row 0
                scene.hoverAt(120f, 160f)
                val firstHalfMs = stepFramesAndMeasureMs(scene, 20)
                scene.hoverAt(340f, 160f)
                val secondHalfMs = stepFramesAndMeasureMs(scene, 20)
                val totalMs = firstHalfMs + secondHalfMs
                val hoverRecomp = rootRecompositions - beforeRecomp
                assertEquals(0, hoverRecomp, "Mosaic hover must not trigger parent recompositions")
                assertNonBlankPng(scene.pngAtTheClock(), "mosaic_$tag")
                println("[BENCH] ui_mosaic_hover_${tag}_40_frames_ms=$totalMs")
                println("[BENCH] ui_mosaic_hover_${tag}_recompositions=$hoverRecomp")
            }
        }
    }

    @Test
    fun browseAccordionRowAnimatesAspectWhenHoveredTileDecodesLater() {
        val page0Gate = CompletableDeferred<Unit>()
        val widePage0 = createCoverImage(9, width = 420, height = 240)
        val portraitPage = createCoverImage(2, width = 300, height = 420)
        val fakeSession = object : ComicBookSession {
            override val format: ComicFormat = ComicFormat.CBZ
            override val pageCount: Int = 24
            override val pages: List<ComicPageEntry> = List(24) { idx ->
                ComicPageEntry(idx, "p${idx + 1}.jpg", if (idx == 0) ComicPageType.FRONT_COVER else ComicPageType.STORY, false, 300, 420)
            }
            override val metadata = ComicBookMetadata(title = "Aspect Test", manga = ComicMangaMode.NO)
            override suspend fun readPageBytes(pageIndex: Int): ByteArray? = null
            override suspend fun renderPage(pageIndex: Int, maxWidthPx: Int): ComicPageImage? =
                if (pageIndex == 0) {
                    page0Gate.await()
                    widePage0
                } else {
                    portraitPage
                }
            override suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int> = 300 to 420
            override fun close() = Unit
        }
        val item = fakeItem(77)

        TestScene(width = 1000, height = 700, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                Box(Modifier.fillMaxSize().padding(16.dp)) {
                    ComicBrowseMosaicView(
                        item = item,
                        isCompact = false,
                        openComicSession = { _, _ -> fakeSession },
                        onOpenComicAtPage = { _, _ -> },
                    )
                }
            }
        }.use { scene ->
            repeat(10) {
                Thread.sleep(15L)
                scene.clockMillis += 16L
                scene.renderFrame()
            }
            val firstTileBefore = scene.allBoundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button && node.boundsInRoot.height > 80f
            }.minByOrNull { it.top * 10_000f + it.left }
            assertTrue(firstTileBefore != null, "Expected browse mosaic tile bounds")

            // Hover tile (0, 0) while page 0 is still awaiting decode (default aspect 0.72f -> ~266px width at expanded height)
            scene.hoverAt(firstTileBefore.center.x, firstTileBefore.center.y)
            repeat(20) {
                Thread.sleep(5L)
                scene.clockMillis += 16L
                scene.renderFrame()
            }
            val hoveredDefaultWidth = scene.allBoundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button && node.boundsInRoot.height > 80f
            }.minByOrNull { it.top * 10_000f + it.left }!!.width

            // Complete wide 1.75f decode after hover started -> BrowseAccordionRow must animate wider!
            page0Gate.complete(Unit)
            repeat(30) {
                Thread.sleep(8L)
                scene.clockMillis += 16L
                scene.renderFrame()
            }
            val hoveredWideWidth = scene.allBoundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button && node.boundsInRoot.height > 80f
            }.minByOrNull { it.top * 10_000f + it.left }!!.width
            assertTrue(
                hoveredWideWidth > hoveredDefaultWidth + 40f,
                "Expected BrowseAccordionRow width to expand when wide aspect arrived after hover (before=$hoveredDefaultWidth, after=$hoveredWideWidth)",
            )
        }
    }

    @Test
    fun benchmarksReadingOrder120EntriesHoverAndScrubberLightAndDark() {
        val covers = (0 until 6).map { createCoverImage(it) }
        val seriesNames = listOf("Elfes", "Nains", "Orcs", "Mages", "Guerres")
        val items = (0 until 120).map { i ->
            fakeItem(i + 1, series = seriesNames[i % seriesNames.size], isRead = i < 35)
        }
        val order = ComicReadingOrderDto(
            id = "ro_120",
            title = "Grande Chronologie",
            entries = items.mapIndexed { i, it ->
                ComicReadingOrderEntryDto(
                    uid = "e_$i",
                    comicKey = it.storedName,
                    seriesName = seriesNames[i % seriesNames.size],
                    tomeNumber = "${(i / seriesNames.size) + 1}",
                    title = "Tome ${(i / seriesNames.size) + 1}",
                    releaseDateIso = "20${14 + (i / 12)}-${((i % 12) + 1).toString().padStart(2, '0')}-01",
                    markedRead = i < 35,
                    manualOrder = i,
                )
            },
        )
        val groups = groupComicsIntoSeries(items, "Albums seuls")
        val loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage? = { item, _ ->
            val idx = item.storedName.removePrefix("fp_").toIntOrNull() ?: 0
            covers[idx % covers.size]
        }
        val backOwner = object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher()
        }

        for (themeMode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val tag = if (themeMode == ThemeMode.Dark) "dark" else "light"
            var rootRecompositions = 0
            TestScene(width = 1100, height = 760, isDrawnByTheTestOnlyAtFirst = true) {
                NoteeTheme(themeMode = themeMode) {
                    val coverCache = remember { ComicCoverMemoryCache() }
                    CompositionLocalProvider(
                        LocalNavigationEventDispatcherOwner provides backOwner,
                        LocalComicCoverMemoryCache provides coverCache,
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            SideEffect { rootRecompositions++ }
                            ComicReadingOrderView(
                                savedOrders = listOf(order),
                                selectedOrderId = order.id,
                                adHocSeries = null,
                                allSeriesGroups = groups,
                                allLibraryItems = items,
                                isCompact = false,
                                loadCover = loadCover,
                                loadNoteTableCandidates = null,
                                onSelectOrder = {},
                                onSaveOrder = {},
                                onDeleteOrder = {},
                                onOpenComic = { _, _ -> },
                                onToggleOwnedRead = null,
                                onToggleMissingRead = { _, _, _ -> },
                                onBack = {},
                            )
                        }
                    }
                }
            }.use { scene ->
                repeat(8) {
                    Thread.sleep(15L)
                    scene.clockMillis += 16L
                    scene.renderFrame()
                }

                // Verify OverviewCoverTile viewport virtualization: fewer than 120 tiles composed
                val composedTileCount = scene.allBoundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                        node.boundsInRoot.width in 38f..42f &&
                        node.boundsInRoot.height in 56f..60f
                }.size
                assertTrue(
                    composedTileCount in 1 until 120,
                    "Expected viewport-virtualized OverviewCoverTile count in 1..119, got $composedTileCount",
                )
                println("[BENCH] ui_reading_order_composed_tiles_${tag}=$composedTileCount")

                // Locate an overview cover tile using its badge text or fallback coordinate
                val tileBounds = scene.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "2" } == true
                }
                val hoverX = tileBounds?.center?.x ?: 320f
                val hoverY = tileBounds?.center?.y ?: 220f

                val beforeHoverRecomp = rootRecompositions
                scene.hoverAt(hoverX, hoverY)
                val hoverMs = stepFramesAndMeasureMs(scene, 40)
                val hoverRecomp = rootRecompositions - beforeHoverRecomp
                assertEquals(0, hoverRecomp, "Reading order hover must not trigger parent recompositions")
                assertNonBlankPng(scene.pngAtTheClock(), "reading_order_hover_$tag")
                println("[BENCH] ui_reading_order_hover_${tag}_40_frames_ms=$hoverMs")
                println("[BENCH] ui_reading_order_hover_${tag}_recompositions=$hoverRecomp")

                // Scrubber bar sits right below the 5-row overview track (~y=515 in 1100x760)
                val beforeScrubRecomp = rootRecompositions
                val scrubStartNs = System.nanoTime()
                scene.drag(260f, 515f, 820f, 515f, steps = 20)
                val scrubFramesMs = stepFramesAndMeasureMs(scene, 20)
                val scrubTotalMs = (System.nanoTime() - scrubStartNs) / 1_000_000.0
                val scrubRecomp = rootRecompositions - beforeScrubRecomp
                assertEquals(0, scrubRecomp, "Reading order scrubber drag must not trigger parent recompositions")
                assertNonBlankPng(scene.pngAtTheClock(), "reading_order_scrub_$tag")
                println("[BENCH] ui_reading_order_scrubber_${tag}_40_frames_ms=$scrubTotalMs (step_20_ms=$scrubFramesMs)")
                println("[BENCH] ui_reading_order_scrubber_${tag}_recompositions=$scrubRecomp")
            }
        }
    }

    @Test
    fun preBlurredBackdropMatchesModifierBlurParityInLightAndDark() {
        val cover = createCoverImage(3, width = 180, height = 260)
        val item = fakeItem(3)

        fun avgLuminance(pngBytes: ByteArray): Double {
            val img = ImageIO.read(ByteArrayInputStream(pngBytes))
            var sum = 0.0
            var count = 0
            for (y in 0 until img.height step 4) {
                for (x in 0 until img.width step 4) {
                    val rgb = img.getRGB(x, y)
                    val r = (rgb ushr 16) and 0xFF
                    val g = (rgb ushr 8) and 0xFF
                    val b = rgb and 0xFF
                    sum += (0.2126 * r + 0.7152 * g + 0.0722 * b)
                    count++
                }
            }
            return sum / count.coerceAtLeast(1)
        }

        for (themeMode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val tag = if (themeMode == ThemeMode.Dark) "dark" else "light"
            lateinit var preBlurredPng: ByteArray
            lateinit var liveBlurPng: ByteArray

            TestScene(width = 480, height = 160, isDrawnByTheTestOnlyAtFirst = true) {
                NoteeTheme(themeMode = themeMode) {
                    val cache = remember { ComicCoverMemoryCache() }
                    ComicBlurredCoverBackdrop(
                        item = item,
                        loadCover = { _, _ -> cover },
                        blurRadius = 24.dp,
                        targetAspect = 3f,
                        alpha = 0.85f,
                        knownBitmap = cover.picture,
                        coverCache = cache,
                        modifier = Modifier.size(480.dp, 160.dp),
                    )
                }
            }.use { scene ->
                repeat(4) { scene.clockMillis += 16L; scene.renderFrame() }
                preBlurredPng = scene.pngAtTheClock()
                assertNonBlankPng(preBlurredPng, "preblur_$tag")
            }

            TestScene(width = 480, height = 160, isDrawnByTheTestOnlyAtFirst = true) {
                NoteeTheme(themeMode = themeMode) {
                    Image(
                        bitmap = cover.picture,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.85f,
                        modifier = Modifier.size(480.dp, 160.dp).blur(24.dp),
                    )
                }
            }.use { scene ->
                repeat(4) { scene.clockMillis += 16L; scene.renderFrame() }
                liveBlurPng = scene.pngAtTheClock()
                assertNonBlankPng(liveBlurPng, "liveblur_$tag")
            }

            val diff = abs(avgLuminance(preBlurredPng) - avgLuminance(liveBlurPng))
            assertTrue(diff < 18.0, "Expected pre-blurred backdrop luminance parity within 18.0, got diff=$diff ($tag)")
        }
    }

    @Test
    fun seriesStackFolderAndListCardsHoverWithZeroRecompositionsAndNoDotsMenu() {
        val covers = (0 until 6).map { createCoverImage(it) }
        val items = (1..6).map { idx -> fakeItem(idx, series = "Elfes", isRead = idx <= 2) }
        val seriesGroup = ComicSeriesGroup(seriesName = "Elfes", isStandaloneBucket = false, items = items)
        val folderNode = ComicFolderNode(
            path = listOf("Terres d'Arran"),
            name = "Terres d'Arran",
            directSubfolderCount = 2,
            items = items,
        )
        val loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage? = { item, _ ->
            val idx = item.storedName.removePrefix("fp_").toIntOrNull() ?: 0
            covers[idx % covers.size]
        }

        for (themeMode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val tag = if (themeMode == ThemeMode.Dark) "dark" else "light"

            // 1. ComicSeriesStackTile hover -> 0 parent recompositions and no extra hover button (no 3-dots menu)
            var seriesRecomp = 0
            TestScene(width = 300, height = 360, isDrawnByTheTestOnlyAtFirst = true) {
                NoteeTheme(themeMode = themeMode) {
                    val coverCache = remember { ComicCoverMemoryCache() }
                    CompositionLocalProvider(LocalComicCoverMemoryCache provides coverCache) {
                        Box(Modifier.width(220.dp).padding(16.dp)) {
                            SideEffect { seriesRecomp++ }
                            ComicSeriesStackTile(
                                group = seriesGroup,
                                compact = false,
                                loadCover = loadCover,
                                onClick = {},
                            )
                        }
                    }
                }
            }.use { scene ->
                repeat(4) { Thread.sleep(10L); scene.clockMillis += 16L; scene.renderFrame() }
                val before = seriesRecomp
                scene.hoverAt(110f, 150f)
                val ms = stepFramesAndMeasureMs(scene, 40)
                assertEquals(0, seriesRecomp - before, "Series stack hover must not trigger parent recompositions ($tag)")
                // Only 1 Role.Button (the card itself) — no 3-dots hover button!
                val extraButtons = scene.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                        node.boundsInRoot.width < 40f &&
                        node.boundsInRoot.height < 40f
                }
                assertEquals(null, extraButtons, "Series stack tile must not show a 3-dots hover menu button ($tag)")
                assertNonBlankPng(scene.pngAtTheClock(), "series_stack_$tag")
                println("[BENCH] ui_series_stack_hover_${tag}_40_frames_ms=$ms")
            }

            // 2. ComicSubfolderCollectorTile hover -> no 3-dots hover button
            TestScene(width = 300, height = 360, isDrawnByTheTestOnlyAtFirst = true) {
                NoteeTheme(themeMode = themeMode) {
                    val coverCache = remember { ComicCoverMemoryCache() }
                    CompositionLocalProvider(LocalComicCoverMemoryCache provides coverCache) {
                        Box(Modifier.width(220.dp).padding(16.dp)) {
                            ComicSubfolderCollectorTile(
                                node = folderNode,
                                compact = false,
                                loadCover = loadCover,
                                onClick = {},
                            )
                        }
                    }
                }
            }.use { scene ->
                repeat(4) { Thread.sleep(10L); scene.clockMillis += 16L; scene.renderFrame() }
                scene.hoverAt(110f, 150f)
                stepFramesAndMeasureMs(scene, 20)
                val extraButtons = scene.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                        node.boundsInRoot.width < 40f &&
                        node.boundsInRoot.height < 40f
                }
                assertEquals(null, extraButtons, "Folder collector tile must not show a 3-dots hover menu button ($tag)")
            }

            // 3. ComicEditorialListCard hover -> 0 parent recompositions
            var listRecomp = 0
            TestScene(width = 500, height = 140, isDrawnByTheTestOnlyAtFirst = true) {
                NoteeTheme(themeMode = themeMode) {
                    val coverCache = remember { ComicCoverMemoryCache() }
                    CompositionLocalProvider(LocalComicCoverMemoryCache provides coverCache) {
                        Box(Modifier.fillMaxSize().padding(12.dp)) {
                            SideEffect { listRecomp++ }
                            ComicEditorialListCard(
                                item = items.first(),
                                seriesGroup = seriesGroup,
                                loadCover = loadCover,
                                onClick = {},
                                onToggleFavorite = null,
                                onEdit = null,
                            )
                        }
                    }
                }
            }.use { scene ->
                repeat(4) { Thread.sleep(10L); scene.clockMillis += 16L; scene.renderFrame() }
                val before = listRecomp
                scene.hoverAt(240f, 60f)
                stepFramesAndMeasureMs(scene, 20)
                assertEquals(0, listRecomp - before, "Editorial list card hover must not trigger parent recompositions ($tag)")
                assertNonBlankPng(scene.pngAtTheClock(), "list_card_$tag")
            }
        }
    }

    @Test
    fun hiddenFilterChipTransitionAndLockReturnCleanlyToAllAtAsyncThreshold() {
        val covers = (0 until 4).map { createCoverImage(it) }
        val allItems = (0 until 360).map { i ->
            val isHidden = i < 40
            val folder = if (isHidden) "Prive_${i % 4}" else "Public_${i % 8}"
            fakeItem(i, series = "Serie_${i % 20}", isRead = i % 5 == 0).copy(
                isExternal = true,
                externalSourceId = "src-1",
                externalRelativePath = "$folder/Serie_${i % 20}/T${(i % 10) + 1}.cbz",
                isHidden = isHidden,
            )
        }
        val visibleItems = allItems.filterNot { it.isHidden }
        val sessionCache = ComicLibrarySessionCache()
        val backOwner = object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher()
        }
        val toggledFolderPaths = mutableListOf<List<String>>()

        var toggleUnlocked: ((Boolean) -> Unit)? = null
        TestScene(width = 1100, height = 760, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                var unlocked by remember { mutableStateOf(true) }
                toggleUnlocked = { unlocked = it }
                var query by remember { mutableStateOf("") }
                val displayedItems = if (unlocked) allItems else visibleItems
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backOwner) {
                    ComicLibraryScreen(
                        items = displayedItems,
                        isLoading = false,
                        sessionCache = sessionCache,
                        searchQuery = query,
                        onSearchQueryChange = { query = it },
                        loadCover = { item, _ -> covers[(item.storedName.hashCode() and 0x7FFFFFFF) % covers.size] },
                        onOpenComic = { _, _ -> },
                        onEditMetadata = { _, _ -> },
                        onToggleRead = { _, _ -> },
                        onRemovePdfFromLibrary = {},
                        isHiddenUnlocked = unlocked,
                        onToggleHideFolderPath = { path, _ -> toggledFolderPaths += path },
                    )
                }
            }
        }.use { scene ->
            repeat(10) { Thread.sleep(20L); scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(ComicLibraryFilter.ALL, sessionCache.derivedFilter)

            // Verify NO header Re-masquer / Hide again button is rendered
            val lockBtn = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top < 70f &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.contains("Hide again", ignoreCase = true) || it.text.contains("Re-masquer", ignoreCase = true)
                    } == true
            }
            assertTrue(lockBtn == null, "Header Hide again / Re-masquer lock button must not be rendered")

            // Click the Hidden / Masqués segment in the top header segmented control
            val hiddenSegment = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top < 70f &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.equals("Hidden", ignoreCase = true) || it.text.equals("Masqués", ignoreCase = true)
                    } == true
            }
            assertTrue(hiddenSegment != null, "Expected Hidden/Masqués segment in header segmented control when unlocked")
            scene.clickAt(hiddenSegment.center.x, hiddenSegment.center.y)
            repeat(12) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(ComicLibraryFilter.HIDDEN, sessionCache.derivedFilter)
            assertEquals(40, sessionCache.derivedState?.filtered?.size)
            assertNonBlankPng(scene.pngAtTheClock(), "screen_hidden_filter")

            // Click Dossiers / Folders segment in header -> cleanly transitions back to ALL
            val foldersSegment = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top < 70f &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.equals("Folders", ignoreCase = true) || it.text.equals("Dossiers", ignoreCase = true)
                    } == true
            }
            assertTrue(foldersSegment != null, "Expected Folders/Dossiers segment in header segmented control")
            scene.clickAt(foldersSegment.center.x, foldersSegment.center.y)
            repeat(12) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(ComicLibraryFilter.ALL, sessionCache.derivedFilter)

            // Switch back to Masqués, then lock from Settings (state change) -> cleanly transitions back to ALL
            scene.clickAt(hiddenSegment.center.x, hiddenSegment.center.y)
            repeat(12) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(ComicLibraryFilter.HIDDEN, sessionCache.derivedFilter)
            toggleUnlocked?.invoke(false)
            repeat(12) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(ComicLibraryFilter.ALL, sessionCache.derivedFilter)
            assertEquals(320, sessionCache.derivedState?.filtered?.size)
            assertNonBlankPng(scene.pngAtTheClock(), "screen_after_lock")

            // Open a folder -> verify inside-folder hide toggle button is present and invokes onToggleHideFolderPath
            val publicFolder = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Public_0" } == true
            }
            assertTrue(publicFolder != null, "Expected Public_0 folder tile")
            scene.clickAt(publicFolder.center.x, publicFolder.center.y)
            repeat(12) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(listOf("Public_0"), sessionCache.derivedFolderPath)
            val hideFolderBtn = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top >= 55f &&
                    node.boundsInRoot.top < 140f &&
                    node.config.getOrNull(SemanticsProperties.ContentDescription)?.any {
                        it.contains("collection", ignoreCase = true) || it.contains("Masquer", ignoreCase = true) || it.contains("Hide", ignoreCase = true)
                    } == true
            }
            assertTrue(hideFolderBtn != null, "Expected inside-folder hide button in breadcrumb bar")
            scene.clickAt(hideFolderBtn.center.x, hideFolderBtn.center.y)
            repeat(4) { scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(listOf(listOf("Public_0")), toggledFolderPaths)
        }
    }

    @Test
    fun hiddenFilterFromPublicFolderShowsHiddenItemsAndLockClearsStaleDetailState() {
        val covers = (0 until 4).map { createCoverImage(it) }
        val allItems = (0 until 360).map { i ->
            val isHidden = i < 40
            val folder = if (isHidden) "Prive_${i % 4}" else "Public_${i % 8}"
            val series = if (isHidden) "SecretSerie_${i % 4}" else "PublicSerie_${i % 16}"
            fakeItem(i, series = series, isRead = i % 5 == 0).copy(
                isExternal = true,
                externalSourceId = "src-1",
                externalRelativePath = "$folder/$series/T${(i % 10) + 1}.cbz",
                isHidden = isHidden,
                progress = ComicCardProgress(
                    currentPage = if (i % 5 == 0) 47 else 0,
                    pageCount = 48,
                    isRead = i % 5 == 0,
                    isFavorite = i == 0, // only inside Prive_0, NOT inside Public_0
                    seriesOverride = series,
                    issueNumberOverride = "${(i % 10) + 1}",
                ),
            )
        }
        val visibleItems = allItems.filterNot { it.isHidden }
        val sessionCache = ComicLibrarySessionCache()
        val backOwner = object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher()
        }

        var toggleUnlocked: ((Boolean) -> Unit)? = null
        TestScene(width = 1100, height = 760, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                var unlocked by remember { mutableStateOf(true) }
                toggleUnlocked = { unlocked = it }
                var query by remember { mutableStateOf("") }
                val displayedItems = if (unlocked) allItems else visibleItems
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backOwner) {
                    ComicLibraryScreen(
                        items = displayedItems,
                        isLoading = false,
                        sessionCache = sessionCache,
                        searchQuery = query,
                        onSearchQueryChange = { query = it },
                        loadCover = { item, _ -> covers[(item.storedName.hashCode() and 0x7FFFFFFF) % covers.size] },
                        onOpenComic = { _, _ -> },
                        onEditMetadata = { _, _ -> },
                        onToggleRead = { _, _ -> },
                        onRemovePdfFromLibrary = {},
                        isHiddenUnlocked = unlocked,
                    )
                }
            }
        }.use { scene ->
            repeat(10) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }

            // 1. Open Public_0 (contains 0 favorites & 0 hidden items)
            val publicFolder = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Public_0" } == true
            }
            assertTrue(publicFolder != null, "Expected Public_0 folder tile")
            scene.clickAt(publicFolder.center.x, publicFolder.center.y)
            repeat(10) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(listOf("Public_0"), sessionCache.derivedFolderPath)

            // 2. Click Favorites inside Public_0 -> must show NO_RESULTS (reset button visible), NOT a blank screen
            val favChip = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top >= 60f &&
                    node.boundsInRoot.top < 140f &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.contains("Favori", ignoreCase = true)
                    } == true
            }
            assertTrue(favChip != null, "Expected Favorites filter chip")
            scene.clickAt(favChip.center.x, favChip.center.y)
            repeat(10) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }
            val resetBtn = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top >= 200f &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.contains("Show all", ignoreCase = true) || it.text.contains("Tout afficher", ignoreCase = true)
                    } == true
            }
            assertTrue(resetBtn != null, "Empty folder under active filter must show NO_RESULTS Show all / Tout afficher button, not a blank screen")

            // 3. Click Hidden/Masqués segment in header while still inside Public_0 (0 hidden items) -> auto-exits to root and shows hidden items
            val hiddenSegment = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top < 70f &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.equals("Hidden", ignoreCase = true) || it.text.equals("Masqués", ignoreCase = true)
                    } == true
            }
            assertTrue(hiddenSegment != null, "Expected Hidden/Masqués segment in header segmented control")
            scene.clickAt(hiddenSegment.center.x, hiddenSegment.center.y)
            repeat(12) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(emptyList(), sessionCache.derivedFolderPath)
            assertEquals(ComicLibraryFilter.HIDDEN, sessionCache.derivedFilter)
            val priveTile = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Prive_0" } == true
            }
            assertTrue(priveTile != null, "Clicking Masqués from a public folder must show Prive_0 hidden collection")

            // 4. Open Prive_0 -> SecretSerie_0 detail view -> lock -> unlock -> old detail view must NOT pop back open!
            scene.clickAt(priveTile.center.x, priveTile.center.y)
            repeat(10) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }
            val secretSeries = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "SecretSerie_0" } == true
            }
            assertTrue(secretSeries != null, "Expected SecretSerie_0 inside Prive_0")
            scene.clickAt(secretSeries.center.x, secretSeries.center.y)
            repeat(8) { Thread.sleep(10L); scene.clockMillis += 16L; scene.renderFrame() }
            val backBtn = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.contains("Library", ignoreCase = true) || it.text.contains("Bibliothèque", ignoreCase = true)
                    } == true
            }
            assertTrue(backBtn != null, "Expected Series Detail back button")

            // Lock via shortcut/state while inside hidden series detail view
            toggleUnlocked?.invoke(false)
            repeat(12) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(emptyList(), sessionCache.derivedFolderPath)

            // Unlock again -> must stay on library root, NOT re-open SecretSerie_0 detail view!
            toggleUnlocked?.invoke(true)
            repeat(12) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }
            val publicStillAtRoot = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Public_0" } == true
            }
            assertTrue(publicStillAtRoot != null, "Re-unlocking after locking inside a hidden series must stay on library root")
        }
    }

    @Test
    fun sourcesDialogWith153HiddenRulesRendersScrollsAndUnhidesSmoothly() {
        val initialRules = (0 until 153).map { i ->
            val key = if (i < 98) hiddenFolderKey("BD", listOf("Prive_${i.toString().padStart(3, '0')}"))
            else hiddenComicKey("fp_hidden_$i")
            ComicHiddenRuleDto(
                key = key,
                label = if (i < 98) "Collection Privee $i" else "Titre Secret $i",
                hidden = true,
                updatedAt = 1_000L + i,
            )
        }
        val unhiddenKeys = mutableListOf<String>()

        TestScene(width = 760, height = 720, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                var rules by remember { mutableStateOf(initialRules) }
                ComicSourcesDialog(
                    sources = emptyList(),
                    isSupported = true,
                    indexingProgress = null,
                    formatDisplayPath = { it.path },
                    onAddFolder = {},
                    onRescanSource = {},
                    onRescanAll = {},
                    onRemoveSource = {},
                    isHiddenUnlocked = true,
                    hiddenRules = rules,
                    onRequestRevealHidden = {},
                    onLockHidden = {},
                    onUnhideRule = { key ->
                        unhiddenKeys += key
                        rules = rules.filterNot { it.key == key }
                    },
                    onDismiss = {},
                )
            }
        }.use { scene ->
            val startNs = System.nanoTime()
            repeat(6) { scene.clockMillis += 16L; scene.renderFrame() }
            val openMs = (System.nanoTime() - startNs) / 1_000_000.0
            println("[BENCH] ui_sources_dialog_153_hidden_rules_open_ms=$openMs")
            assertNonBlankPng(scene.pngAtTheClock(), "sources_dialog_153_rules")

            // Scroll dialog down so the Hidden section + virtualized LazyColumn are in view
            repeat(8) {
                scene.wheelAt(380f, 360f, deltaY = 5f)
                scene.clockMillis += 16L
                scene.renderFrame()
            }
            val unhideBtn = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.contains("Unhide", ignoreCase = true) || it.text.contains("Ne plus masquer", ignoreCase = true)
                    } == true
            }
            assertTrue(unhideBtn != null, "Expected virtualized Unhide/Ne plus masquer button in ComicSourcesDialog")
            scene.clickAt(unhideBtn.center.x, unhideBtn.center.y)
            repeat(4) { scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(1, unhiddenKeys.size, "Clicking Unhide must invoke onUnhideRule once")
        }
    }

    @Test
    fun realScale17kLibraryHiddenFilterAndLockTransitionsStaySmooth() {
        val covers = (0 until 4).map { createCoverImage(it) }
        val totalItems = 17_062
        val allItems = ArrayList<ComicLibraryItem>(totalItems)
        for (i in 0 until totalItems) {
            val folderIdx = when {
                i < 5_287 -> 0
                i < 5_287 + 2_723 -> 1
                i < 5_287 + 2_723 + 2_106 -> 2
                else -> 3 + ((i - 10_116) % 502)
            }
            val isHidden = folderIdx in 3 until 101 || (i in 12_000 until 12_055)
            val folderName = if (folderIdx in 3 until 101) "Prive_${folderIdx.toString().padStart(3, '0')}"
            else "Univers_${folderIdx.toString().padStart(3, '0')}"
            val seriesIdx = (i % 1_200)
            val relPath = "$folderName/Serie_$seriesIdx/T${(i / 1_200) + 1}.cbz"
            allItems += ComicLibraryItem(
                storedName = "fp_17k_${i.toString().padStart(8, '0')}",
                path = "/Volumes/BD/$relPath",
                fileName = "T${(i / 1_200) + 1}.cbz",
                displayCaption = null,
                format = ComicFormat.CBZ,
                sizeBytes = 12_000_000L,
                isOnlineOnly = false,
                isSealed = false,
                sealedContainerUuid = null,
                originLabel = "BD",
                noteTitleForGrouping = null,
                coverPosterPath = null,
                progress = ComicCardProgress(
                    currentPage = if (i % 25 == 0) 47 else if (i % 1200 == 7) 10 else 0,
                    pageCount = 48,
                    isRead = i % 25 == 0,
                    isFavorite = i % 200 == 0,
                    seriesOverride = "Serie_$seriesIdx",
                    issueNumberOverride = "${(i / 1_200) + 1}",
                ),
                lastReadAt = if (i % 25 == 0 || i % 1200 == 7) 1_700_000_000_000L + i else 0L,
                updatedAtMillis = 1_700_000_000_000L + i,
                isExternal = true,
                externalSourceId = "src-bd",
                externalRelativePath = relPath,
                isHidden = isHidden,
            )
        }
        val visibleItems = allItems.filterNot { it.isHidden }
        val sessionCache = ComicLibrarySessionCache()
        val backOwner = object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher()
        }

        var toggleUnlocked: ((Boolean) -> Unit)? = null
        TestScene(width = 1100, height = 760, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                var unlocked by remember { mutableStateOf(true) }
                toggleUnlocked = { unlocked = it }
                var query by remember { mutableStateOf("") }
                val displayed = if (unlocked) allItems else visibleItems
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backOwner) {
                    ComicLibraryScreen(
                        items = displayed,
                        isLoading = false,
                        sessionCache = sessionCache,
                        searchQuery = query,
                        onSearchQueryChange = { query = it },
                        loadCover = { item, _ -> covers[(item.storedName.hashCode() and 0x7FFFFFFF) % covers.size] },
                        onOpenComic = { _, _ -> },
                        onEditMetadata = { _, _ -> },
                        onToggleRead = { _, _ -> },
                        onRemovePdfFromLibrary = {},
                        isHiddenUnlocked = unlocked,
                    )
                }
            }
        }.use { scene ->
            for (step in 0 until 40) {
                Thread.sleep(5L)
                scene.clockMillis += 16L
                scene.renderFrame()
                if (sessionCache.derivedState != null && sessionCache.derivedItems === allItems) break
            }
            assertEquals(ComicLibraryFilter.ALL, sessionCache.derivedFilter)

            val hiddenSegment = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top < 70f &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.equals("Hidden", ignoreCase = true) || it.text.equals("Masqués", ignoreCase = true)
                    } == true
            }
            assertTrue(hiddenSegment != null, "Expected Hidden/Masqués segment on 17k library")

            // Verify NO header Re-masquer button exists
            val lockBtn = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top < 70f &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.contains("Hide again", ignoreCase = true) || it.text.contains("Re-masquer", ignoreCase = true)
                    } == true
            }
            assertTrue(lockBtn == null, "Header Re-masquer lock button must not be rendered")

            // 1. First click on Masqués (cold derive)
            val t1 = System.nanoTime()
            var firstHiddenFrames = 0
            // Wait for the AnimatedVisibility expand animation on the header segment to settle before clicking
            repeat(15) { scene.clockMillis += 16L; scene.renderFrame() }
            val settledHiddenSegment = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top < 70f &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.equals("Hidden", ignoreCase = true) || it.text.equals("Masqués", ignoreCase = true)
                    } == true
            } ?: hiddenSegment
            scene.clickAt(settledHiddenSegment.center.x, settledHiddenSegment.center.y)
            for (step in 0 until 40) {
                Thread.sleep(2L)
                scene.clockMillis += 16L
                scene.renderFrame()
                firstHiddenFrames++
                if (sessionCache.derivedFilter == ComicLibraryFilter.HIDDEN) break
            }
            val firstHiddenMs = (System.nanoTime() - t1) / 1_000_000.0
            assertEquals(ComicLibraryFilter.HIDDEN, sessionCache.derivedFilter)
            println("[BENCH] ui_17k_first_click_hidden_ms=$firstHiddenMs (frames=$firstHiddenFrames)")

            // 2. Click Tous (synchronous LRU cache hit!)
            val allChip = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top >= 60f &&
                    node.boundsInRoot.top < 140f &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.equals("All", ignoreCase = true) || it.text.equals("Tous", ignoreCase = true)
                    } == true
            }
            assertTrue(allChip != null, "Expected All/Tous chip")
            val t2 = System.nanoTime()
            scene.clickAt(allChip.center.x, allChip.center.y)
            scene.clockMillis += 16L
            scene.renderFrame()
            val lruBackToAllFrameMs = (System.nanoTime() - t2) / 1_000_000.0
            // Also animate transition to completion
            repeat(12) { scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(ComicLibraryFilter.ALL, sessionCache.derivedFilter)
            println("[BENCH] ui_17k_lru_back_to_all_frame0_ms=$lruBackToAllFrameMs")

            // 3. Second click on Masqués (synchronous LRU cache hit!)
            val t3 = System.nanoTime()
            scene.clickAt(settledHiddenSegment.center.x, settledHiddenSegment.center.y)
            scene.clockMillis += 16L
            scene.renderFrame()
            val lruSecondHiddenFrameMs = (System.nanoTime() - t3) / 1_000_000.0
            repeat(12) { scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(ComicLibraryFilter.HIDDEN, sessionCache.derivedFilter)
            println("[BENCH] ui_17k_lru_second_hidden_frame0_ms=$lruSecondHiddenFrameMs")

            // 4. Scroll the 17k library grid (precomputed mega-folders!)
            val tScroll = System.nanoTime()
            repeat(15) {
                scene.wheelAt(550f, 400f, deltaY = 4f)
                scene.clockMillis += 16L
                scene.renderFrame()
            }
            val scrollMs = (System.nanoTime() - tScroll) / 1_000_000.0
            println("[BENCH] ui_17k_scroll_15_frames_ms=$scrollMs")

            // 5. Lock from Settings (state change) while on Hidden filter
            val tLock = System.nanoTime()
            var lockFrames = 0
            toggleUnlocked?.invoke(false)
            for (step in 0 until 40) {
                Thread.sleep(2L)
                scene.clockMillis += 16L
                scene.renderFrame()
                lockFrames++
                if (sessionCache.derivedItems === visibleItems) break
            }
            val lockMs = (System.nanoTime() - tLock) / 1_000_000.0
            assertEquals(ComicLibraryFilter.ALL, sessionCache.derivedFilter)
            assertEquals(visibleItems.size, sessionCache.derivedState?.filtered?.size)
            println("[BENCH] ui_17k_lock_from_hidden_ms=$lockMs (frames=$lockFrames)")
            assertNonBlankPng(scene.pngAtTheClock(), "screen_17k_after_lock")
        }
    }

    @Test
    fun continueReadingCarouselDoesNotFlickerWhenEntriesGrowFromUnlockingHidden() {
        val covers = (0 until 4).map { createCoverImage(it) }
        val loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage? = { item, _ ->
            covers[abs(item.storedName.hashCode()) % covers.size]
        }

        fun makeEntry(idx: Int, label: String): ComicContinueEntry {
            val base = fakeItem(idx = idx, series = label, isRead = false)
            val item = base.copy(
                lastReadAt = 10_000L - idx * 100L,
                progress = base.progress.copy(
                    currentPage = 4,
                    pageCount = 50,
                    isRead = false,
                    issueNumberOverride = "1",
                ),
            )
            return ComicContinueEntry(
                id = "item:${item.storedName}",
                item = item,
                kind = ComicContinueKind.READING,
                seriesTitle = label,
                tomeBadge = "T01",
                seriesReadCount = 0,
                seriesTotalCount = 1,
                lastReadAt = item.lastReadAt,
                playlist = listOf(item),
            )
        }

        val initial9 = (0 until 9).map { i -> makeEntry(i, "Series $i") }
        val expanded16 = listOf(
            makeEntry(100, "Hidden Top"),
            initial9[0],
            initial9[1],
            makeEntry(101, "Hidden Mid"),
            initial9[2],
            initial9[3],
            makeEntry(102, "Hidden 2"),
            initial9[4],
            initial9[5],
            makeEntry(103, "Hidden 3"),
            initial9[6],
            initial9[7],
            makeEntry(104, "Hidden 4"),
            initial9[8],
            makeEntry(105, "Hidden 5"),
            makeEntry(106, "Hidden 6"),
        )

        var entriesState by mutableStateOf(initial9)
        var selectedState by mutableStateOf<ContinueCarouselSelection?>(initial9[0].toSelection())
        val selectionEvents = ArrayList<String>()

        TestScene(width = 1100, height = 380, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                val coverCache = remember { ComicCoverMemoryCache() }
                CompositionLocalProvider(LocalComicCoverMemoryCache provides coverCache) {
                    ContinueReadingCarousel(
                        entries = entriesState,
                        undoBanner = null,
                        isCompact = false,
                        loadCover = loadCover,
                        onOpen = {},
                        onOpenDetails = {},
                        onMarkRead = {},
                        onDismiss = {},
                        onIgnore = {},
                        onUndo = {},
                        selectedEntry = selectedState,
                        onSelectionChange = { next ->
                            if (next != null) {
                                selectionEvents += next.entryId
                                selectedState = next
                            }
                        },
                    )
                }
            }
        }.use { scene ->
            repeat(6) { scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(initial9[0].id, selectedState?.entryId)

            // Simulate unlocking Masqués: entries list grows 9 -> 16 and shifts Series 0 from index 0 to index 1.
            selectionEvents.clear()
            entriesState = expanded16
            repeat(60) { scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(
                initial9[0].id,
                selectedState?.entryId,
                "Carousel must stay anchored on Series 0 after entries expand 9->16 (events=$selectionEvents)",
            )
            assertTrue(
                selectionEvents.size <= 1,
                "Carousel must not oscillate/ping-pong after entries expand 9->16 (events=$selectionEvents)",
            )

            // Click the Next button (>) — the rightmost small button in the header strip.
            val prevBtn = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top < 80f &&
                    node.boundsInRoot.left > 950f &&
                    node.boundsInRoot.width in 20f..40f
            }
            assertTrue(prevBtn != null, "Expected Prev chevron button")
            val nextBtn = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top < 80f &&
                    node.boundsInRoot.left > prevBtn.right - 2f &&
                    node.boundsInRoot.width in 20f..40f
            }
            assertTrue(nextBtn != null, "Expected Next chevron button")
            selectionEvents.clear()
            scene.clickAt(nextBtn.center.x, nextBtn.center.y)
            repeat(60) { scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(
                initial9[1].id,
                selectedState?.entryId,
                "Clicking Next must settle cleanly on Series 1 without bouncing back (events=$selectionEvents)",
            )
            assertEquals(
                listOf(initial9[1].id),
                selectionEvents,
                "Expected a single selection change when advancing to Series 1 (events=$selectionEvents)",
            )
        }
    }
}
