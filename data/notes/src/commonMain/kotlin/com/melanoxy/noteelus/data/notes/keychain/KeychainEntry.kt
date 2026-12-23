package com.melanoxy.noteelus.data.notes.keychain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class KeychainEntryKind {
    LOGIN,
    CARD,
    SECURE_NOTE,
}

@Serializable
data class KeychainCustomField(
    val id: String,
    val label: String,
    val value: String,
    val concealed: Boolean = false,
)

@Serializable
data class PasswordHistoryItem(
    val password: String,
    val changedAtMillis: Long,
)

/**
 * Structured payload sealed inside `NoteEntity.sealedBody` for entries living inside a Keychain
 * container (`ContainerEntity.isKeychain == true`). `NoteEntity.title` (sealed in `sealedHead`)
 * always mirrors [title].
 */
@Serializable
data class KeychainEntry(
    val version: Int = 1,
    val kind: KeychainEntryKind = KeychainEntryKind.LOGIN,
    val title: String = "",
    val username: String = "",
    val password: String = "",
    val urls: List<String> = emptyList(),
    val androidPackages: List<String> = emptyList(),
    val totpSecret: String = "",
    val cardholderName: String = "",
    val cardNumber: String = "",
    val cardExpiryMonth: String = "",
    val cardExpiryYear: String = "",
    val cardCvv: String = "",
    val cardPin: String = "",
    val secretCategory: String = "",
    val secretValue: String = "",
    val notes: String = "",
    val customFields: List<KeychainCustomField> = emptyList(),
    val passwordHistory: List<PasswordHistoryItem> = emptyList(),
)

enum class CardBrand {
    VISA,
    MASTERCARD,
    AMEX,
    CB,
    DISCOVER,
    OTHER,
}

object KeychainCodec {
    private const val MAX_HISTORY = 20

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun encode(entry: KeychainEntry): String = json.encodeToString(KeychainEntry.serializer(), entry)

    fun decode(rawContent: String, fallbackTitle: String = ""): KeychainEntry {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return KeychainEntry(title = fallbackTitle)
        return runCatching {
            val decoded = json.decodeFromString(KeychainEntry.serializer(), trimmed)
            if (decoded.title.isBlank() && fallbackTitle.isNotBlank()) {
                decoded.copy(title = fallbackTitle)
            } else {
                decoded
            }
        }.getOrElse {
            // Defensive fallback if an unexpected non-JSON text landed here: preserve it as a Secure Note
            KeychainEntry(
                kind = KeychainEntryKind.SECURE_NOTE,
                title = fallbackTitle.ifBlank { "Note" },
                notes = rawContent,
            )
        }
    }

    /**
     * Updates the password of [current], pushing the previous non-empty password into
     * [KeychainEntry.passwordHistory] (deduplicated at head, capped at [MAX_HISTORY]).
     */
    fun withUpdatedPassword(
        current: KeychainEntry,
        next: KeychainEntry,
        changedAtMillis: Long,
    ): KeychainEntry {
        val prevPwd = current.password
        if (prevPwd.isEmpty() || prevPwd == next.password) return next
        val deduped = next.passwordHistory.filterNot { it.password == prevPwd }
        val updatedHistory = (listOf(PasswordHistoryItem(prevPwd, changedAtMillis)) + deduped).take(MAX_HISTORY)
        return next.copy(passwordHistory = updatedHistory)
    }

    fun normalizeCardDigits(cardNumber: String): String = cardNumber.filter { it.isDigit() }

    fun detectCardBrand(cardNumber: String): CardBrand {
        val digits = normalizeCardDigits(cardNumber)
        if (digits.isEmpty()) return CardBrand.OTHER
        if (digits.startsWith("4")) return CardBrand.VISA
        if (digits.startsWith("34") || digits.startsWith("37")) return CardBrand.AMEX
        if (digits.startsWith("6011") || digits.startsWith("65")) return CardBrand.DISCOVER
        val prefix2 = digits.take(2).toIntOrNull() ?: 0
        val prefix4 = digits.take(4).toIntOrNull() ?: 0
        if (prefix2 in 51..55 || prefix4 in 2221..2720) return CardBrand.MASTERCARD
        if (digits.startsWith("497") || digits.startsWith("50") || digits.startsWith("56")) return CardBrand.CB
        return CardBrand.OTHER
    }

    fun formatCardNumber(cardNumber: String, masked: Boolean): String {
        val digits = normalizeCardDigits(cardNumber)
        if (digits.isEmpty()) return ""
        if (masked) {
            val last4 = digits.takeLast(4)
            return if (digits.length == 15) {
                "•••• •••••• •$last4"
            } else {
                "•••• •••• •••• $last4"
            }
        }
        return if (digits.length == 15) {
            listOf(
                digits.substring(0, 4),
                digits.substring(4, 10),
                digits.substring(10),
            ).joinToString(" ")
        } else {
            digits.chunked(4).joinToString(" ")
        }
    }
}
