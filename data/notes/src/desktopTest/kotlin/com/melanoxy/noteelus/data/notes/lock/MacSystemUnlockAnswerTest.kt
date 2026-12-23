package com.melanoxy.noteelus.data.notes.lock

import kotlin.test.Test
import kotlin.test.assertEquals

// How the Mac's reply becomes an answer: only a success with no error opens the app, since the
// reply block also answers when it failed to read the system's error
class MacSystemUnlockAnswerTest {

    @Test
    fun onlyASuccessWithNoErrorIsVerified() {
        assertEquals(SystemAnswer.Verified, answerOf(true, null))
        // A failure whose error could not be read, and a success that came with an error
        assertEquals(SystemAnswer.Unavailable, answerOf(false, null))
        assertEquals(SystemAnswer.Unavailable, answerOf(true, -7L))
    }

    @Test
    fun theUsersWayOutIsACancelAndAWrongFingerARefusal() {
        for (code in listOf(-2L, -3L, -4L, -9L)) assertEquals(SystemAnswer.Cancelled, answerOf(false, code))
        for (code in listOf(-1L, -8L)) assertEquals(SystemAnswer.Refused, answerOf(false, code))
        // No passcode, no biometry, an invalid context
        for (code in listOf(-5L, -6L, -10L)) assertEquals(SystemAnswer.Unavailable, answerOf(false, code))
    }
}
