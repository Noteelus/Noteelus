package com.melanoxy.noteelus.data.mcp

import com.melanoxy.noteelus.data.local.database.databaseFile
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.FileDeviceSettings
import com.melanoxy.noteelus.data.services.appDataDirectory
import com.melanoxy.noteelus.ui.screens.settings.getAppVersion
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.concurrent.atomic.AtomicBoolean

private const val WAKE_POLL_INTERVAL_MS = 200L
private const val WAKE_TIMEOUT_MS = 12_000L

/**
 * Stdio JSON-RPC bridge invoked via `Noteelus --mcp`.
 *
 * - Never opens SQLite directly and never draws a window.
 * - While Noteelus is closed, responds cleanly to `initialize`, `ping`, `tools/list`,
 *   `resources/list`, and `prompts/list` so MCP hosts (e.g. Claude Desktop) never show startup errors.
 * - On the first actual `tools/call`, `resources/read`, or `prompts/get` while Noteelus is closed,
 *   checks `mcp.enabled` in `DeviceSettings`; if enabled, silently wakes Noteelus in tray mode
 *   (`--background`) and relays the JSON-RPC call over loopback Streamable HTTP.
 */
class DesktopMcpStdioBridge(
    private val runtimeFile: File = File(databaseFile().parentFile, MCP_RUNTIME_FILE_NAME),
    private val deviceSettingsProvider: () -> DeviceSettings = {
        FileDeviceSettings(File(appDataDirectory(), "database/settings.properties"))
    },
    private val wakeLauncher: () -> Boolean = ::launchNoteelusInBackground,
    private val appVersion: String = getAppVersion(),
    private val wakeTimeoutMs: Long = WAKE_TIMEOUT_MS,
) {
    private val httpClient: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(3))
        .build()

    @Volatile
    private var sessionId: String? = null
    private val wakeAttemptedThisCall = AtomicBoolean(false)

    fun runLoop(input: InputStream = System.`in`, output: OutputStream = System.out): Int {
        val reader = BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8))
        val writer = BufferedWriter(OutputStreamWriter(output, StandardCharsets.UTF_8))
        while (true) {
            val line = reader.readLine() ?: break
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val response = handleLine(trimmed)
            if (response != null) {
                writer.write(response)
                writer.newLine()
                writer.flush()
            }
        }
        return 0
    }

    internal fun handleLine(line: String): String? {
        val parsed = try {
            mcpJson.parseToJsonElement(line)
        } catch (e: Exception) {
            return mcpJson.encodeToString(
                JsonRpcResponse.serializer(),
                jsonRpcFailure(null, JSON_RPC_PARSE_ERROR, "Parse error: ${e.message ?: "invalid JSON"}"),
            )
        }

        // If live server is already up, proxy directly
        val live = findLiveRuntime()
        if (live != null) {
            return proxyToHttp(live, line)
        }

        // Offline handling: answer metadata/handshake methods without waking Noteelus
        val obj = parsed as? JsonObject
        if (obj != null) {
            val method = obj["method"]?.jsonPrimitive?.contentOrNull
            val id = obj["id"]
            val isNotification = id == null
            val params = obj["params"] as? JsonObject ?: JsonObject(emptyMap())
            when (method) {
                "initialize" -> {
                    val requested = params["protocolVersion"]?.jsonPrimitive?.contentOrNull
                    val negotiated = if (requested != null && requested in MCP_SUPPORTED_PROTOCOL_VERSIONS) {
                        requested
                    } else MCP_PROTOCOL_VERSION_LATEST
                    val result = buildJsonObject {
                        put("protocolVersion", negotiated)
                        put("capabilities", buildJsonObject {
                            put("tools", buildJsonObject { put("listChanged", true) })
                            put("resources", buildJsonObject { put("subscribe", false); put("listChanged", false) })
                            put("prompts", buildJsonObject { put("listChanged", false) })
                        })
                        put("serverInfo", buildJsonObject {
                            put("name", "noteelus")
                            put("version", appVersion)
                        })
                        put("instructions", MCP_SERVER_INSTRUCTIONS)
                    }
                    return mcpJson.encodeToString(JsonRpcResponse.serializer(), jsonRpcSuccess(id, result))
                }
                "notifications/initialized", "notifications/cancelled" -> return null
                "ping" -> return if (isNotification) null else mcpJson.encodeToString(
                    JsonRpcResponse.serializer(),
                    jsonRpcSuccess(id, JsonObject(emptyMap())),
                )
                "tools/list" -> {
                    val cfg = McpSettingsStore(deviceSettingsProvider()).current
                    val tools = McpToolCatalog.toolsFor(cfg.writeEnabled, cfg.clipboardEnabled)
                    val result = buildJsonObject { put("tools", mcpJson.encodeToJsonElement(tools)) }
                    return mcpJson.encodeToString(JsonRpcResponse.serializer(), jsonRpcSuccess(id, result))
                }
                "resources/list" -> {
                    val result = buildJsonObject { put("resources", mcpJson.encodeToJsonElement(McpToolCatalog.RESOURCES)) }
                    return mcpJson.encodeToString(JsonRpcResponse.serializer(), jsonRpcSuccess(id, result))
                }
                "prompts/list" -> {
                    val result = buildJsonObject { put("prompts", mcpJson.encodeToJsonElement(McpToolCatalog.PROMPTS)) }
                    return mcpJson.encodeToString(JsonRpcResponse.serializer(), jsonRpcSuccess(id, result))
                }
            }
        }

        // Actual execution call while Noteelus is closed -> check mcp.enabled before silent tray wake-up
        val cfg = McpSettingsStore(deviceSettingsProvider()).current
        val reqId = (parsed as? JsonObject)?.get("id")
        if (!cfg.enabled) {
            return if (reqId == null && parsed !is JsonArray) null else mcpJson.encodeToString(
                JsonRpcResponse.serializer(),
                jsonRpcFailure(
                    reqId,
                    MCP_ERROR_DISABLED,
                    "Noteelus MCP server is disabled. Open Noteelus > Settings > MCP to enable it.",
                ),
            )
        }

        val woken = wakeAndWaitForServer()
        if (woken != null) {
            return proxyToHttp(woken, line)
        }
        return if (reqId == null && parsed !is JsonArray) null else mcpJson.encodeToString(
            JsonRpcResponse.serializer(),
            jsonRpcFailure(
                reqId,
                JSON_RPC_INTERNAL_ERROR,
                "Could not connect to Noteelus MCP server after background launch. Please open Noteelus.",
            ),
        )
    }

    private fun findLiveRuntime(): DesktopMcpRuntimeInfo? {
        val info = readMcpRuntimeInfo(runtimeFile) ?: return null
        return if (probeHealth(info)) info else null
    }

    private fun probeHealth(info: DesktopMcpRuntimeInfo): Boolean {
        return try {
            val req = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:${info.port}/health"))
                .timeout(Duration.ofMillis(700))
                .header("Authorization", "Bearer ${info.token}")
                .GET()
                .build()
            val resp = httpClient.send(req, HttpResponse.BodyHandlers.discarding())
            resp.statusCode() == 200
        } catch (_: Throwable) {
            false
        }
    }

    private fun wakeAndWaitForServer(): DesktopMcpRuntimeInfo? {
        if (!wakeLauncher()) return null
        val deadline = System.currentTimeMillis() + wakeTimeoutMs
        while (System.currentTimeMillis() < deadline) {
            findLiveRuntime()?.let { return it }
            try {
                Thread.sleep(WAKE_POLL_INTERVAL_MS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return null
            }
        }
        return findLiveRuntime()
    }

    private fun proxyToHttp(info: DesktopMcpRuntimeInfo, rawJson: String): String? {
        return try {
            val builder = HttpRequest.newBuilder()
                .uri(URI.create(info.url))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json; charset=utf-8")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer ${info.token}")
                .POST(HttpRequest.BodyPublishers.ofString(rawJson, StandardCharsets.UTF_8))
            sessionId?.let { builder.header("Mcp-Session-Id", it) }
            val resp = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            resp.headers().firstValue("Mcp-Session-Id").ifPresent { sessionId = it }
            when (resp.statusCode()) {
                202, 204 -> null
                200 -> resp.body().takeIf { it.isNotBlank() }
                401 -> mcpJson.encodeToString(
                    JsonRpcResponse.serializer(),
                    jsonRpcFailure(extractId(rawJson), MCP_ERROR_UNAUTHORIZED, "MCP authentication failed. Retry to pick up the refreshed token."),
                )
                else -> mcpJson.encodeToString(
                    JsonRpcResponse.serializer(),
                    jsonRpcFailure(extractId(rawJson), JSON_RPC_INTERNAL_ERROR, "Noteelus MCP HTTP error ${resp.statusCode()}"),
                )
            }
        } catch (t: Throwable) {
            mcpJson.encodeToString(
                JsonRpcResponse.serializer(),
                jsonRpcFailure(extractId(rawJson), JSON_RPC_INTERNAL_ERROR, "Failed to reach Noteelus MCP server: ${t.message}"),
            )
        }
    }

    private fun extractId(rawJson: String) =
        runCatching { (mcpJson.parseToJsonElement(rawJson) as? JsonObject)?.get("id") }.getOrNull()
}

fun runMcpStdioBridge(): Int = DesktopMcpStdioBridge().runLoop()

internal fun resolveNoteelusExecutablePath(): String? {
    // 1. Packaged native launcher (macOS .app, Windows .exe, Linux AppImage/deb)
    val cmd = runCatching { ProcessHandle.current().info().command().orElse(null) }.getOrNull()
    if (!cmd.isNullOrBlank()) {
        val file = File(cmd)
        val nameLower = file.name.lowercase()
        if (nameLower != "java" && nameLower != "java.exe" && nameLower != "javaw.exe" && file.isFile) {
            return file.absolutePath
        }
    }
    // 2. Installed macOS bundle fallback
    val macApp = File("/Applications/Noteelus.app/Contents/MacOS/Noteelus")
    if (macApp.isFile && macApp.canExecute()) return macApp.absolutePath
    // 3. Installed Windows fallback
    val localAppData = System.getenv("LOCALAPPDATA")
    if (!localAppData.isNullOrBlank()) {
        val winExe = File(localAppData, "Programs/Noteelus/Noteelus.exe")
        if (winExe.isFile) return winExe.absolutePath
    }
    val programFiles = System.getenv("ProgramFiles")
    if (!programFiles.isNullOrBlank()) {
        val winExe = File(programFiles, "Noteelus/Noteelus.exe")
        if (winExe.isFile) return winExe.absolutePath
    }
    return null
}

internal fun launchNoteelusInBackground(): Boolean {
    return try {
        val exe = resolveNoteelusExecutablePath()
        val command: List<String> = if (exe != null) {
            listOf(exe, BACKGROUND_ARGUMENT)
        } else {
            // Dev JVM fallback (e.g. running from Gradle/IDE)
            val javaBin = File(System.getProperty("java.home"), "bin/java").absolutePath
            val cp = System.getProperty("java.class.path").orEmpty()
            if (cp.isBlank()) return false
            listOf(javaBin, "-cp", cp, "com.melanoxy.noteelus.MainKt", BACKGROUND_ARGUMENT)
        }
        ProcessBuilder(command)
            .redirectInput(ProcessBuilder.Redirect.PIPE)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        true
    } catch (_: Throwable) {
        false
    }
}
