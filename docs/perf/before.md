# Before: the real window, 12 November 2026

Noteelus --perf-run on the packaged app (tools/perf-run.sh), three runs on the owner's Mac (14-core
Apple silicon, 120 Hz screen), the window the size of the screen, at commit 8d0b7492. The table is
the median of the three runs; how to read it: docs/perf/README.md.

## Where the real window is slow, in plain words

- **The explorer's panel** (the three lines at the top of the left bar) opens in 1.35 s, its spring's
  tail included, at 120 frames a second: 1,130 frames in the first half second of 19 openings,
  p99 15.4 ms, 19 missed a refresh. Each of these frames costs the main thread 3.7 ms (median), half
  of a 120 Hz frame: at every frame the bar is composed again (it reads the animated width in
  composition), and the editor and the pane beside it are measured and their text wrapped again at
  the new width. On a longer note or a slower Mac this is the first thing to miss frames.
- **A full stop of the collector every 30 s** while frames are drawn: Skiko's FrameWatcher calls
  System.gc() once 1,000 frames were drawn in 30 s, which with the default collector is a full
  collection: 5 per session, 53 to 86 ms each, the window frozen. It falls in the middle of the
  animations, since they are what draws 1,000 frames.
- **The first time** a panel opens is slower than the next ones: the explorer's first frame comes
  42 ms after the click, and the main thread is busy 459 ms of its first 500 ms (classes loaded,
  the explorer composed from nothing); Réglages' first opening 54 ms, a block's first menu 28 ms.
- **The split's animations** (the compact layout to both panes, the lock screen lifting): 40 of
  82 frames of their first half second miss a refresh, p90 18 ms: the editor and the pane wrap
  their text again at every frame of the split's 300 ms tween (Skia's paragraph layout is most of
  the long frames). Resizing the window, the same, at each step.
- Typing in the editor, the pane and a cell, the wheel, the pointer, a line dragged: on time
  (p99 under 15 ms), apart from one 97 ms frame of the wheel where the pictures are first decoded.
- The start: the first frame at 1.33 s, usable at 1.46 s. The packaged Java runtime has no
  class-data sharing archive (vm info "mixed mode", without "sharing").

## The median of the three runs

Start: first frame 1331.7 ms after the JVM started, first usable frame 1461.4 ms (each run: 1668.9 / 1223.2 / 1331.7 and 1904.5 / 1356.1 / 1461.4).

| step | times | frames | frame median ms | p90 | p99 | worst | missed a refresh | > 16.7 ms | > 33 ms | drawing median ms | drawing worst | input to frame median ms | worst | lasts ms | main thread busy ms, each time | GC pauses | GC ms | longest GC ms |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| start: first frames | 1 | 3 | 100.4 | 338.1 | 338.1 | 338.1 | 3 | 3 | 2 | 51.8 | 338.1 | 0.0 | 0.0 | 0.0 | 463.8 | 0 | 0.0 | 0.0 |
| idle, 3 s | 1 | 0 | 0.0 | 0.0 | 0.0 | 0.0 | 0 | 0 | 0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0 | 0.0 | 0.0 |
| explorer: opening, 1st | 1 | 152 | 8.4 | 11.4 | 29.1 | 42.5 | 7 | 2 | 1 | 1.0 | 42.1 | 42.5 | 42.5 | 1384.3 | 622.3 | 0 | 0.0 | 0.0 |
| explorer: opening, 1st, first 0.5 s | 1 | 43 | 9.9 | 13.7 | 42.5 | 42.5 | 7 | 2 | 1 | 8.1 | 42.1 | 42.5 | 42.5 | 497.1 | 458.9 | 0 | 0.0 | 0.0 |
| explorer: closing, 1st | 1 | 113 | 8.2 | 10.2 | 12.3 | 19.5 | 1 | 1 | 0 | 3.2 | 11.8 | 8.5 | 8.5 | 931.5 | 398.3 | 0 | 0.0 | 0.0 |
| explorer: closing, 1st, first 0.5 s | 1 | 60 | 8.3 | 10.2 | 14.8 | 14.8 | 1 | 0 | 0 | 4.9 | 8.5 | 8.5 | 8.5 | 493.1 | 325.4 | 0 | 0.0 | 0.0 |
| explorer: opening | 19 | 3077 | 8.3 | 9.4 | 12.0 | 52.8 | 25 | 9 | 1 | 0.7 | 23.9 | 11.1 | 22.5 | 1351.6 | 354.7 | 19 | 165.0 | 50.0 |
| explorer: opening, first 0.5 s | 19 | 1130 | 8.2 | 9.9 | 15.4 | 42.4 | 19 | 7 | 1 | 3.7 | 23.9 | 11.1 | 22.5 | 497.1 | 267.4 | 18 | 117.0 | 33.0 |
| explorer: closing | 19 | 2138 | 8.3 | 9.5 | 11.7 | 23.3 | 13 | 4 | 0 | 2.1 | 19.1 | 5.9 | 12.2 | 927.8 | 288.7 | 14 | 80.0 | 16.0 |
| explorer: closing, first 0.5 s | 19 | 1150 | 8.2 | 9.6 | 12.4 | 23.3 | 11 | 2 | 0 | 3.2 | 19.1 | 5.9 | 12.2 | 494.6 | 234.2 | 14 | 80.0 | 16.0 |
| Réglages: opening, 1st | 1 | 20 | 8.3 | 9.2 | 54.1 | 54.1 | 1 | 1 | 1 | 0.3 | 54.0 | 54.1 | 54.1 | 211.0 | 76.3 | 0 | 0.0 | 0.0 |
| Réglages: opening, 1st, first 0.5 s | 1 | 20 | 8.3 | 9.2 | 54.1 | 54.1 | 1 | 1 | 1 | 0.3 | 54.0 | 54.1 | 54.1 | 211.0 | 76.3 | 0 | 0.0 | 0.0 |
| Réglages: closing, 1st | 1 | 5 | 7.9 | 8.4 | 8.4 | 8.4 | 0 | 0 | 0 | 0.3 | 8.2 | 8.3 | 8.3 | 33.1 | 13.3 | 0 | 0.0 | 0.0 |
| Réglages: closing, 1st, first 0.5 s | 1 | 5 | 7.9 | 8.4 | 8.4 | 8.4 | 0 | 0 | 0 | 0.3 | 8.2 | 8.3 | 8.3 | 33.1 | 13.3 | 0 | 0.0 | 0.0 |
| Réglages: opening | 5 | 101 | 8.3 | 8.9 | 10.3 | 10.5 | 0 | 0 | 0 | 0.3 | 10.3 | 9.3 | 10.4 | 158.9 | 23.7 | 0 | 0.0 | 0.0 |
| Réglages: opening, first 0.5 s | 5 | 101 | 8.3 | 8.9 | 10.3 | 10.5 | 0 | 0 | 0 | 0.3 | 10.3 | 9.3 | 10.4 | 158.9 | 23.7 | 0 | 0.0 | 0.0 |
| Réglages: closing | 5 | 21 | 7.0 | 8.1 | 8.7 | 8.7 | 0 | 0 | 0 | 0.4 | 8.6 | 7.4 | 8.7 | 23.4 | 12.0 | 1 | 1.0 | 1.0 |
| Réglages: closing, first 0.5 s | 5 | 21 | 7.0 | 8.1 | 8.7 | 8.7 | 0 | 0 | 0 | 0.4 | 8.6 | 7.4 | 8.7 | 23.4 | 12.0 | 1 | 1.0 | 1.0 |
| block menu: opening, 1st | 1 | 24 | 8.3 | 9.0 | 28.0 | 28.0 | 1 | 1 | 0 | 0.4 | 27.8 | 28.0 | 28.0 | 206.4 | 48.5 | 0 | 0.0 | 0.0 |
| block menu: opening, 1st, first 0.5 s | 1 | 24 | 8.3 | 9.0 | 28.0 | 28.0 | 1 | 1 | 0 | 0.4 | 27.8 | 28.0 | 28.0 | 206.4 | 48.5 | 0 | 0.0 | 0.0 |
| block menu: closing, 1st | 1 | 40 | 8.3 | 8.6 | 9.3 | 9.3 | 0 | 0 | 0 | 0.2 | 1.5 | 6.4 | 6.4 | 317.1 | 28.3 | 0 | 0.0 | 0.0 |
| block menu: closing, 1st, first 0.5 s | 1 | 40 | 8.3 | 8.6 | 9.3 | 9.3 | 0 | 0 | 0 | 0.2 | 1.5 | 6.4 | 6.4 | 317.1 | 28.3 | 0 | 0.0 | 0.0 |
| block menu: opening | 5 | 120 | 8.3 | 9.2 | 11.9 | 12.3 | 0 | 0 | 0 | 0.3 | 12.1 | 11.8 | 12.3 | 190.4 | 28.1 | 0 | 0.0 | 0.0 |
| block menu: opening, first 0.5 s | 5 | 120 | 8.3 | 9.2 | 11.9 | 12.3 | 0 | 0 | 0 | 0.3 | 12.1 | 11.8 | 12.3 | 190.4 | 28.1 | 0 | 0.0 | 0.0 |
| block menu: closing | 5 | 198 | 8.3 | 9.0 | 10.3 | 12.4 | 0 | 0 | 0 | 0.2 | 1.3 | 1.6 | 1.8 | 312.0 | 21.4 | 0 | 0.0 | 0.0 |
| block menu: closing, first 0.5 s | 5 | 198 | 8.3 | 9.0 | 10.3 | 12.4 | 0 | 0 | 0 | 0.2 | 1.3 | 1.6 | 1.8 | 312.0 | 21.4 | 0 | 0.0 | 0.0 |
| sub-menu: opening, 1st | 1 | 20 | 8.2 | 8.7 | 19.1 | 19.1 | 1 | 1 | 0 | 0.3 | 10.6 | 0.9 | 0.9 | 324.0 | 21.7 | 0 | 0.0 | 0.0 |
| sub-menu: opening, 1st, first 0.5 s | 1 | 20 | 8.2 | 8.7 | 19.1 | 19.1 | 1 | 1 | 0 | 0.3 | 10.6 | 0.9 | 0.9 | 324.0 | 21.7 | 0 | 0.0 | 0.0 |
| sub-menu: opening | 3 | 60 | 8.2 | 9.2 | 21.7 | 21.7 | 3 | 3 | 0 | 0.2 | 13.4 | 0.8 | 1.3 | 323.9 | 22.8 | 0 | 0.0 | 0.0 |
| sub-menu: opening, first 0.5 s | 3 | 60 | 8.2 | 9.2 | 21.7 | 21.7 | 3 | 3 | 0 | 0.2 | 13.4 | 0.8 | 1.3 | 323.9 | 22.8 | 0 | 0.0 | 0.0 |
| notes: switching, 1st | 1 | 42 | 8.3 | 9.1 | 16.2 | 16.2 | 1 | 0 | 0 | 0.3 | 13.4 | 7.5 | 7.5 | 341.0 | 53.4 | 0 | 0.0 | 0.0 |
| notes: switching, 1st, first 0.5 s | 1 | 42 | 8.3 | 9.1 | 16.2 | 16.2 | 1 | 0 | 0 | 0.3 | 13.4 | 7.5 | 7.5 | 341.0 | 53.4 | 0 | 0.0 | 0.0 |
| notes: switching | 8 | 320 | 8.3 | 8.9 | 22.1 | 50.3 | 11 | 7 | 1 | 0.4 | 48.0 | 6.0 | 8.6 | 338.8 | 65.3 | 2 | 5.0 | 3.0 |
| notes: switching, first 0.5 s | 8 | 320 | 8.3 | 8.9 | 22.1 | 50.3 | 11 | 7 | 1 | 0.4 | 48.0 | 6.0 | 8.6 | 338.8 | 65.3 | 2 | 5.0 | 3.0 |
| layout: to compact, 1st | 1 | 84 | 8.3 | 9.0 | 22.8 | 22.8 | 2 | 2 | 0 | 0.2 | 22.4 | 22.6 | 22.6 | 719.9 | 80.5 | 1 | 3.0 | 3.0 |
| layout: to compact, 1st, first 0.5 s | 1 | 57 | 8.3 | 8.9 | 22.8 | 22.8 | 2 | 2 | 0 | 0.2 | 22.4 | 22.6 | 22.6 | 494.8 | 71.4 | 1 | 3.0 | 3.0 |
| layout: compact to both, 1st | 1 | 91 | 8.4 | 17.0 | 30.4 | 30.4 | 19 | 10 | 0 | 0.2 | 28.5 | 24.7 | 24.7 | 1174.8 | 345.5 | 4 | 8.0 | 4.0 |
| layout: compact to both, 1st, first 0.5 s | 1 | 41 | 8.9 | 18.8 | 30.4 | 30.4 | 19 | 10 | 0 | 0.8 | 28.5 | 24.7 | 24.7 | 495.9 | 321.3 | 4 | 8.0 | 4.0 |
| layout: to pane alone, 1st | 1 | 24 | 8.3 | 9.2 | 24.9 | 24.9 | 1 | 1 | 0 | 0.3 | 17.2 | 18.2 | 18.2 | 210.3 | 31.8 | 0 | 0.0 | 0.0 |
| layout: to pane alone, 1st, first 0.5 s | 1 | 24 | 8.3 | 9.2 | 24.9 | 24.9 | 1 | 1 | 0 | 0.3 | 17.2 | 18.2 | 18.2 | 210.3 | 31.8 | 0 | 0.0 | 0.0 |
| layout: pane alone to both, 1st | 1 | 19 | 8.2 | 9.1 | 9.4 | 9.4 | 0 | 0 | 0 | 0.3 | 7.9 | 8.2 | 8.2 | 151.0 | 19.6 | 0 | 0.0 | 0.0 |
| layout: pane alone to both, 1st, first 0.5 s | 1 | 19 | 8.2 | 9.1 | 9.4 | 9.4 | 0 | 0 | 0 | 0.3 | 7.9 | 8.2 | 8.2 | 151.0 | 19.6 | 0 | 0.0 | 0.0 |
| layout: to compact | 2 | 168 | 8.3 | 9.2 | 18.3 | 19.3 | 4 | 4 | 0 | 0.2 | 18.2 | 17.3 | 17.6 | 708.1 | 73.4 | 0 | 0.0 | 0.0 |
| layout: to compact, first 0.5 s | 2 | 116 | 8.3 | 9.4 | 18.3 | 19.3 | 4 | 4 | 0 | 0.2 | 18.2 | 17.3 | 17.6 | 491.9 | 62.5 | 0 | 0.0 | 0.0 |
| layout: compact to both | 2 | 180 | 8.3 | 16.1 | 24.2 | 29.6 | 40 | 17 | 0 | 0.2 | 24.9 | 23.7 | 25.0 | 901.4 | 346.4 | 4 | 14.0 | 4.0 |
| layout: compact to both, first 0.5 s | 2 | 82 | 8.8 | 18.0 | 29.6 | 29.6 | 40 | 17 | 0 | 1.2 | 24.9 | 23.7 | 25.0 | 493.7 | 323.5 | 4 | 14.0 | 4.0 |
| layout: to pane alone | 2 | 48 | 8.3 | 8.7 | 14.6 | 14.6 | 2 | 0 | 0 | 0.3 | 14.4 | 13.4 | 14.6 | 193.2 | 26.6 | 0 | 0.0 | 0.0 |
| layout: to pane alone, first 0.5 s | 2 | 48 | 8.3 | 8.7 | 14.6 | 14.6 | 2 | 0 | 0 | 0.3 | 14.4 | 13.4 | 14.6 | 193.2 | 26.6 | 0 | 0.0 | 0.0 |
| layout: pane alone to both | 2 | 38 | 8.3 | 8.7 | 10.4 | 10.4 | 0 | 0 | 0 | 0.3 | 6.7 | 6.2 | 6.9 | 145.2 | 17.9 | 0 | 0.0 | 0.0 |
| layout: pane alone to both, first 0.5 s | 2 | 38 | 8.3 | 8.7 | 10.4 | 10.4 | 0 | 0 | 0 | 0.3 | 6.7 | 6.2 | 6.9 | 145.2 | 17.9 | 0 | 0.0 | 0.0 |
| editor: 80 keys | 1 | 240 | 3.6 | 8.0 | 12.8 | 15.3 | 3 | 0 | 0 | 1.9 | 11.4 | 14.8 | 14.8 | 5825.0 | 934.5 | 8 | 21.0 | 3.0 |
| pane paragraph: 40 keys | 1 | 123 | 4.8 | 8.4 | 11.6 | 12.2 | 0 | 0 | 0 | 1.8 | 10.9 | 11.8 | 11.8 | 2970.4 | 475.2 | 3 | 8.0 | 4.0 |
| table cell: 20 keys | 1 | 119 | 8.2 | 9.0 | 20.5 | 34.8 | 6 | 5 | 1 | 0.4 | 12.9 | 3.4 | 3.4 | 1911.8 | 272.0 | 1 | 5.0 | 3.0 |
| wheel: down to the end | 1 | 982 | 8.2 | 9.3 | 14.7 | 96.8 | 12 | 6 | 3 | 0.6 | 29.6 | 1.4 | 1.4 | 8356.5 | 1551.8 | 4 | 7.0 | 3.0 |
| wheel: back to the top | 1 | 1044 | 8.1 | 9.3 | 10.8 | 17.7 | 3 | 1 | 0 | 0.6 | 9.6 | 1.2 | 1.2 | 8715.9 | 1249.1 | 8 | 20.0 | 5.0 |
| pointer: down the pane | 1 | 256 | 7.8 | 8.6 | 9.1 | 11.9 | 0 | 0 | 0 | 0.2 | 1.7 | 0.9 | 0.9 | 2091.5 | 186.2 | 1 | 53.0 | 53.0 |
| handle: drag a line | 1 | 115 | 8.2 | 8.9 | 9.8 | 10.3 | 0 | 0 | 0 | 0.1 | 2.5 | 2.1 | 2.1 | 940.5 | 70.4 | 0 | 0.0 | 0.0 |
| window: narrower | 1 | 61 | 3.5 | 21.6 | 27.5 | 27.5 | 20 | 20 | 0 | 0.7 | 21.7 | 1.2 | 1.2 | 713.2 | 466.4 | 1 | 4.0 | 4.0 |
| window: wider | 1 | 61 | 3.2 | 20.8 | 25.3 | 25.3 | 20 | 20 | 0 | 0.7 | 23.4 | 21.2 | 21.2 | 678.4 | 446.1 | 1 | 6.0 | 6.0 |
| lock: locking, 1st | 1 | 32 | 8.3 | 9.1 | 19.7 | 19.7 | 1 | 1 | 0 | 0.8 | 19.3 | 19.7 | 19.7 | 266.7 | 48.9 | 0 | 0.0 | 0.0 |
| lock: locking, 1st, first 0.5 s | 1 | 32 | 8.3 | 9.1 | 19.7 | 19.7 | 1 | 1 | 0 | 0.8 | 19.3 | 19.7 | 19.7 | 266.7 | 48.9 | 0 | 0.0 | 0.0 |
| lock: opening, 1st | 1 | 93 | 8.4 | 16.1 | 26.3 | 26.3 | 19 | 5 | 0 | 0.4 | 22.2 | 96.6 | 96.6 | 1325.0 | 362.6 | 2 | 6.0 | 4.0 |
| lock: opening, 1st, first 0.5 s | 1 | 31 | 15.2 | 17.3 | 26.3 | 26.3 | 19 | 5 | 0 | 14.0 | 22.2 | 96.6 | 96.6 | 499.2 | 330.2 | 2 | 6.0 | 4.0 |
| lock: locking | 2 | 64 | 8.3 | 9.4 | 10.2 | 10.2 | 0 | 0 | 0 | 0.6 | 6.7 | 5.6 | 6.9 | 253.1 | 31.8 | 0 | 0.0 | 0.0 |
| lock: locking, first 0.5 s | 2 | 64 | 8.3 | 9.4 | 10.2 | 10.2 | 0 | 0 | 0 | 0.6 | 6.7 | 5.6 | 6.9 | 253.1 | 31.8 | 0 | 0.0 | 0.0 |
| lock: opening | 2 | 188 | 8.4 | 15.4 | 24.8 | 26.7 | 40 | 8 | 0 | 0.2 | 23.4 | 90.5 | 94.6 | 1312.3 | 353.4 | 5 | 14.0 | 5.0 |
| lock: opening, first 0.5 s | 2 | 66 | 14.6 | 18.0 | 26.7 | 26.7 | 40 | 8 | 0 | 13.4 | 23.4 | 90.5 | 94.6 | 492.0 | 324.6 | 5 | 14.0 | 5.0 |

## Run 1: where the long frames (over 20.0 ms) spent their time

Each count is one reading of the main thread's stack, every 2 ms, during a long frame.

### start: first frames: 3 long frames, 55 readings

- by kind: composing 27, other 15, measuring 9, drawing 4
- innermost function (the code that ran): `CWrapper$NSWindow.isKeyWindow` 5, `ClassLoader.defineClass1` 4, `SlotWriter.access$dataIndexToDataAnchor` 2, `NativeLibrary.findEntry0` 2, `IntIntMap.findKeyIndex` 2, `ClassLoader.defineClass0` 2, `MethodWriter.putMethodInfo` 1, `ToolbarKt.ResponsiveToolbar$lambda$7` 1, `ConcurrentHashMap.get` 1, `Placeable$PlacementScope.place$default` 1
- innermost function of the app or of Compose: `AwtWindow_desktopKt$AwtWindow$4$1$showJob$1.invokeSuspend` 10, `CompositionViewModelKt.noteeValueWords` 4, `SlotWriter.access$dataIndexToDataAnchor` 2, `PlatformWindowContext.locationInWindow` 2, `GapComposer.updatedNodeCount` 2, `CoreTextFieldKt$CoreTextField$8$1$1$2.measure-3p2s80s` 2, `TimedEventQueue.dispatchEvent` 1, `AwaiterQueue.flushAndDispatchAwaiters` 1, `ComposableLambdaImpl.invoke$lambda$0` 1, `ToolbarKt.ResponsiveToolbar$lambda$7` 1
- functions of the app on the stack: `TwoPaneLayout_desktopKt.TwoPaneLayout` 7, `NavHostKt.AppNavigation` 7, `AppKt.App` 7, `NoteeMainScreenKt.NoteeMainScreen` 7, `TextFieldWithLineCountKt.TextFieldWithLineCount` 5, `NoteeMainScreenKt.hiddenWhile` 5, `EditorScreenKt.EditorScreen` 4, `TextFieldWithLineCountKt.LineNumbers-UuyPYSY` 4, `CompositionViewModel.invoke` 4, `CompositionViewModelKt.noteeValueWords` 4

### explorer: opening, 1st: 5 long frames, 44 readings

- by kind: measuring 18, composing 18, drawing 5, other 3
- innermost function (the code that ran): `Intrinsics.areEqual` 4, `ParagraphKt._nLayout` 2, `LookaheadCapablePlaceable$layout$1.placeChildren` 1, `NodeCoordinator.updateLayerParameters` 1, `FontCollectionKt._nFindTypefaces` 1, `ConcurrentHashMap.putIfAbsent` 1, `TextStyle.setFontFamilies` 1, `PictureRecorderKt._nFinishRecordingAsPicture` 1, `IntOffset.unbox-impl` 1, `FlowKt__ZipKt$combine$$inlined$combineUnsafe$FlowKt__ZipKt$2.collect` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 2, `ComputedStyle$Immutable.toSkTextStyle` 2, `NoteeMainScreenKt.BonsaiContent` 2, `ParagraphLayouter.layoutParagraph` 2, `BonsaiKt$Bonsai$lambda$16$0$1$0$$inlined$items$default$4.invoke` 1, `LookaheadCapablePlaceable$layout$1.placeChildren` 1, `NodeCoordinator.updateLayerParameters` 1, `ParagraphBuilder.makeOps` 1, `SkiaBackedCanvas.drawImageRect` 1, `IntOffset.unbox-impl` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 10, `DesktopActionBarKt.DesktopActionBar` 8, `NoteeMainScreenKt.ExplorerContent` 6, `NoteeMainScreenKt.NoteeMainScreen` 6, `PaneBlockControlsKt.PaneBlockFrame` 3, `ExplorerTreeKt.ExplorerTree` 2, `TreeKt.Tree` 2, `ToolbarKt.ResponsiveToolbar` 2, `NoteeTooltipKt.NoteeTooltip` 2, `ScrollbarKt.Scrollbar` 2

### explorer: opening, 1st, first 0.5 s: 5 long frames, 44 readings

- by kind: measuring 18, composing 18, drawing 5, other 3
- innermost function (the code that ran): `Intrinsics.areEqual` 4, `ParagraphKt._nLayout` 2, `LookaheadCapablePlaceable$layout$1.placeChildren` 1, `NodeCoordinator.updateLayerParameters` 1, `FontCollectionKt._nFindTypefaces` 1, `ConcurrentHashMap.putIfAbsent` 1, `TextStyle.setFontFamilies` 1, `PictureRecorderKt._nFinishRecordingAsPicture` 1, `IntOffset.unbox-impl` 1, `FlowKt__ZipKt$combine$$inlined$combineUnsafe$FlowKt__ZipKt$2.collect` 1
- innermost function of the app or of Compose: `TimedEventQueue.dispatchEvent` 2, `ComputedStyle$Immutable.toSkTextStyle` 2, `NoteeMainScreenKt.BonsaiContent` 2, `ParagraphLayouter.layoutParagraph` 2, `BonsaiKt$Bonsai$lambda$16$0$1$0$$inlined$items$default$4.invoke` 1, `LookaheadCapablePlaceable$layout$1.placeChildren` 1, `NodeCoordinator.updateLayerParameters` 1, `ParagraphBuilder.makeOps` 1, `SkiaBackedCanvas.drawImageRect` 1, `IntOffset.unbox-impl` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 10, `DesktopActionBarKt.DesktopActionBar` 8, `NoteeMainScreenKt.ExplorerContent` 6, `NoteeMainScreenKt.NoteeMainScreen` 6, `PaneBlockControlsKt.PaneBlockFrame` 3, `ExplorerTreeKt.ExplorerTree` 2, `TreeKt.Tree` 2, `ToolbarKt.ResponsiveToolbar` 2, `NoteeTooltipKt.NoteeTooltip` 2, `ScrollbarKt.Scrollbar` 2

### explorer: closing, 1st: 1 long frames, 6 readings

- by kind: measuring 4, drawing 1, composing 1
- innermost function (the code that ran): `MutableSnapshot.recordModified$runtime` 1, `Intrinsics.areEqual` 1, `ParagraphBuilder.makeSkTextStyle` 1, `GraphicsLayerOwnerLayer.invalidate` 1, `SizeNode.maxIntrinsicHeight` 1, `BroadcastFrameClock.getHasAwaiters` 1
- innermost function of the app or of Compose: `ReusableGraphicsLayerScope.setOutsets` 1, `MutableSnapshot.recordModified$runtime` 1, `ParagraphBuilder.makeSkTextStyle` 1, `GraphicsLayerOwnerLayer.invalidate` 1, `SizeNode.maxIntrinsicHeight` 1, `BroadcastFrameClock.getHasAwaiters` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 3, `EditorScreenKt.EditorScreen` 1, `ScrollSync.setEditorLayoutVersion` 1, `ScrollSync.onEditorLayout` 1, `TextFieldWithLineCountKt.TextFieldWithLineCount` 1, `PaneBlockControlsKt.PaneBlockFrame` 1

### explorer: closing, 1st, first 0.5 s: 1 long frames, 6 readings

- by kind: measuring 4, drawing 1, composing 1
- innermost function (the code that ran): `MutableSnapshot.recordModified$runtime` 1, `Intrinsics.areEqual` 1, `ParagraphBuilder.makeSkTextStyle` 1, `GraphicsLayerOwnerLayer.invalidate` 1, `SizeNode.maxIntrinsicHeight` 1, `BroadcastFrameClock.getHasAwaiters` 1
- innermost function of the app or of Compose: `ReusableGraphicsLayerScope.setOutsets` 1, `MutableSnapshot.recordModified$runtime` 1, `ParagraphBuilder.makeSkTextStyle` 1, `GraphicsLayerOwnerLayer.invalidate` 1, `SizeNode.maxIntrinsicHeight` 1, `BroadcastFrameClock.getHasAwaiters` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 3, `EditorScreenKt.EditorScreen` 1, `ScrollSync.setEditorLayoutVersion` 1, `ScrollSync.onEditorLayout` 1, `TextFieldWithLineCountKt.TextFieldWithLineCount` 1, `PaneBlockControlsKt.PaneBlockFrame` 1

### explorer: opening: 4 long frames, 6 readings

- by kind: measuring 2, drawing 2, other 1, composing 1
- innermost function (the code that ran): `Intrinsics.areEqual` 1, `EventDispatchThread.pumpEventsForFilter` 1, `SnapshotStateObserver.observeReads` 1, `SkiaBackedCanvas_skikoKt.asComposeCanvas` 1, `AccessController.getStackAccessControlContext` 1, `ParagraphBuilderKt._nAddText` 1
- innermost function of the app or of Compose: `FlushCoroutineDispatcher.dispatch` 1, `SnapshotStateObserver$ObservedScopeMap.recordRead` 1, `SnapshotStateObserver.observeReads` 1, `SkiaBackedCanvas_skikoKt.asComposeCanvas` 1, `ParagraphBuilder.build` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 3, `PaneBlockControlsKt.PaneBlockFrame` 1

### explorer: opening, first 0.5 s: 4 long frames, 6 readings

- by kind: measuring 2, drawing 2, other 1, composing 1
- innermost function (the code that ran): `Intrinsics.areEqual` 1, `EventDispatchThread.pumpEventsForFilter` 1, `SnapshotStateObserver.observeReads` 1, `SkiaBackedCanvas_skikoKt.asComposeCanvas` 1, `AccessController.getStackAccessControlContext` 1, `ParagraphBuilderKt._nAddText` 1
- innermost function of the app or of Compose: `FlushCoroutineDispatcher.dispatch` 1, `SnapshotStateObserver$ObservedScopeMap.recordRead` 1, `SnapshotStateObserver.observeReads` 1, `SkiaBackedCanvas_skikoKt.asComposeCanvas` 1, `ParagraphBuilder.build` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 3, `PaneBlockControlsKt.PaneBlockFrame` 1

### explorer: closing: 3 long frames, 6 readings

- by kind: drawing 3, composing 2, measuring 1
- innermost function (the code that ran): `SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt.ComputedStyle-JjAujRU$SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt` 1, `ComputedStyle$Mutable.toImmutable` 1, `Intrinsics.areEqual` 1, `CoroutineContext$Element$DefaultImpls.fold` 1, `IntrinsicMeasureBlocks.VerticalMinHeight` 1, `Cleaner.register` 1
- innermost function of the app or of Compose: `SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt.ComputedStyle-JjAujRU$SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt` 1, `ComputedStyle$Mutable.toImmutable` 1, `FlushCoroutineDispatcher.dispatch` 1, `IntrinsicMeasureBlocks.VerticalMinHeight` 1, `SkiaBackedPaint.<init>` 1, `CombinedModifier.equals` 1
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 2, `NoteeMainScreenKt.hiddenWhile` 1, `TextFieldWithLineCountKt.TextFieldWithLineCount` 1

### explorer: closing, first 0.5 s: 2 long frames, 5 readings

- by kind: drawing 3, measuring 1, composing 1
- innermost function (the code that ran): `SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt.ComputedStyle-JjAujRU$SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt` 1, `ComputedStyle$Mutable.toImmutable` 1, `Intrinsics.areEqual` 1, `IntrinsicMeasureBlocks.VerticalMinHeight` 1, `Cleaner.register` 1
- innermost function of the app or of Compose: `SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt.ComputedStyle-JjAujRU$SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt` 1, `ComputedStyle$Mutable.toImmutable` 1, `IntrinsicMeasureBlocks.VerticalMinHeight` 1, `SkiaBackedPaint.<init>` 1, `CombinedModifier.equals` 1
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 2, `NoteeMainScreenKt.hiddenWhile` 1, `TextFieldWithLineCountKt.TextFieldWithLineCount` 1

### Réglages: opening, 1st: 1 long frames, 19 readings

- by kind: composing 17, measuring 2
- innermost function (the code that ran): `ClassLoader.defineClass1` 4, `ClassLoader.defineClass0` 2, `Class.getEnclosingMethod0` 1, `GapComposer.start-AzEfcrM` 1, `Collections$SingletonMap.entrySet` 1, `SunToolkit.flushPendingEvents` 1, `DefaultResponsiveToolbarStyleKt.DefaultResponsiveToolbarStyle` 1, `MethodHandleNatives.resolve` 1, `SettingsScreenKt.SettingsScreen-cTzpE40` 1, `FixupList.createAndInsertNode` 1
- innermost function of the app or of Compose: `SettingsScreenKt.SettingsScreen-cTzpE40` 2, `SettingsComponentsKt.SettingsSlider` 2, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$24` 1, `FlushCoroutineDispatcher.dispatch` 1, `GapComposer.start-AzEfcrM` 1, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$12` 1, `DefaultResponsiveToolbarStyleKt.DefaultResponsiveToolbarStyle` 1, `FixupList.createAndInsertNode` 1, `NodeCoordinator.setMeasureResult$ui` 1, `SettingsComponentsKt.SettingsSwitchRow` 1
- functions of the app on the stack: `TwoPaneLayout_desktopKt.TwoPaneLayout` 15, `NoteeMainScreenKt.NoteeMainScreen` 15, `ComposableSingletons.lambda_1401484063` 14, `ActionBarKt.ActionBar` 14, `DesktopActionBarKt.DesktopActionBar` 14, `SettingsScreenKt.SettingsScreen-cTzpE40` 13, `SettingsComponentsKt.SettingsCard` 9, `SettingsScreenKt.SettingsScreen_cTzpE40` 8, `SettingsComponentsKt.SettingsRowContent-T042LqI` 4, `SettingsComponentsKt.SettingsRow-hYmLsZ8` 4

### Réglages: opening, 1st, first 0.5 s: 1 long frames, 19 readings

- by kind: composing 17, measuring 2
- innermost function (the code that ran): `ClassLoader.defineClass1` 4, `ClassLoader.defineClass0` 2, `Class.getEnclosingMethod0` 1, `GapComposer.start-AzEfcrM` 1, `Collections$SingletonMap.entrySet` 1, `SunToolkit.flushPendingEvents` 1, `DefaultResponsiveToolbarStyleKt.DefaultResponsiveToolbarStyle` 1, `MethodHandleNatives.resolve` 1, `SettingsScreenKt.SettingsScreen-cTzpE40` 1, `FixupList.createAndInsertNode` 1
- innermost function of the app or of Compose: `SettingsScreenKt.SettingsScreen-cTzpE40` 2, `SettingsComponentsKt.SettingsSlider` 2, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$24` 1, `FlushCoroutineDispatcher.dispatch` 1, `GapComposer.start-AzEfcrM` 1, `SettingsScreenKt.SettingsScreen_cTzpE40$lambda$32$0$1$12` 1, `DefaultResponsiveToolbarStyleKt.DefaultResponsiveToolbarStyle` 1, `FixupList.createAndInsertNode` 1, `NodeCoordinator.setMeasureResult$ui` 1, `SettingsComponentsKt.SettingsSwitchRow` 1
- functions of the app on the stack: `TwoPaneLayout_desktopKt.TwoPaneLayout` 15, `NoteeMainScreenKt.NoteeMainScreen` 15, `ComposableSingletons.lambda_1401484063` 14, `ActionBarKt.ActionBar` 14, `DesktopActionBarKt.DesktopActionBar` 14, `SettingsScreenKt.SettingsScreen-cTzpE40` 13, `SettingsComponentsKt.SettingsCard` 9, `SettingsScreenKt.SettingsScreen_cTzpE40` 8, `SettingsComponentsKt.SettingsRowContent-T042LqI` 4, `SettingsComponentsKt.SettingsRow-hYmLsZ8` 4

### block menu: opening, 1st: 1 long frames, 11 readings

- by kind: composing 10, measuring 1
- innermost function (the code that ran): `ClassLoader.defineClass1` 3, `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 3, `GapComposer$CompositionContextImpl.getStackTraceEnabled$runtime` 1, `Class.initClassName` 1, `RenderNode.setScaleX` 1, `Type.getArgumentsAndReturnSizes` 1, `MethodHandleNatives.resolve` 1
- innermost function of the app or of Compose: `FontCache.<init>` 3, `GapComposer$CompositionContextImpl.getStackTraceEnabled$runtime` 1, `MenuKt.DropdownMenuContent-Qj0Zi0g` 1, `Popup_skikoKt.rememberPopupMeasurePolicy-gq8v52I` 1, `GraphicsLayer.setScaleX` 1, `Popup_skikoKt.PopupLayout` 1, `CanvasLayersComposeSceneImpl.createLayer` 1, `AbsoluteAlignment.<clinit>` 1, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 1
- functions of the app on the stack: `NoteeMenuKt.NoteeMenu-ALd7niA` 7, `NoteeMenuKt.NoteeMenuPopup` 7, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 7, `NoteeItemMenuKt.PaneMenuBox` 7

### block menu: opening, 1st, first 0.5 s: 1 long frames, 11 readings

- by kind: composing 10, measuring 1
- innermost function (the code that ran): `ClassLoader.defineClass1` 3, `FontMgrWithFallbackKt._nDefaultWithFallbackFontProvider` 3, `GapComposer$CompositionContextImpl.getStackTraceEnabled$runtime` 1, `Class.initClassName` 1, `RenderNode.setScaleX` 1, `Type.getArgumentsAndReturnSizes` 1, `MethodHandleNatives.resolve` 1
- innermost function of the app or of Compose: `FontCache.<init>` 3, `GapComposer$CompositionContextImpl.getStackTraceEnabled$runtime` 1, `MenuKt.DropdownMenuContent-Qj0Zi0g` 1, `Popup_skikoKt.rememberPopupMeasurePolicy-gq8v52I` 1, `GraphicsLayer.setScaleX` 1, `Popup_skikoKt.PopupLayout` 1, `CanvasLayersComposeSceneImpl.createLayer` 1, `AbsoluteAlignment.<clinit>` 1, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 1
- functions of the app on the stack: `NoteeMenuKt.NoteeMenu-ALd7niA` 7, `NoteeMenuKt.NoteeMenuPopup` 7, `NoteeMenuKt.NoteeDropdownMenu-ILWXrKs` 7, `NoteeItemMenuKt.PaneMenuBox` 7

### notes: switching: 3 long frames, 31 readings

- by kind: composing 19, measuring 7, drawing 5
- innermost function (the code that ran): `ClassLoader.defineClass1` 5, `ParagraphKt._nLayout` 3, `ClassLoader.defineClass0` 2, `DrawScope.drawPath-GBMwjPU$default` 1, `Object.hashCode` 1, `RoundedCornerCheckBoxKt.RoundedCornerCheckbox-nBX6wN0` 1, `GapPending.updateNodeCount` 1, `SubcomposeLayoutState.<init>` 1, `SlotWriter.insertSlots` 1, `ScopeMap.getSize-impl` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 3, `CompositionScreenKt.NoteeCompositionItemContent` 2, `DrawScope.drawPath-GBMwjPU$default` 1, `SkiaParagraph.receiveLineMetrics` 1, `RoundedCornerCheckBoxKt.RoundedCornerCheckbox-nBX6wN0` 1, `GapPending.updateNodeCount` 1, `NoteeTableMenusKt.tableColourEntry` 1, `SubcomposeLayoutState.<init>` 1, `SkiaParagraph.paint-LG529CI` 1, `ShaderKt.LinearGradientShader-VjE6UOU` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 14, `PaneBlockControlsKt.PaneBlockFrame` 14, `CompositionScreenKt.invoke` 11, `NoteeItemMenuKt.NoteeItemMenu` 10, `NoteeItemMenuKt.PaneMenuBox` 10, `CompositionScreenKt.NoteeCompositionItemContent` 10, `CompositionScreenKt.NoteeCompositionItem` 10, `NoteeTableKt.NoteeTable` 5, `NoteeTableKt.NoteeTableCells` 4, `TextFieldWithLineCountKt.TextFieldWithLineCount` 4

### notes: switching, first 0.5 s: 3 long frames, 31 readings

- by kind: composing 19, measuring 7, drawing 5
- innermost function (the code that ran): `ClassLoader.defineClass1` 5, `ParagraphKt._nLayout` 3, `ClassLoader.defineClass0` 2, `DrawScope.drawPath-GBMwjPU$default` 1, `Object.hashCode` 1, `RoundedCornerCheckBoxKt.RoundedCornerCheckbox-nBX6wN0` 1, `GapPending.updateNodeCount` 1, `SubcomposeLayoutState.<init>` 1, `SlotWriter.insertSlots` 1, `ScopeMap.getSize-impl` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 3, `CompositionScreenKt.NoteeCompositionItemContent` 2, `DrawScope.drawPath-GBMwjPU$default` 1, `SkiaParagraph.receiveLineMetrics` 1, `RoundedCornerCheckBoxKt.RoundedCornerCheckbox-nBX6wN0` 1, `GapPending.updateNodeCount` 1, `NoteeTableMenusKt.tableColourEntry` 1, `SubcomposeLayoutState.<init>` 1, `SkiaParagraph.paint-LG529CI` 1, `ShaderKt.LinearGradientShader-VjE6UOU` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 14, `PaneBlockControlsKt.PaneBlockFrame` 14, `CompositionScreenKt.invoke` 11, `NoteeItemMenuKt.NoteeItemMenu` 10, `NoteeItemMenuKt.PaneMenuBox` 10, `CompositionScreenKt.NoteeCompositionItemContent` 10, `CompositionScreenKt.NoteeCompositionItem` 10, `NoteeTableKt.NoteeTable` 5, `NoteeTableKt.NoteeTableCells` 4, `TextFieldWithLineCountKt.TextFieldWithLineCount` 4

### layout: to compact, 1st: 2 long frames, 19 readings

- by kind: measuring 12, drawing 5, composing 2
- innermost function (the code that ran): `ParagraphKt._nLayout` 8, `CanvasKt._nTranslate` 2, `Intrinsics.areEqual` 1, `AlignmentLines.onAlignmentsChanged` 1, `ParagraphKt._nGetLineMetrics` 1, `ClassLoader.defineClass0` 1, `SkiaBackedPaint.<init>` 1, `Transition.getCurrentState` 1, `SnapshotKt.current` 1, `EnterExitTransitionModifierNode.measure-3p2s80s` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 8, `SkiaBackedCanvas.translate` 2, `SkiaParagraph.receiveLineMetrics` 1, `SnapshotStateObserver$ObservedScopeMap.recordRead` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `AlignmentLines.onAlignmentsChanged` 1, `SkiaBackedPaint.<init>` 1, `Transition.getCurrentState` 1, `SnapshotKt.current` 1, `EnterExitTransitionModifierNode.measure-3p2s80s` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 10, `TextFieldWithLineCountKt.TextFieldWithLineCount` 2, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1

### layout: to compact, 1st, first 0.5 s: 2 long frames, 19 readings

- by kind: measuring 12, drawing 5, composing 2
- innermost function (the code that ran): `ParagraphKt._nLayout` 8, `CanvasKt._nTranslate` 2, `Intrinsics.areEqual` 1, `AlignmentLines.onAlignmentsChanged` 1, `ParagraphKt._nGetLineMetrics` 1, `ClassLoader.defineClass0` 1, `SkiaBackedPaint.<init>` 1, `Transition.getCurrentState` 1, `SnapshotKt.current` 1, `EnterExitTransitionModifierNode.measure-3p2s80s` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 8, `SkiaBackedCanvas.translate` 2, `SkiaParagraph.receiveLineMetrics` 1, `SnapshotStateObserver$ObservedScopeMap.recordRead` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `AlignmentLines.onAlignmentsChanged` 1, `SkiaBackedPaint.<init>` 1, `Transition.getCurrentState` 1, `SnapshotKt.current` 1, `EnterExitTransitionModifierNode.measure-3p2s80s` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 10, `TextFieldWithLineCountKt.TextFieldWithLineCount` 2, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1

### layout: compact to both, 1st: 2 long frames, 18 readings

- by kind: measuring 7, drawing 6, composing 5
- innermost function (the code that ran): `ParagraphKt._nLayout` 6, `ParagraphKt._nGetLineMetrics` 2, `FontFamilyResolverImpl.resolve-DPcqOEQ` 1, `ColumnMeasurePolicy.measure-3p2s80s` 1, `SlotWriter.endGroup` 1, `ParagraphKt._nPaint` 1, `ManagedStringKt._nAppend` 1, `Cleaner.register` 1, `GapComposer.changed` 1, `CanvasKt._nDrawPath` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 6, `SkiaParagraph.receiveLineMetrics` 2, `SkiaBackedPath.synchronizeSkiaPathIfNeeded$ui_graphics` 1, `FontFamilyResolverImpl.resolve-DPcqOEQ` 1, `ColumnMeasurePolicy.measure-3p2s80s` 1, `SkiaParagraph.paint-LG529CI` 1, `SkiaBackedCanvas.drawPath` 1, `SlotWriter.endGroup` 1, `GapComposer.changed` 1, `PaneBlockControlsKt.PaneBlockFrame` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 5, `PaneBlockControlsKt.PaneBlockFrame` 3, `NoteeTitleKt.NoteeTitle` 2, `NoteeInlineStylesKt.NoteeInlineText` 1, `ComposableSingletons.lambda_1401484063` 1, `ActionBarKt.ActionBar` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `TextFieldWithLineCountKt.TextFieldWithLineCount` 1, `CompositionScreenKt.invoke` 1

### layout: compact to both, 1st, first 0.5 s: 2 long frames, 18 readings

- by kind: measuring 7, drawing 6, composing 5
- innermost function (the code that ran): `ParagraphKt._nLayout` 6, `ParagraphKt._nGetLineMetrics` 2, `FontFamilyResolverImpl.resolve-DPcqOEQ` 1, `ColumnMeasurePolicy.measure-3p2s80s` 1, `SlotWriter.endGroup` 1, `ParagraphKt._nPaint` 1, `ManagedStringKt._nAppend` 1, `Cleaner.register` 1, `GapComposer.changed` 1, `CanvasKt._nDrawPath` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 6, `SkiaParagraph.receiveLineMetrics` 2, `SkiaBackedPath.synchronizeSkiaPathIfNeeded$ui_graphics` 1, `FontFamilyResolverImpl.resolve-DPcqOEQ` 1, `ColumnMeasurePolicy.measure-3p2s80s` 1, `SkiaParagraph.paint-LG529CI` 1, `SkiaBackedCanvas.drawPath` 1, `SlotWriter.endGroup` 1, `GapComposer.changed` 1, `PaneBlockControlsKt.PaneBlockFrame` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 5, `PaneBlockControlsKt.PaneBlockFrame` 3, `NoteeTitleKt.NoteeTitle` 2, `NoteeInlineStylesKt.NoteeInlineText` 1, `ComposableSingletons.lambda_1401484063` 1, `ActionBarKt.ActionBar` 1, `TwoPaneLayout_desktopKt.TwoPaneLayout` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `TextFieldWithLineCountKt.TextFieldWithLineCount` 1, `CompositionScreenKt.invoke` 1

### layout: compact to both: 4 long frames, 28 readings

- by kind: measuring 12, drawing 10, composing 6
- innermost function (the code that ran): `ParagraphKt._nLayout` 14, `ParagraphBuilderKt._nBuild` 1, `SkiaBackedPaint_skikoKt.Paint` 1, `ParagraphBuilderKt._nMake` 1, `Unsafe.allocateInstance` 1, `CoroutineContext$Element$DefaultImpls.fold` 1, `CanvasKt._nSave` 1, `ParagraphBuilderKt._nAddText` 1, `ParagraphStyleKt._nSetTextStyle` 1, `DpCornerSize.toPx-TmRCtEA` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 14, `ParagraphBuilder.build` 3, `SkiaParagraph.receiveLineMetrics` 1, `NoteeItemMenuKt.ownMenuEntries` 1, `SkiaBackedCanvas.save` 1, `FlushCoroutineDispatcher.dispatch` 1, `DpCornerSize.toPx-TmRCtEA` 1, `SkiaBackedPaint_skikoKt.Paint` 1, `NodeCoordinator.updateLayerParameters` 1, `TextOverflow.box-impl` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 11, `TextFieldWithLineCountKt.TextFieldWithLineCount` 5, `NoteeTitleKt.NoteeTitle` 3, `PaneBlockControlsKt.PaneBlockFrame` 3, `CompositionScreenKt.invoke` 2, `NoteeItemMenuKt.ownMenuEntries` 1, `NoteeItemMenuKt.NoteeItemMenu` 1, `NoteeItemMenuKt.paneItemMenuEntries` 1, `CompositionScreenKt.NoteeCompositionItem` 1

### layout: compact to both, first 0.5 s: 4 long frames, 28 readings

- by kind: measuring 12, drawing 10, composing 6
- innermost function (the code that ran): `ParagraphKt._nLayout` 14, `ParagraphBuilderKt._nBuild` 1, `SkiaBackedPaint_skikoKt.Paint` 1, `ParagraphBuilderKt._nMake` 1, `Unsafe.allocateInstance` 1, `CoroutineContext$Element$DefaultImpls.fold` 1, `CanvasKt._nSave` 1, `ParagraphBuilderKt._nAddText` 1, `ParagraphStyleKt._nSetTextStyle` 1, `DpCornerSize.toPx-TmRCtEA` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 14, `ParagraphBuilder.build` 3, `SkiaParagraph.receiveLineMetrics` 1, `NoteeItemMenuKt.ownMenuEntries` 1, `SkiaBackedCanvas.save` 1, `FlushCoroutineDispatcher.dispatch` 1, `DpCornerSize.toPx-TmRCtEA` 1, `SkiaBackedPaint_skikoKt.Paint` 1, `NodeCoordinator.updateLayerParameters` 1, `TextOverflow.box-impl` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 11, `TextFieldWithLineCountKt.TextFieldWithLineCount` 5, `NoteeTitleKt.NoteeTitle` 3, `PaneBlockControlsKt.PaneBlockFrame` 3, `CompositionScreenKt.invoke` 2, `NoteeItemMenuKt.ownMenuEntries` 1, `NoteeItemMenuKt.NoteeItemMenu` 1, `NoteeItemMenuKt.paneItemMenuEntries` 1, `CompositionScreenKt.NoteeCompositionItem` 1

### table cell: 20 keys: 2 long frames, 5 readings

- by kind: measuring 3, drawing 1, composing 1
- innermost function (the code that ran): `ParagraphKt._nLayout` 1, `Intrinsics.areEqual` 1, `ParagraphKt._nUpdateForegroundPaint` 1, `ManagedStringKt._nMake` 1, `AbstractList.hashCode` 1
- innermost function of the app or of Compose: `TextAnnotatedStringElement.equals` 1, `ParagraphLayouter.layoutParagraph` 1, `LoadedFont.hashCode` 1, `ParagraphBuilder.updateForegroundPaint` 1, `ParagraphBuilder.build` 1
- functions of the app on the stack: `NoteeInlineStylesKt.NoteeInlineText` 1, `NoteeTableKt.measure-3p2s80s` 1, `NoteeItemMenuKt.NoteeItemMenu` 1, `CompositionScreenKt.NoteeCompositionItem` 1, `CompositionScreenKt.NoteeCompositionItemContent` 1, `CompositionScreenKt.invoke` 1, `NoteeTableKt.NoteeTable` 1, `PaneBlockControlsKt.PaneBlockFrame` 1, `NoteeItemMenuKt.PaneMenuBox` 1

### wheel: down to the end: 6 long frames, 89 readings

- by kind: input 63, composing 24, drawing 2
- innermost function (the code that ran): `LWCToolkit.isCapsLockOn` 63, `ClassLoader.defineClass1` 7, `ParagraphKt._nLayout` 2, `Inflater.inflateBytesBytes` 2, `IndicatorLineNode.<init>` 1, `OnPositionedDispatcher.dispatchHierarchy` 1, `Throwable.fillInStackTrace` 1, `LambdaForm$Name.<init>` 1, `Unsafe.allocateInstance` 1, `CombinedModifier.all` 1
- innermost function of the app or of Compose: `ComposeSceneMediator_desktopKt.getLockingKeyStateSafe` 63, `NoteePictureKt.NoteePicture$lambda$0` 5, `ParagraphLayouter.layoutParagraph` 2, `IndicatorLineNode.<init>` 1, `MutatorMutex.<init>` 1, `PaneGraphPanelKt.paneGraphMenuEntries` 1, `OnPositionedDispatcher.dispatchHierarchy` 1, `TextFieldKt$TextField$3.invoke` 1, `CombinedModifier.all` 1, `FlowLayoutKt.FlowRow$lambda$1$0` 1
- functions of the app on the stack: `PaneBlockControlsKt.PaneBlockFrame` 12, `CompositionScreenKt.invoke` 9, `NoteeItemMenuKt.NoteeItemMenu` 8, `CompositionScreenKt.NoteeCompositionItem` 8, `NoteeItemMenuKt.PaneMenuBox` 7, `CompositionScreenKt.NoteeCompositionItemContent` 7, `NoteePictureKt.NoteePicture` 5, `NoteeVariableKt.NoteeVariable` 4, `NoteeVariableKt.NoteeVariableInput` 4, `NoteeAttachmentKt.NoteeAttachment` 4

### wheel: back to the top: 1 long frames, 5 readings

- by kind: composing 4, other 1
- innermost function (the code that ran): `Intrinsics.areEqual` 1, `SlotWriter.insertSlots` 1, `Unsafe.allocateInstance` 1, `CombinedContext.fold` 1, `ParagraphBuilderKt._nAddText` 1
- innermost function of the app or of Compose: `AnimateAsStateKt$animateValueAsState$3$1.invokeSuspend` 1, `SlotWriter.insertSlots` 1, `ScopeMap.add-impl` 1, `PaneBlockControlsKt.inGutter-3ABfNKs` 1, `ParagraphBuilder.build` 1
- functions of the app on the stack: `CompositionScreenKt.invoke` 2, `NoteeTableKt.NoteeTable` 2, `NoteeTableKt.NoteeTableCells` 2, `NoteeTableKt.TableGridCell` 2, `PaneBlockControlsKt.PaneBlockFrame` 2, `NoteeTableMenusKt.tableColourEntry` 1, `NoteeItemMenuKt.NoteeItemMenu` 1, `CompositionScreenKt.NoteeCompositionItem` 1, `NoteeTableMenusKt.tableHeaderMenuEntries` 1, `NoteeItemMenuKt.PaneMenuBox` 1

### pointer: down the pane: 1 long frames, 2 readings

- by kind: input 1, composing 1
- innermost function (the code that ran): `AccessControlContext.combine` 1, `SnapshotStateMap.attemptUpdate` 1
- innermost function of the app or of Compose: `GlobalSnapshotManager$Registration._init_$lambda$0` 1, `SnapshotStateMap.attemptUpdate` 1
- functions of the app on the stack: 

### window: narrower: 13 long frames, 92 readings

- by kind: measuring 48, drawing 35, other 5, composing 4
- innermost function (the code that ran): `ParagraphKt._nLayout` 48, `Intrinsics.areEqual` 3, `ParagraphKt._nPaint` 3, `ParagraphKt._nGetLineMetrics` 3, `Cleaner.register` 2, `ParagraphBuilderKt._nAddText` 2, `PaintKt.Paint_nMake` 2, `CanvasKt._nTranslate` 2, `AccessController.getStackAccessControlContext` 2, `TextStyleKt._nSetColor` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 48, `ParagraphBuilder.build` 5, `TimedEventQueue.dispatchEvent` 4, `SkiaParagraph.receiveLineMetrics` 3, `SkiaParagraph.paint-LG529CI` 3, `SkiaBackedCanvas.translate` 2, `SnapshotStateObserver.observeReads` 2, `SkiaBackedPaint.<init>` 2, `ComputedStyle$Immutable.toSkTextStyle` 2, `FlushCoroutineDispatcher.dispatch` 2
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 48, `TextFieldWithLineCountKt.TextFieldWithLineCount` 15, `PaneBlockControlsKt.PaneBlockFrame` 9, `NoteeInlineStylesKt.NoteeInlineText` 2, `PaneRows.update` 1, `NoteeShownTextFieldKt.NoteeShownTextField` 1, `PaneRows.laidOut` 1, `PaneRows.listRows` 1

### window: wider: 8 long frames, 53 readings

- by kind: measuring 28, drawing 19, other 6
- innermost function (the code that ran): `ParagraphKt._nLayout` 29, `ParagraphBuilderKt._nAddText` 4, `ParagraphKt._nPaint` 2, `ParagraphKt._nGetLineMetrics` 2, `InsetsPaddingModifierNode.measure-3p2s80s` 1, `CanvasKt._nRestore` 1, `FontKt._nGetMetrics` 1, `ThreadMap.find` 1, `Cleaner.register` 1, `RenderNodeKt.RenderNode_nSetClip` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 29, `TimedEventQueue.dispatchEvent` 5, `ParagraphBuilder.build` 5, `SkiaParagraph.receiveLineMetrics` 3, `SkiaParagraph.paint-LG529CI` 2, `InsetsPaddingModifierNode.measure-3p2s80s` 1, `ThreadMap.find` 1, `SurfaceSkiaLayerComponent$hierarchyRoot$1.doLayout` 1, `LazyListMeasureKt.calculateItemsOffsets` 1, `SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt.ComputedStyle-JjAujRU$SkiaParagraph_skikoKt__ParagraphBuilder_skikoKt` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 26, `TextFieldWithLineCountKt.TextFieldWithLineCount` 12, `PaneBlockControlsKt.PaneBlockFrame` 3

### lock: opening, 1st: 3 long frames, 26 readings

- by kind: measuring 10, composing 8, drawing 6, other 2
- innermost function (the code that ran): `ParagraphKt._nLayout` 9, `Placeable$PlacementScope.handleMotionFrameOfReferencePlacement` 1, `Arrays.fill` 1, `LookaheadCapablePlaceable.layout` 1, `GapPending.updateNodeCount` 1, `Oklab.xyzaToColor-JlNiLsg$ui_graphics` 1, `MultiParagraph.<init>` 1, `Intrinsics.areEqual` 1, `RandomAccessFile.seek0` 1, `ThreadMap.find` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 9, `Placeable$PlacementScope.handleMotionFrameOfReferencePlacement` 1, `SkiaParagraph.receiveLineMetrics` 1, `LookaheadCapablePlaceable.layout` 1, `GapPending.updateNodeCount` 1, `Oklab.xyzaToColor-JlNiLsg$ui_graphics` 1, `MultiParagraph.<init>` 1, `Animatable.clampToBounds` 1, `ThreadMap.find` 1, `NodeCoordinator.setMeasureResult$ui` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 8, `PaneBlockControlsKt.PaneBlockFrame` 3, `TwoPaneLayout_desktopKt.TwoPaneLayout` 2, `NoteeShownTextFieldKt.NoteeShownTextField` 2, `TextFieldWithLineCountKt.TextFieldWithLineCount` 2, `NoteeInlineStylesKt.NoteeInlineText` 2, `NoteeMainScreenKt.NoteeMainScreen` 2, `WindowControlButtonKt.WindowControlButton-1Kfb2uI` 1, `ComposableSingletons.lambda__835228117` 1, `NoteeItemMenuKt.NoteeItemMenu` 1

### lock: opening, 1st, first 0.5 s: 3 long frames, 26 readings

- by kind: measuring 10, composing 8, drawing 6, other 2
- innermost function (the code that ran): `ParagraphKt._nLayout` 9, `Placeable$PlacementScope.handleMotionFrameOfReferencePlacement` 1, `Arrays.fill` 1, `LookaheadCapablePlaceable.layout` 1, `GapPending.updateNodeCount` 1, `Oklab.xyzaToColor-JlNiLsg$ui_graphics` 1, `MultiParagraph.<init>` 1, `Intrinsics.areEqual` 1, `RandomAccessFile.seek0` 1, `ThreadMap.find` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 9, `Placeable$PlacementScope.handleMotionFrameOfReferencePlacement` 1, `SkiaParagraph.receiveLineMetrics` 1, `LookaheadCapablePlaceable.layout` 1, `GapPending.updateNodeCount` 1, `Oklab.xyzaToColor-JlNiLsg$ui_graphics` 1, `MultiParagraph.<init>` 1, `Animatable.clampToBounds` 1, `ThreadMap.find` 1, `NodeCoordinator.setMeasureResult$ui` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 8, `PaneBlockControlsKt.PaneBlockFrame` 3, `TwoPaneLayout_desktopKt.TwoPaneLayout` 2, `NoteeShownTextFieldKt.NoteeShownTextField` 2, `TextFieldWithLineCountKt.TextFieldWithLineCount` 2, `NoteeInlineStylesKt.NoteeInlineText` 2, `NoteeMainScreenKt.NoteeMainScreen` 2, `WindowControlButtonKt.WindowControlButton-1Kfb2uI` 1, `ComposableSingletons.lambda__835228117` 1, `NoteeItemMenuKt.NoteeItemMenu` 1

### lock: opening: 4 long frames, 38 readings

- by kind: composing 16, measuring 13, drawing 7, other 2
- innermost function (the code that ran): `ParagraphKt._nLayout` 9, `Cleaner.register` 2, `Intrinsics.areEqual` 2, `ManagedStringKt._nAppend` 2, `AccessController.getStackAccessControlContext` 2, `GapPending.updateNodeCount` 1, `AtomicLongFieldUpdater$CASUpdater.getAndIncrement` 1, `ParagraphBuilderKt._nMake` 1, `ParagraphBuilderKt._nAddText` 1, `ComputedStyle$Mutable.toImmutable` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 9, `ParagraphBuilder.build` 4, `SkiaBackedPaint.<init>` 2, `FlushCoroutineDispatcher.dispatch` 2, `SkiaParagraph.receiveLineMetrics` 1, `MultiParagraphKt.findParagraphByIndex` 1, `GapPending.updateNodeCount` 1, `AnimateAsStateKt$animateValueAsState$3$1.invokeSuspend` 1, `SnapshotStateObserver$ObservedScopeMap.clearScopeObservations` 1, `ComputedStyle$Mutable.toImmutable` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 13, `TextFieldWithLineCountKt.TextFieldWithLineCount` 7, `PaneBlockControlsKt.PaneBlockFrame` 5, `NoteeItemMenuKt.NoteeItemMenu` 3, `TwoPaneLayout_desktopKt.TwoPaneLayout` 3, `CompositionScreenKt.invoke` 3, `NoteeItemMenuKt.PaneMenuBox` 3, `CompositionScreenKt.NoteeCompositionItemContent` 3, `CompositionScreenKt.NoteeCompositionItem` 3, `NavHostKt.AppNavigation` 3

### lock: opening, first 0.5 s: 4 long frames, 38 readings

- by kind: composing 16, measuring 13, drawing 7, other 2
- innermost function (the code that ran): `ParagraphKt._nLayout` 9, `Cleaner.register` 2, `Intrinsics.areEqual` 2, `ManagedStringKt._nAppend` 2, `AccessController.getStackAccessControlContext` 2, `GapPending.updateNodeCount` 1, `AtomicLongFieldUpdater$CASUpdater.getAndIncrement` 1, `ParagraphBuilderKt._nMake` 1, `ParagraphBuilderKt._nAddText` 1, `ComputedStyle$Mutable.toImmutable` 1
- innermost function of the app or of Compose: `ParagraphLayouter.layoutParagraph` 9, `ParagraphBuilder.build` 4, `SkiaBackedPaint.<init>` 2, `FlushCoroutineDispatcher.dispatch` 2, `SkiaParagraph.receiveLineMetrics` 1, `MultiParagraphKt.findParagraphByIndex` 1, `GapPending.updateNodeCount` 1, `AnimateAsStateKt$animateValueAsState$3$1.invokeSuspend` 1, `SnapshotStateObserver$ObservedScopeMap.clearScopeObservations` 1, `ComputedStyle$Mutable.toImmutable` 1
- functions of the app on the stack: `NoteeMainScreenKt.hiddenWhile` 13, `TextFieldWithLineCountKt.TextFieldWithLineCount` 7, `PaneBlockControlsKt.PaneBlockFrame` 5, `NoteeItemMenuKt.NoteeItemMenu` 3, `TwoPaneLayout_desktopKt.TwoPaneLayout` 3, `CompositionScreenKt.invoke` 3, `NoteeItemMenuKt.PaneMenuBox` 3, `CompositionScreenKt.NoteeCompositionItemContent` 3, `CompositionScreenKt.NoteeCompositionItem` 3, `NavHostKt.AppNavigation` 3

## The garbage collector, each run

- run-1: 101 collections during the session, 628.0 ms in all, the longest 67.0 ms (G1 Young Generation: 72, the longest 31.0 ms, G1 Concurrent GC: 24, the longest 5.0 ms, G1 Old Generation: 5, the longest 67.0 ms).
- run-2: 82 collections during the session, 593.0 ms in all, the longest 86.0 ms (G1 Young Generation: 65, the longest 11.0 ms, G1 Concurrent GC: 12, the longest 7.0 ms, G1 Old Generation: 5, the longest 86.0 ms).
- run-3: 92 collections during the session, 518.0 ms in all, the longest 53.0 ms (G1 Young Generation: 65, the longest 16.0 ms, G1 Concurrent GC: 22, the longest 6.0 ms, G1 Old Generation: 5, the longest 53.0 ms).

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
- heap after the session: 115 MB used of 152 MB committed, at most 9216 MB
