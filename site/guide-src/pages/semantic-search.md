# Semantic & Visual Search

Find notes, PDF documents, photos, videos, voice recordings, and copied snippets by meaning on macOS, Windows, and Linux, even when you do not remember the exact words.

Semantic search is powered locally on your computer by **EmbeddingGemma 2 (Q4, Apache 2.0)** running on ONNX Runtime. Nothing is sent to a remote AI service, and semantic search stays turned off until you choose to enable it and download a pack.

::media{light="/assets/guide/guide-semantic-search.jpg?v=3" dark="/assets/guide/guide-semantic-search-dark.jpg?v=3" alt="Noteelus Semantic search settings showing modular Text, Vision, and Audio model packs, Google Drive index sync, hybrid Quick Search results with Semantic and Visual tags, and the interactive Notes Map constellation." caption="Enable local semantic search in Settings → Local inference, choose which packs to download, and explore related notes in DeepSearch and Notes Map across desktop and phone."}

## 1. Enable & Download Model Packs

1. Open **Settings → Local inference** on desktop.
2. Turn on **Enable semantic search**.
3. Choose the packs you want to download on demand:
   - **Text & documents (~206 MB)**: Indexes notes, whiteboards, `:::webclip` cards, code blocks, page-by-page PDFs, Office files (DOCX, XLSX, PPTX, ODT, ODS, ODP), RTF, Markdown, source-code attachments, MCP search, and clipboard text.
   - **Vision (+109 MB, optional)**: Indexes photos, GIFs, video frames, copied images, and scanned PDFs (first 3 pages) so you can search them by description without adding captions.
   - **Audio (+189 MB, optional)**: Indexes voice recordings and audio attachments by meaning.

Every downloaded file is verified by SHA-256 checksum. When a newer model version is published, Noteelus notifies you with an update banner so you can update or postpone whenever you want.

To keep memory usage at zero when not searching or indexing, the local engine automatically unloads itself from RAM after 5 minutes of inactivity.

## 2. Where Semantic Search Works

Once installed, semantic search works alongside exact keyword search across six places in Noteelus:

- **Quick Search (`⌘P` / `Ctrl+P`) & Explorer**: Exact keyword matches stay at the top for instant feedback, followed after a brief pause by meaning-based results tagged **Semantic**, **Visual**, or **Audio**. Matching PDFs display page badges (`p.N`) and jump straight to that page. Pairing Semantic Search with the [Local AI](/guide/local-ai/) pack also unlocks **Ask my notes** directly inside `⌘P` / `Ctrl+P`.
- **Notes Map (`⇧⌘G` / `Ctrl+Shift+G`)**: Open the side-rail map icon to explore your indexed notes and documents as a topographic contour map with cluster labels, explicit `::note` links, a Local radar view around any selected note, key concepts, closest neighbors, and vectorized passages.
- **Media Library**: Open the **Media** gallery from the toolbar or sidebar and describe what a photo, video, sound, or PDF contains, or select a file and choose **Filter**, then **Show similar files** or **Exclude similar files**.
- **Comic Library**: Index comic series and standalone albums by story, theme, and artwork style (with optional interior pages) to power **In the same spirit** recommendations and semantic search in the Library. Vectors sync compressed as `comic-semantic-index.nidx` via Google Drive.
- **Clipboard History (Maccy)**: Search previously copied text, links, file lists, and screenshots by idea inside the desktop clipboard palette (vectors stay in `clipboard-history/vectors.bin` only on that computer and are pruned immediately when items expire or are cleared).
- **AI Assistants (MCP)**: When the local MCP server is active, `search_notes` supports `hybrid` (default), `lexical`, and `semantic` modes with `modality` and PDF `page` metadata, alongside `find_similar_notes` and `search_attachments`.

## 3. Explore Your Notes Map

::media{light="/assets/guide/guide-notes-map.jpg?v=3" dark="/assets/guide/guide-notes-map-dark.jpg?v=3" alt="Interactive Notes Map in Noteelus showing topographic cluster contours, semantic connections, ::note links, document and media nodes, and the floating glass inspector with key concepts, closest notes, 256D vector waveform, and vectorized blocks." caption="Open Notes Map from the side rail or with ⇧⌘G / Ctrl+Shift+G to explore topographic semantic clusters, note connections, and vectorized passages."}

- **Open the map**: Click the map icon in the side rail or press `⇧⌘G` (`Ctrl+Shift+G` on Windows and Linux).
- **All & Local views**: Switch between **All** (a Swiss topographic field of elevation contours grouping semantic clusters, `::note` links, and optional document, media, or unindexed nodes filtered by Space and similarity threshold) and **Local** (concentric similarity rings centered on the selected note). On phones, the compact two-row header keeps Search, Spaces, and Filters accessible in portrait mode.
- **Floating inspector**: Select any node to inspect its key concepts, closest neighboring notes with similarity percentages, 256D vector waveform, and vectorized blocks, then jump straight to the note or switch to its Local radar view.
- **Automatic re-indexing**: Whenever you edit a note, background indexing updates its vectors automatically. You can also trigger an on-demand re-index from the coverage status popover at the top left of the map or in **Settings → Local inference**.

## 4. Phone & Google Drive Sync

Mobile devices do not download the ONNX models or run heavy AI embeddings locally. Instead, turn on **Sync index via Google Drive** on your computer:

- Your desktop computes compact quantized vectors (256 dimensions, `int8`) and syncs them compressed through your own Google Drive (`semantic-index.nidx`).
- Android and iOS read those synced vectors directly to power the **Notes Map** on your phone with zero extra storage or model compute.
- On the same Wi-Fi network, you can also enable the optional authenticated **LAN query-embedding relay** so your phone sends search queries through your computer's local engine.

## 5. Privacy, Locked Folders & Keychain

- **100% local indexing**: Your text, images, and audio stay on your computer and never leave via an external AI API.
- **Encrypted folders**: Unlocked encrypted folders store AES-GCM sealed vectors only (`sealed-semantic-index.nidx` on Drive), and encrypted audio is decoded strictly in memory without temporary disk files.
- **Locked containers & Keychain**: Locked containers are never opened or listed, and Keychain folders (passwords, 2FA codes, and payment cards) are never indexed. Background indexing also pauses whenever **App Lock** is active.

> [!tip] Easy to turn off or clean up
> You can disable **Semantic search**, remove individual Vision or Audio packs, or delete the entire model folder anytime from **Settings → Local inference** without affecting any note or file.
