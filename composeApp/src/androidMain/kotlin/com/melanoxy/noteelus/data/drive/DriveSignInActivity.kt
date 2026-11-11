package com.melanoxy.noteelus.data.drive

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.IntentCompat
import kotlinx.coroutines.CompletableDeferred

// An activity with no screen of its own: it shows Google's account picker and consent screen, hands
// what they answered to AndroidDriveAuth and closes. The sign-in can then start from anywhere in
// the app, without a hold on the activity in front
class DriveSignInActivity : ComponentActivity() {

    // The sign-in this activity answers, taken at its start: a later sign-in is never answered by it
    private var own: CompletableDeferred<Intent?>? = null

    private val launcher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        end(result.data.takeIf { result.resultCode == Activity.RESULT_OK })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        own = answer
        // Made again after a rotation: the screen it started already answers to the launcher
        if (savedInstanceState != null) return
        val screen = IntentCompat.getParcelableExtra(intent, SCREEN, PendingIntent::class.java)
        if (screen == null) {
            end(null)
            return
        }
        try {
            launcher.launch(IntentSenderRequest.Builder(screen).build())
        } catch (_: Exception) {
            // Google's screen could not start: the sign-in ends as if the owner backed out
            end(null)
        }
    }

    // Closed without an answer (the system took it back, or "don't keep activities"): the sign-in
    // must end, or every later tap would wait on it until the app restarts
    override fun onDestroy() {
        if (!isChangingConfigurations) own?.complete(null)
        super.onDestroy()
    }

    private fun end(data: Intent?) {
        own?.complete(data)
        finish()
    }

    internal companion object {
        const val SCREEN = "screen"

        // The sign-in waiting for the answer, one at a time
        @Volatile
        var answer: CompletableDeferred<Intent?>? = null
    }
}
