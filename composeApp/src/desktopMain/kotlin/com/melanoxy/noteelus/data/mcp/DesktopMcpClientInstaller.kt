package com.melanoxy.noteelus.data.mcp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.nio.charset.StandardCharsets

private const val MCP_SERVER_ENTRY_KEY = "noteelus"

private val prettyMcpJson = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
}

enum class DesktopOsKind { MAC, WINDOWS, LINUX }

class DesktopMcpClientInstaller(
    private val homeDir: File = File(System.getProperty("user.home").orEmpty()),
    private val appDataDir: File? = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }?.let(::File),
    private val os: DesktopOsKind = currentDesktopOs(),
    private val executableResolver: () -> String = {
        resolveNoteelusExecutablePath() ?: defaultExecutablePlaceholder(currentDesktopOs())
    },
) {

    fun inspectAll(): List<McpClientInstallStatus> = McpClientApp.entries.map(::inspect)

    fun inspect(client: McpClientApp): McpClientInstallStatus {
        val target = configFileFor(client)
        val detected = isClientDetected(client, target)
        val root = readJsonObjectOrNull(target)
        val servers = root?.get("mcpServers") as? JsonObject
        val entry = servers?.get(MCP_SERVER_ENTRY_KEY) as? JsonObject
        val installed = entry != null
        val desiredCommand = executableResolver()
        val needsUpdate = if (entry != null) {
            val cmd = entry["command"]?.jsonPrimitive?.contentOrNull
            val args = (entry["args"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            cmd != desiredCommand || args != listOf(MCP_ARGUMENT)
        } else {
            false
        }
        return McpClientInstallStatus(
            client = client,
            detected = detected,
            installed = installed,
            needsUpdate = needsUpdate,
            configPath = target.absolutePath,
        )
    }

    fun install(client: McpClientApp): Result<String> = runCatching {
        val target = configFileFor(client)
        val existingRoot = if (target.isFile) {
            readJsonObjectStrict(target)
        } else {
            JsonObject(emptyMap())
        }
        val existingServers = (existingRoot["mcpServers"] as? JsonObject) ?: JsonObject(emptyMap())
        val entry = buildStdioServerEntry(executableResolver())
        val nextServers = JsonObject(existingServers.toMutableMap().apply {
            put(MCP_SERVER_ENTRY_KEY, entry)
        })
        val nextRoot = JsonObject(existingRoot.toMutableMap().apply {
            put("mcpServers", nextServers)
        })
        writeJsonAtomically(target, nextRoot)
        target.absolutePath
    }

    fun uninstall(client: McpClientApp): Result<String> = runCatching {
        val target = configFileFor(client)
        if (!target.isFile) return@runCatching target.absolutePath
        val existingRoot = readJsonObjectStrict(target)
        val existingServers = existingRoot["mcpServers"] as? JsonObject ?: return@runCatching target.absolutePath
        if (MCP_SERVER_ENTRY_KEY !in existingServers) return@runCatching target.absolutePath
        val nextServers = JsonObject(existingServers.toMutableMap().apply {
            remove(MCP_SERVER_ENTRY_KEY)
        })
        val nextRoot = JsonObject(existingRoot.toMutableMap().apply {
            put("mcpServers", nextServers)
        })
        writeJsonAtomically(target, nextRoot)
        target.absolutePath
    }

    fun buildStdioConfigSnippet(): String {
        val root = buildJsonObject {
            put("mcpServers", buildJsonObject {
                put(MCP_SERVER_ENTRY_KEY, buildStdioServerEntry(executableResolver()))
            })
        }
        return prettyMcpJson.encodeToString(JsonObject.serializer(), root)
    }

    fun buildHttpConfigSnippet(url: String, token: String): String {
        val root = buildJsonObject {
            put("mcpServers", buildJsonObject {
                put(MCP_SERVER_ENTRY_KEY, buildJsonObject {
                    put("url", url)
                    put("headers", buildJsonObject {
                        put("Authorization", "Bearer $token")
                    })
                })
            })
        }
        return prettyMcpJson.encodeToString(JsonObject.serializer(), root)
    }

    internal fun configFileFor(client: McpClientApp): File = when (client) {
        McpClientApp.CLAUDE_DESKTOP -> when (os) {
            DesktopOsKind.MAC -> File(homeDir, "Library/Application Support/Claude/claude_desktop_config.json")
            DesktopOsKind.WINDOWS -> File(appDataDir ?: File(homeDir, "AppData/Roaming"), "Claude/claude_desktop_config.json")
            DesktopOsKind.LINUX -> File(homeDir, ".config/Claude/claude_desktop_config.json")
        }
        McpClientApp.CURSOR -> File(homeDir, ".cursor/mcp.json")
        McpClientApp.CLAUDE_CODE -> File(homeDir, ".claude.json")
        McpClientApp.ANTIGRAVITY -> {
            val primary = File(homeDir, ".gemini/config/mcp_config.json")
            val legacy = File(homeDir, ".gemini/antigravity/mcp_config.json")
            if (!primary.isFile && legacy.isFile) legacy else primary
        }
    }

    private fun isClientDetected(client: McpClientApp, configFile: File): Boolean {
        if (configFile.isFile || configFile.parentFile?.isDirectory == true) {
            return when (client) {
                McpClientApp.CLAUDE_CODE -> configFile.isFile || File(homeDir, ".claude").isDirectory
                else -> true
            }
        }
        return when (client) {
            McpClientApp.CLAUDE_DESKTOP -> os == DesktopOsKind.MAC && File("/Applications/Claude.app").isDirectory
            McpClientApp.CURSOR -> os == DesktopOsKind.MAC && File("/Applications/Cursor.app").isDirectory
            McpClientApp.CLAUDE_CODE -> File(homeDir, ".claude").isDirectory
            McpClientApp.ANTIGRAVITY -> File(homeDir, ".gemini/antigravity").isDirectory || File(homeDir, ".gemini/config").isDirectory
        }
    }

    private fun buildStdioServerEntry(commandPath: String): JsonObject = buildJsonObject {
        put("command", commandPath)
        put("args", buildJsonArray { add(JsonPrimitive(MCP_ARGUMENT)) })
    }

    private fun readJsonObjectOrNull(file: File): JsonObject? {
        if (!file.isFile) return null
        return runCatching {
            val text = file.readText(StandardCharsets.UTF_8).trim()
            if (text.isEmpty()) JsonObject(emptyMap())
            else prettyMcpJson.parseToJsonElement(text) as? JsonObject
        }.getOrNull()
    }

    private fun readJsonObjectStrict(file: File): JsonObject {
        val text = file.readText(StandardCharsets.UTF_8).trim()
        if (text.isEmpty()) return JsonObject(emptyMap())
        val parsed = prettyMcpJson.parseToJsonElement(text)
        return parsed as? JsonObject
            ?: throw IllegalStateException("Existing config file ${file.name} does not contain a top-level JSON object.")
    }

    private fun writeJsonAtomically(target: File, root: JsonObject) {
        target.parentFile?.mkdirs()
        val encoded = prettyMcpJson.encodeToString(JsonElement.serializer(), root) + "\n"
        val tmp = File(target.parentFile, "${target.name}.noteelus.tmp")
        tmp.writeText(encoded, StandardCharsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(encoded, StandardCharsets.UTF_8)
            tmp.delete()
        }
    }

    companion object {
        fun currentDesktopOs(): DesktopOsKind {
            val name = System.getProperty("os.name").orEmpty().lowercase()
            return when {
                "mac" in name -> DesktopOsKind.MAC
                "win" in name -> DesktopOsKind.WINDOWS
                else -> DesktopOsKind.LINUX
            }
        }

        private fun defaultExecutablePlaceholder(os: DesktopOsKind): String = when (os) {
            DesktopOsKind.MAC -> "/Applications/Noteelus.app/Contents/MacOS/Noteelus"
            DesktopOsKind.WINDOWS -> "C:\\Program Files\\Noteelus\\Noteelus.exe"
            DesktopOsKind.LINUX -> "/usr/bin/noteelus"
        }
    }
}
