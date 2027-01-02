package com.melanoxy.noteelus.feature.comic

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.platform.decodeComicImageBitmap
import com.melanoxy.noteelus.testing.core.TestScene
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ComicLibraryScrollRestoreTest {

    private fun dummyCover(): ComicPageImage {
        val img = BufferedImage(48, 68, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.color = Color(90, 120, 160)
            g.fillRect(0, 0, 48, 68)
        } finally {
            g.dispose()
        }
        val raw = ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
        return requireNotNull(decodeComicImageBitmap(raw))
    }

    private fun extItem(
        key: String,
        relPath: String,
        series: String? = null,
        issue: String? = null,
        updatedAtMillis: Long = 1_700_000_000_000L,
    ): ComicLibraryItem = ComicLibraryItem(
        storedName = key,
        path = "/root/$relPath",
        fileName = relPath.substringAfterLast('/'),
        displayCaption = null,
        format = ComicFormat.CBZ,
        sizeBytes = 10_000L,
        isOnlineOnly = false,
        isSealed = false,
        sealedContainerUuid = null,
        originLabel = "BD",
        noteTitleForGrouping = null,
        coverPosterPath = null,
        progress = ComicCardProgress(
            pageCount = 48,
            seriesOverride = series,
            issueNumberOverride = issue,
        ),
        lastReadAt = 0L,
        updatedAtMillis = updatedAtMillis,
        isExternal = true,
        externalSourceId = "src_1",
        externalRelativePath = relPath,
    )

    private fun backOwner() = object : NavigationEventDispatcherOwner {
        override val navigationEventDispatcher = NavigationEventDispatcher()
    }

    private fun settleFrames(scene: TestScene, count: Int = 8, sleepMs: Long = 0L) {
        repeat(count) {
            if (sleepMs > 0L) Thread.sleep(sleepMs)
            scene.clockMillis += 16L
            scene.renderFrame()
        }
    }

    private fun buttonBoundsByText(
        scene: TestScene,
        text: String,
        maxTop: Float = Float.MAX_VALUE,
        minTop: Float = -Float.MAX_VALUE,
    ) = scene.boundsOf { node ->
        node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
            node.boundsInRoot.top >= minTop &&
            node.boundsInRoot.top < maxTop &&
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
    }

    private fun isLibraryLabel(text: String): Boolean =
        text.equals("Library", ignoreCase = true) || text.equals("Bibliothèque", ignoreCase = true)

    private fun rootBreadcrumbBounds(scene: TestScene) = scene.boundsOf { node ->
        node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
            node.boundsInRoot.top in 55f..150f &&
            node.config.getOrNull(SemanticsProperties.Text)?.any { isLibraryLabel(it.text) } == true
    }

    private fun scrollUntilTileFullyVisible(
        scene: TestScene,
        text: String,
        maxSteps: Int = 30,
        topGuard: Float = 130f,
        bottomGuard: Float = 680f,
    ): androidx.compose.ui.geometry.Rect? {
        repeat(maxSteps) {
            val found = buttonBoundsByText(scene, text, minTop = topGuard, maxTop = bottomGuard)
            if (found != null && found.bottom <= bottomGuard) return found
            scene.wheelAt(550f, 400f, deltaY = 4f)
            settleFrames(scene, count = 3)
        }
        return buttonBoundsByText(scene, text, minTop = topGuard, maxTop = bottomGuard)
    }

    // ---- Unit tests ----

    @Test
    fun isFolderPathAncestorOrSameChecksPrefixes() {
        assertTrue(isFolderPathAncestorOrSame(emptyList(), emptyList()))
        assertTrue(isFolderPathAncestorOrSame(emptyList(), listOf("A")))
        assertTrue(isFolderPathAncestorOrSame(listOf("A"), listOf("A")))
        assertTrue(isFolderPathAncestorOrSame(listOf("A"), listOf("A", "B")))
        assertTrue(!isFolderPathAncestorOrSame(listOf("A", "B"), listOf("A")))
        assertTrue(!isFolderPathAncestorOrSame(listOf("A"), listOf("B")))
        assertTrue(!isFolderPathAncestorOrSame(listOf("A", "B"), listOf("A", "C")))
    }

    @Test
    fun folderGridStateStorePreservesAncestorsAndResetsFreshOrCrossBranchEntries() {
        val store = ComicFolderGridStateStore()
        val root = store.stateFor(emptyList())
        val folderA = store.stateFor(listOf("A"))

        // Drill down from [] to ["A"] while [] is displayed: keeps root, resets un-displayed ["A"]
        store.onNavigate(fromPath = emptyList(), toPath = listOf("A"), currentlyDisplayedPath = emptyList())
        assertSame(root, store.stateFor(emptyList()))
        val newFolderA = store.stateFor(listOf("A"))
        assertNotEquals(folderA, newFolderA)
        store.onDisplayedPathSettled(listOf("A"))
        assertEquals(setOf(emptyList(), listOf("A")), store.trackedPaths())

        // Drill down from ["A"] to ["A", "B"]
        store.onNavigate(fromPath = listOf("A"), toPath = listOf("A", "B"), currentlyDisplayedPath = listOf("A"))
        val folderAB = store.stateFor(listOf("A", "B"))
        store.onDisplayedPathSettled(listOf("A", "B"))
        assertEquals(setOf(emptyList(), listOf("A"), listOf("A", "B")), store.trackedPaths())

        // Navigating back to ["A"] keeps root & ["A"], then prunes ["A", "B"] once settled
        store.onNavigate(fromPath = listOf("A", "B"), toPath = listOf("A"), currentlyDisplayedPath = listOf("A", "B"))
        assertSame(root, store.stateFor(emptyList()))
        assertSame(newFolderA, store.stateFor(listOf("A")))
        store.onDisplayedPathSettled(listOf("A"))
        assertEquals(setOf(emptyList(), listOf("A")), store.trackedPaths())

        // Re-entering ["A", "B"] creates a fresh state (no stale scroll)
        val freshFolderAB = store.stateFor(listOf("A", "B"))
        assertNotEquals(folderAB, freshFolderAB)

        // Same-folder navigation keeps ["A"] intact
        store.onNavigate(fromPath = listOf("A"), toPath = listOf("A"), currentlyDisplayedPath = listOf("A"))
        assertSame(newFolderA, store.stateFor(listOf("A")))

        // Cross-branch jump ["A"] -> ["C"] keeps root, resets ["C"], and prunes ["A"] on settle
        val oldFolderC = store.stateFor(listOf("C"))
        store.onNavigate(fromPath = listOf("A"), toPath = listOf("C"), currentlyDisplayedPath = listOf("A"))
        assertSame(root, store.stateFor(emptyList()))
        assertSame(newFolderA, store.stateFor(listOf("A")))
        val freshFolderC = store.stateFor(listOf("C"))
        assertNotEquals(oldFolderC, freshFolderC)
        store.onDisplayedPathSettled(listOf("C"))
        assertEquals(setOf(emptyList(), listOf("C")), store.trackedPaths())
    }

    @Test
    fun folderGridStateStorePreservesRootWhenReturningFromDeepNesting() {
        val store = ComicFolderGridStateStore()
        val root = store.stateFor(emptyList())
        store.onNavigate(emptyList(), listOf("A"), emptyList())
        val folderA = store.stateFor(listOf("A"))
        store.onDisplayedPathSettled(listOf("A"))

        store.onNavigate(listOf("A"), listOf("A", "B"), listOf("A"))
        store.stateFor(listOf("A", "B"))
        store.onDisplayedPathSettled(listOf("A", "B"))

        // Jump straight from ["A", "B"] back to []
        store.onNavigate(listOf("A", "B"), emptyList(), listOf("A", "B"))
        assertSame(root, store.stateFor(emptyList()))
        assertSame(folderA, store.stateFor(listOf("A")))
        store.onDisplayedPathSettled(emptyList())
        assertEquals(setOf(emptyList()), store.trackedPaths())
    }

    // ---- Compose UI tests ----

    @Test
    fun smallLibraryRestoresScrollPositionAfterEnteringSubfolderAndClickingBack() {
        val cover = dummyCover()
        val items = buildList {
            for (c in 0 until 32) {
                val col = "Collection_${c.toString().padStart(2, '0')}"
                val ts = 1_700_000_000_000L + (40 - c) * 10_000L
                add(extItem("k_${c}_a1", "$col/Alpha/T01.cbz", series = "Alpha_$c", issue = "1", updatedAtMillis = ts))
                add(extItem("k_${c}_a2", "$col/Alpha/T02.cbz", series = "Alpha_$c", issue = "2", updatedAtMillis = ts))
                add(extItem("k_${c}_b", "$col/Beta/T01.cbz", series = "Beta_$c", issue = "1", updatedAtMillis = ts))
            }
        }
        val owner = backOwner()

        TestScene(width = 1100, height = 700, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                var query by remember { mutableStateOf("") }
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                    ComicLibraryScreen(
                        items = items,
                        isLoading = false,
                        searchQuery = query,
                        onSearchQueryChange = { query = it },
                        loadCover = { _, _ -> cover },
                        onOpenComic = { _, _ -> },
                        onEditMetadata = { _, _ -> },
                        onToggleRead = { _, _ -> },
                        onRemovePdfFromLibrary = {},
                    )
                }
            }
        }.use { scene ->
            settleFrames(scene)
            assertNotNull(buttonBoundsByText(scene, "Collection_00"), "Expected Collection_00 initially visible")

            // Scroll down until Collection_20 is fully visible inside the viewport (and Collection_00 is gone)
            val targetBounds = scrollUntilTileFullyVisible(scene, "Collection_20")
            assertNotNull(targetBounds, "Expected Collection_20 fully visible after scrolling down")
            assertNull(buttonBoundsByText(scene, "Collection_00"), "Expected Collection_00 scrolled off-screen")

            // Enter Collection_20
            scene.clickAt(targetBounds.center.x, targetBounds.center.y)
            settleFrames(scene)
            val backCrumb = rootBreadcrumbBounds(scene)
            assertNotNull(backCrumb, "Expected root Library/Bibliothèque breadcrumb inside Collection_20")

            // Return to root Bibliothèque via breadcrumb
            scene.clickAt(backCrumb.center.x, backCrumb.center.y)
            settleFrames(scene)

            assertNotNull(
                buttonBoundsByText(scene, "Collection_20"),
                "Expected Collection_20 to remain visible after returning to Bibliothèque",
            )
            assertNull(
                buttonBoundsByText(scene, "Collection_00"),
                "Expected scroll NOT to reset to top (Collection_00 should stay off-screen)",
            )
        }
    }

    @Test
    fun largeLibraryAsyncRestoresScrollPositionAfterEnteringSubfolderAndClickingBack() {
        val cover = dummyCover()
        val items = buildList {
            for (c in 0 until 26) {
                val col = "Collection_${c.toString().padStart(2, '0')}"
                val ts = 1_700_000_000_000L + (40 - c) * 10_000L
                for (s in 0 until 2) {
                    for (t in 1..7) {
                        add(
                            extItem(
                                key = "big_${c}_${s}_$t",
                                relPath = "$col/Series_${s}/T0$t.cbz",
                                series = "Series_${c}_$s",
                                issue = "$t",
                                updatedAtMillis = ts,
                            ),
                        )
                    }
                }
            }
        }
        assertTrue(items.size > 300, "Test must cross ASYNC_DERIVE_THRESHOLD (300)")
        val sessionCache = ComicLibrarySessionCache()
        val owner = backOwner()

        TestScene(width = 1100, height = 700, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                var query by remember { mutableStateOf("") }
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                    ComicLibraryScreen(
                        items = items,
                        isLoading = false,
                        sessionCache = sessionCache,
                        searchQuery = query,
                        onSearchQueryChange = { query = it },
                        loadCover = { _, _ -> cover },
                        onOpenComic = { _, _ -> },
                        onEditMetadata = { _, _ -> },
                        onToggleRead = { _, _ -> },
                        onRemovePdfFromLibrary = {},
                    )
                }
            }
        }.use { scene ->
            settleFrames(scene, count = 12, sleepMs = 20L)
            assertNotNull(buttonBoundsByText(scene, "Collection_00"), "Expected Collection_00 initially visible")

            repeat(12) {
                if (buttonBoundsByText(scene, "Collection_00") == null &&
                    buttonBoundsByText(scene, "Collection_18") != null
                ) return@repeat
                scene.wheelAt(550f, 400f, deltaY = 8f)
                settleFrames(scene, count = 4)
            }
            assertNull(buttonBoundsByText(scene, "Collection_00"), "Expected Collection_00 scrolled off-screen")
            val targetBounds = buttonBoundsByText(scene, "Collection_18")
            assertNotNull(targetBounds, "Expected Collection_18 visible after scrolling down")

            scene.clickAt(targetBounds.center.x, targetBounds.center.y)
            settleFrames(scene, count = 12, sleepMs = 20L)
            val backCrumb = rootBreadcrumbBounds(scene)
            assertNotNull(backCrumb, "Expected root Library/Bibliothèque breadcrumb inside Collection_18")

            scene.clickAt(backCrumb.center.x, backCrumb.center.y)
            settleFrames(scene, count = 12, sleepMs = 20L)

            assertNotNull(
                buttonBoundsByText(scene, "Collection_18"),
                "Expected Collection_18 still visible after async return to Bibliothèque",
            )
            assertNull(
                buttonBoundsByText(scene, "Collection_00"),
                "Expected async library NOT to reset to top on return",
            )
        }
    }

    @Test
    fun seriesDetailBackRestoresScrollPosition() {
        val cover = dummyCover()
        val items = buildList {
            for (i in 0 until 32) {
                val name = "Series_${i.toString().padStart(2, '0')}"
                val ts = 1_700_000_000_000L + (40 - i) * 10_000L
                add(extItem("s_${i}_1", "$name/T01.cbz", series = name, issue = "1", updatedAtMillis = ts))
                add(extItem("s_${i}_2", "$name/T02.cbz", series = name, issue = "2", updatedAtMillis = ts))
            }
        }
        val owner = backOwner()

        TestScene(width = 1100, height = 700, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                var query by remember { mutableStateOf("") }
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                    ComicLibraryScreen(
                        items = items,
                        isLoading = false,
                        searchQuery = query,
                        onSearchQueryChange = { query = it },
                        loadCover = { _, _ -> cover },
                        onOpenComic = { _, _ -> },
                        onEditMetadata = { _, _ -> },
                        onToggleRead = { _, _ -> },
                        onRemovePdfFromLibrary = {},
                    )
                }
            }
        }.use { scene ->
            settleFrames(scene)
            assertNotNull(buttonBoundsByText(scene, "Series_00"), "Expected Series_00 initially visible")

            repeat(12) {
                if (buttonBoundsByText(scene, "Series_00") == null &&
                    buttonBoundsByText(scene, "Series_20") != null
                ) return@repeat
                scene.wheelAt(550f, 400f, deltaY = 8f)
                settleFrames(scene, count = 4)
            }
            assertNull(buttonBoundsByText(scene, "Series_00"), "Expected Series_00 scrolled off-screen")
            val targetBounds = buttonBoundsByText(scene, "Series_20")
            assertNotNull(targetBounds, "Expected Series_20 visible after scrolling down")

            scene.clickAt(targetBounds.center.x, targetBounds.center.y)
            settleFrames(scene)

            val detailBack = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top < 80f &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any { isLibraryLabel(it.text) } == true
            }
            assertNotNull(detailBack, "Expected back button in ComicSeriesDetailView")

            scene.clickAt(detailBack.center.x, detailBack.center.y)
            settleFrames(scene)

            assertNotNull(
                buttonBoundsByText(scene, "Series_20"),
                "Expected Series_20 to stay visible after closing SeriesDetailView",
            )
            assertNull(
                buttonBoundsByText(scene, "Series_00"),
                "Expected Series_00 to stay off-screen after closing SeriesDetailView",
            )
        }
    }

    @Test
    fun multiLevelNestedFoldersRestoreEachLevelScrollPosition() {
        val cover = dummyCover()
        val items = buildList {
            for (c in 0 until 28) {
                val col = "Collection_${c.toString().padStart(2, '0')}"
                val ts = 1_700_000_000_000L + (40 - c) * 10_000L
                if (c == 20) {
                    for (sub in 0 until 28) {
                        val subName = "Sub_${sub.toString().padStart(2, '0')}"
                        val subTs = 1_700_000_000_000L + (40 - sub) * 10_000L
                        add(extItem("n_${sub}_a1", "$col/$subName/Alpha/T01.cbz", series = "NAlpha_$sub", issue = "1", updatedAtMillis = subTs))
                        add(extItem("n_${sub}_a2", "$col/$subName/Alpha/T02.cbz", series = "NAlpha_$sub", issue = "2", updatedAtMillis = subTs))
                        add(extItem("n_${sub}_b", "$col/$subName/Beta/T01.cbz", series = "NBeta_$sub", issue = "1", updatedAtMillis = subTs))
                    }
                } else {
                    add(extItem("r_${c}_a1", "$col/Alpha/T01.cbz", series = "Alpha_$c", issue = "1", updatedAtMillis = ts))
                    add(extItem("r_${c}_a2", "$col/Alpha/T02.cbz", series = "Alpha_$c", issue = "2", updatedAtMillis = ts))
                    add(extItem("r_${c}_b", "$col/Beta/T01.cbz", series = "Beta_$c", issue = "1", updatedAtMillis = ts))
                }
            }
        }
        val owner = backOwner()

        TestScene(width = 1100, height = 700, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                var query by remember { mutableStateOf("") }
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                    ComicLibraryScreen(
                        items = items,
                        isLoading = false,
                        searchQuery = query,
                        onSearchQueryChange = { query = it },
                        loadCover = { _, _ -> cover },
                        onOpenComic = { _, _ -> },
                        onEditMetadata = { _, _ -> },
                        onToggleRead = { _, _ -> },
                        onRemovePdfFromLibrary = {},
                    )
                }
            }
        }.use { scene ->
            settleFrames(scene)
            assertNotNull(buttonBoundsByText(scene, "Collection_00"))

            // 1. Scroll root down to Collection_20 and enter it
            val col20 = assertNotNull(
                scrollUntilTileFullyVisible(scene, "Collection_20"),
                "Expected Collection_20 fully visible after scrolling root",
            )
            assertNull(buttonBoundsByText(scene, "Collection_00"), "Expected Collection_00 scrolled off-screen")
            scene.clickAt(col20.center.x, col20.center.y)
            settleFrames(scene)

            // 2. Child starts at top (Sub_00 visible), scroll down to Sub_18 and enter it
            assertNotNull(buttonBoundsByText(scene, "Sub_00"), "Expected Sub_00 visible at top of Collection_20")
            val sub18 = assertNotNull(
                scrollUntilTileFullyVisible(scene, "Sub_18"),
                "Expected Sub_18 fully visible after scrolling Collection_20",
            )
            assertNull(buttonBoundsByText(scene, "Sub_00"), "Expected Sub_00 scrolled off-screen")
            scene.clickAt(sub18.center.x, sub18.center.y)
            settleFrames(scene)

            // 3. Go back one level to Collection_20 via breadcrumb -> Sub_18 still visible, Sub_00 off-screen
            val col20Crumb = assertNotNull(
                buttonBoundsByText(scene, "Collection_20", minTop = 55f, maxTop = 150f),
                "Expected Collection_20 breadcrumb inside Sub_18",
            )
            scene.clickAt(col20Crumb.center.x, col20Crumb.center.y)
            settleFrames(scene)
            assertNotNull(buttonBoundsByText(scene, "Sub_18"), "Expected Sub_18 restored in Collection_20")
            assertNull(buttonBoundsByText(scene, "Sub_00"), "Expected Collection_20 scroll not reset to top")

            // 4. Go back to root Bibliothèque via breadcrumb -> Collection_20 still visible, Collection_00 off-screen
            val rootCrumb = assertNotNull(rootBreadcrumbBounds(scene), "Expected root breadcrumb in Collection_20")
            scene.clickAt(rootCrumb.center.x, rootCrumb.center.y)
            settleFrames(scene)
            assertNotNull(buttonBoundsByText(scene, "Collection_20"), "Expected Collection_20 restored at root")
            assertNull(buttonBoundsByText(scene, "Collection_00"), "Expected root scroll not reset to top")
        }
    }

    @Test
    fun asyncSearchResetsToTopEvenWhenPreviousFirstItemMovesDown() {
        val cover = dummyCover()
        // > 300 items so ComicLibraryScreen takes the async derivation path
        val items = buildList {
            for (i in 0 until 160) {
                val idx = i.toString().padStart(3, '0')
                val ts = 1_700_000_000_000L + (200 - i) * 1_000L
                add(extItem("s_${idx}_1", "HeroSeries_$idx/T01.cbz", series = "HeroSeries_$idx", issue = "1", updatedAtMillis = ts))
                add(extItem("s_${idx}_2", "HeroSeries_$idx/T02.cbz", series = "HeroSeries_$idx", issue = "2", updatedAtMillis = ts))
            }
        }
        val owner = backOwner()
        var setQuery: ((String) -> Unit)? = null

        TestScene(width = 1100, height = 700, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                var query by remember { mutableStateOf("") }
                setQuery = { query = it }
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                    ComicLibraryScreen(
                        items = items,
                        isLoading = false,
                        searchQuery = query,
                        onSearchQueryChange = { query = it },
                        loadCover = { _, _ -> cover },
                        onOpenComic = { _, _ -> },
                        onEditMetadata = { _, _ -> },
                        onToggleRead = { _, _ -> },
                        onRemovePdfFromLibrary = {},
                    )
                }
            }
        }.use { scene ->
            settleFrames(scene, count = 12, sleepMs = 25L)
            assertNotNull(buttonBoundsByText(scene, "HeroSeries_000"), "Expected HeroSeries_000 at top initially")

            // 1. Search broadly matching all 160 series, then scroll down so HeroSeries_025 is visible
            setQuery?.invoke("HeroSeries")
            settleFrames(scene, count = 16, sleepMs = 25L)
            val s025 = assertNotNull(
                scrollUntilTileFullyVisible(scene, "HeroSeries_025", maxSteps = 40),
                "Expected HeroSeries_025 visible after scrolling search results",
            )
            assertTrue(s025.top >= 100f)
            assertNull(buttonBoundsByText(scene, "HeroSeries_000"), "Expected HeroSeries_000 scrolled off-screen")

            // 2. Refine search (async debounce + off-main derive) -> must land strictly at the very top (HeroSeries_000 visible!)
            setQuery?.invoke("HeroSeries_0")
            settleFrames(scene, count = 18, sleepMs = 25L)
            val topAfterRefine = assertNotNull(
                buttonBoundsByText(scene, "HeroSeries_000", maxTop = 420f),
                "Expected refined async search to reset to the very top with HeroSeries_000 visible",
            )
            assertTrue(topAfterRefine.top < 360f, "Expected HeroSeries_000 near top of viewport, got top=${topAfterRefine.top}")

            // 3. Scroll refined results down, then clear search -> root still starts cleanly
            assertNotNull(scrollUntilTileFullyVisible(scene, "HeroSeries_040", maxSteps = 40))
            assertNull(buttonBoundsByText(scene, "HeroSeries_000"))

            // 4. Re-type a search that re-includes HeroSeries_000 -> must again start at top
            setQuery?.invoke("HeroSeries_00")
            settleFrames(scene, count = 18, sleepMs = 25L)
            assertNotNull(
                buttonBoundsByText(scene, "HeroSeries_000", maxTop = 420f),
                "Expected HeroSeries_000 at top after re-typing search",
            )
        }
    }

    @Test
    fun sortAndFilterChangeResetScrollToTop() {
        val cover = dummyCover()
        val items = buildList {
            for (i in 0 until 60) {
                val idx = i.toString().padStart(2, '0')
                val ts = 1_700_000_000_000L + (100 - i) * 1_000L
                val isRead = i % 2 == 0
                add(
                    extItem("f_${idx}_1", "Series_$idx/T01.cbz", series = "Series_$idx", issue = "1", updatedAtMillis = ts)
                        .copy(progress = ComicCardProgress(pageCount = 48, seriesOverride = "Series_$idx", issueNumberOverride = "1", isRead = isRead)),
                )
                add(
                    extItem("f_${idx}_2", "Series_$idx/T02.cbz", series = "Series_$idx", issue = "2", updatedAtMillis = ts)
                        .copy(progress = ComicCardProgress(pageCount = 48, seriesOverride = "Series_$idx", issueNumberOverride = "2", isRead = isRead)),
                )
            }
        }
        val owner = backOwner()

        TestScene(width = 1100, height = 700, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                var query by remember { mutableStateOf("") }
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                    ComicLibraryScreen(
                        items = items,
                        isLoading = false,
                        searchQuery = query,
                        onSearchQueryChange = { query = it },
                        loadCover = { _, _ -> cover },
                        onOpenComic = { _, _ -> },
                        onEditMetadata = { _, _ -> },
                        onToggleRead = { _, _ -> },
                        onRemovePdfFromLibrary = {},
                    )
                }
            }
        }.use { scene ->
            settleFrames(scene)
            assertNotNull(buttonBoundsByText(scene, "Series_00"))

            // Scroll far down past Series_00
            assertNotNull(scrollUntilTileFullyVisible(scene, "Series_30", maxSteps = 40))
            assertNull(buttonBoundsByText(scene, "Series_00"), "Expected Series_00 scrolled off-screen")

            // Click the "Unread" / "Non lus" filter chip -> must reset to top showing first unread (Series_01)
            val unreadChip = assertNotNull(
                scene.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                        node.boundsInRoot.top < 180f &&
                        node.config.getOrNull(SemanticsProperties.Text)?.any {
                            it.text.startsWith("Unread", ignoreCase = true) || it.text.startsWith("Non lus", ignoreCase = true)
                        } == true
                },
                "Expected Unread/Non lus filter chip",
            )
            scene.clickAt(unreadChip.center.x, unreadChip.center.y)
            settleFrames(scene)
            val firstUnread = assertNotNull(
                buttonBoundsByText(scene, "Series_01", maxTop = 420f),
                "Expected Series_01 visible at top after switching filter",
            )
            assertTrue(firstUnread.top < 360f, "Expected Series_01 near top after filter change, got top=${firstUnread.top}")
        }
    }

    @Test
    fun seriesDetailShowsMissingTomePlaceholderWhenIssueNumberHasLeadingGap() {
        val cover = dummyCover()
        val items = listOf(
            extItem("j2", "Janice/Janice T02.cbz", series = "Janice", issue = "2"),
            extItem("j3", "Janice/Janice T03.cbz", series = "Janice", issue = "3"),
            extItem("j4", "Janice/Janice T04.cbz", series = "Janice", issue = "4"),
        )
        val owner = backOwner()

        TestScene(width = 1100, height = 760, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                var query by remember { mutableStateOf("") }
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                    ComicLibraryScreen(
                        items = items,
                        isLoading = false,
                        searchQuery = query,
                        onSearchQueryChange = { query = it },
                        loadCover = { _, _ -> cover },
                        onOpenComic = { _, _ -> },
                        onEditMetadata = { _, _ -> },
                        onToggleRead = { _, _ -> },
                        onRemovePdfFromLibrary = {},
                    )
                }
            }
        }.use { scene ->
            settleFrames(scene)
            val seriesBounds = assertNotNull(buttonBoundsByText(scene, "Janice"))
            scene.clickAt(seriesBounds.center.x, seriesBounds.center.y)
            settleFrames(scene)

            val hasHash1 = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "#1" } == true
            }
            val hasMissingBadge = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any {
                    it.text.contains("missing", ignoreCase = true) ||
                        it.text.contains("manquant", ignoreCase = true)
                } == true
            }
            assertNotNull(hasHash1, "Expected #1 missing tome placeholder in Series Detail")
            assertNotNull(hasMissingBadge, "Expected missing badge text in Series Detail")
        }
    }
}
