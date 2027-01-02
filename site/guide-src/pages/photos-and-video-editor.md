# Photos, Videos & Assisted Editor

Drop photos, animated GIFs, videos, voice memos, and PDFs straight into any note. Noteelus also includes built-in photo and video editors so you can crop images and trim clips right inside the app.

## Adding & Organizing Media

- **Fast import**: Drag files onto a note, paste a screenshot from the clipboard, or click **Media** in the toolbar.
- **Side-by-side galleries**: Put two or more photos on the same line to arrange them into a clean horizontal gallery.
- **Animated GIFs**: Play directly in your note. Hover or tap a GIF to pause or resume it, or disable auto-play globally in *Settings → Appearance*.
- **Extract the text of a picture**: Open the picture's **•••** menu and choose **Extract text**. Noteelus reads it on your device, shows the text so you can correct it, then inserts it under the picture or copies it. On desktop, when the [Local AI](/guide/local-ai/) pack is installed, you can also translate the extracted text right inside the dialog. On Android it reads the Latin alphabet, plus Chinese when your phone is set to Chinese. On Linux, install Tesseract first.
- **Reuse without duplicates**: Reusing the same image or PDF across multiple notes stores only one copy. In **Join File(s)**, click **Use existing files** to pick anything already in your workspace.

## Assisted Photo Editor

Toggle **Edit before import** inside **Join File(s)** to adjust a photo before adding it to your note:

- Drag the crop frame freely or pick an aspect preset (**Original**, **1:1**, **16:9**, **4:3**, or **3:2**).
- Rotate left or right by 90°, flip horizontally or vertically, and check the output dimensions live.
- Enter an optional caption below the preview before clicking **Add**.
- **Magic Eraser (desktop)**: On any photo in a note, open **••• → Edit image**, toggle **Magic Eraser**, and paint over an object or text to erase it locally with LaMa. See [Local AI, Translation & Magic Eraser](/guide/local-ai/).

::media{light="/assets/guide/guide-image-editor.jpg?v=3" dark="/assets/guide/guide-image-editor-dark.jpg?v=3" alt="Noteelus Assisted Photo Editor showing a Lisbon sunset photo with interactive crop frame, aspect ratio presets, and rotate/flip buttons." caption="Crop, rotate, flip, and caption photos before inserting them into a note."}

## Assisted Video Editor

Trim the start and end of a clip, cut out a pause in the middle, add visual effects, or mute noisy audio right inside Noteelus. The Video Editor works both **before import** and **after import** (click **••• → Edit** on any video already inside a note).

::media{light="/assets/guide/guide-video-editor.jpg?v=3" dark="/assets/guide/guide-video-editor-dark.jpg?v=3" alt="Noteelus Assisted Video Editor showing a filmstrip timeline with kept and cut passages, Start/End controls, video effects pill, and audio track selector." caption="Trim ends, cut out middle passages, add zoom, spotlight, blur, or speed effects, preview your cut with Spacebar, and choose the audio track."}

### How to Trim, Cut & Add Effects

1. **Set start and end**: Drag the handles on the filmstrip, or move the playhead and click **Start here** ([[I]]) and **End here** ([[O]]).
2. **Cut a middle passage**: Place the playhead where the unwanted part starts and click **Split** ([[S]]), split again where the good part resumes, select the unwanted passage, and click **Cut passage**.
3. **Add video effects**: Hover over the effects pill to choose **Zoom**, **Spotlight**, **Blur**, or **Speed**, then drop and resize effects directly on the timeline.
4. **Preview the result**: Press [[Space]] (or click **Play**) to watch your video skip over cut passages before exporting, and click the restart button to jump back to the beginning.
5. **Zoom the timeline**: Use `+` / `−` (or [[⌘]]/[[Ctrl]] + scroll) to zoom in for precise cuts.
6. **Audio track & cover frame**: On multi-track videos, pick which audio track to keep or choose **No audio** to mute it. Once embedded in a note, click **••• → Choose preview** to pick the exact still thumbnail shown on the page.
7. **Mobile double-tap seeking**: In fullscreen and large-view playback on Android, double-tap the left or right side of a video to skip back or forward by 5 seconds (tap again to chain ±10s, ±15s).

> [!tip] Original quality kept whenever possible
> Noteelus avoids unnecessary re-encoding on compatible cuts and supports `.mp4`, `.mov`, `.mkv`, `.webm`, and `.avi` files.

## Unified Media Gallery

Click **Media** in the left rail (or press [[⇧⌘F]] / [[Ctrl+Shift+F]]) to browse every attachment across your entire workspace:

- Filter by **Photos**, **GIFs**, **Videos**, **Audio**, or **PDFs**.
- Select a file and click **Filter** to show the files similar to it, exclude them, or exclude every file a note uses. The same choices are in the `⋮` menu of each file. Finding similar files needs Semantic Search.
- Active filters come first in the row of file types. Click one to remove it.
- See **which notes reference each file** and jump straight to any of them.
- **Import standalone files** directly into the Media gallery without attaching them to a note first, and **send files over LAN** to nearby Noteelus devices on the same Wi-Fi.
- **File diagnostics & cleanup**: Inspect note usage counts, corrupted files, unused `0 note` remnants, and Google Drive duplicates, with built-in cleanup actions.
- Click **Save a copy…** on any image, video, audio file, or PDF to export it outside Noteelus.

::media{light="/assets/comp-files-gallery.jpg?v=6" dark="/assets/comp-files-gallery-dark.jpg?v=6" alt="Noteelus unified Media gallery displaying photos, GIFs, videos, voice memos, and PDFs." caption="Browse every photo, video, voice note, and PDF across your notes in one Media gallery."}
