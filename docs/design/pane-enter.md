# Enter in the rendered pane: continue, leave, then lines

The owner, 14 November, in « La valise » (editor at the left, pane at the right), on the call-out that ends the note:

> « c'est mieux mais je l'ai eu sur une autre note, ici si j'appuie sur Entrée ça devrait continuer la note mais si j'appuie encore sur Entrée ça devrait en sortir puis encore sur Entrée sauter des lignes »

In his window the source had thirteen empty lines under the call-out, and the pane showed nothing under the box. His Enters had written blank lines the pane does not show, so to him Enter did nothing.

## What Enter did before this fix (main at 4df083f5, measured through the window's keys)

« End », « middle » and « on its empty new line » are where the caret was when he pressed Enter. The second and third Enter are counted from the end of the text.

| Text | Enter at the end | in the middle | on its empty new line (2nd Enter) | 3rd Enter and more |
|---|---|---|---|---|
| Paragraph | one line end: `a⏎`, the caret on the new line | one line end at the caret | one more: the field holds `a⏎⏎`, which becomes two paragraphs once a letter is typed | one more line each time, the caret going down inside the field |
| Paragraph, last block of the note | the same, but the lines stay in the source, unseen, if the caret leaves without a letter | the same | the same | the same |
| Title | a paragraph under it (`# T⏎⏎⏎`), with the caret | the same: the title never splits | one empty line more, the caret going down | the same |
| Bullet, numbered and checkbox item | a new item under it: `- `, the next number `3. `, an unchecked box `- [ ] ` | a new empty item under it: an item never splits | the empty item becomes a paragraph under the list, or between two lists when it was in the middle | one empty line more, the caret going down |
| Nested item (`  - b`) | a new item at the same level | the same | **the whole list ended there**: the demo's `    - test` cut « Un maillot » off into a second list | the same |
| Quote, call-out (note, tip, warning…) | a new `> ` line, the caret in the box | the line split inside the box | the `> ` line goes, a paragraph under the box has the caret | one empty line more, the caret going down |
| Any of these as the **last block of the note** (his case) | as above | as above | as above | **a blank line written, the caret did not move**, the letter after it held for a line never drawn (typed a second later on the line under the box) |
| Call-out at the bottom of the pane, beside the editor (his window) | as above | as above | **the paragraph under the box was out of view, never drawn, and never took the caret**: it stayed in the box | as above |
| Text inside a section (`:::details`) | as a paragraph | as a paragraph | the paragraph or list stays in the section | empty lines inside the section, before its `:::` |
| Table cell | the cell below; on the last row, nothing (already in the backlog) | | | |
| Code block | one line end, kept as typed (4.2) | one line end | one more | one more |
| Empty note | the paragraph a tap opens writes its first line end | | | |

Backspace before this fix: on an empty line it takes the line out, and the caret goes to the end of the text above. Under a call-out it went **past the box**, to the text above it (the call-out gave no text to go back to). At the start of an empty item it takes the item out, and the caret goes to the item above. At the start of an item with text it does nothing.

**The source editor**, at the same places, writes one line end at the caret and nothing else. It continues no list and no quote. It is the reference where the pane has no rule: a code block, a paragraph's middle.

**What the syntax says about empty lines (4.2, « ligne pour ligne »).**
- Between two blocks, the first empty line is the usual gap, and each further one shows one empty line.
- At the very start of the note, each one shows.
- **At the very end of the note, none shows**: « empty lines push nothing ».
- Inside a paragraph, an empty line ends it.
- Inside a quote or a call-out, an empty line ends the card. A `>` alone is an empty line of the card.
- Code keeps its empty lines. A section's body follows the rule between blocks.

There is no written form for a shown empty line at the end of a note. A lone `\` is a plain backslash (« a backslash before anything else is a plain backslash »), so it would show a `\`.

Yesterday's fix writes a `\` in one case only. A line end typed in a paragraph or a quote could start a line that would read as a block mark. The mark then gets a `\`, so that the line stays text: `a ⏎\- b`, `a ⏎1\. b` (`escapesLines` in `NoteeShownEdit.kt`).

So, under 4.2, his thirteen lines should never have stayed: they could not show. The pane and the source now agree: they show while he types them, and once he leaves them they are not in the source.

## The rules built: the same three steps for every kind

1. **Continue.** Enter in a text continues its kind:
   - a new `> ` line in a quote or a call-out;
   - a new item under an item: same level, next number, unchecked box;
   - a line end in a paragraph;
   - a paragraph under a title.

   This is as before.
2. **Leave on the second Enter.** Enter on the empty new line leaves by one level:
   - **An empty item of a nested list goes up one level, as Shift+Tab** (new). It keeps its own mark, and the caret stays on it.
   - An empty item of the first level becomes a paragraph under the list.
   - The empty last line of a quote or a call-out goes, and the caret is in a paragraph under the box.
   - A paragraph's empty last line becomes the next paragraph.

   Nothing empty is left behind: no `> ` alone, no `- ` alone. Inside a section, the paragraph stays in the section. Enter there goes on adding lines inside the section, above its `:::`. To leave the section, use ↓ or a click under it.

   An empty line in the middle of a box, with text under it in the box, is a line of the box: Enter there adds one more. Leaving there would cut the box in two, and the lower half of a call-out would lose its title and its colour. An empty item in the middle of a list still splits the list, as before.
3. **Then lines.** Enter on an empty line writes one more under it, and the caret goes down onto it, each time, visibly. Between blocks this is as before.
   - **New, under the last block of the note:** the lines these keys write show down to the caret's while the caret is on them, the first being the usual gap. A letter typed there lands on the caret's line. The lines above it are then between two blocks, and show in the same place.
   - **If the caret leaves without a letter**, the note ends again with the blank lines it had before these keys. The editor's own lines stay (his thirteen, typed in the editor, are kept). The steps of Annuler that only wrote those lines go, so that Annuler never lands on a step that shows nothing. Annuler then gives back the box's empty line, then the note as it was.
   - The same holds for a paragraph that ends the note. Its line ends show in its field while it has the caret, and go if it is left without a letter.
4. **A key is never dropped.** A text a key sends the caret to while it is out of view is scrolled in, so that it is drawn and takes the caret. The paragraph under a box at the bottom of the pane comes in at the bottom, as in an editor. A letter typed right after the key still lands there (yesterday's rule).
5. **One step of Annuler per Enter.** Every Enter that has a rule is one step: a new item, leaving, going up a level, a line. A line end typed in a paragraph or a quote joins the burst of keys typed at that caret, as a letter does (yesterday's rule: a burst is one step).
6. **Backspace is the way back.**
   - On the paragraph under a box, the caret goes back to the end of the box's last line (new: it used to skip the box). The blank line left there goes once the caret has left the end.
   - At the start of an empty item, the item goes and the caret goes to the end of the item above (as before).
   - At the start of an item with text, nothing happens (as before; not in these rules).
7. **Phones.** The soft keyboard's Enter does the same whether it comes as a key (`Key.Enter`, the rule of the kind) or as a line end committed as text (Gboard's way: the field's change is read as Enter, the same rule). Both paths are tested: the window's key, a line end committed at the caret as an input method does, and on the emulator with its keyboard.

## Empty lines under the last block: built A, picture B for the owner

This is a choice of behaviour, so here are both, drawn.

- **A, built.** The lines show only while the caret is on them. Leaving takes them out of the source. The note ends as it did, and nothing invisible stays in it. Syntax 4.2 is unchanged.
- **B, not built.** The lines under the last block stay and always show, each one after the first as one empty line, as between two blocks. This changes 4.2 (« at the very end of the note, empty lines push nothing »), and his thirteen lines would have shown as twelve empty lines under the box.

Pictures in `docs/design/pane-enter/`. Each one is the window with the editor at the left and the pane at the right, light and dark:
- `*-1-box-new-line`: Enter at the end of the call-out, a new line in the box.
- `*-2-paragraph-under`: Enter again, a paragraph under the box.
- `*-3-three-lines-down`: three more Enters, the caret three lines down.
- `*-4a-left-built`: A, once the caret has left them without a letter.
- `*-4b-left-kept`: B, the lines kept and shown. It is drawn from the typing state, with the caret hidden.

## Seen, and left

- **Leaving the lines.** The lines go as soon as the pane's text loses the caret. That includes the window losing it (another app) and, on a phone, maybe the keyboard put away if that takes the focus. He may see them go without having meant to leave. This is behaviour, not a fault.
- **A jump after leaving a box.** For one frame after leaving a box, the paragraph under it is drawn a line too low, and moves up when the box loses its empty line. It is the same on main. The tests measure the caret once the blocks have settled.
- **A letter out twice, once.** Once in about 440 generated runs, early in the work, a letter typed while the caret was still on its way to the new line came out twice (`QQ`). It has not been seen again in 400 further runs, and its cause was not found.
- **Not in these rules, as before.** Enter in a table's last row does nothing. Backspace at the start of an item with text does nothing.

## Proof

- `PaneEnterRulesTest`, through the window's keys:
  - his sequence on « La valise » ending on its call-out, beside the editor and in the pane alone, and with the line end committed as text;
  - the source after each key, where Z lands, and the caret going down at each Enter, measured from the block it started in;
  - what is left once the caret leaves, and the steps of Annuler;
  - his thirteen lines from the editor, kept;
  - Backspace under the box;
  - the three-key sequence for a quote, a call-out, a bullet item, a nested item (two Enters lift it once, three leave the list), an item two levels down, a numbered item, a checkbox item, an item in a section, a title and a paragraph that end the note;
  - a property test: generated notes, 1 to 4 Enters in any text, then a letter. The caret moves at every Enter, once the blocks around it are laid out again. The letter is never lost and lands where the caret is. No empty mark is left (`>`, `-`, `1.`, `- [ ]` alone). Annuler as many times gives the original bytes back.
- `PaneEnterRulesTest.enterAtEveryCaretOfLaValise`: Enter at the 627 carets of his note ending on its call-out, beside the editor, then Z. This is yesterday's every-caret test (`PaneEnterTest`, « Idées en vrac », unchanged and green) on titles, checkbox items and the nested one, the value's paragraph, the quote and the call-out.
- `NoteeEndTypingTest`: the pure parts, namely the end's blank lines, the trim, the lines shown, and the steps of Annuler tidied.
- Red on main: 14 of the 21 tests of `PaneEnterRulesTest`, the property test among them (5 of its 40 notes). Each of ten rules taken out turns its tests red:
  - the lines under the last block shown;
  - the lines taken out on leaving;
  - the steps of Annuler tidied;
  - the nested item going up;
  - Backspace into the call-out;
  - the text out of view brought in;
  - leaving a block at the end;
  - a paragraph's own line ends at the end;
  - the caret leaving seen;
  - Enter on an empty line at the end.
- `AppWorkMeasureTest` alone: the same counts as on main, but the wheel's composables.
- The emulator (`Small_Phone_API_35`, Gboard), on « La valise » cut after its call-out as in his window. Gboard's Enter at the end of the box gives a line in the box. Again, a paragraph under the box. Three more, the caret three lines down, the pane scrolling with it. A letter lands there, and the source holds it on that very line. Screenshots `docs/design/pane-enter/emulator-*.png`.
