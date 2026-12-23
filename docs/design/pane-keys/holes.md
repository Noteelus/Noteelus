# Pane Key Bench — Baseline Holes

- Notes: 21 (15 demo + 6 generated)
- Targets: 684
- Carets played: 20208/20208
- Pure plays: 499192
- Pure holes: 3
- Stale results: 0

Classes: `ok` = matched expected text, caret, and invariants; `refused` = rejected edit / blocked cursor move; `rawmark` = leaked source syntax or error chip in shown text; `wrong` = mutated text/caret differently from expected; `exception` = threw; `stale` = writer/bench mismatch (bug if non-zero).

## Table 1 — Kind × Edit Key (`holes/plays`)

| Kind | Backspace | Delete | Letter | Punct | Paste2 | Cut1 | Replace | Total |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Paragraph | 0/7337 | 0/7337 | 0/7430 | 0/126310 | 0/7430 | 0/7337 | 0/7337 | 0/170518 |
| Title | 0/1291 | 0/1291 | 0/1379 | 0/23443 | 0/1379 | 0/1291 | 0/1291 | 0/31365 |
| Quote | 0/422 | 0/422 | 0/433 | 0/7361 | 0/433 | 0/422 | 0/422 | 0/9915 |
| CalloutTitle | 0/185 | 0/185 | 0/204 | 0/3468 | 0/204 | 0/185 | 0/185 | 0/4616 |
| CalloutBody | 0/1305 | 0/1305 | 0/1324 | 0/22508 | 0/1324 | 0/1305 | 0/1305 | 0/30376 |
| ListBullet | 0/1321 | 0/1321 | 0/1359 | 0/23103 | 0/1359 | 0/1321 | 0/1321 | 0/31105 |
| ListNumbered | 0/750 | 0/750 | 0/770 | 0/13090 | 0/770 | 0/750 | 0/750 | 0/17630 |
| ListCheckbox | 0/816 | 0/816 | 0/844 | 0/14348 | 0/844 | 0/816 | 0/816 | 0/19300 |
| DetailsLabel | 0/199 | 0/199 | 0/209 | 0/3553 | 0/209 | 0/199 | 0/199 | 0/4767 |
| Code | 0/2342 | 0/2342 | 0/2355 | 0/40035 | 0/2355 | 0/2342 | 0/2342 | 0/54113 |
| TableHeader | 0/393 | 0/393 | 0/450 | 1/7650 | 0/450 | 0/393 | 0/393 | 1/10122 |
| TableCell | 0/3084 | 0/3084 | 0/3363 | 2/57171 | 0/3363 | 0/3084 | 0/3084 | 2/76233 |
| TableCaption | 0/79 | 0/79 | 0/88 | 0/1496 | 0/88 | 0/79 | 0/79 | 0/1988 |
| **Total** | **0/19524** | **0/19524** | **0/20208** | **3/343536** | **0/20208** | **0/19524** | **0/19524** | **3/462048** |

## Table 2 — Kind × Navigation & Phone IME Key (`holes/plays`)

| Kind | Left | Right | Composing | Commit | Autocorrect | DeleteSurrounding | Total |
|---|---:|---:|---:|---:|---:|---:|---:|
| Paragraph | 0/7337 | 0/7337 | 0/456 | 0/456 | 0/213 | 0/270 | 0/16069 |
| Title | 0/1291 | 0/1291 | 0/435 | 0/435 | 0/314 | 0/260 | 0/4026 |
| Quote | 0/422 | 0/422 | 0/51 | 0/51 | 0/28 | 0/30 | 0/1004 |
| CalloutTitle | 0/185 | 0/185 | 0/67 | 0/67 | 0/44 | 0/36 | 0/584 |
| CalloutBody | 0/1305 | 0/1305 | 0/91 | 0/91 | 0/41 | 0/54 | 0/2887 |
| ListBullet | 0/1321 | 0/1321 | 0/186 | 0/186 | 0/110 | 0/111 | 0/3235 |
| ListNumbered | 0/750 | 0/750 | 0/100 | 0/100 | 0/61 | 0/60 | 0/1821 |
| ListCheckbox | 0/816 | 0/816 | 0/140 | 0/140 | 0/92 | 0/84 | 0/2088 |
| DetailsLabel | 0/199 | 0/199 | 0/46 | 0/46 | 0/32 | 0/27 | 0/549 |
| Code | 0/2342 | 0/2342 | 0/65 | 0/65 | 0/28 | 0/39 | 0/4881 |
| TableHeader | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 |
| TableCell | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 |
| TableCaption | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 |
| **Total** | **0/15968** | **0/15968** | **0/1637** | **0/1637** | **0/963** | **0/971** | **0/37144** |

## Table 3 — Class × Key

| Class | Backspace | Delete | Letter | Punct | Paste2 | Cut1 | Replace | Left | Right | Composing | Commit | Autocorrect | DeleteSurrounding | Total |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| ok | 19524 | 19524 | 20208 | 343533 | 20208 | 19524 | 19524 | 15968 | 15968 | 1637 | 1637 | 963 | 971 | 499189 |
| refused | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| rawmark | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| wrong | 0 | 0 | 0 | 3 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 3 |
| exception | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| stale | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| **Total holes** | **0** | **0** | **0** | **3** | **0** | **0** | **0** | **0** | **0** | **0** | **0** | **0** | **0** | **3** |
| **Total plays** | **19524** | **19524** | **20208** | **343536** | **20208** | **19524** | **19524** | **15968** | **15968** | **1637** | **1637** | **963** | **971** | **499192** |

## Table 4 — Mark at Caret × Key (`holes/plays`)

| Mark | Backspace | Delete | Letter | Punct | Paste2 | Cut1 | Replace | Left | Right | Composing | Commit | Autocorrect | DeleteSurrounding | Total |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Plain | 0/12212 | 0/12214 | 0/12505 | 0/212585 | 0/12505 | 0/12214 | 0/12214 | 0/12212 | 0/12214 | 0/1416 | 0/1416 | 0/852 | 0/844 | 0/315403 |
| Bold | 0/410 | 0/422 | 0/426 | 0/7242 | 0/426 | 0/422 | 0/422 | 0/410 | 0/422 | 0/40 | 0/40 | 0/19 | 0/20 | 0/10721 |
| Italic | 0/252 | 0/249 | 0/256 | 0/4352 | 0/256 | 0/249 | 0/249 | 0/252 | 0/249 | 0/31 | 0/31 | 0/19 | 0/20 | 0/6465 |
| Strike | 0/78 | 0/78 | 0/81 | 0/1377 | 0/81 | 0/78 | 0/78 | 0/78 | 0/78 | 0/14 | 0/14 | 0/8 | 0/8 | 0/2051 |
| InlineCode | 0/317 | 0/319 | 0/323 | 0/5491 | 0/323 | 0/319 | 0/319 | 0/317 | 0/319 | 0/25 | 0/25 | 0/13 | 0/15 | 0/8125 |
| Style | 0/161 | 0/155 | 0/161 | 0/2737 | 0/161 | 0/155 | 0/155 | 0/161 | 0/155 | 0/20 | 0/20 | 0/17 | 0/14 | 0/4072 |
| Link | 0/108 | 0/107 | 0/109 | 0/1853 | 0/109 | 0/107 | 0/107 | 0/108 | 0/107 | 0/9 | 0/9 | 0/7 | 0/6 | 0/2746 |
| Value | 0/80 | 0/74 | 0/83 | 0/1411 | 0/83 | 0/74 | 0/74 | 0/80 | 0/74 | 0/16 | 0/16 | 0/0 | 0/4 | 0/2069 |
| Chip | 0/8 | 0/8 | 0/8 | 0/136 | 0/8 | 0/8 | 0/8 | 0/8 | 0/8 | 0/1 | 0/1 | 0/0 | 0/1 | 0/203 |
| CodeBlock | 0/2342 | 0/2342 | 0/2355 | 0/40035 | 0/2355 | 0/2342 | 0/2342 | 0/2342 | 0/2342 | 0/65 | 0/65 | 0/28 | 0/39 | 0/58994 |
| TableSource | 0/3556 | 0/3556 | 0/3901 | 3/66317 | 0/3901 | 0/3556 | 0/3556 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 0/0 | 3/88343 |
| **Total** | **0/19524** | **0/19524** | **0/20208** | **3/343536** | **0/20208** | **0/19524** | **0/19524** | **0/15968** | **0/15968** | **0/1637** | **0/1637** | **0/963** | **0/971** | **3/499192** |

## Most Frequent Hole Shapes

| # | Count | Shape (`class | kind | key | mark | pos`) |
|---:|---:|---|
| 1 | 1 | `wrong \| TableCell \| Punct(\) \| TableSource \| middle` |
| 2 | 1 | `wrong \| TableCell \| Punct(\|) \| TableSource \| middle` |
| 3 | 1 | `wrong \| TableHeader \| Punct(\) \| TableSource \| middle` |

## Table 5 — Shortest Examples per Non-Empty Cell (up to 3)

The caret is drawn as ▌. Source = the source of the block (of the cell, for a table) the key was played in, line ends as ⏎. Mark = what is at the caret. A text longer than 90 characters is cut to a window around the caret.

| Key | Kind | Class | Note | Mark | Caret | Source | Shown | Expected | Got |
|---|---|---|---|---|---:|---|---|---|---|
| Punct(`\`) | TableHeader | wrong | gen/tables.md | TableSource | 2 | `P \\| U` | `P ▌\| U` | `P \▌\| U` | `P ▌\\\| U` |
| Punct(`\|`) | TableCell | wrong | gen/tables.md | TableSource | 1 | `\=prix` | `\▌=prix` | `\\|▌=prix` | `\|▌=prix` |
| Punct(`\`) | TableCell | wrong | gen/tables.md | TableSource | 2 | `3 \\| 5` | `3 ▌\| 5` | `3 \▌\| 5` | `3 ▌\\\| 5` |

## Part B — Real Pane (`TestScene`)

### Agreement (sampled pure plays on `lisbonne-valise.md` & `lisbonne-budget.md`)

- Sampled plays: 40
- Matched pure outcome: 40
- `pane-differs`: 0

### Borders between blocks (`lisbonne-valise.md` & `lisbonne-budget.md`)

| Border play | Holes (`refused`) / Plays |
|---|---:|
| BorderBackspace | 0/19 |
| BorderDelete | 0/18 |
| BorderDown | 0/31 |
| BorderLeft | 0/19 |
| BorderRight | 0/18 |
| BorderUp | 0/31 |

