# Menus

Every menu of the app goes through `NoteeMenu` / `NoteeDropdownMenu` and draws its lines with
`NoteeMenuItem` (`ui/components/items/menu/NoteeMenu.kt`): the pane's menus, the explorer's, the
toolbar's « ⋮ » and drop-downs, the desktop's text menus, the search bar's options, a field's
choices, the editor's suggestions. A new menu is a list of `NoteeMenuEntry` given to `NoteeMenu`;
it never calls Material's `DropdownMenu` or `DropdownMenuItem` itself.

Pictures: `before/` (Material's look, 2026-11-11) and `after/`, drawn by `NoteeMenuPicturesTest`
(`./gradlew :composeApp:desktopTest --tests '*NoteeMenuPicturesTest'`, written to
`composeApp/build/menu-pictures`).

## The rules

| What | Desktop (pointer) | Phone (finger) | Why |
|---|---|---|---|
| Container | `Notee.colors.menuBg`, corners 10 dp, hairline 0.5 dp `menuBorder`, shadow 8 dp | same | Réglages' cards: 10 dp and a 0.5 dp hairline. Light: white on the card; dark: the palette's raised tone, so the menu never melts into the pane |
| Width | 180 dp to 300 dp, as wide as its longest entry | 180 dp to 320 dp | Longer words end in « … », one line per entry |
| Inset | 4 dp on every side, between the container's edge and a lit entry | same | The lit band never touches the edge |
| Entry | 32 dp high, 10 dp inside the band before the icon and after the last word | 48 dp | A finger needs 48 dp |
| Icon | 16 dp, `textMuted` at rest, `accent` while lit, 10 dp before the label; an icon's own tint (the toolbar's colours) is kept | 20 dp | A column of accent icons was loud; the accent now follows the pointer |
| No icon | When one entry of a menu has an icon, the others keep its room | same | The words start at the same place |
| Label | Inter 13 sp Normal, `text` | 15 sp | Réglages' rows |
| Shortcut | Inter 12 sp, `textMuted`, at the right, 24 dp after the label (⌘C on the Mac, Ctrl+C elsewhere) | 13 sp | Only where the app has the keys |
| Sub-menu | A 16 dp chevron in `textMuted` at the right; opens at the entry's right edge, its first entry level with it; opens on a click, on → or when the pointer rests 180 ms; ← or Esc closes it | same | The entry stays lit while its sub-menu is open |
| Lit (hover, focus, open sub-menu, Enter's choice) | A band of `menuLit` (text at 6 % in light, white at 7 % in dark), corners 6 dp (10 − 4, so they follow the container's) | same | Keyboard focus lights it exactly as the pointer does |
| Pressed | `menuLit` at 1.7 × its alpha | same | |
| Destructive | Label and icon in `error`, lit in `error` at 10 % (16 % pressed); always the last group | same | Supprimer is red and last in every menu |
| Disabled | Label and icon in `text` at 38 %, never lit | same | |
| Choice that stays (search options) | ✓ in `accent` in the icon's place, the menu stays open | same | |
| Colour dots | 22 dp with their ring, 2 dp apart; with a label on the entry's line, without it a line of their own starting where the words do | 26 dp | Réglages' accents |
| Row of buttons (`NoteeMenuEntry.Buttons`) | On an entry's line, buttons of 28 dp, 2 dp apart, the first icon where the entries' icons are; each lit as an entry is (its band, its icon in `accent`), its name and keys in a tooltip after 500 ms | 44 dp each, wrapping | The toolbar's marks at the top of a selection's menu: eight words would make the menu too tall for a 600 dp window. Chosen by the owner on 13 November (« la rangée d'icônes -> c bien »), over the same marks as eight entries of their own |
| Divider | 0.5 dp `menuBorder`, inset 14 dp at both ends, 4 dp above and below | same | Between groups only, never first or last |
| Window | Never closer than 24 dp to the window's top or bottom: a longer menu scrolls | same | |
| Animation | Material's: a fade and scale from the anchor, 120 ms in, 75 ms out | same | Short; nothing was added |

Colours by role (`NoteeColors`): `menuBg`, `menuBorder`, `menuLit`, then `text`, `textMuted`,
`accent`, `error` as above. The measures live in `NoteeMenuLook` and `NoteeMenuSizes`; the phone's
come from `LocalNoteeMenuSizes`.

## Order of the entries

Groups by what they act on, the most used first, one divider between two groups:

- A block of the pane: what its kind does (Niveau, Type, Réglages du champ…) | Monter, Descendre |
  Insérer | Modifier dans l'éditeur | Supprimer. Insérer opens the list of the « + » below, written
  under the block. A picture: Aligner, Pivoter, Rogner, Réinitialiser | Modifier la
  légende | its block's entries | Supprimer.
- A table's row: Insérer au-dessus, Insérer au-dessous, Dupliquer | Monter, Descendre | Couleur |
  Supprimer la ligne. Its column: Insérer à gauche, à droite | Déplacer à gauche, à droite |
  Aligner, Couleur | Supprimer la colonne.
- The explorer: Renommer, Couleur | Nouveau dossier, Nouvelle note | Copier, Couper, Coller |
  Supprimer; opened by a finger, Sélectionner before Supprimer. A note's row: Renommer, Dupliquer |
  Copier, Couper, Coller | Supprimer; Dupliquer has the two sheets of Copier with a plus on the
  one in front, so that the two are told apart at a glance. Several rows selected: Ajouter aux
  favoris or Retirer des favoris (all notes only) | Copier, Couper | Supprimer 5 notes.
- The « + » of the pane and « Insérer » of a block's menu, one list: Texte, Titre ▸, Liste ▸ |
  Citation, Code | Tableau, Graphique, Champ | Image, Fichier joint, Lier une note | Section réduite,
  Séparateur. Titre opens on its three sizes, in their words alone as a title's own Niveau; Liste on
  À puces, Numérotée and Case à cocher, with their icons. Thirteen entries, so that the list shows
  whole in a window 600 dp high; every block the toolbar writes is in it, in the toolbar's words.
  Pictures: `../history-and-insert/insert-*.png`.
- Where the pane shows no block, a right click or a long press opens that list alone, the + of the
  gap: in a gap, written there (inside a section for a gap of the section); under the last block,
  written after it, Texte opening the line a click there opens; on a note with no block, written as
  its first. A faint accent line shows where. Picture: `insert-3-gap-*.png`.
- A table's cell keeps the table's menu (its row, its column, a selection's entries) with the
  table's « Insérer » after them, before what destroys: written under the table.
- A text being typed in, with text selected: the toolbar's marks as a row of buttons (Gras,
  Italique, Souligné, Barré, Surligner, Code, Lien, Effacer) and « Couleur Texte » with its three
  dots | Couper, Copier, Coller | the block's own entries. With a caret: Lien, Formule, Valeur d'un
  champ ▸ (the note's fields), Code (the word at the caret), Lier une note | Coller | the block's own.
  None of the marks in code. This menu leaves the text its caret, its selection and the keys, as
  the toolbar's buttons do; Esc or any key closes it. Pictures: `insert-4-selection-*.png`, `insert-5-caret-*.png`.

Whatever destroys comes last, alone. Entries are never renamed to fit a group.

`NoteeMenuLookTest` checks the entry's height, the container's corners, the inset band and the
focus lighting in both themes.

## Tooltips and icon buttons

The small icon buttons of the bars (the title band's padlock and pin, Drive's warning, the tab
bar's buttons) are `NoteeIconButton` / `NoteeIconButtonBox`
(`ui/components/items/NoteeIconButton.kt`); every tooltip is `NoteeTooltip`. Pictures:
`before/bar-*.png`, `after/bar-*.png` (`BarPicturesTest`, written to `composeApp/build/bar-pictures`).

| What | Rule | Why |
|---|---|---|
| Button | A square of 24 dp in the title band (22 dp, the bar's height, in the tab bar) around a 16 dp icon; neighbours share the size | Air around the icon; the hover is seen around the pointer, not under it |
| Hover | A band of `menuLit` at 1.3 × its alpha, corners 6 dp, fading in over 120 ms | A menu's lit entry, so both read as one family; no hard square |
| Pressed | `menuLit` at 2 × its alpha | |
| Tooltip card | `menuBg`, hairline 0.5 dp `menuBorder`, corners 6 dp, shadow 4 dp, 8 × 4 dp inside | The menus' card, smaller and quieter |
| Tooltip words | Inter 12 sp Medium, `text`; the keys after two spaces in `textMuted` (« Gras  ⌘B ») | No bold, no brackets |
| Timing | Shows after the pointer rests 500 ms, fades in over 100 ms; goes at once on a press or when the pointer leaves | Never in the way of a click |
| Place | Under its button with a 6 dp gap, above it when there is no room under it; centred on it, shifted to stay 6 dp inside the window; no caret | It never touches nor covers its button or the pointer |

The crop mode's bar under a picture (Annuler, Réinitialiser, Valider) is a card of this family: `menuBg`,
the hairline, 10 dp corners and the 4 dp inset, a tooltip's 4 dp shadow, its words a menu's, lit as
a menu's entry; Valider is filled with the accent. It keeps its words' width under a narrow picture.

`NoteeIconButtonLookTest` checks the button's size, its rounded hover band, and that the tooltip
keeps clear of its button and inside the window at the right edge.

## The tab bar and a collapsible section

- A tab's menu (`NoteTabMenu.kt`) is a menu of this family: Renommer, Ajouter aux favoris or Retirer
  des favoris, Afficher dans l'explorateur, Dupliquer | Supprimer. It acts on the tab's note and
  never opens it; Dupliquer opens the copy, as a new note opens. Picture: `after/bar-04-tab-menu-*.png`.
- The tab bar's « + », ‹ › and two-arrows are the icon buttons above, 22 dp, with tooltips.
- A `:::details` section is one container in the call-outs' family: corners 8 dp, a 1 dp
  `borderSoft` outline round the header bar (`insetBg`) and, open, round the body, whose words start
  under the title's; a nested section's outline at 60 % and its header in `insetBgSoft`. Pictures:
  `details-*.png`; `DetailsLookTest` checks that the outline encloses the body.
