package com.melanoxy.noteelus.feature.capture.data

import com.melanoxy.noteelus.core.notee.extractDomainFromUrl

data class ExtractedWebArticle(
    val url: String,
    val title: String,
    val domain: String?,
    val excerpt: String?,
    val faviconUrl: String?,
    val heroImageUrl: String?,
    val markdownBody: String,
    val imageUrls: List<String>,
)

object WebClipArticleExtractor {

    private val scriptStyleRegex = Regex(
        """<(script|style|noscript|svg|template|iframe)\b[^>]*>[\s\S]*?</\1>""",
        setOf(RegexOption.IGNORE_CASE),
    )
    private val navChromeRegex = Regex(
        """<(nav|footer|aside|header|form)\b[^>]*>[\s\S]*?</\1>""",
        setOf(RegexOption.IGNORE_CASE),
    )
    private val commentRegex = Regex("""<!--[\s\S]*?-->""")
    private val metaTagRegex = Regex("""<meta\b([^>]*)/?>""", RegexOption.IGNORE_CASE)
    private val linkTagRegex = Regex("""<link\b([^>]*)/?>""", RegexOption.IGNORE_CASE)
    private val attrRegex = Regex("""([a-zA-Z0-9_:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""")
    private val titleTagRegex = Regex("""<title\b[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
    private val mainArticleRegex = Regex(
        """<(article|main)\b[^>]*>([\s\S]*?)</\1>""",
        RegexOption.IGNORE_CASE,
    )
    private val bodyRegex = Regex("""<body\b[^>]*>([\s\S]*?)</body>""", RegexOption.IGNORE_CASE)

    fun extract(html: String, baseUrl: String): ExtractedWebArticle {
        val cleanedForMeta = commentRegex.replace(html, "")
        val metaMap = collectMetaTags(cleanedForMeta)
        val title = metaMap["og:title"]
            ?: metaMap["twitter:title"]
            ?: titleTagRegex.find(cleanedForMeta)?.groupValues?.getOrNull(1)?.let(::decodeHtmlEntities)?.trim()
            ?: extractDomainFromUrl(baseUrl)
            ?: baseUrl
        val excerpt = (metaMap["og:description"] ?: metaMap["description"] ?: metaMap["twitter:description"])
            ?.let(::decodeHtmlEntities)
            ?.replace(Regex("""\s+"""), " ")
            ?.trim()
            ?.take(280)
            ?.takeIf { it.isNotBlank() }
        val heroImageUrl = (metaMap["og:image"] ?: metaMap["twitter:image"])
            ?.let { resolveUrl(baseUrl, decodeHtmlEntities(it).trim()) }
        val faviconUrl = findFavicon(cleanedForMeta, baseUrl)

        val noScripts = scriptStyleRegex.replace(cleanedForMeta, "")
        val mainCandidate = mainArticleRegex.find(noScripts)?.groupValues?.getOrNull(2)
            ?: bodyRegex.find(noScripts)?.groupValues?.getOrNull(1)
            ?: noScripts
        val contentHtml = navChromeRegex.replace(mainCandidate, "")

        val collectedImages = LinkedHashSet<String>()
        if (heroImageUrl != null) collectedImages += heroImageUrl
        val markdown = htmlToNoteeMarkdown(contentHtml, baseUrl, collectedImages)
            .ifBlank { excerpt.orEmpty() }

        return ExtractedWebArticle(
            url = baseUrl,
            title = title.ifBlank { "Webclip" },
            domain = extractDomainFromUrl(baseUrl),
            excerpt = excerpt,
            faviconUrl = faviconUrl,
            heroImageUrl = heroImageUrl,
            markdownBody = markdown,
            imageUrls = collectedImages.toList().take(20),
        )
    }

    private fun collectMetaTags(html: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (match in metaTagRegex.findAll(html)) {
            val attrs = parseAttrs(match.groupValues[1])
            val key = (attrs["property"] ?: attrs["name"])?.lowercase()?.trim() ?: continue
            val content = attrs["content"]?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            if (key !in result) result[key] = decodeHtmlEntities(content)
        }
        return result
    }

    private fun findFavicon(html: String, baseUrl: String): String? {
        for (match in linkTagRegex.findAll(html)) {
            val attrs = parseAttrs(match.groupValues[1])
            val rel = attrs["rel"]?.lowercase().orEmpty()
            if ("icon" in rel) {
                val href = attrs["href"]?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                resolveUrl(baseUrl, decodeHtmlEntities(href))?.let { return it }
            }
        }
        val scheme = if (baseUrl.startsWith("http://", ignoreCase = true)) "http://" else "https://"
        val domain = extractDomainFromUrl(baseUrl) ?: return null
        return "$scheme$domain/favicon.ico"
    }

    private fun parseAttrs(raw: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        for (m in attrRegex.findAll(raw)) {
            val k = m.groupValues[1].lowercase()
            val v = m.groupValues[2].ifEmpty { m.groupValues[3].ifEmpty { m.groupValues[4] } }
            map[k] = v
        }
        return map
    }

    private fun htmlToNoteeMarkdown(
        html: String,
        baseUrl: String,
        collectedImages: MutableSet<String>,
    ): String {
        var text = html
        text = text.replace(Regex("""<pre\b[^>]*>\s*(?:<code\b[^>]*>)?([\s\S]*?)(?:</code>)?\s*</pre>""", RegexOption.IGNORE_CASE)) { m ->
            val code = decodeHtmlEntities(stripAllTags(m.groupValues[1])).trimEnd()
            "\n\n```\n$code\n```\n\n"
        }
        for (level in 1..6) {
            val hashes = "#".repeat(level)
            text = text.replace(Regex("""<h$level\b[^>]*>([\s\S]*?)</h$level>""", RegexOption.IGNORE_CASE)) { m ->
                val inner = cleanInline(m.groupValues[1], baseUrl, collectedImages)
                if (inner.isBlank()) "" else "\n\n$hashes $inner\n\n"
            }
        }
        text = text.replace(Regex("""<blockquote\b[^>]*>([\s\S]*?)</blockquote>""", RegexOption.IGNORE_CASE)) { m ->
            val inner = cleanInline(m.groupValues[1], baseUrl, collectedImages)
            if (inner.isBlank()) "" else "\n\n" + inner.lines().filter { it.isNotBlank() }.joinToString("\n") { "> $it" } + "\n\n"
        }
        text = text.replace(Regex("""<li\b[^>]*>([\s\S]*?)</li>""", RegexOption.IGNORE_CASE)) { m ->
            val inner = cleanInline(m.groupValues[1], baseUrl, collectedImages)
            if (inner.isBlank()) "" else "\n- $inner"
        }
        text = text.replace(Regex("""</?(?:ul|ol)\b[^>]*>""", RegexOption.IGNORE_CASE), "\n")
        text = text.replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
        text = text.replace(Regex("""<hr\s*/?>""", RegexOption.IGNORE_CASE), "\n\n---\n\n")
        text = text.replace(Regex("""<(?:p|div|section)\b[^>]*>([\s\S]*?)</(?:p|div|section)>""", RegexOption.IGNORE_CASE)) { m ->
            val inner = cleanInline(m.groupValues[1], baseUrl, collectedImages)
            if (inner.isBlank()) "" else "\n\n$inner\n\n"
        }
        text = cleanInline(text, baseUrl, collectedImages)
        return text
            .replace(Regex("""[ \t]+\n"""), "\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    private fun cleanInline(
        fragment: String,
        baseUrl: String,
        collectedImages: MutableSet<String>,
    ): String {
        var s = fragment
        s = s.replace(Regex("""<img\b([^>]*)/?>""", RegexOption.IGNORE_CASE)) { m ->
            val attrs = parseAttrs(m.groupValues[1])
            val src = (attrs["src"] ?: attrs["data-src"])?.let { resolveUrl(baseUrl, decodeHtmlEntities(it).trim()) }
            if (src == null || src.startsWith("data:", ignoreCase = true)) {
                ""
            } else {
                collectedImages += src
                val alt = decodeHtmlEntities(attrs["alt"].orEmpty()).replace('\n', ' ').trim()
                "\n![$alt]($src)\n"
            }
        }
        s = s.replace(Regex("""<a\b([^>]*)>([\s\S]*?)</a>""", RegexOption.IGNORE_CASE)) { m ->
            val attrs = parseAttrs(m.groupValues[1])
            val href = attrs["href"]?.let { resolveUrl(baseUrl, decodeHtmlEntities(it).trim()) }
            val label = decodeHtmlEntities(stripAllTags(m.groupValues[2])).replace(Regex("""\s+"""), " ").trim()
            when {
                label.isBlank() -> ""
                href.isNullOrBlank() || href.startsWith("javascript:", ignoreCase = true) -> label
                else -> "[$label]($href)"
            }
        }
        s = s.replace(Regex("""<(?:strong|b)\b[^>]*>([\s\S]*?)</(?:strong|b)>""", RegexOption.IGNORE_CASE)) { m ->
            val inner = stripAllTags(m.groupValues[1]).trim()
            if (inner.isBlank()) "" else "**$inner**"
        }
        s = s.replace(Regex("""<(?:em|i)\b[^>]*>([\s\S]*?)</(?:em|i)>""", RegexOption.IGNORE_CASE)) { m ->
            val inner = stripAllTags(m.groupValues[1]).trim()
            if (inner.isBlank()) "" else "*$inner*"
        }
        s = s.replace(Regex("""<code\b[^>]*>([\s\S]*?)</code>""", RegexOption.IGNORE_CASE)) { m ->
            val inner = decodeHtmlEntities(stripAllTags(m.groupValues[1])).trim()
            if (inner.isBlank()) "" else "`$inner`"
        }
        s = stripAllTags(s)
        s = decodeHtmlEntities(s)
        return s.replace(Regex("""[ \t]+"""), " ").trim()
    }

    private fun stripAllTags(html: String): String =
        html.replace(Regex("""<[^>]+>"""), "")

    internal fun resolveUrl(baseUrl: String, candidate: String): String? {
        val raw = candidate.trim()
        if (raw.isEmpty() || raw.startsWith("#") || raw.startsWith("javascript:", ignoreCase = true)) return null
        if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) return raw
        val scheme = if (baseUrl.startsWith("http://", ignoreCase = true)) "http:" else "https:"
        if (raw.startsWith("//")) return "$scheme$raw"
        val schemeEnd = baseUrl.indexOf("://")
        if (schemeEnd < 0) return raw
        val originEnd = baseUrl.indexOf('/', schemeEnd + 3).let { if (it < 0) baseUrl.length else it }
        val origin = baseUrl.substring(0, originEnd)
        if (raw.startsWith("/")) return "$origin$raw"
        val baseDir = baseUrl.substring(0, originEnd.coerceAtLeast(baseUrl.lastIndexOf('/') + 1))
        return if (baseDir.endsWith("/")) "$baseDir$raw" else "$baseDir/$raw"
    }

    private fun decodeHtmlEntities(input: String): String {
        if ('&' !in input) return input
        var out = input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&mdash;", "-")
            .replace("&ndash;", "-")
            .replace("&hellip;", "...")
        out = out.replace(Regex("""&#(\d+);""")) { m ->
            m.groupValues[1].toIntOrNull()?.let { code ->
                if (code in 1..0xFFFF) code.toChar().toString() else m.value
            } ?: m.value
        }
        out = out.replace(Regex("""&#x([0-9a-fA-F]+);""")) { m ->
            m.groupValues[1].toIntOrNull(16)?.let { code ->
                if (code in 1..0xFFFF) code.toChar().toString() else m.value
            } ?: m.value
        }
        return out
    }
}
