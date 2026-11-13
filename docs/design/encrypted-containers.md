# Encrypted containers

**Status: design, 12 Nov 2026, for row « K » of `docs/BACKLOG.md`.** The owner: « on peut lock l'app au global mais il faut pouvoir chiffrer/lock aussi un conteneur (avec une icône dédiée quand lock/chiffré) ». His four answers, the same evening, are fixed:

1. Real encryption, with a **recovery key** shown once. Without the password or that key the notes are lost; nobody else can read them, the developer included.
2. Locked, a container shows **only its name and its padlock**: no title, no folder, nothing in the search.
3. On Google Drive its notes are encrypted too, **names and attachments included**; another device asks for the password.
4. **One password per container.**

Paths below are under `composeApp/src/commonMain/kotlin/com/melanoxy/noteelus/` unless said. Containers are designed in `docs/design/containers.md`, menus in `docs/design/menus.md`.

## 1. The threat, in plain words

**It protects the notes of an encrypted container from:**
- someone who holds the device's files: a stolen laptop, a copy of the data folder, the database file, a Time Machine copy made after the encryption;
- a backup: « Tout exporter » and the daily automatic backup hold the container sealed;
- whoever reads the Google Drive account: Google, someone who got into the account, a link shared by mistake;
- another person at the unlocked app: a locked container shows its name only, and opens with nothing but its password or its recovery key.

**It does not protect against:**
- a program that spies on the device while the container is open: malware, a keylogger, screen sharing, a screenshot;
- a weak password: the slow derivation makes each guess cost about half a second, but a short or common password still falls;
- what was written before the encryption: the daily backups and the zips made earlier, Time Machine, blocks of the disk's flash memory that still hold old text (§3 says what the app wipes);
- what leaves the app on purpose: an export, a share, a file opened in another app, the clipboard;
- the opened copy of a video or a sound playing in a note on the desktop, or of a file opened in another app, for as long as it sits in the `open/` folder (§3);
- someone who controls the Drive account putting back an **older** sealed version of a note, or an older key file. An old key file opens with the password it was made with: changing the password re-wraps the key, it does not change it;
- someone who can **write** the files or the Drive account spoiling them: a changed note is refused, never read wrong, but it cannot be brought back; a key file changed on purpose never opens, it reads as a wrong password or as damaged. The device's own copy of the key file is the defence (« What the review of K1 changed », the rule for K5);
- losing **both** the password and the recovery key. Then the notes are gone for good (answer 1).

**What stays visible to someone who holds the files or the Drive account**: the container's name, colour and place; how many notes and folders it holds and which notes share a folder; on the device, which notes are favourites and when one was put in the Corbeille; on Drive, the sizes of the files and when they were sent. Never a title, a folder's name, a text, a file's name, extension or content, or the dates of the notes.

## 2. The cryptography

Standard pieces only, all in the platform: `javax.crypto` and `java.security` on the Mac, Windows and Android (in `java.base`: `tools/installer/runtime-modules.txt` needs nothing new), CommonCrypto on iOS. No new dependency. `AndroidNoteeKeyStore` already uses AES-256-GCM with the item's name bound as associated data; this is the same idea.

| Piece | Choice | Why |
|---|---|---|
| Container key | 32 random bytes per container, from `secureRandomBytes` (`data/lock/LockHash.kt`). It is only ever the input of HKDF-SHA-256, never an AES key itself | One key for all a container holds; a password change touches nothing else. One key, one use |
| Cipher | AES-256-GCM, a fresh random 12-byte nonce for every write, a 16-byte tag | Authenticated: a changed or damaged piece is refused, never read wrong. `AES/GCM/NoPadding` is in every JVM and in Android at the app's minSdk 26; ChaCha20-Poly1305 only comes with Android 28 |
| Bound to each piece | Associated data `noteelus/1/<container uuid>/<kind>/<item uuid>`; kinds `note-head`, `note-body`, `folder-head` for pieces, `file` for a file's stream only | A title cannot be put in another note's place, a head in a body's, a note in another container. The `1` is the format |
| Key of a piece | HKDF-SHA-256 of the container key, no salt, info the piece's associated data: each head and each body has its own key | Random 12-byte nonces are safe for 2^32 writes under one key (NIST SP 800-38D): that count is per note's field, never per container, however long the container lives and however often its notes are saved |
| Note | Two sealed fields: the **head** (title, creation and edit dates, as JSON) and the **body** (the text) | The explorer and the search need the titles of all notes, not their texts |
| Folder | One sealed head (name, creation date) | |
| Sealed field bytes | `0x01` (format), nonce (12), ciphertext and tag | The first byte lets a later format be told apart |
| File (attachment) | Streamed in 64 KiB chunks, as Tink's AES-GCM-HKDF streaming does: a header `NEF1`, the format byte, a 16-byte random salt, a 7-byte nonce prefix; the file key is HKDF-SHA-256 of the container key with that salt; each chunk's nonce is the prefix, the chunk's number (4 bytes) and 1 on the last chunk, 0 before | A large video is never whole in memory, on Android either. A cut, reordered or extended file is refused. A key per file keeps nonces apart however many files there are |
| Wrapped by the password | PBKDF2-HMAC-SHA-256, 600 000 iterations, 16-byte random salt, 32 bytes out: `pbkdf2HmacSha256` of `LockHash.kt` and `LOCK_ITERATIONS`. Its output seals the container key with AES-GCM, associated data `noteelus/1/<uuid>/key-password` | Already in the app on every target and reviewed for the lock; OWASP's count, about half a second on a phone. Argon2id resists graphics cards better but needs a library on each target: the function and its count are written in the key file, so a later version can raise them and re-wrap at the next unlock |
| Wrapped by the recovery key | HKDF-SHA-256 (RFC 5869) of the recovery key's 20 bytes, salt the container's uuid, info `noteelus/1/recovery`; it seals the container key the same way | The recovery key is 160 random bits: nothing to slow down |
| Recovery key | 160 random bits, shown as **8 groups of 5 characters** in Crockford's Base32 (digits and capitals, no I, L, O or U): 4 characters of key and a fifth that checks the group, by Luhn's algorithm mod 32 over the four. Typed back in any case, spaces and dashes ignored, O read as 0 and I or L as 1. Example: `7KQ2M-9XD4R-…` | A person copies 40 characters without help. Luhn mod 32 catches every single wrong character and nearly every swap of two neighbours, and the dialog names the group (« Le groupe 3 ne correspond pas »). Two whole groups swapped pass the checks and fail to open: « Cette clé n'ouvre pas » |
| Key file | A small JSON text: `{"noteelus":"container-key","v":1,"container":<uuid>,"kdf":{"name":"pbkdf2-sha256","iterations":600000,"salt":…},"password":…,"recovery":…,"changed":<millis>,"mac":…,"check":…}`, the binary parts in Base64. `mac` is HMAC-SHA-256 of the fields before it, under a key derived from the container key (HKDF, no salt, info `noteelus/1/<uuid>/key-file`): the proof that someone who held the container key wrote the whole file. `check` is the SHA-256 of the fields before it, `mac` included: a sum against damage, with no key | One file that both devices and Drive keep. The sum tells damage before any password; the mac tells, once a wrap has opened, that nothing else was changed: the other wrap, the date, the count |
| Change of password | The current password (or the recovery key) opens the container key, a new salt and the new password wrap it again: only the key file changes | No note is written again |
| Wrong password or damage | `check` wrong: the key file is damaged (Drive's copy is tried). `check` right and the tag refused: wrong password. The wrap opens and `mac` is wrong: damaged, the same way. Key right and one piece refused: that piece is damaged, the others open | A damaged file never reads as a wrong password, which would send the owner hunting for a password he has. This holds for damage. A file changed on purpose, its sum made again, never opens either: changed in its salt, its count or the wrap being tried it reads as a wrong password, which nothing without the password can tell; changed anywhere else it reads as damaged |
| Versions | `v` and the format byte. A higher one: « chiffré par une version plus récente de Noteelus », and the file is never rewritten or deleted | An older app never damages a newer format |

**What runs where.** The Mac, Windows and Android: everything, through one `expect`/`actual` pair (`aesGcmSeal`, `aesGcmOpen`) beside `LockHash.kt`, a new `Cipher` each time (Java refuses an encryption that reuses a key and nonce, and must never be given the chance). **iOS** compiles and refuses: CommonCrypto has no public GCM (checked in the SDK's `CommonCryptor.h`: CTR is there, GCM is not) and CryptoKit is Swift only. Its `actual` throws `ContainerCryptoUnavailable`; « Chiffrer ce conteneur… » is not offered there, and a locked container says it cannot open on this device. Two ways in later, not chosen now: a CryptoKit bridge written in Swift in `iosApp` and handed to Kotlin, or AES-CTR with HMAC-SHA-256, which CommonCrypto has but which would be a second format.

**The self-test** (`Noteelus --self-test`) gets a check « Container encryption »: a note sealed and opened, a 200 KiB file streamed both ways, PBKDF2 with a small count. ProGuard has broken code before; this proves the shrunk build. Tests use a small count too, as `AppLock` takes `iterations`.

## 3. What is stored where

**The schema changes (version 8): every device's local notes start empty**, as the rule of `docs/BACKLOG.md` allows; they come back from Drive.

| Table | New | In clear | Sealed |
|---|---|---|---|
| `container` | `isEncrypted` | name, colour, position, uuid, deleted, its dates | nothing (answer 2) |
| `containerKey` (new) | `containerUuid`, `keyFile` (the JSON above) | the key file, which only wraps | the container key inside it |
| `folder` | `sealedHead` | id, uuid, container, position, deleted | name, creation date (`name` is `""`, dates 0) |
| `note` | `sealedHead`, `sealedBody`, `waitsForSeal` | id, uuid, folder or container, position, favourite, `deletedAt` | title, text, creation and edit dates (`title` and `content` are `""`, dates 0) |
| `sealedSync` (new) | per sealed item: uuid, kind, container uuid, parent uuid, Drive file id, revision, SHA-256 of the bytes last synced, deleted, whether the base is still an old plain file | all of it | — |
| `sealedConflict` (new) | note uuid, Drive's file id and revision | all of it | — |
| `driveDeleteForGood` (new) | Drive file ids of old plain files | ids only | — |

**Why these and not more.** Positions, favourites and `deletedAt` stay in clear: the manual order, the favourites flag and the Corbeille's automatic emptying are SQL on this device alone, and none tells what a note says. The dates of notes and folders go inside, since they tell when the owner wrote.

**The invariant the build must hold, and a test checks after every test of the lots:** a row of an encrypted container never has a non-empty `title`, `name` or `content`, nor a date other than 0. A path that forgets the cipher then writes nothing readable. Every path that writes these columns today must learn the sealed way:
- `NoteEditorSession`: `save`, `insertNote` (« Note N »), `adoptDraft`; `firstFolderId()` must skip the folders of encrypted containers, or a draft could land in a locked one;
- `NoteDao.rename`, `FolderDao.rename`;
- `ExplorerOrderDao.copyNote`, `copyFolder`, `copyContainer`: they append the « (copie) » suffix in SQL, which would spoil a sealed head;
- `NoteRepositoryImp.createNote` (the demo) and `importNotes`;
- `DriveSyncEngine.importNote` and `writeNote`; `NoteSyncEntity.title` and `content` and `DriveConflictEntity.localText` and `driveText` hold plaintext copies on disk, so a sealed note never has such rows (§6);
- `TrashDao.getTrashedNotesFlow`, which joins titles and names.

**Every read goes through the vault too.** A sealed row read raw has `content = ""`: opened as it is, the editor would show nothing, `savedText` would be `""`, and the first key typed would seal a body holding that key alone, over the real text. So a sealed row never becomes a `NoteEditorState` as it is stored: `openNote`, `reopenAtLaunch`, `notesOf` (which feeds `select`, the note `deleteNote` and `leaveOpenNote` move to, and the count of « Note N ») and the repository's flows get the vault's opened copy, with the title, text and dates of its head and body; while the container is locked they get nothing, and opening returns without a change. The cache of a linked note's values, keyed by `(uuid, updatedInstant)` (`docs/design/note-link.md`), keys on the opened copy's edit date, never on the 0 of the clear column. `DriveSyncEngine` never reads a sealed row as a `SyncedNoteRow`: the sealed pass reads its bytes (§6).

**Attachments on disk.** A file of an encrypted container lives in `<data folder>/sealed/<container uuid>/<uuid>.nfile`: the uuid part of its stored name, no extension. The note's text keeps naming it `a7e2….jpg`; the reader maps that name to the sealed file. A file added to a note of an encrypted container (Média, the paperclip, a drop, a paste) is written sealed at once, never plain first.

**Reading them.** Pictures are opened into memory and handed to Coil from there, never through a file; its memory cache is emptied at each lock. Sounds and videos: Android streams them through a `MediaDataSource` that opens chunk by chunk. JavaFX `Media` on the desktop and « Ouvrir » in the system's app (`FileOpener`) need a path: the file is opened into `<data folder>/open/`, which is emptied when its note is left, at the lock, when the app quits and at each launch.

**No search index and no cache on disk.** The search reads names in memory (`NotesTree.matching`); it stays that way for encrypted containers.

**Never written in clear:**
- `crash.log`: while any container is open, `CrashNet` writes the exception's class and frames, no message (a message can hold text).
- Logs: the cipher's code logs nothing; its exceptions hold no text and no key.
- The api answers file (`ui/screens/composition/ApiAnswerCache.kt`): not written for a note of an encrypted container; its answers stay in memory until the lock.
- Temporary files of exports: none. Exports already write their bytes straight to the file chosen; this stays a rule.
- The clipboard: at the lock it is emptied if it still holds what the app copied from that container (the app keeps a hash of its last copy and where it came from). The recovery key copied is emptied after 2 minutes.
- Android's Recents picture: the window is secure while any encrypted container is open, as `AppLock.keepWindowSecure` does while a lock password exists.
- SQLite's leftovers: `PRAGMA secure_delete=ON` when the database opens, so freed pages are zeroed; after an encryption or a border crossing, `PRAGMA wal_checkpoint(TRUNCATE)` then `VACUUM`. The test that looks for plaintext reads `.db`, `-wal` and `-shm`.

**The device's key stores are not used** (`MacFileNoteeKeyStore`, `WindowsNoteeKeyStore`, `SecretToolNoteeKeyStore`, `AndroidNoteeKeyStore`, `KeychainNoteeKeyStore`): a container key kept there would open the container without its password. The app lock's « Mot de passe oublié ? » (Google sign-in, `AppLock.signInToReset`) never reaches a container.

## 4. Locked and unlocked

**A container locks:**
- by « Verrouiller » in its menu;
- when the app lock falls (`AppLock.lock()`, at launch too): every container locks;
- after a time away: Réglages > Verrouillage, « Conteneurs chiffrés : se verrouillent après 1 min | 5 min | 15 min | À la fermeture », **5 min** at first, through the same `wentAway` and `cameBack` the app lock gets;
- when the app quits or the phone kills it: the key was in memory only.

Every container starts locked at launch.

**The key while open** lives in memory only, in a `ContainerVault` (one per app, in Koin): the 32 bytes, and the opened heads (titles, folder names, dates) for the explorer. A body is opened only for the open note and for the notes its `::note` lines read. At the lock the key's bytes are overwritten with zeros and dropped with the heads. Java cannot wipe strings: the opened texts are left to the garbage collector (§1).

**What the lock does, in this order:**
1. The focus leaves the editor and the pane, so a cell or a field being typed is written into the note, as the app lock does (`LockHolesTest`, « what was typed is saved »).
2. In the session's order (`inOrder`): if the open note is in the container, `save(swapTo(null, null))`. The state replaced, with every key typed until the swap, is sealed and written while the key is still there. Otherwise the open note is saved as it is.
3. The note that was open is remembered in memory; the next unlock of that container opens it again if nothing else was opened since.
4. What shows the container closes: the dialogs about its rows, the « Lier une note » picker, the conflict dialog, an export of one of its notes (cancelled, no half file). The explorer drops its rows from the selection and from Copier and Couper, and closes its row.
5. The clipboard check, the `open/` folder's files of that container, Coil's memory cache, the cache of linked notes' values.
6. The key is zeroed and dropped. Drive sync goes on (§6).

**Nothing typed is lost**: step 2 seals before step 6, under the same lock as every save.

**What the rest of the app shows of a locked container:**

| Where | Shown | Why |
|---|---|---|
| The explorer | Its row: icon, name, no caret, nothing under it. A click asks for its password | Answer 2 |
| The search, the favourites filter | Treated as empty: only its name can match the search; under the filter it is hidden like any container without favourites | A favourite flag would tell something of what it holds |
| A `::note` link to one of its notes | The chip « ↗ <label> · verrouillée », its values #NOM? « <nom> verrouillée »; a tap asks for the password, then opens the note | The label is the linking note's own text; nothing of the locked note is read |
| « Lier une note » | Only the notes of open containers; a locked one is its row, which asks for the password | |
| The last note at launch | Not opened, the editor stays empty, nothing asks | A password at launch would stand before every other note |
| Tabs | None: a locked container is never the open place | |
| The Corbeille (Réglages) | One line per locked encrypted container, deleted or not: « Coffre · verrouillé » and « Déverrouiller »; nothing of its notes. « Vider la corbeille » leaves them | A line per container, whatever it holds, tells no count |
| Drive's warning icon | A conflict of a locked container does not light it until it is open | It would tell that something changed inside |
| « Tout exporter », the daily backup | The container as stored, sealed, open or not (§5) | An open moment must not write its text into the backup folder |
| Télécharger, Importer | Not offered on a locked container; Importer into it asks for the password | |

## 5. Every action at the border

| Action | What happens | Why |
|---|---|---|
| **Chiffrer ce conteneur…** | Allowed when no Drive conflict of it is open (« Réglez d'abord… ») and, when Drive is signed in, after a sync that succeeds (offline: « Google Drive doit être joignable… »). Password twice, then the recovery key, then Continuer. One transaction seals every folder and note of it (those in the Corbeille too), writes its key file, and drops its plain sync rows, the container's (`containerSync`), its folders' (`folderSync`) and its notes' (`noteSync`, which hold text), and any `driveConflict` row of it: the old Drive file ids go into `sealedSync` rows (marked as old plain files) and nothing else of them is kept; then checkpoint and `VACUUM`. Then its files are sealed one by one with a progress; « Arrêter » pauses and the rest goes on at each unlock, the plain copy serving meanwhile; a plain file is deleted once its sealed copy is whole and no plain note names it | The notes are atomic: all sealed or none. Files can be large, so they resume. The sync first means Drive holds nothing newer in clear, and no two devices encrypt it each with its own key |
| **Retirer le chiffrement…** | Its password, then the mirror: one transaction opens every row into the clear columns and drops the key file; files opened one by one with the same progress | |
| **Changer le mot de passe…** | The current password (or « Mot de passe oublié ? » and the recovery key), the new one twice; the key file is re-wrapped with a new salt and goes to Drive | §2 |
| **Utiliser la clé de secours** | The key opens it, then a new password twice is required; the recovery key stays the same | The owner leaves with a password he knows |
| A note or folder **moved** (Couper and Coller, or a drag) **into** an open encrypted container | Sealed in the move's transaction; it **keeps its uuid**, so `::note` links still work; its plain sync row becomes a `sealedSync` row that keeps only the old file; its files are sealed into the container, the plain copy deleted once no plain note names it | Links go by uuid (`docs/design/note-link.md`) |
| **Copied into** it | Sealed copies with new uuids, as every copy; the original and its files stay plain | |
| Into a **locked** container | The drop or Coller asks for its password, and goes on once open; Annuler moves nothing | It cannot be sealed without the key |
| **Moved or copied out** to a plain place | Asks first: « Sortir de « Coffre » ? 3 notes ne seront plus chiffrées. » Then opened into clear columns, its files into plain files | The owner says when his text leaves the encryption |
| Between **two encrypted containers** | Both must be open (the locked one asks); sealed again with the target's key | One key per container (answer 4) |
| **Several rows selected** across the border | One action, one question that counts only the notes leaving the encryption (« 2 des 5 notes sortent de « Coffre » »); all or nothing in one transaction. A locked container's rows cannot be selected: they are not shown | |
| **Supprimer** an encrypted container | Open: as today, its notes to the Corbeille, the question counts them. Locked: no password asked, no count: « Supprimer « Coffre » ? Ce qu'il contient va dans la corbeille ; son mot de passe l'en sort. » Its line stays in the Corbeille | Nothing is lost: the Corbeille and the password bring it back |
| **Restaurer**, delete for good | As today once open. A restored note brings back its container and folder, still encrypted: the key file stays as long as one row of the container exists, deleted or not, and goes with the container's row deleted for good | |
| **Copier** an encrypted container itself | Not offered | A copy needs a new key, a password and its own recovery key: make a new encrypted container and paste into it |
| PDF, picture, Télécharger, Partager, Imprimer of a note **inside** an open container | Allowed; written straight to the file chosen, never through a temporary file; the save step says « Ce fichier ne sera pas chiffré. » | The owner's own act; open question 4 |
| « Tout exporter », the daily backup | The container goes in sealed, as `<name> (chiffré)/` holding its key file and the same `.nnote`, `.nfolder` and `.nfile` files as on Drive, with a `LISEZ-MOI.txt`. Lot K6 lets Noteelus import it back | Otherwise one open moment would write clear text into the backup folder |
| Importer `.md`, `.txt` into it | Sealed on insert | |
| New note, new folder, a rename inside it | Sealed from the first write; a rename seals the head again | |
| The demo | Never makes an encrypted container. One of its containers may be encrypted like any other; a second run still adds nothing (its uuids are fixed) | |

## 6. Google Drive

**The layout.** A plain container stays as today (`DriveSyncEngine.kt`). An encrypted one is a folder of « Noteelus » with a new kind, and everything in it is a flat file named by its uuid:

```
Noteelus/
  Pièces jointes/            plain files only, as today
  Travail/                   a plain container, as today
  Coffre/                    noteelus=sealed-container, uuid, color, deleted   (name readable)
    <container uuid>.nkey    noteelus=container-key       the key file
    <folder uuid>.nfolder    noteelus=sealed-folder, uuid, deleted
    <note uuid>.nnote        noteelus=sealed-note, uuid, folder=<folder uuid or empty>; in Drive's trash = in the Corbeille
    <file uuid>.nfile        noteelus=sealed-file, stored=<uuid part>
```

A `.nnote` file is `{"v":1,"head":…,"body":…}` in Base64; MIME `application/octet-stream`. Folders are files, not Drive folders: the tree shows only through the folder uuid on each note. `appProperties` hold kinds and uuids only: Drive allows 124 bytes per pair, and no ciphertext fits there. No editing date in clear, unlike a plain note's `editedAt`.

**The order of one sync.** Three rules keep the plain pass of today from taking an encrypted container for one deleted on Drive, then dropping its notes (`finishContainers`, `finishFolders`, `dropLocal`):
- `DriveClient.listItems()` asks for the sealed kinds too, in the same listing, so a device sees `sealed-container` and its files;
- the hand-off runs first: a container plain here and sealed on Drive is turned into an encrypted one here (below) before the plain pass looks at anything;
- the plain pass then leaves out every container that is encrypted here and everything in it, its folders and notes by their place, not only the uuids of sealed notes. The sealed pass runs after it, per encrypted container.

**A second device** gets the container, its key file and its sealed files at its next sync, before any password: its row shows locked; the password or the recovery key opens it with the key file Drive brought.

**Sync while locked.** A sealed item is compared by its bytes, never by its text: here, the SHA-256 of its sealed bytes, its parent and whether it is deleted; on Drive, its revision, parent and trash; the `sealedSync` row holds both as they were at the last sync. One side changed: its bytes are copied to the other, which needs no key. A field is sealed again only on a real edit (the session already skips a save with nothing new), so equal bytes mean nothing changed, and a sync cut after Drive took the bytes finds both sides equal and only saves the row. A note brought into the open note goes through `holdForDrive` and `replaceOpenText`, opened, as today.

**Encryption on Drive**, after the local one, in this order: (1) the key file and every sealed item go up into the container's Drive folder, as new kinds that the plain pass and old apps never list; (2) the container's folder turns to `sealed-container`; (3) every plain file of its notes and folders, and every plain attachment no plain note names, is **deleted for good** (`DriveClient.delete`, never the trash), those in Drive's trash too: their revisions go with them. The ids wait in `driveDeleteForGood`, so a cut sync goes on where it was. Removing the encryption is the mirror. Why: no device ever sees the container without its notes, and no clear copy stays in Drive's trash or revision history.

**A border crossing** (a note moved into, out of, or between encrypted containers) is handled by the sealed pass only: the plain pass never imports, writes or deletes a uuid that is sealed here (the unique index on `note.uuid` would refuse a second row anyway). The new file goes up first, then the old one is deleted for good if Drive still has the revision remembered; otherwise it is a conflict.

**A device that held the container in clear** (updated, it finds `sealed-container` at its next sync): it takes the key file, marks the container encrypted and locked, drops the container's and its folders' plain sync rows (their folders are taken from Drive's sealed folders), and for each of its notes: unchanged since its last sync, it is replaced by Drive's sealed twin, its clear columns emptied and its plain sync row dropped; changed here or new, it is kept aside (`waitsForSeal`), hidden from the explorer, sealed at the first unlock on this device and sent as an edit, or as a conflict if Drive's twin changed too. Then `VACUUM`.

**Conflicts.** Changed on both sides: a `sealedConflict` row with Drive's file id and revision only, no text; nothing is written on either side. It waits for the container to be open; then both sides are opened (Drive's downloaded then). Equal texts: settled without asking. Otherwise the owner's three choices as today: « Garder la plus récente » (the edit dates inside the heads), « Garder celle de cet appareil », « Fusionner à la main » (both texts between markers, sealed). Two key files (the password changed on two devices): the one with the later `changed` wins on both; they wrap the same key, so no note is lost; the other password stops working, the recovery key always works.

**Attachments.** A sealed file cannot be found by reading notes while locked (`attachmentNamesOf` reads text), so sealed files sync by listing: each one here and not on Drive goes up, each one on Drive and not here comes down, locked or not; one is deleted on Drive only with its container deleted for good. The plain copy in « Pièces jointes » of a file now sealed here, that no plain note here names, is deleted for good: the one exception to « sync never deletes a file ». A plain note on another device that still named it (only a copy made there and not synced yet) would then show « Réessayer »; that is accepted.

**A device that has not updated the app.** Its listing asks for its own kinds only, so it never sees a sealed item. It sees the container gone from Drive: its unchanged notes go to its Corbeille; a note it changed meanwhile is sent back in clear, in a plain container of the same uuid. The new app treats any plain item whose uuid is sealed here as a border crossing: its text becomes an edit or a conflict at the next unlock, and the plain file is deleted for good. Even so: **update every device before encrypting a container that already holds notes.** The schema change of this build empties every device's notes anyway, so each must update.

**Two devices encrypting the same container** within one sync of each other cannot happen once the sync-first rule holds. If it ever does, Drive keeps the oldest key file; the other device turns its own into a copy with new uuids at its next unlock.

## 7. The UI, screen by screen

Everything in the app's own components: `NoteeMenu` and `NoteeMenuEntry` (`docs/design/menus.md`), `NoteeDialogBox` with its fields list as `SetPasswordDialog` and `LockPasswordDialog` use it (`ui/components/items/lock/LockDialogs.kt`), `NoteeIconButton`, the segments of Réglages. Both themes, a phone's width, hover, pressed and focus states; pictures looked at before merging.

**The explorer's row.** Locked: the chosen icon (§8) in the container's colour, its name bold as a container's, no caret, nothing under it; a click or Enter opens « Déverrouiller »; it can still be dragged among containers. Open: the open icon, and it opens and closes as any container. On a phone the same, a tap for the click.

**The container's menu** (groups as `menus.md` orders them, the encryption group just before Supprimer):

| State | Entries |
|---|---|
| Plain | Renommer, Couleur \| Nouveau dossier, Nouvelle note \| Copier, Couper, Coller \| Chiffrer ce conteneur… \| Supprimer |
| Open | Renommer, Couleur \| Nouveau dossier, Nouvelle note \| Couper, Coller \| Verrouiller, Changer le mot de passe…, Retirer le chiffrement… (and « Reprendre le chiffrement (12 fichiers) » while files are left) \| Supprimer |
| Locked | Déverrouiller… \| Renommer, Couleur \| Changer le mot de passe… \| Supprimer |

Icons: Chiffrer and Verrouiller the padlock (`ActionbarIconPack.Lock`), Déverrouiller Tabler's `lock-open`, Changer le mot de passe `key`, Retirer le chiffrement `lock-off`, drawn with `tablerOutline` as the pack's other icons.

**« Chiffrer « Coffre » »**, three steps in one dialog:
1. The text, « Mot de passe » and « Confirmer le mot de passe », the line « 8 caractères au moins. Les sauvegardes faites avant aujourd'hui gardent ces notes en clair. » Continuer is enabled when both match and are 8 characters or more; « Les mots de passe diffèrent » as the lock says it.
2. « Votre clé de secours »: the 8 groups in a monospace block, two lines of four (four lines of two on a phone), selectable; three buttons Copier, Enregistrer…, Imprimer…; the box « Je l'ai mise en lieu sûr »; Continuer is enabled only once it is ticked. Annuler here encrypts nothing. Enregistrer writes through the save dialog a `.txt` named « Noteelus - clé de secours - Coffre » with the key, the container's name, the date and two lines saying what it is; never the password. Imprimer opens the system's print dialog with one page, with no file: `java.awt.print.PrinterJob` on the desktop, `PrintManager` with a `PrintedPdfDocument` on Android.
3. The progress: « Chiffrement de « Coffre »… », a bar, « 12 / 40 fichiers », Arrêter. At the end it closes and says « « Coffre » est chiffré. » The container stays open.

**« Déverrouiller « Coffre » »**: « Mot de passe », the button Déverrouiller, the text button « Utiliser la clé de secours », Annuler. While the derivation runs: « Vérification… ». Wrong: « Mot de passe incorrect. », then « Réessayez dans 4 s. »: 1 s, doubling, at most 30 s, per container, in memory, as `AppLock.check` waits. Damaged key file here and on Drive, a newer format, iOS: the messages of the table below, with Annuler only.

**« Clé de secours de « Coffre » »**: one monospace field that capitalises and groups as it is typed; « Le groupe 3 ne correspond pas : vérifiez-le. », « Cette clé n'ouvre pas « Coffre ». »; once it opens, « Choisissez un nouveau mot de passe » twice, then Déverrouiller.

**« Changer le mot de passe de « Coffre » »**: « Mot de passe actuel », « Nouveau mot de passe », « Confirmer le mot de passe », the text button « Mot de passe oublié ? » that leads to the recovery key.

**« Retirer le chiffrement de « Coffre » ? »**: the text, « Mot de passe », the red button « Retirer le chiffrement », then the progress of step 3.

**Questions at the border**: « Sortir de « Coffre » ? » with the count and Sortir; « Copier hors de « Coffre » ? »; the locked container's Supprimer (§5).

**Réglages > Verrouillage**: a row « Conteneurs chiffrés », « Se verrouillent après » with the segments « 1 min | 5 min | 15 min | À la fermeture », the line « Ils se verrouillent aussi avec l'app. »

**The Corbeille**: the line per locked container (§4).

**New strings** (the existing `lock_password`, `lock_confirm_password`, `lock_passwords_differ`, `lock_wrong_password`, `lock_wait` and `dialog_box_dismiss_button` are reused):

| Key | Français | English |
|---|---|---|
| `container_encrypt` | Chiffrer ce conteneur… | Encrypt this container… |
| `container_lock` | Verrouiller | Lock |
| `container_unlock` | Déverrouiller… | Unlock… |
| `container_change_password` | Changer le mot de passe… | Change password… |
| `container_remove_encryption` | Retirer le chiffrement… | Remove encryption… |
| `container_resume_encryption` | Reprendre le chiffrement (%1$d fichiers) | Resume encryption (%1$d files) |
| `encrypt_title` | Chiffrer « %1$s » | Encrypt “%1$s” |
| `encrypt_text` | Ses notes, ses dossiers et ses fichiers seront chiffrés sur cet appareil et sur Google Drive. Sans le mot de passe ni la clé de secours, personne ne pourra les lire, pas même nous. | Its notes, folders and files will be encrypted on this device and on Google Drive. Without the password or the recovery key, nobody can read them, not even us. |
| `encrypt_rule` | 8 caractères au moins. | At least 8 characters. |
| `encrypt_old_backups` | Les sauvegardes faites avant aujourd'hui gardent ces notes en clair. | Backups made before today still hold these notes unencrypted. |
| `encrypt_delete_old_backups` | Supprimer les sauvegardes automatiques faites avant | Delete the automatic backups made before |
| `encrypt_continue` | Continuer | Continue |
| `encrypt_needs_drive` | Google Drive doit être joignable pour chiffrer ce conteneur : vos autres appareils doivent l'apprendre. | Google Drive must be reachable to encrypt this container, so that your other devices learn it. |
| `encrypt_conflicts_first` | Réglez d'abord les conflits Google Drive de ce conteneur. | Settle this container's Google Drive conflicts first. |
| `recovery_title` | Votre clé de secours | Your recovery key |
| `recovery_text` | Elle ouvre « %1$s » si vous oubliez le mot de passe. Elle ne sera plus jamais affichée. | It opens “%1$s” if you forget the password. It will never be shown again. |
| `recovery_copy` | Copier | Copy |
| `recovery_save` | Enregistrer… | Save… |
| `recovery_print` | Imprimer… | Print… |
| `recovery_kept` | Je l'ai mise en lieu sûr | I have put it somewhere safe |
| `recovery_copied` | Clé copiée. Le presse-papiers sera vidé dans 2 minutes. | Key copied. The clipboard will be cleared in 2 minutes. |
| `recovery_file_name` | Noteelus - clé de secours - %1$s | Noteelus - recovery key - %1$s |
| `encrypting` | Chiffrement de « %1$s »… | Encrypting “%1$s”… |
| `decrypting` | Retrait du chiffrement de « %1$s »… | Removing the encryption of “%1$s”… |
| `encrypting_files` | %1$d / %2$d fichiers | %1$d / %2$d files |
| `encrypt_stop` | Arrêter | Stop |
| `encrypt_paused` | La suite se fera au prochain déverrouillage. | The rest will be done at the next unlock. |
| `encrypt_done` | « %1$s » est chiffré. | “%1$s” is encrypted. |
| `decrypt_done` | « %1$s » n'est plus chiffré. | “%1$s” is no longer encrypted. |
| `unlock_title` | Déverrouiller « %1$s » | Unlock “%1$s” |
| `unlock_button` | Déverrouiller | Unlock |
| `unlock_checking` | Vérification… | Checking… |
| `unlock_use_recovery` | Utiliser la clé de secours | Use the recovery key |
| `unlock_damaged` | Le fichier de clé de « %1$s » est abîmé sur cet appareil et sur Google Drive. | The key file of “%1$s” is damaged on this device and on Google Drive. |
| `unlock_newer` | « %1$s » a été chiffré par une version plus récente de Noteelus. Mettez l'app à jour. | “%1$s” was encrypted by a newer Noteelus. Update the app. |
| `unlock_unavailable` | Les conteneurs chiffrés ne s'ouvrent pas encore sur cet appareil. | Encrypted containers cannot be opened on this device yet. |
| `recovery_enter_title` | Clé de secours de « %1$s » | Recovery key for “%1$s” |
| `recovery_enter_label` | Clé de secours | Recovery key |
| `recovery_group_wrong` | Le groupe %1$d ne correspond pas : vérifiez-le. | Group %1$d does not match: check it. |
| `recovery_wrong` | Cette clé n'ouvre pas « %1$s ». | This key does not open “%1$s”. |
| `recovery_new_password` | Choisissez un nouveau mot de passe. | Choose a new password. |
| `change_password_title` | Changer le mot de passe de « %1$s » | Change the password of “%1$s” |
| `change_password_current` | Mot de passe actuel | Current password |
| `change_password_new` | Nouveau mot de passe | New password |
| `change_password_forgot` | Mot de passe oublié ? | Forgot the password? |
| `change_password_done` | Mot de passe changé. | Password changed. |
| `remove_encryption_title` | Retirer le chiffrement de « %1$s » ? | Remove the encryption of “%1$s”? |
| `remove_encryption_text` | Ses notes et ses fichiers seront de nouveau écrits en clair sur cet appareil et sur Google Drive. | Its notes and files will be written unencrypted again on this device and on Google Drive. |
| `remove_encryption_button` | Retirer le chiffrement | Remove encryption |
| `move_out_title` | Sortir de « %1$s » ? | Move out of “%1$s”? |
| `move_out_text` (plural) | %1$d note ne sera plus chiffrée. / %1$d notes ne seront plus chiffrées. | %1$d note will no longer be encrypted. / %1$d notes will no longer be encrypted. |
| `move_out_some` | %1$d des %2$d notes sortent de « %3$s » et ne seront plus chiffrées. | %1$d of the %2$d notes leave “%3$s” and will no longer be encrypted. |
| `move_out_button` | Sortir | Move out |
| `copy_out_title` | Copier hors de « %1$s » ? | Copy out of “%1$s”? |
| `copy_out_text` | Les copies ne seront pas chiffrées. | The copies will not be encrypted. |
| `delete_locked_text` | Ce qu'il contient va dans la corbeille ; son mot de passe l'en sort. | What it holds goes to the bin; its password brings it back. |
| `export_not_encrypted` | Ce fichier ne sera pas chiffré. | This file will not be encrypted. |
| `note_link_locked` | ↗ %1$s · verrouillée | ↗ %1$s · locked |
| `note_value_locked` | %1$s verrouillée | %1$s locked |
| `note_damaged` | Cette note est abîmée et ne peut pas être lue. | This note is damaged and cannot be read. |
| `trash_locked_line` | %1$s · verrouillé | %1$s · locked |
| `settings_containers` | Conteneurs chiffrés | Encrypted containers |
| `settings_containers_after` | Se verrouillent après | Lock after |
| `settings_containers_at_close` | À la fermeture | On close |
| `settings_containers_note` | Ils se verrouillent aussi avec l'app. | They also lock with the app. |

## 8. The icon: four options for the owner

Drawn in the explorer as it renders (`Bonsai` with `ExplorerBonsaiStyle`, the panel's `tertiaryContainer`, 22 dp icons at density 2), each picture with **Travail** plain and open, **Personnel** encrypted and open, **Coffre** locked. In `docs/design/encrypted-containers/`:

| | Locked | Open | Pictures |
|---|---|---|---|
| Close-up of all four, real size and large | | | `0-apercu-light.png`, `0-apercu-dark.png` |
| **1. Cadenas au coin** | the box and a closed padlock at its lower right | the box and an open padlock | `1-cadenas-au-coin-light.png`, `-dark.png` |
| 2. Boîte scellée | the box with a band over its lid and a keyhole | the plain box, no badge | `2-boite-scellee-light.png`, `-dark.png` |
| 3. Coffre-fort | a safe with its dial | the safe, its door open | `3-coffre-fort-light.png`, `-dark.png` |
| 4. Bouclier | a shield with a keyhole | the shield with an open padlock | `4-bouclier-light.png`, `-dark.png` |

**Recommended: 1, « Cadenas au coin ».** It keeps the box he chose for containers on 11 November, the padlock says locked or open in both states, it reads at 22 dp in both themes, and it is how the app already draws « Nouveau conteneur » (`BoxPlus`, the box with a badge at the same corner). Option 2 makes an open encrypted container look like a plain one; 3 and 4 drop the box.

The whole icon takes the container's colour (`nodeIconTint` tints one colour); a badge of another colour would need a change to `BonsaiStyle`. The paths, for `tablerOutline` in `ui/icons/actionbariconpack/TablerOutline.kt` (24 units, stroke 2):

```
1 locked  "M20 10.5v-3l-8 -4.5l-8 4.5v9l8 4.5" "M12 12l8 -4.5" "M12 12l0 9" "M12 12l-8 -4.5"
          "M14 17.5a1 1 0 0 1 1 -1h6a1 1 0 0 1 1 1v3.5a1 1 0 0 1 -1 1h-6a1 1 0 0 1 -1 -1z" "M16 16.5v-2a2 2 0 1 1 4 0v2"
1 open    the same, its last path "M16 16.5v-3.5a2 2 0 0 1 4 0"
2 locked  the box (Box) + "M16 5.25l-8 4.5v3.5" "M15.1 13.6a.9 .9 0 1 0 1.8 0a.9 .9 0 1 0 -1.8 0" "M16 14.5v2"
2 open    the box (Box)
3 locked  "M3 6a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v11a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2z" "M9 11.5a3 3 0 1 0 6 0a3 3 0 1 0 -6 0"
          "M12 11.5l1.5 -1.5" "M6 19v2" "M18 19v2"
3 open    "M9 6a2 2 0 0 1 2 -2h8a2 2 0 0 1 2 2v11a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2z" "M9 4.5l-6 2v12l6 1.5"
          "M5 12.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0" "M12 11.5h6" "M12 19v2" "M19 19v2"
4 shield  "M12 3a12 12 0 0 0 8.5 3a12 12 0 0 1 -8.5 15a12 12 0 0 1 -8.5 -15a12 12 0 0 0 8.5 -3"
4 locked  shield + "M11 11a1 1 0 1 0 2 0a1 1 0 1 0 -2 0" "M12 12l0 2.5"
4 open    shield + "M9 13a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v2.5a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z" "M10.5 12v-2.5a1.5 1.5 0 0 1 3 0"
```

## 9. The lots, in build order

| Lot | Delivers | Risk | Tests that prove it | Who, hours |
|---|---|---|---|---|
| **K1** The cipher | `aesGcmSeal`/`Open`, HKDF, SHA-256, the file stream, the key file (make, open by password or recovery key, re-wrap), the recovery key (make, show, read back, check); iOS refusing; the self-test check | Low, but everything rests on it | Known-answer vectors (GCM, HKDF RFC 5869, PBKDF2); round trips; a wrong password and a damaged key file told apart; a head in a body's place, a note's field in another note's, another container's: refused; a file cut, reordered or extended: refused; every single wrong character of a group, at every place, named by its group; a newer `v` refused without a write | Opus, 4 |
| **K2** Storage and the lock | Schema 8; `ContainerVault`; the repository's view (tree, search, favourites, links, Corbeille, counts) opening heads in memory; every write path of §3 sealed; `firstFolderId` skipping encrypted folders; the lock sequence; encrypt and remove locally with the files' job; password change and recovery; `secure_delete`, checkpoint, `VACUUM`; crash log, api answers, clipboard, `open/` folder, Coil, Android's secure window | **High**: it writes notes. Heavy review: three runs, 10 mutations, the three targets built | Nothing readable: a marker string in titles, names, texts and files is not found in `.db`, `-wal`, `-shm` or the data folder after encrypting; the invariant of §3 after every test; nothing typed lost: a burst of keys, a cell being typed, then Verrouiller, unlock, the text is there; a sealed note opened and one key typed: its body is the old text and that key; nothing opens while locked; the open note, tabs, dialogs and selection gone at the lock; links, search, favourites, last note, Corbeille as §4; a damaged row shows as damaged, the others open; encrypt then remove gives the same notes byte for byte; a draft never lands in a locked container | Opus, 12 |
| **K3** The UI | The row and its icon (the owner's choice), the menus, the five dialogs, the border questions, Réglages' row, the Corbeille line, the strings in both languages | Low to medium | The dialog flows (Continuer held until the box is ticked, the wait after wrong tries, a group named); pictures in both themes and at a phone's width, looked at | Gemini for the dialogs' layout, checked by Opus; 6 |
| **K4** The border | Cut, copy, paste, drag and several rows across the border; files sealed and opened with them; a locked target asking; Supprimer while locked; exports straight to their file with the line; « Tout exporter » and the backup sealed | High: it moves notes | A move in and out keeps the uuid and the links; a copy gets new uuids; several rows, all or nothing; no plain copy left of a moved note or its files; a backup made while open holds no marker string | Opus, 8 |
| **K5** Drive | The sealed kinds and layout, the sealed pass, encryption and its removal on Drive in their order, border crossings, the second device, conflicts waiting for the unlock, sealed files by listing, the clean-up after an old app | **High**: it syncs. Heavy review | Against the fake Drive only (tests never reach a real service): two devices, A encrypts, B sees it locked and opens it with the password, then the recovery key; A's own next syncs after the encryption keep every note, on A and on Drive; sync while locked moves bytes both ways; a conflict made while locked, settled at the unlock, equal texts settled alone; no marker string in any file, name or `appProperties` of the fake Drive; every old plain file deleted for good, not trashed; a note moved in on A while B edits it in clear; an old app's plain re-creation cleaned up; a sync cut at every step finishes at the next | Opus, 10 |
| **K6** Back from a zip | Importer reads a sealed container's folder from « Tout exporter » or a backup and brings it back locked, when its uuid is not here | Low | Export, empty the database, import, open with the password | Sonnet, checked by Opus; 3 |

About 43 h. K1, then K2; K3 can start on K2's interfaces; K4 and K5 after K2; K6 last.

**Only the owner's hands or the real Drive can try:** a real `files.delete` under `drive.file` on a file in Drive's trash, and that its revisions are gone after it; the encryption seen by the Mac and the Pixel through the real Drive; the derivation's time on the Pixel and on Windows; the print dialogs (Mac, Windows, Android) and the save dialogs; the secure window on the Pixel; how the dialogs feel; which icon.

## 10. Open questions for the owner

1. **Touch ID or the fingerprint to open a container?** Recommended: not now. The password only, so the container's key is never in the system's key store. It can come later behind the system's prompt, as the app lock does.
2. **Should the container's name be hidden on Drive too?** Recommended: no. It stays readable as on the device; hidden, another device could only show « Conteneur chiffré » until the password is typed, which goes against answer 2 there. A neutral name is the way if the name itself says too much.
3. **When does an open container lock by itself?** Recommended: with the app lock, and after 5 minutes away; Réglages offers 1, 5 or 15 minutes, or only when the app closes.
4. **May a note of an open encrypted container be exported in clear** (PDF, picture, Télécharger, Partager, Imprimer)? Recommended: yes, as his own act, with the line « Ce fichier ne sera pas chiffré »; « Tout exporter » and the daily backup always keep the container sealed.
5. **The 7 daily backups made before the encryption hold the container in clear.** Recommended: step 1 of the « Chiffrer » dialog offers the box « Supprimer les sauvegardes automatiques faites avant », ticked. Only files named `Noteelus-auto-*.zip` (`AutoBackup.kt`), which the app made, are deleted; his own zips are left alone.

## The owner's answers of 12 November, 22:00 (they settle the open questions)

- **The icon:** the padlock at the box's corner, « pourquoi pas, mais c'est difficilement lisible »: the direction is kept, the drawing is not. Three more legible versions were shown to him in the conversation (a larger filled padlock; the padlock on a disc that parts it from the box; the padlock in the middle of the box's face). Build the icon only once he has chosen. **Chosen at 22:20, after two more rounds of pictures (he liked none of the padlock-on-the-box drawings): « D, le cadenas remplace la boîte ».** In the explorer an encrypted container's row shows, in the container's colour and at the box's place and size, a CLOSED PADLOCK when it is locked and an OPEN PADLOCK when it is unlocked; a container that is not encrypted keeps its box. The icons are the app's own padlocks (the lock's, in the icon pack), not a new drawing. Section 8's four options are history.
- **Locks by itself:** with the app lock, at close, and after 5 minutes away (Réglages: 1, 5, 15 minutes, or only at close).
- **Touch ID, the fingerprint: YES** (against the recommendation of this document). So, per container and per device, an opt-in « Ouvrir avec Touch ID / l'empreinte sur cet appareil », off by default, asked for after a successful password. What it costs must be built and SAID honestly in the dialog: the container's key is then kept on that device. On Android it is kept by the system's key store under a key that only a fresh fingerprint or the phone's code releases: real protection. On the Mac the app has no Apple signature, so it cannot keep a key behind Touch ID in the Keychain; the key is kept in the app's private file store (encrypted for this Mac, see MacFileNoteeKeyStore) and Touch ID is a check the app makes before using it: it stops a person at the keyboard, not a program run by the same user. On Windows: not offered. The password and the recovery key keep working everywhere; turning the option off deletes the kept key.
- **Exporting a note in clear from an unlocked container: yes**, as his own act, with the line « Ce fichier ne sera pas chiffré ». « Tout exporter » and the daily backup keep the container encrypted.
- Not asked again, the document's recommendations stand: the container's name stays readable on Drive; the « Chiffrer » dialog offers to delete the app's earlier daily backups, box ticked.

## Decided while building K1, 12 November

The cipher is in `data/cipher/` (`ContainerCipher` is what K2 calls). Where §2 left a choice open, the safest standard answer was taken:

- **A password becomes the same bytes on every device: UTF-8 of its NFC form** (RFC 8265's OpaqueString, NIST SP 800-63B ask for a normalisation). An « é » typed as one character or as « e » and its accent opens the same key file. A key file travels between devices, which the lock's hash never did.
- **PBKDF2 is written once in common code over the platform's HMAC-SHA-256**, not called through `LockHash.pbkdf2HmacSha256`: that one takes a `String` and leaves the encoding of characters to each provider (Android's is Bouncy Castle, not Java's own), which no test here can see. It is the same loop as Java's `PBKDF2WithHmacSHA256`; a test shows both give the same bytes and RFC 7914's vectors. 600 000 iterations: **70 ms on this Mac in the app's Java 21** (the self-test's line), 600 ms in the Java 17 of the tests, **220 to 490 ms on the Android 15 emulator of this Mac, as busy as it was, and about 1 050 ms on its Android 7.0 one** (the review's run, below). The Pixel 6a itself is not measured: about 0.4 to 1 s is expected.
- **The recovery wrap** has the associated data `noteelus/1/<uuid>/key-recovery`; its HKDF salt is the UTF-8 of the container's uuid as written (lower case, dashes).
- **Uuids** are read with `Uuid.parse` and written lower case with dashes in every associated data; a text that is not a uuid is refused before anything is sealed, so no « / » can make two readings of one.
- **The file stream**: 64 KiB of plain text per chunk, 65 552 bytes sealed; the header is 28 bytes; HKDF's info is the file's associated data `noteelus/1/<container uuid>/file/<file uuid>`, and each chunk's associated data is the header followed by that text. An empty file is the header and one empty last chunk. Refused: a header alone, a chunk not marked last that ends the file, any byte after the last chunk. A chunk is written only once its tag is checked, but a cut file shows at its end: **on a refusal what was written is thrown away, and the cipher does it itself** (the review, below).
- **`check`** is the SHA-256 of the file's exact UTF-8 text from `{` to the comma before `"check"`, in Base64. It is checked before anything else is read, whatever `v` says: this rule never changes with the version, so a damaged file is never taken for a newer one. A line end after the file is not damage. With the check right: a higher `v`, another `kdf.name` or more than 10 000 000 iterations is « plus récente » (an old app never hangs on a raised count); fewer than 600 000 iterations, or a field version 1 does not write, is damage. Both bounds are checked before a single round is run. A key file of another container is damaged for this one, never a wrong password.
- **Changing the password takes the current password or the recovery key**, never an open key: the cipher cannot write a key file that wraps a wrong key. A later version with a higher count raises it by the same call with the same password; this version reads any count from its own to 10 000 000.
- **iOS**: `ContainerCipher.onThisSystem()` gives `NotOnThisSystem`, a typed answer, instead of an `actual` that throws `ContainerCryptoUnavailable`; no primitive exists there to be reached.
- **The recovery key**: the 160 bits are read first bits first, 5 at a time; Luhn mod 32 doubles the rightmost of the four values. Spaces, dashes, the Unicode dashes and minus are ignored; U or any other character outside the alphabet names its group. A key typed in 8 groups names the first wrong group, a short or long one included. A key of the wrong length typed in one run names nothing: it is `WrongLength`, and **K3 needs a string for it** (« La clé a 39 caractères sur 40. »), which §7's table lacks. Measured: Luhn mod 32 catches 99.7 % of swaps of two neighbours.
- **What cannot be wiped**, said in the code: Java's copies of a key (`SecretKeySpec`, AES's round keys), the `String` Java's `Normalizer` returns for a password typed decomposed, the `String` a dialog needs to show the recovery key, and the password a Compose text field holds as a `String`: K3 keeps it no longer than its dialog.
- **The self-test's line** is « container cipher » (§2 said « Container encryption »). Its key file is at 600 000 iterations, the only count the app's cipher has, and its first unlock is timed, so the Windows report gives that machine's wait.

## What the review of K1 changed, 12 November

A second reading of the cipher, line by line, before anything is stored with it. What it changed in the format and in what K2 calls:

- **A key per piece (format).** The container key was the AES key of every head and body for the container's whole life, and HKDF's input for the files as well: one key, two uses, and a count of random nonces that only grew. Now a piece's key is HKDF-SHA-256 of the container key, no salt, info its associated data (§2). The sealed bytes keep their shape (`0x01`, nonce, ciphertext and tag); `seal` and `open` are called as before.
- **A file is not a piece.** `PieceKind` is `NoteHead`, `NoteBody`, `FolderHead`; the label `file` belongs to the stream alone, so no piece can share the info of a file key's derivation.
- **The count is not the caller's.** `newKey`, `changePassword` and `resetPassword` take no `iterations`: `ContainerCipher.onThisSystem()` writes 600 000 and refuses a key file that claims fewer, as damage, before it derives anything. A test builds its own: `ContainerCipher(checkNotNull(platformCipherSuite()), 1_000)` (the constructor is internal); **K2's vault takes the cipher as a parameter** so that its tests can.
- **A refused file is thrown away by the cipher.** `openFile` takes an `OpenedFileSink`: `write`, and `discard()`, which the cipher calls on every refusal and every exception (delete the `open/` file, empty the buffer). `openFileInMemory` gives a picture's bytes only once the whole file is checked. A container locked while one of its files is being opened gives no chunk more.
- **An empty new password is refused** (`IllegalArgumentException`); how long a password must be stays the dialog's rule. A wiped recovery key throws rather than reading as a key that does not open.
- **The key file is sealed under the container key (format).** `check` is a sum with no key: whoever can write the file, on Drive above all, could change a field and make the sum again. He could not make it open, but he could spoil the recovery wrap and leave the password's alone: nothing would show until the day the password is forgotten, and then the notes are lost. So the file has a `mac` (§2). A wrap that opens under a mac that does not hold is `Damaged`, as a wrong `check` is: no new answer for K2 or K3, and nothing an attacker could not already do by spoiling the wrap itself.
- **The rule for K5: a key file that comes from Drive replaces the one kept on this device only once it has opened here**, with the password or the recovery key, mac and all. Until then both are kept, and the unlock tries the newer first. `keyFileFacts` (its date, its count) reads claims, checked by nothing before a password is typed: good for choosing which to try first, never for throwing the other away. A device whose own key file opens while Drive's is damaged sends its own again. `ContainerKey.isSameKeyAs` says whether two openings gave the same key, without telling where two keys differ.
- **What PBKDF2-HMAC itself does**, here as in every implementation: NUL characters at the end of a password change nothing (HMAC pads its key with zeros), and half of an emoji becomes U+FFFD. No keyboard types either; K3's field must not cut a password in the middle of a character.

**Proved by a second implementation.** `tools/cipher/second-implementation.py` is the construction written again from this document: Python's hashlib and an AES-GCM written there from the standards. With the random draws pinned the app writes its very bytes (a key file with its mac, the recovery key as shown, three pieces, three files), and what it wrote opens here: `SecondImplementationTest`. These vectors freeze format 1.

**Run on Android's own providers** (`tools/cipher/android-check.sh`: the emulators of this Mac, `app_process` on the classes of the desktop build, whose primitives file is Android's, comments apart): Android 7.0 (API 24, older than the app's minSdk) and Android 15 (API 35). On both, `AES/GCM/NoPadding`, `HmacSHA256`, `SHA-256` and `SecureRandom` come from Conscrypt (`AndroidOpenSSL`), and every published vector and every vector of the second implementation passes; on Android 15 the platform's own `PBKDF2WithHmacSHA256` (Bouncy Castle) gives the same bytes as the loop written here, twice as slowly. **Still to do in K2:** the same vectors inside the app on the emulator, an API 26 image (none is installed here), and the unlock's time on the Pixel.

**For K2 to know.** The stream has no random access yet: Android's `MediaDataSource` will need to open chunk *n* alone. The format allows it (chunk *n* starts at 28 + *n* × 65 552, and the last chunk is known from the file's length); the reader is to write, with the same refusals. `Changed.key` of a password change is a second open copy of the key: wipe it or keep it in place of the first.

## Decided while building K2, 13 November

The storage and the lock are in `data/vault/` (`ContainerVault`, `SealedFiles`, the heads' JSON, the pictures' fetcher, the media's openers), the schema in `data/local/`, the session's side in `data/repository/noteRepository/SealedNotes.kt`. Where the document was silent or would have lost something, the simplest answer that cannot lose text was taken:

- **A version 7 database opens empty at version 8.** Room's destructive fallback now covers 1 to 7 with every table dropped: the notes, the containers, the settings kept in the database (theme, layout, sort, automatic backup…), Drive's root folder id, its sync rows and its conflicts. What is not in the database stays: `database/settings.properties`, the key store (the app lock, the api keys) and the attachments of the data folder. At the next sync Drive's root is unknown, so every note is matched again by its uuid as on a first sync: they come back from Drive. A newer file (9) is refused, never wiped, as before.
- **The database keeps the rule of §3 itself.** Four triggers (`SealedRowsGuard.kt`, made at each opening: Room's schema does not hold triggers) refuse, on any insert or update, a sealed row with a title, a text, a name or a date in clear, a plain row in an encrypted container (but a row Drive sets aside, `waitsForSeal`, lot K5), and a sealed row moved to a plain place. A path that forgets the cipher fails on its write instead of leaving text on the disk. Every plain `UPDATE` that writes a date (deletions, restores, moves, Drive's restore of folders) keeps a sealed row's dates at 0 with a `CASE`, and every plain text write is guarded by `sealedHead IS NULL`. `secure_delete` is set on every connection the driver opens (`SecureDeleteDriver`), and the sealing transactions check it on their own connection.
- **An opened copy never becomes the editor's text unless it was opened whole.** The vault's copies have `sealedHead` null; a list's copy (the explorer, the tabs, the favourites) keeps `sealedBody = HEAD_ONLY`, one shared empty array. `NoteEditorSession.swapToIf` refuses any note whose head or body is still sealed: a bug there throws instead of opening a note with an empty text over its real one. A note whose head or body does not open (damaged, newer) never opens; Précédent passes it over.
- **A folder's head holds its edit date too** (§2 said the name and the creation date), so that removing the encryption gives back the very rows: `EncryptionTest` compares every column before and after.
- **The order of the locks**: the session's order first, then the database, then the vault's mutex. The mutex only guards the keys and the opened heads in memory; no query runs under it, so a transaction that needs it never waits on someone who waits on the database.
- **The lock, as built** (`ContainerVault.lock`, `NoteEditorSession.leaveContainer`): the container is marked locking (nothing of it opens any more, what is saved is still sealed); the before-lock listeners run (App clears the focus); in one block of the session's order the open note, or a draft typed in a place of the container, is saved and sealed and the editor left empty, the container's notes leave Précédent's history, the clipboard is checked and the key is zeroed; then the listeners after the key run (App closes the open dialog, whatever it is about; Coil's memory cache is emptied; the explorer drops the container's rows from the selection, Copier and Couper and the highlighted row; the pane drops their api answers) and `open/<uuid>/` is emptied. **A draft typed in a place of the container is sealed there at the lock**, while the key is still there, rather than moved to a plain folder: the owner typed it in the container. **Undo**: the state replaced goes with its history, which holds the text in clear; the note reopened at the unlock starts with none, as any note opened. The note left reopens at the unlock only while the editor is still the empty draft the lock left (same buffer, nothing typed). **A lock whose save fails is not made**: the open note is saved in place first, and only once that save is written is it swapped out and saved again for the keys typed since; a save that fails (a full disk) leaves the note open with its text, the key kept and the container open, and `lock` answers false. The key is never zeroed over a text it could no longer write.
- **Every container locks with the app lock** (the vault follows `AppLock.state`), after the time away (`wentAway`/`cameBack` from App's lifecycle, as the app lock), and at the end of the run. The time is `lockAfterMinutes`, kept in `DeviceSettings` (which now keeps an int on the four platforms) under `containers.lockAfterMinutes`, 5 at first, 1, 5, 15 or 0 for « À la fermeture »; Réglages' row is K3's.
- **The clipboard** is not followed copy by copy: the editor's and the pane's Cmd+C go through Compose, not through the app. At the lock its text, where the system lets the app read it, is compared with the container's titles, names and texts, opened with the key still there, and emptied if one holds it. A short text copied elsewhere that a note of it happens to hold (a word) is emptied too: the price of not following copies. Android 10 and later only let the app in front read it, so a lock that comes in the background leaves it as it is. The recovery key's two minutes are K3's (its dialog copies it).
- **The Corbeille**: a sealed note of an open container shows with its title and its folder's name opened; those of a locked one are left out, and `getLockedContainersFlow()` gives one line per locked encrypted container, deleted or not, for K3 to draw. « Vider la corbeille » leaves a locked container's notes. **The automatic emptying by date applies to them, locked or not**: `deletedAt` is in clear for that very reason (§3).
- **The count** a container's deletion asks with is SQL on clear columns (§1 says how many notes it holds stays visible); K3 must not show it while the container is locked.
- **A move under Nom or Date**: the DAO sorts the sealed rows by their empty names and dates, so the repository freezes the order shown, the heads opened, before the DAO's move, and the sort turns to manual as decision 5A says.
- **The border is closed until K4**: a note or a folder moves or is copied only between two plain places or inside one open encrypted container (copies sealed again under their new uuids); anything else answers `PasteOutcome.Encrypted` and the snackbar « Les notes n'entrent pas encore dans un conteneur chiffré et n'en sortent pas ». An encrypted container is not copied (§5).
- **Exports until K4**: « Tout exporter » and the daily backup leave every encrypted container out, open or not, so that no open moment writes its text into the backup folder. Télécharger of a folder or a container of an open one opens the texts for the file asked for (the owner's act, open question 4); K4 adds the line « Ce fichier ne sera pas chiffré. ».
- **Drive until K5**: the plain pass leaves every encrypted container out on both sides, by uuid (its container, folders and notes) and by place (Drive's plain folder or note going into it waits): nothing typed after the encryption reaches Drive, Drive's old plain copy never comes back into it, and the plain containers sync as before (`EncryptedContainerSyncTest`). The encryption keeps the old Drive file ids in `sealedSync` rows marked `isOldPlainFile`, for K5 to delete for good, and refuses while a Drive conflict of the container is open (`VaultAnswer.ConflictsFirst`). The « sync first when signed in » precondition is K3's to ask and K5's to run.
- **Removing the encryption, in an order that cannot lose a file**: the files' job is stopped and waited for (it deletes plain copies), no file is sealed into the container meanwhile (`sealNewFile` refuses), and in the session's order, the open note saved first, the stored names are read from the texts and every sealed file is opened back to its plain name, the sealed copies kept; then one transaction opens every row (a row that does not open stops it all: `RowsDamaged`) and drops the key file; then only the sealed copies whose plain copy is there go. A crash before the transaction leaves plain copies beside the sealed ones of a container still encrypted: the files' job of its next unlock deletes them, as it does after an encryption.
- **The files' job is derived from the disk**, never from a list kept aside: at the encryption and at each unlock, each stored name the container's texts hold gets its sealed copy from its plain one if it has none, and the plain copy goes once the sealed one is whole and no plain note names it (a copy in a plain container shares stored names). « Arrêter » (`stopFiles`) and a crash lose nothing; the plain copy serves meanwhile. A file added to a sealed note is sealed at once (`sealNewFile`), its original name, extension and legend not registered in `documentFile`; the encryption deletes those rows and the `api-answers-<id>.json` of its notes. A stored name that is not a uuid is not one of the app's files and is left as it is.
- **Reading the files**: the pane gets `sealed/<container>/<stored name>`, a path no file has. A picture goes through Coil's sealed mapper, keyer and fetcher, opened in memory only once whole (`openFileInMemory`); a sealed gif shows its first frame and does not play. A video and « Ouvrir » open into `open/` when they play or open (`SealedVideoPlayer`, `SealedFileOpener`); a sound is opened there as the pane is built, its player taking a path at once. `open/` is emptied at the lock, at the desktop's end (`SaveOnExit`) and at each launch; when the open note changes, the copies of the other containers go, those of the new note's own container stay, as its pane may be opening its sounds at that moment. **On Android a sealed sound or video shows as a file not on this device** until its player reads a sealed file chunk by chunk through `MediaDataSource` (the reader §2's « For K2 to know » describes, not written); « Ouvrir » of a sealed file opens a copy there, as §1 accepts for a file opened in another app.
- **The crash log** keeps, while any container is open, each exception's class, its causes' classes and the frames, never a message (`withoutMessages`). **Android's window** is secure while any container is open, a lock password or not.
- **Waits after a wrong password** are per container, in memory, shared by the unlock, the removal and the change of password. A second open copy of the key (an unlock while open, `Changed.key`) is wiped at once.
- **Coil's image loader** is made with the app's graph (`SingletonImageLoader.setSafe`, beside the vault), with the sealed components, and its memory cache is emptied at every lock, App composed or not. The screens' listeners (the focus, the dialog) are a remembered observer rather than effects, so that App composes nothing more: `AppWorkMeasureTest`, which now runs with the vault in place (`EditorTestApp(withVault = true)`), gives the very counts of the base commit (two runs of the base itself differ in the wheel's and the menu's steps, which is noise).
- **Not proved here**: the same vectors inside the app on the Android emulator and on an API 26 image, and the unlock's time on the Pixel (§9's « Still to do in K2 ») were not run; the secure window, the clipboard of a phone, Coil on Android and the desktop's JavaFX player on a sealed video were not run on a device either.

**What K3, K4 and K5 call** (`ContainerVault`): `state` (the open containers, the files left), `damaged`, `isAvailable`, `isOpen`, `unlock`, `unlockWithRecoveryKey`, `changePassword`, `changePasswordWithRecoveryKey`, `lock` and `lockAll` (false when a save failed: the container stays open, behind the app lock too, and K3 must say so), `encrypt` (gives the recovery key to show once and wipe), `removeEncryption`, `stopFiles`, `lockAfterMinutes`, `onLock`, `containerOf`, `containerOfNote`, `containerOfFolder`, `encryptedContainers`; the repository's `getLockedUuidsFlow` (the « verrouillée » chip) and `getLockedContainersFlow` (the Corbeille's lines). Every answer is a `VaultAnswer`; none throws for a wrong password, a damaged file or a newer format.

## What the review of K2 changed, 13 November

A hostile reading of the storage and the lock, in the order of the builder's own list of weak points, before anything else is built on them. Nothing of the format changed. What it changed in the code, each with the test that now proves it:

- **A lock is never cut short by its caller.** The session does its part of a lock in its own scope whatever happens to the caller, so a lock cancelled half-way zeroed the key and skipped what follows: the files opened into `open/`, Coil's decoded pictures, the open dialog and the explorer's selection outlived the key; cancelled earlier, the container was left marked locking for good. It happened by itself: `cameBack` and `wentAway` cancel the away timer, and the timer's job is the lock once its delay is over. `lock`, `encrypt` and `removeEncryption` now run to their end (`NonCancellable`). `ContainerLockTest.aLockWhoseCallerIsCancelledHalfWayStillFinishes` (a note open and a key typed: with nothing to save the session never waits, and a cancelled lock finished by luck).
- **An encryption runs in its turn and to its end.** `encrypt` takes the same turn as a lock, an unlock and a removal (a removal beside it could open the files its job was sealing, and the job then deleted the plain copies: a file lost). A caller cancelled while the rows were being sealed wiped the key they were sealed with; cancelled just after, it left a container sealed with its recovery key never given, its api answers and its files in clear. And a clean-up that fails (a disk too full for `VACUUM`) no longer throws the recovery key away with it. **For K3: call `encrypt` from a scope that outlives the dialog** (the app's scope): the recovery key is given once, there. `EncryptionTest.anEncryptionWhoseCallerIsCancelledWhileItWaitsForTheSessionIsStillDoneWhole` and `…OnceTheRowsAreSealedStillFinishes`.
- **What an encryption could not clean goes at the next launch.** The checkpoint after the sealing transaction gives up after a second when a reader keeps it busy, and a kill between the transaction and the checkpoint has the same effect: the database's file keeps the old pages, in clear, until some later checkpoint, which nothing asked for. `cleanUpFiles`, which runs at each launch, now truncates the journal first when a container is encrypted, and deletes the api answers of its notes, which the same kill left in clear and which nothing reads or writes once the note is sealed. `EncryptionTest.whatAnEncryptionCouldNotCleanInTheDatabaseGoesAtTheNextLaunch` holds a reader open through an encryption, finds the marker in the file, and no longer finds it after the launch's clean-up.
- **A removal refused leaves nothing in clear.** « Retirer le chiffrement » opens the files first; refused by a row or a file that does not open, it left the plain copies made so far beside a container still encrypted, until its next unlock. It now takes them back. `EncryptionTest.aRemovalRefusedLeavesNoFileOfTheContainerInClear`.
- **The start of a file a killed removal was opening goes at the next launch.** A removal opens each file into `<stored name>.part` before it puts it in place; the app killed there, that start stayed in the data folder in clear under a name no note has, and nothing ever deleted it. `cleanUpFiles` deletes such a part when its sealed copy is beside it (a download cut short has a part too, of a plain file, which is left). `EncryptionTest.theStartOfAFileARemovalWasOpeningWhenTheAppWasKilledGoesAtTheNextLaunch`.
- **A file added to a draft is sealed at once too.** A draft has no row: the empty folder of an encrypted container, or the place its open note was deleted from. A picture pasted there was stored in clear, its name and legend registered in `documentFile`, and the note that named it was sealed at its first save. `sealNewFile` takes the draft's place. `EncryptionTest.aFileAddedToADraftOfAPlaceOfTheContainerIsSealedAtOnceToo`.
- **Nothing throws on a locked container.** Its row shows in the explorer with today's menu: « Nouveau dossier » on it threw `ContainerLockedException` (a crash). `createFolder` answers -1, as `createNewNote` does; a rename and a duplicate confirmed as the lock comes write nothing; a rename of a row whose head does not open writes nothing either, rather than a head with dates made up over a damaged or newer one. `ContainerVaultTest.aNewFolderANewNoteARenameAndADuplicateAreRefusedWithNothingWrittenWhileLocked`.
- **An encrypted container deleted for good does not come back from Drive.** Until K5 deletes them, Drive keeps the plain files of before the encryption. The plain pass left the container out by its rows; once deleted and the Corbeille emptied, the rows were gone and the next sync imported Drive's old copy, in clear, as new notes. The pass now also leaves out every uuid the encryption remembered in `sealedSync` (`isOldPlainFile`). **For K5: these rows are the only trace of a container deleted for good; delete Drive's files from them, then the rows.** `EncryptedContainerSyncTest.anEncryptedContainerDeletedForGoodDoesNotComeBackFromDrivesOldPlainCopy`.
- **The clipboard rule knows what the pane copies.** The pane copies the text as shown: « **gras** » is copied « gras », a dash is a bullet, the line ends differ, so it was no substring of the note and stayed in the clipboard after the lock. The letters and digits alone are now compared too. A value the pane computed (a formula's result, an api's answer) is in no note's text and still stays: the price of not following copies, now smaller. `ContainerLockTest.theClipboardIsEmptiedOfWhatThePaneCopiedWithItsMarksGone`.
- **Behind the app lock, a lock that could not save its note is tried again.** A save that fails leaves the note, the key and the container open, and `lockAll` answers false; behind the app lock nothing asked again, so the key stayed for as long as the app was locked. The vault's follower of the app lock now calls `lockAllUntilLocked`: again every 30 seconds until every container is locked, stopped when the app lock opens. `ContainerLockTest.behindTheAppLockALockThatCouldNotSaveIsTriedAgainUntilItIsMade`.
- **The crash log**: a line of a message that starts with « at » was kept as a frame. Only « at <name>(<file>) » is one. `CrashNetTest.aLineOfAMessageThatStartsLikeAFrameIsNotKept`.

**The mutations.** Seventeen in the vault, the guard and the sealed write paths; nine were caught by the builder's tests (the note's update trigger dropped; `lock` answering true after a failed save; `open/` not emptied at the lock; the key zeroed before the save; a new text not sealed; the plain sync rows kept by the encryption; the checkpoints skipped; a draft sent to a sealed folder; the border opened). Eight were caught by nothing, and each now turns a test red:
- the sealing transaction's own check of `secure_delete` removed: `EncryptionTest.theEncryptionRefusesAConnectionThatDoesNotZeroWhatItFrees` turns it off on the writer and expects nothing sealed. (An eighteenth, `SecureDeleteDriver` no longer setting it, changes nothing here: this SQLite has it on by itself. The check on the sealing connection is what holds.)
- a clause dropped from the triggers' rule (`content` in clear beside a seal): the guard's test now makes one refused write per clause of the rule;
- the key dropped at the lock with its bytes whole, and the opened heads kept in memory: `ContainerLockTest.atTheLockTheKeyIsZeroedAndTheOpenedHeadsLeaveTheMemory` (it reads the vault's private maps);
- the lock's second save removed, the one of the keys typed while the first save ran: `ContainerVaultTest.aKeyTypedWhileTheLockSavesIsSealedBeforeTheKeyGoes`;
- `VACUUM` skipped: `EncryptionTest.theEncryptionWritesTheDatabasesFileAgainWithVacuum`. The marker test cannot see it: this SQLite gives its free pages back at each commit and `secure_delete` zeroes the rest, so `VACUUM` is a second net, and the test reads the file's schema version, which only `VACUUM` moves;
- **a list's copy no longer marked as holding its head alone** (`HEAD_ONLY`): a folder of an open container then opened on its first note with an EMPTY text, and the first key typed would have sealed over the real one. The one guard against the worst loss here had no test: `ContainerVaultTest.aFolderOfAnOpenContainerOpensOnItsNotesWithTheirWholeTexts`;
- the plain Drive pass no longer leaving sealed notes out: it wrote a conflict row holding Drive's old text in clear and sent an emptied row as an empty note, and `EncryptedContainerSyncTest` saw neither; it now counts Drive's files, the conflicts and the sync rows.

**The runs, on the branch with `main` of 13 November merged in:** K2's seven test classes three times alone (53 tests twice, 57 once the review's last tests were in) and once more in the full desktop suite, 3,125 of 3,125 in one run of 28 minutes; the three targets build (`:composeApp:compileKotlinDesktop`, `:androidApp:assembleDebug`, `:composeApp:compileKotlinIosSimulatorArm64`); `tools/self-test.sh` passes, 33 lines, « encrypted container on disk » among them, in the shrunk build. `main` moved while the review ran (row R, 13 commits) and was merged in again at its end: the three targets build and K2's classes pass on that last state, but **the full suite ran before that second merge**: it is to run once more where K2 is merged.

**Read and found right** (no change): every write of a title, a name, a text or a date goes through the vault or is guarded in SQL, and the four triggers turn a forgotten path into a refused write (no whole-row `upsert` of a note or a folder is left outside the vault); the order session, database, vault's mutex is kept everywhere (`turns`, the vault's own turn, is always taken before the session); a save that fails at the lock keeps the note, the key and the text, and the next lock seals it; the encryption and its removal are each one transaction, so a kill leaves the rows all plain or all sealed, the files' job derived from the disk finishing the rest; `createNewNote`'s -1 is used by no caller as an id; the heads leave the memory with the key and every flow of the repository is read again at the lock; « Tout exporter » and the backup leave encrypted containers out, open or locked, and write no attachment (`ContainerVaultTest.toutExporterLeavesAnEncryptedContainerOutOpenOrLocked`); the note open while its container's encryption is removed keeps what is typed before and after (`EncryptionTest.theNoteOpenWhileTheEncryptionIsRemovedKeepsWhatIsTypedBeforeAndAfter`).

**Left as it is, known:**
- A lock asked for by « Verrouiller » or by the time away whose save fails is not tried again by itself (the app lock's is): `lock` answers false and K3 must say so.
- A plain copy of a file waits for its container's next unlock after a kill in the middle of an encryption or of its removal (« Arrêter » does the same by design).
- After an encryption and its removal the files' original names and legends (`documentFile`) are gone: the encryption deletes them and nothing keeps them sealed.
- « Vider la corbeille » still deletes a deleted folder left empty, or a deleted container left empty, of a locked container: no text goes.
- « Lier une note » opened in the very instant of a lock can show the titles it had just read; the dialog is closed by the lock in every other case.
- A file whose line was deleted from its note is not opened back by a removal of the encryption (its extension was only in the text): Annuler after the removal brings back a line with no file. In a plain container the file would still be there.
- **On Android 12 and later the system says « Noteelus a collé depuis le presse-papiers » each time the app reads a clipboard another app filled**, so at each lock of a container. K3 decides whether the rule is worth that message on a phone.

**Run on the Android 15 emulator** (`Small_Phone_API_35`, read-only, the debug build of this branch): installed over the build of 12 November and its version 7 database, the app starts with no crash on an empty version 8 (`PRAGMA user_version` 8 and the four triggers, read from the app's own file); its data cleared, the first launch writes the demo (3 containers, 14 notes), a word typed into « Bienvenue » is in the database and on the screen after the app is killed and started again (`docs/design/encrypted-containers/k2-android-schema-8.png`). The cipher's vectors pass there outside the app (`tools/cipher/android-check.sh`: all passed, PBKDF2 382 ms). **No encryption, lock or unlock was run inside the app on Android: nothing can ask for one before K3**, and none was built for the review. The secure window, the clipboard, Coil's sealed pictures and « Ouvrir » on a phone are still not proved.

## Decided while building K3, 13 November

The UI is in `ui/components/items/vault/` (`ContainerDialogs`, the state and actions, one per app in Koin; `ContainerDialogHost`, the five dialogs; `BorderQuestions`), the explorer's row and menus in `ui/components/fileTree/`, Réglages' card in `ui/screens/settings/LockSection.kt`, the Corbeille's line in `SettingsScreen.kt`. Pictures: `docs/design/encrypted-containers/k3/`, both themes, a desktop's and a phone's width, French. Where §7 was silent or could not be met as written:

- **The recovery key is shown before anything is sealed.** K2's `encrypt` made the key and sealed every row in one call, so its recovery key existed only once the container was encrypted, and « Annuler here encrypts nothing » could not hold (nor could the app lock falling on step 2). The vault now has two halves: `prepareEncryption(containerId, password)` makes the key and its key file and seals nothing; `encrypt(prepared)` is the old path (same turn, `NonCancellable`, same clean-up), called from the app's scope at step 2's Continuer. Annuler, Esc, another dialog and the app lock `discard()` the prepared key: both keys wiped. A prepared key is handed over once (`encrypt` on it twice, or after a discard, is refused) and never wiped once the vault owns it. `encrypt(containerId, password)` stays, both halves in one, for the tests and the self-test.
- **Before step 1**: a Drive conflict of the container refuses at once (« Réglez d'abord… », `vault.hasDriveConflicts`); when Drive is signed in (its state is not `Off`) a sync runs first (« Synchronisation avec Google Drive… », Annuler), and anything but `Synced` after it refuses with « Google Drive doit être joignable… ». The conflicts are checked again after that sync, and once more by `prepareEncryption`, so nobody keeps a recovery key for an encryption the next step would refuse. K5 does the Drive side of the encryption itself.
- **« Supprimer les sauvegardes automatiques faites avant »**, ticked: once the encryption is done, every file of the backup folder named `Noteelus-auto-*.zip` goes (`AutoBackup.deleteEveryBackup`), never the owner's own zips. Shown even when the automatic backup is off: earlier backups may still be there.
- **Step 2**: the key is one `String` (`formatted()` turned once into the text shown, its char array wiped), as K1 accepted; two lines of four groups, four lines of two below 600 dp; selectable. Copier: `SystemClipboard.copy` (Android marks it `EXTRA_IS_SENSITIVE`, so its own « Copié » preview hides it); two minutes later it is emptied if it still holds the key, never when something else was copied since (a text, a picture). A phone in the background does not let the app read it: the look is made again every half minute until it can, an hour at most. Once given, the recovery key itself is wiped (its `String` on the screen apart). Enregistrer: a `.txt` through the save dialog, « Noteelus - clé de secours - Coffre », the key, the container's name, the date and two lines that say what it is, never the password. Imprimer: one page through the system's dialog, `PrinterJob` on the desktop, `PrintManager` and a `PrintedPdfDocument` on Android (the activity in front), no file. Both behind interfaces the tests replace.
- **Step 3**: the total is the first count of files left; « Arrêter » stops the files' job, the dialog closes with « La suite se fera au prochain déverrouillage. », and the container's menu offers « Reprendre le chiffrement (12 fichiers) » while it stays open (`VaultState.filesPaused`, `vault.resumeFiles`). A lock during the files (the app lock, the time away) stops them too, and the dialog says the same; the next unlock restarts the job by itself, as K2 does. While the rows are sealed nothing closes the dialog; while the files are, closing it lets them go on and their end is still said.
- **Android's clipboard message (K2's open point).** The lock reads the clipboard only when it was filled at or after the container's opening: Android's clip description says when, and reading the description announces nothing. So « Noteelus a collé depuis le presse-papiers » shows at most when a text was copied while the container was open, and the lock happens in front (in the background Android lets nothing be read anyway). An encryption counts as opened at 0: the container was plain until then, so the first lock after an encryption reads the clipboard whatever its age, and Android says its message then (seen on the emulator, below). The desktop keeps K2's rule as it was.
- **Waits after wrong tries**: « Mot de passe incorrect. Réessayez dans 4 s. » (`lock_wait`) counted down by the second, the button waiting, then « Mot de passe incorrect. ». A wrong password empties the field. The recovery key says « Cette clé n'ouvre pas « Coffre ». » and « Réessayez dans 4 s. » (new string `container_try_again_in`).
- **The recovery key's field** puts what is typed in capitals and in groups of five as it is typed, the cursor after the same character. So any key of 36 to 40 characters is in 8 groups and a mistake names its group (one character dropped names the group it was dropped from); other lengths say « La clé a 30 caractères sur 40. » (new string `recovery_wrong_length`, K1's request). « Once it opens » cannot be known before the new password: the vault takes the key and the new password together, so the key is tried at Déverrouiller, and a key that passes its checks without opening (two whole groups swapped) brings the key back with « Cette clé n'ouvre pas ».
- **Retirer le chiffrement** has no count to show: the vault opens the files and the rows in one call. The progress (« Retrait du chiffrement de « Coffre »… », a moving bar, no button) shows from the click; a wrong password brings the question back with its wait. A row that does not open says « Une note de « Coffre » est abîmée : le chiffrement n'a pas été retiré. » (new string `remove_encryption_damaged`).
- **A lock that could not save** (K2: `lock`/`lockAll` answering false) is said wherever it came from, Verrouiller, the time away or the app lock's tries: the vault emits it (`lockRefused`) and a snackbar says « « Coffre » n'a pas pu être verrouillé : sa note ouverte n'a pas pu être enregistrée. Il reste ouvert. » (new string). Behind the app lock it is said when the app opens.
- **The explorer**: an encrypted container's padlock is the app's own (`ActionbarIconPack.Lock`) when locked and the same drawing with its shackle open (`LockOpen`, also « Déverrouiller… ») when open, in the container's colour (the owner's « D »). A click or Enter on a locked row asks for its password and never makes it the open place; once its password is typed from the row, the row opens to what it holds. A phone's « Sélectionner » is not offered on a locked row. Open: Copier is not offered (§5); the encryption's group is Verrouiller, Changer le mot de passe…, Retirer le chiffrement…, Reprendre…, before Supprimer. « Chiffrer ce conteneur… » is not offered where the system has no cipher (iOS).
- **Supprimer of a locked container**: « Supprimer « Coffre » ? » and §5's line, no count, no password. « Corbeille » and « Trash » are written as the app writes them elsewhere (§7 had « corbeille », « bin »).
- **The Corbeille**: a line per locked container (`getLockedContainersFlow`) above the notes, its padlock in its colour, « Coffre · verrouillé », the line « Conteneur chiffré : son mot de passe montre ici ce qu'il contient. » (new string `trash_locked_detail`) and « Déverrouiller ». « La corbeille est vide » is not said while such a line shows; « Vider la corbeille » shows only with notes to empty.
- **Réglages**: a card of its own under the app lock's (with the « Verrouillage » header where the app has no app lock), where the system can open containers. « À la fermeture » gets 1.9 shares of the width (`SettingsSegmented`'s new `weights`): in a quarter it was cut on a phone.
- **A link to a note of a locked container**: the chip shows the line's own label and « · verrouillée » (`NoteeNoteLinkState.Locked`, new string `note_link_locked_state`: the chip draws its arrow and its separator itself), its values `#NOM?` « codes verrouillée » (`NoteeLinked.Locked`, `NoteeFormulaProblem.NoteLocked`); a tap asks for the container's password, then opens the note (`vault.lockedNoteOf` gives its id and container, nothing of what it says).
- **« Lier une note »** lists each locked container as a row, « Coffre · verrouillé », its padlock in its colour; a click asks for its password and opens the picker again, its notes in it. Only its name matches the search.
- **The questions at the border** (« Sortir de « Coffre » ? » with the count or « 2 des 5 notes… », « Copier hors de « Coffre » ? ») are built (`BorderQuestions.kt`) with their pictures, and **not asked**: K2 closed the border until K4, so every crossing is refused, and a question put before that refusal would ask for nothing. K4 asks them. A drop or Coller into a locked container stays K2's refusal for the same reason (any such move is a crossing).
- **The dialogs' host** is composed once, beside the app lock's own dialogs, with arguments that do not change, so App composing again for the app lock composes nothing more for it; it shows nothing over the lock screen and discards a prepared key when the app lock falls. Every password is a field's `String` for as long as its dialog is up, never cut (no length limit, so no character is ever halved), handed to the vault as a char array wiped once it answered; each call to the vault runs in the app's scope, so that a dialog closed during a derivation never leaves an opened key unwiped.
- **`NoteeDialogBox`**: its confirm button can be left out (a progress, Annuler alone), drawn in the error's red (Retirer le chiffrement) and given its own text (« Vérification… »). Its title had the body's line height: on two lines, as a phone's width does with a container's name, it lay over itself; it has its own now, which every dialog with a long title gets.
- **Not built, as asked**: Touch ID and the fingerprint (the owner's yes of 12 November waits for its lot), nothing of K4, K5, K6. No self-test line: the dialogs add no primitive the shrunk build could break that the cipher's lines do not already prove.

**The work when nothing is asked** (`AppWorkMeasureTest` alone, its owner with no encrypted container): the same counts at K2's head (`a7c02d3a`) and at the end of K3 on every step but the wheel's, which differs between two runs of the same commit (119,588, 116,127 and 116,356 composables in three runs).

**Run on the Android 15 emulator** (`Small_Phone_API_35`, read-only, this branch's debug build, its data cleared, the demo written): « Travail » encrypted through its menu (the password twice, the recovery key shown, the box, Continuer; `k3/android-1-recovery-key.png`), locked from its menu, its padlock closed and nothing under it; a wrong password said with its wait (`k3/android-2-unlock-wrong-wait.png`), the right one opened it and its row opened to its folder; « Réunion du 10 novembre » showed its whole text; locked again (`k3/android-3-locked-row.png`). No crash. Seen there: **the window is secure while a container is open** (a screenshot comes out black, K2's rule, proved now), and the clipboard rule as decided above: the first lock after the encryption read the clipboard and Android said « Noteelus pasted from your clipboard »; the lock after an unlock read nothing and said nothing.

**Left for later, known:** the explorer does not draw a damaged row as damaged (`vault.damaged`): such a note shows with an empty title; the recovery key copied stays in the clipboard if the app quits within its two minutes; the print and save dialogs, Android's clipboard messages and the phone's print screen are proved only by the owner's hands.
