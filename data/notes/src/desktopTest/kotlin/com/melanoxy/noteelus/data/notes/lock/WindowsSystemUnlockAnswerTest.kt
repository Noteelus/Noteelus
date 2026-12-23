package com.melanoxy.noteelus.data.notes.lock

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WindowsSystemUnlockAnswerTest {

    @Test
    fun availabilityMapsAvailableAndBusyToWindowsHello() {
        assertEquals(SystemUnlockKind.WindowsHello, windowsAvailabilityKind(0)) // Available
        assertEquals(SystemUnlockKind.WindowsHello, windowsAvailabilityKind(4)) // DeviceBusy
        for (code in listOf(1, 2, 3, -1)) {
            assertNull(windowsAvailabilityKind(code), "expected null for availability code $code")
        }
    }

    @Test
    fun verificationMapsWinRtResultsToSystemAnswer() {
        assertEquals(SystemAnswer.Verified, windowsVerificationAnswer(0)) // Verified
        assertEquals(SystemAnswer.Cancelled, windowsVerificationAnswer(6)) // Canceled
        assertEquals(SystemAnswer.Refused, windowsVerificationAnswer(5)) // RetriesExhausted
        for (code in listOf(1, 2, 3, 4, -1)) {
            assertEquals(SystemAnswer.Unavailable, windowsVerificationAnswer(code), "expected Unavailable for code $code")
        }
    }
}
