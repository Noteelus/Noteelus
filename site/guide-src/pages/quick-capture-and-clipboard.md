# Menu Bar Capture & Clipboard

On macOS, Windows, and Linux, Noteelus adds a `#` icon to your menu bar (or system tray) so you can capture screenshots, scrolling pages, screen videos, web clips, quick notes, and copied items from any app.

By default, closing the main Noteelus window keeps Noteelus running quietly in the menu bar. Choose **Quit** from the tray right-click menu (or press [[⌘Q]] on macOS) to save your work, complete Google Drive sync if enabled, and exit. You can turn the tray icon or close-to-tray behavior on or off anytime in **Settings → Capture & Clipboard**.

## 1. Open the Tray Menu & Pick a Destination

- **Left-click `#`**: Opens the tray menu with two tabs: **Captures** and **Clipboard**.
- **Right-click `#`**: Opens the system menu (**Open Noteelus**, **Settings**, **Quit**). The gear icon in the tray opens **Settings → Capture & Clipboard** directly.
- **Save to selector**: At the bottom of the **Captures** tab, captures default to **Clipboard** so screenshots and snippets are ready to paste right away. Open the **Save to** dropdown menu anytime to switch where captures go: **Clipboard**, **Captures (Inbox)**, **Active note**, **New note**, or a **specific note** chosen in **Settings → Capture & Clipboard**.
- **Preview card vs. silent save**: After each capture, a floating preview card lets you confirm or switch the destination, add a caption, copy the result, click **Edit** to annotate an image, click **OCR & Translate** on screenshots with the [Local AI](/guide/local-ai/) pack, or cancel. If you prefer capturing straight into your destination without a preview step, enable **Direct save without preview** in **Settings → Capture & Clipboard**.

::media{light="/assets/guide/guide-tray-capture.jpg?v=3" dark="/assets/guide/guide-tray-capture-dark.jpg?v=3" alt="Noteelus menu bar tray popover showing both the Captures menu with the Save to dropdown open on Clipboard and the compact Clipboard tab side by side." caption="Left-click # in your menu bar to launch captures, switch the Save to destination (Clipboard by default), or browse your recent clipboard items."}

## 2. Screenshots, Quick Annotations & Manual Scroll Capture

### Screenshot (Area, Window, or Full Screen)

Press [[⌃⇧2]] (or [[Ctrl+Alt+Shift+2]] on Windows/Linux) or choose **Screenshot** from the tray menu:

- Drag across the screen to capture a rectangular area, click a window to capture that window, or capture the whole display. Press [[Space]] during selection to toggle between **Area** and **Window** modes.
- From the post-capture preview card (or from an expanded image preview in Clipboard History), click **Edit** to open the **Annotation Editor**: draw freehand with the **Pen** tool, add movable and editable shapes, **live curved arrows**, highlights, blur (redaction), and text labels grouped into compact tool capsules and dropdown pills.
- Use the **Background Tool** to frame captures on abstract wallpapers with live padding, corner, and shadow sliders, drag the window freely by its top grip or margins, and press [[⌘S]] ([[Ctrl+S]] on Windows/Linux) to save straight to disk.

### Manual Scroll Capture

Press [[⌃⇧3]] (or [[Ctrl+Alt+Shift+3]] on Windows) or choose **Scroll Capture** from the tray menu to capture a long webpage, chat thread, or document into one tall image:

1. Drag to select the vertical region you want to record.
2. Scroll **manually at your own pace** using your trackpad, mouse wheel, or scrollbar (Noteelus never auto-scrolls the page for you).
3. Watch the live stitch progress, then click **Stop** when you reach the end.

## 3. Screen Video & GIF Recording with Audio

Press [[⌃⇧4]] (or [[Ctrl+Alt+Shift+4]] on Windows/Linux) or choose **Record Video** from the tray menu to capture motion and sound:

- Select an **Area**, a **Window**, or the **Full screen**.
- Pick the output format (**MP4** at 30 fps by default, adjustable from 10 to 60 fps in Settings, or a short **GIF**).
- Choose your audio source: **None**, **Microphone**, **System audio**, or **Both**.
- A **3-2-1 countdown** overlay prepares you before recording begins. While recording, a red dot appears on the `#` tray icon alongside a compact floating bar with a live timer, pause/resume (where supported), mute toggle, and **Stop** button.
- After saving, you can trim starts, cut out pauses, add effects, or switch audio tracks anytime inside Noteelus with the [Assisted Video Editor](/guide/photos-and-video-editor/#assisted-video-editor).

## 4. Quick Note, Screen OCR & Webclip

- **Quick Note** ([[⌃⇧N]] / [[Ctrl+Alt+Shift+N]]): Opens a small floating editor from any app, pre-filled with the selected text in your frontmost app when available, ready to save straight to your destination note. When the [Local AI](/guide/local-ai/) pack is installed, use the **Auto-organize** and **Translate** chips right in the header.
- **Local Translator**: Open **Local Translator** from the tray menu to translate text or OCR images offline. See [Local AI, Translation & Magic Eraser](/guide/local-ai/).
- **Extract Text (OCR)**: Choose **Extract Text (OCR)** in the tray menu and drag over any image, slide, scanned PDF, or unselectable text on screen. Noteelus reads the text locally on your device (Apple Vision on macOS, Windows OCR on Windows) so you can copy it or save it to a note.
- **Webclip** ([[⌃⇧W]] / [[Ctrl+Alt+Shift+W]]): Captures a webpage with no browser extension required. Noteelus detects the active tab URL and title from your browser (or reads a copied URL from your clipboard), fetches the initial snapshot automatically, supports optional per-note auto-resync, and renders a compact mini-browser address bar in three formats:
  - **Visual Card**: Saves an offline visual snapshot card inside your note with the page title, domain, timestamp, and a one-click **Refresh** button to update the snapshot anytime.
  - **Article (Archive)**: Extracts clean, readable text and images into your note for offline reading.
  - **Bookmark**: Saves a compact summary card with the link, domain, and excerpt.

For raw `:::webclip` syntax and attributes, see [Web Clips (Visual Cards)](/guide/writing-and-formatting/#web-clips-visual-cards).

::media{light="/assets/guide/guide-webclip-easel.jpg?v=3" dark="/assets/guide/guide-webclip-easel-dark.jpg?v=3" alt="Noteelus note displaying a Bookmark web clip card and an offline Visual Card web clip snapshot." caption="Save compact Bookmarks or full Visual Card snapshots right inside any note."}

## 5. Local Clipboard History & Optional Linked Note

Open the **Clipboard** tab in the tray menu or press [[⌃⇧V]] ([[Ctrl+Alt+Shift+V]] on Windows/Linux) from anywhere to search your copied text, links, images, and files:

- **Copy or paste back immediately**: Click a row to copy it to the clipboard, or press [[Enter]] in the palette to paste into the app you were just using. Press [[Shift+Enter]] to paste as plain text without formatting.
- **Insert at the cursor**: Click the orange **`+`** button on a row (or press [[⌘Enter]] / [[Ctrl+Enter]]) to insert the item directly at your cursor in any active app (including Noteelus itself).
- **Pin important items**: Press [[⌘P]] ([[Ctrl+P]] on Windows/Linux) or click the pin icon to keep frequent snippets at the top so they stay safe when you click **Clear**.
- **Translate copied items offline**: Click the translate button on any text or image row (images are read with local OCR first) when the [Local AI](/guide/local-ai/) pack is installed.
- **Private and local only**: Clipboard history is saved locally on your computer and is **never synced to Google Drive**. Password manager entries and concealed clipboard items are ignored automatically, and you can pause recording, exclude specific apps, adjust the history limit (default 200 items), or hide history while Noteelus is locked in **Settings → Capture & Clipboard**.

### Link Clipboard History to a Note (Optional)

In **Settings → Capture & Clipboard**, you can link clipboard history to any chosen Noteelus note so newly copied items are logged automatically in chronological order:

- Choose whether newer items appear at the top or bottom of the note, and whether to include the source app name and copied images.
- Passwords and concealed items are never written to the linked note, and clearing clipboard history later does not erase entries already saved in the note.

::media{light="/assets/guide/guide-clipboard-palette.jpg?v=3" dark="/assets/guide/guide-clipboard-palette-dark.jpg?v=3" alt="Noteelus floating Clipboard History palette showing search, pinned items, an image thumbnail, linked note label, and keyboard paste shortcuts." caption="Press ⌃⇧V (or Ctrl+Alt+Shift+V) from any app to search, pin, paste back immediately, or append items to a Noteelus note."}

## 6. Permissions & Locked App

> [!note] macOS permissions on first use
> macOS asks once for **Screen Recording** (screenshots, scroll capture, video, OCR), **Microphone** (when recording mic audio), **Automation** (reading the active browser tab for Webclip), and **Accessibility** (pasting directly back from Clipboard History).

> [!tip] Capturing while Noteelus is locked
> You can still take screenshots, record clips, jot down quick notes, and use clipboard history while Noteelus is locked. When you save, Noteelus lets you unlock inline with Touch ID or your password, or redirect the capture to an unlocked destination.
