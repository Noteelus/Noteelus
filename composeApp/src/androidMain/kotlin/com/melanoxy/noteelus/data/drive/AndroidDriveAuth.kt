package com.melanoxy.noteelus.data.drive

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val PREFERENCES = "drive_account"
private const val EMAIL = "email"
private const val MUST_RECONNECT = "mustReconnect"
private const val SIGNED_OUT_HERE = "signedOutHere" // the owner signed out on this phone: no quiet return

// Google Play services keeps the token fresh itself; the app asks it again after this long rather
// than at every call of a sync
private const val TOKEN_REUSE_MILLIS = 10 * 60_000L

// The sign-in of Android: Google Identity Services' AuthorizationClient with the drive.file scope.
// The account picker and the consent screen show once; after that each session gets its tokens
// without a screen. No refresh token is on the device, as Google asks: only the account's address
// is kept, in the app's preferences, so that the app knows at launch it is signed in. Google
// matches the app by its package and the SHA-1 of its key, so no client id is in the code
class AndroidDriveAuth(context: Context, private val http: HttpClient) : DriveAuth {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val client = Identity.getAuthorizationClient(appContext)
    private val scopes = listOf(Scope(DRIVE_FILE_SCOPE))

    private val tokens = Mutex()
    private val turns = SignInTurns()
    private var token: String? = null
    private var tokenAt = 0L

    private val accountState = MutableStateFlow(firstAccount())
    override val account: StateFlow<DriveAccount> = accountState.asStateFlow()

    private fun firstAccount(): DriveAccount {
        val email = preferences.getString(EMAIL, null) ?: return DriveAccount.SignedOut
        return if (preferences.getBoolean(MUST_RECONNECT, false)) DriveAccount.MustReconnect(email) else DriveAccount.SignedIn(email)
    }

    override suspend fun accessToken(forceRefresh: Boolean): String? = tokens.withLock {
        val signedIn = accountState.value as? DriveAccount.SignedIn ?: return@withLock null
        val current = token
        if (forceRefresh && current != null) {
            // Drive refused it: Play services must not give the same one again
            clearToken(current)
            token = null
        } else if (current != null && SystemClock.elapsedRealtime() - tokenAt < TOKEN_REUSE_MILLIS) {
            return@withLock current
        }
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(scopes)
            .setAccount(Account(signedIn.email, "com.google"))
            .build()
        val result = try {
            client.authorize(request).await()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (refused: ApiException) {
            if (refused.statusCode in OFFLINE_CODES) throw DriveException.Offline()
            return@withLock null
        }
        // Silent no more: the owner took the access back, or the account left the phone
        if (result.hasResolution() || result.accessToken == null) {
            token = null
            preferences.edit().putBoolean(MUST_RECONNECT, true).apply()
            accountState.value = DriveAccount.MustReconnect(signedIn.email)
            return@withLock null
        }
        token = result.accessToken
        tokenAt = SystemClock.elapsedRealtime()
        result.accessToken
    }

    // One at a time: a second tap while Google's screen shows does nothing. A tap during the quiet
    // attempt at launch waits for it, and shows the screen only if it did not connect
    override suspend fun signIn() = turns.byTap(stillNeeded = { accountState.value !is DriveAccount.SignedIn }) {
        try {
            var result = client.authorize(AuthorizationRequest.builder().setRequestedScopes(scopes).build()).await()
            if (result.hasResolution()) {
                val answer = consent(result.pendingIntent ?: return@byTap) ?: return@byTap
                result = client.getAuthorizationResultFromIntent(answer)
            }
            finishSignIn(result)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Cancelled on Google's screen, no network, or a key Google does not know: the account
            // stays as it was
        }
    }

    // An account that already authorised Noteelus, after a reinstall or once Google takes it again:
    // asked of Play services without its screen, which only « Se connecter » shows
    override suspend fun reconnectQuietly() {
        val account = accountState.value
        if (account !is DriveAccount.SignedOut && account !is DriveAccount.MustReconnect) return
        turns.quietly {
            val known = (account as? DriveAccount.MustReconnect)?.email
            val (email, accessToken) = quietlyConnectedAccount(preferences.getBoolean(SIGNED_OUT_HERE, false), http) {
                val request = AuthorizationRequest.builder().setRequestedScopes(scopes)
                known?.let { request.setAccount(Account(it, "com.google")) }
                val result = try {
                    client.authorize(request.build()).await()
                } catch (refused: ApiException) {
                    if (refused.statusCode in OFFLINE_CODES) throw DriveException.Offline()
                    return@quietlyConnectedAccount QuietGrant.NeedsScreen
                }
                val token = result.accessToken
                if (result.hasResolution() || token == null) QuietGrant.NeedsScreen else QuietGrant.Token(token, result.grantedScopes)
            } ?: return@quietly
            signedIn(email, accessToken)
        }
    }

    private suspend fun finishSignIn(result: AuthorizationResult) {
        val accessToken = result.accessToken ?: return
        // The owner can untick Drive on Google's screen: without it the app can do nothing
        if (DRIVE_FILE_SCOPE !in result.grantedScopes) return
        val email = driveAccountEmail(http, accessToken) ?: return
        signedIn(email, accessToken)
    }

    private suspend fun signedIn(email: String, accessToken: String) {
        tokens.withLock {
            preferences.edit().putString(EMAIL, email).putBoolean(MUST_RECONNECT, false).putBoolean(SIGNED_OUT_HERE, false).apply()
            token = accessToken
            tokenAt = SystemClock.elapsedRealtime()
            accountState.value = DriveAccount.SignedIn(email)
        }
    }

    // Google is told to take the access back, when it can be reached, and the phone forgets the
    // account anyway
    override suspend fun signOut() {
        val email = when (val account = accountState.value) {
            is DriveAccount.SignedIn -> account.email
            is DriveAccount.MustReconnect -> account.email
            else -> null
        }
        if (email != null) {
            try {
                client.revokeAccess(RevokeAccessRequest.builder().setAccount(Account(email, "com.google")).setScopes(scopes).build()).await()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
            }
        }
        tokens.withLock {
            token?.let { clearToken(it) }
            token = null
            preferences.edit().clear().putBoolean(SIGNED_OUT_HERE, true).apply()
            accountState.value = DriveAccount.SignedOut
        }
    }

    private suspend fun clearToken(value: String) {
        try {
            client.clearToken(ClearTokenRequest.builder().setToken(value).build()).await()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
        }
    }

    // Shows the account picker and the consent screen through a small activity of the app, which
    // needs no screen of the app in front to start from. Null when the owner backed out
    private suspend fun consent(screen: PendingIntent): Intent? {
        val answer = CompletableDeferred<Intent?>()
        DriveSignInActivity.answer?.complete(null)
        DriveSignInActivity.answer = answer
        appContext.startActivity(
            Intent(appContext, DriveSignInActivity::class.java)
                .putExtra(DriveSignInActivity.SCREEN, screen)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return answer.await()
    }

    private companion object {
        val OFFLINE_CODES = setOf(CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT, CommonStatusCodes.INTERRUPTED)
    }
}

// A Task of Play services as a suspending call
private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
