# Private Locked Folders

By default, Noteelus has no account and no server — your notes never leave your device unless you choose to sync them. When you want extra protection for sensitive documents, finances, or personal journals, you can lock any **Container**.

::media{light="/assets/comp-vault.jpg?v=4" dark="/assets/comp-vault-dark.jpg?v=4" alt="Locked Private Vault container and password unlock dialog in Noteelus." caption="Locked containers keep note titles, text, and attachments sealed until you unlock them."}

## Locking a Container

1. Open the menu (**···** or right-click) on any container in the Explorer.
2. Choose **Encrypt / Lock folder** and set a strong password.
3. **Save your one-time Recovery Key** shown right away (copy, print, or save it somewhere safe outside Noteelus).

> [!warning] Keep your Recovery Key safe
> Encryption happens locally on your device. Neither Noteelus nor Google can reset a forgotten container password — only your password or your Recovery Key can open a locked container.

## What Gets Encrypted

When a container is encrypted:

- Note **titles**, **bodies**, **custom icons**, and **attached files** (images, videos, PDFs, voice memos) are encrypted locally on disk.
- If you sync that Space with Google Drive, sealed notes and sealed attachments upload already encrypted — Google Drive only sees encrypted blobs.
- Unsealing (removing encryption) only runs when all attachments are available locally, ensuring no file is ever left behind.

## Biometric Unlock & Auto-Lock

- **Biometrics / System Unlock**: Enable Touch ID, Windows Hello, or Android biometrics in **Settings** to unlock containers quickly on trusted devices.
- **Auto-Lock**: Choose how quickly open encrypted containers automatically re-lock in **Settings → Lock** (**1 min**, **5 min**, **15 min**, or **On close**). You can also lock a container immediately from its menu anytime.
- **App Lock**: You can also set a lock for the entire Noteelus app in **Settings** for extra privacy when stepping away from your desk.
