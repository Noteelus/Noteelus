package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import com.melanoxy.noteelus.testing.core.readFixtureResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImportPdfRealTest {

    private val defaultRoom = 32L * 1024L * 1024L

    private fun assertNote(
        resourcePath: String,
        expectedBlocks: List<String>,
        expectedLosses: Map<ImportLoss, Int>,
    ): ImportedDocument {
        val bytes = readFixtureResource(resourcePath)
        val doc = (readPdf(bytes, defaultRoom) as ImportedNote).document
        val rendered = doc.render { "pic$it.jpg" }
        assertEquals(expectedBlocks.joinToString("\n\n"), rendered.text, resourcePath)
        assertEquals(expectedLosses, doc.losses, resourcePath)
        return doc
    }

    private fun nonWsMultiset(s: String): Map<Char, Int> {
        val counts = LinkedHashMap<Char, Int>()
        for (ch in s) {
            if (!ch.isWhitespace()) counts[ch] = (counts[ch] ?: 0) + 1
        }
        return counts
    }

    private fun subtractChars(from: Map<Char, Int>, droppedStrings: List<String>): Map<Char, Int> {
        val out = from.toMutableMap()
        for (str in droppedStrings) {
            for (ch in str) {
                if (ch.isWhitespace()) continue
                val c = out[ch] ?: 0
                if (c <= 1) out.remove(ch) else out[ch] = c - 1
            }
        }
        return out
    }

    private fun shownNoteNonWsChars(noteText: String): Map<Char, Int> {
        val shown = StringBuilder()
        fun collectBlock(block: NoteeBlock) {
            when (block) {
                is NoteeBlock.Title -> shown.append(parseNoteeInline(block.text).text)
                is NoteeBlock.Quote -> {
                    for (line in block.text.split('\n')) {
                        shown.append(parseNoteeInline(line).text)
                    }
                }
                is NoteeBlock.Paragraph -> {
                    val raw = noteText.substring(block.start, block.end)
                    for (line in raw.split('\n')) {
                        if (readNoteeEmbeds(line) == null) {
                            shown.append(parseNoteeInline(line).text)
                        }
                    }
                }
                is NoteeBlock.ItemList -> {
                    for (item in block.items) {
                        for (line in item.text.split('\n')) {
                            shown.append(parseNoteeInline(line).text)
                        }
                    }
                }
                is NoteeBlock.Code -> shown.append(block.code)
                is NoteeBlock.Container -> block.blocks.forEach(::collectBlock)
                is NoteeBlock.Blank,
                is NoteeBlock.Divider,
                is NoteeBlock.Directive,
                is NoteeBlock.DirectiveError,
                is NoteeBlock.ContainerCard,
                is NoteeBlock.UnclosedFence,
                is NoteeBlock.Table -> Unit
            }
        }
        parseNoteeBlocks(noteText).forEach(::collectBlock)
        return nonWsMultiset(shown.toString())
    }

    private fun rawPieceNonWsChars(pdfBytes: ByteArray): Map<Char, Int> {
        val opened = (openPdf(pdfBytes, defaultRoom) as PdfOpening.Opened).document
        val all = StringBuilder()
        for (i in 0 until opened.pageCount) {
            val page = opened.readPage(i)
            for (piece in page.pieces) all.append(piece.text)
        }
        return nonWsMultiset(all.toString())
    }

    @Test
    fun appEssaiExactNoteAndMultiset() {
        val path = "/import/pdf/app-essai.pdf"
        val doc = assertNote(
            resourcePath = path,
            expectedBlocks = listOf(
                "# Un été à Lisbonne",
                "Nous sommes arrivés le 12 mars par un après-midi très doux, avec *un seul sac* chacun. La ville montait en terrasses vers le château, et chaque rue semblait avoir sa propre odeur de café, de poisson grillé et de linge propre. Le tramway jaune grinçait dans les virages, plein de gens qui parlaient fort.",
                "Le lendemain, nous avons marché jusqu’au fleuve en suivant les ruelles de l’Alfama : des escaliers étroits, des balcons fleuris, des chats endormis sur les marches. Au bout, la lumière sur l’eau valait à elle seule le voyage.",
                "## À emporter",
                "- Des chaussures de marche confortables\n- Un chapeau, de la crème solaire\n- Un appareil photo (et sa batterie de rechange)",
                "## Le programme",
                "1. Matin : le quartier de Belém et ses pastéis\n2. Après-midi : le château Saint-Georges\n3. Soir : un fado à l’Alfama",
                "> « On ne voit bien qu’avec le cœur. »",
                "Voir aussi le site de la ville pour les horaires.",
            ),
            expectedLosses = emptyMap(),
        )
        val raw = rawPieceNonWsChars(readFixtureResource(path))
        val expectedShown = subtractChars(raw, listOf("•", "•", "•", "1.", "2.", "3."))
        assertEquals(expectedShown, shownNoteNonWsChars(doc.text { "pic$it.jpg" }))
    }

    @Test
    fun quartzOneColExactNoteAndMultiset() {
        val path = "/import/pdf/quartz-1col.pdf"
        val para1 = "Le jardin partagé a fêté sa troisième année. Les adhérents se retrouvent chaque samedi matin pour désherber, arroser et surtout échanger des graines. Cette année, la récolte de tomates a dépassé toutes les attentes, au point qu’il a fallu organiser une distribution aux voisins."
        val para2 = "Le budget reste modeste : l’essentiel des dépenses concerne l’eau, les outils et le petit matériel. La mairie a promis une subvention de 800 € pour l’installation d’un second récupérateur de pluie, ce qui réduirait la facture d’un tiers."
        val para3 = "Les projets pour l’hiver sont nombreux : construire un abri pour les outils, planter une haie d’arbustes à baies, et préparer le calendrier des semis de printemps avec les enfants de l’école voisine."
        val doc = assertNote(
            resourcePath = path,
            expectedBlocks = listOf(
                "# Rapport du jardin partagé",
                para1,
                "## Les finances",
                para2,
                "*Une note importante : tout écart doit être signalé avant la fin du mois.*",
                "## Les projets",
                para3,
                para1,
            ),
            expectedLosses = mapOf(ImportLoss.HeadersAndFooters to 2),
        )
        val raw = rawPieceNonWsChars(readFixtureResource(path))
        val droppedHeads = listOf(
            "Association des jardins partagés",
            "Association des jardins partagés",
            "Rapport trimestriel · page 1",
            "Rapport trimestriel · page 2",
        )
        assertEquals(subtractChars(raw, droppedHeads), shownNoteNonWsChars(doc.text { "pic$it.jpg" }))
    }

    @Test
    fun lettreExactNoteAndMultiset() {
        val path = "/import/pdf/lettre.pdf"
        val doc = assertNote(
            resourcePath = path,
            expectedBlocks = listOf(
                "Compte rendu de la réunion du 10 novembre",
                "Présents : Léa, Mathieu, Zoé et Émile.",
                "Le projet avance bien. Nous avons décidé de publier la première version avant la fin du mois, après avoir corrigé les derniers défauts d'affichage sur téléphone. L'équipe a aussi relu le texte d'accueil : les accents, les guillemets « français » et le symbole € s'affichent correctement.",
                "Prochaines étapes :",
                "1. Corriger les défauts restants\n2. Écrire les notes de version\n3. Préparer la démonstration du vendredi",
                "Fin de la réunion à 11 h 30. Prochaine réunion le 17 novembre.",
            ),
            expectedLosses = emptyMap(),
        )
        val raw = rawPieceNonWsChars(readFixtureResource(path))
        assertEquals(subtractChars(raw, listOf("1.", "2.", "3.")), shownNoteNonWsChars(doc.text { "pic$it.jpg" }))
    }

    @Test
    fun appMarcheMatchesSourceNoteAndMultiset() {
        val path = "/import/pdf/app-marche.pdf"
        val fromagesFirst = "Une vendeuse de fromages nous a fait goûter trois chèvres, dont un très cendré qui sentait la cave. Il faut compter une heure pour faire le tour complet, deux si l’on s’arrête pour un café. Les prix ont un peu monté cette année, mais la qualité des légumes reste remarquable. À midi, tout se range : les cageots, les parasols, et les dernières oranges bradées. Le marché ouvre à sept heures, et dès huit heures il est difficile d’y avancer sans croiser un voisin."
        val tourFirst = "Il faut compter une heure pour faire le tour complet, deux si l’on s’arrête pour un café. Les prix ont un peu monté cette année, mais la qualité des légumes reste remarquable. À midi, tout se range : les cageots, les parasols, et les dernières oranges bradées. Le marché ouvre à sept heures, et dès huit heures il est difficile d’y avancer sans croiser un voisin. Une vendeuse de fromages nous a fait goûter trois chèvres, dont un très cendré qui sentait la cave."
        val prixFirst = "Les prix ont un peu monté cette année, mais la qualité des légumes reste remarquable. À midi, tout se range : les cageots, les parasols, et les dernières oranges bradées. Le marché ouvre à sept heures, et dès huit heures il est difficile d’y avancer sans croiser un voisin. Une vendeuse de fromages nous a fait goûter trois chèvres, dont un très cendré qui sentait la cave. Il faut compter une heure pour faire le tour complet, deux si l’on s’arrête pour un café."
        val midiFirst = "À midi, tout se range : les cageots, les parasols, et les dernières oranges bradées. Le marché ouvre à sept heures, et dès huit heures il est difficile d’y avancer sans croiser un voisin. Une vendeuse de fromages nous a fait goûter trois chèvres, dont un très cendré qui sentait la cave. Il faut compter une heure pour faire le tour complet, deux si l’on s’arrête pour un café. Les prix ont un peu monté cette année, mais la qualité des légumes reste remarquable."
        val opensFirst = "Le marché ouvre à sept heures, et dès huit heures il est difficile d’y avancer sans croiser un voisin. Une vendeuse de fromages nous a fait goûter trois chèvres, dont un très cendré qui sentait la cave. Il faut compter une heure pour faire le tour complet, deux si l’on s’arrête pour un café. Les prix ont un peu monté cette année, mais la qualité des légumes reste remarquable. À midi, tout se range : les cageots, les parasols, et les dernières oranges bradées."
        val doc = assertNote(
            resourcePath = path,
            expectedBlocks = listOf(
                "# Le marché du samedi",
                fromagesFirst,
                tourFirst,
                prixFirst,
                midiFirst,
                opensFirst,
                fromagesFirst,
                tourFirst,
                prixFirst,
                midiFirst,
                opensFirst,
                fromagesFirst,
                tourFirst,
                prixFirst,
                midiFirst,
            ),
            expectedLosses = emptyMap(),
        )
        assertEquals(rawPieceNonWsChars(readFixtureResource(path)), shownNoteNonWsChars(doc.text { "pic$it.jpg" }))
    }

    @Test
    fun quartzTwoColExactReadingOrderAndMultiset() {
        val path = "/import/pdf/quartz-2col.pdf"
        val para1 = "Le jardin partagé a fêté sa troisième année. Les adhérents se retrouvent chaque samedi matin pour désherber, arroser et surtout échanger des graines. Cette année, la récolte de tomates a dépassé toutes les attentes, au point qu’il a fallu organiser une distribution aux voisins."
        val para2 = "Le budget reste modeste : l’essentiel des dépenses concerne l’eau, les outils et le petit matériel. La mairie a promis une subvention de 800 € pour l’installation d’un second récupérateur de pluie, ce qui réduirait la facture d’un tiers."
        val para3 = "Les projets pour l’hiver sont nombreux : construire un abri pour les outils, planter une haie d’arbustes à baies, et préparer le calendrier des semis de printemps avec les enfants de l’école voisine."
        val doc = assertNote(
            resourcePath = path,
            expectedBlocks = listOf(
                para1, para2, para3, para1, para2, para3, para1,
                para2,
                para3, para2, para1, para3, para2, para1,
            ),
            expectedLosses = mapOf(ImportLoss.HeadersAndFooters to 2),
        )
        val raw = rawPieceNonWsChars(readFixtureResource(path))
        val droppedHeads = listOf(
            "Association des jardins partagés",
            "Association des jardins partagés",
            "Rapport trimestriel · page 1",
            "Rapport trimestriel · page 2",
        )
        assertEquals(subtractChars(raw, droppedHeads), shownNoteNonWsChars(doc.text { "pic$it.jpg" }))
    }

    @Test
    fun appMenuExactNoteAndMultiset() {
        val path = "/import/pdf/app-menu.pdf"
        val doc = assertNote(
            resourcePath = path,
            expectedBlocks = listOf(
                "# Menu de la semaine",
                "Du lundi 15 au dimanche 21 novembre. En vert, les soirs sans viande.",
                "Jour Midi Soir\nLundi Salade de lentilles Soupe de potiron\nMardi Restes de soupe Gratin de poireaux\nMercredi Cantine Poulet rôti, pommes de terre",
                "La raclette attendra : trop lourde pour un mardi.",
                "## Courses",
                "Lentilles vertes",
                "Potiron",
                "Poireaux (3)",
                "Lait de coco, pâte de curry",
            ),
            expectedLosses = mapOf(ImportLoss.TablesFlattened to 1),
        )
        assertEquals(rawPieceNonWsChars(readFixtureResource(path)), shownNoteNonWsChars(doc.text { "pic$it.jpg" }))
    }

    @Test
    fun quartzMixedExactNotePictureBytesAndMultiset() {
        val path = "/import/pdf/quartz-mixed.pdf"
        val expectedJpg = readFixtureResource("/import/pdf/mixed-image.jpg")
        val doc = assertNote(
            resourcePath = path,
            expectedBlocks = listOf(
                "# Le jardin en images",
                "Voici la photo du carré de salades, prise en mai, avant la première récolte. Le ciel était dégagé et la terre encore humide de la nuit.",
                "![](pic0.jpg)",
                "[Après la photo, la suite du texte continue ici, sous l’image.](https://example.org/jardin)",
            ),
            expectedLosses = mapOf(ImportLoss.TextNotRead to 1),
        )
        assertEquals(1, doc.pictures.size)
        assertTrue(doc.pictures[0].bytes.contentEquals(expectedJpg))
        assertEquals(rawPieceNonWsChars(readFixtureResource(path)), shownNoteNonWsChars(doc.text { "pic$it.jpg" }))
    }
}
