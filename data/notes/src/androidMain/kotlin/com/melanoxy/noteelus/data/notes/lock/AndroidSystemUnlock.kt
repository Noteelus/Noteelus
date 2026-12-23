package com.melanoxy.noteelus.data.notes.lock

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import kotlin.coroutines.resume

private const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

// The phone's fingerprint or face, or its own code, through BiometricPrompt. The prompt shows from
// the activity in front, followed here so that the shared code never holds one
class AndroidSystemUnlock(context: Context) : SystemUnlock {
    private val appContext = context.applicationContext
    private var resumed: WeakReference<FragmentActivity>? = null

    init {
        (appContext as Application).registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                if (activity is FragmentActivity) resumed = WeakReference(activity)
            }
            override fun onActivityPaused(activity: Activity) {
                if (resumed?.get() === activity) resumed = null
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    override fun kind(): SystemUnlockKind? {
        val canAuthenticate = BiometricManager.from(appContext).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
        // Below Android 11 the code alone is not counted by canAuthenticate: the keyguard says it
        val hasCode = Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
            appContext.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
        return if (canAuthenticate || hasCode) SystemUnlockKind.Phone else null
    }

    override suspend fun verify(reason: String): SystemAnswer = withContext(Dispatchers.Main) {
        val activity = resumed?.get()
        if (activity == null || reason.isBlank() || kind() == null) return@withContext SystemAnswer.Unavailable
        suspendCancellableCoroutine { answer ->
            fun reply(value: SystemAnswer) {
                if (answer.isActive) answer.resume(value)
            }
            val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = reply(SystemAnswer.Verified)

                // A finger that is not known leaves the prompt open for another: only its end answers
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = reply(answerOf(errorCode))
            })
            // With the device's code allowed, the prompt has its own way out: no negative button
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(reason)
                .setAllowedAuthenticators(AUTHENTICATORS)
                .build()
            answer.invokeOnCancellation { prompt.cancelAuthentication() }
            prompt.authenticate(info)
        }
    }
}

private fun answerOf(errorCode: Int): SystemAnswer = when (errorCode) {
    BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_NEGATIVE_BUTTON,
    BiometricPrompt.ERROR_CANCELED, BiometricPrompt.ERROR_TIMEOUT -> SystemAnswer.Cancelled
    BiometricPrompt.ERROR_LOCKOUT, BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> SystemAnswer.Refused
    else -> SystemAnswer.Unavailable
}
