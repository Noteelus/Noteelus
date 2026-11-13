# Pictures, gifs and videos opened large; their own proportions; the pill of the sizes

**Status: built on 13–14 November 2026, for the owner to try and choose from the pictures.** His words, 13 November: « sur les images / gif / video un simple click devrait permettre d'ouvrir en grand l'image, pour le double click c'est bien le zoom mais on devrait pouvoir aussi respecter le ratio naturel du fichier aussi », then « parfois le menu se place mal aussi » with a screenshot of the size pill floating right of a gallery.

## What the pointer and a finger did, and what they do now

| | before | now |
|---|---|---|
| click on a picture alone (read-only included) | nothing (its `clickable` was wired to nothing) | **opens it large, at once** |
| click on a tile of a mosaic | nothing | **opens it large, 300 ms later** (the double click's time) |
| double click on a tile of a mosaic | « Cadrer » (framing in the tile) | the same, and never opens the large view |
| double click on a picture alone, a gif alone, a video | nothing | the first click opens the large view (no framing there) |
| click on a gif | nothing; its round button plays and pauses | opens it large; its button is unchanged |
| click on a video's poster | nothing, but on the round mark in its middle (shown under the mouse), which plays in place | **opens it large**; the round mark and the bar's ▶ still play in place |
| right click, the « ··· » | the picture's menu | unchanged |
| a finger's tap on a picture | selects its block, its controls show | **opens it large** and selects its block: Back, and the controls are there |
| a finger's double tap on a tile | « Cadrer » | unchanged, never opens the large view |
| a finger's long press | the picture's menu (or a move if the finger moves) | unchanged |
| a press on the grip, the pill, the « ··· », a gif's button | theirs | theirs: a click on them opens nothing |

**Telling a click from a double click.** One reader on each picture, after what is inside it has taken its clicks (the « ··· », a gif's button, the grip, a video's mark), decides. A click is a press of the main button, or a finger, that lifts where it went down before a long press. Where a double click means something (a tile of a mosaic in a note that can change), the click waits the double-click time Compose gives (`doubleTapTimeoutMillis`, the same the framing reads): **300 ms** on the Mac and on Windows (Compose's desktop default, read in its code, with 500 ms for a long press), and on Android the system's double-tap time (`ViewConfiguration.getDoubleTapTimeout()`, 300 ms in Android's sources); a second press in that time cancels it, and the second release frames the tile. Everywhere else a click opens at once. Opening at once and letting the second click take over was ruled out: the large view covers the tile, so the second click could never reach the framing.

**A video.** A click anywhere on its poster opens it large; the round mark in its middle and the bar's ▶ play it in place, as before. In the large view a click on the video plays or pauses it; the large view pauses the video it leaves (for the next one, or closed). It does not start a video by itself.

## The large view

![](pictures-large/large-landscape-first-light.png)

- **Over the whole window** (on a phone the whole screen, under its bars): a near-black scrim in both themes, the file whole at its own proportions (its turn applied, its crop not: the large view shows the file), as large as fits, its legend (the embed's text) under it.
- **The note's pictures, gifs and videos in their order**, those of a gallery one by one, those of a closed section too. « 2 / 5 » at the top left; ← and → (the keys or the round arrows at the sides; a finger swipes) go to the one before and after; no arrow before the first nor after the last.
- **Closing**: Esc, Back, the round × at the top right, a click beside the picture (the scrim, up to the window's edges), a finger's swipe down.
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

**On the emulator** (Android 15, « Lisbonne : le programme », 14 November): a tap on the first picture opens it over the whole screen, under the system's bars with their icons light; a swipe to the left shows the next (2 / 5, the tram, whole although the note crops it); Back closes it and the note stays. ![](pictures-large/android/android-tap-opens-large.png) ![](pictures-large/android/android-swipe-next.png)

**The look built**: the dark scrim in both themes, as photo viewers do, so that a picture is seen on the same black whatever the theme; glass round controls (white at 10 %, a hairline, lit under the pointer). **The alternative, drawn for the owner**: the theme's own background (paper in the light theme) with the pane's round controls, the large view then a page of the app rather than a dark room.

| the alternative | light | dark |
|---|---|---|
| a portrait | ![](pictures-large/alternative-portrait-light.png) | ![](pictures-large/alternative-portrait-dark.png) |
| a phone | ![](pictures-large/alternative-phone-landscape-light.png) | ![](pictures-large/alternative-phone-landscape-dark.png) |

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

1. inside the picture, on the grip's row, just inside it, when the picture is large enough: the pill covers at most half its width (three quarters with a finger) and 40 % of its height;
2. just past the grip's corner, on the same row, when the pane has room there;
3. under the picture (under a video's bar), its end under the grip's;
4. above it, the same way;
5. on the row over the grip, for a picture as tall as the window and narrower than the pill;
6. else inside, kept in the window.

Never over a tile's « ··· », a gif's button or a video's mark, never over the grip, never past the pane's sides nor the window's top and bottom. It settles the backlog's finding of 13 November: a small gif on a phone has its pill under it, no longer over it. **A change to see on a phone**: a gallery too low for the pill (two pictures side by side on a phone are about 90 dp high) now has its pill under it, where it covered the pictures before; the test of 12 November (a double tap just beside the pill frames the tile) now runs on a gallery of three, tall enough to hold its pill.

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
| a phone, a picture across | ![](pictures-large/pill-phone-wide-light.png) | ![](pictures-large/pill-phone-wide-dark.png) |
| a phone, a small gif: under it | ![](pictures-large/pill-phone-small-gif-light.png) | ![](pictures-large/pill-phone-small-gif-dark.png) |

Pictures by `PicturesLargePicturesTest`, written here.

## Questions for the owner

1. **The look**: the dark scrim in both themes (built), or the theme's own background (the alternative)?
2. **A phone's tap** now opens the picture large, and its sizes and grip show once Back closes it (or with a long press for the menu). Keep, or should the first tap select and a second open?
3. **A video opened large** does not start by itself, and is paused when the view leaves it. Keep, or play at once?
4. **A picture alone with no `{…}`** is still a 16:9 tile by default. Should every picture alone show at its own proportions by default (the spec's 4.14 would change)?
