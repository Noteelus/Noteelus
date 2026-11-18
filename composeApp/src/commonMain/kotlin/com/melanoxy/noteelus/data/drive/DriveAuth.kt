package com.melanoxy.noteelus.data.drive

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Where the Google account of this device stands with Drive
sealed interface DriveAccount {
    // This build cannot sign in: no client for the platform, or the Desktop client's secret was
    // not given to the build. The app says « Drive is not set up in this build »
    data object NotSetUp : DriveAccount

    data object SignedOut : DriveAccount

    data class SignedIn(val email: String) : DriveAccount

    // Google no longer takes the sign-in (revoked, or unused for six months): signIn again
    data class MustReconnect(val email: String) : DriveAccount
}

data class SecondaryDriveAccount(
    val email: String,
    val account: DriveAccount,
)

private val EmptySecondaryAccounts = MutableStateFlow<List<SecondaryDriveAccount>>(emptyList())

// The sign-in, one per platform. Sync only asks it for a token; the screens show account and call
// signIn and signOut
interface DriveAuth {
    val account: StateFlow<DriveAccount>

    // Secondary Google accounts linked to specific Spaces, empty when none.
    val secondaryAccounts: StateFlow<List<SecondaryDriveAccount>>
        get() = EmptySecondaryAccounts

    // A token for Drive's drive.file scope, or null when there is none to have: not signed in, or
    // must reconnect. No network to get one throws DriveException.Offline, so that sync waits instead
    // of asking to reconnect. forceRefresh after Drive refused the last one. A refresh Google refuses
    // for good moves account to MustReconnect
    suspend fun accessToken(forceRefresh: Boolean = false): String?

    // Opens Google's sign-in (the browser on the Mac and Windows, the account picker on Android) and
    // returns once it is over, account telling how it went
    suspend fun signIn()

    // Signs in an additional Google account for secondary Spaces; returns its email or null if cancelled.
    suspend fun signInSecondary(): String? = null

    // Returns a DriveAuth view bound to an already-connected secondary email (case-insensitive).
    fun authForSecondary(email: String): DriveAuth? = null

    // Forgets the account on this device. The notes stay, here and on Drive
    suspend fun signOut()

    // Signs out one secondary account on this device.
    suspend fun signOutSecondary(email: String) {}

    // At launch, with no account connected: one that already authorised Noteelus connects again
    // without any screen (quietlyConnectedAccount). Nothing where the sign-in keeps its own token
    suspend fun reconnectQuietly() {}
}

// Every platform until its sign-in is built: Drive is not set up, and sync stays off
class UnavailableDriveAuth : DriveAuth {
    private val accountState = MutableStateFlow<DriveAccount>(DriveAccount.NotSetUp)
    override val account: StateFlow<DriveAccount> = accountState.asStateFlow()
    override suspend fun accessToken(forceRefresh: Boolean): String? = null
    override suspend fun signIn() {}
    override suspend fun signOut() {}
}
