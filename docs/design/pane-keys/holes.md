# Pane Key Bench — Baseline Holes

- Notes: 20 (14 demo + 6 generated)
- Targets: 662
- Carets played: 17142/17142
- Pure plays: 422317
- Pure holes: 1584
- Stale results: 0

Classes: `ok` = matched expected text, caret, and invariants; `refused` = rejected edit / blocked cursor move; `rawmark` = leaked source syntax or error chip in shown text; `wrong` = mutated text/caret differently from expected; `exception` = threw; `stale` = writer/bench mismatch (bug if non-zero).

## Table 1 — Kind × Edit Key (`holes/plays`)

| Kind | Backspace | Delete | Letter | Punct | Paste2 | Cut1 | Replace | Total |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Paragraph | 51/6635 | 51/6635 | 65/6724 | 409/114308 | 65/6724 | 51/6635 | 105/6635 | 797/154296 |
| Title | 5/1148 | 5/1148 | 8/1228 | 23/20876 | 8/1228 | 5/1148 | 12/1148 | 66/27924 |
| Quote | 4/422 | 4/422 | 6/433 | 8/7361 | 6/433 | 4/422 | 8/422 | 40/9915 |
| CalloutTitle | 1/153 | 1/153 | 1/171 | 3/2907 | 1/171 | 1/153 | 2/153 | 10/3861 |
| CalloutBody | 6/1093 | 6/1093 | 6/1111 | 12/18887 | 6/1111 | 6/1093 | 11/1093 | 53/25481 |
| ListBullet | 15/1212 | 15/1212 | 14/1249 | 117/21233 | 14/1249 | 15/1212 | 23/1212 | 213/28579 |
| ListNumbered | 12/750 | 12/750 | 13/770 | 164/13090 | 13/770 | 12/750 | 16/750 | 242/17630 |
| ListCheckbox | 3/816 | 3/816 | 2/844 | 8/14348 | 2/844 | 3/816 | 5/816 | 26/19300 |
| DetailsLabel | 1/199 | 1/199 | 1/209 | 3/3553 | 1/209 | 1/199 | 2/199 | 10/4767 |
| Code | 0/494 | 0/494 | 0/500 | 0/8500 | 0/500 | 0/494 | 0/494 | 0/11476 |
| TableHeader | 1/394 | 1/394 | 1/451 | 18/7667 | 1/451 | 1/394 | 1/394 | 24/10145 |
| TableCell | 1/3085 | 1/3085 | 1/3364 | 47/57188 | 1/3364 | 1/3085 | 1/3085 | 53/76256 |
| TableCaption | 0/79 | 0/79 | 0/88 | 0/1496 | 0/88 | 0/79 | 0/79 | 0/1988 |
| **Total** | **100/16480** | **100/16480** | **118/17142** | **812/291414** | **118/17142** | **100/16480** | **186/16480** | **1534/391618** |

## Table 2 — Kind × Navigation & Phone IME Key (`holes/plays`)

| Kind | Left | Right | Composing | Commit | Autocorrect | DeleteSurrounding | Total |
|---|---:|---:|---:|---:|---:|---:|---:|
| Paragraph | 0/6635 | 0/6635 | 0/436 | 2/436 | 2/202 | 3/258 | 7/14602 |
| Title | 0/1148 | 0/1148 | 0/395 | 5/395 | 3/283 | 2/236 | 10/3605 |
| Quote | 0/422 | 0/422 | 0/51 | 3/51 | 1/28 | 1/30 | 5/1004 |
| CalloutTitle | 0/153 | 0/153 | 0/62 | 0/62 | 0/41 | 0/33 | 0/504 |
| CalloutBody | 0/1093 | 0/1093 | 0/86 | 0/86 | 0/38 | 0/51 | 0/2447 |
| ListBullet | 0/1212 | 0/1212 | 0/181 | 6/181 | 6/108 | 4/108 | 16/3002 |
| ListNumbered | 0/750 | 0/750 | 0/100 | 4/100 | 0/61 | 4/60 | 8/1821 |
| ListCheckbox | 0/816 | 0/816 | 0/140 | 1/140 | 0/92 | 2/84 | 3/2088 |
| DetailsLabel | 0/199 | 0/199 | 0/46 | 0/46 | 1/32 | 0/27 | 1/549 |
| Code | 0/494 | 0/494 | 0/30 | 0/30 | 0/11 | 0/18 | 0/1077 |
| TableHeader | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 |
| TableCell | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 |
| TableCaption | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 |
| **Total** | **0/12922** | **0/12922** | **0/1527** | **21/1527** | **13/896** | **16/905** | **50/30699** |

## Table 3 — Class × Key

| Class | Backspace | Delete | Letter | Punct | Paste2 | Cut1 | Replace | Left | Right | Composing | Commit | Autocorrect | DeleteSurrounding | Total |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| ok | 16380 | 16380 | 17024 | 290602 | 17024 | 16380 | 16294 | 12922 | 12922 | 1527 | 1506 | 883 | 889 | 420733 |
| refused | 98 | 98 | 116 | 776 | 116 | 98 | 184 | 0 | 0 | 0 | 21 | 13 | 16 | 1536 |
| rawmark | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| wrong | 2 | 2 | 2 | 36 | 2 | 2 | 2 | 0 | 0 | 0 | 0 | 0 | 0 | 48 |
| exception | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| stale | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| **Total holes** | **100** | **100** | **118** | **812** | **118** | **100** | **186** | **0** | **0** | **0** | **21** | **13** | **16** | **1584** |
| **Total plays** | **16480** | **16480** | **17142** | **291414** | **17142** | **16480** | **16480** | **12922** | **12922** | **1527** | **1527** | **896** | **905** | **422317** |

## Table 4 — Mark at Caret × Key (`holes/plays`)

| Mark | Backspace | Delete | Letter | Punct | Paste2 | Cut1 | Replace | Left | Right | Composing | Commit | Autocorrect | DeleteSurrounding | Total |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Plain | 35/11107 | 61/11110 | 18/11386 | 238/193562 | 18/11386 | 61/11110 | 74/11110 | 0/11107 | 0/11110 | 0/1344 | 4/1344 | 0/804 | 5/801 | 514/287281 |
| Bold | 29/361 | 19/372 | 24/376 | 127/6392 | 24/376 | 19/372 | 37/372 | 0/361 | 0/372 | 0/39 | 3/39 | 4/19 | 4/20 | 290/9471 |
| Italic | 7/252 | 3/249 | 9/256 | 39/4352 | 9/256 | 3/249 | 12/249 | 0/252 | 0/249 | 0/31 | 2/31 | 3/19 | 3/20 | 90/6465 |
| Strike | 4/78 | 3/78 | 5/81 | 24/1377 | 5/81 | 3/78 | 8/78 | 0/78 | 0/78 | 0/14 | 2/14 | 2/8 | 2/8 | 58/2051 |
| InlineCode | 0/273 | 0/275 | 0/279 | 253/4743 | 0/279 | 0/275 | 0/275 | 0/273 | 0/275 | 0/23 | 0/23 | 0/11 | 0/13 | 253/7017 |
| Style | 17/161 | 1/155 | 22/161 | 44/2737 | 22/161 | 1/155 | 23/155 | 0/161 | 0/155 | 0/20 | 3/20 | 4/17 | 2/14 | 139/4072 |
| Link | 0/108 | 0/107 | 0/109 | 0/1853 | 0/109 | 0/107 | 0/107 | 0/108 | 0/107 | 0/9 | 0/9 | 0/7 | 0/6 | 0/2746 |
| Value | 5/80 | 8/74 | 34/83 | 22/1411 | 34/83 | 8/74 | 26/74 | 0/80 | 0/74 | 0/16 | 7/16 | 0/0 | 0/4 | 144/2069 |
| Chip | 1/8 | 3/8 | 4/8 | 0/136 | 4/8 | 3/8 | 4/8 | 0/8 | 0/8 | 0/1 | 0/1 | 0/0 | 0/1 | 19/203 |
| CodeBlock | 0/494 | 0/494 | 0/500 | 0/8500 | 0/500 | 0/494 | 0/494 | 0/494 | 0/494 | 0/30 | 0/30 | 0/11 | 0/18 | 0/12553 |
| TableSource | 2/3558 | 2/3558 | 2/3903 | 65/66351 | 2/3903 | 2/3558 | 2/3558 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 77/88389 |
| **Total** | **100/16480** | **100/16480** | **118/17142** | **812/291414** | **118/17142** | **100/16480** | **186/16480** | **0/12922** | **0/12922** | **0/1527** | **21/1527** | **13/896** | **16/905** | **1584/422317** |

## Most Frequent Hole Shapes

| # | Count | Shape (`class | kind | key | mark | pos`) |
|---:|---:|---|
| 1 | 209 | `` refused \| Paragraph \| Punct(`) \| InlineCode \| middle `` |
| 2 | 40 | `refused \| Paragraph \| Replace \| Plain \| middle` |
| 3 | 27 | `refused \| Paragraph \| Cut1 \| Plain \| middle` |
| 4 | 27 | `refused \| Paragraph \| Delete \| Plain \| middle` |
| 5 | 25 | `` refused \| ListBullet \| Punct(`) \| InlineCode \| middle `` |
| 6 | 25 | `refused \| Paragraph \| Letter \| Value \| middle` |
| 7 | 25 | `refused \| Paragraph \| Paste2 \| Value \| middle` |
| 8 | 23 | `refused \| Paragraph \| Replace \| Value \| middle` |
| 9 | 20 | `refused \| Paragraph \| Replace \| Bold \| middle` |
| 10 | 19 | `refused \| Paragraph \| Backspace \| Bold \| middle` |
| 11 | 17 | `refused \| Paragraph \| Backspace \| Plain \| middle` |
| 12 | 17 | `refused \| Paragraph \| Punct(() \| Bold \| middle` |
| 13 | 17 | `refused \| Paragraph \| Punct([) \| Bold \| middle` |
| 14 | 17 | `refused \| Paragraph \| Punct({) \| Bold \| middle` |
| 15 | 14 | `refused \| Paragraph \| Letter \| Bold \| middle` |

## Table 5 — Shortest Examples per Non-Empty Cell (up to 3)

The caret is drawn as ▌. Source = the source of the block (of the cell, for a table) the key was played in, line ends as ⏎. Mark = what is at the caret. A text longer than 90 characters is cut to a window around the caret.

| Key | Kind | Class | Note | Mark | Caret | Source | Shown | Expected | Got |
|---|---|---|---|---|---:|---|---|---|---|
| Backspace | Paragraph | refused | gen/inline-and-values.md | Plain | 17 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a123*▌fin* 👍.` | `Adjacence : a123▌fin* 👍.` | `refused: Adjacence : a123*▌fin* 👍.` |
| Backspace | Paragraph | refused | demo/syntaxe.md | Plain | 25 | `` `a -> b` s'affiche : Paris -> Lisbonne. `` | `a -> b s'affiche : Paris ▌→ Lisbonne.` | `a -> b s'affiche : Paris▌→ Lisbonne.` | `refused: a -> b s'affiche : Paris ▌→ Lisbonne.` |
| Backspace | Paragraph | refused | demo/syntaxe.md | Plain | 27 | `` `a -> b` s'affiche : Paris -> Lisbonne. `` | `a -> b s'affiche : Paris → ▌Lisbonne.` | `a -> b s'affiche : Paris →▌Lisbonne.` | `refused: a -> b s'affiche : Paris → ▌Lisbonne.` |
| Backspace | Title | refused | gen/titles-quotes-callouts.md | Style | 9 | `Niveau 5 :hl[sur]` | `Niveau 5 ▌sur` | `Niveau 5▌sur` | `refused: Niveau 5 ▌sur` |
| Backspace | Title | refused | gen/titles-quotes-callouts.md | Bold | 9 | `Niveau 1 **gras**` | `Niveau 1 ▌gras` | `Niveau 1▌gras` | `refused: Niveau 1 ▌gras` |
| Backspace | Title | refused | gen/titles-quotes-callouts.md | Strike | 9 | `Niveau 3 ~~barré~~` | `Niveau 3 ▌barré` | `Niveau 3▌barré` | `refused: Niveau 3 ▌barré` |
| Backspace | Quote | refused | gen/seeded-1.md | Style | 9 | `Citation :red[port]` | `Citation ▌port` | `Citation▌port` | `refused: Citation ▌port` |
| Backspace | Quote | refused | gen/seeded-1.md | Style | 9 | `Citation :hl[train]` | `Citation ▌train` | `Citation▌train` | `refused: Citation ▌train` |
| Backspace | Quote | refused | gen/titles-quotes-callouts.md | Bold | 41 | `Première ligne citée⏎Deuxième ligne avec **gras** et $budget.` | `Première ligne citée\nDeuxième ligne avec ▌gras et 250.` | `Première ligne citée\nDeuxième ligne avec▌gras et 250.` | `refused: Première ligne citée\nDeuxième ligne avec ▌gras et 250.` |
| Backspace | CalloutTitle | refused | gen/titles-quotes-callouts.md | Italic | 10 | `Attention *marquée*` | `Attention ▌marquée` | `Attention▌marquée` | `refused: Attention ▌marquée` |
| Backspace | CalloutBody | refused | gen/titles-quotes-callouts.md | Style | 9 | `Vérifier :red[le point] avant départ.` | `Vérifier ▌le point avant départ.` | `Vérifier▌le point avant départ.` | `refused: Vérifier ▌le point avant départ.` |
| Backspace | CalloutBody | refused | gen/titles-quotes-callouts.md | Italic | 24 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec ▌italique et 250.\nDeuxième ligne du corps.` | `Une ligne d'astuce avec▌italique et 250.\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec ▌italique et 250.\nDeuxième ligne du corps.` |
| Backspace | CalloutBody | refused | gen/titles-quotes-callouts.md | Plain | 33 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec italique ▌et 250.\nDeuxième ligne du corps.` | `Une ligne d'astuce avec italique▌et 250.\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec italique ▌et 250.\nDeuxième ligne du corps.` |
| Backspace | ListBullet | refused | gen/seeded-2.md | Italic | 5 | `Sous *matin*` | `Sous ▌matin` | `Sous▌matin` | `refused: Sous ▌matin` |
| Backspace | ListBullet | refused | demo/syntaxe.md | Bold | 3 | `du **texte**,` | `du ▌texte,` | `du▌texte,` | `refused: du ▌texte,` |
| Backspace | ListBullet | refused | gen/seeded-2.md | Strike | 5 | `Sous ~~billet~~` | `Sous ▌billet` | `Sous▌billet` | `refused: Sous ▌billet` |
| Backspace | ListNumbered | refused | gen/lists-details-code.md | Bold | 8 | `Premier **un**` | `Premier ▌un` | `Premier▌un` | `refused: Premier ▌un` |
| Backspace | ListNumbered | refused | gen/lists-details-code.md | Italic | 9 | `Deuxième *parenthèse*` | `Deuxième ▌parenthèse` | `Deuxième▌parenthèse` | `refused: Deuxième ▌parenthèse` |
| Backspace | ListNumbered | refused | demo/monte-cristo.md | Plain | 16 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego ▌→ le comte de Morcerf` | `Fernand Mondego▌→ le comte de Morcerf` | `refused: Fernand Mondego ▌→ le comte de Morcerf` |
| Backspace | ListCheckbox | refused | gen/lists-details-code.md | Strike | 12 | `Case cochée ~~finie~~` | `Case cochée ▌finie` | `Case cochée▌finie` | `refused: Case cochée ▌finie` |
| Backspace | ListCheckbox | refused | gen/lists-details-code.md | Style | 10 | `Case vide :u[important]` | `Case vide ▌important` | `Case vide▌important` | `refused: Case vide ▌important` |
| Backspace | ListCheckbox | refused | demo/atlas-reunion.md | Plain | 24 | `~~Réserver la salle du 24~~ la réunion se fera en visio` | `Réserver la salle du 24 ▌la réunion se fera en visio` | `Réserver la salle du 24▌la réunion se fera en visio` | `refused: Réserver la salle du 24 ▌la réunion se fera en visio` |
| Backspace | DetailsLabel | refused | gen/lists-details-code.md | Bold | 8 | `Section **pliée**` | `Section ▌pliée` | `Section▌pliée` | `refused: Section ▌pliée` |
| Backspace | TableHeader | wrong | gen/tables.md | TableSource | 3 | `P \\| U` | `P \▌\| U` | `P ▌\| U` | `P \▌\| U` |
| Backspace | TableCell | wrong | gen/tables.md | TableSource | 3 | `3 \\| 5` | `3 \▌\| 5` | `3 ▌\| 5` | `3 \▌\| 5` |
| Delete | Paragraph | refused | gen/inline-and-values.md | Value | 16 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a123▌*fin* 👍.` | `Adjacence : a123▌fin* 👍.` | `refused: Adjacence : a123▌*fin* 👍.` |
| Delete | Paragraph | refused | demo/syntaxe.md | Plain | 24 | `` `a -> b` s'affiche : Paris -> Lisbonne. `` | `a -> b s'affiche : Paris▌ → Lisbonne.` | `a -> b s'affiche : Paris▌→ Lisbonne.` | `refused: a -> b s'affiche : Paris▌ → Lisbonne.` |
| Delete | Paragraph | refused | demo/syntaxe.md | Plain | 26 | `` `a -> b` s'affiche : Paris -> Lisbonne. `` | `a -> b s'affiche : Paris →▌ Lisbonne.` | `a -> b s'affiche : Paris →▌Lisbonne.` | `refused: a -> b s'affiche : Paris →▌ Lisbonne.` |
| Delete | Title | refused | gen/titles-quotes-callouts.md | Plain | 8 | `Niveau 5 :hl[sur]` | `Niveau 5▌ sur` | `Niveau 5▌sur` | `refused: Niveau 5▌ sur` |
| Delete | Title | refused | gen/titles-quotes-callouts.md | Plain | 8 | `Niveau 1 **gras**` | `Niveau 1▌ gras` | `Niveau 1▌gras` | `refused: Niveau 1▌ gras` |
| Delete | Title | refused | gen/titles-quotes-callouts.md | Plain | 8 | `Niveau 3 ~~barré~~` | `Niveau 3▌ barré` | `Niveau 3▌barré` | `refused: Niveau 3▌ barré` |
| Delete | Quote | refused | gen/seeded-1.md | Plain | 8 | `Citation :red[port]` | `Citation▌ port` | `Citation▌port` | `refused: Citation▌ port` |
| Delete | Quote | refused | gen/seeded-1.md | Plain | 8 | `Citation :hl[train]` | `Citation▌ train` | `Citation▌train` | `refused: Citation▌ train` |
| Delete | Quote | refused | gen/titles-quotes-callouts.md | Plain | 40 | `Première ligne citée⏎Deuxième ligne avec **gras** et $budget.` | `Première ligne citée\nDeuxième ligne avec▌ gras et 250.` | `Première ligne citée\nDeuxième ligne avec▌gras et 250.` | `refused: Première ligne citée\nDeuxième ligne avec▌ gras et 250.` |
| Delete | CalloutTitle | refused | gen/titles-quotes-callouts.md | Plain | 9 | `Attention *marquée*` | `Attention▌ marquée` | `Attention▌marquée` | `refused: Attention▌ marquée` |
| Delete | CalloutBody | refused | gen/titles-quotes-callouts.md | Plain | 8 | `Vérifier :red[le point] avant départ.` | `Vérifier▌ le point avant départ.` | `Vérifier▌le point avant départ.` | `refused: Vérifier▌ le point avant départ.` |
| Delete | CalloutBody | refused | gen/titles-quotes-callouts.md | Plain | 23 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec▌ italique et 250.\nDeuxième ligne du corps.` | `Une ligne d'astuce avec▌italique et 250.\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec▌ italique et 250.\nDeuxième ligne du corps.` |
| Delete | CalloutBody | refused | gen/titles-quotes-callouts.md | Italic | 32 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec italique▌ et 250.\nDeuxième ligne du corps.` | `Une ligne d'astuce avec italique▌et 250.\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec italique▌ et 250.\nDeuxième ligne du corps.` |
| Delete | ListBullet | refused | gen/seeded-2.md | Plain | 4 | `Sous *matin*` | `Sous▌ matin` | `Sous▌matin` | `refused: Sous▌ matin` |
| Delete | ListBullet | refused | demo/syntaxe.md | Plain | 2 | `du **texte**,` | `du▌ texte,` | `du▌texte,` | `refused: du▌ texte,` |
| Delete | ListBullet | refused | gen/seeded-2.md | Plain | 4 | `Sous ~~billet~~` | `Sous▌ billet` | `Sous▌billet` | `refused: Sous▌ billet` |
| Delete | ListNumbered | refused | gen/lists-details-code.md | Plain | 7 | `Premier **un**` | `Premier▌ un` | `Premier▌un` | `refused: Premier▌ un` |
| Delete | ListNumbered | refused | gen/lists-details-code.md | Plain | 8 | `Deuxième *parenthèse*` | `Deuxième▌ parenthèse` | `Deuxième▌parenthèse` | `refused: Deuxième▌ parenthèse` |
| Delete | ListNumbered | refused | demo/monte-cristo.md | Bold | 15 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego▌ → le comte de Morcerf` | `Fernand Mondego▌→ le comte de Morcerf` | `refused: Fernand Mondego▌ → le comte de Morcerf` |
| Delete | ListCheckbox | refused | gen/lists-details-code.md | Plain | 11 | `Case cochée ~~finie~~` | `Case cochée▌ finie` | `Case cochée▌finie` | `refused: Case cochée▌ finie` |
| Delete | ListCheckbox | refused | gen/lists-details-code.md | Plain | 9 | `Case vide :u[important]` | `Case vide▌ important` | `Case vide▌important` | `refused: Case vide▌ important` |
| Delete | ListCheckbox | refused | demo/atlas-reunion.md | Strike | 23 | `~~Réserver la salle du 24~~ la réunion se fera en visio` | `Réserver la salle du 24▌ la réunion se fera en visio` | `Réserver la salle du 24▌la réunion se fera en visio` | `refused: Réserver la salle du 24▌ la réunion se fera en visio` |
| Delete | DetailsLabel | refused | gen/lists-details-code.md | Plain | 7 | `Section **pliée**` | `Section▌ pliée` | `Section▌pliée` | `refused: Section▌ pliée` |
| Delete | TableHeader | wrong | gen/tables.md | TableSource | 2 | `P \\| U` | `P ▌\\| U` | `P ▌\| U` | `P ▌\\| U` |
| Delete | TableCell | wrong | gen/tables.md | TableSource | 2 | `3 \\| 5` | `3 ▌\\| 5` | `3 ▌\| 5` | `3 ▌\\| 5` |
| Letter | Paragraph | refused | gen/lists-details-code.md | Value | 19 | `Texte dedans avec $pas.` | `Texte dedans avec 4▌.` | `Texte dedans avec 4x▌.` | `refused: Texte dedans avec 4▌.` |
| Letter | Paragraph | refused | gen/lists-details-code.md | Plain | 20 | `Texte dedans avec $pas.` | `Texte dedans avec 4.▌` | `Texte dedans avec 4.x▌` | `refused: Texte dedans avec 4.▌` |
| Letter | Paragraph | refused | gen/inline-and-values.md | Value | 15 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a12▌3*fin* 👍.` | `Adjacence : a12x▌3*fin* 👍.` | `refused: Adjacence : a12▌3*fin* 👍.` |
| Letter | Title | refused | gen/titles-quotes-callouts.md | Style | 9 | `Niveau 5 :hl[sur]` | `Niveau 5 ▌sur` | `Niveau 5 x▌sur` | `refused: Niveau 5 ▌sur` |
| Letter | Title | refused | gen/titles-quotes-callouts.md | Bold | 9 | `Niveau 1 **gras**` | `Niveau 1 ▌gras` | `Niveau 1 x▌gras` | `refused: Niveau 1 ▌gras` |
| Letter | Title | refused | gen/titles-quotes-callouts.md | Strike | 9 | `Niveau 3 ~~barré~~` | `Niveau 3 ▌barré` | `Niveau 3 x▌barré` | `refused: Niveau 3 ▌barré` |
| Letter | Quote | refused | gen/seeded-2.md | Value | 11 | `Citation $valA` | `Citation 12▌` | `Citation 12x▌` | `refused: Citation 12▌` |
| Letter | Quote | refused | gen/seeded-1.md | Style | 9 | `Citation :red[port]` | `Citation ▌port` | `Citation x▌port` | `refused: Citation ▌port` |
| Letter | Quote | refused | gen/seeded-1.md | Style | 9 | `Citation :hl[train]` | `Citation ▌train` | `Citation x▌train` | `refused: Citation ▌train` |
| Letter | CalloutTitle | refused | gen/titles-quotes-callouts.md | Italic | 10 | `Attention *marquée*` | `Attention ▌marquée` | `Attention x▌marquée` | `refused: Attention ▌marquée` |
| Letter | CalloutBody | refused | gen/titles-quotes-callouts.md | Style | 9 | `Vérifier :red[le point] avant départ.` | `Vérifier ▌le point avant départ.` | `Vérifier x▌le point avant départ.` | `refused: Vérifier ▌le point avant départ.` |
| Letter | CalloutBody | refused | gen/titles-quotes-callouts.md | Italic | 24 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec ▌italique et 250.\nDeuxième ligne du corps.` | `Une ligne d'astuce avec x▌italique et 250.\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec ▌italique et 250.\nDeuxième ligne du corps.` |
| Letter | CalloutBody | refused | gen/titles-quotes-callouts.md | Value | 39 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250▌.\nDeuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250x▌.\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec italique et 250▌.\nDeuxième ligne du corps.` |
| Letter | ListBullet | refused | gen/seeded-2.md | Italic | 5 | `Sous *matin*` | `Sous ▌matin` | `Sous x▌matin` | `refused: Sous ▌matin` |
| Letter | ListBullet | refused | demo/syntaxe.md | Bold | 3 | `du **texte**,` | `du ▌texte,` | `du x▌texte,` | `refused: du ▌texte,` |
| Letter | ListBullet | refused | gen/seeded-1.md | Value | 10 | `Élément $valA` | `Élément 11▌` | `Élément 11x▌` | `refused: Élément 11▌` |
| Letter | ListNumbered | refused | gen/lists-details-code.md | Bold | 8 | `Premier **un**` | `Premier ▌un` | `Premier x▌un` | `refused: Premier ▌un` |
| Letter | ListNumbered | refused | gen/lists-details-code.md | Value | 11 | `Troisième $pas` | `Troisième 4▌` | `Troisième 4x▌` | `refused: Troisième 4▌` |
| Letter | ListNumbered | refused | gen/lists-details-code.md | Italic | 9 | `Deuxième *parenthèse*` | `Deuxième ▌parenthèse` | `Deuxième x▌parenthèse` | `refused: Deuxième ▌parenthèse` |
| Letter | ListCheckbox | refused | gen/lists-details-code.md | Strike | 12 | `Case cochée ~~finie~~` | `Case cochée ▌finie` | `Case cochée x▌finie` | `refused: Case cochée ▌finie` |
| Letter | ListCheckbox | refused | gen/lists-details-code.md | Style | 10 | `Case vide :u[important]` | `Case vide ▌important` | `Case vide x▌important` | `refused: Case vide ▌important` |
| Letter | DetailsLabel | refused | gen/lists-details-code.md | Bold | 8 | `Section **pliée**` | `Section ▌pliée` | `Section x▌pliée` | `refused: Section ▌pliée` |
| Letter | TableHeader | wrong | gen/tables.md | TableSource | 3 | `P \\| U` | `P \▌\| U` | `P \x▌\| U` | `P \▌x\\| U` |
| Letter | TableCell | wrong | gen/tables.md | TableSource | 3 | `3 \\| 5` | `3 \▌\| 5` | `3 \x▌\| 5` | `3 \▌x\\| 5` |
| Punct(`(`) | Paragraph | refused | demo/idees-en-vrac.md | Italic | 26 | `*Ce qui est rayé est réglé.*` | `Ce qui est rayé est réglé.▌` | `Ce qui est rayé est réglé.(▌` | `refused: Ce qui est rayé est réglé.▌` |
| Punct(`[`) | Paragraph | refused | demo/idees-en-vrac.md | Italic | 26 | `*Ce qui est rayé est réglé.*` | `Ce qui est rayé est réglé.▌` | `Ce qui est rayé est réglé.[▌` | `refused: Ce qui est rayé est réglé.▌` |
| Punct(`{`) | Paragraph | refused | demo/idees-en-vrac.md | Italic | 26 | `*Ce qui est rayé est réglé.*` | `Ce qui est rayé est réglé.▌` | `Ce qui est rayé est réglé.{▌` | `refused: Ce qui est rayé est réglé.▌` |
| Punct(`` ` ``) | Title | refused | gen/titles-quotes-callouts.md | InlineCode | 10 | `` Niveau 4 `code` `` | `Niveau 4 c▌ode` | `` Niveau 4 c`▌ode `` | `refused: Niveau 4 c▌ode` |
| Punct(`` ` ``) | Title | refused | gen/titles-quotes-callouts.md | InlineCode | 11 | `` Niveau 4 `code` `` | `Niveau 4 co▌de` | `` Niveau 4 co`▌de `` | `refused: Niveau 4 co▌de` |
| Punct(`` ` ``) | Title | refused | gen/titles-quotes-callouts.md | InlineCode | 12 | `` Niveau 4 `code` `` | `Niveau 4 cod▌e` | `` Niveau 4 cod`▌e `` | `refused: Niveau 4 cod▌e` |
| Punct(`:`) | Quote | refused | gen/seeded-1.md | Style | 9 | `Citation :red[port]` | `Citation ▌port` | `Citation :▌port` | `refused: Citation ▌port` |
| Punct(`\`) | Quote | refused | gen/seeded-1.md | Style | 9 | `Citation :red[port]` | `Citation ▌port` | `Citation \▌port` | `refused: Citation ▌port` |
| Punct(`:`) | Quote | refused | gen/seeded-1.md | Style | 9 | `Citation :hl[train]` | `Citation ▌train` | `Citation :▌train` | `refused: Citation ▌train` |
| Punct(`(`) | CalloutTitle | refused | gen/titles-quotes-callouts.md | Italic | 17 | `Attention *marquée*` | `Attention marquée▌` | `Attention marquée(▌` | `refused: Attention marquée▌` |
| Punct(`[`) | CalloutTitle | refused | gen/titles-quotes-callouts.md | Italic | 17 | `Attention *marquée*` | `Attention marquée▌` | `Attention marquée[▌` | `refused: Attention marquée▌` |
| Punct(`{`) | CalloutTitle | refused | gen/titles-quotes-callouts.md | Italic | 17 | `Attention *marquée*` | `Attention marquée▌` | `Attention marquée{▌` | `refused: Attention marquée▌` |
| Punct(`` ` ``) | CalloutBody | refused | gen/titles-quotes-callouts.md | InlineCode | 26 | `` Action irréversible avec `rm`. `` | `Action irréversible avec r▌m.` | `` Action irréversible avec r`▌m. `` | `refused: Action irréversible avec r▌m.` |
| Punct(`` ` ``) | CalloutBody | refused | gen/titles-quotes-callouts.md | InlineCode | 27 | `` Action irréversible avec `rm`. `` | `Action irréversible avec rm▌.` | `` Action irréversible avec rm`▌. `` | `refused: Action irréversible avec rm▌.` |
| Punct(`:`) | CalloutBody | refused | gen/titles-quotes-callouts.md | Style | 9 | `Vérifier :red[le point] avant départ.` | `Vérifier ▌le point avant départ.` | `Vérifier :▌le point avant départ.` | `refused: Vérifier ▌le point avant départ.` |
| Punct(`` ` ``) | ListBullet | refused | gen/seeded-1.md | InlineCode | 6 | `` Sous `coût` `` | `Sous c▌oût` | `` Sous c`▌oût `` | `refused: Sous c▌oût` |
| Punct(`` ` ``) | ListBullet | refused | gen/seeded-1.md | InlineCode | 7 | `` Sous `coût` `` | `Sous co▌ût` | `` Sous co`▌ût `` | `refused: Sous co▌ût` |
| Punct(`` ` ``) | ListBullet | refused | gen/seeded-1.md | InlineCode | 8 | `` Sous `coût` `` | `Sous coû▌t` | `` Sous coû`▌t `` | `refused: Sous coû▌t` |
| Punct(`(`) | ListNumbered | refused | gen/lists-details-code.md | Bold | 10 | `Premier **un**` | `Premier un▌` | `Premier un(▌` | `refused: Premier un▌` |
| Punct(`[`) | ListNumbered | refused | gen/lists-details-code.md | Bold | 10 | `Premier **un**` | `Premier un▌` | `Premier un[▌` | `refused: Premier un▌` |
| Punct(`{`) | ListNumbered | refused | gen/lists-details-code.md | Bold | 10 | `Premier **un**` | `Premier un▌` | `Premier un{▌` | `refused: Premier un▌` |
| Punct(`(`) | ListCheckbox | refused | gen/lists-details-code.md | Strike | 17 | `Case cochée ~~finie~~` | `Case cochée finie▌` | `Case cochée finie(▌` | `refused: Case cochée finie▌` |
| Punct(`[`) | ListCheckbox | refused | gen/lists-details-code.md | Strike | 17 | `Case cochée ~~finie~~` | `Case cochée finie▌` | `Case cochée finie[▌` | `refused: Case cochée finie▌` |
| Punct(`{`) | ListCheckbox | refused | gen/lists-details-code.md | Strike | 17 | `Case cochée ~~finie~~` | `Case cochée finie▌` | `Case cochée finie{▌` | `refused: Case cochée finie▌` |
| Punct(`(`) | DetailsLabel | refused | gen/lists-details-code.md | Bold | 13 | `Section **pliée**` | `Section pliée▌` | `Section pliée(▌` | `refused: Section pliée▌` |
| Punct(`[`) | DetailsLabel | refused | gen/lists-details-code.md | Bold | 13 | `Section **pliée**` | `Section pliée▌` | `Section pliée[▌` | `refused: Section pliée▌` |
| Punct(`{`) | DetailsLabel | refused | gen/lists-details-code.md | Bold | 13 | `Section **pliée**` | `Section pliée▌` | `Section pliée{▌` | `refused: Section pliée▌` |
| Punct(`\`) | TableHeader | wrong | gen/tables.md | TableSource | 2 | `P \\| U` | `P ▌\\| U` | `P \▌\\| U` | `P ▌\\\\| U` |
| Punct(`#`) | TableHeader | wrong | gen/tables.md | TableSource | 3 | `P \\| U` | `P \▌\| U` | `P \#▌\| U` | `P \▌#\\| U` |
| Punct(`$`) | TableHeader | wrong | gen/tables.md | TableSource | 3 | `P \\| U` | `P \▌\| U` | `P \$▌\| U` | `P \▌$\\| U` |
| Punct(`\`) | TableCell | refused | demo/atlas-suivi.md | TableSource | 0 | `(empty)` | `▌` | `\▌` | `refused: ▌` |
| Punct(`\`) | TableCell | refused | demo/atlas-suivi.md | TableSource | 0 | `(empty)` | `▌` | `\▌` | `refused: ▌` |
| Punct(`\`) | TableCell | refused | demo/lisbonne-programme.md | TableSource | 0 | `(empty)` | `▌` | `\▌` | `refused: ▌` |
| Paste2 | Paragraph | refused | gen/lists-details-code.md | Value | 19 | `Texte dedans avec $pas.` | `Texte dedans avec 4▌.` | `Texte dedans avec 4xy▌.` | `refused: Texte dedans avec 4▌.` |
| Paste2 | Paragraph | refused | gen/lists-details-code.md | Plain | 20 | `Texte dedans avec $pas.` | `Texte dedans avec 4.▌` | `Texte dedans avec 4.xy▌` | `refused: Texte dedans avec 4.▌` |
| Paste2 | Paragraph | refused | gen/inline-and-values.md | Value | 15 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a12▌3*fin* 👍.` | `Adjacence : a12xy▌3*fin* 👍.` | `refused: Adjacence : a12▌3*fin* 👍.` |
| Paste2 | Title | refused | gen/titles-quotes-callouts.md | Style | 9 | `Niveau 5 :hl[sur]` | `Niveau 5 ▌sur` | `Niveau 5 xy▌sur` | `refused: Niveau 5 ▌sur` |
| Paste2 | Title | refused | gen/titles-quotes-callouts.md | Bold | 9 | `Niveau 1 **gras**` | `Niveau 1 ▌gras` | `Niveau 1 xy▌gras` | `refused: Niveau 1 ▌gras` |
| Paste2 | Title | refused | gen/titles-quotes-callouts.md | Strike | 9 | `Niveau 3 ~~barré~~` | `Niveau 3 ▌barré` | `Niveau 3 xy▌barré` | `refused: Niveau 3 ▌barré` |
| Paste2 | Quote | refused | gen/seeded-2.md | Value | 11 | `Citation $valA` | `Citation 12▌` | `Citation 12xy▌` | `refused: Citation 12▌` |
| Paste2 | Quote | refused | gen/seeded-1.md | Style | 9 | `Citation :red[port]` | `Citation ▌port` | `Citation xy▌port` | `refused: Citation ▌port` |
| Paste2 | Quote | refused | gen/seeded-1.md | Style | 9 | `Citation :hl[train]` | `Citation ▌train` | `Citation xy▌train` | `refused: Citation ▌train` |
| Paste2 | CalloutTitle | refused | gen/titles-quotes-callouts.md | Italic | 10 | `Attention *marquée*` | `Attention ▌marquée` | `Attention xy▌marquée` | `refused: Attention ▌marquée` |
| Paste2 | CalloutBody | refused | gen/titles-quotes-callouts.md | Style | 9 | `Vérifier :red[le point] avant départ.` | `Vérifier ▌le point avant départ.` | `Vérifier xy▌le point avant départ.` | `refused: Vérifier ▌le point avant départ.` |
| Paste2 | CalloutBody | refused | gen/titles-quotes-callouts.md | Italic | 24 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec ▌italique et 250.\nDeuxième ligne du corps.` | `Une ligne d'astuce avec xy▌italique et 250.\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec ▌italique et 250.\nDeuxième ligne du corps.` |
| Paste2 | CalloutBody | refused | gen/titles-quotes-callouts.md | Value | 39 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250▌.\nDeuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250xy▌.\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec italique et 250▌.\nDeuxième ligne du corps.` |
| Paste2 | ListBullet | refused | gen/seeded-2.md | Italic | 5 | `Sous *matin*` | `Sous ▌matin` | `Sous xy▌matin` | `refused: Sous ▌matin` |
| Paste2 | ListBullet | refused | demo/syntaxe.md | Bold | 3 | `du **texte**,` | `du ▌texte,` | `du xy▌texte,` | `refused: du ▌texte,` |
| Paste2 | ListBullet | refused | gen/seeded-1.md | Value | 10 | `Élément $valA` | `Élément 11▌` | `Élément 11xy▌` | `refused: Élément 11▌` |
| Paste2 | ListNumbered | refused | gen/lists-details-code.md | Bold | 8 | `Premier **un**` | `Premier ▌un` | `Premier xy▌un` | `refused: Premier ▌un` |
| Paste2 | ListNumbered | refused | gen/lists-details-code.md | Value | 11 | `Troisième $pas` | `Troisième 4▌` | `Troisième 4xy▌` | `refused: Troisième 4▌` |
| Paste2 | ListNumbered | refused | gen/lists-details-code.md | Italic | 9 | `Deuxième *parenthèse*` | `Deuxième ▌parenthèse` | `Deuxième xy▌parenthèse` | `refused: Deuxième ▌parenthèse` |
| Paste2 | ListCheckbox | refused | gen/lists-details-code.md | Strike | 12 | `Case cochée ~~finie~~` | `Case cochée ▌finie` | `Case cochée xy▌finie` | `refused: Case cochée ▌finie` |
| Paste2 | ListCheckbox | refused | gen/lists-details-code.md | Style | 10 | `Case vide :u[important]` | `Case vide ▌important` | `Case vide xy▌important` | `refused: Case vide ▌important` |
| Paste2 | DetailsLabel | refused | gen/lists-details-code.md | Bold | 8 | `Section **pliée**` | `Section ▌pliée` | `Section xy▌pliée` | `refused: Section ▌pliée` |
| Paste2 | TableHeader | wrong | gen/tables.md | TableSource | 3 | `P \\| U` | `P \▌\| U` | `P \xy▌\| U` | `P \▌xy\\| U` |
| Paste2 | TableCell | wrong | gen/tables.md | TableSource | 3 | `3 \\| 5` | `3 \▌\| 5` | `3 \xy▌\| 5` | `3 \▌xy\\| 5` |
| Cut1 | Paragraph | refused | gen/inline-and-values.md | Value | 16 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a123▌*fin* 👍.` | `Adjacence : a123▌fin* 👍.` | `refused: Adjacence : a123▌*fin* 👍.` |
| Cut1 | Paragraph | refused | demo/syntaxe.md | Plain | 24 | `` `a -> b` s'affiche : Paris -> Lisbonne. `` | `a -> b s'affiche : Paris▌ → Lisbonne.` | `a -> b s'affiche : Paris▌→ Lisbonne.` | `refused: a -> b s'affiche : Paris▌ → Lisbonne.` |
| Cut1 | Paragraph | refused | demo/syntaxe.md | Plain | 26 | `` `a -> b` s'affiche : Paris -> Lisbonne. `` | `a -> b s'affiche : Paris →▌ Lisbonne.` | `a -> b s'affiche : Paris →▌Lisbonne.` | `refused: a -> b s'affiche : Paris →▌ Lisbonne.` |
| Cut1 | Title | refused | gen/titles-quotes-callouts.md | Plain | 8 | `Niveau 5 :hl[sur]` | `Niveau 5▌ sur` | `Niveau 5▌sur` | `refused: Niveau 5▌ sur` |
| Cut1 | Title | refused | gen/titles-quotes-callouts.md | Plain | 8 | `Niveau 1 **gras**` | `Niveau 1▌ gras` | `Niveau 1▌gras` | `refused: Niveau 1▌ gras` |
| Cut1 | Title | refused | gen/titles-quotes-callouts.md | Plain | 8 | `Niveau 3 ~~barré~~` | `Niveau 3▌ barré` | `Niveau 3▌barré` | `refused: Niveau 3▌ barré` |
| Cut1 | Quote | refused | gen/seeded-1.md | Plain | 8 | `Citation :red[port]` | `Citation▌ port` | `Citation▌port` | `refused: Citation▌ port` |
| Cut1 | Quote | refused | gen/seeded-1.md | Plain | 8 | `Citation :hl[train]` | `Citation▌ train` | `Citation▌train` | `refused: Citation▌ train` |
| Cut1 | Quote | refused | gen/titles-quotes-callouts.md | Plain | 40 | `Première ligne citée⏎Deuxième ligne avec **gras** et $budget.` | `Première ligne citée\nDeuxième ligne avec▌ gras et 250.` | `Première ligne citée\nDeuxième ligne avec▌gras et 250.` | `refused: Première ligne citée\nDeuxième ligne avec▌ gras et 250.` |
| Cut1 | CalloutTitle | refused | gen/titles-quotes-callouts.md | Plain | 9 | `Attention *marquée*` | `Attention▌ marquée` | `Attention▌marquée` | `refused: Attention▌ marquée` |
| Cut1 | CalloutBody | refused | gen/titles-quotes-callouts.md | Plain | 8 | `Vérifier :red[le point] avant départ.` | `Vérifier▌ le point avant départ.` | `Vérifier▌le point avant départ.` | `refused: Vérifier▌ le point avant départ.` |
| Cut1 | CalloutBody | refused | gen/titles-quotes-callouts.md | Plain | 23 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec▌ italique et 250.\nDeuxième ligne du corps.` | `Une ligne d'astuce avec▌italique et 250.\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec▌ italique et 250.\nDeuxième ligne du corps.` |
| Cut1 | CalloutBody | refused | gen/titles-quotes-callouts.md | Italic | 32 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec italique▌ et 250.\nDeuxième ligne du corps.` | `Une ligne d'astuce avec italique▌et 250.\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec italique▌ et 250.\nDeuxième ligne du corps.` |
| Cut1 | ListBullet | refused | gen/seeded-2.md | Plain | 4 | `Sous *matin*` | `Sous▌ matin` | `Sous▌matin` | `refused: Sous▌ matin` |
| Cut1 | ListBullet | refused | demo/syntaxe.md | Plain | 2 | `du **texte**,` | `du▌ texte,` | `du▌texte,` | `refused: du▌ texte,` |
| Cut1 | ListBullet | refused | gen/seeded-2.md | Plain | 4 | `Sous ~~billet~~` | `Sous▌ billet` | `Sous▌billet` | `refused: Sous▌ billet` |
| Cut1 | ListNumbered | refused | gen/lists-details-code.md | Plain | 7 | `Premier **un**` | `Premier▌ un` | `Premier▌un` | `refused: Premier▌ un` |
| Cut1 | ListNumbered | refused | gen/lists-details-code.md | Plain | 8 | `Deuxième *parenthèse*` | `Deuxième▌ parenthèse` | `Deuxième▌parenthèse` | `refused: Deuxième▌ parenthèse` |
| Cut1 | ListNumbered | refused | demo/monte-cristo.md | Bold | 15 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego▌ → le comte de Morcerf` | `Fernand Mondego▌→ le comte de Morcerf` | `refused: Fernand Mondego▌ → le comte de Morcerf` |
| Cut1 | ListCheckbox | refused | gen/lists-details-code.md | Plain | 11 | `Case cochée ~~finie~~` | `Case cochée▌ finie` | `Case cochée▌finie` | `refused: Case cochée▌ finie` |
| Cut1 | ListCheckbox | refused | gen/lists-details-code.md | Plain | 9 | `Case vide :u[important]` | `Case vide▌ important` | `Case vide▌important` | `refused: Case vide▌ important` |
| Cut1 | ListCheckbox | refused | demo/atlas-reunion.md | Strike | 23 | `~~Réserver la salle du 24~~ la réunion se fera en visio` | `Réserver la salle du 24▌ la réunion se fera en visio` | `Réserver la salle du 24▌la réunion se fera en visio` | `refused: Réserver la salle du 24▌ la réunion se fera en visio` |
| Cut1 | DetailsLabel | refused | gen/lists-details-code.md | Plain | 7 | `Section **pliée**` | `Section▌ pliée` | `Section▌pliée` | `refused: Section▌ pliée` |
| Cut1 | TableHeader | wrong | gen/tables.md | TableSource | 2 | `P \\| U` | `P ▌\\| U` | `P ▌\| U` | `P ▌\\| U` |
| Cut1 | TableCell | wrong | gen/tables.md | TableSource | 2 | `3 \\| 5` | `3 ▌\\| 5` | `3 ▌\| 5` | `3 ▌\\| 5` |
| Replace | Paragraph | refused | gen/lists-details-code.md | Value | 19 | `Texte dedans avec $pas.` | `Texte dedans avec 4▌.` | `Texte dedans avec 4ab▌` | `refused: Texte dedans avec 4▌.` |
| Replace | Paragraph | refused | gen/inline-and-values.md | Value | 15 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a12▌3*fin* 👍.` | `Adjacence : a12ab▌*fin* 👍.` | `refused: Adjacence : a12▌3*fin* 👍.` |
| Replace | Paragraph | refused | gen/inline-and-values.md | Value | 16 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a123▌*fin* 👍.` | `Adjacence : a123ab▌fin* 👍.` | `refused: Adjacence : a123▌*fin* 👍.` |
| Replace | Title | refused | gen/titles-quotes-callouts.md | Plain | 8 | `Niveau 5 :hl[sur]` | `Niveau 5▌ sur` | `Niveau 5ab▌sur` | `refused: Niveau 5▌ sur` |
| Replace | Title | refused | gen/titles-quotes-callouts.md | Plain | 8 | `Niveau 1 **gras**` | `Niveau 1▌ gras` | `Niveau 1ab▌gras` | `refused: Niveau 1▌ gras` |
| Replace | Title | refused | gen/titles-quotes-callouts.md | Style | 9 | `Niveau 5 :hl[sur]` | `Niveau 5 ▌sur` | `Niveau 5 ab▌ur` | `refused: Niveau 5 ▌sur` |
| Replace | Quote | refused | gen/seeded-1.md | Plain | 8 | `Citation :red[port]` | `Citation▌ port` | `Citationab▌port` | `refused: Citation▌ port` |
| Replace | Quote | refused | gen/seeded-1.md | Plain | 8 | `Citation :hl[train]` | `Citation▌ train` | `Citationab▌train` | `refused: Citation▌ train` |
| Replace | Quote | refused | gen/seeded-1.md | Style | 9 | `Citation :red[port]` | `Citation ▌port` | `Citation ab▌ort` | `refused: Citation ▌port` |
| Replace | CalloutTitle | refused | gen/titles-quotes-callouts.md | Plain | 9 | `Attention *marquée*` | `Attention▌ marquée` | `Attentionab▌marquée` | `refused: Attention▌ marquée` |
| Replace | CalloutTitle | refused | gen/titles-quotes-callouts.md | Italic | 10 | `Attention *marquée*` | `Attention ▌marquée` | `Attention ab▌arquée` | `refused: Attention ▌marquée` |
| Replace | CalloutBody | refused | gen/titles-quotes-callouts.md | Plain | 8 | `Vérifier :red[le point] avant départ.` | `Vérifier▌ le point avant départ.` | `Vérifierab▌le point avant départ.` | `refused: Vérifier▌ le point avant départ.` |
| Replace | CalloutBody | refused | gen/titles-quotes-callouts.md | Style | 9 | `Vérifier :red[le point] avant départ.` | `Vérifier ▌le point avant départ.` | `Vérifier ab▌e point avant départ.` | `refused: Vérifier ▌le point avant départ.` |
| Replace | CalloutBody | refused | gen/titles-quotes-callouts.md | Plain | 23 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec▌ italique et 250.\nDeuxième ligne du corps.` | `Une ligne d'astuce avecab▌italique et 250.\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec▌ italique et 250.\nDeuxième ligne du corps.` |
| Replace | ListBullet | refused | gen/seeded-2.md | Plain | 4 | `Sous *matin*` | `Sous▌ matin` | `Sousab▌matin` | `refused: Sous▌ matin` |
| Replace | ListBullet | refused | gen/seeded-2.md | Italic | 5 | `Sous *matin*` | `Sous ▌matin` | `Sous ab▌atin` | `refused: Sous ▌matin` |
| Replace | ListBullet | refused | demo/syntaxe.md | Plain | 2 | `du **texte**,` | `du▌ texte,` | `duab▌texte,` | `refused: du▌ texte,` |
| Replace | ListNumbered | refused | gen/lists-details-code.md | Plain | 7 | `Premier **un**` | `Premier▌ un` | `Premierab▌un` | `refused: Premier▌ un` |
| Replace | ListNumbered | refused | gen/lists-details-code.md | Bold | 8 | `Premier **un**` | `Premier ▌un` | `Premier ab▌n` | `refused: Premier ▌un` |
| Replace | ListNumbered | refused | gen/lists-details-code.md | Plain | 8 | `Deuxième *parenthèse*` | `Deuxième▌ parenthèse` | `Deuxièmeab▌parenthèse` | `refused: Deuxième▌ parenthèse` |
| Replace | ListCheckbox | refused | gen/lists-details-code.md | Plain | 11 | `Case cochée ~~finie~~` | `Case cochée▌ finie` | `Case cochéeab▌finie` | `refused: Case cochée▌ finie` |
| Replace | ListCheckbox | refused | gen/lists-details-code.md | Strike | 12 | `Case cochée ~~finie~~` | `Case cochée ▌finie` | `Case cochée ab▌inie` | `refused: Case cochée ▌finie` |
| Replace | ListCheckbox | refused | gen/lists-details-code.md | Plain | 9 | `Case vide :u[important]` | `Case vide▌ important` | `Case videab▌important` | `refused: Case vide▌ important` |
| Replace | DetailsLabel | refused | gen/lists-details-code.md | Plain | 7 | `Section **pliée**` | `Section▌ pliée` | `Sectionab▌pliée` | `refused: Section▌ pliée` |
| Replace | DetailsLabel | refused | gen/lists-details-code.md | Bold | 8 | `Section **pliée**` | `Section ▌pliée` | `Section ab▌liée` | `refused: Section ▌pliée` |
| Replace | TableHeader | wrong | gen/tables.md | TableSource | 2 | `P \\| U` | `P ▌\\| U` | `P ab▌\| U` | `P ▌ab\\| U` |
| Replace | TableCell | wrong | gen/tables.md | TableSource | 2 | `3 \\| 5` | `3 ▌\\| 5` | `3 ab▌\| 5` | `3 ▌ab\\| 5` |
| Commit | Paragraph | refused | gen/lists-details-code.md | Plain | 20 | `Texte dedans avec $pas.` | `Texte dedans avec 4.▌` | `Texte dedans avec 4.bon▌` | `refused: Texte dedans avec 4.▌` |
| Commit | Paragraph | refused | demo/lisbonne-programme.md | Plain | 117 | `…tier, ${if(billets, "billets en poche", "billets encore à prendre")}. Le budget est dans s…` | `…st dans sa note : #NOM? budget absente € à 2.▌` | `…dans sa note : #NOM? budget absente € à 2.bon▌` | `refused: …st dans sa note : #NOM? budget absente € à 2.▌` |
| Commit | Title | refused | gen/titles-quotes-callouts.md | Style | 9 | `Niveau 5 :hl[sur]` | `Niveau 5 ▌sur` | `Niveau 5 bon▌sur` | `refused: Niveau 5 ▌sur` |
| Commit | Title | refused | gen/titles-quotes-callouts.md | Bold | 9 | `Niveau 1 **gras**` | `Niveau 1 ▌gras` | `Niveau 1 bon▌gras` | `refused: Niveau 1 ▌gras` |
| Commit | Title | refused | gen/seeded-2.md | Style | 11 | `~~clef~~ **train** :hl[mer] ` | `clef train ▌mer ` | `clef train bon▌mer ` | `refused: clef train ▌mer ` |
| Commit | Quote | refused | gen/seeded-2.md | Value | 11 | `Citation $valA` | `Citation 12▌` | `Citation 12bon▌` | `refused: Citation 12▌` |
| Commit | Quote | refused | gen/seeded-1.md | Style | 9 | `Citation :red[port]` | `Citation ▌port` | `Citation bon▌port` | `refused: Citation ▌port` |
| Commit | Quote | refused | gen/titles-quotes-callouts.md | Plain | 53 | `Première ligne citée⏎Deuxième ligne avec **gras** et $budget.` | `Première ligne citée\nDeuxième ligne avec gras et 250.▌` | `Première ligne citée\nDeuxième ligne avec gras et 250.bon▌` | `refused: Première ligne citée\nDeuxième ligne avec gras et 250.▌` |
| Commit | ListBullet | refused | gen/seeded-2.md | Italic | 5 | `Sous *matin*` | `Sous ▌matin` | `Sous bon▌matin` | `refused: Sous ▌matin` |
| Commit | ListBullet | refused | gen/seeded-1.md | Value | 10 | `Élément $valA` | `Élément 11▌` | `Élément 11bon▌` | `refused: Élément 11▌` |
| Commit | ListBullet | refused | gen/seeded-2.md | Value | 10 | `Élément $valA` | `Élément 12▌` | `Élément 12bon▌` | `refused: Élément 12▌` |
| Commit | ListNumbered | refused | gen/lists-details-code.md | Value | 11 | `Troisième $pas` | `Troisième 4▌` | `Troisième 4bon▌` | `refused: Troisième 4▌` |
| Commit | ListNumbered | refused | gen/lists-details-code.md | Italic | 9 | `Deuxième *parenthèse*` | `Deuxième ▌parenthèse` | `Deuxième bon▌parenthèse` | `refused: Deuxième ▌parenthèse` |
| Commit | ListNumbered | refused | demo/monte-cristo.md | Plain | 9 | `**Danglars** -> le baron Danglars, banquier` | `Danglars ▌→ le baron Danglars, banquier` | `Danglars bon▌→ le baron Danglars, banquier` | `refused: Danglars ▌→ le baron Danglars, banquier` |
| Commit | ListCheckbox | refused | gen/lists-details-code.md | Strike | 12 | `Case cochée ~~finie~~` | `Case cochée ▌finie` | `Case cochée bon▌finie` | `refused: Case cochée ▌finie` |
| Autocorrect | Paragraph | refused | gen/inline-and-values.md | Italic | 13 | `` Ligne **gras**, *italique*, ***les deux***, ~~barré~~ et `code *brut*`. `` | `Ligne gras, i▌talique, les deux, barré et code *brut*.` | `Ligne gras, mot▌talique, les deux, barré et code *brut*.` | `refused: Ligne gras, i▌talique, les deux, barré et code *brut*.` |
| Autocorrect | Paragraph | refused | gen/inline-and-values.md | Style | 29 | `…es : :red[rouge], :green[vert], :blue[bleu], :hl[clair], :u[souligné] et :red[**gras rouge…` | `Styles : rouge, vert, bleu, c▌lair, souligné et gras rouge.` | `Styles : rouge, vert, bleu, mot▌lair, souligné et gras rouge.` | `refused: Styles : rouge, vert, bleu, c▌lair, souligné et gras rouge.` |
| Autocorrect | Title | refused | gen/titles-quotes-callouts.md | Strike | 10 | `Niveau 3 ~~barré~~` | `Niveau 3 b▌arré` | `Niveau 3 mot▌arré` | `refused: Niveau 3 b▌arré` |
| Autocorrect | Title | refused | gen/seeded-2.md | Bold | 7 | `~~clef~~ **train** :hl[mer] ` | `clef tr▌ain mer ` | `clef mot▌ain mer ` | `refused: clef tr▌ain mer ` |
| Autocorrect | Title | refused | gen/titles-quotes-callouts.md | Italic | 11 | `Niveau 2 *italique* et $budget` | `Niveau 2 it▌alique et 250` | `Niveau 2 mot▌alique et 250` | `refused: Niveau 2 it▌alique et 250` |
| Autocorrect | Quote | refused | gen/seeded-1.md | Style | 10 | `Citation :hl[train]` | `Citation t▌rain` | `Citation mot▌rain` | `refused: Citation t▌rain` |
| Autocorrect | ListBullet | refused | demo/syntaxe.md | Bold | 4 | `du **texte**,` | `du t▌exte,` | `du mot▌exte,` | `refused: du t▌exte,` |
| Autocorrect | ListBullet | refused | demo/syntaxe.md | Bold | 6 | `du **texte**,` | `du tex▌te,` | `du mot▌te,` | `refused: du tex▌te,` |
| Autocorrect | ListBullet | refused | gen/seeded-2.md | Strike | 8 | `Sous ~~billet~~` | `Sous bil▌let` | `Sous mot▌let` | `refused: Sous bil▌let` |
| Autocorrect | DetailsLabel | refused | gen/lists-details-code.md | Bold | 9 | `Section **pliée**` | `Section p▌liée` | `Section mot▌liée` | `refused: Section p▌liée` |
| DeleteSurrounding | Paragraph | refused | demo/syntaxe.md | Plain | 27 | `` `a -> b` s'affiche : Paris -> Lisbonne. `` | `a -> b s'affiche : Paris → ▌Lisbonne.` | `a -> b s'affiche : Paris →▌isbonne.` | `refused: a -> b s'affiche : Paris → ▌Lisbonne.` |
| DeleteSurrounding | Paragraph | refused | demo/liste-de-lecture.md | Italic | 14 | `*Les Misérables* a pris tout le mois de mai, et l'a mérité.` | `Les Misérables▌ a pris tout le mois de mai, et l'a mérité.` | `Les Misérable▌a pris tout le mois de mai, et l'a mérité.` | `refused: Les Misérables▌ a pris tout le mois de mai, et l'a mérité.` |
| DeleteSurrounding | Paragraph | refused | demo/syntaxe.md | Bold | 77 | `` …*gras**, `*italique*` donne *italique*, `***les deux***` donne ***les deux*** et `~~barré~… `` | `…donne italique, ***les deux*** donne les deux▌ et ~~barré~~ donne barré.` | `… donne italique, ***les deux*** donne les deu▌et ~~barré~~ donne barré.` | `refused: …donne italique, ***les deux*** donne les deux▌ et ~~barré~~ donne barré.` |
| DeleteSurrounding | Title | refused | gen/titles-quotes-callouts.md | Style | 9 | `Niveau 5 :hl[sur]` | `Niveau 5 ▌sur` | `Niveau 5▌ur` | `refused: Niveau 5 ▌sur` |
| DeleteSurrounding | Title | refused | gen/titles-quotes-callouts.md | Bold | 9 | `Niveau 1 **gras**` | `Niveau 1 ▌gras` | `Niveau 1▌ras` | `refused: Niveau 1 ▌gras` |
| DeleteSurrounding | Quote | refused | gen/seeded-1.md | Style | 9 | `Citation :red[port]` | `Citation ▌port` | `Citation▌ort` | `refused: Citation ▌port` |
| DeleteSurrounding | ListBullet | refused | gen/seeded-2.md | Italic | 5 | `Sous *matin*` | `Sous ▌matin` | `Sous▌atin` | `refused: Sous ▌matin` |
| DeleteSurrounding | ListBullet | refused | demo/syntaxe.md | Plain | 2 | `du **texte**,` | `du▌ texte,` | `d▌texte,` | `refused: du▌ texte,` |
| DeleteSurrounding | ListBullet | refused | gen/seeded-2.md | Strike | 5 | `Sous ~~billet~~` | `Sous ▌billet` | `Sous▌illet` | `refused: Sous ▌billet` |
| DeleteSurrounding | ListNumbered | refused | gen/lists-details-code.md | Plain | 7 | `Premier **un**` | `Premier▌ un` | `Premie▌un` | `refused: Premier▌ un` |
| DeleteSurrounding | ListNumbered | refused | gen/lists-details-code.md | Italic | 9 | `Deuxième *parenthèse*` | `Deuxième ▌parenthèse` | `Deuxième▌arenthèse` | `refused: Deuxième ▌parenthèse` |
| DeleteSurrounding | ListNumbered | refused | demo/monte-cristo.md | Plain | 18 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego → ▌le comte de Morcerf` | `Fernand Mondego →▌e comte de Morcerf` | `refused: Fernand Mondego → ▌le comte de Morcerf` |
| DeleteSurrounding | ListCheckbox | refused | gen/lists-details-code.md | Strike | 12 | `Case cochée ~~finie~~` | `Case cochée ▌finie` | `Case cochée▌inie` | `refused: Case cochée ▌finie` |
| DeleteSurrounding | ListCheckbox | refused | gen/lists-details-code.md | Plain | 9 | `Case vide :u[important]` | `Case vide▌ important` | `Case vid▌important` | `refused: Case vide▌ important` |

## Part B — Real Pane (`TestScene`)

### Agreement (sampled pure plays on `lisbonne-valise.md` & `lisbonne-budget.md`)

- Sampled plays: 40
- Matched pure outcome: 40
- `pane-differs`: 0

### Borders between blocks (`lisbonne-valise.md` & `lisbonne-budget.md`)

| Border play | Holes (`refused`) / Plays |
|---|---:|
| BorderBackspace | 20/20 |
| BorderDelete | 19/19 |
| BorderDown | 13/32 |
| BorderLeft | 20/20 |
| BorderRight | 19/19 |
| BorderUp | 12/32 |

Shortest border hole examples:

- BorderBackspace | demo/lisbonne-budget.md | Paragraph | `Le voyage coûte 955 €, soit 477,50 …` | nothing changed
- BorderBackspace | demo/lisbonne-budget.md | Paragraph | `Retour au point de départ :` | nothing changed
- BorderBackspace | demo/lisbonne-valise.md | CalloutBody | `Un billet de 24 heures, environ 7 €…` | nothing changed
- BorderBackspace | demo/lisbonne-valise.md | ListCheckbox | `Adaptateur : inutile, prises europé…` | nothing changed
- BorderBackspace | demo/lisbonne-valise.md | ListCheckbox | `Billets, dans l'appli de la compagn…` | nothing changed
- BorderBackspace | demo/lisbonne-valise.md | ListCheckbox | `Carte d'identité` | nothing changed
- BorderBackspace | demo/lisbonne-valise.md | ListCheckbox | `Carte européenne d'assurance maladie` | nothing changed
- BorderBackspace | demo/lisbonne-valise.md | ListCheckbox | `Chargeur et batterie externe` | nothing changed
- BorderBackspace | demo/lisbonne-valise.md | ListCheckbox | `Des chaussures de marche` | nothing changed
- BorderBackspace | demo/lisbonne-valise.md | ListCheckbox | `Imprimer la réservation de l'hôtel` | nothing changed
- BorderBackspace | demo/lisbonne-valise.md | ListCheckbox | `Un imperméable qui se plie` | nothing changed
- BorderBackspace | demo/lisbonne-valise.md | ListCheckbox | `Un livre pour l'avion` | nothing changed
- BorderBackspace | demo/lisbonne-valise.md | ListCheckbox | `Un maillot, au cas où` | nothing changed
- BorderBackspace | demo/lisbonne-valise.md | ListCheckbox | `Un pull léger : il fait 15 à 18 °C …` | nothing changed
- BorderBackspace | demo/lisbonne-valise.md | ListCheckbox | `avec de bonnes semelles : les pavés…` | nothing changed

