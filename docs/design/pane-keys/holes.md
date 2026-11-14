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

| Key | Kind | Class | Note | Caret | Punct | Before | Expected | Actual |
|---|---|---|---|---:|---|---|---|---|
| Backspace | Paragraph | refused | gen/inline-and-values.md | 17 | - | `Adjacence : a123*fin* 👍.` | `Adjacence : a123fin* 👍.` | `Adjacence : a123*fin* 👍.` |
| Backspace | Paragraph | refused | demo/syntaxe.md | 25 | - | `a -> b s'affiche : Paris → Lisbonne.` | `a -> b s'affiche : Paris→ Lisbonne.` | `a -> b s'affiche : Paris → Lisbonne.` |
| Backspace | Paragraph | refused | demo/syntaxe.md | 27 | - | `a -> b s'affiche : Paris → Lisbonne.` | `a -> b s'affiche : Paris →Lisbonne.` | `a -> b s'affiche : Paris → Lisbonne.` |
| Backspace | Title | refused | gen/titles-quotes-callouts.md | 9 | - | `Niveau 5 sur` | `Niveau 5sur` | `Niveau 5 sur` |
| Backspace | Title | refused | gen/titles-quotes-callouts.md | 9 | - | `Niveau 1 gras` | `Niveau 1gras` | `Niveau 1 gras` |
| Backspace | Title | refused | gen/titles-quotes-callouts.md | 9 | - | `Niveau 3 barré` | `Niveau 3barré` | `Niveau 3 barré` |
| Backspace | Quote | refused | gen/seeded-1.md | 9 | - | `Citation port` | `Citationport` | `Citation port` |
| Backspace | Quote | refused | gen/seeded-1.md | 9 | - | `Citation train` | `Citationtrain` | `Citation train` |
| Backspace | Quote | refused | gen/titles-quotes-callouts.md | 41 | - | `Première ligne citée\nDeuxième ligne avec g…` | `Première ligne citée\nDeuxième ligne avecgr…` | `Première ligne citée\nDeuxième ligne avec g…` |
| Backspace | CalloutTitle | refused | gen/titles-quotes-callouts.md | 10 | - | `Attention marquée` | `Attentionmarquée` | `Attention marquée` |
| Backspace | CalloutBody | refused | gen/titles-quotes-callouts.md | 9 | - | `Vérifier le point avant départ.` | `Vérifierle point avant départ.` | `Vérifier le point avant départ.` |
| Backspace | CalloutBody | refused | gen/titles-quotes-callouts.md | 24 | - | `Une ligne d'astuce avec italique et 250.\nD…` | `Une ligne d'astuce avecitalique et 250.\nDe…` | `Une ligne d'astuce avec italique et 250.\nD…` |
| Backspace | CalloutBody | refused | gen/titles-quotes-callouts.md | 33 | - | `Une ligne d'astuce avec italique et 250.\nD…` | `Une ligne d'astuce avec italiqueet 250.\nDe…` | `Une ligne d'astuce avec italique et 250.\nD…` |
| Backspace | ListBullet | refused | demo/syntaxe.md | 3 | - | `du texte,` | `dutexte,` | `du texte,` |
| Backspace | ListBullet | refused | gen/seeded-2.md | 5 | - | `Sous matin` | `Sousmatin` | `Sous matin` |
| Backspace | ListBullet | refused | gen/seeded-2.md | 5 | - | `Sous billet` | `Sousbillet` | `Sous billet` |
| Backspace | ListNumbered | refused | gen/lists-details-code.md | 8 | - | `Premier un` | `Premierun` | `Premier un` |
| Backspace | ListNumbered | refused | gen/lists-details-code.md | 9 | - | `Deuxième parenthèse` | `Deuxièmeparenthèse` | `Deuxième parenthèse` |
| Backspace | ListNumbered | refused | demo/monte-cristo.md | 16 | - | `Fernand Mondego → le comte de Morcerf` | `Fernand Mondego→ le comte de Morcerf` | `Fernand Mondego → le comte de Morcerf` |
| Backspace | ListCheckbox | refused | gen/lists-details-code.md | 12 | - | `Case cochée finie` | `Case cochéefinie` | `Case cochée finie` |
| Backspace | ListCheckbox | refused | gen/lists-details-code.md | 10 | - | `Case vide important` | `Case videimportant` | `Case vide important` |
| Backspace | ListCheckbox | refused | demo/atlas-reunion.md | 24 | - | `Réserver la salle du 24 la réunion se fera …` | `Réserver la salle du 24la réunion se fera e…` | `Réserver la salle du 24 la réunion se fera …` |
| Backspace | DetailsLabel | refused | gen/lists-details-code.md | 8 | - | `Section pliée` | `Sectionpliée` | `Section pliée` |
| Backspace | TableHeader | wrong | gen/tables.md | 3 | - | `P \\| U` | `P \| U` | `P \\| U` |
| Backspace | TableCell | wrong | gen/tables.md | 3 | - | `3 \\| 5` | `3 \| 5` | `3 \\| 5` |
| Delete | Paragraph | refused | gen/inline-and-values.md | 16 | - | `Adjacence : a123*fin* 👍.` | `Adjacence : a123fin* 👍.` | `Adjacence : a123*fin* 👍.` |
| Delete | Paragraph | refused | demo/syntaxe.md | 24 | - | `a -> b s'affiche : Paris → Lisbonne.` | `a -> b s'affiche : Paris→ Lisbonne.` | `a -> b s'affiche : Paris → Lisbonne.` |
| Delete | Paragraph | refused | demo/syntaxe.md | 26 | - | `a -> b s'affiche : Paris → Lisbonne.` | `a -> b s'affiche : Paris →Lisbonne.` | `a -> b s'affiche : Paris → Lisbonne.` |
| Delete | Title | refused | gen/titles-quotes-callouts.md | 8 | - | `Niveau 5 sur` | `Niveau 5sur` | `Niveau 5 sur` |
| Delete | Title | refused | gen/titles-quotes-callouts.md | 8 | - | `Niveau 1 gras` | `Niveau 1gras` | `Niveau 1 gras` |
| Delete | Title | refused | gen/titles-quotes-callouts.md | 8 | - | `Niveau 3 barré` | `Niveau 3barré` | `Niveau 3 barré` |
| Delete | Quote | refused | gen/seeded-1.md | 8 | - | `Citation port` | `Citationport` | `Citation port` |
| Delete | Quote | refused | gen/seeded-1.md | 8 | - | `Citation train` | `Citationtrain` | `Citation train` |
| Delete | Quote | refused | gen/titles-quotes-callouts.md | 40 | - | `Première ligne citée\nDeuxième ligne avec g…` | `Première ligne citée\nDeuxième ligne avecgr…` | `Première ligne citée\nDeuxième ligne avec g…` |
| Delete | CalloutTitle | refused | gen/titles-quotes-callouts.md | 9 | - | `Attention marquée` | `Attentionmarquée` | `Attention marquée` |
| Delete | CalloutBody | refused | gen/titles-quotes-callouts.md | 8 | - | `Vérifier le point avant départ.` | `Vérifierle point avant départ.` | `Vérifier le point avant départ.` |
| Delete | CalloutBody | refused | gen/titles-quotes-callouts.md | 23 | - | `Une ligne d'astuce avec italique et 250.\nD…` | `Une ligne d'astuce avecitalique et 250.\nDe…` | `Une ligne d'astuce avec italique et 250.\nD…` |
| Delete | CalloutBody | refused | gen/titles-quotes-callouts.md | 32 | - | `Une ligne d'astuce avec italique et 250.\nD…` | `Une ligne d'astuce avec italiqueet 250.\nDe…` | `Une ligne d'astuce avec italique et 250.\nD…` |
| Delete | ListBullet | refused | demo/syntaxe.md | 2 | - | `du texte,` | `dutexte,` | `du texte,` |
| Delete | ListBullet | refused | gen/seeded-2.md | 4 | - | `Sous matin` | `Sousmatin` | `Sous matin` |
| Delete | ListBullet | refused | gen/seeded-2.md | 4 | - | `Sous billet` | `Sousbillet` | `Sous billet` |
| Delete | ListNumbered | refused | gen/lists-details-code.md | 7 | - | `Premier un` | `Premierun` | `Premier un` |
| Delete | ListNumbered | refused | gen/lists-details-code.md | 8 | - | `Deuxième parenthèse` | `Deuxièmeparenthèse` | `Deuxième parenthèse` |
| Delete | ListNumbered | refused | demo/monte-cristo.md | 15 | - | `Fernand Mondego → le comte de Morcerf` | `Fernand Mondego→ le comte de Morcerf` | `Fernand Mondego → le comte de Morcerf` |
| Delete | ListCheckbox | refused | gen/lists-details-code.md | 11 | - | `Case cochée finie` | `Case cochéefinie` | `Case cochée finie` |
| Delete | ListCheckbox | refused | gen/lists-details-code.md | 9 | - | `Case vide important` | `Case videimportant` | `Case vide important` |
| Delete | ListCheckbox | refused | demo/atlas-reunion.md | 23 | - | `Réserver la salle du 24 la réunion se fera …` | `Réserver la salle du 24la réunion se fera e…` | `Réserver la salle du 24 la réunion se fera …` |
| Delete | DetailsLabel | refused | gen/lists-details-code.md | 7 | - | `Section pliée` | `Sectionpliée` | `Section pliée` |
| Delete | TableHeader | wrong | gen/tables.md | 2 | - | `P \\| U` | `P \| U` | `P \\| U` |
| Delete | TableCell | wrong | gen/tables.md | 2 | - | `3 \\| 5` | `3 \| 5` | `3 \\| 5` |
| Letter | Paragraph | refused | gen/lists-details-code.md | 19 | - | `Texte dedans avec 4.` | `Texte dedans avec 4x.` | `Texte dedans avec 4.` |
| Letter | Paragraph | refused | gen/lists-details-code.md | 20 | - | `Texte dedans avec 4.` | `Texte dedans avec 4.x` | `Texte dedans avec 4.` |
| Letter | Paragraph | refused | gen/inline-and-values.md | 15 | - | `Adjacence : a123*fin* 👍.` | `Adjacence : a12x3*fin* 👍.` | `Adjacence : a123*fin* 👍.` |
| Letter | Title | refused | gen/seeded-2.md | 6 | - | `mer 12 mer ` | `mer 12x mer ` | `mer 12 mer ` |
| Letter | Title | refused | gen/titles-quotes-callouts.md | 9 | - | `Niveau 5 sur` | `Niveau 5 xsur` | `Niveau 5 sur` |
| Letter | Title | refused | gen/titles-quotes-callouts.md | 9 | - | `Niveau 1 gras` | `Niveau 1 xgras` | `Niveau 1 gras` |
| Letter | Quote | refused | gen/seeded-2.md | 11 | - | `Citation 12` | `Citation 12x` | `Citation 12` |
| Letter | Quote | refused | gen/seeded-1.md | 9 | - | `Citation port` | `Citation xport` | `Citation port` |
| Letter | Quote | refused | gen/seeded-1.md | 9 | - | `Citation train` | `Citation xtrain` | `Citation train` |
| Letter | CalloutTitle | refused | gen/titles-quotes-callouts.md | 10 | - | `Attention marquée` | `Attention xmarquée` | `Attention marquée` |
| Letter | CalloutBody | refused | gen/titles-quotes-callouts.md | 9 | - | `Vérifier le point avant départ.` | `Vérifier xle point avant départ.` | `Vérifier le point avant départ.` |
| Letter | CalloutBody | refused | gen/titles-quotes-callouts.md | 24 | - | `Une ligne d'astuce avec italique et 250.\nD…` | `Une ligne d'astuce avec xitalique et 250.\n…` | `Une ligne d'astuce avec italique et 250.\nD…` |
| Letter | CalloutBody | refused | gen/titles-quotes-callouts.md | 39 | - | `Une ligne d'astuce avec italique et 250.\nD…` | `Une ligne d'astuce avec italique et 250x.\n…` | `Une ligne d'astuce avec italique et 250.\nD…` |
| Letter | ListBullet | refused | demo/syntaxe.md | 3 | - | `du texte,` | `du xtexte,` | `du texte,` |
| Letter | ListBullet | refused | gen/seeded-2.md | 5 | - | `Sous matin` | `Sous xmatin` | `Sous matin` |
| Letter | ListBullet | refused | gen/seeded-1.md | 10 | - | `Élément 11` | `Élément 11x` | `Élément 11` |
| Letter | ListNumbered | refused | gen/lists-details-code.md | 8 | - | `Premier un` | `Premier xun` | `Premier un` |
| Letter | ListNumbered | refused | gen/lists-details-code.md | 11 | - | `Troisième 4` | `Troisième 4x` | `Troisième 4` |
| Letter | ListNumbered | refused | gen/lists-details-code.md | 9 | - | `Deuxième parenthèse` | `Deuxième xparenthèse` | `Deuxième parenthèse` |
| Letter | ListCheckbox | refused | gen/lists-details-code.md | 12 | - | `Case cochée finie` | `Case cochée xfinie` | `Case cochée finie` |
| Letter | ListCheckbox | refused | gen/lists-details-code.md | 10 | - | `Case vide important` | `Case vide ximportant` | `Case vide important` |
| Letter | DetailsLabel | refused | gen/lists-details-code.md | 8 | - | `Section pliée` | `Section xpliée` | `Section pliée` |
| Letter | TableHeader | wrong | gen/tables.md | 3 | - | `P \\| U` | `P \x\| U` | `P \x\\| U` |
| Letter | TableCell | wrong | gen/tables.md | 3 | - | `3 \\| 5` | `3 \x\| 5` | `3 \x\\| 5` |
| Punct | Paragraph | refused | gen/inline-and-values.md | 16 | `#` | `Adjacence : a123*fin* 👍.` | `Adjacence : a123#*fin* 👍.` | `Adjacence : a123*fin* 👍.` |
| Punct | Paragraph | refused | gen/inline-and-values.md | 16 | `$` | `Adjacence : a123*fin* 👍.` | `Adjacence : a123$*fin* 👍.` | `Adjacence : a123*fin* 👍.` |
| Punct | Paragraph | refused | gen/inline-and-values.md | 16 | `(` | `Adjacence : a123*fin* 👍.` | `Adjacence : a123(*fin* 👍.` | `Adjacence : a123*fin* 👍.` |
| Punct | Title | refused | gen/titles-quotes-callouts.md | 9 | `:` | `Niveau 5 sur` | `Niveau 5 :sur` | `Niveau 5 sur` |
| Punct | Title | refused | gen/titles-quotes-callouts.md | 9 | `\` | `Niveau 5 sur` | `Niveau 5 \sur` | `Niveau 5 sur` |
| Punct | Title | refused | gen/titles-quotes-callouts.md | 10 | `` ` `` | `Niveau 4 code` | `` Niveau 4 c`ode `` | `Niveau 4 code` |
| Punct | Quote | refused | gen/seeded-1.md | 9 | `:` | `Citation port` | `Citation :port` | `Citation port` |
| Punct | Quote | refused | gen/seeded-1.md | 9 | `\` | `Citation port` | `Citation \port` | `Citation port` |
| Punct | Quote | refused | gen/seeded-1.md | 9 | `:` | `Citation train` | `Citation :train` | `Citation train` |
| Punct | CalloutTitle | refused | gen/titles-quotes-callouts.md | 17 | `(` | `Attention marquée` | `Attention marquée(` | `Attention marquée` |
| Punct | CalloutTitle | refused | gen/titles-quotes-callouts.md | 17 | `[` | `Attention marquée` | `Attention marquée[` | `Attention marquée` |
| Punct | CalloutTitle | refused | gen/titles-quotes-callouts.md | 17 | `{` | `Attention marquée` | `Attention marquée{` | `Attention marquée` |
| Punct | CalloutBody | refused | gen/titles-quotes-callouts.md | 26 | `` ` `` | `Action irréversible avec rm.` | `` Action irréversible avec r`m. `` | `Action irréversible avec rm.` |
| Punct | CalloutBody | refused | gen/titles-quotes-callouts.md | 27 | `` ` `` | `Action irréversible avec rm.` | `` Action irréversible avec rm`. `` | `Action irréversible avec rm.` |
| Punct | CalloutBody | refused | gen/titles-quotes-callouts.md | 9 | `:` | `Vérifier le point avant départ.` | `Vérifier :le point avant départ.` | `Vérifier le point avant départ.` |
| Punct | ListBullet | refused | gen/seeded-1.md | 6 | `` ` `` | `Sous coût` | `` Sous c`oût `` | `Sous coût` |
| Punct | ListBullet | refused | gen/seeded-1.md | 7 | `` ` `` | `Sous coût` | `` Sous co`ût `` | `Sous coût` |
| Punct | ListBullet | refused | gen/seeded-1.md | 8 | `` ` `` | `Sous coût` | `` Sous coû`t `` | `Sous coût` |
| Punct | ListNumbered | refused | gen/lists-details-code.md | 10 | `(` | `Premier un` | `Premier un(` | `Premier un` |
| Punct | ListNumbered | refused | gen/lists-details-code.md | 10 | `[` | `Premier un` | `Premier un[` | `Premier un` |
| Punct | ListNumbered | refused | gen/lists-details-code.md | 10 | `{` | `Premier un` | `Premier un{` | `Premier un` |
| Punct | ListCheckbox | refused | gen/lists-details-code.md | 17 | `(` | `Case cochée finie` | `Case cochée finie(` | `Case cochée finie` |
| Punct | ListCheckbox | refused | gen/lists-details-code.md | 17 | `[` | `Case cochée finie` | `Case cochée finie[` | `Case cochée finie` |
| Punct | ListCheckbox | refused | gen/lists-details-code.md | 17 | `{` | `Case cochée finie` | `Case cochée finie{` | `Case cochée finie` |
| Punct | DetailsLabel | refused | gen/lists-details-code.md | 13 | `(` | `Section pliée` | `Section pliée(` | `Section pliée` |
| Punct | DetailsLabel | refused | gen/lists-details-code.md | 13 | `[` | `Section pliée` | `Section pliée[` | `Section pliée` |
| Punct | DetailsLabel | refused | gen/lists-details-code.md | 13 | `{` | `Section pliée` | `Section pliée{` | `Section pliée` |
| Punct | TableHeader | wrong | gen/tables.md | 3 | `#` | `P \\| U` | `P \#\| U` | `P \#\\| U` |
| Punct | TableHeader | wrong | gen/tables.md | 3 | `$` | `P \\| U` | `P \$\| U` | `P \$\\| U` |
| Punct | TableHeader | wrong | gen/tables.md | 3 | `(` | `P \\| U` | `P \(\| U` | `P \(\\| U` |
| Punct | TableCell | refused | demo/atlas-suivi.md | 0 | `\` | `(empty)` | `\` | `(empty)` |
| Punct | TableCell | refused | demo/atlas-suivi.md | 0 | `\` | `(empty)` | `\` | `(empty)` |
| Punct | TableCell | refused | demo/lisbonne-programme.md | 0 | `\` | `(empty)` | `\` | `(empty)` |
| Paste2 | Paragraph | refused | gen/lists-details-code.md | 19 | - | `Texte dedans avec 4.` | `Texte dedans avec 4xy.` | `Texte dedans avec 4.` |
| Paste2 | Paragraph | refused | gen/lists-details-code.md | 20 | - | `Texte dedans avec 4.` | `Texte dedans avec 4.xy` | `Texte dedans avec 4.` |
| Paste2 | Paragraph | refused | gen/inline-and-values.md | 15 | - | `Adjacence : a123*fin* 👍.` | `Adjacence : a12xy3*fin* 👍.` | `Adjacence : a123*fin* 👍.` |
| Paste2 | Title | refused | gen/seeded-2.md | 6 | - | `mer 12 mer ` | `mer 12xy mer ` | `mer 12 mer ` |
| Paste2 | Title | refused | gen/titles-quotes-callouts.md | 9 | - | `Niveau 5 sur` | `Niveau 5 xysur` | `Niveau 5 sur` |
| Paste2 | Title | refused | gen/titles-quotes-callouts.md | 9 | - | `Niveau 1 gras` | `Niveau 1 xygras` | `Niveau 1 gras` |
| Paste2 | Quote | refused | gen/seeded-2.md | 11 | - | `Citation 12` | `Citation 12xy` | `Citation 12` |
| Paste2 | Quote | refused | gen/seeded-1.md | 9 | - | `Citation port` | `Citation xyport` | `Citation port` |
| Paste2 | Quote | refused | gen/seeded-1.md | 9 | - | `Citation train` | `Citation xytrain` | `Citation train` |
| Paste2 | CalloutTitle | refused | gen/titles-quotes-callouts.md | 10 | - | `Attention marquée` | `Attention xymarquée` | `Attention marquée` |
| Paste2 | CalloutBody | refused | gen/titles-quotes-callouts.md | 9 | - | `Vérifier le point avant départ.` | `Vérifier xyle point avant départ.` | `Vérifier le point avant départ.` |
| Paste2 | CalloutBody | refused | gen/titles-quotes-callouts.md | 24 | - | `Une ligne d'astuce avec italique et 250.\nD…` | `Une ligne d'astuce avec xyitalique et 250.\…` | `Une ligne d'astuce avec italique et 250.\nD…` |
| Paste2 | CalloutBody | refused | gen/titles-quotes-callouts.md | 39 | - | `Une ligne d'astuce avec italique et 250.\nD…` | `Une ligne d'astuce avec italique et 250xy.\…` | `Une ligne d'astuce avec italique et 250.\nD…` |
| Paste2 | ListBullet | refused | demo/syntaxe.md | 3 | - | `du texte,` | `du xytexte,` | `du texte,` |
| Paste2 | ListBullet | refused | gen/seeded-2.md | 5 | - | `Sous matin` | `Sous xymatin` | `Sous matin` |
| Paste2 | ListBullet | refused | gen/seeded-1.md | 10 | - | `Élément 11` | `Élément 11xy` | `Élément 11` |
| Paste2 | ListNumbered | refused | gen/lists-details-code.md | 8 | - | `Premier un` | `Premier xyun` | `Premier un` |
| Paste2 | ListNumbered | refused | gen/lists-details-code.md | 11 | - | `Troisième 4` | `Troisième 4xy` | `Troisième 4` |
| Paste2 | ListNumbered | refused | gen/lists-details-code.md | 9 | - | `Deuxième parenthèse` | `Deuxième xyparenthèse` | `Deuxième parenthèse` |
| Paste2 | ListCheckbox | refused | gen/lists-details-code.md | 12 | - | `Case cochée finie` | `Case cochée xyfinie` | `Case cochée finie` |
| Paste2 | ListCheckbox | refused | gen/lists-details-code.md | 10 | - | `Case vide important` | `Case vide xyimportant` | `Case vide important` |
| Paste2 | DetailsLabel | refused | gen/lists-details-code.md | 8 | - | `Section pliée` | `Section xypliée` | `Section pliée` |
| Paste2 | TableHeader | wrong | gen/tables.md | 3 | - | `P \\| U` | `P \xy\| U` | `P \xy\\| U` |
| Paste2 | TableCell | wrong | gen/tables.md | 3 | - | `3 \\| 5` | `3 \xy\| 5` | `3 \xy\\| 5` |
| Cut1 | Paragraph | refused | gen/inline-and-values.md | 16 | - | `Adjacence : a123*fin* 👍.` | `Adjacence : a123fin* 👍.` | `Adjacence : a123*fin* 👍.` |
| Cut1 | Paragraph | refused | demo/syntaxe.md | 24 | - | `a -> b s'affiche : Paris → Lisbonne.` | `a -> b s'affiche : Paris→ Lisbonne.` | `a -> b s'affiche : Paris → Lisbonne.` |
| Cut1 | Paragraph | refused | demo/syntaxe.md | 26 | - | `a -> b s'affiche : Paris → Lisbonne.` | `a -> b s'affiche : Paris →Lisbonne.` | `a -> b s'affiche : Paris → Lisbonne.` |
| Cut1 | Title | refused | gen/titles-quotes-callouts.md | 8 | - | `Niveau 5 sur` | `Niveau 5sur` | `Niveau 5 sur` |
| Cut1 | Title | refused | gen/titles-quotes-callouts.md | 8 | - | `Niveau 1 gras` | `Niveau 1gras` | `Niveau 1 gras` |
| Cut1 | Title | refused | gen/titles-quotes-callouts.md | 8 | - | `Niveau 3 barré` | `Niveau 3barré` | `Niveau 3 barré` |
| Cut1 | Quote | refused | gen/seeded-1.md | 8 | - | `Citation port` | `Citationport` | `Citation port` |
| Cut1 | Quote | refused | gen/seeded-1.md | 8 | - | `Citation train` | `Citationtrain` | `Citation train` |
| Cut1 | Quote | refused | gen/titles-quotes-callouts.md | 40 | - | `Première ligne citée\nDeuxième ligne avec g…` | `Première ligne citée\nDeuxième ligne avecgr…` | `Première ligne citée\nDeuxième ligne avec g…` |
| Cut1 | CalloutTitle | refused | gen/titles-quotes-callouts.md | 9 | - | `Attention marquée` | `Attentionmarquée` | `Attention marquée` |
| Cut1 | CalloutBody | refused | gen/titles-quotes-callouts.md | 8 | - | `Vérifier le point avant départ.` | `Vérifierle point avant départ.` | `Vérifier le point avant départ.` |
| Cut1 | CalloutBody | refused | gen/titles-quotes-callouts.md | 23 | - | `Une ligne d'astuce avec italique et 250.\nD…` | `Une ligne d'astuce avecitalique et 250.\nDe…` | `Une ligne d'astuce avec italique et 250.\nD…` |
| Cut1 | CalloutBody | refused | gen/titles-quotes-callouts.md | 32 | - | `Une ligne d'astuce avec italique et 250.\nD…` | `Une ligne d'astuce avec italiqueet 250.\nDe…` | `Une ligne d'astuce avec italique et 250.\nD…` |
| Cut1 | ListBullet | refused | demo/syntaxe.md | 2 | - | `du texte,` | `dutexte,` | `du texte,` |
| Cut1 | ListBullet | refused | gen/seeded-2.md | 4 | - | `Sous matin` | `Sousmatin` | `Sous matin` |
| Cut1 | ListBullet | refused | gen/seeded-2.md | 4 | - | `Sous billet` | `Sousbillet` | `Sous billet` |
| Cut1 | ListNumbered | refused | gen/lists-details-code.md | 7 | - | `Premier un` | `Premierun` | `Premier un` |
| Cut1 | ListNumbered | refused | gen/lists-details-code.md | 8 | - | `Deuxième parenthèse` | `Deuxièmeparenthèse` | `Deuxième parenthèse` |
| Cut1 | ListNumbered | refused | demo/monte-cristo.md | 15 | - | `Fernand Mondego → le comte de Morcerf` | `Fernand Mondego→ le comte de Morcerf` | `Fernand Mondego → le comte de Morcerf` |
| Cut1 | ListCheckbox | refused | gen/lists-details-code.md | 11 | - | `Case cochée finie` | `Case cochéefinie` | `Case cochée finie` |
| Cut1 | ListCheckbox | refused | gen/lists-details-code.md | 9 | - | `Case vide important` | `Case videimportant` | `Case vide important` |
| Cut1 | ListCheckbox | refused | demo/atlas-reunion.md | 23 | - | `Réserver la salle du 24 la réunion se fera …` | `Réserver la salle du 24la réunion se fera e…` | `Réserver la salle du 24 la réunion se fera …` |
| Cut1 | DetailsLabel | refused | gen/lists-details-code.md | 7 | - | `Section pliée` | `Sectionpliée` | `Section pliée` |
| Cut1 | TableHeader | wrong | gen/tables.md | 2 | - | `P \\| U` | `P \| U` | `P \\| U` |
| Cut1 | TableCell | wrong | gen/tables.md | 2 | - | `3 \\| 5` | `3 \| 5` | `3 \\| 5` |
| Replace | Paragraph | refused | gen/lists-details-code.md | 19 | - | `Texte dedans avec 4.` | `Texte dedans avec 4ab` | `Texte dedans avec 4.` |
| Replace | Paragraph | refused | gen/inline-and-values.md | 15 | - | `Adjacence : a123*fin* 👍.` | `Adjacence : a12ab*fin* 👍.` | `Adjacence : a123*fin* 👍.` |
| Replace | Paragraph | refused | gen/inline-and-values.md | 16 | - | `Adjacence : a123*fin* 👍.` | `Adjacence : a123abfin* 👍.` | `Adjacence : a123*fin* 👍.` |
| Replace | Title | refused | gen/seeded-2.md | 6 | - | `mer 12 mer ` | `mer 12abmer ` | `mer 12 mer ` |
| Replace | Title | refused | gen/titles-quotes-callouts.md | 8 | - | `Niveau 5 sur` | `Niveau 5absur` | `Niveau 5 sur` |
| Replace | Title | refused | gen/titles-quotes-callouts.md | 9 | - | `Niveau 5 sur` | `Niveau 5 abur` | `Niveau 5 sur` |
| Replace | Quote | refused | gen/seeded-1.md | 8 | - | `Citation port` | `Citationabport` | `Citation port` |
| Replace | Quote | refused | gen/seeded-1.md | 9 | - | `Citation port` | `Citation abort` | `Citation port` |
| Replace | Quote | refused | gen/seeded-1.md | 8 | - | `Citation train` | `Citationabtrain` | `Citation train` |
| Replace | CalloutTitle | refused | gen/titles-quotes-callouts.md | 9 | - | `Attention marquée` | `Attentionabmarquée` | `Attention marquée` |
| Replace | CalloutTitle | refused | gen/titles-quotes-callouts.md | 10 | - | `Attention marquée` | `Attention abarquée` | `Attention marquée` |
| Replace | CalloutBody | refused | gen/titles-quotes-callouts.md | 8 | - | `Vérifier le point avant départ.` | `Vérifierable point avant départ.` | `Vérifier le point avant départ.` |
| Replace | CalloutBody | refused | gen/titles-quotes-callouts.md | 9 | - | `Vérifier le point avant départ.` | `Vérifier abe point avant départ.` | `Vérifier le point avant départ.` |
| Replace | CalloutBody | refused | gen/titles-quotes-callouts.md | 23 | - | `Une ligne d'astuce avec italique et 250.\nD…` | `Une ligne d'astuce avecabitalique et 250.\n…` | `Une ligne d'astuce avec italique et 250.\nD…` |
| Replace | ListBullet | refused | demo/syntaxe.md | 2 | - | `du texte,` | `duabtexte,` | `du texte,` |
| Replace | ListBullet | refused | demo/syntaxe.md | 3 | - | `du texte,` | `du abexte,` | `du texte,` |
| Replace | ListBullet | refused | gen/seeded-2.md | 4 | - | `Sous matin` | `Sousabmatin` | `Sous matin` |
| Replace | ListNumbered | refused | gen/lists-details-code.md | 7 | - | `Premier un` | `Premierabun` | `Premier un` |
| Replace | ListNumbered | refused | gen/lists-details-code.md | 8 | - | `Premier un` | `Premier abn` | `Premier un` |
| Replace | ListNumbered | refused | gen/lists-details-code.md | 8 | - | `Deuxième parenthèse` | `Deuxièmeabparenthèse` | `Deuxième parenthèse` |
| Replace | ListCheckbox | refused | gen/lists-details-code.md | 11 | - | `Case cochée finie` | `Case cochéeabfinie` | `Case cochée finie` |
| Replace | ListCheckbox | refused | gen/lists-details-code.md | 12 | - | `Case cochée finie` | `Case cochée abinie` | `Case cochée finie` |
| Replace | ListCheckbox | refused | gen/lists-details-code.md | 9 | - | `Case vide important` | `Case videabimportant` | `Case vide important` |
| Replace | DetailsLabel | refused | gen/lists-details-code.md | 7 | - | `Section pliée` | `Sectionabpliée` | `Section pliée` |
| Replace | DetailsLabel | refused | gen/lists-details-code.md | 8 | - | `Section pliée` | `Section abliée` | `Section pliée` |
| Replace | TableHeader | wrong | gen/tables.md | 2 | - | `P \\| U` | `P ab\| U` | `P ab\\| U` |
| Replace | TableCell | wrong | gen/tables.md | 2 | - | `3 \\| 5` | `3 ab\| 5` | `3 ab\\| 5` |
| Commit | Paragraph | refused | gen/lists-details-code.md | 20 | - | `Texte dedans avec 4.` | `Texte dedans avec 4.bon` | `Texte dedans avec 4.` |
| Commit | Paragraph | refused | demo/lisbonne-programme.md | 117 | - | `Quatre jours dans le quartier de l'Alfama, …` | `Quatre jours dans le quartier de l'Alfama, …` | `Quatre jours dans le quartier de l'Alfama, …` |
| Commit | Title | refused | gen/seeded-2.md | 6 | - | `mer 12 mer ` | `mer 12bon mer ` | `mer 12 mer ` |
| Commit | Title | refused | gen/titles-quotes-callouts.md | 9 | - | `Niveau 5 sur` | `Niveau 5 bonsur` | `Niveau 5 sur` |
| Commit | Title | refused | gen/titles-quotes-callouts.md | 9 | - | `Niveau 1 gras` | `Niveau 1 bongras` | `Niveau 1 gras` |
| Commit | Quote | refused | gen/seeded-2.md | 11 | - | `Citation 12` | `Citation 12bon` | `Citation 12` |
| Commit | Quote | refused | gen/seeded-1.md | 9 | - | `Citation port` | `Citation bonport` | `Citation port` |
| Commit | Quote | refused | gen/titles-quotes-callouts.md | 53 | - | `Première ligne citée\nDeuxième ligne avec g…` | `Première ligne citée\nDeuxième ligne avec g…` | `Première ligne citée\nDeuxième ligne avec g…` |
| Commit | ListBullet | refused | gen/seeded-2.md | 5 | - | `Sous matin` | `Sous bonmatin` | `Sous matin` |
| Commit | ListBullet | refused | gen/seeded-1.md | 10 | - | `Élément 11` | `Élément 11bon` | `Élément 11` |
| Commit | ListBullet | refused | gen/seeded-2.md | 10 | - | `Élément 12` | `Élément 12bon` | `Élément 12` |
| Commit | ListNumbered | refused | gen/lists-details-code.md | 11 | - | `Troisième 4` | `Troisième 4bon` | `Troisième 4` |
| Commit | ListNumbered | refused | gen/lists-details-code.md | 9 | - | `Deuxième parenthèse` | `Deuxième bonparenthèse` | `Deuxième parenthèse` |
| Commit | ListNumbered | refused | demo/monte-cristo.md | 9 | - | `Danglars → le baron Danglars, banquier` | `Danglars bon→ le baron Danglars, banquier` | `Danglars → le baron Danglars, banquier` |
| Commit | ListCheckbox | refused | gen/lists-details-code.md | 12 | - | `Case cochée finie` | `Case cochée bonfinie` | `Case cochée finie` |
| Autocorrect | Paragraph | refused | gen/inline-and-values.md | 13 | - | `Ligne gras, italique, les deux, barré et co…` | `Ligne gras, mottalique, les deux, barré et …` | `Ligne gras, italique, les deux, barré et co…` |
| Autocorrect | Paragraph | refused | gen/inline-and-values.md | 29 | - | `Styles : rouge, vert, bleu, clair, souligné…` | `Styles : rouge, vert, bleu, motlair, soulig…` | `Styles : rouge, vert, bleu, clair, souligné…` |
| Autocorrect | Title | refused | gen/titles-quotes-callouts.md | 10 | - | `Niveau 3 barré` | `Niveau 3 motarré` | `Niveau 3 barré` |
| Autocorrect | Title | refused | gen/seeded-2.md | 7 | - | `clef train mer ` | `clef motain mer ` | `clef train mer ` |
| Autocorrect | Title | refused | gen/titles-quotes-callouts.md | 11 | - | `Niveau 2 italique et 250` | `Niveau 2 motalique et 250` | `Niveau 2 italique et 250` |
| Autocorrect | Quote | refused | gen/seeded-1.md | 10 | - | `Citation train` | `Citation motrain` | `Citation train` |
| Autocorrect | ListBullet | refused | demo/syntaxe.md | 4 | - | `du texte,` | `du motexte,` | `du texte,` |
| Autocorrect | ListBullet | refused | demo/syntaxe.md | 6 | - | `du texte,` | `du motte,` | `du texte,` |
| Autocorrect | ListBullet | refused | gen/seeded-2.md | 8 | - | `Sous billet` | `Sous motlet` | `Sous billet` |
| Autocorrect | DetailsLabel | refused | gen/lists-details-code.md | 9 | - | `Section pliée` | `Section motliée` | `Section pliée` |
| DeleteSurrounding | Paragraph | refused | demo/syntaxe.md | 27 | - | `a -> b s'affiche : Paris → Lisbonne.` | `a -> b s'affiche : Paris →isbonne.` | `a -> b s'affiche : Paris → Lisbonne.` |
| DeleteSurrounding | Paragraph | refused | demo/liste-de-lecture.md | 14 | - | `Les Misérables a pris tout le mois de mai, …` | `Les Misérablea pris tout le mois de mai, et…` | `Les Misérables a pris tout le mois de mai, …` |
| DeleteSurrounding | Paragraph | refused | demo/syntaxe.md | 77 | - | `**gras** donne gras, *italique* donne itali…` | `**gras** donne gras, *italique* donne itali…` | `**gras** donne gras, *italique* donne itali…` |
| DeleteSurrounding | Title | refused | gen/titles-quotes-callouts.md | 9 | - | `Niveau 5 sur` | `Niveau 5ur` | `Niveau 5 sur` |
| DeleteSurrounding | Title | refused | gen/titles-quotes-callouts.md | 9 | - | `Niveau 1 gras` | `Niveau 1ras` | `Niveau 1 gras` |
| DeleteSurrounding | Quote | refused | gen/seeded-1.md | 9 | - | `Citation port` | `Citationort` | `Citation port` |
| DeleteSurrounding | ListBullet | refused | demo/syntaxe.md | 2 | - | `du texte,` | `dtexte,` | `du texte,` |
| DeleteSurrounding | ListBullet | refused | gen/seeded-2.md | 5 | - | `Sous matin` | `Sousatin` | `Sous matin` |
| DeleteSurrounding | ListBullet | refused | gen/seeded-2.md | 5 | - | `Sous billet` | `Sousillet` | `Sous billet` |
| DeleteSurrounding | ListNumbered | refused | gen/lists-details-code.md | 7 | - | `Premier un` | `Premieun` | `Premier un` |
| DeleteSurrounding | ListNumbered | refused | gen/lists-details-code.md | 9 | - | `Deuxième parenthèse` | `Deuxièmearenthèse` | `Deuxième parenthèse` |
| DeleteSurrounding | ListNumbered | refused | demo/monte-cristo.md | 18 | - | `Fernand Mondego → le comte de Morcerf` | `Fernand Mondego →e comte de Morcerf` | `Fernand Mondego → le comte de Morcerf` |
| DeleteSurrounding | ListCheckbox | refused | gen/lists-details-code.md | 12 | - | `Case cochée finie` | `Case cochéeinie` | `Case cochée finie` |
| DeleteSurrounding | ListCheckbox | refused | gen/lists-details-code.md | 9 | - | `Case vide important` | `Case vidimportant` | `Case vide important` |

## Part B — Real Pane (`TestScene`)

### Agreement (sampled pure plays on `lisbonne-valise.md` & `lisbonne-budget.md`)

- Sampled plays: 40
- Matched pure outcome: 40
- `pane-differs`: 0

### Borders between blocks (`lisbonne-valise.md` & `lisbonne-budget.md`)

| Border play | Holes (`refused`) / Plays |
|---|---:|
| BorderBackspace | 32/32 |
| BorderDelete | 32/32 |
| BorderDown | 13/32 |
| BorderLeft | 32/32 |
| BorderRight | 32/32 |
| BorderUp | 12/32 |

Shortest border hole examples:

- BorderBackspace | demo/lisbonne-budget.md | Paragraph | `Le voyage coûte 955 €, soit 477,50 …` | nothing changed
- BorderBackspace | demo/lisbonne-budget.md | Paragraph | `Retour au point de départ :` | nothing changed
- BorderBackspace | demo/lisbonne-budget.md | TableCell | `120` | nothing changed
- BorderBackspace | demo/lisbonne-budget.md | TableCell | `142` | nothing changed
- BorderBackspace | demo/lisbonne-budget.md | TableCell | `25` | nothing changed
- BorderBackspace | demo/lisbonne-budget.md | TableCell | `48` | nothing changed
- BorderBackspace | demo/lisbonne-budget.md | TableCell | `Avion aller-retour` | nothing changed
- BorderBackspace | demo/lisbonne-budget.md | TableCell | `Hôtel` | nothing changed
- BorderBackspace | demo/lisbonne-budget.md | TableCell | `Repas` | nothing changed
- BorderBackspace | demo/lisbonne-budget.md | TableCell | `Transports, billets de 24 h` | nothing changed
- BorderBackspace | demo/lisbonne-budget.md | TableCell | `Visites` | nothing changed
- BorderBackspace | demo/lisbonne-budget.md | TableHeader | `Par personne (€)` | nothing changed
- BorderBackspace | demo/lisbonne-budget.md | TableHeader | `Poste` | nothing changed
- BorderBackspace | demo/lisbonne-budget.md | TableHeader | `Total (€)` | nothing changed
- BorderBackspace | demo/lisbonne-valise.md | CalloutBody | `Un billet de 24 heures, environ 7 €…` | nothing changed

