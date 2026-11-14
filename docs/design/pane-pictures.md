# Lot 6g: pictures you can move, crop and size in the pane

**Status: design, built from its recommended answers, reviewed by the owner once he can try it.** Written on 11 Nov 2026. The owner's words: "flexibility on picture we can add (moving, cropping, sizing, etc.)".

It belongs to the editable pane (`pane-editable.md`) and follows its rules: every change is written into the note's text through the pane writer of lot 6b, as the smallest change, in one undo step; nothing is written while a finger or the mouse is still dragging.

## What a picture can do

The owner showed another notes app for the idea only (11 Nov 2026): a menu button on the picture, one grip at a corner, a choice of three sizes under it. Everything is drawn in Noteelus's own components. Lot 6g-2 built the rows marked « built ».

**A long press opens it large** (14 November, `pictures-large.md`; a single click opens nothing again): a long press on a picture, a gif or a video's poster, held still for about half a second, shows it over the whole window when it lifts, with the mouse and with a finger; a double click on a mosaic's tile frames it at once. A finger's tap selects its block, with an « Agrandir » button among its controls.

**At rest nothing shows.** While the pointer is over a picture, or after a tap of a finger on it (its block is then the selected one, until a press elsewhere), the controls fade in: the « ··· » at the top right of the picture, the round grip at its bottom right corner (bottom left for a picture held to the right, the corner that moves), and the pill of three sizes by the grip: inside the picture on the grip's row when the picture is large enough, else just past its corner, under or above it (one rule, `noteePillPlace`, `pictures-large.md`). The « ··· » and the grip are in the family of the block's « + »: round, the card's colour with a soft rim, the accent under the pointer. The pill is Réglages' small segmented choice on a card. None of it is drawn in an export or in a read-only note.

| Action | How | What is written | State |
|---|---|---|---|
| Proportions | the same menu: « Proportions d'origine » on a gallery or a picture alone in its 16:9 tile, then « Recadrer en mosaïque » or « Cadre 16:9 » | `ratio=original`, on a gallery's first picture | built (`pictures-large.md`) |
| Size, three choices | the pill: « Petit », « Moyen », « Grand ». The one that matches the picture's w is raised; a size set by hand raises none | `w=33%`, `w=66%`, no `w` (only that key is taken out) | built |
| Size, by hand | drag the grip; the picture keeps its proportions and follows the pointer; nothing is written while the pointer is down. A centred picture grows on both sides | on release, `w=` a whole percent of the pane, 5 to 100 | built |
| Align | « ··· » or a right click (a long press on a phone): Aligner, then Gauche, Centre, Droite | `align=center` | built |
| Rotate | the same menu: Pivoter, a quarter turn clockwise each time; the fourth takes the key out | `rot=90` | built |
| Reset | the same menu: Réinitialiser, the picture as it was added | the `{…}` group is removed | built |
| Caption, delete | the same menu: Modifier la légende, Supprimer | as in `pane-editable.md` | built |
| Crop | Rogner in the same menu: the whole picture shows with a crop frame and its handles; Valider or Annuler | `crop=10,5,80,90` | lot 6g-3 |
| Move | drag a picture alone up or down: a line shows between which blocks it will land; over a mosaic it joins it. In a mosaic, drag a picture to another place, or past its edge to take it out (see « The mosaic of a gallery »). On a phone a long press starts the move | the picture's line moves, or its embed | built |

Each write is one step of Annuler, through the pane's writer. The menu of the « ··· » and of a right click is the same: the picture's entries, then those of its block (Monter, Descendre, Modifier dans l'éditeur). **In a gallery** the « ··· » is that of the picture under the pointer, and its Pivoter, Réinitialiser, caption and Supprimer act on that picture; the pill, the grip and Aligner act on the gallery, written on its first picture (see below). **A video** has the pill, the grip and Aligner, Réinitialiser, caption and Supprimer, no Pivoter; its grip is on the corner of its picture, above its buttons, and never makes it narrower than its buttons. Pictures and videos have the rounded corners of the app's cards.

A plain picture, with no `{…}`, shows as a 16:9 tile as before; once it has a `w`, it shows at its own proportions. So the grip's drag on a plain picture, and Grand on a picture whose group holds only `w`, change its proportions too.

## The mosaic of a gallery

Asked by the owner on 11 November: a gallery takes as many pictures as wanted and **none is ever hidden** (the « +N more » tile is gone). Its layout changes with their number, as a chat app's does. The pictures below are drawn by the app itself, with pictures of mixed proportions (portrait, landscape, square, one panorama), numbered in the note's order:

| | light | dark |
|---|---|---|
| a wide pane | ![](pictures/mosaic-wide-light.png) | ![](pictures/mosaic-wide-dark.png) |
| a phone | ![](pictures/mosaic-phone-light.png) | ![](pictures/mosaic-phone-dark.png) |

The rules, in `NoteeMosaicLayout.kt`, a pure function (each picture's proportions and the width in, a rectangle per picture out) with its own tests:

- **One** picture is as before: at its own proportions once its `{…}` holds a key, else a 16:9 tile.
- **Two** side by side, as high as each other, each as wide as its proportions want.
- **Three**: one large and two stacked. A portrait first takes the left, the two others one over the other on its right; a landscape or a square first takes the top, the two others side by side under it.
- **Four**: two by two. **Five**: two over three.
- **Six and more**: as few rows as rows of three allow, each of two or three pictures; the rows of two go where the rows' heights end up nearest each other.
- **A phone** (a mosaic narrower than 480 points) never puts more than two side by side: three are one large on top and two under it, five one and two and two, and from six on rows of two, one large on top when their number is odd.
- In each row the pictures share one height and the width as their proportions want; the proportions guide which is wide and how high each row is. A tile's proportions stay between 1:2 and 2:1, a row between 22 % and 55 % of the width high (the large one on top 50 %, the three of a portrait 66 %), and no tile is narrower than 30 % of a row of two or 20 % of a row of three. A picture fills its tile from the middle of its part.
- The proportions are those of the picture turned, **its crop not counted**, so that framing a picture in its tile (« Cadrer ») never changes the mosaic. Until a file is decoded it counts as 4:3; the proportions of files decoded once are kept for the rest of the session.
- Even gaps of 4 points across and down, each tile with the theme's corners for pictures (8 points). The whole mosaic takes the gallery's `w` and `align`, read on its first picture.
- The order is the note's, read left to right and top to bottom.

**Adding, taking out, moving.** Each is one step of Annuler; each embed moves whole with its `{…}`; `w` and `align` stay the gallery's, on whichever picture comes first, and a picture that leaves the gallery leaves them behind.

- « Ajouter une image à côté » in a picture's menu: the app's file dialog, and the pictures chosen are written right after that picture on its line (`![a](a.png) ![new](n.png)`): a picture alone and the new ones become a gallery, a gallery grows. A chosen file that is no picture goes at the cursor, as from the toolbar.
- « Sortir de la galerie » in the menu of a gallery's picture: it goes alone right under the gallery, a blank line between them. « Supprimer » takes that one picture out of the note.
- In a mosaic a picture is dragged to another place, in any direction: the others slide to make room, and the dragged one, faded, is outlined in the accent where it would go (the places are read on the mosaic at rest, so the place under the pointer does not change while the tiles slide). Dragged past the mosaic's top or bottom edge, it goes alone above or under the gallery, the pane's landing line there.
- A picture alone dragged over a mosaic joins it: a line in the accent, rimmed with the card's colour, shows the gap it takes (before the picture under the pointer, or after it on its right half).

| inside the mosaic | out of it, under | joining it |
|---|---|---|
| ![](pictures/drag-inside.png) | ![](pictures/drag-out.png) | ![](pictures/drag-join.png) |

**Framing a picture in its tile (« Cadrer »).** A double click on a tile of a mosaic, or « Cadrer » in its menu: the tile keeps its shape and is outlined in the accent, the other tiles step back, and the picture is zoomed (the wheel, a pinch, the slider of the bar, from filling the tile to five times that) and dragged inside it, never leaving a gap. The bar under the mosaic is the crop mode's card: Annuler, the zoom's slider, Réinitialiser, Valider. Valider (or Enter) writes the part that shows as that picture's `crop`, in tenths of a percent, one step of Annuler; nothing when it did not move, and the key taken out when it is what the tile shows without one. Annuler (or Esc) writes nothing; Réinitialiser takes the crop out. It is the crop mode working inside a tile of fixed shape; the mosaic does not change, since its layout does not count the crop. The part written has the tile's shape on the device where it was framed: on a phone, whose mosaics have other tiles, that part is cut again from its middle to its tile there. The pill of the three sizes now has the same card.

| framing, light | framing, dark | the sizes |
|---|---|---|
| ![](pictures/framing-light.png) | ![](pictures/framing-dark.png) | ![](pictures/pill-light.png) ![](pictures/pill-dark.png) |

## A line before and after a picture

A click in the gap above or under a picture, a gallery or a video (the gap between two blocks, where the « + » shows; above the first block when the note starts with one), puts the caret on an empty line of its own there. So does Down on the last line of the paragraph just above a picture (the line comes after the picture) and Up on the first line of the paragraph just under one (the line comes before it). Nothing is written until a key is typed: the first key writes the line there with a blank line on each side, in one step of Annuler; a line left empty goes when it loses the focus. The « + » between blocks stays. It works on the pane's own list (not inside a section yet), and next to a block that is only pictures (a gallery inside a paragraph of text is reached through that text).

## Animated GIFs

Asked by the owner on 13 November: « Noteelus doit aussi être compatible gif ». A `.gif` is a picture like the others (Média, a drop, a paste of its file, « Ajouter une image à côté »; size, side, Rogner, a tile of a mosaic, a drag) and **plays in the rendered pane**:

- On the Mac and Windows, Skia's own codec decodes one frame ahead, on the composition of those before, off the main thread; each frame shows for its delay (10 ms or less counts as 100 ms, as browsers do), and it loops as many times as its file says, then stays on its last frame. Two frames and the bitmap they are decoded in are in memory, whatever the file's length, with the file itself. A gif of more than 4 million pixels shows its first frame only. A frame shown at less than half its size is drawn from a smaller copy. A file cut short plays the frames before the cut; a file that is no gif, or has one frame, is a picture.
- On Android 9 and later, the platform's `AnimatedImageDrawable` plays it on the render thread, decoded down to the size it shows at. Seen on the emulator (Android 15, 13 November): it plays, pauses and plays again, stops off the screen and under a menu, and is still with the switch off (`gif/android/`). Paused and played again, it starts over from its first frame: the platform has no pause. Android 8 (API 26 and 27) has no such decoder and shows the first frame, with no button; not run, there is no emulator of it here. iOS shows the first frame.
- It is opened only once it is on the screen with the window in front. Off the screen it is closed, its file and its frames let go: back on it, it plays from its start. A window that loses the focus (a menu on a phone, another app) holds the frame it shows and goes on from it. It is closed when its note is left, the app locks (the screens are then not composed) or the switch is turned off. A frame draws again; nothing composes again.
- A quiet play and pause, a round control of the « ··· »'s family at the top left of the picture, the same size and as far from its corner. It shows and goes **with its picture's « ··· »**: under the pointer, the pointer on the pill included; on a phone after a tap, for as long as its block is selected, in the same target of 44 dp. It is lit in the accent under the pointer and while held. Where a picture has no controls it shows under the pointer, or three seconds after a tap. A gif played to its end plays again from its start.
- Réglages › Apparence › « Animer les GIF », on by default: off, a gif is its first frame, with no button. Kept on the device out of the database (`database/settings.properties` beside it on a computer, written whole through a copy; SharedPreferences on a phone).
- The image and PDF exports, Rogner and a tile being framed draw the first frame. Drive carries the file as any attachment.
- A gif copied as an image (a browser's « Copier l'image ») rather than as a file is pasted as a still PNG: the system hands the app a picture, not the file.
- A gif of 26 MB (40 frames of 800 × 600) opens in a few milliseconds from a warm disk and holds its file and three bitmaps, about 39 MB; nothing of it stays in the Java heap (`gif/measures-20mb.txt`, written by `GifPlayerTest`).
- On a phone the pill of the sizes sits inside the bottom of the pictures, as for every picture: on a small gif it hides most of it while its block is selected.

Pictures by `GifPicturesTest` (written to `composeApp/build/gif-pictures`):

| | light | dark |
|---|---|---|
| a wide pane, under the pointer | ![](gif/pane-light.png) | ![](gif/pane-dark.png) |
| a phone, after a tap | ![](gif/phone-light.png) | ![](gif/phone-dark.png) |
| close up, the look built | ![](gif/chosen-light.png) | ![](gif/chosen-dark.png) |
| close up, the pointer on the button | ![](gif/chosen-hover-light.png) | ![](gif/chosen-hover-dark.png) |
| Réglages | ![](gif/settings-light.png) | ![](gif/settings-dark.png) |

On the emulator: ![](gif/android/plays.png) ![](gif/android/tapped.png) ![](gif/android/paused-then-playing.png)

The demo's « Lisbonne : le programme » shows one, the tram 28 going by (`tools/demo/make-media.py tram.gif`).

## In the note's text

The spec (4.14) already reserves a `{…}` group right after a picture, read and ignored in v1. It now means something for pictures:

```
![Reçu](a7e2….jpg){w=60% align=center crop=10,5,80,90 rot=90}
```

- `w`: the width, in percent of the pane's width, 5 to 100. Without it the picture shows as today. A percentage, not pixels, so that the same note fits a phone and a wide window.
- `align`: `left`, `center` or `right`. Without it, as today.
- `crop`: left, top, width and height of the part that shows, in percent of the whole picture. **The stored file is never changed**: Réinitialiser brings the whole picture back, and another device sees the same crop because it is in the text.
- `rot`: `90`, `180` or `270`, applied before the crop.
- `ratio`: `original`, the file's own proportions, nothing cut (14 November): a gallery with it on its first picture is rows of one height, each picture as wide as its proportions want (`pictures-large.md`).
- A key that is not known, or a value that cannot be read, is kept and ignored, with the warning dot of 4.14. The order of the keys the person wrote is kept; only the changed key is rewritten.
- Audio players and file chips ignore the group, as today.

**In a gallery** (several picture lines in a row), `crop` and `rot` apply to each picture; `w` and `align` are read on the first picture and apply to the whole gallery.

The JPG and PDF exports draw the pictures as the pane does.

## What it does not do

- **No free placement**: a picture cannot be dropped at any x, y over the page. A note is a text that flows, and it must still read on a phone. Moving means: another place in the note, or left, centre, right.
- **No text beside a picture** in this lot: the text stays above and below.
- **No change to the file itself**: no filter, no drawing on it.

## Lots, in build order

| lot | what | hours | who |
|---|---|---|---|
| 6g-1 | The `{…}` keys in the spec with their conformance cases, the parser, and the pane and the exports drawing size, alignment, crop and rotation | 6 | Opus (parser and spec) |
| 6g-2 | The controls on hover: the « ··· » and its menu, the grip, the pill of three sizes (built) | 5 | Opus |
| 6g-3 | The crop mode | 4 | Gemini for the frame, Opus for the gesture and the write |
| 6g-4 | Moving a picture in the note and in a gallery | 5 | Opus (drag in a lazy list, long press against scrolling on a phone) |

About 20 h. It needs lot 6b's pane writer. Risks: a drag inside a scrolling list on a phone; a selected picture whose line moves while it is held; a very large photo decoded at full size only to be cropped (decode at the size shown).

## Questions for the owner

1. **Is "moving" what is described here** (another place in the note, the order in a gallery, left, centre, right), or do you want a picture placed freely anywhere on the page? Recommendation: as described. Free placement would break on a phone, where the page is a third as wide.
2. **Text beside a picture** (a small picture on the left, the paragraph running on its right)? Recommendation: later, as its own lot (about 6 h): it changes how paragraphs are laid out.
3. **Crop keeps the whole file**, so a cropped photo still takes its full size on the device and on Drive. Recommendation: keep it that way, since a crop can then always be undone; add « Rogner définitivement » later if space matters.
4. **Width in percent of the pane**, so a picture at 50 % is half the pane on every device. Recommendation: yes. The other choice, a fixed size in points, would overflow a phone.
