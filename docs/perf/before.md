# Before: the real window, 12 November 2026

Noteelus --perf-run on the packaged app (tools/perf-run.sh), three runs on the owner's Mac (14-core
Apple silicon, 120 Hz screen), the window the size of the screen, on the code as it was before the
speed work of the real window (commit 96efeeb8, measured with the measure of commit 04f3d8f8). The
table is the median of the three runs; how to read it: docs/perf/README.md. A frame on time at
120 Hz is 8.3 ms; "missed a refresh" counts the frames over 12.5 ms.

## Where the real window is slow, in plain words

- **The explorer's panel, with a long note open** (the three lines at the top of the left bar, with
  « Syntaxe en un coup d'œil », 236 lines, in the editor): the owner's lag. In the first half
  second of its opening the window draws 319 frames for 10 openings where 600 were due: 286 of them
  miss a refresh, 129 take more than 16.7 ms, the median is 16.5 ms, and the main thread is busy
  460 ms of the 500. Each frame costs 14.8 ms of work: at each new width of the panel the editor
  wraps the whole note again, and each of the note's 236 line numbers is laid out again too, since
  each one was measured on the editor's whole width. Of the main thread's readings in that half
  second, 30 % are the numbers laid out and drawn again (ParagraphLayoutCache, TextStringSimpleNode),
  29 % the editor's own text (TextDelegate, TextFieldDelegate). The closing is the same.
- With the short « Bienvenue » (50 lines) open, the same opening is on time (25 of 1,126 frames
  miss a refresh, 3.8 ms of work a frame): the cost grows with the note.
- **A full stop of the collector every 30 s** while frames are drawn: Skiko's FrameWatcher calls
  System.gc() once 1,000 frames were drawn in 30 s, which with the default collector is a full
  collection: 6 per session, about 61 ms each, the window frozen, in the middle of the animations.
- **The first time** a panel opens is slower: the explorer's first frame comes 39 ms after the
  click, 11 of its 37 first frames miss a refresh, the main thread busy 460 ms of 500 (classes
  loaded, the explorer composed from nothing); Réglages' first opening 63 ms, a block's first menu
  31 ms.
- **The split's animations** (the compact layout to both panes, the lock screen lifting): about half
  the frames of their first half second miss a refresh (40 of 83, p90 17.5 ms): the editor and the
  pane wrap their text again at every frame of the split's 300 ms tween. Resizing the window: each
  step 23 to 25 ms.
- Typing in the editor, the pane and a cell, the wheel, the pointer, a line dragged, the menus, a
  change of note: on time (p99 under 23 ms, most under 12 ms), apart from one frame of 93 ms of the
  wheel where the pictures are first decoded.
- The start: the first frame at 1.24 s, usable at 1.38 s. The packaged Java runtime has no
  class-data sharing archive (vm info "mixed mode", without "sharing").

## The median of the three runs

Start: first frame 1240.1 ms after the JVM started, first usable frame 1375.5 ms (each run: 1240.1 / 1223.8 / 1370.5 and 1375.5 / 1336.4 / 1518.9).

| step | times | frames | frame median ms | p90 | p99 | worst | missed a refresh | > 16.7 ms | > 33 ms | drawing median ms | drawing worst | input to frame median ms | worst | lasts ms | main thread busy ms, each time | GC pauses | GC ms | longest GC ms |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| start: first frames | 1 | 3 | 102.2 | 352.2 | 352.2 | 352.2 | 3 | 3 | 2 | 51.5 | 352.2 | 0.0 | 0.0 | 0.0 | 482.6 | 0 | 0.0 | 0.0 |
| idle, 3 s | 1 | 0 | 0.0 | 0.0 | 0.0 | 0.0 | 0 | 0 | 0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0 | 0.0 | 0.0 |
| explorer: opening, 1st | 1 | 144 | 8.4 | 13.9 | 34.3 | 38.7 | 12 | 3 | 1 | 1.3 | 38.4 | 38.7 | 38.7 | 1377.3 | 644.0 | 0 | 0.0 | 0.0 |
| explorer: opening, 1st, first 0.5 s | 1 | 37 | 12.0 | 16.7 | 38.7 | 38.7 | 11 | 3 | 1 | 9.9 | 38.4 | 38.7 | 38.7 | 486.8 | 460.0 | 0 | 0.0 | 0.0 |
| explorer: closing, 1st | 1 | 111 | 8.3 | 9.9 | 12.8 | 14.2 | 1 | 0 | 0 | 3.5 | 11.8 | 12.0 | 12.0 | 930.8 | 409.1 | 0 | 0.0 | 0.0 |
| explorer: closing, 1st, first 0.5 s | 1 | 59 | 8.4 | 10.1 | 12.4 | 12.4 | 0 | 0 | 0 | 5.3 | 11.8 | 12.0 | 12.0 | 495.3 | 327.3 | 0 | 0.0 | 0.0 |
| explorer: opening | 19 | 3070 | 8.3 | 9.4 | 12.1 | 63.0 | 28 | 11 | 1 | 0.7 | 41.2 | 9.6 | 24.1 | 1351.1 | 373.5 | 22 | 201.0 | 61.0 |
| explorer: opening, first 0.5 s | 19 | 1126 | 8.3 | 9.7 | 15.0 | 42.6 | 25 | 10 | 1 | 3.8 | 41.2 | 9.6 | 24.1 | 494.5 | 273.5 | 19 | 139.0 | 55.0 |
| explorer: closing | 19 | 2153 | 8.3 | 9.4 | 12.7 | 24.0 | 24 | 3 | 0 | 2.3 | 20.1 | 4.9 | 17.4 | 926.2 | 311.9 | 18 | 91.0 | 15.0 |
| explorer: closing, first 0.5 s | 19 | 1137 | 8.3 | 9.5 | 13.6 | 24.0 | 20 | 3 | 0 | 3.3 | 20.1 | 4.9 | 17.4 | 494.2 | 248.3 | 15 | 76.0 | 15.0 |
| Réglages: opening, 1st | 1 | 2 | 9.8 | 57.6 | 62.7 | 62.7 | 1 | 1 | 1 | 1.3 | 62.7 | 62.7 | 62.7 | 74.8 | 68.0 | 0 | 0.0 | 0.0 |
| Réglages: opening, 1st, first 0.5 s | 1 | 2 | 9.8 | 57.6 | 62.7 | 62.7 | 1 | 1 | 1 | 1.3 | 62.7 | 62.7 | 62.7 | 74.8 | 68.0 | 0 | 0.0 | 0.0 |
| Réglages: closing, 1st | 1 | 4 | 5.9 | 10.5 | 10.5 | 10.5 | 0 | 0 | 0 | 0.4 | 10.4 | 10.5 | 10.5 | 26.2 | 15.8 | 0 | 0.0 | 0.0 |
| Réglages: closing, 1st, first 0.5 s | 1 | 4 | 5.9 | 10.5 | 10.5 | 10.5 | 0 | 0 | 0 | 0.4 | 10.4 | 10.5 | 10.5 | 26.2 | 15.8 | 0 | 0.0 | 0.0 |
| Réglages: opening | 5 | 11 | 7.3 | 9.7 | 11.6 | 11.6 | 0 | 0 | 0 | 1.3 | 11.5 | 10.2 | 11.6 | 12.8 | 13.4 | 1 | 2.0 | 2.0 |
| Réglages: opening, first 0.5 s | 5 | 11 | 7.3 | 9.7 | 11.6 | 11.6 | 0 | 0 | 0 | 1.3 | 11.5 | 10.2 | 11.6 | 12.8 | 13.4 | 1 | 2.0 | 2.0 |
| Réglages: closing | 5 | 22 | 7.0 | 8.5 | 13.7 | 13.7 | 1 | 0 | 0 | 0.5 | 8.5 | 8.1 | 8.5 | 25.5 | 15.0 | 0 | 0.0 | 0.0 |
| Réglages: closing, first 0.5 s | 5 | 22 | 7.0 | 8.5 | 13.7 | 13.7 | 1 | 0 | 0 | 0.5 | 8.5 | 8.1 | 8.5 | 25.5 | 15.0 | 0 | 0.0 | 0.0 |
| explorer, long note: opening | 10 | 1327 | 8.4 | 17.2 | 23.4 | 65.4 | 336 | 163 | 2 | 0.5 | 34.9 | 20.7 | 28.2 | 1359.9 | 611.9 | 13 | 111.0 | 43.0 |
| explorer, long note: opening, first 0.5 s | 10 | 319 | 16.5 | 20.3 | 27.5 | 29.2 | 286 | 129 | 0 | 14.8 | 28.1 | 20.7 | 28.2 | 499.0 | 460.5 | 8 | 68.0 | 11.0 |
| explorer, long note: closing | 10 | 861 | 8.5 | 17.3 | 24.8 | 43.1 | 335 | 108 | 1 | 0.8 | 41.6 | 17.1 | 24.7 | 940.2 | 580.8 | 15 | 99.0 | 15.0 |
| explorer, long note: closing, first 0.5 s | 10 | 328 | 15.2 | 19.1 | 30.7 | 43.1 | 291 | 68 | 1 | 14.0 | 41.6 | 17.1 | 24.7 | 501.4 | 465.4 | 12 | 82.0 | 15.0 |
| block menu: opening, 1st | 1 | 24 | 8.3 | 9.2 | 31.2 | 31.2 | 1 | 1 | 0 | 0.5 | 30.9 | 31.2 | 31.2 | 206.4 | 48.1 | 0 | 0.0 | 0.0 |
| block menu: opening, 1st, first 0.5 s | 1 | 24 | 8.3 | 9.2 | 31.2 | 31.2 | 1 | 1 | 0 | 0.5 | 30.9 | 31.2 | 31.2 | 206.4 | 48.1 | 0 | 0.0 | 0.0 |
| block menu: closing, 1st | 1 | 39 | 8.3 | 9.3 | 9.4 | 9.4 | 0 | 0 | 0 | 0.3 | 1.4 | 6.2 | 6.2 | 315.6 | 31.6 | 0 | 0.0 | 0.0 |
| block menu: closing, 1st, first 0.5 s | 1 | 39 | 8.3 | 9.3 | 9.4 | 9.4 | 0 | 0 | 0 | 0.3 | 1.4 | 6.2 | 6.2 | 315.6 | 31.6 | 0 | 0.0 | 0.0 |
| block menu: opening | 5 | 120 | 8.3 | 9.0 | 12.3 | 13.1 | 1 | 0 | 0 | 0.3 | 12.9 | 12.2 | 13.1 | 194.3 | 28.5 | 0 | 0.0 | 0.0 |
| block menu: opening, first 0.5 s | 5 | 120 | 8.3 | 9.0 | 12.3 | 13.1 | 1 | 0 | 0 | 0.3 | 12.9 | 12.2 | 13.1 | 194.3 | 28.5 | 0 | 0.0 | 0.0 |
| block menu: closing | 5 | 197 | 8.3 | 9.0 | 10.0 | 10.7 | 0 | 0 | 0 | 0.2 | 1.8 | 1.7 | 2.4 | 309.8 | 22.5 | 0 | 0.0 | 0.0 |
| block menu: closing, first 0.5 s | 5 | 197 | 8.3 | 9.0 | 10.0 | 10.7 | 0 | 0 | 0 | 0.2 | 1.8 | 1.7 | 2.4 | 309.8 | 22.5 | 0 | 0.0 | 0.0 |
| sub-menu: opening, 1st | 1 | 21 | 8.3 | 8.4 | 18.9 | 18.9 | 1 | 1 | 0 | 0.2 | 10.8 | 0.9 | 0.9 | 327.0 | 22.1 | 0 | 0.0 | 0.0 |
| sub-menu: opening, 1st, first 0.5 s | 1 | 21 | 8.3 | 8.4 | 18.9 | 18.9 | 1 | 1 | 0 | 0.2 | 10.8 | 0.9 | 0.9 | 327.0 | 22.1 | 0 | 0.0 | 0.0 |
| sub-menu: opening | 3 | 61 | 8.3 | 9.1 | 20.0 | 20.0 | 3 | 3 | 0 | 0.2 | 10.7 | 0.7 | 0.8 | 323.1 | 21.4 | 0 | 0.0 | 0.0 |
| sub-menu: opening, first 0.5 s | 3 | 61 | 8.3 | 9.1 | 20.0 | 20.0 | 3 | 3 | 0 | 0.2 | 10.7 | 0.7 | 0.8 | 323.1 | 21.4 | 0 | 0.0 | 0.0 |
| notes: switching, 1st | 1 | 42 | 8.3 | 8.7 | 20.0 | 20.0 | 1 | 1 | 0 | 0.4 | 14.9 | 7.8 | 7.8 | 340.5 | 57.3 | 0 | 0.0 | 0.0 |
| notes: switching, 1st, first 0.5 s | 1 | 42 | 8.3 | 8.7 | 20.0 | 20.0 | 1 | 1 | 0 | 0.4 | 14.9 | 7.8 | 7.8 | 340.5 | 57.3 | 0 | 0.0 | 0.0 |
| notes: switching | 8 | 323 | 8.3 | 9.1 | 22.8 | 50.7 | 11 | 8 | 1 | 0.4 | 47.5 | 6.4 | 10.5 | 338.3 | 67.2 | 3 | 7.0 | 4.0 |
| notes: switching, first 0.5 s | 8 | 323 | 8.3 | 9.1 | 22.8 | 50.7 | 11 | 8 | 1 | 0.4 | 47.5 | 6.4 | 10.5 | 338.3 | 67.2 | 3 | 7.0 | 4.0 |
| layout: to compact, 1st | 1 | 84 | 8.3 | 9.0 | 22.0 | 22.0 | 2 | 2 | 0 | 0.2 | 20.8 | 21.0 | 21.0 | 714.7 | 80.0 | 0 | 0.0 | 0.0 |
| layout: to compact, 1st, first 0.5 s | 1 | 58 | 8.3 | 9.0 | 22.0 | 22.0 | 2 | 2 | 0 | 0.2 | 20.8 | 21.0 | 21.0 | 497.5 | 68.5 | 0 | 0.0 | 0.0 |
| layout: compact to both, 1st | 1 | 91 | 8.3 | 16.0 | 25.0 | 25.0 | 19 | 8 | 0 | 0.2 | 24.8 | 25.0 | 25.0 | 908.1 | 344.7 | 1 | 5.0 | 5.0 |
| layout: compact to both, 1st, first 0.5 s | 1 | 42 | 8.5 | 17.3 | 25.0 | 25.0 | 19 | 8 | 0 | 1.0 | 24.8 | 25.0 | 25.0 | 494.9 | 323.3 | 1 | 5.0 | 5.0 |
| layout: to pane alone, 1st | 1 | 24 | 8.3 | 9.1 | 17.3 | 17.3 | 1 | 1 | 0 | 0.4 | 16.5 | 17.3 | 17.3 | 200.1 | 30.9 | 0 | 0.0 | 0.0 |
| layout: to pane alone, 1st, first 0.5 s | 1 | 24 | 8.3 | 9.1 | 17.3 | 17.3 | 1 | 1 | 0 | 0.4 | 16.5 | 17.3 | 17.3 | 200.1 | 30.9 | 0 | 0.0 | 0.0 |
| layout: pane alone to both, 1st | 1 | 19 | 8.3 | 8.7 | 8.9 | 8.9 | 0 | 0 | 0 | 0.4 | 7.9 | 8.2 | 8.2 | 144.9 | 19.7 | 0 | 0.0 | 0.0 |
| layout: pane alone to both, 1st, first 0.5 s | 1 | 19 | 8.3 | 8.7 | 8.9 | 8.9 | 0 | 0 | 0 | 0.4 | 7.9 | 8.2 | 8.2 | 144.9 | 19.7 | 0 | 0.0 | 0.0 |
| layout: to compact | 2 | 168 | 8.3 | 9.0 | 19.7 | 26.2 | 4 | 4 | 0 | 0.2 | 26.1 | 17.6 | 26.2 | 710.5 | 79.3 | 0 | 0.0 | 0.0 |
| layout: to compact, first 0.5 s | 2 | 115 | 8.3 | 9.0 | 19.7 | 26.2 | 4 | 4 | 0 | 0.2 | 26.1 | 17.6 | 26.2 | 492.6 | 68.0 | 0 | 0.0 | 0.0 |
| layout: compact to both | 2 | 182 | 8.4 | 16.6 | 23.9 | 25.1 | 40 | 17 | 0 | 0.2 | 25.0 | 23.0 | 25.1 | 900.4 | 342.4 | 2 | 10.0 | 5.0 |
| layout: compact to both, first 0.5 s | 2 | 83 | 9.1 | 17.5 | 25.1 | 25.1 | 40 | 16 | 0 | 1.0 | 25.0 | 23.0 | 25.1 | 491.9 | 321.4 | 2 | 10.0 | 5.0 |
| layout: to pane alone | 2 | 48 | 8.3 | 9.3 | 14.7 | 14.7 | 2 | 0 | 0 | 0.4 | 14.6 | 14.3 | 14.7 | 195.9 | 28.7 | 0 | 0.0 | 0.0 |
| layout: to pane alone, first 0.5 s | 2 | 48 | 8.3 | 9.3 | 14.7 | 14.7 | 2 | 0 | 0 | 0.4 | 14.6 | 14.3 | 14.7 | 195.9 | 28.7 | 0 | 0.0 | 0.0 |
| layout: pane alone to both | 2 | 38 | 8.3 | 8.8 | 9.7 | 9.7 | 0 | 0 | 0 | 0.3 | 6.3 | 6.2 | 6.6 | 145.3 | 17.3 | 0 | 0.0 | 0.0 |
| layout: pane alone to both, first 0.5 s | 2 | 38 | 8.3 | 8.8 | 9.7 | 9.7 | 0 | 0 | 0 | 0.3 | 6.3 | 6.2 | 6.6 | 145.3 | 17.3 | 0 | 0.0 | 0.0 |
| editor: 80 keys | 1 | 240 | 4.3 | 8.5 | 15.8 | 21.3 | 3 | 1 | 0 | 2.0 | 14.5 | 19.0 | 19.0 | 5853.4 | 1020.2 | 5 | 34.0 | 22.0 |
| pane paragraph: 40 keys | 1 | 123 | 3.8 | 8.9 | 11.8 | 12.7 | 1 | 0 | 0 | 2.0 | 11.5 | 11.8 | 11.8 | 2974.4 | 507.5 | 2 | 47.0 | 37.0 |
| table cell: 20 keys | 1 | 118 | 8.2 | 9.3 | 17.9 | 29.3 | 5 | 2 | 0 | 0.4 | 11.1 | 3.2 | 3.2 | 1903.7 | 271.5 | 1 | 3.0 | 3.0 |
| wheel: down to the end | 1 | 990 | 8.1 | 9.3 | 14.0 | 93.4 | 14 | 5 | 3 | 0.7 | 29.9 | 1.3 | 1.3 | 8396.1 | 1723.6 | 5 | 11.0 | 4.0 |
| wheel: back to the top | 1 | 1000 | 8.1 | 9.2 | 11.5 | 18.8 | 6 | 1 | 0 | 0.6 | 8.3 | 1.3 | 1.3 | 8336.6 | 1361.4 | 4 | 12.0 | 5.0 |
| pointer: down the pane | 1 | 235 | 7.6 | 8.7 | 9.7 | 13.8 | 1 | 0 | 0 | 0.2 | 1.7 | 0.6 | 0.6 | 1916.5 | 186.6 | 1 | 43.0 | 43.0 |
| handle: drag a line | 1 | 106 | 8.2 | 8.6 | 9.3 | 9.4 | 0 | 0 | 0 | 0.1 | 2.5 | 2.0 | 2.0 | 870.6 | 71.1 | 0 | 0.0 | 0.0 |
| window: narrower | 1 | 60 | 4.6 | 25.0 | 29.4 | 29.4 | 20 | 20 | 0 | 0.8 | 23.1 | 3.1 | 3.1 | 670.2 | 557.8 | 0 | 0.0 | 0.0 |
| window: wider | 1 | 60 | 3.3 | 23.1 | 40.0 | 40.0 | 20 | 20 | 1 | 0.7 | 34.9 | 22.6 | 22.6 | 673.7 | 495.0 | 3 | 9.0 | 9.0 |
| lock: locking, 1st | 1 | 32 | 8.3 | 8.9 | 18.6 | 18.6 | 1 | 1 | 0 | 0.8 | 18.3 | 18.6 | 18.6 | 271.4 | 50.1 | 0 | 0.0 | 0.0 |
| lock: locking, 1st, first 0.5 s | 1 | 32 | 8.3 | 8.9 | 18.6 | 18.6 | 1 | 1 | 0 | 0.8 | 18.3 | 18.6 | 18.6 | 271.4 | 50.1 | 0 | 0.0 | 0.0 |
| lock: opening, 1st | 1 | 92 | 8.4 | 16.0 | 28.1 | 28.1 | 19 | 8 | 0 | 0.3 | 24.2 | 96.8 | 96.8 | 1109.0 | 366.1 | 1 | 3.0 | 3.0 |
| lock: opening, 1st, first 0.5 s | 1 | 31 | 15.5 | 22.2 | 28.1 | 28.1 | 19 | 8 | 0 | 14.2 | 24.2 | 96.8 | 96.8 | 500.1 | 331.9 | 1 | 3.0 | 3.0 |
| lock: locking | 2 | 63 | 8.3 | 9.0 | 9.5 | 9.5 | 0 | 0 | 0 | 0.9 | 6.8 | 5.4 | 7.1 | 248.7 | 35.6 | 0 | 0.0 | 0.0 |
| lock: locking, first 0.5 s | 2 | 63 | 8.3 | 9.0 | 9.5 | 9.5 | 0 | 0 | 0 | 0.9 | 6.8 | 5.4 | 7.1 | 248.7 | 35.6 | 0 | 0.0 | 0.0 |
| lock: opening | 2 | 184 | 8.4 | 16.5 | 24.2 | 26.6 | 38 | 14 | 0 | 0.3 | 23.4 | 93.7 | 95.8 | 1099.4 | 354.6 | 3 | 12.0 | 5.0 |
| lock: opening, first 0.5 s | 2 | 62 | 15.3 | 21.6 | 26.6 | 26.6 | 37 | 14 | 0 | 14.0 | 23.4 | 93.7 | 95.8 | 492.1 | 321.7 | 3 | 12.0 | 5.0 |

## Run 1: where the long frames (over 20.0 ms) spent their time

Each count is one reading of the main thread's stack, every 2 ms, during a long frame.

### start: first frames: 3 long frames, 37 readings

- by kind: composing 14, other 12, measuring 8, drawing 3
- innermost function (the code that ran): `CWrapper$NSWindow.isKeyWindow` 3, `NativeLibrary.findEntry0` 2, `ClassLoader.defineClass1` 2, `NodeCoordinator.findCommonAncestor$ui` 1, `CoroutineContextKt.newCoroutineContext` 1, `AquaUtils.<clinit>` 1, `DelegatableNodeKt.access$pop` 1, `NodeCoordinator.placeSelf-MLgxB_4` 1, `MutableSnapshot.apply` 1, `PaintKt.Paint_nReset` 1
- innermost function of the app or of Compose: `AwtWindow_desktopKt$AwtWindow$4$1$showJob$1.invokeSuspend` 5, `TimedEventQueue.dispatchEvent` 2, `SkiaParagraph.receiveLineMetrics` 2, `NodeCoordinator.findCommonAncestor$ui` 1, `SemanticsNode.fillOneLayerOfSemanticsWrappers` 1, `DelegatableNodeKt.access$pop` 1, `EditorViewModel$special$$inlined$flatMapLatest$1.invokeSuspend` 1, `NodeCoordinator.placeSelf-MLgxB_4` 1, `MutableSnapshot.apply` 1, `EditorViewModel$special$$inlined$map$3.collect` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 5, `TextFieldWithLineCountKt.TextFieldWithLineCount` 4, `TwoPaneLayout_desktopKt.TwoPaneLayout` 3, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 3, `NavHostKt.AppNavigation` 3, `AppKt.App` 3, `NoteeMainScreenKt.NoteeMainScreen` 3, `CompositionViewModel.invoke` 2, `EditorViewModel.invoke` 2, `EditorViewModel.invokeSuspend` 2

### explorer: opening, 1st: 2 long frames, 32 readings

- by kind: composing 19, measuring 8, other 4, drawing 1
- innermost function (the code that ran): `FontCollectionKt._nFindTypefaces` 2, `Inflater.inflateBytesBytes` 2, `MethodHandleNatives.resolve` 2, `ClassLoader.defineClass1` 2, `TimedEventQueue.dispatchEvent` 1, `TypefaceRequestCache.runCached` 1, `IntervalList$Interval.<init>` 1, `NativeLibrary.findEntry0` 1, `Managed.<init>` 1, `BoundMethodHandle.<init>` 1
- innermost function of the app or of Compose: `NoteeMainScreenKt.BonsaiContent` 3, `NoteeMainScreenKt.ExplorerContent` 3, `FontCache.loadPlatformTypes-RetOiIg$ui_text` 2, `TimedEventQueue.dispatchEvent` 1, `TypefaceRequestCache.runCached` 1, `ParagraphBuilder.emptyLineMetrics$ui_text` 1, `NotesTreeKt.notesTreeOf$branchesOf` 1, `GapComposer.start-AzEfcrM` 1, `IntervalList$Interval.<init>` 1, `BranchNode.<clinit>` 1
- functions of the app on the stack: `NoteeMainScreenKt.ExplorerContent` 12, `DesktopActionBarKt.DesktopActionBar` 10, `NoteeMainScreenKt.NoteeMainScreen` 10, `NoteeMainScreenKt.BonsaiContent` 4, `UiNodeKt.Node` 3, `BonsaiKt.invoke` 3, `NoteeMainScreenKt.hiddenWhile` 3, `ExplorerTreeKt.explorerBonsaiStyle_Bx497Mc` 2, `ExplorerTreeKt.ExplorerTree` 2, `ComposableSingletons.lambda_1037078462` 2

### explorer: opening, 1st, first 0.5 s: 2 long frames, 32 readings

- by kind: composing 19, measuring 8, other 4, drawing 1
- innermost function (the code that ran): `FontCollectionKt._nFindTypefaces` 2, `Inflater.inflateBytesBytes` 2, `MethodHandleNatives.resolve` 2, `ClassLoader.defineClass1` 2, `TimedEventQueue.dispatchEvent` 1, `TypefaceRequestCache.runCached` 1, `IntervalList$Interval.<init>` 1, `NativeLibrary.findEntry0` 1, `Managed.<init>` 1, `BoundMethodHandle.<init>` 1
- innermost function of the app or of Compose: `NoteeMainScreenKt.BonsaiContent` 3, `NoteeMainScreenKt.ExplorerContent` 3, `FontCache.loadPlatformTypes-RetOiIg$ui_text` 2, `TimedEventQueue.dispatchEvent` 1, `TypefaceRequestCache.runCached` 1, `ParagraphBuilder.emptyLineMetrics$ui_text` 1, `NotesTreeKt.notesTreeOf$branchesOf` 1, `GapComposer.start-AzEfcrM` 1, `IntervalList$Interval.<init>` 1, `BranchNode.<clinit>` 1
- functions of the app on the stack: `NoteeMainScreenKt.ExplorerContent` 12, `DesktopActionBarKt.DesktopActionBar` 10, `NoteeMainScreenKt.NoteeMainScreen` 10, `NoteeMainScreenKt.BonsaiContent` 4, `UiNodeKt.Node` 3, `BonsaiKt.invoke` 3, `NoteeMainScreenKt.hiddenWhile` 3, `ExplorerTreeKt.explorerBonsaiStyle_Bx497Mc` 2, `ExplorerTreeKt.ExplorerTree` 2, `ComposableSingletons.lambda_1037078462` 2

### explorer: opening: 4 long frames, 31 readings

- by kind: composing 21, measuring 7, drawing 3
- innermost function (the code that ran): `ComposedModifierKt.materializeImpl` 1, `ToolbarKt.ResponsiveToolbar$lambda$7` 1, `FillNode.measure-3p2s80s` 1, `LanguageQualifier.equals` 1, `GapComposer.rememberedValue` 1, `Recomposer.composeInitial$runtime` 1, `Objects.hashCode` 1, `LayoutNode.getParent$ui` 1, `SnapshotKt.current` 1, `SlotWriter.update` 1
- innermost function of the app or of Compose: `ComposedModifierKt.materializeImpl` 1, `ToolbarKt.ResponsiveToolbar$lambda$7` 1, `FillNode.measure-3p2s80s` 1, `LocaleList.hashCode` 1, `GapComposer.rememberedValue` 1, `Recomposer.composeInitial$runtime` 1, `LayoutNode.getParent$ui` 1, `SnapshotKt.current` 1, `SlotWriter.update` 1, `SaveableStateHolderImpl.<init>` 1
- functions of the app on the stack: `DesktopActionBarKt.DesktopActionBar` 9, `NoteeMainScreenKt.ExplorerContent` 8, `NoteeMainScreenKt.NoteeMainScreen` 8, `NoteeMainScreenKt.hiddenWhile` 5, `ExplorerTreeKt.ExplorerTree` 2, `UiNodeKt.Node` 2, `BonsaiKt.invoke` 2, `NoteeSearchBarKt.NoteeSearchBar-8V94_ZQ` 2, `TreeKt.Tree` 2, `ToolbarKt.ResponsiveToolbar` 2

### explorer: opening, first 0.5 s: 4 long frames, 31 readings

- by kind: composing 21, measuring 7, drawing 3
- innermost function (the code that ran): `ComposedModifierKt.materializeImpl` 1, `ToolbarKt.ResponsiveToolbar$lambda$7` 1, `FillNode.measure-3p2s80s` 1, `LanguageQualifier.equals` 1, `GapComposer.rememberedValue` 1, `Recomposer.composeInitial$runtime` 1, `Objects.hashCode` 1, `LayoutNode.getParent$ui` 1, `SnapshotKt.current` 1, `SlotWriter.update` 1
- innermost function of the app or of Compose: `ComposedModifierKt.materializeImpl` 1, `ToolbarKt.ResponsiveToolbar$lambda$7` 1, `FillNode.measure-3p2s80s` 1, `LocaleList.hashCode` 1, `GapComposer.rememberedValue` 1, `Recomposer.composeInitial$runtime` 1, `LayoutNode.getParent$ui` 1, `SnapshotKt.current` 1, `SlotWriter.update` 1, `SaveableStateHolderImpl.<init>` 1
- functions of the app on the stack: `DesktopActionBarKt.DesktopActionBar` 9, `NoteeMainScreenKt.ExplorerContent` 8, `NoteeMainScreenKt.NoteeMainScreen` 8, `NoteeMainScreenKt.hiddenWhile` 5, `ExplorerTreeKt.ExplorerTree` 2, `UiNodeKt.Node` 2, `BonsaiKt.invoke` 2, `NoteeSearchBarKt.NoteeSearchBar-8V94_ZQ` 2, `TreeKt.Tree` 2, `ToolbarKt.ResponsiveToolbar` 2

### explorer: closing: 1 long frames, 3 readings

- by kind: measuring 2, composing 1
- innermost function (the code that ran): `MutableScatterMap.set` 1, `String.substring` 1, `JobSupport.makeCancelling` 1
- innermost function of the app or of Compose: `ScopeMap.set-impl` 1, `Actuals_skikoKt.removePost` 1, `ParagraphBuilder.build` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 1

### explorer: closing, first 0.5 s: 1 long frames, 3 readings

- by kind: measuring 2, composing 1
- innermost function (the code that ran): `MutableScatterMap.set` 1, `String.substring` 1, `JobSupport.makeCancelling` 1
- innermost function of the app or of Compose: `ScopeMap.set-impl` 1, `Actuals_skikoKt.removePost` 1, `ParagraphBuilder.build` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 1

### Réglages: opening, 1st: 1 long frames, 25 readings

- by kind: composing 21, measuring 4
- innermost function (the code that ran): `ClassLoader.defineClass1` 5, `ClassLoader.defineClass0` 2, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$26` 1, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$31` 1, `RowKt.rowMeasurePolicy` 1, `Frame.setInputFrameFromDescriptor` 1, `ScopeMap.add-impl` 1, `ScatterMap.get` 1, `NestedScrollDispatcher.<init>` 1, `LookaheadCapablePlaceable.invalidateAlignmentLinesFromPositionChange` 1
- innermost function of the app or of Compose: `SettingsScreenKt.SettingsScreen-cTzpE40` 4, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$26` 1, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$31` 1, `SettingsComponentsKt.SettingsRowContent-T042LqI` 1, `RowKt.rowMeasurePolicy` 1, `ScopeMap.add-impl` 1, `NestedScrollDispatcher.<init>` 1, `CompositionImpl.addPendingInvalidationsLocked` 1, `LookaheadCapablePlaceable.invalidateAlignmentLinesFromPositionChange` 1, `SliderState.<init>` 1
- functions of the app on the stack: `ComposableSingletons.lambda_1401484063` 17, `ActionBarKt.ActionBar` 17, `TwoPaneLayout_desktopKt.TwoPaneLayout` 17, `DesktopActionBarKt.DesktopActionBar` 17, `NoteeMainScreenKt.NoteeMainScreen` 17, `SettingsScreenKt.SettingsScreen-cTzpE40` 16, `SettingsComponentsKt.SettingsCard` 10, `SettingsScreenKt.SettingsScreen_cTzpE40` 10, `SettingsComponentsKt.SettingsRowContent-T042LqI` 6, `SettingsComponentsKt.SettingsRow-hYmLsZ8` 6

### Réglages: opening, 1st, first 0.5 s: 1 long frames, 25 readings

- by kind: composing 21, measuring 4
- innermost function (the code that ran): `ClassLoader.defineClass1` 5, `ClassLoader.defineClass0` 2, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$26` 1, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$31` 1, `RowKt.rowMeasurePolicy` 1, `Frame.setInputFrameFromDescriptor` 1, `ScopeMap.add-impl` 1, `ScatterMap.get` 1, `NestedScrollDispatcher.<init>` 1, `LookaheadCapablePlaceable.invalidateAlignmentLinesFromPositionChange` 1
- innermost function of the app or of Compose: `SettingsScreenKt.SettingsScreen-cTzpE40` 4, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$26` 1, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$31` 1, `SettingsComponentsKt.SettingsRowContent-T042LqI` 1, `RowKt.rowMeasurePolicy` 1, `ScopeMap.add-impl` 1, `NestedScrollDispatcher.<init>` 1, `CompositionImpl.addPendingInvalidationsLocked` 1, `LookaheadCapablePlaceable.invalidateAlignmentLinesFromPositionChange` 1, `SliderState.<init>` 1
- functions of the app on the stack: `ComposableSingletons.lambda_1401484063` 17, `ActionBarKt.ActionBar` 17, `TwoPaneLayout_desktopKt.TwoPaneLayout` 17, `DesktopActionBarKt.DesktopActionBar` 17, `NoteeMainScreenKt.NoteeMainScreen` 17, `SettingsScreenKt.SettingsScreen-cTzpE40` 16, `SettingsComponentsKt.SettingsCard` 10, `SettingsScreenKt.SettingsScreen_cTzpE40` 10, `SettingsComponentsKt.SettingsRowContent-T042LqI` 6, `SettingsComponentsKt.SettingsRow-hYmLsZ8` 6

### Réglages: closing, 1st: 1 long frames, 8 readings

- by kind: composing 7, drawing 1
- innermost function (the code that ran): `Intrinsics.areEqual` 2, `Updater.set-impl` 1, `CompositionImpl.applyChangesInLocked` 1, `DrawModifierNodeKt.invalidateDraw` 1, `SlotWriter.insertGroups` 1, `SnapshotKt.current` 1, `CanvasKt._nDrawPath` 1
- innermost function of the app or of Compose: `Updater.set-impl` 1, `SkiaBackedCanvas.drawPath` 1, `CompositionImpl.applyChangesInLocked` 1, `TextFieldValue.equals` 1, `DrawModifierNodeKt.invalidateDraw` 1, `SlotWriter.insertGroups` 1, `SnapshotKt.current` 1, `GapComposer.changed` 1
- functions of the app on the stack: `ComposableSingletons.lambda_1401484063` 3, `ActionBarKt.ActionBar` 3, `TwoPaneLayout_desktopKt.TwoPaneLayout` 3, `NoteeMainScreenKt.NoteeMainScreen` 3, `DesktopActionBarKt.DesktopActionBar` 3, `NoteeMainScreenKt.hiddenWhile` 2, `AnimatedIconKt.AnimatedIcon-oC9nPe0` 1, `NoteeIconButtonKt.NoteeIconButtonBox_yBXNGS4` 1, `UiNodeKt.Node` 1, `BonsaiKt.invoke` 1

### Réglages: closing, 1st, first 0.5 s: 1 long frames, 8 readings

- by kind: composing 7, drawing 1
- innermost function (the code that ran): `Intrinsics.areEqual` 2, `Updater.set-impl` 1, `CompositionImpl.applyChangesInLocked` 1, `DrawModifierNodeKt.invalidateDraw` 1, `SlotWriter.insertGroups` 1, `SnapshotKt.current` 1, `CanvasKt._nDrawPath` 1
- innermost function of the app or of Compose: `Updater.set-impl` 1, `SkiaBackedCanvas.drawPath` 1, `CompositionImpl.applyChangesInLocked` 1, `TextFieldValue.equals` 1, `DrawModifierNodeKt.invalidateDraw` 1, `SlotWriter.insertGroups` 1, `SnapshotKt.current` 1, `GapComposer.changed` 1
- functions of the app on the stack: `ComposableSingletons.lambda_1401484063` 3, `ActionBarKt.ActionBar` 3, `TwoPaneLayout_desktopKt.TwoPaneLayout` 3, `NoteeMainScreenKt.NoteeMainScreen` 3, `DesktopActionBarKt.DesktopActionBar` 3, `NoteeMainScreenKt.hiddenWhile` 2, `AnimatedIconKt.AnimatedIcon-oC9nPe0` 1, `NoteeIconButtonKt.NoteeIconButtonBox_yBXNGS4` 1, `UiNodeKt.Node` 1, `BonsaiKt.invoke` 1

### Réglages: opening: 3 long frames, 28 readings

- by kind: composing 19, measuring 6, drawing 3
- innermost function (the code that ran): `ParagraphKt._nLayout` 4, `Arrays.fill` 1, `Applier.apply` 1, `Recomposer.readObserverOf$lambda$0` 1, `Class.getEnclosingMethod0` 1, `DesktopActionBarKt.DesktopActionBar$lambda$10$0$0$1` 1, `RefCnt.<init>` 1, `SemanticsOwnerAccessibility.onSemanticsChange` 1, `ClassReference$Companion.getClassSimpleName` 1, `VectorPainterKt.rememberVectorPainter` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 4, `TypeKt.NoteeFontFamily` 4, `SkiaColorFilter_skikoKt.actualTintColorFilter-xETnrds` 1, `Applier.apply` 1, `Recomposer.readObserverOf$lambda$0` 1, `DesktopActionBarKt.DesktopActionBar$lambda$10$0$0$1` 1, `SemanticsOwnerAccessibility.onSemanticsChange` 1, `ParagraphBuilder.updateForegroundPaint` 1, `PlatformOptimizedCancellationException.<init>` 1, `VectorPainterKt.rememberVectorPainter` 1
- functions of the app on the stack: `ComposableSingletons.lambda_1401484063` 14, `ActionBarKt.ActionBar` 14, `TwoPaneLayout_desktopKt.TwoPaneLayout` 14, `NoteeMainScreenKt.NoteeMainScreen` 14, `DesktopActionBarKt.DesktopActionBar` 14, `SettingsScreenKt.SettingsScreen-cTzpE40` 11, `SettingsComponentsKt.SettingsCard` 10, `SettingsScreenKt.SettingsScreen_cTzpE40` 8, `SettingsComponentsKt.SettingsRowContent-T042LqI` 6, `TypeKt.NoteeStyle` 6

### Réglages: opening, first 0.5 s: 3 long frames, 28 readings

- by kind: composing 19, measuring 6, drawing 3
- innermost function (the code that ran): `ParagraphKt._nLayout` 4, `Arrays.fill` 1, `Applier.apply` 1, `Recomposer.readObserverOf$lambda$0` 1, `Class.getEnclosingMethod0` 1, `DesktopActionBarKt.DesktopActionBar$lambda$10$0$0$1` 1, `RefCnt.<init>` 1, `SemanticsOwnerAccessibility.onSemanticsChange` 1, `ClassReference$Companion.getClassSimpleName` 1, `VectorPainterKt.rememberVectorPainter` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 4, `TypeKt.NoteeFontFamily` 4, `SkiaColorFilter_skikoKt.actualTintColorFilter-xETnrds` 1, `Applier.apply` 1, `Recomposer.readObserverOf$lambda$0` 1, `DesktopActionBarKt.DesktopActionBar$lambda$10$0$0$1` 1, `SemanticsOwnerAccessibility.onSemanticsChange` 1, `ParagraphBuilder.updateForegroundPaint` 1, `PlatformOptimizedCancellationException.<init>` 1, `VectorPainterKt.rememberVectorPainter` 1
- functions of the app on the stack: `ComposableSingletons.lambda_1401484063` 14, `ActionBarKt.ActionBar` 14, `TwoPaneLayout_desktopKt.TwoPaneLayout` 14, `NoteeMainScreenKt.NoteeMainScreen` 14, `DesktopActionBarKt.DesktopActionBar` 14, `SettingsScreenKt.SettingsScreen-cTzpE40` 11, `SettingsComponentsKt.SettingsCard` 10, `SettingsScreenKt.SettingsScreen_cTzpE40` 8, `SettingsComponentsKt.SettingsRowContent-T042LqI` 6, `TypeKt.NoteeStyle` 6

### explorer, long note: opening: 55 long frames, 342 readings

- by kind: measuring 187, drawing 121, composing 30, other 4
- innermost function (the code that ran): `ParagraphKt._nLayout` 174, `ParagraphKt._nGetLineMetrics` 14, `ManagedStringKt._nAppend` 13, `Managed.<init>` 10, `Intrinsics.areEqual` 9, `ParagraphBuilderKt._nPushStyle` 8, `CanvasKt._nTranslate` 5, `ParagraphKt._nPaint` 5, `ParagraphBuilderKt._nBuild` 4, `ParagraphBuilderKt._nAddText` 4
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 175, `ParagraphBuilder.build` 37, `SkiaParagraph.receiveLineMetrics` 14, `SkiaBackedPaint.<init>` 9, `SnapshotStateObserver.observeReads` 7, `SkiaParagraph.paint-LG529CI` 5, `SkiaBackedCanvas.translate` 5, `ParagraphBuilder.updateForegroundPaint` 4, `TimedEventQueue.dispatchEvent` 3, `ParagraphBuilder.defaultFont_delegate$lambda$0` 3
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 172, `TextFieldWithLineCountKt.TextFieldWithLineCount` 61, `DesktopActionBarKt.DesktopActionBar` 8, `PaneBlockControlsKt.PaneBlockFrame` 8, `NoteeMainScreenKt.NoteeMainScreen` 6, `NoteeMainScreenKt.ExplorerContent` 5, `UiNodeKt.Node` 3, `BonsaiKt.invoke` 3, `ExplorerTreeKt.ExplorerTree` 2, `NoteeShownTextFieldKt.NoteeShownTextField` 2

### explorer, long note: opening, first 0.5 s: 34 long frames, 225 readings

- by kind: measuring 122, drawing 74, composing 27, other 2
- innermost function (the code that ran): `ParagraphKt._nLayout` 110, `ParagraphKt._nGetLineMetrics` 9, `Managed.<init>` 8, `ManagedStringKt._nAppend` 6, `Intrinsics.areEqual` 5, `ParagraphBuilderKt._nPushStyle` 5, `ParagraphBuilderKt._nBuild` 4, `ParagraphKt._nPaint` 4, `CanvasKt._nTranslate` 3, `PaintKt.Paint_nMake` 3
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 111, `ParagraphBuilder.build` 22, `SkiaParagraph.receiveLineMetrics` 9, `SkiaBackedPaint.<init>` 7, `SkiaParagraph.paint-LG529CI` 4, `SkiaBackedCanvas.translate` 3, `SnapshotStateObserver.observeReads` 3, `FlushCoroutineDispatcher.dispatch` 3, `CompositionLocalMapKt.read` 2, `SnapshotStateObserver$ObservedScopeMap.recordRead` 2
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 113, `TextFieldWithLineCountKt.TextFieldWithLineCount` 31, `DesktopActionBarKt.DesktopActionBar` 7, `PaneBlockControlsKt.PaneBlockFrame` 7, `NoteeMainScreenKt.NoteeMainScreen` 6, `NoteeMainScreenKt.ExplorerContent` 5, `UiNodeKt.Node` 3, `BonsaiKt.invoke` 3, `ExplorerTreeKt.ExplorerTree` 2, `NoteeShownTextFieldKt.NoteeShownTextField` 2

### explorer, long note: closing: 64 long frames, 382 readings

- by kind: measuring 213, drawing 145, composing 18, other 6
- innermost function (the code that ran): `ParagraphKt._nLayout` 212, `ParagraphBuilderKt._nAddText` 16, `ParagraphKt._nGetLineMetrics` 14, `Managed.<init>` 10, `ParagraphKt._nPaint` 9, `Intrinsics.areEqual` 8, `ManagedStringKt._nAppend` 7, `ParagraphBuilderKt._nPushStyle` 6, `ParagraphBuilderKt._nBuild` 4, `SnapshotKt.readable` 4
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 213, `ParagraphBuilder.build` 42, `SkiaParagraph.receiveLineMetrics` 15, `SkiaParagraph.paint-LG529CI` 9, `TimedEventQueue.dispatchEvent` 6, `SkiaBackedPaint.<init>` 6, `ComputedStyle$Immutable.toSkTextStyle` 5, `SnapshotKt.readable` 4, `LoadedFont.hashCode` 4, `ParagraphBuilder.textStyleToParagraphStyle` 4
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 208, `TextFieldWithLineCountKt.TextFieldWithLineCount` 74, `PaneBlockControlsKt.PaneBlockFrame` 11, `NoSuggestions_desktopKt.NoSuggestions` 3, `NoteeTabRowKt.NoteeTabRow_8V94_ZQ` 3, `DesktopActionBarKt.DesktopActionBar` 2, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 1, `PaneRows.update` 1, `AnimatedIconKt.AnimatedIcon-oC9nPe0` 1, `PaneRows.paragraphRows` 1

### explorer, long note: closing, first 0.5 s: 27 long frames, 190 readings

- by kind: measuring 104, drawing 67, composing 14, other 5
- innermost function (the code that ran): `ParagraphKt._nLayout` 96, `Managed.<init>` 7, `ParagraphKt._nGetLineMetrics` 7, `Intrinsics.areEqual` 5, `ParagraphBuilderKt._nAddText` 5, `ParagraphKt._nPaint` 4, `SnapshotKt.readable` 3, `TextStyleKt._nSetFontFamilies` 3, `CanvasKt._nTranslate` 3, `ParagraphBuilderKt._nPushStyle` 3
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 97, `ParagraphBuilder.build` 16, `SkiaParagraph.receiveLineMetrics` 7, `TimedEventQueue.dispatchEvent` 5, `SkiaBackedPaint.<init>` 4, `SkiaParagraph.paint-LG529CI` 4, `ComputedStyle$Immutable.toSkTextStyle` 4, `SnapshotKt.readable` 3, `ParagraphBuilder.textStyleToParagraphStyle` 3, `SkiaBackedCanvas.translate` 3
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 105, `TextFieldWithLineCountKt.TextFieldWithLineCount` 24, `PaneBlockControlsKt.PaneBlockFrame` 11, `NoSuggestions_desktopKt.NoSuggestions` 3, `NoteeTabRowKt.NoteeTabRow_8V94_ZQ` 3, `DesktopActionBarKt.DesktopActionBar` 2, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 1, `AnimatedIconKt.AnimatedIcon-oC9nPe0` 1

### block menu: opening, 1st: 1 long frames, 12 readings

- by kind: composing 10, measuring 2
- innermost function (the code that ran): `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 3, `ClassLoader.defineClass1` 2, `LayoutNodeLayoutDelegate.setCoordinatesAccessedDuringModifierPlacement` 1, `Unsafe.allocateInstance` 1, `ClassLoader.defineClass0` 1, `TypeConvertingMethodAdapter.convertType` 1, `CoroutineContext$DefaultImpls.plus$lambda$0` 1, `CanvasLayersComposeSceneImpl$AttachedComposeSceneLayer$owner$1.getWindowInsets` 1, `URLClassPath.getResource` 1
- innermost function of the app or of Compose: `FontCache.<init>` 3, `Transition.animateTo$animation_core` 1, `SkikoMenu_skikoKt.DropdownMenu-IlH_yew` 1, `NodeCoordinator.getDrawBlock` 1, `LayoutNodeLayoutDelegate.setCoordinatesAccessedDuringModifierPlacement` 1, `Popup_skikoKt.Popup` 1, `NoteeMenuKt.NoteeMenuItem-oSxDymM` 1, `PaneBlockControlsKt.PaneBlockHandles` 1, `AbsoluteAlignment.<clinit>` 1, `CanvasLayersComposeSceneImpl$AttachedComposeSceneLayer$owner$1.getWindowInsets` 1
- functions of the app on the stack: `NoteeMenuKt.NoteeMenuPopup` 8, `PaneBlockControlsKt.PaneBlockFrame` 8, `NoteeMenuKt.NoteeMenu-ALd7niA` 7, `CompositionScreenKt.invoke` 7, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 7, `NoteeItemMenuKt.PaneMenuBox` 7, `NoteeMenuKt.insetVertically` 1, `NoteeMenuKt.NoteeMenuItem-oSxDymM` 1, `NoteeMenuKt.pointAt_Uv8p0NA` 1, `PaneBlockControlsKt.PaneBlockHandles` 1

### block menu: opening, 1st, first 0.5 s: 1 long frames, 12 readings

- by kind: composing 10, measuring 2
- innermost function (the code that ran): `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 3, `ClassLoader.defineClass1` 2, `LayoutNodeLayoutDelegate.setCoordinatesAccessedDuringModifierPlacement` 1, `Unsafe.allocateInstance` 1, `ClassLoader.defineClass0` 1, `TypeConvertingMethodAdapter.convertType` 1, `CoroutineContext$DefaultImpls.plus$lambda$0` 1, `CanvasLayersComposeSceneImpl$AttachedComposeSceneLayer$owner$1.getWindowInsets` 1, `URLClassPath.getResource` 1
- innermost function of the app or of Compose: `FontCache.<init>` 3, `Transition.animateTo$animation_core` 1, `SkikoMenu_skikoKt.DropdownMenu-IlH_yew` 1, `NodeCoordinator.getDrawBlock` 1, `LayoutNodeLayoutDelegate.setCoordinatesAccessedDuringModifierPlacement` 1, `Popup_skikoKt.Popup` 1, `NoteeMenuKt.NoteeMenuItem-oSxDymM` 1, `PaneBlockControlsKt.PaneBlockHandles` 1, `AbsoluteAlignment.<clinit>` 1, `CanvasLayersComposeSceneImpl$AttachedComposeSceneLayer$owner$1.getWindowInsets` 1
- functions of the app on the stack: `NoteeMenuKt.NoteeMenuPopup` 8, `PaneBlockControlsKt.PaneBlockFrame` 8, `NoteeMenuKt.NoteeMenu-ALd7niA` 7, `CompositionScreenKt.invoke` 7, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 7, `NoteeItemMenuKt.PaneMenuBox` 7, `NoteeMenuKt.insetVertically` 1, `NoteeMenuKt.NoteeMenuItem-oSxDymM` 1, `NoteeMenuKt.pointAt_Uv8p0NA` 1, `PaneBlockControlsKt.PaneBlockHandles` 1

### notes: switching: 5 long frames, 50 readings

- by kind: composing 26, measuring 12, drawing 9, other 3
- innermost function (the code that ran): `ParagraphKt._nLayout` 10, `GapPending.updateNodeCount` 4, `ClassLoader.defineClass1` 3, `Managed.<init>` 2, `ParagraphKt._nGetLineMetrics` 2, `ClassLoader.defineClass0` 2, `AccessController.getStackAccessControlContext` 2, `NoteeMenuEntry$SubMenu.<init>` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `GapComposer.start-AzEfcrM` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 10, `GapPending.updateNodeCount` 4, `SkiaParagraph.receiveLineMetrics` 2, `TimedEventQueue.dispatchEvent` 2, `NoteeTableKt.NoteeTable` 2, `MutatorMutex.<init>` 1, `NoteeMenuEntry$SubMenu.<init>` 1, `SkiaParagraph.paint-LG529CI` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `TileMode.<clinit>` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 23, `PaneBlockControlsKt.PaneBlockFrame` 15, `CompositionScreenKt.invoke` 13, `CompositionScreenKt.NoteeCompositionItem` 13, `NoteeItemMenuKt.NoteeItemMenu` 12, `NoteeItemMenuKt.PaneMenuBox` 12, `CompositionScreenKt.NoteeCompositionItemContent` 12, `TextFieldWithLineCountKt.TextFieldWithLineCount` 11, `TwoPaneLayout_desktopKt.TwoPaneLayout` 9, `NoteeMainScreenKt.NoteeMainScreen` 9

### notes: switching, first 0.5 s: 5 long frames, 50 readings

- by kind: composing 26, measuring 12, drawing 9, other 3
- innermost function (the code that ran): `ParagraphKt._nLayout` 10, `GapPending.updateNodeCount` 4, `ClassLoader.defineClass1` 3, `Managed.<init>` 2, `ParagraphKt._nGetLineMetrics` 2, `ClassLoader.defineClass0` 2, `AccessController.getStackAccessControlContext` 2, `NoteeMenuEntry$SubMenu.<init>` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `GapComposer.start-AzEfcrM` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 10, `GapPending.updateNodeCount` 4, `SkiaParagraph.receiveLineMetrics` 2, `TimedEventQueue.dispatchEvent` 2, `NoteeTableKt.NoteeTable` 2, `MutatorMutex.<init>` 1, `NoteeMenuEntry$SubMenu.<init>` 1, `SkiaParagraph.paint-LG529CI` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `TileMode.<clinit>` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 23, `PaneBlockControlsKt.PaneBlockFrame` 15, `CompositionScreenKt.invoke` 13, `CompositionScreenKt.NoteeCompositionItem` 13, `NoteeItemMenuKt.NoteeItemMenu` 12, `NoteeItemMenuKt.PaneMenuBox` 12, `CompositionScreenKt.NoteeCompositionItemContent` 12, `TextFieldWithLineCountKt.TextFieldWithLineCount` 11, `TwoPaneLayout_desktopKt.TwoPaneLayout` 9, `NoteeMainScreenKt.NoteeMainScreen` 9

### layout: to compact, 1st: 2 long frames, 15 readings

- by kind: measuring 6, drawing 5, composing 4
- innermost function (the code that ran): `ParagraphKt._nLayout` 9, `Placeable$PlacementScope.handleMotionFrameOfReferencePlacement` 1, `TextAnnotatedStringElement.equals` 1, `GapComposer.end` 1, `CanvasKt._nTranslate` 1, `ClassLoader.defineClass1` 1, `GapComposer.startRestartGroup` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 9, `Placeable$PlacementScope.handleMotionFrameOfReferencePlacement` 1, `TextAnnotatedStringElement.equals` 1, `SkiaBackedCanvas.translate` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `GapComposer.end` 1, `GapComposer.startRestartGroup` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 7, `TextFieldWithLineCountKt.TextFieldWithLineCount` 2, `NoteeInlineStylesKt.NoteeInlineText` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `ToolbarKt.ResponsiveToolbar` 1, `ToolbarKt.ToolbarIcon-RfXq3Jk` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `NoteeTitleKt.NoteeTitle` 1

### layout: to compact, 1st, first 0.5 s: 2 long frames, 15 readings

- by kind: measuring 6, drawing 5, composing 4
- innermost function (the code that ran): `ParagraphKt._nLayout` 9, `Placeable$PlacementScope.handleMotionFrameOfReferencePlacement` 1, `TextAnnotatedStringElement.equals` 1, `GapComposer.end` 1, `CanvasKt._nTranslate` 1, `ClassLoader.defineClass1` 1, `GapComposer.startRestartGroup` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 9, `Placeable$PlacementScope.handleMotionFrameOfReferencePlacement` 1, `TextAnnotatedStringElement.equals` 1, `SkiaBackedCanvas.translate` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `GapComposer.end` 1, `GapComposer.startRestartGroup` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 7, `TextFieldWithLineCountKt.TextFieldWithLineCount` 2, `NoteeInlineStylesKt.NoteeInlineText` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `ToolbarKt.ResponsiveToolbar` 1, `ToolbarKt.ToolbarIcon-RfXq3Jk` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `NoteeTitleKt.NoteeTitle` 1

### layout: compact to both, 1st: 3 long frames, 23 readings

- by kind: drawing 8, measuring 7, composing 7, other 1
- innermost function (the code that ran): `ParagraphKt._nLayout` 12, `AccessController.getStackAccessControlContext` 2, `SnapshotKt.takeNewSnapshot$lambda$0` 1, `AbstractList.listIterator` 1, `ThreadMap.find` 1, `GraphicsLayerModifierKt.graphicsLayer` 1, `PictureRecorderKt._nFinishRecordingAsPicture` 1, `CanvasDrawScope.drawImage-AZ2fEMs` 1, `LruHashMap.isEmpty` 1, `MeasurePassDelegate.layoutChildren` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 12, `SnapshotKt.takeNewSnapshot$lambda$0` 1, `TimedEventQueue.dispatchEvent` 1, `TextLayoutCache.put` 1, `LocaleList.equals` 1, `FlushCoroutineDispatcher.dispatch` 1, `ThreadMap.find` 1, `GraphicsLayerModifierKt.graphicsLayer` 1, `CanvasDrawScope.drawImage-AZ2fEMs` 1, `MeasurePassDelegate.layoutChildren` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 5, `PaneBlockControlsKt.PaneBlockFrame` 3, `TextFieldWithLineCountKt.TextFieldWithLineCount` 2, `PaneBlockControlsKt.inGutter_3ABfNKs` 1, `NoteeTitleKt.NoteeTitle` 1, `CompositionScreenKt.invoke` 1

### layout: compact to both, 1st, first 0.5 s: 3 long frames, 23 readings

- by kind: drawing 8, measuring 7, composing 7, other 1
- innermost function (the code that ran): `ParagraphKt._nLayout` 12, `AccessController.getStackAccessControlContext` 2, `SnapshotKt.takeNewSnapshot$lambda$0` 1, `AbstractList.listIterator` 1, `ThreadMap.find` 1, `GraphicsLayerModifierKt.graphicsLayer` 1, `PictureRecorderKt._nFinishRecordingAsPicture` 1, `CanvasDrawScope.drawImage-AZ2fEMs` 1, `LruHashMap.isEmpty` 1, `MeasurePassDelegate.layoutChildren` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 12, `SnapshotKt.takeNewSnapshot$lambda$0` 1, `TimedEventQueue.dispatchEvent` 1, `TextLayoutCache.put` 1, `LocaleList.equals` 1, `FlushCoroutineDispatcher.dispatch` 1, `ThreadMap.find` 1, `GraphicsLayerModifierKt.graphicsLayer` 1, `CanvasDrawScope.drawImage-AZ2fEMs` 1, `MeasurePassDelegate.layoutChildren` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 5, `PaneBlockControlsKt.PaneBlockFrame` 3, `TextFieldWithLineCountKt.TextFieldWithLineCount` 2, `PaneBlockControlsKt.inGutter_3ABfNKs` 1, `NoteeTitleKt.NoteeTitle` 1, `CompositionScreenKt.invoke` 1

### layout: compact to both: 6 long frames, 41 readings

- by kind: measuring 22, drawing 13, composing 6
- innermost function (the code that ran): `ParagraphKt._nLayout` 19, `ParagraphKt._nGetLineMetrics` 2, `SnapshotStateObserver.observeReads` 2, `TextStyleKt._nGetFontMetrics` 1, `ParagraphBuilderKt._nBuild` 1, `TextStyleKt._nSetFontFamilies` 1, `LazyLayoutItemAnimator.onDrawDisappearingItems` 1, `MutableScatterSet.minusAssign` 1, `TreeMap.fixAfterDeletion` 1, `AbstractList.hashCode` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 19, `ParagraphBuilder.build` 3, `SkiaParagraph.receiveLineMetrics` 2, `SnapshotStateObserver.observeReads` 2, `ComputedStyle$Immutable.toSkTextStyle` 2, `DepthSortedSet.remove` 1, `LazyLayoutItemAnimator.onDrawDisappearingItems` 1, `LoadedFont.hashCode` 1, `Actuals_skikoKt.postDelayed` 1, `LazySaveableStateHolder.SaveableStateProvider$lambda$0$0` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 10, `TextFieldWithLineCountKt.TextFieldWithLineCount` 7, `PaneBlockControlsKt.PaneBlockFrame` 2, `NoteeTabRowKt.measure-3p2s80s` 1, `NoteeItemMenuKt.NoteeItemMenu` 1, `CompositionScreenKt.NoteeCompositionItem` 1, `TextFieldWithLineCountKt.noteLineStartsOf` 1, `PaneBlockControlsKt.inGapBelow_VpY3zN4` 1, `NoteeTitleKt.NoteeTitle` 1, `CompositionScreenKt.invoke` 1

### layout: compact to both, first 0.5 s: 6 long frames, 41 readings

- by kind: measuring 22, drawing 13, composing 6
- innermost function (the code that ran): `ParagraphKt._nLayout` 19, `ParagraphKt._nGetLineMetrics` 2, `SnapshotStateObserver.observeReads` 2, `TextStyleKt._nGetFontMetrics` 1, `ParagraphBuilderKt._nBuild` 1, `TextStyleKt._nSetFontFamilies` 1, `LazyLayoutItemAnimator.onDrawDisappearingItems` 1, `MutableScatterSet.minusAssign` 1, `TreeMap.fixAfterDeletion` 1, `AbstractList.hashCode` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 19, `ParagraphBuilder.build` 3, `SkiaParagraph.receiveLineMetrics` 2, `SnapshotStateObserver.observeReads` 2, `ComputedStyle$Immutable.toSkTextStyle` 2, `DepthSortedSet.remove` 1, `LazyLayoutItemAnimator.onDrawDisappearingItems` 1, `LoadedFont.hashCode` 1, `Actuals_skikoKt.postDelayed` 1, `LazySaveableStateHolder.SaveableStateProvider$lambda$0$0` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 10, `TextFieldWithLineCountKt.TextFieldWithLineCount` 7, `PaneBlockControlsKt.PaneBlockFrame` 2, `NoteeTabRowKt.measure-3p2s80s` 1, `NoteeItemMenuKt.NoteeItemMenu` 1, `CompositionScreenKt.NoteeCompositionItem` 1, `TextFieldWithLineCountKt.noteLineStartsOf` 1, `PaneBlockControlsKt.inGapBelow_VpY3zN4` 1, `NoteeTitleKt.NoteeTitle` 1, `CompositionScreenKt.invoke` 1

### editor: 80 keys: 1 long frames, 6 readings

- by kind: input 2, measuring 2, drawing 1, composing 1
- innermost function (the code that ran): `ParagraphKt._nLayout` 1, `ParagraphStyleKt.ParagraphStyle_nMake` 1, `Float.valueOf` 1, `TextFieldWithLineCountKt.TextFieldWithLineCount` 1, `TextFieldKeyInput_desktopKt.isPrintable` 1, `Character$UnicodeBlock.<clinit>` 1
- innermost function of the app or of Compose: `TextFieldKeyInput_desktopKt.isPrintable` 2, `SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt.ComputedStyle-JjAujRU$SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt` 1, `ParagraphLayouter.layoutParagraph` 1, `ParagraphBuilder.textStyleToParagraphStyle` 1, `TextFieldWithLineCountKt.TextFieldWithLineCount` 1
- functions of the app on the stack: `TextFieldWithLineCountKt.TextFieldWithLineCount` 2, `EditorScreenKt.EditorScreen` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1

### wheel: down to the end: 5 long frames, 80 readings

- by kind: input 53, composing 24, drawing 2, other 1
- innermost function (the code that ran): `LWCToolkit.isCapsLockOn` 53, `ClassLoader.defineClass1` 8, `Inflater.inflateBytesBytes` 2, `ParagraphKt._nLayout` 1, `Class.initClassName` 1, `NodeCoordinator.findCommonAncestor$ui` 1, `TextFieldKt$TextField$3.invoke` 1, `ConcurrentHashMap.putIfAbsent` 1, `MethodHandleNatives.resolve` 1, `PaneGraphPanelKt.PaneGraph` 1
- innermost function of the app or of Compose: `ComposeSceneMediator_desktopKt.getLockingKeyStateSafe` 53, `NoteePictureKt.NoteePicture$lambda$0` 5, `RememberEventDispatcher.dispatchRememberList` 2, `CompositionScreenKt.NoteeCompositionItemContent` 2, `NodeCoordinator.findCommonAncestor$ui` 1, `NoteeGraphKt.NoteeGraph$lambda$0$2$0` 1, `FlushCoroutineDispatcher.dispatch` 1, `TextFieldKt$TextField$3.invoke` 1, `FlowLayoutKt.rowMeasurementMultiContentHelper` 1, `ProvideContentColorTextStyleKt.ProvideContentColorTextStyle-3J-VO9M` 1
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 12, `NoteeItemMenuKt.NoteeItemMenu` 10, `CompositionScreenKt.NoteeCompositionItem` 10, `CompositionScreenKt.invoke` 10, `NoteeItemMenuKt.PaneMenuBox` 10, `CompositionScreenKt.NoteeCompositionItemContent` 10, `NoteePictureKt.NoteePicture` 5, `NoteeGraphKt.NoteeGraph` 4, `NoteeVariableKt.NoteeVariable` 4, `NoteeVariableKt.NoteeVariableInput` 4

### window: narrower: 14 long frames, 100 readings

- by kind: measuring 55, drawing 32, other 8, composing 5
- innermost function (the code that ran): `ParagraphKt._nLayout` 46, `SnapshotStateObserver.observeReads` 6, `Intrinsics.areEqual` 5, `ParagraphBuilderKt._nAddText` 3, `ParagraphBuilderKt._nPushStyle` 3, `ParagraphKt._nGetLineMetrics` 3, `ParagraphBuilderKt._nMake` 2, `GraphicsLayerOwnerLayer.invalidate` 2, `Managed.<init>` 2, `DispatchedContinuation.getContext` 2
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 46, `ParagraphBuilder.build` 10, `SnapshotStateObserver.observeReads` 8, `TimedEventQueue.dispatchEvent` 5, `SkiaParagraph.receiveLineMetrics` 3, `GraphicsLayerOwnerLayer.invalidate` 2, `SurfaceSkiaLayerComponent$hierarchyRoot$1.doLayout` 2, `SkiaBackedPaint.<init>` 2, `SnapshotStateObserver$ObservedScopeMap.recordRead` 2, `Geometry_desktopKt.toDpSize` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 50, `TextFieldWithLineCountKt.TextFieldWithLineCount` 21, `PaneBlockControlsKt.PaneBlockFrame` 3, `NoteeTabRowKt.NoteeTabRow_8V94_ZQ` 1

### window: wider: 16 long frames, 110 readings

- by kind: measuring 60, drawing 40, composing 6, other 4
- innermost function (the code that ran): `ParagraphKt._nLayout` 55, `Managed.<init>` 5, `AccessController.getStackAccessControlContext` 5, `ScatterMap.get` 3, `ParagraphBuilderKt._nAddText` 3, `PaintKt.Paint_nMake` 3, `ParagraphKt._nPaint` 3, `ParagraphKt._nGetLineMetrics` 3, `ParagraphBuilderKt._nBuild` 2, `ParagraphBuilderKt._nMake` 2
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 55, `ParagraphBuilder.build` 12, `SkiaBackedPaint.<init>` 8, `FlushCoroutineDispatcher.dispatch` 4, `SkiaParagraph.receiveLineMetrics` 3, `TimedEventQueue.dispatchEvent` 3, `SkiaParagraph.paint-LG529CI` 3, `SnapshotStateObserver.observeReads` 3, `SnapshotKt.readable` 2, `MeasureScope.layout` 2
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 61, `TextFieldWithLineCountKt.TextFieldWithLineCount` 21, `PaneBlockControlsKt.PaneBlockFrame` 6, `ToolbarKt.ResponsiveToolbar` 1, `ToolbarKt.ToolbarIcon-RfXq3Jk` 1

### lock: opening, 1st: 3 long frames, 27 readings

- by kind: measuring 13, drawing 6, composing 5, other 3
- innermost function (the code that ran): `ParagraphKt._nLayout` 6, `Object.hashCode` 3, `ParagraphKt._nGetLineMetrics` 2, `RenderNodeKt.RenderNode_nSetBounds` 1, `PaintKt.Paint_nMake` 1, `CoroutineContextKt.hasCopyableElements` 1, `GapPending.updateNodeCount` 1, `Intrinsics.areEqual` 1, `SlotWriter.insertSlots` 1, `AppLock.check` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 6, `ParagraphBuilder.build` 3, `SkiaParagraph.receiveLineMetrics` 2, `SnapshotStateObserver.observeReads` 2, `FlushCoroutineDispatcher.dispatch` 1, `GapPending.updateNodeCount` 1, `SlotWriter.insertSlots` 1, `AppLock.check` 1, `GraphicsLayer.setSize-ozmzZPI` 1, `SnapshotKt.mergedWriteObserver$lambda$0` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 5, `TextFieldWithLineCountKt.TextFieldWithLineCount` 3, `NavHostKt.AppNavigation` 2, `AppKt.App` 2, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 1, `ComposableSingletons.lambda__1540463369` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `AppLock.check` 1, `CompositionViewModel.invoke` 1, `CompositionViewModel.emit` 1

### lock: opening, 1st, first 0.5 s: 3 long frames, 27 readings

- by kind: measuring 13, drawing 6, composing 5, other 3
- innermost function (the code that ran): `ParagraphKt._nLayout` 6, `Object.hashCode` 3, `ParagraphKt._nGetLineMetrics` 2, `RenderNodeKt.RenderNode_nSetBounds` 1, `PaintKt.Paint_nMake` 1, `CoroutineContextKt.hasCopyableElements` 1, `GapPending.updateNodeCount` 1, `Intrinsics.areEqual` 1, `SlotWriter.insertSlots` 1, `AppLock.check` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 6, `ParagraphBuilder.build` 3, `SkiaParagraph.receiveLineMetrics` 2, `SnapshotStateObserver.observeReads` 2, `FlushCoroutineDispatcher.dispatch` 1, `GapPending.updateNodeCount` 1, `SlotWriter.insertSlots` 1, `AppLock.check` 1, `GraphicsLayer.setSize-ozmzZPI` 1, `SnapshotKt.mergedWriteObserver$lambda$0` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 5, `TextFieldWithLineCountKt.TextFieldWithLineCount` 3, `NavHostKt.AppNavigation` 2, `AppKt.App` 2, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 1, `ComposableSingletons.lambda__1540463369` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `AppLock.check` 1, `CompositionViewModel.invoke` 1, `CompositionViewModel.emit` 1

### lock: opening: 6 long frames, 46 readings

- by kind: measuring 20, composing 13, drawing 10, other 3
- innermost function (the code that ran): `ParagraphKt._nLayout` 17, `AccessController.getStackAccessControlContext` 3, `Unsafe.allocateInstance` 2, `ParagraphBuilderKt._nBuild` 1, `TestTagNode.<init>` 1, `StateFlowImpl.collect` 1, `ScopeMap.add-impl` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `EventDispatchThread.pumpOneEventForFilters` 1, `Managed.<init>` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 17, `ComputedStyle$Immutable.toSkTextStyle` 3, `FlushCoroutineDispatcher.dispatch` 3, `SkiaParagraph.receiveLineMetrics` 1, `SkiaParagraph.paint-LG529CI` 1, `TestTagNode.<init>` 1, `ScopeMap.add-impl` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `InnerNodeCoordinator.measure-BRTryo0` 1, `SkiaBackedCanvas.translate` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 8, `PaneBlockControlsKt.PaneBlockFrame` 6, `TextFieldWithLineCountKt.TextFieldWithLineCount` 4, `CompositionScreenKt.invoke` 3, `NavHostKt.AppNavigation` 2, `AppKt.App` 2, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 1, `NoteeItemMenuKt.NoteeItemMenu` 1, `CompositionScreenKt.NoteeCompositionItem` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1

### lock: opening, first 0.5 s: 6 long frames, 46 readings

- by kind: measuring 20, composing 13, drawing 10, other 3
- innermost function (the code that ran): `ParagraphKt._nLayout` 17, `AccessController.getStackAccessControlContext` 3, `Unsafe.allocateInstance` 2, `ParagraphBuilderKt._nBuild` 1, `TestTagNode.<init>` 1, `StateFlowImpl.collect` 1, `ScopeMap.add-impl` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `EventDispatchThread.pumpOneEventForFilters` 1, `Managed.<init>` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 17, `ComputedStyle$Immutable.toSkTextStyle` 3, `FlushCoroutineDispatcher.dispatch` 3, `SkiaParagraph.receiveLineMetrics` 1, `SkiaParagraph.paint-LG529CI` 1, `TestTagNode.<init>` 1, `ScopeMap.add-impl` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `InnerNodeCoordinator.measure-BRTryo0` 1, `SkiaBackedCanvas.translate` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 8, `PaneBlockControlsKt.PaneBlockFrame` 6, `TextFieldWithLineCountKt.TextFieldWithLineCount` 4, `CompositionScreenKt.invoke` 3, `NavHostKt.AppNavigation` 2, `AppKt.App` 2, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 1, `NoteeItemMenuKt.NoteeItemMenu` 1, `CompositionScreenKt.NoteeCompositionItem` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1

## Run 1: where the main thread spent each animation's first half second, every frame

The same readings over the whole first half second of the steps that animate, long frames or not: what each frame of the motion costs.

### explorer: opening, 1st, first 0.5 s: 178 readings

- by kind: measuring 76, composing 52, drawing 31, other 16, input 3
- innermost function: `ParagraphKt._nLayout` 6, `CanvasKt._nTranslate` 6, `Unsafe.allocateInstance` 5, `Intrinsics.areEqual` 4, `ClassLoader.defineClass1` 4, `SnapshotKt.readable` 3, `ParagraphBuilderKt._nAddText` 3, `ManagedStringKt._nAppend` 3, `AccessController.getStackAccessControlContext` 3, `Managed.<init>` 3
- innermost function of the app or of Compose: `ParagraphBuilder.build` 9, `TimedEventQueue.dispatchEvent` 7, `ParagraphLayouter.layoutParagraph` 6, `SkiaBackedCanvas.translate` 6, `FlushCoroutineDispatcher.dispatch` 4, `SnapshotKt.readable` 3, `NoteeMainScreenKt.ExplorerContent` 3, `GraphicsLayer.recordWithTracking` 3, `SkiaBackedPaint.<init>` 3, `NoteeMainScreenKt.BonsaiContent` 3
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 47, `DesktopActionBarKt.DesktopActionBar` 20, `NoteeMainScreenKt.ExplorerContent` 13, `NoteeMainScreenKt.NoteeMainScreen` 12, `NoteeMainScreenKt.BonsaiContent` 5, `TextFieldWithLineCountKt.TextFieldWithLineCount` 4, `BonsaiKt.invoke` 3, `UiNodeKt.Node` 3, `TypeKt.NoteeStyle` 3, `PaneBlockControlsKt.PaneBlockFrame` 3
- first function outside the text, drawing and runtime libraries: `ParagraphLayoutCache.layoutText-K40F9xA` 10, `TimedEventQueue.dispatchEvent` 7, `TextDelegate.layoutText-K40F9xA` 6, `NodeCoordinator.draw` 6, `MultiParagraphLayoutCache.layoutText-K40F9xA` 5, `FlushCoroutineDispatcher.invokeSuspend` 5, `TextFieldDelegate.draw-Q1vqE60` 5, `FrameRecomposer.performFrame` 4, `LayoutNodeSubcompositionsState.subcompose` 4, `RootNodeOwner.getShowLayoutBounds` 3

### explorer: closing, 1st, first 0.5 s: 120 readings

- by kind: measuring 62, drawing 25, composing 24, other 8, input 1
- innermost function: `ParagraphKt._nLayout` 10, `SnapshotKt.readable` 5, `ParagraphKt._nGetLineMetrics` 5, `AccessController.getStackAccessControlContext` 5, `Unsafe.allocateInstance` 4, `PaintKt.Paint_nMake` 4, `Managed.<init>` 3, `ParagraphBuilderKt._nMake` 3, `SnapshotStateObserver.observeReads` 3, `ParagraphKt._nPaint` 3
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 10, `ParagraphBuilder.build` 8, `SkiaBackedPaint.<init>` 7, `SkiaParagraph.receiveLineMetrics` 6, `SnapshotKt.readable` 5, `TimedEventQueue.dispatchEvent` 4, `SkiaParagraph.paint-LG529CI` 3, `SnapshotStateObserver.observeReads` 3, `DesktopActionBarKt.DesktopActionBar` 2, `SnapshotKt.currentSnapshot` 2
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 46, `PaneBlockControlsKt.PaneBlockFrame` 15, `TextFieldWithLineCountKt.TextFieldWithLineCount` 6, `DesktopActionBarKt.DesktopActionBar` 4, `NoSuggestions_desktopKt.NoSuggestions` 3, `PaneRows.paragraphRows` 2, `NoteeTabRowKt.invokeSuspend` 2, `PaneRows.update` 2, `ScrollSyncKt.step` 1, `ScrollbarStyle.<init>` 1
- first function outside the text, drawing and runtime libraries: `ParagraphLayoutCache.layoutText-K40F9xA` 13, `TextDelegate.layoutText-K40F9xA` 9, `TextFieldDelegate.draw-Q1vqE60` 7, `TimedEventQueue.dispatchEvent` 4, `SwingUtilities.invokeLater` 4, `TextDelegate.layout-NN6Ew-U` 3, `DesktopActionBarKt.DesktopActionBar` 3, `TextAnnotatedStringNode.draw` 3, `AnimateAsStateKt.animateValueAsState` 2, `GraphicsLayerOwnerLayer.updateDisplayList` 2

### explorer: opening, first 0.5 s: 1904 readings

- by kind: measuring 751, composing 524, drawing 448, other 164, input 17
- innermost function: `ParagraphKt._nLayout` 175, `Intrinsics.areEqual` 98, `ParagraphKt._nGetLineMetrics` 71, `AccessController.getStackAccessControlContext` 69, `ParagraphBuilderKt._nAddText` 59, `PictureRecorderKt._nFinishRecordingAsPicture` 47, `SnapshotKt.readable` 40, `ManagedStringKt._nAppend` 39, `ParagraphKt._nPaint` 37, `Managed.<init>` 33
- innermost function of the app or of Compose: `ParagraphBuilder.build` 195, `ParagraphLayouter.layoutParagraph` 179, `TimedEventQueue.dispatchEvent` 87, `SkiaParagraph.receiveLineMetrics` 74, `FlushCoroutineDispatcher.dispatch` 56, `SnapshotStateObserver.observeReads` 46, `SnapshotKt.readable` 40, `SkiaParagraph.paint-LG529CI` 37, `MeasurePassDelegate.remeasure-BRTryo0` 30, `GraphicsLayer.recordWithTracking` 28
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 537, `TextFieldWithLineCountKt.TextFieldWithLineCount` 147, `DesktopActionBarKt.DesktopActionBar` 92, `PaneBlockControlsKt.PaneBlockFrame` 77, `NoSuggestions_desktopKt.NoSuggestions` 63, `ToolbarKt.ResponsiveToolbar` 48, `NoteeMainScreenKt.NoteeMainScreen` 46, `NoteeMainScreenKt.ExplorerContent` 30, `NoteeTabRowKt.NoteeTabRow_8V94_ZQ` 29, `ToolbarKt.ToolbarIcon-RfXq3Jk` 24
- first function outside the text, drawing and runtime libraries: `ParagraphLayoutCache.layoutText-K40F9xA` 170, `TextFieldDelegate.draw-Q1vqE60` 138, `TimedEventQueue.dispatchEvent` 93, `TextDelegate.layoutText-K40F9xA` 91, `SwingUtilities.invokeLater` 70, `TextStringSimpleNode.draw` 63, `MeasurePassDelegate.remeasure-BRTryo0` 55, `TextFieldWithLineCountKt.TextFieldWithLineCount` 41, `TextStringSimpleNode.measure-3p2s80s` 34, `MultiParagraphLayoutCache.layoutText-K40F9xA` 34

### explorer: closing, first 0.5 s: 1714 readings

- by kind: measuring 742, composing 418, drawing 378, other 155, input 21
- innermost function: `ParagraphKt._nLayout` 205, `ParagraphKt._nGetLineMetrics` 96, `Intrinsics.areEqual` 64, `AccessController.getStackAccessControlContext` 60, `ParagraphBuilderKt._nAddText` 51, `SnapshotKt.readable` 43, `ManagedStringKt._nAppend` 40, `SnapshotStateObserver.observeReads` 37, `Managed.<init>` 36, `ParagraphKt._nPaint` 34
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 210, `ParagraphBuilder.build` 166, `SkiaParagraph.receiveLineMetrics` 103, `TimedEventQueue.dispatchEvent` 87, `SnapshotKt.readable` 43, `SnapshotStateObserver.observeReads` 43, `FlushCoroutineDispatcher.dispatch` 38, `SkiaParagraph.paint-LG529CI` 34, `SkiaBackedPaint.<init>` 33, `SnapshotStateObserver$ObservedScopeMap.recordRead` 31
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 662, `TextFieldWithLineCountKt.TextFieldWithLineCount` 153, `PaneBlockControlsKt.PaneBlockFrame` 76, `NoSuggestions_desktopKt.NoSuggestions` 59, `DesktopActionBarKt.DesktopActionBar` 38, `TextFieldWithLineCountKt.invokeSuspend` 27, `NoteeTabRowKt.invokeSuspend` 17, `NoteeTabRowKt.NoteeTabRow_8V94_ZQ` 17, `AnimatedIconKt.AnimatedIcon-oC9nPe0` 14, `PaneRows.update` 8
- first function outside the text, drawing and runtime libraries: `ParagraphLayoutCache.layoutText-K40F9xA` 160, `TextFieldDelegate.draw-Q1vqE60` 131, `TextDelegate.layoutText-K40F9xA` 101, `TimedEventQueue.dispatchEvent` 86, `TextStringSimpleNode.draw` 64, `SwingUtilities.invokeLater` 58, `TextStringSimpleNode.measure-3p2s80s` 51, `MeasurePassDelegate.remeasure-BRTryo0` 50, `TextFieldWithLineCountKt.TextFieldWithLineCount` 46, `FrameRecomposer.performFrame` 45

### Réglages: opening, 1st, first 0.5 s: 35 readings

- by kind: composing 25, other 4, measuring 4, input 2
- innermost function: `ClassLoader.defineClass1` 5, `Managed._nInvokeFinalizer` 2, `ClassLoader.defineClass0` 2, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$26` 1, `ScopeMap.add-impl` 1, `ScatterMap.get` 1, `CompositionImpl.addPendingInvalidationsLocked` 1, `NestedScrollDispatcher.<init>` 1, `PictureRecorderKt._nFinishRecordingAsPicture` 1, `ConcurrentHashMap.addCount` 1
- innermost function of the app or of Compose: `SettingsScreenKt.SettingsScreen-cTzpE40` 4, `TimedEventQueue.dispatchEvent` 3, `CompositionImpl.addPendingInvalidationsLocked` 2, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$26` 1, `ScopeMap.add-impl` 1, `NestedScrollDispatcher.<init>` 1, `TextKt.Text-Nvy7gAk` 1, `CompositionLocalConsumerModifierNodeKt.currentValueOf` 1, `IntStack.push` 1, `SliderKt$SliderImpl$2$1.measure-3p2s80s` 1
- functions of the app on the stack: `ComposableSingletons.lambda_1401484063` 17, `ActionBarKt.ActionBar` 17, `TwoPaneLayout_desktopKt.TwoPaneLayout` 17, `DesktopActionBarKt.DesktopActionBar` 17, `NoteeMainScreenKt.NoteeMainScreen` 17, `SettingsScreenKt.SettingsScreen-cTzpE40` 16, `SettingsScreenKt.SettingsScreen_cTzpE40` 11, `SettingsComponentsKt.SettingsCard` 10, `SettingsComponentsKt.SettingsRowContent-T042LqI` 6, `SettingsComponentsKt.SettingsRow-hYmLsZ8` 6
- first function outside the text, drawing and runtime libraries: `SettingsScreenKt.SettingsScreen_cTzpE40` 5, `SettingsScreenKt.SettingsScreen-cTzpE40` 4, `FrameRecomposer.performFrame` 4, `TimedEventQueue.dispatchEvent` 3, `FlushCoroutineDispatcher.invokeSuspend` 2, `SettingsComponentsKt.SettingsRowContent-T042LqI` 1, `RowKt.rowMeasurePolicy` 1, `NestedScrollDispatcher.<init>` 1, `NodeCoordinator.hitTest-qzLsGqo` 1, `LookaheadCapablePlaceable.invalidateAlignmentLinesFromPositionChange` 1

### Réglages: closing, 1st, first 0.5 s: 12 readings

- by kind: composing 8, input 2, other 1, drawing 1
- innermost function: `Intrinsics.areEqual` 2, `LWCToolkit.isCapsLockOn` 1, `Updater.set-impl` 1, `PathKt._nMakeCombining` 1, `CompositionImpl.applyChangesInLocked` 1, `DrawModifierNodeKt.invalidateDraw` 1, `BranchNode.isSelected` 1, `SlotWriter.insertGroups` 1, `SnapshotKt.current` 1, `AccessController.getStackAccessControlContext` 1
- innermost function of the app or of Compose: `Updater.set-impl` 1, `SkiaBackedPath.op-N5in7k0` 1, `SkiaBackedCanvas.drawPath` 1, `CompositionImpl.applyChangesInLocked` 1, `TextFieldValue.equals` 1, `DrawModifierNodeKt.invalidateDraw` 1, `ComposeSceneMediator_desktopKt.getLockingKeyStateSafe` 1, `BranchNode.isSelected` 1, `Recomposer.deriveStateLocked` 1, `SlotWriter.insertGroups` 1
- functions of the app on the stack: `ComposableSingletons.lambda_1401484063` 3, `ActionBarKt.ActionBar` 3, `TwoPaneLayout_desktopKt.TwoPaneLayout` 3, `NoteeMainScreenKt.NoteeMainScreen` 3, `DesktopActionBarKt.DesktopActionBar` 3, `NoteeMainScreenKt.hiddenWhile` 2, `AnimatedIconKt.AnimatedIcon-oC9nPe0` 1, `NoteeIconButtonKt.NoteeIconButtonBox_yBXNGS4` 1, `BranchNode.isSelected` 1, `UiNodeKt.Node` 1
- first function outside the text, drawing and runtime libraries: `TextFieldSelectionManager.setValue` 1, `SwingUtilities.invokeLater` 1, `ShapeContainingUtilKt.isInPath` 1, `AnimateAsStateKt.animateValueAsState` 1, `DrawModifierNodeKt.invalidateDraw` 1, `ComposeSceneMediator_desktopKt.getLockingKeyStateSafe` 1, `BranchNode.isSelected` 1, `UiNodeKt.Node` 1, `LottiePainter_coreKt.rememberLottiePainter` 1, `FrameRecomposer.performFrame` 1

### Réglages: opening, first 0.5 s: 89 readings

- by kind: composing 45, other 20, measuring 10, input 9, drawing 5
- innermost function: `PictureRecorderKt._nFinishRecordingAsPicture` 11, `AccessController.getStackAccessControlContext` 5, `ParagraphKt._nLayout` 4, `Managed.<init>` 3, `LWCToolkit.isCapsLockOn` 3, `Unsafe.unpark` 3, `NodeCoordinator.fromParentPosition-8S9VItk` 3, `CompositionImpl.addPendingInvalidationsLocked` 2, `LayoutModifierNodeCoordinator.getTail` 2, `Arrays.fill` 2
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 15, `TypeKt.NoteeFontFamily` 5, `ComposeSceneMediator_desktopKt.getLockingKeyStateSafe` 4, `ParagraphLayouter.layoutParagraph` 4, `CompositionImpl.addPendingInvalidationsLocked` 3, `FlushCoroutineDispatcher$dispatch$2.invokeSuspend$lambda$0` 3, `FlushCoroutineDispatcher.dispatch` 3, `NodeCoordinator.fromParentPosition-8S9VItk` 3, `SkiaBackedPath.<init>` 2, `LayoutModifierNodeCoordinator.getTail` 2
- functions of the app on the stack: `ComposableSingletons.lambda_1401484063` 20, `ActionBarKt.ActionBar` 20, `TwoPaneLayout_desktopKt.TwoPaneLayout` 20, `NoteeMainScreenKt.NoteeMainScreen` 20, `DesktopActionBarKt.DesktopActionBar` 20, `SettingsScreenKt.SettingsScreen-cTzpE40` 16, `SettingsComponentsKt.SettingsCard` 14, `SettingsScreenKt.SettingsScreen_cTzpE40` 13, `SettingsComponentsKt.SettingsRowContent-T042LqI` 9, `SettingsComponentsKt.SettingsRow-hYmLsZ8` 9
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 15, `FrameRecomposer.performFrame` 9, `ParagraphLayoutCache.setLayoutDirection` 5, `ShapeContainingUtilKt.isInPath` 4, `ComposeSceneMediator_desktopKt.getLockingKeyStateSafe` 4, `FontResources_skikoKt.getCacheKey` 3, `TextStringSimpleNode.draw` 3, `NodeCoordinator.fromParentPosition-8S9VItk` 3, `SwingUtilities.invokeLater` 3, `FontResources_skikoKt.Font_r4zq5rk` 2

### Réglages: closing, first 0.5 s: 49 readings

- by kind: composing 26, other 10, input 5, measuring 4, drawing 4
- innermost function: `LWCToolkit.isCapsLockOn` 3, `DrawScope.drawPath-GBMwjPU$default` 1, `LinkedHashMap$LinkedValues.<init>` 1, `ExplorerTreeKt.ExplorerTree$lambda$2` 1, `ToolbarKt.ResponsiveToolbar$lambda$7` 1, `Recomposer.readObserverOf$lambda$0` 1, `NoteeIconButtonKt.NoteeIconButtonBox_yBXNGS4$lambda$1` 1, `BufferedChannel.receiveCatching-JP2dKIU$suspendImpl` 1, `LookaheadCapablePlaceable$layout$1.placeChildren` 1, `PictureRecorderKt._nFinishRecordingAsPicture` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 4, `ComposeSceneMediator_desktopKt.getLockingKeyStateSafe` 3, `SlotWriter.insertGroups` 2, `SkiaBackedImageBitmap.<init>` 1, `DrawScope.drawPath-GBMwjPU$default` 1, `SkiaBackedPath.synchronizeSkiaPathIfNeeded$ui_graphics` 1, `ExplorerTreeKt.ExplorerTree$lambda$2` 1, `ToolbarKt.ResponsiveToolbar$lambda$7` 1, `Recomposer.readObserverOf$lambda$0` 1, `NoteeIconButtonKt.NoteeIconButtonBox_yBXNGS4$lambda$1` 1
- functions of the app on the stack: `TwoPaneLayout_desktopKt.TwoPaneLayout` 10, `NoteeMainScreenKt.NoteeMainScreen` 10, `ComposableSingletons.lambda_1401484063` 9, `ActionBarKt.ActionBar` 9, `DesktopActionBarKt.DesktopActionBar` 9, `NoteeMainScreenKt.hiddenWhile` 9, `NoteeMainScreenKt.ExplorerContent` 7, `ExplorerTreeKt.ExplorerTree` 4, `TreeKt.Tree` 4, `ToolbarKt.ResponsiveToolbar` 3
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 4, `FrameRecomposer.performFrame` 3, `PainterNode.draw` 3, `ComposeSceneMediator_desktopKt.getLockingKeyStateSafe` 3, `ShapeContainingUtilKt.isInPath` 2, `DesktopActionBarKt.DesktopActionBar` 2, `ExplorerTreeKt.ExplorerTree` 1, `NoteeIconButtonKt.NoteeIconButtonBox_yBXNGS4` 1, `WindowInfoImpl.getContainerSize-YbymL2g` 1, `GraphicsLayerOwnerLayer.invalidate` 1

### explorer, long note: opening, first 0.5 s: 1740 readings

- by kind: measuring 983, drawing 511, composing 184, other 58, input 4
- innermost function: `ParagraphKt._nLayout` 808, `ParagraphKt._nGetLineMetrics` 88, `Managed.<init>` 44, `ManagedStringKt._nAppend` 43, `ParagraphBuilderKt._nAddText` 41, `Intrinsics.areEqual` 32, `ParagraphKt._nPaint` 32, `AccessController.getStackAccessControlContext` 30, `CanvasKt._nTranslate` 30, `ParagraphBuilderKt._nPushStyle` 24
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 812, `ParagraphBuilder.build` 155, `SkiaParagraph.receiveLineMetrics` 97, `SkiaBackedPaint.<init>` 43, `TimedEventQueue.dispatchEvent` 40, `SkiaParagraph.paint-LG529CI` 32, `SkiaBackedCanvas.translate` 30, `FlushCoroutineDispatcher.dispatch` 27, `SnapshotStateObserver.observeReads` 23, `ThreadMap.find` 15
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 909, `TextFieldWithLineCountKt.TextFieldWithLineCount` 90, `PaneBlockControlsKt.PaneBlockFrame` 74, `DesktopActionBarKt.DesktopActionBar` 34, `ToolbarKt.ResponsiveToolbar` 21, `NoteeMainScreenKt.NoteeMainScreen` 17, `ScrollbarKt.Scrollbar` 11, `ToolbarKt.ToolbarIcon-RfXq3Jk` 11, `NoteeTooltipKt.NoteeTooltip` 10, `ToolbarKt.BoxedIcon-egy_3UM` 9
- first function outside the text, drawing and runtime libraries: `TextDelegate.layoutText-K40F9xA` 365, `ParagraphLayoutCache.layoutText-K40F9xA` 291, `TextStringSimpleNode.draw` 184, `TextFieldDelegate.draw-Q1vqE60` 142, `MultiParagraphLayoutCache.layoutText-K40F9xA` 76, `TextAnnotatedStringNode.draw` 64, `TextFieldWithLineCountKt.TextFieldWithLineCount` 51, `TextStringSimpleNode.measure-3p2s80s` 43, `TimedEventQueue.dispatchEvent` 42, `SwingUtilities.invokeLater` 31

### explorer, long note: closing, first 0.5 s: 1729 readings

- by kind: measuring 1023, drawing 519, composing 132, other 50, input 5
- innermost function: `ParagraphKt._nLayout` 869, `ParagraphKt._nGetLineMetrics` 81, `ParagraphBuilderKt._nAddText` 64, `ManagedStringKt._nAppend` 45, `Managed.<init>` 41, `Intrinsics.areEqual` 36, `ParagraphKt._nPaint` 27, `ParagraphBuilderKt._nPushStyle` 27, `CanvasKt._nTranslate` 21, `AccessController.getStackAccessControlContext` 20
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 871, `ParagraphBuilder.build` 195, `SkiaParagraph.receiveLineMetrics` 86, `TimedEventQueue.dispatchEvent` 33, `SkiaBackedPaint.<init>` 27, `SkiaParagraph.paint-LG529CI` 27, `SkiaBackedCanvas.translate` 21, `SnapshotStateObserver.observeReads` 21, `LoadedFont.hashCode` 17, `SnapshotKt.readable` 16
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 987, `PaneBlockControlsKt.PaneBlockFrame` 97, `TextFieldWithLineCountKt.TextFieldWithLineCount` 91, `NoSuggestions_desktopKt.NoSuggestions` 16, `DesktopActionBarKt.DesktopActionBar` 7, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 7, `NoteeTabRowKt.NoteeTabRow_8V94_ZQ` 5, `NoteeTabRowKt.invokeSuspend` 3, `NoteeTitleKt.NoteeTitle` 3, `PaneRows.paragraphRows` 2
- first function outside the text, drawing and runtime libraries: `TextDelegate.layoutText-K40F9xA` 388, `ParagraphLayoutCache.layoutText-K40F9xA` 318, `TextStringSimpleNode.draw` 208, `TextFieldDelegate.draw-Q1vqE60` 131, `MultiParagraphLayoutCache.layoutText-K40F9xA` 82, `TextAnnotatedStringNode.draw` 81, `TextStringSimpleNode.measure-3p2s80s` 39, `TextFieldWithLineCountKt.TextFieldWithLineCount` 34, `TimedEventQueue.dispatchEvent` 34, `TextDelegate.layout-NN6Ew-U` 27

### block menu: opening, 1st, first 0.5 s: 17 readings

- by kind: composing 11, other 3, measuring 2, drawing 1
- innermost function: `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 3, `ClassLoader.defineClass1` 2, `Unsafe.unpark` 1, `LayoutNodeLayoutDelegate.setCoordinatesAccessedDuringModifierPlacement` 1, `CanvasKt._nClear` 1, `Unsafe.allocateInstance` 1, `LWComponentPeer.requestFocus` 1, `TypeConvertingMethodAdapter.convertType` 1, `CanvasLayersComposeSceneImpl$AttachedComposeSceneLayer$owner$1.getWindowInsets` 1, `URLClassPath.getResource` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 4, `FontCache.<init>` 3, `Transition.animateTo$animation_core` 1, `SkikoMenu_skikoKt.DropdownMenu-IlH_yew` 1, `NodeCoordinator.getDrawBlock` 1, `LayoutNodeLayoutDelegate.setCoordinatesAccessedDuringModifierPlacement` 1, `NodeChainKt.fillVector` 1, `Popup_skikoKt.Popup` 1, `NoteeMenuKt.NoteeMenuItem-oSxDymM` 1, `PaneBlockControlsKt.PaneBlockHandles` 1
- functions of the app on the stack: `NoteeMenuKt.NoteeMenuPopup` 8, `PaneBlockControlsKt.PaneBlockFrame` 8, `NoteeMenuKt.NoteeMenu-ALd7niA` 7, `CompositionScreenKt.invoke` 7, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 7, `NoteeItemMenuKt.PaneMenuBox` 7, `NoteeMenuKt.insetVertically` 1, `NoteeMenuKt.NoteeMenuItem-oSxDymM` 1, `NoteeMenuKt.pointAt_Uv8p0NA` 1, `PaneBlockControlsKt.PaneBlockHandles` 1
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 4, `RootNodeOwner.<init>` 3, `SkikoMenu_skikoKt.DropdownMenu-IlH_yew` 1, `NodeCoordinator.getDrawBlock` 1, `LayoutNodeLayoutDelegate.setCoordinatesAccessedDuringModifierPlacement` 1, `NodeChainKt.fillVector` 1, `Popup_skikoKt.Popup` 1, `NoteeMenuKt.NoteeMenuItem-oSxDymM` 1, `ResourceState_blockingKt.rememberResourceState` 1, `CanvasLayersComposeSceneImpl.getWindowInsets` 1

### block menu: closing, 1st, first 0.5 s: 11 readings

- by kind: other 9, composing 2
- innermost function: `PictureRecorderKt._nFinishRecordingAsPicture` 7, `Float.floatToRawIntBits` 1, `SkiaLayer.update$skiko` 1, `Key_desktopKt.Key` 1, `BroadcastFrameClock.getHasAwaiters` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 8, `SpringSimulation.updateValues-IJZedt4$animation_core` 1, `Key_desktopKt.Key` 1, `BroadcastFrameClock.getHasAwaiters` 1
- functions of the app on the stack: 
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 8, `Key_desktopKt.Key` 1, `SpringSimulation.updateValues-IJZedt4` 1, `FrameRecomposer.performFrame` 1

### block menu: opening, first 0.5 s: 46 readings

- by kind: composing 35, other 7, drawing 3, input 1
- innermost function: `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 17, `PictureRecorderKt._nFinishRecordingAsPicture` 5, `AccessController.getStackAccessControlContext` 4, `MutableSnapshot.apply` 2, `FloatSpringSpec.getVelocityFromNanos` 1, `LWCToolkit.isCapsLockOn` 1, `ArrayList.clear` 1, `Canvas.<init>` 1, `Unsafe.unpark` 1, `Intrinsics.areEqual` 1
- innermost function of the app or of Compose: `FontCache.<init>` 17, `TimedEventQueue.dispatchEvent` 7, `MutableSnapshot.apply` 2, `GlobalSnapshotManager$Registration._init_$lambda$0` 2, `Recomposer.deriveStateLocked` 2, `FloatSpringSpec.getVelocityFromNanos` 1, `FlushCoroutineDispatcher.dispatch` 1, `Recomposer$runRecomposeAndApplyChanges$2.invokeSuspend$lambda$2` 1, `BroadcastFrameClock$FrameAwaiter.resume` 1, `NoteeItemMenuKt.PaneMenuBox$lambda$9` 1
- functions of the app on the stack: `NoteeItemMenuKt.PaneMenuBox` 20, `NoteeMenuKt.NoteeMenu-ALd7niA` 18, `NoteeMenuKt.NoteeMenuPopup` 18, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 18, `CompositionViewModel.isOneBlock` 1, `CompositionViewModel.access` 1, `CompositionViewModel.invoke` 1, `PaneBlockControlsKt.PaneBlockFrame` 1, `PaneBlocks.spanOf` 1
- first function outside the text, drawing and runtime libraries: `RootNodeOwner.<init>` 17, `TimedEventQueue.dispatchEvent` 7, `FrameRecomposer.performFrame` 5, `SwingUtilities.invokeLater` 4, `NoteeItemMenuKt.PaneMenuBox` 2, `GraphicsLayerOwnerLayer.updateDisplayList` 2, `FloatSpringSpec.getVelocityFromNanos` 1, `NodeCoordinator.updateLayerParameters` 1, `LocalNavigationEventDispatcherOwner.getCurrent` 1, `GlobalSnapshotManager._init_` 1

### block menu: closing, first 0.5 s: 28 readings

- by kind: other 14, composing 13, measuring 1
- innermost function: `Managed._nInvokeFinalizer` 5, `AccessController.getStackAccessControlContext` 3, `CanvasKt._nClear` 2, `Intrinsics.areEqual` 2, `PictureRecorderKt._nFinishRecordingAsPicture` 2, `CompositionLocalMapKt.read` 1, `MutableSnapshot.getReadObserver` 1, `GlobalSnapshot._init_$lambda$0` 1, `EventDispatchThread.pumpOneEventForFilters` 1, `GapComposer.compositeKeyOf` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 13, `GlobalSnapshotManager$Registration._init_$lambda$0` 2, `CompositionLocalMapKt.read` 1, `MutableSnapshot.getReadObserver` 1, `GlobalSnapshot._init_$lambda$0` 1, `PlatformWindowContext.convertLocalToWindowPosition-R5De75A` 1, `GapComposer.compositeKeyOf` 1, `SnapshotStateObserver.drainChanges` 1, `ComposerKt.removeCurrentGroup` 1, `Updater.set-impl` 1
- functions of the app on the stack: `NoteeItemMenuKt.NoteeItemMenu` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `PaneBlockControlsKt.PaneBlockFrame` 1, `NoteeItemMenuKt.PaneMenuBox` 1
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 13, `FrameRecomposer.performFrame` 4, `SwingUtilities.invokeLater` 2, `Transition.getStartTimeNanos` 1, `NoteeItemMenuKt.NoteeItemMenu` 1, `NodeCoordinator.updateLayerParameters` 1, `ResourceReader_skikoKt.getCurrentOrPreview` 1, `SwingUtilities.getWindowAncestor` 1, `Transition.set_playTimeNanos` 1, `NodeKindKt.autoInvalidateNodeSelf` 1

### sub-menu: opening, 1st, first 0.5 s: 6 readings

- by kind: composing 5, other 1
- innermost function: `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 4, `Managed._nInvokeFinalizer` 1, `Transition.setUpdateChildrenNeeded` 1
- innermost function of the app or of Compose: `FontCache.<init>` 4, `TimedEventQueue.dispatchEvent` 1, `Transition.setUpdateChildrenNeeded` 1
- functions of the app on the stack: `NoteeMenuKt.NoteeMenuPopup` 4, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 4
- first function outside the text, drawing and runtime libraries: `RootNodeOwner.<init>` 4, `TimedEventQueue.dispatchEvent` 1, `Transition.setUpdateChildrenNeeded` 1

### sub-menu: opening, first 0.5 s: 26 readings

- by kind: composing 15, measuring 6, other 5
- innermost function: `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 10, `PictureRecorderKt._nFinishRecordingAsPicture` 3, `AccessController.getStackAccessControlContext` 3, `MutableSnapshot.getReadObserver` 2, `SwingUtilities.getWindowAncestor` 2, `JobCancellationException.fillInStackTrace` 1, `ArrayList.clear` 1, `Recomposer.readObserverOf$lambda$0` 1, `Unsafe.allocateInstance` 1, `NodeCoordinator.placeSelf-MLgxB_4` 1
- innermost function of the app or of Compose: `FontCache.<init>` 10, `TimedEventQueue.dispatchEvent` 4, `MutableSnapshot.getReadObserver` 2, `PlatformWindowContext.convertLocalToScreenPosition-R5De75A` 1, `FlushCoroutineDispatcher.dispatch` 1, `Recomposer.readObserverOf$lambda$0` 1, `NodeCoordinator.updateLayerParameters` 1, `PlatformWindowContext.convertLocalToWindowPosition-R5De75A` 1, `NodeCoordinator.placeSelf-MLgxB_4` 1, `Actuals_skikoKt.removePost` 1
- functions of the app on the stack: `NoteeMenuKt.NoteeMenuPopup` 10, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 10
- first function outside the text, drawing and runtime libraries: `RootNodeOwner.<init>` 10, `TimedEventQueue.dispatchEvent` 4, `SwingUtilities.invokeLater` 2, `SwingUtilities.getWindowAncestor` 2, `WindowInfoImpl.getContainerSize-YbymL2g` 1, `NodeCoordinator.updateLayerParameters` 1, `Actuals_skikoKt.removePost` 1, `CopiedList.clear` 1, `NodeCoordinator.placeSelf-MLgxB_4` 1, `SkikoMenu_skikoKt.DropdownMenu_IlH_yew` 1

### notes: switching, 1st, first 0.5 s: 20 readings

- by kind: composing 9, measuring 6, other 5
- innermost function: `AccessController.getStackAccessControlContext` 3, `ParagraphKt._nLayout` 2, `PictureRecorderKt._nFinishRecordingAsPicture` 2, `MeasureAndLayoutDelegate.forceMeasureTheSubtreeInternal` 2, `MutableSnapshot.getReadObserver` 1, `AccessController.getInheritedAccessControlContext` 1, `Unsafe.unpark` 1, `Intrinsics.areEqual` 1, `SunToolkit.flushPendingEvents` 1, `Unsafe.allocateInstance` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 5, `FlushCoroutineDispatcher.dispatch` 2, `ParagraphLayouter.layoutParagraph` 2, `MeasureAndLayoutDelegate.forceMeasureTheSubtreeInternal` 2, `CompositionImpl.drainPendingModificationsLocked` 1, `MutableSnapshot.getReadObserver` 1, `SnapshotStateObserver$ObservedScopeMap.recordRead` 1, `SlotWriter.removeAnchors` 1, `Recomposer$recompositionRunner$2.invokeSuspend$lambda$0` 1, `NoteeTabItemKt.NoteeTabItem-uDo3WH8` 1
- functions of the app on the stack: `CompositionScreenKt.emit` 1, `NoteeTabRowKt.NoteeTabRow_8V94_ZQ` 1, `NoteTabMenuKt.TabWithMenu` 1, `NoteeTabItemKt.NoteeTabItem-uDo3WH8` 1, `PaneBlockControlsKt.PaneBlockFrame` 1, `NoteeTabContentKt.NoteeTabContent` 1
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 5, `SwingUtilities.invokeLater` 3, `MeasureAndLayoutDelegate.forceMeasureTheSubtreeInternal` 2, `FrameRecomposer.performFrame` 2, `AnimationState.getValue` 1, `MultiParagraphLayoutCache.setLayoutDirection` 1, `NoteeTabItemKt.NoteeTabItem-uDo3WH8` 1, `AnimationScope.getValue` 1, `NodeKindKt.autoInvalidateNodeSelf` 1, `ParagraphLayoutCache.setLayoutDirection` 1

### notes: switching, first 0.5 s: 181 readings

- by kind: composing 95, other 39, measuring 32, drawing 15
- innermost function: `AccessController.getStackAccessControlContext` 23, `ParagraphKt._nLayout` 14, `PictureRecorderKt._nFinishRecordingAsPicture` 10, `LayoutModifierNodeCoordinator.getTail` 5, `Intrinsics.areEqual` 5, `GapPending.updateNodeCount` 4, `ParagraphKt._nGetLineMetrics` 3, `Managed._nInvokeFinalizer` 3, `ParagraphBuilderKt._nAddText` 3, `ParagraphKt._nPaint` 3
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 24, `ParagraphLayouter.layoutParagraph` 15, `FlushCoroutineDispatcher.dispatch` 12, `LayoutModifierNodeCoordinator.getTail` 5, `Recomposer.deriveStateLocked` 5, `GlobalSnapshotManager$Registration._init_$lambda$0` 5, `GapPending.updateNodeCount` 4, `ParagraphBuilder.build` 4, `Operation.executeWithComposeStackTrace` 3, `SkiaParagraph.receiveLineMetrics` 3
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 32, `PaneBlockControlsKt.PaneBlockFrame` 28, `CompositionScreenKt.invoke` 22, `CompositionScreenKt.NoteeCompositionItem` 21, `NoteeItemMenuKt.NoteeItemMenu` 20, `NoteeItemMenuKt.PaneMenuBox` 20, `CompositionScreenKt.NoteeCompositionItemContent` 19, `TextFieldWithLineCountKt.TextFieldWithLineCount` 15, `NoteeTableKt.NoteeTable` 12, `TwoPaneLayout_desktopKt.TwoPaneLayout` 12
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 25, `SwingUtilities.invokeLater` 19, `FrameRecomposer.performFrame` 13, `TextFieldDelegate.draw-Q1vqE60` 7, `LayoutModifierNodeCoordinator.getTail` 5, `TextDelegate.layoutIntrinsics` 5, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 5, `TextDelegate.layoutText-K40F9xA` 4, `TextStringSimpleNode.draw` 4, `MultiParagraphLayoutCache.setLayoutDirection` 3

### layout: to compact, 1st, first 0.5 s: 26 readings

- by kind: composing 8, drawing 7, measuring 6, other 5
- innermost function: `ParagraphKt._nLayout` 9, `PictureRecorderKt._nFinishRecordingAsPicture` 2, `Placeable$PlacementScope.handleMotionFrameOfReferencePlacement` 1, `TextAnnotatedStringElement.equals` 1, `CanvasKt._nClipRect` 1, `GapComposerKt.removeData` 1, `Intrinsics.areEqual` 1, `SnapshotKt.notifyWrite` 1, `GapComposer.startRestartGroup` 1, `CanvasKt._nSave` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 9, `TimedEventQueue.dispatchEvent` 4, `SkiaParagraph.receiveLineMetrics` 1, `Placeable$PlacementScope.handleMotionFrameOfReferencePlacement` 1, `TextAnnotatedStringElement.equals` 1, `SkiaBackedCanvas.save` 1, `GapComposerKt.removeData` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `ScatterSetWrapper.contains` 1, `SnapshotKt.notifyWrite` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 7, `TextFieldWithLineCountKt.TextFieldWithLineCount` 2, `NoteeInlineStylesKt.NoteeInlineText` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `ToolbarKt.ResponsiveToolbar` 1, `ToolbarKt.ToolbarIcon-RfXq3Jk` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `NoteeTitleKt.NoteeTitle` 1, `TextFieldWithLineCountKt.invokeSuspend` 1
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 4, `ParagraphLayoutCache.layoutText-K40F9xA` 3, `TextFieldDelegate.draw-Q1vqE60` 2, `FrameRecomposer.performFrame` 2, `TextDelegate.layoutText-K40F9xA` 2, `TextStringSimpleNode.draw` 2, `TextAnnotatedStringElement.equals` 1, `PlatformCanvasKt.clipRect` 1, `PainterNode.draw` 1, `AnimatedVisibilityKt.AnimatedEnterExitImpl` 1

### layout: compact to both, 1st, first 0.5 s: 122 readings

- by kind: measuring 64, drawing 33, composing 19, other 6
- innermost function: `ParagraphKt._nLayout` 58, `AccessController.getStackAccessControlContext` 5, `ParagraphKt._nPaint` 4, `ThreadMap.find` 3, `ParagraphBuilderKt._nBuild` 2, `ParagraphBuilderKt._nMake` 2, `LayoutModifierNodeCoordinator.getTail` 2, `AbstractList.hashCode` 2, `ManagedStringKt._nMake` 2, `Managed._nInvokeFinalizer` 2
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 58, `ParagraphBuilder.build` 9, `TimedEventQueue.dispatchEvent` 4, `SkiaParagraph.paint-LG529CI` 4, `SkiaParagraph.receiveLineMetrics` 3, `ThreadMap.find` 3, `SnapshotStateObserver.observeReads` 2, `SkiaBackedPaint.<init>` 2, `ComputedStyle$Immutable.toSkTextStyle` 2, `LayoutModifierNodeCoordinator.getTail` 2
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 14, `NoteeMainScreenKt.hiddenWhile` 5, `TextFieldWithLineCountKt.TextFieldWithLineCount` 4, `NoteeTitleKt.NoteeTitle` 3, `CompositionScreenKt.invoke` 3, `PaneBlockControlsKt.inGutter_3ABfNKs` 2, `ScrollbarKt.Scrollbar` 1, `ScrollbarDslKt.VerticalScrollbar` 1, `NoteeItemMenuKt.NoteeItemMenu` 1, `PaneRows.paragraphRows` 1
- first function outside the text, drawing and runtime libraries: `ParagraphLayoutCache.layoutText-K40F9xA` 22, `TextDelegate.layoutText-K40F9xA` 20, `TextStringSimpleNode.draw` 13, `TextAnnotatedStringNode.draw` 10, `MultiParagraphLayoutCache.layoutText-K40F9xA` 8, `TextFieldDelegate.draw-Q1vqE60` 7, `TimedEventQueue.dispatchEvent` 4, `SwingUtilities.invokeLater` 4, `MeasurePassDelegate.remeasure-BRTryo0` 4, `NoteeTitleKt.NoteeTitle` 3

### layout: to pane alone, 1st, first 0.5 s: 12 readings

- by kind: composing 9, measuring 2, other 1
- innermost function: `Float.floatToRawIntBits` 1, `SnapshotStateObserver$ObservedScopeMap.recordRead` 1, `SemaphoreAndMutexImpl.<init>` 1, `SizeKt.fillMaxHeight` 1, `PointerIconKt.pointerHoverIcon` 1, `NodeCoordinator.hitTest-qzLsGqo` 1, `FontResources_skikoKt$Font$fontFile$7$1.invokeSuspend` 1, `NoteeMainScreenKt.NoteeMainScreen$lambda$15$4` 1, `MainDispatcherChecker.isMainDispatcherThread` 1, `PaneBlockControlsKt.PaneBlockFrame` 1
- innermost function of the app or of Compose: `MutatorMutex.<init>` 1, `SnapshotStateObserver$ObservedScopeMap.recordRead` 1, `SizeKt.fillMaxHeight` 1, `Oklab.toXy$ui_graphics` 1, `PointerIconKt.pointerHoverIcon` 1, `NodeCoordinator.hitTest-qzLsGqo` 1, `SnapshotStateKt__ProduceStateKt$produceState$5$1.invokeSuspend` 1, `TypeKt.NoteeFontFamily` 1, `NoteeMainScreenKt.NoteeMainScreen$lambda$15$4` 1, `PaneBlockControlsKt.PaneBlockFrame` 1
- functions of the app on the stack: `CompositionScreenKt.invoke` 3, `PaneBlockControlsKt.PaneBlockFrame` 3, `WindowControlButtonKt.WindowControlButton-1Kfb2uI` 2, `WindowControlButtonKt.WindowControlButton_1Kfb2uI` 2, `NoteeItemMenuKt.NoteeItemMenu` 1, `CompositionScreenKt.NoteeCompositionItem` 1, `PaneBlockControlsKt.fadedBy` 1, `CompositionScreenKt.NoteeCompositionItemContent` 1, `NoteeTitleKt.NoteeTitle` 1, `TypeKt.NoteeFontFamily` 1
- first function outside the text, drawing and runtime libraries: `AnimationState.getValue` 1, `MutatorMutex.<init>` 1, `ColorVectorConverterKt.invoke-vNxB06k` 1, `MultiParagraphLayoutCache.setLayoutDirection` 1, `SizeKt.fillMaxHeight` 1, `PointerIconKt.pointerHoverIcon` 1, `NodeCoordinator.hitTest-qzLsGqo` 1, `FontResources_skikoKt.invokeSuspend` 1, `NoteeMainScreenKt.NoteeMainScreen` 1, `MainDispatcherChecker.isMainDispatcherThread` 1

### layout: pane alone to both, 1st, first 0.5 s: 6 readings

- by kind: composing 3, other 2, drawing 1
- innermost function: `SlotWriter.forAllDataInRememberOrder` 1, `Canvas.clear` 1, `PaintKt.Paint_nGetColor` 1, `Managed._nInvokeFinalizer` 1, `NoteeTabContentKt.NoteeTabContent$lambda$4$1$0$1` 1, `AccessController.getStackAccessControlContext` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 2, `GlobalSnapshotManager$Registration._init_$lambda$0` 1, `SlotWriter.forAllDataInRememberOrder` 1, `SkiaBackedPaint.updateAlpha` 1, `NoteeTabContentKt.NoteeTabContent$lambda$4$1$0$1` 1
- functions of the app on the stack: `NoteTabMenuKt.TabWithMenu` 1, `NoteeTabContentKt.NoteeTabContent` 1
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 2, `LayoutNodeSubcompositionsState.disposeCurrentNodes` 1, `_DynamicDrawProviderKt.applyToPaint-j8TPQoA` 1, `SwingUtilities.invokeLater` 1, `NoteeTabContentKt.NoteeTabContent` 1

### layout: to compact, first 0.5 s: 45 readings

- by kind: measuring 15, drawing 14, composing 11, other 5
- innermost function: `ParagraphKt._nLayout` 14, `AccessController.getStackAccessControlContext` 3, `PictureRecorderKt._nFinishRecordingAsPicture` 2, `Recomposer$runRecomposeAndApplyChanges$2.invokeSuspend$lambda$2` 1, `ScopeMap.add-impl` 1, `CompositionImpl.addPendingInvalidationsLocked` 1, `EventDispatchThread.pumpOneEventForFilters` 1, `RectManager.indexInRectList` 1, `SlotTable.clear` 1, `SlotWriter.forAllDataInRememberOrder` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 14, `TimedEventQueue.dispatchEvent` 3, `FlushCoroutineDispatcher.dispatch` 3, `SkiaBackedPaint.<init>` 2, `ParagraphBuilder.build` 2, `SkiaParagraph.receiveLineMetrics` 1, `FontFamilyKt.FontFamily` 1, `SkiaParagraph.paint-LG529CI` 1, `Recomposer$runRecomposeAndApplyChanges$2.invokeSuspend$lambda$2` 1, `ScopeMap.contains-impl` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 12, `TextFieldWithLineCountKt.TextFieldWithLineCount` 6, `PaneBlockControlsKt.PaneBlockFrame` 3, `TypeKt.EditorStyle` 1, `TypeKt.EditorFontFamily` 1, `TextFieldWithLineCountKt.invokeSuspend` 1
- first function outside the text, drawing and runtime libraries: `TextDelegate.layoutText-K40F9xA` 6, `TextFieldDelegate.draw-Q1vqE60` 5, `FrameRecomposer.performFrame` 5, `SwingUtilities.invokeLater` 3, `ParagraphLayoutCache.layoutText-K40F9xA` 3, `TextStringSimpleNode.draw` 3, `TimedEventQueue.dispatchEvent` 2, `TextAnnotatedStringNode.draw` 2, `ComposedModifierKt.materializeImpl` 1, `MultiParagraphLayoutCache.layoutText-K40F9xA` 1

### layout: compact to both, first 0.5 s: 237 readings

- by kind: measuring 128, drawing 71, composing 31, other 7
- innermost function: `ParagraphKt._nLayout` 99, `ParagraphKt._nGetLineMetrics` 14, `Managed.<init>` 10, `ManagedStringKt._nAppend` 8, `ParagraphBuilderKt._nAddText` 7, `AccessController.getStackAccessControlContext` 6, `ParagraphBuilderKt._nBuild` 5, `ScatterMap.get` 4, `MeasurePassDelegate.forEachChildAlignmentLinesOwner` 3, `SnapshotKt.readable` 3
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 99, `ParagraphBuilder.build` 29, `SkiaParagraph.receiveLineMetrics` 14, `SkiaBackedPaint.<init>` 7, `FlushCoroutineDispatcher.dispatch` 6, `TimedEventQueue.dispatchEvent` 5, `SnapshotStateObserver.observeReads` 4, `MeasurePassDelegate.forEachChildAlignmentLinesOwner` 3, `SnapshotKt.readable` 3, `ParagraphBuilder.textStyleToParagraphStyle` 3
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 19, `TextFieldWithLineCountKt.TextFieldWithLineCount` 14, `NoteeMainScreenKt.hiddenWhile` 10, `NoteeTitleKt.NoteeTitle` 4, `NoteeItemMenuKt.NoteeItemMenu` 3, `CompositionScreenKt.NoteeCompositionItem` 3, `NoteeShownTextFieldKt.NoteeShownTextField` 3, `CompositionScreenKt.invoke` 3, `NoteeItemMenuKt.PaneMenuBox` 2, `NoteeInlineStylesKt.NoteeInlineText` 2
- first function outside the text, drawing and runtime libraries: `TextDelegate.layoutText-K40F9xA` 52, `ParagraphLayoutCache.layoutText-K40F9xA` 35, `TextStringSimpleNode.draw` 25, `TextFieldDelegate.draw-Q1vqE60` 17, `TextAnnotatedStringNode.draw` 14, `TextStringSimpleNode.measure-3p2s80s` 7, `MultiParagraphLayoutCache.layoutText-K40F9xA` 7, `TextFieldWithLineCountKt.TextFieldWithLineCount` 6, `SwingUtilities.invokeLater` 6, `TimedEventQueue.dispatchEvent` 5

### layout: to pane alone, first 0.5 s: 20 readings

- by kind: composing 13, other 4, measuring 2, drawing 1
- innermost function: `AccessController.getStackAccessControlContext` 3, `Unsafe.unpark` 2, `Object.hashCode` 1, `AccessController.getInheritedAccessControlContext` 1, `ComposerChangeListWriter.realizeOperationLocation$default` 1, `Intrinsics.areEqual` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `LruCache.<init>` 1, `SnapshotKt.current` 1, `TextAnnotatedStringElement.<init>` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 4, `FlushCoroutineDispatcher.dispatch` 3, `SnapshotStateObserver$ObservedScopeMap.recordRead` 1, `ComposerChangeListWriter.realizeOperationLocation$default` 1, `TextLayoutCache.<init>` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `SnapshotKt.current` 1, `TextAnnotatedStringElement.<init>` 1, `PaneBlockControlsKt.PaneBlockFrame$lambda$24$0` 1, `GlobalSnapshotManager$Registration._init_$lambda$0` 1
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 5, `CompositionScreenKt.invoke` 3, `NoteeItemMenuKt.NoteeItemMenu` 2, `CompositionScreenKt.NoteeCompositionItem` 2, `NoteeShownTextFieldKt.NoteeShownTextField` 2, `NoteeTitleKt.NoteeTitle` 2, `NoteeItemMenuKt.PaneMenuBox` 2, `NoteeMainScreenKt.hiddenWhile` 2, `CompositionScreenKt.NoteeCompositionItemContent` 2, `WindowControlButtonKt.WindowControlButton-1Kfb2uI` 1
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 4, `SwingUtilities.invokeLater` 3, `PaneBlockControlsKt.PaneBlockFrame` 3, `MultiParagraphLayoutCache.layoutText-K40F9xA` 1, `TextAnnotatedStringNode.measure-3p2s80s` 1, `AnimateAsStateKt.animateValueAsState` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `GlobalSnapshotManager._init_` 1, `NoteeTitleKt.NoteeTitle` 1, `LayoutNodeSubcompositionsState.subcompose` 1

### layout: pane alone to both, first 0.5 s: 13 readings

- by kind: composing 6, other 5, drawing 2
- innermost function: `Intrinsics.areEqual` 3, `Managed._nInvokeFinalizer` 2, `Unsafe.unpark` 1, `SlotWriter.forAllDataInRememberOrder` 1, `Unsafe.allocateInstance` 1, `PictureRecorderKt._nFinishRecordingAsPicture` 1, `ContinuationImpl.<init>` 1, `AccessController.getStackAccessControlContext` 1, `CanvasKt._nDrawRRect` 1, `CanvasKt._nSave` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 4, `CombinedModifier.equals` 3, `SkiaBackedCanvas.drawRoundRect` 1, `SkiaBackedCanvas.save` 1, `FlushCoroutineDispatcher.dispatch` 1, `SlotWriter.forAllDataInRememberOrder` 1, `AnimateAsStateKt$animateValueAsState$3$1$1.<init>` 1, `FrameRecomposer.dispatch$ui` 1
- functions of the app on the stack: `WindowControlButtonKt.WindowControlButton-1Kfb2uI` 2, `WindowControlButtonKt.WindowControlButton_1Kfb2uI` 2, `NoteeIconButtonKt.NoteeIconButtonBox-yBXNGS4` 1, `ComposableSingletons.lambda_1401484063` 1, `ActionBarKt.ActionBar` 1, `NoteeIconButtonKt.NoteeIconButtonBox_yBXNGS4` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `NoteeTooltipKt.NoteeTooltip` 1, `NoteeMainScreenKt.NoteeMainScreen` 1, `DesktopActionBarKt.DesktopActionBar` 1
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 4, `CombinedModifier.equals` 3, `LayoutNodeDrawScope.drawRoundRect-u-Aw5IA` 1, `LayoutNodeSubcompositionsState.disposeCurrentNodes` 1, `SwingUtilities.invokeLater` 1, `AnimateAsStateKt.<init>` 1, `LayoutNodeDrawScope.drawDirect-eZhPAX0` 1, `FrameRecomposer.dispatch` 1

### lock: locking, 1st, first 0.5 s: 12 readings

- by kind: composing 8, other 2, measuring 1, drawing 1
- innermost function: `ClassLoader.defineClass1` 2, `ContentType.<clinit>` 1, `AccessController.getInheritedAccessControlContext` 1, `SpanStyleKt.fastMerge-dSHsh3o` 1, `TransitionKt.UpdateInitialAndTargetValues` 1, `TraversableNodeKt.traverseDescendants` 1, `CanvasDrawScope$drawContext$1.setSize-uvyYCjk` 1, `ClassLoader.defineClass0` 1, `TextKt.Text-Nvy7gAk` 1, `DelegatableNodeKt.requireDensity` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 1, `ContentType.<clinit>` 1, `FlushCoroutineDispatcher.dispatch` 1, `SpanStyleKt.fastMerge-dSHsh3o` 1, `TransitionKt.UpdateInitialAndTargetValues` 1, `OutlinedTextFieldDefaults.Container-4EFweAY` 1, `TraversableNodeKt.traverseDescendants` 1, `LockScreenKt.LockScreen` 1, `CanvasDrawScope$drawContext$1.setSize-uvyYCjk` 1, `SkiaParagraphIntrinsics_skikoKt.contentBasedTextDirection` 1
- functions of the app on the stack: `ThemeKt.NoteeTheme` 3, `AppLocaleKt.AppLanguageEnvironment` 3, `LockScreenKt.LockScreen` 3, `AppKt.App` 3, `NoteeTextContextMenu.Area` 1, `LockScreenKt.invokeSuspend` 1
- first function outside the text, drawing and runtime libraries: `TimedEventQueue.dispatchEvent` 1, `ContentType.<clinit>` 1, `OutlinedTextFieldKt.outlineCutout` 1, `SwingUtilities.invokeLater` 1, `TransitionKt.UpdateInitialAndTargetValues` 1, `OutlinedTextFieldDefaults.Container-4EFweAY` 1, `TraversableNodeKt.traverseDescendants` 1, `LockScreenKt.LockScreen` 1, `OutlinedTextFieldKt.OutlinedTextField` 1, `TextKt.Text-Nvy7gAk` 1

### lock: opening, 1st, first 0.5 s: 125 readings

- by kind: measuring 67, drawing 33, composing 18, other 7
- innermost function: `ParagraphKt._nLayout` 50, `Intrinsics.areEqual` 4, `ParagraphKt._nGetLineMetrics` 4, `ParagraphBuilderKt._nPushStyle` 4, `Unsafe.allocateInstance` 3, `PaintKt.Paint_nMake` 3, `Object.hashCode` 3, `Managed.<init>` 2, `ThreadMap.find` 2, `ParagraphBuilderKt._nMake` 2
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 50, `ParagraphBuilder.build` 12, `SkiaBackedPaint.<init>` 5, `SkiaParagraph.receiveLineMetrics` 4, `SnapshotStateObserver.observeReads` 3, `TimedEventQueue.dispatchEvent` 2, `DepthSortedSet.remove` 2, `SkiaParagraph.paint-LG529CI` 2, `BoxMeasurePolicy.measure-3p2s80s` 2, `FlushCoroutineDispatcher.dispatch` 2
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 12, `NoteeMainScreenKt.hiddenWhile` 9, `TextFieldWithLineCountKt.TextFieldWithLineCount` 6, `CompositionScreenKt.invoke` 3, `NoteeItemMenuKt.NoteeItemMenu` 2, `TwoPaneLayout_desktopKt.TwoPaneLayout` 2, `NoteeItemMenuKt.PaneMenuBox` 2, `NoSuggestions_desktopKt.NoSuggestions` 2, `TextFieldWithLineCountKt.invokeSuspend` 2, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 2
- first function outside the text, drawing and runtime libraries: `TextDelegate.layoutText-K40F9xA` 23, `ParagraphLayoutCache.layoutText-K40F9xA` 18, `TextStringSimpleNode.draw` 15, `TextAnnotatedStringNode.draw` 8, `TextFieldDelegate.draw-Q1vqE60` 6, `MeasurePassDelegate.remeasure-BRTryo0` 4, `MultiParagraphLayoutCache.layoutText-K40F9xA` 3, `GraphicsLayerOwnerLayer.updateDisplayList` 3, `TimedEventQueue.dispatchEvent` 2, `DepthSortedSet.remove` 2

### lock: locking, first 0.5 s: 20 readings

- by kind: composing 11, measuring 5, other 3, drawing 1
- innermost function: `AccessController.getStackAccessControlContext` 4, `ParagraphBuilderKt._nBuild` 1, `ChildCancelledException.fillInStackTrace` 1, `ProvidableCompositionLocal.updatedStateOf$runtime` 1, `TextInputSession.notifyFocusedRect` 1, `PaneBlockControlsKt$PaneBlockPlus$2$1$1$1.invokeSuspend` 1, `SlotReader.startGroup` 1, `CoroutineContext$Element$DefaultImpls.fold` 1, `TextFieldDelegateKt.paragraphForDefaultText` 1, `Throwable.<init>` 1
- innermost function of the app or of Compose: `FlushCoroutineDispatcher.dispatch` 3, `SkiaParagraph.receiveLineMetrics` 1, `TimedEventQueue.dispatchEvent` 1, `ProvidableCompositionLocal.updatedStateOf$runtime` 1, `TextInputSession.notifyFocusedRect` 1, `PaneBlockControlsKt$PaneBlockPlus$2$1$1$1.invokeSuspend` 1, `SlotReader.startGroup` 1, `TextFieldDelegateKt.paragraphForDefaultText` 1, `GlobalSnapshotManager$Registration._init_$lambda$0` 1, `MutableSnapshot.recordModified$runtime` 1
- functions of the app on the stack: `ThemeKt.NoteeTheme` 1, `PaneBlockControlsKt.invokeSuspend` 1, `AppLocaleKt.AppLanguageEnvironment` 1, `LockScreenKt.LockScreen` 1, `AppKt.App` 1, `LockScreenKt.invokeSuspend` 1
- first function outside the text, drawing and runtime libraries: `SwingUtilities.invokeLater` 3, `TextFieldDelegateKt.paragraphForDefaultText` 2, `TimedEventQueue.dispatchEvent` 1, `LayoutNodeSubcompositionsState.disposeCurrentNodes` 1, `FlushCoroutineDispatcher.dispatch` 1, `TextFieldDelegate.notifyFocusedRect` 1, `ProvideContentColorTextStyleKt.ProvideContentColorTextStyle-3J-VO9M` 1, `FrameRecomposer.performFrame` 1, `TextStringSimpleNode.measure-3p2s80s` 1, `FlushCoroutineDispatcher.invokeSuspend` 1

### lock: opening, first 0.5 s: 242 readings

- by kind: measuring 121, drawing 64, composing 46, other 10, input 1
- innermost function: `ParagraphKt._nLayout` 94, `ParagraphKt._nGetLineMetrics` 14, `ManagedStringKt._nAppend` 11, `AccessController.getStackAccessControlContext` 9, `CanvasKt._nTranslate` 8, `Intrinsics.areEqual` 6, `ParagraphBuilderKt._nAddText` 6, `Managed.<init>` 5, `ParagraphKt._nPaint` 5, `Unsafe.allocateInstance` 4
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 95, `ParagraphBuilder.build` 24, `SkiaParagraph.receiveLineMetrics` 15, `SkiaBackedCanvas.translate` 8, `FlushCoroutineDispatcher.dispatch` 6, `SkiaBackedPaint.<init>` 5, `SkiaParagraph.paint-LG529CI` 5, `ComputedStyle$Immutable.toSkTextStyle` 5, `SnapshotStateObserver$ObservedScopeMap.recordRead` 3, `TextFieldWithLineCountKt.TextFieldWithLineCount` 3
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 18, `TextFieldWithLineCountKt.TextFieldWithLineCount` 14, `NoteeMainScreenKt.hiddenWhile` 14, `NoSuggestions_desktopKt.NoSuggestions` 5, `NoteeTitleKt.NoteeTitle` 4, `CompositionScreenKt.invoke` 4, `NoteeShownTextFieldKt.NoteeShownTextField` 2, `NavHostKt.AppNavigation` 2, `AppKt.App` 2, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 1
- first function outside the text, drawing and runtime libraries: `TextDelegate.layoutText-K40F9xA` 46, `ParagraphLayoutCache.layoutText-K40F9xA` 26, `TextFieldDelegate.draw-Q1vqE60` 21, `TextStringSimpleNode.draw` 17, `MultiParagraphLayoutCache.layoutText-K40F9xA` 11, `TextStringSimpleNode.measure-3p2s80s` 9, `SwingUtilities.invokeLater` 9, `TextAnnotatedStringNode.draw` 9, `TextFieldWithLineCountKt.TextFieldWithLineCount` 7, `NodeCoordinator.draw` 7

## The garbage collector, each run

- run-1: 108 collections during the session, 735.0 ms in all, the longest 61.0 ms (G1 Young Generation: 88, the longest 20.0 ms, G1 Concurrent GC: 14, the longest 5.0 ms, G1 Old Generation: 6, the longest 61.0 ms).
- run-2: 100 collections during the session, 752.0 ms in all, the longest 61.0 ms (G1 Young Generation: 78, the longest 22.0 ms, G1 Concurrent GC: 16, the longest 6.0 ms, G1 Old Generation: 6, the longest 61.0 ms).
- run-3: 100 collections during the session, 754.0 ms in all, the longest 61.0 ms (G1 Young Generation: 86, the longest 17.0 ms, G1 Concurrent GC: 8, the longest 5.0 ms, G1 Old Generation: 6, the longest 61.0 ms).

## The machine (run 1)

- app: Noteelus 1.0.0, packaged
- system: Mac OS X 27.0.1 aarch64, 14 processors
- Java: 21.0.6+7-LTS, OpenJDK 64-Bit Server VM (mixed mode)
- Java options: -Dcompose.application.resources.dir=/Users/maguillaud/Documents/AndroidStudioProjects/Noteelus/.claude/worktrees/agent-a10415840bce29d27/composeApp/build/compose/binaries/main-release/app/Noteelus.app/Contents/app/resources -Dcompose.application.configure.swing.globals=true -Dskiko.library.path=/Users/maguillaud/Documents/AndroidStudioProjects/Noteelus/.claude/worktrees/agent-a10415840bce29d27/composeApp/build/compose/binaries/main-release/app/Noteelus.app/Contents/app
- garbage collector: G1 Young Generation, G1 Concurrent GC, G1 Old Generation
- renderer: METAL (GraphicsApi: METAL)
- vsync: default (on)
- window: 1728 x 1084 points, not focused
- display: scale 2.0, 120 Hz (1728 x 1117)
- heap after the session: 88 MB used of 168 MB committed, at most 9216 MB
