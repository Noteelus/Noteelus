package com.melanoxy.noteelus.feature.comic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ComicDuplicateDetectorTest {

    private fun entry(
        key: String,
        relPath: String,
        format: String = "CBZ",
        sizeBytes: Long = 100_000_000L,
        pageCount: Int = 50,
        uriOrPath: String = "/Volumes/BD/$relPath",
    ): ComicExternalIndexEntry = ComicExternalIndexEntry(
        key = key,
        sourceId = "src_test",
        relativePath = relPath,
        uriOrPath = uriOrPath,
        fileName = relPath.substringAfterLast('/'),
        formatName = format,
        sizeBytes = sizeBytes,
        lastModifiedMillis = 0L,
        pageCount = pageCount,
    )

    @Test
    fun detectsExactFingerprintDuplicatesAndScoresBestKeeper() {
        val entries = listOf(
            entry(key = "fp_aaaaaaaaaaaaaaaaaaaaaaaa", relPath = "ech/Ballistic/Ballistic.cbz", format = "CBZ", sizeBytes = 200L),
            entry(key = "fp_aaaaaaaaaaaaaaaaaaaaaaaa", relPath = "Ballistic/Ballistic (2).cbz", format = "CBZ", sizeBytes = 200L),
            entry(key = "fp_aaaaaaaaaaaaaaaaaaaaaaaa", relPath = "Ballistic.cbz", format = "CBZ", sizeBytes = 200L),
            entry(key = "fp_bbbbbbbbbbbbbbbbbbbbbbbb", relPath = "Unique.cbz", format = "CBZ", sizeBytes = 50L),
        )
        val summary = detectComicDuplicates(entries)
        assertEquals(1, summary.exactGroupCount)
        assertEquals(0, summary.similarGroupCount)
        val group = summary.groups.single()
        assertEquals("Ballistic.cbz", group.entries[group.recommendedKeepIndex].relativePath)
        assertEquals(400L, group.reclaimableBytes)
        assertEquals(2, summary.removableFileCount)
    }

    @Test
    fun detectsSimilarFormatAndHdDuplicatesWhileProtectingReadingStateAndSpecialEditions() {
        val entries = listOf(
            // HD CBZ vs SD CBZ
            entry(key = "fp_ch_hd_000000000000000001", relPath = "City Hunter (01-32)/City Hunter T01.cbz", format = "CBZ", sizeBytes = 400_000_000L, pageCount = 215),
            entry(key = "fp_ch_sd_000000000000000002", relPath = "City Hunter T01-T20/City Hunter T01.cbz", format = "CBZ", sizeBytes = 160_000_000L, pageCount = 215),
            // Different volume T02 must NOT merge with T01
            entry(key = "fp_ch_t2_000000000000000003", relPath = "City Hunter (01-32)/City Hunter T02.cbz", format = "CBZ", sizeBytes = 400_000_000L, pageCount = 215),
            // CBZ vs PDF (CBZ preferred)
            entry(key = "fp_cryo_cbz_000000000000004", relPath = "Cryozone T01-T02/01 Sueurs Froides.cbz", format = "CBZ", sizeBytes = 14_000_000L, pageCount = 48),
            entry(key = "fp_cryo_pdf_000000000000005", relPath = "Cryozone/T01 - Sueurs Froides.pdf", format = "PDF", sizeBytes = 15_000_000L, pageCount = 48),
            // Distinct N&B edition must NOT be flagged
            entry(key = "fp_manara_c_000000000000006", relPath = "Manara/Gulliveriana.cbz", format = "CBZ", sizeBytes = 64_000_000L, pageCount = 68),
            entry(key = "fp_manara_n_000000000000007", relPath = "Manara/Gulliveriana [N&B].cbz", format = "CBZ", sizeBytes = 33_000_000L, pageCount = 68),
            // Mismatched page count must NOT be flagged
            entry(key = "fp_page_a_00000000000000008", relPath = "Series/Hero T01.cbz", format = "CBZ", sizeBytes = 100_000_000L, pageCount = 48),
            entry(key = "fp_page_b_00000000000000009", relPath = "Series/Hero T01.pdf", format = "PDF", sizeBytes = 200_000_000L, pageCount = 140),
            // Reading state protection overrides size/format preference
            entry(key = "fp_read_sd_0000000000000010", relPath = "ReadSeries/Alpha T01.pdf", format = "PDF", sizeBytes = 20_000_000L, pageCount = 50),
            entry(key = "fp_read_hd_0000000000000011", relPath = "ReadSeries/Alpha T01.cbz", format = "CBZ", sizeBytes = 60_000_000L, pageCount = 50),
        )

        val summary = detectComicDuplicates(entries, readingStateKeys = setOf("fp_read_sd_0000000000000010"))
        assertEquals(0, summary.exactGroupCount)
        assertEquals(3, summary.similarGroupCount)

        val ch = summary.groups.first { it.title.contains("City Hunter", ignoreCase = true) }
        assertTrue(ch.entries[ch.recommendedKeepIndex].relativePath.contains("(01-32)"))

        val cryo = summary.groups.first { it.title.contains("Sueurs Froides", ignoreCase = true) }
        assertEquals("CBZ", cryo.entries[cryo.recommendedKeepIndex].formatName)

        val read = summary.groups.first { it.title.contains("Alpha", ignoreCase = true) }
        assertEquals("fp_read_sd_0000000000000010", read.entries[read.recommendedKeepIndex].key)
    }

    @Test
    fun avoidsFalsePositivesOnMultiNumberSeriesYearsHsAuthorsAndGenericNames() {
        val entries = listOf(
            // Spider-Man V2 T001..T003 in same folder must NEVER collide on "V2"
            entry(key = "fp_sm_001", relPath = "Spider-Man/Spider-man V2.Marvel France.(2000-2012)/Spider-man V2 - T001 - [Sebmov].cbr", format = "CBR", pageCount = 100),
            entry(key = "fp_sm_002", relPath = "Spider-Man/Spider-man V2.Marvel France.(2000-2012)/Spider-man V2 - T002 - [Sebmov].cbr", format = "CBR", pageCount = 100),
            entry(key = "fp_sm_003", relPath = "Spider-Man/Spider-man V2.Marvel France.(2000-2012)/Spider-man V2 - T003.cbr", format = "CBR", pageCount = 98),
            // Integrales by year must NEVER collide
            entry(key = "fp_smi_62", relPath = "Spider-Man/Comics FR - Spider-Man - Integrale - 1962-1963.cbr", format = "CBR", pageCount = 195),
            entry(key = "fp_smi_64", relPath = "Spider-Man/Comics FR - Spider-Man - Integrale - 1964.cbr", format = "CBR", pageCount = 338),
            entry(key = "fp_smi_65", relPath = "Spider-Man/Comics FR - Spider-Man - Integrale - 1965.cbr", format = "CBR", pageCount = 290),
            // X-Men HS vs regular with macOS NFD accents and different years must NEVER collide
            entry(key = "fp_xm_hs", relPath = "X-Men V1/X-Men V1 (HS) 11 - De\u0301cembre 2002.pdf", format = "PDF", pageCount = 98),
            entry(key = "fp_xm_reg", relPath = "X-Men V1/X-Men V1 011 - De\u0301cembre 1997.pdf", format = "PDF", pageCount = 100),
            // Hellblazer different author runs must NEVER collide
            entry(key = "fp_hb_1", relPath = "Hellblazer/Garth Ennis/Hellblazer (Garth Ennis Présente) - 02.cbr", format = "CBR", pageCount = 464),
            entry(key = "fp_hb_2", relPath = "Hellblazer/Jamie Delano/Hellblazer (Jamie Delano Présente) - 02.cbr", format = "CBR", pageCount = 448),
            // Generic filenames in different series folders must NEVER collide
            entry(key = "fp_int_1", relPath = "Aldebaran/Cycle 1 - Aldébaran/INT - L'inte\u0301grale.cbz", format = "CBZ", pageCount = 257),
            entry(key = "fp_int_2", relPath = "Aldebaran/Cycle 2 - Bételgeuse/INT - L'inte\u0301grale.cbz", format = "CBZ", pageCount = 253),
            entry(key = "fp_ep_1", relPath = "Survivants/T01 - Episode 1.cbz", format = "CBZ", pageCount = 52),
            entry(key = "fp_ep_2", relPath = "Terres Lointaines/T01 - Episode 1.pdf", format = "PDF", pageCount = 51),
            // Real Format/HD duplicate MUST still be detected
            entry(key = "fp_cm_pdf", relPath = "CARMEN+TRAVIS/Carmen Mc Callum/T09 - Vendetta.pdf", format = "PDF", sizeBytes = 27_000_000L, pageCount = 48),
            entry(key = "fp_cm_cbz", relPath = "CARMEN+TRAVIS/Carmen Mc Callum T01-T19/09 Vendetta.cbz", format = "CBZ", sizeBytes = 20_000_000L, pageCount = 48),
        )

        val summary = detectComicDuplicates(entries)
        assertEquals(0, summary.exactGroupCount)
        assertEquals(1, summary.similarGroupCount)
        assertEquals(
            setOf("fp_cm_pdf", "fp_cm_cbz"),
            summary.groups.single().entries.map { it.key }.toSet(),
        )
        assertEquals("CBZ", summary.groups.single().entries[summary.groups.single().recommendedKeepIndex].formatName)
    }

    @Test
    fun formatComicBytesFormatsReadableUnits() {
        assertEquals("0 B", formatComicBytes(0L))
        assertEquals("512 B", formatComicBytes(512L))
        assertEquals("10 KB", formatComicBytes(10 * 1024L))
        assertEquals("195 MB", formatComicBytes(195L * 1024L * 1024L))
        assertEquals("1.5 GB", formatComicBytes((1.5 * 1024.0 * 1024.0 * 1024.0).toLong()))
    }
}
