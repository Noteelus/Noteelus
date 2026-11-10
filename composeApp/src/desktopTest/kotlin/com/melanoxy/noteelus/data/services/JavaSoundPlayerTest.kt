package com.melanoxy.noteelus.data.services

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// javax.sound decodes only uncompressed sounds: the others open in the system's player (4.14)
class JavaSoundPlayerTest {

    @Test
    fun onlyTheUncompressedSoundsPlayInTheApp() {
        val player = JavaSoundPlayer()

        listOf("a.wav", "a.AIFF", "a.aif", "a.au").forEach { assertTrue(player.playsItself(it), it) }
        listOf("a.m4a", "a.mp3", "a.aac", "a.ogg", "wav").forEach { assertFalse(player.playsItself(it), it) }
    }
}
