# Notee 1, syntax specification

**Status: version 1, accepted.** On 3 Nov 2026 the owner accepted D1, D2 and C1 to C30, and the open points as this spec leaves them (listed in section 2). He also decided that his earlier notes and the pre-v1 syntax need not open, render or convert, so nothing in this spec reads them (8.7). Section 2 states the two consequences of that decision, which he may still overturn: C4 is narrowed, and graphs follow option B.

Nothing in it is built yet beyond the M0 and M1 commits named in section 12. It is written against finish-app at a8e364c and notee-language at 1d3863c. Since then that branch has moved on, to ae056be when this was written:
- test-only commits (b9b5ef8, 7aa789f, ae056be);
- graph-renderer fixes (c78a036 to 5c293d4). They add label thinning, move lines in NoteeGraph.kt and CompositionItemsDrawTest.kt, and add graph tests that read `@graph-xy` tags. Section 12 gives the ae056be line numbers where they differ, and rewrites those tests.

**What it is.** The merged draft (draft.md, "Markdown + directives" with both judges' grafts) after a second attack (break2.py), with every critical, high and medium break fixed and the cheap low ones too. Section 14 says where each break went. The cheat sheet is also kept as its own file, cheat-sheet-fr.md.

**Evidence files** (all in /private/tmp/claude-501/-Users-maguillaud-Documents-AndroidStudioProjects-Noteelus/97c9ee86-b52d-49b3-a3d0-e6b51b145d4a/scratchpad/syntax/):
- final_proto.py and ghcheck/final.out: a throwaway prototype of what changed after the second attack. It covers the block structure (unclosed fences and `:::`, line ends, BOM), the attribute lexer, numbers, write-back, display, column names, where an autolink ends, and timings.
- draft_proto_fixed.py (made by make_fixed_proto.py) and ghcheck/break_fixed.out: the draft's prototype with fixes F1 to F7 (API host, depth caps, bare values, lazy `if`, empty and decimal-comma cells).
- break2.py and ghcheck/break2.out: the second attack, cases N01 to N17 and B…, and the "tested, no break" list.
- draft_proto.py, ghcheck/draft_*.out: the draft's own evidence (edge cases, write-back, timing, fuzzing, the reference note).
- ghcheck/t1.md to t4.md and their .gfm.html: inputs to GitHub's renderer and what it returned.
- draft.md: the merged draft, kept for its history (which graft came from which judge).
- final_ref_check.py and ghcheck/final_ref.out: the reference note's sorties table through the footer rule.
- final-reference-note.md (section 10), cheat-sheet-fr.md (section 9) and conformance-v1.txt (section 13, one test per line).

"Checked" below means the case ran in one of those outputs. "Specified" means it is written here but no prototype ran it.

---

## 0. The language in one page

Notee 1 is **Markdown, plus one extension shape, plus values**.

1. **Markdown** for everything Markdown already writes: `#` titles, `**bold**`, `*italic*`, `~~strike~~`, `` `code` ``, links, pictures, lists, `- [ ]` boxes, `>` quotes, `> [!tip]` callouts, tables, ```` ``` ```` blocks and `---`.
2. **One extension shape, the directive:** a name, an optional `[label]` and optional `{settings}`. Where it sits says what kind it is:
   - `:red[mot]` inside a line;
   - `::var[Budget]{budget=80}` alone on a line;
   - `:::details[Titre]` … `:::` around other blocks;
   - ```` ```graph-bar Titre ```` … ```` ``` ```` around raw lines.
3. **Values:** `$budget` reads a value, `${budget / 3}` computes one, and a table cell starting with `=` holds a formula. `{{github}}` is a key kept on the device, only inside an api block.
4. **One escape:** `\` before punctuation makes it literal.

Why it meets the four criteria:
- **Simple.** Four ideas: Markdown, one directive shape, values, one escape. Each thing has one way to write it: `~~~` fences and `+` bullets are dropped, `_` is never emphasis, and folding goes through `:::details` only. An unclosed block is a one-line red card instead of swallowing the rest of the note (4.2).
- **Complete.** It covers rich text, titles, lists, boxes, quotes, callouts, tables with formulas and totals rows, fields of five types, formulas and 13 functions, three kinds of graph, pictures, audio and files, colours, links, code, API data with device keys, collapsible sections and, later, links to other notes.
- **Future-proof.**
  - A new feature is one new directive name, level or setting (section 7). An unknown one shows its text, a grey line, a frame or code, and is kept byte for byte.
  - The grammar is linear (4.5), with depth caps, so no note can freeze or crash the app.
  - Type guessing is frozen, words are reserved, and fence names cannot collide with code languages (7, 8).
  - A first-line `::notee{v=2}` covers a change no extension can absorb (4.16).
  - It reads as Markdown in GitHub, and Drive's preview is still to check (section 6).
- **Concise.** It costs about 2% fewer keystrokes than the pre-v1 syntax on the reference note (section 11). On a phone, the toolbar writes the directive skeletons, and what people type by hand is `**`, `$name`, `- [ ]`, `>` and `#`.

---

## 1. Which candidate, and the scores

Each judge scored each candidate out of 10 on simple, complete, future-proof and concise, then added the four:

| candidate | judge 1 | judge 2 | both judges | build cost (j1 / j2) |
|---|---|---|---|---|
| markdown-directives (this spec) | 7+9+9+8 = **33** | 6+9+8+7 = **30** | **63** | 6 / 5 |
| notee-native | 7+7+8+6 = 28 | 7+8+8+6 = 29 | 57 | 7 / 7 |
| djot-like | 6+8+6+6 = 26 | 6+8+7+7 = 28 | 54 | 8 / 8 |

- On the four criteria, both judges rank markdown-directives first. Judge 2 chose notee-native for two reasons outside them: build cost, and closeness to the owner's own `@var{…}` and `<red::…>`. Those two spellings are decisions D1 and D2 below.
- Since the judges scored, M1 has built readers for `@var` (5ed0523, dcd8d4e) and `<red::…>` (053be4b). D1 and D2 replace them, each in the same commit as its Notee 1 reader (section 12). That replacement is D1's half day and D2's extra hour.

---

## 2. The owner's decisions

The owner accepted every row below on 3 Nov 2026, so each conformance test has one expected result. The « before » column names what each row replaces: a pre-v1 spelling (the decisions and cheat sheet in language-synth.txt), a Markdown habit, or a point left unsaid. A pre-v1 spelling is not read (8.7).

**Two consequences of his decision on old notes.** He decided that his earlier notes and the pre-v1 syntax need not open, render or convert. Two points follow from that. He may still overturn either.
- **C4 is narrowed.** `>` is the only quote mark. A `|` line that starts no table and continues none is an ordinary line, as in GFM. The C4 row below says so.
- **Graphs: option B.** From M1, ```` ```graph-line Titre ```` and ```` ```graph-bar Titre ```` read `x:` and `y:` lines that hold literal lists, drawn by the existing renderer, and `@graph-xy{…}` is not read. This is a milestone subset of 4.12, not a second syntax (section 12). Until M5, a graph-bar is drawn as a line, and a graph-pie shows as a code block with the hint of 4.2. Until M4, `x:` and `y:` take only literal lists (4.12). The other way, keeping the `@graph-xy` reader until M5, was not chosen.

### D1. Fields: `@var-<mode>-<type>{"Label"; name = value}` becomes `::var-<mode>-<type>[Label]{name=value}`

- **Kept:** the root `var`, every level optional, the label, the name, the value, and the write-back into the note.
- **Why:**
  - One shape for every extension. Inline, line, block and fence directives share one name grammar and one attribute grammar.
  - The label needs no quotes, so iPhone smart quotes cannot break it.
  - In other viewers it degrades to a short literal line.
- **Cost:**
  - Keystrokes are about even: 14 against 13 presses on a French Mac, 12 against 16 on a US Mac, 19 against 21 iPhone taps.
  - **Rework in M1, about half a day.**
    - Fields move to a new one-line reader of `::name[label]{attrs}` in column 0 (NoteeBlock.Directive and DirectiveError).
    - The `@` tag reader is deleted: noteeTagEnd, tagBraceIndex, isTagNameChar and tagLineAt (NoteeBlockParser.kt:10-37 and 171-181 at 1d3863c), and NoteeBlock.Tag and UnclosedTag (NoteeBlock.kt:38-48). Every `@…{…}` line is a paragraph, `@graph-xy{…}` included, since graphs move to fences (option B).
    - The field write-back keeps its find-again logic (a1e217d, 78ede83) on the new reader.
    - Tests that pin `@var` are rewritten in the `::var` spelling (section 12).
    - Nothing is spent on reading old notes.
  - 5ed0523's defaults go with the old readers (TagCode.kt:42-60), so a `@var{…}` or `@graph{…}` line is a paragraph. Notee 1's own defaults are those of 4.10: every level is optional, and the type comes from the value (C3).
- **Accepted on 3 Nov 2026.**

### D2. Colour: `<red::text>` becomes `:red[text]`

- **Same for** `<hl::…>` (becomes `:hl[…]`) and `<u::…>` (becomes `:u[…]`).
- **Why (checked):**
  1. `<red::mot>` with no space is a CommonMark URI autolink: a scheme has 2 to 32 characters (§6.5). GitHub shows it as "red::mot", with the angle brackets gone (ghcheck/t1.md).
  2. A span closed by `>` swallows code-like text: `Map<K::V>` broke in both judges' runs. `:red[…]` leaves it as typed, and `a < b` works inside the label.
  3. The label holds Markdown, including another colour: `:red[**gras** :blue[bleu]]`.
- **Cost:**
  - 2 more presses on a French Mac (10 against 8), and 1 tap fewer on an iPhone (13 against 14).
  - **M1 rework, about 1 h on top of the `:name[…]` reader.**
    - Since 053be4b, notee-language reads `<red::text>`: readColor (NoteeInline.kt:272-287), the `<` dispatch (:114) and NoteeColor (:36-41, tinted at NoteeInlineStyles.kt:47-52).
    - readColor and the `<` dispatch are deleted in the same commit as `:name[…]`, so `<red::x>` then shows as typed (test 79).
    - `:red`, `:green` and `:blue` reuse NoteeColor's colours. `:hl` and `:u` are new.
    - The Couleur button writes nothing yet (EditorViewModel.kt:796-807).
- **Accepted on 3 Nov 2026.**

### Other changes

C1 to C19 come from the merged draft. C20 to C30 are new, from the second attack. "Unsaid" means the pre-v1 syntax did not decide that point.

| # | before | Notee 1 | why |
|---|---|---|---|
| C1 | `@var-ro{"Reste"; reste = budget - sum(…)}` (bare formula) | `::var-hide{reste=${budget - sum(…)}}`: a `${…}` value is computed and always read-only | one sign for "computed" everywhere; `-ro` is rarely needed |
| C2 | `options = ["marché", "supérette"]` | `options=marché,supérette`; an item with a space or a comma is quoted on its own: `options="Super U","0,5 L"` | 20 iPhone taps fewer per choice field; quoting per item lets an item hold a comma |
| C3 | `@var{}` means `@var-edit-str` | the type comes from the value: `"…"` is text, `true`/`false` yes/no, a number a number, `options=` a choice. A value starting with 0 then a digit (06000, 0612…) is text. **The list of guessed types is frozen forever**; a new type needs its level (`-date`). | the right keyboard without typing a level; postal codes and phone numbers stay text; a later version can never change an old field's type |
| C4 | `\| citation` | `>` is the only quote mark; a `\|` line that starts no table and continues none is an ordinary line, as in GFM | `>` is a quote in every viewer; one way per thing |
| C5 | ```` ```graph bar "Dépenses" ```` | ```` ```graph-bar Dépenses ```` | the type is a level, as in `var`; the title needs no quotes |
| C6 | `$$` gives `$` | `\$` | one escape rule; `$$` is display math on GitHub |
| C7 | `header: Authorization: Bearer {{github}}` | `Authorization: Bearer {{github}}` | a plain HTTP header line, as in `.http` files |
| C8 | (unsaid) | api body: only `${…}` and `{{key}}` are filled in, in **one pass**; the host is typed literally and must end at `/`, `?`, `#`, `:port` or the line end | `$top`/`$filter` stay as typed; no formula and no filled-in text can choose where a key is sent (4.13) |
| C9 | `Table: courses` (unsaid what it names) | names the table on the next line; `Table :` and any case are accepted | exact and testable; the French space before `:` is common |
| C10 | `-> ` at a line start | `->` with a space or the line edge on both sides, anywhere | arrows mid-sentence are common; `a->b` stays code-like |
| C11 | (none) | `> [!tip]` callouts: note, tip, important, warning, caution | GitHub and Obsidian write them so; about 2 h, optional in v1 |
| C12 | (none) | `:::details[Titre]` … `:::`, a collapsible section; open or closed is device state | the toolbar's collapsed-section button; about 1 day (M2) |
| C13 | images only | `![légende](nom.ext)` embeds a picture, an audio player, a video player or a file chip by extension | FileType.fromExtension already sorts by extension; M6 widens it (4.14) |
| C14 | (none) | `::notee{v=N}` on the first line; an older app turns its write-backs off | Mac and phone may run different versions |
| C15 | (none) | `"`, `“` and `”` all open and close one kind of string; `«…»` is another; `—-` is a divider | iOS smart punctuation, which may also type `”` to open |
| C16 | names exact | **every name ignores case**: values, columns, directive names and levels, fence words, callout types, `Table:`, functions, `true`/`false` and keywords. Accents still count. JSON keys stay exact. | iOS capitalises the first word; one rule for everything |
| C17 | `_` emphasis (Markdown) | `_` is never emphasis | `prix_unitaire`, `temperature_2m` and `__init__` stay as typed |
| C18 | (implicit) | the divergences from CommonMark/GFM in 4.6 are written down | each keeps an ordinary note from changing by surprise |
| C19 | (none) | fence-name rule: a word that names a code language is never a Notee component; `graph`, `api`, `data` and `form` are reserved roots | an old code block can never change meaning |
| C20 | point in the text, comma when displayed | **in a table cell or a field value, `1,20` is also a number**; the writer keeps the separator the value had. Formulas keep the point, and `1,5` with no space inside a formula is a #SYNTAX chip « virgule décimale ? » | French hands type `1,20`; before this, one such cell silently broke every total built on it |
| C21 | (CommonMark: an unclosed fence runs to the end) | **a ```` ``` ```` or `:::` line whose closing line never comes is a red one-line card; the lines after it read as usual** | one typo (two backticks instead of three, `::::` closed by `:::`) used to swallow the rest of the note |
| C22 | (Markdown allows `~~~` fences) | `~~~` opens nothing | `~~~` lines are a common decoration; one way per thing |
| C23 | (Markdown allows `+` bullets) | `+` starts no list item | « + de 50 personnes » stays a sentence; the toolbar writes `-` |
| C24 | (unsaid) | **a totals row**: a row with a cell that reads its own column through its own table's name (`=sum(t.prix)` in the Prix column) is left out of that table's columns | the most common table habit used to give #CYCLE |
| C25 | a row starts with `\|` (draft) | GFM rows: after the `\|---\|` line, a line holding a `\|` continues the table, with or without a leading `\|`; the header may omit it too | pasted tables work; a forgotten `\|` no longer cuts the table |
| C26 | « Prix unitaire » gives prix_unitaire | the same, plus: two headers that would share a name keep their `(…)` part (prix_ht, prix_ttc); a name starting with a digit gets `_` (_2025); an empty or reserved name gives a warning and no name | `=2026 - 2025` used to give 1 silently |
| C27 | (unsaid) | an empty cell is empty: arithmetic on it gives empty, `sum`, `avg`, `min`, `max` and `count` skip it | a price not known yet no longer breaks every total |
| C28 | « 12,50 € » | a computed value shows 2 decimals, or all of them when it has 3 to 6 (0,055; 45,7797); longer results are rounded to 2 (1/3 → 0,33) | a 5.5% VAT rate used to show 0,06 |
| C29 | (unsaid) | `if`, `and` and `or` evaluate only the branch they need | `if(nb == 0, 0, total / nb)` used to give #DIV/0 |
| C30 | (M1: an unclosed tag is an error line) | a `::name` line that does not parse is a red card giving the reason, never a paragraph; spaces are allowed around `=` and between `]` and `{`; `nom=` alone is an empty value | a field no longer vanishes without a word |

**Rejected: column formulas in the header (judge 1's G8).**
- **The idea.** Write a column formula once in the header, Org mode style: `| Total = qté * prix |`. It is cheaper as rows are added, but it is a second way to compute a column.
- **The decision.** No, never (owner, 4 Nov 2026). A header is always plain text, so "Prix = HT" in a header stays text in every version, and no note can change meaning later. A column is computed by its cells' own formulas (M4); the Table button can copy a row's formulas into a new row.

**Open points, accepted as left** (3 Nov 2026):
- `$US` gives the red chip « US ? », and `\$US` writes it (section 5; break 30 in section 14).
- No thousands separator: `1 200` is text in a cell, and a red card in a field (test 115).
- G8 is rejected for good (above): a table header never holds a formula.
- The pre-pass limit of 4.5 stays (break 37).

---

## 3. Principles

1. **Markdown first.** Anything CommonMark, GFM or GitHub already writes is written that way.
2. **One extension shape: the directive** (https://talk.commonmark.org/t/generic-directives-plugins-syntax/444).
   - It has a name, an optional `[label]` and optional `{attributes}`. The placement is the kind: inline, line, block (Markdown body) or fence (raw body).
   - All four placements share one name grammar, one attribute grammar, one registry and one fallback rule.
   - Each name has exactly one placement.
3. **Values.** `$name` reads, `${formula}` computes, wherever inline text exists, and a cell starting with `=` holds one formula.
4. **Lines decide blocks, then characters decide inline** (CommonMark §3.1). Every inline construct opens and closes on its own line, or it is text.
5. **The text is the only truth.**
   - Nothing computed is ever written into the note.
   - The pane writes only what a person changed (a field, a box), as the smallest in-place edit.
   - The text is never normalised: not its line ends, not its BOM, not its quotes.
6. **Unknown or broken never breaks.**
   - An unknown construct shows its content or its source.
   - A broken one is a red card on its own line, and the next line reads as usual.
   - No input can swallow the rest of the note, freeze the app or crash it.
7. **The raw text reads well,** in Drive's raw view, in the phone editor and in older apps.
8. **Canonical blank lines.** The toolbar writes a blank line around every block it inserts, `:::` bodies included. One empty line is the usual gap, so what the toolbar writes shows no empty line of its own (4.2).
9. **Tolerant of phones and French keyboards.** It accepts:
   - smart quotes and the em dash;
   - the no-break spaces typed with ⌥;
   - a decimal comma in cells and fields;
   - `Table :`, and a graph's `x :` and `y :`, with a space before the colon;
   - any case in names.

---

## 4. Grammar

Notation: EBNF. `X{a..b}` means a to b repetitions of X. Prose rules follow each block of grammar and are part of it.

### 4.1 Lexical

```
EOL     = "\n" | "\r\n" | "\r"          (* CommonMark §2.1; the text is never rewritten *)
BOM     = U+FEFF at offset 0            (* skipped when line 1 is read; counted in offsets; never removed *)
ws      = " " | "\t" | U+00A0 | U+202F  (* one helper everywhere; a tab counts as 4 spaces of indent *)
letter  = any Unicode letter (Kotlin Char.isLetter, common code)
aletter = "A".."Z" | "a".."z"
digit   = "0".."9"
apunct  = ASCII punctuation: ! " # $ % & ' ( ) * + , - . / : ; < = > ? @ [ \ ] ^ _ ` { | } ~
name    = (letter | "_") { letter | digit | "_" }
          (* values, columns and attribute keys: budget, qté, temperature_2m, _2025 *)
dname   = aletter [ { aletter | digit | "-" | "_" } (aletter | digit) ]
          (* directive names: no trailing - or _; the levels are dname split on "-" *)
q       = '"' | '“' | '”'               (* one class: any of the three opens, any of the three closes *)
string  = q { char | "\" q | "\\" } q
        | "«" { char | "\»" | "\\" } "»"
          (* one line; a "\" before any other character is a plain "\"; spaces just inside « » are trimmed *)
number  = [ "-" | "−" ] ( "0" | "1".."9" {digit} ) [ ( "." | "," ) digit {digit} ]
          (* in field values and table cells only: 1.20, 1,20, -0,5, 0; not 06000, 1 200, 1.20 €, 20% *)
fnum    = digit {digit} [ "." digit {digit} ]   (* inside formulas: a point only *)
slug(t) = lowercase t, drop "(…)" groups, turn each run of characters that are not letters or digits into "_",
          trim "_" at both ends, then prefix "_" if it starts with a digit
          (* "Prix (€)" → prix, "Prix unitaire" → prix_unitaire, "Qté" → qté, "2025" → _2025 *)
```

- **Offsets.** Every offset the parser gives is an offset into the stored text, line ends and BOM included. M1's NoteeBlockParser already works this way.
- **Case.** Every name compares ignoring case, with Kotlin's locale-independent `lowercase()`. That covers values, columns, directive names and levels, fence words, callout types, `table`, function names, `true`/`false` and keywords. Accents count: `qte` and `qté` are two names. JSON keys from an API compare exactly.
- **Reserved words**, never names: `true false null and or not in mod`. `null`, `in` and `mod` are unused in v1, and kept for later.

### 4.2 Blocks

Each line is classified by the first rule that matches, in this order. Every block marker starts in column 0, except list items, whose indent gives their depth.

```
fopen     = "```" {"`"} ws* [ info ]      info = text holding no "`" (CommonMark §4.5)
fclose    = "```" {"`"} ws*               (* at least as many backticks as its opener *)
copen     = ":::" {":"} dname [ label ] [ attrs ] ws*
cclose    = ":::" {":"} ws*
leaf      = "::" dname [ label ] [ ws* attrs ] ws*        (* fills its line *)
heading   = "#"{1..6} ( ws+ inline | ws* )
divider   = three or more "-" | "*" | "_", one kind, ws allowed between; "—" and "–" weigh two "-"
caption   = "table" ws* ":" ws+ text [ ws* attrs ]        (* "table" in any case *)
header    = a line holding an unescaped "|" outside code spans
delimrow  = [ "|" ] dcell { "|" dcell } [ "|" ]           (* holds at least one "|" *)
dcell     = ws* [ ":" ] dash { dash } [ ":" ] ws*          dash = "-" | "—" | "–"
row       = a line holding an unescaped "|" that starts no other block
quote     = ">" [ " " ] inline
item      = indent marker ws+ [ task ] inline
marker    = "-" | "*" | digit{1..3} ( "." | ")" )
task      = "[" ( ws | "x" | "X" ) "]" ( ws+ | EOL )
blank     = ws*
```

**Order:**
1. fence or fence card;
2. container closer;
3. container opener;
4. line directive or its card;
5. heading;
6. divider;
7. table (with its caption);
8. quote or callout;
9. list item;
10. blank;
11. paragraph line.

**Fences**
- A `fopen` line opens a fence only if some later line in the note is an `fclose` with at least as many backticks. The body is every line up to the first such closer, and nothing in it is parsed by the note's grammar.
  - The parser finds this with one table, built from the end of the note: the longest closer at or below each line.
  - A `:::` line inside the body is body text.
- **Otherwise the opener line is a fence card:** a red one-line card « bloc ``` jamais fermé », with its text as typed. The next line is read as usual. Checked: N01c and B26 in ghcheck/final.out.
- A backtick inside the info string makes the line no fence at all: ```` ```npm install``` puis relancer ```` is a paragraph with inline code (CommonMark example 145; M1 does this since d08493b).
- `~~~` opens nothing. A `~~~` line is text.
- **The first word of the info string**, ignoring case, decides what the fence is:
  - a registered directive (`graph`, `graph-line`, `graph-bar`, `graph-pie`, `api`) gives a directive with a raw body;
  - another word under a reserved root (`graph-…`, `api-…`, `data-…`, `form-…`) gives code, with the hint « composant Notee inconnu (version plus récente ?) »;
  - any other word gives code, coloured by prettify for that language, with the default colouring when prettify lacks it;
  - no word gives plain code.
- **On a directive's fence line,** a trailing `{attrs}` holds the directive's settings. A `{…}` that is not valid attributes stays in the title. A graph reads two settings, `height` and `colors` (4.12). Any other setting is kept and ignored.

**Containers**
- A container's body is any blocks, read exactly as the note itself is read, with or without empty lines inside: a list typed on the line right under `:::details[Titre]` is a list, and a title right above the closer is a title. It nests up to 8 deep. A deeper opener is a card « trop imbriqué ».
- **Closing.** A closer pairs with the innermost open container whose opener has **no more colons than the closer**. To nest, put MORE colons on the outer one (MyST's rule).
  - Containers opened inside the one it closes, and still open, become cards (their opener lines), and their blocks stay where they are.
  - A closer with no container to close is a card « ::: sans ouverture ».
- **A container still open at the end of the note** becomes a card « :::details jamais fermé », and its blocks move up to its parent.
- The pass is one forward scan with a stack, iterative, with no recursion. Checked in ghcheck/final.out: N01d, N01e, B25, B26b, B26c, mis1 and stray, and 3000 nested openers.

**Line directives**
- A line that starts with `::` and a dname, and is not a container line, is a line directive if it parses.
- Spaces are allowed between `]` and `{`, and after the `}`.
- **Otherwise it is a red card that names the reason,** never a paragraph. The reasons: « [ jamais fermé », « { jamais fermé », « attributs illisibles : - n'est pas permis dans un nom », « texte après la directive », « guillemet jamais fermé ».
- A known name in the wrong placement (`::red[x]`) is unknown, with the hint « red s'écrit dans une ligne : :red[…] ».

**Headings**
- 1 to 6 `#`, then ws or the line end. Levels 4 to 6 use the smallest size.
- 7 or more `#` is a paragraph (CommonMark example 63). `#tag` and `C# rocks` are text.

**Dividers**
- `---`, `***`, `___`, `- - -`, `* * *` and `—-` are dividers. A divider wins over a list item.
- `---` under a text line is still a divider, never a setext title. `--` is text.

**Tables**
- **Start.** A table starts on a `header` line when the next line is a `delimrow` with the same number of cells (GFM §4.10). The header may omit its leading `|`. A header line that starts a table ends the paragraph above it.
- **Rows.** After the delimiter row, each line holding an unescaped `|` and starting no other block is a row, with or without a leading `|`.
  - The table ends at a blank line, a line without `|`, or a line that starts another block (`#`, `>`, ```` ``` ````, `:::`, `::`, a list marker, a divider).
  - A short row gets empty cells. A long row is cut.
- **Caption.** A `caption` line directly above the header names the table (4.11).
- **A `|` line after a table.**
  - Typed directly under it, it is a row (GFM). To write a quote there, use `>`.
  - After a blank line, it is an ordinary paragraph line unless it starts a new table. The editor hints « ligne de tableau séparée du tableau par une ligne vide ».

**Quotes and callouts**
- Consecutive `>` lines form one card. A `|` line is never a quote: it is a table line or a paragraph line (C4).
- If the card's first line is `[!type]`, the card is a callout (4.15).
- Quote lines hold inline content only.

**Lists**
- Consecutive items form one list.
- An item indented 2 or more spaces more than the item above is its child, up to 8 levels. Deeper items show at level 8.
- A non-item line indented under an item's text continues that item, as a visible line break.
- A marker needs ws after it: `->`, `-5 €` and `*gras*` are not items.
- `+` is not a marker, so « + de 50 personnes » is text. `2026. Une année` is text: ordered markers have 1 to 3 digits.
- The toolbar writes `-` and `1.`. `*` and `1)` are read for pasted Markdown.

**Paragraphs**
- A newline inside a paragraph is a visible line break.
- A line that starts a block ends the paragraph above it. To start a line with a literal `- `, write `\- `.

**Empty lines: what is typed is what is seen** (the owner's rule, 11 November 2026, « ligne pour ligne »). An empty line is a line that holds nothing, or only spaces. It still ends a paragraph, a list, a quote and a table as above, and it also shows: one empty line in the editor is one empty line in the pane.
- **No empty line** between two blocks: they are still two blocks, with the tight gap. The tight gap is the gap the pane puts between any two blocks (8 dp), the same as the usual one: a subtitle right under its title, or three field lines one under the other, look as they always did, and a note written before this rule looks the same.
- **One empty line** between two blocks is the usual gap. It is the line the toolbar writes around what it inserts (principle 8), so a note written with the toolbar looks as before.
- **Each further empty line** adds one empty line of the body text's height. Two empty lines show one empty line under the usual gap, twelve show eleven.
- **At the very start of the note,** each empty line shows as one empty line: no block is above them to be the gap from, and space left at the top is space the writer wanted.
- **At the very end of the note,** empty lines push nothing. Editors and sync tools leave line ends at the end of a file that nobody sees, the pane already keeps room under the last block, and a tap there opens a new paragraph.
- **Inside a paragraph** there is no empty line: an empty line ends it, and the text under it is the next paragraph. A line break inside a paragraph shows as a line break.
- **In a code block,** and any other fence, the lines are kept as they are, empty ones included.
- **Between two items of a list,** an empty line ends the list: the items above and the items below are two lists, with the usual gap, and each further empty line adds one. A numbered list under it keeps the numbers as typed.
- **Between a table and its caption,** an empty line takes the caption away: the `Table:` line is an ordinary paragraph, with the editor's hint, then the usual gap, then a table without a name. Inside a table, an empty line ends it.
- **Inside a quote or a callout,** an empty line ends the card, as in Markdown. A `>` line with nothing after it is a line of the card, and shows as an empty line inside it.
- **Inside a section or any other `:::` container,** its body follows the same rule, and its opener and closer count as the blocks around the body: one empty line after the opener or before the closer is the usual gap, each further one adds a line. The toolbar's section (the opener, an empty line, the text, an empty line, the closer) looks as before.
- **Reading never writes.** Empty lines are shown, never added, taken out or moved by reading the note, and nothing computed is written. The PDF with real text, the picture and the print show them as the pane does.
- **In the editable pane,** each empty line that shows is a line the caret can be on: a click in its space, or ↓ at the end of the text above it (a paragraph, a title, an item…) and ↑ at the start of the text under it, puts it there, and ↑ and ↓ go on from line to line. Each key below is one step that Annuler takes back:
  - typing on an empty line starts a paragraph on that very line. Where the line right above it or right under it holds something, an empty line is written between them, so that the new paragraph is a block of its own and joins nothing;
  - Enter at the end of a paragraph writes one line end there: an empty line under the text, as in the editor, which stays a line break of the paragraph if text is typed on it;
  - Enter on an empty line writes one more empty line, and the caret goes down onto it;
  - Backspace on an empty line takes it out, and the caret goes to the end of the line above: the empty line above, or the text of the block above when it is one, as a paragraph, a title or an item.
- **A block that moves** (Monter, Descendre or a drag) takes no empty line with it. Where it leaves, the larger of the two gaps around it stays between its neighbours (the gap under it when they are as large), and the smaller one goes; where neither gap has an empty line, the neighbours get one, so that they never join. Where it lands, it is written with one empty line between it and the block it goes next to, and the gap that was there stays on its other side.
- **A line or an item that moves** (its own handle in the pane) is one line of a paragraph, or one item of a list with the items indented under it and the lines that go on with its text. It keeps its kind: a line joins a paragraph, between two of its lines or at its top or bottom, and an item joins a list, from as deep as the item under it to one level deeper than the item above, its own items keeping their depth under it. Between two blocks, either stands alone, a paragraph of one line or a list of one item at the first level, with the empty lines of a block that moves. A line never goes into a list, nor an item into a paragraph. Its text moves as typed but for an item's indent: its mark, its number and its box go with it, and a numbered list is not renumbered. The paragraph or the list it leaves keeps its other lines or items as they were; a paragraph of one line, or a list whose first item holds all the others, moves as its block. Nothing is written when the note would then read otherwise, as two parts joining, a table appearing, or an item's own items going past the eighth level, where they would show beside it.

**Galleries.** Consecutive lines made only of picture embeds and spaces form one gallery, shown side by side as a mosaic in which no picture is ever hidden (NoteePictureCollage, docs/design/pane-pictures.md). Audio and file embeds take a row each.

### 4.3 Inline

```
inline   = { escape | code | formula | ref | idir | image | link | autolink | emph | arrow | char }
escape   = "\" apunct
code     = BT{n} … BT{n}         (* closed by the next run of exactly n backticks on the line; otherwise literal *)
formula  = "${" source "}"       (* braces balanced, strings skipped, same line *)
ref      = "$" name { "." name | "[" digit {digit} "]" }   (* "." continues only before a letter or "_" *)
idir     = ":" dname label [ attrs ]                        (* the label is required inline *)
label    = "[" inline "]"        (* same line; balanced [ ] inside; \] escapes; nothing between the name and "[" *)
attrs    = "{" ws* [ attr { ws+ attr } ] ws* "}"           (* same line; nothing between "]" and "{" inline *)
image    = "![" text "](" dest ")" [ attrs ]                (* an embed (4.14); a picture reads w, align, crop, rot and ratio in its attrs, a video w and align, a sound or a file keeps them and ignores them *)
link     = "[" inline "](" dest ")" [ attrs ]               (* no link inside a link; attrs kept and ignored in v1 *)
dest     = no whitespace, parentheses balanced: a storage name, https://…, mailto:…, later note:<uuid>
autolink = ( "https://" | "http://" ) { non-ws, not "<" }  (* not right after a letter or digit *)
emph     = "*" inline "*" | "**" inline "**" | "***" inline "***" | "~~" inline "~~"
arrow    = "->" with ws or the line edge on each side, shown as →
```

**Trigger rule for an inline directive.** All four must hold:
1. the `:` is at the line start, or after a character that is not a letter, a digit, `:` or `\`;
2. a dname follows it immediately;
3. `[` follows the name immediately;
4. that `[` has its matching `]` on the same line.

So `10:30`, `https://`, `Note: voir`, `:smile:`, `a::b[1]`, `Note:red[x]` and `:-)` stay text.

**Where an autolink ends** (GFM §6.9, plus quotes):
1. It ends at whitespace or `<`.
2. Then, repeatedly, it drops a final `? ! . , : * _ ~ ;`, a final `» ” ’ ' "`, and a final `)` while the link holds more `)` than `(`.

Checked in ghcheck/final.out (B01, N09b, par):
- `(voir https://example.com/horaires)` links to …/horaires;
- `«https://example.com»` links to https://example.com;
- `https://ex.com/x_(y)` keeps its `)`.

**Emphasis** (rule R5 in 4.6):
- A `*` run can open only before a non-space that is not `)`, `]` or `}`, and only when not preceded by a letter or digit.
- It can close only after a non-space that is not `(`, `[` or `{`, and only when not followed by a letter or digit.
- So « Fraises (*) et cerises (*) » stays as typed. A glob such as `src/*.kt et test/*.kt` still pairs, as on GitHub: write `\*` or put it in backticks.

### 4.4 Attributes and value kinds

```
attr   = name [ ws* "=" ws* [ value ] ]      (* a name alone is a flag *)
       | ( "#" | "." ) word                  (* reserved for later: kept, ignored, a warning dot *)
value  = "${" source "}" | token
token  = 1*( string | bchar )                (* not starting with "=" *)
bchar  = any character except ws, " “ ” « » { } `
```

**What a value is:**
- **Empty.** `name=` followed by `}`, or by ws and then a word of the form `name=`, is an empty value. So `{nom=}` is an empty `nom`, and `{nom= prenom=Jean}` is an empty `nom` plus `prenom=Jean`.
- **A token is one of three kinds:**
  - **text** (quoted): exactly one string, `"…"`, `“…”`, `”…”` or `«…»`. It is always text, and nothing inside it is interpolated;
  - **bare**: no string in it. Its type is guessed (below);
  - **list**: strings and bare characters mixed, as in `"Super U",marché`. Only a list setting reads it (`options=`). As a field value, it is a card « guillemets au milieu de la valeur de nom ».
- **`${…}`** is computed.

**Guessing a bare value's type.** It is `true` or `false` (any case) for yes/no, a `number` (4.1) for a number, and text for anything else.
- **This list is frozen forever.** `2026-11-03`, `10:30` and `20%` are text in v1 and stay text in every later version. A date field needs `-date`.

**Backslashes and characters:**
- In the braces of a line directive, a fence line or a caption, a `\` outside strings is a plain character: `{d=D:\}` and `{d=C:\Users\Moi}` work. Inline attributes follow the inline escape rule; the only ones defined in v1 are a picture's and a video's (4.14), whose values never hold a `\`.
- `'`, `=` (after the first character), `<`, `>`, `:`, `/`, `?`, `&` and `%` are ordinary characters in a bare value: `{lieu=l'école}` and `{url=https://ex.com/?id=3}` work (checked, F5 and final.out).

**Malformed or extra:**
- A malformed `{…}` makes a line directive a card (4.2). After an inline directive, an image or a link, it stays as text after it.
- An attribute name holds letters, digits and `_` only: `nb-personnes=3` gives a card that says why.
- A value with a space in it, written bare (`{nom=Jean Paul}`), is the value `Jean` plus an ignored flag `Paul`. The field shows a warning naming the word: « Paul ignoré : écrire "Jean Paul" ».

### 4.5 Linear time, the pre-pass and depth caps

**Blocks: one forward pass per note.**
- The fence-closer table is built once from the end. Open containers sit on a stack.
- Classifying a line costs O(its length). The pass is iterative.
- Checked in ghcheck/final.out: 8 patterns (never-closed fences and `:::`, pairs, mismatched colons, stray closers, nesting, a 4-backtick fence around a 3-backtick one) each take 3.9 to 4.2 times as long for 4 times as many lines.

**Inline: one pre-pass per line, then one scan.** The pre-pass, in this order:
1. Mark escapes: `\` before ASCII punctuation, or before a closing quote inside a string.
2. Pair backtick runs of equal length into code spans.
3. Build the backward tables: the next closing quote of each class (`" “ ”` and `»`), and the next whitespace.
4. Pair `{ }` with a stack, outside code spans. While a brace is open, a string is skipped in one step. A closed `{…}` right after `$` or `]` is opaque.
5. Pair `[ ]` and `( )` with two stacks, outside code spans and opaque regions.

After that, every "does this close on the line?" question is a table lookup. Checked: 14 adversarial patterns from 32k to 256k repetitions take 1.9 to 2.2 times as long per doubling (draft_timing.out). 8 more patterns take 3.9 to 4.3 times as long for 4 times the input (break2.out §13). 20,000 random inputs gave 0 crashes (draft_fuzz.out).

**Depth caps.** They are part of the grammar, not an implementation detail. Today the pane is parsed under `catch (e: Exception)` (CompositionViewModel.kt:228 at 1d3863c). That does not catch a JVM StackOverflowError, and Kotlin/Native cannot catch a stack overflow at all.

| what | cap | past the cap |
|---|---|---|
| `:::` containers | 8 | the opener is a card « trop imbriqué » |
| list nesting | 8 | deeper items show at level 8 |
| labels and links inside labels | 8 | text |
| formulas (parentheses, `not`, `-`, `^`, lists, calls) | 64 | #SYNTAX « trop imbriqué » (checked, F4) |
| an API's JSON answer | 64 | an error card « réponse trop imbriquée », found by a linear scan before parsing |

- **Iterative parts.** The order in which names are computed is found iteratively (Kahn's algorithm), so a chain of 10,000 fields cannot overflow either.
- **Required tests.** Every recursive function in the parser and the evaluator must have a test with 3000 levels of input.

**Known limit (low, not fixed in v1).** The pre-pass pairs braces on the whole line, and backticks before braces. Two consequences:
- In « Ensemble { "le total est ${t}" », the open `{` hides the formula.
- In ``${if(fait, "`", "")} puis `code` ``, the later code span is lost.

The fix would be one left-to-right scan where the leftmost opener wins. It is in the open points (section 2).

### 4.6 Precedence, ambiguities and deliberate divergences

- **R1.** Blocks before inline.
- **R2.** Nothing is parsed inside fences and code spans. Inside `${…}`, only the formula grammar applies. Inside `{…}`, only the attribute grammar. Inside `[label]`, inline content.
- **R3.** Inline runs left to right. At each position, the first construct in this order that can start AND finish on the line wins: escape, code, formula, ref, idir, image, link, autolink, emphasis delimiter, arrow. Otherwise the character is text.
- **R4.** "Can finish" is a lookup in the pre-pass tables. There is no backtracking: a construct that cannot finish emits its first character as text.
- **R5. Emphasis.**
  - The markers are `*`, `**`, `***` and `~~`. `_` is never one. Four or more `*`, a single `~` and `~~~` are literal.
  - Openers and closers follow 4.3.
  - A closer pairs with the closest open opener of its kind, and the openers in between become text. CommonMark's openers_bottom per kind keeps this linear.
  - The line, a link's text and a directive label are scopes, and emphasis never crosses one.
  - Checked: `*a **b*** c` gives em(a strong(b)) c, `***x***` gives strong(em(x)), and `****x****` stays literal.
- **R6. Formulas are atomic.** `:red[a ${b]} c]` is a red label holding the formula `b]` (#SYNTAX), then « c ».

| input | result | rule |
|---|---|---|
| `C# rocks`, `#tag`, `et/ou le 03/11/2026`, `x \| y` | text | 4.2 |
| `\| a \| b \|` with no delimiter row under it | a paragraph, as typed (GFM) | 4.2 |
| `Texte` then `---` | a paragraph, then a divider | 4.2 |
| `- - -`, `* * *`, `—-` | dividers | 4.2 |
| `####### sept`, `2026. Une année`, `-5 € de réduc`, `+ de 50 personnes` | paragraphs | 4.2 |
| `~~~ Fin ~~~`, `~~~~~~~~~~` | text | 4.2 |
| ```` ```npm install``` puis relancer ```` | a paragraph with inline code | 4.2 |
| ```` ```kotlin ```` with no closer below | a red card, then the lines read as usual | 4.2 |
| `$5`, `US$ 10`, `5 $`, `12,50 €` | text | `$` needs a letter, `_` or `{` after it |
| `il reste $reste.` | a value, then "." | "." continues only before a letter |
| `Note:red[x]`, `:smile:`, `10:30`, `a::b[1]`, `:-)` | text | trigger rule |
| `<red::urgent>`, `Map<K::V>`, `a < b` | text | `<` has no meaning in Notee |
| `[voir](a b)` | text | a destination has no spaces |
| `(voir https://ex.com/h)` | a link to https://ex.com/h | 4.3 |
| `{a, b}` in a sentence | text | braces mean something only after `$`, `]`, a directive name or a caption |
| `${if(fait, "}", "")}`, `${if(fait, «}», “x”)}` | one formula each | strings skipped |
| `> [!note]- Plié` | a callout titled « Plié », not folded | 4.15 |

**Deliberate divergences from CommonMark and GFM.** Pasted Markdown mostly works, but not always identically:
- no setext headings;
- block markers in column 0 (CommonMark allows 3 spaces);
- 7 or more `#` is a paragraph, as in CommonMark;
- ordered markers have 1 to 3 digits (CommonMark allows 9);
- no `+` bullets and no `~~~` fences;
- an unclosed fence is a one-line card, not a run to the end (CommonMark §4.5);
- `_` is never emphasis, and `*` never makes emphasis inside a word or next to a bracket;
- inline constructs end at the line end;
- a newline inside a paragraph is a visible line break;
- blocks interrupt paragraphs;
- a quote has no lazy continuation: the first line without `>` ends it, so `> a` then `| b` is a quote, then a paragraph (GitHub puts `| b` in the quote);
- quotes and list items hold inline content only;
- no reference-style links, raw HTML or indented code blocks.

### 4.7 Formulas

```
expr    = or
or      = and { "or" and }                           (* 1, lowest *)
and     = not { "and" not }                          (* 2 *)
not     = "not" not | cmp                            (* 3 *)
cmp     = add [ ( "==" | "!=" | "<" | "<=" | ">" | ">=" ) add ]   (* 4, no chaining *)
add     = mul { ( "+" | "-" ) mul }                  (* 5 *)
mul     = neg { ( "*" | "/" | "%" ) neg }            (* 6 *)
neg     = "-" neg | pow                              (* 7: -2^2 = -4 *)
pow     = post [ "^" neg ]                           (* 8, right-associative: 2^3^2 = 512 *)
post    = ( name "(" [ expr { "," expr } ] ")" | prim ) { "." name | "[" expr "]" }
prim    = fnum | string | "true" | "false" | "[" [ expr { "," expr } ] "]" | [ "$" ] name | "(" expr ")"
```

**Writing formulas**
- Keywords and function names ignore case. Strings come in the classes of 4.1.
- **Decimal comma.** A `,` directly between two digits is #SYNTAX « 1,5 : virgule décimale ? écrire 1.5, ou 1, 5 pour deux nombres ». `${round(total * 1,2)}`, `max([1,5, 2])` and `[8,12,16]` therefore give a chip instead of a silently wrong value. Write `[8, 12, 16]`, as the toolbar and the graph template do.
- **`$` inside a formula.** A `$` just before a name is ignored, so `${$budget * 2}` and `y: $courses.total` work.

**Functions.**
- They come from a closed list: sum, avg, min, max, count, round, abs, floor, ceil, if, len, upper, lower.
- A call is a name followed by `(`, so a function added later can never hide a note's own name. An unknown function gives #NOM?.
- `if(c, a, b)`, `and` and `or` evaluate only the branch they need, so `${if(nb == 0, 0, total / nb)}` gives 0 (checked, F6).

**Resolution.**
- In a table cell, the same row's columns come first, then the note's names.
- The note's names are fields (`::var`), tables (`Table:`), APIs (```` ```api name ````) and linked notes (`::note`, 4.18).
- There is one namespace per note. A second definition of a name gives an error chip there.

**Paths.**
- `courses.total` is the Total column as a list. `meteo.hourly.time` is a JSON path. `a[0]` indexes a list.
- `x["1h"]` reads any object key, such as `meteo.rain["1h"]` or `x["current-weather"]`.
- `.key` on a list of objects gives the list of that key, as a column does: `repos.stargazers_count` plots GitHub's /user/repos.

**Empty values.**
- An empty cell or an empty field value is empty. Arithmetic on it gives empty, and it shows as nothing.
- `sum`, `avg`, `min`, `max` and `count` skip empty items; `len` counts every item. Checked, F7.

**Display.** The pane uses a decimal comma.
- A number typed in a cell shows as typed, with a comma: 1.20 shows 1,20.
- A computed value, from `$`, `${}`, a `=` cell or an API, shows:
  - no decimals when it is whole: 80, 1200;
  - all its decimals when it has 3 to 6 in its shortest form: 0,055, 45,7797;
  - otherwise 2 decimals: 64,80, 11,40, 0,33, 0,30 for 0.1+0.2.
  - `round(x, n)` shows n.
  - Checked: N13b in ghcheck/final.out.
- Numbers in prose are text and show as typed.

**Errors** are chips in place: #NOM? (« rest ? »), #CYCLE, #DIV/0, #TYPE, #SYNTAX. A #TYPE chip names the value that is not a number: « 1.20 € n'est pas un nombre : mettre € dans l'en-tête ».

There are no loops, no assignment outside `::var` and no network access.

### 4.8 Registry, v1

| placement | names | body |
|---|---|---|
| inline `:x[..]{..}` | `red` `green` `blue` (text colour), `hl` (highlight), `u` (underline) | the label is Markdown |
| line `::x[..]{..}` | `var` (field), `notee` (version marker), `note` (linked note, M9) | none |
| block `:::x[..]{..}` | `details` (collapsible section), flag `open` | Markdown |
| fence ```` ```x ```` | `graph`, `graph-line`, `graph-bar`, `graph-pie`, `api` | raw: `x:`/`y:` lines, or an HTTP request |
| reserved fence roots | `graph-…`, `api-…`, `data-…`, `form-…` | code, with a hint, until registered |

### 4.9 Names in the text

- Field names, `Table:` names, API names and column names share one namespace per note, compared ignoring case.
- A name defined twice gives an error chip on the second definition.
- A note reads the values of another note through `::note` (4.18), one note deep.

### 4.10 Fields: `::var[-levels][label]{name=value settings}`

**Levels.** All are optional, in any order, at most one of each list:
- the mode: `edit`, `ro` or `hide`;
- the type: `str`, `num`, `int`, `bool` or `choice` (`date` later).

The toolbar writes `var-<mode>-<type>`. An unknown level is ignored and gets a warning dot.

**The field** is the first `name=value` attribute. The other attributes are settings: `options=` in v1, and later `min=`, `max=`, `step=` and `unit=`.
- A setting never defines a value, so a new setting can never collide with a field's name.
- The toolbar writes the field first. The editor warns when the first key is a known setting.

**Type and mode.**
- **Type:**
  - an explicit type level wins;
  - otherwise `options=` gives a choice, a quoted value gives text, and a bare value is guessed (4.4).
- **Mode:**
  - a `${…}` value is computed and always read-only. A `-edit` level on it is ignored, with a warning dot;
  - `-ro` shows a literal value read-only;
  - `-hide` shows nothing, but the value can still be used.

**The label** is inline content. Without one, the label is the name.

**Choices.**
- `options=` is a comma list. Each item is trimmed, and an item with a space or a comma is quoted on its own: `options=marché,supérette`, `options="Super U","Marché bio"`, `options="0,5 L","1 L","1,5 L"` (checked).
- A value that is not in the list is kept and shown with a warning.

**Write-back.** The pane writes in place of the value token only, through NoteEditorSession.edit (4.17).

| type | written | never written |
|---|---|---|
| num | the number, with the separator the old token had: `12,50` + 13.5 writes `13,5`; `80` + 12,5 writes `12.5` | empty or not a number: the box keeps its text with a red outline |
| int | digits: `4` | 4,5, or empty |
| bool | `true` or `false` | |
| str, choice | bare if that reads back as the same text of the same type; otherwise quoted, keeping the old quote marks, with `\` before a backslash and before each closing mark of its class. A line break becomes a space. | |
| `${…}` (computed) | | never written |
| task box | `x` or a space inside `[ ]` | |

**Rules every write-back follows** (checked: ghcheck/final.out §W, and 140 round trips with 0 failures, 28 inputs from 5 starts):
- `{nom=Paul}` + 80 writes `"80"`, so the field stays text.
- `{cp=06000}` + 63000 writes `"63000"`, so a postal code stays text.
- `{nom=“Jean Paul”}` + Marie writes `“Marie”`.
- `{budget=80}` + an empty box writes nothing.
- Text pasted with a line break (« 12 rue X⏎63000 Clermont ») is written on one line.
- The checked round trips are final_proto.py:466-468: 28 inputs, among them `%22`, `\"`, `$abc`, `${x}`, `a } b`, `a”}b`, `a»}b`, `D:\`, `l'école`, `a=b`, `n= m=1` and a backtick. Each started from bare, `"…"`, `“…”`, `«…»` and `-str` values.
- Test 129 runs NoteDataLossTest.kt:26's 15 inputs (`%22` and `\"` among them) and the other 10 named above, from the same 5 starts: 125 cases.

These backslash escapes replace the percent escapes of CompositionViewModel.kt:449-456 (escapeVariableValue and unescapeVariableValue at 1d3863c). They go in the same commit as the new writer. Nothing decodes a percent escape: `%22` in a value is the three characters `%22`.

### 4.11 Tables

**Caption**
- A caption line directly above the header names the table. Write `Table: <caption>`, with any case and with spaces allowed before the `:`.
- The name is slug(caption text, without a trailing `{attrs}`). `Table: Courses (€)` and `Table : courses {sort=total}` both give `courses`.
- The caption text shows above the table.
- A caption line anywhere else is ordinary text. The editor hints when a blank line separates it from a table.
- A caption whose slug is empty gives an unnamed table and a warning. A trailing `{attrs}` is parsed and kept; v1 defines none.

**Column names**
- Each column is named slug(header text without its trailing `{attrs}`, see Colours below). `Qté` gives `qté`, `Prix (€)` gives `prix`, `2025` gives `_2025`.
- When two headers of one table would get the same name, both keep their `(…)` part: `Prix (HT)` and `Prix (TTC)` give `prix_ht` and `prix_ttc`.
- A name that is still repeated, empty (`%`, `€`) or reserved (`Or`, `Not`) gives a warning on that header and no name.
- The editor hints when a number in a cell formula equals one of the table's headers: « 2025 est un nombre ; la colonne s'écrit _2025 ».
- Checked: N04a, N04c and N04e in ghcheck/final.out.

**Cells**
- A cell whose first character is `=` holds a formula. The same row's columns come first in it.
- A cell that is exactly a `number` (4.1) is a number: `1.20` and `1,20` both are.
- An empty cell is empty (4.7).
- Any other cell is inline content, and text in arithmetic gives #TYPE naming the cell.
- `\|` is a pipe inside a cell, and `\=` at the start of a cell is a literal `=`.

**Colours**
- A cell may end with a `{…}` group, after a space, or be that group alone: `| Musée {bg=green} |`, `| {bg=red} |`. A header cell too.
- `bg` names the cell's background, with the names of the text colours (4.8): `red`, `green` and `blue`. Names and keys are read in any case.
- The group is the cell's own part, not its text. A formula, a column list, a column's name, a copy of the values and the cell with the focus never see it: `=sum(t.prix) {bg=green}` is a formula, and `Prix {bg=blue}` names `prix`.
- A `{` right after a character starts no group: `${x}`, `a{bg=red}` and `:red[x]{}` are text. A `{…}` that is not attributes, as `{2026}`, is text too.
- What does not read is kept and ignored, with the warning dot: a name not known (`bg=yellow`), a key not known, a flag (`{bg}`), a second `bg` (the first is read), a `#word` or a `.word`.
- The pane draws a soft tint of the colour under the cell's own text, a header and a formula cell included, in both themes. The JPG and PDF exports draw it too.
- **Writing.** « Couleur » in the selection's menu, in the menu of a cell outside the selection (that cell alone), and in the « Ligne » and « Colonne » sub-menus (the column with its header), offers the colours as dots and « Aucune ». Each is one step that Annuler takes back, and rewrites only the `bg` key of each cell, its text, its spaces and its other keys as typed. « Aucune » takes the key out, and the group when nothing is left in it. Typing, clearing or cutting a cell writes its text and keeps its group. Cells copied and pasted inside the app take their colours with them; a paste of text from another app keeps the colours of the cells it lands on.

**Column lists.** `courses.total` is the list of the Total column, computed cells included, footer rows excluded.

**Totals row (footer).**
- A row is a footer when one of its cells, in column C, holds a formula that reads `<this table's name>.C`. An example is `| **Total** | =sum(t.prix) |` in the Prix column of table `t`.
- A footer row is left out of all that table's column lists, and is computed after them. It shows like any other row.
- A formula reading another column (`=prix / sum(t.prix)` in a Part column) does not make a footer. Checked: N05b in break2.out, where the shares show 0,25 and 0,75 and the footer shows 8.

**Alignment** comes from the delimiter row. On a phone, a wide table scrolls sideways.

### 4.12 Graphs: ```` ```graph-bar Title ````

- `graph` with no level is `graph-line`. The rest of the fence line is the title, without a trailing `{attrs}`.
- **Settings,** in the trailing `{attrs}` of the fence line (4.2), as `{height=200 colors=violet,blue}`. Names are read in any case, and the first one that has a value is used.
  - `height` is how high the drawing is, in dp, a number. The default is 300. A number below 120 or above 600 draws at 120 or 600, and a value that is no number draws at 300.
  - `colors` is a list setting, read as `options=` is (4.10): one colour name per series, in the order of the `y:` lines. For a pie, one per slice. The names are `orange`, `blue`, `gold`, `green`, `violet`, `pink`, `teal` and `red`, in any case.
  - A series that `colors` names no colour for, or names an unknown one for, keeps the colour of its rank. These are the names above in that order. Past the eighth series, the app picks colours that stand apart.
  - Any other setting is kept and ignored.
- **The settings panel** of the rendered pane writes the kind, the title, `height` and `colors`. Each change rewrites only its own part of the fence line (4.17), and nothing below the fence line is written.
  - The kind rewrites only the fence word, as `graph-bar`.
  - The title rewrites only the text between the fence word and the settings. A line break becomes a space. A title with a backtick, or one that would read as settings, is not written.
  - A setting rewrites only its value. A missing setting is added at the end of the braces, and missing braces at the end of the line.
  - Naming the colour of series n also writes the colour each series before it has, so that they keep it.
- In the body, `x:` and `y:` lines (any case) hold formulas: a table column, a list or an API path. Write one `y:` line per series. A series is named after the last part of its formula. Blank lines are ignored. Any other line is an error chip inside the box.
- **Reading the lines.** A space before the `:` is allowed, as in `Table :` (principle 9). The first `x:` line is the one used.
- **How it shows.**
  - When every x item is a number, x is a number axis. Otherwise the points sit at equal steps in list order, each labelled with its item: a string without its quotes, a number as 4.7 shows it.
  - Each `y:` line is one series in its own colour, paired with the x items by rank. A literal list has no name, so its legend entry shows its colour only.
- Errors are chips inside the graph box, never an empty pane. The box draws every series it can read.
  - A `y:` item that is not a number gives #TYPE « a n'est pas un nombre », and that series is not drawn.
  - When x and a y list differ in length, the points past the shorter one are not drawn, and a chip names both lengths: « x: 3 éléments, y: 2 ».
  - A second `x:` line gives « une seule ligne x: ».
  - A graph with no `y:` line, or a graph-line or graph-bar with no `x:` line, gives « aucune ligne y: » or « aucune ligne x: ».
  - Any other line gives « x: ou y: attendu : » followed by the line.
- **Milestones** (graph option B, section 12). The rules above are v1, and M1 builds a subset of them:
  - M1 draws ```` ```graph ````, ```` ```graph-line ```` and ```` ```graph-bar ```` fences with the existing line renderer, so a graph-bar shows its points joined by a line until M5 draws bars.
  - M1 does not register ```` ```graph-pie ````. Until M5, such a fence is a code block, shown as typed, with the reserved-root hint of 4.2 « composant Notee inconnu (version plus récente ?) ».
  - In M1, `x:` and `y:` hold only literal lists, as a formula writes them (4.7): `y:` items are numbers, `x:` items numbers or strings. `[8,12,16]` gives 4.7's #SYNTAX chip « virgule décimale ? » (test 143), and a list never closed gives #SYNTAX « [ jamais fermé ». A column, an API path or any other formula gives the chip « liste attendue, comme [8, 12, 16] » until M4 reads formulas.
  - `@graph-xy{…}` is not read at any milestone: it is a paragraph, as typed (8.7).
  - **M5** draws a graph-bar as bars and registers graph-pie.
    - Bars: one group per x item, labelled with the item (a number as 4.7 shows it, even when every x is a number). A group holds one bar per `y:` series, side by side, in the series' colours. The y axis always holds 0, and a negative number hangs below it.
    - Pie: `y:` lines and no `x:` line needed. The first `y:` line gives the slices clockwise from the top, and the `x:` items, when there is an `x:` line, label them in the legend. A second `y:` line is not drawn. A negative number gets no slice and a chip « nombre négatif, pas de part : -2 » (English "negative number, no slice: -2"). When the numbers above 0 add up to nothing, the chip « aucune part à dessiner » ("no slice to draw") shows and no disc is drawn.

### 4.13 API: ```` ```api name ````

```
fenceline = "```api" ws+ name [ ws+ attrs ]
request   = "GET" ws+ "https://" host [ ":" port ] [ rest ] EOL { header EOL | blank EOL }
host      = 1*( aletter | digit | "-" | "." )      (* typed literally: no ${…}, no {{…}}, no "@", no "\" *)
port      = digit{1..5}
rest      = ( "/" | "?" | "#" ) { non-ws }          (* path, query, fragment: ${…} and {{key}} allowed *)
header    = hname ":" ws* hvalue                     hname = aletter { aletter | digit | "-" }
```

**The request**
- The rest of the fence line is the API's name, a single `name`. ```` ```api Météo Clermont ```` gives an error card « nom attendu ». Later settings such as `{every=1h}` go in the trailing attributes.
- **The host ends at `/`, `?`, `#`, `:port` or the line end.** Anything else gives an error card « GET https://<site>/… attendu ».
  - So `GET https://api.github.com${chemin}` and `GET https://api.github.com@evil.example/user` are error cards. A filled-in value can never extend the host, which is where the key is sent (checked, F1).
  - `http://` gives the card « https seulement ».

**Filling in**
- Only `${…}` and `{{key}}` are filled in, in **one left-to-right pass**. Text that was filled in is never scanned again, so a `${champ}` whose value is `{{github}}` sends those 10 characters, not the key.
- A bare `$name` stays literal, so `?$top=10&$filter=…` works (OData). The editor marks a `$name` that names one of the note's values, with the hint « écrire ${ville} ».
- In the path and query, a filled-in value is URL-encoded.
- In a header value, it is inserted as is, except that a value holding CR, LF or another control character gives an error card. A value read from another API can therefore not forge a header.
- **Keys.**
  - `{{key}}` is a secret from this device's vault. It is bound to one host, compared exactly (lowercase) with the request's host.
  - A key used for another host gives the card « clé github liée à api.github.com ».
  - A missing key gives the card « clé github à saisir sur cet appareil ».
  - `{{name}}` outside an api body is text.

**Reading the answer**
- `$name.path` reads the JSON of the last cached answer on this device. Before any fetch, a value shows « … ».
- **v1 limits (accepted):** refresh on ↻ only, a local cache, GET only, https only, 10 s, 1 MB, and 64 levels of JSON nesting.

### 4.14 Attachments: `![légende](nom.ext)`

- The Media button writes `![légende](<storage name>)`. The storage name is already `<random uuid>.<ext>` (FileStorageManager.kt:18-23), and a device path never goes into the note.
- **By extension**, in any case:
  - jpg, jpeg, png, heic, webp and gif show a picture;
  - mp3, wav, m4a and aac show an audio player;
  - mp4, m4v, mov, webm, mkv and avi show a video player;
  - anything else shows a file chip that opens the file.
- **In the code.** FileType.fromExtension (TagCode.kt:93-97 at 1d3863c) knows jpg, jpeg and png (a picture) and mp3 and wav (audio), compared exactly. M6 adds heic, webp, gif, m4a and aac, and makes it ignore case; the video lot adds the six of a video (docs/design/video.md). It moves to a file of its own when TagCode.kt is deleted in M1.
- Consecutive picture-only lines form one gallery (4.2).
- A file not yet on this device shows « fichier absent de cet appareil » with the alt text. With Google Drive connected the pane says instead where Drive stands: « Arrive de Google Drive… », « N'a pas pu venir de Google Drive » with « Réessayer », or « Pas encore sur Google Drive : il arrivera dès qu'il y sera ».
- An `https://` image shows as a link in v1, because Coil's network module was removed (31de040).
- A `{…}` right after a link, a sound or a file is parsed, kept and ignored in v1, with a warning dot. That reserves it for later without changing a note written in v1.

**A picture's size, alignment, crop and rotation.** The `{…}` right after a picture says how it shows. The stored file is never changed: another device shows the same, because it is in the text.

```
![Reçu](a7e2….jpg){w=60% align=center crop=10,5,80,90 rot=90}
```

- `w`: the width, in percent of the pane's width, 5 to 100, as `60%`, `62.5%` or `60`. A percentage, not pixels, so that the same note fits a phone and a wide window.
- `align`: `left`, `center` or `right`, in any case.
- `crop`: the left, top, width and height of the part that shows, in percent of the whole picture, four numbers apart by commas, as `10,5,80,90`. The part is not empty and stays inside the picture.
- `rot`: `90`, `180` or `270`, a quarter turn clockwise each, applied before the crop: the crop is of the turned picture. `0` is the picture as it is.
- `ratio`: `original`, in any case: the file's own proportions, nothing of it cut but what `crop` says. Added on 13 November 2026, additive: an app that does not know it keeps it and ignores it with the warning dot, and shows the picture as it would without it. No other value reads yet (`ratio=16:9` is kept and ignored, with the dot), so that a fixed shape can come later under the same key. Pinned by the app's tests (NoteePictureTest, NoteeMosaicLayoutTest, PictureLargeViewTest), not yet by numbered cases of section 11.
- A number is digits, with a point before decimals. Names are compared in any case (4.4); a string value, `w="60%"`, reads as the same text.
- **Without a key** the picture shows as before: in a frame of 16:9 across the pane, filled from its middle. **With one that reads**, a picture alone on its line shows whole at the proportions of its part, `w` of the pane wide (all of it without `w`), on the side `align` says (the left without it).
- **What does not read** is kept and ignored, with the warning dot: a key not known (`width=50%`), a value that does not read or is out of range (`w=3%`, `rot=45`, `crop=50,0,60,100`), a name alone (`{w}`), a key written again (the first is read), a `#word` or a `.word`. The keys that read still apply. The order of the keys as written is kept: the app only ever rewrites the one key it changes, or removes the whole `{…}` (« Réinitialiser »).
- **In a gallery** (4.2), `crop` and `rot` apply to each picture, each filling its tile from the middle of its part; `w`, `align` and `ratio` are read on the first picture and apply to the whole gallery. On another picture they are ignored, without a dot. Without `ratio` the gallery is a mosaic whose tiles keep shapes between 1:2 and 2:1 and rows between 22 % and 55 % of its width high, so a panorama or a tall screenshot shows its middle. With `ratio=original` it is rows as wide as the gallery, the pictures of a row as high as each other and each as wide as its proportions want (its turn counted, its crop not), two or three to a row (two on a phone), in the note's order: no picture is cut. Reordering a gallery keeps `w`, `align` and `ratio` on whichever picture comes first.
- **A sound or a file** ignores the group, with the warning dot. **A picture not on this device** shows as such, its keys kept; only a key that does not read gives the dot.
- **The JPG and PDF exports** draw each picture as the pane does.
- **Decoding.** A picture is decoded near the size it shows at: its width, or its tile, over the share its crop keeps, never the whole file of a large photo.

**A video** shows as a player: a frame at the video's proportions with its first picture where the device can give one, a play button, the position and the length, and a button that shows it full window. One video or sound plays at a time, and it stops when its note is left. A video is never part of a gallery: it ends the one before it.

- It reads `w` and `align` as a picture alone on its line does. `crop`, `rot` and `ratio` are kept and ignored, with the warning dot, as is any key that does not read: a video always shows whole at its proportions.
- A video not on this device shows « fichier absent de cet appareil » with the alt text, as a picture does.
- The JPG and PDF exports draw a video as its first picture, with a play mark and its caption.

### 4.15 Callouts and collapsible sections

**Callouts.** A quote card whose first line is `[!type]`, optionally followed by `+` or `-` and a title.
- **Types.** The type ignores case. v1 knows GitHub's five: note, tip, important, warning, caution. An unknown type is drawn as note, Obsidian's rule.
- **Title and folding.**
  - With no title, the pane shows the type's French name.
  - `+` and `-` are accepted and ignored: folding belongs to `:::details`.
- **Content.** A callout holds inline lines only.
- **What the toolbar writes.** GitHub renders an alert only when `> [!NOTE]` is alone on its line (checked). So the toolbar writes the marker alone, and the text on the next lines.

**Collapsible sections.** `:::details[Titre]` … `:::`, with any blocks inside.
- `{open}` shows it open by default.
- Opening or closing it in the pane is device state, never written into the note.
- The collapsed-section button writes the opener, a blank line, the cursor, a blank line and `:::`.
- An unclosed `:::details` is a card, and its blocks show in place (4.2).

### 4.16 Version marker: `::notee{v=N}`

- It is valid only on the first line, after a BOM if there is one. A note without it is Notee 1.
- When N is above what the app supports:
  - a banner says « Cette note utilise une version plus récente de Noteelus »;
  - the pane's write-backs (fields, boxes) are turned off;
  - the editor still edits the text.
- A v1 app that does not know it shows it as a grey line.

### 4.17 Writing into the note

Every write by the app (a field, a box, a toolbar insert) follows these rules:
1. **The token is found again at write time,** in the current text, from where the parse saw it. The write happens only if what surrounds the token is unchanged. Offsets from an earlier parse are never applied blindly. M1's replaceVariableValueInCurrentNote already works this way, and it is kept.
2. **Only the token's range changes.**
   - Every byte outside it stays identical, line ends, BOM and constructs the app does not know included. This must be a unit test: it keeps an older app from causing Drive conflict copies.
   - The editor's cursor does not move (replaceKeepingSelection).
3. **New lines use the note's own line end** (the first one found, `\n` in a new note).
4. **Nothing computed is written,** and nothing is written into a note whose `::notee{v=N}` is too new.
5. **The kind, the quote marks and the decimal separator of a value never change** (4.10).

### 4.18 Linked notes: `::note[label]{name=<uuid>}`

```
notelink = "::note" [ label ] ws* "{" ws* name ws* "=" ws* uuid { ws+ attr } ws* "}" ws*
uuid     = 8 hex "-" 4 hex "-" 4 hex "-" 4 hex "-" 12 hex     (* any case; compared lowercase *)
```

**The line.**
- `note` is a line directive (4.8). The first `name=value` attribute is the link, as for `::var` (4.10): `annuel` is the name and the value is the other note's uuid (`NoteEntity.uuid`). Other attributes are settings. v1 defines none, so they are kept and ignored, with a warning dot.
- The name joins the note's one namespace (4.9). A field, a table, an api or a link with the same name gives the warning « déjà défini plus haut » on the second definition, which names nothing.
- No levels in v1. `note-…` levels are reserved for later: `::note-x` is a grey line.
- A note is found by its uuid, so a link survives a rename and Drive sync, which keeps uuids.
- **Cards**, each on its own line, the next line read as usual:
  - no `name=` attribute: « lien vers une note attendu : {nom=…} »;
  - a value that is not a uuid: « identifiant de note illisible : <value> »;
  - the note's own uuid: « une note ne se lie pas à elle-même ».

**What the pane shows.**
- A chip « ↗ <title> », with the other note's **current** title. A tap opens that note, in the editor and the pane, as a tab does.
- The label is what the chip shows when the note cannot be found. The label is never rewritten when the other note is renamed (principle 5), so the raw text may say an old name. The editor greys the uuid and keeps the label legible.
- **When the other note cannot be found** (deleted for good, or not yet synced to this device): a greyed chip « ↗ Budget annuel · absente de cet appareil », with the label. Every `$annuel.x` then gives #NOM? « annuel absente ».
- **When it is in the Corbeille** (`deletedAt` set): the greyed chip « ↗ Budget annuel · dans la corbeille », which a tap does not open: the Corbeille restores it. Its values are still read, since the note is still on the device. Once the Corbeille is emptied, it is absent.

**What `$annuel.<path>` reads.** The other note is computed on its own, as if it were open, and `annuel` stands for its names:
- **Fields**, of every mode: `$annuel.epargne`. A `-hide` field is read too, which is how a note shares a value without showing it. A computed field gives what it computes.
- **Tables and their columns**, as in the other note: `$annuel.depenses.total` is a column list, `${sum(annuel.depenses.total)}` its sum, and `annuel.depenses.total[0]` its first item.
- **Not its apis.** `$annuel.meteo` gives #NOM? « les api d'une autre note ne se lisent pas », and so does a value of the other note that reads one. Nothing fetches on behalf of another note, and keys stay bound to the note that asks.
- **Not its own links** (one note deep). A value of the other note that reads a third note gives #NOM? « annuel lit une autre note : non suivi ». A cycle (A links B, B links A, or A, B and C in a ring) is therefore impossible by construction. #CYCLE never comes from links.
- `$annuel` alone gives #TYPE « annuel est une note : écrire $annuel.nom ».
- A name the other note does not define gives #NOM? « annuel.epargn ? ».
- Links work wherever a value is read: `$…` and `${…}` in text, `=` cells, field formulas, and graph `x:` and `y:` lines (`y: annuel.depenses.total`).
- Nothing read from the other note is ever written into this one (4.17.4).

**Writing the link.**
- The toolbar has a button « Lier une note ». It opens a picker of the notes on this device: a search field over titles, and the notes under the explorer's folders. It leaves out the open note and the Corbeille. With no note clicked, the first note shown is the one linked.
- Choosing a note writes, at the cursor, with a blank line around it (principle 8), as one step that Annuler takes back: `::note[<title>]{<name>=<uuid>}`.
  - `<name>` is slug(title) (4.1), `note` when that is empty. When the note already defines that name, or it is a reserved word (4.1), it gets `_2`, `_3`, and so on: « Budget annuel » gives `budget_annuel`, and « Or » gives `or_2`.
  - In the title, `\`, `[` and `]` are written `\\`, `\[` and `\]`, so that the label closes where it should (the label counts its brackets), and a line break is written as a space.
- Nothing else writes a uuid. Typing one by hand works, but is never needed.

**When it recomputes.**
- The pane of the open note watches the rows of the notes it links to, by uuid. When one changes (an edit in another window, a Drive sync, a rename, the Corbeille), the open note's values are computed again, without the open note being edited.
- Each linked note is parsed and computed once per change of it, by `(uuid, updatedInstant)`, so a keystroke in the open note does not parse the linked notes again.
- Only the open note's links are watched. A note that is not open computes nothing.

**Cost limits.**
- At most 16 `::note` lines are followed per note. Past 16, each further line is a card « 16 notes liées au plus ».
- A linked note is parsed and computed once per change, linearly (4.5), with its own caps. One note deep keeps the total bounded: one note costs at most 17 parses.
- No network: a linked note's apis are not fetched.

**How it degrades.**
- **In an older Noteelus** (any build before M9): a grey line as typed, and `$annuel.epargne` as #NOM?. Nothing is lost, and writes into the note keep the line byte for byte (4.17.2).
- **In another Markdown viewer:** the line reads as typed, and its label says what it links to.
- **Import:** imported notes get new uuids, so a link to a note that was exported and imported again must be picked again. Drive sync keeps uuids, so links survive it.

**Registry entry** (section 7): name `note`; placement line; attributes: the link (a name and a uuid), with no settings in v1; renders as the chip above; the editor colours the uuid grey; degrades to a grey line; introduced in Notee 1, M9, additively, with no `::notee{v=2}`.

---

## 5. Escaping

**The rule.** A `\` before any ASCII punctuation makes that character literal, as in CommonMark and GFM. A backslash before anything else is a plain backslash.
- Useful: `\$budget`, `\:red[x]`, `\*`, `\[`, `\{`, `\#` and `\-` at a line start, `\>`, `\|` in a cell, `\=` at the start of a cell, `1\.` to keep a number as text, `\::var` to show a directive as typed.

**Already literal, no escape needed:**
- `$` not followed by a letter, `_` or `{`: `$5`, `US$ 10`, `5 $`;
- `:` not followed by a name and `[`: `10:30`, `https:`, `Note:`, `:smile:`, `:-)`;
- `_`, a mid-line `#`, `<`, `>`, `{a, b}`, `2*3*4`, `a->b`, `(*)`, `~~~`, `+ de`.

**Exceptions to the rule:**
- **Verbatim.** Code spans and fences take no escapes. Use a longer backtick run, or a 4-backtick fence.
- **Strings** (in attributes and formulas):
  - `\` before a backslash or before a closing mark of the string's class is an escape: `\"`, `\“`, `\”` in `"…"`, and `\»` in `«…»`;
  - any other `\` is plain: `"C:\Users"` reads `C:\Users`;
  - a `}` or a space inside a string needs nothing.
- **Directive braces.** In the braces of a line directive, a fence line or a caption, `\` outside strings is a plain character: `{d=D:\}`.
- **Labels.** `\]` is a literal bracket. Balanced brackets need nothing.
- **`{{name}}`** is a device secret only inside an api body. Everywhere else it is text.

---

## 6. How unknown or broken constructs degrade

### In Noteelus

| case | shown as |
|---|---|
| unknown inline `:foo[texte]{…}` | « texte » plain with a dotted underline; a tap says « :foo inconnu (version plus récente ?) » |
| unknown line `::foo[…]{…}` | a grey one-line card with the source |
| unknown block `:::foo` … `:::` | its body rendered normally, in a thin frame captioned « foo » |
| unknown fence word | a code block; under a reserved root (`data-…`), with a hint |
| known name, wrong placement | as unknown, plus a hint |
| unknown level, attribute, or reserved `#x` / `.x` | ignored, kept in the text, a warning dot |
| `::name` line that does not parse | a red one-line card with its text and the reason; the next line reads as usual |
| first attribute is a setting (`::var{options=a,b m=a}`) | the field is named `options`, with a warning |
| a bare value with a space (`{nom=Jean Paul}`) | the field `Jean`, with « Paul ignoré : écrire "Jean Paul" » |
| ```` ``` ```` with no closer anywhere below | a red one-line card « bloc ``` jamais fermé »; the next lines read as usual |
| `:::name` never closed | a red card on the opener; its blocks show in place |
| a `:::` closer with nothing to close | a red card « ::: sans ouverture » |
| deeper than a cap (4.5) | a card « trop imbriqué », #SYNTAX « trop imbriqué », or level 8 |
| `[`, `{`, `${`, `**`, `` ` `` or `:red[` not closed on the line | literal; the next line is never affected |
| header and `\|---\|` row with different cell counts | ordinary lines of a paragraph (GFM: not a table); the editor names the mismatch |
| a column with no usable name (`%`, `Or`, a repeat) | a warning on the header; the column has no name |
| formula error, `$inconnu` | a red chip in place (#NOM?, #CYCLE, #DIV/0, #TYPE, #SYNTAX), naming the value or the name |
| `1,5` inside a formula | #SYNTAX « virgule décimale ? écrire 1.5, ou 1, 5 pour deux nombres » |
| field value not in `options=` | kept, with a warning |
| `-edit` on a computed value | read-only, with a warning dot |
| API never fetched / key missing / key bound elsewhere | « … » / « clé github à saisir sur cet appareil » / « clé github liée à api.github.com » |
| API host not literal or not ending at `/ ? # :port`, name not a single name, control character in a filled-in header, http:// | an error card that names the problem |
| a directive fence line ending in `{…}` that is not valid attributes | the `{…}` stays in the title |
| attachment absent on this device | « fichier absent de cet appareil » plus the alt text |
| `::notee{v=N}` above what the app supports | a banner; pane write-backs off |

### In another Markdown viewer

These were checked with GitHub's renderer (`gh api markdown`, mode gfm and mode markdown) on synthetic notes, on 3 Nov 2026. Drive's preview (https://workspaceupdates.googleblog.com/2026/10/preview-edit-and-collaborate-on-Markdown-files-natively-across-Drive-and-Docs.html) was NOT checked.

- **Rendered as Markdown:**
  - titles, bold, links, task lists, `>` quotes, dividers and fences, which show as code blocks;
  - the table, with « =qté * prix » as text;
  - `> [!tip]` as a native "Tip" alert.
- **Shown literally:**
  - `:red[avant midi]`, `::var[…]{…}`, `$budget`, `${…}`, `:::details[…]`;
  - consecutive `::var` lines form one paragraph;
  - a run of empty lines shows as one gap there: the line for line rule of 4.2 is Noteelus's own.
- **Embeds.** `![…](x.m4a)` and `![…](x.pdf)` show as broken images with their alt text.
- **Known divergences, checked:**
  - **TeX math.** A line with a `$name` before a `${…}` is rendered as inline math between the two `$` in gfm mode. It cannot be fixed without giving up `$`, which the owner accepted.
  - **Setext.** `Texte` directly followed by `---` becomes an H2 on GitHub. The blank-line rule prevents it.
  - **Ordered lists.** GitHub turns `2026. Une année` into a list.
  - **Unclosed fences.** An unclosed ```` ``` ```` or `~~~` swallows the rest of the note on GitHub (t4.gfm.html). In Noteelus it is a one-line card.
  - **`(*) … (*)`** turns italic on GitHub. In Noteelus it stays as typed.
- **Raw view** (Drive raw text, older Noteelus): a readable shopping list with light markup.

---

## 7. Extension mechanism

There is one mechanism: register a directive name. A registry entry has seven parts:
1. a name with optional `-` levels, such as `graph-pie` or `var-ro-date`;
2. ONE placement: inline, line, Markdown block or raw fence;
3. its attributes, each with a kind (text, number, formula, enum or flag) and a default equal to the old behaviour;
4. how it renders in the pane;
5. how the editor colours it;
6. how it degrades in an app that does not know it;
7. the Notee version that introduced it.

The block parser, the inline parser, the pre-pass, the escaping and the fallback never change.

**Future features, one entry each:**
- inline: `:kbd[⌘S]`, `:date[2026-11-03]`;
- line: `::toc`, `::embed[Recette]{id=<uuid>}`, `::var-edit-date[RDV]{rdv=2026-11-03}`, `::timer[Pâtes]{min=9}`;
- block: `:::columns`;
- fence: `api-post`, `data-csv`, `form-…`.

**Where new settings go.** New settings on an existing directive are new attributes, which older apps ignore and keep: `{unit=€}`, `{height=200}`, `{every=1h}`. Markdown blocks take settings in three places only, all parsed, kept and ignored in v1 but for a picture's five keys, a video's two (4.14) and a cell's `bg` (4.11):
- a caption's trailing `{attrs}`;
- a cell's trailing `{attrs}`, a header's included;
- `{…}` right after an image or a link.

**Fence-name rule.**
- Fence words come in two disjoint sets: Notee words, under the reserved roots `graph`, `api`, `data` and `form`, and every other word, which is code.
- A word that names a language, in prettify's list or GitHub Linguist's, is never registered as a Notee component. Checked on 3 Nov 2026: Linguist's languages.yml has 836 entries, and none is named or aliased `graph`, `api`, `data`, `form` or `notee`. Two names come close, `graph-modeling-language` and `api-blueprint`. They must never be registered, and an `api-blueprint` fence already shows as code.
- Notee may later draw some languages richly, as GitHub does for mermaid, but only when the drawing shows the language's own meaning, with a "source" toggle, and never defining a name.

**Ecosystem.** The syntax is shared with remark-directive/micromark, Docusaurus admonitions and MyST/Pandoc fenced divs. An exported note would mostly render there with a handler. Notee's inline trigger is stricter: micromark reads `Lorem:br` as a directive.

---

## 8. Versioning

1. **No header in notes.** A note without a marker is Notee 1.
2. **Additive only.** New features arrive as new directive names, levels, attributes, callout types and functions. An existing name or attribute never changes meaning.
3. **Frozen now, so later versions cannot change a Notee 1 note:**
   - **The guessed types:** yes/no, number, text. A date, a time or a percentage is text forever, unless its field has a level.
   - **The number rule** of 4.1, comma included.
   - **The reserved words:** `true false null and or not in mod`. Later operators are symbols, functions or these words, never a new word.
   - **The reserved fence roots:** `graph`, `api`, `data`, `form`.
   - **The trailing `{…}` places** of section 7, which v1 already parses and ignores.
4. **A newer note in an older app** (the Mac and the phone on different versions through Drive):
   - unknown parts degrade as in section 6;
   - a banner says « Cette note utilise des éléments d'une version plus récente de Noteelus »;
   - write-backs touch only their own token (4.17), so ticking a box keeps the newer constructs byte for byte.
5. **An unavoidable incompatible change to one construct** gets a new name or level (`graph2`), or a `{v=2}` attribute on that directive.
6. **A document-wide change** gets a first-line `::notee{v=2}` (4.16). A note is rewritten only on the owner's request.
7. **Pre-v1 forms are not Notee 1.** They are not read, hinted or converted. Each such line shows as typed text: `@var-…{…}`, `@graph-xy{…}`, `@media-img{…}`, `<red::…>`, `| citation`, and `@var{…}` or `@graph{…}` without levels (the 2024 demo's syntax, b99fbdd). A percent escape such as `%22` in a field value is not decoded (4.10). The owner decided this on 3 Nov 2026: his earlier notes need not open, render or convert.
8. **Freeze this syntax before the first real notes reach Drive.** Until then, changes are free.

---

## 9. Cheat sheet

The French cheat sheet is cheat-sheet-fr.md, in the same folder, and is reproduced here.

````
CE QU'ON TAPE                                    CE QUE LE PANNEAU AFFICHE
# Titre   ## Sous-titre   ### …                  en début de ligne, suivi d'une espace ; C# et #tag restent du texte
**gras**  *italique*  ***les deux***  ~~barré~~  `code`     sur une seule ligne ; le _ reste un _
:red[rouge] :green[…] :blue[…] :hl[surligné] :u[souligné]   c'est le bouton Couleur qui les écrit
[lien](https://…)    https://… est cliquable     a -> b s'affiche a → b
- point   1. point   - [ ] à faire   - [x] fait  toucher la case dans le panneau écrit le x
> citation
> [!tip]                                         encadré : note, tip, important, warning, caution
> Prendre les sacs.
---                                              séparateur ; laisser une ligne vide au-dessus
![La plage](….jpg)                               bouton Média ; des lignes d'images qui se suivent = côte à côte
![Liste dictée](….m4a)   ![Ticket](….pdf)        un son donne un lecteur, un autre fichier une puce
Table: courses                                   donne un nom au tableau juste en dessous
| Article   | Qté | Prix | Total               |
|-----------|----:|-----:|--------------------:|  c'est cette ligne qui fait le tableau
| Pâtes     | 2   | 1,20 | =qté * prix         |  = commence une formule ; colonnes par leur nom
| **Total** |     |      | =sum(courses.total) |  ligne de total : pas comptée dans la colonne
::var[Budget (€)]{budget=80}                     champ : 80 ou 12,50 = nombre, true/false = oui/non, "…" = texte
::var[Magasin]{magasin=marché options=marché,"Super U"}    une liste de choix
::var-edit-int[Personnes]{nb=3}                  niveaux facultatifs : edit|ro|hide et str|num|int|bool|choice
::var-hide{reste=${budget - sum(courses.total)}}           valeur ${…} = calculée, lecture seule
$budget   $meteo.current.temperature_2m   ${reste / 3}     lire ou calculer partout ; $5 reste du texte
```graph-bar Dépenses {height=200 colors=blue}   graph-line | graph-bar | graph-pie ; hauteur, couleurs
x: courses.article                               x: et y: sont des formules : colonne, [8, 12, 16], chemin d'API
y: courses.total                                 un y: par série
```
```api meteo                                     GET https://site/… puis des en-têtes « Nom: valeur » ; ↻ rafraîchit
GET https://…?ville=${ville}                     seuls ${…} et {{github}} sont remplis ; la clé reste sur CET appareil
```
```kotlin   …   ```                              du code coloré ; sans ``` de fin : une ligne rouge, la suite est lue normalement
:::details[Titre]   …   :::                      section repliable, n'importe quels blocs dedans
\ devant un signe = le signe tel quel :  \$budget  \:red[x]  \*  \|  \=  \#  \-
Formules  42  3.5  "texte"  true  [1, 2]   + - * / % ^   == != < <= > >=   and or not   a.b  a[0]  a["clé"]
          sum avg min max count round abs floor ceil if len upper lower      dans une formule : 1.5, pas 1,5
Erreurs   une pastille rouge à sa place : #NOM? #CYCLE #DIV/0 #TYPE #SYNTAX ; le reste de la note s'affiche
Inconnu   :x[…]  ::x  :::x  ```x   →  du texte, une ligne grise, un cadre ou du code ; jamais réécrit
````

- **Majuscules.** Elles ne comptent pas dans les noms : `$Budget` = `$budget`. Les accents comptent : `qte` n'est pas `qté`.
- **Nombres.** Une cellule ou un champ accepte `1.20` ou `1,20`. Le panneau affiche toujours `1,20`.
- **Fautes.** Une ligne `::` mal écrite devient une ligne rouge qui dit pourquoi. Les lignes suivantes s'affichent normalement.

---

## 10. Reference note

The note is saved as final-reference-note.md. The part above « En plus » is word for word the reference content of the directives candidate and the draft, so section 11's keystroke counts still hold. « En plus » shows what the grafts and the fixes added: a callout, a quoted text field, a decimal-comma table with an empty cell and a totals row, and a collapsible section.

````
# Courses de la semaine
## Marché du samedi

Liste pour **samedi matin**, à finir :red[avant midi] ; horaires sur [le site du marché](https://example.com/horaires).

::var[Budget (€)]{budget=80}
::var[Courses faites ?]{fait=false}
::var[Magasin]{magasin=marché options=marché,supérette}

Table: courses
| Article | Qté | Prix (€) | Total (€)   |
|---------|----:|---------:|------------:|
| Pâtes   | 2   | 1.20     | =qté * prix |
| Café    | 1   | 6.50     | =qté * prix |
| Fruits  | 3   | 2.10     | =qté * prix |

::var-hide{reste=${budget - sum(courses.total)}}

Sur $budget €, il reste **$reste €**, soit ${reste / 3} € par personne.

- [x] Acheter le café
- [ ] Passer au $magasin

> Ne jamais faire les courses le ventre vide.

---

```graph-bar Dépenses (€)
x: courses.article
y: courses.total
```

```graph-line Températures (°C)
x: [8, 12, 16]
y: [10, 14, 12]
```

![La plage](3f2a9c1e-5b7d-4c1a-9e0f-2a6b8c4d1e93.jpg) ![Le phare](9b1c07d4-2e6f-4a8b-b1c3-5d7e9f0a2b4c.jpg)

```api meteo
GET https://api.open-meteo.com/v1/forecast?latitude=45.78&longitude=3.08&current=temperature_2m&hourly=temperature_2m
```

Il fait $meteo.current.temperature_2m °C à Clermont, au plus ${max(meteo.hourly.temperature_2m)} °C.

```graph-line Prévisions (°C)
x: meteo.hourly.time
y: meteo.hourly.temperature_2m
```

```api gh
GET https://api.github.com/user
Authorization: Bearer {{github}}
```

J'ai $gh.public_repos dépôts publics sur GitHub.

```kotlin
fun total(qte: Int, prix: Double) = qte * prix
```

::note[Budget annuel]{annuel=7c9e6679-7425-40de-944b-e07fc1f90ae7}

Épargne prévue cette année : $annuel.epargne €.

## En plus

> [!tip]
> Prendre les sacs : il en faut ${ceil(count(courses.article) / 2)}.

::var[Mot pour le marchand]{mot="Pas de sac, merci"}

Table : sorties
| Sortie    | Prix               |
|-----------|-------------------:|
| Cinéma    | 9,50               |
| Musée     | 12                 |
| Concert   |                    |
| **Total** | =sum(sorties.prix) |

:::details[Liste dictée et ticket]

![Liste dictée](5c1d2e3f-4a5b-4c6d-8e7f-9a0b1c2d3e4f.m4a)

![Ticket de caisse](a7e2b9c4-1d3f-4e5a-9b6c-7d8e9f0a1b2c.pdf)

:::
````

**What the pane shows.** The core's values come from the draft prototype's evaluator, with the API answers mocked (draft_note.out). The « En plus » sorties table was run through the footer rule with draft_proto_fixed.py's evaluator (final_ref_check.py, ghcheck/final_ref.out). The structure of the whole note was re-read by final_proto.py with no card.
- Two title rows, then one paragraph: « samedi matin » in bold, « avant midi » in red, and a clickable link.
- Three full-width fields (NoteeVariable): a number keyboard for budget, a switch for fait, a list for magasin. Typing 95 rewrites only `80`.
- The table: Total shows 2,40, 6,50 and 6,30, and `sum(courses.total)` is 15,20.
- The `::var-hide` line shows nothing. The sentence reads « Sur 80 €, il reste **64,80 €**, soit 21,60 € par personne. »
- The checklist: one ticked box, and « Passer au marché ».
- A quote card, then a divider.
- A bar graph of the totals, and a line graph from the two lists.
- Two pictures side by side.
- The weather:
  - the card « meteo · 10:42 · ↻ »;
  - the sentence « Il fait 11,40 °C à Clermont, au plus 13,50 °C. »;
  - a forecast graph.

  A device that never fetched shows « … ».
- The gh card. Without the key on this device it reads « clé github à saisir sur cet appareil ». With it, « J'ai 12 dépôts publics sur GitHub. »
- A Kotlin block, coloured by prettify's default colouring.
- (M9) A chip « ↗ Budget annuel » with the target's current title, then « Épargne prévue cette année : 1200 €. » On a device without that note, the greyed chip « ↗ Budget annuel · absente de cet appareil », then the chip #NOM? « annuel absente ».
- En plus:
  - a Tip callout, « Prendre les sacs : il en faut 2. »;
  - a text field « Pas de sac, merci »;
  - the sorties table:
    - Cinéma 9,50, Musée 12, Concert empty, and a **Total** row showing 21,50;
    - `sorties.prix` is [9.5, 12, empty]: the Total row is a footer, and the empty cell is skipped by `sum`;
  - a closed section « Liste dictée et ticket ». When opened, it shows an audio player and a file chip.

**Required elements, each covered:**
- titles: `#`, `##`;
- bold, colour and link in one sentence;
- fields:
  - a number field with a label: `::var[Budget (€)]{budget=80}`;
  - a yes/no field: `fait=false`;
  - a choice field: `options=`;
- a table with a computed total: `=qté * prix`;
- reuse and compute: `$budget`, `$reste`, `${reste / 3}`;
- a checklist with one item done;
- a quote, and a divider between blank lines;
- two graphs: a bar graph of a column, and a line graph from literal lists;
- two images on one line;
- the weather in a sentence and in a graph;
- an API with a key;
- code;
- another note's value.

---

## 11. Keystrokes

**Model.** keycount.py, the model judge 1 used for all three candidates. Its keyboard layouts come from memory and were not checked on a device:
- iPhone French AZERTY: `$ = { } [ ] | < > * # ~ \ ^` on the third layer;
- Gboard French;
- the Apple French AZERTY Mac: digits need Shift, `{ }` need ⌥, `[ ] | \` need ⌥⇧.

**Same reference content** (draft-reference-core.md against approved-baseline-minimal-levels.md, the pre-v1 baseline). The core is unchanged since the draft, so these counts still hold:

| version | chars typed | Mac US | Mac FR | iPhone FR taps (off main layer) | Gboard FR taps (off main layer) |
|---|---|---|---|---|---|
| Notee 1 | 1503 | 1744 | 1826 | 2015 (356) | 1927 (317) |
| pre-v1 syntax | 1540 | 1797 | 1847 | 2055 (366) | 1969 (327) |
| saving | 37 | 53 | 21 | 40 | 42 |

That is about 2%. The fixes since the draft change rules, not spellings, so they cost nothing here. Two of them may save retyping elsewhere, which this model does not count:
- **Decimal comma.** A `1,20` typed in a cell or a field no longer has to be retyped as `1.20`. Whether `,` costs fewer taps than `.` on a French phone was not checked on a device.
- **One kind of quote.** iOS's `”` can open a string, so a smart quote no longer has to be retyped.

**Syntax cost of each construct**, content not counted (ghcheck/construct_costs.out):

| construct | Mac FR | Mac US | iPhone FR | Gboard FR |
|---|---|---|---|---|
| `**bold**` | 8 | 8 | 9 | 7 |
| `:red[x]` | 10 | 7 | 13 | 13 |
| `<red::x>` (pre-v1) | 8 | 11 | 14 | 14 |
| `[x](url)` | 7 | 5 | 11 | 11 |
| `# x` | 3 | 3 | 4 | 3 |
| `- [ ] x` | 10 | 6 | 11 | 11 |
| `> x` | 3 | 3 | 4 | 4 |
| `$name` | 1 | 2 | 4 | 4 |
| `${…}` | 5 | 6 | 7 | 7 |
| cell `=…` | 1 | 1 | 4 | 4 |
| `::var[L]{n=v}` | 14 | 12 | 19 | 19 |
| `@var{"L"; n = v}` (pre-v1) | 13 | 16 | 21 | 21 |
| `::var-edit-num[L]{n=v}` | 23 | 21 | 32 | 32 |
| `@var-edit-num{"L"; n = v}` (pre-v1) | 22 | 25 | 34 | 34 |
| text field `{nom="Jean Paul"}` | 16 | 16 | 24 | 24 |
| choice `options=a,b` | 22 | 20 | 34 | 32 |
| choice, pre-v1 `options = ["a", "b"]` | 37 | 42 | 54 | 54 |
| fence open and close | 13 | 7 | 16 | 12 |
| `> [!tip]` callout | 13 | 10 | 16 | 17 |
| `:::details` with blank lines | 14 | 16 | 18 | 18 |
| `Table:` caption | 8 | 9 | 9 | 9 |

**Reading.**
- **Concision is close to a draw.** The argument for Notee 1 is uniformity and robustness.
- **The toolbar is mandatory.** `[ ] { }` are on the third phone layer. So the toolbar inserts the skeletons: Colour, Field, Table, Graph, API, Media, the note picker and the collapsed section.
- **Better than any syntax change:** a « Valeur » button that completes names. It would save more taps than any change to the syntax.

---

## 12. What M1 must change

**Ground truth** (git, read-only, 3 Nov 2026). The notee-language branch is at 1d3863c, 24 commits past d08493b. Line numbers below are at 1d3863c unless they name ae056be. Its tip has since moved on, and was at ae056be when this was written:
- b9b5ef8 and 7aa789f are test-only: RenderedPaneTest.kt gains one box test after line 693 (60 tests), and NoteDataLossTest.kt gains 3 lines after line 389;
- c78a036 to 5c293d4 fix the graph renderer's labels, and ae056be tests them.
  - Its values are Double (NoteeGraphUiState.kt:17-18). A tick label keeps the decimals of its step (graphTickLabel, GraphAxis.kt:70, written at NoteeGraph.kt:88 and :216). The x labels are written on fewer ticks when they would run into each other (graphLabelEvery, GraphAxis.kt:88-89, called at NoteeGraph.kt:106-111), and the last one stays inside the graph (392b9ce).
  - NoteeGraph.kt's series loop moves from :122-141 to :133-152. It still draws one kind and still never reads `graphType`.
  - They add graph tests that read `@graph-xy` tags through toNoteeGraphItems: CompositionItemsDrawTest.kt:114-192 (assertLabelsStandApart and four label tests) and GraphAxisTest.kt:89. They move CompositionItemsDrawTest.kt's lines: assertGraphDraws goes from :69 to :135, and :136 goes to :247. Option B rewrites those tests (below).

At 1d3863c it holds:
- notee/NoteeBlockParser.kt (261 lines), NoteeBlock.kt (88) and NoteeInline.kt (357: bold, italic, strike, code, `<red::…>` colours and links, since 053be4b);
- the pane built from blocks (a50976e), stable keys (34c9ea3), the parse off the main thread (ac66a4b), the field write-back that keeps the cursor (a1e217d) and what is typed (78ede83), and LangLogicNotee removed (b9ea1f9);
- the graph renderer: noteeGraph/NoteeGraph.kt, GraphAxis.kt and NoteeGraphUiState.kt. It draws one kind, points joined by lines on two number axes (NoteeGraph.kt:122-141; :133-152 at ae056be), and never reads `graphType` (NoteeGraphUiState.kt:8);
- tests: NoteeBlockParserTest.kt (66), NoteeInlineTest.kt (52), RenderedPaneTest.kt (59), VariableTagTest.kt (8) and NoteDataLossTest.kt (36).

The toolbar writes nothing into a note yet. Every button but Média shows a snackbar (EditorViewModel.kt:796-807), and Média saves the files and stops at its empty step 4 (:569).

**Rules for this work**
- **Nothing pre-v1 is kept.** Each pre-v1 reader is replaced, not extended. Nothing reads, hints or converts the old spellings (8.7).
- **Each old reader goes in the same commit as its Notee 1 replacement,** so fields, colours and graphs never vanish between two commits. The percent escapes go in the same commit as the new writer.
- **The graph-fence commit lands before D1's.** It adds the fences and deletes the Graph branch (CompositionViewModel.kt:264-279), toNoteeGraphItems and `composition_error_unreadable_graph`. A `@graph-xy` tag then falls to the else branch (CompositionViewModel.kt:305-307) and shows as typed. D1's commit then deletes the rest of the `@` reader with the new `::var` reader.
- **Graphs follow option B** (section 2). The whole `@` reader goes in M1, `@graph-xy{…}` included, and the graph fences replace it (below).
- **finish-app gets all of this through the merge of notee-language.** Nothing is deleted on finish-app on its own: LangLogicNotee, its `@var` reader and its percent escapes are its live pane until the merge.

### NoteeBlockParser.kt and NoteeBlock.kt

| function | today | Notee 1 | estimate |
|---|---|---|---|
| `lineStarts` (45-48), `lineEnd` (65) | split on `\n` only | `\n`, `\r\n` and `\r` end a line; offsets stay in the stored text | 15 min |
| `indexAfterSpaces` (67-71), `titleLevel` (118-125), `isDivider` (135-138), `tableDelimiterRowPattern` (40) | three ideas of a space | one helper `isNoteeSpace`: space, tab, U+00A0, U+202F | 30 min |
| line 0 | a BOM makes `# Titre` a paragraph | skip one U+FEFF; offsets count it | 15 min |
| `titleLevel` | any number of `#` | 1 to 6; 7 or more is a paragraph; `#` alone is an empty title | 15 min |
| `isDivider` | `-`, `*` and `_` with spaces (6c09c2f), indentation allowed | add `—` and `–`, which weigh two; column 0 | 15 min |
| `fenceLength`, `closesFence` (234-246) | already right | unchanged | 0 |
| `readCode` (249-260) | an unclosed fence runs to the end | an opener with no closer below is `NoteeBlock.UnclosedFence`, a one-line card; the language is lowercased | 1 h |
| `isQuoteLine` (142), `readQuote` (150-157) | `\|` or `>` | `>` only (C4); a `\|` line that starts no table is a paragraph line | 15 min |
| `isTableStart` (144-148), `readTable` (160-165) | rows start with `\|`; cell counts not compared | GFM header and rows with the same cell count (C25) | 1 h |
| `Table:` caption | none | joins the table below it | 30 min |
| `tagLineAt` (171-181), `noteeTagEnd` (10-25), `tagBraceIndex` (28-33), `isTagNameChar` (35-37); `NoteeBlock.Tag` and `UnclosedTag` (NoteeBlock.kt:38-48) | `@name{…}` tags, indented or not, over several lines, braces counted, strings skipped | **D1.** A new `NoteeBlock.Directive` reads `::name[label]{attrs}`: column 0, one line, spaces allowed between `]` and `{` and after `}`. A `::name` line that does not parse is `DirectiveError(reason)`, with the reasons of C30. **Deleted:** the `@` reader and both blocks, so every `@…{…}` line is a paragraph | 0.5 day |
| `listItemAt` (188-216) | `-`, `*`, or 1 to 9 digits and `.` | add `1)`, 1 to 3 digits, depth 8, NBSP after the marker | 1 h |
| `startsABlock` (95-97) | fence, title, divider, quote, tag, item | the order of 4.2, plus a header line that starts a table (its next line is a delimrow with the same cell count). A `\|` line that starts no table does not end a paragraph (tests 43 and 180) | 15 min |
| containers `:::` | none | M2 | (M2) |

About 9.5 h.

### CompositionViewModel.kt, TagCode.kt and the strings

| piece | today | Notee 1 | estimate |
|---|---|---|---|
| `variableTagPattern` (444-447), `escapeVariableValue`/`unescapeVariableValue` (449-456), `getVariableTagParameters` (458-468), `updateVariableValue` (470-474) | one regex reads and writes `@var-…{"label";name="value"}`, always quoted, with percent escapes | the attribute lexer of 4.4 and the per-type writer of 4.10. The pattern and the percent escapes are deleted in the same commit; no percent escape is decoded | 1 day |
| `replaceVariableValueInCurrentNote` (313-330), `replaceKeepingSelection` (425-439) | finds the tag again at write time, compares it without its value, replaces that range, keeps the selection | **kept as is** (4.17). Only the finder changes: the `::var` directive at the same offset, compared without its value token | 1 h |
| `resolveTagToCompositionItem` (256-311), `parseToTagCode` (354-364), `extractTagInfo` (366-374), TagCode.kt | splits `@var-edit-str` on `-`; reads `@graph-xy` and `@media-…` | Directives dispatch on their name, with the levels lowercased and in any order (C16, 4.10); an unknown `::foo` is a grey card (section 6). **Deleted:** the three functions and TagCode.kt (TagCode, TagRoot, `UnknownFileTypeException`, `FileType.code` and `fromCode`, and 5ed0523's defaults at 42-60); the file-type branch of `compositionItemOrError` (414-417); the strings `composition_error_unknown_file_type`, `composition_error_unclosed_tag` and `composition_error_unreadable_variable` (values/strings.xml:100-102, values-fr-rFR/strings.xml:93-95). The Graph branch (264-279) goes earlier, with the graph fences (below). `FileType` and `fromExtension` (TagCode.kt:82-101) move to a file of their own | 1 h |
| `kindOf` (243-254) | Tag and UnclosedTag share one kind | Directive and DirectiveError share one, so a field being typed keeps its key | in the row above |
| commented-out block (377-403) | dead, from the LangLogicNotee pane | deleted | 5 min |
| EditorViewModel.kt:843-874 | commented-out writer of the old syntax: `insertSymbolsAtRange`, with `NoteeSyntaxType` and `OverrideSelectionMode`, which no longer exist | deleted | 5 min |
| utils/Utils.kt:28 `trimOneNewline` | no caller since a50976e; on finish-app only the LangLogicNotee pane calls it (CompositionViewModel.kt:285 at a8e364c) | deleted; the merge removes the finish-app caller | 5 min |
| `catch (e: Exception)` at line 228 | the note-wide guard | kept. It does not catch StackOverflowError, so the depth caps of 4.5 are the real guard | in the parser work |
| `compositionItemOrError` (408-420) | the per-part guard | kept, without its file-type branch | 0 |

About 10 h.

### Inline: NoteeInline.kt and NoteeInlineStyles.kt

| work | estimate |
|---|---|
| `:name[label]{attrs}` with the trigger rule (4.3), and the registry `red`, `green`, `blue`, `hl` and `u` (4.8). **Deleted in the same commit:** `readColor` (272-287), the `<` dispatch (114) and the `<red::` comments (28, 36). **Kept:** `NoteeSpan.Colored`, NoteeColor's three colours and their tints (NoteeInlineStyles.kt:40, 47-52). `hl` and `u` are new spans | 0.5 day + 1 h |
| the pre-pass of 4.5 | 2 h |
| emphasis: only `*`, `**`, `***` and `~~`, so the `_` branches (19, 113, 192, 226, 243) go (C17); af1b900's pairing is kept; the bracket rule | 1.5 h |
| `readArrow` (151-159): an arrow anywhere between spaces (C10) | 15 min |
| autolinks: `readAddress` (317-327) and `addressEnd` (331-345) take GFM's end rule plus closing quotes | 30 min |
| `::notee{v=N}`: a banner, and pane write-backs off | 1 h |
| `> [!type]` callouts (optional) | 2 h |

About 10 h, callouts apart.

### Graphs in M1: option B (about 5 h)

- **The rule.** M1 builds the subset of 4.12 that its milestone notes give.
  - ```` ```graph ````, ```` ```graph-line ```` and ```` ```graph-bar ```` fences whose `x:` and `y:` lines hold literal lists are drawn by the existing line renderer. A graph-bar shows its points joined by a line until M5 draws bars.
  - A ```` ```graph-pie ```` fence is a code block with the hint of 4.2 until M5 registers it.
- **What M1 reads,** a subset of 4.12:
  - the fence word `graph`, `graph-line` or `graph-bar`, in any case (C16). `graph` alone is `graph-line`. `graphType` holds `line` or `bar`, and the renderer still ignores it (NoteeGraphUiState.kt:8). RenderedPaneTest.kt:48 prints it;
  - the title: the rest of the fence line, without a trailing `{attrs}` (test 19). readCode keeps only the first word today (NoteeBlockParser.kt:251), so it keeps the rest too;
  - `x:` and `y:` lines as 4.12 reads them: in any case, with a space allowed before the `:`, the first `x:` line used. Blank lines are ignored;
  - in each, a literal list as a formula writes it (4.7): `[`, items separated by `,`, then `]`. An item is a number (`fnum`, with an optional leading `-`) or a string of 4.1, in any of its quote classes. `y:` items are numbers; `x:` items are numbers or strings.
- **How it shows:** as in 4.12.
  - Each `y:` line gives one NoteeGraphItem, with an empty label and empty unit labels.
  - Its xValues are the `x:` numbers, or the indices 0 to n − 1 when `x:` holds a string.
  - A number among strings in `x:` is labelled as typed, with a decimal comma (4.7).
- **Two renderer changes** (lines at ae056be). Both new fields have defaults, so a graph built as today draws as today.
  1. NoteeGraphUiState gets `xLabels: List<String>? = null`, shared by every series, since the labels belong to the one `x:` line.
     - When it is set, NoteeGraph puts one x tick at each index 0 to n − 1 instead of graphAxis's ticks (NoteeGraph.kt:69). A single label keeps the margin graphAxis gives a single point (GraphAxis.kt:30-34).
     - It measures and writes each label's text instead of graphTickLabel (:88 and :216).
     - graphLabelEvery thins these labels as it thins numbers (:106-111), and the last one stays inside the graph (392b9ce).
  2. NoteeGraphUiState gets `chips: List<String> = emptyList()`.
     - NoteeGraph draws them under the title, also when graphItems is empty. Today it skips the Canvas then (:57).
     - A fence that reads no series is still a graph box with its chips, never a CompositionItem.Error line, as an unreadable `@graph-xy` is today (CompositionViewModel.kt:268-270).
- **Chips.** French as in 4.12, English for values/strings.xml. They replace `composition_error_unreadable_graph` (values/strings.xml:103, values-fr-rFR/strings.xml:96).

| case | French | English |
|---|---|---|
| a decimal comma, `[8,12,16]` (4.7) | #SYNTAX « 8,12 : virgule décimale ? écrire 8.12, ou 8, 12 pour deux nombres » | #SYNTAX "8,12: decimal comma? write 8.12, or 8, 12 for two numbers" |
| a list never closed | #SYNTAX « [ jamais fermé » | #SYNTAX "[ never closed" |
| a `y:` item that is not a number | #TYPE « a n'est pas un nombre » | #TYPE "a is not a number" |
| a column, an API path or a formula, until M4 | « liste attendue, comme [8, 12, 16] » | "a list expected, like [8, 12, 16]" |
| no `x:` line, no `y:` line | « aucune ligne x: », « aucune ligne y: » | "no x: line", "no y: line" |
| lists of different lengths | « x: 3 éléments, y: 2 » | "x: 3 items, y: 2" |
| a second `x:` line | « une seule ligne x: » | "only one x: line" |
| any other line | « x: ou y: attendu : » and the line | "x: or y: expected:" and the line |

- **The reserved-root hint.**
  - The Code branch (CompositionViewModel.kt:192-194) sends `graph`, `graph-line` and `graph-bar` fences to the graph item.
  - Any other fence word under a reserved root of 4.2 stays a code block, with the hint « composant Notee inconnu (version plus récente ?) », in English "unknown Notee component (newer version?)". That covers `graph-pie` until M5, `api` until M7, and `data-…` and `form-…` until they are registered (test 20, from M1).
  - CompositionItem.Code gets the hint. About 15 min.
- **Deleted in the graph-fence commit,** before D1's (rules above): the Graph branch (CompositionViewModel.kt:264-279), `toNoteeGraphItems` (NoteeGraphUiState.kt:21-64) and `composition_error_unreadable_graph`. NoteeGraph and GraphAxis stay, with the two changes above.
- **Tests,** inside the 5 h:
  - RenderedPaneTest.kt: :158 is deleted. :193 and :366 become fence tests (conformance 183 to 190), and :228 checks the new chip texts in English and French. shown() (:47-49) also prints each graph's labels and chips;
  - CompositionItemsDrawTest.kt at ae056be: assertLabelsStandApart (:114-133) builds its series as NoteeGraphItem lists, instead of reading a `@graph-xy` tag through toNoteeGraphItems (:115, imported at :24). Its four tests (:159, :168, :177 and :186) keep their numbers and their unit label. A new test draws string labels, and chips with no series;
  - GraphAxisTest.kt:89 at ae056be reads its numbers from a graph fence instead of a `@graph-xy` tag, with `3e9` written `3000000000`, since a list item has no exponent;
  - a code block under a reserved root shows the hint (test 20);
  - NoteeBlockParserTest.kt:202 is deleted later, in D1's commit, with the `@` reader it tests.
- **The 5 h:** 1 h for the fence and list reader, 2 h for the renderer (1.5 h for the labels, 30 min for the chips), 15 min for the hint and 1.75 h for the tests.
- **Later milestones.**
  - In M4, `x:` and `y:` take any formula. Test 186's chip then becomes the column, in a note with the reference table (test 145).
  - In M5, graph-bar draws bars and graph-pie is registered. Test 18 then holds as written and replaces test 189, and test 190's code block becomes a pie.

### Tests

**Delete** (they pin only the pre-v1 syntax):
- VariableTagTest.kt:47 (the percent output), :63 (the `;` separator) and :87 (an older value);
- NoteDataLossTest.kt:440 existingVariableTagsReadAsTheyAlwaysDid (:443 at 7aa789f);
- NoteeBlockParserTest.kt:202 aTagCanRunOverSeveralLines (its tag is a `@graph-xy`), in D1's commit;
- RenderedPaneTest.kt:88 and :98 (`@media`), :158 (`@graph` without `-xy`, in the graph-fence commit), and :220 (its string goes; a later string that holds `"` gets the same check).

**Rewrite** in `::var`, `:red[…]`, `>` or a graph fence, keeping what they guard:
- **NoteeBlockParserTest.kt:**
  - :9 (TAG) and its labels at :23-24; :70, :178, :192 and :250;
  - :184: an indented `::var` is a paragraph, and the spaces after `}` stay out of the directive;
  - :197, :209, :216, :221, :235 and :245: a card each, with its C30 reason;
  - :226: it keeps its `@` cases and adds `::` without a name;
  - :255: the new finder gives null where no directive starts, past the end and when never closed;
  - :423 adds `::var` pieces; :448 changes lines :454, :455 (its `@graph-xy` line becomes a graph fence), :456 and :473; :501 becomes `::x{`; :513-555 keep the emoji offsets; :561's `| quote` becomes `> quote`, and it is renamed, no longer tied to the old prettify check;
  - quotes:
    - :128 becomes `> a⏎> b⏎>c`, plus `| a` as a paragraph;
    - :138 changes its marks to `>`;
    - :143 becomes `a⏎> b` (a paragraph, then a quote), and adds `a⏎| b` as one paragraph;
    - :149: its first case becomes `> Ne jamais…⏎---` (a quote, then a divider), and `| Ne jamais…⏎---` is added as a paragraph, then a divider. `> a⏎| b⏎:---:` gives the quote « a » and the paragraph « | b⏎:---: ». The « as in the owner's notes » comment at :147 goes;
    - :166 becomes `> a⏎| b⏎|---|`: the quote « a », then the table « | b⏎|---| »;
    - :171: `|---|` alone is a paragraph.
- **NoteeInlineTest.kt:** :171, :193, :198, :203 (plus `<red::hot>` as typed), :208, :325, :330 and :350.
- **RenderedPaneTest.kt:**
  - :77: a fake notePaneParser (EditorTestApp.kt:85) gives an ItemList whose item offsets lie past the text. It then fails at CompositionViewModel.kt:199, inside `compositionItemOrError`. A block with bad offsets would fail at :160, outside the guard;
  - :134 and :147: a `::var` without levels stays an editable field that writes back (its typing comes with M4);
  - :169 checks the C30 cards;
  - :193, :228 and :366: graph fences and their chips (see « Graphs in M1 » above);
  - :122, :267, :274, :313, :320, :348, :359, :537, :556 and :574;
  - :383-503: the writer no longer adds quotes, so the offsets change;
  - :595: `::foo-x[*a*]` is a grey card.
- **VariableTagTest.kt:** :11, :16, :22, :32, :55 and :79; :37 keeps its `%`, `22`, `25` and `7D` pieces and adds `\`, `“`, `”`, `«`, `»` and `]`; :71: `{age=42}` + 43 writes `43`.
- **NoteDataLossTest.kt:**
  - NASTY_VARIABLE_VALUES (:25-29) keeps every input, percent ones included: they now pin that nothing is decoded (conformance 129). It adds `}::var[x]{y=1}`, `::var[` and `]`;
  - loss6 (:148, :159), loss10 (:288, :301) and loss11 (:324-436).
- **CompositionItemsDrawTest.kt:247** (:136 at 1d3863c): any raw text, with `composition_error_cannot_show`. Its graph tests are in « Graphs in M1 » above.

**Other rules,** not compatibility:
- NoteeBlockParserTest.kt:47, :85, :277 and :335;
- RenderedPaneTest.kt:291, :341 and :588;
- NoteeInlineTest.kt:48-90, :102, :124, :166 and :318 (C17, C10, 4.6).

**Kept,** since they pin the kept renderer: GraphAxisTest.kt, apart from :89 (above); CompositionItemsDrawTest.kt's assertGraphDraws (:135 at ae056be, :69 at 1d3863c) and the tests that call it, unchanged, since the new fields have defaults.

About 6 h, the graph tests apart (they are in option B's 5 h).

### Editor colouring
- LangCosmeticNotee.kt colours `@[\w-]+` (43-46), `<[^>]*>` (97-101) and `+` (in the symbol rule, 31-34). These are pre-v1 forms, or mean nothing in Notee 1, and nothing pre-v1 is kept (rules above).
- In M1, D1's commit deletes the `@` rule (43-46), D2's commit deletes the `<…>` rule (97-101), and `+` leaves the symbol rule at :33 (C23). About 10 min, inside the 9.5 h and 10 h tables.
- No test pins these rules: PrettifyParserTest.kt:22 pins the string rule only. The `$`, string, title and divider rules stay.

### Total
- About **4.5 days** on top of M1's plan (35.5 h): 9.5 h for the block parser, 10 h for fields, 10 h for inline and 6 h for tests.
- Graph option B adds 5 h: about 40.5 h in all, about 5 days.
- Callouts add 2 h, and are optional.
- The earlier 4 days gave no estimate for the test rewrites.
- Dropping compatibility spends nothing on « Convertir » or on the two hint lines.
- D2 costs 1 h more, because 053be4b built a `<red::` reader that is now replaced.
- D1's half day pays for the new spelling, not for old notes.

**Unchanged:**
- other fences shown as code, and `fenceLength`;
- `compositionItemOrError`;
- the keys and the off-main-thread parse;
- the field's local text (78ede83);
- `replaceTaskBoxInCurrentNote` (332-352);
- `FileType.fromExtension`, until M6 widens it (4.14);
- NoteeGraph and GraphAxis, now fed by the graph fences, with the two renderer changes above.

**Deferred:**
- `:::` containers (M2);
- `Table:` names, `=` cells and footer rows (M3, M4);
- `$`, `${}`, formulas and field typing (M4), formulas in `x:` and `y:` included;
- bars, `graph-pie` and the home-made graph drawing (M5);
- attachments by extension, with heic, webp, gif, m4a and aac, in any case (M6);
- api and keys (M7, M8).

**Not needed:** a Room schema change, so no Room migration. Only the note text changes, and NoteeDatabase.kt:26 stays at version 2. Old notes are not converted either (8.7). A later schema change still needs its migration: AppModules.kt:47-50 on finish-app wipes only a version 1 database, so from version 2 on a missing migration crashes instead of losing notes.

---

## 13. Conformance tests

Each line is one test: the input, then what the pane must show or the app must write. `⏎` is a line break inside the input, and ` -> ` separates the input from what is expected. They are written for desktopTest (M1 onwards). They cover the cases of both attacks, the "tested, no break" prose and the reference note, and are also kept one per line in conformance-v1.txt. 247 tests:
- 1 to 174 are the v1 cases, each checked once its milestone ships (section 12).
- 175 to 182 pin that pre-v1 forms are not read (8.7).
- 183 to 190 pin the graph fences of M1 (option B, section 12). A test marked « (M1 to M4) » or « (M1 to M3) » holds from M1 through the last milestone it names. The next milestone replaces it, as section 12 says.
- 191 to 208 are the linked notes of M9 (4.18).
- 209 to 219 pin the size, alignment, crop and rotation of a picture (4.14, lot 6g-1 of docs/design/pane-pictures.md).
- 220 to 224 pin the videos (4.14, docs/design/video.md).
- 225 to 228 pin the settings of a graph and what the settings panel writes (4.12), from lot 6h.
- 229 to 237 pin the colours of a table's cells (4.11), lot T.
- 238 to 247 pin the empty lines, what is typed is what is seen (4.2), lot B.

### Blocks

1. `# Titre` -> a level-1 title « Titre »
2. `###### Six` -> a level-6 title, smallest size
3. `####### sept` -> a paragraph « ####### sept »
4. `#` alone on its line -> an empty level-1 title
5. `#tag en début de ligne` and `C# rocks` -> paragraphs as typed
6. `Texte⏎---` -> a paragraph, then a divider (never a setext title)
7. `- - -`, `* * *`, `___`, `—-` -> a divider each
8. `--` -> a paragraph
9. ` ---` (one space first) -> a paragraph: block markers are in column 0
10. ```` ```kotlin⏎fun x() = 1⏎``` ```` -> a kotlin code block
11. ```` ```npm install``` puis relancer⏎# Dimanche ```` -> a paragraph with inline code, then a title (B: d08493b)
12. ```` ```kotlin⏎x⏎# Dimanche ```` with no closer below -> a red card « bloc ``` jamais fermé » on line 1, then the paragraph « x » and the title « Dimanche »
13. ```` ``graph-bar Dépenses⏎x: a⏎y: b⏎```⏎# Dimanche ```` -> a 3-line paragraph, a red card on the ``` line, then the title (N01c)
14. ```` ````markdown⏎```kotlin⏎x⏎```⏎```` ```` -> one markdown block whose body holds the 3-backtick lines
15. ```` ```kotlin⏎x⏎```` ```` -> a kotlin block closed by the longer line
16. ```` ````kotlin⏎x⏎``` ```` -> a card, the paragraph « x », a card: a shorter line closes nothing
17. `~~~⏎x⏎~~~` and `~~~ Fin de la liste ~~~` -> paragraphs as typed (no tilde fences)
18. ```` ```Graph-bar Dépenses⏎x: [1]⏎y: [2]⏎``` ```` -> a bar graph titled « Dépenses » (case ignored; holds from M5; until then, test 189)
19. ```` ```graph-bar Dépenses {2026}⏎x: [1]⏎y: [2]⏎``` ```` -> title « Dépenses {2026} »; ```` ```graph-bar Dépenses {height=200}⏎x: [1]⏎y: [2]⏎``` ```` -> title « Dépenses », setting kept
20. ```` ```data-csv⏎a,b⏎``` ```` -> a code block with the hint « composant Notee inconnu » (from M1)
21. `:::details[Titre]⏎⏎- a⏎⏎:::⏎après` -> a closed section holding a list, then « après »
22. `:::details[Notes]⏎- farine⏎# Étapes` (never closed) -> a red card on line 1, then the item and the title as usual
23. `::::details[Notes]⏎texte⏎:::` -> a red card « jamais fermé », the paragraph « texte », a red card « ::: sans ouverture » (N01e)
24. `:::var[Budget]{budget=80}⏎# Dimanche` (one colon too many) -> a red card, then the title (N01d)
25. `::::details[A]⏎:::details[B]⏎x⏎:::⏎y⏎::::` -> section A holding section B (x) and y
26. `:::details[Code]⏎```kotlin⏎fun main() {}⏎:::⏎# Dimanche` (no closing ```) -> a section holding a red card and « fun main() {} », then the title (B26)
27. `:::details[Doc]⏎```markdown⏎:::⏎```⏎:::` -> a section holding a markdown block whose body is « ::: » (B26b)
28. `texte⏎:::⏎suite` -> a paragraph, a red card « ::: sans ouverture », a paragraph
29. 3000 lines `:::a` -> 3000 red cards, no crash, under a second
30. `::var[Budget]{budget=80}`, `::var[Budget] {budget=80}`, `::var[Budget]{budget = 80}` -> the same number field
31. `::var[Budget]{budget=80} // à revoir` -> a red card « texte après la directive »
32. `::var[Nb]{nb-personnes=3}` -> a red card « - n'est pas permis dans un nom »
33. `::var[Pas fermé{budget=80}` -> a red card « [ jamais fermé »
34. `::Var[Budget]{budget=80}` -> a number field (case ignored)
35. `::red[x]` -> a grey card with the hint « red s'écrit dans une ligne : :red[…] »
36. `::foo[Truc]{a=1}` -> a grey one-line card with the source
37. `  ::var[B]{b=1}` (indented, not under an item) -> a paragraph as typed
38. `::notee{v=2}` on the first line, in a v1 app -> a banner, and ticking a box writes nothing
39. U+FEFF + `# Courses` -> a title; U+FEFF + `::notee{v=2}` -> the marker is seen
40. `a\rb\r\nc\nd` -> four lines a, b, c, d

### Tables

41. `| A | B |⏎|---|---|⏎| 1 | 2 |` -> a 2-column table
42. `A | B⏎--- | ---⏎1 | 2` -> a table (outer pipes optional)
43. `| A | B |⏎|---|---|---|` -> one paragraph of two lines (cell counts differ), with an editor hint
44. a table, then `Café | 6.50 |` -> one more row
45. a table, a blank line, then `| Café | 6.50 |` -> the paragraph « | Café | 6.50 | », with the hint « ligne de tableau séparée du tableau par une ligne vide »
46. a table, then `| Ne pas oublier les sacs` -> one more row (GFM)
47. a table, then `> Ne pas oublier` -> the table, then a quote
48. `| A |⏎|—-|⏎| 1 |` -> a table (an em dash counts as a dash)
49. `Table: courses` and `Table : courses` and `TABLE: Courses (€)` directly above a header -> a table named courses
50. `Table: courses⏎⏎| A |⏎|---|` -> a paragraph, an unnamed table, an editor hint
51. a short row -> empty cells added; a long row -> extra cells dropped
52. `\|` in a cell -> a pipe; `\=x` at the start of a cell -> the text « =x »

### Quotes and callouts

53. `> a⏎> b` -> one quote card with two lines; `> a⏎| b` -> the quote « a », then the paragraph « | b »
54. `| citation` and `| a | b |` with no delimiter row -> paragraphs as typed
55. `> [!tip]⏎> Prendre les sacs.` -> a Tip callout; `> [!TIP]` the same
56. `> [!foo]⏎> x` -> drawn as a note callout
57. `> [!note]- Plié` -> a callout titled « Plié », not folded

### Lists

58. `- a⏎  - b` -> b is a child of a
59. `+ de 50 personnes : salle B` -> a paragraph
60. `2026. Une année` and `-5 € de réduc` -> paragraphs
61. `1) Acheter` and `* Pain` -> list items (pasted Markdown)
62. `- [ ] pain`, `- [x] fait`, `- [X] fait` -> boxes, the last two ticked
63. `- [` + U+00A0 + `] pain` and `-` + U+00A0 + `pain` -> an unticked box, an item
64. 9 levels of nested items -> the 9th shows at level 8
65. `Texte⏎- a` -> a paragraph, then a list
66. `- Installer :⏎  ```bash⏎  npm install⏎  ```⏎- Lancer` -> two items; the indented lines continue the first item as text (items hold inline content only, N16)

### Attachments

67. `![a](a.jpg)⏎![b](b.jpg)` and `![a](a.jpg) ![b](b.jpg)` -> one gallery each
68. `![son](x.M4A)` -> an audio player; `![t](x.pdf)` -> a file chip
69. `![a](a.jpg){width=50%}` -> a picture with a warning dot; the {…} is kept
70. `![a](absent.jpg)` on a device without the file -> « fichier absent de cet appareil » and « a »

### Inline

71. `**gras** *ital* ***les deux*** ~~barré~~` -> strong, em, strong(em), del
72. `2*3*4`, `a**2 + b**2`, `*args`, `**kwargs` -> as typed
73. `nom_de_variable`, `__init__`, `_x_` -> as typed
74. `*a **b*** c` -> em(a strong(b)) c; `****x****` -> as typed
75. `**gras *ital** fin*` -> strong(gras *ital) fin*
76. `Fraises (*) et cerises (*) : bio` -> as typed
77. `:red[avant midi]` -> red text; `:red[**gras** :blue[bleu]]` -> red holding bold and blue
78. `Note:red[x]`, `10:30`, `:smile:`, `a::b[1]`, `:-)` -> as typed
79. `<red::urgent>`, `Map<K::V>`, `a < b` -> as typed
80. `:foo[texte]` -> « texte » with a dotted underline
81. `:red[a ${b]} c]` -> red label holding a #SYNTAX chip, then « c »
82. `[le site](https://example.com/h)` -> a link; `[voir](a b)` -> as typed
83. `[x](https://ex.com/a_(b))` -> a link to https://ex.com/a_(b)
84. `(voir https://example.com/horaires)` -> a link to https://example.com/horaires
85. `«https://example.com»`, `“https://example.com”`, `'https://example.com'` -> links to https://example.com
86. `https://ex.com/a?b=1.` -> a link without the final « . »
87. `Voir https://ex.com/a_b*c*d_e et https://ex.com/x_(y)` -> two links, no emphasis
88. `jean_paul@example.com ou prenom.nom@ex.fr` -> as typed
89. `a -> b` -> shows « a → b »; `a->b`, `-->`, `<-`, `=>` -> as typed
90. `` `code` `` -> code; `` `a`` `` -> as typed
91. `\$budget`, `\:red[x]`, `\*x\*` -> « $budget », « :red[x] », « *x* »
92. `5$, $5, 5 $, US$ 10 et 12,50 €` -> as typed
93. `il reste $reste.` -> the value, then « . »
94. `$Budget` with a field budget -> its value (case ignored)
95. `$inconnu` -> a red chip « inconnu ? »
96. `{a, b}`, `Un { seul, puis } seul` -> as typed
97. `Super :-) et ;) et :) et :D et <3 et :smile:` -> as typed
98. `#courses #samedi et C# et F#`, `Le 03/11/2026 à 10:30, soit 2026-11-03T10:30`, `50% de 3*4 et a/b et x | y` -> as typed
99. `#tag en début de ligne⏎10:30 rendez-vous⏎1.5 kg de farine⏎2026. Une année⏎-5 € de réduc` -> one paragraph of five lines

### Fields

100. `::var[Lieu]{lieu=l'école}` -> a text field « l'école »
101. `::var[Lien]{url=https://ex.com/?id=3}` -> a text field
102. `::var[Nom]{nom=”Jean Paul”}`, `{nom=“Jean Paul“}`, `{nom="Jean Paul”}`, `{nom=«Jean Paul»}` -> a text field « Jean Paul »
103. `::var[Nom]{nom=Jean Paul}` -> a field « Jean » with the warning « Paul ignoré : écrire "Jean Paul" »
104. `::var[Nom]{nom=}` -> an empty text field; `{nom= prenom=Jean}` -> an empty nom and a setting prenom
105. `::var[Code postal]{cp=06000}`, `{tel=0612345678}` -> text fields; `{r=0}`, `{p=0,5}` -> number fields
106. `::var[Budget (€)]{budget=12,50}` -> a number field showing 12,50
107. `::var[Fait]{fait=True}` -> a yes/no field
108. `::var[Code]{c="80"}` -> a text field
109. `::var[RDV]{rdv=2026-11-03}`, `{h=10:30}`, `{tva=20%}` -> text fields, forever
110. `::var[Dossier]{d=D:\}` and `{d=C:\Users\Moi}` -> text fields « D:\ », « C:\Users\Moi »
111. `::var[Dossier]{d="D:\"}` -> a red card « guillemet jamais fermé »
112. `::var[Taille]{t="1 L" options="0,5 L","1 L","1,5 L"}` -> a choice of three items
113. `::var[Magasin]{m=marché options=marché,l'épicerie}` -> a choice of two items
114. `::var[Nom]{nom="Jean"Paul}` -> a red card « guillemets au milieu de la valeur de nom »
115. `::var[Prix]{p=1 200}` and `{tel=06 12 34 56 78}` -> red cards that name the cause
116. `::var-edit[Reste]{reste=${budget - 5}}` -> read-only, with a warning dot
117. `::var{options=a,b m=a}` -> a field named options, with a warning
118. `::var[Budget]{` + U+00A0 + `budget=80}` -> a number field
119. `::var[M]{m=x options=a,b}` -> a choice showing x with the warning « pas dans la liste »

### Writing into the note

120. `{budget=80}` + 95 -> `{budget=95}`; the editor's cursor does not move
121. `{budget=12,50}` + 13.5 -> `{budget=13,5}`; `{budget=12.50}` + 13,5 -> `{budget=13.5}`
122. `{budget=80}` + an empty box -> nothing written; the box gets a red outline
123. `::var-edit-int[N]{n=4}` + 4,5 -> nothing written
124. `{nom=Paul}` + 80 -> `{nom="80"}`; `{cp=06000}` + 63000 -> `{cp="63000"}`
125. `{nom=“Jean Paul”}` + Marie -> `{nom=“Marie”}`; `{nom=Paul}` + Jean Paul -> `{nom="Jean Paul"}`
126. `{nom=«Jean»}` + `a»}b` -> `{nom=«a\»}b»}`; `{d=x}` + `D:\` -> `{d="D:\\"}`
127. `{a="x"}` + « 12 rue X⏎63000 Clermont » -> `{a="12 rue X 63000 Clermont"}`
128. `{r=${a}}` + 5 -> nothing written
129. each of NoteDataLossTest.kt:26's 15 inputs, `$abc`, `${x}`, `a } b`, `a”}b`, `a»}b`, `D:\`, `l'école`, `a=b`, `n= m=1` and a backtick, through a text field, from bare, "…", “…”, «…» and -str values -> reads back the same text, as text (25 inputs, 125 cases)
130. `- [ ] pain` tapped -> `- [x] pain`; `- [X] fait` tapped -> `- [ ] fait`
131. `# Courses\r\n::var[Budget]{budget=80}\r\n- [ ] pain\r\n` + 95 -> `# Courses\r\n::var[Budget]{budget=95}\r\n- [ ] pain\r\n`
132. a note holding `::foo[…]{…}` and `:::bar` from a newer version, then a box ticked -> every byte except the box's is identical
133. a note starting with U+FEFF, then a field written -> the BOM is still there

### Tables, formulas and display

134. the reference table -> totals 2,40, 6,50, 6,30; `${sum(courses.total)}` -> 15,20; reste -> 64,80; `${reste / 3}` -> 21,60
135. a Prix cell `1,20` -> a number; `=qté * prix` -> 2,40
136. a Prix cell `1.20 €` -> the total cell shows #TYPE « 1.20 € n'est pas un nombre : mettre € dans l'en-tête »
137. an empty Prix cell -> its total is empty, and `sum(courses.total)` skips it
138. headers `Poste | 2025 | 2026 | Écart` -> names poste, _2025, _2026, écart; `=2026 - 2025` -> 1 with the hint « la colonne s'écrit _2025 »
139. headers `Prix (HT) | Prix (TTC)` -> names prix_ht and prix_ttc; two `Prix` headers -> the second gets a warning and no name
140. headers `Or`, `Not`, `%`, `€` -> a warning on each and no name
141. `| **Total** | =sum(t.prix) |` in table t's Prix column -> a footer: it shows the sum and is not in t.prix
142. a Part column `=prix / sum(t.prix)` with prices 2 and 6 and that footer -> 0,25, 0,75; the footer shows 8
143. `${round(total * 1,2)}`, `${max([1,5, 2])}`, a graph line `x: [8,12,16]` -> #SYNTAX « virgule décimale ? » (the graph clause holds from M1, the formula clauses from M4)
144. `${if(nb == 0, 0, total / nb)}` with nb = 0 -> 0; `${nb != 0 and total / nb > 1}` -> false
145. `${$budget * 2}` with budget 80 -> 160; a graph line `y: $courses.total` -> the column
146. `${-2^2}` -> -4; `${2^3^2}` -> 512; `${1/0}` -> #DIV/0
147. fields `a=${b + 1}` and `b=${a + 1}` -> #CYCLE on both
148. 3000 nested parentheses, 3000 `not `, 3000 `[`, 3000 `2^` -> #SYNTAX « trop imbriqué », no crash
149. a chain of 10,000 fields each reading the previous one -> computed, no crash
150. `${if(fait, "}", "")}` and `${if(fait, «}», “x”)}` -> one formula each
151. `${if(fait, ”oui”, ”non”)}` -> oui or non
152. `${SUM(courses.total)}`, `${TRUE}` -> 15,20, yes
153. `${meteo.rain["1h"]}`, `${x["current-weather"]}` -> the values of those keys
154. `repos.stargazers_count` on a list of objects -> the list of that key
155. values 0.055, 11.4, 45.7797, 1/3, 0.1+0.2, 1200, 2.1*3 -> 0,055, 11,40, 45,7797, 0,33, 0,30, 1200, 6,30
156. `${round(2/3, 3)}` -> 0,667
157. a second `::var{budget=…}` -> an error chip on the second one
158. `${unknownfn(1)}` -> #NOM?

### API

159. `GET https://api.github.com${chemin}` -> an error card « GET https://<site>/… attendu »; no request
160. `GET https://api.github.com@evil.example/user` -> the same error card
161. `GET https://api.example.com:8443/v1` -> accepted, host api.example.com
162. `GET http://example.com/` -> the card « https seulement »
163. `GET https://api.example.com/v1/items?$top=10&$filter=x` -> sent as typed
164. `?q=${champ}` with champ = `{{github}}` -> the URL holds %7B%7Bgithub%7D%7D, never the key
165. a header `X-Ville: ${v}` with v holding a line break -> an error card; no request
166. `{{github}}` bound to api.github.com, used against api.example.com -> the card « clé github liée à api.github.com »; no request
167. `{{github}}` with no key on this device -> « clé github à saisir sur cet appareil »
168. ```` ```api Météo Clermont ```` -> the card « nom attendu »
169. `?ville=$ville` where ville is a field -> sent as typed; the editor hints « écrire ${ville} »
170. a JSON answer nested 100 levels -> the card « réponse trop imbriquée »
171. `$meteo.current.temperature_2m` before any fetch -> « … »

### Time

172. a 5000-line note -> parsed in under 50 ms on desktop (M1's test)
173. each block pattern of final.out (never-closed fences and :::, pairs, mismatches, stray closers, nesting) at 4x the lines -> under 4.5x the time
174. each inline pattern of draft_timing.out and break2.out §13 (`[a](`, `${`, `:a[`, `**`, `{“` …) at 2x the length -> under 2.5x the time

### Pre-v1 forms, not read (8.7)

175. `@var-edit-str{"Budget";budget="80"}`, `@var{"Budget"; budget = 80}` and `@var-ro{"Reste"; reste = budget - 5}`, each alone in a note -> a paragraph as typed: no field, no hint, no card
176. `@var-edit-str{"Age";age="42"⏎# Après` (never closed) -> the paragraph « @var-edit-str{"Age";age="42" », then the title « Après »; no card
177. `@media-img{"plage.jpg"}`, `@media{"x"}` and `@media-xyz{"a"}`, each alone in a note -> a paragraph as typed: no picture, no hint, no card
178. `@graph-xy{"Temps"; "Paris" = "h"=[1, 2] & "°C"=[10, 12]}`, the same over two lines, and `@graph{"Temps"}`, each alone in a note -> one paragraph as typed: no graph, no card
179. `à finir <red::avant midi> vite` -> as typed, no colour (with test 79)
180. `| Ne jamais faire les courses le ventre vide.` alone, and `texte⏎| suite` -> a paragraph as typed, and one paragraph of two lines (with tests 53 and 54)
181. `::var[Nom]{nom="a%22b%7D"}` -> a text field « a%22b%7D »: no percent escape is decoded
182. a note holding the inputs of 175 to 181 and `- [ ] pain`, then the box ticked -> every byte except the box's is identical: nothing is converted

### Graphs in M1 (option B, section 12)

183. ```` ```graph-line Températures⏎x: [8, 12, 16]⏎y: [10, 14, 12]⏎``` ```` -> a line graph titled « Températures »: one series, points (8, 10), (12, 14) and (16, 12)
184. ```` ```graph Temps⏎x: [1, 2, 3]⏎y: [10, 12, 11]⏎y: [8, 9, -1.5]⏎``` ```` -> a line graph titled « Temps » with two series in two colours (`graph` alone is graph-line)
185. ```` ```graph-line Semaine⏎x: ["lun", “mar”, «mer»]⏎y: [3, 5, 4]⏎``` ```` -> three points at equal steps, labelled lun, mar and mer
186. (M1 to M3) ```` ```graph-line T⏎x: [1, 2]⏎y: courses.total⏎``` ```` -> the box titled « T » with the chip « liste attendue, comme [8, 12, 16] »; from M4, in a note with the reference table, the column (test 145); alone, the chip #NOM? « courses ? »
187. ```` ```graph-line T⏎x: [1, 2]⏎y: [10, 14⏎``` ````, and the same with `y: [10, "a"]` -> the box titled « T » with the #SYNTAX chip « [ jamais fermé », then with the #TYPE chip « a n'est pas un nombre »; never an empty pane
188. ```` ```graph-line Vide⏎``` ```` -> the box titled « Vide » with the chips « aucune ligne x: » and « aucune ligne y: »
189. (M1 to M4) ```` ```graph-bar Dépenses⏎x: ["Pâtes", "Café"]⏎y: [2.4, 6.5]⏎``` ```` -> drawn by the line renderer: two points labelled Pâtes and Café, joined by a line, under the title « Dépenses »; from M5, bars (test 18)
190. (M1 to M4) ```` ```graph-pie Parts⏎y: [1, 2]⏎``` ```` -> a code block, shown as typed, with the hint « composant Notee inconnu (version plus récente ?) »; from M5, a pie

### Linked notes (M9, 4.18)

191. `::note[Budget annuel]{annuel=7c9e6679-7425-40de-944b-e07fc1f90ae7}`, with that note on the device and titled « Budget 2027 » -> the chip « ↗ Budget 2027 », which a tap opens
192. the same line in a note whose own uuid is that one -> the card « une note ne se lie pas à elle-même »
193. `::note[B]{b=12}` -> the card « identifiant de note illisible : 12 »; `::note[B]` -> « lien vers une note attendu : {nom=…} »
194. `::note[B]{b=7C9E6679-7425-40DE-944B-E07FC1F90AE7}` -> the same note as 191 (any case)
195. B holds `::var[Épargne]{epargne=1200}` -> in A, `$b.epargne €` shows « 1200 € »
196. B also holds `::var-hide{part=${epargne / 12}}` -> `$b.part` shows « 100 »
197. B holds the sorties table of section 10 -> `${sum(b.sorties.prix)}` shows « 21,50 », and `$b.sorties.prix[1]` shows « 12 »
198. `$b` alone -> #TYPE « b est une note : écrire $b.nom »; `$b.epargn` -> #NOM? « b.epargn ? »
199. B holds ```` ```api meteo ```` -> `$b.meteo.current` gives #NOM? « les api d'une autre note ne se lisent pas », and nothing is fetched
200. A links B and B links A; B holds `::var{x=${a.y}}` -> in A, `$b.x` gives #NOM? « b lit une autre note : non suivi », and no #CYCLE anywhere
201. a uuid that no note on the device has -> the greyed chip « ↗ B · absente de cet appareil », and `$b.epargne` gives #NOM? « b absente »
202. B in the Corbeille -> the chip « ↗ B · dans la corbeille », and `$b.epargne` still shows « 1200 »
203. a field `b` and `::note[B]{b=…}` in one note -> the warning « b est déjà défini plus haut : celui-ci ne nomme rien » on the second one
204. 17 `::note` lines -> 16 chips, then the card « 16 notes liées au plus »
205. B's field changes from 1200 to 1300 while A is open -> A shows « 1300 € » without being edited
206. the picker on « Budget annuel » in a note that already has `budget_annuel` -> writes `::note[Budget annuel]{budget_annuel_2=<uuid>}`, with a blank line before and after it, as one step that Annuler takes back; the picker on « Or » writes `::note[Or]{or_2=<uuid>}`, since `or` is a reserved word
207. a box ticked in a note holding `::note[…]{…}` -> every byte but the box's is identical (as test 132)
208. `x: [1, 2]` and `y: [b.epargne, b.part]` in a graph-line -> two points, 1200 and 100

### Pictures: size, alignment, crop and rotation (4.14)

In these tests p.jpg is a picture on the device, 400 by 200, its four quarters red, green, blue and yellow from the top left; s.mp3 and t.pdf are on the device; absent.jpg is not.

209. `![p](p.jpg){w=50%}` -> the whole picture at its proportions, half the pane wide, on the left, no warning dot; at a phone's width, half of its pane
210. `![p](p.jpg){w=50% align=center}` and `{w=50% align=right}` -> half the pane wide, in its middle, then on its right; `{W=50% Align=Center}` -> as `{w=50% align=center}`
211. `![p](p.jpg){w=50% crop=50,0,50,100}` -> the right half only, green over yellow, square, half the pane wide; the file is not changed
212. `![p](p.jpg){w=25% rot=90}`, `{w=50% rot=180}`, `{w=25% rot=270}` -> turned clockwise: blue at the top left, then yellow, then green
213. `![p](p.jpg){w=50% align=center crop=0,0,100,50 rot=90}` -> the top half of the turned picture, blue then red, square, in the middle of the pane, no warning dot
214. `![p](p.jpg){w=3%}`, `{w=120%}`, `{w=abc}`, `{w}`, `{align=middle}`, `{crop=10,5,80}`, `{crop=50,0,60,100}`, `{rot=45}`, `{rot=360}` -> the picture as without the group, with the warning dot; the group is kept as typed
215. `![p](p.jpg){w=50% zoom=2}`, `{w=50% w=80%}` and `{w=50% #grand}` -> half the pane wide, with the warning dot
216. `![a](p.jpg){w=50% align=right rot=180}⏎![b](p.jpg){crop=0,0,50,50 w=10%}` -> one gallery half the pane wide on its right, a turned, b only red; no warning dot
217. `![son](s.mp3){w=50%}` and `![t](t.pdf){rot=90}` -> an audio player and a file chip, as without the group, each with the warning dot
218. `![a](absent.jpg){w=50%}` -> « fichier absent de cet appareil » and « a », no warning dot; `![b](absent.jpg){w=2%}` -> the same with the warning dot
219. setting w to 60 % in `![p](p.jpg){ rot=90  #x zoom=2 }` -> `![p](p.jpg){ rot=90  #x zoom=2 w=60% }`; then rot to 180 -> only « 90 » becomes « 180 »; `![p](p.jpg)` -> `![p](p.jpg){w=60%}`; Réinitialiser -> `![p](p.jpg)`

### Videos (4.14)

In these tests v.mp4, v.MOV, v.m4v, w.webm, k.MKV and x.avi are videos on the device, and a.jpg and b.jpg pictures; absent.mp4 is not.

220. `![v](v.mp4)`, `![v](v.MOV)`, `![v](v.m4v)`, `![w](w.webm)`, `![k](k.MKV)` and `![x](x.avi)` -> a video player each, no warning dot
221. `![v](v.mp4){w=50% align=center}` -> a video player half the pane wide, in its middle, no warning dot
222. `![v](v.mp4){w=50% rot=90}` -> a video player half the pane wide, not turned, with the warning dot; `![v](v.mp4){crop=0,0,50,50}` -> a video player across the pane, whole, with the warning dot
223. `![a](a.jpg)⏎![v](v.mp4)⏎![b](b.jpg)` and `![a](a.jpg) ![v](v.mp4) ![b](b.jpg)` -> a gallery of a, a video player, a gallery of b
224. `![v](absent.mp4){w=50%}` -> « fichier absent de cet appareil » and « v », no warning dot

### Graph settings (4.12, lot 6h)

225. ```` ```graph-bar Dépenses {height=200}⏎x: [1, 2]⏎y: [2, 3]⏎``` ```` -> drawn 200 high; with `{height=50}` 120 high, with `{height=grand}` 300 high
226. ```` ```graph Temps {colors=violet,Blue}⏎x: [1, 2]⏎y: [1, 2]⏎y: [3, 4]⏎y: [5, 6]⏎``` ```` -> the first series violet, the second blue, the third gold (the colour of its rank); with `{colors=mauve}` the first series orange
227. ```` ```graph-pie Parts {colors=green,orange}⏎y: [1, 2, 3]⏎``` ```` -> slices green, orange, then gold (the colour of the third rank)
228. ```` ```graph-line T {sort=up height=200 #id}⏎x: [1]⏎y: [2]⏎``` ```` + height 260 in the settings panel -> `{sort=up height=260 #id}`; + kind bar -> ```` ```graph-bar T {sort=up height=200 #id} ````; ```` ```graph T⏎x: [1]⏎y: [2]⏎y: [3]⏎``` ```` + colour violet for series 2 -> ```` ```graph T {colors=orange,violet} ````

### Cell colours (4.11, lot T)

229. `| Quoi | Prix |⏎|---|---|⏎| Musée {bg=red} | 12 {BG=Green} |⏎| {bg=blue} | 3 |` -> cells « Musée » on a soft red, « 12 » on a soft green, an empty cell on a soft blue, no warning dot
230. `| Prix {bg=blue} |⏎|---|⏎| =2 * 3 {bg=red} |` -> the column named prix, its header on a soft blue; the formula gives 6 on a soft red
231. `| a |⏎|---|⏎| ${1 + 1} |`, `| a{bg=red} |` and `| total {2026} |` -> cells « 2 », « a{bg=red} » and « total {2026} », no colour
232. `| a |⏎|---|⏎| 1 {bg=yellow} |`, `{bg=red w=2}`, `{bg}`, `{bg=red bg=blue}` and `{#x}` -> « 1 » with the warning dot; red where a first `bg=red` reads, no colour otherwise; the group is kept as typed
233. `Table: t⏎| Qté | Prix |⏎|---|---|⏎| 2 | 3 {bg=green} |⏎| Total | =sum(t.prix) {bg=green} |` -> a footer that shows 3, on a soft green
234. « Couleur » > red on the selection of the two cells of row 1 in `| a | b |⏎|---|---|⏎| x |  y |` -> `| x {bg=red} |  y {bg=red} |`, as one step that Annuler takes back; « Aucune » -> `| x |  y |`
235. « Ligne » > « Couleur » > blue in `| a | b | c |⏎|---|---|---|⏎| 1 |` -> `| 1 {bg=blue} | {bg=blue} | {bg=blue} |`; « Colonne » > « Couleur » > green on column a -> `| a {bg=green} | b | c |` and `| 1 {bg=green} |`
236. typing x in the empty cell of `| {bg=red} |` -> `| x {bg=red} |`; emptying `| x {bg=red} |` or clearing it -> `| {bg=red} |`; the cell with the focus shows « x », without the group
237. cells copied in the app from `| x {bg=red} | y |` and pasted over `| 1 | 2 {bg=green} |` -> `| x {bg=red} | y |`; the same text pasted from another app -> `| x | y {bg=green} |`

### Empty lines (4.2, line for line, lot B)

238. `- un⏎- deux`, twelve empty lines, then `| a | b |⏎|---|---|⏎| 1 | 2 |` (the owner's note) -> the list, eleven empty lines, the table
239. `:::details[S]{open}⏎- a⏎- b⏎:::⏎fin` -> a section holding a list of two items, then « fin »; `:::details[S]{open}⏎⏎x⏎⏎:::` -> a section holding « x » and no empty line
240. `# A⏎B` and `# A⏎⏎B` -> a title and a paragraph, no empty line between them; `# A⏎⏎⏎B` -> one empty line between them; `# A⏎` and 12 line ends, then `B` -> eleven
241. `⏎⏎A⏎⏎⏎` -> two empty lines, then « A », and nothing after it
242. `:::details[S]{open}⏎⏎⏎A⏎⏎⏎:::` -> a section holding one empty line, « A », one empty line: the opener and the closer count as blocks
243. `- a⏎⏎- b` -> two lists, no empty line between them; `- a⏎⏎⏎- b` -> two lists, one empty line between them
244. `> a⏎>⏎> b` -> one quote of three lines, the middle one empty; `> a⏎⏎> b` -> two quotes; `Table: t⏎⏎| a |⏎|---|` -> a paragraph, then a table without a name, no empty line
245. ```` ```⏎a⏎⏎⏎b⏎``` ```` -> one code block « a⏎⏎⏎b », no empty line; `::notee{v=2}⏎⏎⏎A` -> the banner, one empty line, « A »
246. `A⏎⏎⏎B`: typing x on its empty line -> `A⏎⏎x⏎⏎B`, as one step that Annuler takes back; Enter on it -> `A⏎⏎⏎⏎B`; Backspace on it -> `A⏎⏎B`
247. `A⏎⏎B⏎⏎⏎⏎C`: B moved under C -> `A⏎⏎⏎⏎C⏎⏎B`; A moved under B -> `B⏎⏎A⏎⏎⏎⏎C`

---

## 14. Where each break went

The attack's items, in its order. Severity is the attack's. "Checked" names the output that ran it; "specified" means no prototype ran it.

| # | sev. | break (case ids) | fix in Notee 1 | where | evidence |
|---|---|---|---|---|---|
| 1 | critical | a filled-in value extends the API host; `@` in the authority (B37d, B37b) | the host is `[A-Za-z0-9.-]+`, then `:port`, `/`, `?`, `#` or the line end; a key is bound to that exact host | 4.13, C8 | checked, F1 (break_fixed.out) |
| 2 | critical | unbounded nesting in formulas and `:::` (B10, N12a-c, B27) | depth caps (formulas 64, `:::` 8, lists 8, labels 8, JSON 64); an iterative block pass and name sort | 4.5 | checked, F4 and final.out (B27n) |
| 3 | critical | CR LF offsets shifted by normalisation (N10c) | the text is never normalised; offsets are into the stored text; the token is found again at write time | 4.1, 4.17 | checked, final.out (N10cW) |
| 4 | high | ```` ```npm install``` puis relancer ```` opens a fence (N01) | no backtick in a backtick fence's info string (CommonMark) | 4.2 | M1 d08493b; final.out |
| 5 | high | one typo swallows the rest (N01c, N01d, N01e, B26) | an unclosed fence or `:::` is a one-line card; closers pair by the colon rule | 4.2, C21 | checked, final.out |
| 6 | high | `~~~` decoration opens a fence (N01b, B24) | no `~~~` fences | 4.2, C22 | checked, final.out |
| 7 | high | decimal comma in cells and fields (N03a, B31k, N03g, N03h) | `1,20` is a number in cells and field values; the writer keeps the separator | 4.1, 4.11, C20 | checked, F7 and final.out |
| 8 | high | `round(total * 1,2)`, `[1,5, 2,5]` silently wrong (N03i-k) | `,` between two digits in a formula is #SYNTAX « virgule décimale ? » | 4.7 | specified |
| 9 | high | year headers, Prix (HT)/(TTC), reserved and empty headers (N04a-f) | `_2025`; collisions keep `(…)`; empty/reserved → warning, no name; editor hint | 4.11, C26 | checked, final.out (N04a, N04c, N04e) |
| 10 | high | 06000, 0612… read as numbers (B15) | a leading 0 before a digit is text | 4.1, C3 | checked, final.out |
| 11 | high | `l'école`, `?id=3` make the field a paragraph (B12, N06a, B13) | `'` and `=` allowed in bare values | 4.4 | checked, F5 and final.out |
| 12 | high | `{nom=Jean Paul}` silently drops Paul (N06b, N06g) | a warning naming the ignored word; the writer quotes values with spaces | 4.4, 4.10 | parse checked (final.out); warning specified |
| 13 | medium | `nom=`, `nb-personnes`, `] {`, text after the field: the field vanishes (B14, N06c, B17, N06d, N06e) | a red card with the reason; spaces allowed around `=` and between `]` and `{`; `nom=` is empty | 4.2, 4.4, C30 | checked, final.out |
| 14 | high | an empty cell breaks every total (N03e) | empty is empty; aggregates skip it | 4.7, C27 | checked, F7 |
| 15 | medium | blank line inside a table, row without `\|`, table without outer pipes, quote under a table (N02, N02b-d) | GFM rows and headers; editor hints | 4.2, C25 | specified |
| 16 | medium | `if` cannot guard a division (B08) | lazy `if`, `and`, `or` | 4.7, C29 | checked, F6 |
| 17 | medium | iOS `”` used to open a string (N07b, N07c) | `"`, `“`, `”` are one class | 4.1, C15 | attributes checked (final.out); formulas specified |
| 18 | medium | NBSP from ⌥ chords (B23, N10b, N09c) | `ws` includes U+00A0 and U+202F, one helper | 4.1 | checked, final.out (N10b) |
| 19 | medium | `Table : courses` ignored (B29, N09c) | `table ws* ":"` in any case | 4.2, C9 | specified |
| 20 | medium | a BOM hides the first title and the version marker (B35, N10a) | skip one U+FEFF on line 1, keep it in the text | 4.1 | checked, final.out |
| 21 | medium | autolink takes `)` or a closing quote (B01, N09b) | GFM's end rule plus `» ” ’ ' "` | 4.3 | checked, final.out |
| 22 | medium | 0.055 shows 0,06 (N13b) | 3 to 6 exact decimals show in full | 4.7, C28 | checked, final.out |
| 23 | medium | `True`, `::Var`, ```` ```Graph-bar ````, `:Red` (N07a, B22, B22b) | every name ignores case | 4.1, C16 | checked, final.out (case, N07a) |
| 24 | medium | JSON keys `1h`, `current-weather`, lists of objects (N11b-f) | `x["key"]`; `.key` maps over a list of objects | 4.7 | specified |
| 25 | medium | two-pass filling could leak a key (N11a) | one left-to-right pass; filled text is never rescanned | 4.13, C8 | specified (the prototype is one pass) |
| 26 | medium | dates, times and % could change type later; `in`, `null`, `mod` taken later (N14a, N14b) | the guess list is frozen; those words are reserved now | 4.4, 8 | checked, final.out (N14a) |
| 27 | medium | a totals row gives #CYCLE (N05) | footer rows | 4.11, C24 | checked, break2.out (N05b) |
| 28 | low | `(*) … (*)` italic (N09a, B04) | the bracket rule; globs keep `\*` | 4.3 | specified |
| 29 | low | `+ de 50 personnes` is a list (B28) | no `+` bullet | 4.2, C23 | specified |
| 30 | low | `Prix en $US` shows a red chip (B02) | **not changed**: the red chip « US ? » stays, as the owner accepted; `\$US` writes it | 5 | open point |
| 31 | low | `${$budget * 2}`, `y: $courses.total` (B07b, N13a) | a `$` before a name inside a formula is ignored; `${prix * 20%}` stays #SYNTAX | 4.7 | specified |
| 32 | low | `options=0,5L,1L` cannot hold a comma (B21) | each item may be quoted on its own | 4.10, C2 | checked, final.out |
| 33 | low | `?ville=$ville` sent as typed, silently (N11g) | the editor marks it « écrire ${ville} » | 4.13 | specified |
| 34 | low | `{…}` after an image, a link or a header; `data`/`form` fences (N14c-e) | parsed, kept and ignored with a warning dot; reserved roots | 4.3, 4.11, 4.14, 7 | specified |
| 35 | low | `-edit` on a computed value loses typing (N08) | always read-only, a warning dot | 4.10 | specified |
| 36 | low | gallery wording (N15) | consecutive picture-only lines form one gallery | 4.2, 4.14 | specified |
| 37 | low | a lone `{` hides a formula; a backtick in a formula string (N09d, N09e) | **not fixed in v1**: known limit; escape `\{`, or keep backticks out of formula strings | 4.5 | open point |
| 38 | low | Windows paths in braces (N17a-c) | `\` is plain in directive braces outside strings; `"D:\"` gives a card that explains | 4.4, 5 | checked, final.out (N17a, N17d) |
| 39 | low | a pasted newline splits a field line (B38) | the writer turns CR and LF into a space | 4.10, 4.17 | checked, final.out |
| — | — | stale cost claim (section 12 of the draft) | section 12 rewritten from the code at 1d3863c | 12 | git |

---

## 15. Weaknesses, and checks still needed

1. **Barely more concise:** about 2% on the reference note. Directives buy uniformity and robustness, not keystrokes.
2. **Expensive to type by hand on a phone.** `[ ] { }` sit on the third layer and are ⌥/⌥⇧ chords on a French Mac. The toolbar is mandatory.
3. **A lot to learn at the edges.** There are four placements of one shape (`:x[…]`, `::x[…]`, `:::x`, ```` ```x ````) and four value signs (`$name`, `${}`, `=` in cells, `{{key}}`).
4. **Two number rules.** A cell or a field accepts `1,20`, a formula does not. The guard also catches common hand-typed calls: `[8,12,16]`, `round(total / 3,2)` and `round(12.345,2)` each give a chip asking for a space after the comma. This trades a visible surprise for a silent error.
5. **Not pretty in other viewers.** `::var[…]{…}` lines are legible but literal, and they merge into one paragraph. A `$name` before a `${…}` renders as TeX math on GitHub.
6. **More divergences from CommonMark** (4.6), now including the one-line card for an unclosed fence, which GitHub and Drive do not share. Pasted Markdown mostly works, not always identically.
7. **A fence typo can still reach the next closing line.** If a ```` ``` ```` closer exists further down (the end of another code block), an unclosed opener runs to it, as in CommonMark. The editor's colouring shows it at once.
8. **Guessed field types.**
   - `80` is a number and `"80"` is text.
   - Changing `80` into `${budget * 2}` makes the field read-only.
   - The editor colours the value by kind to make this visible.
9. **`Table:` and the footer rule are outside directives.** Both are borrowed (Pandoc captions, the spreadsheet habit) because they read well.
10. **The directives proposal is a 2014 discussion draft.** Compatibility with remark-directive and Docusaurus holds for typical notes only.
11. **Editing outside Noteelus is risky.** Google Docs may re-serialise `.md` files, escaping `[`, `$` or `_` (third-party report: https://www.dsebastien.net/2026-10-21-google-docs-now-edits-markdown-files-natively/). A directive that comes back as `\[` silently becomes text. Noteelus should detect such escapes after a sync.
12. **Uuids in the raw text** (`::note`, storage names) are unreadable. The label next to them helps, but it can go stale.
13. **A small format per raw directive:** `x:`/`y:` for graphs, an `.http` subset for APIs.
14. **The evidence is Python prototypes.** They were fuzzed, timed and attacked twice, but no Kotlin parser covers more than M1's blocks. Nothing checked Kotlin/Native or timed an Android phone. The pre-pass limit of 4.5 (N09d/e) remains.
15. **Still to check, before the syntax is frozen:**
    - the French iPhone and Gboard layers behind every tap count;
    - whether iOS smart quotes and dashes reach the editor at all, given autoCorrectEnabled = false (TextFieldWithLineCount.kt:300);
    - how Drive's preview renders `:red[…]`, `::var` lines, a table under `Table:`, `> [!tip]` and two `$` on one line;
    - whether editing a note in Google Docs rewrites its Markdown;
    - whether Kotlin's `Double.toString` gives the shortest form on every target, which the display rule (4.7) relies on.

---

## Sources

- CommonMark 0.31.2, https://spec.commonmark.org/0.31.2/:
  - §2.1, line endings: LF, CR, CRLF;
  - §3.1, blocks before inline;
  - §4.1, thematic breaks (example 60);
  - §4.2, 1 to 6 `#` (example 63);
  - §4.5, fenced code: no backtick in a backtick fence's info string (example 145), and an unclosed fence runs to the end of its container;
  - §5.2, ordered markers;
  - §6.5, URI autolinks with a 2 to 32 character scheme.
- GFM, https://github.github.com/gfm/ (fetched 3 Nov 2026):
  - §2.1, line endings;
  - §4.10, tables: "The table is broken at the first empty line, or beginning of another block-level structure"; the header must match the delimiter row's cell count; missing cells are filled and extra ones ignored; outer pipes are optional;
  - §6.9, extended autolinks: trailing punctuation and unmatched trailing parentheses are left out, and "`<` immediately ends an autolink".
- GitHub alerts, https://docs.github.com/en/get-started/writing-on-github/getting-started-with-writing-and-formatting-on-github/basic-writing-and-formatting-syntax.
- GitHub diagrams, https://docs.github.com/en/get-started/writing-on-github/working-with-advanced-formatting/creating-diagrams.
- GitHub's renderer: `gh api markdown`, run on 3 Nov 2026 on ghcheck/t1.md to t4.md and the draft's reference note.
- GitHub Linguist, lib/linguist/languages.yml (https://github.com/github-linguist/linguist/blob/main/lib/linguist/languages.yml), fetched on 3 Nov 2026 and searched again for `data`, `form`, `graph`, `api` and `notee`.
- Obsidian callouts, https://obsidian.md/help/callouts.
- CommonMark generic directives proposal, https://talk.commonmark.org/t/generic-directives-plugins-syntax/444; micromark-extension-directive, https://github.com/micromark/micromark-extension-directive; remark-directive, https://github.com/remarkjs/remark-directive.
- MyST, https://mystmd.org/guide/syntax-overview (colon fences, more colons outside); Djot, https://github.com/jgm/djot/blob/main/doc/syntax.md; Org mode spreadsheet, https://orgmode.org/manual/The-Spreadsheet.html.
- Drive Markdown preview, https://workspaceupdates.googleblog.com/2026/10/preview-edit-and-collaborate-on-Markdown-files-natively-across-Drive-and-Docs.html.
- Code facts, read with git:
  - at cc36885: TextFieldWithLineCount.kt:300; FileStorageManager.kt:18-23;
  - at ae056be (notee-language's tip when this was written): NoteeGraph.kt:57, :69, :88, :106-111, :133-152 and :216; GraphAxis.kt:61-62, :70 and :88-89; NoteeGraphUiState.kt:6-19; CompositionItemsDrawTest.kt:24, :114-192, :135 and :247; GraphAxisTest.kt:89;
  - at 1d3863c (notee-language; section 12 names the later commits, up to ae056be):
    - NoteeBlockParser.kt (lineStarts, indexAfterSpaces, titleLevel, isDivider, isQuoteLine, readQuote, isTableStart, readTable, tagLineAt, noteeTagEnd, fenceLength, readCode), NoteeBlock.kt, NoteeInline.kt and NoteeInlineStyles.kt;
    - TagCode.kt (5ed0523's defaults at 42-60, FileType.fromExtension at 93-97);
    - CompositionViewModel.kt (line 228's catch, resolveTagToCompositionItem, replaceVariableValueInCurrentNote, replaceKeepingSelection, variableTagPattern and the percent escapes at 444-474);
    - noteeGraph/NoteeGraph.kt, GraphAxis.kt and NoteeGraphUiState.kt (one kind of graph; graphType never read);
    - NoteeBlockParserTest.kt (66 tests), NoteeInlineTest.kt (52), RenderedPaneTest.kt (59), VariableTagTest.kt (8), NoteDataLossTest.kt (36);
  - at a8e364c (finish-app): AppModules.kt:47-50 and NoteeDatabase.kt:26 (the Room rule of section 12);
  - b99fbdd: the 2024 demo note (EditorViewModel.kt:28-42).
