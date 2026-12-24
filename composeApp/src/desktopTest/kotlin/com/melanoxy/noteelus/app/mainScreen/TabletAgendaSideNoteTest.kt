package com.melanoxy.noteelus.app.mainScreen

import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.feature.explorer.SharedComponentViewModel
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// A tablet's Agenda shows its side note only while it has room for it, and keeps what was chosen
class TabletAgendaSideNoteTest {

    private val app = EditorTestApp()

    @AfterTest
    fun tearDown() = app.close()

    @Test
    fun theSideNoteComesBackWithTheRoomForIt() {
        val viewModel = SharedComponentViewModel(isDesktop = false)
        viewModel.setAgendaSideNoteOpen(true)
        assertFalse(viewModel.isAgendaSideNoteOpenStateFlow.value, "a phone has no side note")

        viewModel.setAgendaSplitFits(true)
        viewModel.openAgenda()
        viewModel.setAgendaSideNoteOpen(true)
        viewModel.openNoteFromAgenda(1L)
        assertTrue(viewModel.isAgendaOpenStateFlow.value, "the note opens beside the Agenda")
        assertTrue(viewModel.isAgendaSideNoteOpenStateFlow.value)

        viewModel.setAgendaSplitFits(false)
        assertFalse(viewModel.isAgendaSideNoteOpenStateFlow.value)
        viewModel.setAgendaSplitFits(true)
        assertTrue(viewModel.isAgendaSideNoteOpenStateFlow.value)

        viewModel.setAgendaSplitFits(false)
        viewModel.openNoteFromAgenda(1L)
        assertFalse(viewModel.isAgendaOpenStateFlow.value, "too narrow: the Agenda closes on the note, as on a phone")
    }
}
