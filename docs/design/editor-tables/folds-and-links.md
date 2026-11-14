# The editor's folds: a click shows one again; the notes offered while a link is typed

Two additions to the raw editor, decided with the owner on 14 November. The folds themselves (the
uuid of a `::note` line, the stored name of a file) are described in `docs/BACKLOG.md`, « The editor
folds the identifiers ».

## 1. A click on a folded identifier shows it again (his answer « 1-a »)

**What a click does.** A click, or a tap on a phone, on the folded part of a line shows that one
identifier as the note holds it; every other one stays folded.

- What a click covers:
  - for a link, `{suivi}`: the `{`, the name (the note's own text) and the `}`;
  - for a file, `(concert.mp4)`: the `(`, the name and the `)`.
- The caret lands at the same column, so nothing jumps under the pointer:
  - the name's first character stands on the identifier's first;
  - a link's `}` stands where its `=` is;
  - past the end of a short identifier, the caret goes to its end.
- A double click selects the identifier whole: the uuid, or `<uuid>.mp4`. It can then be copied, and
  a letter typed over it takes it whole.
- Moving the caret onto it or past it shows nothing: the arrows, Home and End, ⌘← and ⌘→, ↑ and ↓,
  a click beside it on its line or past the line's end, a ⇧ click, a right click, typing next to it.
  Only the click shows it.

**When it folds again.** As soon as the selection leaves it:

- a click elsewhere, an arrow out of it, ⌘→;
- Esc (taken only while an identifier is shown, its key-up with it, so nothing else sees half the key);
- another note, the editor losing the focus;
- a selection put elsewhere by the app (Rechercher, the pane, Annuler, Drive), read on the session's
  value.

If what is there is still an identifier the app writes, it folds again. If not (a character typed
into it or taken out), it stays as typed, shown raw, like any broken line today.

**What the guard does while it is shown.** The guard stands aside for that one identifier only.

- Inside it, an edit is as typed: the caret walks in it, a selection copies it, ⌫ and ⌦ take one
  character.
- Its place follows the edits: it moves with an edit before it, grows or shrinks with one inside it,
  and goes with an edit across one of its ends.
- Every other identifier is kept whole as before. The property test runs at every caret of 250
  generated notes, with one identifier shown again and the rest folded: no other uuid is cut, no
  selection ends inside a fold, and an edit away from the kept folds is as typed
  (`NoteeEditorFoldsTest`).
- Réglages « Afficher les identifiants » still shows them all, and a click then does nothing new.

**The look.**

- Over a fold, the pointer is a hand. After half a second at rest, the app's tooltip says
  « Cliquer pour voir l'identifiant » (« Click to show the identifier »).
- A phone has neither the hand nor the tooltip. A long press keeps the system's selection, and a
  drag selects as before.
- The line that grows does not scroll the editor or move the lines above it. If the line then
  wraps, the lines under it go down by that much.
- In a table, the cell takes the identifier's width, and the table stays lined up: the other rows'
  pads grow with it, the same way a longer cell's would. In a table cut to the editor's width, the
  caret's column comes into view.

**The pictures.** All are at desktop and phone width, light and dark.

| Picture | Shows |
|---|---|
| `fold-click-hover-desktop-*` | The tooltip under `(concert.mp4)`. The hand is the system's cursor and does not show in a picture. |
| `fold-click-folded-phone-*` | The line folded, before the tap. |
| `fold-click-shown-*` | The identifier shown, the caret in it. |
| `fold-click-again-*` | Folded again, after Esc or a tap on another line. |

## 2. The notes offered while a link is typed by hand

His question: « pendant la création d'un raccourci on est aidé par l'aide contextuelle qui cherche
un lien avec ce qu'on tape ? »

**When they show.** The caret is in the label of a `::note[` being typed at the start of a line, with
no `]` typed yet. The rest of the line must be empty, or the `]{}` that the choice « note » of `::`
writes. In the label of a link already whole, a choice would write over it, so nothing shows there.

Nothing shows:

- in the middle of a paragraph (a `::note` is a line of its own, 4.18);
- in fenced code;
- in a note of a newer Notee;
- once `]` is typed.

**What shows.** The editor's own suggestions list: the menu, its keys and its look. On a phone with
its keyboard open, its chips sit above the keyboard.

- The notes are those whose title holds what is typed, matched as the explorer and « Lier une note »
  match: case and accents ignored, so « ete » finds « Été ». The picker now ignores accents too.
- They come in the explorer's order: the containers first.
- Left out: the open note, the Corbeille, and a locked encrypted container, whose notes are never
  listed.
- The notes of an open container are listed.
- Each title has its folder or container as a faint second text (« Coffre », « Projets »,
  « Maison / Factures »), capped in width with an ellipsis.
- At most 8 lines, the first lit.
- When no title matches, one quiet line says « Aucune autre note ne correspond ».

**The keys.** ↑ and ↓ move. Enter, Tab or a click takes a note. Esc closes the list and leaves the
text as typed; it stays closed until the caret leaves the label. Typing goes on filtering. When
nothing matches, Enter is a new line and the arrows move the caret.

**What taking a note writes.** The whole line being typed is replaced by the line « Lier une note »
would write:

```
::note[<title>]{<name>=<uuid>}
```

- The name is made as the picker makes it, unique in the note.
- The line gets its blank lines around it (principle 8).
- The caret goes after the blank line that follows.
- It is one Annuler step.
- The fold then shows `{name}`.

**`[[` is not a way in.** In Notee 1 a link's label counts its brackets, so `[[1]](https://…)` at the
start of a line is a valid link, and `[[` can also start plain text. With the first note lit, Enter
would turn that text into a `::note` line. It is dropped, as the brief asked if it collided.

**What it costs.**

- Nothing is computed unless the caret is in such a label: the caret's line is read as for the
  other suggestions.
- The notes are read off the main thread from the explorer's tree. They are read again whenever the
  notes change, so a container that locks takes its notes out of the list at once.
- They are dropped as soon as the caret leaves the label (`noteLinkSuggestionsProbe` proves it in
  the tests).

**The pictures.** All are at desktop and phone width, light and dark.

| Picture | Shows |
|---|---|
| `link-suggest-proj-*` | After `::note[Proj`: two « Projet Atlas » told apart by their folders, and the open container's note. On a phone, the chips above the keyboard. |
| `link-suggest-empty-*` | Nothing matches. |
| `android-link-suggest.png` | The emulator after `::note[` and « syn » on Gboard: the chip above the keyboard. |
| `android-link-taken.png` | The emulator after the chip was tapped: the line written and folded. |
| `android-fold-click-shown.png` | The emulator after a tap on `{syntaxe}`: its uuid, the caret on the letter tapped. |
