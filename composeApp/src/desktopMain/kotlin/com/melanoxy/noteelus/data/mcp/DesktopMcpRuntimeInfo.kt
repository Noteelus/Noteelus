package com.melanoxy.noteelus.data.mcp

import com.melanoxy.noteelus.data.services.NoteeKeyStore
import com.melanoxy.noteelus.core.notee.NoteeKey
import kotlinx.serialization.Serializable
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission
import java.security.MessageDigest
import java.security.SecureRandom

const val MCP_RUNTIME_FILE_NAME = "mcp-server.json"

@Serializable
data class DesktopMcpRuntimeInfo(
    val port: Int,
    val token: String,
    val pid: Long,
    val url: String,
)

internal fun generateMcpBearerToken(): String {
    val bytes = ByteArray(32)
    SecureRandom().nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
}

internal fun maskMcpToken(token: String): String {
    if (token.length <= 10) return "••••••••"
    return "${token.take(6)}••••••${token.takeLast(4)}"
}

internal fun constantTimeEquals(a: String, b: String): Boolean =
    MessageDigest.isEqual(
        a.toByteArray(StandardCharsets.UTF_8),
        b.toByteArray(StandardCharsets.UTF_8),
    )

internal fun writeTextAtomically(target: File, content: String, ownerOnly: Boolean = false) {
    target.parentFile?.mkdirs()
    val ownerPerms = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
    val tmpPath = if (ownerOnly) {
        runCatching {
            Files.createTempFile(
                target.parentFile.toPath(),
                "${target.name}.",
                ".tmp",
                java.nio.file.attribute.PosixFilePermissions.asFileAttribute(ownerPerms),
            )
        }.getOrElse {
            Files.createTempFile(target.parentFile.toPath(), "${target.name}.", ".tmp")
        }
    } else {
        File(target.parentFile, "${target.name}.noteelus.tmp").toPath()
    }
    val tmp = tmpPath.toFile()
    Files.write(tmpPath, content.toByteArray(StandardCharsets.UTF_8))
    if (ownerOnly) {
        runCatching { Files.setPosixFilePermissions(tmpPath, ownerPerms) }
    }
    try {
        try {
            Files.move(
                tmp.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    } catch (e: Throwable) {
        runCatching { tmp.delete() }
        throw e
    }
    if (ownerOnly) {
        runCatching { Files.setPosixFilePermissions(target.toPath(), ownerPerms) }
    }
}

internal fun writeMcpRuntimeInfo(file: File, info: DesktopMcpRuntimeInfo) {
    val payload = mcpJson.encodeToString(DesktopMcpRuntimeInfo.serializer(), info)
    writeTextAtomically(file, payload, ownerOnly = true)
}

internal fun readMcpRuntimeInfo(file: File): DesktopMcpRuntimeInfo? {
    if (!file.isFile) return null
    return runCatching {
        mcpJson.decodeFromString(DesktopMcpRuntimeInfo.serializer(), file.readText(StandardCharsets.UTF_8))
    }.getOrNull()?.takeIf { it.port in 1..65535 && it.token.isNotBlank() }
}

class DesktopMcpTokenStore(
    private val keyStore: NoteeKeyStore,
) {
    fun getOrCreateToken(): String {
        val existing = runCatching { keyStore.keyOf(MCP_TOKEN_KEY)?.secret }.getOrNull()?.trim()
        if (!existing.isNullOrEmpty() && existing.length >= 32) return existing
        return regenerateToken()
    }

    fun regenerateToken(): String {
        val fresh = generateMcpBearerToken()
        runCatching { keyStore.save(MCP_TOKEN_KEY, NoteeKey(host = "127.0.0.1", secret = fresh)) }
        return fresh
    }
}
