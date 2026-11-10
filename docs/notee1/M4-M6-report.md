# Notee 1, M4 to M6: report

Branch `claude/great-noether-ti0ih6`, from `notee-m2-m3` at d3df4da. `notee-m2-m3` itself is unchanged by this work.

Commits:
- 48a9e34 feat: formulas and the values of a note, computed in order (M4, the core);
- 3d0f421 feat: the pane shows what `$name`, `${…}` and `=` cells give (M4, the pane);
- c1e8c3c merge of `m5-graphs`: 8eae6a9 bars and pies, cc7e8a7 the axis of bars at zero (M5);
- 836b63a merge of `m6-attachments`: 924ec53, 46d0aac, 706fc9e, 8b7e420, f8adf0a (M6);
- 176a065 feat: graphs read formulas, and conformance holds for M4 to M6;
- aee3d5d fix: a table's cells are found without hashing the table;
- the commit that adds this report.

M5 and M6 were built by two agents in worktrees of their own, then merged and checked here. M4 was built here.

## Counts
- **desktopTest:** 867 tests, 0 failures, 1 skipped (`ZipWriterTest.theMacUnzipsIt`, as before). It was 796 on `notee-m2-m3`.
- **Conformance:** every built case holds.

  | milestone | tests | hold |
  |---|---|---|
  | M1 | 116 | 116 |
  | M2 | 9 | 9 |
  | M3 | 4 | 4 |
  | M4 | 39 | 39 |
  | M5 | 3 | 3 |
  | M6 | 4 | 4 |

  - M1 now counts 116, not 120. Tests 143 and 186 belong to M4, which completes or replaces them, and 189 and 190 to M5. STILL_TO_BUILD is empty.
  - Still listed for later: 153 and 154 (an object, which only the answer of an api gives) and 159 to 171 (api and keys, M7 and M8).

Run it in a Linux container with:

```
LC_ALL=C.UTF-8 LANG=C.UTF-8 xvfb-run -a ./gradlew --no-daemon --console=plain :composeApp:desktopTest
```

## What was built

### M4: formulas (4.7 to 4.11)
- **Reading** (NoteeFormula.kt).
  - A formula is read once into steps for a stack of values: computing it never calls itself. `1 + 1 + …` and `true and …` over 10,000 terms are computed on a 256 KB stack.
  - Reading calls itself only for each level of `(`, `[`, `not`, `-`, `^` or a call. Past 64 levels it gives #SYNTAX « trop imbriqué », tested at 3000 levels of each kind on a 256 KB stack.
  - `if`, `and` and `or` compute only the side they need.
  - A `,` between two digits is #SYNTAX, the decimal-comma chip. A `$` before a name is left out.
  - Names, functions and words are read in any case.
- **The values of a note** (NoteeNoteValues.kt).
  - Its fields and named tables share one namespace, compared in any case. A second definition names nothing and its line says so.
  - Fields, formula cells, columns and tables are computed in the order Kahn's algorithm finds. A chain of 10,000 fields is computed on a 256 KB stack. What is left reads itself and is #CYCLE.
  - In a cell, the columns of its row come first.
  - A footer is left out of its column and computed after it.
  - `sum()`, and the other functions of a list, are computed once per column, whichever row asks.
- **Display.**
  - A number shows with a decimal comma, by 4.7's rule: as typed when typed; otherwise whole, all decimals when 3 to 6, or 2. `round(x, n)` shows n.
  - Chips are red on pale red, their code then their words, in the language of the device: #NOM? « budjet ? », #TYPE « 1.20 € n'est pas un nombre : mettre € dans l'en-tête », #DIV/0, #CYCLE, #SYNTAX.
- **The pane.**
  - `$name` and `${…}` show their values in paragraphs, titles, quotes, lists, labels, callouts, captions and cells.
  - The inline reader reads `$name` with its keys (`.` only before a name, `[` only before digits). It reads `${formula}` to its paired `}`, whose brackets pair with nothing outside it (4.5, test 81).
  - Tables:
    - a `=` cell shows its value;
    - a typed number shows with a decimal comma;
    - a header that gives its column no name says so (139, 140).
  - Fields:
    - a computed value shows read-only;
    - `-edit` on it says it is ignored;
    - a choice shows its `options=` items as chips, a tap on one writes it, and a value not in the list says so;
    - a second definition says so.
  - Graphs: `x:` and `y:` take any formula, and each series is named after the last part of its formula. M1's literal-list reader is gone; the formula reader gives the same chips for `[8,12]` and for a `[` never closed.
  - The editor hints « 2026 est un nombre ; la colonne s'écrit _2026 » (138).

### M5: bars and pies (4.12), by an agent
- graph-bar draws bars: one group per x item, the bars of each series side by side, and an axis that holds 0.
- graph-pie is registered. It draws its first `y:` line, labelled by `x:` when there is one, with chips for a negative number and for nothing to draw.
- The agent added these rules to section 4.12 of the spec, as an M5 bullet, since the spec had none for pies.

### M6: attachments by extension (4.14), by an agent
- FileType knows heic, webp, gif, m4a and aac, in any case.
- A line made only of embeds gives attachments: a gallery of the pictures that follow each other, an audio row, a file chip, or « fichier absent de cet appareil » with the alt text.
- A `{…}` after an embed is kept and ignored, with a warning.
- A destination with `/`, `\`, `.` or `..` is never looked up on the device.

## Decisions the spec did not make
1. **A list in the text** shows between `[ ]` with `; ` between items, since its numbers have decimal commas: `[2,40; 6,50]`.
2. **Column names are not names of the note.** 4.9 says "field names, Table: names, API names and column names share one namespace". Read literally, two tables could not both have a Total column, so a column is named only inside its table: `courses.total`.
3. **A second definition** gets a warning line on its field or under its table's caption, not a red card, so the field stays usable.
4. **Choices** show as chips under the field, one per item.
5. **Number labels** under bars and pies follow 4.7's rule for computed values, as 4.12 says: `[2.5, 3]` labels 2,50 and 3. The M1 reader showed them as typed.
6. **The decimal-comma chip** of `[3, -1,5]` names `1,5`, since `-` is an operator in a formula. M1 named `-1,5`.
7. **A string never closed** in a graph line gives its own chip, « " jamais fermé », not « [ jamais fermé ».
8. **A place out of a list**, `a[5]`, is #NOM? « [5] ? »; a key missing from an object is #NOM? with the key.
9. **Words I chose**:
   - « formule illisible à … »;
   - « formule vide »;
   - « … n'est ni vrai ni faux » and « … n'est pas une liste »;
   - « -edit ignoré : une valeur calculée ne s'écrit pas »;
   - « … est déjà défini plus haut : celui-ci ne nomme rien »;
   - « … ne donne pas de nom à la colonne ».

   The agents chose the pie chips and « {…} ignoré dans cette version ».
10. **The decimal-comma chip of a formula** completes the spec's advice with the number typed: « 1,2 : virgule décimale ? écrire 1.2, ou 1, 2 pour deux nombres ».

## Checks run here
- **Tests.**
  - The pure tests (formula, note values, inline, parser, graphs): 280, run on a JVM build of the `notee` package in seconds, then in desktopTest.
  - M4's core tests were written just after its code, not before. Their mutation run is below.
- **Mutations, M4 core** (NoteeFormula.kt, NoteeNoteValues.kt): 30, each applied alone.
  - 28 were caught. The two that survived, `count` over text and a row's column over a field of the same name, got tests and are now caught.
- **Mutations, M4 wiring**: 18 mutations of the inline reader, the view model, the field and choice composables, the graph reader and the chip tag. Each was applied alone, against the pane, draw, inline, graph, attachment and conformance tests.
  - 16 were caught.
  - Two survived and now have a test that catches them: a Table: line that names what a field names, and values in the lines of text around an attachment.
  - Before the run I added three tests: `$name` and `${…}` read through a fake `valueOf`, a tap on a drawn choice, and the time of a table's cells.
- **Time.**
  - Computing every cell of a table takes less than 5.5 times as long for 4 times the rows. Before aee3d5d it took 27 times as long, because a table was found by hashing all it holds.
  - `prix / sum(t.prix)` on every row computes the sum once.
  - Test 174 now times `${a` and `$a.` lines: 2.0 to 2.1 times as long for twice the length.
- **Mutations, M5 and M6** were run by their agents.
  - M5: 9 mutations, all caught after one more test (bars standing on 0).
  - M6: 7 mutations, all caught after two more tests (a `{…}` that is no attributes, a text line between two galleries). Among them:
    - FileType's case;
    - the guard against `/`, `\`, `.` and `..` in a destination;
    - the balancing of `(` in a destination;
    - the ignored-attributes flag;
    - a missing file ending a gallery.

    Not mutated: the `catch (CancellationException)` the agent added when the item builder became suspend.

## History that cannot be rewritten
These commits are pushed; they are described here rather than amended.
- The agents' commits use `feature:` where the others use `feat:`.
- 44dfa61, on `notee-m2-m3`, ends with `Co-Authored-By: Claude <noreply@anthropic.com>`, without the model name the other commits carry.

## What I could not check
- **Android and iOS were not built.** iOS cannot build on Linux, and no Android SDK is installed here.
  - The core is common Kotlin with no platform call.
  - Number display relies on `Double.toString` giving the shortest writing, which Kotlin/Native does too, but it was only run on the JVM.
- **The look** of chips, choice chips, bars, pies and attachments is checked by bounds, colours of pixels and texts, not against a design.
- **Not built:**
  - audio playback and opening a file chip;
  - the Media button's write step;
  - `::note` (M9: `$annuel` is a #NOM? chip);
  - the api names of M7 (`$meteo`, `$gh` are #NOM? chips until then).
