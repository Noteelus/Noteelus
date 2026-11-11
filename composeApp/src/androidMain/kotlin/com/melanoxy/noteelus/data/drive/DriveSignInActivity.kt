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

    private val launcher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        answer?.complete(result.data.takeIf { result.resultCode == Activity.RESULT_OK })
        answer = null
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Made again after a rotation: the screen it started already answers to the launcher
        if (savedInstanceState != null) return
        val screen = IntentCompat.getParcelableExtra(intent, SCREEN, PendingIntent::class.java)
        if (screen == null) {
            answer?.complete(null)
            answer = null
            finish()
            return
        }
        launcher.launch(IntentSenderRequest.Builder(screen).build())
    }

    internal companion object {
        const val SCREEN = "screen"

        // The sign-in waiting for the answer, one at a time
        @Volatile
        var answer: CompletableDeferred<Intent?>? = null
    }
}
