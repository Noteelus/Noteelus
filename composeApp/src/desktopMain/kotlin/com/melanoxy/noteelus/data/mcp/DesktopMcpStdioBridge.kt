package com.melanoxy.noteelus.data.mcp

import com.melanoxy.noteelus.data.local.database.databaseFile
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.FileDeviceSettings
import com.melanoxy.noteelus.data.services.appDataDirectory
import com.melanoxy.noteelus.ui.screens.settings.getAppVersion
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpConnectTimeoutException
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import java.nio.charset.StandardCharsets
import java.time.Duration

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
    @Volatile
    private var lastRuntime: DesktopMcpRuntimeInfo? = null

    private sealed interface ProxyAttempt {
        data class Replied(val body: String?) : ProxyAttempt
        data object Unreachable : ProxyAttempt
    }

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

        // 1. Reuse the last live runtime first to avoid an extra /health round-trip per call
        lastRuntime?.let { cached ->
            when (val attempt = proxyToHttp(cached, line, allowRefreshRetry = true)) {
                is ProxyAttempt.Replied -> return attempt.body
                ProxyAttempt.Unreachable -> {
                    lastRuntime = null
                    sessionId = null
                }
            }
        }

        // 2. Discover a live runtime from mcp-server.json
        findLiveRuntime()?.let { live ->
            lastRuntime = live
            when (val attempt = proxyToHttp(live, line, allowRefreshRetry = true)) {
                is ProxyAttempt.Replied -> return attempt.body
                ProxyAttempt.Unreachable -> {
                    lastRuntime = null
                    sessionId = null
                }
            }
        }

        // 3. Offline handling: answer metadata/handshake methods without waking Noteelus
        val cfg = McpSettingsStore(deviceSettingsProvider()).current
        val obj = parsed as? JsonObject
        if (obj != null) {
            val method = obj.str("method")
            val id = obj["id"]
            val params = obj["params"] as? JsonObject ?: JsonObject(emptyMap())
            if (method != null) {
                when (
                    val outcome = handleStaticMcpMethod(
                        method = method,
                        id = id,
                        params = params,
                        appVersion = appVersion,
                        writeEnabled = cfg.writeEnabled,
                        clipboardEnabled = cfg.clipboardEnabled,
                    )
                ) {
                    StaticMcpOutcome.NotificationIgnored -> return null
                    is StaticMcpOutcome.Replied -> return mcpJson.encodeToString(JsonRpcResponse.serializer(), outcome.response)
                    StaticMcpOutcome.NotStatic -> Unit
                }
            }
        }

        // 4. Actual execution call while Noteelus is closed -> check mcp.enabled before silent tray wake-up
        val reqId = obj?.get("id")
        if (!cfg.enabled) {
            return if (reqId == null && parsed !is JsonArray) null else encodeFailure(
                reqId,
                MCP_ERROR_DISABLED,
                "Noteelus MCP server is disabled. Open Noteelus > Settings > MCP to enable it.",
            )
        }

        val woken = wakeAndWaitForServer()
        if (woken != null) {
            lastRuntime = woken
            when (val attempt = proxyToHttp(woken, line, allowRefreshRetry = true)) {
                is ProxyAttempt.Replied -> return attempt.body
                ProxyAttempt.Unreachable -> {
                    lastRuntime = null
                    sessionId = null
                }
            }
        }
        return if (reqId == null && parsed !is JsonArray) null else encodeFailure(
            reqId,
            JSON_RPC_INTERNAL_ERROR,
            "Could not connect to Noteelus MCP server after background launch. Please open Noteelus.",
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

    private fun proxyToHttp(
        info: DesktopMcpRuntimeInfo,
        rawJson: String,
        allowRefreshRetry: Boolean,
    ): ProxyAttempt {
        return try {
            val builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:${info.port}/mcp"))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json; charset=utf-8")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer ${info.token}")
                .POST(HttpRequest.BodyPublishers.ofString(rawJson, StandardCharsets.UTF_8))
            sessionId?.let { builder.header("Mcp-Session-Id", it) }
            val resp = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            resp.headers().firstValue("Mcp-Session-Id").ifPresent { sessionId = it }
            when (resp.statusCode()) {
                202, 204 -> ProxyAttempt.Replied(null)
                200 -> ProxyAttempt.Replied(resp.body().takeIf { it.isNotBlank() })
                401 -> {
                    if (allowRefreshRetry) {
                        val refreshed = readMcpRuntimeInfo(runtimeFile)
                        if (refreshed != null && (refreshed.token != info.token || refreshed.port != info.port)) {
                            lastRuntime = refreshed
                            sessionId = null
                            return proxyToHttp(refreshed, rawJson, allowRefreshRetry = false)
                        }
                    }
                    ProxyAttempt.Replied(
                        encodeFailure(
                            extractId(rawJson),
                            MCP_ERROR_UNAUTHORIZED,
                            "MCP authentication failed. Retry to pick up the refreshed token.",
                        ),
                    )
                }
                else -> ProxyAttempt.Replied(
                    encodeFailure(
                        extractId(rawJson),
                        JSON_RPC_INTERNAL_ERROR,
                        "Noteelus MCP HTTP error ${resp.statusCode()}",
                    ),
                )
            }
        } catch (_: HttpConnectTimeoutException) {
            ProxyAttempt.Unreachable
        } catch (t: HttpTimeoutException) {
            ProxyAttempt.Replied(
                encodeFailure(
                    extractId(rawJson),
                    JSON_RPC_INTERNAL_ERROR,
                    "Timed out waiting for Noteelus MCP server: ${t.message}",
                ),
            )
        } catch (_: IOException) {
            ProxyAttempt.Unreachable
        } catch (t: Throwable) {
            ProxyAttempt.Replied(
                encodeFailure(
                    extractId(rawJson),
                    JSON_RPC_INTERNAL_ERROR,
                    "Failed to reach Noteelus MCP server: ${t.message}",
                ),
            )
        }
    }

    private fun encodeFailure(id: kotlinx.serialization.json.JsonElement?, code: Int, message: String): String =
        mcpJson.encodeToString(JsonRpcResponse.serializer(), jsonRpcFailure(id, code, message))

    private fun extractId(rawJson: String) =
        runCatching { (mcpJson.parseToJsonElement(rawJson) as? JsonObject)?.get("id") }.getOrNull()
}

fun runMcpStdioBridge(): Int = DesktopMcpStdioBridge().runLoop()

internal fun resolveNoteelusExecutablePath(): String? = resolveNoteelusExecutablePath(
    appImageEnv = System.getenv("APPIMAGE"),
    currentCommand = runCatching { ProcessHandle.current().info().command().orElse(null) }.getOrNull(),
    localAppDataEnv = System.getenv("LOCALAPPDATA"),
    programFilesEnv = System.getenv("ProgramFiles"),
)

internal fun resolveNoteelusExecutablePath(
    appImageEnv: String?,
    currentCommand: String?,
    localAppDataEnv: String? = null,
    programFilesEnv: String? = null,
): String? {
    // 1. Linux AppImage outer binary (ProcessHandle points to the ephemeral /tmp/.mount_* path)
    val appImagePath = appImageEnv?.trim()?.takeIf { it.isNotEmpty() }
    if (appImagePath != null) {
        val appImageFile = File(appImagePath)
        if (appImageFile.isFile) return appImageFile.absolutePath
    }
    // 2. Packaged native launcher (macOS .app, Windows .exe, Linux .deb/binary)
    if (!currentCommand.isNullOrBlank()) {
        val file = File(currentCommand)
        val nameLower = file.name.lowercase()
        if (nameLower != "java" && nameLower != "java.exe" && nameLower != "javaw.exe" && file.isFile) {
            return file.absolutePath
        }
    }
    // 3. Installed macOS bundle fallback
    val macApp = File("/Applications/Noteelus.app/Contents/MacOS/Noteelus")
    if (macApp.isFile && macApp.canExecute()) return macApp.absolutePath
    // 4. Installed Windows fallback
    if (!localAppDataEnv.isNullOrBlank()) {
        val winExe = File(localAppDataEnv, "Programs/Noteelus/Noteelus.exe")
        if (winExe.isFile) return winExe.absolutePath
    }
    if (!programFilesEnv.isNullOrBlank()) {
        val winExe = File(programFilesEnv, "Noteelus/Noteelus.exe")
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
