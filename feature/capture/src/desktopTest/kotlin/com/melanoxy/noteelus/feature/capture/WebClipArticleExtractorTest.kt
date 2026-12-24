package com.melanoxy.noteelus.feature.capture

import com.melanoxy.noteelus.feature.capture.data.WebClipArticleExtractor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WebClipArticleExtractorTest {

    @Test
    fun extractsTitleMetadataMarkdownAndRelativeImages() {
        val html = """
            <!doctype html>
            <html>
            <head>
                <title>Fallback Title</title>
                <meta property="og:title" content="Deep Dive &amp; Notes" />
                <meta property="og:description" content="A clean summary for offline reading." />
                <meta property="og:image" content="/assets/hero.png" />
                <link rel="icon" href="/favicon.png" />
                <style>.hidden { display: none; }</style>
            </head>
            <body>
                <nav><a href="/home">Home</a></nav>
                <article>
                    <h1>Section One</h1>
                    <p>Hello <strong>world</strong> and <a href="/docs/guide">guide</a>.</p>
                    <img src="images/diagram.jpg" alt="Architecture" />
                    <ul>
                        <li>First item</li>
                        <li>Second item</li>
                    </ul>
                    <pre><code>val x = 42</code></pre>
                </article>
                <footer>Copyright 2026</footer>
                <script>console.log("ignored")</script>
            </body>
            </html>
        """.trimIndent()

        val article = WebClipArticleExtractor.extract(html, "https://example.com/blog/post")
        assertEquals("Deep Dive & Notes", article.title)
        assertEquals("example.com", article.domain)
        assertEquals("A clean summary for offline reading.", article.excerpt)
        assertEquals("https://example.com/favicon.png", article.faviconUrl)
        assertEquals("https://example.com/assets/hero.png", article.heroImageUrl)
        assertTrue("# Section One" in article.markdownBody)
        assertTrue("**world**" in article.markdownBody)
        assertTrue("[guide](https://example.com/docs/guide)" in article.markdownBody)
        assertTrue("![Architecture](https://example.com/blog/images/diagram.jpg)" in article.markdownBody ||
            "![Architecture](https://example.com/images/diagram.jpg)" in article.markdownBody)
        assertTrue("- First item" in article.markdownBody)
        assertTrue("val x = 42" in article.markdownBody)
        assertFalse("Copyright 2026" in article.markdownBody)
        assertFalse("console.log" in article.markdownBody)
    }
}
