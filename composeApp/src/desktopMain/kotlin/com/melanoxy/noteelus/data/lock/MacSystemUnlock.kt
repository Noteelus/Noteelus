package com.melanoxy.noteelus.data.lock

import com.melanoxy.noteelus.ui.components.fileKit.core.platform.mac.foundation.Foundation
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.mac.foundation.ID
import com.sun.jna.Callback
import com.sun.jna.CallbackReference
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred

// LAPolicyDeviceOwnerAuthentication: Touch ID, or the session's password when there is none or it fails
private const val POLICY = 2L
private const val LA_BIOMETRY_TOUCH_ID = 1L

// The LAError codes: the user, the system or the app closed the prompt, or the user chose the
// password instead; and a finger or password that was not the owner's
private val CANCELLED_CODES = setOf(-2L, -3L, -4L, -9L)
private val REFUSED_CODES = setOf(-1L, -8L)

// The Mac's LocalAuthentication, called through the Objective-C runtime as the file picker does.
// The answer comes as a block on a thread of the system's: it completes a deferred the caller awaits
class MacSystemUnlock : SystemUnlock {

    // The framework is loaded once: until then the runtime knows no LAContext
    private val isLoaded: Boolean by lazy {
        runCatching {
            NativeLibrary.getInstance("/System/Library/Frameworks/LocalAuthentication.framework/LocalAuthentication")
            !Foundation.isNil(Foundation.getObjcClass("LAContext"))
        }.getOrDefault(false)
    }

    // Asks nothing: whether the policy can be evaluated, then whether Touch ID is what it takes
    override fun kind(): SystemUnlockKind? {
        if (!isLoaded) return null
        val context = newContext()
        try {
            if (!lowByte(Foundation.invoke(context, "canEvaluatePolicy:error:", POLICY, Pointer.NULL))) return null
            // Read after canEvaluatePolicy, which is what sets it
            val biometry = Foundation.invoke(context, "biometryType").toLong()
            return if (biometry == LA_BIOMETRY_TOUCH_ID) SystemUnlockKind.TouchId else SystemUnlockKind.MacPassword
        } finally {
            Foundation.invoke(context, "release")
        }
    }

    override suspend fun verify(reason: String): SystemAnswer {
        // An empty reason makes LocalAuthentication throw, and the process with it
        if (!isLoaded || reason.isBlank()) return SystemAnswer.Unavailable
        val answer = CompletableDeferred<SystemAnswer>()
        val reply = ReplyBlock { success, code -> answer.complete(answerOf(success, code)) }
        val context = newContext()
        Foundation.invoke(context, "evaluatePolicy:localizedReason:reply:", POLICY, Foundation.nsString(reason), reply.literal)
        try {
            return answer.await()
        } catch (cancelled: CancellationException) {
            // The prompt closes; its reply still comes, so the block and the context stay
            Foundation.invoke(context, "invalidate")
            throw cancelled
        } finally {
            if (answer.isCompleted) Foundation.invoke(context, "release")
        }
    }

    // For the self-test: the framework loads, a block can be built in this build, and whether the
    // device can verify, with no prompt
    fun selfCheck(): String {
        check(isLoaded) { "LocalAuthentication does not load" }
        // The block called as the system calls it: a success, then a cancel with its NSError
        val answers = mutableListOf<SystemAnswer>()
        val block = ReplyBlock { success, code -> answers += answerOf(success, code) }
        val reply = Function.getFunction(checkNotNull(block.literal.getPointer(16)) { "the reply block has no function" })
        reply.invokeVoid(arrayOf<Any?>(block.literal, 1.toByte(), null))
        val cancel = Foundation.invoke("NSError", "errorWithDomain:code:userInfo:", Foundation.nsString("LAErrorDomain"), -2L, null)
        reply.invokeVoid(arrayOf<Any?>(block.literal, 0.toByte(), cancel))
        check(answers == listOf(SystemAnswer.Verified, SystemAnswer.Cancelled)) { "the reply block answers $answers" }
        return kind()?.name ?: "cannot verify"
    }

    private fun newContext(): ID = Foundation.invoke(Foundation.invoke("LAContext", "alloc"), "init")
}

// Trusted only as the reply says it: a success with no error
internal fun answerOf(success: Boolean, code: Long?): SystemAnswer = when {
    success && code == null -> SystemAnswer.Verified
    code in CANCELLED_CODES -> SystemAnswer.Cancelled
    code in REFUSED_CODES -> SystemAnswer.Refused
    else -> SystemAnswer.Unavailable
}

// A BOOL comes back in the low byte of the register; the rest may be anything
private fun lowByte(value: ID): Boolean = (value.toLong() and 0xFF) != 0L

// void (^)(BOOL success, NSError *error), as a global block: never copied, its memory is ours
private class ReplyBlock(private val onReply: (success: Boolean, code: Long?) -> Unit) {

    private fun interface Invoke : Callback {
        fun invoke(block: Pointer?, success: Byte, error: Pointer?)
    }

    private val invoke = Invoke { _, success, error ->
        // Nothing may be thrown back into the system's thread
        runCatching {
            val code = error?.let { Foundation.invoke(ID(Pointer.nativeValue(it)), "code").toLong() }
            onReply(success.toInt() != 0, code)
        }.onFailure { onReply(false, null) }
    }

    private val signature = Memory(8).apply { setString(0, "v@?B@") }
    private val descriptor = Memory(24).apply {
        setLong(0, 0) // reserved
        setLong(8, 32) // the size of the literal
        setPointer(16, signature)
    }

    val literal = Memory(32).apply {
        setPointer(0, NativeLibrary.getInstance("System").getGlobalVariableAddress("_NSConcreteGlobalBlock"))
        setInt(8, BLOCK_IS_GLOBAL or BLOCK_HAS_SIGNATURE)
        setInt(12, 0)
        setPointer(16, CallbackReference.getFunctionPointer(invoke))
        setPointer(24, descriptor)
    }

    init {
        // The system may still read the block after its reply (Block_release reads its flags): a
        // prompt's few bytes are kept for the life of the app rather than freed under it
        synchronized(kept) { kept += this }
    }

    private companion object {
        const val BLOCK_IS_GLOBAL = 1 shl 28
        const val BLOCK_HAS_SIGNATURE = 1 shl 30
        val kept = mutableListOf<ReplyBlock>()
    }
}
