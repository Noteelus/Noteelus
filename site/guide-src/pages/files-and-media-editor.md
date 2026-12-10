# Files Gallery & Media Editor

Drag and drop — or paste directly — photos, animated GIFs, videos, voice memos, and PDFs into any note. Noteelus stores every attachment locally by content hash so reusing a file never duplicates it.

::media{light="/assets/comp-files-gallery.jpg?v=4" dark="/assets/comp-files-gallery-dark.jpg?v=4" alt="Noteelus Files gallery showing travel photos, GIFs, video clips, voice memos, and PDFs." caption="Browse every photo, GIF, video, audio clip, and PDF in one unified gallery with note backlinks."}

## Adding & Sizing Media

- **Add files**: Drag and drop onto the editor, paste an image from your clipboard, or click the **Media** button in the toolbar (or right-click an empty line).
- **Use existing files**: Inside the **Join File(s)** dialog, pick **Use existing files** to reuse any media already in your workspace without storing a second copy.
- **Image galleries**: Place two or more images on the same line to arrange them automatically into a neat horizontal gallery.
- **Width, alignment, crop & rotation**: Click an image or adjust its attributes in Markdown:

```markdown
![Lisbon sunset](photo.png){w=60% align=center}
![Cropped view](photo.png){w=40% crop=50,10,45,60}
![Quarter turn](photo.png){w=30% rot=90}
```

## Unified Files Gallery (`⇧⌘F` / `Ctrl+Shift+F`)

Open **Files** from the left rail or press [[⇧⌘F]] ([[Ctrl+Shift+F]] on Windows/Linux) to filter across **Photos**, **GIFs**, **Videos**, **Audio**, and **PDFs**. Every item shows which notes reference it, and you can jump straight to a note or save a copy with one click.

## Built-in Image & Video Editor

Tailor media before importing (**Edit before import** in **Join File(s)**) or edit embedded videos directly via the **•••** / right-click menu on any video inside a note:

- **Images**: Interactive crop frame with aspect presets (`Free`, `Original`, `1:1`, `16:9`, `4:3`, `3:2`), ±90° rotation, horizontal/vertical flip, automatic EXIF orientation normalization, and lossless passthrough when unmodified.
- **Videos**: Frame-accurate filmstrip timeline with zoom (`1×` to `512×`), start/end trim handles, split at playhead (`S`), cut/keep toggles per passage, **Spacebar** preview of the cut result, multi-track audio selection (including *No audio*), lossless passthrough trimming when applicable, and custom **Choose preview** frame selection.

## Online-Only Media & Save a Copy

If you sync with Google Drive, you can keep large files online-only (configured in **Settings → Default media storage**: *Local*, *Large media ≥ 3 MB*, or *All online*) to save phone or laptop disk space, stream videos on demand, and click **Save a copy…** in any attachment's menu anytime.
