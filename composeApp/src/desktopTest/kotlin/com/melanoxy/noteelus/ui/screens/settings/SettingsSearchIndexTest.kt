package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.semantic.DesktopSettingsSemanticIndex
import com.melanoxy.noteelus.data.semantic.SEMANTIC_DEFAULT_DIMS
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.accentColorOf
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Image
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsSearchIndexTest {

    private fun sampleEntries(): List<SettingsSearchEntry> = listOf(
        SettingsSearchEntry("gen_reopen", SettingsSection.GENERAL, "Rouvrir la dernière note", "", "Général", "startup launch ouverture dernière note"),
        SettingsSearchEntry("gen_startup", SettingsSection.GENERAL, "Lancer au démarrage", "", "Général", "autostart login tray démarrage automatique"),
        SettingsSearchEntry("gen_renderer", SettingsSection.GENERAL, "Moteur de rendu", "", "Général", "direct3d opengl windows", isAvailable = false),
        SettingsSearchEntry("google_drive", SettingsSection.GOOGLE, "Google Drive & Agenda", "", "Google Drive & Agenda", "cloud sync account connexion compte synchronisation"),
        SettingsSearchEntry("lock_password", SettingsSection.LOCK, "Mot de passe et biométrie", "", "Verrouillage", "pin touchid biométrie empreinte verrouillage"),
        SettingsSearchEntry("mcp_enable", SettingsSection.MCP, "Connecteur IA (MCP)", "", "Connecteur IA (MCP)", "claude desktop cursor antigravity codex serveur ai"),
        SettingsSearchEntry("sem_enable", SettingsSection.SEMANTIC, "Recherche sémantique", "", "Recherche sémantique", "embedding gemma onnx carte notes map vecteurs"),
        SettingsSearchEntry("sem_drive_sync", SettingsSection.SEMANTIC, "Synchroniser l'index via Google Drive", "", "Recherche sémantique", "phone mobile vector index sync google drive"),
        SettingsSearchEntry("app_dark_bg", SettingsSection.APPEARANCE, "Fond du thème sombre", "", "Apparence", "graphite ink moka sombre theme dark"),
        SettingsSearchEntry("app_accent", SettingsSection.APPEARANCE, "Couleur d'accentuation", "", "Apparence", "coral blue green violet gold accent"),
        SettingsSearchEntry("data_trash", SettingsSection.NOTES_AND_DATA, "Corbeille · Vider automatiquement", "", "Notes et données", "trash bin supprimer restaurer corbeille", autoExpandTrash = true),
        SettingsSearchEntry("short_all", SettingsSection.SHORTCUTS, "Raccourcis clavier", "", "Raccourcis", "hotkeys cmd ctrl shift raccourcis clavier"),
    )

    @Test
    fun precomputedIndexHandlesSynonymsTyposAvailabilityAndTrashFlag() {
        val index = PrecomputedSettingsIndex(sampleEntries())

        val darkHits = index.search("sombre")
        assertTrue(darkHits.isNotEmpty())
        assertEquals(SettingsSection.APPEARANCE, darkHits.first().entry.section)

        val claudeHits = index.search("claude")
        assertEquals(SettingsSection.MCP, claudeHits.firstOrNull()?.entry?.section)

        val startupHits = index.search("demarrage")
        assertEquals(SettingsSection.GENERAL, startupHits.firstOrNull()?.entry?.section)

        val typoHits = index.search("racourci")
        assertEquals(SettingsSection.SHORTCUTS, typoHits.firstOrNull()?.entry?.section)

        val trashHits = index.search("corbeille")
        assertEquals(SettingsSection.NOTES_AND_DATA, trashHits.firstOrNull()?.entry?.section)
        assertTrue(trashHits.first().entry.autoExpandTrash)

        val lockHits = index.search("biometrie")
        assertEquals(SettingsSection.LOCK, lockHits.firstOrNull()?.entry?.section)

        val gemmaHits = index.search("gemma")
        assertEquals(SettingsSection.SEMANTIC, gemmaHits.firstOrNull()?.entry?.section)

        // Unavailable entries (isAvailable = false) are excluded from the precomputed index
        assertFalse(index.search("direct3d").any { it.entry.id == "gen_renderer" })
    }

    @Test
    fun hybridSearchPromotesSemanticMatchesAndFlagsBadge() {
        val index = PrecomputedSettingsIndex(sampleEntries())
        val semanticScores = mapOf("lock_password" to 0.78f)
        val hits = index.search("proteger notes empreinte", semanticScores = semanticScores)
        val lockHit = hits.firstOrNull { it.entry.id == "lock_password" }
        assertTrue(lockHit != null, "Expected semantic hit for paraphrased lock query")
        assertTrue(lockHit.isSemanticMatch)
    }

    @Test
    fun diskSemanticCachePersistsAndInvalidatesOnFingerprintChange() = runBlocking {
        val tempDir = Files.createTempDirectory("settings-sem-cache").toFile()
        try {
            val cacheFile = File(tempDir, "settings-index.bin")
            val docs = listOf(
                "app_dark_bg" to "Appearance dark background",
                "lock_password" to "Lock biometric touch id",
            )
            var embedDocCount = 0
            fun basisVec(index: Int): FloatArray = FloatArray(SEMANTIC_DEFAULT_DIMS) { i ->
                if (i == index) 1f else 0f
            }

            val writer = DesktopSettingsSemanticIndex(
                cacheFile = cacheFile,
                embedDocument = { text ->
                    embedDocCount++
                    if (text.contains("Lock")) basisVec(1) else basisVec(0)
                },
                embedQuery = { basisVec(1) },
            )
            writer.ensurePrepared("v1", "fp-a", docs)
            assertEquals(2, embedDocCount)
            assertTrue(cacheFile.isFile)

            // Cold reader with identical (version, fingerprint) must load from disk without calling embedDocument
            var readerEmbedCount = 0
            val coldReader = DesktopSettingsSemanticIndex(
                cacheFile = cacheFile,
                embedDocument = {
                    readerEmbedCount++
                    basisVec(0)
                },
                embedQuery = { basisVec(1) },
            )
            val scores = coldReader.search("empreinte", "v1", "fp-a", docs)
            assertEquals(0, readerEmbedCount, "Cold reader must use disk cache")
            assertTrue((scores["lock_password"] ?: 0f) > 0.9f)

            // Changed fingerprint triggers clean re-embed
            coldReader.ensurePrepared("v1", "fp-b", docs)
            assertEquals(2, readerEmbedCount)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun renderSettingsSearchLightAndDarkPreviews() {
        val outPath = System.getProperty("noteelus.previewOutDir")?.takeIf { it.isNotBlank() }
            ?: System.getenv("NOTEELUS_PREVIEW_OUT_DIR")?.takeIf { it.isNotBlank() }
        val outDir = outPath?.let(::File)
        outDir?.mkdirs()

        renderSettingsSearchVariant("settings-search-preview-light.png", ThemeMode.Light, outDir)
        renderSettingsSearchVariant("settings-search-preview-dark.png", ThemeMode.Dark, outDir)
    }

    private fun renderSettingsSearchVariant(fileName: String, themeMode: ThemeMode, outDir: File?) {
        val index = PrecomputedSettingsIndex(sampleEntries())
        val darkHits = index.search("sombre").take(4)
        val driveHits = index.search("drive", semanticScores = mapOf("google_drive" to 0.72f)).take(4)

        TestScene(width = 1600, height = 1360, density = 2f) {
            NoteeTheme(themeMode = themeMode, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Notee.colors.windowBg)
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    // Left column: query "sombre" auto-opening Apparence & highlighting match
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Notee.colors.cardBg)
                            .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PreviewHeader("Réglages")
                        SettingsSearchBar(
                            query = "sombre",
                            onQueryChange = {},
                            focusRequester = FocusRequester(),
                            onSubmit = {},
                            inSidePanel = true,
                        )
                        SettingsSearchQuickMatchesCard(
                            results = darkHits,
                            semanticBadgeLabel = "Sémantique",
                            inSidePanel = true,
                            onSelect = {},
                        )
                        SettingsGroupCard(label = "Interface & Édition", inSidePanel = true) {
                            CollapsibleSettingsSection(
                                title = "Apparence",
                                subtitle = "Sombre · Corail",
                                icon = SettingsSectionIcons.Appearance,
                                expanded = true,
                                highlighted = true,
                                showDivider = false,
                                onToggle = {},
                            ) {
                                SettingsCard(
                                    {
                                        SettingsRow(label = "Thème", below = {
                                            SettingsSegmented(
                                                options = listOf("Système", "Clair", "Sombre"),
                                                selectedIndex = 2,
                                                onSelect = {},
                                            )
                                        })
                                    },
                                    {
                                        SettingsRow(label = "Fond du thème sombre", below = {
                                            SettingsSegmented(
                                                options = listOf("Graphite", "Encre", "Moka"),
                                                dots = DarkBackground.entries.map { darkNoteeColors(it).windowBg },
                                                selectedIndex = 0,
                                                onSelect = {},
                                            )
                                        })
                                    },
                                    {
                                        SettingsRow(label = "Couleur d'accentuation", trailing = {
                                            SettingsAccentDots(
                                                swatches = listOf(
                                                    accentColorOf(AccentColor.Coral) to "Corail",
                                                    accentColorOf(AccentColor.Blue) to "Bleu",
                                                    accentColorOf(AccentColor.Green) to "Vert",
                                                    accentColorOf(AccentColor.Violet) to "Violet",
                                                    accentColorOf(AccentColor.Gold) to "Or",
                                                ),
                                                selectedIndex = 0,
                                                onSelect = {},
                                            )
                                        })
                                    },
                                )
                            }
                        }
                    }

                    // Right column: query "drive" showing cross-section Quick-Jump & Semantic badge
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Notee.colors.cardBg)
                            .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PreviewHeader("Réglages")
                        SettingsSearchBar(
                            query = "drive",
                            onQueryChange = {},
                            focusRequester = FocusRequester(),
                            onSubmit = {},
                            inSidePanel = true,
                        )
                        SettingsSearchQuickMatchesCard(
                            results = driveHits,
                            semanticBadgeLabel = "Sémantique",
                            inSidePanel = true,
                            onSelect = {},
                        )
                        SettingsGroupCard(label = "Sécurité & Outils", inSidePanel = true) {
                            CollapsibleSettingsSection(
                                title = "Recherche sémantique",
                                subtitle = "Actif · 42 vecteurs",
                                icon = SettingsSectionIcons.Semantic,
                                expanded = true,
                                highlighted = true,
                                badgeDotColor = Color(0xFF2E9E5B),
                                showDivider = false,
                                onToggle = {},
                            ) {
                                SettingsCard({
                                    SettingsSwitchRow(
                                        label = "Synchroniser l'index via Google Drive",
                                        description = "Partagez des vecteurs compacts avec votre téléphone.",
                                        checked = true,
                                        onCheckedChange = {},
                                    )
                                })
                            }
                        }
                        SettingsGroupCard(label = "Général & Synchronisation", inSidePanel = true) {
                            CollapsibleSettingsSection(
                                title = "Google Drive & Agenda",
                                subtitle = "alex.martin@gmail.com",
                                icon = SettingsSectionIcons.GoogleSync,
                                expanded = false,
                                badgeDotColor = Color(0xFF2E9E5B),
                                showDivider = false,
                                onToggle = {},
                            ) {}
                        }
                    }
                }
            }
        }.use { scene ->
            scene.renderFrame()
            val bytes = scene.pngAtTheClock()
            assertTrue(bytes.isNotEmpty())
            val img = Image.makeFromEncoded(bytes)
            assertTrue(img.width == 1600 && img.height == 1360)
            if (outDir != null) {
                File(outDir, fileName).writeBytes(bytes)
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun PreviewHeader(title: String) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = NoteeStyle().copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
            )
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                Icon(NoteeIconPack.X, contentDescription = null, tint = Notee.colors.icon, modifier = Modifier.size(16.dp))
            }
        }
    }
}
