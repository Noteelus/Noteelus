package com.melanoxy.noteelus.data.drive

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The quiet attempt at launch and « Se connecter » take turns: a tap while the attempt runs is not
// swallowed, as it was until 12 November on Android
class SignInTurnsTest {

    @Test
    fun aTapDuringTheQuietAttemptSignsInOnceTheAttemptEndsWithoutConnecting() = runBlocking {
        val turns = SignInTurns()
        val attemptEnds = CompletableDeferred<Unit>()
        var screens = 0
        val quiet = launch(start = CoroutineStart.UNDISPATCHED) { turns.quietly { attemptEnds.await() } }
        val tap = async(start = CoroutineStart.UNDISPATCHED) { turns.byTap(stillNeeded = { true }) { screens++ } }
        delay(100)
        assertEquals(0, screens, "Google's screen showed over the quiet attempt")
        attemptEnds.complete(Unit)
        withTimeout(5_000) { tap.await() }
        quiet.join()
        assertEquals(1, screens)
    }

    @Test
    fun aTapDuringAQuietAttemptThatConnectedShowsNothing() = runBlocking {
        val turns = SignInTurns()
        val attemptEnds = CompletableDeferred<Unit>()
        var connected = false
        var screens = 0
        val quiet = launch(start = CoroutineStart.UNDISPATCHED) {
            turns.quietly {
                attemptEnds.await()
                connected = true
            }
        }
        val tap = async(start = CoroutineStart.UNDISPATCHED) { turns.byTap(stillNeeded = { !connected }) { screens++ } }
        attemptEnds.complete(Unit)
        withTimeout(5_000) { tap.await() }
        quiet.join()
        assertEquals(0, screens)
    }

    @Test
    fun aSecondTapWhileGooglesScreenShowsDoesNothingAndNoQuietAttemptStartsUnderIt() = runBlocking {
        val turns = SignInTurns()
        val screenCloses = CompletableDeferred<Unit>()
        var screens = 0
        var attempts = 0
        val first = launch(start = CoroutineStart.UNDISPATCHED) {
            turns.byTap(stillNeeded = { true }) {
                screens++
                screenCloses.await()
            }
        }
        // Returns at once, without waiting for the screen
        withTimeout(1_000) { turns.byTap(stillNeeded = { true }) { screens++ } }
        withTimeout(1_000) { turns.quietly { attempts++ } }
        assertEquals(1, screens)
        assertEquals(0, attempts)
        screenCloses.complete(Unit)
        first.join()

        // Once it closed, a tap shows it again
        turns.byTap(stillNeeded = { true }) { screens++ }
        assertEquals(2, screens)
        turns.quietly { attempts++ }
        assertTrue(attempts == 1)
    }
}
