package com.melanoxy.noteelus.data.mcp

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.concurrent.Volatile

enum class McpServerRunState {
    STOPPED,
    LISTENING,
    LOCKED,
    ERROR,
}

enum class McpClientApp(
    val id: String,
    val displayName: String,
    val supportsAutoInstall: Boolean = true,
) {
    CLAUDE_DESKTOP("claude_desktop", "Claude Desktop"),
    CURSOR("cursor", "Cursor"),
    CLAUDE_CODE("claude_code", "Claude Code"),
    ANTIGRAVITY("antigravity", "Antigravity"),
    GEMINI_CLI("gemini_cli", "Gemini CLI"),
    GEMINI_APP("gemini_app", "Gemini", supportsAutoInstall = false),
}

data class McpClientInstallStatus(
    val client: McpClientApp,
    val detected: Boolean,
    val installed: Boolean,
    val needsUpdate: Boolean = false,
    val configPath: String = "",
)

data class McpSpaceChoice(
    val id: Long,
    val uuid: String,
    val name: String,
    val allowed: Boolean,
)

data class McpActivityEntry(
    val id: String,
    val timestampMs: Long,
    val toolName: String,
    val summary: String,
    val isWrite: Boolean,
    val success: Boolean,
    val noteId: Long? = null,
    val noteTitle: String? = null,
    val errorMessage: String? = null,
)

data class McpToastNotification(
    val id: Long,
    val summary: String,
    val noteId: Long? = null,
    val noteTitle: String? = null,
)

data class DesktopMcpSettingsSnapshot(
    val isAvailable: Boolean = false,
    val enabled: Boolean = false,
    val runState: McpServerRunState = McpServerRunState.STOPPED,
    val errorMessage: String? = null,
    val writeEnabled: Boolean = true,
    val clipboardEnabled: Boolean = false,
    val showWriteToast: Boolean = true,
    val endpointUrl: String = "http://127.0.0.1:$MCP_DEFAULT_PORT/mcp",
    val activePort: Int = MCP_DEFAULT_PORT,
    val maskedToken: String = "",
    val spaces: List<McpSpaceChoice> = emptyList(),
    val allSpacesAllowed: Boolean = true,
    val clients: List<McpClientInstallStatus> = emptyList(),
    val recentActivity: List<McpActivityEntry> = emptyList(),
)

interface DesktopMcpController {
    fun setEnabled(enabled: Boolean)
    fun setWriteEnabled(enabled: Boolean)
    fun setClipboardEnabled(enabled: Boolean)
    fun setShowWriteToast(enabled: Boolean)
    fun setAllSpacesAllowed()
    fun toggleSpaceAllowed(spaceUuid: String)
    fun regenerateToken()
    fun copyHttpConfig(): Boolean
    fun copyStdioConfig(): Boolean
    fun installClient(client: McpClientApp): Result<String>
    fun uninstallClient(client: McpClientApp): Result<String>
    fun refreshClients()
    fun clearActivity()
    fun openNoteFromActivity(noteId: Long)
}

object DesktopMcpBridge {
    private val _settings = MutableStateFlow(DesktopMcpSettingsSnapshot())
    val settingsFlow: StateFlow<DesktopMcpSettingsSnapshot> = _settings.asStateFlow()

    @Volatile
    var controller: DesktopMcpController? = null
        private set

    fun attach(controller: DesktopMcpController, initialSnapshot: DesktopMcpSettingsSnapshot) {
        this.controller = controller
        _settings.value = initialSnapshot
    }

    fun update(snapshot: DesktopMcpSettingsSnapshot) {
        _settings.value = snapshot
    }

    fun detach(controller: DesktopMcpController) {
        if (this.controller === controller) {
            this.controller = null
            _settings.value = DesktopMcpSettingsSnapshot()
        }
    }
}
