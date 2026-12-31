package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.notee.NoteeApiFetch
import com.melanoxy.noteelus.core.notee.NoteeApiFetcher
import com.melanoxy.noteelus.core.notee.NoteeApiRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val MAX_SUMMARY_CHARS = 1200
private const val MAX_FIELD_CHARS = 240
private const val MAX_CANDIDATES = 10
private const val WIKIPEDIA_USER_AGENT = "Noteelus/1.0 (https://noteelus.github.io; comic-library-lookup)"

private val lookupJson = Json { ignoreUnknownKeys = true }
private val YEAR_REGEX = Regex("""\b(19|20)\d{2}\b""")
private val ISSUE_DIGITS_REGEX = Regex("""\b(\d+(?:\.\d+)?)\b""")
private val EXT_SUFFIX_REGEX = Regex("""\.(cbz|cbr|cb7|cbt|pdf)$""", RegexOption.IGNORE_CASE)
private val MULTI_SPACE_REGEX = Regex("""\s+""")
private val MARKDOWN_LINK_REGEX = Regex("""\[([^\]]+)]\([^)]*\)""")
private val HTML_TAG_REGEX = Regex("""<[^>]+>""")

enum class ComicLookupProvider(val badgeLabel: String) {
    BNF("BnF"),
    APPLE_BOOKS("Apple Books"),
    MANGADEX("MangaDex"),
    WIKIPEDIA("Wikipedia"),
    WIKIPEDIA_FR("Wikipédia FR"),
    WIKIPEDIA_EN("Wikipédia EN"),
    GOOGLE_BOOKS("Google Books"),
    JIKAN("MyAnimeList"),
    OPEN_LIBRARY("Open Library"),
}

private val ISO_LANG_REGEX = Regex("""^[a-z]{2}$""")

/**
 * Extracts a lowercase 2-letter ISO-639-1 language code from a BCP-47 locale tag
 * (e.g. `"fr-FR"` -> `"fr"`, `"pt_BR"` -> `"pt"`), defaulting to `"en"`.
 */
fun resolveComicLookupLanguage(localeTag: String?): String {
    val primary = localeTag
        ?.trim()
        ?.replace('_', '-')
        ?.substringBefore('-')
        ?.lowercase()
        .orEmpty()
    return if (ISO_LANG_REGEX.matches(primary)) primary else "en"
}

private data class ComicLookupLocaleConfig(
    val langIso: String,
    val useBnf: Boolean,
    val appleCountry: String,
    val wikiHost: String,
    val wikiProvider: ComicLookupProvider,
    val wikiSearchKeyword: String,
    val mangaDexLangs: List<String>,
    val googleLangRestrict: String?,
)

private fun localeConfigFor(langIso: String): ComicLookupLocaleConfig {
    val normalized = resolveComicLookupLanguage(langIso)
    return when (normalized) {
        "fr" -> ComicLookupLocaleConfig(
            langIso = "fr",
            useBnf = true,
            appleCountry = "fr",
            wikiHost = "fr.wikipedia.org",
            wikiProvider = ComicLookupProvider.WIKIPEDIA_FR,
            wikiSearchKeyword = "bande dessinée",
            mangaDexLangs = listOf("fr", "en"),
            googleLangRestrict = null,
        )
        "en" -> ComicLookupLocaleConfig(
            langIso = "en",
            useBnf = false,
            appleCountry = "us",
            wikiHost = "en.wikipedia.org",
            wikiProvider = ComicLookupProvider.WIKIPEDIA_EN,
            wikiSearchKeyword = "comic",
            mangaDexLangs = listOf("en"),
            googleLangRestrict = "en",
        )
        "es" -> ComicLookupLocaleConfig(
            langIso = "es",
            useBnf = false,
            appleCountry = "es",
            wikiHost = "es.wikipedia.org",
            wikiProvider = ComicLookupProvider.WIKIPEDIA,
            wikiSearchKeyword = "cómic",
            mangaDexLangs = listOf("es", "es-la", "en"),
            googleLangRestrict = "es",
        )
        "pt" -> ComicLookupLocaleConfig(
            langIso = "pt",
            useBnf = false,
            appleCountry = "br",
            wikiHost = "pt.wikipedia.org",
            wikiProvider = ComicLookupProvider.WIKIPEDIA,
            wikiSearchKeyword = "quadrinhos",
            mangaDexLangs = listOf("pt-br", "pt", "en"),
            googleLangRestrict = "pt",
        )
        "ru" -> ComicLookupLocaleConfig(
            langIso = "ru",
            useBnf = false,
            appleCountry = "ru",
            wikiHost = "ru.wikipedia.org",
            wikiProvider = ComicLookupProvider.WIKIPEDIA,
            wikiSearchKeyword = "комикс",
            mangaDexLangs = listOf("ru", "en"),
            googleLangRestrict = "ru",
        )
        "tr" -> ComicLookupLocaleConfig(
            langIso = "tr",
            useBnf = false,
            appleCountry = "tr",
            wikiHost = "tr.wikipedia.org",
            wikiProvider = ComicLookupProvider.WIKIPEDIA,
            wikiSearchKeyword = "çizgi roman",
            mangaDexLangs = listOf("tr", "en"),
            googleLangRestrict = "tr",
        )
        "zh" -> ComicLookupLocaleConfig(
            langIso = "zh",
            useBnf = false,
            appleCountry = "cn",
            wikiHost = "zh.wikipedia.org",
            wikiProvider = ComicLookupProvider.WIKIPEDIA,
            wikiSearchKeyword = "漫画",
            mangaDexLangs = listOf("zh", "zh-hk", "en"),
            googleLangRestrict = "zh",
        )
        else -> ComicLookupLocaleConfig(
            langIso = normalized,
            useBnf = false,
            appleCountry = normalized,
            wikiHost = "$normalized.wikipedia.org",
            wikiProvider = ComicLookupProvider.WIKIPEDIA,
            wikiSearchKeyword = "comic",
            mangaDexLangs = listOf(normalized, "en"),
            googleLangRestrict = normalized,
        )
    }
}

data class ComicMetadataCandidate(
    val provider: ComicLookupProvider,
    val title: String,
    val series: String? = null,
    val issueNumber: String? = null,
    val writer: String? = null,
    val penciller: String? = null,
    val publisher: String? = null,
    val year: Int? = null,
    val genre: String? = null,
    val summary: String? = null,
    val isManga: Boolean = false,
    val languageIso: String? = "fr",
) {
    val authorsLine: String?
        get() = listOfNotNull(writer, penciller)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .takeIf { it.isNotEmpty() }
            ?.joinToString(", ")
}

/**
 * Builds a clean search query from a [ComicLibraryItem] without duplicating the series name when
 * the title already starts with it.
 */
fun buildComicLookupQuery(item: ComicLibraryItem): String {
    val series = item.effectiveSeries?.trim().orEmpty()
    val title = item.effectiveTitle.replace(EXT_SUFFIX_REGEX, "").replace('_', ' ').trim()
    val issue = item.effectiveIssueNumber?.trim().orEmpty()
    val base = when {
        series.isNotEmpty() && title.contains(series, ignoreCase = true) -> title
        series.isNotEmpty() && title.isNotEmpty() -> "$series $title"
        series.isNotEmpty() -> series
        else -> title
    }
    return if (issue.isNotEmpty() && !base.contains(issue)) "$base $issue" else base
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()
}

/**
 * Multi-source French comic metadata lookup using Noteelus's HTTPS-only [NoteeApiFetcher]
 * (strict host pinning, no redirects, 10 s timeout, 1 MB cap, zero API keys required).
 *
 * Sources queried in parallel:
 * 1. **BnF SRU** (`catalogue.bnf.fr`, UNIMARC XML) — authoritative French BD/manga catalog
 * 2. **MangaDex** (`api.mangadex.org`) — French manga titles, synopses, authors/artists, tags
 * 3. **Wikipédia FR** (`fr.wikipedia.org`) — French intro synopses (also enriches BnF hits)
 * Fallback sources (queried in parallel when fewer than 3 hits or no synopsis found):
 * 4. **Google Books** (`www.googleapis.com`) — broad comic/BD/manga summaries, authors & publishers
 * 5. **Wikipédia EN** (`en.wikipedia.org`) — English comic/manga intro synopses
 * 6. **Jikan / MyAnimeList** (`api.jikan.moe`) — manga/manhwa metadata when no MangaDex hit exists
 * 7. **Open Library** (`openlibrary.org`) — book & graphic novel fallback
 *
 * All remote payloads are treated strictly as untrusted data and sanitized before returning.
 */
data class ComicMetadataLookupResult(
    val candidates: List<ComicMetadataCandidate>,
    val hadAnyOnlineResponse: Boolean,
)

private data class FetchOutcome(
    val text: String?,
    val reachedServer: Boolean,
)

private data class ProviderResult(
    val candidates: List<ComicMetadataCandidate>,
    val reachedServer: Boolean,
)

class ComicMetadataLookupService(private val fetcher: NoteeApiFetcher) {

    suspend fun search(
        rawQuery: String,
        seriesHint: String? = null,
        issueHint: String? = null,
        languageIso: String = "fr",
    ): List<ComicMetadataCandidate> =
        searchWithStatus(rawQuery, seriesHint, issueHint, languageIso).candidates

    suspend fun searchWithStatus(
        rawQuery: String,
        seriesHint: String? = null,
        issueHint: String? = null,
        languageIso: String = "fr",
    ): ComicMetadataLookupResult {
        val cleanedQuery = normalizeLookupQuery(rawQuery)
        if (cleanedQuery.isEmpty()) return ComicMetadataLookupResult(emptyList(), hadAnyOnlineResponse = true)
        val wikiQuery = normalizeLookupQuery(
            seriesHint?.takeIf { it.isNotBlank() } ?: cleanedQuery,
        )
        val cfg = localeConfigFor(languageIso)
        val searchQuery = wikiQuery.ifEmpty { cleanedQuery }

        val combined = ArrayList<ComicMetadataCandidate>(MAX_CANDIDATES)
        var anyOnline: Boolean

        if (cfg.useBnf) {
            val (bnfRes, mangaDexRes, wikiRes) = coroutineScope {
                val bnfDeferred = async { searchBnf(cleanedQuery) }
                val mangaDeferred = async { searchMangaDex(searchQuery, cfg.mangaDexLangs, cfg.langIso) }
                val wikiDeferred = async { searchWikipedia(searchQuery, cfg) }
                Triple(bnfDeferred.await(), mangaDeferred.await(), wikiDeferred.await())
            }
            val bnfHits = bnfRes.candidates
            val mangaDexHits = mangaDexRes.candidates
            val wikiHits = wikiRes.candidates
            anyOnline = bnfRes.reachedServer || mangaDexRes.reachedServer || wikiRes.reachedServer

            // Cross-enrich summary-less BnF entries from matching Wikipedia FR intros.
            val enrichedBnf = crossEnrichSummaries(bnfHits, wikiHits)
            combined += enrichedBnf
            combined += mangaDexHits
            combined += wikiHits

            val needsFallback = combined.size < 3 || combined.none { !it.summary.isNullOrBlank() }
            if (needsFallback) {
                val needsMangaFallback = mangaDexHits.isEmpty()
                val batch = coroutineScope {
                    val appleDeferred = async { searchAppleBooks(searchQuery, cfg.appleCountry, cfg.langIso) }
                    val gbDeferred = async { searchGoogleBooks(searchQuery, cfg.googleLangRestrict) }
                    val wikiEnDeferred = async { searchWikipediaEn(searchQuery) }
                    val olDeferred = async { searchOpenLibrary(cleanedQuery) }
                    val jikanDeferred = if (needsMangaFallback) async { searchJikan(searchQuery) } else null
                    val appleRes = appleDeferred.await()
                    val gbRes = gbDeferred.await()
                    val wikiEnRes = wikiEnDeferred.await()
                    val olRes = olDeferred.await()
                    val jikanRes = jikanDeferred?.await()
                    anyOnline = anyOnline ||
                        appleRes.reachedServer ||
                        gbRes.reachedServer ||
                        wikiEnRes.reachedServer ||
                        olRes.reachedServer ||
                        (jikanRes?.reachedServer == true)
                    FallbackBatch(
                        appleBooks = appleRes.candidates,
                        googleBooks = gbRes.candidates,
                        wikiEn = wikiEnRes.candidates,
                        openLibrary = olRes.candidates,
                        jikan = jikanRes?.candidates.orEmpty(),
                    )
                }
                if (batch.wikiEn.isNotEmpty() || batch.appleBooks.isNotEmpty()) {
                    val reEnrichedBnf = crossEnrichSummaries(
                        crossEnrichSummaries(enrichedBnf, batch.appleBooks),
                        batch.wikiEn,
                    )
                    val reEnrichedGb = crossEnrichSummaries(batch.googleBooks, batch.wikiEn)
                    combined.clear()
                    combined += reEnrichedBnf
                    combined += batch.appleBooks
                    combined += mangaDexHits
                    combined += wikiHits
                    combined += reEnrichedGb
                    combined += batch.wikiEn
                    combined += batch.jikan
                    combined += batch.openLibrary
                } else {
                    combined += batch.googleBooks
                    combined += batch.jikan
                    combined += batch.openLibrary
                }
            }
        } else {
            val primaryBatch = coroutineScope {
                val wikiDeferred = async { searchWikipedia(searchQuery, cfg) }
                val appleDeferred = async { searchAppleBooks(searchQuery, cfg.appleCountry, cfg.langIso) }
                val gbDeferred = async { searchGoogleBooks(searchQuery, cfg.googleLangRestrict) }
                val mangaDeferred = async { searchMangaDex(searchQuery, cfg.mangaDexLangs, cfg.langIso) }
                val wikiRes = wikiDeferred.await()
                val appleRes = appleDeferred.await()
                val gbRes = gbDeferred.await()
                val mangaRes = mangaDeferred.await()
                PrimaryNonFrBatch(
                    wiki = wikiRes,
                    appleBooks = appleRes,
                    googleBooks = gbRes,
                    mangaDex = mangaRes,
                )
            }
            val wikiHits = primaryBatch.wiki.candidates
            val appleHits = crossEnrichSummaries(primaryBatch.appleBooks.candidates, wikiHits)
            val gbHits = crossEnrichSummaries(primaryBatch.googleBooks.candidates, wikiHits)
            val mangaDexHits = primaryBatch.mangaDex.candidates
            anyOnline = primaryBatch.wiki.reachedServer ||
                primaryBatch.appleBooks.reachedServer ||
                primaryBatch.googleBooks.reachedServer ||
                primaryBatch.mangaDex.reachedServer

            combined += appleHits
            combined += gbHits
            combined += mangaDexHits
            combined += wikiHits

            val needsFallback = combined.size < 3 || combined.none { !it.summary.isNullOrBlank() }
            if (needsFallback) {
                val needsWikiEnFallback = cfg.langIso != "en"
                val needsMangaFallback = mangaDexHits.isEmpty()
                val batch = coroutineScope {
                    val wikiEnDeferred = if (needsWikiEnFallback) async { searchWikipediaEn(searchQuery) } else null
                    val olDeferred = async { searchOpenLibrary(cleanedQuery) }
                    val jikanDeferred = if (needsMangaFallback) async { searchJikan(searchQuery) } else null
                    val wikiEnRes = wikiEnDeferred?.await()
                    val olRes = olDeferred.await()
                    val jikanRes = jikanDeferred?.await()
                    anyOnline = anyOnline ||
                        (wikiEnRes?.reachedServer == true) ||
                        olRes.reachedServer ||
                        (jikanRes?.reachedServer == true)
                    FallbackBatch(
                        appleBooks = emptyList(),
                        googleBooks = emptyList(),
                        wikiEn = wikiEnRes?.candidates.orEmpty(),
                        openLibrary = olRes.candidates,
                        jikan = jikanRes?.candidates.orEmpty(),
                    )
                }
                if (batch.wikiEn.isNotEmpty()) {
                    val reEnrichedApple = crossEnrichSummaries(appleHits, batch.wikiEn)
                    val reEnrichedGb = crossEnrichSummaries(gbHits, batch.wikiEn)
                    combined.clear()
                    combined += reEnrichedApple
                    combined += reEnrichedGb
                    combined += mangaDexHits
                    combined += wikiHits
                    combined += batch.wikiEn
                    combined += batch.jikan
                    combined += batch.openLibrary
                } else {
                    combined += batch.jikan
                    combined += batch.openLibrary
                }
            }
        }

        val normalizedIssue = issueHint?.trim()?.trimStart('#', '0')?.takeIf { it.isNotEmpty() }
        val ranked = if (normalizedIssue != null) {
            combined.sortedByDescending { cand ->
                cand.issueNumber?.trim()?.trimStart('#', '0') == normalizedIssue
            }
        } else {
            combined
        }

        val deduped = LinkedHashMap<String, ComicMetadataCandidate>()
        for (candidate in ranked) {
            val key = "${candidate.provider.name}|${candidate.title.lowercase()}|${candidate.issueNumber.orEmpty()}"
            if (key !in deduped) {
                deduped[key] = candidate
            }
            if (deduped.size >= MAX_CANDIDATES) break
        }
        return ComicMetadataLookupResult(deduped.values.toList(), hadAnyOnlineResponse = anyOnline)
    }

    suspend fun searchFrench(
        rawQuery: String,
        seriesHint: String? = null,
        issueHint: String? = null,
    ): List<ComicMetadataCandidate> =
        search(rawQuery, seriesHint, issueHint, languageIso = "fr")

    suspend fun searchFrenchWithStatus(
        rawQuery: String,
        seriesHint: String? = null,
        issueHint: String? = null,
    ): ComicMetadataLookupResult =
        searchWithStatus(rawQuery, seriesHint, issueHint, languageIso = "fr")

    private suspend fun searchBnf(query: String): ProviderResult {
        val safeCql = query.replace("\"", " ").replace(MULTI_SPACE_REGEX, " ").trim()
        if (safeCql.isEmpty()) return ProviderResult(emptyList(), reachedServer = true)

        val bdQuery = """bib.anywhere all "$safeCql" and bib.subject all "bande dessinee""""
        val primaryOut = fetchOutcome(
            name = "bnf_sru",
            host = "catalogue.bnf.fr",
            url = "https://catalogue.bnf.fr/api/SRU?version=1.2&operation=searchRetrieve&recordSchema=unimarcxchange&maximumRecords=8&query=${urlEncode(bdQuery)}",
        )
        val primary = primaryOut.text?.let(::parseBnfSruXml).orEmpty()
        if (primary.isNotEmpty()) return ProviderResult(primary, reachedServer = true)

        val fallbackQuery = """bib.anywhere all "$safeCql""""
        val fallbackOut = fetchOutcome(
            name = "bnf_sru_fallback",
            host = "catalogue.bnf.fr",
            url = "https://catalogue.bnf.fr/api/SRU?version=1.2&operation=searchRetrieve&recordSchema=unimarcxchange&maximumRecords=8&query=${urlEncode(fallbackQuery)}",
        )
        return ProviderResult(
            fallbackOut.text?.let(::parseBnfSruXml).orEmpty(),
            reachedServer = primaryOut.reachedServer || fallbackOut.reachedServer,
        )
    }

    private suspend fun searchMangaDex(
        query: String,
        preferredLangs: List<String> = listOf("fr", "en"),
        defaultLangIso: String = "fr",
    ): ProviderResult {
        val out = fetchOutcome(
            name = "mangadex_search",
            host = "api.mangadex.org",
            url = "https://api.mangadex.org/manga?title=${urlEncode(query)}&limit=5&includes[]=author&includes[]=artist&order[relevance]=desc",
        )
        return ProviderResult(
            out.text?.let { parseMangaDexJson(it, preferredLangs, defaultLangIso) }.orEmpty(),
            reachedServer = out.reachedServer,
        )
    }

    private suspend fun searchWikipedia(query: String, cfg: ComicLookupLocaleConfig): ProviderResult {
        val keywords = wikiComicKeywordsFor(cfg.langIso)
        val primaryOut = fetchOutcome(
            name = "wikipedia_${cfg.langIso}_search",
            host = cfg.wikiHost,
            url = "https://${cfg.wikiHost}/w/api.php?action=query&generator=search&gsrsearch=${urlEncode("$query ${cfg.wikiSearchKeyword}")}&gsrlimit=4&prop=extracts&exintro=1&explaintext=1&exchars=700&format=json",
            headers = listOf("User-Agent" to WIKIPEDIA_USER_AGENT),
        )
        val parsed = primaryOut.text?.let {
            parseWikipediaLocalizedJson(it, query, cfg.wikiProvider, cfg.langIso, keywords)
        }.orEmpty()
        if (parsed.isNotEmpty()) return ProviderResult(parsed, reachedServer = true)

        val fallbackOut = fetchOutcome(
            name = "wikipedia_${cfg.langIso}_fallback",
            host = cfg.wikiHost,
            url = "https://${cfg.wikiHost}/w/api.php?action=query&generator=search&gsrsearch=${urlEncode(query)}&gsrlimit=4&prop=extracts&exintro=1&explaintext=1&exchars=700&format=json",
            headers = listOf("User-Agent" to WIKIPEDIA_USER_AGENT),
        )
        return ProviderResult(
            fallbackOut.text?.let {
                parseWikipediaLocalizedJson(it, query, cfg.wikiProvider, cfg.langIso, keywords)
            }.orEmpty(),
            reachedServer = primaryOut.reachedServer || fallbackOut.reachedServer,
        )
    }

    private suspend fun searchWikipediaEn(query: String): ProviderResult =
        searchWikipedia(query, localeConfigFor("en"))

    private suspend fun searchAppleBooks(
        query: String,
        country: String = "fr",
        languageIso: String = "fr",
    ): ProviderResult {
        val out = fetchOutcome(
            name = "apple_books_search",
            host = "itunes.apple.com",
            url = "https://itunes.apple.com/search?media=ebook&country=${urlEncode(country)}&limit=5&term=${urlEncode(query)}",
        )
        return ProviderResult(
            out.text?.let { parseAppleBooksJson(it, languageIso) }.orEmpty(),
            reachedServer = out.reachedServer,
        )
    }

    private suspend fun searchGoogleBooks(
        query: String,
        langRestrict: String? = null,
    ): ProviderResult {
        val langParam = langRestrict?.takeIf { it.isNotBlank() }?.let { "&langRestrict=${urlEncode(it)}" }.orEmpty()
        val out = fetchOutcome(
            name = "google_books_search",
            host = "www.googleapis.com",
            url = "https://www.googleapis.com/books/v1/volumes?q=${urlEncode(query)}&maxResults=5&printType=books$langParam",
        )
        return ProviderResult(out.text?.let(::parseGoogleBooksJson).orEmpty(), reachedServer = out.reachedServer)
    }

    private suspend fun searchJikan(query: String): ProviderResult {
        val out = fetchOutcome(
            name = "jikan_manga_search",
            host = "api.jikan.moe",
            url = "https://api.jikan.moe/v4/manga?q=${urlEncode(query)}&limit=5&sfw=true",
        )
        return ProviderResult(out.text?.let(::parseJikanJson).orEmpty(), reachedServer = out.reachedServer)
    }

    private suspend fun searchOpenLibrary(query: String): ProviderResult {
        val out = fetchOutcome(
            name = "openlibrary_search",
            host = "openlibrary.org",
            url = "https://openlibrary.org/search.json?q=${urlEncode(query)}&limit=5&fields=title,author_name,publisher,first_publish_year,subject",
        )
        return ProviderResult(out.text?.let(::parseOpenLibraryJson).orEmpty(), reachedServer = out.reachedServer)
    }

    private suspend fun fetchOutcome(
        name: String,
        host: String,
        url: String,
        headers: List<Pair<String, String>> = emptyList(),
    ): FetchOutcome {
        return try {
            when (val res = fetcher.get(NoteeApiRequest(name = name, host = host, url = url, headers = headers))) {
                is NoteeApiFetch.Answer -> FetchOutcome(res.text, reachedServer = true)
                is NoteeApiFetch.HttpError -> FetchOutcome(null, reachedServer = true)
                NoteeApiFetch.NoAnswer, NoteeApiFetch.NoNetwork -> FetchOutcome(null, reachedServer = false)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            FetchOutcome(null, reachedServer = false)
        }
    }
}

private data class PrimaryNonFrBatch(
    val wiki: ProviderResult,
    val appleBooks: ProviderResult,
    val googleBooks: ProviderResult,
    val mangaDex: ProviderResult,
)

private data class FallbackBatch(
    val appleBooks: List<ComicMetadataCandidate>,
    val googleBooks: List<ComicMetadataCandidate>,
    val wikiEn: List<ComicMetadataCandidate>,
    val openLibrary: List<ComicMetadataCandidate>,
    val jikan: List<ComicMetadataCandidate>,
)

private val COMIC_EVIDENCE_KEYWORDS = listOf(
    "bd", "bande dessin", "manga", "comic", "graphic novel", "roman graphique",
    "superhero", "super-héros", "fumetti", "manhwa", "webtoon", "strip",
    "cómic", "historieta", "tebeo", "quadrinhos", "banda desenhada",
    "комикс", "манга", "çizgi roman", "漫画", "漫畫",
    "novela gráfica", "romance gráfico",
)

private val BNF_CATALOG_NOISE_REGEX = Regex(
    """\[\s*(?:directeur de la publication|dir\.\s*publ\.|published by|in collaboration|s\.n\.)[^]]*]|\[\[\s*s\.n\.\s*]]""",
    RegexOption.IGNORE_CASE,
)

private val DISQUALIFIED_SUBJECT_REGEX = Regex(
    """^(?:series:|fiction\b|juvenile\s+(?:fiction|literature)|general\b|literature\b|comics?\s*&\s*graphic novels(?:\s*/\s*general)?|graphic novels?|bandes?\s+dessin[eé]es?|romans?\s+et\s+litt[eé]rature|bd\s+et\s+mangas|history\s+and\s+criticism|world\s+war|spanish\s+language|french\s+language|english\s+language|biographies?|outcasts|marginaux|food\s+habits|diamond\s+industry|literary\s+recreations|orphans|celestial\s+mechanics|mutation\s*\(biology\)|children:\s*grades?|motion\s+pictures|movies|novels?$)""",
    RegexOption.IGNORE_CASE,
)

private val WIKI_DISAMBIG_REGEX = Regex(
    """\((?:homonymie|disambiguation|desambiguación|desambiguação|значения|anlam ayrımı|消歧义)\)|peut d[eé]signer|peut faire r[eé]f[eé]rence|may refer to|puede referirse|pode se referir|может означать|şunları ifade edebilir|可以指""",
    RegexOption.IGNORE_CASE,
)

private val WIKI_PUBLISHER_REGEX = Regex(
    """\b(?:est une maison d'[eé]dition|est un [eé]diteur|est une collection(?:\s+manga|\s+de\s+bande|\s+[eé]ditoriale)?|is a (?:comic book )?publisher|is an? (?:manga |comic |publishing )?imprint|publishing company|publishing house)\b""",
    RegexOption.IGNORE_CASE,
)

private val WIKI_BIO_REGEX = Regex(
    """\b(?:n[eé]e?\s+(?:le\s+\d|en\s+1[789]\d\d)|est un(?:e)?\s+(?:sc[eé]nariste|dessinat(?:eur|rice)|aut(?:eur|rice|eure)|[eé]crivain(?:e)?|act(?:eur|rice)|chanteu(?:r|se)|r[eé]alisat(?:eur|rice)|peintre|musicien(?:ne)?|homme politique)|is an?\s+(?:american|french|british|japanese|italian|belgian|canadian|spanish|german|australian)\s+(?:author|writer|cartoonist|artist|actor|actress|singer|director|politician|comics?\s+(?:book\s+)?(?:artist|writer|creator|author|illustrator|penciller|inker|colorist|cartoonist)))\b""",
    RegexOption.IGNORE_CASE,
)

private val WIKI_NON_COMIC_ENTITY_REGEX = Regex(
    """\b(?:est un film|est une s[eé]rie t[eé]l[eé]vis[eé]e|est un jeu vid[eé]o|est une rivi[eè]re|est un fleuve|est une commune|est une chanson|est un op[eé]ra|est un pr[eé]nom|is a\s+(?:\d{4}\s+)?(?:[a-z]+\s+){0,2}film|is a video game|is a song|is a television series)\b""",
    RegexOption.IGNORE_CASE,
)

private val WIKI_COMIC_TITLE_REGEX = Regex(
    """\b(?:bande dessin[eé]e|comics?|manga|manhwa|roman graphique|graphic novel)\b""",
    RegexOption.IGNORE_CASE,
)

private fun isDisqualifiedWikipediaArticle(title: String, extract: String): Boolean {
    if (WIKI_DISAMBIG_REGEX.containsMatchIn(title) || WIKI_DISAMBIG_REGEX.containsMatchIn(extract)) return true
    val lead = extract.take(200)
    if (WIKI_PUBLISHER_REGEX.containsMatchIn(lead)) return true
    if (WIKI_BIO_REGEX.containsMatchIn(lead.take(180))) return true
    if (WIKI_NON_COMIC_ENTITY_REGEX.containsMatchIn(lead.take(150)) && !WIKI_COMIC_TITLE_REGEX.containsMatchIn(title)) {
        return true
    }
    return false
}

private fun cleanBnfCatalogString(raw: String?): String? {
    if (raw == null) return null
    val stripped = raw.replace(BNF_CATALOG_NOISE_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim()
        .trim(',', ';', ':', '/', '[', ']', ' ')
    return stripped.takeIf { it.length >= 2 }
}

private fun filterComicGenreTags(rawTags: List<String>): String? {
    val kept = rawTags
        .map { it.trim() }
        .filter { tag ->
            tag.length >= 2 &&
                '…' !in tag &&
                !DISQUALIFIED_SUBJECT_REGEX.containsMatchIn(tag) &&
                !tag.contains("fictitious", ignoreCase = true) &&
                !tag.contains("fiction", ignoreCase = true) &&
                !tag.contains("series:", ignoreCase = true)
        }
        .distinctBy { it.lowercase() }
    return kept.take(3).joinToString(", ").takeIf { it.isNotEmpty() }
}

private fun hasStrongWikiTitleOverlap(entryText: String, wikiTitle: String): Boolean {
    val normEntry = normalizeComicSearchText(entryText)
    val normWiki = normalizeComicSearchText(wikiTitle)
    if (normEntry.length < 3 || normWiki.length < 3) return false
    if (normEntry == normWiki) return true
    val entryTokens = normEntry.split(' ').filter { it.length >= 2 }
    val wikiTokens = normWiki.split(' ').filter { it.length >= 2 }.toSet()
    if (entryTokens.isEmpty() || wikiTokens.isEmpty()) return false
    val matched = entryTokens.count { it in wikiTokens }
    val hasLongMatch = entryTokens.any { it.length >= 4 && it in wikiTokens }
    if (!hasLongMatch) return false
    return matched.toFloat() / entryTokens.size.toFloat() >= 0.75f
}

private fun crossEnrichSummaries(
    targets: List<ComicMetadataCandidate>,
    wikiHits: List<ComicMetadataCandidate>,
): List<ComicMetadataCandidate> {
    if (targets.isEmpty() || wikiHits.isEmpty()) return targets
    return targets.map { entry ->
        if (!entry.summary.isNullOrBlank()) return@map entry
        val entryPub = entry.publisher?.trim().orEmpty()
        val usableSeries = entry.series?.trim()?.takeIf {
            it.length >= 3 && (entryPub.isEmpty() || !it.equals(entryPub, ignoreCase = true))
        }.orEmpty()
        val matchingWiki = wikiHits.firstOrNull { wiki ->
            (usableSeries.isNotEmpty() && hasStrongWikiTitleOverlap(usableSeries, wiki.title)) ||
                hasStrongWikiTitleOverlap(entry.title, wiki.title)
        }
        if (matchingWiki?.summary != null) {
            entry.copy(summary = matchingWiki.summary)
        } else {
            entry
        }
    }
}

private fun normalizeLookupQuery(raw: String): String =
    cleanSeriesNameForLookup(raw)
        .replace(Regex("""[()\[\]{}]"""), " ")
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()

private fun cleanText(raw: String?, maxChars: Int = MAX_FIELD_CHARS): String? {
    if (raw == null) return null
    val cleaned = raw
        .replace(HTML_TAG_REGEX, "")
        .let(::decodeXmlEntities)
        .filter { it == '\n' || it == '\t' || it.code >= 0x20 }
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()
        .trim('/', ':', ';')
        .trim()
    if (cleaned.isEmpty()) return null
    return if (cleaned.length > maxChars) cleaned.take(maxChars - 1).trimEnd() + "…" else cleaned
}

private fun decodeXmlEntities(text: String): String {
    if ('&' !in text) return text
    return buildString(text.length) {
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '&') {
                val semi = text.indexOf(';', i + 1)
                if (semi > i && semi - i <= 10) {
                    val entity = text.substring(i + 1, semi)
                    val decoded = when {
                        entity == "amp" -> "&"
                        entity == "lt" -> "<"
                        entity == "gt" -> ">"
                        entity == "quot" -> "\""
                        entity == "apos" -> "'"
                        entity == "nbsp" -> " "
                        entity.startsWith("#x", ignoreCase = true) ->
                            entity.substring(2).toIntOrNull(16)?.let { code ->
                                if (code in 0x20..0xFFFF) code.toChar().toString() else ""
                            }
                        entity.startsWith("#") ->
                            entity.substring(1).toIntOrNull(10)?.let { code ->
                                if (code in 0x20..0xFFFF) code.toChar().toString() else ""
                            }
                        else -> null
                    }
                    if (decoded != null) {
                        append(decoded)
                        i = semi + 1
                        continue
                    }
                }
            }
            append(ch)
            i++
        }
    }
}

private fun urlEncode(value: String): String = buildString(value.length * 2) {
    for (byte in value.encodeToByteArray()) {
        val c = (byte.toInt() and 0xFF).toChar()
        if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~") {
            append(c)
        } else {
            val b = byte.toInt() and 0xFF
            append('%')
            append("0123456789ABCDEF"[b ushr 4])
            append("0123456789ABCDEF"[b and 0x0F])
        }
    }
}

// ---------------------------------------------------------------------------
// BnF SRU (UNIMARC XML) pure-Kotlin parser
// ---------------------------------------------------------------------------

private data class UnimarcField(val tag: String, val subfields: List<Pair<String, String>>) {
    fun first(code: String): String? = subfields.firstOrNull { it.first == code }?.second
    fun all(code: String): List<String> = subfields.filter { it.first == code }.map { it.second }
}

private val RECORD_REGEX = Regex("""<[^>\s]*:record\b[^>]*>(.*?)</[^>\s]*:record>|<record\b[^>]*>(.*?)</record>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
private val DATAFIELD_REGEX = Regex("""<[^>\s]*datafield\b[^>]*\btag=["'](\d{3})["'][^>]*>(.*?)</[^>\s]*datafield>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
private val SUBFIELD_REGEX = Regex("""<[^>\s]*subfield\b[^>]*\bcode=["']([^"']+)["'][^>]*>(.*?)</[^>\s]*subfield>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

internal fun parseBnfSruXml(xml: String): List<ComicMetadataCandidate> {
    val results = mutableListOf<ComicMetadataCandidate>()
    for (match in RECORD_REGEX.findAll(xml)) {
        val body = match.groupValues[1].ifEmpty { match.groupValues[2] }
        val fields = DATAFIELD_REGEX.findAll(body).map { df ->
            val tag = df.groupValues[1]
            val subfields = SUBFIELD_REGEX.findAll(df.groupValues[2]).mapNotNull { sf ->
                val code = sf.groupValues[1]
                val text = cleanText(sf.groupValues[2], maxChars = MAX_SUMMARY_CHARS) ?: return@mapNotNull null
                code to text
            }.toList()
            UnimarcField(tag, subfields)
        }.toList()
        if (fields.isEmpty()) continue

        val f200 = fields.firstOrNull { it.tag == "200" } ?: continue
        val titleA = cleanText(f200.first("a")) ?: continue
        val partNum = cleanText(f200.first("h"))
        val partTitle = cleanText(f200.first("i"))

        val f225 = fields.firstOrNull { it.tag == "225" }
        val f461 = fields.firstOrNull { it.tag == "461" }
        val seriesFromLink = cleanText(f225?.first("a") ?: f461?.first("t"))
        val issueFromLink = cleanText(f225?.first("v") ?: f461?.first("v"))

        val title: String
        val series: String?
        if (partTitle != null) {
            title = partTitle
            series = seriesFromLink ?: titleA
        } else {
            title = titleA
            series = seriesFromLink
        }

        val rawIssue = partNum ?: issueFromLink
        val issueNumber = rawIssue?.let { ISSUE_DIGITS_REGEX.find(it)?.groupValues?.get(1) ?: it.take(16) }

        val fPub = fields.firstOrNull { it.tag == "214" } ?: fields.firstOrNull { it.tag == "210" }
        val publisher = cleanBnfCatalogString(cleanText(fPub?.first("c")))
        val year = fPub?.first("d")?.let { YEAR_REGEX.find(it)?.value?.toIntOrNull() }

        val summary = fields.firstOrNull { it.tag == "330" }?.first("a")
            ?.let { cleanText(it, maxChars = MAX_SUMMARY_CHARS) }

        val rawSubjects = fields.filter { it.tag == "606" }
            .flatMap { it.all("a") }
            .mapNotNull { cleanText(it, 60) }
            .distinct()
        val filteredSubjects = rawSubjects.filterNot {
            it.equals("bandes dessinées", ignoreCase = true) ||
                it.equals("bande dessinée", ignoreCase = true)
        }.ifEmpty { rawSubjects }
        val genre = filteredSubjects.take(3).joinToString(", ").takeIf { it.isNotEmpty() }

        val authors = fields.filter { it.tag == "700" || it.tag == "701" || it.tag == "702" }
        val writers = mutableListOf<String>()
        val pencillers = mutableListOf<String>()
        val unassigned = mutableListOf<String>()

        for (af in authors) {
            val surname = af.first("a")?.trim().orEmpty()
            val forename = af.first("b")?.trim().orEmpty()
            val fullName = listOf(forename, surname).filter { it.isNotEmpty() }.joinToString(" ").trim()
            if (fullName.isEmpty()) continue
            val role = af.first("4")?.trim()
            when (role) {
                "070", "690" -> writers += fullName
                "440" -> pencillers += fullName
                else -> unassigned += fullName
            }
        }
        var writer = writers.distinct().joinToString(", ").takeIf { it.isNotEmpty() }
        var penciller = pencillers.distinct().joinToString(", ").takeIf { it.isNotEmpty() }
        if (writer == null && unassigned.isNotEmpty()) {
            writer = unassigned.removeAt(0)
        }
        if (penciller == null && unassigned.isNotEmpty()) {
            penciller = unassigned.removeAt(0)
        }
        if (writer == null && penciller == null) {
            writer = cleanBnfCatalogString(cleanText(f200.first("f")))
            penciller = cleanBnfCatalogString(cleanText(f200.first("g")))
        } else {
            writer = cleanBnfCatalogString(writer)
            penciller = cleanBnfCatalogString(penciller)
        }

        val isManga = inferIsJapaneseManga(
            title = title,
            publisher = publisher,
            genre = genre,
            summary = summary,
        )

        results += ComicMetadataCandidate(
            provider = ComicLookupProvider.BNF,
            title = title,
            series = series,
            issueNumber = issueNumber,
            writer = writer,
            penciller = penciller,
            publisher = publisher,
            year = year,
            genre = genre,
            summary = summary,
            isManga = isManga,
            languageIso = "fr",
        )
    }
    return results
}

// ---------------------------------------------------------------------------
// MangaDex JSON parser (prefers configured languages, falling back to EN)
// ---------------------------------------------------------------------------

private fun firstLocalizedValue(obj: JsonObject?, langs: List<String>): Pair<String, String>? {
    if (obj == null) return null
    for (lang in langs) {
        val value = obj[lang]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        if (value != null) return lang to value
    }
    return null
}

private fun firstLocalizedTitle(
    titlesObj: JsonObject?,
    altTitles: JsonArray?,
    langs: List<String>,
): Pair<String, String>? {
    for (lang in langs) {
        val main = titlesObj?.get(lang)?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        if (main != null) return lang to main
        val alt = altTitles?.firstNotNullOfOrNull { entry ->
            (entry as? JsonObject)?.get(lang)?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        }
        if (alt != null) return lang to alt
    }
    return null
}

internal fun parseMangaDexJson(
    rawJson: String,
    preferredLangs: List<String> = listOf("fr", "en"),
    defaultLangIso: String = "fr",
): List<ComicMetadataCandidate> {
    val root = runCatching { lookupJson.parseToJsonElement(rawJson).jsonObject }.getOrNull()
        ?: return emptyList()
    val data = root["data"]?.let { it as? JsonArray } ?: return emptyList()
    val results = mutableListOf<ComicMetadataCandidate>()

    for (itemEl in data) {
        val obj = itemEl as? JsonObject ?: continue
        val attrs = obj["attributes"] as? JsonObject ?: continue

        val titlesObj = attrs["title"] as? JsonObject
        val altTitles = attrs["altTitles"] as? JsonArray
        val preferredTitle = firstLocalizedTitle(titlesObj, altTitles, preferredLangs)
        val title = cleanText(
            preferredTitle?.second
                ?: titlesObj?.get("en")?.jsonPrimitive?.contentOrNull
                ?: titlesObj?.values?.firstOrNull()?.jsonPrimitive?.contentOrNull,
        ) ?: continue

        val descObj = attrs["description"] as? JsonObject
        val localizedDesc = firstLocalizedValue(descObj, preferredLangs)
            ?: descObj?.get("en")?.jsonPrimitive?.contentOrNull?.let { "en" to it }
        val summary = localizedDesc?.second?.let {
            val noMd = it.replace(MARKDOWN_LINK_REGEX, "$1")
            cleanText(noMd, maxChars = MAX_SUMMARY_CHARS)
        }
        val matchedLang = (localizedDesc?.first ?: preferredTitle?.first)
            ?.substringBefore('-')
            ?.lowercase()
            ?.takeIf { ISO_LANG_REGEX.matches(it) }

        val year = attrs["year"]?.jsonPrimitive?.intOrNull
        val genres = (attrs["tags"] as? JsonArray).orEmpty()
            .mapNotNull { tagEl ->
                val nameObj = (tagEl as? JsonObject)?.get("attributes")
                    ?.let { (it as? JsonObject)?.get("name") as? JsonObject }
                    ?: return@mapNotNull null
                val localizedTag = firstLocalizedValue(nameObj, preferredLangs)?.second
                    ?: nameObj["en"]?.jsonPrimitive?.contentOrNull
                cleanText(localizedTag, maxChars = 40)
            }
            .distinct()
            .take(3)
            .joinToString(", ")
            .takeIf { it.isNotEmpty() }

        val rels = (obj["relationships"] as? JsonArray).orEmpty()
        val writers = mutableListOf<String>()
        val artists = mutableListOf<String>()
        for (relEl in rels) {
            val rel = relEl as? JsonObject ?: continue
            val type = rel["type"]?.jsonPrimitive?.contentOrNull
            val name = (rel["attributes"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
                ?.let { cleanText(it, 100) } ?: continue
            when (type) {
                "author" -> writers += name
                "artist" -> artists += name
            }
        }

        results += ComicMetadataCandidate(
            provider = ComicLookupProvider.MANGADEX,
            title = title,
            series = title,
            writer = writers.distinct().joinToString(", ").takeIf { it.isNotEmpty() },
            penciller = artists.distinct().joinToString(", ").takeIf { it.isNotEmpty() },
            year = year,
            genre = genres,
            summary = summary,
            isManga = true,
            languageIso = matchedLang ?: defaultLangIso,
        )
    }
    return results
}

// ---------------------------------------------------------------------------
// Localized Wikipédia JSON parsers
// ---------------------------------------------------------------------------

private fun wikiComicKeywordsFor(langIso: String): List<String> = when (langIso) {
    "fr" -> listOf("bande dessinée", "manga", "comic", "manhwa", "album", "série", "scénaris", "dessin", "roman graphique")
    "en" -> listOf("comic", "graphic novel", "manga", "manhwa", "bande dessinée", "illustrated", "written by", "drawn by", "superhero")
    "es" -> listOf("cómic", "historieta", "tebeo", "manga", "manhwa", "novela gráfica", "guion", "dibujo", "comic")
    "pt" -> listOf("quadrinhos", "banda desenhada", "manga", "mangá", "manhwa", "comic", "romance gráfico", "super-herói")
    "ru" -> listOf("комикс", "манга", "манхва", "графический роман", "супергерой", "comic", "manga")
    "tr" -> listOf("çizgi roman", "manga", "manhwa", "grafik roman", "süper kahraman", "comic")
    "zh" -> listOf("漫画", "漫畫", "连环画", "連環畫", "图像小说", "圖像小說", "manga", "comic")
    else -> listOf("comic", "graphic novel", "manga", "manhwa", "bande dessinée", "cómic", "quadrinhos", "комикс", "çizgi roman", "漫画")
}

internal fun parseWikipediaFrJson(rawJson: String, query: String): List<ComicMetadataCandidate> =
    parseWikipediaLocalizedJson(
        rawJson = rawJson,
        query = query,
        provider = ComicLookupProvider.WIKIPEDIA_FR,
        languageIso = "fr",
        comicKeywords = wikiComicKeywordsFor("fr"),
    )

internal fun parseWikipediaEnJson(rawJson: String, query: String): List<ComicMetadataCandidate> =
    parseWikipediaLocalizedJson(
        rawJson = rawJson,
        query = query,
        provider = ComicLookupProvider.WIKIPEDIA_EN,
        languageIso = "en",
        comicKeywords = wikiComicKeywordsFor("en"),
    )

internal fun parseWikipediaLocalizedJson(
    rawJson: String,
    query: String,
    provider: ComicLookupProvider,
    languageIso: String,
    comicKeywords: List<String>,
): List<ComicMetadataCandidate> {
    val root = runCatching { lookupJson.parseToJsonElement(rawJson).jsonObject }.getOrNull()
        ?: return emptyList()
    val pagesObj = (root["query"] as? JsonObject)?.get("pages") as? JsonObject ?: return emptyList()
    val queryLower = query.lowercase()

    return pagesObj.values
        .mapNotNull { it as? JsonObject }
        .sortedBy { it["index"]?.jsonPrimitive?.intOrNull ?: Int.MAX_VALUE }
        .mapNotNull { page ->
            val title = cleanText(page["title"]?.jsonPrimitive?.contentOrNull) ?: return@mapNotNull null
            val extract = cleanText(page["extract"]?.jsonPrimitive?.contentOrNull, maxChars = MAX_SUMMARY_CHARS)
                ?: return@mapNotNull null
            if (isDisqualifiedWikipediaArticle(title, extract)) return@mapNotNull null
            val titleLower = title.lowercase()
            val extractLower = extract.lowercase()
            val isRelevant = comicKeywords.any { it in titleLower || it in extractLower } ||
                titleLower.contains(queryLower) ||
                queryLower.contains(titleLower)
            if (!isRelevant) return@mapNotNull null
            val year = YEAR_REGEX.find(extract)?.value?.toIntOrNull()
            ComicMetadataCandidate(
                provider = provider,
                title = title,
                series = title,
                year = year,
                summary = extract,
                isManga = inferIsJapaneseManga(
                    title = title,
                    publisher = null,
                    genre = null,
                    summary = extract,
                ),
                languageIso = languageIso,
            )
        }
}

// ---------------------------------------------------------------------------
// Apple Books localized JSON parser
// ---------------------------------------------------------------------------

private val GENERIC_BOOK_CATEGORIES = setOf(
    "livres", "books", "libros", "livros", "книги", "kitaplar", "图书", "圖書",
)

internal fun parseAppleBooksJson(
    rawJson: String,
    languageIso: String = "fr",
): List<ComicMetadataCandidate> {
    val root = runCatching { lookupJson.parseToJsonElement(rawJson).jsonObject }.getOrNull()
        ?: return emptyList()
    val items = root["results"] as? JsonArray ?: return emptyList()
    val comicGenreKeywords = listOf(
        "bd", "bande dessin", "manga", "comic", "graphic novel", "roman graphique",
        "cómic", "historieta", "tebeo", "quadrinhos", "banda desenhada",
        "комикс", "манга", "çizgi roman", "漫画", "漫畫",
        "novela gráfica", "romance gráfico",
    )
    return items.mapNotNull { el ->
        val obj = el as? JsonObject ?: return@mapNotNull null
        val rawGenres = (obj["genres"] as? JsonArray)
            ?.mapNotNull { cleanText(it.jsonPrimitive.contentOrNull, 40) }
            ?.distinct()
            .orEmpty()
        val isComic = rawGenres.any { g ->
            val gl = g.lowercase()
            comicGenreKeywords.any { it in gl }
        }
        if (!isComic) return@mapNotNull null
        val title = cleanText(obj["trackName"]?.jsonPrimitive?.contentOrNull) ?: return@mapNotNull null
        val writer = cleanText(obj["artistName"]?.jsonPrimitive?.contentOrNull, 120)
        val year = obj["releaseDate"]?.jsonPrimitive?.contentOrNull
            ?.let { YEAR_REGEX.find(it)?.value?.toIntOrNull() }
        val nonGenericGenres = rawGenres.filterNot { it.lowercase() in GENERIC_BOOK_CATEGORIES }
        val specificGenres = nonGenericGenres.filterNot { g ->
            g.equals("BD et mangas", ignoreCase = true)
        }
        val genre = (specificGenres.ifEmpty { nonGenericGenres })
            .take(3)
            .joinToString(", ")
            .takeIf { it.isNotEmpty() }
        val summary = cleanText(obj["description"]?.jsonPrimitive?.contentOrNull, maxChars = MAX_SUMMARY_CHARS)
        ComicMetadataCandidate(
            provider = ComicLookupProvider.APPLE_BOOKS,
            title = title,
            series = title,
            writer = writer,
            year = year,
            genre = genre,
            summary = summary,
            isManga = inferIsJapaneseManga(
                title = title,
                publisher = null,
                genre = genre,
                summary = summary,
            ),
            languageIso = languageIso,
        )
    }
}

// ---------------------------------------------------------------------------
// Google Books JSON parser
// ---------------------------------------------------------------------------

internal fun parseGoogleBooksJson(rawJson: String): List<ComicMetadataCandidate> {
    val root = runCatching { lookupJson.parseToJsonElement(rawJson).jsonObject }.getOrNull()
        ?: return emptyList()
    val items = root["items"] as? JsonArray ?: return emptyList()
    return items.mapNotNull { itemEl ->
        val vol = (itemEl as? JsonObject)?.get("volumeInfo") as? JsonObject ?: return@mapNotNull null
        val title = cleanText(vol["title"]?.jsonPrimitive?.contentOrNull) ?: return@mapNotNull null
        val writer = (vol["authors"] as? JsonArray)
            ?.mapNotNull { cleanText(it.jsonPrimitive.contentOrNull, 100) }
            ?.distinct()
            ?.take(2)
            ?.joinToString(", ")
            ?.takeIf { it.isNotEmpty() }
        val publisher = cleanText(vol["publisher"]?.jsonPrimitive?.contentOrNull, 100)
        val year = vol["publishedDate"]?.jsonPrimitive?.contentOrNull
            ?.let { YEAR_REGEX.find(it)?.value?.toIntOrNull() }
        if (year != null && year < 1930) return@mapNotNull null
        val rawCategories = (vol["categories"] as? JsonArray)
            ?.mapNotNull { cleanText(it.jsonPrimitive.contentOrNull, 40) }
            ?.distinct()
            .orEmpty()
        val summary = cleanText(vol["description"]?.jsonPrimitive?.contentOrNull, maxChars = MAX_SUMMARY_CHARS)
        val lang = cleanText(vol["language"]?.jsonPrimitive?.contentOrNull, 8)?.lowercase()
        val combined = listOfNotNull(rawCategories.joinToString(" "), title, summary).joinToString(" ").lowercase()
        val isComicEvidence = COMIC_EVIDENCE_KEYWORDS.any { it in combined }
        if (!isComicEvidence) return@mapNotNull null
        val genre = filterComicGenreTags(rawCategories)
        ComicMetadataCandidate(
            provider = ComicLookupProvider.GOOGLE_BOOKS,
            title = title,
            writer = writer,
            publisher = publisher,
            year = year,
            genre = genre,
            summary = summary,
            isManga = inferIsJapaneseManga(
                title = title,
                publisher = publisher,
                genre = genre,
                summary = summary,
            ),
            languageIso = lang,
        )
    }
}

// ---------------------------------------------------------------------------
// Jikan (MyAnimeList) JSON parser
// ---------------------------------------------------------------------------

internal fun parseJikanJson(rawJson: String): List<ComicMetadataCandidate> {
    val root = runCatching { lookupJson.parseToJsonElement(rawJson).jsonObject }.getOrNull()
        ?: return emptyList()
    val data = root["data"] as? JsonArray ?: return emptyList()
    return data.mapNotNull { itemEl ->
        val obj = itemEl as? JsonObject ?: return@mapNotNull null
        val title = cleanText(
            obj["title_english"]?.jsonPrimitive?.contentOrNull
                ?: obj["title"]?.jsonPrimitive?.contentOrNull,
        ) ?: return@mapNotNull null
        val authors = (obj["authors"] as? JsonArray)
            ?.mapNotNull { authorEl ->
                cleanText((authorEl as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull, 100)
            }
            ?.distinct()
            .orEmpty()
        val writer = authors.firstOrNull()
        val penciller = authors.getOrNull(1)
        val year = (obj["published"] as? JsonObject)
            ?.get("prop")?.let { it as? JsonObject }
            ?.get("from")?.let { it as? JsonObject }
            ?.get("year")?.jsonPrimitive?.intOrNull
        val genre = (obj["genres"] as? JsonArray)
            ?.mapNotNull { g ->
                cleanText((g as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull, 40)
            }
            ?.distinct()
            ?.take(3)
            ?.joinToString(", ")
            ?.takeIf { it.isNotEmpty() }
        val summary = cleanText(obj["synopsis"]?.jsonPrimitive?.contentOrNull, maxChars = MAX_SUMMARY_CHARS)
        ComicMetadataCandidate(
            provider = ComicLookupProvider.JIKAN,
            title = title,
            series = title,
            writer = writer,
            penciller = penciller,
            year = year,
            genre = genre,
            summary = summary,
            isManga = true,
            languageIso = "en",
        )
    }
}

// ---------------------------------------------------------------------------
// Open Library JSON parser (fallback when fewer than 3 FR hits found)
// ---------------------------------------------------------------------------

internal fun parseOpenLibraryJson(rawJson: String): List<ComicMetadataCandidate> {
    val root = runCatching { lookupJson.parseToJsonElement(rawJson).jsonObject }.getOrNull()
        ?: return emptyList()
    val docs = root["docs"] as? JsonArray ?: return emptyList()
    return docs.mapNotNull { docEl ->
        val doc = docEl as? JsonObject ?: return@mapNotNull null
        val title = cleanText(doc["title"]?.jsonPrimitive?.contentOrNull) ?: return@mapNotNull null
        val writer = (doc["author_name"] as? JsonArray)
            ?.mapNotNull { cleanText(it.jsonPrimitive.contentOrNull, 100) }
            ?.distinct()
            ?.take(2)
            ?.joinToString(", ")
            ?.takeIf { it.isNotEmpty() }
        val publisher = (doc["publisher"] as? JsonArray)
            ?.firstNotNullOfOrNull { cleanText(it.jsonPrimitive.contentOrNull, 100) }
        val year = doc["first_publish_year"]?.jsonPrimitive?.intOrNull
        if (year != null && year < 1930) return@mapNotNull null
        val rawSubjects = (doc["subject"] as? JsonArray)
            ?.mapNotNull { cleanText(it.jsonPrimitive.contentOrNull, 40) }
            ?.distinct()
            .orEmpty()
        val combined = (rawSubjects + title).joinToString(" ").lowercase()
        if (COMIC_EVIDENCE_KEYWORDS.none { it in combined }) return@mapNotNull null
        val genre = filterComicGenreTags(rawSubjects)
        ComicMetadataCandidate(
            provider = ComicLookupProvider.OPEN_LIBRARY,
            title = title,
            writer = writer,
            publisher = publisher,
            year = year,
            genre = genre,
            isManga = inferIsJapaneseManga(
                title = title,
                publisher = publisher,
                genre = rawSubjects.joinToString(", "),
                summary = null,
            ),
            languageIso = null,
        )
    }
}

private val MANGA_STRONG_PUBLISHERS = listOf(
    "pika", "ki-oon", "kana", "kurokawa", "tonkam", "kazé", "kaze", "taifu",
    "soleil manga", "panini manga", "glénat manga", "glenat manga", "hakusensha",
    "jump comics", "big comics", "shueisha", "kodansha", "shogakukan", "wani books",
    "viz media", "akata", "meian", "nobi nobi", "doki-doki", "ototo", "komikku",
    "mana books", "hot manga", "irodori",
)

private val WESTERN_COMIC_SIGNALS = listOf(
    "bande dessinée", "bande dessinee", "franco-belge", "comic book", "comics américain",
    "comics americain", "super-héros", "super-heros", "marvel", "dc comics", "urban comics",
    "dupuis", "dargaud", "le lombard", "lombard", "casterman", "futuropolis", "ankama",
    "bamboo", "paquet", "humanoïdes", "humanoides", "arédit", "aredit", "hi comics",
    "dynamite", "image comics", "vertigo", "dark horse", "vents d'ouest", "comix buro",
    "zenda", "graph zeppelin", "wetta", "huginn", "réflexions", "reflexions", "tabou bd", "12bis",
)

private val MANGA_GENRE_TOKENS = listOf(
    "shōnen", "shonen", "seinen", "shōjo", "shojo", "josei", "kodomo", "hentai", "ecchi",
    "manga -", "manga :",
)

private val MANGA_DEFINING_PHRASES = listOf(
    "est un manga", "est un shōnen", "est un shonen", "est un seinen", "est un shōjo",
    "est un shojo", "série de manga", "serie de manga", "série de seinen", "série de shōnen",
    "is a japanese manga", "manga series", "un manga écrit", "un manga ecrit", "манга", "漫画", "漫畫",
)

private val EXACT_MANGA_WORD_REGEX = Regex("""\bmanga\b""", RegexOption.IGNORE_CASE)

/**
 * Classifies whether a metadata record genuinely describes a right-to-left Japanese manga,
 * preventing false positives from Western BD/comics whose publisher, synopsis, or style note
 * merely mentions the word "manga" (e.g. "de style manga" or generic "BD et mangas").
 */
internal fun inferIsJapaneseManga(
    title: String?,
    publisher: String?,
    genre: String?,
    summary: String?,
): Boolean {
    val pubLow = publisher.orEmpty().lowercase()
    val genLow = genre.orEmpty().lowercase()
    val sumLow = summary.orEmpty().lowercase()

    if (pubLow.isNotEmpty() && MANGA_STRONG_PUBLISHERS.any { it in pubLow }) {
        return true
    }

    val summaryDefinesManga = MANGA_DEFINING_PHRASES.any { it in sumLow }
    val combinedWestern = "$pubLow $genLow $sumLow"
    if (WESTERN_COMIC_SIGNALS.any { it in combinedWestern } && !summaryDefinesManga) {
        return false
    }

    if (summaryDefinesManga) return true
    if (MANGA_GENRE_TOKENS.any { it in genLow }) return true
    if (genLow.split(',', ';', '/', '|').any { it.trim().equals("manga", ignoreCase = true) }) {
        return true
    }
    if (EXACT_MANGA_WORD_REGEX.containsMatchIn(genLow) &&
        !genLow.contains("bd et mangas") &&
        !genLow.contains("style manga")
    ) {
        return true
    }
    return false
}
