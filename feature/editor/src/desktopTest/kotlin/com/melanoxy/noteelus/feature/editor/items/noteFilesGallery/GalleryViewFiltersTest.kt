package com.melanoxy.noteelus.feature.editor.items.noteFilesGallery

import com.melanoxy.noteelus.data.notes.services.GalleryFile
import com.melanoxy.noteelus.data.notes.services.GalleryKind
import com.melanoxy.noteelus.data.notes.services.GalleryNote
import com.melanoxy.noteelus.data.notes.services.GallerySide
import com.melanoxy.noteelus.data.search.semantic.SemanticModality
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The filters of the library's view: what shows under them, and what stays chosen, since a file
// chosen goes into a note or is deleted
class GalleryViewFiltersTest {

    private val comics = GalleryNote(1L, "Terres d'Arran")
    private val trip = GalleryNote(2L, "Lisbonne")

    private fun file(name: String, vararg notes: GalleryNote, kind: GalleryKind = GalleryKind.Picture) = GalleryFile(
        storedName = name, path = "/$name", kind = kind, name = name, description = null, legends = emptyList(),
        size = 10L, noteCount = notes.size, addedAtMillis = 1L, isSealed = false, notes = notes.toList(),
    )

    private val orc = file("orc.jpg", comics)
    private val elf = file("elf.jpg", comics)
    private val shared = file("dwarf.jpg", comics, trip)
    private val tram = file("tram.jpg", trip)
    private val booking = file("booking.pdf", trip, kind = GalleryKind.Other)

    private var listed = listOf(orc, elf, shared, tram, booking)
    private val state = NoteFilesGalleryState(load = { GallerySide.Library(listed) }, legend = MutableStateFlow(""))

    private fun close(vararg scores: Pair<GalleryFile, Float>) = scores.associate { (file, score) -> file.storedName to (score to SemanticModality.IMAGE) }

    private fun shown() = state.shown().map { it.storedName }

    @Test
    fun aNoteLeftOutTakesAllItsFilesEvenThoseAnotherNoteUses() = runBlocking {
        state.open()
        state.addFilter(GalleryViewFilter.WithoutNote(comics))
        assertEquals(listOf("tram.jpg", "booking.pdf"), shown())
        // With the tags and the search
        state.tags = setOf(GalleryTag.Pictures)
        assertEquals(listOf("tram.jpg"), shown())
        state.query = "orc"
        assertEquals(emptyList(), shown())
        state.clearFilters()
        assertEquals(listOf("orc.jpg"), shown())
    }

    @Test
    fun similarFilesShowClosestFirstOrGoWithTheirOwn() = runBlocking {
        state.open()
        val toOrc = close(elf to 0.7f, shared to 0.9f)
        state.query = "orc"
        state.addFilter(GalleryViewFilter.SimilarTo(orc))
        state.foundSimilar("orc.jpg", toOrc)
        assertEquals(listOf("orc.jpg", "dwarf.jpg", "elf.jpg"), shown())
        // Words typed after it look among them, and the filter stays
        state.query = "elf"
        assertEquals(listOf("elf.jpg"), shown())
        state.query = ""
        // The other way round takes its place
        state.addFilter(GalleryViewFilter.WithoutSimilar(orc))
        assertEquals(listOf<GalleryViewFilter>(GalleryViewFilter.WithoutSimilar(orc)), state.viewFilters)
        assertEquals(listOf("tram.jpg", "booking.pdf"), shown())
        // Several add up
        state.addFilter(GalleryViewFilter.WithoutSimilar(tram))
        assertEquals(listOf("booking.pdf"), shown())
        state.addFilter(GalleryViewFilter.SimilarTo(orc))
        state.addFilter(GalleryViewFilter.WithoutNote(trip))
        assertEquals(listOf("orc.jpg", "elf.jpg"), shown())
    }

    @Test
    fun leavingOutTheSimilarLeavesOutMoreThanTheViewOfThemShows() = runBlocking {
        val series = List(60) { file("cover$it.jpg", comics) }
        listed = series + tram
        state.open()
        val close = series.drop(1).associate { it.storedName to (0.8f to SemanticModality.IMAGE) }
        state.foundSimilar("cover0.jpg", close)
        state.addFilter(GalleryViewFilter.SimilarTo(series[0]))
        assertEquals(1 + SIMILAR_SHOWN, shown().size)
        state.addFilter(GalleryViewFilter.WithoutSimilar(series[0]))
        assertEquals(listOf("tram.jpg"), shown())
    }

    @Test
    fun aFileThatAFilterHidesIsNoLongerChosen() = runBlocking {
        state.open()
        listOf(orc, elf, tram).forEach(state::toggle)
        state.addFilter(GalleryViewFilter.WithoutSimilar(orc))
        assertEquals(listOf("elf.jpg", "tram.jpg"), state.chosen.toList())
        // The close ones are found a moment later
        state.foundSimilar("orc.jpg", close(elf to 0.7f))
        assertEquals(listOf("tram.jpg"), state.chosen.toList())
        state.addFilter(GalleryViewFilter.WithoutNote(trip))
        assertTrue(state.chosen.isEmpty())
    }

    @Test
    fun aFilterGoesWithItsFileOrItsNote() = runBlocking {
        state.open()
        state.addFilter(GalleryViewFilter.WithoutSimilar(orc))
        state.addFilter(GalleryViewFilter.WithoutNote(trip))
        listed = listOf(elf, tram)
        state.reload()
        assertEquals(listOf<GalleryViewFilter>(GalleryViewFilter.WithoutNote(trip)), state.viewFilters)
        listed = listOf(elf)
        state.reload()
        assertTrue(state.viewFilters.isEmpty())
        assertEquals(listOf("elf.jpg"), shown())
    }
}
