package com.melanoxy.noteelus.notee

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

fun formatWebClipBlock(
    meta: NoteeWebClipMeta,
    imageStoredName: String? = null,
    imageAlt: String = meta.title,
    bodyMarkdown: String? = null,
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
            append("![$safeAlt]($imageStoredName)\n")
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
): String? {
    if (blockStart < 0 || blockEnd > noteText.length || blockStart >= blockEnd) return null
    val blocks = parseNoteeBlocks(noteText)
    val container = findWebClipContainer(blocks, blockStart, blockEnd) ?: return null
    val meta = parseWebClipMeta(container)
    val updatedMeta = meta.copy(
        title = newTitle?.takeIf { it.isNotBlank() } ?: meta.title,
        updatedIso = newUpdatedIso,
        excerpt = newExcerpt?.takeIf { it.isNotBlank() } ?: meta.excerpt,
    )
    val existingFirstEmbed = findFirstEmbedDest(noteText, container.blocks)
    val finalImage = newImageStoredName ?: existingFirstEmbed
    val replacement = formatWebClipBlock(
        meta = updatedMeta,
        imageStoredName = finalImage,
        imageAlt = updatedMeta.title,
    )
    return noteText.substring(0, container.start) + replacement + noteText.substring(container.end)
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

private fun findFirstEmbedDest(noteText: String, blocks: List<NoteeBlock>): String? {
    for (block in blocks) {
        when (block) {
            is NoteeBlock.Paragraph -> {
                val slice = noteText.substring(block.start, block.end)
                val dest = noteeEmbedSpansOf(slice)?.firstOrNull()?.embed?.dest
                if (!dest.isNullOrBlank()) return dest
            }
            is NoteeBlock.Container -> findFirstEmbedDest(noteText, block.blocks)?.let { return it }
            else -> Unit
        }
    }
    return null
}
