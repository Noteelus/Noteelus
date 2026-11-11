# Lot 6g: pictures you can move, crop and size in the pane

**Status: design, built from its recommended answers, reviewed by the owner once he can try it.** Written on 11 Nov 2026. The owner's words: "flexibility on picture we can add (moving, cropping, sizing, etc.)".

It belongs to the editable pane (`pane-editable.md`) and follows its rules: every change is written into the note's text through the pane writer of lot 6b, as the smallest change, in one undo step; nothing is written while a finger or the mouse is still dragging.

## What a picture can do

| Action | How | What is written |
|---|---|---|
| Select | a click or a tap on the picture: a frame with four corner handles and a small bar of buttons | nothing |
| Size | drag a corner handle; the picture keeps its proportions. The bar also gives 25 %, 50 %, 75 %, 100 % | `w=60%` |
| Align | the bar's left, centre and right buttons; or drag the picture sideways | `align=center` |
| Crop | Rogner in the bar: the whole picture shows with a crop frame and its handles; Valider or Annuler | `crop=10,5,80,90` |
| Rotate | Pivoter in the bar: a quarter turn each time | `rot=90` |
| Move | drag the selected picture up or down: a line shows between which blocks it will land. In a gallery, drag sideways to change the order. On a phone a long press starts the move | the picture's line moves |
| Reset | Réinitialiser in the bar: the picture as it was added | the `{…}` group is removed |
| Caption, delete | already in lot 6f's menu | as in `pane-editable.md` |

## In the note's text

The spec (4.14) already reserves a `{…}` group right after a picture, read and ignored in v1. It now means something for pictures:

```
![Reçu](a7e2….jpg){w=60% align=center crop=10,5,80,90 rot=90}
```

- `w`: the width, in percent of the pane's width, 5 to 100. Without it the picture shows as today. A percentage, not pixels, so that the same note fits a phone and a wide window.
- `align`: `left`, `center` or `right`. Without it, as today.
- `crop`: left, top, width and height of the part that shows, in percent of the whole picture. **The stored file is never changed**: Réinitialiser brings the whole picture back, and another device sees the same crop because it is in the text.
- `rot`: `90`, `180` or `270`, applied before the crop.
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
| 6g-2 | Selection, the bar, the corner handles, the size and align buttons, Pivoter, Réinitialiser | 5 | Gemini for the bar and the handles, Opus for the writes |
| 6g-3 | The crop mode | 4 | Gemini for the frame, Opus for the gesture and the write |
| 6g-4 | Moving a picture in the note and in a gallery | 5 | Opus (drag in a lazy list, long press against scrolling on a phone) |

About 20 h. It needs lot 6b's pane writer. Risks: a drag inside a scrolling list on a phone; a selected picture whose line moves while it is held; a very large photo decoded at full size only to be cropped (decode at the size shown).

## Questions for the owner

1. **Is "moving" what is described here** (another place in the note, the order in a gallery, left, centre, right), or do you want a picture placed freely anywhere on the page? Recommendation: as described. Free placement would break on a phone, where the page is a third as wide.
2. **Text beside a picture** (a small picture on the left, the paragraph running on its right)? Recommendation: later, as its own lot (about 6 h): it changes how paragraphs are laid out.
3. **Crop keeps the whole file**, so a cropped photo still takes its full size on the device and on Drive. Recommendation: keep it that way, since a crop can then always be undone; add « Rogner définitivement » later if space matters.
4. **Width in percent of the pane**, so a picture at 50 % is half the pane on every device. Recommendation: yes. The other choice, a fixed size in points, would overflow a phone.
