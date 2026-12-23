package com.melanoxy.noteelus.core.platform

import java.io.File
import java.nio.file.Files

object CaptureTempCleanup {
    const val DEFAULT_ORPHAN_GRACE_MS: Long = 10L * 60L * 1000L
    const val DEFAULT_MAX_AGE_MS: Long = 7L * 24L * 60L * 60L * 1000L
    const val DEFAULT_MAX_TOTAL_BYTES: Long = 500L * 1024L * 1024L
    const val DEFAULT_MAX_FILE_COUNT: Int = 50
    const val DEFAULT_STALE_ARTIFACT_AGE_MS: Long = 60L * 60L * 1000L

    fun defaultCaptureTempDir(): File =
        File(System.getProperty("java.io.tmpdir"), "noteelus-captures")

    fun isManagedCaptureFile(file: File, captureDir: File): Boolean = runCatching {
        if (!file.exists() || !file.isFile || Files.isSymbolicLink(file.toPath())) {
            return@runCatching false
        }
        val dirPath = captureDir.canonicalFile.toPath()
        val filePath = file.canonicalFile.toPath()
        filePath != dirPath && filePath.startsWith(dirPath)
    }.getOrDefault(false)

    fun deleteIfManagedAndUnused(
        paths: Collection<String>,
        captureDir: File,
        stillProtectedPaths: Collection<String>,
    ): Int {
        if (paths.isEmpty() || !captureDir.isDirectory) return 0
        val protectedCanonical = stillProtectedPaths.mapNotNullTo(HashSet()) { path ->
            runCatching { File(path).canonicalPath }.getOrNull()
        }
        var deletedCount = 0
        for (path in paths.distinct()) {
            val file = File(path)
            if (!isManagedCaptureFile(file, captureDir)) continue
            val canonical = runCatching { file.canonicalPath }.getOrNull() ?: continue
            if (canonical in protectedCanonical) continue
            if (runCatching { file.delete() }.getOrDefault(false)) {
                deletedCount++
            }
        }
        return deletedCount
    }

    fun pruneCaptureDir(
        captureDir: File,
        activePaths: Set<String> = emptySet(),
        pinnedClipboardPaths: Set<String> = emptySet(),
        unpinnedClipboardPaths: Set<String> = emptySet(),
        nowMs: Long = System.currentTimeMillis(),
        orphanGraceMs: Long = DEFAULT_ORPHAN_GRACE_MS,
        maxAgeMs: Long = DEFAULT_MAX_AGE_MS,
        maxTotalBytes: Long = DEFAULT_MAX_TOTAL_BYTES,
        maxFileCount: Int = DEFAULT_MAX_FILE_COUNT,
    ): Set<String> {
        if (!captureDir.isDirectory) return emptySet()

        fun canonicalSet(paths: Set<String>): Set<String> = paths.mapNotNullTo(HashSet()) { path ->
            runCatching { File(path).canonicalPath }.getOrNull()
        }

        val activeCanonical = canonicalSet(activePaths)
        val pinnedCanonical = canonicalSet(pinnedClipboardPaths)
        val unpinnedCanonical = canonicalSet(unpinnedClipboardPaths)
        val hardProtected = activeCanonical + pinnedCanonical

        val managedFiles = captureDir.listFiles().orEmpty()
            .filter { isManagedCaptureFile(it, captureDir) }

        val deleted = mutableSetOf<String>()
        val remaining = mutableListOf<File>()

        for (file in managedFiles) {
            val canonical = runCatching { file.canonicalPath }.getOrNull() ?: continue
            if (canonical in hardProtected) {
                remaining += file
                continue
            }
            val ageMs = (nowMs - file.lastModified()).coerceAtLeast(0L)
            val isOrphanExpired = canonical !in unpinnedCanonical && ageMs >= orphanGraceMs
            val isAgeExpired = ageMs >= maxAgeMs
            if (isOrphanExpired || isAgeExpired) {
                if (runCatching { file.delete() }.getOrDefault(false)) {
                    deleted += canonical
                } else {
                    remaining += file
                }
            } else {
                remaining += file
            }
        }

        var totalBytes = remaining.sumOf { it.length() }
        val evictable = remaining
            .filter { file ->
                val canonical = runCatching { file.canonicalPath }.getOrNull()
                canonical != null && canonical !in hardProtected
            }
            .sortedWith(compareBy<File> { it.lastModified() }.thenBy { it.name })
            .toMutableList()

        while (evictable.isNotEmpty() && (evictable.size > maxFileCount || totalBytes > maxTotalBytes)) {
            val victim = evictable.removeAt(0)
            val len = victim.length()
            val canonical = runCatching { victim.canonicalPath }.getOrNull() ?: continue
            if (runCatching { victim.delete() }.getOrDefault(false)) {
                deleted += canonical
                totalBytes = (totalBytes - len).coerceAtLeast(0L)
            }
        }

        return deleted
    }

    fun pruneStaleTempArtifacts(
        tempDir: File,
        prefix: String,
        keepFileName: String,
        minAgeMs: Long = DEFAULT_STALE_ARTIFACT_AGE_MS,
        nowMs: Long = System.currentTimeMillis(),
    ): Int {
        if (!tempDir.isDirectory) return 0
        var deletedCount = 0
        for (file in tempDir.listFiles().orEmpty()) {
            val isTarget = runCatching {
                file.isFile &&
                    !Files.isSymbolicLink(file.toPath()) &&
                    file.name != keepFileName &&
                    file.name.startsWith(prefix) &&
                    (file.name.endsWith(".dylib") || file.name.endsWith(".tmp")) &&
                    (nowMs - file.lastModified()) >= minAgeMs
            }.getOrDefault(false)
            if (isTarget && runCatching { file.delete() }.getOrDefault(false)) {
                deletedCount++
            }
        }
        return deletedCount
    }
}
