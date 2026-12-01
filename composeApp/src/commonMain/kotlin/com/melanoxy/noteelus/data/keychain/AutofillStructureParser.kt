package com.melanoxy.noteelus.data.keychain

data class AutofillNodeSnapshot(
    val nodeKey: String,
    val autofillHints: List<String> = emptyList(),
    val webDomain: String? = null,
    val htmlTag: String? = null,
    val htmlType: String? = null,
    val htmlName: String? = null,
    val htmlId: String? = null,
    val htmlAutocomplete: String? = null,
    val idEntry: String? = null,
    val hint: String? = null,
    val isPasswordInputType: Boolean = false,
    val isEmailInputType: Boolean = false,
    val isNumberInputType: Boolean = false,
    val isFocused: Boolean = false,
    val textValue: String? = null,
)

data class ParsedAutofillRequest(
    val webDomain: String?,
    val activityPackage: String?,
    val usernameNodeKey: String?,
    val passwordNodeKey: String?,
    val cardNumberNodeKey: String?,
    val cardExpMonthNodeKey: String?,
    val cardExpYearNodeKey: String?,
    val cardCvvNodeKey: String?,
    val otpNodeKey: String?,
    val submittedUsername: String?,
    val submittedPassword: String?,
) {
    val hasLoginFields: Boolean get() = usernameNodeKey != null || passwordNodeKey != null
    val hasCardFields: Boolean get() = cardNumberNodeKey != null
    val hasFillableFields: Boolean get() = hasLoginFields || hasCardFields || otpNodeKey != null
    val allTargetKeys: List<String>
        get() = listOfNotNull(
            usernameNodeKey,
            passwordNodeKey,
            cardNumberNodeKey,
            cardExpMonthNodeKey,
            cardExpYearNodeKey,
            cardCvvNodeKey,
            otpNodeKey,
        ).distinct()
}

/**
 * Pure-Kotlin AssistStructure classifier for Android Autofill (login, credit card, OTP).
 * Supports Android `autofillHints`, W3C HTML `autocomplete`, `inputType`, `idEntry`, and FR/EN labels.
 */
object AutofillStructureParser {
    private const val OWN_PACKAGE = "com.melanoxy.noteelus"

    fun parse(
        activityPackage: String?,
        nodes: List<AutofillNodeSnapshot>,
    ): ParsedAutofillRequest {
        val pkg = activityPackage?.trim()?.takeIf { it.isNotEmpty() }
        if (pkg == OWN_PACKAGE) {
            return ParsedAutofillRequest(
                webDomain = null,
                activityPackage = pkg,
                usernameNodeKey = null,
                passwordNodeKey = null,
                cardNumberNodeKey = null,
                cardExpMonthNodeKey = null,
                cardExpYearNodeKey = null,
                cardCvvNodeKey = null,
                otpNodeKey = null,
                submittedUsername = null,
                submittedPassword = null,
            )
        }

        val webDomain = nodes.firstNotNullOfOrNull { node ->
            node.webDomain?.trim()?.takeIf { it.isNotEmpty() }?.let(KeychainUrlMatcher::normalizeHost)
        }

        var usernameKey: String? = null
        var passwordKey: String? = null
        var cardNumberKey: String? = null
        var cardExpMonthKey: String? = null
        var cardExpYearKey: String? = null
        var cardCvvKey: String? = null
        var otpKey: String? = null
        var submittedUser: String? = null
        var submittedPass: String? = null

        for (node in nodes) {
            val hints = node.autofillHints.map { it.lowercase() }
            val ac = node.htmlAutocomplete?.lowercase().orEmpty()
            val htmlType = node.htmlType?.lowercase().orEmpty()
            val tag = node.htmlTag?.lowercase().orEmpty()
            val meta = listOfNotNull(node.idEntry, node.hint, node.htmlName, node.htmlId)
                .joinToString(" ")
                .lowercase()

            val isHtmlInput = tag.isEmpty() || tag == "input" || tag == "select" || tag == "textarea"
            if (!isHtmlInput) continue

            when {
                // OTP / 2FA
                "one-time-code" in ac || "otp" in hints || containsAny(meta, "totp", "2fa", "one-time", "verification code", "code de vérification") -> {
                    if (otpKey == null) otpKey = node.nodeKey
                }

                // Credit Card
                "creditcardnumber" in hints || "cc-number" in ac || containsAny(meta, "cardnumber", "card_number", "numéro de carte") -> {
                    if (cardNumberKey == null) cardNumberKey = node.nodeKey
                }
                "creditcardexpirationmonth" in hints || "cc-exp-month" in ac -> {
                    if (cardExpMonthKey == null) cardExpMonthKey = node.nodeKey
                }
                "creditcardexpirationyear" in hints || "cc-exp-year" in ac -> {
                    if (cardExpYearKey == null) cardExpYearKey = node.nodeKey
                }
                "creditcardsecuritycode" in hints || "cc-csc" in ac || containsAny(meta, "cvv", "cvc", "security code", "cryptogramme") -> {
                    if (cardCvvKey == null) cardCvvKey = node.nodeKey
                }

                // Password
                "password" in hints || "new-password" in ac || "current-password" in ac ||
                    htmlType == "password" || node.isPasswordInputType ||
                    containsAny(meta, "password", "passwort", "mot de passe", "passwd", "pwd") -> {
                    if (passwordKey == null) {
                        passwordKey = node.nodeKey
                        submittedPass = node.textValue
                    }
                }

                // Username / Email
                "username" in hints || "emailaddress" in hints || "email" in hints ||
                    "username" in ac || "email" in ac || htmlType == "email" || node.isEmailInputType ||
                    containsAny(meta, "username", "user_name", "userid", "email", "e-mail", "courriel", "identifiant", "login") -> {
                    if (usernameKey == null) {
                        usernameKey = node.nodeKey
                        submittedUser = node.textValue
                    }
                }
            }
        }

        return ParsedAutofillRequest(
            webDomain = webDomain,
            activityPackage = pkg,
            usernameNodeKey = usernameKey,
            passwordNodeKey = passwordKey,
            cardNumberNodeKey = cardNumberKey,
            cardExpMonthNodeKey = cardExpMonthKey,
            cardExpYearNodeKey = cardExpYearKey,
            cardCvvNodeKey = cardCvvKey,
            otpNodeKey = otpKey,
            submittedUsername = submittedUser,
            submittedPassword = submittedPass,
        )
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean =
        needles.any { it in haystack }
}
