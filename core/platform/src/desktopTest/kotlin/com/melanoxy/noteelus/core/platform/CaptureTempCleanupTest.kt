package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.platform.CaptureTempCleanup
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CaptureTempCleanupTest {

    @Test
    fun isManagedCaptureFileChecksRegularFilesInsideDirAndRejectsSymlinks() {
        val root = Files.createTempDirectory("noteelus-cleanup-managed-").toFile()
        try {
            val captureDir = File(root, "noteelus-captures").apply { mkdirs() }
            val insideFile = File(captureDir, "capture-1.mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val outsideFile = File(root, "user-video.mp4").apply { writeBytes(byteArrayOf(4, 5, 6)) }
            val symlinkInside = File(captureDir, "symlink.mp4")
            Files.createSymbolicLink(symlinkInside.toPath(), outsideFile.toPath())

            assertTrue(CaptureTempCleanup.isManagedCaptureFile(insideFile, captureDir))
            assertFalse(CaptureTempCleanup.isManagedCaptureFile(outsideFile, captureDir))
            assertFalse(CaptureTempCleanup.isManagedCaptureFile(symlinkInside, captureDir))
            assertFalse(CaptureTempCleanup.isManagedCaptureFile(captureDir, captureDir))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun deleteIfManagedAndUnusedDeletesOnlyUnprotectedManagedFiles() {
        val root = Files.createTempDirectory("noteelus-cleanup-delete-").toFile()
        try {
            val captureDir = File(root, "noteelus-captures").apply { mkdirs() }
            val unusedManaged = File(captureDir, "unused.mp4").apply { writeBytes(byteArrayOf(1, 2)) }
            val protectedManaged = File(captureDir, "protected.mp4").apply { writeBytes(byteArrayOf(3, 4)) }
            val externalUserFile = File(root, "important.mp4").apply { writeBytes(byteArrayOf(5, 6)) }

            val deleted = CaptureTempCleanup.deleteIfManagedAndUnused(
                paths = listOf(
                    unusedManaged.absolutePath,
                    protectedManaged.absolutePath,
                    externalUserFile.absolutePath,
                ),
                captureDir = captureDir,
                stillProtectedPaths = listOf(protectedManaged.absolutePath),
            )

            assertEquals(1, deleted)
            assertFalse(unusedManaged.exists())
            assertTrue(protectedManaged.exists())
            assertTrue(externalUserFile.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun pruneCaptureDirRespectsOrphanGraceAgeAndSizeCountCaps() {
        val root = Files.createTempDirectory("noteelus-cleanup-prune-").toFile()
        try {
            val captureDir = File(root, "noteelus-captures").apply { mkdirs() }
            val now = 1_000_000_000L

            val oldOrphan = File(captureDir, "old-orphan.mp4").apply {
                writeBytes(ByteArray(10))
                setLastModified(now - 20_000L)
            }
            val recentOrphan = File(captureDir, "recent-orphan.mp4").apply {
                writeBytes(ByteArray(10))
                setLastModified(now - 2_000L)
            }
            val oldPinned = File(captureDir, "old-pinned.mp4").apply {
                writeBytes(ByteArray(200))
                setLastModified(now - 200_000L)
            }
            val oldActive = File(captureDir, "old-active.mp4").apply {
                writeBytes(ByteArray(200))
                setLastModified(now - 200_000L)
            }
            val expiredUnpinned = File(captureDir, "expired-unpinned.mp4").apply {
                writeBytes(ByteArray(10))
                setLastModified(now - 100_000L)
            }
            val unpinnedOldest = File(captureDir, "unpinned-1.mp4").apply {
                writeBytes(ByteArray(30))
                setLastModified(now - 5_000L)
            }
            val unpinnedMiddle = File(captureDir, "unpinned-2.mp4").apply {
                writeBytes(ByteArray(30))
                setLastModified(now - 3_000L)
            }
            val unpinnedNewest = File(captureDir, "unpinned-3.mp4").apply {
                writeBytes(ByteArray(30))
                setLastModified(now - 1_000L)
            }

            val deleted = CaptureTempCleanup.pruneCaptureDir(
                captureDir = captureDir,
                activePaths = setOf(oldActive.absolutePath),
                pinnedClipboardPaths = setOf(oldPinned.absolutePath),
                unpinnedClipboardPaths = setOf(
                    expiredUnpinned.absolutePath,
                    unpinnedOldest.absolutePath,
                    unpinnedMiddle.absolutePath,
                    unpinnedNewest.absolutePath,
                ),
                nowMs = now,
                orphanGraceMs = 10_000L,
                maxAgeMs = 50_000L,
                maxTotalBytes = 470L,
                maxFileCount = 2,
            )

            assertFalse(oldOrphan.exists())
            assertFalse(expiredUnpinned.exists())
            // recentOrphan (10) + oldPinned (200) + oldActive (200) + 3*unpinned (90) = 500 > 470 and evictable count is 4 > 2
            // Oldest evictables are unpinnedOldest (-5000), unpinnedMiddle (-3000), recentOrphan (-2000), unpinnedNewest (-1000).
            // Evicting unpinnedOldest and unpinnedMiddle leaves 2 evictables (recentOrphan + unpinnedNewest) and total 440 <= 470.
            assertFalse(unpinnedOldest.exists())
            assertFalse(unpinnedMiddle.exists())
            assertTrue(recentOrphan.exists())
            assertTrue(unpinnedNewest.exists())
            assertTrue(oldPinned.exists())
            assertTrue(oldActive.exists())

            assertEquals(
                setOf(
                    oldOrphan.canonicalPath,
                    expiredUnpinned.canonicalPath,
                    unpinnedOldest.canonicalPath,
                    unpinnedMiddle.canonicalPath,
                ),
                deleted,
            )
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun pruneStaleTempArtifactsRemovesOldDylibAndTmpOnly() {
        val tempDir = Files.createTempDirectory("noteelus-cleanup-dylib-").toFile()
        try {
            val now = 10_000_000L
            val activeDylib = File(tempDir, "noteelus-capture-current.dylib").apply {
                writeBytes(byteArrayOf(1))
                setLastModified(now - 500_000L)
            }
            val oldDylib = File(tempDir, "noteelus-capture-old.dylib").apply {
                writeBytes(byteArrayOf(1))
                setLastModified(now - 500_000L)
            }
            val oldTmp = File(tempDir, "noteelus-capture-old-123.tmp").apply {
                writeBytes(byteArrayOf(1))
                setLastModified(now - 500_000L)
            }
            val recentSibling = File(tempDir, "noteelus-capture-recent.dylib").apply {
                writeBytes(byteArrayOf(1))
                setLastModified(now - 1_000L)
            }
            val unrelatedOld = File(tempDir, "other-lib.dylib").apply {
                writeBytes(byteArrayOf(1))
                setLastModified(now - 500_000L)
            }

            val deleted = CaptureTempCleanup.pruneStaleTempArtifacts(
                tempDir = tempDir,
                prefix = "noteelus-capture-",
                keepFileName = activeDylib.name,
                minAgeMs = 60_000L,
                nowMs = now,
            )

            assertEquals(2, deleted)
            assertTrue(activeDylib.exists())
            assertFalse(oldDylib.exists())
            assertFalse(oldTmp.exists())
            assertTrue(recentSibling.exists())
            assertTrue(unrelatedOld.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
