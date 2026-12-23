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
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.melanoxy.noteelus.core.drive.CALENDAR_EVENTS_SCOPE
import com.melanoxy.noteelus.core.drive.CALENDAR_LIST_READONLY_SCOPE
import com.melanoxy.noteelus.core.drive.DRIVE_FILE_SCOPE
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.GOOGLE_TASKS_SCOPE
import com.melanoxy.noteelus.core.drive.SecondaryDriveAccount
import com.melanoxy.noteelus.core.drive.driveAccountEmail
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
private const val SECONDARY_PREFERENCES = "drive_secondary_accounts"
private const val SECONDARY_EMAILS = "emails"
private const val SECONDARY_RECONNECT_PREFIX = "mustReconnect:"

// Google Play services keeps the token fresh itself; the app asks it again after this long rather
// than at every call of a sync
private const val TOKEN_REUSE_MILLIS = 10 * 60_000L

// The sign-in of Android: Google Identity Services' AuthorizationClient with the drive.file scope.
// The account picker and the consent screen show once; after that each session gets its tokens
// without a screen. No refresh token is on the device, as Google asks: only the account's address
// is kept, in the app's preferences, so that the app knows at launch it is signed in. Google
// matches the app by its package and the SHA-1 of its key, so no client id is in the code
class AndroidDriveAuth(
    context: Context,
    private val http: HttpClient,
    private val onCalendarGrant: (suspend (email: String, accessToken: String) -> Unit)? = null,
) : DriveAuth {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val secondaryPreferences = appContext.getSharedPreferences(SECONDARY_PREFERENCES, Context.MODE_PRIVATE)
    private val client = Identity.getAuthorizationClient(appContext)
    private val driveScopes = listOf(Scope(DRIVE_FILE_SCOPE))
    private val signInScopes = if (onCalendarGrant != null) {
        listOf(
            Scope(DRIVE_FILE_SCOPE),
            Scope(CALENDAR_EVENTS_SCOPE),
            Scope(CALENDAR_LIST_READONLY_SCOPE),
            Scope(GOOGLE_TASKS_SCOPE),
        )
    } else {
        driveScopes
    }

    private val tokens = Mutex()
    private val turns = SignInTurns()
    private var token: String? = null
    private var tokenAt = 0L

    private val accountState = MutableStateFlow(firstAccount())
    override val account: StateFlow<DriveAccount> = accountState.asStateFlow()

    private val secondarySlots = linkedMapOf<String, SecondaryAndroidDriveAuth>()
    private val secondaryAccountsState = MutableStateFlow(loadSecondaryAccounts())
    override val secondaryAccounts: StateFlow<List<SecondaryDriveAccount>> = secondaryAccountsState.asStateFlow()

    private fun firstAccount(): DriveAccount {
        val email = preferences.getString(EMAIL, null) ?: return DriveAccount.SignedOut
        return if (preferences.getBoolean(MUST_RECONNECT, false)) DriveAccount.MustReconnect(email) else DriveAccount.SignedIn(email)
    }

    private fun loadSecondaryAccounts(): List<SecondaryDriveAccount> {
        val saved = secondaryPreferences.getStringSet(SECONDARY_EMAILS, emptySet()).orEmpty()
        saved.sortedBy { it.lowercase() }.forEach { email ->
            secondarySlots.getOrPut(email.lowercase()) { SecondaryAndroidDriveAuth(email) }
        }
        return snapshotSecondaryAccounts()
    }

    private fun snapshotSecondaryAccounts(): List<SecondaryDriveAccount> = synchronized(secondarySlots) {
        secondarySlots.values.map { slot -> SecondaryDriveAccount(slot.email, slot.account.value) }
    }

    private fun refreshSecondaryState() {
        secondaryAccountsState.value = snapshotSecondaryAccounts()
    }

    override suspend fun accessToken(forceRefresh: Boolean): String? = tokens.withLock {
        val signedIn = accountState.value as? DriveAccount.SignedIn ?: return@withLock null
        val fetched = fetchTokenForAccount(
            email = signedIn.email,
            cachedToken = token,
            cachedAt = tokenAt,
            forceRefresh = forceRefresh,
            onClear = { token = null },
            onMustReconnect = {
                token = null
                preferences.edit().putBoolean(MUST_RECONNECT, true).apply()
                accountState.value = DriveAccount.MustReconnect(signedIn.email)
            },
        ) ?: return@withLock null
        token = fetched
        tokenAt = SystemClock.elapsedRealtime()
        fetched
    }

    private suspend fun fetchTokenForAccount(
        email: String,
        cachedToken: String?,
        cachedAt: Long,
        forceRefresh: Boolean,
        onClear: () -> Unit,
        onMustReconnect: () -> Unit,
    ): String? {
        if (forceRefresh && cachedToken != null) {
            // Drive refused it: Play services must not give the same one again
            clearToken(cachedToken)
            onClear()
        } else if (cachedToken != null && SystemClock.elapsedRealtime() - cachedAt < TOKEN_REUSE_MILLIS) {
            return cachedToken
        }
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(driveScopes)
            .setAccount(Account(email, "com.google"))
            .build()
        val result = try {
            client.authorize(request).await()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (refused: ApiException) {
            if (refused.statusCode in OFFLINE_CODES) throw DriveException.Offline()
            return null
        }
        // Silent no more: the owner took the access back, or the account left the phone
        if (result.hasResolution() || result.accessToken == null) {
            onMustReconnect()
            return null
        }
        return result.accessToken
    }

    // One at a time: a second tap while Google's screen shows does nothing. A tap during the quiet
    // attempt at launch waits for it, and shows the screen only if it did not connect
    override suspend fun signIn() = turns.byTap(stillNeeded = { accountState.value !is DriveAccount.SignedIn }) {
        try {
            var result = client.authorize(AuthorizationRequest.builder().setRequestedScopes(signInScopes).build()).await()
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
                val request = AuthorizationRequest.builder().setRequestedScopes(driveScopes)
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
        if (CALENDAR_EVENTS_SCOPE in result.grantedScopes) {
            onCalendarGrant?.invoke(email, accessToken)
        }
    }

    private suspend fun signedIn(email: String, accessToken: String) {
        tokens.withLock {
            preferences.edit().putString(EMAIL, email).putBoolean(MUST_RECONNECT, false).putBoolean(SIGNED_OUT_HERE, false).apply()
            token = accessToken
            tokenAt = SystemClock.elapsedRealtime()
            accountState.value = DriveAccount.SignedIn(email)
        }
        val key = email.lowercase()
        val removedDuplicate = synchronized(secondarySlots) { secondarySlots.remove(key) }
        if (removedDuplicate != null) {
            removedDuplicate.signOut()
            secondaryPreferences.edit().remove("$SECONDARY_RECONNECT_PREFIX$key").apply()
            persistSecondaryEmails()
            refreshSecondaryState()
        }
    }

    // Clears this device's cached token and remembered account without calling revokeAccess,
    // which would invalidate Google's grant across all devices signed into Noteelus.
    override suspend fun signOut() {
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

    override suspend fun signInSecondary(): String? = try {
        var result = client.authorize(AuthorizationRequest.builder().setRequestedScopes(signInScopes).build()).await()
        if (result.hasResolution()) {
            val answer = consent(result.pendingIntent ?: return null) ?: return null
            result = client.getAuthorizationResultFromIntent(answer)
        }
        val accessToken = result.accessToken ?: return null
        if (DRIVE_FILE_SCOPE !in result.grantedScopes) return null
        val email = driveAccountEmail(http, accessToken) ?: return null
        val primaryEmail = when (val acc = accountState.value) {
            is DriveAccount.SignedIn -> acc.email
            is DriveAccount.MustReconnect -> acc.email
            else -> null
        }
        if (primaryEmail != null && primaryEmail.equals(email, ignoreCase = true)) {
            signedIn(email, accessToken)
            if (CALENDAR_EVENTS_SCOPE in result.grantedScopes) {
                onCalendarGrant?.invoke(email, accessToken)
            }
            return null
        }
        val key = email.lowercase()
        val slot = synchronized(secondarySlots) {
            secondarySlots.getOrPut(key) { SecondaryAndroidDriveAuth(email) }
        }
        slot.markSignedIn(accessToken)
        persistSecondaryEmails()
        refreshSecondaryState()
        if (CALENDAR_EVENTS_SCOPE in result.grantedScopes) {
            onCalendarGrant?.invoke(email, accessToken)
        }
        email
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    override fun authForSecondary(email: String): DriveAuth? = synchronized(secondarySlots) {
        secondarySlots[email.lowercase()]
    }

    override suspend fun signOutSecondary(email: String) {
        val key = email.lowercase()
        val slot = synchronized(secondarySlots) { secondarySlots.remove(key) }
        slot?.signOut()
        secondaryPreferences.edit().remove("$SECONDARY_RECONNECT_PREFIX$key").apply()
        persistSecondaryEmails()
        refreshSecondaryState()
    }

    private fun persistSecondaryEmails() {
        val emails = synchronized(secondarySlots) { secondarySlots.values.mapTo(HashSet()) { it.email } }
        secondaryPreferences.edit().putStringSet(SECONDARY_EMAILS, emails).apply()
    }

    private inner class SecondaryAndroidDriveAuth(val email: String) : DriveAuth {
        private val slotTokens = Mutex()
        private var slotToken: String? = null
        private var slotTokenAt = 0L
        private val reconnectKey = "$SECONDARY_RECONNECT_PREFIX${email.lowercase()}"
        private val slotAccountState = MutableStateFlow<DriveAccount>(
            if (secondaryPreferences.getBoolean(reconnectKey, false)) DriveAccount.MustReconnect(email)
            else DriveAccount.SignedIn(email)
        )
        override val account: StateFlow<DriveAccount> = slotAccountState.asStateFlow()

        override suspend fun accessToken(forceRefresh: Boolean): String? = slotTokens.withLock {
            if (slotAccountState.value !is DriveAccount.SignedIn) return@withLock null
            val fetched = fetchTokenForAccount(
                email = email,
                cachedToken = slotToken,
                cachedAt = slotTokenAt,
                forceRefresh = forceRefresh,
                onClear = { slotToken = null },
                onMustReconnect = {
                    slotToken = null
                    secondaryPreferences.edit().putBoolean(reconnectKey, true).apply()
                    slotAccountState.value = DriveAccount.MustReconnect(email)
                    refreshSecondaryState()
                },
            ) ?: return@withLock null
            slotToken = fetched
            slotTokenAt = SystemClock.elapsedRealtime()
            fetched
        }

        override suspend fun signIn() {
            try {
                var result = client.authorize(
                    AuthorizationRequest.builder().setRequestedScopes(signInScopes).setAccount(Account(email, "com.google")).build()
                ).await()
                if (result.hasResolution()) {
                    val answer = consent(result.pendingIntent ?: return) ?: return
                    result = client.getAuthorizationResultFromIntent(answer)
                }
                val accessToken = result.accessToken ?: return
                if (DRIVE_FILE_SCOPE !in result.grantedScopes) return
                markSignedIn(accessToken)
                refreshSecondaryState()
                if (CALENDAR_EVENTS_SCOPE in result.grantedScopes) {
                    onCalendarGrant?.invoke(email, accessToken)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
            }
        }

        suspend fun markSignedIn(accessToken: String) {
            slotTokens.withLock {
                secondaryPreferences.edit().putBoolean(reconnectKey, false).apply()
                slotToken = accessToken
                slotTokenAt = SystemClock.elapsedRealtime()
                slotAccountState.value = DriveAccount.SignedIn(email)
            }
        }

        override suspend fun signOut() {
            slotTokens.withLock {
                slotToken?.let { clearToken(it) }
                slotToken = null
                secondaryPreferences.edit().remove(reconnectKey).apply()
                slotAccountState.value = DriveAccount.SignedOut
            }
        }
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
