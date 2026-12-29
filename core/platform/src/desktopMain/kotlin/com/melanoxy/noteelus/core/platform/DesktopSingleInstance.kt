package com.melanoxy.noteelus.core.platform

import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.security.SecureRandom
import kotlin.concurrent.thread

private const val IPC_CONNECT_TIMEOUT_MS = 1_500
private const val IPC_READ_TIMEOUT_MS = 2_000
private const val IPC_MAX_LINES = 100
private const val IPC_OPEN_PREFIX = "OPEN "
private const val IPC_FOCUS = "FOCUS"
private const val IPC_END = "END"
private const val IPC_OK = "OK"

fun extractFileArguments(args: Array<String>): List<File> {
    if (args.isEmpty()) return emptyList()
    val seen = LinkedHashSet<String>()
    val result = mutableListOf<File>()
    for (raw in args) {
        if (raw.isBlank() || raw.startsWith("-")) continue
        val file = File(raw).absoluteFile
        if (file.isFile && seen.add(file.path)) {
            result += file
        }
    }
    return result
}

class DesktopSingleInstanceServer internal constructor(
    private val ipcFile: File,
    private val onIncoming: (List<File>) -> Unit,
    private val serverSocket: ServerSocket,
) : AutoCloseable {

    constructor(
        ipcFile: File,
        onIncoming: (List<File>) -> Unit,
    ) : this(
        ipcFile = ipcFile,
        onIncoming = onIncoming,
        serverSocket = ServerSocket(0, 16, InetAddress.getLoopbackAddress()),
    )

    private val token = generateToken()
    @Volatile private var closed = false
    @Volatile private var acceptThread: Thread? = null

    val port: Int get() = serverSocket.localPort

    init {
        writeIpcFile()
        acceptThread = thread(isDaemon = true, name = "NoteelusSingleInstanceIpc") {
            acceptLoop()
        }
    }

    private fun writeIpcFile() {
        ipcFile.parentFile?.mkdirs()
        val ownerPerms = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
        val tmpPath = runCatching {
            Files.createTempFile(
                ipcFile.parentFile.toPath(),
                "ipc-",
                ".tmp",
                java.nio.file.attribute.PosixFilePermissions.asFileAttribute(ownerPerms),
            )
        }.getOrElse {
            Files.createTempFile(ipcFile.parentFile.toPath(), "ipc-", ".tmp")
        }
        Files.write(tmpPath, "$port\n$token\n".toByteArray(StandardCharsets.UTF_8))
        Files.move(
            tmpPath,
            ipcFile.toPath(),
            java.nio.file.StandardCopyOption.REPLACE_EXISTING,
        )
        runCatching { Files.setPosixFilePermissions(ipcFile.toPath(), ownerPerms) }
    }

    private fun acceptLoop() {
        var consecutiveFailures = 0
        while (!closed && !serverSocket.isClosed && !Thread.currentThread().isInterrupted) {
            val socket = try {
                serverSocket.accept()
            } catch (t: Throwable) {
                if (t is InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
                if (closed || serverSocket.isClosed || Thread.currentThread().isInterrupted) break
                consecutiveFailures = (consecutiveFailures + 1).coerceAtMost(20)
                val backoffMs = (50L * consecutiveFailures).coerceAtMost(1_000L)
                try {
                    Thread.sleep(backoffMs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
                if (closed || serverSocket.isClosed) break
                continue
            }
            consecutiveFailures = 0
            handleConnection(socket)
        }
    }

    private fun handleConnection(socket: Socket) {
        try {
            socket.use { client ->
                client.soTimeout = IPC_READ_TIMEOUT_MS
                val reader = BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))
                val incomingToken = reader.readLine() ?: return
                val tokenMatch = java.security.MessageDigest.isEqual(
                    incomingToken.toByteArray(StandardCharsets.UTF_8),
                    token.toByteArray(StandardCharsets.UTF_8),
                )
                if (!tokenMatch) return

                val files = mutableListOf<File>()
                val seen = HashSet<String>()
                var lines = 0
                while (lines < IPC_MAX_LINES) {
                    val line = reader.readLine() ?: break
                    lines++
                    if (line == IPC_END) break
                    if (line == IPC_FOCUS) continue
                    if (line.startsWith(IPC_OPEN_PREFIX)) {
                        val path = line.removePrefix(IPC_OPEN_PREFIX)
                        val file = File(path).absoluteFile
                        if (file.isFile && seen.add(file.path)) {
                            files += file
                        }
                    }
                }
                val writer = OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8)
                writer.write("$IPC_OK\n")
                writer.flush()
                onIncoming(files)
            }
        } catch (_: SocketTimeoutException) {
            // Ignore stalled local connections
        } catch (_: Throwable) {
            // Keep server alive on malformed local requests
        }
    }

    override fun close() {
        closed = true
        runCatching { serverSocket.close() }
        runCatching { ipcFile.delete() }
        acceptThread?.interrupt()
    }

    private fun generateToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

fun tryForwardToRunningInstance(ipcFile: File, files: List<File>): Boolean {
    if (!ipcFile.isFile) return false
    val lines = runCatching { ipcFile.readLines(StandardCharsets.UTF_8) }.getOrNull() ?: return false
    val port = lines.getOrNull(0)?.trim()?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return false
    val token = lines.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() } ?: return false

    return try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), IPC_CONNECT_TIMEOUT_MS)
            socket.soTimeout = IPC_READ_TIMEOUT_MS
            val writer = OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8)
            writer.write("$token\n")
            if (files.isEmpty()) {
                writer.write("$IPC_FOCUS\n")
            } else {
                files.forEach { file ->
                    writer.write("$IPC_OPEN_PREFIX${file.absolutePath}\n")
                }
            }
            writer.write("$IPC_END\n")
            writer.flush()

            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))
            reader.readLine() == IPC_OK
        }
    } catch (_: Throwable) {
        false
    }
}
