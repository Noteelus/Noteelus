package com.melanoxy.noteelus.data.drive

import io.ktor.client.HttpClient

// What Google's authorization answers when it is asked without showing anything
sealed interface QuietGrant {
    // A token, with the scopes the account granted
    data class Token(val accessToken: String, val scopes: Collection<String>) : QuietGrant

    // Google would need its screen: an account that never authorised Noteelus, or took it back.
    // Only « Se connecter » may show it
    data object NeedsScreen : QuietGrant
}

// The owner's rule of 12 November (« si déjà autorisé, parfait »): an account that already
// authorised Noteelus is connected again without the button, as after a reinstall; one that never
// did needs « Se connecter ». Never after the owner signed out on this device: a revocation that
// failed offline must not bring back an account he left. The account's address and its token, or
// null; no network throws DriveException.Offline
suspend fun quietlyConnectedAccount(signedOutHere: Boolean, http: HttpClient, authorize: suspend () -> QuietGrant): Pair<String, String>? {
    if (signedOutHere) return null
    val grant = authorize() as? QuietGrant.Token ?: return null
    // Drive unticked on Google's screen: the app can do nothing with it
    if (DRIVE_FILE_SCOPE !in grant.scopes) return null
    val email = driveAccountEmail(http, grant.accessToken) ?: return null
    return email to grant.accessToken
}
