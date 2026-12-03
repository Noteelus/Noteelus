# Videos in a note

**Status: design, built from its recommended answers, reviewed by the owner once he can try it.** Written on 11 Nov 2026. The owner's words: "I want to be able having video compatibility as file viewer". Today a picture shows as a picture, a sound as an audio player, and any other file, a video included, as a chip that opens the file (spec 4.14).

## What changes

- **By extension**, in any case: mp4, m4v, mov, webm, mkv and avi show a **video player**. The note's text does not change: a video is still `![légende](nom.ext)`, added by the Média button like any file.
- **The player** is a frame at the video's proportions with its first picture, a play button, the position and the length, and a button to see it full window. One video or sound plays at a time, and it stops when the note is left, as the audio player does.
- **Size and alignment** follow the pictures' rules (`pane-pictures.md`): `{w=60% align=center}`. No crop and no rotation for a video.
- **Preview frame (`poster=`)**: from the video's `···` menu, **Choisir l'aperçu** opens an inline frame picker with a filmstrip scrubber and fine step controls (`-1s`, `◀`, `▶`, `+1s`, arrow keys). Validating writes `{poster=12.5s}` into the embed and updates the cached poster (and Drive sealed poster when synced); frame `0` omits the key.
- **In an export** (JPG, PDF) a video is its preview frame (first picture by default, or the chosen `poster=` frame) with a play mark and its caption.
- **A file missing from this device** shows « fichier absent de cet appareil », as a picture does.

## The round play mark over the picture

The owner, 13 November, on a video of a note (`![oui](….mp4){w=33%}`) that showed a large round mark with a play triangle over its picture all the time: « le triangle devrait se montrer qu'en hover ». So the mark, which plays the video as the bar's button under it does, is drawn only where there is a pointer to show it:

- **With a mouse** it is drawn while the pointer is over the video's card (the picture, or the bar under it), with the short fade of the picture's other controls (the « ··· », the grip, the pill of the sizes), and goes when the pointer leaves. A click on it plays as before. It follows the pointer in a read-only note too, where the picture has no controls.
- **The bar under the picture keeps its own ▶ all the time**, so a video is always plainly playable. A video that plays has no mark; paused with the pointer over it, the mark is back.
- **With a finger** (Android, a touch on a computer's screen) there is no hover, so the mark stays on the picture as it was, to tell where to tap. On a computer a touch on the card shows it until the mouse comes over the card and leaves it.
- **An export draws it**, as built: there is no pointer to wait for.
- **Not drawn, it is still there**: in the pane's tree, clickable, reachable with the keyboard, and drawn while it has the focus. A GIF has no such mark: its play and pause is the round button at the top left of its picture (`pane-pictures.md`), which the owner chose and which this does not touch.

Pictures by `VideoPicturesTest` (written to `composeApp/build/video-pictures`):

| | light | dark |
|---|---|---|
| the pointer elsewhere: the picture, the bar's ▶ | ![](video/hover-off-light.png) | ![](video/hover-off-dark.png) |
| the pointer over the video: the mark, the « ··· », the grip, the sizes | ![](video/hover-on-light.png) | ![](video/hover-on-dark.png) |
| a phone, a finger: the mark stays | ![](video/phone-touch-light.png) | ![](video/phone-touch-dark.png) |

## The hard part: playing inside the note on the Mac and on Windows

Android and iOS have a video player in the system; the app only has to show it. **The desktop app runs on Java, which cannot decode a video.** There are three ways, in order of how good the result is:

1. **Play inside the note**, with a library that uses the system's own decoders (JavaFX Media: AVFoundation on the Mac, Media Foundation on Windows). Nothing for the user to install. It adds about 15 to 25 MB to each desktop installer, and a video drawn by another toolkit inside the pane may scroll or clip badly: this has to be tried before it is promised.
2. **First picture in the note, playing in the system's player**: a click opens QuickTime or the Windows player. Simple and sure. It is what the audio player already does for an mp3 or an m4a on the desktop.
3. Asking the user to install VLC: ruled out.

**The build starts with a short trial of way 1** on the Mac, with the same code built for Windows:
- if a video plays inside the pane, scrolls with it, stops with the note, and the installers grow by less than 25 MB, way 1 is built;
- if not, way 2 is built, and what blocked way 1 is written here.

Either way a video never shows as a bare file chip again.

**The trial, 11 Nov 2026: way 1 is built.** JavaFX Media 21.0.5 comes from Maven Central, base, graphics and media, the Mac's jars in the app and the Windows jars in the Windows app (windowsAppJars). It is not drawn by another toolkit inside the pane: a MediaView that no window shows draws each picture, about 1.5 ms at 640 by 360 on this Mac, and the pane draws the copy as it draws a picture. So the video scrolls and is clipped with the pane, which JavaFxVideoPlayerTest checks on a scrolled pane under a band.
- An H.264 and AAC mp4 plays inside the pane on this Mac, and stops when its note is left (AttachmentActions, as a sound).
- The shrunk app passes tools/self-test.sh with a new check, « video »: a bundled second of blue, 64 by 36, 2.5 KB, opened, its size, length and first picture read, never shown.
- The installers grow by 6.5 MB on the Mac (the .pkg, 87.9 to 94.4 MB) and 7.2 MB on Windows (the .exe, 57.6 to 64.8 MB).
- JavaFX ignores the quarter turn a phone records with a portrait video: the app reads it in the file's track header and turns the view, so the video stands up.
- webm, mkv and avi, which JavaFX does not read, open in the system's player, and so does any video JavaFX fails to open within 10 seconds. Android plays all six with MediaPlayer, iOS opens them in Quick Look.
- The full-window button opens the video in the system's player, on every device, after stopping the one of the pane.
- **A click on its poster opens it in the app's large view** (14 November, `pictures-large.md`), where it plays with a bar of its own; the round mark in its middle and the bar's ▶ still play it in place.

## Lots

| lot | what | hours | who |
|---|---|---|---|
| V1 | The extensions in the spec and the parser, the video card (first picture, length, size and alignment), Android playing inside the note, the exports | 6 | Opus for the spec and Android, Gemini for the card |
| V2 | The desktop trial, then way 1 or way 2 | 4 to 10 | Opus |

## Questions for the owner

1. **If playing inside the note costs 15 to 25 MB per desktop installer, is it worth it?** Recommendation: yes if the trial shows it works well; the installers were just brought down from 122 to 52 MB (Windows) and 115 to 81 MB (Mac).
2. **Videos and Drive.** A video is often hundreds of MB. Recommendation: Drive sync sends attachments over Wi-Fi only on the phone, and the Drive section of Réglages gets a switch « Synchroniser les vidéos », off at first. To settle when attachments are synced (batch 7).
