package com.melanoxy.noteelus.data.install

import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

// The small server of the phone guide: one file at one random path, GET only, closed with the guide
class DesktopPhoneInstallerTest {

    private val apk = ByteArray(5000) { (it * 31).toByte() }

    private fun installer(lifetime: Long = 60_000L) =
        DesktopPhoneInstaller(apk = { apk }, hostAddress = { "127.0.0.1" }, lifetimeMillis = lifetime)

    private fun serving(session: PhoneInstallSession) = assertIs<PhoneInstallOffer.Serving>(session.offer).url

    private fun request(url: String, method: String = "GET"): Pair<Int, ByteArray> {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        connection.requestMethod = method
        return try {
            connection.responseCode to (if (connection.responseCode == 200) connection.inputStream.readBytes() else ByteArray(0))
        } finally {
            connection.disconnect()
        }
    }

    @Test
    fun theFileIsServedByteForByteAtItsPath() {
        val session = installer().open()
        try {
            val (code, body) = request(serving(session))
            assertEquals(200, code)
            assertContentEquals(apk, body)
        } finally {
            session.close()
        }
    }

    @Test
    fun everyOtherPathAndMethodIsRefused() {
        val session = installer().open()
        try {
            val url = serving(session)
            val root = url.substringBeforeLast('/') + "/"
            assertEquals(404, request(root).first)
            assertEquals(404, request(url + "x").first)
            assertEquals(404, request(url + "/").first)
            assertEquals(404, request(root + "Noteelus.apk").first)
            assertEquals(405, request(url, "POST").first)
            assertEquals(405, request(url, "HEAD").first)
            assertEquals(405, request(url, "PUT").first)
            // The file is still there for the phone after all that
            assertEquals(200, request(url).first)
        } finally {
            session.close()
        }
    }

    @Test
    fun thePathIsRandomAndTheAddressIsTheOneGiven() {
        val first = installer().open()
        val second = installer().open()
        try {
            assertTrue(serving(first).startsWith("http://127.0.0.1:"))
            assertNotEquals(serving(first).substringAfterLast('/'), serving(second).substringAfterLast('/'))
            assertTrue(serving(first).substringAfterLast('/').length >= 32)
        } finally {
            first.close()
            second.close()
        }
    }

    @Test
    fun closingTheGuideStopsTheServer() {
        val session = installer().open()
        val url = serving(session)
        assertEquals(200, request(url).first)
        session.close()
        assertFalse(session.isOpen.value)
        assertFailsWith<ConnectException> { request(url) }
    }

    @Test
    fun theServerClosesByItselfAfterTheTimeLimit() {
        val session = installer(lifetime = 200L).open()
        val url = serving(session)
        val deadline = System.currentTimeMillis() + 5_000
        while (session.isOpen.value && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertFalse(session.isOpen.value)
        assertFailsWith<ConnectException> { request(url) }
    }

    @Test
    fun withoutAnApkTheOfferSaysSoAndNothingIsServed() {
        val session = DesktopPhoneInstaller(apk = { null }, hostAddress = { "127.0.0.1" }).open()
        assertEquals(PhoneInstallOffer.NoApk, session.offer)
        assertFalse(session.isOpen.value)
    }

    @Test
    fun withoutANetworkTheOfferSaysSo() {
        val session = DesktopPhoneInstaller(apk = { apk }, hostAddress = { null }).open()
        assertEquals(PhoneInstallOffer.NoNetwork, session.offer)
        assertFalse(session.isOpen.value)
    }
}
