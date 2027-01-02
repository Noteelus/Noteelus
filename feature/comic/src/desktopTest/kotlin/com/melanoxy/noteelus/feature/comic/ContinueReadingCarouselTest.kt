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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ContinueReadingCarouselTest {

    private fun dummyCover(): ComicPageImage {
        val img = BufferedImage(48, 68, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.color = Color(80, 100, 140)
            g.fillRect(0, 0, 48, 68)
        } finally {
            g.dispose()
        }
        val raw = ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
        return requireNotNull(decodeComicImageBitmap(raw))
    }

    private fun readingItem(
        key: String,
        title: String,
        series: String? = null,
        issue: String? = null,
        currentPage: Int = 3,
        pageCount: Int = 56,
        lastReadAt: Long = 1_700_000_000_000L,
    ): ComicLibraryItem = ComicLibraryItem(
        storedName = key,
        path = "/root/${series ?: "Single"}/$title.cbz",
        fileName = "$title.cbz",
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
            currentPage = currentPage,
            pageCount = pageCount,
            seriesOverride = series,
            issueNumberOverride = issue,
        ),
        lastReadAt = lastReadAt,
        updatedAtMillis = lastReadAt,
        isExternal = true,
        externalSourceId = "src_1",
        externalRelativePath = "${series ?: "Single"}/$title.cbz",
    )

    private fun backOwner() = object : NavigationEventDispatcherOwner {
        override val navigationEventDispatcher = NavigationEventDispatcher()
    }

    private fun settleFrames(scene: TestScene, count: Int = 8) {
        repeat(count) {
            scene.clockMillis += 16L
            scene.renderFrame()
        }
    }

    private fun buttonBoundsByAnyText(scene: TestScene, vararg labels: String) =
        scene.boundsOf { node ->
            node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                node.config.getOrNull(SemanticsProperties.Text)?.any { t ->
                    labels.any { label -> t.text == label }
                } == true
        }

    private fun boundsByAnyText(scene: TestScene, vararg labels: String) =
        scene.boundsOf { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { t ->
                labels.any { label -> t.text == label }
            } == true
        }

    private fun buttonBoundsByAnyContentDescription(scene: TestScene, vararg labels: String) =
        scene.boundsOf { node ->
            node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { desc ->
                    labels.any { label -> desc == label }
                } == true
        }

    @Test
    fun heroCardShowsDetailsCtaAndOverflowMenuInsteadOfInlinePutAwayAndRead() {
        val cover = dummyCover()
        val item1 = readingItem("nains_16", "Nains T16 Tala De La Forge", series = "Nains", issue = "16")
        val item2 = readingItem("nains_17", "Nains T17", series = "Nains", issue = "17", currentPage = 0, lastReadAt = 0L)
        val entry = ComicContinueEntry(
            id = "item:nains_16",
            item = item1,
            kind = ComicContinueKind.READING,
            seriesTitle = "Nains",
            tomeBadge = "T16",
            seriesReadCount = 0,
            seriesTotalCount = 2,
            lastReadAt = item1.lastReadAt,
            playlist = listOf(item1, item2),
            ignoreKey = "series:nains",
        )

        var opened = 0
        var detailsOpened = 0

        TestScene(width = 900, height = 420, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Dark) {
                ContinueReadingCarousel(
                    entries = listOf(entry),
                    undoBanner = null,
                    isCompact = false,
                    loadCover = { _, _ -> cover },
                    onOpen = { opened++ },
                    onOpenDetails = { detailsOpened++ },
                    onMarkRead = {},
                    onDismiss = {},
                    onIgnore = {},
                    onUndo = {},
                )
            }
        }.use { scene ->
            settleFrames(scene)

            assertNotNull(buttonBoundsByAnyText(scene, "Resume", "Reprendre"), "Expected primary Resume/Reprendre CTA")
            val detailsBounds = buttonBoundsByAnyContentDescription(scene, "Details", "Fiche")
            assertNotNull(detailsBounds, "Expected secondary Details/Fiche CTA")
            assertNull(boundsByAnyText(scene, "Details", "Fiche"), "Details/Fiche button should be icon-only without visible text")
            assertNotNull(
                buttonBoundsByAnyContentDescription(scene, "More options", "Plus d'options"),
                "Expected top-right overflow menu button",
            )
            assertNull(buttonBoundsByAnyText(scene, "Put away", "Écarter"), "Inline Put away/Écarter should be removed")
            assertNull(buttonBoundsByAnyText(scene, "Read", "Lu"), "Inline Read/Lu button should be removed")

            scene.clickAt(detailsBounds.center.x, detailsBounds.center.y)
            settleFrames(scene)
            assertEquals(1, detailsOpened, "Clicking Details/Fiche should invoke onOpenDetails")
            assertEquals(0, opened, "Clicking Details/Fiche should not invoke onOpen")
        }
    }

    @Test
    fun overflowMenuExposesMarkReadPutBackAndIgnoreForSeriesAndStandalone() {
        val cover = dummyCover()
        val seriesT1 = readingItem("nains_1", "Nains T1", series = "Nains", issue = "1")
        val seriesT2 = readingItem("nains_2", "Nains T2", series = "Nains", issue = "2", currentPage = 0, lastReadAt = 0L)
        val seriesEntry = ComicContinueEntry(
            id = "item:nains_1",
            item = seriesT1,
            kind = ComicContinueKind.READING,
            seriesTitle = "Nains",
            tomeBadge = "T1",
            seriesReadCount = 0,
            seriesTotalCount = 2,
            lastReadAt = seriesT1.lastReadAt,
            playlist = listOf(seriesT1, seriesT2),
            ignoreKey = "series:nains",
        )

        var markedRead = 0
        var dismissed = 0
        var ignored = 0

        TestScene(width = 900, height = 500, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Dark) {
                ContinueReadingCarousel(
                    entries = listOf(seriesEntry),
                    undoBanner = null,
                    isCompact = false,
                    loadCover = { _, _ -> cover },
                    onOpen = {},
                    onOpenDetails = {},
                    onMarkRead = { markedRead++ },
                    onDismiss = { dismissed++ },
                    onIgnore = { ignored++ },
                    onUndo = {},
                )
            }
        }.use { scene ->
            settleFrames(scene)

            // Mark as read
            var moreBounds = assertNotNull(buttonBoundsByAnyContentDescription(scene, "More options", "Plus d'options"))
            scene.clickAt(moreBounds.center.x, moreBounds.center.y)
            settleFrames(scene)
            val markReadBounds = assertNotNull(boundsByAnyText(scene, "Mark as read", "Marquer lu"))
            assertNotNull(boundsByAnyText(scene, "Put back for now", "Reposer pour l'instant"))
            assertNotNull(boundsByAnyText(scene, "Ignore this series", "Ignorer cette série"))
            scene.clickAt(markReadBounds.center.x, markReadBounds.center.y)
            settleFrames(scene)
            assertEquals(1, markedRead)

            // Put back for now
            moreBounds = assertNotNull(buttonBoundsByAnyContentDescription(scene, "More options", "Plus d'options"))
            scene.clickAt(moreBounds.center.x, moreBounds.center.y)
            settleFrames(scene)
            val putBackBounds = assertNotNull(boundsByAnyText(scene, "Put back for now", "Reposer pour l'instant"))
            scene.clickAt(putBackBounds.center.x, putBackBounds.center.y)
            settleFrames(scene)
            assertEquals(1, dismissed)

            // Ignore series
            moreBounds = assertNotNull(buttonBoundsByAnyContentDescription(scene, "More options", "Plus d'options"))
            scene.clickAt(moreBounds.center.x, moreBounds.center.y)
            settleFrames(scene)
            val ignoreBounds = assertNotNull(boundsByAnyText(scene, "Ignore this series", "Ignorer cette série"))
            scene.clickAt(ignoreBounds.center.x, ignoreBounds.center.y)
            settleFrames(scene)
            assertEquals(1, ignored)
        }

        // Standalone comic should show "Ignore this comic" / "Ignorer cette BD"
        val standalone = readingItem("oneshot_1", "Blacksad One Shot", series = null)
        val standaloneEntry = ComicContinueEntry(
            id = "item:oneshot_1",
            item = standalone,
            kind = ComicContinueKind.READING,
            seriesTitle = null,
            tomeBadge = null,
            seriesReadCount = 0,
            seriesTotalCount = 1,
            lastReadAt = standalone.lastReadAt,
            playlist = listOf(standalone),
            ignoreKey = "item:oneshot_1",
        )
        var standaloneIgnored = 0
        TestScene(width = 900, height = 500, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                ContinueReadingCarousel(
                    entries = listOf(standaloneEntry),
                    undoBanner = null,
                    isCompact = false,
                    loadCover = { _, _ -> cover },
                    onOpen = {},
                    onOpenDetails = {},
                    onMarkRead = {},
                    onDismiss = {},
                    onIgnore = { standaloneIgnored++ },
                    onUndo = {},
                )
            }
        }.use { scene ->
            settleFrames(scene)
            val moreBounds = assertNotNull(buttonBoundsByAnyContentDescription(scene, "More options", "Plus d'options"))
            scene.clickAt(moreBounds.center.x, moreBounds.center.y)
            settleFrames(scene)
            val ignoreBounds = assertNotNull(boundsByAnyText(scene, "Ignore this comic", "Ignorer cette BD"))
            scene.clickAt(ignoreBounds.center.x, ignoreBounds.center.y)
            settleFrames(scene)
            assertEquals(1, standaloneIgnored)
        }
    }

    @Test
    fun clickingDetailsOnHeroCardOpensSeriesAndStandaloneDetailViewWithoutLaunchingReader() {
        val cover = dummyCover()
        val seriesT1 = readingItem("nains_1", "Nains T1", series = "Nains", issue = "1", lastReadAt = 2_000L)
        val seriesT2 = readingItem("nains_2", "Nains T2", series = "Nains", issue = "2", currentPage = 0, lastReadAt = 0L)
        val owner = backOwner()
        var openedInReader = 0

        // Multi-volume series
        TestScene(width = 1100, height = 760, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Dark) {
                var query by remember { mutableStateOf("") }
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                    ComicLibraryScreen(
                        items = listOf(seriesT1, seriesT2),
                        isLoading = false,
                        searchQuery = query,
                        onSearchQueryChange = { query = it },
                        loadCover = { _, _ -> cover },
                        onOpenComic = { _, _ -> openedInReader++ },
                        onEditMetadata = { _, _ -> },
                        onToggleRead = { _, _ -> },
                        onRemovePdfFromLibrary = {},
                    )
                }
            }
        }.use { scene ->
            settleFrames(scene)
            val detailsBounds = assertNotNull(
                buttonBoundsByAnyContentDescription(scene, "Details", "Fiche"),
                "Expected Details/Fiche CTA on hero card",
            )
            scene.clickAt(detailsBounds.center.x, detailsBounds.center.y)
            settleFrames(scene)
            assertEquals(0, openedInReader, "Opening series details must not launch the reader")
            assertNull(
                buttonBoundsByAnyContentDescription(scene, "Details", "Fiche"),
                "Expected carousel to be replaced by series detail view",
            )
            assertTrue(
                boundsByAnyText(scene, "Volume 2", "Tome 2", "T2", "Nains T2") != null,
                "Expected series detail view to display sibling volume 2",
            )
        }

        // Standalone album
        val standalone = readingItem("oneshot_9", "Le Grand Silence", series = null, lastReadAt = 3_000L)
        var standaloneOpened = 0
        TestScene(width = 1100, height = 760, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Dark) {
                var query by remember { mutableStateOf("") }
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                    ComicLibraryScreen(
                        items = listOf(standalone),
                        isLoading = false,
                        searchQuery = query,
                        onSearchQueryChange = { query = it },
                        loadCover = { _, _ -> cover },
                        onOpenComic = { _, _ -> standaloneOpened++ },
                        onEditMetadata = { _, _ -> },
                        onToggleRead = { _, _ -> },
                        onRemovePdfFromLibrary = {},
                    )
                }
            }
        }.use { scene ->
            settleFrames(scene)
            val detailsBounds = assertNotNull(
                buttonBoundsByAnyContentDescription(scene, "Details", "Fiche"),
                "Expected Details/Fiche CTA on standalone hero card",
            )
            scene.clickAt(detailsBounds.center.x, detailsBounds.center.y)
            settleFrames(scene)
            assertEquals(0, standaloneOpened, "Opening standalone details must not launch the reader")
            assertNull(
                buttonBoundsByAnyContentDescription(scene, "Details", "Fiche"),
                "Expected carousel to be replaced by detail view",
            )
            assertNotNull(
                boundsByAnyText(scene, "Le Grand Silence"),
                "Expected standalone detail view to display comic title",
            )
        }
    }
}
