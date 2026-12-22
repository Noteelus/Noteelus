package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.notee.NoteeWebClipMeta
import com.melanoxy.noteelus.notee.NoteeWebClipMode
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWebClip.NoteeWebClipCard
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWebClip.NoteeWebClipUiState
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NoteeWebClipCardTest {

    private fun TestScene.settle() {
        repeat(4) {
            clockMillis += 500
            renderFrame()
        }
    }

    @Test
    fun bookmarkCardRendersCompactBrowserChromeAndTriggersRefresh() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            var refreshed = 0
            val uiState = NoteeWebClipUiState(
                meta = NoteeWebClipMeta(
                    title = "Noteelus User Guide",
                    url = "https://noteelus.github.io/guide/",
                    mode = NoteeWebClipMode.BOOKMARK,
                    domain = "noteelus.github.io",
                    excerpt = "A local notebook for your trips and notes.",
                    updatedIso = "2026-12-20T12:40",
                ),
                canRefresh = true,
                onRefresh = { refreshed += 1 },
            )

            TestScene(width = 760, height = 420, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg).padding(16.dp)) {
                        NoteeWebClipCard(uiState = uiState) {
                            Text("Aperçu de la page")
                        }
                    }
                }
            }.use { scene ->
                scene.settle()

                val refreshBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "webclip_refresh_button" },
                )
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "webclip_omnibox" },
                )
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "webclip_open_button" },
                )

                val allTexts = scene.texts.map { it.first }
                assertTrue(allTexts.any { it.contains("noteelus.github.io") && it.contains("Noteelus User Guide") }, "Omnibox text missing in $allTexts")
                assertTrue(allTexts.contains("Signet"), "Mode chip missing in $allTexts")
                assertTrue(allTexts.contains("A local notebook for your trips and notes."), "Excerpt missing in $allTexts")
                assertTrue(allTexts.contains("Mis à jour 2026-12-20 12:40"), "Updated timestamp missing in $allTexts")
                assertTrue(allTexts.contains("noteelus.github.io/guide"), "Display path missing in $allTexts")

                scene.clickAt(refreshBtn.center.x, refreshBtn.center.y)
                scene.settle()
                assertEquals(1, refreshed)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun articleModeHidesExcerptAndShowsRefreshError() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val uiState = NoteeWebClipUiState(
                meta = NoteeWebClipMeta(
                    title = "Local-First Software",
                    url = "https://inkandswitch.com/local-first/",
                    mode = NoteeWebClipMode.ARTICLE,
                    domain = "inkandswitch.com",
                    excerpt = "Should be hidden in article mode",
                    updatedIso = "2026-12-20T12:40",
                ),
                isRefreshing = false,
                refreshError = "Hors ligne",
            )

            TestScene(width = 760, height = 420, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Dark) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg).padding(16.dp)) {
                        NoteeWebClipCard(uiState = uiState) {
                            Text("Contenu complet de l'article")
                        }
                    }
                }
            }.use { scene ->
                scene.settle()

                val allTexts = scene.texts.map { it.first }
                assertTrue(allTexts.contains("Article"), "Article mode chip missing in $allTexts")
                assertFalse(allTexts.any { it.contains("Should be hidden in article mode") }, "Excerpt should be hidden in article mode: $allTexts")
                assertTrue(allTexts.contains("Hors ligne"), "Refresh error missing in $allTexts")
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun autoResyncToggleRendersTriggersCallbackAndFormatsUtcTimestamp() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            var toggled = 0
            val uiState = NoteeWebClipUiState(
                meta = NoteeWebClipMeta(
                    title = "Noteelus Guide",
                    url = "https://noteelus.github.io/guide/",
                    mode = NoteeWebClipMode.BOOKMARK,
                    domain = "noteelus.github.io",
                    updatedIso = "2026-12-20T12:40:00Z",
                ),
                canRefresh = true,
                isAutoResyncEnabled = true,
                onRefresh = {},
                onToggleAutoResync = { toggled += 1 },
            )

            TestScene(width = 760, height = 420, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg).padding(16.dp)) {
                        NoteeWebClipCard(uiState = uiState) {
                            Text("Preview")
                        }
                    }
                }
            }.use { scene ->
                scene.settle()

                val autoBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "webclip_auto_resync_button" },
                )
                val allTexts = scene.texts.map { it.first }
                assertTrue(allTexts.contains("Auto"), "Auto toggle missing in $allTexts")
                assertTrue(allTexts.any { it.startsWith("Updated 2026-12-") }, "Local formatted timestamp missing in $allTexts")

                scene.clickAt(autoBtn.center.x, autoBtn.center.y)
                scene.settle()
                assertEquals(1, toggled)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }
}
