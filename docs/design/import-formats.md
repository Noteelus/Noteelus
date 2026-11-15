# « Importer » makes a note from a file in another format (row I of the backlog)

The owner, 14 November: « une possibilité pour l'app d'importer des fichiers dans un autre format (créer une note à partir d'un docx, pdf, txt etc...) ». His answers the same day: every format of the list (txt, md, docx, rtf, odt, html, pdf), and the original file is NOT kept attached to the note: the note holds what was read from it, its pictures included.

Built in the night of 14 to 15 November, branch `worktree-agent-a2574a6cf632760bb` (not merged): **txt, md, html, docx, odt, rtf**. **PDF is not in this lot**: a `.pdf` picked in « Importer » says that it comes later and makes no note.

Everything marked **to confirm with the owner** is a decision taken for him while he slept, on the rules of the night (nothing existing must survive, keep it simple, nothing leaves the device, no new dependency).

## How it works

- **Where.** `data/importing/` (commonMain, pure Kotlin, no new dependency, no network). `readImportedFile(bytes, fileName, room)` looks at the bytes, not at the extension, and gives a note, a verbatim text, or a refusal. The wiring in `ui/components/ImportedDocuments.kt` and `SharedComponentViewModel.importNotes` makes the note through the path « Importer » always used (`NoteRepository.importNotes(place, …)`: the open folder, or the container the open note is in; sealed like any new note in an encrypted container).
- **One model, one writer.** Each reader turns its format into the same small model (headings, paragraphs, lists, quotes, code, tables, rules, pictures, and inline pieces with their styles). One writer turns the model into the app's own syntax (`docs/notee1/notee-syntax-v1.md`). So a rule of escaping or of marks is written once and judged by the app's own parser: the writer re-reads each line it wrote with `parseNoteeInline` and compares the shown text and the shown styles with the document's; if they differ the line is written again plain and escaped (`some text styles` is then counted as not kept). The note shows the document's words, whatever they hold (`*`, `|`, `$`, `#`, `1.`, `::`…).
- **By what it is.** A zip with `word/document.xml` is a docx, one whose `mimetype` is the odt's is an odt (other zips: spreadsheets, presentations, zips of notes picked as something else: refused), `{\rtf` is an rtf, `<!doctype html` or `<html` (or an html extension on something that starts with `<`) is html, `%PDF-` is a PDF (message), the old Word `.doc` magic is an old Word file (message), pictures and archives are refused, and anything else is text. A text is read as UTF-8 (BOM or not), UTF-16 with a BOM, else Windows-1252; a file with NUL bytes or many control characters is not text.
- **Size.** As K6's rule for a zip: the file must be at most a third of the memory this device can give an import (`memoryForAnImport`), and for a docx or an odt the XML parts it will read (times 8, a tree costs more than its text) and its pictures (times 3) must fit in half of it, judged from the zip's own declared sizes before anything is inflated. An XML part above 32 MiB, more than 300 pictures, a node budget, a depth of 512 (html and rtf: 64 and 256) and a note above 16 MiB of text are limits; what goes beyond is counted « the end of the document, which was too long ». A broken, cut, hostile or huge file never crashes or hangs: it gives a message and no note (fuzzed: every prefix of the fixtures, random bytes, 100 000 nested elements).
- **Title.** The document's own title (docx `dc:title`, odt `dc:title`, html `<title>`, rtf `\title`) if it has one, else its first heading, else the file's name without its extension. One line, at most 120 characters.
- **Pictures.** Each picture inside the document (docx and odt media, an rtf `\pict`, an html `data:` image) becomes a file of the note through the app's existing way of attaching a file (`NoteFiles.batch(…).store`, same-bytes rule: the same picture twice is one file; sealed at once in an encrypted container). It is written where it was in the text as `![legend](stored name)`, on a line of its own, with its alt text as legend; pictures found inside a heading, an item, a quote or a table cell are written right after that block. Remote pictures of an html file are NOT fetched: the address is kept as a link and counted. Formats the app does not show (emf, wmf, tiff, bmp, svg…) are counted, not attached.
- **Never a silent loss.** What the reader meets and cannot keep is counted by kind, and the note ends with one quiet line in italics (empty line, then `*Non repris du fichier d'origine : notes de bas de page (2), commentaires.*` in French, `*Not kept from the original file: …*` in English). Nothing lost, no line. The kinds: footnotes, comments, text boxes, tracked changes (insertions are kept, deletions dropped), headers and footers, formulas, pictures kept as links, pictures not kept, fonts and sizes, page layout, merged cells, some text styles, colours other than red, green and blue, scripts and embedded content, drawings and objects, links, tables inside tables, the end of a too long document.

## What each format keeps, and what it drops

| | Kept | Counted as not kept |
|---|---|---|
| **txt** | the words, paragraphs (blank lines) and their lines, escaped so that they show as typed (no list, title or style is guessed) | nothing |
| **md** | everything, verbatim, as before (Markdown is the app's language); a UTF-16 or Windows-1252 file now reads | nothing |
| **html** | title, headings, paragraphs, line breaks, bold, italic, underline, strike, highlight (`mark`, CSS background), the three colours (CSS `color`), code (`code`, `pre`, monospace fonts), links, nested bullet, numbered and check lists, quotes, tables (header, alignment), rules, `data:` pictures, the CSS of the `<style>` block and of `style=""` (Apple's classes are read) | remote pictures (kept as links), pictures with a `file:` or relative address, scripts, frames, forms, video, svg, merged cells, tables in cells, other colours, links other than http(s) |
| **docx** | title (core properties), heading styles, headings by size (a short all-bold line bigger than the body: TextEdit's headings), lists (real numbering and the literal `•`+tab form), check boxes, tables (header, alignment, merged cells become empty cells), runs (bold, italic, underline, strike, highlight, three colours, monospace), code paragraphs, quotes, links (relationships and `HYPERLINK` fields), pictures with their alt text, rules, line breaks, accents and symbols | footnotes and endnotes, comments, text boxes, tracked deletions (insertions kept), headers and footers, equations, charts and shapes, page and column breaks, fonts and sizes, other colours |
| **odt** | the same, through the document's automatic styles, `text:h`, `text:list`, `table:table`, `text:a`, `draw:image` with `svg:title` as alt | the same list; `text:number-columns-repeated` is capped, a billion empty cells cost nothing |
| **rtf** | the same (Word's and Apple's): styles, `\ls` lists, `\trowd` tables, `HYPERLINK` fields, `\pict` PNG and JPEG, `\u` and `\'hh` characters, emoji pairs | the same list; code pages other than Windows-1252 are read as Windows-1252 |

Real documents of the Mac (TextEdit writes them) are poor: its docx has no styles, no table, no link, no highlight and no picture (a table is flattened to paragraphs, a link is a blue underlined run): the reader reads what is there and the words are all kept (checked against the words `textutil -convert txt` gives). Its odt and rtf are rich and read in full.

## Decisions (mine, for the night) — to confirm with the owner

1. `.md` is imported verbatim, as before; `.txt` is plain text, escaped, unless its first line is the app's version marker `::notee{v=…}` (an own note saved as .txt).
2. A txt has no lists or titles guessed: a line `- item` is shown as typed, not turned into a list.
3. Only `http` and `https` links are written as links: the app's parser reads only web addresses as links (`mailto:` and the others stay text, counted). A bare `https://…` in plain text is written `https\://…` so that no link is invented.
4. Headings of a docx, odt or rtf without heading styles (TextEdit's) are guessed by size and bold: a short, all-bold line bigger than the body is a heading; the ratio gives the level (1.8: 1; 1.4: 2; 1.15: 3; above: 4).
5. A table's first row is its header, always. Alignment of a column is what most of its body cells have.
6. A quote is a paragraph of a quote style, or (Apple's blockquote) indented on both sides; two quotes in a row are one. A whole-paragraph italic in a quote and a whole-line bold in a heading or a table header are not written (they are the block's own look).
7. Colours: neutral ones (black, white, greys) are the default text colour and are not counted; a colour within 40° of red, green or blue is that colour; any other (orange, purple…) is not written and counted.
8. Fonts and sizes are counted once per document, only when text that is not a heading or code uses a font or a size other than the body's; page layout only when a page or column break is met.
9. Tracked changes: the text as it stands now is read (insertions kept, deletions dropped) and both are counted.
10. A picture that cannot be stored (a locked container, a full disk) is not written and is counted; the note is still made.
11. PDF is offered in the dialog so that picking one says why nothing happens. The old `.doc` is refused with the advice to save it as `.docx`.

## Not in this lot

- **PDF** (the owner's order: last, and honest: a PDF has no structure; text in reading order and pictures, or the PDF attached to a note with its text under it).
- **The phone's « Ouvrir avec » and the share sheet**: Android has no share target today (the manifest has only MAIN/LAUNCHER); a file opened from another app needs an intent filter and a new entry path. Not built.
- **A file dropped on the explorer or the window**: the only drop the app takes is the attach drop of the editor and the pane (it attaches to the open note, it does not import). Not built.
- Several notes for one long document (one per chapter): not decided, one note per file.
- A choice of place in the dialog: the open folder, as today.
- A real Word or Pages file of the owner has not been through it: the fixtures are Apple's converters' (textutil), and hand-made Word-shaped parts (`import/made/`), because Pages' scripting hung on opening a file at night.

## Tests

`data/importing/*` (writer, property tests of plain text, styled runs and every block, text, xml, html, docx, odt, rtf, real files with the `textutil` oracle, fuzz and size), `ui/components/ImportDocumentsTest` (the whole path from the dialog to the note, the picture, the line of what was not kept, the refusals, a container), the self-test `import of a .docx file`, `ImportTest`. Fixtures: `composeApp/src/desktopTest/resources/import/` (`textutil` conversions of four HTML originals, their `oracle/*.txt`, and `made/` hand-written docx, odt and rtf).
