@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.melanoxy.noteelus

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.FakeDriveAuth
import com.melanoxy.noteelus.data.keychain.KeychainCustomField
import com.melanoxy.noteelus.data.keychain.KeychainEntry
import com.melanoxy.noteelus.data.keychain.KeychainEntryKind
import com.melanoxy.noteelus.data.keychain.KeychainRepository
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppLanguage
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.LayoutMode
import com.melanoxy.noteelus.data.local.domain.model.NoteIcon
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.vault.KeychainCreation
import com.melanoxy.noteelus.data.vault.KeychainPreparation
import com.melanoxy.noteelus.notee.NoteeMapWorldData
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.keychain.KeychainScreen
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.roundToInt
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.uuid.Uuid
import java.awt.Color as AwtColor

/**
 * Generates authentic Retina Light & Dark Ink screenshots from Noteelus's live Compose UI
 * for the User Guide (`/guide/`).
 *
 * Gated behind `NOTEELUS_CAPTURE_GUIDE=1` so normal `./gradlew :composeApp:desktopTest` runs
 * finish immediately without touching disk.
 */
class GuideCaptureTest {

    private val previousLocale = Locale.getDefault()

    private fun shouldRun(): Boolean = System.getenv("NOTEELUS_CAPTURE_GUIDE") == "1"

    private val repoRoot: File by lazy {
        val cwd = File(".").canonicalFile
        if (cwd.name == "composeApp") cwd.parentFile else cwd
    }

    private val outRoot: File by lazy {
        File(repoRoot, "build/guide-raw").apply { mkdirs() }
    }

    @BeforeTest
    fun setupLocale() {
        if (!shouldRun()) return
        Locale.setDefault(Locale.ENGLISH)
    }

    @AfterTest
    fun restoreLocale() {
        if (!shouldRun()) return
        Locale.setDefault(previousLocale)
    }

    private val smartBudgetNote = """
        # Monthly Budget

        ::var[Monthly budget ($)]{budget=2450}

        Table: Expenses
        | Item | Plan | Spent | Diff |
        |:-----|-----:|------:|-----:|
        | Rent | 1150 | 1150 | =plan - spent |
        | Food | 420 | 378 {bg=green} | =plan - spent |
        | Live | 120 | 165 {bg=red} | =plan - spent |
        | **Total** | =sum(expenses.plan) | =sum(expenses.spent) | =sum(expenses.diff) |

        ::var-hide{remaining=${'$'}{budget - sum(expenses.spent)}}

        Remaining: **${'$'}remaining USD** left for the month.

        ```graph-bar Planned vs Spent ($) {height=165 colors=blue,orange}
        x: expenses.item
        y: expenses.plan
        y: expenses.spent
        ```
    """.trimIndent()

    private val checklistNote = """
        # Weekend Reading List

        > [!tip] Highlight what matters
        > Use `:hl[text]` for highlights, `:green[text]` for notes, and interactive checkboxes.

        - [x] Finish design review for Split View
        - [x] Export travel itinerary as PDF
        - [ ] Try a 3D map with city names only
    """.trimIndent()

    private fun TestScene.stepFrames(count: Int, stepMs: Long = 16L) {
        repeat(count) {
            clockMillis += stepMs
            renderFrame()
        }
    }

    private suspend fun EditorTestApp.configureEnglish(
        themeMode: ThemeMode = ThemeMode.Light,
        darkBackground: DarkBackground = DarkBackground.Graphite,
        layoutMode: LayoutMode = LayoutMode.Advanced,
    ) {
        userPreferencesRepository.setLanguage(AppLanguage.English)
        userPreferencesRepository.setThemeMode(themeMode)
        userPreferencesRepository.setDarkBackground(darkBackground)
        userPreferencesRepository.setLayout(layoutMode, com.melanoxy.noteelus.data.local.domain.model.DesktopLayout())
        appearanceState.publish(
            if (themeMode == ThemeMode.Dark) darkNoteeColors(darkBackground) else lightNoteeColors()
        )
    }

    private fun decodePng(bytes: ByteArray): BufferedImage = ImageIO.read(ByteArrayInputStream(bytes))

    private fun savePng(img: BufferedImage, file: File) {
        file.parentFile?.mkdirs()
        ImageIO.write(img, "PNG", file)
    }

    private fun frameFlushMacWindow(
        content: BufferedImage,
        isDark: Boolean,
        title: String,
    ): BufferedImage {
        val scale = (content.width / 1160.0).coerceIn(1.0, 2.2)
        val barH = (32 * scale).roundToInt()
        val winW = content.width
        val winH = content.height + barH

        val out = BufferedImage(winW, winH, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

        g.color = if (isDark) AwtColor(0x23, 0x25, 0x2A) else AwtColor(0xF5, 0xF5, 0xF7)
        g.fillRect(0, 0, winW, barH)

        g.color = if (isDark) AwtColor(255, 255, 255, 20) else AwtColor(0, 0, 0, 18)
        g.fillRect(0, barH - 1, winW, 1)

        g.drawImage(content, 0, barH, null)

        val dotD = (11.5 * scale).toFloat()
        val dotGap = (8.0 * scale).toFloat()
        val dotX = (15 * scale).toFloat()
        val dotY = (barH - dotD) / 2f
        listOf(AwtColor(0xFF5F57), AwtColor(0xFEBC2E), AwtColor(0x28C840)).forEachIndexed { idx, c ->
            g.color = c
            g.fill(Ellipse2D.Float(dotX + idx * (dotD + dotGap), dotY, dotD, dotD))
        }

        val fontSize = (12.5 * scale).roundToInt()
        g.font = Font("SansSerif", Font.BOLD, fontSize)
        val fm = g.fontMetrics
        val tw = fm.stringWidth(title)
        g.color = if (isDark) AwtColor(232, 234, 240, 180) else AwtColor(48, 50, 56, 175)
        g.drawString(title, ((winW - tw) / 2f).roundToInt(), ((barH + fm.ascent - fm.descent) / 2f).roundToInt())

        g.dispose()
        return out
    }

    @Test
    fun captureSmartNotes() = runBlocking {
        if (!shouldRun()) return@runBlocking
        NoteeMapWorldData.load()

        suspend fun captureVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
            val app = EditorTestApp(
                withVault = true,
                autosaveDebounceMillis = 60_000,
                driveAuth = FakeDriveAuth().apply { accountState.value = DriveAccount.SignedIn("alex@gmail.com") },
            )
            try {
                app.configureEnglish(themeMode, darkBg, LayoutMode.Advanced)
                val repo = app.noteRepository
                val s1 = repo.ensureDefaultSpace("Personal").id
                val finance = repo.createContainer("Home", ContainerColor.Coral)
                val budgets = repo.createFolder(FolderEntity(name = "Budgets", containerId = finance))
                val noteId = repo.createNote(NotePlace.Folder(budgets), "Monthly Budget", smartBudgetNote, "guide-budget-$outName", isFavorite = true)
                repo.setNoteIcon(noteId, NoteIcon.Wallet.wireValue, null)

                app.userPreferencesRepository.setActiveSpaceId(s1)
                app.userPreferencesRepository.setLastOpenNoteId(noteId)
                repo.noteEditorSession.openNote(noteId)
                app.settle()

                TestScene(width = 2440, height = 1440, density = 2f) {
                    App(AppConfiguration(1220.dp, 720.dp))
                }.use { scene ->
                    app.waitUntil("smart budget renders ($outName)", 15_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        scene.texts.any { "Monthly Budget" in it.first } && scene.texts.any { "Planned vs Spent" in it.first }
                    }
                    app.ui {
                        app.noteeManager.setExplorerOpen(false)
                        app.noteeManager.setFirstScreenToFold(false)
                    }
                    scene.stepFrames(40, 24L)
                    app.settle()
                    scene.stepFrames(15, 24L)

                    val framed = frameFlushMacWindow(
                        decodePng(scene.pngAtTheClock()),
                        isDark = themeMode == ThemeMode.Dark,
                        title = "Noteelus · Monthly Budget",
                    )
                    savePng(framed, File(outRoot, outName))
                }
            } finally {
                app.close()
            }
        }

        captureVariant("guide-smart-notes.png", ThemeMode.Light, DarkBackground.Graphite)
        captureVariant("guide-smart-notes-dark.png", ThemeMode.Dark, DarkBackground.Ink)
    }

    @Test
    fun captureQuickPaletteAndSettings() = runBlocking {
        if (!shouldRun()) return@runBlocking
        NoteeMapWorldData.load()

        suspend fun captureWorkspacePair(
            paletteOut: String,
            settingsOut: String,
            themeMode: ThemeMode,
            darkBg: DarkBackground,
        ) {
            val app = EditorTestApp(
                withVault = true,
                autosaveDebounceMillis = 60_000,
                driveAuth = FakeDriveAuth().apply { accountState.value = DriveAccount.SignedIn("alex@gmail.com") },
            )
            try {
                app.configureEnglish(themeMode, darkBg, LayoutMode.Advanced)
                val repo = app.noteRepository
                val s1 = repo.ensureDefaultSpace("Personal").id
                val home = repo.createContainer("Life", ContainerColor.Coral)
                val daily = repo.createFolder(FolderEntity(name = "Daily", containerId = home))
                val budgetId = repo.createNote(NotePlace.Folder(daily), "Monthly Budget", smartBudgetNote, Uuid.random().toString(), isFavorite = true)
                repo.setNoteIcon(budgetId, NoteIcon.Wallet.wireValue, null)
                val readId = repo.createNote(NotePlace.Folder(daily), "Weekend Reading List", checklistNote, Uuid.random().toString())
                repo.setNoteIcon(readId, NoteIcon.Checklist.wireValue, null)

                val s2 = repo.createSpace("Travel", AccentColor.Blue)
                repo.selectSpace(s2, reopenLastNote = false)
                val trips = repo.createContainer("Trips", ContainerColor.Blue)
                val tripId = repo.createNote(NotePlace.Container(trips), "Japan & Korea", "# Japan & Korea\n\nSpring itinerary.", Uuid.random().toString())
                repo.setNoteIcon(tripId, NoteIcon.Globe.wireValue, null)

                repo.selectSpace(s1, reopenLastNote = false)
                app.userPreferencesRepository.setActiveSpaceId(s1)
                app.userPreferencesRepository.setExplorerOpenFolderIds(setOf(daily), setOf(home))
                app.userPreferencesRepository.setLastOpenNoteId(readId)
                repo.noteEditorSession.openNote(readId)
                app.settle()

                TestScene(width = 2440, height = 1440, density = 2f) {
                    App(AppConfiguration(1220.dp, 720.dp))
                }.use { scene ->
                    app.waitUntil("workspace renders ($paletteOut)", 15_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        scene.texts.any { "Weekend Reading List" in it.first }
                    }
                    app.ui {
                        app.noteeManager.setExplorerOpen(true)
                        app.noteeManager.setFirstScreenToFold(true)
                    }
                    scene.stepFrames(35, 24L)

                    val isSearchBar: (SemanticsNode) -> Boolean = { node ->
                        val desc = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
                        "Quick search" in desc
                    }
                    scene.clickOn(isSearchBar)
                    scene.stepFrames(30, 24L)

                    val paletteImg = frameFlushMacWindow(
                        decodePng(scene.pngAtTheClock()),
                        isDark = themeMode == ThemeMode.Dark,
                        title = "Noteelus · Quick Search",
                    )
                    savePng(paletteImg, File(outRoot, paletteOut))

                    // Close palette & open Settings side panel
                    app.noteeManager.requestSettings()
                    app.waitUntil("settings opened ($settingsOut)", 10_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        app.sharedComponentViewModel.isSettingsOpenStateFlow.value &&
                            scene.texts.any { "Appearance" in it.first || "Settings" in it.first }
                    }
                    scene.stepFrames(30, 24L)

                    val settingsImg = frameFlushMacWindow(
                        decodePng(scene.pngAtTheClock()),
                        isDark = themeMode == ThemeMode.Dark,
                        title = "Noteelus · Settings",
                    )
                    savePng(settingsImg, File(outRoot, settingsOut))
                }
            } finally {
                app.close()
            }
        }

        captureWorkspacePair("guide-quick-palette.png", "guide-settings.png", ThemeMode.Light, DarkBackground.Graphite)
        captureWorkspacePair("guide-quick-palette-dark.png", "guide-settings-dark.png", ThemeMode.Dark, DarkBackground.Ink)
    }

    @Test
    fun captureKeychain() = runBlocking {
        if (!shouldRun()) return@runBlocking

        suspend fun captureVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
            val app = EditorTestApp(
                withVault = true,
                autosaveDebounceMillis = 60_000,
                driveAuth = FakeDriveAuth().apply { accountState.value = DriveAccount.SignedIn("alex@gmail.com") },
            )
            try {
                app.configureEnglish(themeMode, darkBg, LayoutMode.Advanced)
                val vault = checkNotNull(app.vault)
                val kcRepo = KeychainRepository(vault = vault, noteRepository = app.noteRepository)

                val prep = vault.prepareKeychainCreation("Keychain", ContainerColor.Violet, null, "vault-pass-1".toCharArray())
                    as KeychainPreparation.Prepared
                val created = vault.commitKeychainCreation(prep.creation) as KeychainCreation.Created
                created.recoveryKey.wipe()
                val container = checkNotNull(app.database.sealedDao().container(created.containerId))

                val loginId = checkNotNull(
                    kcRepo.saveEntry(
                        containerId = container.id,
                        entry = KeychainEntry(
                            kind = KeychainEntryKind.LOGIN,
                            title = "Cloud Studio",
                            username = "alex@example.com",
                            password = "K9!mP2#vX8@qL4\$zR7",
                            urls = listOf("https://studio.example.com/login"),
                            totpSecret = "JBSWY3DPEHPK3PXP",
                            notes = "Team workspace · Backup recovery codes kept offline.",
                            customFields = listOf(
                                KeychainCustomField(id = "cf-1", label = "Workspace ID", value = "WS-4092", concealed = false),
                                KeychainCustomField(id = "cf-2", label = "API Token", value = "tok_live_example_token", concealed = true),
                            ),
                        ),
                    )
                )
                kcRepo.saveEntry(
                    containerId = container.id,
                    entry = KeychainEntry(
                        kind = KeychainEntryKind.CARD,
                        title = "Travel Card",
                        cardholderName = "ALEX MARTIN",
                        cardNumber = "4532 0198 7654 4242",
                        cardExpiryMonth = "08",
                        cardExpiryYear = "29",
                        cardCvv = "731",
                        notes = "Zero foreign transaction fees.",
                    ),
                )
                kcRepo.saveEntry(
                    containerId = container.id,
                    entry = KeychainEntry(
                        kind = KeychainEntryKind.SECURE_NOTE,
                        title = "Home Wi-Fi & Router",
                        secretValue = "StudioNet-5G · pass: Cedar-River-84",
                        notes = "Guest VLAN enabled on port 2.",
                    ),
                )

                TestScene(width = 1920, height = 1240, density = 2f) {
                    NoteeTheme(themeMode = themeMode, darkBackground = darkBg) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            KeychainScreen(
                                container = container,
                                selectedNoteId = loginId,
                                selectedFolderId = null,
                                isLocked = false,
                                keychainRepository = kcRepo,
                                vault = vault,
                                containerDialogs = app.containerDialogs,
                                clipboardController = null,
                            )
                        }
                    }
                }.use { scene ->
                    app.waitUntil("keychain screen renders ($outName)", 10_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        scene.texts.any { "Cloud Studio" in it.first } && scene.texts.any { "alex@example.com" in it.first }
                    }
                    scene.stepFrames(25, 24L)
                    val framed = frameFlushMacWindow(
                        decodePng(scene.pngAtTheClock()),
                        isDark = themeMode == ThemeMode.Dark,
                        title = "Noteelus · Keychain",
                    )
                    savePng(framed, File(outRoot, outName))
                }
            } finally {
                app.close()
            }
        }

        captureVariant("guide-keychain.png", ThemeMode.Light, DarkBackground.Graphite)
        captureVariant("guide-keychain-dark.png", ThemeMode.Dark, DarkBackground.Ink)
    }
}
