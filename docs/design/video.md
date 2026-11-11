# Videos in a note

**Status: design, built from its recommended answers, reviewed by the owner once he can try it.** Written on 11 Nov 2026. The owner's words: "I want to be able having video compatibility as file viewer". Today a picture shows as a picture, a sound as an audio player, and any other file, a video included, as a chip that opens the file (spec 4.14).

## What changes

- **By extension**, in any case: mp4, m4v, mov, webm, mkv and avi show a **video player**. The note's text does not change: a video is still `![légende](nom.ext)`, added by the Média button like any file.
- **The player** is a frame at the video's proportions with its first picture, a play button, the position and the length, and a button to see it full window. One video or sound plays at a time, and it stops when the note is left, as the audio player does.
- **Size and alignment** follow the pictures' rules (`pane-pictures.md`): `{w=60% align=center}`. No crop and no rotation for a video.
- **In an export** (JPG, PDF) a video is its first picture with a play mark and its caption.
- **A file missing from this device** shows « fichier absent de cet appareil », as a picture does.

## The hard part: playing inside the note on the Mac and on Windows

Android and iOS have a video player in the system; the app only has to show it. **The desktop app runs on Java, which cannot decode a video.** There are three ways, in order of how good the result is:

1. **Play inside the note**, with a library that uses the system's own decoders (JavaFX Media: AVFoundation on the Mac, Media Foundation on Windows). Nothing for the user to install. It adds about 15 to 25 MB to each desktop installer, and a video drawn by another toolkit inside the pane may scroll or clip badly: this has to be tried before it is promised.
2. **First picture in the note, playing in the system's player**: a click opens QuickTime or the Windows player. Simple and sure. It is what the audio player already does for an mp3 or an m4a on the desktop.
3. Asking the user to install VLC: ruled out.

**The build starts with a short trial of way 1** on the Mac, with the same code built for Windows:
- if a video plays inside the pane, scrolls with it, stops with the note, and the installers grow by less than 25 MB, way 1 is built;
- if not, way 2 is built, and what blocked way 1 is written here.

Either way a video never shows as a bare file chip again.

## Lots

| lot | what | hours | who |
|---|---|---|---|
| V1 | The extensions in the spec and the parser, the video card (first picture, length, size and alignment), Android playing inside the note, the exports | 6 | Opus for the spec and Android, Gemini for the card |
| V2 | The desktop trial, then way 1 or way 2 | 4 to 10 | Opus |

## Questions for the owner

1. **If playing inside the note costs 15 to 25 MB per desktop installer, is it worth it?** Recommendation: yes if the trial shows it works well; the installers were just brought down from 122 to 52 MB (Windows) and 115 to 81 MB (Mac).
2. **Videos and Drive.** A video is often hundreds of MB. Recommendation: Drive sync sends attachments over Wi-Fi only on the phone, and the Drive section of Réglages gets a switch « Synchroniser les vidéos », off at first. To settle when attachments are synced (batch 7).
