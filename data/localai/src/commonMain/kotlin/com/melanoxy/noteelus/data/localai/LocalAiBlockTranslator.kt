package com.melanoxy.noteelus.data.localai

import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks

/**
 * A single translatable unit inside a `.notee` document with exact `[start, end)` offsets into the
 * original source string, separated into untranslated structural [prefix] (e.g. `## `, `- [ ] `, `> `)
 * and translatable [text].
 */
data class TranslatableNoteeSegment(
    val id: Int,
    val start: Int,
    val end: Int,
    val prefix: String,
    val text: String,
    val suffix: String = "",
    val isQuote: Boolean = false,
    val isHeading: Boolean = false,
    val isContainerLabel: Boolean = false,
)

private val PURE_ATTACHMENT_OR_LINK_LINE = Regex(
    """^\s*(?:!\[[^\]]*\]\([^)]+\)|::[a-zA-Z0-9_-]+.*|https?://\S+|\[\[[^\]]+\]\])\s*$""",
)

/**
 * Splits a `.notee` document into syntax-safe translatable segments using Noteelus's real
 * [parseNoteeBlocks] parser. Code fences, tables, directives, dividers, blank lines, and pure
 * attachment/embed lines are skipped so `.notee` syntax is never corrupted.
 */
fun extractTranslatableNoteeSegments(source: String): List<TranslatableNoteeSegment> {
    if (source.isBlank()) return emptyList()
    val blocks = parseNoteeBlocks(source)
    val out = ArrayList<TranslatableNoteeSegment>()

    fun visit(block: NoteeBlock) {
        when (block) {
            is NoteeBlock.Title -> {
                val raw = source.substring(block.start, block.end)
                val hashes = "#".repeat(block.level)
                val afterHashes = raw.removePrefix(hashes)
                val leadSpace = afterHashes.takeWhile { it == ' ' || it == '\t' }
                val content = afterHashes.drop(leadSpace.length).trimEnd()
                if (content.any { it.isLetter() }) {
                    out += TranslatableNoteeSegment(
                        id = out.size,
                        start = block.start,
                        end = block.end,
                        prefix = hashes + leadSpace,
                        text = content,
                        isHeading = true,
                    )
                }
            }
            is NoteeBlock.Quote -> {
                if (block.text.any { it.isLetter() }) {
                    out += TranslatableNoteeSegment(
                        id = out.size,
                        start = block.start,
                        end = block.end,
                        prefix = "> ",
                        text = block.text.trim(),
                        isQuote = true,
                    )
                }
            }
            is NoteeBlock.ItemList -> {
                for (item in block.items) {
                    val raw = source.substring(item.start, item.end)
                    val textIdx = if (item.text.isNotEmpty()) raw.indexOf(item.text) else -1
                    if (textIdx >= 0 && item.text.any { it.isLetter() } && !PURE_ATTACHMENT_OR_LINK_LINE.matches(item.text)) {
                        val prefix = raw.substring(0, textIdx)
                        val suffix = raw.substring(textIdx + item.text.length)
                        out += TranslatableNoteeSegment(
                            id = out.size,
                            start = item.start,
                            end = item.end,
                            prefix = prefix,
                            text = item.text,
                            suffix = suffix,
                        )
                    }
                }
            }
            is NoteeBlock.Paragraph -> {
                val raw = source.substring(block.start, block.end)
                val lines = raw.lines()
                val nonMediaLines = lines.filterNot { PURE_ATTACHMENT_OR_LINK_LINE.matches(it) }
                if (nonMediaLines.isEmpty()) return
                if (nonMediaLines.size == lines.size) {
                    if (raw.any { it.isLetter() }) {
                        val leadWs = raw.takeWhile { it == ' ' || it == '\t' }
                        val body = raw.drop(leadWs.length)
                        out += TranslatableNoteeSegment(
                            id = out.size,
                            start = block.start,
                            end = block.end,
                            prefix = leadWs,
                            text = body,
                        )
                    }
                } else {
                    // Mixed paragraph with inline attachment lines: translate each non-media line individually.
                    var cursor = block.start
                    for (line in lines) {
                        val lineStart = cursor
                        val lineEnd = (lineStart + line.length).coerceAtMost(block.end)
                        if (line.any { it.isLetter() } && !PURE_ATTACHMENT_OR_LINK_LINE.matches(line)) {
                            val leadWs = line.takeWhile { it == ' ' || it == '\t' }
                            out += TranslatableNoteeSegment(
                                id = out.size,
                                start = lineStart,
                                end = lineEnd,
                                prefix = leadWs,
                                text = line.drop(leadWs.length),
                            )
                        }
                        cursor = lineEnd + if (lineEnd + 1 < source.length && source[lineEnd] == '\r' && source[lineEnd + 1] == '\n') 2 else 1
                    }
                }
            }
            is NoteeBlock.Container -> {
                // Keep :::name[label]{attrs} header intact (translate label if present) and visit children.
                val firstLineEnd = source.indexOf('\n', block.start).let { if (it < 0 || it > block.end) block.end else it }
                val openerLine = source.substring(block.start, firstLineEnd)
                val label = block.label
                if (!label.isNullOrBlank() && label.any { it.isLetter() }) {
                    val bracketToken = "[$label]"
                    val bIdx = openerLine.indexOf(bracketToken)
                    if (bIdx >= 0) {
                        val labelStart = block.start + bIdx + 1
                        val labelEnd = labelStart + label.length
                        out += TranslatableNoteeSegment(
                            id = out.size,
                            start = labelStart,
                            end = labelEnd,
                            prefix = "",
                            text = label,
                            isContainerLabel = true,
                        )
                    }
                }
                for (child in block.blocks) {
                    visit(child)
                }
            }
            is NoteeBlock.Code,
            is NoteeBlock.Table,
            is NoteeBlock.Directive,
            is NoteeBlock.DirectiveError,
            is NoteeBlock.Divider,
            is NoteeBlock.Blank,
            is NoteeBlock.UnclosedFence,
            is NoteeBlock.ContainerCard,
            -> Unit
        }
    }

    for (block in blocks) {
        visit(block)
    }
    return out.sortedBy { it.start }
}

/**
 * Reassembles a `.notee` document from [source] and [translatedBySegmentId].
 * - When [bilingual] is false: replaces each translated segment in-place while keeping its exact
 *   `.notee` prefix/suffix and leaving untouched blocks verbatim.
 * - When [bilingual] is true: keeps the original block intact and inserts the translation cleanly
 *   right underneath (for container labels, appends ` / translated` inline so `:::` syntax remains valid).
 */
fun reassembleTranslatedNotee(
    source: String,
    segments: List<TranslatableNoteeSegment>,
    translatedBySegmentId: Map<Int, String>,
    bilingual: Boolean,
): String {
    if (segments.isEmpty() || translatedBySegmentId.isEmpty()) return source
    val lineSep = if (source.contains("\r\n")) "\r\n" else "\n"
    val out = StringBuilder(source.length * if (bilingual) 2 else 1)
    var cursor = 0

    for (seg in segments) {
        if (seg.start < cursor || seg.end > source.length) continue
        val rawTranslated = translatedBySegmentId[seg.id]?.trim()
        if (rawTranslated.isNullOrEmpty()) continue

        val translated = sanitizeTranslatedSegment(rawTranslated, seg)
        if (translated.isEmpty()) continue

        out.append(source, cursor, seg.start)
        val formattedTranslation = if (seg.isQuote) {
            translated.lines().joinToString(lineSep) { line ->
                val clean = line.removePrefix(">").trimStart()
                "> $clean"
            }
        } else {
            "${seg.prefix}$translated${seg.suffix}"
        }

        if (!bilingual) {
            out.append(formattedTranslation)
        } else {
            val originalSlice = source.substring(seg.start, seg.end)
            if (seg.isContainerLabel) {
                out.append(originalSlice).append(" / ").append(translated)
            } else {
                out.append(originalSlice).append(lineSep)
                if (seg.isQuote) {
                    out.append(formattedTranslation)
                } else if (seg.isHeading) {
                    // Translated heading rendered as subtle italic quote right below the original title.
                    out.append("> *").append(translated.replace('\n', ' ')).append("*")
                } else {
                    val indent = seg.prefix.takeWhile { it == ' ' || it == '\t' }
                    out.append(indent).append("> ").append(translated.replace("\n", "$lineSep$indent> "))
                }
            }
        }
        cursor = seg.end
    }
    if (cursor < source.length) {
        out.append(source, cursor, source.length)
    }
    return out.toString()
}

private val LEADING_HEADING_MARK = Regex("^#{1,6}[ \\t]+")
private val LEADING_LIST_MARK = Regex("^[ \\t]*(?:[-*+]\\s*(?:\\[[ xX]?\\]\\s*)?|\\d+[.)]\\s*)")

private fun sanitizeTranslatedSegment(raw: String, seg: TranslatableNoteeSegment): String {
    var out = raw.trim()
    if (seg.isHeading) {
        out = out.replace(LEADING_HEADING_MARK, "")
            .replace("\r\n", " ")
            .replace('\n', ' ')
            .trim()
    } else if (seg.isContainerLabel) {
        out = out.replace("\r\n", " ")
            .replace('\n', ' ')
            .replace('[', '(')
            .replace(']', ')')
            .trim()
    } else if (!seg.isQuote && seg.prefix.isNotEmpty() && LEADING_LIST_MARK.matches(seg.prefix)) {
        // Prevent doubled `- [ ] - [ ] text` when the model echoes a list prefix.
        val stripped = out.replace(LEADING_LIST_MARK, "").trim()
        if (stripped.isNotEmpty()) out = stripped
    }
    return out
}
