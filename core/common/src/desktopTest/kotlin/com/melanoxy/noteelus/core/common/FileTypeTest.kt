package com.melanoxy.noteelus.core.common

import com.melanoxy.noteelus.core.common.FileType
import kotlin.test.Test
import kotlin.test.assertEquals

// What a joined file is, by its extension (4.14)
class FileTypeTest {

    @Test
    fun picturesAreKnownByTheirExtension() {
        listOf("jpg", "jpeg", "png", "heic", "webp", "gif").forEach {
            assertEquals(FileType.PICTURE, FileType.fromExtension(it), it)
        }
    }

    @Test
    fun soundsAreKnownByTheirExtension() {
        listOf("mp3", "wav", "m4a", "aac", "flac", "aif", "aiff", "ogg").forEach {
            assertEquals(FileType.AUDIO, FileType.fromExtension(it), it)
        }
    }

    @Test
    fun videosAreKnownByTheirExtension() {
        listOf("mp4", "m4v", "mov", "webm", "mkv", "avi").forEach {
            assertEquals(FileType.VIDEO, FileType.fromExtension(it), it)
        }
    }

    @Test
    fun theCaseOfTheExtensionDoesNotMatter() {
        assertEquals(FileType.PICTURE, FileType.fromExtension("JPG"))
        assertEquals(FileType.PICTURE, FileType.fromExtension("HeIc"))
        assertEquals(FileType.AUDIO, FileType.fromExtension("M4A"))
        assertEquals(FileType.VIDEO, FileType.fromExtension("MOV"))
    }

    @Test
    fun pdfsAreKnownByTheirExtension() {
        assertEquals(FileType.PDF, FileType.fromExtension("pdf"))
        assertEquals(FileType.PDF, FileType.fromExtension("PDF"))
    }

    @Test
    fun comicsAreKnownByTheirExtension() {
        listOf("cbz", "cbr", "cb7", "cbt", "CBZ", "CbR").forEach {
            assertEquals(FileType.COMIC, FileType.fromExtension(it), it)
        }
    }

    @Test
    fun anythingElseIsAFile() {
        listOf("zip", "txt", "", "jpg.exe", " jpg").forEach {
            assertEquals(FileType.RAW, FileType.fromExtension(it), "'$it'")
        }
    }

}
