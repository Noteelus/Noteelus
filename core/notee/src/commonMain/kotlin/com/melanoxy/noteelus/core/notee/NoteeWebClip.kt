package com.melanoxy.noteelus.core.notee

enum class NoteeWebClipMode(val wireValue: String) {
    EASEL("easel"),
    BOOKMARK("bookmark"),
    ARTICLE("article");

    companion object {
        fun fromWire(value: String?): NoteeWebClipMode =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: EASEL
    }
}

data class NoteeWebClipCrop(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    fun toWire(): String =
        "${formatCropFloat(left)},${formatCropFloat(top)},${formatCropFloat(width)},${formatCropFloat(height)}"

    companion object {
        val FULL = NoteeWebClipCrop(0f, 0f, 1f, 1f)

        fun parse(raw: String?): NoteeWebClipCrop? {
            val parts = raw?.split(',')?.mapNotNull { it.trim().toFloatOrNull() } ?: return null
            if (parts.size != 4) return null
            val l = parts[0].coerceIn(0f, 1f)
            val t = parts[1].coerceIn(0f, 1f)
            val w = parts[2].coerceIn(0.01f, 1f - l)
            val h = parts[3].coerceIn(0.01f, 1f - t)
            return NoteeWebClipCrop(l, t, w, h)
        }
    }
}

private fun formatCropFloat(value: Float): String {
    val clamped = value.coerceIn(0f, 1f)
    val scaled = kotlin.math.round(clamped * 10000.0).toInt()
    val intPart = scaled / 10000
    val fracPart = (scaled % 10000).toString().padStart(4, '0').trimEnd('0')
    return if (fracPart.isEmpty()) "$intPart" else "$intPart.$fracPart"
}

data class NoteeWebClipMeta(
    val title: String,
    val url: String,
    val mode: NoteeWebClipMode = NoteeWebClipMode.EASEL,
    val crop: NoteeWebClipCrop = NoteeWebClipCrop.FULL,
    val viewportWidth: Int = 1280,
    val viewportHeight: Int = 800,
    val scrollY: Int = 0,
    val updatedIso: String? = null,
    val domain: String? = null,
    val excerpt: String? = null,
    val faviconUrl: String? = null,
)

fun NoteeBlock.Container.isWebClip(): Boolean =
    name.substringBefore('-').equals("webclip", ignoreCase = true)

fun parseWebClipMeta(block: NoteeBlock.Container): NoteeWebClipMeta {
    fun attr(name: String): String? =
        block.attributes.firstOrNull { it.name.equals(name, ignoreCase = true) }?.value?.text

    val url = attr("url").orEmpty()
    val mode = NoteeWebClipMode.fromWire(attr("mode"))
    val crop = NoteeWebClipCrop.parse(attr("crop")) ?: NoteeWebClipCrop.FULL
    val vw = attr("vw")?.toIntOrNull()?.coerceIn(320, 4096) ?: 1280
    val vh = attr("vh")?.toIntOrNull()?.coerceIn(240, 4096) ?: 800
    val sy = attr("sy")?.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val updated = attr("updated")?.takeIf { it.isNotBlank() }
    val domain = attr("domain")?.takeIf { it.isNotBlank() } ?: extractDomainFromUrl(url)
    val excerpt = attr("excerpt")?.takeIf { it.isNotBlank() }
    val favicon = attr("favicon")?.takeIf { it.isNotBlank() }
    val title = block.label?.takeIf { it.isNotBlank() } ?: domain ?: url
    return NoteeWebClipMeta(
        title = title,
        url = url,
        mode = mode,
        crop = crop,
        viewportWidth = vw,
        viewportHeight = vh,
        scrollY = sy,
        updatedIso = updated,
        domain = domain,
        excerpt = excerpt,
        faviconUrl = favicon,
    )
}

fun extractDomainFromUrl(url: String): String? {
    val cleaned = url.trim()
        .removePrefix("https://")
        .removePrefix("http://")
        .substringBefore('/')
        .substringBefore('?')
        .substringBefore('#')
        .substringBefore(':')
        .removePrefix("www.")
    return cleaned.takeIf { it.isNotBlank() }
}

private fun escapeWebClipAttr(value: String): String = buildString(value.length) {
    for (ch in value) {
        when (ch) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n', '\r' -> append(' ')
            else -> append(ch)
        }
    }
}

private fun escapeWebClipLabel(value: String): String =
    value.replace('\r', ' ').replace('\n', ' ').replace("[", "(").replace("]", ")").trim()

fun collectWebClipContainers(blocks: List<NoteeBlock>): List<NoteeBlock.Container> {
    val result = mutableListOf<NoteeBlock.Container>()
    fun walk(list: List<NoteeBlock>) {
        for (block in list) {
            if (block is NoteeBlock.Container) {
                if (block.isWebClip()) result += block
                walk(block.blocks)
            }
        }
    }
    walk(blocks)
    return result
}

fun hasWebClipSnapshot(noteText: String, container: NoteeBlock.Container): Boolean {
    val meta = parseWebClipMeta(container)
    return when (meta.mode) {
        NoteeWebClipMode.ARTICLE -> container.blocks.any { it !is NoteeBlock.Blank }
        NoteeWebClipMode.BOOKMARK, NoteeWebClipMode.EASEL -> findFirstEmbedInfo(noteText, container.blocks) != null
    }
}

fun formatWebClipBlock(
    meta: NoteeWebClipMeta,
    imageStoredName: String? = null,
    imageAlt: String = meta.title,
    bodyMarkdown: String? = null,
    imageAttributesSuffix: String = "",
): String {
    val label = escapeWebClipLabel(meta.title.ifBlank { meta.domain ?: meta.url })
    val attrs = buildList {
        add("url=\"${escapeWebClipAttr(meta.url)}\"")
        add("mode=\"${meta.mode.wireValue}\"")
        if (meta.mode == NoteeWebClipMode.EASEL) {
            add("crop=\"${meta.crop.toWire()}\"")
            add("vw=${meta.viewportWidth}")
            add("vh=${meta.viewportHeight}")
            add("sy=${meta.scrollY}")
        }
        meta.updatedIso?.takeIf { it.isNotBlank() }?.let { add("updated=\"${escapeWebClipAttr(it)}\"") }
        meta.domain?.takeIf { it.isNotBlank() }?.let { add("domain=\"${escapeWebClipAttr(it)}\"") }
        meta.excerpt?.takeIf { it.isNotBlank() }?.let { add("excerpt=\"${escapeWebClipAttr(it)}\"") }
        meta.faviconUrl?.takeIf { it.isNotBlank() }?.let { add("favicon=\"${escapeWebClipAttr(it)}\"") }
    }
    return buildString {
        append(":::webclip[$label]{${attrs.joinToString(" ")}}\n")
        if (!imageStoredName.isNullOrBlank()) {
            val safeAlt = escapeWebClipLabel(imageAlt.ifBlank { "Webclip" })
            append("![$safeAlt]($imageStoredName)$imageAttributesSuffix\n")
        }
        if (!bodyMarkdown.isNullOrBlank()) {
            append(bodyMarkdown.trim()).append('\n')
        }
        append(":::")
    }
}

fun updateWebClipBlockInNote(
    noteText: String,
    blockStart: Int,
    blockEnd: Int,
    newImageStoredName: String?,
    newUpdatedIso: String,
    newTitle: String? = null,
    newExcerpt: String? = null,
    newBodyMarkdown: String? = null,
    expectedUrl: String? = null,
    expectedMode: NoteeWebClipMode? = null,
    blockOrdinal: Int? = null,
): String? {
    val blocks = parseNoteeBlocks(noteText)
    val container = findTargetWebClipContainer(
        blocks = blocks,
        noteTextLength = noteText.length,
        blockStart = blockStart,
        blockEnd = blockEnd,
        expectedUrl = expectedUrl,
        expectedMode = expectedMode,
        blockOrdinal = blockOrdinal,
    ) ?: return null
    val meta = parseWebClipMeta(container)
    val updatedMeta = meta.copy(
        title = newTitle?.takeIf { it.isNotBlank() } ?: meta.title,
        updatedIso = newUpdatedIso,
        excerpt = newExcerpt?.takeIf { it.isNotBlank() } ?: meta.excerpt,
    )
    val existingEmbed = findFirstEmbedInfo(noteText, container.blocks)
    val finalImage = newImageStoredName ?: existingEmbed?.dest
    val finalBody = when {
        newBodyMarkdown != null -> newBodyMarkdown
        updatedMeta.mode == NoteeWebClipMode.ARTICLE ->
            extractArticleBodyMarkdown(noteText, container.blocks, existingEmbed?.dest)
        else -> null
    }
    val replacement = formatWebClipBlock(
        meta = updatedMeta,
        imageStoredName = finalImage,
        imageAlt = updatedMeta.title,
        bodyMarkdown = finalBody,
        imageAttributesSuffix = existingEmbed?.attributesSuffix.orEmpty(),
    )
    return noteText.substring(0, container.start) + replacement + noteText.substring(container.end)
}

private data class WebClipEmbedInfo(
    val dest: String,
    val attributesSuffix: String,
)

private fun findTargetWebClipContainer(
    blocks: List<NoteeBlock>,
    noteTextLength: Int,
    blockStart: Int,
    blockEnd: Int,
    expectedUrl: String?,
    expectedMode: NoteeWebClipMode?,
    blockOrdinal: Int?,
): NoteeBlock.Container? {
    if (blockStart in 0 until blockEnd && blockEnd <= noteTextLength) {
        findWebClipContainer(blocks, blockStart, blockEnd)?.let { return it }
    }
    val all = collectWebClipContainers(blocks)
    if (blockOrdinal != null) {
        val byOrdinal = all.getOrNull(blockOrdinal)
        if (byOrdinal != null) {
            val m = parseWebClipMeta(byOrdinal)
            val urlMatches = expectedUrl == null || m.url == expectedUrl
            val modeMatches = expectedMode == null || m.mode == expectedMode
            if (urlMatches && modeMatches) return byOrdinal
        }
    }
    if (expectedUrl != null) {
        return all.filter {
            val m = parseWebClipMeta(it)
            m.url == expectedUrl && (expectedMode == null || m.mode == expectedMode)
        }.singleOrNull()
    }
    return null
}

private fun findWebClipContainer(blocks: List<NoteeBlock>, start: Int, end: Int): NoteeBlock.Container? {
    for (block in blocks) {
        if (block is NoteeBlock.Container) {
            if (block.start == start && block.end == end && block.isWebClip()) return block
            findWebClipContainer(block.blocks, start, end)?.let { return it }
        }
    }
    return null
}

private fun findFirstEmbedInfo(noteText: String, blocks: List<NoteeBlock>): WebClipEmbedInfo? {
    for (block in blocks) {
        when (block) {
            is NoteeBlock.Paragraph -> {
                val slice = noteText.substring(block.start, block.end)
                val span = noteeEmbedSpansOf(slice)?.firstOrNull()
                if (span != null && span.embed.dest.isNotBlank()) {
                    val attrs = span.embed.attributes.orEmpty()
                    return WebClipEmbedInfo(dest = span.embed.dest, attributesSuffix = attrs)
                }
            }
            is NoteeBlock.Container -> findFirstEmbedInfo(noteText, block.blocks)?.let { return it }
            else -> Unit
        }
    }
    return null
}

private fun extractArticleBodyMarkdown(
    noteText: String,
    blocks: List<NoteeBlock>,
    leadingCoverDest: String?,
): String? {
    val firstNonBlank = blocks.indexOfFirst { it !is NoteeBlock.Blank }
    if (firstNonBlank < 0) return null
    val startIndex = if (leadingCoverDest != null) {
        val block = blocks[firstNonBlank]
        if (block is NoteeBlock.Paragraph) {
            val slice = noteText.substring(block.start, block.end)
            val spans = noteeEmbedSpansOf(slice)
            if (spans?.size == 1 && spans[0].embed.dest == leadingCoverDest) firstNonBlank + 1 else firstNonBlank
        } else {
            firstNonBlank
        }
    } else {
        firstNonBlank
    }
    val remaining = blocks.drop(startIndex)
    val first = remaining.firstOrNull { it !is NoteeBlock.Blank } ?: return null
    val last = remaining.lastOrNull { it !is NoteeBlock.Blank } ?: return null
    return noteText.substring(first.start, last.end).trim().takeIf { it.isNotBlank() }
}
