package com.melanoxy.noteelus.feature.explorer

import com.melanoxy.noteelus.data.importing.ImportLoss
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImportLostLineTest {

    private fun englishWords(loss: ImportLoss): String = when (loss) {
        ImportLoss.Footnotes -> "footnotes"
        ImportLoss.Comments -> "comments"
        ImportLoss.TextBoxes -> "text boxes"
        ImportLoss.TrackedChanges -> "tracked changes"
        ImportLoss.HeadersAndFooters -> "headers and footers"
        ImportLoss.Formulas -> "formulas"
        ImportLoss.RemotePictures -> "pictures kept as links"
        ImportLoss.PicturesNotKept -> "pictures"
        ImportLoss.FontsAndSizes -> "fonts and sizes"
        ImportLoss.PageLayout -> "page layout"
        ImportLoss.MergedCells -> "merged cells"
        ImportLoss.StylesNotKept -> "some text styles"
        ImportLoss.Colours -> "colours other than red, green and blue"
        ImportLoss.ActiveContent -> "scripts, forms and embedded content"
        ImportLoss.Drawings -> "drawings and objects"
        ImportLoss.LinksNotKept -> "links"
        ImportLoss.NestedTables -> "tables inside tables"
        ImportLoss.PagesWithoutText -> "pages with no readable text"
        ImportLoss.TextNotRead -> "pages with text that could not be read"
        ImportLoss.Annotations -> "annotations and form fields"
        ImportLoss.TablesFlattened -> "tables, read as lines"
        ImportLoss.CutShort -> "the end of the document, which was too long"
    }

    @Test
    fun noLossReturnsNull() {
        assertNull(
            importLostLine(
                losses = emptyMap(),
                words = ::englishWords,
                line = { "Not kept from the original file: $it." },
            )
        )
        assertNull(
            importLostLine(
                losses = mapOf(ImportLoss.Footnotes to 0, ImportLoss.Comments to -1),
                words = ::englishWords,
                line = { "Not kept from the original file: $it." },
            )
        )
    }

    @Test
    fun singleLossOmitsCountWhenOneAndFormatsCountAboveOne() {
        assertEquals(
            "Not kept from the original file: comments.",
            importLostLine(
                losses = mapOf(ImportLoss.Comments to 1),
                words = ::englishWords,
                line = { "Not kept from the original file: $it." },
            )
        )
        assertEquals(
            "Not kept from the original file: comments (3).",
            importLostLine(
                losses = mapOf(ImportLoss.Comments to 3),
                words = ::englishWords,
                line = { "Not kept from the original file: $it." },
            )
        )
    }

    @Test
    fun multipleLossesFollowEnumOrderRegardlessOfMapOrder() {
        val reversed = linkedMapOf(
            ImportLoss.CutShort to 1,
            ImportLoss.NestedTables to 2,
            ImportLoss.FontsAndSizes to 1,
            ImportLoss.Footnotes to 4,
        )
        assertEquals(
            "Not kept from the original file: footnotes (4), fonts and sizes, tables inside tables (2), the end of the document, which was too long.",
            importLostLine(
                losses = reversed,
                words = ::englishWords,
                line = { "Not kept from the original file: $it." },
            )
        )

        val allReversed = ImportLoss.entries.reversed().associateWith { 1 }
        assertEquals(
            "Not kept from the original file: ${ImportLoss.entries.joinToString(", ", transform = ::englishWords)}.",
            importLostLine(
                losses = allReversed,
                words = ::englishWords,
                line = { "Not kept from the original file: $it." },
            )
        )
    }

    @Test
    fun bothLanguageTemplatesFormatWithSuppliedWords() {
        val losses = linkedMapOf(ImportLoss.LinksNotKept to 1, ImportLoss.Footnotes to 2)
        val frenchWords: (ImportLoss) -> String = { loss ->
            when (loss) {
                ImportLoss.Footnotes -> "notes de bas de page"
                ImportLoss.LinksNotKept -> "liens"
                else -> loss.name
            }
        }
        assertEquals(
            "Non repris du fichier d'origine : notes de bas de page (2), liens.",
            importLostLine(
                losses = losses,
                words = frenchWords,
                line = { "Non repris du fichier d'origine : $it." },
            )
        )
        assertEquals(
            "Not kept from the original file: footnotes (2), links.",
            importLostLine(
                losses = losses,
                words = ::englishWords,
                line = { "Not kept from the original file: $it." },
            )
        )
    }
}
