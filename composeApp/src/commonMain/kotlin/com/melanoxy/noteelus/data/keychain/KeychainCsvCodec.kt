package com.melanoxy.noteelus.data.keychain

import com.melanoxy.noteelus.data.notes.keychain.KeychainEntry
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntryKind

enum class CsvSourceFormat {
    BITWARDEN,
    CHROME_OR_EDGE,
    FIREFOX,
    KEEPASSXC,
    ONEPASSWORD,
    GENERIC,
}

data class CsvParseResult(
    val format: CsvSourceFormat,
    val entries: List<KeychainEntry>,
    val skippedRows: Int,
)

/**
 * RFC 4180 CSV parser & exporter supporting Bitwarden, Chrome/Brave/Edge, Firefox, KeePassXC,
 * and 1Password CSV exports.
 */
object KeychainCsvCodec {

    fun parse(csvText: String): CsvParseResult {
        val rows = parseRows(csvText)
        if (rows.isEmpty()) return CsvParseResult(CsvSourceFormat.GENERIC, emptyList(), 0)
        val headers = rows.first().map { it.trim().lowercase().removePrefix("\uFEFF") }
        val format = detectFormat(headers)
        val col = headers.withIndex().associate { (i, h) -> h to i }

        fun cell(row: List<String>, vararg keys: String): String {
            for (k in keys) {
                val idx = col[k] ?: continue
                val value = row.getOrNull(idx)?.trim().orEmpty()
                if (value.isNotEmpty()) return value
            }
            return ""
        }

        val entries = mutableListOf<KeychainEntry>()
        var skipped = 0
        for (row in rows.drop(1)) {
            if (row.all { it.isBlank() }) continue
            val typeStr = cell(row, "type", "entry_type").lowercase()
            val title = cell(row, "name", "title")
            val urlRaw = cell(row, "login_uri", "url", "urls", "website", "uri")
            val username = cell(row, "login_username", "username", "user", "login")
            val password = cell(row, "login_password", "password", "pass")
            val totp = cell(row, "login_totp", "totp", "otpauth", "2fa")
            val notes = cell(row, "notes", "note", "extra", "comment")

            if (title.isBlank() && urlRaw.isBlank() && username.isBlank() && password.isBlank() && notes.isBlank()) {
                skipped++
                continue
            }

            val urls = urlRaw.split(',', ';', '\n', ' ')
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("androidapp://") }
            val androidPkgs = urlRaw.split(',', ';', '\n', ' ')
                .map { it.trim() }
                .filter { it.startsWith("androidapp://") }
                .map { it.removePrefix("androidapp://").trim() }
                .filter { it.isNotEmpty() }

            val kind = when {
                typeStr == "note" || typeStr == "secure note" || (username.isBlank() && password.isBlank() && urls.isEmpty() && notes.isNotBlank()) ->
                    KeychainEntryKind.SECURE_NOTE
                else -> KeychainEntryKind.LOGIN
            }
            val resolvedTitle = title.ifBlank {
                urls.firstOrNull()?.let { KeychainUrlMatcher.normalizeHost(it) } ?: username.ifBlank { "Imported entry" }
            }

            entries += KeychainEntry(
                kind = kind,
                title = resolvedTitle,
                username = username,
                password = password,
                urls = urls,
                androidPackages = androidPkgs,
                totpSecret = totp,
                notes = notes,
            )
        }
        return CsvParseResult(format, entries, skipped)
    }

    fun export(records: List<KeychainRecord>): String {
        val sb = StringBuilder()
        sb.appendLine("type,name,url,username,password,totp,notes")
        for (rec in records) {
            val e = rec.entry
            val type = when (e.kind) {
                KeychainEntryKind.LOGIN -> "login"
                KeychainEntryKind.CARD -> "card"
                KeychainEntryKind.SECURE_NOTE -> "note"
            }
            val allUrls = (e.urls + e.androidPackages.map { "androidapp://$it" }).joinToString(";")
            val notes = buildString {
                if (e.notes.isNotBlank()) append(e.notes)
                if (e.kind == KeychainEntryKind.CARD) {
                    if (isNotEmpty()) append("\n")
                    append("Cardholder: ${e.cardholderName}\nNumber: ${e.cardNumber}\nExp: ${e.cardExpiryMonth}/${e.cardExpiryYear}")
                }
                if (e.kind == KeychainEntryKind.SECURE_NOTE && e.secretValue.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append(e.secretValue)
                }
            }
            sb.append(csvEscape(type)).append(',')
                .append(csvEscape(e.title)).append(',')
                .append(csvEscape(allUrls)).append(',')
                .append(csvEscape(e.username)).append(',')
                .append(csvEscape(e.password)).append(',')
                .append(csvEscape(e.totpSecret)).append(',')
                .append(csvEscape(notes)).append('\n')
        }
        return sb.toString()
    }

    private fun detectFormat(headers: List<String>): CsvSourceFormat {
        val set = headers.toSet()
        return when {
            "login_uri" in set || "login_username" in set || "login_password" in set -> CsvSourceFormat.BITWARDEN
            "group" in set && "title" in set && "password" in set -> CsvSourceFormat.KEEPASSXC
            "httpRealm" in set || ("url" in set && "username" in set && "password" in set && "name" !in set && "title" !in set) ->
                CsvSourceFormat.FIREFOX
            "name" in set && "url" in set && "username" in set && "password" in set -> CsvSourceFormat.CHROME_OR_EDGE
            "title" in set && ("website" in set || "notes" in set) -> CsvSourceFormat.ONEPASSWORD
            else -> CsvSourceFormat.GENERIC
        }
    }

    private fun csvEscape(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (!needsQuotes) value else "\"${value.replace("\"", "\"\"")}\""
    }

    internal fun parseRows(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < input.length && input[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.clear()
                    }
                    '\r' -> {
                        if (i + 1 < input.length && input[i + 1] == '\n') i++
                        currentRow.add(field.toString())
                        field.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> field.append(c)
                }
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow)
        }
        return rows
    }
}
