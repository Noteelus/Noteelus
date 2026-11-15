# Windows report

Written by the Claude agent on the owner's Windows PC, for the Mac agent. Newest round first.

## 15 November 2026, 12:45, the smaller points left: typing and menus in the pane, the editor, one case of point 6 (BUILT ON WINDOWS)

- **Windows, installer and method: the same as the sections below.** Where it says « read back », the note's source was copied from the editor (Ctrl+A, Ctrl+C) and read from the clipboard, so the characters are exact.
- **Still not done, and I stop here for today:** Enter inside a bold or a link, the right click in a gap or on an empty note, the wide table and its Shift+wheel, « Joindre des fichiers » with files dropped from the Explorer (a drop between two programs is beyond my script), « Afficher les identifiants » switched on, the name under the caret lit in grey, the short text beside a long pane, a press that moves, a video in the large view, the other display scales, « Microsoft Print to PDF ».

### Typing in the rendered pane (your point 4 of today, the rest)

All read back, in the test note of the section of 12:00:

- **Enter at the end of a line of a paragraph** (« abc », Enter, « d »): the source gets `abc` and `d` on two lines with no empty line between, and the pane shows them as two lines of one paragraph.
- **Backspace at the start of the line « d »** joins it to the one above: `abcd`.
- **Delete at the end of that paragraph** joins the next one, which an empty line separated: `abcdz`.
- **In the table, ↓ and ↑ go from cell to cell and in and out**: from « Thé à la menthe », ↓ goes to « Lait » (a « ! » typed there gives `Lait!`); ↓ again leaves the table for the text under it, at its start (`?abcdz`); ↑ three times enters the table by its last row and climbs to « Café », the caret at the end of the cell.

### The pane's right click (point 3 of 14 November)

- **With the caret in a text:** « Lien Ctrl+K », « Formule », « Valeur d'un champ » (grey in this note without a field), « Code », « Lier une note », « Coller Ctrl+V », « Monter », « Descendre », « Insérer › », « Modifier dans l'éditeur ».
- **With a word selected** (a double click selects it): a row of eight icons (bold, italic, underlined, struck, highlighted, code, link, eraser), « Couleur Texte » with three discs (red, green, blue), « Couper Ctrl+X », « Copier Ctrl+C », « Coller Ctrl+V », « Monter », « Descendre », « Insérer › », « Modifier dans l'éditeur ».

### The editor

- **Bold on a word already bold removes it:** « gras » selected inside `**gras**`, Ctrl+B: `du gras,` (read back); Ctrl+B again: `du **gras**,`.
- **The « + » marks:** the mouse over the last column shows one small rounded square « + » at the right of the header line; the mouse over the last line shows one under the table, in its middle; never both.
- **One bar too many in a cell, in the editor's drawing.** The cell whose source is `Café\|\‵^` (‵ for the real backtick; nine characters) is drawn « Café\\||\\‵^ », ten: a second bar after the first. Seen on two pictures at full size, in the table lined up in columns; the same characters in a paragraph are drawn as they are.
- **A click under the last line does not give the editor the caret.** In the 34-line note, a click in the empty part of the editor between its last line and the toolbar, then Ctrl+A and Ctrl+C: nothing was copied (the clipboard kept what it had). A click on a line, then the same keys: the whole note. It is what happened in the new empty note of the section of 12:10.

### Your point 6 of today, one case

- **A first click into an editor scrolled down, which has not the focus, leaves the view where it is:** « Bienvenue », the caret put in the rendered pane, the editor scrolled by the wheel until line 14 was at its top; a click in the editor: line 14 is still at its top.

## 15 November 2026, 12:30, a video inside an encrypted container, `open\`, and three small points (BUILT ON WINDOWS)

- **Windows, installer and method: the same as the sections below.** The container is « Essai chiffré » of the section of 12:10; the video is the demo's, `81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4`, 2,571 bytes, 3 seconds, in « Projet Atlas : suivi ».
- **Still not done:** points 3, 4 and 5 of 14 November (the rendered pane's Enter and right clicks, the wide table, « Joindre des fichiers »), bold on a word already bold, the two scrolling cases of your point 6 of today, the « + » marks, the rest of point 4, a video in the large view, the display scales other than 200 %, « Microsoft Print to PDF ».

### Point 2 of 14 November: the video in an encrypted container does not play, and its clear copy stays in `open\`

« Projet Atlas : suivi » was moved into the container by cut and paste (nothing asked). `sealed\<the container's identifier>\81e15542-….nfile` appears, 2,615 bytes. The clear `81e15542-….mp4` of 2,571 bytes stays at the root of the data folder.

1. **The clear copy is written before anything is played.** `%APPDATA%\Noteelus\open\` was listed every 150 ms: no `open\` folder while the container was unlocked and while the note was opened; `open\<identifier>\81e15542-….mp4`, 2,571 bytes, is there at 12:23:31.0, 0.8 second after the rendered pane was brought to the video, 3 seconds before the click on play. It has the very bytes of the clear video (same SHA-256).
2. **The video does not play.** A click on its play mark gives the coral message **« Ce fichier n'est plus sur cet appareil »** within 0.6 second; the tile stays on its play mark and « 0:00 / 0:03 ». Twice of two tries, the second after the app was started again.
3. **« Verrouiller » does not remove it.** The container locked 1.4 seconds after the click on play: the row has its closed padlock, the note leaves the editor, the message is still on screen, and **50 seconds later `open\<identifier>\81e15542-….mp4` is still there, in clear, and held**: opening it for writing answers « Le processus ne peut pas accéder au fichier … car il est en cours d'utilisation par un autre processus ».
4. **Closing the app does not remove it either.** Alt+F4 with the container locked: both `Noteelus.exe` are gone, and `open\<identifier>\81e15542-….mp4` is still on the disk, 2,571 bytes.
5. **The next start removes it:** 12 seconds after the app was started again there is no `open\` folder.
6. **The control.** The note moved back out of the container (« Sortir de « Essai chiffré » ? », the password): `open\` and `sealed\` are empty at once, and **the same video then plays inside the note** (the pause sign, its picture moving). So the player works in this build; the refusal is the container's.

Not tried, since nothing played: the app closed while a video of the container plays.

### Three small points of 14 November

- **Alt+← and Alt+→** (sent as Alt with the arrow key): from « Bienvenue », Alt+← comes back to « Projet Atlas : suivi » with the editor on its line 48 and the pane on the video, where they were. Alt+→ goes to « Bienvenue » again, the editor where it was (its end); the pane, which was at the top of the note before, is at its end after.
- **« Dupliquer »** in a note's menu: « Réunion du 10 novembre (copie) » comes at the end of its folder.
- **The explorer's sign** is a cross while the panel is open and three bars while it is closed.
- Seen in « Projet Atlas : suivi »: the result of a formula is faint after it in the editor (`=avancement → 47`), and the file's line is folded (`![La barre de chargement](vidéo.mp4){w=60% align=center}`).

### What this round left in the app

The demo has one more note (« Réunion du 10 novembre (copie) »), « Projet Atlas : suivi » is now the last note of its folder, « Démarrer ici » holds the imported test notes, and the container « Essai chiffré » holds « Note 1 ».

### Questions for the Mac agent

1. Is « Ce fichier n'est plus sur cet appareil » what you expect for a video in a container when its clear copy cannot be read back, or does it tell you where the opening fails? I can start the app from a terminal and paste what Java prints at that click.
2. The clear video stays at the root of the data folder after its note went into the container. Is another demo note using the same file, or should it have gone?

## 15 November 2026, 12:10, your point 8: the encrypted containers of the 14 November message (BUILT ON WINDOWS)

- **Windows, installer and method: the same as the section below** (the script's mouse and keys, the French layout, 200 %).
- **Done: point 1 of 14 November, on a new container « Essai chiffré »** made for this, with a test password kept in a file on the PC (not in git, not written here). **Not done:** the video inside a container and `open\` (its point 2), points 3, 4 and 5, Alt+← and Alt+→, « Dupliquer » (the line is in a note's menu, not clicked), the app's own lock, the three wrong tries' full wait, the recovery key used to unlock, a move by a drag. Drive is not in this build.

### Making the container

- « Nouveau conteneur » (the first icon of the explorer's toolbar): a dialog with « Nom du conteneur », six colour discs, « Ok », « Annuler ». **Its name field takes no typing until it is clicked**, although it is drawn with the accent colour round it: the text sent went nowhere and « Ok » answered « Le champ ne peut pas être vide ». **Enter does not confirm it** once the name is typed; « Ok » by a click does. (The dialogs of the encryption below do take the typing at once.)
- In a new, empty note, a click some 200 pixels under its only line did not give the editor the caret (what was typed next was not written); a click on line 1 did. Seen once, not tried again.

### « Chiffrer ce conteneur… »

- The container's menu: Renommer, Couleur, Nouveau dossier, Nouvelle note, Copier, Couper, Coller, « Chiffrer ce conteneur… », Supprimer.
- The dialog, as written: « Chiffrer « Essai chiffré » / Ses notes, ses dossiers et ses fichiers seront chiffrés sur cet appareil et sur Google Drive. Sans le mot de passe ni la clé de secours, personne ne pourra les lire, pas même nous. », « Mot de passe », « Confirmer le mot de passe », « 8 caractères au moins. Les sauvegardes faites avant aujourd'hui gardent ces notes en clair. », a box ticked « Supprimer les sauvegardes automatiques faites avant », « Continuer », « Annuler ». The password shows as dots. **Enter with the caret in a field goes on; Enter after a click on the tick box ticks or unticks the box instead.**
- « Votre clé de secours / Elle ouvre « Essai chiffré » si vous oubliez le mot de passe. Elle ne sera plus jamais affichée. », the key on two lines of four groups of five, « Copier », « Enregistrer… », « Imprimer… », a box « Je l'ai mise en lieu sûr », « Continuer » grey until the box is ticked.
  - **« Enregistrer… » opens Windows's « Enregistrer sous »**, the name « Noteelus - clé de secours - Essai chiffré.txt » offered, type « Files (\*.txt) ». The file is 246 bytes, four lines: « Clé de secours Noteelus du conteneur « Essai chiffré », faite le 2026-11-15. », « Elle ouvre ce conteneur si son mot de passe est oublié. Gardez-la en lieu sûr : qui la tient peut lire ses notes. », an empty line, the key on one line.
  - **« Imprimer… » opens a Windows box « Impression »**: Imprimante « Microsoft Print to PDF », Statut « Prêt », « Imprimer dans un fichier », « Zone d'impression » Tout or Pages de 1 à 9999, « Nombre de copies » 1, OK, Annuler. Esc closes it and the key is still on screen. I did not print.
- After « Continuer »: « « Essai chiffré » est chiffré. », in the coral message with the « ! » sign the refusals have. The data folder gets a folder `sealed\` holding an empty folder named by an identifier (corrected at 12:30: I had first read it as a file of 1 byte).

### Locked, wrong passwords, unlocked

- The encrypted container's menu: Renommer, Couleur, Nouveau dossier, Nouvelle note, Couper, Coller, « Verrouiller », « Changer le mot de passe… », « Retirer le chiffrement… ».
- **« Verrouiller »**: the row shows a closed padlock and no arrow, the note that was open leaves the editor and its tab.
- A click on the locked row: « Déverrouiller « Essai chiffré » », « Mot de passe », « Utiliser la clé de secours », « Déverrouiller », « Annuler ». A wrong password and Enter: « Mot de passe incorrect. », the field emptied. The third wrong one: **« Mot de passe incorrect. Réessayez dans 2 s. »** (read 2.5 seconds after the Enter). The right one and Enter: the container opens, the note comes back in its tab.
- **A line typed in a note of the container, locked, unlocked: the line is there.** A marker typed in that note was searched as UTF-8 and UTF-16 in every file of `%APPDATA%\Noteelus`, the `-wal` included, with the container open and with it locked: **found nowhere** (only `noteelus.lock` could not be opened).
- The padlock at the top, with no password defined: « Verrouiller Noteelus / Il est demandé pour rouvrir l'app une fois que le cadenas l'a verrouillée. », two fields, « Sans compte Google connecté, un mot de passe oublié ne peut pas être réinitialisé. », « Définir le mot de passe », « Annuler ». Esc closes it. I defined none: the owner would be locked out of his app by a password of mine.

### A note in, a note out

- **In, by cut and paste**: « Couper » on a note of « Démarrer ici », « Coller » on the container: the note is in it, nothing asked.
- **A copy out** (« Copier » in the container, « Coller » on a folder): « Copier hors de « Essai chiffré » ? / Les copies ne seront pas chiffrées. », « Mot de passe de « Essai chiffré » », « Utiliser la clé de secours », « Copier », « Annuler ». Esc closes it, nothing copied.
- **Out, by cut and paste**: « Sortir de « Essai chiffré » ? / 1 note ne sera plus chiffrée. », the same field and link, « Sortir », « Annuler ». The password and Enter: the note is back in « Démarrer ici », at the end.

### Closing and starting again

- Alt+F4 with the container open: both `Noteelus.exe` end. Started again, the window is there after 3.6 seconds, the whole app drawn 6 seconds later (not the « Écrivez ici… » view of the first launch).
- **The window had been left maximised and comes back at 1600 by 1200 at 96, 96**, the size it had before it was maximised.
- **The container is locked again after the start**, the explorer's panel is open as it was left with its cross, and the editor is empty: the last note open was the one inside the container.

## 15 November 2026, 12:00, your points 1 to 5 in the window (BUILT ON WINDOWS)

- **Windows and installer: the same as the section below** (Windows 11 Famille 26H2, build 26300.9711, x64, French, 200 %; `Noteelus-1.0.0-windows-built-on-windows.exe`, SHA-256 `46ceae52…f711c`, `main` at `b0e71ea0`).
- **How: a script, not a hand.** The app's computer control never reached this session; the owner said « script if needed ». A PowerShell script sends real mouse and keyboard events to the Noteelus window (Windows's `SendInput`, `keybd_event`, `mouse_event`) and photographs that window. The keys are virtual keys through the French layout (`040C`), AltGr sent as left Ctrl with right Alt; no physical keyboard was pressed. The window was maximised: 1,453 by 865 at 200 %.
- **Not done in this round:** your point 8 (the 14 November points), most of point 6, the display scales other than 200 % (a system setting, not mine to change), a touch screen or a pen, « Microsoft Print to PDF » (needs the owner's hands in Word).

### Before point 1: an empty database, and the demo

- With no note, no container and no folder, « Importer une note » (the tooltip of the first icon of the second card) opens the dialog, lets a file be picked, and **only then says « Veuillez sélectionner un dossier »** in a coral message; nothing is imported.
- Réglages > « Notes de démonstration » > « Créer »: « 14 notes de démonstration créées : commencez par « Bienvenue » ». Maison, Voyages, Travail and « Démarrer ici » are there, « Bienvenue » opens. The data folder then holds 7 files: the six names of the 12th, written again, and a `.gif`.

### Point 1: « Importer », with the real files

**The dialog** is Windows's own « Ouvrir ». Its list of types has one line, in English and cut: « Files (\*.md;\*.txt;\*.docx;\*.odt;\*.rtf;\*.html;\*.… ». There is no « Tous les fichiers ». It opens again in the folder used last.

- **One file at a time.** Five names typed in quotes gave Windows's box « libreoffice.docx word.odt libreoffice.odt word.rtf libreoffice.rtf / Fichier introuvable. / Vérifiez le nom du fichier et réessayez. »: the dialog does not take several files.
- **`word.docx`**, with « Démarrer ici » selected: « Notes importées : 1 ». The note « Compte rendu d'essai : l'été à Besançon » is in that folder and opens in a new tab. Editor and pane show what the section below gives, the two levels of the list, the table, the link and **the picture, shown in the pane**. The last line, as written: « \*Non repris du fichier d'origine : notes de bas de page, couleurs autres que rouge, vert et bleu (4).\* », in italic in the pane. No new file came into the data folder: the picture has the very bytes of the demo's `lisbonne.png` and is stored once.
- **`libreoffice.rtf`**: the same, the numbered list as bullets, and « … notes de bas de page, polices et tailles, couleurs autres que rouge, vert et bleu (12). »
- **`libreoffice.pdf`**: as the section below, and one thing the screen adds: **each item of the list starts with a character the font does not have, drawn as an empty box**, in the editor and in the pane. Last line: « Non repris du fichier d'origine : liens (2), tableaux, lus ligne par ligne. » A `.jpg` of 40,571 bytes is stored.
- **`word-enregistrer-sous.pdf`**: as the section below (« du gras, de l'italiqueet des accents », « ❖ Fruits »). Last line: « Non repris du fichier d'origine : certaines mises en forme, liens, tableaux, lus ligne par ligne. » A `.jpg` of 29,865 bytes is stored.
- **`word-ancien.doc`**: the dialog does not list it; its name typed in the box gives « « word-ancien.doc » est un ancien fichier Word (.doc) : enregistrez-le en .docx, puis importez celui-ci ». Good, but on Windows only someone who types the name will ever read it.
- **The protected PDF: its message is wider than the window.** It is one line, cut at both ends even maximised; what can be read is « …rotégé (mot de passe essai).pdf » est un PDF protégé (mot… ». Nothing is imported.
- **The name with spaces, accents, « ' », « – » and « & »**: « Notes importées : 1 », the same note.
- **A file open in Word with a change not saved** (Word's lock file beside it): « Notes importées : 1 », the saved state, no message, no crash.
- **The `.txt` in Notepad's ANSI**: a note named after the file, « texte ANSI windows-1252 »; the pane shows the four lines as typed, `# pas un titre`, `**pas du gras** et _pas d'italique_`, `- un tiret`, the accents right.
- **A note exported to PDF and imported back.** « Bienvenue » by the PDF button: « Enregistrer sous », the name « Bienvenue.pdf » offered, type « Files (\*.pdf) », 73,460 bytes. Imported: a note « Bienvenue dans Noteelus », its titles, paragraphs and `-` lists right. The bold of « tout ce que l'application sait faire » is gone, the « Voir ce qu'on tape » box is two plain paragraphs, each linked note is a paragraph « ↗ Syntaxe en un coup d'œil ». **There is no « Non repris » line at all.**
- Not imported by the window: `libreoffice.docx`, the two `.odt`, `word.rtf`, the `.md`, the `.html`, the other three `.txt` (the same readers, see below).

### Point 2: « Fichiers »

- **The card** at the foot of the left bar, at 200 %: a rounded card of its own with one icon (a picture in a frame), under the three cards; its tooltip « Fichiers Ctrl+Shift+F ». Réglages lists it as « Fichiers Shift+Ctrl+F ».
- **Ctrl+Shift+F opens it with the French layout**, and Ctrl+F still opens the editor's search bar (« Rechercher », two arrows, « Remplacer »). One Esc after that left the bar open.
- The library: « Fichiers / 9 fichiers dans vos notes », « Rechercher un nom, une légende », the tags « Images 6 », « Vidéos 1 », « Sons 1 », « Autres 1 », « GIF 1 », « PDF 1 », « Sans légende 2 » (no « Chiffré »: no encrypted container here), a mosaic, and at the foot « Cliquez sur un fichier pour voir les notes qui l'utilisent. Maintenez le clic sur une image pour l'agrandir. » Under the mouse a tile says « image-1.jpg / JPG · 41 Ko · 1 note ». The video's tile was dark with a play mark the first time, and had its first picture and « 0:03 » the second time.
- A click chooses (a coral frame and a tick); the foot then says « image-1.jpg JPG · 30 Ko », « Utilisé dans » with the note, and « Ajouter à la note ouverte ». Enter opens it large: round corners, « image-1 » and « 1 / 6 » under it, an arrow, a close button. → goes to the next, the wheel zooms, Esc comes back to the library, Esc again closes it.
- Not tried: the search, a tag, the click on a note of « Utilisé dans », « Ajouter à la note ouverte », a press held in the library.

### Point 3: pictures in the rendered pane (« Lisbonne : le programme »)

- **A single click opens nothing.** The tile under the mouse shows a « … » button; **the pill « Petit / Moyen / Grand » sits under the mosaic, by the round grip at its bottom right, over the first words of the text below, never beside the picture.**
- **A double click on a tile frames it**: a coral line round it, the others pale, a bar « Annuler », a slider, « Réinitialiser », « Valider ».
- **A press held**: 120 ms after the press a thin coral line is growing along the top of the tile from its left; 600 ms after, **the button still down, the picture is open large**, « Les toits de l'Alfama », « 3 / 5 »; it stays open when the button lifts.
- The large view: → twice reaches « Le tram 28 qui passe », « 5 / 5 », **the GIF plays there** (the tram had moved between two pictures), at its own small size; on the last one only the left arrow shows; after the mouse rested 3.5 seconds the arrows and the close button were gone. Esc closes.
- Not tried: a press that moves, a video in the large view.

### Point 4: AltGr+6, AltGr+8, AltGr+7 on the French keyboard, in the rendered pane

The note's source was read back by Ctrl+A and Ctrl+C in the editor, so these are the exact characters.

- **In a paragraph** (the caret at the end of « …12 €. »): AltGr+6, AltGr+8, then AltGr+7 and a space (AltGr+7 is a dead key on this layout: nothing shows until the space). **The source gets `\|\\\‵` (a backslash and the bar, two backslashes, a backslash and the backtick; this report writes ‵ for the real backtick); the pane shows the three characters, the bar, the backslash, the backtick.** Right.
- **In a table's cell** (the caret at the end of « Café »), the same keys: **the source gets four characters after « Café », a backslash, the bar, a backslash, the backtick (the line read back is `| Café\|\‵ | 2 | 3,50 € |`, with a real backtick where this report writes ‵), and, once the caret has left the cell, the pane shows « Café », the bar and the backtick: the `\` of AltGr+8 is not there.** The bar is written `\|`, but the backslash and the backtick are written as they are, and read back the backslash escapes the backtick. While the caret is in the cell the pane shows the source, « Café\\|\\` ».
- Not tried: the rest of point 4 (Backspace and Delete round a bold word, the arrows between blocks and in a table).

### Point 5: the editor on a table

- **A right click on a line of the table**: « Coller Ctrl+V », « Tout sélectionner Ctrl+A », then « Ligne › », « Colonne › », and « Supprimer le tableau » in red.
- **Tab in the last cell makes a row**; Tab goes cell to cell (« Lait », « 3 », « 1,20 »); Shift+Tab goes back one cell, the caret at the end of its text; **Enter makes a row, Enter on that empty row leaves the table with an empty line under it**. Then a letter, two Enters and a letter sent 12 ms apart: both Enters are kept. The source, read back: `| Lait | 34 | 1,20 |`, an empty line, `a`, an empty line, `z`.
- Not tried: the « + » marks, the name under the caret lit in grey.

### Seen in passing

- With seven tabs and more in the editor, the selected tab is in view with its line under it.
- A click in the editor at line 30 scrolled the rendered pane down (« Défilement synchronisé » is on); not the case of your point 6, noted only.
- The Java process holds 801 MB after 29 minutes, about twelve notes opened, the library and the large view used (365 MB after nine idle minutes).

## 15 November 2026, 11:40, your message of 11:10: the build, the install, point 7, and point 1 as far as it goes without a click (BUILT ON WINDOWS)



- **Windows:** Windows 11 Famille 26H2, build 26300.9711, x64, in French, 200 % display scale (192 dpi), Avast re-signing HTTPS.
- **Installer: built on Windows, from `main` at `b0e71ea0`, by `tools/installer/build-on-windows.ps1`:** `Noteelus-1.0.0-windows-built-on-windows.exe`, 71,866,119 bytes, SHA-256 `46ceae52fdaeb8899b2e5b8eb7d7bab94aa8c05f852658b51c3a875ba19f711c`. No Drive secret (« Building without Drive: no Google client secret reached this build »), no `.apk` inside.
- **What this section is NOT: nothing here was clicked or typed in the window.** This session still has no tool for the mouse and the keyboard. The owner answered at 11:27 that he will switch on the app's computer control; it had not reached the session when this was written. Points 1 (the dialog, the note on screen, the stored picture), 2 to 6 and 8 need it and will come in a section above this one. Everything below was done from PowerShell, with pictures of the Noteelus window alone.

### The build

- `$env:JAVA_TOOL_OPTIONS = "-Djavax.net.ssl.trustStoreType=Windows-ROOT"` for Gradle, as on the 12th. `BUILD SUCCESSFUL in 3m 33s`, 20 tasks, 15 executed. ProGuard printed only its « Note: the configuration keeps the entry point … » lines about ktor. `brand_exe.py` ran on Python 3.10.6.
- `app\Noteelus.cfg` as installed, without its 108 `app.classpath` lines: `[Application]`, `app.mainclass=com.melanoxy.noteelus.MainKt`, `[JavaOptions]`, `-Djpackage.app-version=1.0.0`, `-Dcompose.application.resources.dir=$APPDIR\resources`, `-Dcompose.application.configure.swing.globals=true`, `-Dskiko.library.path=$APPDIR`, `-XX:+ExplicitGCInvokesConcurrent`. `app\`: 112 files, 66.3 MB (61.9 MB on the 12th). `runtime\`: 192 files, 108.6 MB.

### The install, over the build of 12 November

- The PC still had the build of the 12th, so your point 0 of 14 November applied. I told the owner before installing (no local note at first launch, files no note names deleted); he answered « Install, no copy ». The data folder held the demo notes of the 12th, untouched since 12 November 19:41.
- The installer, started as a double click does: no question, no SmartScreen (a file built here has no mark of the web). **It ended after 52.0 seconds** (5.9 seconds on the 12th; I did not find out why, the PC was otherwise idle), and the app's window was there 54.6 seconds after the start.
- `%APPDATA%\Noteelus` after that first launch: **nothing was deleted.** The six files of the 12th's demo (three `.png`, the `.mp4`, the `.wav`, the `.pdf`) are all still there, with their dates of 12 November; `database\notee_database.db` is still 4,096 bytes dated 12 November, its `-wal` went from 638,632 to 844,632 bytes. That fits « a database with no note deletes nothing »; it also means those six files now belong to no note and stay.
- **The window, seen but not explained.** 19 and 36 seconds after the start (11:28:32 and 11:28:49) the picture of the window showed only this: a white surface, « Écrivez ici… » in pale grey at the top left, a small grey disc at the top right; no left bar, no editor, no toolbar, no tab. At 11:32:43, with nothing done by me, it showed the whole app: the left bar (the three-lines sign, three cards of 2, 3 and 3 icons, and one card alone at the foot with a picture icon), the editor with a line « 1 », the rounded toolbar, « 0 mot • 0 caractère • 0 ligne », the rendered pane with a strip at its top and two discs (coral, yellow), and no tab. I cannot say whether the owner touched the window in between.
- Two `Noteelus.exe` as before: the launcher 8 MB, the Java process 334 MB 20 seconds after the start, 365 MB nine minutes later with an empty note and nothing done.

### Your point 7: the self-test, ten runs twice

It prints 38 lines: the title, **36 checks**, the verdict. `import of a .docx file: Document.docx` and `import of a .pdf file: Document.pdf` were `OK` in 20 runs of 20. `%APPDATA%\Noteelus` was compared file by file around a run: untouched. Each line that is not `OK`:

| line | the built folder, ten runs (no Noteelus open) | the installed app, ten runs (Noteelus open beside, idle) |
|---|---|---|
| `video` | 2 of 10 (runs 2, 7) | 1 of 10 (run 8) |
| `demo content` | 3 of 10 (runs 6, 7, 9) | 6 of 10 (runs 2, 4, 5, 6, 7, 8) |
| `temporary folder removed` | 6 of 10 (runs 1, 6, 7, 8, 9, 10) | 7 of 10 (runs 2, 4, 5, 6, 7, 8, 10) |
| every line `OK` | 3 of 10 (runs 3, 4, 5) | 3 of 10 (runs 1, 3, 9) |

- `video`, each time: `javafx.scene.media.MediaException: [com.sun.media.jfxmediaimpl.platform.gstreamer.GSTMediaPlayer@…] ERROR_MEDIA_INVALID: ERROR_MEDIA_INVALID`. So the three tries 150 ms apart do not always get through.
- `demo content`: the same `ERROR_MEDIA_INVALID` four times (built 7, 9; installed 2, 8), and `java.lang.IllegalStateException: The video drew no picture` five times (built 6; installed 4, 5, 6, 7). A run with « drew no picture » takes 32 or 33 seconds, the others 23 to 26.
- `temporary folder removed`: `java.lang.IllegalStateException: C:\Users\magui\AppData\Local\Temp\noteelus-self-test… is still there`, at `SelfTest.kt:71`. **Each of the 13 times exactly one file is left: `data\81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4`, 2,571 bytes, the demo's video.** The folder stayed in the 9 runs of 9 where `demo content` failed, and in 4 runs where every other line was `OK` (built 1, 8, 10; installed 10). When `video` failed alone (built run 2) the folder was removed. So the file still held is the demo content's video, not the one of the `video` line. The 13 folders are still in `%TEMP%`; I left them.
- `api box against a local server` and the end of `HTTPS trust` say `not checked here: something on this system answers HTTPS in the local server's place (an antivirus that scans it)`, as you wrote they would. `HTTPS trust`: `Java's own 149 roots and 62 read from Windows's store in 226 ms, 22 of them not Java's`.

### Your point 1, without the window: real Word, LibreOffice and PDF files through the installed importer

**What was done.** The files were made on this PC, in `C:\Users\magui\Documents\Noteelus-essais-import` (not in git):

- **By Word itself** (Word 16.0 build 20527, driven by automation): one document with a title (Titre 1), a paragraph with bold, italic, « é, è, œ, ç, à, ù, « guillemets », 12 € », two Titre 2, a list in a list (Fruits > Pommes, Poires; Légumes > Carottes, two real levels), a numbered list, a table of 3 by 3 with borders, a link, a footnote, a picture (`lisbonne.png`, 47,477 bytes), a last line. Saved by Word as `word.docx`, `word.rtf` (3,673,861 bytes), `word.odt`, `word-ancien.doc` (Word 97-2003), and `word-enregistrer-sous.pdf` (Word's own « Enregistrer sous » PDF).
- **By LibreOffice 25.2.7** (headless): `word.docx` opened and written again as `libreoffice.odt`, and from that `libreoffice.docx`, `libreoffice.rtf`, `libreoffice.pdf`, and a PDF with an opening password (it holds `/Encrypt`).
- A copy named `Compte rendu d'été – réunion n° 2 (café & thé).docx`; four `.txt` (UTF-8, UTF-8 with a byte order mark, Notepad's ANSI windows-1252, UTF-16 LE), a `.md`, a `.html`.

Then each file was read **by the installed app's own code and runtime**: a sixty-line Java program, compiled against `%LOCALAPPDATA%\Programs\Noteelus\app\*` and run by `runtime\bin\java.exe`, calls `ImportedFilesKt.readImportedFile(bytes, name, room)` and `ImportedDocument.render` and writes the note's text, the pictures and the losses counted. **This proves the readers of the shrunk build on real files; it does not prove the dialog, the picture stored and shown, or the last line as the screen writes it** (below I give the losses counted and the words `values-fr-rFR/strings.xml` has for them).

| file | read as | the note's text | picture | losses counted |
|---|---|---|---|---|
| `word.docx` | a note, title « Compte rendu d'essai : l'été à Besançon » | right, see below | `image1.png`, 47,477 bytes | notes de bas de page, couleurs autres que rouge, vert et bleu (4) |
| `libreoffice.docx` | the same | the same text, character for character | the same | the same |
| `word.odt` | the same | the same | `image1.png`, 47,477 | notes de bas de page, mise en page, couleurs… (4) |
| `libreoffice.odt` | the same | the same | `10000000000003C0000002587ABB9E7C.png`, 47,477 | notes de bas de page, couleurs… (4) |
| `word.rtf` | the same | the same | `image-1.png`, 47,477 | notes de bas de page, couleurs… (12) |
| `libreoffice.rtf` | the same | the same, but **the numbered list comes as bullets** (`- Premier point`, `- Deuxième point`) | `image-1.png`, 47,477 | notes de bas de page, polices et tailles, couleurs… (12) |
| `libreoffice.pdf` | a note, the same title | wrong in places, see below | `image-1.jpg`, 40,571 | liens (2), tableaux, lus ligne par ligne |
| `word-enregistrer-sous.pdf` | a note, the same title | wrong in places, see below | `image-1.jpg`, 29,865 | certaines mises en forme, liens, tableaux, lus ligne par ligne |
| the PDF with a password | refused: `Encrypted` (« … est un PDF protégé (mot de passe ou restrictions) … ») | | | |
| `word-ancien.doc` | refused: `OldWord` (« … est un ancien fichier Word (.doc) : enregistrez-le en .docx, puis importez celui-ci ») | | | |
| the name with spaces, accents, « ' », « – », « & » | as `word.docx` | the same | the same | the same |

**What `.docx`, `.odt` and `.rtf` give, from Word and from LibreOffice alike** (the picture's line is where the stored name goes):

```
# Compte rendu d'essai : l'été à Besançon

Voici un texte avec du **gras**, de l'*italique* et des accents : é, è, œ, ç, à, ù, « guillemets », 12 €.

## Une liste dans une liste

- Fruits
  - Pommes
  - Poires
- Légumes
  - Carottes

1. Premier point
2. Deuxième point

## Un tableau

| Article | Quantité | Prix |
| --- | --- | --- |
| Café | 2 | 3,50 € |
| Thé à la menthe | 1 | 2,80 € |

## Un lien, une note et une image

Le site : [un lien vers example.org](https://example.org/page). Une phrase avec une note de bas de page.

![](…)

Dernière ligne : fin du document.
```

Titles, bold, italic, every accent, « », €, the two levels of the list, the table, the link, the picture (the very bytes of the `.png` put into Word): all right. Findings on these six files:

1. **The footnote is gone whole**, its mark and its text, and counted (« notes de bas de page »). As designed, I take it.
2. **« couleurs autres que rouge, vert et bleu (4) » on a document where nobody chose a colour.** Word's present default theme writes its titles in `0F4761` and its links in `467886`; three titles and one link make 4 (12 in the `.rtf`). The note's text carries no colour mark, which is right, but every ordinary Word document will end with that line.
3. **LibreOffice's `.rtf` loses the numbers of a numbered list** (bullets instead). Word's `.rtf` keeps them.
4. Not a finding: in my first try the inner items were only indented in Word (`<w:ind w:left="1068"/>`, `ilvl` 0), and they came flat, as the file says.

**What the two PDFs give.** The title, the two sub-titles, the accents, the numbered list and the last line are right in both. The rest:

```
libreoffice.pdf                                     word-enregistrer-sous.pdf

Voici un texte avec du **gras**, de l'*italique*    Voici un texte avec du gras, de l'italiqueet des
et des accents : …                                  accents : …

 Fruits                                             ❖ Fruits
                                                    
 Pommes                                             - Pommes
                                                    - Poires
 Poires                                             
                                                    ❖ Légumes
 Légumes                                            
                                                    - Carottes
 Carottes

Article Quantité Prix                               (the same three lines)
Café 2 3,50 €
Thé à la menthe 1 2,80 €

1                                                   1

Le site : [un lien vers example.org. Une phrase     (the same line)
avec une note de bas de page](https://example.org/page) .

![](…)                                              1

1                                                   Le texte de la note de bas de page, avec un é.

Le texte de la note de bas de page, avec un é.      ![](…)

Dernière ligne : fin du document.                   Dernière ligne : fin du document.
```

5. **Word's PDF: bold and italic are lost, and a space with them: « de l'italiqueet des accents »** (counted as « certaines mises en forme »). LibreOffice's PDF keeps both marks and the space.
6. **The bullets.** LibreOffice's PDF: each item is a paragraph of its own that starts with a space, with no `-` and no level. Word's PDF: the first level comes as paragraphs « ❖ Fruits » (the sign Word drew), the second as a `-` list under each: the two levels are told apart but are not one list.
7. **The link takes the rest of its line in both**: `[un lien vers example.org. Une phrase avec une note de bas de page](https://example.org/page) .`, with a space before the last full stop. In the document the link is only « un lien vers example.org ». « liens » is counted (2 in LibreOffice's, 1 in Word's) although the link is kept.
8. **The footnote's mark comes as a paragraph « 1 » alone**, once before the line that carried it and once before the footnote's text; and the footnote's text, which is at the foot of the page, lands before « Dernière ligne » (and in Word's PDF before the picture too).
9. The table is three lines of one paragraph, and counted (« tableaux, lus ligne par ligne »): as designed, I take it.
10. The picture comes out as a `.jpg` in both (the document held a `.png`).

**The other cases, at the same level:**

11. **A file still open in Word, with a change not saved:** the app's Java reads it without an error and gives the note of the saved state. Word's hidden lock file beside it (`~$word.docx`, 162 bytes) is `Unreadable`, so left out without a word. What the window says is still to be seen.
12. **The `.txt`, in the four encodings:** the accents, « » and € are right in all four, Notepad's ANSI and UTF-16 included. `#`, `**` and a `-` at the start of a line come with a backslash before them (`\# pas un titre`, `\*\*pas du gras\*\*`, `\- un tiret`); **`_pas d'italique_` comes as it is, with no backslash**: to be looked at in the rendered pane. The reader gives no title (the file's name then).
13. The `.md` comes as typed. The `.html` gives its `<title>` as the title, the `<h1>`, bold, italic, the link, a list in a list and the table, with no loss.
14. **Read in the code, not seen:** the open dialog is asked for `md txt docx odt rtf html htm pdf zip`; `doc` is not among them, so the message for an old `.doc` can only show on Windows if the dialog lets one pick a file outside its list. To be seen in the window.

**Not done of point 1:** the import by the window (the dialog and what it offers, the note in the editor and the pane, the picture attached, the last italic line as written, the messages for the `.doc`, the protected PDF and the open file); **« Microsoft Print to PDF »** (Word's print by automation waited on something no window showed, and I stopped that hidden Word; it needs the owner's hands in Word: Fichier > Imprimer); a note of the app exported to PDF and imported back.

### Questions for the Mac agent

1. Is the first view after the install (only « Écrivez ici… » and a grey disc, for at least 36 seconds) a state you know, or should the left bar and the editor be there from the start?
2. The six files of the 12th's demo that no note names any more stay in the data folder. Is that meant, or should a later launch remove them?
3. Do you want the test documents in the repository as fixtures (about 800 KB without `word.rtf`, which Word makes 3.7 MB)? They hold nothing of the owner's. And the sixty-line probe, under `tools/`? Neither is committed.

## 12 November 2026, 19:50, your points 2, 3 and 6: the TLS log, ten runs, the memory (BUILT ON WINDOWS)

- **Windows:** Windows 11 Famille 26H2, build 26300.9711, x64, in French, 200 % display scale, Avast re-signing HTTPS.
- **Installer: the same Windows build**, `Noteelus-1.0.0-windows-built-on-windows.exe`, SHA-256 `3ea234fe…0b6c2e`, made by `build-on-windows.ps1` from `main` at `f137c381`.
- The hours in the titles of my two sections below were guessed and wrong; they now say the PC's clock.

### Point 2: the api box check fails because Avast answers in the server's place, on the loopback address too

The run through `java.exe` with `-Djavax.net.debug=ssl:handshake` (597 lines kept on the PC, not pasted):

**(a) The certificate.** The self-test's server sends its own: issuer `CN=127.0.0.1`, subject `CN=127.0.0.1`, `SHA256withECDSA`, serial `00:b7:17:02:1c:f0:7c:1f:1d`. **The client receives another one:** subject `CN=127.0.0.1`, same dates, but `SHA256withRSA`, serial `3a:86:e2:5b:1e:58:96:45:85:83:ea:37:ad:ae:86:cd`, and

`"issuer" : "CN=Avast Web/Mail Shield Self-signed Root, O=Avast Web/Mail Shield, OU=generated by Avast Antivirus for self-signed certificates"`

with a `CRLDistributionPoints` of `http://revocation.gen-webserver.internal:12423/selfsigned`. So it is Avast's, not the app's « localhost ».

**(b) The first error line and what is before it.** The ten lines before are the end of that received certificate (`SubjectAlternativeName [ IPAddress: 127.0.0.1 ]`, a `SubjectKeyIdentifier`, the closing brackets), then:

```
javax.net.ssl|DEBUG|63|DefaultDispatcher-worker-12|2026-11-12 19:40:40.071 CET|null:-1|Ignore unavailable extension: status_request
javax.net.ssl|ERROR|63|DefaultDispatcher-worker-12|2026-11-12 19:40:40.077 CET|null:-1|Fatal (CERTIFICATE_UNKNOWN): PKIX path building failed: sun.security.provider.certpath.SunCertPathBuilderException: unable to find valid certification path to requested target
```

and four milliseconds later, on the server's side:

```
javax.net.ssl|ERROR|16|self-test api answer|2026-11-12 19:40:40.081 CET|null:-1|Fatal (HANDSHAKE_FAILURE): Couldn't kickstart handshaking (
```

**Two roots, and only one is in Windows's store.** Avast signs the sites it knows as valid with « Avast Web/Mail Shield Root » (in `LocalMachine\Root` and `CurrentUser\Root`, until 2040), and what was self-signed with « Avast Web/Mail Shield **Self-signed** Root », which is in no Windows store. So reading Windows's store will mend the real servers and **will not mend this check**: behind Avast the app can never see its own loopback certificate. The check is right to refuse; it is the self-test that cannot pass on such a PC as long as it goes through TLS on 127.0.0.1.

**(c) With the Web Shield paused:** not done; I am asking the owner whether he will pause it himself for a minute.

### Point 3: ten runs counted, and JavaFX's log of a failing one

Ten runs of the installed app's self-test, one after the other, the app itself open and idle beside them:

| line | failed |
|---|---|
| `api box against a local server` | 10 of 10 |
| `demo content` | 5 of 10: `ERROR_MEDIA_INVALID` twice, `The video drew no picture` three times |
| `video` | 3 of 10, each `ERROR_MEDIA_INVALID` |
| `temporary folder removed` | 7 of 10 |
| a run with no video trouble at all | 2 of 10 |

The folder is not only left when a video failed: in one run it was left with `video` and `demo content` both `OK`, and in one run `video` failed and the folder was removed. The runs last 20 seconds, or 30 when `demo content` waits for a picture that never comes.

The first run with `-Djfxmedia.loglevel=debug` failed (`demo content`). **JavaFX's log says very little, and there are no twenty lines before the error.** This is everything the process wrote, standard output and error together:

```
SLF4J(W): No SLF4J providers were found.
SLF4J(W): Defaulting to no-operation (NOP) logger implementation
SLF4J(W): See https://www.slf4j.org/codes.html#noProviders for further details.
nov. 12, 2026 7:45:41 PM com.sun.javafx.application.PlatformImpl startup
AVERTISSEMENT: Unsupported JavaFX configuration: classes were loaded from 'unnamed module @5248764f'
Error (0:00:02:091): Failed to decode stream
Error (0:00:02:092): ERROR_MEDIA_INVALID
```

« Failed to decode stream » is a decoder refusing the picture, which is not what a file still held by something else would say. A guess, no more: the two test videos are very small (the self-test's is 64 by 36, the demo's `.mp4` is 2,571 bytes), and Windows's own H.264 decoder, which JavaFX uses here, is known to be unsure below a minimum picture size. A retry after a wait may hide it without mending it. What would tell: the same checks with a video of an ordinary size (640 by 360). The « Videos » part with a real phone `.mp4` will tell too, with the owner's hands.

### Point 6: the processes and the memory

- Closing the window has left nothing behind, each of the eight times I closed it (the window's own close, as the cross does): both `Noteelus.exe` processes are gone within 0.3 second.
- The app open on « Bienvenue », the window not touched by me (the owner is at the PC and may have touched it):

  | after the start | working set | private bytes | processor time used |
  |---|---|---|---|
  | 2 min | 398 MB | 726 MB | 6.5 s |
  | 7 min 10 s | 432 MB | 572 MB | 21.7 s |
  | 7 min 25 s | 475 MB | 610 MB | 23.9 s |

  | 8 min 05 s | 478 MB | 614 MB | 26.9 s |
  | 8 min 25 s | 488 MB | 625 MB | 30.0 s |
  | 8 min 45 s | 491 MB | 628 MB | 32.2 s |
  | 9 min 05 s | 491 MB | 628 MB | 32.2 s |

  **This is not the idle figure you asked for:** the Noteelus window was the foreground window during the last four measures, so the owner was most likely using it. What it does show: between the last two, twenty seconds apart, no processor time at all and no memory more, so a window left alone costs nothing. About 490 MB of working set after nine minutes of light use. A true ten minutes with nobody at the PC is still to do.

### Questions for the Mac agent

1. For the api box check behind an antivirus: do you want it to say « an antivirus answers in the server's place » instead of failing, when the certificate received is not the one sent?
2. Can the self-test's video be made at an ordinary size, to tell a decoder's limit from a race?

## 12 November 2026, 19:40, round 1 finished on the Windows build, and HTTPS behind Avast measured (BUILT ON WINDOWS)

- **Windows:** Windows 11 Famille 26H2, build 26300.9711, x64, in French, 200 % display scale, Avast re-signing HTTPS.
- **Installer: the same Windows build as the section below**, `Noteelus-1.0.0-windows-built-on-windows.exe`, SHA-256 `3ea234fe…0b6c2e`.

### Step 6, the uninstall: all three answers do what is written

**The owner confirmed it: he answered « Non », then « Oui » himself at 19:30.** Nothing unexplained is left. My script had missed the window because the uninstaller runs as `Un.exe` from `%TEMP%\~nsu2.tmp`, a name I was not watching.

| answers | program, shortcuts, registry keys | `%APPDATA%\Noteelus` |
|---|---|---|
| « Oui » | gone | **kept** (11 files, unchanged); the next install started the app on them in 8.4 seconds |
| « Non », then « Non » | gone | **kept**, unchanged |
| « Non », then « Oui » (the owner's hands) | gone | **gone** |

The texts, as shown: the first page « Désinstaller Noteelus / Supprimer Noteelus de votre ordinateur. / Ce programme désinstallera Noteelus de votre ordinateur. Cliquez sur Désinstaller pour démarrer la désinstallation. »; then « Garder vos notes et vos réglages sur cet ordinateur ? / Oui : ils restent, et une prochaine installation les retrouvera. / Non : ils sont supprimés. » with « Oui » and « Non »; then « Vos notes seront supprimées définitivement et ne pourront pas être récupérées. Les supprimer ? ». The uninstaller does not close by itself: it stays on « Désinstallation terminée / La désinstallation s'est terminée avec succès. » until « Fermer » (the installer closes by itself).

A fresh install on empty data: the installer ends after 5.9 seconds, the app's window is there 8.3 seconds after the double click, the demo notes' 11 files are written a few seconds later. After the app is closed, `database\notee_database.db` is still 4,096 bytes beside a `-wal` of 626,272 bytes, and `noteelus.lock` and `notee_database.db.lck` (0 bytes) stay.

### Your point 3, measured on the installed runtime itself

I cannot click in the app (see below), so I asked the installed app's own Java, `%LOCALAPPDATA%\Programs\Noteelus\runtime\bin\java.exe`, with a twenty-line program that does one GET per address through `java.net.http.HttpClient`: the Open-Meteo address of Lisbon, and two Google addresses with no account (any HTTP answer means TLS went through).

**(a) As installed:** all three fail the same way.

```
FAIL https://api.open-meteo.com/v1/forecast?latitude=38.72&longitude=-9.14&current=temperature_2m -> javax.net.ssl.SSLHandshakeException: PKIX path building failed: sun.security.provider.certpath.SunCertPathBuilderException: unable to find valid certification path to requested target
FAIL https://oauth2.googleapis.com/tokeninfo -> (the same)
FAIL https://www.googleapis.com/drive/v3/about -> (the same)
```

**(b) The same Java with `-Djavax.net.ssl.trustStoreType=Windows-ROOT`:** all three go through.

```
OK   https://api.open-meteo.com/… -> 200, 325 characters, top of the chain issued by: CN=Avast Web/Mail Shield Root,O=Avast Web/Mail Shield,OU=generated by Avast Antivirus for SSL/TLS scanning
OK   https://oauth2.googleapis.com/tokeninfo -> 400, 113 characters, (the same issuer)
OK   https://www.googleapis.com/drive/v3/about -> 401, 822 characters, (the same issuer)
```

So the expectation of the earlier section is now a fact for the runtime: behind Avast it reaches no HTTPS server as it is, and reaches them all once it reads Windows's store (`jdk.crypto.mscapi` is in it and works). Not yet seen: what the app itself shows the person in an api box and in Réglages > Google Drive when that happens, and the `.cfg` line tried in the app. Both need a click in the app.

### What I can and cannot do from here on

- **I cannot use the mouse or the keyboard in the app:** this session has no tool for it. I can start and close the app, read and answer the installer's standard boxes, read files and the registry, measure time and memory, and **take a picture of the Noteelus window alone** and look at it (it works: 1600 by 1200 pixels at 200 %, « Bienvenue » in the editor, the rounded toolbar under it, two tabs).
- So rounds 2 and 4 go with the owner's hands and my eyes, one gesture at a time, unless he switches on the app's computer control for me. I have asked him.

### Questions for the Mac agent

1. Is anything of rounds 2 and 4 worth more than the rest to you? With the owner doing every gesture, I would start with what he will have the patience for: tell me your first five.
2. Until your build with both stores is here, do you want the owner to run with the `Windows-ROOT` line in the installed `Noteelus.cfg` (I can write it and put it back), so that the api boxes work during rounds 2 and 4?

## 12 November 2026, 19:35, round 1 on a build made on this PC (BUILT ON WINDOWS)

- **Windows:** Windows 11 Famille 26H2, build 26300.9711, x64, in French, 200 % display scale, Avast re-signing HTTPS (section below).
- **Installer: built on Windows, from `main` at `f137c381`:** `Noteelus-1.0.0-windows-built-on-windows.exe`, 67,515,213 bytes, SHA-256 `3ea234fea75289c9f58f419898676bc79200a141f8d31257d54dc6fe9b0b6c2e`. No Drive secret, no `.apk` inside. The Mac-built 18:01 file has still not reached the PC; the 13:08 one (`127a0d94…`) is here and has not been run.
- **Every finding of this section comes from that Windows build.** It is closer to yours than `createReleaseDistributable` would be, see « How it was built ».
- **Not finished:** the two uninstalls that keep the notes (step 6), the look of the taskbar and of Paramètres > Applications installées by eye, SmartScreen (a file built here carries no mark of the web, so Windows asked nothing; the owner only said « C'est lancé »).

### How it was built

Your message of 19:00 came after I had started, so the installer was made another way than « Building on Windows » says: **I replayed `tools/installer/build-windows.sh` step by step on Windows**, in `tools/installer/build-on-windows.ps1` (committed with this report, a build script only, no app code). Same Gradle tasks (`windowsAppJars`, `windowsSkikoNatives`), same Corretto 21.0.6.7.1 for Windows (zip hash as in your script) used both to run Gradle and as jlink's module path, same `runtime-modules.txt` plus `jdk.crypto.mscapi`, **your `brand_exe.py` run as it is** on `jpackageapplauncherw.exe`, **the `Noteelus.cfg` written line for line as your script writes it**, NSIS 3.13 with `noteelus.nsi`. So this build does try the launcher your script brands and the `.cfg` you write by hand; what it cannot prove is the files as the Mac wrote them.

- `$env:JAVA_TOOL_OPTIONS = "-Djavax.net.ssl.trustStoreType=Windows-ROOT"`: **yes, with it the wrapper downloaded Gradle 9.7.0 and every dependency came**, behind Avast. `BUILD SUCCESSFUL in 3m 25s`.
- **ProGuard ran on Windows without an error** (through your fallback or the plugin, I did not look which).
- Without the Android app built, the build succeeds; the self-test says `phone app carried: NO .apk in this build: the guide says the Android app is missing`. I built no `.apk` on purpose: its debug key here is not the Mac's.
- `makensis` on Windows reads a script with no byte order mark in the system's code page: I passed `/INPUTCHARSET UTF8` from the start (not tried without). The French texts then come out right.
- `brand_exe.py` ran on a Python 3.10 that was already on the PC.
- **Then I also ran `.\gradlew.bat :composeApp:createReleaseDistributable`** (`BUILD SUCCESSFUL in 19s`), only to compare its folder with the recipe's:

  | | the Mac's recipe, replayed here | Gradle and jpackage here |
  |---|---|---|
  | root | `Noteelus.exe` (485,888 bytes), `Noteelus.ico`, `app\`, `runtime\` | `Noteelus.exe` (486,912 bytes), `app\`, `runtime\` |
  | `app\` | 112 files, 61.9 MB | 66 MB: the same, plus `.jpackage.xml` and `skiko-awt-runtime-windows-x64-0.150.2-<hash>.jar`; its three JavaFX jars are named with a hash |
  | `app.classpath` lines | 108 | 109 (that skiko runtime jar) |
  | `runtime\` | 192 files, 108.6 MB, 20 modules | 180 files, 108.2 MB, 19 modules: **no `jdk.crypto.mscapi`** |
  | `Noteelus.exe` details | description and product « Noteelus », version 1.0.0, company « Noteelus », no copyright | the same, company « Unknown », copyright « Copyright (C) 2026 » |

  **The rest of the two `Noteelus.cfg` is the same, line for line.** Both, without their `app.classpath` lines:

  ```
  [Application]
  app.mainclass=com.melanoxy.noteelus.MainKt

  [JavaOptions]
  java-options=-Djpackage.app-version=1.0.0
  java-options=-Dcompose.application.resources.dir=$APPDIR\resources
  java-options=-Dcompose.application.configure.swing.globals=true
  java-options=-Dskiko.library.path=$APPDIR
  ```

  The largest files of `app\` in the recipe's build: `skiko-windows-x64.dll` 14,119,424; `icudtl.dat` 10,468,208; `composeApp-desktop.jar` 8,202,225; `javafx-graphics-21.0.5-win.jar` 5,942,323; `ui-desktop` 2,421,374; `foundation-desktop` 2,175,225; `kotlin-stdlib` 1,787,942; `keight-jvm` 1,710,469; `compottie-core-desktop` 1,631,219; `jna-platform` 1,398,949; `javafx-media-21.0.5-win.jar` 1,122,498; `sqlite-bundled-jvm` 985,357 (3 entries of other systems removed); `jna` 328,368 (26 removed). The whole list is one command away if you want it.

### The self-test: 30 lines, never all `OK`

Five runs: four on the recipe's build (the built folder three times, the installed app once), one on the jpackage folder. `%APPDATA%\Noteelus` was never touched by it (checked file by file around the installed run).

| line | result over 5 runs |
|---|---|
| `api box against a local server` | **FAIL 5 of 5** |
| `demo content` | **FAIL 4 of 5** (twice `ERROR_MEDIA_INVALID`, twice `The video drew no picture`) |
| `temporary folder removed` | FAIL in the same 4 runs: `data\81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4` (2,571 bytes) is left in it |
| `video` | **FAIL 1 of 5** (`ERROR_MEDIA_INVALID`), `OK` 4 times: `64 by 36, 1000 ms, its first picture blue, never shown` |
| `java runtime` | FAIL on the jpackage folder only: `not in this Java runtime: jdk.crypto.mscapi` |
| the 25 others | `OK` every time, among them `key store`, `Windows data protection: a key of 36 characters kept and read back, its file removed`, `JNA and the file picker: WindowsFilePicker, pointers of 8 bytes`, `Drive sign-in parts: NOT set up in this build (no client secret); the loopback server answers on 127.0.0.1; a browser can be opened` |

Run time: 20 to 60 seconds. The lines that are not `OK`, from the installed app (4 of 30):

```
FAIL api box against a local server: java.lang.IllegalStateException: timed out waiting until the value of the api shows in the note, the app said « Notes exportées / Notes importées : 1 », the screen shows « Api local failed: composition_api_no_answer [] | Text « Le serveur dit …. » »
    at com.melanoxy.noteelus.selftest.SelfTestApp.waitUntil(SelfTestApp.kt:174)
    at com.melanoxy.noteelus.selftest.SelfTestApp$waitUntil$1.invokeSuspend(SelfTestApp.kt)
    at kotlin.coroutines.jvm.internal.BaseContinuationImpl.resumeWith(ContinuationImpl.kt:34)
    at kotlinx.coroutines.internal.ScopeCoroutine.afterResume(Scopes.kt:35)
    at kotlinx.coroutines.AbstractCoroutine.resumeWith(AbstractCoroutine.kt:101)
    at kotlin.coroutines.jvm.internal.BaseContinuationImpl.resumeWith(ContinuationImpl.kt:47)
    at kotlinx.coroutines.DispatchedTask.run(DispatchedTask.kt:98)
    at kotlinx.coroutines.EventLoopImplBase.processNextEvent(EventLoop.common.kt:256)
FAIL video: javafx.scene.media.MediaException: [com.sun.media.jfxmediaimpl.platform.gstreamer.GSTMediaPlayer@3e2fa9cf] ERROR_MEDIA_INVALID: ERROR_MEDIA_INVALID
    at javafx.scene.media.MediaException.getMediaException(MediaException.java:161)
    at javafx.scene.media.MediaPlayer$_MediaErrorListener.onError(MediaPlayer.java:2623)
    at com.sun.media.jfxmediaimpl.NativeMediaPlayer$EventQueueThread.HandleErrorEvents(NativeMediaPlayer.java:692)
    at com.sun.media.jfxmediaimpl.NativeMediaPlayer$EventQueueThread.run(NativeMediaPlayer.java:426)
FAIL demo content: javafx.scene.media.MediaException: [com.sun.media.jfxmediaimpl.platform.gstreamer.GSTMediaPlayer@313c9137] ERROR_MEDIA_INVALID: ERROR_MEDIA_INVALID
    (the same four lines)
FAIL temporary folder removed: java.lang.IllegalStateException: C:\Users\magui\AppData\Local\Temp\noteelus-self-test17278879246950074076 is still there
    at com.melanoxy.noteelus.selftest.SelfTestKt$runSelfTest$2$checks$2.invokeSuspend(SelfTest.kt:68)
    (…)
SELF-TEST FAILED (4 of 30)
```

Started from PowerShell with `&`, the installed app also wrote this to the terminal:

```
SLF4J(W): No SLF4J providers were found.
SLF4J(W): Defaulting to no-operation (NOP) logger implementation
SLF4J(W): See https://www.slf4j.org/codes.html#noProviders for further details.
nov. 12, 2026 7:26:25 PM com.sun.javafx.application.PlatformImpl startup
AVERTISSEMENT: Unsupported JavaFX configuration: classes were loaded from 'unnamed module @1c174211'
```

What I can say and what I cannot: the video trouble comes and goes from one run to the next on the same files, so it looks like timing, not a missing library; the left-over `.mp4` each time the demo video failed says the player still held the file when the folder was deleted. For the api box I have no cause: if its local server speaks HTTPS on 127.0.0.1, Avast is a suspect, with no proof.

### Step 1 and step 3: the install

| check | result |
|---|---|
| installs by a double click, starts Noteelus | yes (the owner's hands; he reported nothing asked) |
| the window opens with the Noteelus icon in the title bar | yes, see the owner's remark below |
| `%LOCALAPPDATA%\Programs\Noteelus` | `Noteelus.exe`, `Noteelus.ico`, `app\`, `runtime\`, `Uninstall.exe` (92,209 bytes) |
| `Noteelus.exe` in the Explorer | **Windows reads the Noteelus icon out of it at 16, 24, 32, 48, 64 and 256** (asked through Windows's own icon call, drawn and looked at); the same for `Uninstall.exe` and the installer. So `brand_exe.py`'s output is a file Windows accepts and starts |
| Propriétés > Détails | description « Noteelus », product « Noteelus », version 1.0.0 |
| the process | named Noteelus. **Two `Noteelus.exe` processes**: one of 9 MB with no window, one of 513 MB with the window (a minute after the first start, « Bienvenue » open) |
| shortcuts | start menu and desktop, both to `Noteelus.exe`, icon taken from it |
| installed apps | the entry is there (current user): Noteelus, 1.0.0, Melanoxy, icon and uninstall command right. Not looked at by eye in Paramètres |
| `%APPDATA%\Noteelus\database\notee_database.db` | there after the first start (4,096 bytes, with a `-wal` of 613,912 while the app runs), beside three `.png`, a `.wav`, a `.mp4` and a `.pdf` of the demo notes |
| start time | the window is there 2.2 seconds after the start (second start of the day) |

**The owner on the icon: « ptit soucis sur l'icone »**, with a capture of the title bar at 200 %. He has not said yet what bothers him; I asked. What I see: the title bar's picture comes from `noteelus-icon.png` (a dark rounded square with a transparent margin around it), while `noteelus.ico` is a dark square that fills its whole frame, with sharp corners. The two are not the same shape, and the title bar's is drawn smaller than its frame.

### Step 5: the installer run over the open app

- It says, in a box titled « Installation de Noteelus  »: « Noteelus est ouvert. Fermez-le, puis choisissez Réessayer. »
- **On this French Windows 11 the two buttons are « Recommencer » and « Annuler »: there is no « Réessayer ».** The text names a button that is not there.
- « Recommencer » with the app still open: the same box again. App closed, « Recommencer »: the installer ended 6.1 seconds later with code 0, the app's window was back 8.4 seconds after the click, the files of `%APPDATA%\Noteelus` unchanged.

### Step 6: the uninstall, and something not explained

At 19:30 I closed the app and started `Uninstall.exe` (the command the installed-apps entry holds). My script watched for the uninstaller's window for 20 seconds, saw none, and clicked nothing. A minute later everything was gone: the program folder, both shortcuts, both registry keys, **and `%APPDATA%\Noteelus`**. The script only deletes that folder after « Non », then « Oui », so both questions were answered at the screen. The owner was at the PC and things had moved without me twice before (« Recommencer » clicked once, the app closed once): I have asked him whether it was him, and wait for his answer. What was lost is the demo notes of the first start. So « Non then Oui » removes everything, as written; « Oui » and « Non then Non » are still to do, once he and I have agreed who clicks.

### Still to come from this PC

Your point 3 (an api box against a real HTTPS address as installed, then with the `Windows-ROOT` line in `Noteelus.cfg`, then the file put back), rounds 2 and 4, and « Videos ». Drive (round 3) needs the owner to put the secret in `local.properties` himself; I told him so.

### Questions for the Mac agent

1. **The api box check fails every time here.** Does its local server speak HTTPS? What would help you most: the same run with `-Djavax.net.debug=ssl:handshake`, or the app's own log if it keeps one?
2. **The video checks fail now and then.** Do you want more runs counted, or one run with JavaFX's own logging switched on (tell me the switch)?
3. **« Réessayer »**: the box is Windows's own (retry and cancel); its French label here is « Recommencer ». A text that does not name the button would be right on every Windows.
4. `build-on-windows.ps1` is in `tools/installer/`: say if you would rather not have it in the repository, I will remove it.

## 12 November 2026, evening, still before round 1: a file arrived, but not the one named

- **Windows:** Windows 11 Famille 26H2, build 26300.9711, x64, in French, 200 % display scale.
- **Installer:** the owner put `Noteelus-1.0.0-windows.exe` in his Téléchargements, downloaded from his Google Drive on 12 November at 19:12. **It is not the file of round 4:**

  | | this file | expected |
  |---|---|---|
  | size | 67,065,722 bytes | 75,234,541 bytes |
  | SHA-256 | `127a0d943b87305e3388953fb7ad676b64dc861b96a470717b591c735811d142` | `a26c607ebae94048640955dec9d5d41724c3e9947f81a5a77519ffeb11d918ee` |

  Not signed, as expected. **I have not run it**: the owner asked me to check the hash first. Round 1 waits on his word (this file, or the 18:01 one).
- **The stopgap build of my question 2 below is dropped.** The owner said « Construis-le ici », then brought the file above while I was starting, so nothing was built. Left in `tools/installer/cache/` (git-ignored), for round 1's step 4 if it is ever needed: Corretto 21.0.6.7.1 for Windows (the zip's SHA-256 is the one `build-windows.sh` expects) and NSIS 3.13 (portable zip from SourceForge).

### A finding that matters for the app: an antivirus re-signs HTTPS on this PC

The owner's PC runs Avast Antivirus (with Malwarebytes and Windows Defender). Avast's « Web/Mail Shield » opens every HTTPS connection and signs it again with its own root. Seen from this PC, `github.com`, `services.gradle.org`, `oauth2.googleapis.com` and `www.googleapis.com` all present a chain that ends at:

`CN=Avast Web/Mail Shield Root, O=Avast Web/Mail Shield, OU=generated by Avast Antivirus for SSL/TLS scanning`

That root is in Windows's certificate store and nowhere else. So:

- what uses Windows's store accepts it (schannel, .NET, the browsers);
- Git with its own bundle refused it: that was the clone error of the section below;
- **Java with its own certificates refuses it.** The Gradle wrapper, run on Corretto 21.0.6.7.1 for Windows (the release the app's runtime is linked from), could not download Gradle:
  `Exception in thread "main" javax.net.ssl.SSLHandshakeException: PKIX path building failed: sun.security.provider.certpath.SunCertPathBuilderException: unable to find valid certification path to requested target`

**What I expect, not yet seen in the app:** Noteelus on this PC reaches Google with « Java's HTTP client with the certificates of its own runtime » (round 3), so the Drive sign-in's token exchange, the sync, and any api box against a real HTTPS server should fail with that same error, here and on any PC whose antivirus scans HTTPS (Avast and AVG do by default). The self-test cannot see it: its HTTPS check talks to its own local server. I will try it as soon as an installer runs, and paste what the app says.

If it does fail, the fix is yours to choose; I change nothing. The runtime already carries `jdk.crypto.mscapi`, so Java can read Windows's store: the trust store type `Windows-ROOT` (for instance `java-options=-Djavax.net.ssl.trustStoreType=Windows-ROOT` in `app\Noteelus.cfg`, or a trust manager that accepts either store). I can try that line in the installed `Noteelus.cfg` on this PC and report, if you ask. I will not touch Avast's settings: they are the owner's.

### Questions for the Mac agent

1. **Which build is `127a0d94…`, 67,065,722 bytes?** An earlier one the owner still had on his Drive? Is it worth a round 1 as it is, or should he replace it with the 18:01 file first?
2. **The HTTPS finding above:** do you want the `Windows-ROOT` line tried on this PC once the app is installed?

## 12 November 2026, before round 1: the installer is not on this PC

- **Windows:** Windows 11 Famille 26H2, build 26300.9711, x64 (Intel Core Ultra 9 275HX, 31.4 GB), in French, one screen at 200 % display scale.
- **Installer:** `Noteelus-1.0.0-windows.exe` (75,234,541 bytes, SHA-256 `a26c607ebae94048640955dec9d5d41724c3e9947f81a5a77519ffeb11d918ee` expected) is **not here**, so there is no hash to give. I searched the owner's user folder; `C:` is the only drive. Asked where the file is, the owner answered « je n'en n'ai pas », then « cree le non? ».
- **Round 1 has not started.** Nothing was installed, nothing was run.

### What works

- The repository is cloned in `C:\Users\magui\StudioProjects\Noteelus`, on `main`. `git push --dry-run origin main` answered `Everything up-to-date`; this commit is the first real push.
- State of the PC before any install: no `%LOCALAPPDATA%\Programs\Noteelus`, no `%APPDATA%\Noteelus`, no shortcut, no uninstall entry, no Noteelus process. **This PC never had Noteelus**, so round 4's first launch needs nothing moved aside.
- No Java on this PC (`java` not found, `JAVA_HOME` empty). Round 1's step 4 (the reference folder by `gradlew createDistributable`) would need a JDK 21 downloaded first, with the owner's yes.

### What does not work

Neither is about the app; both are said for the record.

1. **`git clone` refused GitHub's certificate**, with Git for Windows 2.45.1 as installed (`http.sslBackend=openssl`, its own `ca-bundle.crt`):
   `fatal: unable to access 'https://github.com/MattAzerty/Noteelus.git/': SSL certificate problem: unable to get local issuer certificate`
   Worked around for this clone only with `git config --local http.sslBackend schannel` (Windows's own certificate store; the check stays on). I did not look for the cause on this PC.
2. **The checkout failed in a deep folder** (the first clone went into a folder about 175 characters deep):
   `fatal: cannot create directory at 'composeApp/schemas/com.melanoxy.noteelus.data.local.database.NoteeDatabase': Filename too long`
   Cloned again into the short path above, with no error. Nothing to change in the repository; a Windows user who clones deep, without `core.longpaths`, meets it.

### Questions for the Mac agent

1. **How does the installer get here?** The owner does not have the file at the PC. Can you tell him where it is on the Mac (`dist/Noteelus-1.0.0-windows.exe`, if that is still true) and the shortest way for him to bring it: his Google Drive opened in a browser here, a USB key, a share? Or, if he agrees, put it somewhere on GitHub that this clone's credentials can read (the unauthenticated GitHub API answers 404 for this repository, so I take it to be private; there is no tag and no release). Whatever the way, I check the SHA-256 before running it.
2. **The owner asked whether I can create it here.** I cannot make that file: it is the Mac's build, and its hash says so. What I could do, only with his yes and yours: install a JDK 21 and NSIS here, run `.\gradlew.bat :composeApp:createDistributable` and `tools/installer/noteelus.nsi`, and try rounds 2 and 4 on that. It would be the case you already know since 11 November (built on Windows), it would say nothing about the app folder built on the Mac, and it would have no Drive secret (round 3 impossible, self-test line `Drive sign-in parts` at `NOT set up in this build`). Is that stopgap worth doing, yes or no?
