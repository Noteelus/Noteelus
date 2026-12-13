package com.melanoxy.noteelus.ui.mcp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.mcp.DesktopMcpSettingsSnapshot
import com.melanoxy.noteelus.data.mcp.McpActivityEntry
import com.melanoxy.noteelus.data.mcp.McpClientApp
import com.melanoxy.noteelus.data.mcp.McpClientInstallStatus
import com.melanoxy.noteelus.data.mcp.McpServerRunState
import com.melanoxy.noteelus.data.mcp.McpSpaceChoice
import com.melanoxy.noteelus.data.mcp.McpToastNotification
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.settings.McpSettingsContent
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Clock

/**
 * Renders Light & Dark previews of `McpSettingsContent` and `McpToastCard` into `docs/design/mcp/`.
 * Run with: `NOTEELUS_CAPTURE_MCP=1 ./gradlew :composeApp:desktopTest --tests "com.melanoxy.noteelus.ui.mcp.McpPreviewCaptureTest"`
 */
class McpPreviewCaptureTest {

    private fun outDir(): File {
        val cwd = File(".").canonicalFile
        val root = if (cwd.name == "composeApp") cwd.parentFile else cwd
        return File(root, "docs/design/mcp").apply { mkdirs() }
    }

    private fun sampleSnapshot(): DesktopMcpSettingsSnapshot {
        val now = Clock.System.now().toEpochMilliseconds()
        return DesktopMcpSettingsSnapshot(
            isAvailable = true,
            enabled = true,
            runState = McpServerRunState.LISTENING,
            writeEnabled = true,
            clipboardEnabled = false,
            showWriteToast = true,
            endpointUrl = "http://127.0.0.1:41731/mcp",
            activePort = 41731,
            maskedToken = "8f4a9c••••••d21e",
            spaces = listOf(
                McpSpaceChoice(1L, "s-perso", "Personnel", allowed = true),
                McpSpaceChoice(2L, "s-travail", "Travail", allowed = true),
                McpSpaceChoice(3L, "s-asso", "Association", allowed = true),
            ),
            allSpacesAllowed = true,
            clients = listOf(
                McpClientInstallStatus(McpClientApp.CLAUDE_DESKTOP, detected = true, installed = true),
                McpClientInstallStatus(McpClientApp.CURSOR, detected = true, installed = false),
                McpClientInstallStatus(McpClientApp.CLAUDE_CODE, detected = true, installed = true, needsUpdate = true),
                McpClientInstallStatus(McpClientApp.ANTIGRAVITY, detected = true, installed = true),
            ),
            recentActivity = listOf(
                McpActivityEntry("a1", now - 12_000L, "append_table_row", "Added table row in « Budget 2026 »", isWrite = true, success = true, noteId = 1L, noteTitle = "Budget 2026"),
                McpActivityEntry("a2", now - 75_000L, "read_note", "Read « Plan produit Q4 »", isWrite = false, success = true, noteId = 2L, noteTitle = "Plan produit Q4"),
                McpActivityEntry("a3", now - 240_000L, "add_agenda_task", "Added agenda task « Relire la spec MCP »", isWrite = true, success = true),
                McpActivityEntry("a4", now - 600_000L, "move_note", "Refused (encrypted border)", isWrite = true, success = false, errorMessage = "ENCRYPTED_BORDER"),
            ),
        )
    }

    @Test
    fun renderLightAndDarkMcpSettingsAndToastPreviews() {
        val writeToDisk = System.getenv("NOTEELUS_CAPTURE_MCP") == "1"
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        try {
            val snapshot = sampleSnapshot()
            val toast = McpToastNotification(
                id = 1L,
                summary = "Ligne ajoutée dans « Budget 2026 »",
                noteId = 1L,
                noteTitle = "Budget 2026",
            )
            val dir = if (writeToDisk) outDir() else null

            listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark).forEach { (suffix, mode) ->
                TestScene(width = 1040, height = 2240, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Notee.colors.windowBg)
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                        ) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                McpSettingsContent(
                                    state = snapshot,
                                    feedbackMessage = "Antigravity configuré",
                                )
                                Spacer(Modifier.height(20.dp))
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                    McpToastCard(
                                        toast = toast,
                                        onOpenNote = {},
                                        onDismiss = {},
                                        modifier = Modifier.width(348.dp),
                                    )
                                }
                            }
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    assertTrue(bytes.isNotEmpty())
                    dir?.let { File(it, "mcp-settings-$suffix.png").writeBytes(bytes) }
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }
}
