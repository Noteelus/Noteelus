package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_CONTAINER
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_NOTE
import com.melanoxy.noteelus.core.drive.kind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SharedDriveLinkTest {

    @Test
    fun parseDriveFileIdSupportsAllDriveUrlsNoteelusLinksAndRawIds() {
        assertEquals("1AbCdEfGhIjKlMnOpQr", parseDriveFileId("https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQr/view?usp=sharing"))
        assertEquals("1AbCdEfGhIjKlMnOpQr", parseDriveFileId("  https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQr/view?usp=drive_link  "))
        assertEquals("1AbCdEfGhIjKlMnOpQr", parseDriveFileId("https://drive.google.com/open?id=1AbCdEfGhIjKlMnOpQr"))
        assertEquals("1AbCdEfGhIjKlMnOpQr", parseDriveFileId("https://drive.google.com/uc?export=download&id=1AbCdEfGhIjKlMnOpQr"))
        assertEquals("1AbCdEfGhIjKlMnOpQr", parseDriveFileId("https://drive.google.com/drive/folders/1AbCdEfGhIjKlMnOpQr?usp=sharing"))
        assertEquals("1AbCdEfGhIjKlMnOpQr", parseDriveFileId("https://drive.google.com/drive/u/1/folders/1AbCdEfGhIjKlMnOpQr"))
        assertEquals("1AbCdEfGhIjKlMnOpQr", parseDriveFileId("noteelus://share/1AbCdEfGhIjKlMnOpQr"))
        assertEquals("1AbCdEfGhIjKlMnOpQr", parseDriveFileId("noteelus://contrib/1AbCdEfGhIjKlMnOpQr"))
        assertEquals("1AbCdEfGhIjKlMnOpQr", parseDriveFileId("1AbCdEfGhIjKlMnOpQr"))
    }

    @Test
    fun parseDriveFileIdRejectsBlankNonDriveOrTooShortStrings() {
        assertNull(parseDriveFileId(""))
        assertNull(parseDriveFileId("   "))
        assertNull(parseDriveFileId("short"))
        assertNull(parseDriveFileId("https://example.com/file/d/1AbCdEfGhIjKlMnOpQr/view"))
        assertNull(parseDriveFileId("https://drive.google.com/drive/my-drive"))
    }

    @Test
    fun manifestRoundTripAndStandaloneFallbackWorkCleanly() {
        val manifest = ShareManifest(
            kind = SHARED_KIND_CONTAINER,
            uuid = "container-uuid-1",
            title = "Projet Voyage",
            color = "Coral",
            ownerEmail = "alice@example.com",
            updatedAtMillis = 123456L,
            folders = listOf(
                ShareManifestFolder(uuid = "folder-uuid-1", name = "Billets", position = 0),
            ),
            notes = listOf(
                ShareManifestNote(
                    uuid = "note-uuid-1",
                    title = "Vols",
                    driveFileId = "file-note-1",
                    revision = "r2",
                    updatedAtMillis = 123400L,
                    folderUuid = "folder-uuid-1",
                    position = 0,
                ),
            ),
            attachments = listOf(
                ShareManifestAttachment(storedName = "12345678-1234-1234-1234-123456789abc.png", driveFileId = "file-att-1"),
            ),
        )
        val encoded = encodeShareManifest(manifest)
        kotlin.test.assertTrue(encoded.startsWith("NTLS1:"))
        kotlin.test.assertFalse("Projet Voyage" in encoded)
        kotlin.test.assertFalse("container-uuid-1" in encoded)
        val decoded = tryParseShareManifest(encoded)
        assertEquals(manifest, decoded)

        // Legacy plaintext JSON manifest remains readable for backward compatibility
        val legacyJson = """{"v":1,"kind":"note","uuid":"n-legacy","title":"Legacy Note"}"""
        assertEquals("Legacy Note", tryParseShareManifest(legacyJson)?.title)

        // Plain markdown/text note (standalone shared file on Drive) is not mistaken for a manifest
        assertNull(tryParseShareManifest("# Ma note\nBonjour le monde"))
        assertNull(tryParseShareManifest("""{"v":999,"kind":"note","uuid":"x","title":"t"}"""))
        assertNull(tryParseShareManifest("""{"v":1,"kind":"unknown","uuid":"x","title":"t"}"""))
        assertEquals("https://drive.google.com/file/d/file-123/view?usp=sharing", drivePublicShareUrl("file-123"))
        assertEquals("noteelus://share/file-123", noteelusShareUrl("file-123"))
        assertEquals("https://drive.google.com/drive/folders/folder-123?usp=sharing", drivePublicFolderUrl("folder-123"))
    }

    @Test
    fun autoMergeSharedNoteTextHandlesNonOverlappingAndOverlappingEditsWithoutMarkers() {
        val base = "Ligne 1\nLigne 2\nLigne 3\nLigne 4"
        // Fast-forward when only one side changed
        assertEquals("Ligne 1 mod\nLigne 2\nLigne 3\nLigne 4", autoMergeSharedNoteText(base, base, "Ligne 1 mod\nLigne 2\nLigne 3\nLigne 4", 10L, 20L))
        assertEquals("Ligne 1\nLigne 2\nLigne 3\nLigne 4 mod", autoMergeSharedNoteText(base, "Ligne 1\nLigne 2\nLigne 3\nLigne 4 mod", base, 20L, 10L))

        // Non-overlapping concurrent edits combine transparently with zero conflict markers
        val mineTop = "Ligne 1 (Alice)\nLigne 2\nLigne 3\nLigne 4"
        val theirsBottom = "Ligne 1\nLigne 2\nLigne 3\nLigne 4 (Bob)"
        assertEquals(
            "Ligne 1 (Alice)\nLigne 2\nLigne 3\nLigne 4 (Bob)",
            autoMergeSharedNoteText(base, mineTop, theirsBottom, mineUpdatedAt = 100L, theirsUpdatedAt = 200L),
        )

        // Overlapping edits on the same line resolve silently via latest timestamp (no conflict markers!)
        val overlapMine = "Ligne 1\nLigne 2 Alice\nLigne 3\nLigne 4"
        val overlapTheirs = "Ligne 1\nLigne 2 Bob\nLigne 3\nLigne 4"
        assertEquals(overlapTheirs, autoMergeSharedNoteText(base, overlapMine, overlapTheirs, mineUpdatedAt = 100L, theirsUpdatedAt = 200L))
        assertEquals(overlapMine, autoMergeSharedNoteText(base, overlapMine, overlapTheirs, mineUpdatedAt = 300L, theirsUpdatedAt = 200L))
    }
}
