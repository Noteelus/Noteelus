package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.services.AppDiagnostics
import com.melanoxy.noteelus.data.services.FileOpener
import com.melanoxy.noteelus.data.services.InMemoryFileStorageManager
import com.melanoxy.noteelus.data.services.Sound
import com.melanoxy.noteelus.data.services.SoundPlayer
import com.melanoxy.noteelus.data.services.Video
import com.melanoxy.noteelus.data.services.VideoPlayer
import com.melanoxy.noteelus.data.services.VideoPoster
import com.melanoxy.noteelus.data.vault.VaultFixture
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachedFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AttachmentActionsTest {

    private class FakeSoundPlayer : SoundPlayer {
        override fun playsItself(name: String): Boolean = false
        override suspend fun load(path: String): Sound = error("unused")
    }

    @Test
    fun damagedSealedVideoTriggersRecoveryWithoutOutsideFallbackOrNoise() = runBlocking {
        val storage = InMemoryFileStorageManager()
        AppDiagnostics.install(storage) { false }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            VaultFixture().use { fixture ->
                val containerId = fixture.container("Vault")
                val noteId = fixture.note(NotePlace.Container(containerId), "N", "T")
                fixture.encrypt(containerId)
                val containerUuid = checkNotNull(fixture.database.sealedDao().container(containerId)).uuid
                val storedName = checkNotNull(fixture.vault.sealNewFile(noteId, "video.mp4", ByteArray(1024) { 1 }))
                val fileUuid = storedName.substringBefore('.')
                val corrupted = ByteArray(128) { 0x55 }
                fixture.files.writeWhole(fixture.files.sealedFileOf(containerUuid, fileUuid)) { sink ->
                    sink.write(corrupted, 0, corrupted.size)
                }
                val shownPath = fixture.files.shownPath(containerUuid, storedName)

                val openerCalls = AtomicInteger(0)
                val damagedCallback = AtomicReference<Pair<String, String>?>(null)

                val actions = AttachmentActions(
                    scope = scope,
                    storage = { storage },
                    opener = {
                        object : FileOpener {
                            override suspend fun open(path: String) {
                                openerCalls.incrementAndGet()
                            }
                        }
                    },
                    player = { FakeSoundPlayer() },
                    videos = {
                        object : VideoPlayer {
                            override fun playsItself(name: String): Boolean = true
                            override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? = null
                            override suspend fun load(path: String): Video {
                                fixture.vault.openSealedFileReader(path)
                                    ?: throw IOException("sealed media cannot be opened")
                                error("expected damaged reader to fail")
                            }
                        }
                    },
                    say = {},
                    vault = { fixture.vault },
                    onSealedFileDamaged = { cUuid, name -> damagedCallback.set(cUuid to name) },
                )

                actions.playOrPause(
                    NoteeAttachedFile(
                        alt = "vid",
                        name = storedName,
                        path = shownPath,
                        hasIgnoredAttributes = false,
                    )
                )

                withTimeout(5_000) {
                    while (damagedCallback.get() == null) delay(10)
                }

                assertEquals(containerUuid to storedName, damagedCallback.get())
                assertEquals(0, openerCalls.get())
                assertNull(actions.playback.value)

                val log = storage.crashLog.joinToString("")
                assertTrue(log.contains("[vault] open_reader_damaged"), "Expected [vault] open_reader_damaged in:\n$log")
                assertFalse(log.contains("load_failed_fallback_outside"), "Unexpected load_failed_fallback_outside in:\n$log")
                assertFalse(log.contains("opened_copy_damaged"), "Unexpected opened_copy_damaged in:\n$log")
                assertFalse(log.contains("open_outside_failed"), "Unexpected open_outside_failed in:\n$log")
            }
        } finally {
            scope.cancel()
            AppDiagnostics.reset()
        }
    }

    @Test
    fun undamagedVideoLoadFailureStillFallsBackToOpenOutside() = runBlocking {
        val storage = InMemoryFileStorageManager()
        AppDiagnostics.install(storage) { false }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val path = "${storage.getStoragePath()}/clip.mp4"
            storage.files[path] = byteArrayOf(1, 2, 3)

            val openerCalls = AtomicInteger(0)
            val damagedCallback = AtomicReference<Pair<String, String>?>(null)

            val actions = AttachmentActions(
                scope = scope,
                storage = { storage },
                opener = {
                    object : FileOpener {
                        override suspend fun open(openPath: String) {
                            openerCalls.incrementAndGet()
                        }
                    }
                },
                player = { FakeSoundPlayer() },
                videos = {
                    object : VideoPlayer {
                        override fun playsItself(name: String): Boolean = true
                        override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? = null
                        override suspend fun load(loadPath: String): Video {
                            throw IOException("unsupported codec")
                        }
                    }
                },
                say = {},
                onSealedFileDamaged = { cUuid, name -> damagedCallback.set(cUuid to name) },
            )

            actions.playOrPause(
                NoteeAttachedFile(
                    alt = "clip",
                    name = "clip.mp4",
                    path = path,
                    hasIgnoredAttributes = false,
                )
            )

            withTimeout(5_000) {
                while (openerCalls.get() < 1) delay(10)
            }

            assertEquals(1, openerCalls.get())
            assertNull(damagedCallback.get())

            val log = storage.crashLog.joinToString("")
            assertTrue(log.contains("load_failed_fallback_outside"), "Expected load_failed_fallback_outside in:\n$log")
        } finally {
            scope.cancel()
            AppDiagnostics.reset()
        }
    }
}
