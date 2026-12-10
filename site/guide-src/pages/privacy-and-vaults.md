# Private Locked Folders

By default, your notes stay on your own devices without creating an account or sending data to a server. For sensitive folders such as **passports, tax documents, medical records, or a personal journal**, you can lock any **Container** with its own password.

::media{light="/assets/comp-vault.jpg?v=4" dark="/assets/comp-vault-dark.jpg?v=4" alt="Locked Private Vault container and password unlock dialog in Noteelus." caption="Locked folders hide titles, note text, and attached files behind your password or biometrics."}

## Locking a Container

1. Right-click (or click **···**) on any container in the Explorer.
2. Select **Encrypt / Lock folder** and choose a strong password.
3. **Save your one-time Recovery Key** shown right away. Print it, write it down, or keep it in a safe place outside Noteelus.

> [!warning] Keep your Recovery Key safe
> Encryption happens locally on your device. Neither Noteelus nor Google can reset a forgotten container password. Only your password or your Recovery Key can open a locked folder.

## What Gets Encrypted

- **All container contents**: Note titles, note text, custom icons, photos, videos, voice memos, and PDFs are encrypted on your device.
- **Google Drive uploads**: Locked containers and their attachments upload to Google Drive already encrypted, so Drive only stores sealed files.
- **Safe unsealing**: Before removing encryption from a container, Noteelus verifies that all attachments are downloaded locally so no file is left behind.

## Biometrics, Auto-Lock & App Lock

- **Touch ID, Windows Hello & Android biometrics**: Enable biometric unlock in **Settings** to open locked folders quickly on your trusted devices.
- **Auto-lock timer**: Choose when open encrypted containers lock themselves again in **Settings → Lock** (**1 min**, **5 min**, **15 min**, or **On close**), or lock any container immediately from its menu.
- **App Lock**: You can also lock the entire Noteelus app in **Settings** when stepping away from your desk or handing your phone to someone else.
