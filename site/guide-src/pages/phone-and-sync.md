# Computer & Phone Sync

Write at your desk on Mac, Windows, or Linux, open the same notes on your Android phone, or access them in a browser with **Noteelus Anywhere** (`/anywhere/`).

## 1. Install Noteelus on Your Android Phone via QR Code

If Noteelus is already installed on your Mac, Windows, or Linux computer, you can transfer the Android app directly over your home Wi-Fi:

1. Open **Settings → Install on my phone** on your computer.
2. Scan the QR code with your Android camera (both devices need to be on the same Wi-Fi network).
3. Open the link, allow the install when asked, and launch Noteelus.
4. If your computer is connected to Google Drive, sign in to the same Google account on your phone to pull down your notes.

On mobile and web, open **Settings → Notes & data → Install on my computer** to share, copy, or open direct installer links for macOS, Windows, and Linux.

::media{light="/assets/guide/guide-phone-install.jpg?v=3" dark="/assets/guide/guide-phone-install-dark.jpg?v=3" alt="Noteelus Install on my phone dialog showing a QR code and step-by-step Android installation instructions." caption="Send the Android installer directly from your computer over local Wi-Fi with a QR code."}

## 2. Noteelus Anywhere (Web App)

Open [Noteelus Anywhere](/anywhere/) in any modern browser to read and edit your Google Drive-synced notes and encrypted vaults without installing an app:

- **Tab-scoped sign-in**: Reloads stay signed in inside the same tab, with an optional **Remember this device** toggle (off by default) for one-click reconnects.
- **In-memory encrypted playback**: Encrypted photos, audio, and videos decrypt directly in RAM with no unencrypted disk cache.

## 3. Sync Across Devices With Google Drive & Calendar

Google Drive and Google Calendar sync are optional. When you enable them in **Settings → Google Drive & Calendar**:

- **Private to your own Drive**: Noteelus creates a single `Noteelus` folder in your Google Drive and can only access the files it creates inside that folder. It cannot see your other Drive files or photos.
- **Direct sync**: Data goes straight between your devices and Google Drive with no third-party Noteelus server in between.
- **One Google account per Space**: Sync **Personal** with your personal Gmail, **Work** with your work account, and keep a private Space strictly **Local only**.
- **Single sign-in for Calendar & Drive**: Signing in once connects both Google Drive and Google Calendar (or you can add Calendar-only accounts). Agenda magnets, tasks, weekly goals, and pinned notes sync privately inside your Drive `Noteelus` folder.
- **Conflict safety**: If you edit the same note offline on two devices, Noteelus preserves both versions instead of silently overwriting your edits.
- **Comic Library & Explorer order**: Reading progress, bookmarks, metadata edits (`comics-state.json`), external comic folder catalogs (`comics-catalog.json`), comic semantic vectors (`comic-semantic-index.nidx`), and manual Explorer order all sync directly through your Google Drive. On the same Wi-Fi, you can also enable the LAN library server in **Library → Sources** to stream comics to iPad, Android, or another computer.
- **iOS & iPadOS via SideStore**: An unsigned `.ipa` is published alongside the SideStore source at `https://noteelus.github.io/ios/source.json` for wireless installs and renewals.

> [!tip] Device-local sign-out
> Disconnecting Google Drive in Settings only signs out that single device. An optional toggle lets you choose whether to keep your local notes on that device or remove them cleanly.

## 4. Save Phone Storage With Smart Media Storage

In **Settings → Google Drive → Default media storage**, decide how attachments are stored on each device:

- **Local**: Keeps every photo, video, and PDF downloaded offline on that device.
- **Large media (≥ 3 MB on Drive)**: Keeps small photos local while storing larger videos and files on Drive, streaming videos on demand when you press Play.
- **All online**: Minimizes local disk usage by fetching attachments only when you open them.

::media{light="/assets/comp-mobile.jpg?v=7" dark="/assets/comp-mobile-dark.jpg?v=7" alt="Noteelus on Android showing a synced travel note." caption="View and edit synced notes on Android phones and tablets, with iPhone and iPad support in development."}

## 5. Fast Delta Updates & Local ZIP Backups

On macOS, Windows, Linux, and Android, Noteelus downloads compact **delta updates** automatically when upgrading between recent releases, falling back to the full installer whenever needed.

Even without Google Drive, you can back up or export everything anytime:

- **Automatic local ZIP backups**: Pick any folder on your computer or external drive in **Settings → Backups** to save regular `.zip` archives automatically.
- **Export as PDF or PNG**: Save any note as a printable PDF (preserving tables, charts, and framed maps) or as a high-resolution image.
- **Download as Markdown + `media/`**: Export a note, folder, container, or whole Space. Any referenced photos, videos, or PDFs are bundled automatically into a `media/` folder inside a `.zip` archive so your files stay readable anywhere.
