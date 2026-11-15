# Brief: « Importer » makes a note from a file in another format, part 2: the docx, odt and rtf readers (row I of docs/BACKLOG.md)

Write and edit files with your file tools only. The only shell commands you may run are ./gradlew (always with `--offline`), grep, ls, cat, find, head, tail, wc, diff, mkdir, echo, pwd, sort, cd (one at a time, no pipes): anything else ends your run.

Context: part 1 (already in the repository, committed; read its brief `tools/gemini/briefs/import-formats-1.md` and ALL of its code in `composeApp/src/commonMain/kotlin/com/melanoxy/noteelus/data/importing/`) wrote the model (`ImportModel.kt`), the writer (the model to the note's text, the shown-text guard), the plain text and html readers, the XML reader, the entry `readImportedFile`. This part adds the three readers that complete tonight's lot: `.docx`, `.odt`, `.rtf`. They target the SAME model and the SAME writer: do not change the model's shape; you may add to it (a field, a helper) and fix a bug in part 1 when a test of this part shows one (say so in Decisions). Everything is read ON THE DEVICE, pure Kotlin in `commonMain`, no new dependency, no Gradle file edited, nothing fetched.

## Where, and what you may touch
Package `com.melanoxy.noteelus.data.importing`; new files `ImportDocx.kt`, `ImportOdt.kt`, `ImportRtf.kt` (and `ImportHeadings.kt` or similar for what the three share) in `composeApp/src/commonMain/kotlin/com/melanoxy/noteelus/data/importing/`; tests in `composeApp/src/desktopTest/kotlin/com/melanoxy/noteelus/data/importing/`. You may edit the part-1 files of this package as needed. Do not touch anything else (not `ui/`, `notee/`, `ZipReader.kt`, the strings, the Gradle files, `docs/`, `tools/`, `composeApp/src/desktopTest/resources/`: the fixtures are made, read them).

## The fixtures (in `composeApp/src/desktopTest/resources/import/`, read them all)
1. REAL files made by Apple's converter (`textutil`, the writer TextEdit uses): `rapport`, `courses`, `lettre`, `memo` each as `.docx`, `.odt`, `.rtf` (binary zips cannot be read by you directly: read the extracted XML of the docx and odt in `tools/gemini/ref-import/*.docx.document.xml.txt` and `*.odt.content.xml.txt`; the `.rtf` files are text, read them). What this converter writes is poor and the readers must still read it:
   - docx: no `styles.xml`, no `numbering.xml`, no `w:tbl` (a table is flattened into paragraphs with `w:jc`), no `w:hyperlink` (a link is a blue, underlined run), no highlight, no picture, headings are only bold with a larger `w:sz` (`w:sz` is in half-points: 48 = 24 pt over a body of 24 = 12 pt), lists are literal text `\t•\t` or `\t1\t` after `w:ind w:left="720" w:first-line="-720"`, code is a font (`Courier`, `Menlo`) in `w:rFonts`.
   - odt: automatic styles `P1`, `T1` (`fo:font-weight`, `style:text-underline-style`, `fo:background-color`, `fo:color`…) that the paragraphs and spans name; real `text:list` / `text:list-item` nesting with `text:list-style` bullets and numbers; real `table:table`; real `text:a`; headings are NOT `text:h`, only a paragraph with a bold span and a big font size (`P1` 24 pt).
   - rtf: real `\ls1\ilvl0` lists with `{\listtext…}`, `\trowd … \cell \row` tables, `{\field{\*\fldinst{HYPERLINK "…"}}{\fldrslt …}}` links, `\cb` highlight, `\cf` colours, `\fs48\b` headings, `\f3\fmodern Courier` code.
   - `import/oracle/<name>.<ext>.txt`: the words each file holds, as `textutil -convert txt` reads them: an independent oracle.
2. HAND-MADE Word-shaped parts, as text files, in `import/made/docx/` (a whole docx unzipped: `[Content_Types].xml`, `_rels/.rels`, `word/document.xml`, `styles.xml`, `numbering.xml`, `footnotes.xml`, `comments.xml`, `header1.xml`, `footer1.xml`, `_rels/document.xml.rels`, `docProps/core.xml`, `word/media/image1.png`), in `import/made/odt/` (`mimetype`, `content.xml`, `styles.xml`, `meta.xml`, `META-INF/manifest.xml`, `Pictures/plan.png`) and the single file `import/made/word-made.rtf`. READ THEM WHOLE before writing a reader: they hold every case below. A test helper zips a folder with the JDK's `ZipOutputStream` (deflated; for the odt `mimetype` first and stored) and reads the resource folder as files (`javaClass.getResource("/import/made/docx")`, a `File` walk).

## What each reader reads
Common rules, shared helpers in one file: `isMonospaceFamily(name)` (part 1 has it for html: reuse it), `mapColour(rgb)` (part 1), the picture builder (part 1), and `headingLevelBySize(…)`:
- HEADING BY SIZE (all three formats): a short paragraph (at most 200 characters, one line, not in a table, not a list item) whose text is ALL bold and whose font size is above the body's is a heading. Body size = the size that covers the most characters of the document outside headings and code (the default size of the styles when no run says one, 11 pt). Level from ratio r = size / body: r >= 1.8 gives 1, r >= 1.4 gives 2, r >= 1.15 gives 3, anything above gives 4. A heading style (below) always wins over the size.
- LIST BY LITERAL MARKER (docx and rtf, when there is no real list property): a paragraph whose text starts with an optional tab, then `•`, `◦`, `▪`, `▫`, `‣`, `·`, `–`, `-` or `*`, or 1 to 3 digits optionally followed by `.` or `)`, then a tab, and whose left indent is at least 360 twips, is a list item: bullet when the marker is not a number, numbered (starting at that number) when it is; the marker and its tabs are removed; the level is the left indent divided by 720, minus 1, at least 0 (cap 7). Consecutive such items form ONE list.
- A page break ends the paragraph (the text after starts a new one) and counts `PageLayout`. A section break that sets more than one column counts `PageLayout`.
- `FontsAndSizes` is counted ONCE per document, when some text that is not a heading or code has a font family other than the body's or a size other than the body's. Hidden text (docx `w:vanish`, rtf `\v`, odt `text:display none`) is dropped without a count.
- Text colours go through `mapColour` (neutral: nothing; red, green, blue: the mark; any other: `Colours` counted once per run); highlight is any non-white background; inside a link, colour and underline are not written (the writer does it).
- A paragraph with no text, no picture, and a top or bottom border is a `Rule`.
- Italic that covers a whole `Quote` paragraph, and bold that covers a whole heading, are dropped (the writer already drops bold in headings; add the quote rule to the writer: if every text piece of a quote paragraph is italic, write none).
- A quote is a paragraph whose style is `Quote`, `IntenseQuote`, `Quotation`, `Quotations`, `BlockText` (compare without spaces, `_20_` and case), or (docx, rtf) whose left AND right indents are both at least 400 twips and differ by at most 200 (Apple's blockquote). A code block is a paragraph whose style is `Code`, `SourceCode`, `HTMLPreformatted`, `Preformatted_20_Text` or `Preformatted` or whose every visible run is monospace; consecutive code paragraphs are ONE code block (the model's `Code`). Monospace runs inside other text are code spans.

### `ImportDocx.kt`: `readDocx(archive: ZipArchive, room: Long): ImportedDocument`
- Main part: the `officeDocument` relationship of `_rels/.rels`, else `word/document.xml`. The package is a docx when `[Content_Types].xml` names `wordprocessingml.document`, `wordprocessingml.template` or `macroEnabled.main`. A package that is `spreadsheetml` or `presentationml` is not read (`ImportRefused(Unreadable)`).
- Parts read: document, `styles.xml`, `numbering.xml`, the relationships of the document, `docProps/core.xml` (`dc:title` is the document's title when it has text), the header and footer parts (to know whether they hold text), pictures as they are referenced. SIZE RULE (as K6's rule for a zip): refuse with `TooBig` when `file bytes + 8 x (the sizes of the XML parts it will read) + 3 x (the sizes of the pictures it will take) > room / 2`, judged from the zip's own declared sizes before anything is inflated; an XML part above 32 MiB, more than 300 pictures (the rest are counted `CutShort`), a node budget `min(3 000 000, room / 256)` passed to the XML reader (`ImportTooBig` becomes `TooBig`). A part or a picture that does not inflate or fails its CRC is skipped (a picture: `PicturesNotKept`), the document goes on.
- Styles: resolve `basedOn` chains (depth at most 16, cycles cut), `docDefaults`; direct properties beat the character style (`rStyle`) which beats the paragraph style's run properties; `w:b`, `w:i`, `w:strike`, `w:u` are on unless `w:val` is `0`, `false`, `off` (and `w:u w:val="none"` is off); `w:highlight` (not `none`) and `w:shd w:fill` (not `auto`/`FFFFFF`) on a run are highlight; `w:color`; `w:sz`; `w:rFonts w:ascii`; `w:vertAlign` is ignored.
- Headings: style id or name `Heading N` (id `Heading1`, name `heading 1`, any case, 1..9, level min(N, 6)); `Title` is level 1, `Subtitle` level 2; a style or paragraph `w:outlineLvl` 0..5 (level + 1); else the heading by size above.
- Lists: `w:numPr` (direct or from the style; `numId` 0 means none) with `ilvl`, through `numbering.xml` (`w:num` to `w:abstractNum`, `w:lvl` of that `ilvl`, `w:lvlOverride/w:startOverride`): `numFmt` `bullet` or `none`: bullet; any other format: numbered, the first number of a run is that level's `w:start`; consecutive paragraphs of the same `numId` are one list, another `numId` a new list. A list paragraph that starts with a `w14:checkbox` content control or one of `☐ ☑ ☒` is a Check item (checked: `w14:checked w14:val` 1 or true, or `☑ ☒`), the control's glyph and the space after it removed. Otherwise the literal-marker rule above.
- Inside paragraphs: `w:r` and its `w:t`, `w:tab` (a space), `w:br` (a line break; `w:type="page"` or `column` ends the paragraph and counts `PageLayout`), `w:cr`, `w:noBreakHyphen` (`-`), `w:softHyphen` (nothing), `w:sym` (its `w:char` as a code point when it is a plain Unicode one); `w:hyperlink r:id` (the relationship's `Target` when `TargetMode` is `External`) and `w:hyperlink w:anchor` (plain text, no count); the field forms `w:fldChar begin/separate/end` with `w:instrText ` HYPERLINK "url" `: the runs between `separate` and `end` are the link's label; `w:fldSimple w:instr`; any other field keeps its result text; `w:ins` and `w:moveTo`: kept, counted `TrackedChanges`; `w:del` and `w:moveFrom`: dropped, counted; `w:sdt`: its `w:sdtContent` is read as if it were not there; `w:smartTag`, `w:customXml`, `w:bookmarkStart`, `w:proofErr`, `w:lastRenderedPageBreak`, `*PrChange` elements: ignored (read the current properties only); `w:footnoteReference`, `w:endnoteReference`: counted `Footnotes`, the note's text is never read; `w:commentReference`: counted `Comments`; `w:commentRangeStart/End`: nothing (the commented words stay); `w:txbxContent`: dropped, counted `TextBoxes`; `m:oMath`, `m:oMathPara`: dropped, counted `Formulas` (once per `oMathPara` or standalone `oMath`).
- `mc:AlternateContent`: read the first `mc:Choice` ONLY, ignore `mc:Fallback` (or read the Fallback when there is no Choice): the same picture or text box is never counted twice.
- Pictures: `a:blip r:embed` (the relationship's target resolved against `word/`, `..` and a leading `/` handled; `r:link` (external) is `PicturesNotKept`), alt text from `wp:docPr descr`, else its `title`, else empty; `v:imagedata r:id` (alt from `o:title`); the file's bytes through the picture builder (a format the app does not show is `PicturesNotKept`). A `w:drawing` that is neither a picture nor a text box (a chart, a diagram, a shape) and a `w:object` (OLE) are counted `Drawings`; `v:rect o:hr="t"` is a `Rule`.
- Tables `w:tbl`: rows `w:tr`, cells `w:tc`; `w:gridSpan` n: n-1 empty cells after it, counted `MergedCells` once per merge; `w:vMerge` (a continuation cell): an empty cell, counted; the cell's paragraphs joined with a space; a `w:tbl` inside a cell is flattened to its text and counted `NestedTables`; the first row is the header (whatever `w:tblHeader` says); the alignment of a column is the `w:jc` (`center`, `right`/`end`; others none) that most non-empty body cells share (the header's when there is no body row).
- Headers and footers: each referenced header or footer part (`w:headerReference`, `w:footerReference` in a `w:sectPr`, every type) that holds any `w:t` text counts `HeadersAndFooters` once; their text is never in the note.
- Section `w:cols w:num > 1` and `w:pageBreakBefore` count `PageLayout`.

### `ImportOdt.kt`: `readOdt(archive: ZipArchive, room: Long): ImportedDocument`
- It is an odt when the entry `mimetype` reads `application/vnd.oasis.opendocument.text` (or `…text-template`) and `content.xml` is there; `…spreadsheet` or `…presentation` is `Unreadable`. Same size rule and limits as the docx (parts: `content.xml`, `styles.xml`, `meta.xml`).
- Title: `meta.xml` `dc:title`, else the first heading.
- Styles from `content.xml` automatic styles and `styles.xml` named styles (`style:style` by `style:name`, `style:parent-style-name`, family `paragraph` or `text`; `style:display-name`; the chain depth at most 16): `fo:font-weight` (bold or 600 and over), `fo:font-style` (italic, oblique), `style:text-underline-style` (not `none`), `style:text-line-through-style` (not `none`), `fo:color`, `fo:background-color` (not `transparent`), `fo:font-size` (pt, in or cm), `style:font-name` resolved through `office:font-face-decls` (`svg:font-family`, `style:font-family-generic="modern"` is monospace) or `fo:font-family`, `fo:text-align` (`center`, `end`/`right`), `fo:margin-left`, `fo:margin-right`, `fo:border-bottom`/`border-top` (not `none`), `fo:break-before`/`break-after` `page` or `column` (counts `PageLayout`).
- Blocks: `text:h` (`text:outline-level`, cap 6), `text:p` with the style `Title` (level 1) or `Subtitle` (2) or whose style chain holds `Heading_20_N`; the heading by size; `text:list` with `text:list-item` and `text:list-header` (nesting depth is the level; a nested `text:list` has no `text:style-name` and inherits its parent's; the kind of a level from the list style: `text:list-level-style-bullet` and `-image`: bullet, `-number`: numbered with `text:start-value`; a list with no style: bullet; several `text:p` in one item are joined with line breaks); `table:table` with `table:table-header-rows`, `table:table-row`, `table:table-cell` (`table:number-columns-spanned` and `number-rows-spanned`: counted `MergedCells`; `table:covered-table-cell`: an empty cell; `table:number-columns-repeated` and `number-rows-repeated` are CAPPED: columns at the table's declared width (the sum of its `table:table-column` repeats, itself capped at 1 000), rows at 10 000: a value of 1 000 000 000 must cost nothing); the same alignment, header and flattening rules as the docx; `text:section`, `text:index-body`, `text:table-of-content` are read through; an empty paragraph whose style has a top or bottom border is a `Rule`; a paragraph with only a frame is its frame.
- Inline: `text:span`, `text:a` (`xlink:href`: `http` and `https` kept as links; `#x` plain text; others, `mailto:` included, are plain text counted `LinksNotKept`), `text:s` (`text:c` spaces, capped at 100), `text:tab`, `text:line-break`, `text:soft-page-break` (ignored), `text:note` (counted `Footnotes`, its body never read), `office:annotation` (counted `Comments`, never read), `text:tracked-changes` (not read, each `text:changed-region` counted `TrackedChanges`), `text:change`, `text:bookmark*`, `text:reference-mark*`, date, page-number and other fields keep their text.
- Frames `draw:frame`: with a `draw:image` whose `xlink:href` is an entry of the package (`Pictures/…`; relative path normalised; `office:binary-data` base64 also read): a picture, alt from `svg:title`, else `svg:desc`, else empty; an `http(s)` href: not fetched, the link `[alt or the address](address)` and `RemotePictures`; `draw:text-box`: dropped, counted `TextBoxes`; `draw:object` or `draw:object-ole` holding a `math:math` (or any object): counted `Formulas` for math, `Drawings` otherwise; the `draw:image` that sits beside an object is its preview, not a picture; `draw:g`, `draw:custom-shape`, `draw:plugin`: `Drawings`.
- Headers and footers: the `style:header`, `style:header-left`, `style:header-first`, `style:footer*` elements of the master pages in `styles.xml` that hold text: `HeadersAndFooters` once each.

### `ImportRtf.kt`: `readRtf(bytes: ByteArray, room: Long): ImportedDocument`
A single linear pass over the bytes with an explicit stack of group states (no recursion; groups deeper than 256 are read flat and counted `CutShort`); the input may be cut anywhere. Control words with their numeric parameter, `\'hh` bytes (Windows-1252; other `\ansicpg` pages are read as Windows-1252, which is a known limit: say it in Decisions), `\uN` with the `\ucN` fallback count (default 1) skipped after it, a negative `N` plus 65536, surrogate pairs recombined (`\u-10179?\u-8704?` is one emoji), `\~ \- \_`, `\emdash \endash \lquote \rquote \ldblquote \rdblquote \bullet \enspace \emspace \tab \line \par \page`, `\bin N` (skip N raw bytes; inside a picture they are its data), `\*` ignorable destinations are skipped whole except the ones named here.
- Header tables: `\fonttbl` (a font is monospace when its name is or when it is `\fmodern`), `\colortbl` (an empty first entry is "auto"), `\stylesheet` (`\sN` paragraph styles, their names: `heading 1`…, `Quote`…), `\info{\title …}` is the document's title, `\listtable` and `\listoverridetable` (a level `\levelnfc23` or `\levelnfc255` is a bullet, `\levelnfc0` decimal and the others numbered, `\levelstartat`), `\header`, `\footer`, `\headerl`… groups with text count `HeadersAndFooters` once each and are not read.
- Char state per group: `\b \i \ul \ulnone \ulw \strike \striked0 \cfN \highlightN \cbN` (a `\cb` that is the white of the table or 0 is no highlight) `\fN \fsN \plain \v`, `\super`/`\sub` ignored. Paragraph state: `\pard \qc \qr \ql \liN \riN \fiN \sN \lsN \ilvlN \intbl \itapN \brdrb \brdrt`.
- Lists: `\lsN` with `\ilvlN` through the list tables; `{\listtext …}` and `{\pntext …}` groups are the visible marker and are not text; else the literal-marker rule.
- Fields: `{\field{\*\fldinst HYPERLINK "url"}{\fldrslt …}}` is a link over the result (also `\fldinst` with the quotes and switches); any other field keeps its result.
- Tables: `\trowd` starts the row definition (`\cellxN` counts the cells), each `\cell` ends a cell, `\row` ends the row; `\clmgf` / `\clmrg` / `\clvmgf` / `\clvmrg` merge (counted `MergedCells`); `\itap2` and deeper cells are flattened and counted `NestedTables`; the first row is the header; alignment from `\qc \qr` of the paragraphs.
- Pictures: `\pict` with `\pngblip` or `\jpegblip`: its hex digits (whitespace anywhere, an odd digit ignored) are the file; `\emfblip \wmetafile \macpict \pichbitmap \dibitmap \wbitmap` and anything else: `PicturesNotKept`; of `{\*\shppict{\pict…}}{\nonshppict{\pict…}}` read the first only; alt text from `\*\picprop`/`shapeProperties` `wzDescription` when present, else empty.
- Notes: `\footnote` (counted `Footnotes`, text dropped) and `\chftn` is nothing; `{\*\annotation …}` counted `Comments`, text dropped; `{\*\atrfstart}`/`{\*\atrfend}` nothing; `\page` ends the paragraph and counts `PageLayout`; `\shp` text boxes (`\shptxt`) dropped and counted `TextBoxes`; `\objemb`, other `\shp` objects `Drawings`.

### The entry
Update `readImportedFile`: a zip is read with `ZipArchive.of(bytes)` (`ZipProblem` kinds `Unreadable` and `Unsafe` give `Unreadable`, `TooBig` gives `TooBig`): a docx (above) goes to `readDocx`, an odt to `readOdt`, any other zip is `Unreadable` (the wiring sends a real zip of notes to the existing zip import before it gets here); `{\rtf` goes to `readRtf`. `ImportRefusal.NotYet` goes away. A document with no text and no picture is `Empty`.

### OWED FROM PART 1 (found when the dispatcher read what part 1 gives for the real files: fix these FIRST, with tests)
The part 1 tests were weaker than its brief asked (they compare words and look for substrings, they do not pin the text). Four defects show in the real output:
1. A heading must not carry bold marks: `<h1><b>Release notes</b></h1>` gave `# **Release notes**`. Drop bold in every heading piece (the brief said so; the writer's heading path must do it), and drop bold that covers a whole table HEADER cell (the first row is bold by nature: `| **Poste** |` is wrong, `| Poste |` right; a bold word inside a cell, or a bold body cell, stays).
2. A link's own decoration: `[:u[carte de la ville]](https://example.com/lisbonne)` and `:blue[:u[info@example.org]]` come from a link's own underline and blue colour. Rule, in the writer: a run that has a link LOSES its underline and its colour marks before anything else, whether the link is then written or not (a link that is not kept leaves plain text).
3. The app's parser reads only `http://` and `https://` as links (`NoteeInline.isWebAddress`; the syntax doc's `mailto:` is not read). Parser wins: only http and https links are written. Any other destination (`mailto:`, `ftp:`, relative, `file:`, `tel:`) is text only, and it is counted `LinksNotKept`, NOT `StylesNotKept` (a `#anchor` is not counted). Fix the writer's counting and part 1's brief decision accordingly.
4. `readImportedFile` of an EMPTY or blank `.md` or `.txt` file is `ImportVerbatim` of its text, as today (an empty note: `ImportTest.anEmptyFileBecomesAnEmptyNote`), not `Empty`. `Empty` is for a document (html, docx, odt, rtf) with nothing in it.
Also keep what part 1 chose (and that I accept): a bare `https://…` in plain text is written `https\://…` so that it stays plain text (the shown text is the same, no link is invented).

The tests owed: in `ImportHtmlTest`, the EXACT note text (written by hand, from these lists; `embedOf = { "pic$it.png" }`) of the four real html files, and their title, pictures and `render(…).losses`:
- `lettre.textutil.html`: title null; losses `PicturesNotKept` 1; text: `Madame, Monsieur,` / empty line / `Je vous écris au sujet du stationnement de la rue des Lilas, où plusieurs véhicules gênent chaque matin le passage des bus scolaires. Les enfants, les parents et les conducteurs perdent un temps précieux.` / empty line / `Pourriez-vous étudier une solution ?` newline `Je reste disponible pour en discuter,` newline `cordialement.` / empty line / `**Camille Martin**` newline `12, rue des Lilas`.
- `memo.textutil.html`: title « Release notes », no loss; text: `# Release notes` / `## Highlights` / `This release adds ***faster sync*** and a new :u[import] option. Read the [full changelog](https://example.com/changes).` / `### Install` / the fence of three backticks, `./install.sh --fast`, `echo "done"`, the closing fence / ``Use the `--fast` flag.`` / `- Faster start` newline `- Fewer crashes` / `> Quote of the day.` newline `>` newline `> Second line of the quote.`; one empty line between blocks.
- `rapport.textutil.html`: title « Rapport de voyage »; losses `PicturesNotKept` 1; text: `# Rapport de voyage`, then the paragraph `Un séjour de trois jours à **Lisbonne**, *très ensoleillé*, avec une visite « guidée » du quartier de l’Alfama et un dîner :u[tardif] près du fleuve. Le prix a été ~~trop élevé~~ finalement raisonnable.`, `## Les étapes`, the list `- Arrivée à l’aéroport` / `  - Navette vers le centre` / `  - Dépôt des valises` / `- Visite du château` / `- Soirée fado`, then (empty line) `1. Réserver les billets` / `2. Prévoir **des chaussures** confortables` / `3. Garder la [carte de la ville](https://example.com/lisbonne)`, `### Le budget`, the table `| Poste | Montant | Note |` / `| --- | ---: | --- |` / `| Hôtel | 240 € | 3 nuits |` / `| Repas | 95 € | *sans l’apéritif* |` / `| Transports | 38 € | métro et tram |`, `> « On ne visite pas Lisbonne, on y flâne. »`, `:hl[Un passage surligné] puis :red[du texte rouge] et :blue[du texte bleu].`, `Ligne un` newline `Ligne deux après un saut de ligne.`, then the long paragraph as it is in the file.
- `courses.textutil.html`: title « Courses de la semaine »; losses `LinksNotKept` 1; text: `# Courses de la semaine`, `Penser à l’essentiel : 2\*3 = 6 et un tarif de 5 \$ le kilo, soit environ 10 \| 12 euros.`, `\# ceci n’est pas un titre, et :: pas une directive non plus.`, `## Marché`, the list `1. Fruits` / `  1. Pommes` / `  2. Poires` / `2. Légumes` / `3. Fromages`, (empty line) `- Pain complet` / `- Œufs frais`, the table `| Article | Qté | Prix |` / `| --- | :---: | ---: |` / `| Pâtes | 2 | 1,20 |` / `| Café **moulu** | 1 | 4,80 |`, then `Le tableau ci-dessus donne les prix de info@example.org et de https\://example.org/prix pour la semaine.`
Also pin in `ImportWriterTest`: a heading with bold, a bold header cell, a link with its own underline and colour (written link, no marks), a `mailto:` link (plain text, `LinksNotKept` 1), an empty `.md` and an empty `.txt` (verbatim, empty).
A test that waits forever is a defect: give each fuzz or time-bounded test a timeout (`@Test(timeout = …)` is not in kotlin.test: run the reader in a thread and `join` with a limit, or assert elapsed time and make the loop it guards impossible). The dispatcher found, and fixed in `ImportHtml.kt`, an infinite loop on an attribute scan that does not advance (`<a / b>`): keep that fix, add the cases to the fuzz test (a stray `/`, `=`, `<`, `"` and `'` in tags), and look for the same shape in every scanning loop of the xml and html readers (each loop must advance on every path).

### Two changes to the model's API (the wiring of part 3 needs them)
1. `text(embedOf: (index: Int) -> String)` becomes `text(embedOf: (index: Int) -> String?)`: `null` means the picture could not be stored (a locked container, a full disk): it is NOT written (no embed, nothing in its place) and counted `PicturesNotKept`.
2. The losses are known only once the text is written (the writer adds `StylesNotKept` and others), and `losses` today changes after `text` is called, which is fragile. Add `fun render(embedOf: (index: Int) -> String?): ImportedText` where `class ImportedText(val text: String, val losses: Map<ImportLoss, Int>)` holds the reader's losses plus the writer's, and keep `text(embedOf)` as `render(embedOf).text`. `losses` of the document stays as the reader's own, and the doc comment says so. The tests of part 1 and 2 use `render` when they check losses. The wiring will call `render` once.

## Tests first (see them fail, then pass)
1. `ImportDocxTest`, `ImportOdtTest`, `ImportRtfTest`: each reads its MADE fixture and asserts, with the text written BY HAND in the test from the fixture's XML (NOT computed by the code under test; `embedOf = { "pic$it.png" }`), the exact note text, the title, the picture (name, the bytes equal the file's), and the exact `losses` map. The expected results, which I derived by hand, are in the three lists below: use them as they are, and tell me in Decisions if one of them contradicts the fixture or the writer.
2. `ImportRealFilesTest`: for each of the 12 real files (`rapport`, `courses`, `lettre`, `memo` x docx, odt, rtf): reads without exception; THE ORACLE: the words of `oracle/<name>.<ext>.txt` (after removing a list marker at the start of a line, `^\t\S+\t`; words are maximal runs of letters, digits and apostrophes) equal, in order, the words of the SHOWN text of the imported note (through `parseNoteeBlocks` and `parseNoteeInline`, one shown text per block); and, with the hand-written exact text derived by you from the file's XML or RTF (not from the code's output), the exact note of `lettre.docx`, `lettre.odt`, `lettre.rtf` (same as html's: `Madame, Monsieur,` … `**Camille Martin**` / `12, rue des Lilas`, no picture, no loss in odt and rtf; docx the same) and of `memo.odt`, `memo.rtf`, `memo.docx`; plus facts: `rapport.odt` and `rapport.rtf` give a table of 4 rows of 3 cells with `---:` for Montant, a two-level bullet list, a numbered list of 3, the link `[carte de la ville](https://example.com/lisbonne)`, `:hl[Un passage surligné]`, `:red[…]`, `:blue[…]`, the headings `#`, `##`, `###`; `rapport.docx` gives the headings by size and the lists by literal marker (and no table: its cells are paragraphs; the words are still all there); `courses.*` keep the escaped line `Penser à l’essentiel : 2\*3 = 6 …`.
3. `ImportOfficeSafetyTest`: every prefix (at every length up to 4 000 bytes and every 997th beyond) of the made docx, the made odt and the made rtf, and of each real file: no exception, each under one second (measure and assert); 300 random byte flips of each; a docx zip bomb (an `word/document.xml` entry that inflates past its declared size, or declares 3 GiB), an odt whose `table:number-columns-repeated` is 1 000 000 000 and `number-rows-repeated` too, 100 000 nested `w:tbl`, `text:list`, `text:span`; an rtf of 100 000 `{`; a document whose parts are too big for `room` (a small `room`) is `TooBig`; a zip with `..` in a name is `Unreadable`; a zip that is a docx-like but of `spreadsheetml` is `Unreadable`; `readImportedFile` of the made docx, odt, rtf, and of the real files, under their wrong extensions gives the same result (read by what it IS).
4. Anything else you find that needs a test.

Run `./gradlew --offline :composeApp:desktopTest --tests "com.melanoxy.noteelus.data.importing.*"` at the end (and a single class at a time while you build). Everything of part 1 must stay green.

## EXPECTED RESULTS (derived by hand from the fixtures)

### `made/docx` (title « Réunion de novembre »; the pictures list holds one picture, `image1.png`'s bytes, name `image1.png`)
Losses: `Colours` 1, `MergedCells` 1, `Footnotes` 1, `Comments` 1, `TrackedChanges` 2, `TextBoxes` 1, `Formulas` 1, `PageLayout` 1, `HeadersAndFooters` 2. Nothing else (no `FontsAndSizes`, no `Drawings`).
```
# Compte rendu de réunion

# Ordre du jour

Bonjour **à tous** et *bienvenue*, pas gras, :u[souligné], ~~barré~~, :hl[surligné], :red[rouge] et :green[vert] puis orange.

Voir [le site](https://example.com/site) ou [ce champ](https://example.com/champ), et l’ordre du jour.

- Point un
  - Détail du point un
- Point deux

3. Première étape
4. Deuxième étape

- [x] Envoyer le compte rendu
- [ ] Réserver la salle

## Budget

| Poste | Montant | État |
| --- | ---: | :---: |
| Salle \| traiteur | \=120 | payé en deux fois |
| Deux colonnes |  | à voir |

Un plan, deux fois dans le fichier mais une seule dans le texte :

![Plan de la salle](pic0.png)

Une note de bas de page, un commentaire sur ces mots et des modifications : texte ajouté.

> « Une citation de la réunion. »

```
npm install
npm run build
```

Du code en ligne : `x = 1`.

---

Avant la boîte, après la boîte.

Fin de page

Début de la page suivante
après un saut de ligne et une tabulation.
```

### `made/odt` (title « Réunion de novembre »; one picture `plan.png`)
Losses: `Colours` 1, `MergedCells` 1, `LinksNotKept` 1, `Footnotes` 1, `Comments` 1, `TrackedChanges` 1, `TextBoxes` 1, `Formulas` 1, `HeadersAndFooters` 2.
```
# Compte rendu de réunion

# Ordre du jour

Bonjour **à tous** et *bienvenue*, :u[souligné], ~~barré~~, :hl[surligné], :blue[bleu] puis violet. Deux espaces, une tabulation
et un saut de ligne.

Voir [le site](https://example.com/site), l’ordre du jour ou info@example.org.

- Point un
  - Détail du point un
- Point deux

1. Première étape
2. Deuxième étape

## Budget

| Poste | Montant | Note |
| --- | ---: | --- |
| Salle \| traiteur | \=120 | payé en deux fois |
| Deux colonnes |  | à voir |
| Vide ensuite |  |  |

Un plan :

![Plan de la salle](pic0.png)

Une note, un commentaire et une modification.

> « Une citation de la réunion. »

```
npm install
npm run build
```

Du code en ligne : `x = 1`.

---

Avant la boîte, après la boîte.

Un paragraphe dans une section.

Fin de page
```

### `made/word-made.rtf` (title « Réunion de novembre »; one picture of the PNG's bytes, name ending `.png`)
Losses: `Colours` 1, `Footnotes` 1, `Comments` 1, `HeadersAndFooters` 2, `PageLayout` 1.
```
# Ordre du jour

Bonjour **à tous** et *bienvenue*, :u[souligné], ~~barré~~, :hl[surligné], :red[rouge] et :green[vert] puis orange. Accents : café, € et l’apostrophe, 😀 emoji, — et ‘guillemets’.

Voir [le site](https://example.com/rtf), et une ligne
cassée, une tabulation.

- Point un
  - Détail du point un
- Point deux

1. Première étape
2. Deuxième étape

## Budget

| Poste | Montant | État |
| --- | ---: | :---: |
| Salle \| traiteur | \=120 | payé |

Un plan :

![](pic0.png)

Une note et un commentaire sur ces mots.

> « Une citation de la réunion. »

```
npm install
npm run build
```

Du code en ligne : `x = 1`.

---

Fin de page

Début de la page suivante

Un faux format : et la suite.
```

## Decisions to report
Every choice the brief left open, each place where an expected text above was wrong or impossible, every limit of a reader (RTF code pages), and the counts of the tests.
