package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.NativeText
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

// Good news is told without the error's sign: the event says which kind it is
class SuccessSnackbarTest {

    private fun heard(trigger: NoteeManager.() -> Unit): NoteeEvent = runBlocking {
        val manager = NoteeManagerImpl()
        val event = async(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) { manager.eventFlow.first() }
        // The channel hands an event only to a listener already waiting
        while (true) {
            kotlinx.coroutines.delay(20)
            manager.trigger()
            kotlinx.coroutines.delay(50)
            if (event.isCompleted) break
        }
        event.await()
    }

    @Test
    fun aSuccessIsToldAsOne() {
        assertEquals(true, (heard { triggerNoteeSuccessSnackBar(NativeText.StringText("ok")) } as NoteeEvent.DisplaySnackBar).isSuccess)
    }

    @Test
    fun anErrorIsNot() {
        assertEquals(false, (heard { triggerNoteeSnackBar(NativeText.StringText("non")) } as NoteeEvent.DisplaySnackBar).isSuccess)
    }
}
