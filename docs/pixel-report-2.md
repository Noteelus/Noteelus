# A second pass of the app on the real Pixel 6a, 12 November 2026 evening

Build tested: `dist/Noteelus-1.0.0-android.apk` (release, R8, debug key), built 12 Nov 17:58, sha256 `ad8dcef0331c19f49e82f25ca464743d966cd662b20da39c909823ce8da7f4ad`, versionName 1.0 / versionCode 1. The copy on the phone is byte for byte that file (sha256 read from the installed `base.apk`), installed 18:04:33. It contains the line-handles merge (79a26a73, 17:33) and everything before it; the small findings that started building at 18:08 are not in it.

Phone: the owner's Pixel 6a (serial 27061JEGR05140), Android 17 (CP3A.261005.002.A1), 1080x2400 at 420 dpi, 60 Hz, gesture navigation, French system language, keyboard Microsoft SwiftKey. Driven with adb (`input tap / swipe / text / keyevent / motionevent`, `uiautomator dump`, `screencap`), read from screenshots, the accessibility tree and logcat. No code was changed and nothing was built. Session 18:35 to 19:10. Screenshots: `/private/tmp/pixel2` (volatile).

## To know first

- **Crashes: none.** No FATAL EXCEPTION, no ANR, crash buffer empty, and the same process (pid 10085) ran from my cold start to the end. Never signed in to Google: the Drive section said « Se connecter à Google Drive » all along and I did not touch it.
- **How the app is driven on a phone** (from the first pass, still true): the whole screen is Compose, so everything is read from `uiautomator dump` (the handles and the « + » have content descriptions: « Déplacer le bloc », « Déplacer la ligne », « Déplacer l'élément », « Insérer un bloc »). A long press is `input swipe x y x y 700`, and a long press then a move is a script of `input motionevent DOWN`, a sleep, `MOVE` steps and `UP`, with a screenshot taken while the finger is held. These are injected touches, not a finger.
- **FLAG_SECURE blanks every screenshot while a password exists** (and while the system's fingerprint sheet is up the whole display is black, status bar included). During the lock tests I read the screens from the accessibility tree instead.
- **Four things I did that you should know** (none changes the owner's notes in the end):
  1. After a Back that left the app (in the raw editor with the keyboard down, Back goes to the launcher), my next tap landed on the launcher and opened the Google search bar's Lens camera view. Nothing was captured or typed; I pressed Back and relaunched Noteelus (a Lens card stays in Recents). From then on every input was preceded by a check that the focused window is Noteelus or a sheet it opened.
  2. A tap meant for the video's play button in « Projet Atlas : suivi » hit the « Petit » chip, which sits over the video's controls once the block is selected, and rewrote the demo note: `{w=60% align=center}` became `{w=33% …}`. « Moyen » gives 66%, not 60%, so I retyped the number in the editor: the line reads `{w=60% align=center}` again, as it was. Nothing else of the demo notes was touched.
  3. To check my push I ran `ls /sdcard/Download` once, which printed the owner's file names; nothing was read or kept, and in the file picker I tapped only my own `p2_tarte.png`.
  4. A heads-up notification from another app came down over two of my screenshots (during a drag test). I did not read it further, did not touch it, and did not describe it.
- Test content: the notes « Note 4 » to « Note 7 » (empty notes; « Note 4 » got a three-line paragraph, a list with sub-items, a heading and a picture) and the lock password `noteelus-test-2`, which I typed under the rule for test values of the owner's own app. They are all removed or in the Corbeille, see « Left as found » at the end.

## The 13 points

1. **Rendered pane first: works.** « Budget du mois », « Projet Atlas : suivi », « Tarte aux pommes », « Notes techniques » and the scratch note all open from the drawer on the rendered pane; the switch button shows the raw markdown (an `EditText` with the source) and the next tap brings the pane back.
2. **Bottom bar: works, with one remark.** A tap on the long part (x 600 in light, x 450 in dark) opens the drawer. Pixels, dark Graphite: long part `#5c5e64` on the bar `#18191b` = 2.71:1 (first pass 1.24:1), 2.3:1 against the window `#26272b`; the menu sign `#d6d7da` on the long part = 4.5:1 (first pass 1.24:1). Light: `#f1f1f1` on `#313131` = 11.5:1, sign 11.5:1. It is clearly seen in the screenshot, but it is under 3:1 against the bar. The drawer closes by itself when a note is tapped (every time, on five notes) and when « Nouvelle » is tapped. Remark: the long part ends near x 750; a tap at x 800 is on the switch button, not the drawer.
3. **Another note opens at the top: works.** « Budget du mois » scrolled to its graphs, then « Projet Atlas : suivi »: top of the note. « Tarte aux pommes », « Notes techniques », « Syntaxe » likewise.
4. **Atlas and Budget: works.** « BUDGET : » shows « Budget validé par le client ? » with Oui | Non whole (Non is in grey, not clipped). The « Lots » table fades at its right edge (« Passés » is cut by the fade), scrolls sideways with one swipe, then fades on the left edge. Bar graphs: « Jours par lot » keeps all four labels (« API de réservation » on two lines), « Prévu et dépensé » keeps all five (turned 45°). The « Dépenses » table of the budget fits the screen, so it has no fade.
5. **Rogner: works.** On a picture added from the system picker to a scratch note, the crop frame is inset about 110 px from each screen edge (left handle at x 142, right at x 940 on 1080). `input swipe 0 1369 400 1369 150` (from the left edge, at the height of the side handles) is the system's Back: the crop bar disappears, the picture is unchanged, and the app stays in front; the same from the right edge (`1079 → 679`). Then a drag of the left-middle handle (142 → 330) and « Valider »: the picture is cropped (and enlarged in its block).
6. **The rendered pane: works.** (a) A tap in the gap between « %23 Essai » and the next paragraph opens an empty line there and the typed « GAP » goes on it (first pass: it landed in the previous paragraph). (b) « + » > « Texte » stays in the pane with the keyboard up (a small `EditText` at the block's place, not the raw editor). (c) « + » > « Titre » inserts a heading in the pane and stays there (see cosmetic finding 9). (d) The editor's numbers count the note's lines: « Projet Atlas : suivi » has 60 lines, the wrapped table row is one number (13), the wrapped fence line is one (38), a three-row wrapped image line is one (48).
7. **The handles: works, every one of them, with injected touches.** Details below the list.
8. **The explorer selection: works.** Long press on a note row (900 ms) opens a menu (Renommer, Copier, Couper, Coller, Sélectionner, Supprimer). « Sélectionner » starts the mode: a bar « 1 | Déplacer | Supprimer | Annuler » at the bottom of the drawer; two more taps make it « 3 ». « Déplacer » lists the folders (the current one greyed) and the three notes moved to « Maison > Lectures ». « Annuler » leaves the mode; Back leaves the mode and leaves the drawer open. « Supprimer » on two notes asks « Supprimer 2 notes ? / Elles iront dans la Corbeille. »; both are in the Corbeille.
9. **The message after an action: does not.** Réglages > « Notes de démonstration » > « Créer »: « Les notes de démonstration sont déjà là » appears at the TOP, over the Réglages title and the close button, as a tall salmon block (about 390 px) with the message in its upper part and the rest empty, and stays between 1.5 s and 4.5 s (gone in a screenshot taken at 4.5 s). It is not at the bottom and not above the bar. Deleting two notes from the drawer later showed no message at all, and I saw no other toast, so I cannot say whether a toast on the main screen, where the bar is, sits differently.
10. **The lock with the system: works.** After « Définir… » with `noteelus-test-2`, the section shows « Mot de passe / Changer… », « Verrouiller maintenant », « Verrouiller au lancement » (on), « Déverrouiller avec l'empreinte ou le code du téléphone » with « Demandé à l'écran de verrouillage. Le mot de passe de l'app marche toujours. », « Verrouiller après une absence » (Jamais, 1 min, 5 min, 15 min) and « Retirer le verrouillage… ». Turning the fingerprint switch on opens the system's sheet (window `BiometricPrompt`): I could not screenshot it (the whole display came out black), but its tree reads: « Noteelus », « Déverrouiller Noteelus », « Appuyez sur le lecteur d'empreinte digitale », « Annuler » and « Utiliser le code ». I entered nothing and tapped « Annuler »: the app returned, the switch stayed off and the row said « Non vérifié : l'option reste désactivée. ». The padlock in the drawer shows the lock screen (« Noteelus est verrouillé », « Mot de passe », « Déverrouiller », « Mot de passe oublié ? »); the password unlocks. With the lock set, the Recents card of the app is a blank black card. The password was then removed with « Retirer le verrouillage… » (screenshots work again).
11. **Sound and video: works.** « Tarte aux pommes » now shows its picture, and the chip « Le minuteur du four » plays (a `MediaPlayer` of the app in state `started`); « Projet Atlas : suivi » plays « La barre de chargement » (`started`, the frame shows the animated dots, 0:00 / 0:03, then `stopped` after 3.0 s). Leaving the note for another one from the drawer stops both, read in the audio service's event log: the sound's first play ended by itself (started 18:56:01.4, `stopped` 18:56:03.2, a 1.4 s clip); the second play was released at 18:56:14.1, 0.7 s after it started and before the clip's end, when I left « Tarte aux pommes »; the video's third play (3 s clip) was released 1.1 s after it started, when I left « Atlas ». The video clip has no audio track in the log (no format line), so the video's stop shows that playback stops, and the sound's release shows that the sound stops.
12. **Smoothness: works**, table below, no frame over 18 ms at p99.
13. **Cold start: works.** `am start -W` when the app was not running (pid absent): `LaunchState: COLD`, `TotalTime: 348 ms`, `WaitTime: 351 ms`. First pass: 859 ms. First screen: the rendered « Bienvenue » (last note reopened). I did not force-stop to repeat it.

### Point 7, one by one

- **A line of a three-line paragraph.** A long press (800 ms) on the second line then a move down: the line is lit (grey backing, text dimmed) while held and an orange drop line with a dot shows; on release the line moved. A line dragged inside a two-line paragraph (first below second) swapped them. The paragraph's lines each have a small grip at x about 22 and the paragraph a thin grip at x 0 to 11.
- **A list with sub-items.** A long press on « item deux » then a move to above « item un »: « item deux » and its sub-item « sous trois » are lit together while held and moved together. A long press on the sub-item « sous deux » moved it alone (above « sous un »).
- **The thin grip takes the whole block.** A long press at x 5 (inside the 11 px grip, in the system's gesture zone) then a move up: the whole list is lit and it moved above the paragraphs; the system's Back did not fire (the drag is vertical).
- **A long press without a move opens the menu on lift:** « Monter », « Descendre », « Modifier dans l'éditeur », on a paragraph line and on a list item. Back closes it and leaves the block selected, with the grips and the « + ».
- **A plain swipe still scrolls and a tap still puts the caret:** the 16 swipes of the scroll run start on text and scroll; a tap in a paragraph puts the caret at the touched letter (« Première lig|ne »).
- One thing to confirm (finding 3 below): a line dropped after the last line of its paragraph left the paragraph.

## Smoothness (`dumpsys gfxinfo`, reset before each run, 60 Hz, 16.7 ms budget)

| Run | Frames | Janky | p50 | p90 | p95 | p99 | First pass (frames, janky, p50 / p90 / p95 / p99) |
|---|---|---|---|---|---|---|---|
| « Syntaxe en un coup d'œil », 8 flings down then 8 up | 580 | 4 (0.69 %) | 6 ms | 10 ms | 11 ms | 18 ms | 894, 5 (0.56 %), 6 / 11 / 12 / 15 |
| 60 characters typed in a paragraph of the rendered pane (scratch note) | 17 | 0 (0 %) | 5 ms | 7 ms | 10 ms | 10 ms | 37, 0, 6 / 9 / 10 / 11 (raw editor) |
| Drawer opened and closed 5 times | 345 | 0 (0 %) | 9 ms | 13 ms | 14 ms | 15 ms | 345, 3 (0.87 %), 9 / 13 / 14 / 17 |
| One line dragged by long press (800 ms, move, 2.5 s held, release) | 197 | 1 (0.51 %) | 5 ms | 6 ms | 7 ms | 12 ms | none (the first pass could not drag) |

Scroll run: GPU p50 1 ms, p90 2 ms, p99 7 ms, 4 slow UI thread, 0 missed Vsync. The typing run is few frames because `input text` sends the 60 characters in one burst and the app draws only on change. The drawer run has no janky frame this time. The scroll run has fewer frames than the first pass because the flings differ (1400 px at 150 ms, 8 down and 8 up, back at the top), and p99 is 18 ms against 15 ms: 4 frames over the budget out of 580.

## Findings, by weight

### Blocking

None found in this pass.

### Annoying

1. **The toast sits at the top, over the title and the close button, and is a tall block.** Réglages > « Notes de démonstration » > « Créer »: the message « Les notes de démonstration sont déjà là » is drawn at y 170 to 560 (on 2400), over « Réglages » and the X, in a salmon rectangle much taller than its text. It stays between 1.5 and 4.5 s. Expected: at the bottom, above the bar (point 9).
2. **Autocorrect and auto-capitalisation still act in the editor and the pane** (first pass finding 7, still there). In the raw editor `Premiere ligne de test` became « Première », `Deuxieme` « Deuxième », `Troisieme` « Troisième », and in the pane `texte ajoute` became « Texte ajoute ». The raw editor's first letter after Enter is capitalised.
3. **Dropping a line after the last line of its paragraph takes it out of the paragraph.** In a three-line paragraph, long press the second line, move it just below the third and release: the orange drop line looks the same as between two lines, and the result is a separate paragraph below, the first one keeping two lines. Moving a line between the others works (swap). Perhaps by design; then the indicator should show that it will be a new block.
4. **Seen once: switching from the editor to the pane focused the blank line at the top and raised the keyboard.** In the raw editor of the scratch note (caret on line 15, keyboard down), right after returning to the app from the launcher with `am start`, a tap on the switch showed the pane with an empty line between the first two blocks, the caret in it and the keyboard up (in capitals). I tried again later with a plain editor, switch, switch sequence in the same note: no keyboard came up, so this may come from the keyboard's focus being restored after the relaunch. Not reproduced since.
5. **The size chips Petit | Moyen | Grand cover the video's controls**, and the chips do not include the demo's value. Select the video of « Projet Atlas : suivi »: the chips sit exactly on the play bar, so a second tap meant for « Lire » hits « Petit » (33 %) and rewrites the note's `{w=60%}`. « Moyen » writes 66 %, « Grand » 100 %, so a note's `w=60%` cannot be got back with the chips. (Also first pass finding 12, now over the controls.)
6. **Back in the raw editor with the keyboard down leaves the app** to the launcher (first pass finding 11's neighbour: Back at the root). Reaching the raw editor by the switch button and pressing Back once is enough. This is Android's root behaviour, but a stray Back loses the place and it is what led my tap onto the launcher.

### Cosmetic

7. **The selection mode draws the first row and the added rows differently**: the row that started it is solid blue, the rows tapped after it are a grey backing with a coral icon (the owner's open question: grey, built, or pale blue).
8. **A long press to the right of a short note name does nothing**: the rows are only as wide as their names (« Note 5 » ends at x 381). Three tries at x 400 and 450 (700, 1200 and 1500 ms held) opened no menu, while x 330 on the name opened it at once.
9. **« + » > « Titre » writes the literal word « Titre » as the heading's text** (a heading with real content, not an empty one). And « + » inserts after the selected block, not after the caret's line: with the caret on a later line it landed between the two.
10. **The second « GAP » (not reproduced).** After typing « GAP » on the line opened between two paragraphs, then dragging lines and blocks, a long press on a list item, Back, and a tap in another paragraph, the pane drew two « GAP » lines while the note's source (read in the editor) had one; reopening the note showed one. I could not make it happen again.
11. **The dark long part of the bottom bar is visible but weak against the window**: 2.71:1 against the bar behind it and 2.3:1 against the window colour, under the 3:1 usually asked of a control's outline.
12. **SwiftKey offers its « Mots de passe » suggestion chip above the keyboard in the lock password fields** (the fields are known to the keyboard as password fields). Harmless, but it invites a fill from the keyboard's password manager.

## What could not be tried, and why

- **The system's fingerprint sheet as a picture, and a real fingerprint or code:** the display goes black while it is up (FLAG_SECURE), and I entered nothing. I read the sheet's texts from the accessibility tree and cancelled. The success path (fingerprint accepted, switch turned on, unlock with the finger) was not tried: it needs the owner's finger.
- **The lock screen as a picture:** blank under FLAG_SECURE; read from the tree.
- **Real fingers:** every gesture here is injected. The handle drags, the long presses and the edge Back swipe worked, but a thumb's hold, slop and speed are not the same. Two-finger gestures (pinch) cannot be sent with `input`.
- **A toast on the main screen:** I only saw the Réglages one.
- **A second cold start:** `am force-stop` was not allowed; one cold start was timed (the app was not running when I came).
- **Landscape, large font, TalkBack, other gesture bars:** phone settings, off limits.
- **Google sign-in, Drive sync of attachments:** not signed in, not touched.
- **The sound's stop on leaving a note:** the 1.4 s clip is shorter than the time my steps need.
- **PDF and picture export on this build:** not part of this pass.

## Left as found

Checked on the phone before locking it (19:08):

- **The notes:** the explorer shows the 14 demo notes and nothing else (Maison > Cuisine, Lectures, Comptes, Idées en vrac; Voyages > Lisbonne; Travail > Projet Atlas; Démarrer ici); « Bienvenue » is open again, as at the start. The Corbeille holds my four test notes, « Note 4 » (from Travail / Projet Atlas), « Note 5 », « Note 6 » and « Note 7 » (the last three from Maison / Lectures), and nothing of the owner's. The demo note « Projet Atlas : suivi » reads `{w=60% align=center}` on the video line again.
- **The lock:** « Aucun pour l'instant : le cadenas en demande un »; the fingerprint switch is gone with the password. `noteelus-test-2` is not set anywhere any more.
- **The theme:** Clair, with Graphite and the Corail accent, language Système, « Rouvrir la dernière note au lancement » on, line numbers on: the same as found.
- **My files:** `/sdcard/Download/p2_tarte.png` is deleted (`ls` on its exact path fails). The picture I attached went away with its note. Nothing else was pushed or exported.
- **The process:** pid 10085 from the cold start to the end, no crash.
- **The phone:** keep-awake loop killed, Home pressed, then locked with `keyevent 223` (the result is in the hand-back message).
