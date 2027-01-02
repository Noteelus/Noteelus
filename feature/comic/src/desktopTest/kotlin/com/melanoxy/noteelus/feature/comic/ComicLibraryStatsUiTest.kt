package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.testing.core.TestScene
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ComicLibraryStatsUiTest {

    @Test
    fun switchingToStatsTabRendersOverviewAndOpensGenreDrillDown() {
        val navOwner = object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher()
        }
        val items = listOf(
            ComicLibraryItem(
                storedName = "b1",
                path = "/b1.cbz",
                fileName = "Blacksad 1.cbz",
                displayCaption = "Blacksad 1",
                format = ComicFormat.CBZ,
                sizeBytes = 15L * 1024L * 1024L,
                isOnlineOnly = false,
                isSealed = false,
                sealedContainerUuid = null,
                originLabel = "BD",
                noteTitleForGrouping = null,
                coverPosterPath = null,
                progress = ComicCardProgress(currentPage = 10, pageCount = 48, isRead = true, isFavorite = true),
                comicInfo = ComicBookMetadata(
                    title = "Blacksad 1",
                    series = "Blacksad",
                    number = "1",
                    writer = "Canales",
                    genre = "Polar",
                    year = 2000,
                ),
            ),
            ComicLibraryItem(
                storedName = "s1",
                path = "/s1.cbz",
                fileName = "Sillage 1.cbz",
                displayCaption = "Sillage 1",
                format = ComicFormat.CBZ,
                sizeBytes = 18L * 1024L * 1024L,
                isOnlineOnly = false,
                isSealed = false,
                sealedContainerUuid = null,
                originLabel = "BD",
                noteTitleForGrouping = null,
                coverPosterPath = null,
                progress = ComicCardProgress(currentPage = 0, pageCount = 46, isRead = false),
                comicInfo = ComicBookMetadata(
                    title = "Sillage 1",
                    series = "Sillage",
                    number = "1",
                    writer = "Morvan",
                    genre = "SF",
                    year = 1998,
                ),
            ),
            ComicLibraryItem(
                storedName = "m1",
                path = "/m1.cbz",
                fileName = "Murena 1.cbz",
                displayCaption = "Murena 1",
                format = ComicFormat.CBZ,
                sizeBytes = 16L * 1024L * 1024L,
                isOnlineOnly = false,
                isSealed = false,
                sealedContainerUuid = null,
                originLabel = "BD",
                noteTitleForGrouping = null,
                coverPosterPath = null,
                progress = ComicCardProgress(currentPage = 0, pageCount = 48, isRead = false),
                comicInfo = ComicBookMetadata(
                    title = "Murena 1",
                    series = "Murena",
                    number = "1",
                    writer = "Dufaux",
                    genre = "Histoire",
                    year = 1997,
                    summary = "Dans la Rome de Néron.",
                ),
            ),
            ComicLibraryItem(
                storedName = "t1",
                path = "/t1.cbz",
                fileName = "Thorgal 1.cbz",
                displayCaption = "Thorgal 1",
                format = ComicFormat.CBZ,
                sizeBytes = 14L * 1024L * 1024L,
                isOnlineOnly = false,
                isSealed = false,
                sealedContainerUuid = null,
                originLabel = "BD",
                noteTitleForGrouping = null,
                coverPosterPath = null,
                progress = ComicCardProgress(currentPage = 0, pageCount = 48, isRead = false),
                comicInfo = ComicBookMetadata(
                    title = "Thorgal 1",
                    series = "Thorgal",
                    number = "1",
                    writer = "Van Hamme",
                    genre = "Fantasy",
                    year = 1980,
                ),
            ),
        )

        TestScene(width = 1100, height = 780) {
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides navOwner) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Box(Modifier.fillMaxSize()) {
                        ComicLibraryScreen(
                            items = items,
                            searchQuery = "",
                            onSearchQueryChange = {},
                            loadCover = { _, _ -> null },
                            onOpenComic = { _, _ -> },
                            onEditMetadata = { _, _ -> },
                            onToggleRead = { _, _ -> },
                            onRemovePdfFromLibrary = {},
                        )
                    }
                }
            }
        }.use { scene ->
            repeat(4) { scene.clockMillis += 16L; scene.renderFrame() }

            val statsTab = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top < 70f &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.equals("Stats", ignoreCase = true) || it.text.contains("Stat", ignoreCase = true)
                    } == true
            }
            assertNotNull(statsTab, "Expected Stats segment tab in library header")
            scene.clickAt(statsTab.center.x, statsTab.center.y)
            repeat(6) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }

            val png = scene.pngAtTheClock()
            assertTrue(png.isNotEmpty(), "Expected non-empty Stats overview render")

            // Verify random 3-BD discovery carousel renders with Next + Shuffle controls
            val randomTitle = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any {
                    it.text.equals("Random picks", ignoreCase = true) || it.text.equals("Au hasard", ignoreCase = true)
                } == true
            }
            assertNotNull(randomTitle, "Expected Random picks / Au hasard carousel heading in Stats view")

            val nextBtn = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.config.getOrNull(SemanticsProperties.ContentDescription)?.any {
                        it.equals("Next", ignoreCase = true) || it.equals("Suivant", ignoreCase = true)
                    } == true
            }
            assertNotNull(nextBtn, "Expected Next arrow button on random picks carousel")
            scene.clickAt(nextBtn.center.x, nextBtn.center.y)
            repeat(6) { scene.clockMillis += 16L; scene.renderFrame() }

            val shuffleBtn = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.contains("Surprise", ignoreCase = true) || it.text.contains("Surprends", ignoreCase = true)
                    } == true
            }
            assertNotNull(shuffleBtn, "Expected Surprise me / Surprends-moi button on random picks carousel")
            scene.clickAt(shuffleBtn.center.x, shuffleBtn.center.y)
            repeat(6) { scene.clockMillis += 16L; scene.renderFrame() }

            // Click Polar / Crime & Noir genre row to open drill-down
            val genreRow = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.contains("Crime", ignoreCase = true) || it.text.contains("Polar", ignoreCase = true)
                    } == true
            }
            assertNotNull(genreRow, "Expected Polar/Crime genre row in Stats view")
            scene.clickAt(genreRow.center.x, genreRow.center.y)
            repeat(6) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }

            val backBtn = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top > 60f &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.equals("Stats", ignoreCase = true) || it.text.contains("Stat", ignoreCase = true)
                    } == true
            }
            assertNotNull(backBtn, "Expected back button to Stats in drill-down")
            scene.clickAt(backBtn.center.x, backBtn.center.y)
            repeat(6) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }
        }
    }
}
