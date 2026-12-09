package com.melanoxy.noteelus.ui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

// All localized string files hold the same names and placeholders, so that no text falls back or crashes
class StringResourcesTest {

    private val localeFolders = listOf(
        "values-fr-rFR",
        "values-es",
        "values-pt",
        "values-ru",
        "values-tr",
        "values-zh-rCN",
    )

    private fun namesIn(folder: String, tag: String = "string"): Set<String> {
        val file = File("src/commonMain/composeResources/$folder/strings.xml")
        return Regex("""<$tag\s+name\s*=\s*"([^"]+)"""").findAll(file.readText()).map { it.groupValues[1] }.toSet()
    }

    private fun valuesByName(folder: String): Map<String, String> {
        val file = File("src/commonMain/composeResources/$folder/strings.xml")
        return Regex("""<string\s+name\s*=\s*"([^"]+)"[^>]*>([\s\S]*?)</string>""")
            .findAll(file.readText())
            .associate { it.groupValues[1] to it.groupValues[2] }
    }

    private fun pluralsByName(folder: String): Map<String, Map<String, String>> {
        val file = File("src/commonMain/composeResources/$folder/strings.xml")
        val pluralRe = Regex("""<plurals\s+name\s*=\s*"([^"]+)">([\s\S]*?)</plurals>""")
        val itemRe = Regex("""<item\s+quantity="([^"]+)">([\s\S]*?)</item>""")
        return pluralRe.findAll(file.readText()).associate { match ->
            val items = itemRe.findAll(match.groupValues[2]).associate { it.groupValues[1] to it.groupValues[2] }
            match.groupValues[1] to items
        }
    }

    private fun placeholdersOf(value: String): List<String> =
        Regex("""%(?:\d+\$)?[sdfx]|%%""").findAll(value).map { it.value }.sorted().toList()

    @Test
    fun everyEnglishStringExistsInFrenchAndTheReverse() {
        val english = namesIn("values")
        val french = namesIn("values-fr-rFR")
        assertEquals(emptySet(), english - french, "in English only")
        assertEquals(emptySet(), french - english, "in French only")
    }

    @Test
    fun everyLocaleMatchesEnglishKeysAndPlurals() {
        val englishStrings = namesIn("values", "string")
        val englishPlurals = namesIn("values", "plurals")
        for (folder in localeFolders) {
            val localizedStrings = namesIn(folder, "string")
            assertEquals(emptySet(), englishStrings - localizedStrings, "missing strings in $folder")
            assertEquals(emptySet(), localizedStrings - englishStrings, "extra strings in $folder")

            val localizedPlurals = namesIn(folder, "plurals")
            assertEquals(emptySet(), englishPlurals - localizedPlurals, "missing plurals in $folder")
            assertEquals(emptySet(), localizedPlurals - englishPlurals, "extra plurals in $folder")
        }
    }

    @Test
    fun everyLocaleMatchesEnglishFormatSpecifiers() {
        val englishStrings = valuesByName("values")
        val englishPlurals = pluralsByName("values")
        for (folder in localeFolders) {
            val localizedStrings = valuesByName(folder)
            val stringDiffs = englishStrings.mapNotNull { (key, enValue) ->
                val locValue = localizedStrings[key] ?: return@mapNotNull "$folder/$key missing"
                if (placeholdersOf(locValue) != placeholdersOf(enValue)) {
                    "$folder/$key: expected ${placeholdersOf(enValue)}, got ${placeholdersOf(locValue)}"
                } else null
            }
            assertEquals(emptyList(), stringDiffs, "format specifier mismatch in $folder strings")

            val localizedPlurals = pluralsByName(folder)
            val pluralDiffs = englishPlurals.flatMap { (name, enItems) ->
                val locItems = localizedPlurals[name] ?: return@flatMap listOf("$folder/$name missing")
                locItems.mapNotNull { (qty, locValue) ->
                    val enRef = enItems[if (qty == "one") "one" else "other"] ?: enItems["other"].orEmpty()
                    if (placeholdersOf(locValue) != placeholdersOf(enRef)) {
                        "$folder/$name[$qty]: expected ${placeholdersOf(enRef)}, got ${placeholdersOf(locValue)}"
                    } else null
                }
            }
            assertEquals(emptyList(), pluralDiffs, "format specifier mismatch in $folder plurals")
        }
    }

    // Outside the composition the app's words are asked through utils/AppStrings.kt only: the library's
    // own getString, called on the window's thread, can freeze the app for good (the reason is told there)
    @Test
    fun noSourceAsksTheLibraryForItsWordsOutsideTheComposition() {
        val libraryCall = Regex("""org\.jetbrains\.compose\.resources\.(getString|getPluralString|getStringArray)\b""")
        val found = listOf("commonMain", "desktopMain", "androidMain", "iosMain")
            .flatMap { File("src/$it/kotlin").walkTopDown().filter { file -> file.extension == "kt" && file.name != "AppStrings.kt" } }
            .filter { libraryCall.containsMatchIn(it.readText()) }
            .map { it.name }
        assertEquals(emptyList(), found, "sources that ask the library itself")
    }

    // Compose Multiplatform's XML resource compiler encodes literal backslashes for \' and \" instead of unescaping them
    @Test
    fun noStringResourceContainsInvalidBackslashEscapes() {
        val tagValue = Regex("""<(string|item)\b[^>]*>([\s\S]*?)</\1>""")
        val invalidBackslash = Regex("""\\(?![nt]|u[0-9a-fA-F]{4})""")
        val offending = (listOf("values") + localeFolders).flatMap { folder ->
            val file = File("src/commonMain/composeResources/$folder/strings.xml")
            tagValue.findAll(file.readText()).mapNotNull { match ->
                val value = match.groupValues[2]
                if (invalidBackslash.containsMatchIn(value)) "$folder: ${match.value}" else null
            }
        }
        assertEquals(emptyList(), offending, "strings containing literal backslash escapes")
    }
}
