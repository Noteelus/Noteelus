package com.melanoxy.noteelus.data.notes.lock

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.LocalAuthentication.LABiometryTypeFaceID
import platform.LocalAuthentication.LABiometryTypeTouchID
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAErrorAppCancel
import platform.LocalAuthentication.LAErrorAuthenticationFailed
import platform.LocalAuthentication.LAErrorBiometryLockout
import platform.LocalAuthentication.LAErrorSystemCancel
import platform.LocalAuthentication.LAErrorUserCancel
import platform.LocalAuthentication.LAErrorUserFallback
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthentication
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.coroutines.resume

// iOS / iPadOS LocalAuthentication: Face ID, Touch ID, or device passcode.
@OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class)
class IosSystemUnlock : SystemUnlock {

    override fun kind(): SystemUnlockKind? {
        val context = LAContext()
        if (!context.canEvaluatePolicy(LAPolicyDeviceOwnerAuthentication, error = null)) return null
        return when (context.biometryType) {
            LABiometryTypeFaceID -> SystemUnlockKind.FaceId
            LABiometryTypeTouchID -> SystemUnlockKind.IosTouchId
            else -> SystemUnlockKind.Phone
        }
    }

    override suspend fun verify(reason: String): SystemAnswer {
        if (reason.isBlank()) return SystemAnswer.Unavailable
        val context = LAContext()
        if (!context.canEvaluatePolicy(LAPolicyDeviceOwnerAuthentication, error = null)) {
            return SystemAnswer.Unavailable
        }
        return suspendCancellableCoroutine { continuation ->
            val replied = AtomicBoolean(false)
            continuation.invokeOnCancellation {
                context.invalidate()
            }
            context.evaluatePolicy(
                policy = LAPolicyDeviceOwnerAuthentication,
                localizedReason = reason,
            ) { success, error ->
                if (!replied.compareAndSet(false, true) || !continuation.isActive) return@evaluatePolicy
                val answer = when {
                    success && error == null -> SystemAnswer.Verified
                    else -> when (error?.code) {
                        LAErrorUserCancel,
                        LAErrorUserFallback,
                        LAErrorSystemCancel,
                        LAErrorAppCancel,
                        -> SystemAnswer.Cancelled
                        LAErrorAuthenticationFailed,
                        LAErrorBiometryLockout,
                        -> SystemAnswer.Refused
                        else -> SystemAnswer.Unavailable
                    }
                }
                continuation.resume(answer)
            }
        }
    }
}
