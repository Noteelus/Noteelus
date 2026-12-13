package com.melanoxy.noteelus.data.mcp

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private const val MAX_REQUEST_BODY_BYTES = 2 * 1024 * 1024 // 2 MiB JSON-RPC payload ceiling

/**
 * Loopback-only Streamable HTTP MCP server built on the bundled `jdk.httpserver`.
 * Enforces:
 * - Strict `127.0.0.1` bind
 * - Strict `Host` header check (DNS-rebinding defense)
 * - Strict `Origin` header check (browser CSRF defense)
 * - Constant-time `Authorization: Bearer <token>` authentication
 */
class DesktopMcpHttpServer(
    private val engine: McpServerEngine,
    private val preferredPort: Int,
    @Volatile private var bearerToken: String,
    private val runtimeFile: File?,
) : Closeable {

    private val closed = AtomicBoolean(false)
    private val sessions = ConcurrentHashMap.newKeySet<String>()
    private val executor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "noteelus-mcp-http").apply { isDaemon = true }
    }
    private val server: HttpServer = bindLoopback(preferredPort).apply {
        executor = this@DesktopMcpHttpServer.executor
        createContext("/mcp", ::handleMcp)
        createContext("/health", ::handleHealth)
        start()
    }

    val port: Int = server.address.port
    val url: String = "http://127.0.0.1:$port/mcp"
    val isRunning: Boolean get() = !closed.get()

    init {
        publishRuntimeFile()
    }

    fun updateToken(newToken: String) {
        bearerToken = newToken
        sessions.clear()
        publishRuntimeFile()
    }

    private fun publishRuntimeFile() {
        val file = runtimeFile ?: return
        runCatching {
            writeMcpRuntimeInfo(
                file,
                DesktopMcpRuntimeInfo(
                    port = port,
                    token = bearerToken,
                    pid = ProcessHandle.current().pid(),
                    url = url,
                ),
            )
        }
    }

    private fun bindLoopback(preferred: Int): HttpServer {
        val loopback = InetAddress.getLoopbackAddress()
        if (preferred in 1024..65535) {
            try {
                return HttpServer.create(InetSocketAddress(loopback, preferred), 32)
            } catch (_: IOException) {
                // Port busy — fall back cleanly to an ephemeral loopback port
            }
        }
        return HttpServer.create(InetSocketAddress(loopback, 0), 32)
    }

    private fun handleHealth(exchange: HttpExchange) {
        try {
            if (!checkSecurityHeaders(exchange)) return
            if (!exchange.requestMethod.equals("GET", ignoreCase = true)) {
                sendEmpty(exchange, 405)
                return
            }
            val body = mcpJson.encodeToString(
                kotlinx.serialization.json.JsonObject.serializer(),
                buildJsonObject {
                    put("ok", true)
                    put("port", port)
                    put("pid", ProcessHandle.current().pid())
                },
            )
            sendJson(exchange, 200, body)
        } catch (_: Throwable) {
            runCatching { sendEmpty(exchange, 500) }
        } finally {
            runCatching { exchange.close() }
        }
    }

    private fun handleMcp(exchange: HttpExchange) {
        try {
            if (closed.get()) {
                sendEmpty(exchange, 503)
                return
            }
            if (!checkSecurityHeaders(exchange)) return

            when (exchange.requestMethod.uppercase()) {
                "OPTIONS" -> {
                    exchange.responseHeaders.set("Allow", "POST, DELETE")
                    sendEmpty(exchange, 204)
                }
                "DELETE" -> {
                    exchange.requestHeaders.getFirst("Mcp-Session-Id")?.let { sessions.remove(it) }
                    sendEmpty(exchange, 204)
                }
                "GET" -> {
                    exchange.responseHeaders.set("Allow", "POST, DELETE")
                    sendEmpty(exchange, 405)
                }
                "POST" -> handlePostMcp(exchange)
                else -> {
                    exchange.responseHeaders.set("Allow", "POST, DELETE")
                    sendEmpty(exchange, 405)
                }
            }
        } catch (_: IOException) {
            // Client disconnected mid-response
        } catch (t: Throwable) {
            val err = mcpJson.encodeToString(
                JsonRpcResponse.serializer(),
                jsonRpcFailure(null, JSON_RPC_INTERNAL_ERROR, t.message ?: "Internal server error"),
            )
            runCatching { sendJson(exchange, 500, err) }
        } finally {
            runCatching { exchange.close() }
        }
    }

    private fun handlePostMcp(exchange: HttpExchange) {
        val rawBytes = readBodyBounded(exchange, MAX_REQUEST_BODY_BYTES)
        if (rawBytes == null) {
            val err = mcpJson.encodeToString(
                JsonRpcResponse.serializer(),
                jsonRpcFailure(null, JSON_RPC_INVALID_REQUEST, "Request payload exceeds 2 MiB limit"),
            )
            sendJson(exchange, 413, err)
            return
        }
        val bodyText = rawBytes.toString(StandardCharsets.UTF_8)
        val incomingSession = exchange.requestHeaders.getFirst("Mcp-Session-Id")?.trim()?.takeIf { it.isNotEmpty() }
        val responseJson = runBlocking { engine.handleRawJson(bodyText) }

        val sessionId = incomingSession ?: if (bodyText.contains("\"initialize\"")) {
            UUID.randomUUID().toString().also { sessions.add(it) }
        } else null
        if (sessionId != null) {
            sessions.add(sessionId)
            exchange.responseHeaders.set("Mcp-Session-Id", sessionId)
        }

        if (responseJson == null) {
            sendEmpty(exchange, 202)
        } else {
            sendJson(exchange, 200, responseJson)
        }
    }

    private fun checkSecurityHeaders(exchange: HttpExchange): Boolean {
        // 1. Validate Host header against loopback only (prevents DNS rebinding)
        val host = exchange.requestHeaders.getFirst("Host")?.trim()
        if (!isLoopbackHost(host)) {
            sendJson(exchange, 403, """{"error":"Forbidden host header"}""")
            return false
        }
        // 2. Validate Origin header if present (prevents cross-origin browser requests)
        val origin = exchange.requestHeaders.getFirst("Origin")?.trim()
        if (!origin.isNullOrEmpty() && !isLoopbackOrigin(origin)) {
            sendJson(exchange, 403, """{"error":"Forbidden origin"}""")
            return false
        }
        // 3. Validate Authorization: Bearer <token>
        val auth = exchange.requestHeaders.getFirst("Authorization")?.trim().orEmpty()
        val provided = if (auth.startsWith("Bearer ", ignoreCase = true)) {
            auth.substring(7).trim()
        } else {
            ""
        }
        val expected = bearerToken
        if (provided.isEmpty() || !constantTimeEquals(provided, expected)) {
            exchange.responseHeaders.set("WWW-Authenticate", "Bearer realm=\"Noteelus MCP\"")
            sendJson(exchange, 401, """{"error":"Unauthorized"}""")
            return false
        }
        return true
    }

    private fun readBodyBounded(exchange: HttpExchange, maxBytes: Int): ByteArray? {
        val declaredLen = exchange.requestHeaders.getFirst("Content-Length")?.toLongOrNull()
        if (declaredLen != null && declaredLen > maxBytes) return null
        val input = exchange.requestBody
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun sendJson(exchange: HttpExchange, status: Int, json: String) {
        val bytes = json.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", "application/json; charset=utf-8")
        exchange.responseHeaders.set("Cache-Control", "no-store")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun sendEmpty(exchange: HttpExchange, status: Int) {
        exchange.responseHeaders.set("Cache-Control", "no-store")
        exchange.sendResponseHeaders(status, -1)
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { server.stop(0) }
        runCatching { executor.shutdownNow() }
        val file = runtimeFile
        if (file != null) {
            // Only remove mcp-server.json if it still points to our own PID & port
            val current = readMcpRuntimeInfo(file)
            if (current == null || (current.pid == ProcessHandle.current().pid() && current.port == port)) {
                runCatching { file.delete() }
            }
        }
    }

    companion object {
        internal fun isLoopbackHost(hostHeader: String?): Boolean {
            if (hostHeader.isNullOrBlank()) return false
            val h = hostHeader.lowercase()
            val hostOnly = when {
                h.startsWith("[") -> h.substringBefore(']') + "]"
                else -> h.substringBefore(':')
            }
            return hostOnly == "127.0.0.1" || hostOnly == "localhost" || hostOnly == "[::1]"
        }

        internal fun isLoopbackOrigin(originHeader: String): Boolean {
            val o = originHeader.lowercase()
            return o == "http://127.0.0.1" || o.startsWith("http://127.0.0.1:") ||
                o == "http://localhost" || o.startsWith("http://localhost:") ||
                o == "http://[::1]" || o.startsWith("http://[::1]:") ||
                o == "https://127.0.0.1" || o.startsWith("https://127.0.0.1:") ||
                o == "https://localhost" || o.startsWith("https://localhost:")
        }
    }
}
