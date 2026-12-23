package com.melanoxy.noteelus.data.cipher

// The recovery key: 160 random bits, shown once as 8 groups of 5 characters in Crockford's Base32
// (digits and capitals, no I, L, O or U), 7KQ2M-9XD4R-…. Each group is 4 characters of key, 20 bits,
// the first bits first, and a fifth that checks them by Luhn's algorithm mod 32: a person copies 40
// characters without help, and a wrong character is named by its group
class RecoveryKey internal constructor(bytes: ByteArray) {
    private val key = bytes

    init {
        require(bytes.size == RECOVERY_BYTES)
    }

    private var wiped = false

    // A wiped key is 20 zeros, which would read as a key that does not open: it throws instead
    internal fun bytes(): ByteArray {
        check(!wiped) { "the recovery key was wiped" }
        return key
    }

    // The 47 characters shown, printed and saved: the groups joined by « - ». A char array the
    // caller wipes; the dialog that shows it needs a String, which Java cannot wipe
    fun formatted(): CharArray {
        val values = valuesOf(bytes())
        val out = CharArray(GROUPS * GROUP_CHARS + GROUPS - 1)
        var o = 0
        for (group in 0 until GROUPS) {
            if (group > 0) out[o++] = '-'
            for (i in 0 until DATA_CHARS) out[o++] = ALPHABET[values[group * DATA_CHARS + i]]
            out[o++] = ALPHABET[luhn(values, group * DATA_CHARS)]
        }
        values.fill(0)
        return out
    }

    fun wipe() {
        wiped = true
        key.fill(0)
    }

    override fun toString() = "RecoveryKey"

    companion object {
        // What a person typed: any case, spaces and dashes anywhere, O read as 0, I and L as 1
        fun read(typed: CharArray): RecoveryKeyReading {
            val chars = CharArray(typed.size)
            var count = 0
            // The groups as the person separated them
            val groupLengths = mutableListOf<Int>()
            var current = 0
            for (c in typed) {
                if (isSeparator(c)) {
                    if (current > 0) groupLengths += current
                    current = 0
                } else {
                    chars[count++] = c
                    current++
                }
            }
            if (current > 0) groupLengths += current
            val values = IntArray(GROUPS * GROUP_CHARS)
            try {
                if (count != GROUPS * GROUP_CHARS) {
                    // A character dropped or doubled shifts every group after it, so only groups the
                    // person typed apart can be named: the first that is wrong
                    if (groupLengths.size != GROUPS) return RecoveryKeyReading.WrongLength(count)
                    var start = 0
                    for (group in 0 until GROUPS) {
                        val length = groupLengths[group]
                        if (length != GROUP_CHARS || !groupIsRight(chars, start, group, values)) return RecoveryKeyReading.GroupMistyped(group + 1)
                        start += length
                    }
                    return RecoveryKeyReading.WrongLength(count)
                }
                for (group in 0 until GROUPS) {
                    if (!groupIsRight(chars, group * GROUP_CHARS, group, values)) return RecoveryKeyReading.GroupMistyped(group + 1)
                }
                // The 32 values of key, without the checks
                val data = IntArray(GROUPS * DATA_CHARS) { i -> values[(i / DATA_CHARS) * GROUP_CHARS + i % DATA_CHARS] }
                val bytes = bytesOf(data)
                data.fill(0)
                return RecoveryKeyReading.Read(RecoveryKey(bytes))
            } finally {
                chars.fill('\u0000')
                values.fill(0)
            }
        }

        internal fun random(source: RandomSource): RecoveryKey {
            val bytes = source.nextBytes(RECOVERY_BYTES)
            check(bytes.size == RECOVERY_BYTES) { "the random source gave a key of another size" }
            return RecoveryKey(bytes)
        }
    }
}

// What reading a typed recovery key gives
sealed interface RecoveryKeyReading {
    // The key, which may still not open the container: two whole groups swapped pass every check
    class Read(val key: RecoveryKey) : RecoveryKeyReading {
        override fun toString() = "Read"
    }

    // « Le groupe 3 ne correspond pas » : group is 1 to 8
    data class GroupMistyped(val group: Int) : RecoveryKeyReading

    // Not 40 characters of key, and not typed in 8 groups that would tell which one is wrong
    data class WrongLength(val characters: Int) : RecoveryKeyReading
}

internal const val RECOVERY_BYTES = 20
private const val GROUPS = 8
private const val DATA_CHARS = 4
private const val GROUP_CHARS = DATA_CHARS + 1
private const val BASE = 32
private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

private fun isSeparator(c: Char) = c.isWhitespace() || c == '-' || c in '‐'..'―' || c == '−'

// A character's value, or -1 for one not in the alphabet, U among them
private fun valueOf(c: Char): Int {
    val upper = when (c) {
        'O', 'o' -> '0'
        'I', 'i', 'L', 'l' -> '1'
        in 'a'..'z' -> c - ('a' - 'A')
        else -> c
    }
    return ALPHABET.indexOf(upper)
}

// Reads the group typed at chars[start], its values into values at the group's place, and checks it
private fun groupIsRight(chars: CharArray, start: Int, group: Int, values: IntArray): Boolean {
    val at = group * GROUP_CHARS
    for (i in 0 until GROUP_CHARS) {
        val value = valueOf(chars[start + i])
        if (value < 0) return false
        values[at + i] = value
    }
    return luhn(values, at) == values[at + DATA_CHARS]
}

// Luhn's algorithm mod N, here 32, over the 4 values from start: from the right, every other value
// doubled and its two base-32 digits added. Doubling is a permutation of 0 to 31, so every single
// wrong character changes the sum
private fun luhn(values: IntArray, start: Int): Int {
    var factor = 2
    var sum = 0
    for (i in start + DATA_CHARS - 1 downTo start) {
        val addend = factor * values[i]
        sum += addend / BASE + addend % BASE
        factor = 3 - factor
    }
    return (BASE - sum % BASE) % BASE
}

// 20 bytes as 32 values of 5 bits, the first bits first
private fun valuesOf(bytes: ByteArray): IntArray {
    val values = IntArray(bytes.size * 8 / 5)
    var buffer = 0
    var bits = 0
    var v = 0
    for (byte in bytes) {
        buffer = (buffer shl 8) or (byte.toInt() and 0xFF)
        bits += 8
        while (bits >= 5) {
            bits -= 5
            values[v++] = (buffer shr bits) and 0x1F
        }
        buffer = buffer and ((1 shl bits) - 1)
    }
    return values
}

private fun bytesOf(values: IntArray): ByteArray {
    val bytes = ByteArray(values.size * 5 / 8)
    var buffer = 0
    var bits = 0
    var b = 0
    for (value in values) {
        buffer = (buffer shl 5) or value
        bits += 5
        if (bits >= 8) {
            bits -= 8
            bytes[b++] = (buffer shr bits).toByte()
        }
        buffer = buffer and ((1 shl bits) - 1)
    }
    return bytes
}
