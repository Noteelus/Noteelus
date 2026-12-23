package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DRIVE_FILE_SCOPE
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.testing.data.SyncDevice
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

// Android's return of an account without the button (the owner, 12 November: « si déjà autorisé,
// parfait »), against the fake Drive: Play services' answer is played by authorize
class QuietSignInTest {

    private val drive = FakeDrive()
    private val http = driveHttpClient(drive.engine())
    private var asked = 0

    private fun answering(grant: QuietGrant): suspend () -> QuietGrant = {
        asked++
        grant
    }

    @Test
    fun anAccountThatAlreadyAuthorisedNoteelusConnectsWithoutAScreen() = runBlocking {
        val account = quietlyConnectedAccount(false, http, answering(QuietGrant.Token("token-1", listOf(DRIVE_FILE_SCOPE))))
        assertEquals("owner@example.com" to "token-1", account)
    }

    @Test
    fun anAccountThatNeverDidNeedsTheButton() = runBlocking {
        assertNull(quietlyConnectedAccount(false, http, answering(QuietGrant.NeedsScreen)))
        assertEquals(1, asked)
        assertEquals(emptyList(), drive.requests)
    }

    @Test
    fun anAccountThatUntickedDriveIsNotConnected() = runBlocking {
        assertNull(quietlyConnectedAccount(false, http, answering(QuietGrant.Token("token-1", listOf("email")))))
        assertEquals(emptyList(), drive.requests)
    }

    @Test
    fun afterTheOwnerSignedOutHereNothingIsAsked() = runBlocking {
        assertNull(quietlyConnectedAccount(true, http, answering(QuietGrant.Token("token-1", listOf(DRIVE_FILE_SCOPE)))))
        assertEquals(0, asked)
    }

    @Test
    fun aTokenDriveRefusesConnectsNothing() = runBlocking {
        assertNull(quietlyConnectedAccount(false, http, answering(QuietGrant.Token("stale", listOf(DRIVE_FILE_SCOPE)))))
    }

    @Test
    fun noNetworkLeavesTheAccountAsItWas() {
        drive.offline = true
        assertFailsWith<DriveException.Offline> {
            runBlocking { quietlyConnectedAccount(false, http, answering(QuietGrant.Token("token-1", listOf(DRIVE_FILE_SCOPE)))) }
        }
    }

    // The service asks for it once, at start, and the account it brings syncs at once
    @Test
    fun theSyncServiceAsksForItAtStart() = runBlocking {
        val auth = object : DriveAuth by FakeDriveAuth() {
            var quietTries = 0
            override suspend fun reconnectQuietly() {
                quietTries++
            }
        }
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
        SyncDevice(drive).use { device ->
            val service = DriveSyncService(auth, DriveClient(http, auth), device.dao, device.session, scope)
            service.start()
            service.start()
            kotlinx.coroutines.withTimeout(5_000) { while (auth.quietTries == 0) kotlinx.coroutines.delay(10) }
            kotlinx.coroutines.delay(100)
            assertEquals(1, auth.quietTries)
            scope.cancel()
        }
    }
}
