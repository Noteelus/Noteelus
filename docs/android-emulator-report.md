# Android emulator pass, 11 Nov 2026

Release build (R8 on, debug key) of main at eca0f09e, installed on `Small_Phone_API_35` (720x1280, 320 dpi, Android 15), driven with adb and read from screenshots. logcat: no crash of com.melanoxy.noteelus in the whole walk (the only fatal signal was the emulator's own Bluetooth stack).

## Walked

First launch (empty editor, tab "Note 1"); a note with a title, a list, a table and a field; the editor and the rendered pane; a table row's menu and its colour (green applied, writes `{bg=green}`); a link made from a selection (toolbar Lien, address field, `[deux](https://example.com)` written, shown underlined in the pane); a picture added from Downloads (catTest.jpg) with its menu (Aligner, Pivoter, Réinitialiser, Modifier la légende, Supprimer, Monter, Descendre) and Petit/Moyen/Grand; a container (coloured, blue), a folder, cut and paste of a note into the folder; explorer search; Réglages top to bottom in English and French, light and dark; Verrouillage (set, lock now, wrong password, unlock, remove); the Drive row; export as PDF and as picture (both files read back: light page, table, field and picture drawn correctly, 22 KB and 800x570); landscape and back; Back from the editor, Settings and the drawer; Home and return; the keyboard over the editor's last lines (the caret follows, after the scroll animation).

## Fixed

- **Lock screen, status bar.** The lock screen painted its colour inside the system-bar padding, so the status bar kept the window's light background and its clock and icons vanished over the dark screen. The colour is now drawn before the padding (App.kt). Checked again on the emulator after the fix. No automated test: it needs real window insets, which the desktop test scene does not have.

## Findings, by weight

1. **Changing the language closes Réglages.** `AppLanguageEnvironment` wraps the whole app in `key(tag)`, so the nav controller and the screens are built again: the owner lands on the editor, on a new empty "Note 1" (his open note is untouched and still in the tree). On the phone this is the first thing someone does in Réglages. Fix is a design choice (keep the nav controller above the key, or recreate the activity), left to the owner.
2. **Landscape with the keyboard: no editor.** The tab bar, the keyboard and the bottom bar fill the 360 px height; the editor and the formatting toolbar have zero height, so nothing typed can be seen. Needs a rule (hide the toolbar and the bottom bar while the keyboard is up in landscape).
3. **Explorer search with the keyboard up.** The drawer's header (actions card, search, tree toolbar) takes about 600 px; above the keyboard the results show as a one-row sliver. Collapsing the actions card while the search is focused would fix it.
4. **Picture, small size.** The "..." button and the resize dot sit on top of a Petit picture and cover most of it; the Petit/Moyen/Grand chips float over the next block (the heading is half hidden while the picture is selected).
5. **Small touch targets.** Table row grip 12x40 px (6x20 dp), column grip 40x8 px (4 dp tall); row colour swatches and the container's colour dots are 50 px (25 dp) wide. Heights are fine, widths are under 48 dp.
6. **Menus start under the status bar** by a few pixels (the row menu's top edge sits at y=48, the bar ends at 55).
7. **Réglages on a phone shows desktop things:** Shortcuts (Ctrl+B...) and "Synchronised scrolling" (there is no split on the phone). "Opening a note" Minimal/Avancé is hidden on the phone by design.
8. **Drive row.** It offers "Sign in to Google Drive" as asked (not tapped), but the button takes half the row and wraps the description into three lines.
9. **French texts.** "Joindre des fichier(s)" (should be "fichiers"), "Ajouter nouveaux fichiers" (needs "de"), "Formats supportés: ..." (no space before the colon). Everything else read in French was translated.
10. **Keyboard autocorrect is on in the editor** (EditorInfo `Normal[AutoCorrect]`): "Visite" became "Visited". Gboard autocorrect is wrong for a markup editor; the field should ask for no correction.
11. **The unlock button sits at the keyboard's edge** once the wrong-password line shows (Done on the keyboard works).

## Passed without remark

Dark theme in every screen seen; both locks dialogs scroll above the keyboard; back gestures; leaving and returning (note and scroll kept); PDF and picture export through the system save dialog; no clipped label in English or French at 720 px.

## The emulator cannot tell

A real Google sign-in and Drive sync (not tried, by rule); real gallery and camera pickers (only the system Files picker with two JPEGs); fingerprint or device credentials; behaviour with a hardware keyboard; a phone's real performance and thermal behaviour; gesture-navigation quirks of other makers; large fonts and display size (only the default scale was used); TalkBack.
