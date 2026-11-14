# Pictures, gifs and videos opened large; their own proportions; the pill of the sizes

**Status: built on 13–14 November 2026. His two choices of 14 November are applied: the large view's backdrop is the theme's own (« 3-b »), and on a phone a tap shows the picture's controls with an « Agrandir » button among them that opens it large (« 4-b »).** His words, 13 November: « sur les images / gif / video un simple click devrait permettre d'ouvrir en grand l'image, pour le double click c'est bien le zoom mais on devrait pouvoir aussi respecter le ratio naturel du fichier aussi », then « parfois le menu se place mal aussi » with a screenshot of the size pill floating right of a gallery.

## What the pointer and a finger did, and what they do now

| | before | now |
|---|---|---|
| click on a picture alone, mouse (read-only included) | nothing (its `clickable` was wired to nothing) | **opens it large, at once** |
| click on a tile of a mosaic, mouse | nothing | **opens it large, 300 ms later** (the double click's time) |
| double click on a tile of a mosaic | « Cadrer » (framing in the tile) | the same, and never opens the large view |
| double click on a picture alone, a gif alone, a video | nothing | the first click opens the large view (no framing there) |
| click on a gif | nothing; its round button plays and pauses | opens it large; its button is unchanged |
| click on a video's poster | nothing, but on the round mark in its middle (shown under the mouse), which plays in place | **opens it large**; the round mark and the bar's ▶ still play in place |
| right click, the « ··· » | the picture's menu | unchanged |
| a finger's tap on a picture (14 November, « 4-b ») | selects its block, its controls show | **as before** (the lot of 13 November opened it large instead): selects its block and shows its controls, the new round « Agrandir » button among them; it opens nothing |
| a finger's tap on « Agrandir » | none | **opens it large**; Back closes it and the block is still selected, its controls there |
| a finger's tap in a note that cannot change | nothing | nothing is selected there, so the tap shows « Agrandir » for 3 s, as it shows a gif's button; the button opens it |
| a mouse over a picture | its « ··· », its pill and its grip | the same, and **no « Agrandir »**: the click opens it, and a button beside a click would say the same thing twice (the screen readers keep a click action on the picture) |
| a finger's double tap on a tile | « Cadrer » | unchanged, never opens the large view |
| a finger's long press | the picture's menu (or a move if the finger moves) | unchanged |
| a press on the grip, the pill, the « ··· », a gif's button | theirs | theirs: a click on them opens nothing |

**Whose pane it is.** A finger's pane is the phone's, or the one a test draws as such (`isTouch` of the pane, which `CompositionScreen` now provides to all it holds, so a note that cannot change reads it too): there a tap is the selection's, and only the button opens. A mouse's pane (the Mac, Windows) opens on a click, as below. A finger on a mouse's pane (a Windows touch screen) is a click.

**Telling a click from a double click.** One reader on each picture, after what is inside it has taken its clicks (the « ··· », a gif's button, the grip, a video's mark), decides. A click is a press of the main button, or a finger, that lifts where it went down before a long press. Where a double click means something (a tile of a mosaic in a note that can change), the click waits the double-click time Compose gives (`doubleTapTimeoutMillis`, the same the framing reads): **300 ms** on the Mac and on Windows (Compose's desktop default, read in its code, with 500 ms for a long press), and on Android the system's double-tap time (`ViewConfiguration.getDoubleTapTimeout()`, 300 ms in Android's sources); a second press in that time cancels it, and the second release frames the tile. Everywhere else a click opens at once. Opening at once and letting the second click take over was ruled out: the large view covers the tile, so the second click could never reach the framing.

**A video.** A click anywhere on its poster opens it large; the round mark in its middle and the bar's ▶ play it in place, as before. In the large view a click on the video plays or pauses it; the large view pauses the video it leaves (for the next one, or closed). It does not start a video by itself.

## The large view

![](pictures-large/large-landscape-first-light.png)

- **Over the whole window** (on a phone the whole screen, under its bars): the theme's own backdrop (the paper of the light theme, the graphite of the dark one), the file whole at its own proportions (its turn applied, its crop not: the large view shows the file), as large as fits, its legend (the embed's text) under it.
- **The note's pictures, gifs and videos in their order**, those of a gallery one by one, those of a closed section too. « 2 / 5 » at the top left; ← and → (the keys or the round arrows at the sides; a finger swipes) go to the one before and after; no arrow before the first nor after the last.
- **Closing**: Esc, Back, the round × at the top right, a click beside the picture (the backdrop, up to the window's edges), a finger's swipe down.
- **A picture zooms**: the wheel and a pinch around the pointer, from its fit to four times its 100 %; a drag moves it once zoomed (a finger swipes only at the fit). A double click goes from the fit to its 100 % (one pixel of the file to a pixel of the screen, the file read at its own size, up to 4096 pixels a side) and back. A gif zooms as a picture.
- **A gif** plays there if « Animer les GIF » allows it, with its round button under the pointer; the pane's gifs under the view are closed meanwhile, as off the screen.
- **A video** shows its first picture with a round ▶, then plays there; under it a bar of the large view's look: ▶ or ❚❚, where it is and its length, and the system's player. One `video.Picture` at a time: the pane's card shows its first picture while the large view shows its video (on Android the surface goes to the view that shows it last, and a view that goes no longer takes it from the other).
- **It writes nothing**: the note's text is byte for byte the same after opening and closing it (tested).
- **It closes** at the app lock (it lives in the pane, under the lock: nothing of it is composed behind the lock screen, and it does not come back after the unlock), at the lock of any encrypted container (before its key goes), when another note opens, and when the note no longer holds what it shows. On a phone its window is kept secure while the app's is.
- **A read-only note** (of a newer Notee) opens it too, at once (no framing there).
- **Nothing is composed while it is closed**: an `if` in the pane, no composable per picture (`AppWorkMeasureTest`).

| | light | dark |
|---|---|---|
| a landscape, the first: no ← | ![](pictures-large/large-landscape-first-light.png) | ![](pictures-large/large-landscape-first-dark.png) |
| a portrait | ![](pictures-large/large-portrait-light.png) | ![](pictures-large/large-portrait-dark.png) |
| a gif, under the pointer | ![](pictures-large/large-gif-light.png) | ![](pictures-large/large-gif-dark.png) |
| a video, the last: no → | ![](pictures-large/large-video-last-light.png) | ![](pictures-large/large-video-last-dark.png) |
| a phone, a landscape | ![](pictures-large/large-phone-landscape-light.png) | ![](pictures-large/large-phone-landscape-dark.png) |
| a phone, a portrait | ![](pictures-large/large-phone-portrait-light.png) | ![](pictures-large/large-phone-portrait-dark.png) |
| a phone, a video | ![](pictures-large/large-phone-video-light.png) | ![](pictures-large/large-phone-video-dark.png) |

**The look** (his choice of 14 November, « 3-b »: the theme's own backdrop, over the near-black scrim the lot of 13 November had built; the scrim, its glass controls and the `NoteeLargeLook` switch are gone): the backdrop is the theme's `windowBg`, so the large view is a page of the app in the theme it is in; **the round controls are the pane's own** (the card's colour with a soft rim and a soft shadow, the accent under the pointer): the close ×, and the two arrows on a mouse's pane; « 2 / 5 » is in the muted text colour and the legend in the text colour; a video's bar is a card with the soft rim. None of the controls is ever over the picture at its fit (they stand in the band above and in the side margins), and when it is zoomed they carry their own card and shadow, so they read over any picture's edge. **A white picture on the light backdrop** reads as a picture by a soft shadow and a hairline inside its edge (1 dp however far it is zoomed, drawn only once the picture's proportions are known): ![](pictures-large/large-white-light.png) ![](pictures-large/large-white-dark.png) On Android the system bars' icons follow the backdrop (dark on the light one).

**On the emulator** (Android 15, `Small_Phone_API_35`, « Lisbonne : le programme », 14 November): a tap on the first picture shows its controls and opens nothing, the « Agrandir » button left of the « ··· »; its tap opens it over the whole screen, on the theme's backdrop, under the system's bars; Back closes it and the controls are still there; a tap on the tram gif shows its pause, « Agrandir » and « ··· » and the tram still moves. ![](pictures-large/android/android-tap-shows-controls.png) ![](pictures-large/android/android-button-opens-large.png) ![](pictures-large/android/android-gif-tap-shows-controls.png)

## On a phone: the controls, and « Agrandir »

A tap on a picture, a gif or a video's picture selects its block and shows what it showed before the lot of 13 November: the « ··· » at the top right, the grip at the bottom right and the pill of the sizes with it, a gif's play and pause at the top left. **The new button is the same round control as the « ··· »** (a disc of 32 dp in a target of 44 dp, the card's colour with a soft rim, lit while it is held; its icon is Tabler's arrows-diagonal, added to the app's `ActionbarIconPack`, since the pack's `FullWindow` already means « full window, in the system's player » on a video's bar), named « Agrandir » (« Open large » in English) for the screen readers. It shows and goes with the « ··· » of the same tile (a mosaic shows the tapped tile's), and a double tap and a long press are unchanged.

**Where it sits**: on the **top row, just left of the « ··· »** (a disc of 32 dp 8 dp from the edges, the « ··· »'s disc 44 dp from it, so that their two targets of 44 dp touch and never overlap): with the picture's own controls, in the half of the picture a right thumb reaches, and nowhere near the grip and the pill, which go along the bottom row. A video's is on its picture, not on its bar. **The pill counts it**: `noteePillPlace` is given its rect with the other controls (one function, `noteeOpenButtonRect`, lays out the button and feeds the pill, and the test of 6 000 generated panes calls it too). I first put it at the bottom corner opposite the grip, and the pill then left the inside of every gallery of two or more tiles per row on a phone (its place along the grip's row met the bottom-left button of the tile beside it, the test of 12 November showed it), so it went to the top.

**On a small picture where the controls barely fit**: a gif's play (top left), « Agrandir » and the « ··· » (top right) are three targets of 44 dp, so a tile needs about 128 dp across; the grip (bottom right) and the pill are on the other row. (1) **A tile too narrow for three discs with a gif's play** (a gif at a quarter of a phone's width) has the button on the **bottom row** instead, at the bottom left; (2) a gif's tile there that is also **lower than 84 dp** (two discs one above the other do not fit) has it **in the middle of its bottom edge**, between the grip and the corner, clear of the other three; (3) a picture with no play button narrower than about 84 dp (two discs side by side) has it at the bottom left, where the grip's target may cover part of it: the grip is drawn later and wins, which sizes the picture, and the pill is the way to make it bigger. A picture a few dp wide (w=5 % at the narrowest) has no room for any control. I did not hide the button on small tiles: a tap that opens nothing and a button that is not there were both worse.

**Under a mouse** the button is never drawn (the lot's click opens; that was my advice and it is what is built). A touch pane read with a mouse (a tablet) shows the button with the controls while the pointer is over the picture.

| a phone, a tap on | light | dark |
|---|---|---|
| a picture | ![](pictures-large/phone-controls-picture-light.png) | ![](pictures-large/phone-controls-picture-dark.png) |
| a small gif (play at the top left, then the button, then the « ··· ») | ![](pictures-large/phone-controls-gif-light.png) | ![](pictures-large/phone-controls-gif-dark.png) |
| a video | ![](pictures-large/phone-controls-video-light.png) | ![](pictures-large/phone-controls-video-dark.png) |

**A gif** (14 November, the owner's Pixel: a tap on the demo's tram gif had opened the large view, and its note said a touch pauses it): a tap on a gif on a phone shows its controls like any picture, it neither pauses nor opens it; its own round button, at the top left, plays and pauses it, and « Agrandir » next to it opens it (`PictureLargeViewTest`: the tap, then the gif's button, then « Agrandir »). On a mouse's pane the pointer over the gif shows its button, a click on the picture opens it large. The demo note's sentence (`lisbonne-programme.md`, French only: the demo has no English version) says so now: « son bouton rond le met en pause et le relance (au doigt, « Agrandir » à côté l'ouvre en grand ; à la souris, un clic dessus l'ouvre) ». The demo is only written on a fresh database: the owner's existing copy keeps the old sentence.

**A note that cannot change** (a newer Notee's) has no selection and no « ··· »: a tap shows « Agrandir » alone, for 3 seconds (every tap starts them again), as it shows a gif's button; it opens, and the editing controls are never there.

## The file's own proportions

Where a picture is cut today: a picture alone with no `{…}` is a 16:9 tile filled from its middle; a mosaic keeps its tiles between 1:2 and 2:1, its rows between 22 % and 55 % of its width high, the large picture of three at its share, each tile at least 20 or 30 % of its row, and a phone's layouts; and `crop` or « Cadrer » cut what they say. A picture alone with any key already shows whole.

**`ratio=original`** (4.14, additive: an older app keeps it and ignores it with the warning dot): the file's own proportions, nothing cut but what `crop` says. On a picture alone it shows it whole; on a gallery it is read on the first picture, as `w` and `align`, and moves with it when the gallery is reordered. The gallery is then **rows as wide as it is, the pictures of a row as high as each other, each as wide as its proportions want**, two or three to a row (two on a phone), in the note's order, the number in each row chosen so that the rows' heights come nearest 38 % of the width (55 % on a phone). « Cadrer » still works in its tiles. A video ignores the key, with the dot: it always shows whole.

**Offered** in the picture's menu (the « ··· », a right click, a long press): « Proportions d'origine » (« Original proportions ») on a gallery or on a picture alone in its 16:9 tile; then « Recadrer en mosaïque » (« Crop to a mosaic ») on a gallery, « Cadre 16:9 » (« 16:9 frame ») on a picture alone whose `{…}` held only it.

| a row of three | light | dark |
|---|---|---|
| cut, as today | ![](pictures-large/row-mosaic-light.png) | ![](pictures-large/row-mosaic-dark.png) |
| at their own proportions | ![](pictures-large/row-original-light.png) | ![](pictures-large/row-original-dark.png) |
| a phone, cut | ![](pictures-large/row-mosaic-phone-light.png) | ![](pictures-large/row-mosaic-phone-dark.png) |
| a phone, their own | ![](pictures-large/row-original-phone-light.png) | ![](pictures-large/row-original-phone-dark.png) |
| the menu | ![](pictures-large/menu-original-light.png) | ![](pictures-large/menu-original-dark.png) |

## The pill of the sizes

**The old rule** (`besideThePictures`): on a computer, beside the pictures' box on its right where the pane had room for it, else on its left, else inside its bottom edge, centred, clear of the grip; on a phone always inside, centred, over the grip on a narrow picture. The box was a gallery's whole mosaic and a video's whole card with its bar, so the pill floated beside any gallery or video narrower than the pane (the owner's screenshot), or covered a video's ▶; nothing kept it in the window.

**The new rule** (`noteePillPlace`, a pure function read on the layout only, so the pill never moves as the pointer goes from the grip to it), tied to the grip at the picture's corner (a video's picture, over its bar), the first that fits:

1. inside the picture, on the grip's row, just inside it, when the picture is large enough: the pill covers at most half its width (three quarters with a finger) and 40 % of its height. **With a finger the picture is the tile of the mosaic that holds the grip**, so the pill never covers the picture beside it (14 November, the owner's Pixel: two pictures in a row, the left one long pressed, Back, and the pill lay over the right one, so that a tap meant for that picture landed on the pill; a tile of a phone's row is about 200 dp wide and the pill 191, so it goes under the row);
2. just past the grip's corner, on the same row, when the pane has room there;
3. under the picture (under a video's bar), its end under the grip's;
4. above it, the same way;
5. on the row over the grip, for a picture as tall as the window and narrower than the pill;
6. else inside, kept in the window (5 and 6 are for a picture as tall as the window: they may cover a neighbouring tile there, since nothing else fits).

Never over a tile's « ··· », a gif's button, a finger's « Agrandir » or a video's mark, never over the grip, never past the pane's sides nor the window's top and bottom. It settles the backlog's finding of 13 November: a small gif on a phone has its pill under it, no longer over it. **A change to see on a phone**: a gallery too low for the pill (two pictures side by side on a phone are about 90 dp high) now has its pill under it, where it covered the pictures before; the test of 12 November (a double tap just beside the pill frames the tile) now runs on a gallery of three, tall enough to hold its pill.

| | light | dark |
|---|---|---|
| a picture across the pane | ![](pictures-large/pill-alone-wide-light.png) | ![](pictures-large/pill-alone-wide-dark.png) |
| two thirds | ![](pictures-large/pill-alone-two-thirds-light.png) | ![](pictures-large/pill-alone-two-thirds-dark.png) |
| a third: past the corner | ![](pictures-large/pill-alone-third-light.png) | ![](pictures-large/pill-alone-third-dark.png) |
| a gallery of half the pane, with room beside it (the owner's case) | ![](pictures-large/pill-gallery-half-light.png) | ![](pictures-large/pill-gallery-half-dark.png) |
| held to the right, at the pane's edge | ![](pictures-large/pill-right-edge-light.png) | ![](pictures-large/pill-right-edge-dark.png) |
| at the window's bottom | ![](pictures-large/pill-window-bottom-light.png) | ![](pictures-large/pill-window-bottom-dark.png) |
| a narrow pane | ![](pictures-large/pill-narrow-pane-light.png) | ![](pictures-large/pill-narrow-pane-dark.png) |
| a video, over its bar | ![](pictures-large/pill-video-light.png) | ![](pictures-large/pill-video-dark.png) |
| a gif | ![](pictures-large/pill-gif-light.png) | ![](pictures-large/pill-gif-dark.png) |
| a phone, two in a row, the left long pressed, Back: under the row, not over the right picture | ![](pictures-large/pill-phone-two-in-a-row-light.png) | ![](pictures-large/pill-phone-two-in-a-row-dark.png) |
| a phone, three in a row, the same | ![](pictures-large/pill-phone-three-in-a-row-light.png) | ![](pictures-large/pill-phone-three-in-a-row-dark.png) |
| a phone, a picture across, after a tap (« Agrandir » left of the « ··· ») | ![](pictures-large/pill-phone-wide-light.png) | ![](pictures-large/pill-phone-wide-dark.png) |
| a phone, a small gif, after a tap: the pill past its corner | ![](pictures-large/pill-phone-small-gif-light.png) | ![](pictures-large/pill-phone-small-gif-dark.png) |

Tested by `NoteePillPlaceTest` (over 6 000 generated panes, the neighbouring tile counted for a finger, and one case per width from 360 to 430 dp with rows of two and three tiles) and, on the real pane, by `PictureLargeViewTest` (the long press and Back of the owner's flow, two and three in a row, 411 dp) and `PictureCropTouchTest` (a double tap just above the pill frames the tile; it had been written for the pill lying over the tiles). Pictures by `PicturesLargePicturesTest`, written here.

## His choices, and what is left

**Answered on 14 November**
1. **The look**: « 3-b », the theme's own backdrop with the pane's round controls. Built; the near-black variant is removed.
2. **A phone's tap**: « 4-b », it shows the controls as before and a button among them opens the large view. Built; the mouse keeps its click.

**Still his**
3. **A video opened large** does not start by itself, and is paused when the view leaves it. Keep, or play at once?
4. **A picture alone with no `{…}`** is still a 16:9 tile by default. Should every picture alone show at its own proportions by default (the spec's 4.14 would change)?
