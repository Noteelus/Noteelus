# Notee 1, M2 and M3: report

Branch `notee-m2-m3`, from finish-app at 5a57963:
- 253b55a feat: `:::` containers, with `:::details` sections that fold on the device;
- 5d45c9f test: conformance 21 to 29 must hold;
- afed1ac feat: tables drawn as tables, named by their `Table:` line;
- 0785bc3 test: conformance 49 to 52 must hold, and 43, 45 and 50 check their editor hints;
- cc0e63a, the first version of this report;
- 44dfa61 test: the nested-section key test returns nothing, so its class loads;
- the commit that adds this version: tests for the UI mutations that first survived.

**Read this first.** `:composeApp:desktopTest` ran in this session and is green: 796 tests, 0 failures, 1 skipped (`ZipWriterTest.theMacUnzipsIt`, as on finish-app). Conformance: M1 120/120, M2 9/9, M3 4/4.

The first version of this report could not run it, because the network policy refused `dl.google.com`. Once that host was allowed, the first run found one bug of mine (44dfa61): a test method that returned a value, so JUnit refused all of RenderedPaneTest.

In a Linux container, run it with a virtual display and a UTF-8 locale:

```
LC_ALL=C.UTF-8 LANG=C.UTF-8 xvfb-run -a ./gradlew --no-daemon --console=plain :composeApp:desktopTest
```

Without them, 15 tests that predate this work fail: ShareTest and AppQuitTest need an X11 display, and ZipWriterTest writes a file named « Idées d'été.zip ».

## What was built

### M2: `:::` containers (4.2, 4.15)
- **Parser** (NoteeBlockParser.kt). One forward pass. The open containers sit on a list, never on the stack of the parser. `NoteeBlock.Container` holds its blocks; `NoteeBlock.ContainerCard` is a one-line card.
  - **Colon rule.** A closer closes the innermost open container whose opener has as many colons or fewer. The containers still open inside it become cards, and their blocks stay where they are.
  - **Cards:** an opener never closed (« :::details jamais fermé », with the colons and name as typed); an opener inside 8 others (« trop imbriqué »); a closer with nothing to close (« ::: sans ouverture »). The lines after an opener card are read where they are.
  - **Depth cap 8.** Past it, the stack never grows: finding a closer's partner costs at most 8 steps, so any note stays linear.
  - Fences are read first: a `:::` line in a fence body is code, and a ```` ``` ```` inside a container still closes at the first long-enough closer below it.
  - A `:::` line ends a paragraph, a list, a quote and a table above it. An indented one is text (column 0 rule).
- **Pane.**
  - `:::details[Titre]` is a section (CompositionItem.Details) that a tap opens or closes. `{open}` opens it by default. With no label it is titled « Détails ».
  - Open or closed is kept in the CompositionViewModel, by note id and rank among that note's sections. It is never written into the note.
  - Any other container is framed with its name (CompositionItem.Frame). `:::var` and `:::notee` get the hint « var s'écrit seul sur sa ligne : ::var[…] », `:::red` and the other inline names the existing inline hint, and `::details[…]` « details entoure des lignes : :::details[…] puis ::: ».
  - Boxes and fields inside a section write into their lines, as anywhere else.
- **Rendering.** The `when` over items moved into `NoteeCompositionItem`, so a section or a frame shows its items with the same code. It calls itself at most 8 deep, since the parser caps nesting at 8.

### M3: tables (4.2, 4.11)
- **Parser.** `NoteeBlock.Table` now holds:
  - a caption;
  - columns, each with its header, its alignment from the `|---|` row (`:--`, `:-:`, `--:`) and its name;
  - rows padded or cut to the header's width, each cell with its offsets and its text as typed.
- **`Table:` line.** In any case, with a space before the `:` or not, and at least one space after it. It names the table only when directly above the header, and is then part of the table block. The name is the slug of its text without a trailing `{settings}`. A text with no letter or digit (`Table: €`) gives an unnamed table and a warning under the caption.
- **Column names** (needed for the footer rule): the slug of the header without `{settings}`. Two headers of one slug both keep their `(…)` part. A name still repeated has none after its first column, and an empty or reserved one has none.
- **Totals row (footer).** A row is a footer when one of its cells, in a named column C, holds a formula that reads `<this table's name>.C`, outside strings and in any case. A name after a point is a key, never a table, so `x.t.prix` does not count. The flag is on `NoteeTableRow.isFooter`. As 4.11 says, a footer "shows like any other row", where it is. Leaving it out of the column lists, and computing it after them, belong to M4.
- **Cells.** Each is read for its inline marks: `\|` shows as `|`, and `\=x` as « =x ». A cell starting with `=` is a formula and shows its source text, as typed, until M4.
- **Pane.** A grid drawn with a custom Layout (NoteeTable.kt), with the caption above it. Each column is as wide as its widest cell up to 240 dp, past which text wraps. Each row is as tall as its tallest cell. Cells line up as their column says, the header included. A wide table scrolls sideways.
- **Editor hints** (tests 43, 45 and 50). They come out of the same parser pass (`noteeEditorHints`) and are computed off the main thread in EditorViewModel. A line under the editor shows the hint of the lines the cursor is on. The editor still renders nothing: it only says why a line is not part of a table.
  - a header over a `|---|` row of another number of cells (43);
  - a `|` line kept apart from the table above it by a blank line (45);
  - a `Table:` line kept apart from the table below it by a blank line (50).

## Conformance, before and after
- **Before (finish-app 5a57963).** The harness ran the 120 M1 cases through the real pane, at 120/120 according to the task. M2 (21 to 29) and M3 (49 to 52) were listed as later. I could not re-run it here.
- **After.** The harness now has 133 cases in scope: M1 120, M2 9 (21 to 29), M3 4 (49 to 52). STILL_TO_BUILD is empty. The summary prints each milestone's count apart, and `theTestsAreTheOnesOfTheSpec` now also checks that every M2 and M3 case is in scope.
  - Tests 43 and 45, already M1 cases, now also check their editor hint, as the harness comment had deferred to M3. Tests 41, 42, 44 and 46 to 48 show their tables by cells.
  - Test 132's box now sits in a `:::bar` frame, and the box finder looks inside sections and frames.
  - Test 173 adds the `:::` patterns of 4.5.
  - The reference-note test shows the two named tables, the sorties footer in place, and the closed section.
- **Run:** 120/120, 9/9 and 4/4. The harness prints test 29 (3000 lines `:::a`) at 2 ms and the 5000-line note at 9 ms; test 173's `:::` patterns take 3.3 to 3.9 times as long for 4 times the lines.

desktopTest had 731 `@Test` functions on finish-app (counted in the source) and has 796 now: 65 added, none removed. All 796 ran: 795 passed and 1 was skipped. Two RenderedPaneTest cases that pinned "a table shows as typed until M3" were rewritten. One M1 parser test lost two lines that pinned `:::` as a paragraph; they moved into the new container tests.

## Spec gaps, and how I resolved them
1. **A `:::name` line that does not parse** (`:::details[Titre`, `:::details[A] suite`). By the strict grammar it matches no `copen` and would be a paragraph. Following C30, I made it the red card of a `::name` line with the same reasons, and it opens nothing.
2. **The closer of a too-deep opener.** The spec makes the opener a card and is silent on its closer. The card opens nothing, so its closer closes the innermost container by the colon rule, or is a stray card. That keeps the stack at 8 and the pass linear.
3. **Card wording.** « :::details jamais fermé » uses the opener's colons and name as typed, and « ::: sans ouverture » the closer's colons.
4. **Hint wording.** The spec gives no words for:
   - test 43: « 2 cellules dans l'en-tête, 3 dessous : ce n'est pas un tableau »;
   - test 50: « ligne Table: séparée du tableau par une ligne vide »;
   - the unnamed-table warning: « € ne donne pas de nom au tableau »;
   - the placement hints of M2.

   Test 45 uses the spec's words. English strings mirror them.
5. **"Device state."** No device key-value store exists, and the spec rules out a Room schema change, so the state lives in memory. It survives re-parses, edits and switching notes for as long as the app runs, not a restart. It is keyed by rank, so adding a section above another moves its state to the new one.
6. **`{open}`** is read as a flag in any case. `open=true` is not read.
7. **Captions and headers drop a trailing valid `{settings}` from the text they show**, as graph titles already did; `{2026}` stays. The helper `withoutNoteeSettings` is now shared with `noteeGraphTitleOf`, with unchanged behaviour.
8. **`Table:` with nothing after it, or `Table:courses` with no space,** is text: the grammar requires `ws+` and text.
9. **Formula cells show verbatim**, not read for inline marks, so `=a*b*c` never turns italic before M4.
10. **Column-name warnings** (tests 139 and 140) stay in M4 with the rest of 134 to 158. The names are computed, because the footer rule needs them, but not shown.

## Checks run here
- **A scratch JVM build of the pure `notee` package and its tests** (in this session's scratchpad, not committed). It compiles the package from Maven Central alone.
  - NoteeBlockParserTest, NoteeInlineTest, NoteeCalloutTest, NoteeGraphFenceTest and the new NoteeTableTest: 254 tests, all green.
  - The 213 that existed before were green too.
  - This covers conformance 21 to 29 and 41 to 52 at the parser level.
- **Tests first.** Every new parser test was written and seen failing (12 for containers, 22 for tables) before the code.
- **Stack tests on a 256 KB thread:**
  - 3000 `:::a` lines;
  - 3000 nested containers, three ways;
  - a 5000-column captioned table with a footer.
- **Linear-time tests:**
  - six container patterns: 4× the lines take 3.7 to 4.1× the time;
  - a 4× wider table: 3.8×;
  - the 5000-line note: 4.2 ms.
- **Mutations (parser layer).** Each mutation was applied alone and the suite re-run.
  - **M2:** 14 mutations. 13 were caught; the fourteenth (order of the fence and container checks) is equivalent, since no line is both. Its real counterpart, a `:::` line ending a fence body, was caught.
  - **M3:** 34 mutations. 30 were caught on the first run.
  - Three exposed missing tests, which I then added, and they are now caught:
    - the `|---|` row cut again for each column. I wrote that quadratic myself, and no test failed on it, so I fixed it and added a "4× wider table" timing guard, which catches it put back;
    - a caption hint without its blank-line check;
    - a reference without a point between table and column.
  - One is equivalent: a header and a `|---|` row of the same count can never sit inside a paragraph.
- **Kotlin compiler on the changed UI and test files**, with only the stdlib and the `notee` sources: no syntax errors. Every other diagnostic was an unresolved Compose, coroutines or resource reference, many on lines that predate this work.

- **Mutations (UI layer).** 49 mutations of CompositionViewModel, EditorViewModel, CompositionScreen, EditorScreen, NoteeDetails, NoteeFrame and NoteeTable, each applied alone against RenderedPaneTest, CompositionItemsDrawTest, EditorHintTest and ConformanceTest.
  - First run: 37 caught, 11 survived, and 1 did not compile as written.
  - The survivors needed a sharper fixture or one more assertion, which this version adds:
    - `{open=true}` read as open;
    - every section sharing one state;
    - a blank title kept;
    - a formula cell read for its marks (`*` inside a word is never emphasis, so the fixture now uses a string with `\"`);
    - a footer row moved to the end;
    - no sideways scroll;
    - the header not lined up as its column;
    - the unnamed-table warning not drawn;
    - a column as wide as its header only;
    - the editor hint strip not drawn (EditorHintTest now draws EditorScreen).
  - Re-run: all of them caught but one, U22: the editor showing the hints of an older text for a moment. It is a race between two flows, and a timing test for it would be flaky, so it stays unpinned.

## What I could not check
- **The look** of sections, frames and tables: the draw tests check text, bounds, alignment and scrolling, not colours or spacing against a design.
- **iOS targets cannot build on Linux**, and Android was not built either. Kotlin/Native's behaviour, a stack overflow it cannot catch, rests on the parser being iterative and capped, which the 256 KB tests pin on the JVM.
- **The editor hints double the parse work per edit,** since the pane and the editor each parse once. It is off the main thread and about 4 ms for 5000 lines on a desktop JVM. A phone was not timed. Sharing one parse between them is a possible later step.
