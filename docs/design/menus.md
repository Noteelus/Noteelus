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
| Divider | 0.5 dp `menuBorder`, inset 14 dp at both ends, 4 dp above and below | same | Between groups only, never first or last |
| Window | Never closer than 24 dp to the window's top or bottom: a longer menu scrolls | same | |
| Animation | Material's: a fade and scale from the anchor, 120 ms in, 75 ms out | same | Short; nothing was added |

Colours by role (`NoteeColors`): `menuBg`, `menuBorder`, `menuLit`, then `text`, `textMuted`,
`accent`, `error` as above. The measures live in `NoteeMenuLook` and `NoteeMenuSizes`; the phone's
come from `LocalNoteeMenuSizes`.

## Order of the entries

Groups by what they act on, the most used first, one divider between two groups:

- A block of the pane: what its kind does (Niveau, Type, Réglages du champ…) | Monter, Descendre |
  Modifier dans l'éditeur | Supprimer. A picture: Aligner, Pivoter, Réinitialiser | Modifier la
  légende | its block's entries | Supprimer.
- A table's row: Insérer au-dessus, Insérer au-dessous, Dupliquer | Monter, Descendre | Couleur |
  Supprimer la ligne. Its column: Insérer à gauche, à droite | Déplacer à gauche, à droite |
  Aligner, Couleur | Supprimer la colonne.
- The explorer: Renommer, Couleur | Nouveau dossier, Nouvelle note | Copier, Couper, Coller |
  Supprimer.
- The « + » of the pane: Texte, Titre, Liste | Tableau, Graphique, Champ | Image, Section,
  Séparateur.

Whatever destroys comes last, alone. Entries are never renamed to fit a group.

`NoteeMenuLookTest` checks the entry's height, the container's corners, the inset band and the
focus lighting in both themes.
