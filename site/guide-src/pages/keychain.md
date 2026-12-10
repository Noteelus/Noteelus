# Built-in Keychain

For passwords, 2FA authenticator codes, payment cards, and private recovery notes, Noteelus includes a dedicated **Keychain** container type that is **always encrypted** from the moment you create it.

::media{light="/assets/guide/guide-keychain.jpg" dark="/assets/guide/guide-keychain-dark.jpg" alt="Noteelus Keychain showing logins, live 2FA TOTP code, custom fields, and payment cards." caption="Organize logins with live 2FA codes, payment cards, and secure notes inside an encrypted Keychain."}

## Creating a Keychain

Create a new container in any Space and select **Keychain** (instead of a standard note container). You will set a password and receive a one-time **Recovery Key**, just like a locked folder.

> [!important] Always encrypted
> Plaintext storage is structurally impossible for Keychain entries — every title, password, TOTP secret, and card detail stays encrypted on disk and in Google Drive.

## Entry Types

- **Login**: Username/email, password with strength meter & password history, website URLs, Android package links, live **6-digit 2FA (TOTP)** countdown codes, custom fields (concealed or visible), and notes.
- **Card**: Cardholder name, card number, expiry date, CVV, PIN, and notes.
- **Note / Key**: Arbitrary secrets such as Wi-Fi passwords, SSH keys, software licenses, or paper backup notes.

## Password Generator, Audit & Import

- **Password Generator**: Create strong random passwords or passphrases right when adding or updating a login.
- **Security Audit**: Click the shield icon in the Keychain header to spot reused, weak, or duplicated passwords across entries.
- **CSV Import**: Import existing logins cleanly from standard CSV exports (click the import icon in the Keychain header).
- **Quick Fill & Auto-Clearing Clipboard**: Copying a password or 2FA code starts an automatic clipboard clear timer so secrets do not linger in your system clipboard. On desktop, you can also use **Auto-type** to fill credentials into the active window.
