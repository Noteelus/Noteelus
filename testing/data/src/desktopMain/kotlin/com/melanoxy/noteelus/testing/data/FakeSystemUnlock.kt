package com.melanoxy.noteelus.testing.data

import com.melanoxy.noteelus.data.notes.lock.SystemAnswer
import com.melanoxy.noteelus.data.notes.lock.SystemUnlock
import com.melanoxy.noteelus.data.notes.lock.SystemUnlockKind
import kotlinx.coroutines.CompletableDeferred

// The system's prompt in place of the real one: what it can verify with, what it answers, how
// often it was asked. A test can hold its answer back, as a prompt left open
class FakeSystemUnlock(
    var kind: SystemUnlockKind? = SystemUnlockKind.TouchId,
    var answer: SystemAnswer = SystemAnswer.Verified,
) : SystemUnlock {
    var asked = 0
        private set
    val reasons = mutableListOf<String>()
    var held: CompletableDeferred<SystemAnswer>? = null

    override fun kind() = kind

    override suspend fun verify(reason: String): SystemAnswer {
        asked++
        reasons += reason
        return held?.await() ?: answer
    }
}
