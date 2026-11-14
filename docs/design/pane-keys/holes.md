# Pane Key Bench — Baseline Holes

- Notes: 20 (14 demo + 6 generated)
- Targets: 662
- Carets played: 17142/17142
- Pure plays: 422317
- Pure holes: 89
- Stale results: 0

Classes: `ok` = matched expected text, caret, and invariants; `refused` = rejected edit / blocked cursor move; `rawmark` = leaked source syntax or error chip in shown text; `wrong` = mutated text/caret differently from expected; `exception` = threw; `stale` = writer/bench mismatch (bug if non-zero).

## Table 1 — Kind × Edit Key (`holes/plays`)

| Kind | Backspace | Delete | Letter | Punct | Paste2 | Cut1 | Replace | Total |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Paragraph | 0/6635 | 0/6635 | 0/6724 | 16/114308 | 0/6724 | 0/6635 | 0/6635 | 16/154296 |
| Title | 0/1148 | 0/1148 | 0/1228 | 0/20876 | 0/1228 | 0/1148 | 0/1148 | 0/27924 |
| Quote | 0/422 | 0/422 | 0/433 | 0/7361 | 0/433 | 0/422 | 0/422 | 0/9915 |
| CalloutTitle | 0/153 | 0/153 | 0/171 | 0/2907 | 0/171 | 0/153 | 0/153 | 0/3861 |
| CalloutBody | 0/1093 | 0/1093 | 0/1111 | 0/18887 | 0/1111 | 0/1093 | 0/1093 | 0/25481 |
| ListBullet | 1/1212 | 1/1212 | 0/1249 | 0/21233 | 0/1249 | 1/1212 | 0/1212 | 3/28579 |
| ListNumbered | 0/750 | 0/750 | 0/770 | 0/13090 | 0/770 | 0/750 | 0/750 | 0/17630 |
| ListCheckbox | 0/816 | 0/816 | 0/844 | 0/14348 | 0/844 | 0/816 | 0/816 | 0/19300 |
| DetailsLabel | 0/199 | 0/199 | 0/209 | 0/3553 | 0/209 | 0/199 | 0/199 | 0/4767 |
| Code | 0/494 | 0/494 | 0/500 | 0/8500 | 0/500 | 0/494 | 0/494 | 0/11476 |
| TableHeader | 1/394 | 1/394 | 1/451 | 18/7667 | 1/451 | 1/394 | 1/394 | 24/10145 |
| TableCell | 1/3085 | 1/3085 | 1/3364 | 40/57188 | 1/3364 | 1/3085 | 1/3085 | 46/76256 |
| TableCaption | 0/79 | 0/79 | 0/88 | 0/1496 | 0/88 | 0/79 | 0/79 | 0/1988 |
| **Total** | **3/16480** | **3/16480** | **2/17142** | **74/291414** | **2/17142** | **3/16480** | **2/16480** | **89/391618** |

## Table 2 — Kind × Navigation & Phone IME Key (`holes/plays`)

| Kind | Left | Right | Composing | Commit | Autocorrect | DeleteSurrounding | Total |
|---|---:|---:|---:|---:|---:|---:|---:|
| Paragraph | 0/6635 | 0/6635 | 0/436 | 0/436 | 0/202 | 0/258 | 0/14602 |
| Title | 0/1148 | 0/1148 | 0/395 | 0/395 | 0/283 | 0/236 | 0/3605 |
| Quote | 0/422 | 0/422 | 0/51 | 0/51 | 0/28 | 0/30 | 0/1004 |
| CalloutTitle | 0/153 | 0/153 | 0/62 | 0/62 | 0/41 | 0/33 | 0/504 |
| CalloutBody | 0/1093 | 0/1093 | 0/86 | 0/86 | 0/38 | 0/51 | 0/2447 |
| ListBullet | 0/1212 | 0/1212 | 0/181 | 0/181 | 0/108 | 0/108 | 0/3002 |
| ListNumbered | 0/750 | 0/750 | 0/100 | 0/100 | 0/61 | 0/60 | 0/1821 |
| ListCheckbox | 0/816 | 0/816 | 0/140 | 0/140 | 0/92 | 0/84 | 0/2088 |
| DetailsLabel | 0/199 | 0/199 | 0/46 | 0/46 | 0/32 | 0/27 | 0/549 |
| Code | 0/494 | 0/494 | 0/30 | 0/30 | 0/11 | 0/18 | 0/1077 |
| TableHeader | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 |
| TableCell | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 |
| TableCaption | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 |
| **Total** | **0/12922** | **0/12922** | **0/1527** | **0/1527** | **0/896** | **0/905** | **0/30699** |

## Table 3 — Class × Key

| Class | Backspace | Delete | Letter | Punct | Paste2 | Cut1 | Replace | Left | Right | Composing | Commit | Autocorrect | DeleteSurrounding | Total |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| ok | 16477 | 16477 | 17140 | 291340 | 17140 | 16477 | 16478 | 12922 | 12922 | 1527 | 1527 | 896 | 905 | 422228 |
| refused | 1 | 1 | 0 | 38 | 0 | 1 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 41 |
| rawmark | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| wrong | 2 | 2 | 2 | 36 | 2 | 2 | 2 | 0 | 0 | 0 | 0 | 0 | 0 | 48 |
| exception | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| stale | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| **Total holes** | **3** | **3** | **2** | **74** | **2** | **3** | **2** | **0** | **0** | **0** | **0** | **0** | **0** | **89** |
| **Total plays** | **16480** | **16480** | **17142** | **291414** | **17142** | **16480** | **16480** | **12922** | **12922** | **1527** | **1527** | **896** | **905** | **422317** |

## Table 4 — Mark at Caret × Key (`holes/plays`)

| Mark | Backspace | Delete | Letter | Punct | Paste2 | Cut1 | Replace | Left | Right | Composing | Commit | Autocorrect | DeleteSurrounding | Total |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Plain | 0/11107 | 0/11110 | 0/11386 | 0/193562 | 0/11386 | 0/11110 | 0/11110 | 0/11107 | 0/11110 | 0/1344 | 0/1344 | 0/804 | 0/801 | 0/287281 |
| Bold | 1/361 | 1/372 | 0/376 | 0/6392 | 0/376 | 1/372 | 0/372 | 0/361 | 0/372 | 0/39 | 0/39 | 0/19 | 0/20 | 3/9471 |
| Italic | 0/252 | 0/249 | 0/256 | 0/4352 | 0/256 | 0/249 | 0/249 | 0/252 | 0/249 | 0/31 | 0/31 | 0/19 | 0/20 | 0/6465 |
| Strike | 0/78 | 0/78 | 0/81 | 0/1377 | 0/81 | 0/78 | 0/78 | 0/78 | 0/78 | 0/14 | 0/14 | 0/8 | 0/8 | 0/2051 |
| InlineCode | 0/273 | 0/275 | 0/279 | 0/4743 | 0/279 | 0/275 | 0/275 | 0/273 | 0/275 | 0/23 | 0/23 | 0/11 | 0/13 | 0/7017 |
| Style | 0/161 | 0/155 | 0/161 | 0/2737 | 0/161 | 0/155 | 0/155 | 0/161 | 0/155 | 0/20 | 0/20 | 0/17 | 0/14 | 0/4072 |
| Link | 0/108 | 0/107 | 0/109 | 0/1853 | 0/109 | 0/107 | 0/107 | 0/108 | 0/107 | 0/9 | 0/9 | 0/7 | 0/6 | 0/2746 |
| Value | 0/80 | 0/74 | 0/83 | 16/1411 | 0/83 | 0/74 | 0/74 | 0/80 | 0/74 | 0/16 | 0/16 | 0/0 | 0/4 | 16/2069 |
| Chip | 0/8 | 0/8 | 0/8 | 0/136 | 0/8 | 0/8 | 0/8 | 0/8 | 0/8 | 0/1 | 0/1 | 0/0 | 0/1 | 0/203 |
| CodeBlock | 0/494 | 0/494 | 0/500 | 0/8500 | 0/500 | 0/494 | 0/494 | 0/494 | 0/494 | 0/30 | 0/30 | 0/11 | 0/18 | 0/12553 |
| TableSource | 2/3558 | 2/3558 | 2/3903 | 58/66351 | 2/3903 | 2/3558 | 2/3558 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 70/88389 |
| **Total** | **3/16480** | **3/16480** | **2/17142** | **74/291414** | **2/17142** | **3/16480** | **2/16480** | **0/12922** | **0/12922** | **0/1527** | **0/1527** | **0/896** | **0/905** | **89/422317** |

## Most Frequent Hole Shapes

| # | Count | Shape (`class | kind | key | mark | pos`) |
|---:|---:|---|
| 1 | 14 | `` refused \| TableCell \| Punct(`) \| TableSource \| middle `` |
| 2 | 4 | `` refused \| TableCell \| Punct(`) \| TableSource \| end `` |
| 3 | 4 | `` refused \| TableCell \| Punct(`) \| TableSource \| start `` |
| 4 | 2 | `wrong \| TableCell \| Punct(\) \| TableSource \| middle` |
| 5 | 2 | `wrong \| TableHeader \| Punct(\) \| TableSource \| middle` |
| 6 | 1 | `refused \| ListBullet \| Backspace \| Bold \| middle` |
| 7 | 1 | `refused \| ListBullet \| Cut1 \| Bold \| start` |
| 8 | 1 | `refused \| ListBullet \| Delete \| Bold \| start` |
| 9 | 1 | `refused \| Paragraph \| Punct(#) \| Value \| middle` |
| 10 | 1 | `refused \| Paragraph \| Punct($) \| Value \| middle` |
| 11 | 1 | `refused \| Paragraph \| Punct(() \| Value \| middle` |
| 12 | 1 | `refused \| Paragraph \| Punct()) \| Value \| middle` |
| 13 | 1 | `refused \| Paragraph \| Punct(-) \| Value \| middle` |
| 14 | 1 | `refused \| Paragraph \| Punct(:) \| Value \| middle` |
| 15 | 1 | `refused \| Paragraph \| Punct(>) \| Value \| middle` |

## Table 5 — Shortest Examples per Non-Empty Cell (up to 3)

The caret is drawn as ▌. Source = the source of the block (of the cell, for a table) the key was played in, line ends as ⏎. Mark = what is at the caret. A text longer than 90 characters is cut to a window around the caret.

| Key | Kind | Class | Note | Mark | Caret | Source | Shown | Expected | Got |
|---|---|---|---|---|---:|---|---|---|---|
| Backspace | ListBullet | refused | demo/atlas-suivi.md | Bold | 1 | `**3 septembre** : une seule base de code pour iPhone et Android.` | `3▌ septembre : une seule base de code pour iPhone et Android.` | `▌ septembre : une seule base de code pour iPhone et Android.` | `refused: 3▌ septembre : une seule base de code pour iPhone et Android.` |
| Backspace | TableHeader | wrong | gen/tables.md | TableSource | 3 | `P \\| U` | `P \▌\| U` | `P ▌\| U` | `P \▌\| U` |
| Backspace | TableCell | wrong | gen/tables.md | TableSource | 3 | `3 \\| 5` | `3 \▌\| 5` | `3 ▌\| 5` | `3 \▌\| 5` |
| Delete | ListBullet | refused | demo/atlas-suivi.md | Bold | 0 | `**3 septembre** : une seule base de code pour iPhone et Android.` | `▌3 septembre : une seule base de code pour iPhone et Android.` | `▌ septembre : une seule base de code pour iPhone et Android.` | `refused: ▌3 septembre : une seule base de code pour iPhone et Android.` |
| Delete | TableHeader | wrong | gen/tables.md | TableSource | 2 | `P \\| U` | `P ▌\\| U` | `P ▌\| U` | `P ▌\\| U` |
| Delete | TableCell | wrong | gen/tables.md | TableSource | 2 | `3 \\| 5` | `3 ▌\\| 5` | `3 ▌\| 5` | `3 ▌\\| 5` |
| Letter | TableHeader | wrong | gen/tables.md | TableSource | 3 | `P \\| U` | `P \▌\| U` | `P \x▌\| U` | `P \▌x\\| U` |
| Letter | TableCell | wrong | gen/tables.md | TableSource | 3 | `3 \\| 5` | `3 \▌\| 5` | `3 \x▌\| 5` | `3 \▌x\\| 5` |
| Punct(`#`) | Paragraph | refused | gen/inline-and-values.md | Value | 16 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a123▌*fin* 👍.` | `Adjacence : a123#▌*fin* 👍.` | `refused: Adjacence : a123▌*fin* 👍.` |
| Punct(`$`) | Paragraph | refused | gen/inline-and-values.md | Value | 16 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a123▌*fin* 👍.` | `Adjacence : a123$▌*fin* 👍.` | `refused: Adjacence : a123▌*fin* 👍.` |
| Punct(`(`) | Paragraph | refused | gen/inline-and-values.md | Value | 16 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a123▌*fin* 👍.` | `Adjacence : a123(▌*fin* 👍.` | `refused: Adjacence : a123▌*fin* 👍.` |
| Punct(`\`) | TableHeader | wrong | gen/tables.md | TableSource | 2 | `P \\| U` | `P ▌\\| U` | `P \▌\\| U` | `P ▌\\\\| U` |
| Punct(`#`) | TableHeader | wrong | gen/tables.md | TableSource | 3 | `P \\| U` | `P \▌\| U` | `P \#▌\| U` | `P \▌#\\| U` |
| Punct(`$`) | TableHeader | wrong | gen/tables.md | TableSource | 3 | `P \\| U` | `P \▌\| U` | `P \$▌\| U` | `P \▌$\\| U` |
| Punct(`` ` ``) | TableCell | refused | gen/tables.md | TableSource | 0 | `5` | `▌5` | `` `▌5 `` | `refused: ▌5` |
| Punct(`` ` ``) | TableCell | refused | gen/tables.md | TableSource | 1 | `5` | `5▌` | `` 5`▌ `` | `refused: 5▌` |
| Punct(`` ` ``) | TableCell | refused | gen/tables.md | TableSource | 0 | `Café` | `▌Café` | `` `▌Café `` | `refused: ▌Café` |
| Paste2 | TableHeader | wrong | gen/tables.md | TableSource | 3 | `P \\| U` | `P \▌\| U` | `P \xy▌\| U` | `P \▌xy\\| U` |
| Paste2 | TableCell | wrong | gen/tables.md | TableSource | 3 | `3 \\| 5` | `3 \▌\| 5` | `3 \xy▌\| 5` | `3 \▌xy\\| 5` |
| Cut1 | ListBullet | refused | demo/atlas-suivi.md | Bold | 0 | `**3 septembre** : une seule base de code pour iPhone et Android.` | `▌3 septembre : une seule base de code pour iPhone et Android.` | `▌ septembre : une seule base de code pour iPhone et Android.` | `refused: ▌3 septembre : une seule base de code pour iPhone et Android.` |
| Cut1 | TableHeader | wrong | gen/tables.md | TableSource | 2 | `P \\| U` | `P ▌\\| U` | `P ▌\| U` | `P ▌\\| U` |
| Cut1 | TableCell | wrong | gen/tables.md | TableSource | 2 | `3 \\| 5` | `3 ▌\\| 5` | `3 ▌\| 5` | `3 ▌\\| 5` |
| Replace | TableHeader | wrong | gen/tables.md | TableSource | 2 | `P \\| U` | `P ▌\\| U` | `P ab▌\| U` | `P ▌ab\\| U` |
| Replace | TableCell | wrong | gen/tables.md | TableSource | 2 | `3 \\| 5` | `3 ▌\\| 5` | `3 ab▌\| 5` | `3 ▌ab\\| 5` |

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

