package com.melanoxy.noteelus.core.platform

private const val MAX_COMIC_INFO_XML_BYTES = 2 * 1024 * 1024

/**
 * Pure-Kotlin, fuzz-safe parser for `ComicInfo.xml` (ComicRack / YACReader / Kavita standard).
 */
fun parseComicInfoXml(bytes: ByteArray): ComicBookMetadata? {
    if (bytes.isEmpty() || bytes.size > MAX_COMIC_INFO_XML_BYTES) return null
    val xml = decodeXmlText(bytes)
    if (!xml.contains("<ComicInfo", ignoreCase = true)) return null

    fun tag(name: String): String? {
        val regex = Regex("<$name(?:\\s[^>]*)?>([\\s\\S]*?)</$name>", RegexOption.IGNORE_CASE)
        val raw = regex.find(xml)?.groupValues?.getOrNull(1)?.trim() ?: return null
        val decoded = decodeXmlEntities(raw).trim()
        return decoded.takeIf { it.isNotEmpty() }
    }

    val mangaRaw = tag("Manga")
    val manga = when (mangaRaw?.lowercase()) {
        "yesandrighttoleft" -> ComicMangaMode.YES_RIGHT_TO_LEFT
        "yes" -> ComicMangaMode.YES
        "no" -> ComicMangaMode.NO
        else -> ComicMangaMode.UNKNOWN
    }

    val pages = parsePagesBlock(xml)

    val metadata = ComicBookMetadata(
        title = tag("Title"),
        series = tag("Series"),
        number = tag("Number"),
        volume = tag("Volume"),
        count = tag("Count")?.toIntOrNull(),
        summary = tag("Summary"),
        writer = tag("Writer"),
        penciller = tag("Penciller"),
        inker = tag("Inker"),
        colorist = tag("Colorist"),
        publisher = tag("Publisher"),
        year = tag("Year")?.toIntOrNull(),
        genre = tag("Genre"),
        languageIso = tag("LanguageISO"),
        manga = manga,
        pageCount = tag("PageCount")?.toIntOrNull(),
        pageMetadata = pages,
    )
    return metadata
}

private fun parsePagesBlock(xml: String): List<ComicPageMetadata> {
    val pagesRegex = Regex("<Pages(?:\\s[^>]*)?>([\\s\\S]*?)</Pages>", RegexOption.IGNORE_CASE)
    val body = pagesRegex.find(xml)?.groupValues?.getOrNull(1) ?: return emptyList()
    val pageTagRegex = Regex("<Page\\s+([^>]*)/?>", RegexOption.IGNORE_CASE)
    val attrRegex = Regex("""([A-Za-z_][A-Za-z0-9_:-]*)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
    val out = mutableListOf<ComicPageMetadata>()
    for (match in pageTagRegex.findAll(body)) {
        val attrs = mutableMapOf<String, String>()
        for (a in attrRegex.findAll(match.groupValues[1])) {
            val value = a.groupValues[2].ifEmpty { a.groupValues[3] }
            attrs[a.groupValues[1].lowercase()] = decodeXmlEntities(value)
        }
        val index = attrs["image"]?.toIntOrNull() ?: continue
        if (index < 0) continue
        val type = when (attrs["type"]?.lowercase()) {
            "frontcover" -> ComicPageType.FRONT_COVER
            "innercover" -> ComicPageType.INNER_COVER
            "backcover" -> ComicPageType.BACK_COVER
            "doublepage" -> ComicPageType.DOUBLE_PAGE
            "deleted" -> ComicPageType.DELETED
            "advertisement" -> ComicPageType.ADVERTISEMENT
            "letters" -> ComicPageType.LETTERS
            "preview" -> ComicPageType.PREVIEW
            "story", null, "" -> ComicPageType.STORY
            else -> ComicPageType.OTHER
        }
        val isDouble = attrs["doublepage"]?.equals("true", ignoreCase = true) == true || type == ComicPageType.DOUBLE_PAGE
        out += ComicPageMetadata(
            imageIndex = index,
            type = type,
            isDoublePage = isDouble,
            imageWidth = attrs["imagewidth"]?.toIntOrNull()?.takeIf { it > 0 },
            imageHeight = attrs["imageheight"]?.toIntOrNull()?.takeIf { it > 0 },
        )
    }
    return out
}

private fun decodeXmlText(bytes: ByteArray): String {
    // Handle UTF-8 BOM, UTF-16LE BOM, UTF-16BE BOM
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        return bytes.copyOfRange(3, bytes.size).decodeToString()
    }
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
        return decodeUtf16(bytes, 2, littleEndian = true)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
        return decodeUtf16(bytes, 2, littleEndian = false)
    }
    return bytes.decodeToString()
}

private fun decodeUtf16(bytes: ByteArray, start: Int, littleEndian: Boolean): String = buildString((bytes.size - start) / 2) {
    var i = start
    while (i + 1 < bytes.size) {
        val b0 = bytes[i].toInt() and 0xFF
        val b1 = bytes[i + 1].toInt() and 0xFF
        val code = if (littleEndian) (b0 or (b1 shl 8)) else ((b0 shl 8) or b1)
        append(code.toChar())
        i += 2
    }
}

private val NUMERIC_ENTITY_REGEX = Regex("&#(x?[0-9A-Fa-f]+);")

private fun decodeXmlEntities(text: String): String {
    if ('&' !in text) return text
    val numeric = NUMERIC_ENTITY_REGEX.replace(text) { m ->
        val raw = m.groupValues[1]
        val code = if (raw.startsWith('x', ignoreCase = true)) raw.substring(1).toIntOrNull(16) else raw.toIntOrNull(10)
        if (code != null && code in 1..0xFFFF) code.toChar().toString() else m.value
    }
    return numeric
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
}
