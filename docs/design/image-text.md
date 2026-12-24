# The text of a picture

« Extraire le texte », in the menu of a picture of a note (24 December 2026). Audio is not part of it.

## What it does

1. The menu entry stands between « Modifier la légende » and « Télécharger », on pictures only, in a note that can be written and in one that can only be read. It is not there on the web, which has no reader.
2. The dialog shows the picture as the note shows it, turned (`rot=`) and cut (`crop=`): that is what is read. The text read can be corrected.
3. « Insérer » writes it under the picture, or under its gallery, as one step of Annuler. « Copier » copies it. A note that can only be read has « Copier » alone.
4. If the note changed meanwhile and the picture is no longer there as seen, nothing is written, the dialog says so and the text stays there to be copied.

The text is written as what the picture says: « # 12 » or « * pain » gets its `\` and is no title and no list (`noteePlainTextSource`). Once in the note it is a text like any other: searched, synced, exported.

## What reads it

Everything stays on the device. `ImageTextReader` (`:core:platform`) takes the bytes of the picture, never a path, so that a picture of an encrypted container is not written in clear to be read.

| System | Reader | Languages |
|---|---|---|
| macOS 11 and later | Vision (`ncap_ocr_image`) | Found by itself from macOS 13, Chinese, Russian and Turkish included. French and English before |
| iOS, iPadOS | Vision | Found by itself from iOS 16. French and English before |
| Android | ML Kit Text Recognition v2, its models in the app | Latin alphabet, and Chinese when the app is in Chinese. **No Cyrillic** |
| Windows 10 and 11 | `Windows.Media.Ocr` through PowerShell, the picture on its standard input | Those installed in Windows |
| Linux | `tesseract`, if installed, the picture on its standard input | The app's, English and French, those installed |

- **Encrypted containers:** the lock closes the dialog, and empties the clipboard of a text read in one of its pictures even when no note holds it (`ContainerVault.rememberTextOfPicture`).
- **ML Kit** is free but not open source. It comes with a sender of usage figures to Google: `TransportBackendDiscovery` is taken out of `androidApp`'s manifest, so that it finds no way to send them. Do not put it back.
- **Size of the `.apk`:** the reader is 11 MB for each processor. The libraries are compressed in the file and the 32-bit x86 one is left out (`androidApp/build.gradle.kts`): 40 MB instead of 34, and not 73.
- **R8:** ML Kit makes its registrars by their name; `androidApp/proguard-rules.pro` keeps their constructors. Without that rule only the shrunk app fails, so try the release `.apk` after an update of ML Kit.
