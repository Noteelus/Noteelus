package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.notee.NoteeKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class NoteeKeyTextTest {

    private val secrets = listOf(
        "ghp_secret",
        "",
        "two\nlines\r\nand a third\r",
        "  spaces  inside and at the ends  ",
        "é€😀 and 東京",
        "\u0000\t\u0007\u007F\u001B[0m",
        "{{github}} \${ville} \$top",
        "a=b; c==",
        "x".repeat(10_000),
    )

    @Test
    fun aKeyComesBackWhateverItsSecretHolds() {
        secrets.forEach { secret ->
            val key = noteeKeyOfText(noteeKeyText(NoteeKey("api.github.com", secret)))
            assertNotNull(key, "the key of a secret of ${secret.length} characters")
            assertEquals("api.github.com", key.host)
            assertEquals(secret, key.secret, "a secret of ${secret.length} characters")
        }
    }

    @Test
    fun theHostComesBackToo() {
        listOf("api.github.com", "", "a host with\na line break", "localhost:8443").forEach { host ->
            assertEquals(host, noteeKeyOfText(noteeKeyText(NoteeKey(host, "s")))?.host)
        }
    }

    // A store that lists its items line by line, as secret-tool does, can never be misread
    @Test
    fun theTextHoldsNoLineBreakNorAnyControlCharacter() {
        secrets.forEach { secret ->
            val text = noteeKeyText(NoteeKey("api.github.com", secret))
            assertFalse(text.any { it < ' ' || it == '\u007F' }, "the text of a secret of ${secret.length} characters")
        }
    }

    @Test
    fun theTextNeverShowsTheSecret() {
        val text = noteeKeyText(NoteeKey("api.github.com", "ghp_visible_secret"))
        assertFalse("ghp_visible_secret" in text)
    }

    @Test
    fun aTextThatIsNoKeyGivesNull() {
        listOf("", "Z2hw", "a b c", "!!!! ????", "Z2hw  Z2hw", "Z2hw\nZ2hw").forEach { text ->
            assertNull(noteeKeyOfText(text), "« $text »")
        }
    }
}
