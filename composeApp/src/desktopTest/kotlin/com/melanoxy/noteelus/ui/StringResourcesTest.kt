package com.melanoxy.noteelus.ui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

// The English and the French string files hold the same names, so that no text falls back or is lost
class StringResourcesTest {

    private fun namesIn(folder: String): Set<String> {
        val file = File("src/commonMain/composeResources/$folder/strings.xml")
        return Regex("""<string\s+name="([^"]+)"""").findAll(file.readText()).map { it.groupValues[1] }.toSet()
    }

    @Test
    fun everyEnglishStringExistsInFrenchAndTheReverse() {
        val english = namesIn("values")
        val french = namesIn("values-fr-rFR")
        assertEquals(emptySet(), english - french, "in English only")
        assertEquals(emptySet(), french - english, "in French only")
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
        val offending = listOf("values", "values-fr-rFR").flatMap { folder ->
            val file = File("src/commonMain/composeResources/$folder/strings.xml")
            tagValue.findAll(file.readText()).mapNotNull { match ->
                val value = match.groupValues[2]
                if (invalidBackslash.containsMatchIn(value)) "$folder: ${match.value}" else null
            }
        }
        assertEquals(emptyList(), offending, "strings containing literal backslash escapes")
    }
}
