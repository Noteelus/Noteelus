package com.melanoxy.noteelus.data.update

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DeltaPatcherTest {

    private fun sha256Bytes(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun sha256Hex(bytes: ByteArray): String =
        sha256Bytes(bytes).joinToString("") { "%02x".format(it) }

    private fun writeNbd1(
        outFile: File,
        oldBytes: ByteArray,
        newBytes: ByteArray,
        ops: DataOutputStream.() -> Unit,
        overrideOldSha: ByteArray = sha256Bytes(oldBytes),
        overrideNewSha: ByteArray = sha256Bytes(newBytes),
        overrideNewSize: Long = newBytes.size.toLong(),
    ) {
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { gz ->
            DataOutputStream(gz).use { dos ->
                dos.write("NBD1".toByteArray(Charsets.US_ASCII))
                dos.writeLong(oldBytes.size.toLong())
                dos.write(overrideOldSha)
                dos.writeLong(overrideNewSize)
                dos.write(overrideNewSha)
                dos.ops()
                dos.writeByte(0) // OP_END
            }
        }
        outFile.writeBytes(baos.toByteArray())
    }

    @Test
    fun nbd1AppliesValidMultiOpPatchAndRejectsMismatchesAndOutOfBounds() {
        val root = Files.createTempDirectory("noteelus-nbd1-test").toFile()
        try {
            val oldBytes = "HELLO-WORLD-".repeat(200).encodeToByteArray()
            val tail = "NEW-PAYLOAD-END".encodeToByteArray()
            val newBytes = oldBytes.copyOfRange(0, 600) + tail + oldBytes.copyOfRange(900, oldBytes.size)
            val oldFile = File(root, "old.bin").apply { writeBytes(oldBytes) }
            val outFile = File(root, "out.bin")

            val validPatch = File(root, "valid.nbd1")
            writeNbd1(validPatch, oldBytes, newBytes, ops = {
                writeByte(1); writeLong(0L); writeInt(600)
                writeByte(2); writeInt(tail.size); write(tail)
                writeByte(1); writeLong(900L); writeInt(oldBytes.size - 900)
            })
            assertTrue(applyNbd1Patch(oldFile, validPatch, outFile, expectedOutputSha256 = sha256Hex(newBytes)))
            assertEquals(newBytes.toList(), outFile.readBytes().toList())

            // Wrong old SHA
            outFile.delete()
            val badOldSha = File(root, "bad-old.nbd1")
            writeNbd1(
                badOldSha,
                oldBytes,
                newBytes,
                ops = { writeByte(2); writeInt(newBytes.size); write(newBytes) },
                overrideOldSha = ByteArray(32) { 0x55 },
            )
            assertFalse(applyNbd1Patch(oldFile, badOldSha, outFile))
            assertFalse(outFile.exists())

            // Wrong expected output SHA
            assertFalse(applyNbd1Patch(oldFile, validPatch, outFile, expectedOutputSha256 = "f".repeat(64)))
            assertFalse(outFile.exists())

            // Out-of-bounds OP_COPY
            val oobPatch = File(root, "oob.nbd1")
            writeNbd1(oobPatch, oldBytes, newBytes, ops = {
                writeByte(1); writeLong(oldBytes.size.toLong() - 10L); writeInt(50)
            })
            assertFalse(applyNbd1Patch(oldFile, oobPatch, outFile))
            assertFalse(outFile.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun ntd1AppliesCopyPatchAddSymlinkAndRejectsPathTraversal() {
        val root = Files.createTempDirectory("noteelus-ntd1-test").toFile()
        try {
            val oldDir = File(root, "old").apply { mkdirs() }
            val outDir = File(root, "out")
            val sameContent = "UNCHANGED-CONTENT".encodeToByteArray()
            val oldExec = "#!/bin/sh\necho old\n".encodeToByteArray()
            val newExec = "#!/bin/sh\necho new-version\n".encodeToByteArray()
            val added = "ADDED-FILE".encodeToByteArray()

            File(oldDir, "same.txt").writeBytes(sameContent)
            File(oldDir, "obsolete.txt").writeText("should-be-dropped")
            File(oldDir, "bin").mkdirs()
            File(oldDir, "bin/run.sh").writeBytes(oldExec)

            val patchBytes = ByteArrayOutputStream().apply {
                GZIPOutputStream(this).use { gz ->
                    DataOutputStream(gz).use { dos ->
                        dos.write("NBD1".toByteArray(Charsets.US_ASCII))
                        dos.writeLong(oldExec.size.toLong())
                        dos.write(sha256Bytes(oldExec))
                        dos.writeLong(newExec.size.toLong())
                        dos.write(sha256Bytes(newExec))
                        dos.writeByte(2); dos.writeInt(newExec.size); dos.write(newExec)
                        dos.writeByte(0)
                    }
                }
            }.toByteArray()

            val zipFile = File(root, "tree.ndelta")
            val manifest = """
                {
                  "format": "NTD1",
                  "fromVersion": "1.0.0",
                  "toVersion": "1.0.1",
                  "platform": "mac-apple-silicon",
                  "entries": [
                    {"path":"same.txt","op":"copy","sha256":"${sha256Hex(sameContent)}","mode":420},
                    {"path":"bin/run.sh","op":"patch","oldPath":"bin/run.sh","sha256":"${sha256Hex(newExec)}","patchEntry":"patches/0.nbd1","mode":493},
                    {"path":"new.txt","op":"add","sha256":"${sha256Hex(added)}","dataEntry":"files/0","mode":420},
                    {"path":"latest-link","op":"symlink","target":"new.txt"}
                  ]
                }
            """.trimIndent()
            ZipOutputStream(zipFile.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("manifest.json")); zos.write(manifest.toByteArray()); zos.closeEntry()
                zos.putNextEntry(ZipEntry("patches/0.nbd1")); zos.write(patchBytes); zos.closeEntry()
                zos.putNextEntry(ZipEntry("files/0")); zos.write(added); zos.closeEntry()
            }

            assertTrue(applyNtd1TreePatch(oldDir, zipFile, outDir, applyPosixPermissions = true))
            assertEquals(sameContent.toList(), File(outDir, "same.txt").readBytes().toList())
            assertEquals(newExec.toList(), File(outDir, "bin/run.sh").readBytes().toList())
            assertTrue(File(outDir, "bin/run.sh").canExecute())
            assertEquals(added.toList(), File(outDir, "new.txt").readBytes().toList())
            assertFalse(File(outDir, "obsolete.txt").exists())
            assertTrue(Files.isSymbolicLink(File(outDir, "latest-link").toPath()))
            assertEquals("new.txt", Files.readSymbolicLink(File(outDir, "latest-link").toPath()).toString())

            // Reject path traversal inside manifest
            val evilZip = File(root, "evil.ndelta")
            val evilManifest = """
                {
                  "format": "NTD1",
                  "entries": [
                    {"path":"../escape.txt","op":"add","sha256":"${sha256Hex(added)}","dataEntry":"files/0"}
                  ]
                }
            """.trimIndent()
            ZipOutputStream(evilZip.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("manifest.json")); zos.write(evilManifest.toByteArray()); zos.closeEntry()
                zos.putNextEntry(ZipEntry("files/0")); zos.write(added); zos.closeEntry()
            }
            val evilOut = File(root, "evil-out")
            assertFalse(applyNtd1TreePatch(oldDir, evilZip, evilOut, applyPosixPermissions = false))
            assertFalse(evilOut.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun pythonGeneratedNbd1AndNtd1ApplyCleanlyInKotlin() {
        val root = Files.createTempDirectory("noteelus-interop-test").toFile()
        try {
            val shared = ByteArray(150_000) { i -> ((i * 31 + 7) and 0xFF).toByte() }
            val oldFile = File(root, "old.bin").apply { writeBytes(shared + "OLD-TAIL".repeat(500).encodeToByteArray()) }
            val newFile = File(root, "new.bin").apply { writeBytes(shared + "NEW-TAIL".repeat(500).encodeToByteArray()) }
            val nbdPatch = File(root, "file.ndelta")

            val oldDir = File(root, "oldDir").apply { mkdirs() }
            val newDir = File(root, "newDir").apply { mkdirs() }
            File(oldDir, "static.dat").writeBytes(shared.copyOfRange(0, 1000))
            File(newDir, "static.dat").writeBytes(shared.copyOfRange(0, 1000))
            File(oldDir, "app.jar").writeBytes(oldFile.readBytes())
            File(newDir, "app.jar").writeBytes(newFile.readBytes())
            File(newDir, "added.txt").writeText("hello-interop")
            val ntdPatch = File(root, "tree.ndelta")

            val script = """
                import importlib.util, pathlib, sys
                spec = importlib.util.spec_from_file_location("build_deltas", sys.argv[1])
                m = importlib.util.module_from_spec(spec)
                spec.loader.exec_module(m)
                m.create_nbd1(pathlib.Path(sys.argv[2]).read_bytes(), pathlib.Path(sys.argv[3]).read_bytes(), pathlib.Path(sys.argv[4]))
                m.create_ntd1(pathlib.Path(sys.argv[5]), pathlib.Path(sys.argv[6]), "1.0.0", "1.0.1", "mac-apple-silicon", pathlib.Path(sys.argv[7]))
            """.trimIndent()
            val scriptPath = File(System.getProperty("user.dir")).parentFile
                ?.resolve("tools/installer/build_deltas.py")
                ?.takeIf { it.isFile }
                ?: File("tools/installer/build_deltas.py")
            val proc = ProcessBuilder(
                "python3", "-c", script,
                scriptPath.absolutePath,
                oldFile.absolutePath, newFile.absolutePath, nbdPatch.absolutePath,
                oldDir.absolutePath, newDir.absolutePath, ntdPatch.absolutePath,
            ).inheritIO().start()
            assertEquals(0, proc.waitFor())

            val rebuiltFile = File(root, "rebuilt.bin")
            assertTrue(applyNbd1Patch(oldFile, nbdPatch, rebuiltFile, expectedOutputSha256 = sha256Hex(newFile.readBytes())))
            assertEquals(newFile.readBytes().toList(), rebuiltFile.readBytes().toList())

            val rebuiltDir = File(root, "rebuiltDir")
            assertTrue(applyNtd1TreePatch(oldDir, ntdPatch, rebuiltDir, applyPosixPermissions = true))
            assertEquals(File(newDir, "static.dat").readBytes().toList(), File(rebuiltDir, "static.dat").readBytes().toList())
            assertEquals(File(newDir, "app.jar").readBytes().toList(), File(rebuiltDir, "app.jar").readBytes().toList())
            assertEquals("hello-interop", File(rebuiltDir, "added.txt").readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun pythonGeneratedNbdzAppliesCleanlyInKotlinAndRejectsInvalidHeaders() {
        val root = Files.createTempDirectory("noteelus-nbdz-test").toFile()
        try {
            val shared = ByteArray(150_000) { i -> ((i * 31 + 13) and 0xFF).toByte() }
            val oldBytes = shared + "OLD-SECTION".repeat(500).encodeToByteArray()
            val newBytes = shared.copyOfRange(0, 50_000) + "INSERTED".repeat(40).encodeToByteArray() +
                shared.copyOfRange(50_000, shared.size) + "NEW-SECTION".repeat(500).encodeToByteArray()
            val oldFile = File(root, "old.bin").apply { writeBytes(oldBytes) }
            val newFile = File(root, "new.bin").apply { writeBytes(newBytes) }
            val nbdzPatch = File(root, "patch.nbdz")

            val script = """
                import importlib.util, pathlib, sys
                spec = importlib.util.spec_from_file_location("build_deltas", sys.argv[1])
                m = importlib.util.module_from_spec(spec)
                spec.loader.exec_module(m)
                if m.find_zstd_bin() is None:
                    sys.exit(42)
                m.create_nbdz(pathlib.Path(sys.argv[2]).read_bytes(), pathlib.Path(sys.argv[3]).read_bytes(), pathlib.Path(sys.argv[4]))
            """.trimIndent()
            val scriptPath = File(System.getProperty("user.dir")).parentFile
                ?.resolve("tools/installer/build_deltas.py")
                ?.takeIf { it.isFile }
                ?: File("tools/installer/build_deltas.py")
            val proc = ProcessBuilder(
                "python3", "-c", script,
                scriptPath.absolutePath,
                oldFile.absolutePath, newFile.absolutePath, nbdzPatch.absolutePath,
            ).inheritIO().start()
            val code = proc.waitFor()
            if (code == 42) return
            assertEquals(0, code)

            val rebuilt = File(root, "rebuilt.bin")
            assertTrue(applyNbd1Patch(oldFile, nbdzPatch, rebuilt, expectedOutputSha256 = sha256Hex(newBytes)))
            assertEquals(newBytes.toList(), rebuilt.readBytes().toList())

            // Reject bad expected output SHA
            assertFalse(applyNbd1Patch(oldFile, nbdzPatch, rebuilt, expectedOutputSha256 = "0".repeat(64)))
            assertFalse(rebuilt.exists())

            // Reject tampered baseline file
            val badOld = File(root, "bad-old.bin").apply { writeBytes(ByteArray(oldBytes.size) { 0x42 }) }
            assertFalse(applyNbd1Patch(badOld, nbdzPatch, rebuilt))
            assertFalse(rebuilt.exists())

            // Reject invalid windowLog (> 28)
            val badWindow = nbdzPatch.readBytes().also { it[84] = 29 }
            val badWindowFile = File(root, "bad-win.nbdz").apply { writeBytes(badWindow) }
            assertFalse(applyNbd1Patch(oldFile, badWindowFile, rebuilt))
            assertFalse(rebuilt.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsNbd1BombAndChainedSymlinkEscape() {
        val root = Files.createTempDirectory("noteelus-delta-sec-test").toFile()
        try {
            val oldBytes = "OLD-DATA-".repeat(20).encodeToByteArray()
            val oldFile = File(root, "old.bin").apply { writeBytes(oldBytes) }
            val outFile = File(root, "out.bin")

            // Oversized newSize header in NBD1 (output bomb)
            val bombPatch = File(root, "bomb.nbd1")
            writeNbd1(
                bombPatch,
                oldBytes,
                oldBytes,
                ops = { writeByte(2); writeInt(4); write("test".encodeToByteArray()) },
                overrideNewSize = 5_000_000_000L,
            )
            assertFalse(applyNbd1Patch(oldFile, bombPatch, outFile))
            assertFalse(outFile.exists())

            // Chained symlink escape in NTD1 (symlink placed first, add writes through it)
            val oldDir = File(root, "oldDir").apply { mkdirs() }
            val payload = "PWNED".encodeToByteArray()
            val chainZip = File(root, "chain.ndelta")
            val chainManifest = """
                {
                  "format": "NTD1",
                  "entries": [
                    {"path":"sub","op":"symlink","target":"../outside"},
                    {"path":"sub/escape.txt","op":"add","sha256":"${sha256Hex(payload)}","dataEntry":"files/0"}
                  ]
                }
            """.trimIndent()
            ZipOutputStream(chainZip.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("manifest.json")); zos.write(chainManifest.toByteArray()); zos.closeEntry()
                zos.putNextEntry(ZipEntry("files/0")); zos.write(payload); zos.closeEntry()
            }
            val chainOut = File(root, "chain-out")
            val outside = File(root, "outside").apply { mkdirs() }
            assertFalse(applyNtd1TreePatch(oldDir, chainZip, chainOut, applyPosixPermissions = true))
            assertFalse(File(outside, "escape.txt").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun ntd1Preserves0755And0700ExecutableModesAndRespectsCancellation() {
        val root = Files.createTempDirectory("noteelus-delta-mode-test").toFile()
        try {
            val oldDir = File(root, "old").apply { mkdirs() }
            val bin755 = "#!/bin/sh\necho 755\n".encodeToByteArray()
            val bin700 = "#!/bin/sh\necho 700\n".encodeToByteArray()
            val zipFile = File(root, "modes.ndelta")
            val manifest = """
                {
                  "format": "NTD1",
                  "entries": [
                    {"path":"bin/public.sh","op":"add","sha256":"${sha256Hex(bin755)}","dataEntry":"files/0","mode":493},
                    {"path":"bin/private.sh","op":"add","sha256":"${sha256Hex(bin700)}","dataEntry":"files/1","mode":448}
                  ]
                }
            """.trimIndent()
            ZipOutputStream(zipFile.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("manifest.json")); zos.write(manifest.toByteArray()); zos.closeEntry()
                zos.putNextEntry(ZipEntry("files/0")); zos.write(bin755); zos.closeEntry()
                zos.putNextEntry(ZipEntry("files/1")); zos.write(bin700); zos.closeEntry()
            }

            val outDir = File(root, "out")
            assertTrue(applyNtd1TreePatch(oldDir, zipFile, outDir, applyPosixPermissions = true))
            val isPosix = runCatching { Files.getPosixFilePermissions(File(outDir, "bin/public.sh").toPath()) }.isSuccess
            if (isPosix) {
                val p755 = PosixFilePermissions.toString(Files.getPosixFilePermissions(File(outDir, "bin/public.sh").toPath()))
                val p700 = PosixFilePermissions.toString(Files.getPosixFilePermissions(File(outDir, "bin/private.sh").toPath()))
                assertEquals("rwxr-xr-x", p755)
                assertTrue(p700.startsWith("rwx") && p700[5] == '-' && p700[8] == '-', "Unexpected owner-only exec perms: $p700")
            }

            val cancelledOut = File(root, "cancelled-out")
            var failureReported = false
            assertFalse(
                applyNtd1TreePatch(
                    oldDir,
                    zipFile,
                    cancelledOut,
                    applyPosixPermissions = true,
                    isCancelled = { true },
                    onFailure = { failureReported = true },
                )
            )
            assertFalse(cancelledOut.exists())
            assertFalse(failureReported)
        } finally {
            root.deleteRecursively()
        }
    }
}
