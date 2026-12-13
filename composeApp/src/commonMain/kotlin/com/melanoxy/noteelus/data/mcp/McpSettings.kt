package com.melanoxy.noteelus.data.mcp

import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

const val MCP_DEFAULT_PORT = 41731
const val MCP_KEYCHAIN_SERVICE = "com.melanoxy.noteelus.mcp"
const val MCP_TOKEN_KEY = "bearer_token"
const val MCP_SWITCH = "noteelus.mcp"
const val MCP_ARGUMENT = "--mcp"
const val BACKGROUND_ARGUMENT = "--background"

object McpSettingKeys {
    const val ENABLED = "mcp.enabled"
    const val WRITE_ENABLED = "mcp.writeEnabled"
    const val CLIPBOARD_ENABLED = "mcp.clipboardEnabled"
    const val SHOW_WRITE_TOAST = "mcp.showWriteToast"
    const val PORT = "mcp.port"
    const val ALLOWED_SPACE_UUIDS = "mcp.allowedSpaceUuids"
}

data class McpConfig(
    val enabled: Boolean = false,
    val writeEnabled: Boolean = true,
    val clipboardEnabled: Boolean = false,
    val showWriteToast: Boolean = true,
    val preferredPort: Int = MCP_DEFAULT_PORT,
    val allowedSpaceUuids: Set<String> = emptySet(),
) {
    fun isSpaceAllowed(spaceUuid: String): Boolean =
        allowedSpaceUuids.isEmpty() || spaceUuid in allowedSpaceUuids
}

class McpSettingsStore(
    private val settings: DeviceSettings,
) {
    private val _config = MutableStateFlow(readFromSettings())
    val configFlow: StateFlow<McpConfig> = _config.asStateFlow()

    val current: McpConfig get() = _config.value

    fun reload(): McpConfig {
        val loaded = readFromSettings()
        _config.value = loaded
        return loaded
    }

    fun setEnabled(enabled: Boolean): McpConfig {
        settings.setBoolean(McpSettingKeys.ENABLED, enabled)
        return update { it.copy(enabled = enabled) }
    }

    fun setWriteEnabled(writeEnabled: Boolean): McpConfig {
        settings.setBoolean(McpSettingKeys.WRITE_ENABLED, writeEnabled)
        return update { it.copy(writeEnabled = writeEnabled) }
    }

    fun setClipboardEnabled(clipboardEnabled: Boolean): McpConfig {
        settings.setBoolean(McpSettingKeys.CLIPBOARD_ENABLED, clipboardEnabled)
        return update { it.copy(clipboardEnabled = clipboardEnabled) }
    }

    fun setShowWriteToast(show: Boolean): McpConfig {
        settings.setBoolean(McpSettingKeys.SHOW_WRITE_TOAST, show)
        return update { it.copy(showWriteToast = show) }
    }

    fun setPreferredPort(port: Int): McpConfig {
        val clamped = port.coerceIn(1024, 65535)
        settings.setInt(McpSettingKeys.PORT, clamped)
        return update { it.copy(preferredPort = clamped) }
    }

    fun setAllowedSpaceUuids(uuids: Set<String>): McpConfig {
        val cleaned = uuids.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        settings.setString(McpSettingKeys.ALLOWED_SPACE_UUIDS, cleaned.sorted().joinToString(","))
        return update { it.copy(allowedSpaceUuids = cleaned) }
    }

    fun toggleAllowedSpace(spaceUuid: String, allSpaceUuids: Set<String>): McpConfig {
        val cur = _config.value.allowedSpaceUuids
        val effective = if (cur.isEmpty()) allSpaceUuids else cur
        val next = if (spaceUuid in effective) {
            val reduced = effective - spaceUuid
            if (reduced.isEmpty()) effective else reduced // always keep at least one Space
        } else {
            effective + spaceUuid
        }
        val stored = if (allSpaceUuids.isNotEmpty() && next.containsAll(allSpaceUuids)) emptySet() else next
        return setAllowedSpaceUuids(stored)
    }

    private fun update(block: (McpConfig) -> McpConfig): McpConfig {
        val next = block(_config.value)
        _config.value = next
        return next
    }

    private fun readFromSettings(): McpConfig {
        val rawSpaces = settings.string(McpSettingKeys.ALLOWED_SPACE_UUIDS).orEmpty()
        val allowed = rawSpaces.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        return McpConfig(
            enabled = settings.boolean(McpSettingKeys.ENABLED) ?: false,
            writeEnabled = settings.boolean(McpSettingKeys.WRITE_ENABLED) ?: true,
            clipboardEnabled = settings.boolean(McpSettingKeys.CLIPBOARD_ENABLED) ?: false,
            showWriteToast = settings.boolean(McpSettingKeys.SHOW_WRITE_TOAST) ?: true,
            preferredPort = settings.int(McpSettingKeys.PORT)?.takeIf { it in 1024..65535 } ?: MCP_DEFAULT_PORT,
            allowedSpaceUuids = allowed,
        )
    }
}
