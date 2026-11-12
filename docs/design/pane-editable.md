# Lot 6: the rendered pane becomes editable

**Status: design, for the owner's approval. Nothing is built.** Written on 10 Nov 2026 against main at 68f5a6d.

The owner's words (5 Nov): write text in the pane, add a table column or row, fill and copy cells, and so on. Every rendered element is reviewed one by one.

## What does not change

- The editor (raw, coloured) and the pane (laid out) stay two views with two looks. The pane never shows `**`, `#` or `$budget` while you type. The one exception is a table cell, which shows its own text while it has the focus, as a spreadsheet does (question 1).
- Every write goes through `NoteEditorSession.edit`, so Annuler works. Pane keystrokes use `EditKind.FieldKeys`, so a burst of typing is one undo step. A menu action (add a row, delete a column) is a `Step`.
- Each write is the smallest in-place change (spec 3.5 and 4.17). The block is found again in the current text, and nothing is written unless its text is still what the parse saw. Only the changed range moves, and the editor's cursor stays where it is (`replaceKeepingSelection`). New lines use the note's own line end.
- Nothing computed is ever written: no `$x` value, no `${…}` result, no `=` cell result, no api answer.
- A note whose `::notee{v=N}` is too new is read-only in the pane, as its fields are today.

## The one rule for typed text: what you type is what shows

Today a paragraph, title, quote or list item reaches the pane as an `AnnotatedString` in shown coordinates (NoteeInline.kt). Its marks are hidden and its values replaced, so the pane cannot tell where a shown character sits in the note. The first piece of work is therefore a **shown-to-source map**, built by the inline reader (`NoteeLineReader`) as it writes the shown text:
- a **copied** character comes from one character of the note: plain text, text inside `**…**` or `:red[…]`, a link's text, code span content, or the character after a `\`;
- an **atomic** group is produced by the app: a value (`$x`, `${…}`), a chip, `→` for `->`, an unknown inline directive. Its source is one range, and the caret steps over it as if it were one character.

From one change in the shown text (one range replaced by what was typed):
1. **Delete.** The note loses exactly the source characters of the deleted copied characters, plus the whole source of each atomic group inside the deleted range. Marks around them stay. A style left empty loses its marks too.
2. **Insert.** The typed text goes right after the source of the shown character before the caret, so it takes that character's style, as in a word processor. At the start of the text, it goes before the first character.
3. **Check.** The block is read again with the change. If its kind and its shown text are what the person sees, the change is written. If not, the typed punctuation gets a `\` and the check runs again. If that fails too, nothing is written and the text snaps back.
4. **Refused.** Typing inside a value, or deleting part of one, does nothing.

Examples, in section 13's form (shown text in « »):
- E1. `Sur $budget €, il reste` + type « encore » at the end -> `Sur $budget €, il reste encore`
- E2. `avant **midi**` + type « ! » after « midi » -> `avant **midi!**`
- E3. `a **b** c` + delete « b » -> `a  c` (the empty `****` goes with it)
- E4. `Sur $budget €` (« Sur 80 € ») + delete « 80 » -> `Sur  €`; delete only « 0 » -> nothing written
- E5. a new line + type « - à voir » -> `\- à voir`, a paragraph and not a list item (4.2)
- E6. type « $budget » -> `\$budget`, which shows « $budget » and not « 80 »; type « 5 $ » -> `5 $` (already text)
- E7. type « *a* » -> `\*a\*`; the pane never makes bold from typed stars (formatting is question 4)
- E8. `$budget` (« 80 ») + type « k » right after « 80 » -> nothing written, since `$budgetk` would read another name; a space or « € » is fine

## Element by element

**Title** (`# Courses`). The text after `# ` is edited by the rule above. Enter ends the title and opens a new paragraph below it, writing a blank line and the cursor (principle 8). The level comes from a small menu on the title (right-click, or a long press on a phone) and rewrites only the `#` run: `# Courses` + level 2 -> `## Courses`.

**Paragraph.**
- It is edited by the rule above. A line break in a paragraph is a visible line break (4.2), so Enter writes one line end: `a` + Enter + `b` -> `a⏎b`.
- Enter on an empty last line makes it a blank line, which starts a new paragraph: `a⏎` + Enter -> `a⏎⏎`, with the cursor in the new paragraph.
- A click below the last block opens an empty paragraph at the end of the note. Nothing is written until a character is typed. Then a blank line and that character are written at the note's end.

**List and box.**
- An item's text is edited by the rule above. The box toggles as today: `- [ ] pain` tapped -> `- [x] pain`.
- Enter at the end of an item writes a new item with the same indent and mark:
  - `- [x] pain` -> `- [x] pain⏎- [ ] ` (a new box is always empty);
  - `1. a` -> `1. a⏎2. `. The items below are not renumbered, since their numbers show as typed.
- Enter on an empty item removes its line, which ends the list.
- Tab writes two spaces before the mark (`- b` -> `  - b`), and Shift+Tab removes up to two. A phone does this from the item's menu.
- Backspace at the start of an empty item removes its line, and the cursor goes to the end of the item above.

**Quote.** Its lines are edited by the rule above. Enter writes a new `> ` line: `> a` -> `> a⏎> `. Enter on an empty `> ` line removes it, which ends the quote.

**Callout.** The body is edited as a quote. The title is the text after `[!tip] `. Typing a title where there is none writes it after the marker: `> [!tip]` + « Sacs » -> `> [!tip] Sacs`. The icon's menu changes the type and rewrites only that word: `[!tip]` -> `[!warning]`.

**Details section.** The title is the label in `[…]`, edited by the rule above, with `]` written as `\]`. Opening or closing it stays device state and is never written (4.15). The blocks inside are edited as everywhere else.

**Table.**
- **A cell.** A tap gives it the focus, and it shows its own text: `1.20` as typed, or `=qté * prix` for a formula. What is typed replaces the cell's range only, and the padding around it stays: `| Musée | 12 |` + 14 in Prix -> `| Musée | 14 |`. The raw `|` columns are not re-aligned, so Drive sees a one-cell change.
  - Escapes: a typed `|` becomes `\|`, and a line break becomes a space.
  - A leading `=` makes a formula, as in a spreadsheet. Starting with `\=` keeps the `=` as text.
  - An empty box empties the cell: `| Concert | 9 |` -> `| Concert |  |`.
  - A short row gets the missing `|` cells first: `| a |` + x in column 3 -> `| a |  | x |`.
  - Keys: Enter goes to the cell below, Tab to the next cell, Shift+Tab to the one before, and Esc restores the text the cell had when it took the focus. A phone uses the keyboard's Suivant button.
  - While it has the focus, its marks show too: the footer's first cell reads `**Total**`.
  - Without the focus, the cell shows its value again. That value is never written.
- **Rows.** The row menu (right-click, or a long press on a phone) gives Insérer au-dessus, Insérer au-dessous, Dupliquer and Supprimer.
  - A new row is empty cells in the table's own style: `| Musée | 12 |` + Insérer au-dessous -> a new line `|  |  |` under it, with the focus in its first cell.
  - No « + ligne » button under the table (removed on 11 November at the owner's word: it doubled the row's menu and grip, which add a row above or below).
  - Supprimer removes the row's line, its line end included. The header and the `|---|` line have no row menu.
- **Columns.** The header menu gives Insérer à gauche, Insérer à droite, Supprimer and Aligner (gauche, centre, droite).
  - Inserting writes one cell on every line of the table: an empty header cell, `---` in the delimiter row, and an empty cell in each row long enough to reach it. It is one `edit` call, so it is one undo step. The focus goes to the new header.
  - Supprimer removes that cell and one `|` from every line.
  - Aligner rewrites only that delimiter cell: `---` -> `---:`.
- **Header and caption.** They are edited as cells. Renaming one changes the name formulas read it by (4.11), which is question 2.
- **Select, copy and fill.**
  - A drag, Shift+click or long press then drag selects a rectangle of cells. Cmd+C copies it as tab-separated lines, each cell's shown value (question 3).
  - Cmd+V into a cell writes tab-separated text from that cell rightwards and downwards, one cell edit each, all in one undo step. Missing rows are added, and columns never are.
  - Remplir vers le bas (Cmd+D, or the menu) writes the top cell's text into each selected cell below. A formula copies as it is, since it reads its own row's columns: `=qté * prix` works on every row.
  - Delete empties the selected cells.

**Field** (`::var`). As today: only the value token is written (4.10). The label and the name stay read-only in the pane, since a renamed field breaks every `$name` that reads it. A computed field is read-only and shows its value.

**Graph.** Read-only. Its body is formulas in a raw format (4.12), and editing that in the pane would mean showing raw text there. The menu's Modifier dans l'éditeur moves the editor's cursor to the fence line.

**Api box.** Read-only. Its body is an HTTP request with keys (4.13), and a wrong edit could send a key to another host. ↻ and the keys dialog stay as they are, plus Modifier dans l'éditeur.

**Code block.** Its body maps character for character to the note, since nothing in a fence is parsed. So it is edited as plain monospaced text, and Tab writes 4 spaces. A typed line that would close the fence (a ```` ``` ```` run at least as long as the opener's) is refused. A block with the hint « composant Notee inconnu » is read-only, because it may belong to a newer version.

**Attachment.** The menu gives Modifier la légende, which rewrites the alt text only, with `]` written as `\]`: `![Ticket](a7e2….pdf)` -> `![Reçu](a7e2….pdf)`. It also gives Supprimer, which removes the embed (the whole line when it is alone on it). The stored file stays on the device. The storage name is never edited.

**Divider.** The menu gives Supprimer only, which removes the line.

**Read-only by rule:** unknown lines, newer-version frames (the blocks inside one are still editable), red cards and the version banner. Section 6 and 8.4 keep them byte for byte, and the editor is where they get fixed. Every one of them has Modifier dans l'éditeur.

**Copy anywhere.** Text in a read-only item can be selected and copied: a code block, an unknown line, a card's text.

## Lots, in build order

| lot | what | hours | who |
|---|---|---|---|
| 6a | Select and copy in read-only items, and the Modifier dans l'éditeur menu | 2 | Gemini for the menu and selection, Opus for the jump to the editor's cursor |
| 6b | One shared pane writer, and table cells | 5 | Opus |
| 6c | Table rows and columns: menus, « + ligne », align | 5 | Gemini for the menus, Opus for the writers |
| 6d | Table selection, copy, paste, fill down, clear | 4 | Gemini for the selection highlight, Opus for the shortcuts, the long press, paste and fill |
| 6e | The shown-to-source map, and paragraphs | 8 | Opus |
| 6f | Titles, list items, quotes, callouts, details titles, code bodies, the attachment and divider menus | 7 | Opus, with Gemini for the menus |
| 6g | Pictures: size, align, crop, rotate and move (its own design: `pane-pictures.md`) | 20 | see that file |
| 6h | Graph settings panel: type, title, size, colours | 6 | Opus for the spec and the writes, Gemini for the panel |
| 6i | Field settings dialog: label, type, choices, with a warning before a rename that formulas read | 5 | Gemini for the dialog, Opus for the writes |
| 6j | A + between blocks to insert one, and any block dragged up or down | 8 | Opus (the drag is shared with the pictures' move, 6g-4) |
| 6k | Formatting on the pane's selection: the toolbar buttons, Cmd+B and Cmd+I | 3 | Opus, after 6e |

The total is about 31 h, plus one device check per lot on the Mac, the Pixel 6a and the iPhone.

- **6a.** It makes no writes, so it can start at once. Risk: a `SelectionContainer` inside a `LazyColumn` cannot select across items that are scrolled away, so selection stays inside one item.
- **6b.** It moves `replaceVariableValueInCurrentNote` and `replaceTaskBoxInCurrentNote` onto one writer: find the block again, compare its text, apply one or more ranges in one `edit`, keep the cursor, and refuse a note that is too new. The cells use the ranges the parser already gives (`NoteeTableCell.start/end`).
  - Risk: a text field has its own undo. Cmd+Z in a pane field must go to `NoteEditorSession.undo`, and the field then drops its local text and takes the note's.
  - Risk: item keys are "the n-th of its kind". A write that adds a table before this one changes the key, and the cell loses the focus. The fix is the local state `NoteeVariable` already keeps while it has the focus.
- **6c.** These are pure functions from text to ranges, so they are easy to test. Risk: rows without a leading `|`, short rows, and `\|` inside cells.
- **6d.** Risk: paste parsing (tabs, line ends, Excel's quotes), and a long press that must not clash with scrolling on a phone.
- **6e.** This is the biggest lot and the riskiest. Risks:
  - **The parser.** The map must follow every inline construct, and the 3000-level depth tests must keep passing.
  - **The IME.** French accents, dead keys on the Mac, and Gboard's or iOS's composing text: a re-render from the note must never reset a field while it composes. Writing only committed text (composition empty) and on focus loss avoids this.
  - **Performance.** Each keystroke re-parses the whole note, as fields already do. Time it on a long note on the Pixel 6a.
- **6f.** It reuses 6e's map. Risk: Enter and Backspace at item edges, and the focus moving to a new item whose key does not exist yet.

## The owner's answers of 11 November

Asked which other elements should do more than this design said, he chose:

- **Graph: a settings panel.** A click on a graph opens a small panel: type (line, bar, pie), title, size, colours. Each change rewrites only that option in the graph's fence, in one undo step. The data stays what the text says: which table and columns are drawn is still chosen in the editor. This replaces « Graph. Read-only » above. Lot 6h.
- **Field: a settings dialog.** A field's menu opens a dialog: label, type (text, number, yes/no, choice) and the list of choices. A rename of a name that formulas or `$name` read warns first, with the count, and never rewrites them. This replaces « the label and the name stay read-only » above. Lot 6i.
- **Blocks: a + menu and drag to move.** A + shows between two blocks (on hover on the desktop, on the selected block's edge on a phone) and offers what the toolbar inserts: text, title, list, table, graph, field, picture, section, divider. Any block can be dragged up or down by a handle; a line shows where it lands; the block's lines move with the blank lines of principle 8, in one undo step. Pictures move the same way. Lot 6j.
- **Formatting comes with the pane**, not later: the toolbar's bold, italic, underline, strike, colours, highlight and clear act on the text selected in the pane, as do Cmd+B and Cmd+I, through the shown-to-source map. This replaces question 4's « later ». Lot 6k.

## Lines and items move on their own (12 November)

The owner dragged a paragraph of several lines and saw nothing tell him that the whole of it would go: « certaines parties semblaient packées de manière invisible ». Since then (pictures in `handles/`):

- **What moves is shown.** While the pointer is on a handle, all along a drag, and while a block's menu is open (its Monter and Descendre move it), what moves is lit with a band in the menus' lit tone: the line, the item with the items under it, or the whole block (a table with its caption, a section with its body).
- **A handle per line and per item.** Beside a paragraph of several lines or a list of several items, each line or item has a small handle at its own line, and a thin grip runs along the block's left: the grip, and the menu's Monter and Descendre, move the whole block. A paragraph of one line or a list of one item keeps its one handle. Every handle shows as soon as the pointer is over the block, so nothing moves while the pointer goes from line to line.
- **Where it lands, as the line shows.** A line dropped over a paragraph joins it where the accent line shows, between two of its lines or at its top or bottom; an item dropped over a list joins it at the indent the line shows, which the pointer's left and right choose, from as deep as the item under it to one level deeper than the item above. Dropped in the gap between two blocks, either stands alone, a paragraph of one line or a list of one item, with the line and its dot of a block that moves. A line never goes into a list, nor an item into a paragraph. An item dropped at its own place at another indent is indented or outdented with its children.
- **Marks and numbers as typed.** An item takes its mark, its number and its box along; a numbered list is never renumbered (spec 4.2).
- **A phone.** A long press on a line or an item lights what it takes; moving the finger then moves it, and lifting it without moving opens the block's menu, the whole block lit. A touch still scrolls, a tap still puts the caret, and a text being typed in keeps its long press for selecting words.
- One step of Annuler per move; Esc cancels a drag; a piece never leaves its section. A drag whose note changes under it, as when Drive brings a newer text, moves nothing on its drop, a whole block's included: the pane built again may name other blocks as the ones it took. The alternative drawn for the whole block, a tab above it in the gap (`handles/alternative-tab-*.png`), was not built: it sits where the + of the block above shows.

Kept as designed, said to him the same day: the api box stays read-only in the pane (a wrong edit could send a key to another host); a table gets Monter and Descendre for a row and Déplacer à gauche and à droite for a column in its menus, no sorting and no column widths; a click on a link opens it and its menu edits it; a section's open or closed state stays on the device; a numbered list is not renumbered; an audio player and a file chip only get their caption and Supprimer.

## Questions for the owner

1. **Typing in the laid-out look (as written here) or tap a block to see its raw text in the pane?** Recommendation: the laid-out look. Showing raw text in the pane would merge the two views, which you ruled out. The cost is lot 6e's map. Cells are the one exception: a focused cell shows its text, formula and marks included (`**Total**`), as a spreadsheet does. Do you approve that too?
2. **Renaming a `Table:` caption, a header or a field label in the pane?** The formulas that read the old name show #NOM?. Recommendation: allow captions and headers, write only what was typed, and show a one-line warning « 2 formules lisent encore prix ». Never rewrite the formulas automatically. Field labels and names stay editor-only.
3. **Copying cells: shown values or their text (formulas)?** Recommendation: shown values, since that is what you see and what other apps can paste. Remplir vers le bas already copies formulas inside a table.
4. **Formatting in the pane** (Cmd+B wraps the selection in `**`, Cmd+I in `*`)? Recommendation: later, as a 3 h lot after 6e. Until then typed stars are escaped (E7).
5. **When the pane has the focus, where do the toolbar buttons insert?** Recommendation: after the block that has the focus, with the blank lines of principle 8, and at the editor's cursor otherwise, as today.
