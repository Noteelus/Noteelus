package com.melanoxy.noteelus.data.comictranslation

import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

internal actual fun createPlatformTranslationByteStore(baseDirPath: String): TranslationByteStore =
    OkioTranslationByteStore(baseDirPath.toPath())

private class OkioTranslationByteStore(
    private val baseDir: Path,
    private val fs: FileSystem = FileSystem.SYSTEM,
) : TranslationByteStore {

    private fun resolveSafe(relativePath: String): Path? {
        val clean = relativePath.trim('/').replace('\\', '/')
        if (clean.isEmpty()) return baseDir
        val segments = clean.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." || ':' in it }) return null
        return segments.fold(baseDir) { acc, seg -> acc / seg }
    }

    override suspend fun readBytes(relativePath: String): ByteArray? {
        val target = resolveSafe(relativePath) ?: return null
        return runCatching {
            if (!fs.exists(target)) return null
            val meta = fs.metadataOrNull(target) ?: return null
            if (!meta.isRegularFile) return null
            fs.read(target) { readByteArray() }
        }.getOrNull()
    }

    override suspend fun writeBytesAtomic(relativePath: String, data: ByteArray) {
        val target = resolveSafe(relativePath)
            ?: throw IllegalArgumentException("Invalid translation path: $relativePath")
        val parent = target.parent ?: baseDir
        fs.createDirectories(parent)
        val tmp = parent / "${target.name}.part"
        try {
            fs.write(tmp) { write(data) }
            fs.atomicMove(tmp, target)
        } catch (t: Throwable) {
            runCatching { fs.delete(tmp, mustExist = false) }
            // Fallback for filesystems where atomicMove cannot replace an existing file.
            runCatching {
                fs.write(tmp) { write(data) }
                fs.delete(target, mustExist = false)
                fs.atomicMove(tmp, target)
            }.getOrElse {
                runCatching { fs.delete(tmp, mustExist = false) }
                throw t
            }
        }
    }

    override suspend fun deletePath(relativePath: String) {
        val target = resolveSafe(relativePath) ?: return
        runCatching {
            if (fs.exists(target)) {
                fs.deleteRecursively(target, mustExist = false)
            }
        }
    }

    override suspend fun listChildren(relativeDir: String): List<String> {
        val target = resolveSafe(relativeDir) ?: return emptyList()
        return runCatching {
            if (!fs.exists(target)) return emptyList()
            fs.list(target).map { it.name }.sorted()
        }.getOrDefault(emptyList())
    }

    override suspend fun totalSizeBytes(relativeDir: String): Long {
        val target = resolveSafe(relativeDir) ?: return 0L
        return runCatching {
            if (!fs.exists(target)) return 0L
            fs.listRecursively(target).sumOf { p ->
                val m = fs.metadataOrNull(p)
                if (m?.isRegularFile == true) m.size ?: 0L else 0L
            }
        }.getOrDefault(0L)
    }
}
