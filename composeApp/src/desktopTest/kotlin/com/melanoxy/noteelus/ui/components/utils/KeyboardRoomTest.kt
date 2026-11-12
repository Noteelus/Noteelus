package com.melanoxy.noteelus.ui.components.utils

import androidx.compose.runtime.CompositionLocalProvider
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlin.test.Test
import kotlin.test.assertEquals

// The toolbar and the bottom bar give way only when a phone on its side has the keyboard up
class KeyboardRoomTest {

    private fun leavesNoRoom(height: Int, keyboard: Boolean?): Boolean {
        var answer: Boolean? = null
        TestScene(width = 800, height = height) {
            CompositionLocalProvider(LocalIsSoftKeyboardOpen provides keyboard) { answer = keyboardLeavesNoRoom() }
        }.use { it.renderFrame() }
        return answer!!
    }

    @Test
    fun onlyAShortWindowWithTheKeyboardUpLeavesNoRoom() {
        assertEquals(true, leavesNoRoom(height = 360, keyboard = true))
        assertEquals(false, leavesNoRoom(height = 360, keyboard = false))
        assertEquals(false, leavesNoRoom(height = 360, keyboard = null)) // the desktop has none
        assertEquals(false, leavesNoRoom(height = 700, keyboard = true)) // a phone upright
    }
}
