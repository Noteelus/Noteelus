# Computer & Phone Sync

Write at your desk on Mac or Windows, then open the same notes, checklists, budgets, and offline maps on your Android phone whenever you are out.

## 1. Install Noteelus on Your Android Phone via QR Code

If Noteelus is already installed on your Mac or Windows PC, you can transfer the Android app directly over your home Wi-Fi:

1. Open **Settings → Install on my phone** on your computer.
2. Scan the QR code with your Android camera (both devices need to be on the same Wi-Fi network).
3. Open the link, allow the install when asked, and launch Noteelus.
4. If your computer is connected to Google Drive, sign in to the same Google account on your phone to pull down your notes.

::media{light="/assets/guide/guide-phone-install.jpg?v=2" dark="/assets/guide/guide-phone-install-dark.jpg?v=2" alt="Noteelus Install on my phone dialog showing a QR code and step-by-step Android installation instructions." caption="Send the Android installer directly from your computer over local Wi-Fi with a QR code."}

## 2. Sync Across Devices With Google Drive & Calendar

Google Drive and Google Calendar sync are optional. When you enable them in **Settings → Google Drive & Calendar**:

- **Private to your own Drive**: Noteelus creates a single `Noteelus` folder in your Google Drive and can only access the files it creates inside that folder. It cannot see your other Drive files or photos.
- **Direct sync**: Data goes straight between your devices and Google Drive with no third-party Noteelus server in between.
- **One Google account per Space**: Sync **Personal** with your personal Gmail, **Work** with your work account, and keep a private Space strictly **Local only**.
- **Single sign-in for Calendar & Drive**: Signing in once connects both Google Drive and Google Calendar (or you can add Calendar-only accounts). Agenda magnets, tasks, weekly goals, and pinned notes sync privately inside your Drive `Noteelus` folder.
- **Conflict safety**: If you edit the same note offline on two devices, Noteelus preserves both versions instead of silently overwriting your edits.

> [!tip] Device-local sign-out
> Disconnecting Google Drive in Settings only signs out that single device. An optional toggle lets you choose whether to keep your local notes on that device or remove them cleanly.

## 3. Save Phone Storage With Smart Media Storage

In **Settings → Google Drive → Default media storage**, decide how attachments are stored on each device:

- **Local**: Keeps every photo, video, and PDF downloaded offline on that device.
- **Large media (≥ 3 MB on Drive)**: Keeps small photos local while storing larger videos and files on Drive, streaming videos on demand when you press Play.
- **All online**: Minimizes local disk usage by fetching attachments only when you open them.

::media{light="/assets/comp-mobile.jpg?v=6" dark="/assets/comp-mobile-dark.jpg?v=6" alt="Noteelus on Android showing a synced travel note." caption="View and edit synced notes on Android (iPhone & iPad coming soon)."}

## 4. Local ZIP Backups & Exports

Even without Google Drive, you can back up or export everything anytime:

- **Automatic local ZIP backups**: Pick any folder on your computer or external drive in **Settings → Backups** to save regular `.zip` archives automatically.
- **Export as PDF or PNG**: Save any note as a printable PDF (preserving tables, charts, and framed maps) or as a high-resolution image.
- **Download as Markdown + `media/`**: Export a note, folder, container, or whole Space. Any referenced photos, videos, or PDFs are bundled automatically into a `media/` folder inside a `.zip` archive so your files stay readable anywhere.
