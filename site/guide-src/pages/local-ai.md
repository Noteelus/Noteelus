# Local AI, Translation & Magic Eraser

On macOS, Windows, and Linux, Noteelus includes optional offline AI tools that run directly on your computer: a local translator, an editor writing assistant, **Ask my notes**, **Magic Eraser** for photos, and inline OCR translation.

These features use local ONNX models (**Qwen3-1.7B INT4**, **LaMa**, **RT-DETR-v2**, and **PP-OCRv5 / Apple Vision / Manga-OCR**) with no cloud API calls. Everything stays off until you download the pack.

## 1. Enable & Download the Local AI Pack

1. Open **Settings → Local inference** on desktop.
2. Install **Comics & BD (~1.7 GB)**. This single pack powers both offline comic translation and all Local AI tools listed on this page. Turn on the translation toggle there if you also translate comics.
3. Optional: add **Manga & Manhwa (~535 MB)** for vertical Japanese, Korean, and Chinese OCR.

If you open a Local AI tool before installing the pack, Noteelus displays a one-click download banner right inside the dialog. Every downloaded file is verified by SHA-256 checksum.

Local ONNX inference runs on desktop only. On Android and iOS, semantic search vectors and comic translations created on your computer sync over Google Drive or LAN so you can browse and read them on your phone.

## 2. Offline Local Translator

Translate text between 14 languages with automatic source language detection, language swap, clipboard paste, **OCR image**, copy, and **Save as note**.

Open **Local Translator** from any of these places:

- **Quick Search (`⌘P` / `Ctrl+P`)**: Select **Local Translator**.
- **Editor toolbar**: Click **Local AI**, then **Local Translator**.
- **Menu bar / system tray**: Left-click `#` and open **Local Translator**.
- **Tiny Noteelus**: Click the **Local Translator** button to translate text from the active tab.
- **Clipboard History**: Click the translate button on any copied text or image item (images are read with local OCR first).

## 3. Writing Assistant & Note Organization

In the note editor toolbar, open the **Local AI** menu to transform the selected text, the current paragraph, or the entire note:

- **Translate selection / paragraph**: Preview the translation, replace the text in place, or insert it below in bilingual mode.
- **Translate entire note**: Translate block by block while keeping Noteelus formatting. Replace the note or save the result as a **New copied note**.
- **Fix spelling & grammar**: Correct typos and phrasing issues.
- **Rewrite**: Choose **More concise**, **Clearer**, or **More formal**.
- **Clean pasted / OCR text**: Remove stray line breaks and recognition artifacts.
- **Summarize key points**: Turn a long note into a short bullet summary.
- **Structure meeting notes**: Organize raw notes into clear sections and takeaways.
- **Extract tasks → Agenda**: Detect actionable tasks, due dates, and priorities, then pick which ones to add to your [Weekly Agenda](/guide/weekly-agenda/).
- **Auto-organize (title, summary, tags)**: Generate a suggested title, short summary, and tags and apply them in one click.

## 4. Ask My Notes (Local Mini-RAG)

Press [[⌘P]] ([[Ctrl+P]] on Windows and Linux), type a natural-language question about your notes, and click **Ask my notes**.

Noteelus gathers relevant passages by combining [Semantic & Visual Search](/guide/semantic-search/) (EmbeddingGemma 2) with lexical search, then streams an answer generated locally by Qwen3-1.7B. Clickable source chips beneath the answer open each cited note directly.

## 5. Magic Eraser on Photos (LaMa)

Remove unwanted objects, blemishes, or text from a photo locally using LaMa inpainting:

1. Open a photo's **•••** menu inside a note and choose **Edit image** (or toggle the tool inside the photo editor on desktop).
2. Select **Magic Eraser** and adjust the **Brush** size.
3. Paint over the element or text you want to remove, then click **Erase**.
4. Use **Undo erase** to revert or **Clear mask** to redraw the selection.

## 6. OCR Translation, Quick Capture & Comics

- **Images inside notes**: Open **••• → Extract text** and use the inline **Translate** bar to translate recognized text, then click **Copy** or **Insert translation**.
- **Post-capture preview card**: After taking a screenshot, click **OCR & Translate** to read and translate text directly.
- **Quick Note capture window**: Use the **Auto-organize** and **Translate** chips on drafted text before saving.
- **Comic translation**: The same Local AI pack powers offline bubble translation, VO/VF switching, and retouching in [Comic Library & Reader](/guide/comic-library/).

## 7. Privacy & Locked Folders

- **100% local processing**: Text, screenshots, photos, and questions are processed on your computer and never sent to an external AI service.
- **Sealed and locked folders**: Locked containers remain untouched. Caches tied to encrypted folders stay encrypted and are purged when locked.

> [!tip] Easy to remove anytime
> You can remove the downloaded model packs or clear translation caches anytime from **Settings → Local inference** without affecting your notes or attachments.
