# After: the real window, 12 November 2026

The same measure as docs/perf/before.md (Noteelus --perf-run on the packaged app, three runs on the
owner's Mac, 120 Hz, the window the size of the screen), after the three fixes of the evening:

1. `-XX:+ExplicitGCInvokesConcurrent` (Noteelus.cfg, and the Windows app's): Skiko's System.gc()
   every 30 s no longer stops the window for a full collection.
2. The explorer's panel reads its animated width, fade and icon size when the bar is measured and
   drawn, not when it is composed (DesktopActionBar).
3. The editor's line numbers are measured on a width of their own, not the editor's
   (TextFieldWithLineCount): a change of the editor's width no longer lays out every number again.

The look does not change: the 48 pictures of ThemeSnapshotTest and AppWorkLookTest are byte-identical
before and after (cmp). So are the animations, checked again by the review of 13 November: the
first PanelLookTest drew each of its pictures at time zero, which ended the animation at once and
showed the panel already open; it now draws them at the clock's time. Every 16 ms frame of the
explorer's opening and closing and of the split's return from the compact layout, in both themes
(260 pictures), and the line numbers of notes of 9, 10, 99, 100 and 1,000 lines, on and off, at
three text sizes, in both fonts and both themes (144 pictures), are byte-identical before and after.
Two of the frames, the explorer's opening 96 ms after the click, are in this folder
(`explorer-opening-96ms-*.png`).

## What changed, in plain words

- **The explorer's panel with a long note open**, the owner's lag: in the first half second of
  10 openings, 586 frames drawn (319 before, 600 due), 21 missed a refresh (286 before), 5 over
  16.7 ms (129), median 8.3 ms (16.5), the work of a frame 5.8 ms (14.8). The closing: 14 of 600
  missed a refresh (291 of 328).
- With the short « Bienvenue »: 15 of 1,138 frames missed a refresh (25 of 1,126), 3.3 ms of work
  a frame (3.8).
- **The collector**: no full collection any more (6 a session before, about 61 ms each); the
  longest pause of a session 22 to 26 ms (61), all pauses 431 to 469 ms a session (735 to 754).
- **The split's animations**: the compact layout to both panes, 4 of 121 frames missed a refresh
  (40 of 83); the lock screen lifting, 6 of 96 (37 of 62); the window resized, p90 11.7 and 8.9 ms
  (25 and 23).
- **Not changed**: the first opening of each panel (the explorer's first frame 44 ms after the
  click, a block's first menu 34 ms: classes loaded and code run for the first time; Réglages'
  first opening 57 to 129 ms across the three runs, 58 to 88 before, too spread to compare: the
  gear's own hover animation plays in some runs and not in others), and the start (first frame 1.34 s, usable 1.47 s: within the runs' spread of the before).
- Typing reads a little slower in these three runs than in the before's (the editor's p99 17.0 ms,
  12.2 before); the same typing steps measured twice with and without the line numbers' fix, on the
  same build, are the same (p99 15 to 23 ms either way): it is the machine's spread, the Mac having
  run the measure for half an hour by then.

## What is left of the explorer's lag, and the two ways to remove it

With a note of 236 lines open, a frame of the panel's opening still costs about 5.8 ms of work:
the panel pushes the editor, whose width changes at every frame, and the editor wraps and draws
the whole note again each time (`TextDelegate.layoutText`, `TextFieldDelegate.draw` in the readings
above). It fits in a refresh of the 120 Hz screen on this Mac with this note; a note several times
longer, or a slower machine, would miss refreshes again. Neither way below is built: the owner
chooses from pictures.

1. **The text laid out once and clipped while the panel moves, wrapped again at the end.** The
   editor keeps the wrapping it had when the click came; the panel still pushes it, and its right
   edge is cut by the pane while it moves. At the middle of the opening the lines are still as long
   as before, their ends hidden under the pane; when the panel stops, the text wraps once to its
   new width, in one step. At the closing it is the reverse: the text keeps its narrow wrapping, a
   blank band grows at its right, and it widens at the end.
2. **The panel slides over the editor instead of pushing it.** The editor and the pane do not move
   or change width at all while the panel is open: the panel covers the left of the editor, with
   its shadow. At the middle of the opening the note is exactly as before the click, its left part
   under the panel. Nothing is wrapped again, ever; but the start of each line is hidden while the
   explorer is open, which changes what the open panel is for (a place to pick a note, not to work
   beside).

## The median of the three runs

Start: first frame 1340.9 ms after the JVM started, first usable frame 1465.7 ms (each run: 1347.9 / 1340.9 / 1178.4 and 1492.4 / 1465.7 / 1302.5).

| step | times | frames | frame median ms | p90 | p99 | worst | missed a refresh | > 16.7 ms | > 33 ms | drawing median ms | drawing worst | input to frame median ms | worst | lasts ms | main thread busy ms, each time | GC pauses | GC ms | longest GC ms |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| start: first frames | 1 | 3 | 102.2 | 363.0 | 363.0 | 363.0 | 3 | 3 | 2 | 52.5 | 363.0 | 0.0 | 0.0 | 0.0 | 486.3 | 0 | 0.0 | 0.0 |
| idle, 3 s | 1 | 0 | 0.0 | 0.0 | 0.0 | 0.0 | 0 | 0 | 0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0 | 0.0 | 0.0 |
| explorer: opening, 1st | 1 | 147 | 8.4 | 12.1 | 31.8 | 44.0 | 13 | 6 | 1 | 0.8 | 43.7 | 44.0 | 44.0 | 1391.1 | 645.0 | 0 | 0.0 | 0.0 |
| explorer: opening, 1st, first 0.5 s | 1 | 39 | 10.3 | 20.4 | 44.0 | 44.0 | 11 | 5 | 1 | 8.6 | 43.7 | 44.0 | 44.0 | 491.2 | 456.5 | 0 | 0.0 | 0.0 |
| explorer: closing, 1st | 1 | 113 | 8.3 | 9.5 | 11.5 | 12.4 | 0 | 0 | 0 | 2.9 | 9.5 | 9.7 | 9.7 | 930.5 | 379.3 | 0 | 0.0 | 0.0 |
| explorer: closing, 1st, first 0.5 s | 1 | 61 | 8.3 | 9.5 | 12.4 | 12.4 | 0 | 0 | 0 | 4.7 | 9.5 | 9.7 | 9.7 | 498.1 | 315.4 | 0 | 0.0 | 0.0 |
| explorer: opening | 19 | 3089 | 8.3 | 9.3 | 11.9 | 22.4 | 24 | 3 | 0 | 0.4 | 16.7 | 8.4 | 14.8 | 1348.3 | 310.6 | 21 | 79.0 | 12.0 |
| explorer: opening, first 0.5 s | 19 | 1138 | 8.3 | 9.6 | 13.0 | 22.4 | 15 | 3 | 0 | 3.3 | 16.7 | 8.4 | 14.8 | 495.0 | 238.4 | 17 | 58.0 | 12.0 |
| explorer: closing | 19 | 2144 | 8.3 | 9.2 | 10.8 | 19.8 | 10 | 2 | 0 | 1.8 | 15.3 | 4.3 | 6.8 | 925.0 | 236.6 | 12 | 49.0 | 10.0 |
| explorer: closing, first 0.5 s | 19 | 1159 | 8.3 | 9.2 | 11.8 | 19.8 | 8 | 2 | 0 | 2.8 | 15.3 | 4.3 | 6.8 | 494.9 | 195.8 | 11 | 46.0 | 10.0 |
| Réglages: opening, 1st | 1 | 20 | 8.3 | 9.1 | 68.3 | 68.3 | 1 | 1 | 1 | 0.4 | 68.2 | 68.3 | 68.3 | 221.0 | 87.5 | 0 | 0.0 | 0.0 |
| Réglages: opening, 1st, first 0.5 s | 1 | 20 | 8.3 | 9.1 | 68.3 | 68.3 | 1 | 1 | 1 | 0.4 | 68.2 | 68.3 | 68.3 | 221.0 | 87.5 | 0 | 0.0 | 0.0 |
| Réglages: closing, 1st | 1 | 4 | 3.4 | 12.7 | 12.7 | 12.7 | 1 | 0 | 0 | 0.4 | 12.6 | 12.7 | 12.7 | 23.8 | 17.8 | 0 | 0.0 | 0.0 |
| Réglages: closing, 1st, first 0.5 s | 1 | 4 | 3.4 | 12.7 | 12.7 | 12.7 | 1 | 0 | 0 | 0.4 | 12.6 | 12.7 | 12.7 | 23.8 | 17.8 | 0 | 0.0 | 0.0 |
| Réglages: opening | 5 | 102 | 8.3 | 9.3 | 11.4 | 12.0 | 0 | 0 | 0 | 0.3 | 11.9 | 10.9 | 12.0 | 160.3 | 28.2 | 0 | 0.0 | 0.0 |
| Réglages: opening, first 0.5 s | 5 | 102 | 8.3 | 9.3 | 11.4 | 12.0 | 0 | 0 | 0 | 0.3 | 11.9 | 10.9 | 12.0 | 160.3 | 28.2 | 0 | 0.0 | 0.0 |
| Réglages: closing | 5 | 20 | 7.0 | 8.5 | 9.2 | 9.2 | 0 | 0 | 0 | 0.5 | 8.1 | 7.5 | 8.2 | 23.7 | 12.9 | 0 | 0.0 | 0.0 |
| Réglages: closing, first 0.5 s | 5 | 20 | 7.0 | 8.5 | 9.2 | 9.2 | 0 | 0 | 0 | 0.5 | 8.1 | 7.5 | 8.2 | 23.7 | 12.9 | 0 | 0.0 | 0.0 |
| explorer, long note: opening | 10 | 1612 | 8.3 | 9.6 | 13.6 | 24.4 | 32 | 7 | 0 | 0.4 | 18.2 | 9.8 | 13.9 | 1348.8 | 452.7 | 19 | 75.0 | 10.0 |
| explorer, long note: opening, first 0.5 s | 10 | 586 | 8.3 | 10.5 | 15.9 | 24.1 | 21 | 5 | 0 | 5.8 | 18.2 | 9.8 | 13.9 | 497.5 | 363.9 | 15 | 66.0 | 10.0 |
| explorer, long note: closing | 10 | 1119 | 8.3 | 9.7 | 14.0 | 18.9 | 24 | 3 | 0 | 3.8 | 14.6 | 6.2 | 7.6 | 926.0 | 394.4 | 15 | 75.0 | 9.0 |
| explorer, long note: closing, first 0.5 s | 10 | 600 | 8.2 | 9.8 | 14.8 | 18.1 | 14 | 2 | 0 | 5.3 | 14.6 | 6.2 | 7.6 | 495.4 | 339.9 | 15 | 66.0 | 9.0 |
| block menu: opening, 1st | 1 | 24 | 8.3 | 9.2 | 34.2 | 34.2 | 1 | 1 | 1 | 0.5 | 34.0 | 34.2 | 34.2 | 215.9 | 59.3 | 0 | 0.0 | 0.0 |
| block menu: opening, 1st, first 0.5 s | 1 | 24 | 8.3 | 9.2 | 34.2 | 34.2 | 1 | 1 | 1 | 0.5 | 34.0 | 34.2 | 34.2 | 215.9 | 59.3 | 0 | 0.0 | 0.0 |
| block menu: closing, 1st | 1 | 40 | 8.3 | 8.9 | 9.4 | 9.4 | 0 | 0 | 0 | 0.3 | 1.8 | 6.4 | 6.4 | 316.4 | 34.4 | 0 | 0.0 | 0.0 |
| block menu: closing, 1st, first 0.5 s | 1 | 40 | 8.3 | 8.9 | 9.4 | 9.4 | 0 | 0 | 0 | 0.3 | 1.8 | 6.4 | 6.4 | 316.4 | 34.4 | 0 | 0.0 | 0.0 |
| block menu: opening | 5 | 119 | 8.3 | 9.2 | 13.3 | 14.7 | 3 | 0 | 0 | 0.3 | 13.5 | 12.1 | 13.7 | 194.2 | 29.6 | 0 | 0.0 | 0.0 |
| block menu: opening, first 0.5 s | 5 | 119 | 8.3 | 9.2 | 13.3 | 14.7 | 3 | 0 | 0 | 0.3 | 13.5 | 12.1 | 13.7 | 194.2 | 29.6 | 0 | 0.0 | 0.0 |
| block menu: closing | 5 | 197 | 8.3 | 9.1 | 11.7 | 13.1 | 1 | 0 | 0 | 0.2 | 1.7 | 2.0 | 2.1 | 312.1 | 23.4 | 0 | 0.0 | 0.0 |
| block menu: closing, first 0.5 s | 5 | 197 | 8.3 | 9.1 | 11.7 | 13.1 | 1 | 0 | 0 | 0.2 | 1.7 | 2.0 | 2.1 | 312.1 | 23.4 | 0 | 0.0 | 0.0 |
| sub-menu: opening, 1st | 1 | 21 | 8.2 | 9.3 | 21.3 | 21.3 | 1 | 1 | 0 | 0.3 | 11.2 | 1.2 | 1.2 | 332.2 | 26.3 | 0 | 0.0 | 0.0 |
| sub-menu: opening, 1st, first 0.5 s | 1 | 21 | 8.2 | 9.3 | 21.3 | 21.3 | 1 | 1 | 0 | 0.3 | 11.2 | 1.2 | 1.2 | 332.2 | 26.3 | 0 | 0.0 | 0.0 |
| sub-menu: opening | 3 | 62 | 8.3 | 9.2 | 19.6 | 19.6 | 3 | 3 | 0 | 0.2 | 11.3 | 0.7 | 0.8 | 329.9 | 22.8 | 0 | 0.0 | 0.0 |
| sub-menu: opening, first 0.5 s | 3 | 62 | 8.3 | 9.2 | 19.6 | 19.6 | 3 | 3 | 0 | 0.2 | 11.3 | 0.7 | 0.8 | 329.9 | 22.8 | 0 | 0.0 | 0.0 |
| notes: switching, 1st | 1 | 41 | 8.3 | 8.7 | 15.6 | 15.6 | 1 | 0 | 0 | 0.4 | 14.5 | 8.4 | 8.4 | 340.1 | 58.9 | 0 | 0.0 | 0.0 |
| notes: switching, 1st, first 0.5 s | 1 | 41 | 8.3 | 8.7 | 15.6 | 15.6 | 1 | 0 | 0 | 0.4 | 14.5 | 8.4 | 8.4 | 340.1 | 58.9 | 0 | 0.0 | 0.0 |
| notes: switching | 8 | 323 | 8.3 | 9.1 | 26.9 | 53.1 | 11 | 7 | 2 | 0.4 | 51.0 | 6.5 | 10.3 | 340.3 | 71.4 | 1 | 6.0 | 6.0 |
| notes: switching, first 0.5 s | 8 | 323 | 8.3 | 9.1 | 26.9 | 53.1 | 11 | 7 | 2 | 0.4 | 51.0 | 6.5 | 10.3 | 340.3 | 71.4 | 1 | 6.0 | 6.0 |
| layout: to compact, 1st | 1 | 84 | 8.3 | 9.3 | 12.8 | 12.8 | 1 | 0 | 0 | 0.2 | 12.6 | 12.8 | 12.8 | 699.8 | 60.9 | 0 | 0.0 | 0.0 |
| layout: to compact, 1st, first 0.5 s | 1 | 60 | 8.3 | 9.2 | 12.8 | 12.8 | 1 | 0 | 0 | 0.2 | 12.6 | 12.8 | 12.8 | 495.5 | 50.9 | 0 | 0.0 | 0.0 |
| layout: compact to both, 1st | 1 | 107 | 8.3 | 9.7 | 15.2 | 18.5 | 3 | 1 | 0 | 0.3 | 16.7 | 15.6 | 15.6 | 903.3 | 302.1 | 1 | 6.0 | 6.0 |
| layout: compact to both, 1st, first 0.5 s | 1 | 58 | 8.3 | 9.9 | 18.5 | 18.5 | 2 | 1 | 0 | 5.9 | 16.7 | 15.6 | 15.6 | 494.9 | 275.3 | 1 | 6.0 | 6.0 |
| layout: to pane alone, 1st | 1 | 24 | 8.3 | 9.2 | 19.4 | 19.4 | 1 | 1 | 0 | 0.5 | 18.5 | 19.4 | 19.4 | 203.6 | 40.0 | 0 | 0.0 | 0.0 |
| layout: to pane alone, 1st, first 0.5 s | 1 | 24 | 8.3 | 9.2 | 19.4 | 19.4 | 1 | 1 | 0 | 0.5 | 18.5 | 19.4 | 19.4 | 203.6 | 40.0 | 0 | 0.0 | 0.0 |
| layout: pane alone to both, 1st | 1 | 19 | 8.3 | 9.5 | 14.6 | 14.6 | 1 | 0 | 0 | 0.5 | 9.4 | 9.6 | 9.6 | 150.1 | 26.6 | 0 | 0.0 | 0.0 |
| layout: pane alone to both, 1st, first 0.5 s | 1 | 19 | 8.3 | 9.5 | 14.6 | 14.6 | 1 | 0 | 0 | 0.5 | 9.4 | 9.6 | 9.6 | 150.1 | 26.6 | 0 | 0.0 | 0.0 |
| layout: to compact | 2 | 168 | 8.3 | 9.1 | 13.9 | 18.4 | 2 | 1 | 0 | 0.2 | 11.0 | 8.9 | 11.2 | 690.0 | 67.2 | 0 | 0.0 | 0.0 |
| layout: to compact, first 0.5 s | 2 | 121 | 8.3 | 9.1 | 11.7 | 13.9 | 1 | 0 | 0 | 0.2 | 11.0 | 8.9 | 11.2 | 499.2 | 54.3 | 0 | 0.0 | 0.0 |
| layout: compact to both | 2 | 215 | 8.3 | 9.4 | 13.3 | 16.9 | 4 | 1 | 0 | 0.2 | 15.0 | 11.7 | 13.3 | 891.8 | 277.0 | 4 | 14.0 | 7.0 |
| layout: compact to both, first 0.5 s | 2 | 121 | 8.3 | 9.6 | 14.8 | 16.9 | 4 | 1 | 0 | 5.2 | 15.0 | 11.7 | 13.3 | 495.7 | 258.1 | 4 | 14.0 | 7.0 |
| layout: to pane alone | 2 | 48 | 8.3 | 9.3 | 20.9 | 20.9 | 2 | 1 | 0 | 0.4 | 20.5 | 13.6 | 20.9 | 194.9 | 33.1 | 0 | 0.0 | 0.0 |
| layout: to pane alone, first 0.5 s | 2 | 48 | 8.3 | 9.3 | 20.9 | 20.9 | 2 | 1 | 0 | 0.4 | 20.5 | 13.6 | 20.9 | 194.9 | 33.1 | 0 | 0.0 | 0.0 |
| layout: pane alone to both | 2 | 38 | 8.3 | 9.0 | 10.2 | 10.2 | 0 | 0 | 0 | 0.3 | 8.6 | 6.7 | 8.9 | 149.7 | 18.7 | 0 | 0.0 | 0.0 |
| layout: pane alone to both, first 0.5 s | 2 | 38 | 8.3 | 9.0 | 10.2 | 10.2 | 0 | 0 | 0 | 0.3 | 8.6 | 6.7 | 8.9 | 149.7 | 18.7 | 0 | 0.0 | 0.0 |
| editor: 80 keys | 1 | 242 | 5.0 | 9.5 | 17.0 | 24.0 | 8 | 3 | 0 | 2.2 | 16.8 | 16.1 | 16.1 | 5868.7 | 1113.5 | 5 | 28.0 | 7.0 |
| pane paragraph: 40 keys | 1 | 123 | 4.9 | 10.1 | 19.4 | 27.5 | 5 | 3 | 0 | 2.0 | 17.3 | 16.9 | 16.9 | 2973.9 | 593.6 | 1 | 8.0 | 7.0 |
| table cell: 20 keys | 1 | 118 | 8.3 | 9.5 | 21.9 | 28.6 | 6 | 5 | 0 | 0.5 | 21.0 | 3.7 | 3.7 | 1910.3 | 311.1 | 3 | 7.0 | 6.0 |
| wheel: down to the end | 1 | 991 | 8.1 | 9.3 | 13.9 | 108.5 | 11 | 6 | 3 | 0.8 | 33.2 | 1.4 | 1.4 | 8444.4 | 1888.0 | 5 | 12.0 | 4.0 |
| wheel: back to the top | 1 | 1000 | 8.1 | 9.2 | 11.1 | 18.0 | 7 | 1 | 0 | 0.7 | 8.9 | 1.3 | 1.3 | 8317.5 | 1460.2 | 2 | 7.0 | 4.0 |
| pointer: down the pane | 1 | 237 | 7.7 | 8.6 | 9.3 | 10.6 | 0 | 0 | 0 | 0.2 | 1.4 | 3.0 | 3.0 | 1934.7 | 199.1 | 3 | 4.0 | 3.0 |
| handle: drag a line | 1 | 104 | 8.2 | 8.7 | 9.3 | 9.5 | 0 | 0 | 0 | 0.1 | 2.4 | 1.7 | 1.7 | 858.0 | 78.3 | 0 | 0.0 | 0.0 |
| window: narrower | 1 | 61 | 2.7 | 11.7 | 18.9 | 18.9 | 4 | 1 | 0 | 0.8 | 15.0 | 1.3 | 1.3 | 645.2 | 288.2 | 0 | 0.0 | 0.0 |
| window: wider | 1 | 61 | 4.8 | 8.9 | 14.5 | 14.5 | 1 | 0 | 0 | 0.6 | 9.1 | 8.1 | 8.1 | 654.3 | 267.6 | 1 | 5.0 | 5.0 |
| lock: locking, 1st | 1 | 32 | 8.3 | 9.1 | 20.5 | 20.5 | 1 | 1 | 0 | 0.9 | 20.1 | 20.5 | 20.5 | 272.4 | 51.4 | 0 | 0.0 | 0.0 |
| lock: locking, 1st, first 0.5 s | 1 | 32 | 8.3 | 9.1 | 20.5 | 20.5 | 1 | 1 | 0 | 0.9 | 20.1 | 20.5 | 20.5 | 272.4 | 51.4 | 0 | 0.0 | 0.0 |
| lock: opening, 1st | 1 | 109 | 8.3 | 9.1 | 25.2 | 27.5 | 2 | 2 | 0 | 0.3 | 25.6 | 99.9 | 99.9 | 1300.5 | 320.9 | 3 | 7.0 | 4.0 |
| lock: opening, 1st, first 0.5 s | 1 | 46 | 8.3 | 10.0 | 27.5 | 27.5 | 2 | 2 | 0 | 6.0 | 25.6 | 99.9 | 99.9 | 496.5 | 289.6 | 3 | 7.0 | 4.0 |
| lock: locking | 2 | 64 | 8.3 | 9.1 | 9.5 | 9.5 | 0 | 0 | 0 | 0.7 | 6.3 | 5.5 | 6.5 | 250.2 | 29.9 | 0 | 0.0 | 0.0 |
| lock: locking, first 0.5 s | 2 | 64 | 8.3 | 9.1 | 9.5 | 9.5 | 0 | 0 | 0 | 0.7 | 6.3 | 5.5 | 6.5 | 250.2 | 29.9 | 0 | 0.0 | 0.0 |
| lock: opening | 2 | 220 | 8.3 | 9.1 | 22.7 | 26.1 | 6 | 4 | 0 | 0.3 | 25.7 | 91.1 | 97.3 | 1283.6 | 298.1 | 6 | 16.0 | 5.0 |
| lock: opening, first 0.5 s | 2 | 96 | 8.3 | 9.6 | 26.1 | 26.1 | 6 | 4 | 0 | 5.4 | 25.7 | 91.1 | 97.3 | 492.4 | 268.0 | 6 | 16.0 | 5.0 |

## Run 1: where the long frames (over 20.0 ms) spent their time

Each count is one reading of the main thread's stack, every 2 ms, during a long frame.

### start: first frames: 3 long frames, 35 readings

- by kind: composing 14, other 10, measuring 9, drawing 2
- innermost function (the code that ran): `ClassLoader.defineClass1` 3, `CWrapper$NSWindow.isKeyWindow` 2, `Intrinsics.areEqual` 2, `Unsafe.allocateInstance` 2, `MethodHandleNatives.resolve` 2, `DepthSortedSet.remove` 1, `RectManager.scheduleDebounceCallback` 1, `DistinctFlowImpl$collect$2.emit` 1, `Operation$UpdateValue.execute` 1, `SharedFlowImpl.updateBufferLocked` 1
- innermost function of the app or of Compose: `AwtWindow_desktopKt$AwtWindow$4$1$showJob$1.invokeSuspend` 4, `TimedEventQueue.dispatchEvent` 3, `FlushCoroutineDispatcher.flush$lambda$0` 2, `DepthSortedSet.remove` 1, `RectManager.scheduleDebounceCallback` 1, `Operation$UpdateValue.execute` 1, `ParagraphBuilder.makeOps` 1, `NodeCoordinator.toCoordinator` 1, `EditorViewModel$special$$inlined$map$1$2.emit` 1, `NodeCoordinator.rectInParent$ui` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 5, `TextFieldWithLineCountKt.TextFieldWithLineCount` 4, `AppKt.App` 4, `TwoPaneLayout_desktopKt.TwoPaneLayout` 3, `NavHostKt.AppNavigation` 3, `NoteeMainScreenKt.NoteeMainScreen` 3, `EditorScreenKt.EditorScreen` 2, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 2, `ComposableSingletons.lambda_1401484063` 1, `EditorViewModel.collect` 1

### explorer: opening, 1st: 2 long frames, 28 readings

- by kind: composing 15, measuring 9, other 3, drawing 1
- innermost function (the code that ran): `ParagraphKt._nLayout` 2, `Object.hashCode` 2, `Inflater.inflateBytesBytes` 2, `ClassLoader.defineClass1` 2, `BuildersKt__Builders_commonKt.async` 1, `BonsaiKt$Bonsai$lambda$16$0$1$0$$inlined$items$default$4.invoke` 1, `RandomAccessFile.readBytes0` 1, `FontCollectionKt._nFindTypefaces` 1, `ParagraphBuilder.prepareDefaultStyle` 1, `BufferedChannel.send$suspendImpl` 1
- innermost function of the app or of Compose: `NoteeMainScreenKt.BonsaiContent` 2, `NoteeMainScreenKt.ExplorerContent` 2, `ParagraphLayouter.layoutParagraph` 2, `FontCache.loadPlatformTypes-RetOiIg$ui_text` 2, `TimedEventQueue.dispatchEvent` 1, `SkiaParagraph.receiveLineMetrics` 1, `BonsaiKt$Bonsai$lambda$16$0$1$0$$inlined$items$default$4.invoke` 1, `ParagraphBuilder.prepareDefaultStyle` 1, `ScopeMap.contains-impl` 1, `ThreadMap.find` 1
- functions of the app on the stack: `NoteeMainScreenKt.ExplorerContent` 9, `DesktopActionBarKt.DesktopActionBar` 8, `NoteeMainScreenKt.NoteeMainScreen` 7, `NoteeMainScreenKt.BonsaiContent` 3, `ExplorerTreeKt.ExplorerTree` 2, `BonsaiKt.invoke` 2, `TreeKt.Tree` 2, `NoteeMainScreenKt.hiddenWhile` 2, `ReadWhenMeasuredNode.measure-3p2s80s` 2, `AnimatedIconKt.AnimatedIcon-oC9nPe0` 1

### explorer: opening, 1st, first 0.5 s: 2 long frames, 28 readings

- by kind: composing 15, measuring 9, other 3, drawing 1
- innermost function (the code that ran): `ParagraphKt._nLayout` 2, `Object.hashCode` 2, `Inflater.inflateBytesBytes` 2, `ClassLoader.defineClass1` 2, `BuildersKt__Builders_commonKt.async` 1, `BonsaiKt$Bonsai$lambda$16$0$1$0$$inlined$items$default$4.invoke` 1, `RandomAccessFile.readBytes0` 1, `FontCollectionKt._nFindTypefaces` 1, `ParagraphBuilder.prepareDefaultStyle` 1, `BufferedChannel.send$suspendImpl` 1
- innermost function of the app or of Compose: `NoteeMainScreenKt.BonsaiContent` 2, `NoteeMainScreenKt.ExplorerContent` 2, `ParagraphLayouter.layoutParagraph` 2, `FontCache.loadPlatformTypes-RetOiIg$ui_text` 2, `TimedEventQueue.dispatchEvent` 1, `SkiaParagraph.receiveLineMetrics` 1, `BonsaiKt$Bonsai$lambda$16$0$1$0$$inlined$items$default$4.invoke` 1, `ParagraphBuilder.prepareDefaultStyle` 1, `ScopeMap.contains-impl` 1, `ThreadMap.find` 1
- functions of the app on the stack: `NoteeMainScreenKt.ExplorerContent` 9, `DesktopActionBarKt.DesktopActionBar` 8, `NoteeMainScreenKt.NoteeMainScreen` 7, `NoteeMainScreenKt.BonsaiContent` 3, `ExplorerTreeKt.ExplorerTree` 2, `BonsaiKt.invoke` 2, `TreeKt.Tree` 2, `NoteeMainScreenKt.hiddenWhile` 2, `ReadWhenMeasuredNode.measure-3p2s80s` 2, `AnimatedIconKt.AnimatedIcon-oC9nPe0` 1

### explorer: opening: 1 long frames, 3 readings

- by kind: measuring 1, drawing 1, composing 1
- innermost function (the code that ran): `MeasureAndLayoutDelegate.requestRelayout` 1, `IntOffsetKt.plus-Nv-tHpc` 1, `LayoutModifierNodeCoordinator.getTail` 1
- innermost function of the app or of Compose: `MeasureAndLayoutDelegate.requestRelayout` 1, `IntOffsetKt.plus-Nv-tHpc` 1, `LayoutModifierNodeCoordinator.getTail` 1
- functions of the app on the stack: `ReadWhenMeasuredNode.measure-3p2s80s` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1

### explorer: opening, first 0.5 s: 1 long frames, 3 readings

- by kind: measuring 1, drawing 1, composing 1
- innermost function (the code that ran): `MeasureAndLayoutDelegate.requestRelayout` 1, `IntOffsetKt.plus-Nv-tHpc` 1, `LayoutModifierNodeCoordinator.getTail` 1
- innermost function of the app or of Compose: `MeasureAndLayoutDelegate.requestRelayout` 1, `IntOffsetKt.plus-Nv-tHpc` 1, `LayoutModifierNodeCoordinator.getTail` 1
- functions of the app on the stack: `ReadWhenMeasuredNode.measure-3p2s80s` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1

### Réglages: opening, 1st: 1 long frames, 22 readings

- by kind: composing 18, measuring 3, drawing 1
- innermost function (the code that ran): `ParagraphKt._nLayout` 3, `ClassLoader.defineClass1` 3, `ClassLoader.defineClass0` 2, `Object.clone` 1, `SettingsScreenKt.PercentText` 1, `LookaheadCapablePlaceable.<init>` 1, `VerifyAccess.isModuleAccessible` 1, `CoroutineContext$Element$DefaultImpls.fold` 1, `LockSectionKt.LockSection$lambda$10` 1, `Class.isArray` 1
- innermost function of the app or of Compose: `SettingsScreenKt.SettingsScreen-cTzpE40` 4, `ParagraphLayouter.layoutParagraph` 3, `SliderKt.SliderImpl` 2, `SettingsScreenKt.PercentText` 1, `SettingsComponentsKt.SettingsRowContent-T042LqI` 1, `LookaheadCapablePlaceable.<init>` 1, `ComposableSingletons$SettingsScreenKt.<clinit>` 1, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$28$1` 1, `LockSectionKt.LockSection$lambda$10` 1, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$19` 1
- functions of the app on the stack: `ComposableSingletons.lambda_1401484063` 16, `ActionBarKt.ActionBar` 16, `TwoPaneLayout_desktopKt.TwoPaneLayout` 16, `DesktopActionBarKt.DesktopActionBar` 16, `NoteeMainScreenKt.NoteeMainScreen` 16, `SettingsScreenKt.SettingsScreen-cTzpE40` 15, `SettingsComponentsKt.SettingsCard` 9, `SettingsScreenKt.SettingsScreen_cTzpE40` 8, `SettingsComponentsKt.SettingsRowContent-T042LqI` 6, `SettingsComponentsKt.SettingsRow-hYmLsZ8` 6

### Réglages: opening, 1st, first 0.5 s: 1 long frames, 22 readings

- by kind: composing 18, measuring 3, drawing 1
- innermost function (the code that ran): `ParagraphKt._nLayout` 3, `ClassLoader.defineClass1` 3, `ClassLoader.defineClass0` 2, `Object.clone` 1, `SettingsScreenKt.PercentText` 1, `LookaheadCapablePlaceable.<init>` 1, `VerifyAccess.isModuleAccessible` 1, `CoroutineContext$Element$DefaultImpls.fold` 1, `LockSectionKt.LockSection$lambda$10` 1, `Class.isArray` 1
- innermost function of the app or of Compose: `SettingsScreenKt.SettingsScreen-cTzpE40` 4, `ParagraphLayouter.layoutParagraph` 3, `SliderKt.SliderImpl` 2, `SettingsScreenKt.PercentText` 1, `SettingsComponentsKt.SettingsRowContent-T042LqI` 1, `LookaheadCapablePlaceable.<init>` 1, `ComposableSingletons$SettingsScreenKt.<clinit>` 1, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$28$1` 1, `LockSectionKt.LockSection$lambda$10` 1, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$19` 1
- functions of the app on the stack: `ComposableSingletons.lambda_1401484063` 16, `ActionBarKt.ActionBar` 16, `TwoPaneLayout_desktopKt.TwoPaneLayout` 16, `DesktopActionBarKt.DesktopActionBar` 16, `NoteeMainScreenKt.NoteeMainScreen` 16, `SettingsScreenKt.SettingsScreen-cTzpE40` 15, `SettingsComponentsKt.SettingsCard` 9, `SettingsScreenKt.SettingsScreen_cTzpE40` 8, `SettingsComponentsKt.SettingsRowContent-T042LqI` 6, `SettingsComponentsKt.SettingsRow-hYmLsZ8` 6

### block menu: opening, 1st: 1 long frames, 12 readings

- by kind: composing 11, measuring 1
- innermost function (the code that ran): `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 3, `ClassLoader.defineClass1` 2, `CleanerImpl$PhantomCleanableRef.<init>` 1, `ConcurrentHashMap.transfer` 1, `MenuPosition.topToWindowTop` 1, `NodeCoordinator.placeAt-f8xVGno` 1, `MethodHandleNatives.resolve` 1, `MeasureAndLayoutDelegate.requestRemeasure` 1, `NodeKindKt.autoInvalidateNodeSelf` 1
- innermost function of the app or of Compose: `FontCache.<init>` 3, `MenuKt.DropdownMenuContent-Qj0Zi0g` 1, `NoteeMenuKt.NoteeMenuItem-oSxDymM` 1, `Popup_skikoKt.PopupLayout` 1, `MenuPosition.topToWindowTop` 1, `NodeCoordinator.placeAt-f8xVGno` 1, `MeasureAndLayoutDelegate.requestRemeasure` 1, `Transition$animateTo$1$1$1.invokeSuspend` 1, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 1, `NodeKindKt.autoInvalidateNodeSelf` 1
- functions of the app on the stack: `NoteeMenuKt.NoteeMenuPopup` 8, `NoteeMenuKt.NoteeMenu-ALd7niA` 7, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 7, `NoteeItemMenuKt.PaneMenuBox` 7, `NoteeMenuKt.insetVertically` 1, `NoteeMenuKt.NoteeMenuItem-oSxDymM` 1, `NoteeMenuKt.NoteeDropdownMenu_ILWXrKs` 1

### block menu: opening, 1st, first 0.5 s: 1 long frames, 12 readings

- by kind: composing 11, measuring 1
- innermost function (the code that ran): `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 3, `ClassLoader.defineClass1` 2, `CleanerImpl$PhantomCleanableRef.<init>` 1, `ConcurrentHashMap.transfer` 1, `MenuPosition.topToWindowTop` 1, `NodeCoordinator.placeAt-f8xVGno` 1, `MethodHandleNatives.resolve` 1, `MeasureAndLayoutDelegate.requestRemeasure` 1, `NodeKindKt.autoInvalidateNodeSelf` 1
- innermost function of the app or of Compose: `FontCache.<init>` 3, `MenuKt.DropdownMenuContent-Qj0Zi0g` 1, `NoteeMenuKt.NoteeMenuItem-oSxDymM` 1, `Popup_skikoKt.PopupLayout` 1, `MenuPosition.topToWindowTop` 1, `NodeCoordinator.placeAt-f8xVGno` 1, `MeasureAndLayoutDelegate.requestRemeasure` 1, `Transition$animateTo$1$1$1.invokeSuspend` 1, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 1, `NodeKindKt.autoInvalidateNodeSelf` 1
- functions of the app on the stack: `NoteeMenuKt.NoteeMenuPopup` 8, `NoteeMenuKt.NoteeMenu-ALd7niA` 7, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 7, `NoteeItemMenuKt.PaneMenuBox` 7, `NoteeMenuKt.insetVertically` 1, `NoteeMenuKt.NoteeMenuItem-oSxDymM` 1, `NoteeMenuKt.NoteeDropdownMenu_ILWXrKs` 1

### sub-menu: opening, 1st: 1 long frames, 7 readings

- by kind: composing 7
- innermost function (the code that ran): `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 5, `MutableSnapshot.getReadObserver` 1, `CancellableContinuationImpl.detachChildIfNonReusable` 1
- innermost function of the app or of Compose: `FontCache.<init>` 5, `MutableSnapshot.getReadObserver` 1, `Recomposer.deriveStateLocked` 1
- functions of the app on the stack: `NoteeMenuKt.NoteeMenuPopup` 5, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 5

### sub-menu: opening, 1st, first 0.5 s: 1 long frames, 7 readings

- by kind: composing 7
- innermost function (the code that ran): `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 5, `MutableSnapshot.getReadObserver` 1, `CancellableContinuationImpl.detachChildIfNonReusable` 1
- innermost function of the app or of Compose: `FontCache.<init>` 5, `MutableSnapshot.getReadObserver` 1, `Recomposer.deriveStateLocked` 1
- functions of the app on the stack: `NoteeMenuKt.NoteeMenuPopup` 5, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 5

### notes: switching: 4 long frames, 41 readings

- by kind: composing 30, measuring 6, drawing 5
- innermost function (the code that ran): `ParagraphKt._nLayout` 5, `GapPending.updateNodeCount` 3, `ClassLoader.defineClass1` 3, `Object.hashCode` 2, `Brush$Companion.linearGradient-mHitzGk` 1, `NodeCoordinator.shouldSharePointerInputWithSiblings` 1, `GapComposer.reportFreeMovableContent` 1, `MutableObjectIntMap.put` 1, `EventLoopImplBase.getNextTime` 1, `CanvasKt._nDrawPath` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 5, `GapPending.updateNodeCount` 3, `NoteeTableMenusKt.tableHeaderMenuEntries` 2, `NoteeTableKt.NoteeTable` 2, `SkiaParagraph.receiveLineMetrics` 1, `NoteeTableMenusKt.tableColourEntry` 1, `ScopeMap.add-impl` 1, `Brush$Companion.linearGradient-mHitzGk` 1, `SaveableStateHolderImpl.SaveableStateProvider$lambda$0$1$0` 1, `NodeCoordinator.shouldSharePointerInputWithSiblings` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 18, `PaneBlockControlsKt.PaneBlockFrame` 18, `CompositionScreenKt.invoke` 17, `NoteeItemMenuKt.NoteeItemMenu` 15, `CompositionScreenKt.NoteeCompositionItem` 15, `NoteeItemMenuKt.PaneMenuBox` 14, `CompositionScreenKt.NoteeCompositionItemContent` 14, `NoteeTableKt.NoteeTable` 10, `NoteeTableKt.NoteeTableCells` 7, `NoteeTableKt.TableGridCell` 7

### notes: switching, first 0.5 s: 4 long frames, 41 readings

- by kind: composing 30, measuring 6, drawing 5
- innermost function (the code that ran): `ParagraphKt._nLayout` 5, `GapPending.updateNodeCount` 3, `ClassLoader.defineClass1` 3, `Object.hashCode` 2, `Brush$Companion.linearGradient-mHitzGk` 1, `NodeCoordinator.shouldSharePointerInputWithSiblings` 1, `GapComposer.reportFreeMovableContent` 1, `MutableObjectIntMap.put` 1, `EventLoopImplBase.getNextTime` 1, `CanvasKt._nDrawPath` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 5, `GapPending.updateNodeCount` 3, `NoteeTableMenusKt.tableHeaderMenuEntries` 2, `NoteeTableKt.NoteeTable` 2, `SkiaParagraph.receiveLineMetrics` 1, `NoteeTableMenusKt.tableColourEntry` 1, `ScopeMap.add-impl` 1, `Brush$Companion.linearGradient-mHitzGk` 1, `SaveableStateHolderImpl.SaveableStateProvider$lambda$0$1$0` 1, `NodeCoordinator.shouldSharePointerInputWithSiblings` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 18, `PaneBlockControlsKt.PaneBlockFrame` 18, `CompositionScreenKt.invoke` 17, `NoteeItemMenuKt.NoteeItemMenu` 15, `CompositionScreenKt.NoteeCompositionItem` 15, `NoteeItemMenuKt.PaneMenuBox` 14, `CompositionScreenKt.NoteeCompositionItemContent` 14, `NoteeTableKt.NoteeTable` 10, `NoteeTableKt.NoteeTableCells` 7, `NoteeTableKt.TableGridCell` 7

### layout: compact to both, 1st: 1 long frames, 8 readings

- by kind: composing 6, measuring 1, drawing 1
- innermost function (the code that ran): `SnapshotKt.optimisticMerges` 1, `Operation.executeWithComposeStackTrace` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `PaneRows.<init>` 1, `GapComposer.currentCompositionLocalScope` 1, `AbstractList.hashCode` 1, `AccessController.getStackAccessControlContext` 1, `LayoutModifierNodeCoordinator.getTail` 1
- innermost function of the app or of Compose: `FlushCoroutineDispatcher.dispatch` 1, `SnapshotKt.optimisticMerges` 1, `LoadedFont.hashCode` 1, `Operation.executeWithComposeStackTrace` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `PaneRows.<init>` 1, `GapComposer.currentCompositionLocalScope` 1, `LayoutModifierNodeCoordinator.getTail` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 5, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `PaneRows.<init>` 1, `TextFieldWithLineCountKt.TextFieldWithLineCount` 1, `NoteeTitleKt.NoteeTitle` 1, `CompositionScreenKt.invoke` 1, `PaneBlockControlsKt.PaneBlockFrame` 1

### layout: compact to both, 1st, first 0.5 s: 1 long frames, 8 readings

- by kind: composing 6, measuring 1, drawing 1
- innermost function (the code that ran): `SnapshotKt.optimisticMerges` 1, `Operation.executeWithComposeStackTrace` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `PaneRows.<init>` 1, `GapComposer.currentCompositionLocalScope` 1, `AbstractList.hashCode` 1, `AccessController.getStackAccessControlContext` 1, `LayoutModifierNodeCoordinator.getTail` 1
- innermost function of the app or of Compose: `FlushCoroutineDispatcher.dispatch` 1, `SnapshotKt.optimisticMerges` 1, `LoadedFont.hashCode` 1, `Operation.executeWithComposeStackTrace` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `PaneRows.<init>` 1, `GapComposer.currentCompositionLocalScope` 1, `LayoutModifierNodeCoordinator.getTail` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 5, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `PaneRows.<init>` 1, `TextFieldWithLineCountKt.TextFieldWithLineCount` 1, `NoteeTitleKt.NoteeTitle` 1, `CompositionScreenKt.invoke` 1, `PaneBlockControlsKt.PaneBlockFrame` 1

### layout: to pane alone, 1st: 1 long frames, 12 readings

- by kind: composing 10, measuring 1, drawing 1
- innermost function (the code that ran): `SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt.copyWithDefaultFontSize$SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt` 1, `NavigationEventHandlerKt.NavigationEventHandler$lambda$7$0` 1, `Intrinsics.areEqual` 1, `Unsafe.allocateInstance` 1, `SlotTableKt.access$updateGroupSize` 1, `ClassLoader.defineClass0` 1, `PaneBlockDragger.<init>` 1, `NoteeTitleKt.NoteeTitle` 1, `FloatToDecimal.toString` 1, `SlotWriter.insertGroups` 1
- innermost function of the app or of Compose: `NoteeMainScreenKt.hiddenWhile` 1, `SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt.copyWithDefaultFontSize$SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt` 1, `MutatorMutex.<init>` 1, `SlotTableKt.access$updateGroupSize` 1, `TypeKt.NoteeFontFamily` 1, `PaneBlockDragger.<init>` 1, `NoteeTitleKt.NoteeTitle` 1, `SlotWriter.insertGroups` 1, `NoteeMainScreenKt.NoteeMainScreen` 1, `MeasurePassDelegate.markSubtreeAsNotPlaced` 1
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 8, `CompositionScreenKt.invoke` 7, `NoteeItemMenuKt.NoteeItemMenu` 4, `CompositionScreenKt.NoteeCompositionItem` 4, `NoteeItemMenuKt.PaneMenuBox` 4, `CompositionScreenKt.NoteeCompositionItemContent` 4, `NoteeListKt.NoteeList` 2, `NoteeListKt.NoteeListItemMenu` 2, `NoteeItemMenuKt.PaneItemPartMenuArea` 2, `NoteeListKt.NoteeListItemRow` 2

### layout: to pane alone, 1st, first 0.5 s: 1 long frames, 12 readings

- by kind: composing 10, measuring 1, drawing 1
- innermost function (the code that ran): `SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt.copyWithDefaultFontSize$SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt` 1, `NavigationEventHandlerKt.NavigationEventHandler$lambda$7$0` 1, `Intrinsics.areEqual` 1, `Unsafe.allocateInstance` 1, `SlotTableKt.access$updateGroupSize` 1, `ClassLoader.defineClass0` 1, `PaneBlockDragger.<init>` 1, `NoteeTitleKt.NoteeTitle` 1, `FloatToDecimal.toString` 1, `SlotWriter.insertGroups` 1
- innermost function of the app or of Compose: `NoteeMainScreenKt.hiddenWhile` 1, `SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt.copyWithDefaultFontSize$SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt` 1, `MutatorMutex.<init>` 1, `SlotTableKt.access$updateGroupSize` 1, `TypeKt.NoteeFontFamily` 1, `PaneBlockDragger.<init>` 1, `NoteeTitleKt.NoteeTitle` 1, `SlotWriter.insertGroups` 1, `NoteeMainScreenKt.NoteeMainScreen` 1, `MeasurePassDelegate.markSubtreeAsNotPlaced` 1
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 8, `CompositionScreenKt.invoke` 7, `NoteeItemMenuKt.NoteeItemMenu` 4, `CompositionScreenKt.NoteeCompositionItem` 4, `NoteeItemMenuKt.PaneMenuBox` 4, `CompositionScreenKt.NoteeCompositionItemContent` 4, `NoteeListKt.NoteeList` 2, `NoteeListKt.NoteeListItemMenu` 2, `NoteeItemMenuKt.PaneItemPartMenuArea` 2, `NoteeListKt.NoteeListItemRow` 2

### layout: to pane alone: 1 long frames, 8 readings

- by kind: composing 7, measuring 1
- innermost function (the code that ran): `Object.hashCode` 1, `Class.getEnclosingMethod0` 1, `GraphicsLayerOwnerLayer.getUnderlyingMatrix-sQKQjiQ` 1, `LayoutNode.invalidateLayer$ui` 1, `CoroutineContext$DefaultImpls.plus$lambda$0` 1, `NoteeMainScreenKt.NoteeMainScreen` 1, `PaneBlockControlsKt.PaneBlockFrame` 1, `AccessController.getStackAccessControlContext` 1
- innermost function of the app or of Compose: `LaunchedEffectImpl.onRemembered` 1, `FlushCoroutineDispatcher.dispatch` 1, `GapComposer.updateCachedValue` 1, `GraphicsLayerOwnerLayer.getUnderlyingMatrix-sQKQjiQ` 1, `TypeKt.NoteeFontFamily` 1, `LayoutNode.invalidateLayer$ui` 1, `NoteeMainScreenKt.NoteeMainScreen` 1, `PaneBlockControlsKt.PaneBlockFrame` 1
- functions of the app on the stack: `CompositionScreenKt.invoke` 2, `PaneBlockControlsKt.PaneBlockFrame` 2, `NoteeListKt.NoteeList` 1, `NoteeItemMenuKt.NoteeItemMenu` 1, `CompositionScreenKt.NoteeCompositionItem` 1, `NoteeListKt.NoteeListItemMenu` 1, `TypeKt.NoteeStyle` 1, `NoteeItemMenuKt.PaneMenuBox` 1, `NoteeItemMenuKt.PaneItemPartMenuArea` 1, `NoteeListKt.NoteeListItemRow` 1

### layout: to pane alone, first 0.5 s: 1 long frames, 8 readings

- by kind: composing 7, measuring 1
- innermost function (the code that ran): `Object.hashCode` 1, `Class.getEnclosingMethod0` 1, `GraphicsLayerOwnerLayer.getUnderlyingMatrix-sQKQjiQ` 1, `LayoutNode.invalidateLayer$ui` 1, `CoroutineContext$DefaultImpls.plus$lambda$0` 1, `NoteeMainScreenKt.NoteeMainScreen` 1, `PaneBlockControlsKt.PaneBlockFrame` 1, `AccessController.getStackAccessControlContext` 1
- innermost function of the app or of Compose: `LaunchedEffectImpl.onRemembered` 1, `FlushCoroutineDispatcher.dispatch` 1, `GapComposer.updateCachedValue` 1, `GraphicsLayerOwnerLayer.getUnderlyingMatrix-sQKQjiQ` 1, `TypeKt.NoteeFontFamily` 1, `LayoutNode.invalidateLayer$ui` 1, `NoteeMainScreenKt.NoteeMainScreen` 1, `PaneBlockControlsKt.PaneBlockFrame` 1
- functions of the app on the stack: `CompositionScreenKt.invoke` 2, `PaneBlockControlsKt.PaneBlockFrame` 2, `NoteeListKt.NoteeList` 1, `NoteeItemMenuKt.NoteeItemMenu` 1, `CompositionScreenKt.NoteeCompositionItem` 1, `NoteeListKt.NoteeListItemMenu` 1, `TypeKt.NoteeStyle` 1, `NoteeItemMenuKt.PaneMenuBox` 1, `NoteeItemMenuKt.PaneItemPartMenuArea` 1, `NoteeListKt.NoteeListItemRow` 1

### editor: 80 keys: 2 long frames, 11 readings

- by kind: measuring 5, other 3, drawing 2, input 1
- innermost function (the code that ran): `ParagraphKt._nLayout` 5, `LWCToolkit.isCapsLockOn` 3, `SnapshotKt.readable` 1, `ParagraphBuilderKt._nPushStyle` 1, `ParagraphBuilderKt._nAddText` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 5, `KeyEvent_desktopKt__KeyEvent_desktopKt.getLockingKeyStateSafe$KeyEvent_desktopKt__KeyEvent_desktopKt` 3, `ParagraphBuilder.build` 2, `SnapshotKt.readable` 1
- functions of the app on the stack: `TextFieldWithLineCountKt.TextFieldWithLineCount` 2, `ScrollSync.getEditorTextVersion` 1, `ScrollSyncKt.invoke` 1, `ScrollSync.onHand` 1, `ScrollSyncKt.invoke-ZmokQxo` 1

### table cell: 20 keys: 3 long frames, 13 readings

- by kind: measuring 5, other 3, input 2, composing 2, drawing 1
- innermost function (the code that ran): `ParagraphKt._nLayout` 3, `LWCToolkit.isCapsLockOn` 3, `AccessController.getStackAccessControlContext` 2, `ParagraphBuilderKt._nAddText` 2, `MutableSnapshot.getReadObserver` 1, `BaseComposeScene.sendKeyEvent-ZmokQxo` 1, `LayoutNode.dispatchOnPositionedCallbacks$ui` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 3, `KeyEvent_desktopKt__KeyEvent_desktopKt.getLockingKeyStateSafe$KeyEvent_desktopKt__KeyEvent_desktopKt` 3, `ParagraphBuilder.build` 2, `MutableSnapshot.getReadObserver` 1, `FlushCoroutineDispatcher.dispatch` 1, `BaseComposeScene.sendKeyEvent-ZmokQxo` 1, `LayoutNode.dispatchOnPositionedCallbacks$ui` 1, `SurfaceSkiaLayerComponent.needRender` 1
- functions of the app on the stack: `TextFieldWithLineCountKt.TextFieldWithLineCount` 1

### wheel: down to the end: 6 long frames, 93 readings

- by kind: input 63, composing 24, other 3, drawing 2, measuring 1
- innermost function (the code that ran): `LWCToolkit.isCapsLockOn` 63, `ClassLoader.defineClass1` 5, `Inflater.inflateBytesBytes` 3, `MethodHandleNatives.resolve` 2, `ParagraphKt._nLayout` 1, `MutableSnapshot.getReadObserver` 1, `ComponentRegistry.map` 1, `FontCollectionKt._nFindTypefaces` 1, `TextFieldKt$TextField$3.invoke` 1, `FlowLayoutKt.FlowRow$lambda$1$0` 1
- innermost function of the app or of Compose: `ComposeSceneMediator_desktopKt.getLockingKeyStateSafe` 63, `NoteePictureKt.NoteePicture$lambda$0` 5, `NoteeAttachmentKt.NoteeAttachment` 2, `NoteeVariableKt.NoteeVariableInput` 2, `TimedEventQueue.dispatchEvent` 1, `MathHelpersKt.lerp` 1, `TextFieldKt$TextField$3.invoke` 1, `PaneGraphPanelKt.PaneGraph` 1, `NoteePictureControlsKt.NoteePictureTile` 1, `NoteePictureControlsKt.rememberNoteePictureControls$lambda$3$0` 1
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 11, `CompositionScreenKt.invoke` 9, `NoteeItemMenuKt.NoteeItemMenu` 8, `CompositionScreenKt.NoteeCompositionItem` 8, `NoteeItemMenuKt.PaneMenuBox` 8, `CompositionScreenKt.NoteeCompositionItemContent` 8, `NoteeVariableKt.NoteeVariable` 6, `NoteeVariableKt.NoteeVariableInput` 5, `NoteePictureKt.NoteePicture` 5, `NoteeAttachmentKt.NoteeAttachment` 5

### lock: locking, 1st: 1 long frames, 8 readings

- by kind: composing 7, drawing 1
- innermost function (the code that ran): `ClassLoader.defineClass1` 2, `SaveableStateRegistryImpl.performSave` 1, `DrawWithContentModifier.draw` 1, `Intrinsics.areEqual` 1, `TextStringSimpleElement.<init>` 1, `BaseContinuationImpl.resumeWith` 1, `AppKt.App$lambda$0$18$0` 1
- innermost function of the app or of Compose: `SuspendingPointerInputModifierNodeImpl$PointerEventHandlerCoroutine.cancel` 1, `OutlinedTextFieldKt.OutlinedTextFieldLayout` 1, `SaveableStateRegistryImpl.performSave` 1, `DrawWithContentModifier.draw` 1, `TextStringSimpleElement.<init>` 1, `LockScreenKt.LockScreen` 1, `SeekableTransitionState.setSnapshotStateObserver$animation_core` 1, `AppKt.App$lambda$0$18$0` 1
- functions of the app on the stack: `ThemeKt.NoteeTheme` 4, `AppLocaleKt.AppLanguageEnvironment` 4, `AppKt.App` 4, `LockScreenKt.LockScreen` 3, `NoteeTextContextMenu.Area` 1, `ComposableSingletons.lambda_2111946297` 1

### lock: locking, 1st, first 0.5 s: 1 long frames, 8 readings

- by kind: composing 7, drawing 1
- innermost function (the code that ran): `ClassLoader.defineClass1` 2, `SaveableStateRegistryImpl.performSave` 1, `DrawWithContentModifier.draw` 1, `Intrinsics.areEqual` 1, `TextStringSimpleElement.<init>` 1, `BaseContinuationImpl.resumeWith` 1, `AppKt.App$lambda$0$18$0` 1
- innermost function of the app or of Compose: `SuspendingPointerInputModifierNodeImpl$PointerEventHandlerCoroutine.cancel` 1, `OutlinedTextFieldKt.OutlinedTextFieldLayout` 1, `SaveableStateRegistryImpl.performSave` 1, `DrawWithContentModifier.draw` 1, `TextStringSimpleElement.<init>` 1, `LockScreenKt.LockScreen` 1, `SeekableTransitionState.setSnapshotStateObserver$animation_core` 1, `AppKt.App$lambda$0$18$0` 1
- functions of the app on the stack: `ThemeKt.NoteeTheme` 4, `AppLocaleKt.AppLanguageEnvironment` 4, `AppKt.App` 4, `LockScreenKt.LockScreen` 3, `NoteeTextContextMenu.Area` 1, `ComposableSingletons.lambda_2111946297` 1

### lock: opening, 1st: 2 long frames, 20 readings

- by kind: composing 9, measuring 5, drawing 5, other 1
- innermost function (the code that ran): `ParagraphKt._nLayout` 6, `Class.getEnclosingMethod0` 2, `SlotWriter.insertSlots` 2, `PaintKt.Paint_nMake` 1, `DirectMethodHandle.allocateInstance` 1, `TextStyle.<init>` 1, `BufferedChannel.tryReceive-PtdJZtk` 1, `ArraysKt___ArraysJvmKt.copyInto$default` 1, `ToolbarKt.BoxedIcon-egy_3UM` 1, `SlotWriter.forAllDataInRememberOrder` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 6, `SlotWriter.insertSlots` 2, `TypeKt.NoteeFontFamily` 2, `ToolbarKt.BoxedIcon-egy_3UM` 1, `SlotWriter.forAllDataInRememberOrder` 1, `NoteeTabRowKt.NoteeTabRow_8V94_ZQ$lambda$1` 1, `MeasurePassDelegate.remeasure-BRTryo0` 1, `SkiaBackedPaint.<init>` 1, `Painter.configureColorFilter` 1, `ComputedStyle$Immutable.toSkTextStyle` 1
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 4, `NoteeMainScreenKt.hiddenWhile` 3, `NoteeItemMenuKt.NoteeItemMenu` 2, `ComposableSingletons.lambda__1540463369` 2, `TwoPaneLayout_desktopKt.TwoPaneLayout` 2, `CompositionScreenKt.invoke` 2, `NoteeItemMenuKt.PaneMenuBox` 2, `CompositionScreenKt.NoteeCompositionItemContent` 2, `TypeKt.NoteeFontFamily` 2, `NoteeMainRouteKt.NoteeMainRoute` 2

### lock: opening, 1st, first 0.5 s: 2 long frames, 20 readings

- by kind: composing 9, measuring 5, drawing 5, other 1
- innermost function (the code that ran): `ParagraphKt._nLayout` 6, `Class.getEnclosingMethod0` 2, `SlotWriter.insertSlots` 2, `PaintKt.Paint_nMake` 1, `DirectMethodHandle.allocateInstance` 1, `TextStyle.<init>` 1, `BufferedChannel.tryReceive-PtdJZtk` 1, `ArraysKt___ArraysJvmKt.copyInto$default` 1, `ToolbarKt.BoxedIcon-egy_3UM` 1, `SlotWriter.forAllDataInRememberOrder` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 6, `SlotWriter.insertSlots` 2, `TypeKt.NoteeFontFamily` 2, `ToolbarKt.BoxedIcon-egy_3UM` 1, `SlotWriter.forAllDataInRememberOrder` 1, `NoteeTabRowKt.NoteeTabRow_8V94_ZQ$lambda$1` 1, `MeasurePassDelegate.remeasure-BRTryo0` 1, `SkiaBackedPaint.<init>` 1, `Painter.configureColorFilter` 1, `ComputedStyle$Immutable.toSkTextStyle` 1
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 4, `NoteeMainScreenKt.hiddenWhile` 3, `NoteeItemMenuKt.NoteeItemMenu` 2, `ComposableSingletons.lambda__1540463369` 2, `TwoPaneLayout_desktopKt.TwoPaneLayout` 2, `CompositionScreenKt.invoke` 2, `NoteeItemMenuKt.PaneMenuBox` 2, `CompositionScreenKt.NoteeCompositionItemContent` 2, `TypeKt.NoteeFontFamily` 2, `NoteeMainRouteKt.NoteeMainRoute` 2

### lock: opening: 3 long frames, 27 readings

- by kind: composing 10, measuring 8, drawing 7, other 2
- innermost function (the code that ran): `ParagraphKt._nLayout` 7, `ParagraphKt._nGetLineMetrics` 3, `Intrinsics.areEqual` 2, `Object.hashCode` 1, `GapPending.updateNodeCount` 1, `SlotWriter.moveSlotGapTo` 1, `LayoutModifierNodeCoordinator.<init>` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `ParagraphKt._nPaint` 1, `AbstractList.hashCode` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 7, `SkiaParagraph.receiveLineMetrics` 3, `RecomposeScopeImpl.recordRead` 2, `ScrollableAreaElement.equals` 1, `SkiaBackedCanvas.save` 1, `GapPending.updateNodeCount` 1, `SkiaParagraph.paint-LG529CI` 1, `SlotWriter.moveSlotGapTo` 1, `LayoutModifierNodeCoordinator.<init>` 1, `LoadedFont.hashCode` 1
- functions of the app on the stack: `TextFieldWithLineCountKt.TextFieldWithLineCount` 6, `NoteeMainScreenKt.hiddenWhile` 5, `CompositionScreenKt.invoke` 3, `PaneBlockControlsKt.PaneBlockFrame` 3, `NoteeItemMenuKt.NoteeItemMenu` 2, `NoteeShownTextFieldKt.NoteeShownTextField` 2, `NoteeItemMenuKt.PaneMenuBox` 2, `CompositionScreenKt.NoteeCompositionItemContent` 2, `CompositionScreenKt.NoteeCompositionItem` 2, `NoteeListKt.NoteeList` 1

### lock: opening, first 0.5 s: 3 long frames, 27 readings

- by kind: composing 10, measuring 8, drawing 7, other 2
- innermost function (the code that ran): `ParagraphKt._nLayout` 7, `ParagraphKt._nGetLineMetrics` 3, `Intrinsics.areEqual` 2, `Object.hashCode` 1, `GapPending.updateNodeCount` 1, `SlotWriter.moveSlotGapTo` 1, `LayoutModifierNodeCoordinator.<init>` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `ParagraphKt._nPaint` 1, `AbstractList.hashCode` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 7, `SkiaParagraph.receiveLineMetrics` 3, `RecomposeScopeImpl.recordRead` 2, `ScrollableAreaElement.equals` 1, `SkiaBackedCanvas.save` 1, `GapPending.updateNodeCount` 1, `SkiaParagraph.paint-LG529CI` 1, `SlotWriter.moveSlotGapTo` 1, `LayoutModifierNodeCoordinator.<init>` 1, `LoadedFont.hashCode` 1
- functions of the app on the stack: `TextFieldWithLineCountKt.TextFieldWithLineCount` 6, `NoteeMainScreenKt.hiddenWhile` 5, `CompositionScreenKt.invoke` 3, `PaneBlockControlsKt.PaneBlockFrame` 3, `NoteeItemMenuKt.NoteeItemMenu` 2, `NoteeShownTextFieldKt.NoteeShownTextField` 2, `NoteeItemMenuKt.PaneMenuBox` 2, `CompositionScreenKt.NoteeCompositionItemContent` 2, `CompositionScreenKt.NoteeCompositionItem` 2, `NoteeListKt.NoteeList` 1

## Run 1: where the main thread spent each animation's first half second, every frame

The same readings over the whole first half second of the steps that animate, long frames or not: what each frame of the motion costs.

### explorer: opening, 1st, first 0.5 s: 176 readings

- by kind: measuring 70, composing 53, drawing 33, other 16, input 4
- innermost function: `ParagraphKt._nLayout` 9, `Unsafe.allocateInstance` 6, `ParagraphKt._nPaint` 6, `AccessController.getStackAccessControlContext` 6, `Object.hashCode` 5, `ParagraphKt._nGetLineMetrics` 4, `ClassLoader.defineClass1` 4, `ParagraphBuilderKt._nAddText` 3, `RowMeasurePolicy.minIntrinsicHeight` 2, `LayoutModifierNodeCoordinator.getTail` 2
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 9, `TimedEventQueue.dispatchEvent` 8, `ParagraphBuilder.build` 7, `SkiaParagraph.paint-LG529CI` 6, `FlushCoroutineDispatcher.dispatch` 5, `SkiaParagraph.receiveLineMetrics` 4, `NoteeMainScreenKt.ExplorerContent` 3, `ComputedStyle$Immutable.toSkTextStyle` 3, `NodeCoordinator.updateLayerParameters` 3, `RowMeasurePolicy.minIntrinsicHeight` 2
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 38, `ReadWhenMeasuredNode.measure-3p2s80s` 20, `NoteeMainScreenKt.ExplorerContent` 10, `TextFieldWithLineCountKt.TextFieldWithLineCount` 9, `DesktopActionBarKt.DesktopActionBar` 8, `NoteeMainScreenKt.NoteeMainScreen` 7, `PaneBlockControlsKt.PaneBlockFrame` 7, `ToolbarKt.ResponsiveToolbar` 4, `ScrollbarKt.Scrollbar` 4, `NoSuggestions_desktopKt.NoSuggestions` 4
- first function outside the text, drawing and runtime libraries: `MultiParagraphLayoutCache.layoutText-K40F9xA` 8, `TimedEventQueue.dispatchEvent` 8, `TextFieldDelegate.draw-Q1vqE60` 7, `TextStringSimpleNode.draw` 6, `FrameRecomposer.performFrame` 6, `LayoutNodeSubcompositionsState.subcompose` 6, `SwingUtilities.invokeLater` 5, `TextDelegate.layoutText-K40F9xA` 5, `TextAnnotatedStringNode.draw` 5, `ParagraphLayoutCache.layoutText-K40F9xA` 4

### explorer: closing, 1st, first 0.5 s: 117 readings

- by kind: measuring 49, composing 35, drawing 24, other 9
- innermost function: `ParagraphKt._nLayout` 6, `SnapshotKt.readable` 5, `Intrinsics.areEqual` 4, `ParagraphBuilderKt._nPushStyle` 4, `ParagraphKt._nPaint` 4, `AccessController.getStackAccessControlContext` 4, `ParagraphKt._nGetLineMetrics` 3, `SnapshotStateObserver.observeReads` 3, `MeasurePassDelegate.layoutChildren` 2, `Unsafe.allocateInstance` 2
- innermost function of the app or of Compose: `ParagraphBuilder.build` 9, `ParagraphLayouter.layoutParagraph` 6, `TimedEventQueue.dispatchEvent` 5, `SnapshotKt.readable` 5, `SkiaParagraph.paint-LG529CI` 4, `FlushCoroutineDispatcher.dispatch` 4, `SkiaParagraph.receiveLineMetrics` 3, `SnapshotStateObserver.observeReads` 3, `MeasurePassDelegate.layoutChildren` 2, `FlushCoroutineDispatcher$dispatch$2.invokeSuspend$lambda$0` 2
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 36, `TextFieldWithLineCountKt.TextFieldWithLineCount` 16, `PaneBlockControlsKt.PaneBlockFrame` 10, `NoSuggestions_desktopKt.NoSuggestions` 5, `PaneRows.update` 3, `NoteeInlineStylesKt.NoteeInlineText` 3, `PaneRows.paragraphRows` 2, `ToolbarKt.ResponsiveToolbar` 2, `NoteeItemMenuKt.NoteeItemMenu` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1
- first function outside the text, drawing and runtime libraries: `TextFieldDelegate.draw-Q1vqE60` 8, `TextDelegate.layoutText-K40F9xA` 7, `TimedEventQueue.dispatchEvent` 5, `TextFieldWithLineCountKt.TextFieldWithLineCount` 5, `MeasurePassDelegate.layoutChildren` 4, `SwingUtilities.invokeLater` 3, `LayoutNodeSubcompositionsState.subcompose` 3, `ParagraphLayoutCache.layoutText-K40F9xA` 3, `PaneRows.paragraphRows` 2, `SimpleLayoutKt.SimpleLayout` 2

### explorer: opening, first 0.5 s: 1642 readings

- by kind: measuring 647, composing 466, drawing 359, other 163, input 7
- innermost function: `ParagraphKt._nLayout` 97, `Intrinsics.areEqual` 83, `AccessController.getStackAccessControlContext` 79, `ParagraphKt._nGetLineMetrics` 73, `SnapshotKt.readable` 45, `ManagedStringKt._nAppend` 42, `ThreadMap.find` 40, `PictureRecorderKt._nFinishRecordingAsPicture` 37, `ParagraphBuilderKt._nAddText` 31, `ParagraphKt._nPaint` 27
- innermost function of the app or of Compose: `ParagraphBuilder.build` 125, `ParagraphLayouter.layoutParagraph` 102, `TimedEventQueue.dispatchEvent` 76, `SkiaParagraph.receiveLineMetrics` 73, `SnapshotKt.readable` 45, `FlushCoroutineDispatcher.dispatch` 44, `ThreadMap.find` 40, `SnapshotStateObserver$ObservedScopeMap.recordRead` 31, `SkiaParagraph.paint-LG529CI` 27, `SkiaBackedCanvas.translate` 26
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 388, `ReadWhenMeasuredNode.measure-3p2s80s` 207, `TextFieldWithLineCountKt.TextFieldWithLineCount` 139, `PaneBlockControlsKt.PaneBlockFrame` 75, `NoSuggestions_desktopKt.NoSuggestions` 65, `ToolbarKt.ResponsiveToolbar` 59, `SliderAdapter.getRawPosition` 29, `SliderAdapter.getPosition` 29, `ScrollbarKt.measure-3p2s80s` 28, `SliderAdapter.getScrollScale` 28
- first function outside the text, drawing and runtime libraries: `TextFieldDelegate.draw-Q1vqE60` 110, `TextDelegate.layoutText-K40F9xA` 93, `SwingUtilities.invokeLater` 78, `TimedEventQueue.dispatchEvent` 76, `MultiParagraphLayoutCache.layoutText-K40F9xA` 44, `ParagraphLayoutCache.layoutText-K40F9xA` 44, `TextStringSimpleNode.draw` 41, `FrameRecomposer.performFrame` 41, `TextFieldWithLineCountKt.TextFieldWithLineCount` 37, `MeasurePassDelegate.layoutChildren` 36

### explorer: closing, first 0.5 s: 1357 readings

- by kind: measuring 571, drawing 324, composing 309, other 145, input 8
- innermost function: `ParagraphKt._nLayout` 122, `Intrinsics.areEqual` 80, `ParagraphKt._nGetLineMetrics` 75, `ParagraphBuilderKt._nAddText` 52, `AccessController.getStackAccessControlContext` 50, `PictureRecorderKt._nFinishRecordingAsPicture` 40, `ManagedStringKt._nAppend` 38, `SnapshotKt.readable` 30, `ParagraphKt._nPaint` 30, `ThreadMap.find` 22
- innermost function of the app or of Compose: `ParagraphBuilder.build` 143, `ParagraphLayouter.layoutParagraph` 124, `TimedEventQueue.dispatchEvent` 84, `SkiaParagraph.receiveLineMetrics` 78, `SnapshotStateObserver$ObservedScopeMap.recordRead` 31, `SnapshotKt.readable` 30, `SkiaParagraph.paint-LG529CI` 30, `FlushCoroutineDispatcher.dispatch` 29, `SnapshotStateObserver.observeReads` 27, `ThreadMap.find` 22
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 505, `TextFieldWithLineCountKt.TextFieldWithLineCount` 125, `PaneBlockControlsKt.PaneBlockFrame` 87, `NoSuggestions_desktopKt.NoSuggestions` 37, `TextFieldWithLineCountKt.invokeSuspend` 18, `NoteeTabRowKt.NoteeTabRow_8V94_ZQ` 14, `NoteeTabRowKt.invokeSuspend` 13, `TypeKt.EditorStyle` 11, `ToolbarKt.ResponsiveToolbar` 8, `ScrollSyncKt.access` 8
- first function outside the text, drawing and runtime libraries: `TextFieldDelegate.draw-Q1vqE60` 123, `TextDelegate.layoutText-K40F9xA` 117, `TimedEventQueue.dispatchEvent` 86, `MultiParagraphLayoutCache.layoutText-K40F9xA` 51, `SwingUtilities.invokeLater` 48, `TextFieldWithLineCountKt.TextFieldWithLineCount` 42, `ParagraphLayoutCache.layoutText-K40F9xA` 42, `MeasurePassDelegate.remeasure-BRTryo0` 38, `TextDelegate.layout-NN6Ew-U` 36, `FrameRecomposer.performFrame` 34

### Réglages: opening, 1st, first 0.5 s: 28 readings

- by kind: composing 22, measuring 4, other 1, drawing 1
- innermost function: `ParagraphKt._nLayout` 3, `ClassLoader.defineClass1` 3, `ClassLoader.defineClass0` 2, `Object.clone` 1, `SettingsScreenKt.PercentText` 1, `PathKt._nMakeCombining` 1, `LookaheadCapablePlaceable$layout$1.placeChildren` 1, `LookaheadCapablePlaceable.<init>` 1, `VerifyAccess.isModuleAccessible` 1, `CoroutineContext$Element$DefaultImpls.fold` 1
- innermost function of the app or of Compose: `SettingsScreenKt.SettingsScreen-cTzpE40` 4, `ParagraphLayouter.layoutParagraph` 3, `SliderKt.SliderImpl` 2, `TimedEventQueue.dispatchEvent` 1, `FlushCoroutineDispatcher.dispatch` 1, `SettingsScreenKt.PercentText` 1, `SettingsComponentsKt.SettingsRowContent-T042LqI` 1, `SkiaBackedPath.op-N5in7k0` 1, `LookaheadCapablePlaceable$layout$1.placeChildren` 1, `LookaheadCapablePlaceable.<init>` 1
- functions of the app on the stack: `ComposableSingletons.lambda_1401484063` 16, `ActionBarKt.ActionBar` 16, `TwoPaneLayout_desktopKt.TwoPaneLayout` 16, `DesktopActionBarKt.DesktopActionBar` 16, `NoteeMainScreenKt.NoteeMainScreen` 16, `SettingsScreenKt.SettingsScreen-cTzpE40` 15, `SettingsComponentsKt.SettingsCard` 9, `SettingsScreenKt.SettingsScreen_cTzpE40` 8, `SettingsComponentsKt.SettingsRowContent-T042LqI` 6, `SettingsComponentsKt.SettingsRow-hYmLsZ8` 6
- first function outside the text, drawing and runtime libraries: `SettingsScreenKt.SettingsScreen-cTzpE40` 4, `ParagraphLayoutCache.setLayoutDirection` 2, `SliderKt.SliderImpl` 2, `LockSectionKt.LockSection` 2, `TimedEventQueue.dispatchEvent` 1, `FlushCoroutineDispatcher.flush` 1, `SettingsScreenKt.PercentText` 1, `SettingsComponentsKt.SettingsRowContent-T042LqI` 1, `LookaheadCapablePlaceable.<init>` 1, `ResourceState_blockingKt.rememberResourceState` 1

### Réglages: closing, 1st, first 0.5 s: 7 readings

- by kind: composing 3, input 1, other 1, measuring 1, drawing 1
- innermost function: `GapComposer.recomposeToGroupEnd` 1, `LWCToolkit.isCapsLockOn` 1, `MutableObjectIntMap.initializeStorage` 1, `PictureRecorderKt._nFinishRecordingAsPicture` 1, `MutableScatterSet.dropDeletes$collection` 1, `TrieNode.makeNode` 1, `ParagraphBuilderKt._nAddText` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 1, `GapComposer.recomposeToGroupEnd` 1, `SnapshotStateObserver$ObservedScopeMap.recordRead` 1, `GapComposer.updateCachedValue` 1, `ComposeSceneMediator_desktopKt.getLockingKeyStateSafe` 1, `TrieNode.makeNode` 1, `ParagraphBuilder.build` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 2, `NoteeMainScreenKt.ExplorerContent` 2, `ReadWhenMeasuredNode.measure-3p2s80s` 2, `ScrollbarKt.Scrollbar` 1, `ComposableSingletons.lambda_1401484063` 1, `ScrollbarDslKt.VerticalScrollbar` 1, `ActionBarKt.ActionBar` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `ExplorerDragKt.explorerDragRow` 1, `BonsaiKt.Bonsai` 1
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 1, `NoteeSearchBarKt.NoteeSearchBar-8V94_ZQ` 1, `LazyLayoutPinnableItemKt.LazyLayoutPinnableItem` 1, `AnimateAsStateKt.animateValueAsState` 1, `ComposeSceneMediator_desktopKt.getLockingKeyStateSafe` 1, `ParagraphLayoutCache.setLayoutDirection` 1, `PainterNode.draw` 1

### Réglages: opening, first 0.5 s: 49 readings

- by kind: composing 27, other 10, measuring 9, input 2, drawing 1
- innermost function: `PictureRecorderKt._nFinishRecordingAsPicture` 5, `Intrinsics.areEqual` 2, `NodeCoordinator.fromParentPosition-8S9VItk` 2, `ParagraphBuilderKt._nBuild` 1, `NodeCoordinator$Companion$PointerInputSource$1.interceptOutOfBoundsChildEvents` 1, `ConcurrentHashMap.get` 1, `Component.getLocationOnScreen_NoTreeLock` 1, `ParagraphBuilderKt._nMake` 1, `Focusability.equals-impl0` 1, `LayoutNode.calculateSemanticsConfiguration$lambda$0` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 7, `PlatformWindowContext.convertLocalToScreenPosition-R5De75A` 2, `NodeCoordinator.fromParentPosition-8S9VItk` 2, `ParagraphBuilder.build` 2, `SkiaParagraph.receiveLineMetrics` 1, `DepthSortedSet.remove` 1, `NodeCoordinator$Companion$PointerInputSource$1.interceptOutOfBoundsChildEvents` 1, `Focusability.equals-impl0` 1, `LayoutNode.calculateSemanticsConfiguration$lambda$0` 1, `LookaheadCapablePlaceable.<init>` 1
- functions of the app on the stack: `NoteeMainScreenKt.NoteeMainScreen` 10, `ComposableSingletons.lambda_1401484063` 9, `ActionBarKt.ActionBar` 9, `TwoPaneLayout_desktopKt.TwoPaneLayout` 9, `SettingsScreenKt.SettingsScreen-cTzpE40` 9, `DesktopActionBarKt.DesktopActionBar` 9, `SettingsComponentsKt.SettingsRowContent-T042LqI` 7, `SettingsScreenKt.SettingsScreen_cTzpE40` 7, `SettingsComponentsKt.SettingsRow-hYmLsZ8` 7, `SettingsComponentsKt.SettingsCard` 6
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 6, `FrameRecomposer.performFrame` 5, `ParagraphLayoutCache.setLayoutDirection` 3, `PlatformWindowContext.convertLocalToScreenPosition-R5De75A` 2, `FontResources_skikoKt.Font-r4zq5rk` 2, `NodeCoordinator.fromParentPosition-8S9VItk` 2, `SpacerKt.Spacer` 2, `SwingUtilities.invokeLater` 2, `DepthSortedSet.remove` 1, `BasicTextKt.BasicText-RWo7tUw` 1

### Réglages: closing, first 0.5 s: 25 readings

- by kind: composing 20, other 2, measuring 2, drawing 1
- innermost function: `Intrinsics.areEqual` 3, `Unsafe.allocateInstance` 2, `AccessController.getStackAccessControlContext` 2, `FileInputStream.readBytes` 1, `Dp.compareTo-0680j_4` 1, `Object.hashCode` 1, `NodeChain.updateFrom$ui` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `JobSupport.tryFinalizeSimpleState` 1, `ComposerKt.removeCurrentGroup$lambda$0` 1
- innermost function of the app or of Compose: `FlushCoroutineDispatcher.dispatch` 3, `CompositionImpl.drainPendingModificationsLocked` 2, `Dp.compareTo-0680j_4` 1, `NodeChain.updateFrom$ui` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `GapComposer.updateComposerInvalidations-RY85e9Y$runtime` 1, `PaddingValuesModifier.measure-3p2s80s` 1, `ComposerKt.removeCurrentGroup$lambda$0` 1, `AnimationStateKt.createZeroVectorFrom` 1, `MutableSnapshot.takeNestedMutableSnapshot` 1
- functions of the app on the stack: `TwoPaneLayout_desktopKt.TwoPaneLayout` 5, `NoteeMainScreenKt.ExplorerContent` 5, `NoteeMainScreenKt.NoteeMainScreen` 5, `ComposableSingletons.lambda_1401484063` 4, `ActionBarKt.ActionBar` 4, `DesktopActionBarKt.DesktopActionBar` 4, `NoteeMainScreenKt.hiddenWhile` 4, `ReadWhenMeasuredNode.measure-3p2s80s` 4, `ExplorerTreeKt.ExplorerTree` 2, `NoteeSearchBarKt.NoteeSearchBar-8V94_ZQ` 2
- first function outside the text, drawing and runtime libraries: `FrameRecomposer.performFrame` 4, `SwingUtilities.invokeLater` 3, `FlushCoroutineDispatcher.invokeSuspend` 2, `NavigationEventDispatcher.removeHandler` 1, `Dp.compareTo-0680j_4` 1, `FlushCoroutineDispatcher.dispatch` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `NodeChain.updateFrom` 1, `PainterNode.draw` 1, `PaddingValuesModifier.measure-3p2s80s` 1

### explorer, long note: opening, first 0.5 s: 1341 readings

- by kind: measuring 564, drawing 451, composing 242, other 80, input 4
- innermost function: `ParagraphKt._nGetLineMetrics` 115, `ParagraphKt._nLayout` 112, `ParagraphBuilderKt._nAddText` 89, `ManagedStringKt._nAppend` 84, `Intrinsics.areEqual` 55, `ParagraphKt._nPaint` 55, `AccessController.getStackAccessControlContext` 42, `SnapshotStateObserver.observeReads` 35, `ParagraphBuilderKt._nPushStyle` 33, `SnapshotKt.readable` 31
- innermost function of the app or of Compose: `ParagraphBuilder.build` 238, `SkiaParagraph.receiveLineMetrics` 117, `ParagraphLayouter.layoutParagraph` 113, `TimedEventQueue.dispatchEvent` 58, `SkiaParagraph.paint-LG529CI` 55, `SnapshotStateObserver.observeReads` 42, `SnapshotKt.readable` 31, `FlushCoroutineDispatcher.dispatch` 27, `ThreadMap.find` 26, `SkiaBackedPaint.<init>` 26
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 407, `TextFieldWithLineCountKt.TextFieldWithLineCount` 127, `ReadWhenMeasuredNode.measure-3p2s80s` 100, `PaneBlockControlsKt.PaneBlockFrame` 64, `NoSuggestions_desktopKt.NoSuggestions` 22, `ToolbarKt.ResponsiveToolbar` 20, `NoteeTabRowKt.NoteeTabRow_8V94_ZQ` 14, `ScrollbarKt.measure-3p2s80s` 13, `SliderAdapter.getScrollScale` 11, `SliderAdapter.getRawPosition` 11
- first function outside the text, drawing and runtime libraries: `TextFieldDelegate.draw-Q1vqE60` 211, `TextDelegate.layoutText-K40F9xA` 168, `TextFieldWithLineCountKt.TextFieldWithLineCount` 70, `TimedEventQueue.dispatchEvent` 57, `MeasurePassDelegate.remeasure-BRTryo0` 49, `TextDelegate.layout-NN6Ew-U` 42, `SwingUtilities.invokeLater` 42, `TextAnnotatedStringNode.draw` 40, `MultiParagraphLayoutCache.layoutText-K40F9xA` 36, `TextStringSimpleNode.draw` 30

### explorer, long note: closing, first 0.5 s: 1193 readings

- by kind: measuring 519, drawing 426, composing 173, other 72, input 3
- innermost function: `ParagraphKt._nLayout` 124, `ParagraphKt._nGetLineMetrics` 102, `ParagraphBuilderKt._nAddText` 85, `ManagedStringKt._nAppend` 76, `ParagraphKt._nPaint` 74, `Intrinsics.areEqual` 51, `AbstractList.hashCode` 39, `ThreadMap.find` 39, `ParagraphBuilderKt._nPushStyle` 36, `AccessController.getStackAccessControlContext` 27
- innermost function of the app or of Compose: `ParagraphBuilder.build` 225, `ParagraphLayouter.layoutParagraph` 126, `SkiaParagraph.receiveLineMetrics` 102, `SkiaParagraph.paint-LG529CI` 74, `TimedEventQueue.dispatchEvent` 52, `ThreadMap.find` 39, `LoadedFont.hashCode` 39, `SnapshotStateObserver.observeReads` 32, `SnapshotKt.readable` 23, `SkiaBackedPaint.<init>` 20
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 491, `TextFieldWithLineCountKt.TextFieldWithLineCount` 130, `PaneBlockControlsKt.PaneBlockFrame` 54, `NoSuggestions_desktopKt.NoSuggestions` 21, `TypeKt.EditorStyle` 6, `NoteeTabRowKt.invokeSuspend` 6, `NoteeTitleKt.NoteeTitle` 6, `NoteeTabRowKt.NoteeTabRow_8V94_ZQ` 5, `TextFieldWithLineCountKt.invokeSuspend` 5, `NoteeItemMenuKt.NoteeItemMenu` 4
- first function outside the text, drawing and runtime libraries: `TextFieldDelegate.draw-Q1vqE60` 215, `TextDelegate.layoutText-K40F9xA` 204, `TextFieldWithLineCountKt.TextFieldWithLineCount` 69, `MeasurePassDelegate.remeasure-BRTryo0` 56, `MultiParagraphLayoutCache.layoutText-K40F9xA` 53, `TimedEventQueue.dispatchEvent` 50, `TextDelegate.layout-NN6Ew-U` 39, `TextStringSimpleNode.draw` 38, `TextAnnotatedStringNode.draw` 33, `MeasurePassDelegate.layoutChildren` 26

### block menu: opening, 1st, first 0.5 s: 18 readings

- by kind: composing 14, measuring 2, input 1, other 1
- innermost function: `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 3, `ClassLoader.defineClass1` 3, `CleanerImpl$PhantomCleanableRef.<init>` 1, `Intrinsics.areEqual` 1, `ConcurrentHashMap.transfer` 1, `PictureRecorderKt._nFinishRecordingAsPicture` 1, `NodeCoordinator.placeAt-f8xVGno` 1, `MethodHandleNatives.resolve` 1, `FrameRecomposer.runOnComposeThread$ui` 1, `BoxMeasurePolicy.measure-3p2s80s` 1
- innermost function of the app or of Compose: `FontCache.<init>` 3, `TimedEventQueue.dispatchEvent` 1, `ScopeMap.add-impl` 1, `Popup_skikoKt.PopupLayout` 1, `NodeCoordinator.placeAt-f8xVGno` 1, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 1, `GlobalSnapshotManager$Registration._init_$lambda$0` 1, `MenuKt.DropdownMenuContent-Qj0Zi0g` 1, `FrameRecomposer.runOnComposeThread$ui` 1, `NoteeMenuKt.NoteeMenuItem-oSxDymM` 1
- functions of the app on the stack: `NoteeMenuKt.NoteeMenuPopup` 8, `NoteeMenuKt.NoteeMenu-ALd7niA` 7, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 7, `NoteeItemMenuKt.PaneMenuBox` 7, `NoteeMenuKt.insetVertically` 1, `LinkMenuTarget.linkAt-4LvPZ3Q` 1, `PaneBlockControlsKt.inGutter_3ABfNKs` 1, `NoteeMenuKt.NoteeMenuItem-oSxDymM` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `NoteeItemMenuKt.invokeSuspend` 1
- first function outside the text, drawing and runtime libraries: `RootNodeOwner.<init>` 3, `TimedEventQueue.dispatchEvent` 1, `LinkMenuTarget.linkAt-4LvPZ3Q` 1, `Popup_skikoKt.PopupLayout` 1, `NodeCoordinator.placeAt-f8xVGno` 1, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 1, `FrameRecomposer.performFrame` 1, `FrameRecomposer.runOnComposeThread` 1, `MenuKt.DropdownMenuContent-Qj0Zi0g` 1, `SwingUtilities.invokeLater` 1

### block menu: closing, 1st, first 0.5 s: 9 readings

- by kind: other 4, composing 4, measuring 1
- innermost function: `PictureRecorderKt._nFinishRecordingAsPicture` 2, `MeasureAndLayoutDelegate.dispatchOnPositionedCallbacks` 1, `CoroutineContextKt.newCoroutineContext` 1, `Intrinsics.areEqual` 1, `ConcurrentHashMap.putIfAbsent` 1, `ClassLoader.defineClass1` 1, `AccessController.getStackAccessControlContext` 1, `RectManager.insertOrUpdateTransformedNode` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 2, `GlobalSnapshotManager$Registration._init_$lambda$0` 1, `MeasureAndLayoutDelegate.dispatchOnPositionedCallbacks` 1, `FlushCoroutineDispatcher.dispatch` 1, `Key_desktopKt.Key` 1, `ScopeMap.add-impl` 1, `RectManager.insertOrUpdateTransformedNode` 1, `DesktopTextInputService2.<init>` 1
- functions of the app on the stack: 
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 2, `MeasureAndLayoutDelegate.dispatchOnPositionedCallbacks` 1, `SwingUtilities.invokeLater` 1, `FlushCoroutineDispatcher.dispatch` 1, `Key_desktopKt.Key` 1, `FrameRecomposer.performFrame` 1, `RectManager.insertOrUpdateTransformedNode` 1, `DesktopTextInputService2.<init>` 1

### block menu: opening, first 0.5 s: 48 readings

- by kind: composing 32, other 12, measuring 3, drawing 1
- innermost function: `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 19, `PictureRecorderKt._nFinishRecordingAsPicture` 5, `Intrinsics.areEqual` 3, `AccessController.getStackAccessControlContext` 3, `Managed._nInvokeFinalizer` 2, `Unsafe.unpark` 1, `CanvasKt._nClear` 1, `Unsafe.allocateInstance` 1, `CoroutineContext$Element$DefaultImpls.fold` 1, `SnapshotKt.overwriteUnusedRecordsLocked` 1
- innermost function of the app or of Compose: `FontCache.<init>` 19, `TimedEventQueue.dispatchEvent` 13, `GlobalSnapshotManager$Registration._init_$lambda$0` 2, `CompositionImpl.drainPendingModificationsLocked` 1, `FlushCoroutineDispatcher.dispatch` 1, `RulerTrackingMap.contains` 1, `SnapshotKt.overwriteUnusedRecordsLocked` 1, `MutableVector.contains` 1, `MutableSnapshot.advance$runtime` 1, `NoteeMenuKt.insetVertically$lambda$0` 1
- functions of the app on the stack: `NoteeMenuKt.NoteeMenu-ALd7niA` 20, `NoteeMenuKt.NoteeMenuPopup` 20, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 20, `NoteeItemMenuKt.PaneMenuBox` 20, `NoteeMenuKt.insetVertically` 1
- first function outside the text, drawing and runtime libraries: `RootNodeOwner.<init>` 19, `TimedEventQueue.dispatchEvent` 13, `FrameRecomposer.performFrame` 4, `SwingUtilities.invokeLater` 2, `NoteeMenuKt.insetVertically` 1, `FlushCoroutineDispatcher.dispatch` 1, `MenuKt.DropdownMenuContent_Qj0Zi0g` 1, `RulerTrackingMap.contains` 1, `AnimationScope.getValue` 1, `FlushCoroutineDispatcher.invokeSuspend` 1

### block menu: closing, first 0.5 s: 36 readings

- by kind: composing 17, other 16, measuring 2, drawing 1
- innermost function: `AccessController.getStackAccessControlContext` 7, `Managed._nInvokeFinalizer` 3, `PictureRecorderKt._nFinishRecordingAsPicture` 2, `Intrinsics.areEqual` 2, `BaseContinuationImpl.resumeWith` 2, `EventDispatchThread.filterAndCheckEvent` 1, `RenderNodeKt.RenderNode_nSetLayerPaint` 1, `BufferedChannelKt$createSegmentFunction$1.invoke` 1, `FrameRecomposer.performFrame` 1, `SnapshotStateObserver.observeReads` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 15, `GlobalSnapshotManager$Registration._init_$lambda$0` 2, `CompositionImpl.drainPendingModificationsLocked` 1, `DerivedSnapshotState$ResultRecord.readableHash` 1, `GapComposer.dispose$runtime` 1, `ReusableGraphicsLayerScope.setOutsets` 1, `GapComposer$CompositionContextImpl.dispose` 1, `PlatformWindowContext.locationInWindow` 1, `FlushCoroutineDispatcher.isDispatchNeeded` 1, `FrameRecomposer.performFrame` 1
- functions of the app on the stack: `NoteeMenuKt.pointAt_Uv8p0NA` 1
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 14, `FrameRecomposer.performFrame` 6, `SwingUtilities.invokeLater` 4, `NodeCoordinator.updateLayerParameters` 2, `FlushCoroutineDispatcher.isDispatchNeeded` 1, `FrameRecomposer.runOnComposeThread` 1, `Transition.onFrame` 1, `GlobalSnapshotManager.invokeSuspend` 1, `GraphicsLayerOwnerLayer.updateLayerProperties` 1, `SwingUtilities.convertPointToScreen` 1

### sub-menu: opening, 1st, first 0.5 s: 8 readings

- by kind: composing 8
- innermost function: `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 5, `MutableSnapshot.getReadObserver` 1, `CancellableContinuationImpl.detachChildIfNonReusable` 1, `Intrinsics.areEqual` 1
- innermost function of the app or of Compose: `FontCache.<init>` 5, `MutableSnapshot.getReadObserver` 1, `StructuralEqualityPolicy.equivalent` 1, `Recomposer.deriveStateLocked` 1
- functions of the app on the stack: `NoteeMenuKt.NoteeMenuPopup` 5, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 5
- first function outside the text, drawing and runtime libraries: `RootNodeOwner.<init>` 5, `GlobalSnapshotManager.invokeSuspend` 1, `Transition.setValue` 1, `RootNodeOwner.get_layoutDirection` 1

### sub-menu: opening, first 0.5 s: 24 readings

- by kind: composing 16, other 8
- innermost function: `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 9, `PictureRecorderKt._nFinishRecordingAsPicture` 3, `AccessController.getStackAccessControlContext` 3, `DispatchedContinuation.getContext` 2, `SnapshotStateObserver.drainChanges` 1, `DispatchedTask.run` 1, `ComposerChangeListWriter.remember` 1, `Intrinsics.areEqual` 1, `Managed._nInvokeFinalizer` 1, `FontListFontFamily.<init>` 1
- innermost function of the app or of Compose: `FontCache.<init>` 9, `TimedEventQueue.dispatchEvent` 6, `FlushCoroutineDispatcher.dispatch` 3, `CompositionImpl.drainPendingModificationsLocked` 1, `SnapshotStateObserver.drainChanges` 1, `ComposeSceneMediator.onRender$lambda$0$0` 1, `ComposerChangeListWriter.remember` 1, `Recomposer.awaitWorkAvailable` 1, `FontListFontFamily.<init>` 1
- functions of the app on the stack: `NoteeMenuKt.NoteeMenuPopup` 11, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 10, `NoteeMenuKt.menuText-mMm9nLU` 1, `NoteeMenuKt.NoteeMenuItem-oSxDymM` 1, `NoteeMenuKt.NoteeDropdownMenu_ILWXrKs` 1, `TypeKt.NoteeFontFamily` 1, `TypeKt.NoteeStyle` 1
- first function outside the text, drawing and runtime libraries: `RootNodeOwner.<init>` 9, `TimedEventQueue.dispatchEvent` 7, `SwingUtilities.invokeLater` 2, `FlushCoroutineDispatcher.dispatch` 1, `ComposeSceneMediator.onRender` 1, `GlobalSnapshotManager.invokeSuspend` 1, `TypeKt.NoteeFontFamily` 1, `FrameRecomposer.performFrame` 1, `ComposeSceneLayer_skikoKt.Content` 1

### notes: switching, 1st, first 0.5 s: 21 readings

- by kind: composing 12, other 5, measuring 4
- innermost function: `Intrinsics.areEqual` 4, `AccessController.getStackAccessControlContext` 4, `Managed._nInvokeFinalizer` 2, `MutableSnapshot.getReadObserver` 1, `Component.getLocationOnScreen_NoTreeLock` 1, `GapComposer.startReplaceGroup` 1, `PictureRecorderKt._nFinishRecordingAsPicture` 1, `SizeElement.create` 1, `IntList.<init>` 1, `RectManager.indexInRectList` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 4, `CompositionImpl.drainPendingModificationsLocked` 3, `FlushCoroutineDispatcher.dispatch` 2, `MutableSnapshot.getReadObserver` 1, `PlatformWindowContext.convertLocalToScreenPosition-R5De75A` 1, `GapComposer.updateComposerInvalidations-RY85e9Y$runtime` 1, `GapComposer.startReplaceGroup` 1, `SizeElement.create` 1, `RectManager.indexInRectList` 1, `GlobalSnapshotManager$Registration._init_$lambda$0` 1
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 3, `NoteeItemMenuKt.NoteeItemMenu` 2, `CompositionScreenKt.NoteeCompositionItem` 2, `CompositionScreenKt.invoke` 2, `NoteeItemMenuKt.PaneMenuBox` 2, `CompositionScreenKt.NoteeCompositionItemContent` 2, `EditorScreenKt.EditorScreen` 1, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 1, `NoteeNoteLinkKt.NoteeNoteLink` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 4, `FrameRecomposer.performFrame` 3, `SwingUtilities.invokeLater` 3, `PlatformWindowContext.convertLocalToScreenPosition-R5De75A` 1, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 1, `SizeElement.create` 1, `RectManager.indexInRectList` 1, `HoverInteractionKt.collectIsHoveredAsState` 1, `AlignmentLineKt.merge` 1, `LayoutNodeSubcompositionsState.getSlotIdAtIndex` 1

### notes: switching, first 0.5 s: 175 readings

- by kind: composing 100, other 31, measuring 29, drawing 15
- innermost function: `AccessController.getStackAccessControlContext` 18, `ParagraphKt._nLayout` 18, `PictureRecorderKt._nFinishRecordingAsPicture` 11, `Intrinsics.areEqual` 9, `Object.hashCode` 5, `ParagraphKt._nGetLineMetrics` 4, `ManagedStringKt._nAppend` 4, `GapPending.updateNodeCount` 3, `Unsafe.allocateInstance` 3, `ClassLoader.defineClass1` 3
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 25, `ParagraphLayouter.layoutParagraph` 18, `FlushCoroutineDispatcher.dispatch` 10, `GlobalSnapshotManager$Registration._init_$lambda$0` 6, `ParagraphBuilder.build` 6, `CompositionImpl.drainPendingModificationsLocked` 5, `SkiaParagraph.receiveLineMetrics` 4, `GapPending.updateNodeCount` 3, `NoteeTableMenusKt.tableHeaderMenuEntries` 2, `NoteeTableKt.NoteeTable` 2
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 26, `CompositionScreenKt.invoke` 24, `NoteeMainScreenKt.hiddenWhile` 24, `NoteeItemMenuKt.NoteeItemMenu` 19, `CompositionScreenKt.NoteeCompositionItem` 19, `NoteeItemMenuKt.PaneMenuBox` 18, `CompositionScreenKt.NoteeCompositionItemContent` 17, `TextFieldWithLineCountKt.TextFieldWithLineCount` 13, `TwoPaneLayout_desktopKt.TwoPaneLayout` 12, `NoteeTableKt.NoteeTable` 11
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 24, `SwingUtilities.invokeLater` 18, `FrameRecomposer.performFrame` 15, `TextFieldDelegate.draw-Q1vqE60` 6, `ParagraphLayoutCache.setLayoutDirection` 6, `MultiParagraphLayoutCache.setLayoutDirection` 6, `TextDelegate.layoutText-K40F9xA` 6, `LayoutNodeSubcompositionsState.subcompose` 3, `TextStringSimpleNode.draw` 3, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 3

### layout: to compact, 1st, first 0.5 s: 14 readings

- by kind: composing 7, drawing 3, other 2, measuring 2
- innermost function: `SnapshotKt.advanceGlobalSnapshot` 2, `SnapshotKt.readable` 2, `PictureRecorderKt._nBeginRecording` 1, `Intrinsics.areEqual` 1, `SlotWriter.moveGroupGapTo` 1, `TextUnit.hashCode-impl` 1, `Managed._nInvokeFinalizer` 1, `GapComposer.forceFreshInsertTable` 1, `SnapshotStateObserver.observeReads` 1, `SnapshotStateObserver$ObservedScopeMap.recordInvalidation` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 2, `SnapshotKt.advanceGlobalSnapshot` 2, `SnapshotKt.readable` 2, `SnapshotStateObserver$ObservedScopeMap.recordRead` 1, `SlotWriter.moveGroupGapTo` 1, `TextUnit.hashCode-impl` 1, `GapComposer.forceFreshInsertTable` 1, `SnapshotStateObserver.observeReads` 1, `SnapshotStateObserver$ObservedScopeMap.recordInvalidation` 1, `ComposerChangeListWriter.pushSlotTableOperationPreamble` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 2, `NoteeTabRowKt.measure_3p2s80s` 1, `TextFieldWithLineCountKt.TextFieldWithLineCount` 1, `NoteeTitleKt.NoteeTitle` 1, `PaneBlockControlsKt.PaneBlockFrame` 1
- first function outside the text, drawing and runtime libraries: `FrameRecomposer.performFrame` 4, `TimedEventQueue.dispatchEvent` 2, `RootNodeOwner.getShowLayoutBounds` 2, `LayoutNodeSubcompositionsState.subcompose` 2, `TextFieldDelegate.draw-Q1vqE60` 1, `TextUnit.hashCode-impl` 1, `MeasurePassDelegate.layoutChildren` 1, `LazyLayoutKt.LazyLayout` 1

### layout: compact to both, 1st, first 0.5 s: 101 readings

- by kind: measuring 37, drawing 30, composing 28, other 6
- innermost function: `ParagraphKt._nLayout` 12, `ParagraphBuilderKt._nAddText` 6, `ParagraphKt._nPaint` 6, `AccessController.getStackAccessControlContext` 6, `ManagedStringKt._nAppend` 4, `Intrinsics.areEqual` 3, `PictureRecorderKt._nFinishRecordingAsPicture` 3, `ParagraphBuilderKt._nBuild` 2, `Managed.<init>` 2, `SnapshotKt.readable` 2
- innermost function of the app or of Compose: `ParagraphBuilder.build` 13, `ParagraphLayouter.layoutParagraph` 12, `SkiaParagraph.paint-LG529CI` 6, `FlushCoroutineDispatcher.dispatch` 6, `TimedEventQueue.dispatchEvent` 3, `SnapshotStateObserver$ObservedScopeMap.recordRead` 3, `SkiaParagraph.receiveLineMetrics` 2, `SkiaBackedPaint.<init>` 2, `SnapshotKt.readable` 2, `GapComposer.startReplaceGroup` 2
- functions of the app on the stack: `TextFieldWithLineCountKt.TextFieldWithLineCount` 9, `PaneBlockControlsKt.PaneBlockFrame` 6, `NoteeMainScreenKt.hiddenWhile` 5, `NoteeShownTextFieldKt.NoteeShownTextField` 3, `NoSuggestions_desktopKt.NoSuggestions` 3, `NoteeTitleKt.NoteeTitle` 2, `CompositionScreenKt.invoke` 2, `ScrollSyncKt.step` 1, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 1, `NoteeItemMenuKt.NoteeItemMenu` 1
- first function outside the text, drawing and runtime libraries: `TextFieldDelegate.draw-Q1vqE60` 16, `TextDelegate.layoutText-K40F9xA` 13, `SwingUtilities.invokeLater` 6, `MultiParagraphLayoutCache.layoutText-K40F9xA` 4, `LayoutNodeSubcompositionsState.subcompose` 4, `TextStringSimpleNode.draw` 4, `TimedEventQueue.dispatchEvent` 3, `NoteeShownTextFieldKt.NoteeShownTextField` 3, `TextAnnotatedStringNode.draw` 3, `TextFieldWithLineCountKt.TextFieldWithLineCount` 3

### layout: to pane alone, 1st, first 0.5 s: 15 readings

- by kind: composing 12, measuring 2, drawing 1
- innermost function: `SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt.copyWithDefaultFontSize$SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt` 1, `NavigationEventHandlerKt.NavigationEventHandler$lambda$7$0` 1, `Intrinsics.areEqual` 1, `Unsafe.allocateInstance` 1, `SlotTableKt.access$updateGroupSize` 1, `PaneBlockDragger.<init>` 1, `NoteeTitleKt.NoteeTitle` 1, `FloatToDecimal.toString` 1, `Float.floatToRawIntBits` 1, `MutableVector.sortWith` 1
- innermost function of the app or of Compose: `HitTestResultKt.DistanceAndFlags` 1, `SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt.copyWithDefaultFontSize$SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt` 1, `MutatorMutex.<init>` 1, `SlotTableKt.access$updateGroupSize` 1, `PaneBlockDragger.<init>` 1, `NoteeTitleKt.NoteeTitle` 1, `DisposableEffectImpl.onRemembered` 1, `GlobalSnapshotManager$Registration._init_$lambda$0` 1, `NoteeMainScreenKt.hiddenWhile` 1, `MutableVector.sortWith` 1
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 8, `CompositionScreenKt.invoke` 7, `NoteeItemMenuKt.NoteeItemMenu` 4, `CompositionScreenKt.NoteeCompositionItem` 4, `NoteeItemMenuKt.PaneMenuBox` 4, `CompositionScreenKt.NoteeCompositionItemContent` 4, `NoteeListKt.NoteeList` 2, `NoteeListKt.NoteeListItemMenu` 2, `NoteeItemMenuKt.PaneItemPartMenuArea` 2, `NoteeListKt.NoteeListItemRow` 2
- first function outside the text, drawing and runtime libraries: `PaneBlockControlsKt.PaneBlockFrame` 2, `HitTestResultKt.DistanceAndFlags` 1, `MutatorMutex.<init>` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `FontResources_skikoKt.getCacheKey` 1, `PaneBlockDragger.<init>` 1, `NoteeTitleKt.NoteeTitle` 1, `NavigationEventHandlerKt.NavigationEventHandler` 1, `NoteeMainScreenKt.hiddenWhile` 1, `SwingUtilities.invokeLater` 1

### layout: pane alone to both, 1st, first 0.5 s: 9 readings

- by kind: composing 5, measuring 2, other 1, drawing 1
- innermost function: `MutableSnapshot.getReadObserver` 1, `TextAnnotatedStringNodeKt.hasLinks` 1, `SlotWriter.forAllDataInRememberOrder` 1, `GapComposer.doCompose-aFTiNEg` 1, `SnapshotStateObserver.observeReads` 1, `MetalRedrawer.needRender` 1, `AccessController.getStackAccessControlContext` 1, `JobSupport.invokeOnCompletionInternal$kotlinx_coroutines_core` 1, `GraphicsLayer.setPathOutline` 1
- innermost function of the app or of Compose: `MutableSnapshot.getReadObserver` 1, `GlobalSnapshotManager$Registration._init_$lambda$0` 1, `TextAnnotatedStringNodeKt.hasLinks` 1, `SlotWriter.forAllDataInRememberOrder` 1, `GapComposer.doCompose-aFTiNEg` 1, `SnapshotStateObserver.observeReads` 1, `SurfaceSkiaLayerComponent.needRender` 1, `Modifier$Node.markAsDetached$ui` 1, `GraphicsLayer.setPathOutline` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 1, `AnimatedIconKt.AnimatedIcon-oC9nPe0` 1, `ComposableSingletons.lambda_1401484063` 1, `ActionBarKt.ActionBar` 1, `AnimatedIconKt.AnimatedIcon_oC9nPe0` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `NoteeMainScreenKt.NoteeMainScreen` 1, `DesktopActionBarKt.DesktopActionBar` 1, `PaneBlockControlsKt.PaneBlockFrame` 1
- first function outside the text, drawing and runtime libraries: `LayoutNodeSubcompositionsState.disposeCurrentNodes` 1, `SwingUtilities.invokeLater` 1, `TextAnnotatedStringNodeKt.hasLinks` 1, `Modifier.markAsDetached` 1, `MeasurePassDelegate.remeasure-BRTryo0` 1, `SurfaceSkiaLayerComponent.needRender` 1, `FrameRecomposer.performFrame` 1, `GraphicsLayerOwnerLayer.updateOutline` 1, `LottieCompositionResultImpl.getValue` 1

### layout: to compact, first 0.5 s: 37 readings

- by kind: composing 11, measuring 10, other 8, drawing 8
- innermost function: `AccessController.getStackAccessControlContext` 5, `PictureRecorderKt._nFinishRecordingAsPicture` 3, `Managed._nInvokeFinalizer` 3, `ManagedStringKt._nAppend` 3, `ParagraphBuilderKt._nBuild` 2, `ParagraphBuilderKt._nAddText` 2, `SnapshotKt.readable` 2, `PaintKt.Paint_nMake` 1, `ParagraphKt._nLayout` 1, `Placeable$PlacementScope.handleMotionFrameOfReferencePlacement` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 7, `ParagraphBuilder.build` 7, `GlobalSnapshotManager$Registration._init_$lambda$0` 3, `SnapshotKt.readable` 2, `Placeable$PlacementScope.handleMotionFrameOfReferencePlacement` 1, `SkiaParagraph.receiveLineMetrics` 1, `SkiaBackedPath.synchronizeSkiaPathIfNeeded$ui_graphics` 1, `RootNodeOwner$OwnerImpl.onRequestRelayout` 1, `FlushCoroutineDispatcher.dispatch` 1, `BaseComposeScene.invokeInvalidationCallbacks` 1
- functions of the app on the stack: `TextFieldWithLineCountKt.TextFieldWithLineCount` 7, `NoteeMainScreenKt.hiddenWhile` 4, `ScrollbarKt.Scrollbar` 1, `ScrollbarDslKt.VerticalScrollbar` 1
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 7, `TextDelegate.layoutText-K40F9xA` 5, `TextFieldDelegate.draw-Q1vqE60` 4, `SwingUtilities.invokeLater` 4, `LottieAnimatableImpl.getUseCompositionFrameRate` 1, `BaseComposeScene.invokeInvalidationCallbacks` 1, `CombinedModifier.all` 1, `TextFieldWithLineCountKt.TextFieldWithLineCount` 1, `AnimatedVector2._init_` 1, `TextLinkScope.dispose` 1

### layout: compact to both, first 0.5 s: 176 readings

- by kind: measuring 69, drawing 61, composing 36, other 10
- innermost function: `ParagraphKt._nLayout` 26, `ParagraphKt._nGetLineMetrics` 14, `ParagraphKt._nPaint` 9, `ParagraphBuilderKt._nAddText` 8, `Managed.<init>` 7, `SnapshotKt.readable` 6, `Intrinsics.areEqual` 6, `ThreadMap.find` 6, `PictureRecorderKt._nFinishRecordingAsPicture` 5, `ParagraphBuilderKt._nPushStyle` 4
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 26, `ParagraphBuilder.build` 26, `SkiaParagraph.receiveLineMetrics` 14, `SkiaParagraph.paint-LG529CI` 9, `TimedEventQueue.dispatchEvent` 7, `SkiaBackedPaint.<init>` 6, `SnapshotKt.readable` 6, `ThreadMap.find` 6, `SnapshotStateObserver.observeReads` 5, `LoadedFont.hashCode` 4
- functions of the app on the stack: `TextFieldWithLineCountKt.TextFieldWithLineCount` 15, `PaneBlockControlsKt.PaneBlockFrame` 12, `NoteeMainScreenKt.hiddenWhile` 5, `NoSuggestions_desktopKt.NoSuggestions` 4, `NoteeTitleKt.NoteeTitle` 3, `TwoPaneLayout_desktopKt.TwoPaneLayout` 2, `NoteeShownTextFieldKt.NoteeShownTextField` 2, `CompositionScreenKt.invoke` 2, `NoteeInlineStylesKt.NoteeInlineText` 2, `AnimatedIconKt.AnimatedIcon-oC9nPe0` 1
- first function outside the text, drawing and runtime libraries: `TextFieldDelegate.draw-Q1vqE60` 27, `TextDelegate.layoutText-K40F9xA` 26, `MeasurePassDelegate.layoutChildren` 8, `TextFieldWithLineCountKt.TextFieldWithLineCount` 8, `MultiParagraphLayoutCache.layoutText-K40F9xA` 8, `TextAnnotatedStringNode.draw` 8, `TimedEventQueue.dispatchEvent` 7, `RootNodeOwner.getShowLayoutBounds` 5, `TextDelegate.layout-NN6Ew-U` 5, `LayoutNodeSubcompositionsState.subcompose` 5

### layout: to pane alone, first 0.5 s: 22 readings

- by kind: composing 18, measuring 3, drawing 1
- innermost function: `AccessController.getStackAccessControlContext` 3, `Object.hashCode` 2, `Intrinsics.areEqual` 2, `ParagraphKt._nLayout` 1, `MutableSnapshot.getReadObserver` 1, `AwaiterQueue.flushAndDispatchAwaiters` 1, `Character.isWhitespace` 1, `Class.getEnclosingMethod0` 1, `AnnotatedStringKt.getLocalAnnotations` 1, `LayoutNode.invalidateLayer$ui` 1
- innermost function of the app or of Compose: `CompositionImpl.drainPendingModificationsLocked` 2, `MutableSnapshot.getReadObserver` 1, `AwaiterQueue.flushAndDispatchAwaiters` 1, `LaunchedEffectImpl.onRemembered` 1, `FlushCoroutineDispatcher.dispatch` 1, `ScopeMap.add-impl` 1, `AnnotatedStringKt.getLocalAnnotations` 1, `LayoutNode.invalidateLayer$ui` 1, `MutableSnapshot.apply` 1, `NodeCoordinator.fromParentPosition-8S9VItk` 1
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 5, `CompositionScreenKt.invoke` 4, `NoteeItemMenuKt.NoteeItemMenu` 3, `CompositionScreenKt.NoteeCompositionItem` 3, `NoteeItemMenuKt.PaneMenuBox` 3, `CompositionScreenKt.NoteeCompositionItemContent` 2, `NoteeListKt.NoteeList` 1, `NoteeListKt.NoteeListItemMenu` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `TypeKt.NoteeStyle` 1
- first function outside the text, drawing and runtime libraries: `FrameRecomposer.performFrame` 5, `SwingUtilities.invokeLater` 3, `LazyLayoutPinnableItemKt.LazyLayoutPinnableItem` 1, `FontResources_skikoKt.getCacheKey` 1, `NodeCoordinator.fromParentPosition-8S9VItk` 1, `LinkStateInteractionSourceObserver.isHovered` 1, `LayoutNode.invalidateLayer` 1, `TextAnnotatedStringNode.draw` 1, `FlushCoroutineDispatcher.invokeSuspend` 1, `MultiParagraphLayoutCache.setLayoutDirection` 1

### layout: pane alone to both, first 0.5 s: 10 readings

- by kind: composing 4, other 3, drawing 3
- innermost function: `MetalRedrawer.access$draw` 1, `Intrinsics.areEqual` 1, `GapComposer.reportFreeMovableContent$reportGroup` 1, `LockFreeLinkedListNode.correctPrev` 1, `PictureRecorderKt._nFinishRecordingAsPicture` 1, `Image$Companion.makeFromBitmap` 1, `DispatchedContinuation.getContext` 1, `NodeCoordinator.invalidateLayer` 1, `LayoutModifierNodeCoordinator.getTail` 1, `JobSupport.nextChild` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 4, `LaunchedEffectImpl.onForgotten` 1, `GapComposer.reportFreeMovableContent$reportGroup` 1, `SkiaBackedCanvas.drawImageRect` 1, `Recomposer.deriveStateLocked` 1, `NodeCoordinator.invalidateLayer` 1, `LayoutModifierNodeCoordinator.getTail` 1
- functions of the app on the stack: `NoteeMainScreenKt.NoteeMainScreen` 1
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 5, `LayoutNodeDrawScope.drawImage-AZ2fEMs` 1, `FrameRecomposer.performFrame` 1, `NoteeMainScreenKt.NoteeMainScreen` 1, `NodeCoordinator.invalidateLayer` 1, `LayoutModifierNodeCoordinator.getTail` 1

### lock: locking, 1st, first 0.5 s: 19 readings

- by kind: composing 10, measuring 6, other 2, drawing 1
- innermost function: `TextStyleKt._nGetFontMetrics` 2, `Intrinsics.areEqual` 2, `ClassLoader.defineClass1` 2, `String.intern` 1, `TextIndent.getFirstLine-XSAIIZE` 1, `SequencesKt__SequenceBuilderKt.iterator` 1, `TextStringSimpleElement.<init>` 1, `PictureRecorderKt._nFinishRecordingAsPicture` 1, `AppKt.App$lambda$0$18$0` 1, `TextGeometricTransform$Companion.getNone$ui_text` 1
- innermost function of the app or of Compose: `ComputedStyle$Immutable.toSkTextStyle` 2, `OutlinedTextFieldMeasurePolicy.measure-3p2s80s` 2, `TimedEventQueue.dispatchEvent` 1, `FlushCoroutineDispatcher.dispatch` 1, `TextIndent.getFirstLine-XSAIIZE` 1, `TextStringSimpleElement.<init>` 1, `CharHelpers_skikoKt$codePointsOutsideDirectionalIsolate$1.invokeSuspend` 1, `SeekableTransitionState.setSnapshotStateObserver$animation_core` 1, `AppKt.App$lambda$0$18$0` 1, `TextGeometricTransform$Companion.getNone$ui_text` 1
- functions of the app on the stack: `ThemeKt.NoteeTheme` 4, `AppLocaleKt.AppLanguageEnvironment` 4, `AppKt.App` 4, `LockScreenKt.LockScreen` 3, `NoteeTextContextMenu.Area` 1, `ComposableSingletons.lambda_2111946297` 1, `LockScreenKt.invokeSuspend` 1
- first function outside the text, drawing and runtime libraries: `TextFieldDelegateKt.paragraphForDefaultText` 3, `TextFieldImplKt.invoke` 2, `ParagraphLayoutCache.setLayoutDirection` 2, `OutlinedTextFieldMeasurePolicy.measure-3p2s80s` 2, `TimedEventQueue.dispatchEvent` 1, `LayoutNodeSubcompositionsState.disposeCurrentNodes` 1, `TextStringSimpleElement.<init>` 1, `SuspendingPointerInputModifierNodeImpl.cancel` 1, `SeekableTransitionState.setSnapshotStateObserver` 1, `OutlinedTextFieldKt.OutlinedTextFieldLayout` 1

### lock: opening, 1st, first 0.5 s: 106 readings

- by kind: measuring 43, drawing 33, composing 24, other 6
- innermost function: `ParagraphKt._nLayout` 13, `ParagraphKt._nGetLineMetrics` 7, `ManagedStringKt._nAppend` 7, `ThreadMap.find` 4, `ParagraphBuilderKt._nAddText` 4, `ParagraphKt._nPaint` 4, `MeasurePassDelegate.remeasure-BRTryo0` 4, `Class.getEnclosingMethod0` 3, `SlotWriter.insertSlots` 3, `CanvasKt._nTranslate` 3
- innermost function of the app or of Compose: `ParagraphBuilder.build` 14, `ParagraphLayouter.layoutParagraph` 13, `SkiaParagraph.receiveLineMetrics` 7, `TimedEventQueue.dispatchEvent` 5, `ThreadMap.find` 4, `SkiaParagraph.paint-LG529CI` 4, `MeasurePassDelegate.remeasure-BRTryo0` 4, `TypeKt.NoteeFontFamily` 3, `LoadedFont.hashCode` 3, `SlotWriter.insertSlots` 3
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 11, `TextFieldWithLineCountKt.TextFieldWithLineCount` 10, `NoteeItemMenuKt.NoteeItemMenu` 4, `CompositionScreenKt.invoke` 4, `NoteeItemMenuKt.PaneMenuBox` 4, `CompositionScreenKt.NoteeCompositionItem` 4, `CompositionScreenKt.NoteeCompositionItemContent` 4, `NoteeMainScreenKt.hiddenWhile` 4, `TypeKt.NoteeFontFamily` 3, `TwoPaneLayout_desktopKt.TwoPaneLayout` 3
- first function outside the text, drawing and runtime libraries: `TextDelegate.layoutText-K40F9xA` 13, `TextFieldDelegate.draw-Q1vqE60` 11, `MultiParagraphLayoutCache.layoutText-K40F9xA` 6, `MeasurePassDelegate.remeasure-BRTryo0` 6, `TimedEventQueue.dispatchEvent` 5, `TextAnnotatedStringNode.draw` 5, `TextDelegate.layout-NN6Ew-U` 4, `TextFieldWithLineCountKt.TextFieldWithLineCount` 4, `TextStringSimpleNode.draw` 4, `FontResources_skikoKt.getCacheKey` 3

### lock: locking, first 0.5 s: 22 readings

- by kind: measuring 9, composing 8, other 5
- innermost function: `ParagraphKt._nLayout` 4, `TextStyleKt._nGetFontMetrics` 2, `AccessController.getStackAccessControlContext` 2, `MutableSnapshot.getReadObserver` 1, `ComposedModifierKt.materializeImpl` 1, `JobSupport.initParentJob` 1, `LookaheadCapablePlaceable$layout$1.placeChildren` 1, `CollectionsKt___CollectionsKt.joinTo` 1, `CompositionImpl.observesAnyOf` 1, `DrawModifierNodeKt.invalidateDraw` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 4, `TimedEventQueue.dispatchEvent` 2, `ComputedStyle$Immutable.toSkTextStyle` 2, `MutableSnapshot.getReadObserver` 1, `ComposedModifierKt.materializeImpl` 1, `FlushCoroutineDispatcher.dispatch` 1, `LookaheadCapablePlaceable$layout$1.placeChildren` 1, `CompositionImpl.observesAnyOf` 1, `DrawModifierNodeKt.invalidateDraw` 1, `LayoutNode.invalidateLayer$ui` 1
- functions of the app on the stack: `ThemeKt.NoteeTheme` 1, `AppLocaleKt.AppLanguageEnvironment` 1, `LockScreenKt.LockScreen` 1, `AppKt.App` 1, `TypeKt.NoteeFontFamily` 1, `TypeKt.NoteeStyle` 1
- first function outside the text, drawing and runtime libraries: `ParagraphLayoutCache.setLayoutDirection` 5, `TimedEventQueue.dispatchEvent` 2, `TextFieldDelegateKt.paragraphForDefaultText` 2, `LayoutNodeSubcompositionsState.disposeCurrentNodes` 1, `ComposedModifierKt.materializeImpl` 1, `AnimationScope.isRunning` 1, `DrawModifierNodeKt.invalidateDraw` 1, `TextFieldImplKt.Decoration-3J-VO9M` 1, `FontResources_skikoKt.invokeSuspend` 1, `FrameRecomposer.performFrame` 1

### lock: opening, first 0.5 s: 197 readings

- by kind: measuring 73, drawing 66, composing 45, other 13
- innermost function: `ParagraphKt._nLayout` 24, `ParagraphKt._nGetLineMetrics` 16, `ParagraphBuilderKt._nAddText` 14, `ParagraphBuilderKt._nPushStyle` 9, `Intrinsics.areEqual` 8, `ManagedStringKt._nAppend` 8, `ThreadMap.find` 5, `ParagraphKt._nPaint` 5, `AbstractList.hashCode` 5, `AccessController.getStackAccessControlContext` 5
- innermost function of the app or of Compose: `ParagraphBuilder.build` 35, `ParagraphLayouter.layoutParagraph` 24, `SkiaParagraph.receiveLineMetrics` 16, `TimedEventQueue.dispatchEvent` 5, `LoadedFont.hashCode` 5, `ThreadMap.find` 5, `SkiaParagraph.paint-LG529CI` 5, `FlushCoroutineDispatcher.dispatch` 5, `SnapshotKt.readable` 4, `SkiaBackedCanvas.translate` 4
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 19, `TextFieldWithLineCountKt.TextFieldWithLineCount` 18, `NoteeMainScreenKt.hiddenWhile` 11, `CompositionScreenKt.invoke` 7, `NoteeItemMenuKt.NoteeItemMenu` 5, `NoteeItemMenuKt.PaneMenuBox` 5, `CompositionScreenKt.NoteeCompositionItem` 5, `NoSuggestions_desktopKt.NoSuggestions` 4, `CompositionScreenKt.NoteeCompositionItemContent` 4, `NoteeTitleKt.NoteeTitle` 4
- first function outside the text, drawing and runtime libraries: `TextFieldDelegate.draw-Q1vqE60` 35, `TextDelegate.layoutText-K40F9xA` 26, `MeasurePassDelegate.layoutChildren` 8, `MultiParagraphLayoutCache.layoutText-K40F9xA` 7, `TextDelegate.layout-NN6Ew-U` 6, `TextFieldWithLineCountKt.TextFieldWithLineCount` 6, `FrameRecomposer.performFrame` 6, `TextAnnotatedStringNode.draw` 6, `MeasurePassDelegate.remeasure-BRTryo0` 6, `TimedEventQueue.dispatchEvent` 5

## The garbage collector, each run

- run-1: 127 collections during the session, 469.0 ms in all, the longest 26.0 ms (G1 Young Generation: 75, the longest 12.0 ms, G1 Concurrent GC: 52, the longest 26.0 ms).
- run-2: 108 collections during the session, 431.0 ms in all, the longest 24.0 ms (G1 Young Generation: 74, the longest 24.0 ms, G1 Concurrent GC: 34, the longest 7.0 ms).
- run-3: 110 collections during the session, 467.0 ms in all, the longest 22.0 ms (G1 Young Generation: 70, the longest 22.0 ms, G1 Concurrent GC: 40, the longest 6.0 ms).

## The machine (run 1)

- app: Noteelus 1.0.0, packaged
- system: Mac OS X 27.0.1 aarch64, 14 processors
- Java: 21.0.6+7-LTS, OpenJDK 64-Bit Server VM (mixed mode)
- Java options: -Dcompose.application.resources.dir=/Users/maguillaud/Documents/AndroidStudioProjects/Noteelus/.claude/worktrees/agent-a10415840bce29d27/composeApp/build/compose/binaries/main-release/app/Noteelus.app/Contents/app/resources -Dcompose.application.configure.swing.globals=true -XX:+ExplicitGCInvokesConcurrent -Dskiko.library.path=/Users/maguillaud/Documents/AndroidStudioProjects/Noteelus/.claude/worktrees/agent-a10415840bce29d27/composeApp/build/compose/binaries/main-release/app/Noteelus.app/Contents/app
- garbage collector: G1 Young Generation, G1 Concurrent GC, G1 Old Generation
- renderer: METAL (GraphicsApi: METAL)
- vsync: default (on)
- window: 1728 x 1084 points, not focused
- display: scale 2.0, 120 Hz (1728 x 1117)
- heap after the session: 109 MB used of 168 MB committed, at most 9216 MB
