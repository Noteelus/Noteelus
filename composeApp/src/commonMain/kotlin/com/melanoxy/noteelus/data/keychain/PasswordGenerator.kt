package com.melanoxy.noteelus.data.keychain

import com.melanoxy.noteelus.core.crypto.lock.secureRandomBytes
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntryKind
import kotlin.math.log2

data class PasswordGenOptions(
    val length: Int = 20,
    val uppercase: Boolean = true,
    val lowercase: Boolean = true,
    val digits: Boolean = true,
    val symbols: Boolean = true,
    val excludeAmbiguous: Boolean = false,
    val passphraseMode: Boolean = false,
    val wordCount: Int = 5,
    val separator: String = "-",
    val capitalizeWords: Boolean = true,
    val includeNumber: Boolean = true,
)

enum class StrengthTier {
    WEAK,
    FAIR,
    GOOD,
    STRONG,
}

data class PasswordStrength(
    val score: Int,
    val entropyBits: Double,
    val tier: StrengthTier,
)

data class KeychainAuditReport(
    val weakEntries: List<KeychainRecord>,
    val reusedGroups: List<List<KeychainRecord>>,
    val missingTotpLogins: List<KeychainRecord>,
    val totalCount: Int,
) {
    val issueCount: Int get() = weakEntries.size + reusedGroups.sumOf { it.size }
}

/**
 * CSPRNG password & passphrase generator + entropy/audit analyzer powered by [secureRandomBytes].
 */
object PasswordGenerator {
    private const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val LOWER = "abcdefghijklmnopqrstuvwxyz"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#$%^&*()-_=+[]{};:,.?/"
    private val AMBIGUOUS = setOf('0', 'O', 'o', '1', 'l', 'I')

    fun generate(options: PasswordGenOptions = PasswordGenOptions()): String {
        if (options.passphraseMode) return generatePassphrase(options)
        val length = options.length.coerceIn(6, 128)
        val pools = buildList {
            if (options.uppercase) add(filterAmbiguous(UPPER, options.excludeAmbiguous))
            if (options.lowercase) add(filterAmbiguous(LOWER, options.excludeAmbiguous))
            if (options.digits) add(filterAmbiguous(DIGITS, options.excludeAmbiguous))
            if (options.symbols) add(filterAmbiguous(SYMBOLS, options.excludeAmbiguous))
        }.filter { it.isNotEmpty() }.ifEmpty {
            listOf(filterAmbiguous(LOWER, options.excludeAmbiguous))
        }

        val combined = pools.joinToString("")
        val chars = CharArray(length)
        // Guarantee at least one character from each enabled pool
        val guaranteed = pools.take(length)
        for (i in guaranteed.indices) {
            val pool = guaranteed[i]
            chars[i] = pool[randomInt(pool.length)]
        }
        for (i in guaranteed.size until length) {
            chars[i] = combined[randomInt(combined.length)]
        }
        // Fisher-Yates shuffle using CSPRNG
        for (i in chars.lastIndex downTo 1) {
            val j = randomInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return chars.concatToString()
    }

    private fun generatePassphrase(options: PasswordGenOptions): String {
        val count = options.wordCount.coerceIn(3, 12)
        val numberIdx = if (options.includeNumber) randomInt(count) else -1
        val words = List(count) { idx ->
            val raw = PASSPHRASE_WORDS[randomInt(PASSPHRASE_WORDS.size)]
            val styled = if (options.capitalizeWords) {
                raw.replaceFirstChar { it.uppercaseChar() }
            } else {
                raw
            }
            if (idx == numberIdx) "$styled${randomInt(100)}" else styled
        }
        return words.joinToString(options.separator.ifEmpty { "-" })
    }

    fun evaluateStrength(password: String): PasswordStrength {
        if (password.isEmpty()) return PasswordStrength(0, 0.0, StrengthTier.WEAK)
        var pool = 0
        if (password.any { it in 'a'..'z' }) pool += 26
        if (password.any { it in 'A'..'Z' }) pool += 26
        if (password.any { it in '0'..'9' }) pool += 10
        if (password.any { !it.isLetterOrDigit() }) pool += 32
        if (pool == 0) pool = 26

        val uniqueChars = password.toSet().size
        val repetitionFactor = (uniqueChars.toDouble() / password.length.toDouble()).coerceIn(0.35, 1.0)
        val rawEntropy = password.length * log2(pool.toDouble()) * repetitionFactor
        val isCommon = password.lowercase() in COMMON_PASSWORDS
        val entropy = if (isCommon) minOf(rawEntropy, 18.0) else rawEntropy

        val (score, tier) = when {
            entropy < 36.0 || password.length < 8 || isCommon -> 1 to StrengthTier.WEAK
            entropy < 54.0 -> 2 to StrengthTier.FAIR
            entropy < 75.0 -> 3 to StrengthTier.GOOD
            else -> 4 to StrengthTier.STRONG
        }
        return PasswordStrength(score = score, entropyBits = entropy, tier = tier)
    }

    fun auditEntries(records: List<KeychainRecord>): KeychainAuditReport {
        val logins = records.filter { it.entry.kind == KeychainEntryKind.LOGIN && it.entry.password.isNotEmpty() }
        val weak = logins.filter { evaluateStrength(it.entry.password).tier == StrengthTier.WEAK }
        val reused = logins.groupBy { it.entry.password }
            .values
            .filter { it.size > 1 }
            .sortedByDescending { it.size }
        val missingTotp = logins.filter { it.entry.totpSecret.isBlank() }
        return KeychainAuditReport(
            weakEntries = weak,
            reusedGroups = reused,
            missingTotpLogins = missingTotp,
            totalCount = logins.size,
        )
    }

    private fun filterAmbiguous(source: String, exclude: Boolean): String =
        if (!exclude) source else source.filterNot { it in AMBIGUOUS }

    private fun randomInt(bound: Int): Int {
        if (bound <= 1) return 0
        val limit = (Int.MAX_VALUE / bound) * bound
        while (true) {
            val bytes = secureRandomBytes(4)
            val value = ((bytes[0].toInt() and 0x7f) shl 24) or
                ((bytes[1].toInt() and 0xff) shl 16) or
                ((bytes[2].toInt() and 0xff) shl 8) or
                (bytes[3].toInt() and 0xff)
            if (value < limit) return value % bound
        }
    }

    private val COMMON_PASSWORDS = setOf(
        "password", "123456", "12345678", "123456789", "qwerty", "azerty",
        "admin", "letmein", "welcome", "motdepasse", "soleil", "abc123",
    )

    // Compact curated offline FR + EN passphrase dictionary (256 clean, unambiguous words)
    private val PASSPHRASE_WORDS = listOf(
        "acier", "aigle", "alpin", "ambre", "ancre", "angle", "anode", "appel",
        "arbre", "arome", "aspen", "astre", "atlas", "atome", "aube", "avril",
        "azure", "badge", "baie", "balai", "bambou", "barque", "basalt", "bassin",
        "bateau", "beacon", "beaver", "belier", "berceau", "berry", "bison", "blanc",
        "blizzard", "bocal", "bois", "bonze", "boussole", "braise", "branche", "brise",
        "bronze", "brume", "buisson", "bulle", "bureau", "cabane", "cactus", "cadran",
        "caillou", "calme", "camera", "camion", "canal", "canard", "canyon", "capot",
        "carafe", "carbone", "cargo", "carmin", "carnet", "cascade", "casque", "castor",
        "cedre", "cerise", "chalet", "champ", "chant", "chapeau", "charme", "chene",
        "cheval", "chiffre", "chrome", "cible", "cigale", "ciment", "circon", "citron",
        "clair", "clapet", "cloche", "clous", "cobalt", "cocoon", "coffre", "colline",
        "comete", "compas", "conque", "corail", "corde", "corbeau", "cosmos", "coton",
        "coude", "coupole", "courant", "coyote", "crabe", "cratere", "crayon", "creme",
        "cristal", "crocus", "cuivre", "cycle", "dahlia", "dalle", "dauphin", "delta",
        "desert", "diamant", "digue", "disque", "dolmen", "domino", "donjon", "dragon",
        "drapeau", "dune", "duvet", "eclair", "ecorce", "ecran", "ecume", "edifice",
        "elan", "eclipse", "email", "emeraude", "enclume", "energie", "enigma", "erable",
        "escale", "espace", "etain", "etang", "etoile", "etrier", "fable", "falaise",
        "falcon", "farine", "faucon", "fenetre", "feuille", "fievre", "figue", "filtre",
        "flamme", "flaque", "fleur", "fleuve", "flocon", "flute", "foire", "fontaine",
        "foret", "forge", "fossile", "foudre", "fougere", "foyer", "fraise", "framboise",
        "fregate", "fresque", "frisson", "fruit", "fusee", "galet", "galaxie", "gant",
        "garage", "garcon", "gazelle", "geant", "gecko", "gelule", "genet", "geyser",
        "gibier", "girafe", "givre", "glace", "glacier", "glaive", "globe", "glorie",
        "gondole", "gorge", "gouffre", "graine", "granit", "grappe", "grele", "grenat",
        "griffe", "grillon", "grotte", "guitare", "haltere", "hamac", "hangar", "harpe",
        "hasard", "hauteur", "herbe", "herisson", "herme", "hibou", "horizon", "horloge",
        "huile", "humour", "huppe", "iceberg", "icone", "idylle", "igloo", "image",
        "impact", "indice", "indigo", "infini", "insecte", "instant", "iris", "ivoire",
        "jade", "jaguar", "jardin", "jasmin", "javelot", "jeton", "jonquille", "journal",
        "joyau", "jujube", "jungle", "jupiter", "kayak", "kermesse", "kiwi", "koala",
        "lac", "lagune", "laine", "lampe", "lance", "lanterne", "lapin", "laurier",
        "lavande", "legende", "lemur", "lentille", "leopard", "levier", "lezard", "liane",
    )
}
