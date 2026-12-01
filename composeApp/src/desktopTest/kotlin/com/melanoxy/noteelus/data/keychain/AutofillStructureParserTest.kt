package com.melanoxy.noteelus.data.keychain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AutofillStructureParserTest {

    @Test
    fun detectsLoginFieldsWithFrenchAndEnglishHintsAndHtmlAutocomplete() {
        val nodes = listOf(
            AutofillNodeSnapshot(
                nodeKey = "n0",
                webDomain = "https://accounts.example.com/login",
                htmlTag = "input",
                htmlAutocomplete = "username",
                hint = "Identifiant ou courriel",
                textValue = "alice@example.com",
            ),
            AutofillNodeSnapshot(
                nodeKey = "n1",
                htmlTag = "input",
                htmlType = "password",
                hint = "Mot de passe",
                isPasswordInputType = true,
                textValue = "secret123",
            ),
            AutofillNodeSnapshot(
                nodeKey = "n2",
                htmlTag = "input",
                htmlAutocomplete = "one-time-code",
                hint = "Code 2FA",
            ),
        )
        val parsed = AutofillStructureParser.parse("com.android.chrome", nodes)
        assertTrue(parsed.hasLoginFields)
        assertEquals("accounts.example.com", parsed.webDomain)
        assertEquals("n0", parsed.usernameNodeKey)
        assertEquals("n1", parsed.passwordNodeKey)
        assertEquals("n2", parsed.otpNodeKey)
        assertEquals("alice@example.com", parsed.submittedUsername)
        assertEquals("secret123", parsed.submittedPassword)
    }

    @Test
    fun detectsCreditCardFields() {
        val nodes = listOf(
            AutofillNodeSnapshot(nodeKey = "c0", autofillHints = listOf("creditCardNumber")),
            AutofillNodeSnapshot(nodeKey = "c1", autofillHints = listOf("creditCardExpirationMonth")),
            AutofillNodeSnapshot(nodeKey = "c2", autofillHints = listOf("creditCardExpirationYear")),
            AutofillNodeSnapshot(nodeKey = "c3", autofillHints = listOf("creditCardSecurityCode")),
        )
        val parsed = AutofillStructureParser.parse("com.shop.app", nodes)
        assertTrue(parsed.hasCardFields)
        assertEquals("c0", parsed.cardNumberNodeKey)
        assertEquals("c1", parsed.cardExpMonthNodeKey)
        assertEquals("c2", parsed.cardExpYearNodeKey)
        assertEquals("c3", parsed.cardCvvNodeKey)
    }

    @Test
    fun ignoresNoteelusOwnPackage() {
        val nodes = listOf(
            AutofillNodeSnapshot(nodeKey = "n0", autofillHints = listOf("password"), isPasswordInputType = true),
        )
        val parsed = AutofillStructureParser.parse("com.melanoxy.noteelus", nodes)
        assertFalse(parsed.hasFillableFields)
        assertNull(parsed.passwordNodeKey)
    }
}
