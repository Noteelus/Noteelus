package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_CONTAINER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_NOTE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SharedDriveLinkTest {

    @Test
    fun parseDriveFileIdExtractsIdFromAllSupportedUrlFormatsAndRawIds() {
        val sampleId = "1AbC_dEf-GhI234567890"
        assertEquals(
            sampleId,
            parseDriveFileId("https://drive.google.com/file/d/$sampleId/view?usp=sharing"),
        )
        assertEquals(
            sampleId,
            parseDriveFileId("https://drive.google.com/drive/folders/$sampleId?usp=sharing"),
        )
        assertEquals(
            sampleId,
            parseDriveFileId("https://drive.google.com/drive/u/0/folders/$sampleId"),
        )
        assertEquals(
            sampleId,
            parseDriveFileId("https://drive.google.com/open?id=$sampleId"),
        )
        assertEquals(
            sampleId,
            parseDriveFileId("https://drive.google.com/uc?export=download&id=$sampleId"),
        )
        assertEquals(
            sampleId,
            parseDriveFileId("   $sampleId  "),
        )
    }

    @Test
    fun parseDriveFileIdRejectsInvalidInputs() {
        assertNull(parseDriveFileId(""))
        assertNull(parseDriveFileId("   "))
        assertNull(parseDriveFileId("short"))
        assertNull(parseDriveFileId("https://example.com/file/d/1AbC_dEf-GhI234567890/view"))
        assertNull(parseDriveFileId("https://drive.google.com/drive/my-drive"))
    }

    @Test
    fun driveShareUrlFormatsFileAndFolderUrlsByKind() {
        assertEquals(
            "https://drive.google.com/file/d/file-1234567890/view?usp=sharing",
            driveShareUrl("file-1234567890", SHARED_KIND_NOTE),
        )
        assertEquals(
            "https://drive.google.com/drive/folders/folder-1234567890?usp=sharing",
            driveShareUrl("folder-1234567890", SHARED_KIND_FOLDER),
        )
        assertEquals(
            "https://drive.google.com/drive/folders/box-1234567890?usp=sharing",
            driveShareUrl("box-1234567890", SHARED_KIND_CONTAINER),
        )
    }

    @Test
    fun encodeAndParseSharedAttachmentPropsRoundTripsDeterministicallyAndIgnoresMalformedEntries() {
        val encoded = encodeSharedAttachmentProps(
            mapOf(
                "z.png" to "file-z",
                "a.jpg" to "file-a",
            )
        )
        assertEquals(
            mapOf(
                "${SHARED_ATTACHMENT_PROP_PREFIX}0" to "a.jpg|file-a",
                "${SHARED_ATTACHMENT_PROP_PREFIX}1" to "z.png|file-z",
            ),
            encoded,
        )

        val decoded = parseSharedAttachmentProps(
            encoded + mapOf(
                DRIVE_KIND to DRIVE_KIND_NOTE,
                "${SHARED_ATTACHMENT_PROP_PREFIX}2" to "broken_no_pipe",
                "${SHARED_ATTACHMENT_PROP_PREFIX}3" to "|missingName",
                "${SHARED_ATTACHMENT_PROP_PREFIX}4" to "missingId|",
            )
        )
        assertEquals(mapOf("a.jpg" to "file-a", "z.png" to "file-z"), decoded)
    }
}
