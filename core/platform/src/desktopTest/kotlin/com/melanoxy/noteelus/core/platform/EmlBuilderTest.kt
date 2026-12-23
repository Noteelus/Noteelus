package com.melanoxy.noteelus.data.services

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalEncodingApi::class)
class EmlBuilderTest {

    @Test
    fun buildEmlDraftPlainOnlyWithUtf8Subject() {
        val eml = buildEmlDraft(
            EmailDraft(
                subject = "Résumé d'été",
                plainBody = "Bonjour, voici la note.",
            )
        ).decodeToString()

        assertTrue(eml.contains("X-Unsent: 1\r\n"))
        assertTrue(eml.contains("MIME-Version: 1.0\r\n"))
        val expectedSubject = "=?UTF-8?B?${Base64.encode("Résumé d'été".encodeToByteArray())}?="
        assertTrue(eml.contains("Subject: $expectedSubject\r\n"))
        assertTrue(eml.contains("Content-Type: text/plain; charset=\"UTF-8\"\r\n"))
        assertFalse(eml.contains("multipart/"))
        val bodyPart = eml.substringAfter("\r\n\r\n").replace("\r\n", "")
        assertEquals("Bonjour, voici la note.", Base64.decode(bodyPart).decodeToString())
    }

    @Test
    fun buildEmlDraftPlainAndHtmlUsesMultipartAlternative() {
        val eml = buildEmlDraft(
            EmailDraft(
                subject = "Hello",
                plainBody = "Plain text",
                htmlBody = "<p>HTML text</p>",
            )
        ).decodeToString()

        assertTrue(eml.contains("Subject: Hello\r\n"))
        assertTrue(eml.contains("Content-Type: multipart/alternative; boundary="))
        assertTrue(eml.contains("Content-Type: text/plain; charset=\"UTF-8\"\r\n"))
        assertTrue(eml.contains("Content-Type: text/html; charset=\"UTF-8\"\r\n"))
    }

    @Test
    fun buildEmlDraftAttachmentsOnlyUsesMultipartMixed() {
        val bytes = ByteArray(120) { it.toByte() }
        val eml = buildEmlDraft(
            EmailDraft(
                subject = "Photo",
                attachments = listOf(
                    EmailAttachment("rapport été.pdf", "application/pdf", bytes),
                ),
            )
        ).decodeToString()

        assertTrue(eml.contains("Content-Type: multipart/mixed; boundary="))
        assertFalse(eml.contains("multipart/alternative"))
        assertTrue(eml.contains("Content-Type: application/pdf; name=\"=?UTF-8?B?"))
        assertTrue(eml.contains("Content-Disposition: attachment; filename=\"=?UTF-8?B?"))
        val base64Lines = eml.split("\r\n").filter { it.matches(Regex("^[A-Za-z0-9+/=]{1,}$")) }
        assertTrue(base64Lines.all { it.length <= 76 })
        assertTrue(base64Lines.any { it.length == 76 })
    }

    @Test
    fun buildEmlDraftFullMixedWithAlternativeAndAttachments() {
        val eml = buildEmlDraft(
            EmailDraft(
                subject = "Complete",
                plainBody = "Text body",
                htmlBody = "<p>Html body</p>",
                attachments = listOf(
                    EmailAttachment("note.pdf", "application/pdf", "%PDF-1.4".encodeToByteArray()),
                    EmailAttachment("dir/evil\"name:1.txt", "text/plain", "hi".encodeToByteArray()),
                ),
            )
        ).decodeToString()

        assertTrue(eml.contains("Content-Type: multipart/mixed; boundary="))
        assertTrue(eml.contains("Content-Type: multipart/alternative; boundary="))
        assertTrue(eml.contains("filename=\"note.pdf\""))
        assertTrue(eml.contains("filename=\"dir_evil_name_1.txt\""))
        assertFalse(eml.contains("dir/evil\"name"))
    }

    @Test
    fun buildMailtoUriEncodesSubjectAndBody() {
        val uri = buildMailtoUri("Note d'été", "Ligne 1\nLigne 2 & more")
        assertTrue(uri.startsWith("mailto:?subject="))
        assertTrue(uri.contains("&body="))
        assertTrue(uri.contains("%0A"))
        assertTrue(uri.contains("%26"))
        assertFalse(uri.contains("\n"))
    }

    @Test
    fun noteToEmailPlainTextAndHtmlReplaceEmbeds() {
        val content = """
            # Titre
            Voici un document :
            ![Mon rapport](uuid-1234.pdf){width=80%}
        """.trimIndent()
        val names = mapOf("uuid-1234.pdf" to "Rapport.pdf")

        val plain = noteToEmailPlainText("Titre", content, names)
        assertTrue(plain.contains("[Rapport.pdf]"))
        assertFalse(plain.contains("uuid-1234.pdf"))
        assertFalse(plain.contains("{width=80%}"))

        val html = noteToEmailHtml("Titre", content, names)
        assertTrue(html.contains("<!DOCTYPE html>"))
        assertTrue(html.contains("Rapport.pdf"))
        assertFalse(html.contains("uuid-1234.pdf"))
    }

    @Test
    fun mimeTypeForFileNameMapsCommonExtensions() {
        assertEquals("application/pdf", mimeTypeForFileName("doc.PDF"))
        assertEquals("image/jpeg", mimeTypeForFileName("photo.jpg"))
        assertEquals("image/png", mimeTypeForFileName("pic.png"))
        assertEquals("video/mp4", mimeTypeForFileName("clip.mp4"))
        assertEquals("audio/mpeg", mimeTypeForFileName("track.mp3"))
        assertEquals("application/zip", mimeTypeForFileName("archive.zip"))
        assertEquals("application/octet-stream", mimeTypeForFileName("mystery.xyz"))
    }
}
