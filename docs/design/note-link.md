# `::note`: reading values from another note (M9)

**Status: built on 11 Nov 2026, with the recommended answers.** The spec's section 4.18 and its cases 191 to 208 are now the reference; what follows is the design as written on 10 Nov 2026 against main at 68f5a6d.

The spec names this feature only: section 7 has `::note[Budget annuel]{annuel=<uuid>}` with `$annuel.epargne`, and the reference note (section 10) has one, with the chip « ↗ Budget annuel ». Today such a line is an unknown line, shown grey and as typed (`note` is not in `NOTEE_LINE_DIRECTIVES`), and `$annuel.epargne` is the chip #NOM? « annuel ? ». What follows is written to go into the spec as section 4.18, in its own style.

## 4.18 Linked notes: `::note[label]{name=<uuid>}`

```
notelink = "::note" [ label ] ws* "{" ws* name ws* "=" ws* uuid { ws+ attr } ws* "}" ws*
uuid     = 8 hex "-" 4 hex "-" 4 hex "-" 4 hex "-" 12 hex     (* any case; compared lowercase *)
```

**The line.**
- `note` is a line directive (4.8). The first `name=value` attribute is the link, as for `::var` (4.10): `annuel` is the name and the value is the other note's uuid (`NoteEntity.uuid`). Other attributes are settings. v1 defines none, so they are kept and ignored, with a warning dot.
- The name joins the note's one namespace (4.9). A field, a table or an api with the same name gives the error chip « défini deux fois » on the second definition.
- No levels in v1. `note-…` levels are reserved for later.
- **Cards**, each on its own line, the next line read as usual:
  - no `name=` attribute: « lien vers une note attendu : {nom=…} »;
  - a value that is not a uuid: « identifiant de note illisible : <value> »;
  - the note's own uuid: « une note ne se lie pas à elle-même ».

**What the pane shows.**
- A chip « ↗ <title> », with the other note's **current** title. A tap opens that note, in the editor and the pane, as a click in the explorer does.
- The label is what the chip shows when the note cannot be found. The label is never rewritten when the other note is renamed (principle 5), so the raw text may say an old name. The editor greys the uuid and keeps the label legible.
- **When the other note cannot be found** (deleted for good, or not yet synced to this device): a greyed chip « ↗ Budget annuel · absente de cet appareil », with the label. Every `$annuel.x` then gives #NOM? « annuel absente ».
- **When it is in the Corbeille** (`deletedAt` set): the chip « ↗ Budget annuel · dans la corbeille ». Its values are still read, since the note is still on the device and one tap restores it (question 2). Once the Corbeille is emptied, it is absent.

**What `$annuel.<path>` reads.** The other note is computed on its own, as if it were open, and `annuel` stands for its names:
- **Fields**, of every mode: `$annuel.epargne`. A `-hide` field is read too, which is how a note shares a value without showing it. A computed field gives what it computes.
- **Tables and their columns**, as in the other note: `$annuel.depenses.total` is a column list, `${sum(annuel.depenses.total)}` its sum, and `annuel.depenses.total[0]` its first item.
- **Not its apis.** `$annuel.meteo` gives #NOM? « les api d'une autre note ne se lisent pas ». Nothing fetches on behalf of another note, and keys stay bound to the note that asks (question 3).
- **Not its own links** (depth 1, question 1). A value of the other note that reads a third note gives #NOM? « annuel lit une autre note : non suivi ». A cycle (A links B, B links A) is therefore impossible by construction. #CYCLE never comes from links.
- `$annuel` alone gives #TYPE « annuel est une note : écrire $annuel.nom ».
- A name the other note does not define gives #NOM? « annuel.epargn ? ».
- Links work wherever a value is read: `$…` and `${…}` in text, `=` cells, field formulas, and graph `x:` and `y:` lines (`y: annuel.depenses.total`).
- Nothing read from the other note is ever written into this one (4.17.4).

**Writing the link.**
- The toolbar gets a button « Lier une note » (↗). It opens a picker of the notes on this device: a search field over titles, and the explorer's folders. It leaves out the open note and the Corbeille.
- Choosing a note writes, at the cursor, with a blank line around it (principle 8): `::note[<title>]{<name>=<uuid>}`.
  - `<name>` is slug(title) (4.1). When the note already defines that name, it gets `_2`, `_3`, and so on: « Budget annuel » gives `budget_annuel`.
  - In the title, `]` is written as `\]` and a line break as a space.
- Nothing else writes a uuid. Typing one by hand works, but is never needed.

**When it recomputes.**
- The pane of the open note watches the rows of the notes it links to, by uuid. When one changes (an edit in another window, a Drive sync, a rename, the Corbeille), the open note's values are computed again.
- Each linked note's values are cached by `(uuid, updatedInstant)`, so a keystroke in the open note does not parse the linked notes again.
- Only the open note's links are watched. A note that is not open computes nothing.

**Cost limits.**
- At most 16 `::note` lines are followed per note. Past 16, each further line is a card « 16 notes liées au plus ».
- A linked note is parsed and computed once per change, linearly (4.5), with its own caps. Depth 1 keeps the total bounded: one note costs at most 17 parses.
- No network: a linked note's apis are not fetched.

**How it degrades.**
- **In an older Noteelus** (any build before M9): a grey line as typed, and `$annuel.epargne` as #NOM?. Nothing is lost, and writes into the note keep the line byte for byte (4.17.2).
- **In another Markdown viewer:** the line reads as typed, and its label says what it links to.
- **Import:** imported notes get new uuids (NoteEditorSession.insertNote), so a link to a note that was exported and imported again must be picked again. Drive sync keeps uuids, so links survive it.

**Registry entry** (section 7): name `note`; placement line; attributes: the link (a name and a uuid), with no settings in v1; renders as the chip above; the editor colours the uuid grey; degrades to a grey line; introduced in Notee 1, M9, additively, with no `::notee{v=2}`.

## Conformance cases to add (after 190)

191. `::note[Budget annuel]{annuel=7c9e6679-7425-40de-944b-e07fc1f90ae7}`, with that note on the device and titled « Budget 2027 » -> the chip « ↗ Budget 2027 »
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
203. a field `b` and `::note[B]{b=…}` in one note -> the chip « défini deux fois » on the second one
204. 17 `::note` lines -> 16 chips, then the card « 16 notes liées au plus »
205. B's field changes from 1200 to 1300 while A is open -> A shows « 1300 € » without being edited
206. the picker on « Budget annuel » in a note that already has `budget_annuel` -> writes `::note[Budget annuel]{budget_annuel_2=<uuid>}`, with a blank line before and after it
207. a box ticked in a note holding `::note[…]{…}` -> every byte but the box's is identical (as test 132)
208. `x: [1, 2]` and `y: [b.epargne, b.part]` in a graph-line -> two points, 1200 and 100

## Estimate

| part | hours | who |
|---|---|---|
| The directive: `note` in the registry, the link read, cards, namespace | 1.5 | Opus |
| Values: the evaluator reads `name.path` through a provider of linked notes' values; depth 1; chips | 3 | Opus |
| A `NoteDao` query and flow by uuid, with `deletedAt` (none exists today); the cache; recompute on change | 2 | Opus |
| The chip, its three states, and a tap that opens the note | 1.5 | Gemini |
| The toolbar picker (UI), and its write through the toolbar insert | 2.5 | Gemini for the picker, Opus for the write |
| Conformance tests 191 to 208, strings in English and French | 2 | Sonnet |

The total is about 12.5 h, plus one device check.

## Questions for the owner

1. **Depth 1, or follow chains?** A note reads another note's values, but not values that note reads from a third one. Recommendation: depth 1 for now. It is simple, it never loops, and its cost is bounded. Following chains later only turns chips into values, so it can be added without breaking a note.
2. **A note in the Corbeille: still read, or absent?** Recommendation: still read, with « dans la corbeille » on the chip. Deleting a note should not quietly turn numbers elsewhere into errors until the Corbeille is emptied.
3. **The other note's apis: never read, or read its last answer on this device?** Recommendation: never read in v1. An answer may be missing or old, and a key would be used on behalf of a note you are not looking at.
4. **When the other note is renamed, should the label in the raw text follow?** Recommendation: no. The pane always shows the current title, and the app writes nothing nobody typed (principle 5). The raw label can go stale, as spec weakness 12 already says.
