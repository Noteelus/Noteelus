package com.melanoxy.noteelus.core.crypto

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

// The recovery key as it is shown, and as a person types it back: every single wrong character is
// named by its group
class RecoveryKeyTest {

    private val alphabet = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private val key = RecoveryKey(Random(1).nextBytes(20))
    private val shown = String(key.formatted())

    private fun read(text: String) = RecoveryKey.read(text.toCharArray())

    private fun readBack(text: String): ByteArray = assertIs<RecoveryKeyReading.Read>(read(text), text).key.bytes()

    @Test
    fun itIsEightGroupsOfFiveCharactersOfTheAlphabet() {
        val groups = shown.split('-')
        assertEquals(8, groups.size)
        assertTrue(groups.all { group -> group.length == 5 && group.all { it in alphabet } }, shown)
        assertEquals(47, shown.length)
    }

    // The 160 bits, the first bits first, 4 characters of each group: here written out by hand
    @Test
    fun theBitsAreReadInOrder() {
        val zeros = String(RecoveryKey(ByteArray(20)).formatted())
        assertEquals("00000-00000-00000-00000-00000-00000-00000-00000", zeros)
        // The last bit set: the 32nd value is 1, the last data character of group 8, its check
        // the Luhn mod 32 of 0001, which doubles the rightmost value: 2, so (32 - 2) % 32 = 30, « Y »
        val last = String(RecoveryKey(ByteArray(20).also { it[19] = 1 }).formatted())
        assertEquals("0001Y", last.split('-')[7])
        // The first bit set: the first value is 16 (« G »), the leftmost of four, so not doubled:
        // the sum is 16 and the check (32 - 16) % 32 = 16, « G »
        val first = String(RecoveryKey(ByteArray(20).also { it[0] = 0x80.toByte() }).formatted())
        assertEquals("G000G", first.split('-')[0])
    }

    @Test
    fun whatIsShownReadsBack() {
        assertContentEquals(key.bytes(), readBack(shown))
        val random = Random(2)
        repeat(500) {
            val bytes = random.nextBytes(20)
            assertContentEquals(bytes, readBack(String(RecoveryKey(bytes).formatted())))
        }
    }

    @Test
    fun itIsReadInAnyCaseWithSpacesDashesOrNothingBetween() {
        val plain = shown.replace("-", "")
        for (typed in listOf(shown.lowercase(), shown.replace('-', ' '), plain, " ${plain.chunked(3).joinToString(" ")} ", shown.replace("-", " – "), shown.replace("-", "\n"))) {
            assertContentEquals(key.bytes(), readBack(typed), typed)
        }
    }

    // O is read as 0, I and L as 1, in either case
    @Test
    fun theLookAlikesAreReadAsTheDigits() {
        val withZeroAndOne = String(RecoveryKey(ByteArray(20).also { it[19] = 1 }).formatted())
        assertTrue('0' in withZeroAndOne && '1' in withZeroAndOne)
        val bytes = readBack(withZeroAndOne)
        for (typed in listOf(withZeroAndOne.replace('0', 'O'), withZeroAndOne.replace('0', 'o'), withZeroAndOne.replace('1', 'I'), withZeroAndOne.replace('1', 'l'), withZeroAndOne.replace('1', 'L'))) {
            assertContentEquals(bytes, readBack(typed), typed)
        }
    }

    // Every place, every one of the 31 other characters: the group is named
    @Test
    fun everySingleWrongCharacterIsNamedByItsGroup() {
        val plain = shown.replace("-", "")
        for (place in plain.indices) {
            for (wrong in alphabet) {
                if (wrong == plain[place]) continue
                val typed = (plain.substring(0, place) + wrong + plain.substring(place + 1)).chunked(5).joinToString("-")
                assertEquals(RecoveryKeyReading.GroupMistyped(place / 5 + 1), read(typed), "place $place as $wrong")
            }
        }
    }

    // U, left out of the alphabet, and anything else that is not in it
    @Test
    fun aCharacterOutsideTheAlphabetNamesItsGroup() {
        val plain = shown.replace("-", "")
        for ((place, wrong) in listOf(0 to 'U', 13 to 'u', 22 to '*', 39 to 'É', 25 to '٣')) {
            val typed = plain.substring(0, place) + wrong + plain.substring(place + 1)
            assertEquals(RecoveryKeyReading.GroupMistyped(place / 5 + 1), read(typed), "place $place as $wrong")
        }
    }

    @Test
    fun aCharacterDroppedOrDoubled() {
        val groups = shown.split('-')
        // Typed in groups, the group that is too short or too long is the one named
        for (group in 0 until 8) {
            val shorter = groups.mapIndexed { i, g -> if (i == group) g.drop(1) else g }.joinToString("-")
            assertEquals(RecoveryKeyReading.GroupMistyped(group + 1), read(shorter), "group ${group + 1} short")
            val longer = groups.mapIndexed { i, g -> if (i == group) g + g.last() else g }.joinToString(" ")
            assertEquals(RecoveryKeyReading.GroupMistyped(group + 1), read(longer), "group ${group + 1} long")
        }
        // In one run, every group after it shifts: only the count can be said
        val plain = shown.replace("-", "")
        assertEquals(RecoveryKeyReading.WrongLength(39), read(plain.drop(1)))
        assertEquals(RecoveryKeyReading.WrongLength(41), read(plain + "0"))
        assertEquals(RecoveryKeyReading.WrongLength(0), read(""))
        assertEquals(RecoveryKeyReading.WrongLength(0), read(" - - "))
    }

    // Luhn mod 32 catches nearly every swap of two neighbours inside a group. Measured, not
    // promised: the design says nearly
    @Test
    fun nearlyEverySwapOfNeighboursIsCaught() {
        val random = Random(3)
        var swaps = 0
        var caught = 0
        repeat(300) {
            val plain = String(RecoveryKey(random.nextBytes(20)).formatted()).replace("-", "")
            for (place in plain.indices) {
                if (place % 5 == 4 || plain[place] == plain[place + 1]) continue
                val swapped = plain.substring(0, place) + plain[place + 1] + plain[place] + plain.substring(place + 2)
                swaps++
                if (read(swapped) == RecoveryKeyReading.GroupMistyped(place / 5 + 1)) caught++
            }
        }
        println("Swaps of neighbours caught: $caught of $swaps")
        assertTrue(caught >= swaps * 0.95, "only $caught of $swaps swaps caught")
    }

    // Two whole groups swapped pass every check: the key reads, and does not open (« Cette clé
    // n'ouvre pas »)
    @Test
    fun twoGroupsSwappedReadButDoNotOpen() {
        val made = cipher.newKey(CONTAINER, "mot de passe".toCharArray(), 0)
        val groups = String(made.recoveryKey.formatted()).split('-').toMutableList()
        val swapped = groups.also { val first = it[0]; it[0] = it[1]; it[1] = first }.joinToString("-")
        val read = assertIs<RecoveryKeyReading.Read>(read(swapped))
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(made.keyFile, CONTAINER, read.key))
    }

    @Test
    fun aWipedKeyIsZerosAndNothingPrintsIt() {
        val bytes = key.bytes().copyOf()
        val copy = RecoveryKey(bytes)
        copy.wipe()
        assertContentEquals(ByteArray(20), bytes)
        // A wiped key is 20 zeros, a key like another: it throws rather than « n'ouvre pas »
        assertEquals("the recovery key was wiped", assertFailsWith<IllegalStateException> { copy.formatted() }.message)
        val made = cipher.newKey(CONTAINER, "mot de passe".toCharArray(), 0)
        assertFailsWith<IllegalStateException> { cipher.openKeyFile(made.keyFile, CONTAINER, copy) }
        assertFailsWith<IllegalStateException> { cipher.resetPassword(made.keyFile, CONTAINER, copy, "nouveau".toCharArray(), 1) }
        assertEquals("RecoveryKey", key.toString())
        assertEquals("Read", read(shown).toString())
    }
}
