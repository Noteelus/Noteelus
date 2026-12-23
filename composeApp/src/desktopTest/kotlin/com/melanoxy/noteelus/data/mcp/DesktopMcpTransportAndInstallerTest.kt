package com.melanoxy.noteelus.data.mcp

import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.services.FolderFileStorageManager
import com.melanoxy.noteelus.data.services.NoteVersionHistoryStore
import com.melanoxy.noteelus.ui.theme.AppearanceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopMcpTransportAndInstallerTest {

    private fun buildMinimalEngine(tempDir: File, settings: InMemoryDeviceSettings): Pair<McpServerEngine, () -> Unit> {
        val db = inMemoryNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val storage = FolderFileStorageManager(File(tempDir, "files").apply { mkdirs() })
        val versionHistory = NoteVersionHistoryStore(storage)
        val repo = NoteRepositoryImp(
            folderDao = db.folderDao(),
            noteDao = db.noteDao(),
            explorerOrderDao = db.explorerOrderDao(),
            trashDao = db.trashDao(),
            containerDao = db.containerDao(),
            applicationScope = scope,
            appearanceState = AppearanceState(),
            fileStorageManager = storage,
            spaceDao = db.spaceDao(),
            noteVersionHistoryStore = versionHistory,
        )
        runBlocking { repo.ensureDefaultSpace("Perso") }
        val store = McpSettingsStore(settings).apply { setEnabled(true) }
        val engine = McpServerEngine(
            noteRepository = repo,
            containerDao = db.containerDao(),
            documentFileDao = db.documentFileDao(),
            agendaRepository = null,
            versionHistoryStore = versionHistory,
            settingsStore = store,
            appVersion = "1.0.182-test",
        )
        return engine to {
            scope.cancel()
            db.close()
        }
    }

    @Test
    fun httpServerEnforcesBearerAuthOriginHeaderAndServesStreamableHttp() {
        val tempDir = Files.createTempDirectory("noteelus-mcp-http").toFile()
        val settings = InMemoryDeviceSettings()
        val (engine, cleanup) = buildMinimalEngine(tempDir, settings)
        val runtimeFile = File(tempDir, MCP_RUNTIME_FILE_NAME)
        val token = generateMcpBearerToken()
        val server = DesktopMcpHttpServer(
            engine = engine,
            preferredPort = 0, // ephemeral loopback port
            bearerToken = token,
            runtimeFile = runtimeFile,
        )
        try {
            val client = HttpClient.newHttpClient()
            val initBody = """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26"}}"""

            // 1. Missing Bearer token -> 401
            val unauth = client.send(
                HttpRequest.newBuilder(URI.create(server.url))
                    .POST(HttpRequest.BodyPublishers.ofString(initBody))
                    .build(),
                HttpResponse.BodyHandlers.ofString(),
            )
            assertEquals(401, unauth.statusCode())

            // 2. Non-loopback Origin -> 403
            val badOrigin = client.send(
                HttpRequest.newBuilder(URI.create(server.url))
                    .header("Authorization", "Bearer $token")
                    .header("Origin", "https://evil.example.com")
                    .POST(HttpRequest.BodyPublishers.ofString(initBody))
                    .build(),
                HttpResponse.BodyHandlers.ofString(),
            )
            assertEquals(403, badOrigin.statusCode())

            // 3. Valid Bearer -> 200 with Mcp-Session-Id
            val ok = client.send(
                HttpRequest.newBuilder(URI.create(server.url))
                    .header("Authorization", "Bearer $token")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(initBody))
                    .build(),
                HttpResponse.BodyHandlers.ofString(),
            )
            assertEquals(200, ok.statusCode())
            assertTrue(ok.headers().firstValue("Mcp-Session-Id").isPresent)
            val parsed = mcpJson.parseToJsonElement(ok.body()).jsonObject
            assertEquals("noteelus", parsed["result"]!!.jsonObject["serverInfo"]!!.jsonObject["name"]!!.jsonPrimitive.content)

            // 4. Notification -> 202 Accepted
            val notif = client.send(
                HttpRequest.newBuilder(URI.create(server.url))
                    .header("Authorization", "Bearer $token")
                    .POST(HttpRequest.BodyPublishers.ofString("""{"jsonrpc":"2.0","method":"notifications/initialized"}"""))
                    .build(),
                HttpResponse.BodyHandlers.ofString(),
            )
            assertEquals(202, notif.statusCode())

            // 5. Health check -> 200
            val health = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:${server.port}/health"))
                    .header("Authorization", "Bearer $token")
                    .GET()
                    .build(),
                HttpResponse.BodyHandlers.ofString(),
            )
            assertEquals(200, health.statusCode())

            // 6. Token rotation immediately revokes old token
            val rotated = generateMcpBearerToken()
            server.updateToken(rotated)
            val revoked = client.send(
                HttpRequest.newBuilder(URI.create(server.url))
                    .header("Authorization", "Bearer $token")
                    .POST(HttpRequest.BodyPublishers.ofString(initBody))
                    .build(),
                HttpResponse.BodyHandlers.ofString(),
            )
            assertEquals(401, revoked.statusCode())
            assertEquals(rotated, readMcpRuntimeInfo(runtimeFile)?.token)

            // 7. Strict Host & Origin URI validation blocks userinfo/suffix spoofing and allows IPv6 loopback
            assertTrue(DesktopMcpHttpServer.isLoopbackHost("127.0.0.1:41731"))
            assertTrue(DesktopMcpHttpServer.isLoopbackHost("localhost"))
            assertTrue(DesktopMcpHttpServer.isLoopbackHost("[::1]:41731"))
            assertFalse(DesktopMcpHttpServer.isLoopbackHost("127.0.0.1:80@evil.com"))
            assertFalse(DesktopMcpHttpServer.isLoopbackHost("[::1]evil.com"))
            assertTrue(DesktopMcpHttpServer.isLoopbackOrigin("https://[::1]:41731"))
            assertTrue(DesktopMcpHttpServer.isLoopbackOrigin("http://localhost:41731"))
            assertFalse(DesktopMcpHttpServer.isLoopbackOrigin("http://localhost:80@evil.com"))
            assertFalse(DesktopMcpHttpServer.isLoopbackOrigin("http://127.0.0.1.evil.com"))
            assertFalse(DesktopMcpHttpServer.isLoopbackOrigin("http://localhost:41731/path"))
        } finally {
            server.close()
            cleanup()
            assertFalse(runtimeFile.exists(), "mcp-server.json should be cleaned up on close")
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun stdioBridgeAnswersOfflineHandshakeAndWakesSilentlyOnFirstToolCall() {
        val tempDir = Files.createTempDirectory("noteelus-mcp-stdio").toFile()
        val settings = InMemoryDeviceSettings()
        val (engine, cleanup) = buildMinimalEngine(tempDir, settings)
        val runtimeFile = File(tempDir, MCP_RUNTIME_FILE_NAME)
        val wakeCount = AtomicInteger(0)
        var lazyServer: DesktopMcpHttpServer? = null

        try {
            // Start with MCP disabled in settings
            settings.setBoolean(McpSettingKeys.ENABLED, false)
            val bridge = DesktopMcpStdioBridge(
                runtimeFile = runtimeFile,
                deviceSettingsProvider = { settings },
                wakeLauncher = {
                    wakeCount.incrementAndGet()
                    lazyServer = DesktopMcpHttpServer(
                        engine = engine,
                        preferredPort = 0,
                        bearerToken = generateMcpBearerToken(),
                        runtimeFile = runtimeFile,
                    )
                    true
                },
                appVersion = "1.0.182-test",
                wakeTimeoutMs = 3_000L,
            )

            // Offline initialize & tools/list succeed WITHOUT waking Noteelus
            val initOut = bridge.handleLine("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26"}}""")
            assertNotNull(initOut)
            assertTrue("noteelus" in initOut)
            val listOut = bridge.handleLine("""{"jsonrpc":"2.0","id":2,"method":"tools/list"}""")
            assertNotNull(listOut)
            assertTrue("read_note" in listOut)
            assertNull(bridge.handleLine("""{"jsonrpc":"2.0","method":"notifications/initialized"}"""))
            assertEquals(0, wakeCount.get(), "Offline handshake/discovery must not spawn Noteelus")

            // Tool call while MCP disabled returns MCP_ERROR_DISABLED without spawning Noteelus
            val disabledOut = bridge.handleLine("""{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"get_workspace_tree","arguments":{}}}""")
            assertNotNull(disabledOut)
            val disabledErrCode = mcpJson.parseToJsonElement(disabledOut).jsonObject["error"]!!.jsonObject["code"]!!.jsonPrimitive.content.toInt()
            assertEquals(MCP_ERROR_DISABLED, disabledErrCode)
            assertEquals(0, wakeCount.get())

            // Enable MCP -> first tool call silently wakes server and returns live result
            settings.setBoolean(McpSettingKeys.ENABLED, true)
            val callOut = bridge.handleLine("""{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"get_workspace_tree","arguments":{}}}""")
            assertNotNull(callOut)
            assertEquals(1, wakeCount.get())
            val resultJson = mcpJson.parseToJsonElement(callOut).jsonObject["result"]!!.jsonObject
            val bodyText = resultJson["content"]!!.jsonArray.first().jsonObject["text"]!!.jsonPrimitive.content
            assertTrue("Perso" in bodyText)

            // Rotate server token while bridge has cached the old token -> bridge transparently recovers from 401
            lazyServer!!.updateToken(generateMcpBearerToken())
            val afterRotateOut = bridge.handleLine("""{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"get_workspace_tree","arguments":{}}}""")
            assertNotNull(afterRotateOut)
            val afterRotateObj = mcpJson.parseToJsonElement(afterRotateOut).jsonObject
            assertNull(afterRotateObj["error"], "Bridge must recover from 401 after token rotation: $afterRotateOut")
            assertEquals(1, wakeCount.get(), "Token rotation recovery must not spawn a second Noteelus process")
        } finally {
            lazyServer?.close()
            cleanup()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun clientInstallerPreservesExistingJsonServersAndHandlesUninstallCleanly() {
        val homeDir = Files.createTempDirectory("noteelus-mcp-installer").toFile()
        try {
            val installer = DesktopMcpClientInstaller(
                homeDir = homeDir,
                os = DesktopOsKind.MAC,
                executableResolver = { "/Applications/Noteelus.app/Contents/MacOS/Noteelus" },
            )
            // Seed an existing ~/.claude.json with unrelated keys + another MCP server
            val claudeFile = installer.configFileFor(McpClientApp.CLAUDE_CODE)
            claudeFile.writeText(
                """
                {
                  "theme": "dark",
                  "mcpServers": {
                    "github": { "command": "gh-mcp" }
                  }
                }
                """.trimIndent(),
                StandardCharsets.UTF_8,
            )

            val installRes = installer.install(McpClientApp.CLAUDE_CODE)
            assertTrue(installRes.isSuccess)
            val afterInstall = mcpJson.parseToJsonElement(claudeFile.readText()).jsonObject
            assertEquals("dark", afterInstall["theme"]!!.jsonPrimitive.content)
            val servers = afterInstall["mcpServers"]!!.jsonObject
            assertTrue("github" in servers, "Existing MCP servers must be preserved")
            val noteelus = servers["noteelus"]!!.jsonObject
            assertEquals("/Applications/Noteelus.app/Contents/MacOS/Noteelus", noteelus["command"]!!.jsonPrimitive.content)
            assertEquals(listOf("--mcp"), noteelus["args"]!!.jsonArray.map { it.jsonPrimitive.content })

            val inspected = installer.inspect(McpClientApp.CLAUDE_CODE)
            assertTrue(inspected.installed)
            assertFalse(inspected.needsUpdate)

            val uninstallRes = installer.uninstall(McpClientApp.CLAUDE_CODE)
            assertTrue(uninstallRes.isSuccess)
            val afterUninstall = mcpJson.parseToJsonElement(claudeFile.readText()).jsonObject
            assertEquals("dark", afterUninstall["theme"]!!.jsonPrimitive.content)
            assertTrue("github" in afterUninstall["mcpServers"]!!.jsonObject)
            assertFalse("noteelus" in afterUninstall["mcpServers"]!!.jsonObject)

            // Verify HTTP & stdio snippets
            val httpSnippet = installer.buildHttpConfigSnippet("http://127.0.0.1:41731/mcp", "tok123")
            assertTrue("Bearer tok123" in httpSnippet && "http://127.0.0.1:41731/mcp" in httpSnippet)
            val stdioSnippet = installer.buildStdioConfigSnippet()
            assertTrue("--mcp" in stdioSnippet)
        } finally {
            homeDir.deleteRecursively()
        }
    }

    @Test
    fun resolveExecutablePrefersAppImageAndLinuxClaudeUsesXdgConfigHome() {
        val tempDir = Files.createTempDirectory("noteelus-mcp-linux").toFile()
        try {
            val appImage = File(tempDir, "Noteelus-1.0.254-linux-x86_64.AppImage").apply { writeText("bin") }
            val ephemeral = File(tempDir, "mount_point").apply { writeText("mount") }
            assertEquals(
                appImage.absolutePath,
                resolveNoteelusExecutablePath(appImage.absolutePath, ephemeral.absolutePath),
            )
            assertEquals(
                ephemeral.absolutePath,
                resolveNoteelusExecutablePath(File(tempDir, "missing.AppImage").absolutePath, ephemeral.absolutePath),
            )

            val xdgConfig = File(tempDir, "xdg-cfg")
            val linuxInstaller = DesktopMcpClientInstaller(
                homeDir = tempDir,
                xdgConfigHomeDir = xdgConfig,
                os = DesktopOsKind.LINUX,
                executableResolver = { appImage.absolutePath },
            )
            assertEquals(
                File(xdgConfig, "Claude/claude_desktop_config.json"),
                linuxInstaller.configFileFor(McpClientApp.CLAUDE_DESKTOP),
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun geminiCliAndGeminiAppDetectionAndInstallBehavior() {
        val tempDir = Files.createTempDirectory("noteelus-mcp-gemini").toFile()
        try {
            val homeDir = File(tempDir, "home").apply { mkdirs() }
            val appsDir = File(tempDir, "Applications").apply { mkdirs() }

            // 1. Only Antigravity directories under ~/.gemini exist -> Antigravity detected, Gemini CLI NOT detected.
            File(homeDir, ".gemini/config").mkdirs()
            File(homeDir, ".gemini/antigravity").mkdirs()
            val installerNoGemini = DesktopMcpClientInstaller(
                homeDir = homeDir,
                os = DesktopOsKind.MAC,
                applicationsDir = appsDir,
                commandExists = { false },
                executableResolver = { "/Applications/Noteelus.app/Contents/MacOS/Noteelus" },
            )
            assertTrue(installerNoGemini.inspect(McpClientApp.ANTIGRAVITY).detected)
            assertFalse(installerNoGemini.inspect(McpClientApp.GEMINI_CLI).detected)
            assertFalse(installerNoGemini.inspect(McpClientApp.GEMINI_APP).detected)

            // 2. Gemini CLI executable on PATH -> Gemini CLI detected.
            val installerWithGeminiCli = DesktopMcpClientInstaller(
                homeDir = homeDir,
                os = DesktopOsKind.MAC,
                applicationsDir = appsDir,
                commandExists = { it == "gemini" },
                executableResolver = { "/Applications/Noteelus.app/Contents/MacOS/Noteelus" },
            )
            assertTrue(installerWithGeminiCli.inspect(McpClientApp.GEMINI_CLI).detected)

            // 3. Install/inspect/uninstall Gemini CLI preserves unrelated keys and other mcpServers.
            val settingsFile = installerNoGemini.configFileFor(McpClientApp.GEMINI_CLI)
            assertEquals(File(homeDir, ".gemini/settings.json"), settingsFile)
            settingsFile.writeText(
                """
                {
                  "selectedAuthType": "oauth-personal",
                  "mcpServers": {
                    "other": { "command": "other-mcp" }
                  }
                }
                """.trimIndent(),
                StandardCharsets.UTF_8,
            )
            assertTrue(installerNoGemini.install(McpClientApp.GEMINI_CLI).isSuccess)
            val afterInstall = mcpJson.parseToJsonElement(settingsFile.readText()).jsonObject
            assertEquals("oauth-personal", afterInstall["selectedAuthType"]!!.jsonPrimitive.content)
            val serversAfterInstall = afterInstall["mcpServers"]!!.jsonObject
            assertTrue("other" in serversAfterInstall)
            val noteelus = serversAfterInstall["noteelus"]!!.jsonObject
            assertEquals("/Applications/Noteelus.app/Contents/MacOS/Noteelus", noteelus["command"]!!.jsonPrimitive.content)
            assertEquals(listOf("--mcp"), noteelus["args"]!!.jsonArray.map { it.jsonPrimitive.content })

            val inspectedCli = installerNoGemini.inspect(McpClientApp.GEMINI_CLI)
            assertTrue(inspectedCli.detected)
            assertTrue(inspectedCli.installed)
            assertFalse(inspectedCli.needsUpdate)

            assertTrue(installerNoGemini.uninstall(McpClientApp.GEMINI_CLI).isSuccess)
            val afterUninstall = mcpJson.parseToJsonElement(settingsFile.readText()).jsonObject
            assertEquals("oauth-personal", afterUninstall["selectedAuthType"]!!.jsonPrimitive.content)
            assertTrue("other" in afterUninstall["mcpServers"]!!.jsonObject)
            assertFalse("noteelus" in afterUninstall["mcpServers"]!!.jsonObject)

            // 4. Gemini.app detection on macOS (Applications/Gemini.app and Application Support dir), no auto-install.
            val geminiAppBundle = File(appsDir, "Gemini.app").apply { mkdirs() }
            val inspectedAppFromBundle = installerNoGemini.inspect(McpClientApp.GEMINI_APP)
            assertTrue(inspectedAppFromBundle.detected)
            assertFalse(inspectedAppFromBundle.installed)
            assertFalse(inspectedAppFromBundle.client.supportsAutoInstall)
            assertTrue(installerNoGemini.install(McpClientApp.GEMINI_APP).isFailure)
            assertTrue(installerNoGemini.uninstall(McpClientApp.GEMINI_APP).isFailure)

            geminiAppBundle.deleteRecursively()
            assertFalse(installerNoGemini.inspect(McpClientApp.GEMINI_APP).detected)
            File(homeDir, "Library/Application Support/com.google.GeminiMacOS").mkdirs()
            assertTrue(installerNoGemini.inspect(McpClientApp.GEMINI_APP).detected)

            // 5. inspectAll() includes GEMINI_APP only on macOS, always includes GEMINI_CLI.
            val macClients = installerNoGemini.inspectAll().map { it.client }
            assertTrue(McpClientApp.GEMINI_CLI in macClients)
            assertTrue(McpClientApp.GEMINI_APP in macClients)

            val linuxClients = DesktopMcpClientInstaller(
                homeDir = homeDir,
                os = DesktopOsKind.LINUX,
                applicationsDir = appsDir,
                commandExists = { false },
            ).inspectAll().map { it.client }
            assertTrue(McpClientApp.GEMINI_CLI in linuxClients)
            assertFalse(McpClientApp.GEMINI_APP in linuxClients)

            val winClients = DesktopMcpClientInstaller(
                homeDir = homeDir,
                os = DesktopOsKind.WINDOWS,
                applicationsDir = appsDir,
                commandExists = { false },
            ).inspectAll().map { it.client }
            assertTrue(McpClientApp.GEMINI_CLI in winClients)
            assertFalse(McpClientApp.GEMINI_APP in winClients)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
