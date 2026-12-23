package com.melanoxy.noteelus.core.notee

// Whether a note, read as before, still reads the same once one region of it changed, the region
// from start, which ended at oldEnd and now ends at newEnd. The region must read as paragraphs and
// blank lines only, the blocks before it as they were, those after it as they were but moved, and a
// container around it as it was, longer or shorter. So a line typed under a table does not become a
// row, and a typed fence does not swallow the lines after it
fun noteeKeepsItsBlocks(before: List<NoteeBlock>, after: List<NoteeBlock>, start: Int, oldEnd: Int, newEnd: Int): Boolean {
    val shift = newEnd - oldEnd
    val expected = ArrayList<String>()
    flattened(before) { block ->
        when {
            block.start >= start && block.end <= oldEnd -> Unit
            block.end <= start -> expected += kindAt(block, block.start, block.end)
            block.start >= oldEnd -> expected += kindAt(block, block.start + shift, block.end + shift)
            else -> expected += kindAt(block, block.start, block.end + shift)
        }
    }
    val found = ArrayList<String>()
    var isOnlyParagraphs = true
    flattened(after) { block ->
        if (block.start >= start && block.end <= newEnd) {
            if (block !is NoteeBlock.Paragraph) isOnlyParagraphs = false
        } else {
            found += kindAt(block, block.start, block.end)
        }
    }
    return isOnlyParagraphs && expected == found
}

// The blocks but the blank lines, those inside a container after it. Blank lines are left out: a
// paragraph written into one moves where they end, and they show nothing
private inline fun flattened(blocks: List<NoteeBlock>, each: (NoteeBlock) -> Unit) {
    val stack = ArrayDeque<NoteeBlock>()
    blocks.asReversed().forEach(stack::addLast)
    while (stack.isNotEmpty()) {
        val block = stack.removeLast()
        if (block is NoteeBlock.Blank) continue
        each(block)
        if (block is NoteeBlock.Container) block.blocks.asReversed().forEach(stack::addLast)
    }
}

private fun kindAt(block: NoteeBlock, start: Int, end: Int) = "${block::class.simpleName} $start $end"

// Where a new paragraph of source goes at the note's end, and what is written there: source after
// the line ends that keep a blank line between it and the block above (principle 8), in the note's
// own line end. Gives where the text goes, the text, and where the paragraph starts once written
fun noteeParagraphAtTheEndOf(note: String, source: String): Triple<Int, String, Int> {
    // After the end of the last line that holds anything, then up to two line ends: the end of that
    // line, then a blank line
    var at = note.length
    while (at > 0 && (note[at - 1] == '\n' || note[at - 1] == '\r')) at--
    if (at == 0) return Triple(0, source, 0)
    var lineEnds = 0
    while (lineEnds < 2 && at < note.length) {
        at += if (note.startsWith("\r\n", at)) 2 else 1
        lineEnds++
    }
    val before = noteeLineEndOf(note).repeat(2 - lineEnds)
    return Triple(at, before + source, at + before.length)
}

// The line end a note is written with: \r\n when it has one, \n otherwise
fun noteeLineEndOf(note: String): String = if (note.contains("\r\n")) "\r\n" else "\n"
