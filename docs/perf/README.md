# The perf run: the real window, measured

The iPad and the iPhone have no such run: how their app is measured on the simulator, and what
the pass of 24 December found, is in [ipad.md](ipad.md).

`Noteelus --perf-run [report.md]` opens the app's real window on the Mac, on the demo notes of a
temporary folder (Drive off, keys and lock in memory: the real notes, Drive and the keychain are
never reached), plays a scripted session of about two minutes and writes a report. The window
shows above the others and does not take the keys from the app in front; nothing moves the
pointer: the gestures are events posted to the window's own queue. The folder is deleted at the end.

## Run it

    tools/perf-run.sh                     # builds the app as the .pkg ships it, runs 3 times
    tools/perf-run.sh build/perf 1        # one run
    tools/perf-run.sh build/perf 1 explorer,layouts   # only these groups of steps, in seconds
    NOTEELUS_PERF_NO_BUILD=1 tools/perf-run.sh   # the app built last

The app itself: `Noteelus --perf-run report.md --only explorer`. The groups are idle, explorer,
settings, menus, notes, layouts, typing, scroll, pointer, drag, resize and lock; the start is
always measured. Check a fix with its own groups, once;
run the whole session three times only for a before and an after.

It must be the packaged app: ProGuard and the small Java runtime change the timing. Let the Mac be
quiet meanwhile (no build, no video). The reports go to `build/perf`: `run-N.md` for each run, with
where its long frames went, and `summary.md`, the median of the runs. `docs/perf/before.md` and
`docs/perf/after.md` are two such summaries, before and after the work of 12 November, with the
first run's details.

For the script itself: `-Dnoteelus.perf.dump=file` writes what the window shows (its semantics), and
`-Dnoteelus.perf.window=1200x800` sizes the window (it takes the whole screen by default), all
through `JAVA_TOOL_OPTIONS`.

## Read it

One line per step; a step that runs several times (twenty openings of the explorer) is one line
over all of them, and its first time is a line of its own (`, 1st`), since a first time loads
classes and composes from nothing. A step that animates also has a line for its first half
second (`, first 0.5 s`): what the eye sees move, without the tail of a spring.

- **frames**: the frames the window really drew (Skiko's render callback). An idle window draws
  none: the `idle, 3 s` line must stay near 0.
- **frame median, p90, p99, worst**: how long the user waited for each frame: since the frame
  before it, or since the input that asked for it, without the main thread's quiet spells over
  50 ms. On the owner's 120 Hz screen a frame on time is 8.3 ms.
- **missed a refresh**: frames over one and a half refresh (12.5 ms at 120 Hz): each one is a
  frame shown twice, a small judder. **> 16.7 ms** and **> 33 ms**: those a 60 Hz screen would
  show twice, or more.
- **drawing**: Compose's own work in the frame (composing, laying out, drawing), on the main thread.
- **input to frame**: from the click (or key) reaching the window to the first frame after it.
- **lasts**: from the click to the last frame of the step: an animation's length, its tail included.
- **main thread busy**: the time the main thread ran events during the step, each time it ran.
- **GC**: the collector's pauses during the step; a pause stops every frame.

Then, for each step with frames over 20 ms, where the main thread was during them: its stack,
read every 2 ms by a watchdog thread, by kind of work (composing, measuring, drawing, input), by
the innermost function, by the innermost function of the app or of Compose, and by each function of
the app on the stack.

## What it cannot see

- The pointer's own latency and macOS's window server: a frame is counted once Compose has drawn
  it and Skiko handed it on, not when the screen shows it.
- Another app loading the Mac, or the first launch after an update, when macOS checks the app.
- The owner's real notes and window: the run uses the demo notes in a window the size of the
  screen.
- The watchdog's own reading of the stack stops the main thread a few microseconds every 2 ms
  while it works: the times are a little slower than the app's.
