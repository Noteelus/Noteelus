package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.notee.NoteeApiFetch
import com.melanoxy.noteelus.core.notee.NoteeApiFetcher
import com.melanoxy.noteelus.core.notee.NoteeApiRequest
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ComicMetadataLookupServiceTest {

    private class FakeApiFetcher(
        private val handler: (NoteeApiRequest) -> NoteeApiFetch,
    ) : NoteeApiFetcher {
        val requests = mutableListOf<NoteeApiRequest>()
        override suspend fun get(request: NoteeApiRequest): NoteeApiFetch {
            requests += request
            return handler(request)
        }
    }

    @Test
    fun parsesBnfUnimarcEnrichesFromWikipediaFrAndIncludesMangaDex() = runTest {
        val bnfXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <srw:searchRetrieveResponse xmlns:srw="http://www.loc.gov/zing/srw/" xmlns:mxc="info:lc/xmlns/marcxchange-v2">
              <srw:numberOfRecords>1</srw:numberOfRecords>
              <srw:records>
                <srw:record>
                  <srw:recordData>
                    <mxc:record>
                      <mxc:datafield tag="200">
                        <mxc:subfield code="a">Blacksad</mxc:subfield>
                        <mxc:subfield code="h">1</mxc:subfield>
                        <mxc:subfield code="i">Quelque part entre les ombres</mxc:subfield>
                      </mxc:datafield>
                      <mxc:datafield tag="214">
                        <mxc:subfield code="c">Dargaud</mxc:subfield>
                        <mxc:subfield code="d">2000</mxc:subfield>
                      </mxc:datafield>
                      <mxc:datafield tag="606">
                        <mxc:subfield code="a">Bandes dessinées</mxc:subfield>
                      </mxc:datafield>
                      <mxc:datafield tag="606">
                        <mxc:subfield code="a">Polar</mxc:subfield>
                      </mxc:datafield>
                      <mxc:datafield tag="700">
                        <mxc:subfield code="a">Díaz Canales</mxc:subfield>
                        <mxc:subfield code="b">Juan</mxc:subfield>
                        <mxc:subfield code="4">070</mxc:subfield>
                      </mxc:datafield>
                      <mxc:datafield tag="701">
                        <mxc:subfield code="a">Guarnido</mxc:subfield>
                        <mxc:subfield code="b">Juanjo</mxc:subfield>
                        <mxc:subfield code="4">440</mxc:subfield>
                      </mxc:datafield>
                    </mxc:record>
                  </srw:recordData>
                </srw:record>
              </srw:records>
            </srw:searchRetrieveResponse>
        """.trimIndent()

        val wikiJson = """
            {
              "query": {
                "pages": {
                  "123": {
                    "index": 1,
                    "title": "Blacksad",
                    "extract": "Blacksad est une série de bande dessinée de genre polar créée en 2000 par Juan Díaz Canales et Juanjo Guarnido."
                  }
                }
              }
            }
        """.trimIndent()

        val mangaDexJson = """
            {
              "data": [
                {
                  "attributes": {
                    "title": {"en": "Blacksad Manga"},
                    "altTitles": [{"fr": "Blacksad FR"}],
                    "description": {"fr": "Version [manga](https://example.com) en français."},
                    "year": 2001,
                    "tags": [
                      {"attributes": {"name": {"fr": "Policier", "en": "Crime"}}}
                    ]
                  },
                  "relationships": [
                    {"type": "author", "attributes": {"name": "Juan Díaz Canales"}},
                    {"type": "artist", "attributes": {"name": "Juanjo Guarnido"}}
                  ]
                }
              ]
            }
        """.trimIndent()

        val fetcher = FakeApiFetcher { req ->
            when (req.host) {
                "catalogue.bnf.fr" -> NoteeApiFetch.Answer(bnfXml)
                "fr.wikipedia.org" -> NoteeApiFetch.Answer(wikiJson)
                "api.mangadex.org" -> NoteeApiFetch.Answer(mangaDexJson)
                else -> NoteeApiFetch.HttpError(404)
            }
        }

        val service = ComicMetadataLookupService(fetcher)
        val results = service.searchFrench("Blacksad T01.cbz")

        // Open Library fallback should NOT be called because we already have 3 FR hits
        assertTrue(fetcher.requests.none { it.host == "openlibrary.org" })
        // Wikipedia FR request must carry a proper User-Agent header
        val wikiReq = fetcher.requests.first { it.host == "fr.wikipedia.org" }
        assertTrue(wikiReq.headers.any { it.first == "User-Agent" && it.second.contains("Noteelus") })

        val bnf = results.first { it.provider == ComicLookupProvider.BNF }
        assertEquals("Quelque part entre les ombres", bnf.title)
        assertEquals("Blacksad", bnf.series)
        assertEquals("1", bnf.issueNumber)
        assertEquals("Juan Díaz Canales", bnf.writer)
        assertEquals("Juanjo Guarnido", bnf.penciller)
        assertEquals("Dargaud", bnf.publisher)
        assertEquals(2000, bnf.year)
        assertEquals("Polar", bnf.genre)
        // Cross-enriched summary from Wikipedia FR
        assertTrue(bnf.summary?.contains("série de bande dessinée") == true)

        val md = results.first { it.provider == ComicLookupProvider.MANGADEX }
        assertEquals("Blacksad FR", md.title)
        assertEquals("Version manga en français.", md.summary)
        assertEquals("Policier", md.genre)
        assertTrue(md.isManga)
    }

    @Test
    fun fallsBackToOpenLibraryWhenFrenchSourcesReturnFewResultsAndHandlesOffline() = runTest {
        val olJson = """
            {
              "docs": [
                {
                  "title": "Bone",
                  "author_name": ["Jeff Smith"],
                  "publisher": ["Delcourt"],
                  "first_publish_year": 1991,
                  "subject": ["Comics"]
                }
              ]
            }
        """.trimIndent()

        val fallbackFetcher = FakeApiFetcher { req ->
            when (req.host) {
                "openlibrary.org" -> NoteeApiFetch.Answer(olJson)
                else -> NoteeApiFetch.Answer("""{"data":[],"query":{"pages":{}}}""")
            }
        }
        val results = ComicMetadataLookupService(fallbackFetcher).searchFrench("Bone")
        assertEquals(1, results.size)
        assertEquals(ComicLookupProvider.OPEN_LIBRARY, results.single().provider)
        assertEquals("Jeff Smith", results.single().writer)
        assertEquals("Delcourt", results.single().publisher)
        assertEquals(1991, results.single().year)

        val offlineService = ComicMetadataLookupService(FakeApiFetcher { NoteeApiFetch.NoNetwork })
        assertTrue(offlineService.searchFrench("Anything").isEmpty())
    }

    @Test
    fun prioritizesCandidateMatchingIssueHint() = runTest {
        val bnfXml = """
            <srw:searchRetrieveResponse xmlns:srw="http://www.loc.gov/zing/srw/" xmlns:mxc="info:lc/xmlns/marcxchange-v2">
              <srw:records>
                <srw:record><srw:recordData><mxc:record>
                  <mxc:datafield tag="200">
                    <mxc:subfield code="a">Thorgal</mxc:subfield>
                    <mxc:subfield code="h">1</mxc:subfield>
                    <mxc:subfield code="i">La magicienne trahie</mxc:subfield>
                  </mxc:datafield>
                </mxc:record></srw:recordData></srw:record>
                <srw:record><srw:recordData><mxc:record>
                  <mxc:datafield tag="200">
                    <mxc:subfield code="a">Thorgal</mxc:subfield>
                    <mxc:subfield code="h">03</mxc:subfield>
                    <mxc:subfield code="i">Les trois vieillards du pays d'Aran</mxc:subfield>
                  </mxc:datafield>
                </mxc:record></srw:recordData></srw:record>
              </srw:records>
            </srw:searchRetrieveResponse>
        """.trimIndent()

        val fetcher = FakeApiFetcher { req ->
            when (req.host) {
                "catalogue.bnf.fr" -> NoteeApiFetch.Answer(bnfXml)
                else -> NoteeApiFetch.Answer("""{"data":[],"query":{"pages":{}}}""")
            }
        }
        val results = ComicMetadataLookupService(fetcher).searchFrench("Thorgal", seriesHint = "Thorgal", issueHint = "03")
        assertEquals("03", results.first().issueNumber)
        assertEquals("Les trois vieillards du pays d'Aran", results.first().title)
    }

    @Test
    fun parsesGoogleBooksWikipediaEnAndJikanFallbacks() = runTest {
        val gbJson = """
            {
              "items": [
                {
                  "volumeInfo": {
                    "title": "Saga",
                    "authors": ["Brian K. Vaughan", "Fiona Staples"],
                    "publisher": "Image Comics",
                    "publishedDate": "2012-10-10",
                    "categories": ["Comics & Graphic Novels"],
                    "description": "An epic space opera comic series.",
                    "language": "en"
                  }
                }
              ]
            }
        """.trimIndent()
        val wikiEnJson = """
            {
              "query": {
                "pages": {
                  "42": {
                    "index": 1,
                    "title": "Saga (comics)",
                    "extract": "Saga is an epic space opera comic book series created by writer Brian K. Vaughan and artist Fiona Staples, published in 2012."
                  }
                }
              }
            }
        """.trimIndent()
        val jikanJson = """
            {
              "data": [
                {
                  "title": "Berserk",
                  "title_english": "Berserk",
                  "synopsis": "Guts, a former mercenary now known as the Black Swordsman, is out for revenge.",
                  "authors": [{"name": "Miura, Kentarou"}],
                  "genres": [{"name": "Action"}, {"name": "Fantasy"}],
                  "published": {"prop": {"from": {"year": 1989}}}
                }
              ]
            }
        """.trimIndent()

        val gb = parseGoogleBooksJson(gbJson).single()
        assertEquals(ComicLookupProvider.GOOGLE_BOOKS, gb.provider)
        assertEquals("Saga", gb.title)
        assertEquals("Brian K. Vaughan, Fiona Staples", gb.writer)
        assertEquals("Image Comics", gb.publisher)
        assertEquals(2012, gb.year)
        assertEquals("An epic space opera comic series.", gb.summary)

        val wikiEn = parseWikipediaEnJson(wikiEnJson, "Saga").single()
        assertEquals(ComicLookupProvider.WIKIPEDIA_EN, wikiEn.provider)
        assertEquals("en", wikiEn.languageIso)
        assertEquals(2012, wikiEn.year)
        assertTrue(wikiEn.summary?.contains("epic space opera comic book series") == true)

        val jikan = parseJikanJson(jikanJson).single()
        assertEquals(ComicLookupProvider.JIKAN, jikan.provider)
        assertEquals("Berserk", jikan.title)
        assertEquals("Miura, Kentarou", jikan.writer)
        assertEquals("Action, Fantasy", jikan.genre)
        assertEquals(1989, jikan.year)
        assertTrue(jikan.isManga)

        // End-to-end fallback triggered when French sources are empty.
        val fetcher = FakeApiFetcher { req ->
            when (req.host) {
                "www.googleapis.com" -> NoteeApiFetch.Answer(gbJson)
                "en.wikipedia.org" -> NoteeApiFetch.Answer(wikiEnJson)
                "api.jikan.moe" -> NoteeApiFetch.Answer(jikanJson)
                else -> NoteeApiFetch.Answer("""{"data":[],"query":{"pages":{}}}""")
            }
        }
        val results = ComicMetadataLookupService(fetcher).searchFrench("Saga (T01-T09)")
        assertTrue(results.any { it.provider == ComicLookupProvider.GOOGLE_BOOKS })
        assertTrue(results.any { it.provider == ComicLookupProvider.WIKIPEDIA_EN })
        assertTrue(results.any { it.provider == ComicLookupProvider.JIKAN })
    }

    @Test
    fun parsesAppleBooksAndFiltersOutNonComicEntries() {
        val json = """
            {
              "resultCount": 2,
              "results": [
                {
                  "trackName": "Carbone & Silicium",
                  "artistName": "Mathieu Bablet",
                  "genres": ["BD et mangas", "Livres"],
                  "releaseDate": "2020-09-28T07:00:00Z",
                  "description": "Derniers nés des laboratoires Tomorrow Foundation.<br />Deux robots immortels."
                },
                {
                  "trackName": "La Guerre entre les Êtres Carbonés et Silicium",
                  "artistName": "Eric Giegelmann",
                  "genres": ["Informatique et Internet", "Livres"],
                  "releaseDate": "2025-09-07T07:00:00Z",
                  "description": "Un essai informatique."
                }
              ]
            }
        """.trimIndent()

        val parsed = parseAppleBooksJson(json)
        assertEquals(1, parsed.size)
        val item = parsed.single()
        assertEquals(ComicLookupProvider.APPLE_BOOKS, item.provider)
        assertEquals("Carbone & Silicium", item.title)
        assertEquals("Mathieu Bablet", item.writer)
        assertEquals(2020, item.year)
        assertEquals("BD et mangas", item.genre)
        assertEquals("Derniers nés des laboratoires Tomorrow Foundation.Deux robots immortels.", item.summary)
    }

    @Test
    fun distinguishesOfflineFailureFromEmptyOnlineSearch() = runTest {
        val offline = ComicMetadataLookupService(FakeApiFetcher { NoteeApiFetch.NoNetwork })
            .searchFrenchWithStatus("Thorgal")
        assertTrue(!offline.hadAnyOnlineResponse)
        assertTrue(offline.candidates.isEmpty())

        val onlineEmpty = ComicMetadataLookupService(
            FakeApiFetcher { NoteeApiFetch.Answer("""{"data":[],"query":{"pages":{}},"results":[],"items":[]}""") },
        ).searchFrenchWithStatus("CompletelyUnknownComicXYZ")
        assertTrue(onlineEmpty.hadAnyOnlineResponse)
        assertTrue(onlineEmpty.candidates.isEmpty())
    }

    @Test
    fun rejectsDisqualifiedWikipediaArticlesNonComicBooksAndBnfCatalogNoise() {
        val wikiFrBad = """
            {
              "query": {
                "pages": {
                  "1": { "index": 1, "title": "Doki-Doki", "extract": "Doki-Doki est une collection manga créée en avril 2006 par la maison d'édition Bamboo Édition." },
                  "2": { "index": 2, "title": "Leon Lazarus", "extract": "Leon Lazarus (né le 22 août 1919 à New York) est un scénariste de bande dessinée américain." },
                  "3": { "index": 3, "title": "Macedo", "extract": "Macedo peut désigner plusieurs personnes ou lieux." },
                  "4": { "index": 4, "title": "Sambre", "extract": "La Sambre est une rivière franco-belge affluent de la Meuse." },
                  "5": { "index": 5, "title": "Sambre (bande dessinée)", "extract": "Sambre est une série de bande dessinée française créée par Yslaire." }
                }
              }
            }
        """.trimIndent()
        val wikiHits = parseWikipediaFrJson(wikiFrBad, "Sambre")
        assertEquals(1, wikiHits.size)
        assertEquals("Sambre (bande dessinée)", wikiHits.single().title)

        val olBad = """
            {
              "docs": [
                { "title": "Servitude et grandeur militaires", "author_name": ["Alfred de Vigny"], "first_publish_year": 1800, "subject": ["Soldiers", "Fiction"] },
                { "title": "Traité de mécanique céleste", "author_name": ["Pierre Simon Laplace"], "first_publish_year": 1829, "subject": ["Celestial mechanics"] },
                { "title": "Blacksad", "author_name": ["Juan Díaz Canales"], "first_publish_year": 2000, "subject": ["Comics & Graphic Novels", "Polar", "series:Blacksad", "Fictitious characters"] }
              ]
            }
        """.trimIndent()
        val olHits = parseOpenLibraryJson(olBad)
        assertEquals(1, olHits.size)
        assertEquals("Blacksad", olHits.single().title)
        assertEquals("Polar", olHits.single().genre)

        val bnfNoise = """
            <srw:searchRetrieveResponse xmlns:srw="http://www.loc.gov/zing/srw/" xmlns:mxc="info:lc/xmlns/marcxchange-v2">
              <srw:records>
                <srw:record><srw:recordData><mxc:record>
                  <mxc:datafield tag="200">
                    <mxc:subfield code="a">L'Homme qui venait d'ailleurs</mxc:subfield>
                    <mxc:subfield code="f">[directeur de la publication Pôl Scorteccia]</mxc:subfield>
                  </mxc:datafield>
                  <mxc:datafield tag="214">
                    <mxc:subfield code="c">[[s.n.]]</mxc:subfield>
                    <mxc:subfield code="d">2022</mxc:subfield>
                  </mxc:datafield>
                </mxc:record></srw:recordData></srw:record>
              </srw:records>
            </srw:searchRetrieveResponse>
        """.trimIndent()
        val bnf = parseBnfSruXml(bnfNoise).single()
        assertEquals(null, bnf.writer)
        assertEquals(null, bnf.publisher)
        assertEquals(2022, bnf.year)
    }

    @Test
    fun resolvesComicLookupLanguageFromLocaleTag() {
        assertEquals("fr", resolveComicLookupLanguage("fr-FR"))
        assertEquals("en", resolveComicLookupLanguage("en-US"))
        assertEquals("es", resolveComicLookupLanguage("es-MX"))
        assertEquals("pt", resolveComicLookupLanguage("pt_BR"))
        assertEquals("zh", resolveComicLookupLanguage("zh-CN"))
        assertEquals("en", resolveComicLookupLanguage(null))
        assertEquals("en", resolveComicLookupLanguage("   "))
    }

    @Test
    fun searchesEnglishSourcesWithoutBnf() = runTest {
        val fetcher = FakeApiFetcher { req ->
            when (req.host) {
                "en.wikipedia.org" -> NoteeApiFetch.Answer(
                    """
                    {"query":{"pages":{"1":{"index":1,"title":"Watchmen","extract":"Watchmen is an American comic book maxiseries by Alan Moore and Dave Gibbons (1986)."}}}}
                    """.trimIndent(),
                )
                "itunes.apple.com" -> NoteeApiFetch.Answer(
                    """
                    {"resultCount":1,"results":[{"trackName":"Watchmen","artistName":"Alan Moore","genres":["Comics & Graphic Novels","Books"],"releaseDate":"1987-01-01T00:00:00Z","description":"A graphic novel set in an alternate 1985."}]}
                    """.trimIndent(),
                )
                "www.googleapis.com" -> NoteeApiFetch.Answer(
                    """
                    {"items":[{"volumeInfo":{"title":"Watchmen","authors":["Alan Moore"],"publisher":"DC Comics","publishedDate":"1987","categories":["Comics & Graphic Novels"],"description":"Graphic novel classic.","language":"en"}}]}
                    """.trimIndent(),
                )
                "api.mangadex.org" -> NoteeApiFetch.Answer(
                    """
                    {"data":[{"attributes":{"title":{"en":"Watchmen Manga"},"altTitles":[{"fr":"Watchmen FR"}],"description":{"en":"English synopsis","fr":"Synopsis français"},"year":1987,"tags":[{"attributes":{"name":{"en":"Action","fr":"Action FR"}}}]},"relationships":[]}]}
                    """.trimIndent(),
                )
                else -> NoteeApiFetch.NoAnswer
            }
        }

        val results = ComicMetadataLookupService(fetcher).search("Watchmen", languageIso = "en")
        assertTrue(fetcher.requests.none { it.host == "catalogue.bnf.fr" })
        val appleReq = fetcher.requests.first { it.host == "itunes.apple.com" }
        assertTrue("country=us" in appleReq.url)
        val gbReq = fetcher.requests.first { it.host == "www.googleapis.com" }
        assertTrue("langRestrict=en" in gbReq.url)
        assertTrue(fetcher.requests.any { it.host == "en.wikipedia.org" })

        val md = results.first { it.provider == ComicLookupProvider.MANGADEX }
        assertEquals("Watchmen Manga", md.title)
        assertEquals("English synopsis", md.summary)
        assertEquals("en", md.languageIso)
        assertTrue(results.any { it.provider == ComicLookupProvider.WIKIPEDIA_EN && it.languageIso == "en" })
    }

    @Test
    fun searchesSpanishSourcesWithoutBnf() = runTest {
        val fetcher = FakeApiFetcher { req ->
            when (req.host) {
                "es.wikipedia.org" -> NoteeApiFetch.Answer(
                    """
                    {"query":{"pages":{"1":{"index":1,"title":"Blacksad","extract":"Blacksad es una serie de historieta española creada en 2000 por Juan Díaz Canales."}}}}
                    """.trimIndent(),
                )
                "itunes.apple.com" -> NoteeApiFetch.Answer(
                    """
                    {"resultCount":1,"results":[{"trackName":"Blacksad","artistName":"Juan Díaz Canales","genres":["Cómics y novelas gráficas","Libros"],"releaseDate":"2000-11-01T00:00:00Z","description":"Una serie de cómic noir."}]}
                    """.trimIndent(),
                )
                "www.googleapis.com" -> NoteeApiFetch.Answer(
                    """
                    {"items":[{"volumeInfo":{"title":"Blacksad","authors":["Juan Díaz Canales"],"publisher":"Norma Editorial","publishedDate":"2000","categories":["Cómics"],"description":"Novela gráfica noir.","language":"es"}}]}
                    """.trimIndent(),
                )
                "api.mangadex.org" -> NoteeApiFetch.Answer("""{"data":[]}""")
                else -> NoteeApiFetch.NoAnswer
            }
        }

        val results = ComicMetadataLookupService(fetcher).search("Blacksad", languageIso = "es")
        assertTrue(fetcher.requests.none { it.host == "catalogue.bnf.fr" })
        val appleReq = fetcher.requests.first { it.host == "itunes.apple.com" }
        assertTrue("country=es" in appleReq.url)
        val gbReq = fetcher.requests.first { it.host == "www.googleapis.com" }
        assertTrue("langRestrict=es" in gbReq.url)
        assertTrue(fetcher.requests.any { it.host == "es.wikipedia.org" })

        val wiki = results.first { it.provider == ComicLookupProvider.WIKIPEDIA }
        assertEquals("es", wiki.languageIso)
        assertEquals("Blacksad", wiki.title)
        val apple = results.first { it.provider == ComicLookupProvider.APPLE_BOOKS }
        assertEquals("es", apple.languageIso)
    }
}
