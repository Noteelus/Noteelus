# Pane Key Bench — Baseline Holes

- Notes: 20 (14 demo + 6 generated)
- Targets: 662
- Carets played: 17142/17142
- Pure plays: 422317
- Pure holes: 782
- Stale results: 0

Classes: `ok` = matched expected text, caret, and invariants; `refused` = rejected edit / blocked cursor move; `rawmark` = leaked source syntax or error chip in shown text; `wrong` = mutated text/caret differently from expected; `exception` = threw; `stale` = writer/bench mismatch (bug if non-zero).

## Table 1 — Kind × Edit Key (`holes/plays`)

| Kind | Backspace | Delete | Letter | Punct | Paste2 | Cut1 | Replace | Total |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Paragraph | 12/6635 | 12/6635 | 31/6724 | 268/114308 | 31/6724 | 12/6635 | 33/6635 | 399/154296 |
| Title | 0/1148 | 0/1148 | 2/1228 | 3/20876 | 2/1228 | 0/1148 | 0/1148 | 7/27924 |
| Quote | 0/422 | 0/422 | 3/433 | 0/7361 | 3/433 | 0/422 | 1/422 | 7/9915 |
| CalloutTitle | 0/153 | 0/153 | 0/171 | 0/2907 | 0/171 | 0/153 | 0/153 | 0/3861 |
| CalloutBody | 1/1093 | 1/1093 | 2/1111 | 1/18887 | 2/1111 | 1/1093 | 2/1093 | 10/25481 |
| ListBullet | 3/1212 | 3/1212 | 5/1249 | 58/21233 | 5/1249 | 3/1212 | 2/1212 | 79/28579 |
| ListNumbered | 8/750 | 8/750 | 9/770 | 139/13090 | 9/770 | 8/750 | 8/750 | 189/17630 |
| ListCheckbox | 0/816 | 0/816 | 0/844 | 0/14348 | 0/844 | 0/816 | 0/816 | 0/19300 |
| DetailsLabel | 0/199 | 0/199 | 0/209 | 0/3553 | 0/209 | 0/199 | 0/199 | 0/4767 |
| Code | 0/494 | 0/494 | 0/500 | 0/8500 | 0/500 | 0/494 | 0/494 | 0/11476 |
| TableHeader | 1/394 | 1/394 | 1/451 | 18/7667 | 1/451 | 1/394 | 1/394 | 24/10145 |
| TableCell | 1/3085 | 1/3085 | 1/3364 | 47/57188 | 1/3364 | 1/3085 | 1/3085 | 53/76256 |
| TableCaption | 0/79 | 0/79 | 0/88 | 0/1496 | 0/88 | 0/79 | 0/79 | 0/1988 |
| **Total** | **26/16480** | **26/16480** | **54/17142** | **534/291414** | **54/17142** | **26/16480** | **48/16480** | **768/391618** |

## Table 2 — Kind × Navigation & Phone IME Key (`holes/plays`)

| Kind | Left | Right | Composing | Commit | Autocorrect | DeleteSurrounding | Total |
|---|---:|---:|---:|---:|---:|---:|---:|
| Paragraph | 0/6635 | 0/6635 | 0/436 | 2/436 | 0/202 | 2/258 | 4/14602 |
| Title | 0/1148 | 0/1148 | 0/395 | 2/395 | 0/283 | 0/236 | 2/3605 |
| Quote | 0/422 | 0/422 | 0/51 | 2/51 | 0/28 | 0/30 | 2/1004 |
| CalloutTitle | 0/153 | 0/153 | 0/62 | 0/62 | 0/41 | 0/33 | 0/504 |
| CalloutBody | 0/1093 | 0/1093 | 0/86 | 0/86 | 0/38 | 0/51 | 0/2447 |
| ListBullet | 0/1212 | 0/1212 | 0/181 | 3/181 | 0/108 | 0/108 | 3/3002 |
| ListNumbered | 0/750 | 0/750 | 0/100 | 2/100 | 0/61 | 1/60 | 3/1821 |
| ListCheckbox | 0/816 | 0/816 | 0/140 | 0/140 | 0/92 | 0/84 | 0/2088 |
| DetailsLabel | 0/199 | 0/199 | 0/46 | 0/46 | 0/32 | 0/27 | 0/549 |
| Code | 0/494 | 0/494 | 0/30 | 0/30 | 0/11 | 0/18 | 0/1077 |
| TableHeader | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 |
| TableCell | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 |
| TableCaption | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 |
| **Total** | **0/12922** | **0/12922** | **0/1527** | **11/1527** | **0/896** | **3/905** | **14/30699** |

## Table 3 — Class × Key

| Class | Backspace | Delete | Letter | Punct | Paste2 | Cut1 | Replace | Left | Right | Composing | Commit | Autocorrect | DeleteSurrounding | Total |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| ok | 16454 | 16454 | 17088 | 290880 | 17088 | 16454 | 16432 | 12922 | 12922 | 1527 | 1516 | 896 | 902 | 421535 |
| refused | 24 | 24 | 52 | 498 | 52 | 24 | 46 | 0 | 0 | 0 | 11 | 0 | 3 | 734 |
| rawmark | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| wrong | 2 | 2 | 2 | 36 | 2 | 2 | 2 | 0 | 0 | 0 | 0 | 0 | 0 | 48 |
| exception | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| stale | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| **Total holes** | **26** | **26** | **54** | **534** | **54** | **26** | **48** | **0** | **0** | **0** | **11** | **0** | **3** | **782** |
| **Total plays** | **16480** | **16480** | **17142** | **291414** | **17142** | **16480** | **16480** | **12922** | **12922** | **1527** | **1527** | **896** | **905** | **422317** |

## Table 4 — Mark at Caret × Key (`holes/plays`)

| Mark | Backspace | Delete | Letter | Punct | Paste2 | Cut1 | Replace | Left | Right | Composing | Commit | Autocorrect | DeleteSurrounding | Total |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Plain | 21/11107 | 12/11110 | 18/11386 | 238/193562 | 18/11386 | 12/11110 | 13/11110 | 0/11107 | 0/11110 | 0/1344 | 4/1344 | 0/804 | 2/801 | 338/287281 |
| Bold | 3/361 | 6/372 | 4/376 | 0/6392 | 4/376 | 6/372 | 9/372 | 0/361 | 0/372 | 0/39 | 0/39 | 0/19 | 1/20 | 33/9471 |
| Italic | 0/252 | 0/249 | 0/256 | 0/4352 | 0/256 | 0/249 | 0/249 | 0/252 | 0/249 | 0/31 | 0/31 | 0/19 | 0/20 | 0/6465 |
| Strike | 0/78 | 0/78 | 0/81 | 0/1377 | 0/81 | 0/78 | 0/78 | 0/78 | 0/78 | 0/14 | 0/14 | 0/8 | 0/8 | 0/2051 |
| InlineCode | 0/273 | 0/275 | 0/279 | 215/4743 | 0/279 | 0/275 | 0/275 | 0/273 | 0/275 | 0/23 | 0/23 | 0/11 | 0/13 | 215/7017 |
| Style | 0/161 | 1/155 | 0/161 | 0/2737 | 0/161 | 1/155 | 1/155 | 0/161 | 0/155 | 0/20 | 0/20 | 0/17 | 0/14 | 3/4072 |
| Link | 0/108 | 0/107 | 0/109 | 0/1853 | 0/109 | 0/107 | 0/107 | 0/108 | 0/107 | 0/9 | 0/9 | 0/7 | 0/6 | 0/2746 |
| Value | 0/80 | 4/74 | 28/83 | 16/1411 | 28/83 | 4/74 | 21/74 | 0/80 | 0/74 | 0/16 | 7/16 | 0/0 | 0/4 | 108/2069 |
| Chip | 0/8 | 1/8 | 2/8 | 0/136 | 2/8 | 1/8 | 2/8 | 0/8 | 0/8 | 0/1 | 0/1 | 0/0 | 0/1 | 8/203 |
| CodeBlock | 0/494 | 0/494 | 0/500 | 0/8500 | 0/500 | 0/494 | 0/494 | 0/494 | 0/494 | 0/30 | 0/30 | 0/11 | 0/18 | 0/12553 |
| TableSource | 2/3558 | 2/3558 | 2/3903 | 65/66351 | 2/3903 | 2/3558 | 2/3558 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 77/88389 |
| **Total** | **26/16480** | **26/16480** | **54/17142** | **534/291414** | **54/17142** | **26/16480** | **48/16480** | **0/12922** | **0/12922** | **0/1527** | **11/1527** | **0/896** | **3/905** | **782/422317** |

## Most Frequent Hole Shapes

| # | Count | Shape (`class | kind | key | mark | pos`) |
|---:|---:|---|
| 1 | 184 | `` refused \| Paragraph \| Punct(`) \| InlineCode \| middle `` |
| 2 | 24 | `` refused \| ListBullet \| Punct(`) \| InlineCode \| middle `` |
| 3 | 19 | `refused \| Paragraph \| Letter \| Value \| middle` |
| 4 | 19 | `refused \| Paragraph \| Paste2 \| Value \| middle` |
| 5 | 19 | `refused \| Paragraph \| Replace \| Value \| middle` |
| 6 | 14 | `` refused \| TableCell \| Punct(`) \| TableSource \| middle `` |
| 7 | 10 | `refused \| Paragraph \| Backspace \| Plain \| middle` |
| 8 | 8 | `refused \| ListNumbered \| Backspace \| Plain \| middle` |
| 9 | 8 | `refused \| ListNumbered \| Letter \| Plain \| middle` |
| 10 | 8 | `refused \| ListNumbered \| Paste2 \| Plain \| middle` |
| 11 | 8 | `refused \| ListNumbered \| Punct(#) \| Plain \| middle` |
| 12 | 8 | `refused \| ListNumbered \| Punct($) \| Plain \| middle` |
| 13 | 8 | `refused \| ListNumbered \| Punct(() \| Plain \| middle` |
| 14 | 8 | `refused \| ListNumbered \| Punct()) \| Plain \| middle` |
| 15 | 8 | `refused \| ListNumbered \| Punct(*) \| Plain \| middle` |

## Table 5 — Shortest Examples per Non-Empty Cell (up to 3)

The caret is drawn as ▌. Source = the source of the block (of the cell, for a table) the key was played in, line ends as ⏎. Mark = what is at the caret. A text longer than 90 characters is cut to a window around the caret.

| Key | Kind | Class | Note | Mark | Caret | Source | Shown | Expected | Got |
|---|---|---|---|---|---:|---|---|---|---|
| Backspace | Paragraph | refused | gen/inline-and-values.md | Plain | 17 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a123*▌fin* 👍.` | `Adjacence : a123▌fin* 👍.` | `refused: Adjacence : a123*▌fin* 👍.` |
| Backspace | Paragraph | refused | demo/syntaxe.md | Plain | 25 | `` `a -> b` s'affiche : Paris -> Lisbonne. `` | `a -> b s'affiche : Paris ▌→ Lisbonne.` | `a -> b s'affiche : Paris▌→ Lisbonne.` | `refused: a -> b s'affiche : Paris ▌→ Lisbonne.` |
| Backspace | Paragraph | refused | demo/syntaxe.md | Plain | 27 | `` `a -> b` s'affiche : Paris -> Lisbonne. `` | `a -> b s'affiche : Paris → ▌Lisbonne.` | `a -> b s'affiche : Paris →▌Lisbonne.` | `refused: a -> b s'affiche : Paris → ▌Lisbonne.` |
| Backspace | CalloutBody | refused | gen/titles-quotes-callouts.md | Plain | 41 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250.\n▌Deuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250.▌Deuxième ligne du corps.` | `refused: Une ligne d'astuce avec italique et 250.\n▌Deuxième ligne du corps.` |
| Backspace | ListBullet | refused | demo/atlas-suivi.md | Bold | 1 | `**3 septembre** : une seule base de code pour iPhone et Android.` | `3▌ septembre : une seule base de code pour iPhone et Android.` | `▌ septembre : une seule base de code pour iPhone et Android.` | `refused: 3▌ septembre : une seule base de code pour iPhone et Android.` |
| Backspace | ListBullet | refused | demo/idees-en-vrac.md | Plain | 35 | `Repeindre la chambre en :u[vert sauge] -> demander des échantillons` | `Repeindre la chambre en vert sauge ▌→ demander des échantillons` | `Repeindre la chambre en vert sauge▌→ demander des échantillons` | `refused: Repeindre la chambre en vert sauge ▌→ demander des échantillons` |
| Backspace | ListBullet | refused | demo/idees-en-vrac.md | Plain | 37 | `Repeindre la chambre en :u[vert sauge] -> demander des échantillons` | `Repeindre la chambre en vert sauge → ▌demander des échantillons` | `Repeindre la chambre en vert sauge →▌demander des échantillons` | `refused: Repeindre la chambre en vert sauge → ▌demander des échantillons` |
| Backspace | ListNumbered | refused | demo/monte-cristo.md | Plain | 16 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego ▌→ le comte de Morcerf` | `Fernand Mondego▌→ le comte de Morcerf` | `refused: Fernand Mondego ▌→ le comte de Morcerf` |
| Backspace | ListNumbered | refused | demo/monte-cristo.md | Plain | 18 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego → ▌le comte de Morcerf` | `Fernand Mondego →▌le comte de Morcerf` | `refused: Fernand Mondego → ▌le comte de Morcerf` |
| Backspace | ListNumbered | refused | demo/monte-cristo.md | Plain | 9 | `**Danglars** -> le baron Danglars, banquier` | `Danglars ▌→ le baron Danglars, banquier` | `Danglars▌→ le baron Danglars, banquier` | `refused: Danglars ▌→ le baron Danglars, banquier` |
| Backspace | TableHeader | wrong | gen/tables.md | TableSource | 3 | `P \\| U` | `P \▌\| U` | `P ▌\| U` | `P \▌\| U` |
| Backspace | TableCell | wrong | gen/tables.md | TableSource | 3 | `3 \\| 5` | `3 \▌\| 5` | `3 ▌\| 5` | `3 \▌\| 5` |
| Delete | Paragraph | refused | gen/inline-and-values.md | Value | 16 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a123▌*fin* 👍.` | `Adjacence : a123▌fin* 👍.` | `refused: Adjacence : a123▌*fin* 👍.` |
| Delete | Paragraph | refused | demo/syntaxe.md | Plain | 24 | `` `a -> b` s'affiche : Paris -> Lisbonne. `` | `a -> b s'affiche : Paris▌ → Lisbonne.` | `a -> b s'affiche : Paris▌→ Lisbonne.` | `refused: a -> b s'affiche : Paris▌ → Lisbonne.` |
| Delete | Paragraph | refused | demo/syntaxe.md | Plain | 26 | `` `a -> b` s'affiche : Paris -> Lisbonne. `` | `a -> b s'affiche : Paris →▌ Lisbonne.` | `a -> b s'affiche : Paris →▌Lisbonne.` | `refused: a -> b s'affiche : Paris →▌ Lisbonne.` |
| Delete | CalloutBody | refused | gen/titles-quotes-callouts.md | Plain | 40 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250.▌\nDeuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250.▌Deuxième ligne du corps.` | `refused: Une ligne d'astuce avec italique et 250.▌\nDeuxième ligne du corps.` |
| Delete | ListBullet | refused | demo/atlas-suivi.md | Bold | 0 | `**3 septembre** : une seule base de code pour iPhone et Android.` | `▌3 septembre : une seule base de code pour iPhone et Android.` | `▌ septembre : une seule base de code pour iPhone et Android.` | `refused: ▌3 septembre : une seule base de code pour iPhone et Android.` |
| Delete | ListBullet | refused | demo/idees-en-vrac.md | Style | 34 | `Repeindre la chambre en :u[vert sauge] -> demander des échantillons` | `Repeindre la chambre en vert sauge▌ → demander des échantillons` | `Repeindre la chambre en vert sauge▌→ demander des échantillons` | `refused: Repeindre la chambre en vert sauge▌ → demander des échantillons` |
| Delete | ListBullet | refused | demo/idees-en-vrac.md | Plain | 36 | `Repeindre la chambre en :u[vert sauge] -> demander des échantillons` | `Repeindre la chambre en vert sauge →▌ demander des échantillons` | `Repeindre la chambre en vert sauge →▌demander des échantillons` | `refused: Repeindre la chambre en vert sauge →▌ demander des échantillons` |
| Delete | ListNumbered | refused | demo/monte-cristo.md | Bold | 15 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego▌ → le comte de Morcerf` | `Fernand Mondego▌→ le comte de Morcerf` | `refused: Fernand Mondego▌ → le comte de Morcerf` |
| Delete | ListNumbered | refused | demo/monte-cristo.md | Plain | 17 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego →▌ le comte de Morcerf` | `Fernand Mondego →▌le comte de Morcerf` | `refused: Fernand Mondego →▌ le comte de Morcerf` |
| Delete | ListNumbered | refused | demo/monte-cristo.md | Bold | 8 | `**Danglars** -> le baron Danglars, banquier` | `Danglars▌ → le baron Danglars, banquier` | `Danglars▌→ le baron Danglars, banquier` | `refused: Danglars▌ → le baron Danglars, banquier` |
| Delete | TableHeader | wrong | gen/tables.md | TableSource | 2 | `P \\| U` | `P ▌\\| U` | `P ▌\| U` | `P ▌\\| U` |
| Delete | TableCell | wrong | gen/tables.md | TableSource | 2 | `3 \\| 5` | `3 ▌\\| 5` | `3 ▌\| 5` | `3 ▌\\| 5` |
| Letter | Paragraph | refused | gen/lists-details-code.md | Value | 19 | `Texte dedans avec $pas.` | `Texte dedans avec 4▌.` | `Texte dedans avec 4x▌.` | `refused: Texte dedans avec 4▌.` |
| Letter | Paragraph | refused | gen/lists-details-code.md | Plain | 20 | `Texte dedans avec $pas.` | `Texte dedans avec 4.▌` | `Texte dedans avec 4.x▌` | `refused: Texte dedans avec 4.▌` |
| Letter | Paragraph | refused | gen/inline-and-values.md | Value | 15 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a12▌3*fin* 👍.` | `Adjacence : a12x▌3*fin* 👍.` | `refused: Adjacence : a12▌3*fin* 👍.` |
| Letter | Title | refused | gen/titles-quotes-callouts.md | Value | 24 | `Niveau 2 *italique* et $budget` | `Niveau 2 italique et 250▌` | `Niveau 2 italique et 250x▌` | `refused: Niveau 2 italique et 250▌` |
| Letter | Title | refused | gen/seeded-2.md | Value | 6 | `[mer](https://example.org/mer) $valA [mer](https://example.org/mer) ` | `mer 12▌ mer ` | `mer 12x▌ mer ` | `refused: mer 12▌ mer ` |
| Letter | Quote | refused | gen/seeded-2.md | Value | 11 | `Citation $valA` | `Citation 12▌` | `Citation 12x▌` | `refused: Citation 12▌` |
| Letter | Quote | refused | gen/titles-quotes-callouts.md | Value | 52 | `Première ligne citée⏎Deuxième ligne avec **gras** et $budget.` | `Première ligne citée\nDeuxième ligne avec gras et 250▌.` | `Première ligne citée\nDeuxième ligne avec gras et 250x▌.` | `refused: Première ligne citée\nDeuxième ligne avec gras et 250▌.` |
| Letter | Quote | refused | gen/titles-quotes-callouts.md | Plain | 53 | `Première ligne citée⏎Deuxième ligne avec **gras** et $budget.` | `Première ligne citée\nDeuxième ligne avec gras et 250.▌` | `Première ligne citée\nDeuxième ligne avec gras et 250.x▌` | `refused: Première ligne citée\nDeuxième ligne avec gras et 250.▌` |
| Letter | CalloutBody | refused | gen/titles-quotes-callouts.md | Value | 39 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250▌.\nDeuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250x▌.\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec italique et 250▌.\nDeuxième ligne du corps.` |
| Letter | CalloutBody | refused | gen/titles-quotes-callouts.md | Plain | 40 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250.▌\nDeuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250.x▌\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec italique et 250.▌\nDeuxième ligne du corps.` |
| Letter | ListBullet | refused | gen/seeded-1.md | Value | 10 | `Élément $valA` | `Élément 11▌` | `Élément 11x▌` | `refused: Élément 11▌` |
| Letter | ListBullet | refused | gen/seeded-2.md | Value | 10 | `Élément $valA` | `Élément 12▌` | `Élément 12x▌` | `refused: Élément 12▌` |
| Letter | ListBullet | refused | gen/lists-details-code.md | Value | 20 | `Puce niveau 2 avec $pas` | `Puce niveau 2 avec 4▌` | `Puce niveau 2 avec 4x▌` | `refused: Puce niveau 2 avec 4▌` |
| Letter | ListNumbered | refused | gen/lists-details-code.md | Value | 11 | `Troisième $pas` | `Troisième 4▌` | `Troisième 4x▌` | `refused: Troisième 4▌` |
| Letter | ListNumbered | refused | demo/monte-cristo.md | Plain | 16 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego ▌→ le comte de Morcerf` | `Fernand Mondego x▌→ le comte de Morcerf` | `refused: Fernand Mondego ▌→ le comte de Morcerf` |
| Letter | ListNumbered | refused | demo/monte-cristo.md | Plain | 17 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego →▌ le comte de Morcerf` | `Fernand Mondego →x▌ le comte de Morcerf` | `refused: Fernand Mondego →▌ le comte de Morcerf` |
| Letter | TableHeader | wrong | gen/tables.md | TableSource | 3 | `P \\| U` | `P \▌\| U` | `P \x▌\| U` | `P \▌x\\| U` |
| Letter | TableCell | wrong | gen/tables.md | TableSource | 3 | `3 \\| 5` | `3 \▌\| 5` | `3 \x▌\| 5` | `3 \▌x\\| 5` |
| Punct(`#`) | Paragraph | refused | gen/inline-and-values.md | Value | 16 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a123▌*fin* 👍.` | `Adjacence : a123#▌*fin* 👍.` | `refused: Adjacence : a123▌*fin* 👍.` |
| Punct(`$`) | Paragraph | refused | gen/inline-and-values.md | Value | 16 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a123▌*fin* 👍.` | `Adjacence : a123$▌*fin* 👍.` | `refused: Adjacence : a123▌*fin* 👍.` |
| Punct(`(`) | Paragraph | refused | gen/inline-and-values.md | Value | 16 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a123▌*fin* 👍.` | `Adjacence : a123(▌*fin* 👍.` | `refused: Adjacence : a123▌*fin* 👍.` |
| Punct(`` ` ``) | Title | refused | gen/titles-quotes-callouts.md | InlineCode | 10 | `` Niveau 4 `code` `` | `Niveau 4 c▌ode` | `` Niveau 4 c`▌ode `` | `refused: Niveau 4 c▌ode` |
| Punct(`` ` ``) | Title | refused | gen/titles-quotes-callouts.md | InlineCode | 11 | `` Niveau 4 `code` `` | `Niveau 4 co▌de` | `` Niveau 4 co`▌de `` | `refused: Niveau 4 co▌de` |
| Punct(`` ` ``) | Title | refused | gen/titles-quotes-callouts.md | InlineCode | 12 | `` Niveau 4 `code` `` | `Niveau 4 cod▌e` | `` Niveau 4 cod`▌e `` | `refused: Niveau 4 cod▌e` |
| Punct(`` ` ``) | CalloutBody | refused | gen/titles-quotes-callouts.md | InlineCode | 26 | `` Action irréversible avec `rm`. `` | `Action irréversible avec r▌m.` | `` Action irréversible avec r`▌m. `` | `refused: Action irréversible avec r▌m.` |
| Punct(`` ` ``) | ListBullet | refused | gen/seeded-1.md | InlineCode | 6 | `` Sous `coût` `` | `Sous c▌oût` | `` Sous c`▌oût `` | `refused: Sous c▌oût` |
| Punct(`` ` ``) | ListBullet | refused | gen/seeded-1.md | InlineCode | 7 | `` Sous `coût` `` | `Sous co▌ût` | `` Sous co`▌ût `` | `refused: Sous co▌ût` |
| Punct(`` ` ``) | ListBullet | refused | gen/seeded-1.md | InlineCode | 8 | `` Sous `coût` `` | `Sous coû▌t` | `` Sous coû`▌t `` | `refused: Sous coû▌t` |
| Punct(`` ` ``) | ListNumbered | refused | gen/lists-details-code.md | InlineCode | 14 | `` Sous-élément `code` `` | `Sous-élément c▌ode` | `` Sous-élément c`▌ode `` | `refused: Sous-élément c▌ode` |
| Punct(`` ` ``) | ListNumbered | refused | gen/lists-details-code.md | InlineCode | 15 | `` Sous-élément `code` `` | `Sous-élément co▌de` | `` Sous-élément co`▌de `` | `refused: Sous-élément co▌de` |
| Punct(`` ` ``) | ListNumbered | refused | gen/lists-details-code.md | InlineCode | 16 | `` Sous-élément `code` `` | `Sous-élément cod▌e` | `` Sous-élément cod`▌e `` | `refused: Sous-élément cod▌e` |
| Punct(`\`) | TableHeader | wrong | gen/tables.md | TableSource | 2 | `P \\| U` | `P ▌\\| U` | `P \▌\\| U` | `P ▌\\\\| U` |
| Punct(`#`) | TableHeader | wrong | gen/tables.md | TableSource | 3 | `P \\| U` | `P \▌\| U` | `P \#▌\| U` | `P \▌#\\| U` |
| Punct(`$`) | TableHeader | wrong | gen/tables.md | TableSource | 3 | `P \\| U` | `P \▌\| U` | `P \$▌\| U` | `P \▌$\\| U` |
| Punct(`\`) | TableCell | refused | demo/atlas-suivi.md | TableSource | 0 | `(empty)` | `▌` | `\▌` | `refused: ▌` |
| Punct(`\`) | TableCell | refused | demo/atlas-suivi.md | TableSource | 0 | `(empty)` | `▌` | `\▌` | `refused: ▌` |
| Punct(`\`) | TableCell | refused | demo/lisbonne-programme.md | TableSource | 0 | `(empty)` | `▌` | `\▌` | `refused: ▌` |
| Paste2 | Paragraph | refused | gen/lists-details-code.md | Value | 19 | `Texte dedans avec $pas.` | `Texte dedans avec 4▌.` | `Texte dedans avec 4xy▌.` | `refused: Texte dedans avec 4▌.` |
| Paste2 | Paragraph | refused | gen/lists-details-code.md | Plain | 20 | `Texte dedans avec $pas.` | `Texte dedans avec 4.▌` | `Texte dedans avec 4.xy▌` | `refused: Texte dedans avec 4.▌` |
| Paste2 | Paragraph | refused | gen/inline-and-values.md | Value | 15 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a12▌3*fin* 👍.` | `Adjacence : a12xy▌3*fin* 👍.` | `refused: Adjacence : a12▌3*fin* 👍.` |
| Paste2 | Title | refused | gen/titles-quotes-callouts.md | Value | 24 | `Niveau 2 *italique* et $budget` | `Niveau 2 italique et 250▌` | `Niveau 2 italique et 250xy▌` | `refused: Niveau 2 italique et 250▌` |
| Paste2 | Title | refused | gen/seeded-2.md | Value | 6 | `[mer](https://example.org/mer) $valA [mer](https://example.org/mer) ` | `mer 12▌ mer ` | `mer 12xy▌ mer ` | `refused: mer 12▌ mer ` |
| Paste2 | Quote | refused | gen/seeded-2.md | Value | 11 | `Citation $valA` | `Citation 12▌` | `Citation 12xy▌` | `refused: Citation 12▌` |
| Paste2 | Quote | refused | gen/titles-quotes-callouts.md | Value | 52 | `Première ligne citée⏎Deuxième ligne avec **gras** et $budget.` | `Première ligne citée\nDeuxième ligne avec gras et 250▌.` | `Première ligne citée\nDeuxième ligne avec gras et 250xy▌.` | `refused: Première ligne citée\nDeuxième ligne avec gras et 250▌.` |
| Paste2 | Quote | refused | gen/titles-quotes-callouts.md | Plain | 53 | `Première ligne citée⏎Deuxième ligne avec **gras** et $budget.` | `Première ligne citée\nDeuxième ligne avec gras et 250.▌` | `Première ligne citée\nDeuxième ligne avec gras et 250.xy▌` | `refused: Première ligne citée\nDeuxième ligne avec gras et 250.▌` |
| Paste2 | CalloutBody | refused | gen/titles-quotes-callouts.md | Value | 39 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250▌.\nDeuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250xy▌.\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec italique et 250▌.\nDeuxième ligne du corps.` |
| Paste2 | CalloutBody | refused | gen/titles-quotes-callouts.md | Plain | 40 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250.▌\nDeuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250.xy▌\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec italique et 250.▌\nDeuxième ligne du corps.` |
| Paste2 | ListBullet | refused | gen/seeded-1.md | Value | 10 | `Élément $valA` | `Élément 11▌` | `Élément 11xy▌` | `refused: Élément 11▌` |
| Paste2 | ListBullet | refused | gen/seeded-2.md | Value | 10 | `Élément $valA` | `Élément 12▌` | `Élément 12xy▌` | `refused: Élément 12▌` |
| Paste2 | ListBullet | refused | gen/lists-details-code.md | Value | 20 | `Puce niveau 2 avec $pas` | `Puce niveau 2 avec 4▌` | `Puce niveau 2 avec 4xy▌` | `refused: Puce niveau 2 avec 4▌` |
| Paste2 | ListNumbered | refused | gen/lists-details-code.md | Value | 11 | `Troisième $pas` | `Troisième 4▌` | `Troisième 4xy▌` | `refused: Troisième 4▌` |
| Paste2 | ListNumbered | refused | demo/monte-cristo.md | Plain | 16 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego ▌→ le comte de Morcerf` | `Fernand Mondego xy▌→ le comte de Morcerf` | `refused: Fernand Mondego ▌→ le comte de Morcerf` |
| Paste2 | ListNumbered | refused | demo/monte-cristo.md | Plain | 17 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego →▌ le comte de Morcerf` | `Fernand Mondego →xy▌ le comte de Morcerf` | `refused: Fernand Mondego →▌ le comte de Morcerf` |
| Paste2 | TableHeader | wrong | gen/tables.md | TableSource | 3 | `P \\| U` | `P \▌\| U` | `P \xy▌\| U` | `P \▌xy\\| U` |
| Paste2 | TableCell | wrong | gen/tables.md | TableSource | 3 | `3 \\| 5` | `3 \▌\| 5` | `3 \xy▌\| 5` | `3 \▌xy\\| 5` |
| Cut1 | Paragraph | refused | gen/inline-and-values.md | Value | 16 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a123▌*fin* 👍.` | `Adjacence : a123▌fin* 👍.` | `refused: Adjacence : a123▌*fin* 👍.` |
| Cut1 | Paragraph | refused | demo/syntaxe.md | Plain | 24 | `` `a -> b` s'affiche : Paris -> Lisbonne. `` | `a -> b s'affiche : Paris▌ → Lisbonne.` | `a -> b s'affiche : Paris▌→ Lisbonne.` | `refused: a -> b s'affiche : Paris▌ → Lisbonne.` |
| Cut1 | Paragraph | refused | demo/syntaxe.md | Plain | 26 | `` `a -> b` s'affiche : Paris -> Lisbonne. `` | `a -> b s'affiche : Paris →▌ Lisbonne.` | `a -> b s'affiche : Paris →▌Lisbonne.` | `refused: a -> b s'affiche : Paris →▌ Lisbonne.` |
| Cut1 | CalloutBody | refused | gen/titles-quotes-callouts.md | Plain | 40 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250.▌\nDeuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250.▌Deuxième ligne du corps.` | `refused: Une ligne d'astuce avec italique et 250.▌\nDeuxième ligne du corps.` |
| Cut1 | ListBullet | refused | demo/atlas-suivi.md | Bold | 0 | `**3 septembre** : une seule base de code pour iPhone et Android.` | `▌3 septembre : une seule base de code pour iPhone et Android.` | `▌ septembre : une seule base de code pour iPhone et Android.` | `refused: ▌3 septembre : une seule base de code pour iPhone et Android.` |
| Cut1 | ListBullet | refused | demo/idees-en-vrac.md | Style | 34 | `Repeindre la chambre en :u[vert sauge] -> demander des échantillons` | `Repeindre la chambre en vert sauge▌ → demander des échantillons` | `Repeindre la chambre en vert sauge▌→ demander des échantillons` | `refused: Repeindre la chambre en vert sauge▌ → demander des échantillons` |
| Cut1 | ListBullet | refused | demo/idees-en-vrac.md | Plain | 36 | `Repeindre la chambre en :u[vert sauge] -> demander des échantillons` | `Repeindre la chambre en vert sauge →▌ demander des échantillons` | `Repeindre la chambre en vert sauge →▌demander des échantillons` | `refused: Repeindre la chambre en vert sauge →▌ demander des échantillons` |
| Cut1 | ListNumbered | refused | demo/monte-cristo.md | Bold | 15 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego▌ → le comte de Morcerf` | `Fernand Mondego▌→ le comte de Morcerf` | `refused: Fernand Mondego▌ → le comte de Morcerf` |
| Cut1 | ListNumbered | refused | demo/monte-cristo.md | Plain | 17 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego →▌ le comte de Morcerf` | `Fernand Mondego →▌le comte de Morcerf` | `refused: Fernand Mondego →▌ le comte de Morcerf` |
| Cut1 | ListNumbered | refused | demo/monte-cristo.md | Bold | 8 | `**Danglars** -> le baron Danglars, banquier` | `Danglars▌ → le baron Danglars, banquier` | `Danglars▌→ le baron Danglars, banquier` | `refused: Danglars▌ → le baron Danglars, banquier` |
| Cut1 | TableHeader | wrong | gen/tables.md | TableSource | 2 | `P \\| U` | `P ▌\\| U` | `P ▌\| U` | `P ▌\\| U` |
| Cut1 | TableCell | wrong | gen/tables.md | TableSource | 2 | `3 \\| 5` | `3 ▌\\| 5` | `3 ▌\| 5` | `3 ▌\\| 5` |
| Replace | Paragraph | refused | gen/lists-details-code.md | Value | 19 | `Texte dedans avec $pas.` | `Texte dedans avec 4▌.` | `Texte dedans avec 4ab▌` | `refused: Texte dedans avec 4▌.` |
| Replace | Paragraph | refused | gen/inline-and-values.md | Value | 15 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a12▌3*fin* 👍.` | `Adjacence : a12ab▌*fin* 👍.` | `refused: Adjacence : a12▌3*fin* 👍.` |
| Replace | Paragraph | refused | gen/inline-and-values.md | Value | 16 | `Adjacence : a$prix$qte*fin* 👍.` | `Adjacence : a123▌*fin* 👍.` | `Adjacence : a123ab▌fin* 👍.` | `refused: Adjacence : a123▌*fin* 👍.` |
| Replace | Quote | refused | gen/titles-quotes-callouts.md | Value | 52 | `Première ligne citée⏎Deuxième ligne avec **gras** et $budget.` | `Première ligne citée\nDeuxième ligne avec gras et 250▌.` | `Première ligne citée\nDeuxième ligne avec gras et 250ab▌` | `refused: Première ligne citée\nDeuxième ligne avec gras et 250▌.` |
| Replace | CalloutBody | refused | gen/titles-quotes-callouts.md | Value | 39 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250▌.\nDeuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250ab▌\nDeuxième ligne du corps.` | `refused: Une ligne d'astuce avec italique et 250▌.\nDeuxième ligne du corps.` |
| Replace | CalloutBody | refused | gen/titles-quotes-callouts.md | Plain | 40 | `Une ligne d'astuce avec *italique* et $budget.⏎Deuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250.▌\nDeuxième ligne du corps.` | `Une ligne d'astuce avec italique et 250.ab▌Deuxième ligne du corps.` | `refused: Une ligne d'astuce avec italique et 250.▌\nDeuxième ligne du corps.` |
| Replace | ListBullet | refused | demo/idees-en-vrac.md | Style | 34 | `Repeindre la chambre en :u[vert sauge] -> demander des échantillons` | `Repeindre la chambre en vert sauge▌ → demander des échantillons` | `Repeindre la chambre en vert saugeab▌→ demander des échantillons` | `refused: Repeindre la chambre en vert sauge▌ → demander des échantillons` |
| Replace | ListBullet | refused | demo/idees-en-vrac.md | Plain | 36 | `Repeindre la chambre en :u[vert sauge] -> demander des échantillons` | `Repeindre la chambre en vert sauge →▌ demander des échantillons` | `Repeindre la chambre en vert sauge →ab▌demander des échantillons` | `refused: Repeindre la chambre en vert sauge →▌ demander des échantillons` |
| Replace | ListNumbered | refused | demo/monte-cristo.md | Bold | 15 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego▌ → le comte de Morcerf` | `Fernand Mondegoab▌→ le comte de Morcerf` | `refused: Fernand Mondego▌ → le comte de Morcerf` |
| Replace | ListNumbered | refused | demo/monte-cristo.md | Plain | 17 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego →▌ le comte de Morcerf` | `Fernand Mondego →ab▌le comte de Morcerf` | `refused: Fernand Mondego →▌ le comte de Morcerf` |
| Replace | ListNumbered | refused | demo/monte-cristo.md | Bold | 8 | `**Danglars** -> le baron Danglars, banquier` | `Danglars▌ → le baron Danglars, banquier` | `Danglarsab▌→ le baron Danglars, banquier` | `refused: Danglars▌ → le baron Danglars, banquier` |
| Replace | TableHeader | wrong | gen/tables.md | TableSource | 2 | `P \\| U` | `P ▌\\| U` | `P ab▌\| U` | `P ▌ab\\| U` |
| Replace | TableCell | wrong | gen/tables.md | TableSource | 2 | `3 \\| 5` | `3 ▌\\| 5` | `3 ab▌\| 5` | `3 ▌ab\\| 5` |
| Commit | Paragraph | refused | gen/lists-details-code.md | Plain | 20 | `Texte dedans avec $pas.` | `Texte dedans avec 4.▌` | `Texte dedans avec 4.bon▌` | `refused: Texte dedans avec 4.▌` |
| Commit | Paragraph | refused | demo/lisbonne-programme.md | Plain | 117 | `…tier, ${if(billets, "billets en poche", "billets encore à prendre")}. Le budget est dans s…` | `…st dans sa note : #NOM? budget absente € à 2.▌` | `…dans sa note : #NOM? budget absente € à 2.bon▌` | `refused: …st dans sa note : #NOM? budget absente € à 2.▌` |
| Commit | Title | refused | gen/titles-quotes-callouts.md | Value | 24 | `Niveau 2 *italique* et $budget` | `Niveau 2 italique et 250▌` | `Niveau 2 italique et 250bon▌` | `refused: Niveau 2 italique et 250▌` |
| Commit | Title | refused | gen/seeded-2.md | Value | 6 | `[mer](https://example.org/mer) $valA [mer](https://example.org/mer) ` | `mer 12▌ mer ` | `mer 12bon▌ mer ` | `refused: mer 12▌ mer ` |
| Commit | Quote | refused | gen/seeded-2.md | Value | 11 | `Citation $valA` | `Citation 12▌` | `Citation 12bon▌` | `refused: Citation 12▌` |
| Commit | Quote | refused | gen/titles-quotes-callouts.md | Plain | 53 | `Première ligne citée⏎Deuxième ligne avec **gras** et $budget.` | `Première ligne citée\nDeuxième ligne avec gras et 250.▌` | `Première ligne citée\nDeuxième ligne avec gras et 250.bon▌` | `refused: Première ligne citée\nDeuxième ligne avec gras et 250.▌` |
| Commit | ListBullet | refused | gen/seeded-1.md | Value | 10 | `Élément $valA` | `Élément 11▌` | `Élément 11bon▌` | `refused: Élément 11▌` |
| Commit | ListBullet | refused | gen/seeded-2.md | Value | 10 | `Élément $valA` | `Élément 12▌` | `Élément 12bon▌` | `refused: Élément 12▌` |
| Commit | ListBullet | refused | gen/lists-details-code.md | Value | 20 | `Puce niveau 2 avec $pas` | `Puce niveau 2 avec 4▌` | `Puce niveau 2 avec 4bon▌` | `refused: Puce niveau 2 avec 4▌` |
| Commit | ListNumbered | refused | gen/lists-details-code.md | Value | 11 | `Troisième $pas` | `Troisième 4▌` | `Troisième 4bon▌` | `refused: Troisième 4▌` |
| Commit | ListNumbered | refused | demo/monte-cristo.md | Plain | 9 | `**Danglars** -> le baron Danglars, banquier` | `Danglars ▌→ le baron Danglars, banquier` | `Danglars bon▌→ le baron Danglars, banquier` | `refused: Danglars ▌→ le baron Danglars, banquier` |
| DeleteSurrounding | Paragraph | refused | demo/syntaxe.md | Plain | 27 | `` `a -> b` s'affiche : Paris -> Lisbonne. `` | `a -> b s'affiche : Paris → ▌Lisbonne.` | `a -> b s'affiche : Paris →▌isbonne.` | `refused: a -> b s'affiche : Paris → ▌Lisbonne.` |
| DeleteSurrounding | Paragraph | refused | demo/syntaxe.md | Bold | 77 | `` …*gras**, `*italique*` donne *italique*, `***les deux***` donne ***les deux*** et `~~barré~… `` | `…donne italique, ***les deux*** donne les deux▌ et ~~barré~~ donne barré.` | `… donne italique, ***les deux*** donne les deu▌et ~~barré~~ donne barré.` | `refused: …donne italique, ***les deux*** donne les deux▌ et ~~barré~~ donne barré.` |
| DeleteSurrounding | ListNumbered | refused | demo/monte-cristo.md | Plain | 18 | `**Fernand Mondego** -> le comte de Morcerf` | `Fernand Mondego → ▌le comte de Morcerf` | `Fernand Mondego →▌e comte de Morcerf` | `refused: Fernand Mondego → ▌le comte de Morcerf` |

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

