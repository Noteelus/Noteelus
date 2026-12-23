package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// How the text of a quote is read as a callout, when its first line is [!type]
class NoteeCalloutTest {

    @Test
    fun aQuoteWhoseFirstLineIsATypeIsACallout() {
        assertEquals(NoteeCallout(NoteeCalloutType.Tip, null, "Prendre les sacs."), readNoteeCallout("[!tip]\nPrendre les sacs."))
        assertEquals(NoteeCallout(NoteeCalloutType.Warning, null, "a\nb"), readNoteeCallout("[!warning]\na\nb"))
        assertEquals(NoteeCallout(NoteeCalloutType.Note, null, ""), readNoteeCallout("[!note]"))
    }

    // As every name of Notee 1, the type ignores case
    @Test
    fun theTypeIgnoresCase() {
        NoteeCalloutType.entries.forEach { type ->
            listOf(type.name, type.name.uppercase(), type.name.lowercase()).forEach { name ->
                assertEquals(type, readNoteeCallout("[!$name]\nx")?.type, name)
            }
        }
    }

    // As Obsidian draws it
    @Test
    fun aTypeNoteeDoesNotKnowIsANote() {
        assertEquals(NoteeCallout(NoteeCalloutType.Note, null, "x"), readNoteeCallout("[!foo]\nx"))
        assertEquals(NoteeCalloutType.Note, readNoteeCallout("[!a-b_2]")?.type)
    }

    // A + or a - folds a callout in Obsidian: it is read and left out, since a section folds with
    // :::details
    @Test
    fun theRestOfTheFirstLineIsItsTitle() {
        assertEquals(NoteeCallout(NoteeCalloutType.Note, "Plié", ""), readNoteeCallout("[!note]- Plié"))
        assertEquals(NoteeCallout(NoteeCalloutType.Tip, "Ouvert", "x"), readNoteeCallout("[!tip]+ Ouvert\nx"))
        assertEquals(NoteeCallout(NoteeCalloutType.Caution, "*Chaud*", ""), readNoteeCallout("[!caution]  *Chaud* "))
        assertEquals(NoteeCallout(NoteeCalloutType.Tip, null, ""), readNoteeCallout("[!tip]-"))
        assertEquals(NoteeCallout(NoteeCalloutType.Tip, "-", ""), readNoteeCallout("[!tip]--"))
    }

    @Test
    fun aQuoteWhoseFirstLineIsNoTypeIsNoCallout() {
        listOf("[!]", "[tip]", "[!ti p]", "[!tip", "x [!tip]", " [!tip]", "[!été]", "[!tip]x", "a\n[!tip]", "").forEach {
            assertNull(readNoteeCallout(it), it)
        }
    }
}
