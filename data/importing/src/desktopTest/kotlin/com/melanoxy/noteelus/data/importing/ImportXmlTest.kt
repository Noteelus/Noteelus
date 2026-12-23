package com.melanoxy.noteelus.data.importing

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ImportXmlTest {

    @Test
    fun parsesElementsNamespacesAttributesEntitiesAndCdata() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!-- top comment -->
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p w:rsid="00A1" empty=''><w:r><w:t>Hello &amp; &lt;world&gt; &#233; &#x1F600;</w:t></w:r><w:r><w:t><![CDATA[raw <tag> & text]]></w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val doc = parseXml(xml)
        assertEquals("w:document", doc.root.name)
        assertEquals("document", doc.root.localName)
        val body = doc.root.firstElement("body")
        assertNotNull(body)
        val p = body.firstElement("p")
        assertNotNull(p)
        assertEquals("00A1", p.attr("w:rsid"))
        assertEquals("", p.attr("empty"))
        assertEquals("Hello & <world> é 😀raw <tag> & text", p.textContent())
    }

    @Test
    fun skipsDoctypeWithEntityDefinitionsWithoutExpandingBillionLaughs() {
        val billionLaughs = """
            <?xml version="1.0"?>
            <!DOCTYPE lolz [
              <!ENTITY lol "lol">
              <!ENTITY lol2 "&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;">
              <!ENTITY lol3 "&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;">
              <!-- comment with > inside ] -->
            ]>
            <lolz attr="&amp;ok">&lol3;&amp;</lolz>
        """.trimIndent()

        val doc = parseXml(billionLaughs)
        assertEquals("lolz", doc.root.name)
        assertEquals("&ok", doc.root.attr("attr"))
        // Custom DOCTYPE entities must never be expanded; only predefined entities expand.
        assertEquals("&lol3;&", doc.root.textContent())
    }

    @Test
    fun handlesDepth512IterativelyAndRejectsDeeperNestingCleanly() {
        val okDepth = 512
        val validDeep = "<a>".repeat(okDepth) + "leaf" + "</a>".repeat(okDepth)
        val doc = parseXml(validDeep, maxNodes = 5_000)
        assertEquals("leaf", doc.root.textContent())

        val tooDeep = "<a>".repeat(513) + "leaf" + "</a>".repeat(513)
        assertFailsWith<XmlParseException> {
            parseXml(tooDeep, maxNodes = 5_000)
        }
    }

    @Test
    fun enforcesMaxNodesCapAndRejectsMalformedXml() {
        val many = "<root>" + "<x/>".repeat(20) + "</root>"
        assertFailsWith<ImportTooBigException> {
            parseXml(many, maxNodes = 10)
        }

        assertFailsWith<XmlParseException> { parseXml("<root><child></root>") }
        assertFailsWith<XmlParseException> { parseXml("<root><unclosed>") }
        assertFailsWith<XmlParseException> { parseXml("no root element") }
        assertFailsWith<XmlParseException> { parseXml("") }
    }

    @Test
    fun decodesXmlByteOrderMarksAndDeclaredEncodings() {
        val utf16Be = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) +
            "<r>é</r>".flatMap { listOf((it.code ushr 8).toByte(), (it.code and 0xFF).toByte()) }.toByteArray()
        val parsedBe = parseXml(decodeXmlBytes(utf16Be))
        assertEquals("é", parsedBe.root.textContent())

        val isoXml = "<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?><r>Café</r>"
        val isoBytes = isoXml.map { ch ->
            if (ch == 'é') 0xE9.toByte() else ch.code.toByte()
        }.toByteArray()
        val parsedIso = parseXml(decodeXmlBytes(isoBytes))
        assertEquals("Café", parsedIso.root.textContent())
        assertTrue(parsedIso.root.children.isNotEmpty())
    }
}
