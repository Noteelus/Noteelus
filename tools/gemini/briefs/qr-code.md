# QR code encoder (pure function)

## Goal
A QR code encoder in common Kotlin, no dependency: a text in, the matrix of dark and light modules out. The desktop app draws it in a guide that installs the phone app; the texts are short web addresses (about 40 to 60 bytes).

## Files you may change (both new)
- `composeApp/src/commonMain/kotlin/com/melanoxy/noteelus/data/install/QrCode.kt` (package `com.melanoxy.noteelus.data.install`)
- `composeApp/src/desktopTest/kotlin/com/melanoxy/noteelus/data/install/QrCodeTest.kt` (same package)
Touch nothing else. No UI, no resources, no Gradle change.

## API (exactly this)
```kotlin
class QrMatrix(val version: Int, val size: Int, private val dark: BooleanArray) {
    operator fun get(x: Int, y: Int): Boolean   // x = column, y = row, true = dark module; false outside 0 until size
}
object QrCode {
    fun encode(text: String): QrMatrix          // throws IllegalArgumentException when the text does not fit version 6
    internal fun reedSolomonRemainder(data: IntArray, degree: Int): IntArray   // GF(256), polynomial 0x11D, generator roots alpha^0..alpha^(degree-1)
}
```

## Behaviour, as numbered rules
1. Byte mode only: mode indicator 0100, then the character count (8 bits for versions 1 to 9), then the text as UTF-8 bytes, then up to 4 terminator bits, zero padding to a byte, then the pad bytes 0xEC and 0x11 alternately until the data capacity is full.
2. Error correction level M only. Versions 1 to 6 only; choose the smallest version whose capacity holds the text. Table for level M (version: max bytes of text, data codewords, EC codewords per block, number of blocks): 1: 14, 16, 10, 1. 2: 26, 28, 16, 1. 3: 42, 44, 26, 1. 4: 62, 64, 18, 2. 5: 84, 86, 24, 2. 6: 106, 108, 16, 4. Blocks are all the same size (data codewords divided by the number of blocks). Remainder bits after the codewords: 0 for version 1, 7 for versions 2 to 6.
3. Per block compute the Reed-Solomon remainder; then interleave: data codewords column by column over the blocks, then EC codewords column by column.
4. Size is 17 + 4 * version. Function patterns: three finder patterns with their separators, timing patterns on row 6 and column 6, the dark module at (x = 8, y = 4 * version + 9), alignment pattern for versions 2 to 6 centred at (c, c) with c = 18, 22, 26, 30, 34 for versions 2, 3, 4, 5, 6 (none for version 1), and the reserved format areas.
5. Place the bits in the standard zig-zag, two columns at a time from the right, skipping column 6 and the function modules. Try the 8 mask patterns, pick the one with the lowest penalty (the four standard rules: runs of 5 or more, 2x2 blocks, the 1:1:3:1:1 finder-like pattern with 4 light modules on a side, dark proportion), ties to the lowest mask number.
6. Write the 15 format bits (level M = 00, then the mask number in 3 bits, BCH(15,5) with generator 0x537, XOR 0x5412) in both places.
7. `get` returns false for coordinates outside the matrix.
8. Pure: no clock, no random, no platform API.

## Tests, write them first (QrCodeTest, kotlin.test)
1. `reedSolomonRemainder(intArrayOf(32,91,11,120,209,114,220,77,67,64,236,17,236,17,236,17), 10)` equals `intArrayOf(196,35,39,119,235,215,231,226,93,23)`.
2. The version follows the length: a 14-byte text gives version 1 (size 21), 15 bytes gives version 2 (size 25), 26 bytes version 2, 27 bytes version 3, 62 bytes version 4, 63 bytes version 5, 106 bytes version 6 (size 41); 107 bytes throws IllegalArgumentException.
3. Function patterns, for a short text and for a 50-byte text: the top-left, top-right and bottom-left finder patterns are the 7x7 ring/3x3 core pattern (outer ring dark, ring inside it light, core dark) and their separators are light; the timing row and column alternate dark/light between the finders starting dark at index 8; the dark module at (8, 4 * version + 9) is dark; for version 4 the alignment pattern at (26, 26) is a dark centre inside a light ring inside a dark ring.
4. The format bits: read the 15 bits next to the top-left finder (row 8 columns 0..5, 7, 8 and column 8 rows 7, 5..0, in the standard order) and check that, after XOR 0x5412, they are a valid BCH codeword whose top two bits (error correction level) are 00 (M): i.e. the 5 data bits d give `(d shl 10) or bch(d)` for d in 0..7 and `or`ing the level bits 00 first.
5. The data round trip: for the text "HELLO" and for a 50-byte text, undo the mask (read the mask number from the format bits), read the codewords back in the zig-zag order, de-interleave, and check the first bytes decode to mode 0100, the right count and the UTF-8 bytes of the text. (Write the reader in the test; it is the proof that the placement is right.)
6. Same text twice gives equal matrices; two different texts of the same length give different ones.
7. Non-ASCII text ("é" is 2 bytes, "日本" is 6) counts bytes, not characters, for the version and the count field.

## Do not
Do not use reflection, `.java`, `java.*` or any dependency. Do not add anything for the tests to main code except `internal` on `reedSolomonRemainder`. Comments are short full sentences saying why.
