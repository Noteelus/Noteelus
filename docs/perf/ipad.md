# The iPad pass: scrolling, the changes of view and the bar, measured

Measured on 24 December on the iPad simulator (iPad Pro 11-inch, a release build, the Mac sending
the gestures), on the long demo note « Syntaxe en un coup d'œil » (286 lines) with the editor and
the note side by side. The simulator runs on the Mac's processor: its times compare one build with
another and do not say what an iPad gives.

## Measure it

    # the app as it ships, for the simulator (about twelve minutes the first time)
    source tools/jdk21.sh
    xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Release \
        -sdk iphonesimulator -destination "platform=iOS Simulator,name=iPad Pro 11-inch (M5)" \
        -derivedDataPath "$PWD/build/ios.noindex/DerivedData-simrel" ARCHS=arm64 CODE_SIGNING_ALLOWED=NO build
    xcrun simctl install <simulator> build/ios.noindex/DerivedData-simrel/Build/Products/Release-iphonesimulator/Noteelus.app
    xcrun simctl launch <simulator> com.melanoxy.noteelus.Noteelus

    # record while the gestures are made, then read
    xcrun xctrace record --template 'Time Profiler' --device <simulator> --attach Noteelus \
        --time-limit 60s --output run.trace
    xcrun xctrace export --input run.trace \
        --xpath '/trace-toc/run[@number="1"]/data/table[@schema="time-profile"][1]' > run.xml
    tools/ios/trace-report.py run.xml              # one line per burst of work
    tools/ios/trace-report.py run.xml 34.5 36.5    # who had text built between these seconds

What goes wrong:

- `--attach <pid>` does not find a simulator's app: name the simulator with `--device` and the app by its name.
- The export of a recording that has just ended comes out empty: wait a few seconds and export again.
- A debug build measures the debug build. Kotlin/Native without optimisation is several times slower.
- Reading the screen through accessibility (a screen reader, or a tool that reads the screen's
  elements or waits for the screen to settle after a gesture) makes Compose keep its accessibility
  tree in step from then on: a line `screen reader sync` in the report, a fifth to a third of the
  work, which an iPad without VoiceOver does not have. Restart the app, send gestures by their
  coordinates, look with plain screenshots between gestures only, and check the report has no such line.
- Gestures sent at the same moment overlap: one after the other, two seconds apart for a change of view.

## What was found

**Scrolling threw an exception on every frame.** The fade of a scrollbar (`rememberAutoHideScrollbarAlpha`:
the editor's, the note's, the explorer's) restarted its coroutine on every step of a scroll: an
animation cancelled, so an exception thrown and unwound, which Kotlin/Native pays dearly, and the
view that holds the bar composed again. Over two flings of the note and two of the editor: 693 ms
of exceptions and 519 ms of recomposition, of 2.6 s of work. Now one loop for the life of the bar,
fed by a channel: 121 ms of exceptions, 189 ms of recomposition, 1.4 s of work (45 % less). No
frame was lost before or after: the gain is processor time and battery.

**The note's scrollbar summed the heights of all its items some ten times a frame.**
`PaneScrollbarAdapter.contentSize` and the heights before the first item shown: 127 ms over the two
flings of the note. Kept for one layout of one note now: 15 ms.

**A change of view and the bar lose frames on a long note, and that is still so.** Before any change:

| gesture | busy | frames lost |
|---|---|---|
| both to the note alone | 42 % | about 4 of 35 |
| the note alone to both | 66 % | about 17 of 35 |
| both to the editor alone | 75 % | about 20 of 35 |
| the editor alone to both | 73 % | about 15 of 29 |
| the bar dragged for 1.6 s | 77 % | about 59 of 95, the longest stretch 88 ms |
| the note edge to edge | 33 % | about 5 of 35 |

Two thirds of that work is the editor's text built again: 829 ms of the 1236 ms of the drag. On the
short demo note (52 lines) the same gestures lose 1 to 4 frames.

Why, read in Compose 1.12.2's source (`ui-text`, `skikoMain` and `nativeMain`):

1. Each new width of the editor is a new paragraph, and each paragraph with coloured spans is built
   twice: once when it is measured, once at its first paint. The paint asks for the `Fill` draw
   style and a colour, the builder was made with none, and with any span in the text that
   difference rebuilds the whole paragraph (`ParagraphLayouter.setDrawStyle`, `setColor`). Nothing
   an app passes avoids it.
2. A build asks a process-wide cache for the Skia style of every span's start and end, and on iOS
   that cache walks all its entries on every question (`WeakKeysCache.getOrPut` in `Cache.native.kt`).
   So a build costs the spans of the text times the styles alive in the app: 4 to 5 ms for the long
   note when the app has just opened, 10 to 12 ms once both panes have shown.
3. A note with a table wider than the editor shows another text at each column of width (the table
   is cut to the width): then the text itself is new, and the paragraph's measures with it.

Two things were tried and taken back, for no gain on these measures: the editor's text measured in
whole columns of its font (the long demo note has wide tables, so each column is a new text
anyway; and a strip narrower than a column at the right edge no longer took a tap), and the panes'
handle no longer restarting its spring when the width changes without moving its place.

**The text is now laid out for the width its pane is going to** (the owner's choice: « Vues mises
en page à l'arrivée, barre par paliers »). A change of view knows where it goes: each pane lays its
content out once for the arrival width, and the card's edge passes over it (`PaneAhead`,
`Modifier.laidOutForWhereThePaneGoes`; a pane that leaves keeps the layout it had). Under a finger
the text is laid out again only every 8 columns of the editor's font and every 24 dp of the note.

Measured on films of the simulator's screen (`xcrun simctl io <simulator> recordVideo --codec h264
--force x.mov`, which holds one image per change of the screen; the images counted between the
first and the last change of a gesture), long demo note, panel docked, dark theme, release build:

| Gesture | Before: time, images drawn of those due | After |
|---|---|---|
| both panes to the note alone | 547 ms, 29 of 34 | 358 ms, 20 of 22 |
| the note alone to both panes | 720 ms, 20 of 44, longest wait 123 ms | 285 ms, 15 of 18, longest wait 38 ms |
| both panes to the editor alone | 853 ms, 26 of 52 | 490 ms, 18 of 30 |
| the editor alone to both panes | 440 ms, 12 of 27 | 320 ms, 20 of 20 |
| the bar dragged across (two drags) | 38 of 116, then 20 of 131 | 75 of 115, then 74 of 112 |

Still there, seen in a trace of the new build: 34 to 47 ms of a change of view go to
`CancellationException`s, one per flow a pane was collecting when it leaves the composition
(Kotlin/Native captures a stack for each). Not changed.

## On the iPad itself

Only what needs no gesture, the same day, on the owner's iPad over the cable (release builds, the
app started cold by `xcrun xctrace record --template 'App Launch' --device <the iPad's name>
--launch -- com.melanoxy.noteelus.Noteelus`): the first frame
comes 163 to 206 ms after the launch, 1.0.283 no slower than 1.0.282, and an `Animation Hitches`
recording of the app at rest shows no frame drawn. Gestures on a real iPad are the owner's to make:
`xcrun xctrace record --template 'Animation Hitches' --device <the iPad's name> --attach Noteelus`
while he makes them gives the frames really lost there.

## What the simulator does not say

- The iPad's own times: its processor, its 120 Hz screen if it has one, its memory.
- Typing, the turns of the tablet and the on-screen keyboard were not measured in this pass.
- The gestures are synthetic: a finger does not move at a constant speed.
