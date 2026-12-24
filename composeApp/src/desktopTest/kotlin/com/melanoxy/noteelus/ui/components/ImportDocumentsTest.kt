package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.data.importing.ImportLoss
import com.melanoxy.noteelus.data.importing.ImportRefusal
import com.melanoxy.noteelus.data.importing.ImportRefused
import com.melanoxy.noteelus.data.importing.ImportedNote
import com.melanoxy.noteelus.feature.explorer.importLostLine
import com.melanoxy.noteelus.feature.explorer.zipBytesAtMost
import com.melanoxy.noteelus.testing.core.PdfBuilder
import com.melanoxy.noteelus.testing.core.TestZipEntry
import com.melanoxy.noteelus.testing.core.buildSinglePagePdf
import com.melanoxy.noteelus.testing.core.deflateZlib
import com.melanoxy.noteelus.testing.core.readFixtureResource
import com.melanoxy.noteelus.data.importing.readImportedFile
import com.melanoxy.noteelus.testing.core.zipFromEntries
import com.melanoxy.noteelus.testing.core.zipResourceFolder
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.platform.PdfPage
import com.melanoxy.noteelus.core.platform.noteTitleFor
import com.melanoxy.noteelus.core.platform.pdfOf
import com.melanoxy.noteelus.data.notes.vault.Encryption
import com.melanoxy.noteelus.core.common.isAStoredName
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.rules.TemporaryFolder
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ImportDocumentsTest {

    private val app = EditorTestApp(autosaveDebounceMillis = 60_000, withVault = true)
    private val pickedDir = TemporaryFolder().apply { create() }
    private val realLocale = Locale.getDefault()
    private val uncaught = CopyOnWriteArrayList<Throwable>()
    private var previousUncaught: Thread.UncaughtExceptionHandler? = null

    @BeforeTest
    fun setup() {
        Locale.setDefault(Locale.FRANCE)
        previousUncaught = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, error -> uncaught += error }
    }

    @AfterTest
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(previousUncaught)
        app.close()
        pickedDir.delete()
        Locale.setDefault(realLocale)
    }

    private fun file(name: String, bytes: ByteArray): PlatformFile =
        PlatformFile(File(pickedDir.root, name).apply {
            parentFile?.mkdirs()
            writeBytes(bytes)
        })

    private fun file(name: String, text: String): PlatformFile = file(name, text.encodeToByteArray())

    private fun pick(vararg picked: PlatformFile) {
        app.filePicker.answer = { picked.toList() }
    }

    private fun clickImport() = app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.ImportNote) }

    private suspend fun snackbars() = app.noteeManager.snackbars.map { it.toTextString() }

    private suspend fun waitForSnackbar(text: String) {
        app.waitUntil("snackbar « $text », got ${snackbars()}") { snackbars().contains(text) }
    }

    private suspend fun openEmptyFolder(): FolderEntity {
        val (folder, _) = app.folder("Dossier")
        app.ui { app.clickFolder(folder) }
        app.waitUntil("the folder is open") { app.selectedFolderId == folder.id }
        return folder
    }

    private suspend fun notesOf(folder: FolderEntity): List<Pair<String, String>> =
        app.noteRepository.getNotesAssociatedWithAFolderFlow(folder.id).first().map { it.title to it.content }

    private suspend fun noteTitled(title: String) = app.liveNotes().single { it.title == title }

    private fun storedFiles(testApp: EditorTestApp = app): Map<String, ByteArray> =
        testApp.fileStorageManager.files
            .filterKeys { isAStoredName(it.substringAfterLast('/')) }
            .mapKeys { it.key.substringAfterLast('/') }

    private fun frenchLossWord(loss: ImportLoss): String = when (loss) {
        ImportLoss.Footnotes -> "notes de bas de page"
        ImportLoss.Comments -> "commentaires"
        ImportLoss.TextBoxes -> "zones de texte"
        ImportLoss.TrackedChanges -> "modifications suivies"
        ImportLoss.HeadersAndFooters -> "en-têtes et pieds de page"
        ImportLoss.Formulas -> "formules"
        ImportLoss.RemotePictures -> "images gardées comme liens"
        ImportLoss.PicturesNotKept -> "images"
        ImportLoss.FontsAndSizes -> "polices et tailles"
        ImportLoss.PageLayout -> "mise en page"
        ImportLoss.MergedCells -> "cellules fusionnées"
        ImportLoss.StylesNotKept -> "certaines mises en forme"
        ImportLoss.Colours -> "couleurs autres que rouge, vert et bleu"
        ImportLoss.ActiveContent -> "scripts, formulaires et contenus intégrés"
        ImportLoss.Drawings -> "dessins et objets"
        ImportLoss.LinksNotKept -> "liens"
        ImportLoss.NestedTables -> "tableaux dans des tableaux"
        ImportLoss.PagesWithoutText -> "pages sans texte lisible"
        ImportLoss.TextNotRead -> "pages dont le texte n'a pas pu être lu"
        ImportLoss.Annotations -> "annotations et champs de formulaire"
        ImportLoss.TablesFlattened -> "tableaux, lus ligne par ligne"
        ImportLoss.CutShort -> "la fin du document, trop long"
    }

    private fun expectedFrenchLostLine(losses: Map<ImportLoss, Int>): String? =
        importLostLine(losses, ::frenchLossWord) { "Non repris du fichier d'origine : $it." }

    private fun twoSamePictureDocx(pngBytes: ByteArray): ByteArray {
        val typesXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Default Extension="png" ContentType="image/png"/>
              <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
            </Types>
        """.trimIndent().encodeToByteArray()
        val rootRels = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
            </Relationships>
        """.trimIndent().encodeToByteArray()
        val docRels = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/a.png"/>
              <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/b.png"/>
            </Relationships>
        """.trimIndent().encodeToByteArray()
        val documentXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
              xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
              xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
              xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
              <w:body>
                <w:p><w:r><w:drawing><wp:inline><wp:docPr id="1" name="Image1" descr="Premier"/><a:graphic><a:graphicData><pic:pic><pic:blipFill><a:blip r:embed="rId1"/></pic:blipFill></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>
                <w:p><w:r><w:drawing><wp:inline><wp:docPr id="2" name="Image2" descr="Second"/><a:graphic><a:graphicData><pic:pic><pic:blipFill><a:blip r:embed="rId2"/></pic:blipFill></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent().encodeToByteArray()
        return zipFromEntries(
            listOf(
                TestZipEntry("[Content_Types].xml", typesXml),
                TestZipEntry("_rels/.rels", rootRels),
                TestZipEntry("word/_rels/document.xml.rels", docRels),
                TestZipEntry("word/document.xml", documentXml),
                TestZipEntry("word/media/a.png", pngBytes),
                TestZipEntry("word/media/b.png", pngBytes),
            )
        )
    }

    @Test
    fun madeDocxImportsTitleTextPictureAndFrenchLossesLine() = runBlocking {
        val folder = openEmptyFolder()
        val docxBytes = zipResourceFolder("/import/made/docx")
        val pngBytes = readFixtureResource("/import/made/docx/word/media/image1.png")
        pick(file("reunion.docx", docxBytes))

        clickImport()

        waitForSnackbar("Notes importées : 1")
        val files = storedFiles()
        assertEquals(1, files.size)
        val (storedName, storedBytes) = files.entries.single()
        assertContentEquals(pngBytes, storedBytes)

        val expectedDoc = assertIs<ImportedNote>(readImportedFile(docxBytes, "reunion.docx")).document
        val expectedRendered = expectedDoc.render { index -> if (index == 0) storedName else null }
        val expectedLost = "Non repris du fichier d'origine : notes de bas de page, commentaires, zones de texte, modifications suivies (2), en-têtes et pieds de page (2), formules, mise en page, cellules fusionnées, couleurs autres que rouge, vert et bleu."
        val expectedContent = "${expectedRendered.text}\n\n*$expectedLost*"

        val notes = notesOf(folder)
        assertEquals(1, notes.size)
        assertEquals("Réunion de novembre", notes[0].first)
        assertEquals(expectedContent, notes[0].second)
        assertEquals(noteTitled("Réunion de novembre").id, app.openNoteId)
        app.waitForEditorText(expectedContent)
        assertEquals(emptyList(), uncaught.toList())
    }

    @Test
    fun madeOdtRtfAndRealFixturesBecomeNotesWithTitlesAndLossLines() = runBlocking {
        val folder = openEmptyFolder()
        val fixtures = listOf(
            "made-odt.odt" to zipResourceFolder("/import/made/odt", mimetypeFirstStored = true),
            "word-made.rtf" to readFixtureResource("/import/made/word-made.rtf"),
            "rapport.textutil.html" to readFixtureResource("/import/rapport.textutil.html"),
            "lettre.odt" to readFixtureResource("/import/lettre.odt"),
            "memo.docx" to readFixtureResource("/import/memo.docx"),
        )
        pick(*fixtures.map { (name, bytes) -> file(name, bytes) }.toTypedArray())

        clickImport()

        waitForSnackbar("Notes importées : 5")
        val imported = notesOf(folder)
        assertEquals(5, imported.size)
        val files = storedFiles()

        fixtures.forEachIndexed { idx, (name, bytes) ->
            val doc = assertIs<ImportedNote>(readImportedFile(bytes, name)).document
            val expectedTitle = doc.title ?: noteTitleFor(name, "Sans titre")
            assertEquals(expectedTitle, imported[idx].first, "title for $name")

            val embedNames = doc.pictures.map { pic ->
                files.entries.first { (_, stored) -> stored.contentEquals(pic.bytes) }.key
            }
            val rendered = doc.render { index -> embedNames[index] }
            val lost = expectedFrenchLostLine(rendered.losses)
            val expectedText = if (lost == null) rendered.text else "${rendered.text}\n\n*$lost*"
            assertEquals(expectedText, imported[idx].second, "text for $name")
        }
        assertEquals("Réunion de novembre", imported[0].first)
        assertEquals("Réunion de novembre", imported[1].first)
        assertEquals(emptyList(), uncaught.toList())
    }

    @Test
    fun samePictureAcrossPickedFilesOrRepeatedImportsStoresOneFile() = runBlocking {
        val folder = openEmptyFolder()
        val docxBytes = zipResourceFolder("/import/made/docx")
        pick(file("a.docx", docxBytes), file("b.docx", docxBytes))

        clickImport()
        waitForSnackbar("Notes importées : 2")
        assertEquals(1, storedFiles().size)

        pick(file("c.docx", docxBytes))
        clickImport()
        app.waitUntil("third note imported") { notesOf(folder).size == 3 }
        assertEquals(1, storedFiles().size)

        val storedName = storedFiles().keys.single()
        notesOf(folder).forEach { (_, content) ->
            assertTrue(content.contains("![Plan de la salle]($storedName)"), "missing embed in:\n$content")
        }
    }

    @Test
    fun twoPicturesWithSameBytesInOneDocxStoreOneFileAndTwoEmbeds() = runBlocking {
        val folder = openEmptyFolder()
        val pngBytes = readFixtureResource("/import/made/docx/word/media/image1.png")
        pick(file("deux-images.docx", twoSamePictureDocx(pngBytes)))

        clickImport()

        waitForSnackbar("Notes importées : 1")
        val files = storedFiles()
        assertEquals(1, files.size)
        val storedName = files.keys.single()
        assertContentEquals(pngBytes, files.values.single())
        val note = notesOf(folder).single()
        assertTrue(note.second.contains("![Premier]($storedName)"))
        assertTrue(note.second.contains("![Second]($storedName)"))
        assertFalse(note.second.contains("Non repris du fichier d'origine"))
    }

    @Test
    fun englishLocaleWritesEnglishLostLine() = runBlocking {
        Locale.setDefault(Locale.ENGLISH)
        try {
            val folder = openEmptyFolder()
            val docxBytes = zipResourceFolder("/import/made/docx")
            pick(file("meeting.docx", docxBytes))

            clickImport()

            waitForSnackbar("Notes imported: 1")
            val content = notesOf(folder).single().second
            assertTrue(
                content.endsWith(
                    "\n\n*Not kept from the original file: footnotes, comments, text boxes, tracked changes (2), headers and footers (2), formulas, page layout, merged cells, colours other than red, green and blue.*"
                ),
                "unexpected content:\n$content"
            )
        } finally {
            Locale.setDefault(Locale.FRANCE)
        }
    }

    @Test
    fun pdfOldWordAndUnreadableFilesShowRightMessagesAloneAndWithAGoodFile() = runBlocking {
        val folder = openEmptyFolder()
        val docxBytes = zipResourceFolder("/import/made/docx")
        val pngBytes = readFixtureResource("/import/made/docx/word/media/image1.png")
        val oleHeader = byteArrayOf(
            0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
            0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte(),
        ) + ByteArray(64)

        pick(
            file("brochure.pdf", "%PDF-1.4\n1 0 obj\n".encodeToByteArray()),
            file("ancien.doc", oleHeader),
            file("tronque.docx", docxBytes.copyOfRange(0, 80)),
            file("faux.docx", pngBytes),
            file("vide.rtf", ByteArray(0)),
        )
        clickImport()
        waitForSnackbar(
            "« ancien.doc » est un ancien fichier Word (.doc) : enregistrez-le en .docx, puis importez celui-ci. " +
                "Fichiers non importés : brochure.pdf, tronque.docx, faux.docx, vide.rtf"
        )
        assertEquals(emptyList(), notesOf(folder))
        assertEquals(emptyMap(), storedFiles())

        pick(
            file("brochure.pdf", "%PDF-1.4\n1 0 obj\n".encodeToByteArray()),
            file("ancien.doc", oleHeader),
            file("tronque.docx", docxBytes.copyOfRange(0, 80)),
            file("faux.docx", pngBytes),
            file("vide.rtf", ByteArray(0)),
            file("bonne.md", "note valide"),
        )
        clickImport()
        waitForSnackbar(
            "Notes importées : 1. " +
                "« ancien.doc » est un ancien fichier Word (.doc) : enregistrez-le en .docx, puis importez celui-ci. " +
                "Fichiers non importés : brochure.pdf, tronque.docx, faux.docx, vide.rtf"
        )
        assertEquals(listOf("bonne" to "note valide"), notesOf(folder))
    }

    @Test
    fun ownMarkdownAndPlainTextWithSpecialCharactersFollowVerbatimAndEscapedRules() = runBlocking {
        val folder = openEmptyFolder()
        val ownMd = "::notee{v=1}\n\n*italique* | tableau\n"
        val ownTxt = "::notee{v=1}\n\n**gras** | brut\n"
        val plainTxt = "prix * 2 | total"
        pick(
            file("propre.md", ownMd),
            file("exportee.txt", ownTxt),
            file("brute.txt", plainTxt),
        )

        clickImport()

        waitForSnackbar("Notes importées : 3")
        val notes = notesOf(folder)
        assertEquals("propre", notes[0].first)
        assertEquals(ownMd, notes[0].second)
        assertEquals("exportee", notes[1].first)
        assertEquals(ownTxt, notes[1].second)
        assertEquals("brute", notes[2].first)
        assertEquals("prix \\* 2 \\| total", notes[2].second)
        assertEquals(plainTxt, parseNoteeInline(notes[2].second).text)
    }

    @Test
    fun sizeBoundRefusesTooBigFile() = runBlocking {
        val over = file("trop-gros.docx", ByteArray(300_000))
        val within = file("limite.docx", ByteArray(299_999))
        assertEquals(null, zipBytesAtMost(over, 299_999))
        assertEquals(299_999, zipBytesAtMost(within, 299_999)?.size)

        val docxBytes = zipResourceFolder("/import/made/docx")
        val outcome = readImportedFile(docxBytes, "reunion.docx", room = docxBytes.size.toLong() * 3L - 1L)
        assertEquals(ImportRefusal.TooBig, assertIs<ImportRefused>(outcome).why)
    }

    @Test
    fun encryptedContainerSealsNoteAndPictureWithNoPlainCopy() = runBlocking {
        val vault = checkNotNull(app.vault)
        val containerId = app.noteRepository.createContainer("Coffre")
        val folderId = app.noteRepository.createFolder(FolderEntity(name = "Documents", containerId = containerId))
        assertIs<Encryption.Encrypted>(vault.encrypt(containerId, "mot de passe".toCharArray()))

        val branch = app.noteRepository.getNotesTreeFlow().first()
            .containers.single { it.container.id == containerId }
            .folders.single { it.folder.id == folderId }
        app.ui { app.clickFolder(branch.folder) }
        app.waitUntil("encrypted folder is open") { app.selectedFolderId == folderId }

        val docxBytes = zipResourceFolder("/import/made/docx")
        pick(file("coffre.docx", docxBytes))
        clickImport()
        waitForSnackbar("Notes importées : 1")

        assertEquals(emptyMap(), storedFiles())

        val stored = app.noteDao.getNotesAssociatedWithAFolderFlow(folderId).first().single()
        assertEquals("", app.databaseText(stored.id))
        val opened = app.noteRepository.withTheirTexts(listOf(stored)).single()
        assertEquals("Réunion de novembre", opened.title)

        val embedMatch = Regex("""!\[Plan de la salle]\(([^)]+)\)""").find(opened.content)
        val storedName = checkNotNull(embedMatch?.groupValues?.get(1))
        assertTrue(isAStoredName(storedName))

        val containerUuid = app.database.sealedDao().encryptedContainers().single().uuid
        val shownPath = checkNotNull(vault.shownPathOf(containerUuid, storedName))
        val expectedPng = readFixtureResource("/import/made/docx/word/media/image1.png")
        assertContentEquals(expectedPng, vault.openPicture(shownPath))

        assertTrue(vault.lock(containerId))
        assertEquals(emptyList(), app.noteRepository.getNotesTreeFlow().first().containers.single { it.container.id == containerId }.folders)
    }

    @Test
    fun folderDeletedDuringImportImportsNothing() = runBlocking {
        val folder = openEmptyFolder()
        val docxBytes = zipResourceFolder("/import/made/docx")
        val pickedFile = file("reunion.docx", docxBytes)
        app.filePicker.answer = {
            app.noteRepository.deleteFolder(folder.id)
            listOf(pickedFile)
        }

        clickImport()

        waitForSnackbar("Ce dossier a été supprimé, rien n'a été importé")
        assertEquals(emptyList(), app.liveNotes())
    }

    @Test
    fun documentTitleCollapsesWhitespaceAndCutsAt120WithoutSplittingSurrogatePair() = runBlocking {
        val folder = openEmptyFolder()
        val multiLineHtml = "<html><head><title>  Ligne  un\r\n   Ligne\tdeux  </title></head><body><p>corps</p></body></html>"
        val emoji = "\uD83D\uDE00"
        val cutBeforePair = "a".repeat(119) + emoji + "fin"
        val fitPairAt120 = "a".repeat(118) + emoji + "fin"
        val htmlCut = "<html><head><title>$cutBeforePair</title></head><body><p>x</p></body></html>"
        val htmlFit = "<html><head><title>$fitPairAt120</title></head><body><p>y</p></body></html>"
        val htmlBlankTitle = "<html><head><title>  \r\n\t </title></head><body><p>z</p></body></html>"

        pick(
            file("multi.html", multiLineHtml),
            file("cut.html", htmlCut),
            file("fit.html", htmlFit),
            file("secours.html", htmlBlankTitle),
        )

        clickImport()

        waitForSnackbar("Notes importées : 4")
        val titles = notesOf(folder).map { it.first }
        assertEquals("Ligne un Ligne deux", titles[0])
        assertEquals("a".repeat(119), titles[1])
        assertFalse(titles[1].last().isHighSurrogate())
        assertEquals("a".repeat(118) + emoji, titles[2])
        assertEquals(120, titles[2].length)
        assertEquals("secours", titles[3])
    }

    private fun testJpeg(width: Int = 120, height: Int = 80): ByteArray {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).apply {
            for (y in 0 until height) {
                for (x in 0 until width) {
                    setRGB(x, y, if ((x + y) % 2 == 0) 0x2266AA else 0xEEAA33)
                }
            }
        }
        return ByteArrayOutputStream().also { ImageIO.write(image, "jpg", it) }.toByteArray()
    }

    private fun encryptedPdfBytes(): ByteArray {
        val builder = PdfBuilder()
        val catalogId = builder.allocId()
        val pagesId = builder.allocId()
        val pageId = builder.allocId()
        builder.setObj(pageId, "<< /Type /Page /Parent $pagesId 0 R /MediaBox [0 0 595 842] >>")
        builder.setObj(pagesId, "<< /Type /Pages /Kids [$pageId 0 R] /Count 1 >>")
        builder.setObj(catalogId, "<< /Type /Catalog /Pages $pagesId 0 R >>")
        return builder.buildClassic(rootId = catalogId, encryptRaw = "<< /Filter /Standard /V 2 /R 3 >>")
    }

    private fun flateOnlyImagePdfBytes(): ByteArray = buildSinglePagePdf(
        contentStream = "q 100 0 0 100 50 500 cm /Im1 Do Q",
        extraResources = "/XObject << /Im1 7 0 R >>",
        streamObjects = listOf(
            Triple(
                7,
                mapOf(
                    "Type" to "/XObject",
                    "Subtype" to "/Image",
                    "Width" to "32",
                    "Height" to "32",
                    "ColorSpace" to "/DeviceRGB",
                    "BitsPerComponent" to "8",
                    "Filter" to "/FlateDecode",
                ),
                deflateZlib(ByteArray(32 * 32 * 3)),
            )
        ),
    )

    @Test
    fun quartzOneColumnPdfBecomesOpenedNoteWithHeadersAndFootersLostLine() = runBlocking {
        val folder = openEmptyFolder()
        pick(file("quartz-1col.pdf", readFixtureResource("/import/pdf/quartz-1col.pdf")))

        clickImport()

        waitForSnackbar("Notes importées : 1")
        val para1 = "Le jardin partagé a fêté sa troisième année. Les adhérents se retrouvent chaque samedi matin pour désherber, arroser et surtout échanger des graines. Cette année, la récolte de tomates a dépassé toutes les attentes, au point qu’il a fallu organiser une distribution aux voisins."
        val para2 = "Le budget reste modeste : l’essentiel des dépenses concerne l’eau, les outils et le petit matériel. La mairie a promis une subvention de 800 € pour l’installation d’un second récupérateur de pluie, ce qui réduirait la facture d’un tiers."
        val para3 = "Les projets pour l’hiver sont nombreux : construire un abri pour les outils, planter une haie d’arbustes à baies, et préparer le calendrier des semis de printemps avec les enfants de l’école voisine."
        val expectedContent = listOf(
            "# Rapport du jardin partagé",
            para1,
            "## Les finances",
            para2,
            "*Une note importante : tout écart doit être signalé avant la fin du mois.*",
            "## Les projets",
            para3,
            para1,
            "*Non repris du fichier d'origine : en-têtes et pieds de page (2).*",
        ).joinToString("\n\n")

        val notes = notesOf(folder)
        assertEquals(1, notes.size)
        assertEquals("Rapport du jardin partagé", notes[0].first)
        assertEquals(expectedContent, notes[0].second)
        assertEquals(noteTitled("Rapport du jardin partagé").id, app.openNoteId)
        app.waitForEditorText(expectedContent)
        assertEquals(emptyMap(), storedFiles())
        assertEquals(emptyList(), uncaught.toList())
    }

    @Test
    fun appEssaiPdfBecomesOpenedNoteWithoutLostLine() = runBlocking {
        val folder = openEmptyFolder()
        pick(file("app-essai.pdf", readFixtureResource("/import/pdf/app-essai.pdf")))

        clickImport()

        waitForSnackbar("Notes importées : 1")
        val expectedContent = listOf(
            "# Un été à Lisbonne",
            "Nous sommes arrivés le 12 mars par un après-midi très doux, avec *un seul sac* chacun. La ville montait en terrasses vers le château, et chaque rue semblait avoir sa propre odeur de café, de poisson grillé et de linge propre. Le tramway jaune grinçait dans les virages, plein de gens qui parlaient fort.",
            "Le lendemain, nous avons marché jusqu’au fleuve en suivant les ruelles de l’Alfama : des escaliers étroits, des balcons fleuris, des chats endormis sur les marches. Au bout, la lumière sur l’eau valait à elle seule le voyage.",
            "## À emporter",
            "- Des chaussures de marche confortables\n- Un chapeau, de la crème solaire\n- Un appareil photo (et sa batterie de rechange)",
            "## Le programme",
            "1. Matin : le quartier de Belém et ses pastéis\n2. Après-midi : le château Saint-Georges\n3. Soir : un fado à l’Alfama",
            "> « On ne voit bien qu’avec le cœur. »",
            "Voir aussi le site de la ville pour les horaires.",
        ).joinToString("\n\n")

        val note = notesOf(folder).single()
        assertEquals("Un été à Lisbonne", note.first)
        assertEquals(expectedContent, note.second)
        assertFalse(note.second.contains("Non repris du fichier d'origine"))
        assertEquals(noteTitled("Un été à Lisbonne").id, app.openNoteId)
        app.waitForEditorText(expectedContent)
        assertEquals(emptyList(), uncaught.toList())
    }

    @Test
    fun appMenuPdfBecomesNoteWithTablesFlattenedLostLine() = runBlocking {
        val folder = openEmptyFolder()
        pick(file("app-menu.pdf", readFixtureResource("/import/pdf/app-menu.pdf")))

        clickImport()

        waitForSnackbar("Notes importées : 1")
        val expectedContent = listOf(
            "# Menu de la semaine",
            "Du lundi 15 au dimanche 21 novembre. En vert, les soirs sans viande.",
            "Jour Midi Soir\nLundi Salade de lentilles Soupe de potiron\nMardi Restes de soupe Gratin de poireaux\nMercredi Cantine Poulet rôti, pommes de terre",
            "La raclette attendra : trop lourde pour un mardi.",
            "## Courses",
            "Lentilles vertes",
            "Potiron",
            "Poireaux (3)",
            "Lait de coco, pâte de curry",
            "*Non repris du fichier d'origine : tableaux, lus ligne par ligne.*",
        ).joinToString("\n\n")

        val note = notesOf(folder).single()
        assertEquals("Menu de la semaine", note.first)
        assertEquals(expectedContent, note.second)
        assertTrue(note.second.endsWith("\n\n*Non repris du fichier d'origine : tableaux, lus ligne par ligne.*"))
        assertEquals(emptyList(), uncaught.toList())
    }

    @Test
    fun quartzMixedPdfKeepsPictureLinkLostLineAndDeduplicatesRepeatedImport() = runBlocking {
        val folder = openEmptyFolder()
        val mixedBytes = readFixtureResource("/import/pdf/quartz-mixed.pdf")
        val expectedJpg = readFixtureResource("/import/pdf/mixed-image.jpg")
        pick(file("quartz-mixed.pdf", mixedBytes))

        clickImport()

        waitForSnackbar("Notes importées : 1")
        val files = storedFiles()
        assertEquals(1, files.size)
        val (storedName, storedBytes) = files.entries.single()
        assertTrue(isAStoredName(storedName))
        assertContentEquals(expectedJpg, storedBytes)

        val expectedContent = listOf(
            "# Le jardin en images",
            "Voici la photo du carré de salades, prise en mai, avant la première récolte. Le ciel était dégagé et la terre encore humide de la nuit.",
            "![]($storedName)",
            "[Après la photo, la suite du texte continue ici, sous l’image.](https://example.org/jardin)",
            "*Non repris du fichier d'origine : pages dont le texte n'a pas pu être lu.*",
        ).joinToString("\n\n")

        val firstNotes = notesOf(folder)
        assertEquals(1, firstNotes.size)
        assertEquals("Le jardin en images", firstNotes[0].first)
        assertEquals(expectedContent, firstNotes[0].second)

        pick(file("quartz-mixed-copie.pdf", mixedBytes))
        clickImport()
        app.waitUntil("second pdf note imported") { notesOf(folder).size == 2 }
        assertEquals(1, storedFiles().size)
        assertEquals(expectedContent, notesOf(folder)[1].second)
        assertEquals(emptyList(), uncaught.toList())
    }

    @Test
    fun twoPageImagePdfFromPdfOfDeduplicatesPictureAndUsesFileNameTitle() = runBlocking {
        val folder = openEmptyFolder()
        val jpeg = testJpeg(120, 80)
        val scanPdf = pdfOf(listOf(PdfPage(jpeg, 120, 80), PdfPage(jpeg, 120, 80)))
        pick(file("Carnet scanné.pdf", scanPdf))

        clickImport()

        waitForSnackbar("Notes importées : 1")
        val files = storedFiles()
        assertEquals(1, files.size)
        val (storedName, storedBytes) = files.entries.single()
        assertTrue(isAStoredName(storedName))
        assertContentEquals(jpeg, storedBytes)

        val expectedContent = "![]($storedName)\n\n![]($storedName)\n\n*Non repris du fichier d'origine : pages sans texte lisible (2).*"
        val note = notesOf(folder).single()
        assertEquals("Carnet scanné", note.first)
        assertEquals(expectedContent, note.second)
        assertEquals(emptyList(), uncaught.toList())
    }

    @Test
    fun encryptedAndFlateOnlyPdfsRefusedAloneAndWithAGoodFile() = runBlocking {
        val folder = openEmptyFolder()
        val encrypted = encryptedPdfBytes()
        val flateOnly = flateOnlyImagePdfBytes()

        pick(file("secret.pdf", encrypted))
        clickImport()
        waitForSnackbar(
            "« secret.pdf » est un PDF protégé (mot de passe ou restrictions) : " +
                "l'import des PDF protégés n'est pas encore possible, rien n'en a été importé"
        )
        assertEquals(emptyList(), notesOf(folder))

        pick(file("scan-flate.pdf", flateOnly))
        clickImport()
        waitForSnackbar(
            "« scan-flate.pdf » est un PDF dont l'application ne peut rien lire ni garder " +
                "(pages faites seulement d'images qu'elle ne sait pas garder, ou texte dans des polices qu'elle ne sait pas lire) : " +
                "rien n'en a été importé"
        )
        assertEquals(emptyList(), notesOf(folder))
        assertEquals(emptyMap(), storedFiles())

        pick(
            file("secret.pdf", encrypted),
            file("scan-flate.pdf", flateOnly),
            file("bonne.md", "note valide"),
        )
        clickImport()
        waitForSnackbar(
            "Notes importées : 1. " +
                "« secret.pdf » est un PDF protégé (mot de passe ou restrictions) : " +
                "l'import des PDF protégés n'est pas encore possible, rien n'en a été importé. " +
                "« scan-flate.pdf » est un PDF dont l'application ne peut rien lire ni garder " +
                "(pages faites seulement d'images qu'elle ne sait pas garder, ou texte dans des polices qu'elle ne sait pas lire) : " +
                "rien n'en a été importé"
        )
        assertEquals(listOf("bonne" to "note valide"), notesOf(folder))
    }

    @Test
    fun englishLocaleWritesEnglishPdfRefusalAndLostLines() = runBlocking {
        Locale.setDefault(Locale.ENGLISH)
        try {
            val folder = openEmptyFolder()
            pick(file("secret.pdf", encryptedPdfBytes()))
            clickImport()
            waitForSnackbar(
                "“secret.pdf” is a protected PDF (a password or restrictions): " +
                    "importing protected PDFs is not possible yet, nothing of it was imported"
            )

            pick(file("scan-flate.pdf", flateOnlyImagePdfBytes()))
            clickImport()
            waitForSnackbar(
                "“scan-flate.pdf” is a PDF with nothing the app can read or keep " +
                    "(pages that are only pictures it cannot keep, or text in fonts it cannot read): " +
                    "nothing of it was imported"
            )

            pick(file("quartz-mixed.pdf", readFixtureResource("/import/pdf/quartz-mixed.pdf")))
            clickImport()
            waitForSnackbar("Notes imported: 1")
            val content = notesOf(folder).single().second
            assertTrue(
                content.endsWith("\n\n*Not kept from the original file: pages with text that could not be read.*"),
                "unexpected content:\n$content"
            )
        } finally {
            Locale.setDefault(Locale.FRANCE)
        }
    }

    @Test
    fun encryptedContainerSealsPdfNoteAndPictureWithNoPlainCopy() = runBlocking {
        val vault = checkNotNull(app.vault)
        val containerId = app.noteRepository.createContainer("Coffre PDF")
        val folderId = app.noteRepository.createFolder(FolderEntity(name = "Documents", containerId = containerId))
        assertIs<Encryption.Encrypted>(vault.encrypt(containerId, "mot de passe".toCharArray()))

        val branch = app.noteRepository.getNotesTreeFlow().first()
            .containers.single { it.container.id == containerId }
            .folders.single { it.folder.id == folderId }
        app.ui { app.clickFolder(branch.folder) }
        app.waitUntil("encrypted folder is open") { app.selectedFolderId == folderId }

        pick(file("jardin.pdf", readFixtureResource("/import/pdf/quartz-mixed.pdf")))
        clickImport()
        waitForSnackbar("Notes importées : 1")

        assertEquals(emptyMap(), storedFiles())

        val stored = app.noteDao.getNotesAssociatedWithAFolderFlow(folderId).first().single()
        assertEquals("", app.databaseText(stored.id))
        val opened = app.noteRepository.withTheirTexts(listOf(stored)).single()
        assertEquals("Le jardin en images", opened.title)

        val embedMatch = Regex("""!\[]\(([^)]+)\)""").find(opened.content)
        val storedName = checkNotNull(embedMatch?.groupValues?.get(1))
        assertTrue(isAStoredName(storedName))

        val containerUuid = app.database.sealedDao().encryptedContainers().single().uuid
        val shownPath = checkNotNull(vault.shownPathOf(containerUuid, storedName))
        val expectedJpg = readFixtureResource("/import/pdf/mixed-image.jpg")
        assertContentEquals(expectedJpg, vault.openPicture(shownPath))

        assertTrue(vault.lock(containerId))
        assertEquals(
            emptyList(),
            app.noteRepository.getNotesTreeFlow().first().containers.single { it.container.id == containerId }.folders
        )
    }
}
