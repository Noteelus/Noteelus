package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals

// The items of options= as spec 4.10 writes them: a comma list, each item trimmed, and an item with a
// space or a comma quoted on its own
class NoteeFieldOptionsTest {

    private fun optionsOf(line: String): List<String> {
        val directive = readNoteeDirective(line, 0, line.length) as NoteeBlock.Directive
        return (readNoteeField(directive) as NoteeField).options
    }

    @Test
    fun theExamplesOfTheSpecGiveTheirItems() {
        assertEquals(listOf("marché", "supérette"), noteeListItems("marché,supérette"))
        assertEquals(listOf("Super U", "Marché bio"), noteeListItems("\"Super U\",\"Marché bio\""))
        assertEquals(listOf("0,5 L", "1 L", "1,5 L"), noteeListItems("\"0,5 L\",\"1 L\",\"1,5 L\""))
        assertEquals(listOf("Super U", "marché"), noteeListItems("\"Super U\",marché"))
    }

    @Test
    fun itemsAreTrimmedAndEmptyOnesLeftOut() {
        assertEquals(listOf("a", "b"), noteeListItems("a ,b,"))
        assertEquals(emptyList(), noteeListItems(""))
    }

    @Test
    fun aChoiceFieldCarriesItsOptions() {
        assertEquals(listOf("marché", "Super U"), optionsOf("::var[Magasin]{magasin=marché options=marché,\"Super U\"}"))
        assertEquals(listOf("marché", "supérette"), optionsOf("::var[Magasin]{magasin=marché options=marché,supérette}"))
    }

    @Test
    fun aFieldWithoutOptionsHasNone() {
        assertEquals(emptyList(), optionsOf("::var[Fait]{fait=false}"))
    }
}
