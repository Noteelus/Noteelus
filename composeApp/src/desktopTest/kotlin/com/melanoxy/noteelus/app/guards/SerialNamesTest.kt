package com.melanoxy.noteelus.app.guards

import com.melanoxy.noteelus.data.lan.LanMessage
import com.melanoxy.noteelus.core.notee.whiteboard.BoardColor
import com.melanoxy.noteelus.core.notee.whiteboard.BoardColorSerializer
import com.melanoxy.noteelus.core.notee.whiteboard.BoardElement
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The names the app writes into its data are not the names of its classes. A whiteboard saved in a
 * note and a message sent to another device both say what they are with a short word ("shape",
 * "note_patch"). Left to itself, the library would write the class's full name instead, and moving
 * the class to another package would then make every saved board and every older device
 * unreadable. This test holds the list of those words: a class may move, its word may not change.
 */
@OptIn(ExperimentalSerializationApi::class)
class SerialNamesTest {

    /** The words a sealed family writes as its "type": one for each of its classes */
    private fun wordsOf(family: SerialDescriptor): Set<String> = family.getElementDescriptor(1).elementNames.toSet()

    @Test
    fun aBoardElementSaysWhatItIsWithItsOwnWord() {
        assertEquals(
            setOf("shape", "connector", "freehand", "text", "sticky", "frame", "image", "note_card"),
            wordsOf(BoardElement.serializer().descriptor),
        )
    }

    @Test
    fun aMessageBetweenDevicesSaysWhatItIsWithItsOwnWord() {
        assertEquals(
            setOf(
                "hello", "invite", "auth_challenge", "auth_response", "auth_result", "room_security",
                "snapshot_request", "snapshot", "note_patch", "cursor", "structure_delta",
                "att_request", "att_chunk", "att_unavailable", "ping", "pong",
                "semantic_query_req", "semantic_query_res",
                "direct_offer", "direct_response", "direct_note_payload", "direct_file_chunk",
                "direct_complete", "direct_cancel",
            ),
            wordsOf(LanMessage.serializer().descriptor),
        )
    }

    @Test
    fun aBoardColourIsWrittenAsItsName() {
        assertEquals("\"CORAL\"", Json.encodeToString(BoardColorSerializer, BoardColor.CORAL))
        assertEquals(BoardColor.CORAL, Json.decodeFromString(BoardColorSerializer, "\"CORAL\""))
    }

    @Test
    fun noFamilyWritesAClassName() {
        val words = wordsOf(BoardElement.serializer().descriptor) + wordsOf(LanMessage.serializer().descriptor)
        assertEquals(emptyList(), words.filter { '.' in it }, "a class without a word of its own would write its full name")
    }
}
