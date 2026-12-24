package com.melanoxy.noteelus.feature.explorer

import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeSpan
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.data.importing.ImportLoss
import com.melanoxy.noteelus.data.importing.ImportedDocument
import com.melanoxy.noteelus.data.importing.ImportedNote
import com.melanoxy.noteelus.data.importing.readImportedFile
import com.melanoxy.noteelus.testing.core.readFixtureResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

// The whole text of two real files made by Apple's converter, written by hand from their XML (not from
// what the reader gives). The textutil docx is the poorest of the lot: no table, no link, no highlight
class ImportRealFullTextTest {

    private fun noteOf(fileName: String): ImportedDocument =
        assertIs<ImportedNote>(readImportedFile(readFixtureResource("/import/$fileName"), fileName)).document

    @Test
    fun rapportDocxGivesItsWholeTextAndItsTwoListsAreTwoLists() {
        val document = noteOf("rapport.docx")
        val rendered = document.render { "pic$it.png" }
        val expected = listOf(
            "# Rapport de voyage",
            "Un séjour de trois jours à **Lisbonne**, *très ensoleillé*, avec une visite « guidée » du quartier de l’Alfama et un dîner :u[tardif] près du fleuve. Le prix a été ~~trop élevé~~ finalement raisonnable.",
            "## Les étapes",
            "- Arrivée à l’aéroport\n  - Navette vers le centre\n  - Dépôt des valises\n- Visite du château\n- Soirée fado",
            "1. Réserver les billets\n2. Prévoir **des chaussures** confortables\n3. Garder la :blue[:u[carte de la ville]]",
            "### Le budget",
            // The converter flattened the table into paragraphs: its cells come one after the other
            "**Poste**",
            "**Montant**",
            "**Note**",
            "Hôtel",
            "240 €",
            "3 nuits",
            "Repas",
            "95 €",
            "*sans l’apéritif*",
            "Transports",
            "38 €",
            "métro et tram",
            "> « On ne visite pas Lisbonne, on y flâne. »",
            "Un passage surligné puis :red[du texte rouge] et :blue[du texte bleu].",
            "Ligne un\nLigne deux après un saut de ligne.",
            "Un très long paragraphe pour vérifier que rien n’est coupé en route : Lisbonne s’étend sur sept collines, et chacune a son belvédère, son café, ses escaliers étroits, ses fils à linge tendus d’une fenêtre à l’autre, ses tramways jaunes qui grincent dans les virages, ses azulejos bleus et blancs qui racontent des batailles, des saints et des poissons. Au bout de la journée, on redescend vers le Tage, les jambes lourdes, avec dans le sac une boîte de pastéis de nata encore tièdes.",
        ).joinToString("\n\n")
        assertEquals("Rapport de voyage", document.title)
        assertEquals(expected, rendered.text)
        assertEquals(emptyMap(), rendered.losses)
        assertEquals(emptyList(), document.pictures.map { it.name })
    }

    // The line of what was not kept must be read by the app as ONE italic line, its words as written
    @Test
    fun theLineOfWhatWasNotKeptIsOneItalicLine() {
        val line = importLostLine(
            mapOf(ImportLoss.Footnotes to 2, ImportLoss.Colours to 1),
            words = { it.name },
            line = { "Non repris du fichier d’origine : $it." },
        )!!
        val inline = parseNoteeInline("*$line*")
        assertEquals(line, inline.text)
        assertEquals(listOf<NoteeSpan>(NoteeSpan.Italic(0, line.length)), inline.spans)
        assertEquals(1, parseNoteeBlocks("Texte\n\n*$line*").count { it is NoteeBlock.Paragraph && it.start > 0 })
    }

    @Test
    fun coursesOdtGivesItsWholeTextEscapedAndItsMailLinkStaysText() {
        val document = noteOf("courses.odt")
        val rendered = document.render { "pic$it.png" }
        val expected = listOf(
            "# Courses de la semaine",
            "Penser à l’essentiel : 2\\*3 = 6 et un tarif de 5 \\$ le kilo, soit environ 10 \\| 12 euros.",
            "\\# ceci n’est pas un titre, et :: pas une directive non plus.",
            "## Marché",
            "1. Fruits\n  1. Pommes\n  2. Poires\n2. Légumes\n3. Fromages",
            "- Pain complet\n- Œufs frais",
            "| Article | Qté | Prix |\n| --- | :---: | ---: |\n| Pâtes | 2 | 1,20 |\n| Café **moulu** | 1 | 4,80 |",
            "Le tableau ci-dessus donne les prix de info@example.org et de https\\://example.org/prix pour la semaine.",
        ).joinToString("\n\n")
        assertEquals("Courses de la semaine", document.title)
        assertEquals(expected, rendered.text)
        assertEquals(mapOf(ImportLoss.LinksNotKept to 1), rendered.losses)
    }
}
