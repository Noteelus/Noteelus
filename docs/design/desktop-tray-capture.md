# Desktop Tray Icon, Capture Suite & Maccy Clipboard History

## Overview
Noteelus on desktop (macOS & Windows full parity, Linux basic fallback) provides a system tray icon (`NSStatusBar` on macOS, `SystemTray` on Windows/Linux) with a themed Compose popover, global keyboard shortcuts, a full capture suite, and a Maccy-style clipboard history with an optional linked-note journal.

## Lifecycle & Tray Icon
- **Close-to-tray (enabled by default, configurable in Settings):** Closing the main window hides it and pauses/stops media playback while flushing pending note & Drive writes. `Cmd+Q`, Tray **Quitter**, or updater restarts trigger the normal `SaveOnExit` shutdown (including the Drive sync dialog).
- **Left-click on tray icon:** Toggles the themed Compose popover anchored next to the tray icon with two tabs (**Captures** and **Presse-papiers**).
- **Right-click on tray icon:** Opens a minimal native OS menu (**Ouvrir Noteelus**, **Réglages**, **Quitter**).
- **Recording indicator:** Displays a red dot on the tray icon while video recording is active.
- **Headless / tests:** Disabled automatically when `GraphicsEnvironment.isHeadless()`, `noteelus.keystore == "memory"`, or `--perf-run` / `--self-test` / `--demo` is active.

## Capture Modes & Destinations
- **Configurable default destination:**
  - `Inbox`: dedicated note titled `Captures` in the default writable plain folder (created automatically if missing).
  - `ActiveNote`: currently open note (falls back to `Inbox` if none).
  - `SpecificNote(noteId)` or `NewNote(place)`: selectable in 1 click in the tray popover and adjustable in the post-capture preview card.
- **Text Capture (`Cmd/Ctrl+Shift+N`):** Spotlight-style floating Noteelus editor with Notee/Markdown support, destination picker, "Pré-remplir la sélection" (captures selection from the previously focused app), and "OCR d'une zone" (`VNRecognizeTextRequest` on macOS, `Windows.Media.Ocr` on Windows).
- **Screenshot (`Cmd/Ctrl+Shift+2`):** Unified overlay with Area, Window (hover highlight), and Fullscreen selection.
- **Manual Scroll Screenshot (`Cmd/Ctrl+Shift+3`):** User selects the capture frame, then scrolls manually inside the app while Noteelus stitches new vertical slices in real time (with static sticky header/footer detection) until clicking **Arrêter** (`Enter`) or **Annuler** (`Esc`). No simulated auto-scroll is used.
- **Post-Capture Preview HUD (CleanShot X style):** Floating card with preview, destination selector, caption input, **Enregistrer**, **Copier**, **Éditer / Annoter** (arrows, rectangles, highlights, blur/pixelate, text, plus crop/rotate/flip via `MediaEditorDialog`), and **Annuler**. An optional silent direct-save mode bypasses the HUD.
- **Video Capture (`Cmd/Ctrl+Shift+4`):** Area / Window / Fullscreen recording to H.264/AAC MP4 (30 fps default) or short animated GIF (12 fps), with configurable audio (**Aucun**, **Micro**, **Audio système**, **Micro + Audio système**). Compact floating bar provides live timer, Pause/Resume, Mic Mute, Stop, and Cancel.
  - **macOS:** `ScreenCaptureKit` (`SCStream` + system audio) + `AVCaptureSession` (mic) + `AVAssetWriter` via `libnoteelus_capture.dylib` (with macOS 11-12 `AVCaptureScreenInput` fallback).
  - **Windows:** `ffmpeg` (`gdigrab` + `dshow` mic + WASAPI loopback) with clear fallback/guidance if `ffmpeg` is unavailable.
- **Webclip (`Cmd/Ctrl+Shift+W`):** Auto-detects the frontmost browser tab URL & title (Safari, Chrome, Arc, Brave, Edge, Firefox, Vivaldi, Orion, Opera) with clipboard URL fallback:
  - **Article (Evernote-style):** Fetches & extracts readable content into Notee Markdown with images downloaded locally into `NoteFiles`.
  - **Bookmark enrichi:** Saves OpenGraph metadata, excerpt, and optional thumbnail inside `:::webclip[...]`.
  - **Arc Easel (refreshable visual card):** Captures a visual region on screen, saves it offline as an image attachment inside `:::webclip[Title]{url="..." mode="easel" crop="l,t,w,h" vw=1280 vh=800 sy=0 updated="..."}`, and supports 1-click **Actualiser** on Desktop via offscreen `WKWebView` (macOS, persistent `WKWebsiteDataStore`) or headless Edge/Chrome (Windows, persistent profile).

## `:::webclip` Syntax
```markdown
:::webclip[Page Title]{url="https://example.com" mode="easel" crop="0.1,0.2,0.5,0.4" vw=1280 vh=800 sy=0 updated="2026-12-11T05:30:00Z" domain="example.com"}
![Page Title](stored_attachment.png)
:::
```
All attachment references remain standard Markdown embeds inside the container so `NoteFiles`, Drive sync, `ContainerVault` sealing, and `NoteeLargeViewer` work seamlessly on Desktop, Android, and iOS.

## Maccy Clipboard History & Linked Note
- **Local storage:** `<appDataDir>/clipboard-history/index.json` + `media/` (never synced to Drive). Configurable max unpinned entries (default 200); pinned entries kept indefinitely.
- **Privacy:** Automatically skips concealed/transient/password-manager items (`org.nspasteboard.ConcealedType` / `com.agilebits.onepassword` on macOS; `ExcludeClipboardContentFromMonitorProcessing` / `CanIncludeInClipboardHistory` on Windows), plus user-configurable excluded apps and a Pause/Resume toggle.
- **Palette (`Cmd/Ctrl+Shift+V`) & Popover Tab:** Fuzzy search, 1-9 quick selection, `Enter` to restore & paste into previous app (via `DesktopAutoType`, copy-only fallback without Accessibility permission), `Shift+Enter` plain-text paste, `Cmd/Ctrl+Enter` send to Noteelus, `Cmd/Ctrl+P` pin/unpin.
- **Optional Linked Note Journal (opt-in):** Appends or prepends chronological timestamped entries (with optional source app, consecutive deduplication, and optional image attachments) to a chosen Noteelus note. Never records sensitive/concealed entries, and deleting/clearing Maccy history does not delete entries already archived in the note.

## App Lock & Encrypted Containers
- Captures remain accessible while `AppLock` or a target container is locked; at save time the HUD/Quick-Capture offers inline biometric/password unlock or switching to a plain destination.
- Maccy clipboard history remains usable while locked unless the user enables **Masquer l'historique presse-papiers quand l'app est verrouillée** in Settings.
