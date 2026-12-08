package com.melanoxy.noteelus.data.drive

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.melanoxy.noteelus.data.local.database.MIGRATION_16_17
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.NoteIcon
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.noteIconColorOf
import com.melanoxy.noteelus.data.local.domain.model.noteIconOf
import com.melanoxy.noteelus.data.vault.Encryption
import com.melanoxy.noteelus.data.vault.VaultAnswer
import com.melanoxy.noteelus.data.vault.rowsBreakingTheRuleIn
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Icons
import com.melanoxy.noteelus.ui.icons.noteIconVector
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteIconSyncTest {

    @Test
    fun allCuratedIconsAndConvertersBuildCleanly() {
        assertEquals(24, NoteIcon.entries.size)
        assertNotNull(ActionbarIconPack.Icons)
        assertNotNull(noteIconVector(null as NoteIcon?))
        NoteIcon.entries.forEach { icon ->
            assertNotNull(noteIconVector(icon))
            assertEquals(icon, noteIconOf(icon.wireValue))
        }
        assertNull(noteIconOf(null))
        assertNull(noteIconOf(""))
        assertNull(noteIconOf("unknown_icon"))

        AccentColor.entries.forEach { color ->
            assertEquals(color, noteIconColorOf(color.name))
        }
        assertNull(noteIconColorOf(null))
        assertNull(noteIconColorOf(""))
        assertNull(noteIconColorOf("UnknownColor"))
    }

    @Test
    fun migration16To17AddsNullableIconColumnsWithoutLosingRows() = runBlocking<Unit> {
        val connection = BundledSQLiteDriver().open(":memory:")
        try {
            connection.execSQL(
                "CREATE TABLE `note` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `folderId` INTEGER, " +
                    "`title` TEXT NOT NULL, `content` TEXT NOT NULL, `creationInstant` INTEGER NOT NULL, " +
                    "`updatedInstant` INTEGER NOT NULL, `uuid` TEXT NOT NULL, `deletedAt` INTEGER, " +
                    "`position` INTEGER NOT NULL DEFAULT 0, `isFavorite` INTEGER NOT NULL DEFAULT 0, " +
                    "`containerId` INTEGER, `sealedHead` BLOB, `sealedBody` BLOB, " +
                    "`waitsForSeal` INTEGER NOT NULL DEFAULT 0, `mediaStorage` TEXT NOT NULL DEFAULT 'LOCAL')"
            )
            connection.execSQL(
                "CREATE TABLE `noteSync` (`uuid` TEXT NOT NULL, `fileId` TEXT NOT NULL, `revision` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL, `content` TEXT NOT NULL, `folderUuid` TEXT NOT NULL, " +
                    "`deleted` INTEGER NOT NULL, `version` TEXT NOT NULL, `accountKey` TEXT NOT NULL DEFAULT '', " +
                    "`mediaStorage` TEXT NOT NULL DEFAULT 'LOCAL', PRIMARY KEY(`accountKey`, `uuid`))"
            )
            connection.execSQL(
                "INSERT INTO `note` (`id`, `folderId`, `title`, `content`, `creationInstant`, `updatedInstant`, `uuid`) " +
                    "VALUES (1, 10, 'Existing note', 'Hello', 1000, 2000, 'u-1')"
            )
            connection.execSQL(
                "INSERT INTO `noteSync` (`uuid`, `fileId`, `revision`, `title`, `content`, `folderUuid`, `deleted`, `version`) " +
                    "VALUES ('u-1', 'f-1', 'r-1', 'Existing note', 'Hello', 'fld-1', 0, '1')"
            )

            MIGRATION_16_17.migrate(connection)

            connection.prepare("SELECT title, icon, iconColor FROM `note` WHERE id = 1").use { st ->
                assertTrue(st.step())
                assertEquals("Existing note", st.getText(0))
                assertTrue(st.isNull(1))
                assertTrue(st.isNull(2))
            }
            connection.prepare("SELECT title, icon, iconColor FROM `noteSync` WHERE uuid = 'u-1'").use { st ->
                assertTrue(st.step())
                assertEquals("Existing note", st.getText(0))
                assertTrue(st.isNull(1))
                assertTrue(st.isNull(2))
            }
            connection.execSQL("UPDATE `note` SET `icon` = 'star', `iconColor` = 'Gold' WHERE `id` = 1")
            connection.prepare("SELECT icon, iconColor FROM `note` WHERE id = 1").use { st ->
                assertTrue(st.step())
                assertEquals("star", st.getText(0))
                assertEquals("Gold", st.getText(1))
            }
        } finally {
            connection.close()
        }
    }

    @Test
    fun noteIconAndColorSyncAcrossDevicesAndMergeWithoutTextConflict() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        try {
            val folderA = a.folder("Projets")
            val noteIdA = a.note(folderA, "Feuille de route", "Ligne 1")
            val beforeChanges = a.dao.changes().first()
            a.repository.setNoteIcon(noteIdA, NoteIcon.Rocket.wireValue, AccentColor.Coral.name)
            val afterIconChanges = a.dao.changes().first()
            assertNotEquals(beforeChanges, afterIconChanges, "DriveDao.changes() must detect icon updates")

            a.synced()
            b.synced()

            val noteB = b.note("Feuille de route")
            assertEquals(NoteIcon.Rocket.wireValue, noteB.icon)
            assertEquals(AccentColor.Coral.name, noteB.iconColor)

            // Concurrent edit: A changes icon & color while B edits content -> merges cleanly without conflict
            a.repository.setNoteIcon(noteIdA, NoteIcon.Bulb.wireValue, AccentColor.Gold.name)
            b.edit(noteB.id, "Ligne 1\nLigne 2")
            a.synced()
            b.synced()
            a.synced()

            assertEquals(emptyList(), a.conflicts())
            assertEquals(emptyList(), b.conflicts())
            assertEquals("Ligne 1\nLigne 2", a.note("Feuille de route").content)
            assertEquals(NoteIcon.Bulb.wireValue, a.note("Feuille de route").icon)
            assertEquals(AccentColor.Gold.name, a.note("Feuille de route").iconColor)
            assertEquals(NoteIcon.Bulb.wireValue, b.note("Feuille de route").icon)
            assertEquals(AccentColor.Gold.name, b.note("Feuille de route").iconColor)

            // Reset back to default syncs to null on both devices
            a.repository.setNoteIcon(noteIdA, null, null)
            a.synced()
            b.synced()
            assertNull(a.note("Feuille de route").icon)
            assertNull(a.note("Feuille de route").iconColor)
            assertNull(b.note("Feuille de route").icon)
            assertNull(b.note("Feuille de route").iconColor)
        } finally {
            a.close()
            b.close()
        }
    }

    @Test
    fun duplicatePreservesIconAndEncryptedVaultSealsIconInsideNoteHead() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        try {
            val box = a.container("Coffre")
            val folder = a.folder("Dossier", box)
            val noteId = a.note(folder, "Budget", "100 €")
            a.repository.setNoteIcon(noteId, NoteIcon.Wallet.wireValue, AccentColor.Green.name)

            val dupId = assertNotNull(a.repository.duplicateNote(noteId, "(copie)"))
            val dup = assertNotNull(a.repository.getNoteById(dupId).first())
            assertEquals(NoteIcon.Wallet.wireValue, dup.icon)
            assertEquals(AccentColor.Green.name, dup.iconColor)

            val vault = checkNotNull(a.vault)
            assertIs<Encryption.Encrypted>(vault.encrypt(box, "secret".toCharArray()))

            // In SQLite, sealed notes have NULL icon/iconColor columns; NoteHead holds them encrypted.
            val rawRow = assertNotNull(a.database.sealedDao().note(noteId))
            assertNull(rawRow.icon)
            assertNull(rawRow.iconColor)
            assertEquals(emptyList(), rowsBreakingTheRuleIn(a.database))

            // While unlocked, repository & tree surface the sealed icon/color
            val openedRow = assertNotNull(a.repository.getNoteById(noteId).first())
            assertEquals(NoteIcon.Wallet.wireValue, openedRow.icon)
            assertEquals(AccentColor.Green.name, openedRow.iconColor)

            // Updating icon while encrypted re-seals NoteHead and persists across lock/unlock
            a.repository.setNoteIcon(noteId, NoteIcon.Flag.wireValue, AccentColor.Violet.name)
            vault.lock(box)
            assertEquals(VaultAnswer.Done, vault.unlock(box, "secret".toCharArray()))
            val treeNote = a.repository.getNotesTreeFlow().first()
                .containers.single { it.container.id == box }
                .folders.single { it.folder.id == folder }
                .notes.single { it.id == noteId }
            assertEquals(NoteIcon.Flag.wireValue, treeNote.icon)
            assertEquals(AccentColor.Violet.name, treeNote.iconColor)

            // Removing encryption restores icon & iconColor back into SQLite columns
            assertEquals(VaultAnswer.Done, vault.removeEncryption(box, "secret".toCharArray()))
            val plainNote = assertNotNull(a.database.noteDao().getNoteById(noteId).first())
            assertEquals(NoteIcon.Flag.wireValue, plainNote.icon)
            assertEquals(AccentColor.Violet.name, plainNote.iconColor)
            val plainDup = assertNotNull(a.database.noteDao().getNoteById(dupId).first())
            assertEquals(NoteIcon.Wallet.wireValue, plainDup.icon)
            assertEquals(AccentColor.Green.name, plainDup.iconColor)
        } finally {
            a.close()
        }
    }
}
