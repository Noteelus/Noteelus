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
}
