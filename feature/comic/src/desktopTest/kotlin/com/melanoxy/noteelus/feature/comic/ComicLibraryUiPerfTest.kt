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
import androidx.compose.runtime.remember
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
}
