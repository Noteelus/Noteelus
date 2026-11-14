# The bottom of the note screen on a phone: the strip under the bar, then tightened

**Status: built on 14 November 2026, Android only, for the owner to see on his Pixel 6a.** Pictures in `android-bottom-band/`: `before-*` and `after-*` are the strip's first work of 13 November; `tight-before-*` and `tight-after-*` are this one's, all taken on the emulator (`Small_Phone_API_35`, 720 by 1280 at 320 dpi, so 2 px to the dp), never on the real phone.

## What was there, and what he said

On 13 November the strip the phone keeps under the app for its navigation bar (24 dp with gestures, on the emulator and on the Pixel) was painted in the bottom bar's own colour, with Android's handle floating in it, instead of showing a light band hanging under the dark bar (`NavigationBarBackdrop`, `BehindTheNavigationBar`; the pictures `before-*` and `after-*`). The bar still sat above that strip, so the bottom of the note screen took the bar (50 dp) and the whole strip.

The owner, 14 November, seeing the app on the Pixel: the bottom of the note screen takes too much height. Two ways were offered: **tighten it** (the bar slides down into the strip, the handle sitting in the bar's own bottom margin) or **hide the handle altogether** (a full screen, the handle shown only on a swipe from the edge). **He chose to tighten: « essaye de resserrer ».** Full screen was offered and not chosen; nothing of it is built.

## What it does now

With gesture navigation only, the bar's bottom edge goes down to the handle's top. The strip of marks above the bar when the editor shows, the editor or the rendered pane above it, all move with it: the note is that much taller. The pill keeps as much room under it (4 dp, the bar's own padding) as it has above it, and the handle is never drawn over a control (`tight-before-note-light-gesture.png`, `tight-after-note-light-gesture.png`, and the same for the pane, light and dark).

| strip under the bar | height won by the note |
|---|---|
| 14 dp or less | 0 |
| 16 dp | 2 dp |
| **24 dp (the emulator, measured; the Pixel too)** | **10 dp**: a little under half of the strip (he had been told about a third) |
| 32 dp | 14 dp |
| 48 dp | 22 dp |

The 32 and 48 dp rows are a rule, not a measurement: the handle's top is taken as 14 dp up, or the middle of a taller strip plus 2 dp, whichever is higher, so that it never lies under the bar. Only the 24 dp strip was seen.

- **How gestures are told from three buttons: the system says it.** `WindowInsets.tappableElement` has no bottom inset with gestures and one with three buttons (measured on the emulator: 0 and 96 px). The strip's height is never used for it: a gesture bar and a button bar can be as tall. With three buttons, no strip, or the keyboard open, the bar does not move.
- **Where the handle is.** It is drawn by the system, anchored to the screen's bottom edge, 4 dp thick. On the emulator its top is 14 dp above the edge (rows 1252 to 1259 of 1280 px; its middle 12 dp). On the owner's Pixel, read from its own picture of 14 November (`docs/design/pixel-pass-14-nov/02-explorer.png`, 1080 by 2400 at 2.625 px to the dp): a strip of 63 px (24 dp), the handle on rows 2364 to 2373, its top 13.7 dp above the edge, its middle 11.8 dp (not the 10 dp that had been said). `HandleTop` is 14 dp, so the margin under the pill is 4 dp on the emulator and about 4.3 dp on the Pixel, as above the pill. If it looks tight or loose on his phone, `HandleTop` is the one number to change.
- **The keyboard.** The bar's bottom edge is at the higher of the keyboard's top and the handle's top, frame by frame: the bar rides the keyboard as it rises and comes back down to the handle as it falls, with no jump. Read from the emulator's own frames while a keyboard opened and closed (strip 48 px; keyboard 22, 130, 257, ... 598, then 340, 194, ..., 33, 22, 13, ..., 0): the bar's bottom was at the keyboard's top at every frame past the handle, and 28 px up (the handle's top) before. With the keyboard open the picture is as it was: 0 pixels differ in the bar and in the keyboard (`tight-before-note-light-keyboard.png` and `tight-after-note-light-keyboard.png`; only the text above and the undo arrows differ).
- **A press on the bar's lowest row is a click; Android's swipe up from the bottom edge still goes home.** The bar's lowest rows are now inside the system's gesture zone. The orange button's last row (row 1214) and the pill's last row (row 1243) both took a tap: the view switched, the drawer opened. A swipe that starts over the pill, a long one or a short flick, gave the activity a DOWN, a MOVE and then **ACTION_CANCEL** while the launcher came up: a cancelled touch, never a click (read from the activity's touch events on a build that logged them; the last build was checked by what it did). Back in the app nothing was pressed (`tight-after-swipe-home.png`, `tight-after-swipe-back-in-app.png`).
- **Réglages, over the bar, leaves the strip its own colour** (`BehindTheNavigationBar`, layer 1, unchanged): while it is open the bar is up at once and the drawer, closing behind it, goes down no further than the screens (opened from the explorer's gear, nothing of either shows in the strip under it; `BarSlideTest` with the clock stopped), and the bar slides down again over 180 ms when Réglages leaves. The picture of Réglages is the same pixel for pixel as before (`tight-before-settings-light.png` and `tight-after-settings-light.png`: 0 pixels differ).
- **The explorer (the drawer) now reaches the screen's bottom edge, which also fixes what the owner's Pixel showed.** On the real phone with the explorer open (build 86dff911, light theme, found by the coordinator's pass of 14 November) the strip under the handle turned light across the whole width, even under the part of the dark bar that stays visible, dimmed, at the right of the drawer: a light strip under a dark bar again. The strip was given the window's colour as one block. Now the drawer's panel and its scrim, which are layers over the bar, reach down over the strip themselves: the strip stays the bar's colour (dimmed by the scrim where the bar shows) and is the panel's own colour under the panel, and the system's icons are drawn for the colour they are over (the handle is dark on the light panel, light on the dark one). What the drawer shows (the explorer's list, its buttons) ends where it did. The same with three buttons: the one place where three buttons are not as before, on purpose (the drawer now goes down under the buttons; `tight-after-explorer-light-threebutton.png`). A dialog opened over the explorer dims all of it alike. Pictures: `tight-before-explorer-light.png`, `tight-after-explorer-light.png`, the same in dark, `tight-after-explorer-light-threebutton.png`, `tight-before-dialog-explorer-light.png`, `tight-after-dialog-explorer-light.png`, the same in dark.
- **Unchanged, compared:** three buttons, the rendered pane and the editor below its first lines (`tight-before-pane-light-threebutton.png` against `tight-after-...`: 0 pixels differ; the editor: 0 below the text lines); the graph sheet (a popup over the note: 0 pixels differ above the bar, `tight-before-graph-sheet-light.png`, `tight-after-graph-sheet-light.png`). The lock screen composes none of this (the lock replaces the screens) and was not drawn again.

## How it is built

One place computes how far the bar may slide: `barSlide(navigationBottom, tappableBottom, imeBottom)` in `ui/theme/NavigationBarBackdrop.kt`, a pure function over dp (`BarSlideTest`). The backdrop, which already holds the strip's insets for its colour, also holds the tappable and keyboard insets that the activity gives it (`MainActivity`). Three small layout modifiers use it (`TwoPaneLayout.android.kt`):

- `reachingTheBottomEdge` on the drawer's container: it measures taller by the part of the strip no keyboard covers and reports its old size, so the drawer, its scrim and its panel go down to the screen's bottom edge; the clip that keeps the closed drawer out of a phone's cutout comes after it;
- `clearOfTheBottomEdge` on what the drawer shows: it ends where it did;
- `slidingIntoTheNavigationStrip` on the screen's column: it ends above the strip, less how far the bar may slide (the bar hangs over the strip), and is up while Réglages holds the strip (which also stops the drawer's reach).

The window's own padding is untouched, so nothing else moves. Only the layout reads the insets: the keyboard's frames compose nothing again. Desktop and iOS have no backdrop and the modifiers do nothing there.

## Left, and for the owner

- Never seen on the real Pixel 6a (a rule of this work, the emulator stood in; the handle's place there was read from main's picture of it): the margin under the pill and the explorer with the handle over the panel are the first things to look at.
- Other makers' gesture bars were never tried (the 32 and 48 dp rows above).
- Hiding the handle altogether (full screen) stays possible if he prefers it: the note would take the whole strip, and the handle would show only on a swipe from the edge.
