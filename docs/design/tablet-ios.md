# Tablet mode (Android + iPadOS) and a free iPad build

**Status: the owner chose look B (Feuille, as drawn) on 24 Dec 2026 and gave his go. Built lot by lot (section 4); what is done is in `docs/BACKLOG.md`.**
Owner's words: *« Une vraie version iOS / iPadOS installable gratuitement (0 €) sur mon iPad »* and *« un mode Tablette dédié et unifié (Android & iPadOS) qui tire parti des grands écrans tactiles au lieu d'étirer l'interface téléphone, tout en basculant proprement vers le mode téléphone en Split View / Stage Manager / fenêtre étroite »*.

Pictures: `tablet-mode/tablette-light.jpg`, `tablet-mode/tablette-dark.jpg` (drawn from `tablet-mode/mockup.html`, the app's own colours, fonts and demo note; they are mockups, not captures of code).

---

## 1. Where things stand (audit of 24 Dec, read-only, 13 agents; the four risky areas checked a second time)

Run on this Mac the same day:

- `./gradlew :composeApp:compileKotlinIosSimulatorArm64`: **passes**.
- `xcodebuild` for the iPad simulator: **fails on one line**. `iosApp/iosApp/iOSApp.swift` calls `MainViewControllerKt` without `import ComposeApp`. The app has never run on iOS.

Read in the code:

- **Layout is chosen by platform, not by width.** `TwoPaneLayout` is an `expect`; Android and iOS always call `MobileTwoPaneLayout`, the desktop has its own split, only the web switches live (720 dp). `platformIsDesktop()` is a cached function, read at 97 places: 29 choose a layout, 30 an input kind (hover, keys), 33 an OS ability, 5 other.
- **Two view-state systems.** Phone: `paneIndex` in `SharedComponentViewModel`, frozen at construction with `hasDesktopSplit`. Desktop: `LayoutMode` + folds + split in `NoteeManager`, kept in the database's `desktopLayout`.
- **A swap of layout loses state today**: editor and pane scroll, focus and the soft keyboard, the drawer, the explorer's search. No `movableContentOf` anywhere.
- **iOS reads the screen, not the window** (`UIScreen.mainScreen` in `MainViewController.kt`), so Split View and Stage Manager would report the full screen. SwiftUI ignores only the keyboard safe area; `onFocusBehavior` is left at its default; `adaptToSoftKeyboard` is `false` on iOS for no recorded reason.
- **Hardware keys** are common code and already reach Android and iOS, but several places test `PlatformOs.MAC` only, so Cmd does nothing on an iPad there (whiteboard, quick palette, Settings search, labels say Ctrl). The editor does not take focus back on a note change when a hardware keyboard is used.
- **The Xcode project needs no paid entitlement**: no `.entitlements`, no capability, automatic signing, iPad family and the four iPad orientations already set, no `UIRequiresFullScreen`. `TEAM_ID` sits in a tracked file and is appended to the bundle id.
- **Drive on iOS is `UnavailableDriveAuth`.** The PKCE and token code is in `desktopMain` with `java.*` calls. An iOS OAuth client already exists (`google-oauth-ids.md`); that note records the consent screen as in production with `drive.file` only (4 Nov), which is the state where refresh tokens do not expire after 7 days. To confirm in the console before the first sign-in. iOS has the Darwin engine, a Keychain store and `secureRandomBytes`/`sha256` in common code.
- **Not on iOS today**: encrypted containers (`platformCipherSuite()` is `null`, CommonCrypto has no public AES-GCM), Calendar and Tasks, LAN, Face ID unlock, background sync, in-note video, GIF animation, photo EXIF, files dropped from other apps, the demo notes of the first launch.
- **Whiteboard input** reads no `PointerType` and no pressure; a second finger does not pan while drawing. Stroke points store x and y only.

Found on the web the same day (to check again on the day of the install):

- Free Personal Team: profiles last 7 days, 3 apps per device, 10 App IDs per week.
- **SideStore's VPN helper (LocalDevVPN) was reported removed from the App Store around 10 Dec 2026**; people who never installed it need a workaround (WireGuard). AltStore Classic still refreshes through AltServer on the Mac. So the `.ipa` route is the fragile one.
- Compose Multiplatform 1.13.0 fixes two iOS keyboard inset bugs on rotation; the repo is on 1.12.2.

## 2. Architecture

### 2.1 One window class, from the real window

- `core/designsystem`: `enum class WindowClass { Compact, Tablet, Desktop }`, `LocalWindowClass`, and a pure `windowClassOf(widthDp, heightDp, platform, preference)`:
  - desktop JVM: always `Desktop`; web: as today, the class of its platform category (`Desktop` or `Compact`, fixed at page load); its own `TwoPaneLayout` keeps the live switch at 720 dp, so the web layout is not chosen from the window class;
  - Android and iOS: `Tablet` when width >= 600 dp **and** height >= 540 dp, else `Compact` (a phone in landscape stays a phone, also at Android's smallest display size, about 1080x485 dp);
  - the owner's preference `Auto / Tablet / Phone` (in `DeviceSettings`) can force `Compact`, or `Tablet` when the window is at least 600 dp wide.
- Measured once at the root from `LocalWindowInfo.current.containerSize` (already used by `keyboardLeavesNoRoom`). The iOS `AppConfiguration` takes the same source, which also fixes the dialogs in Split View.
- `Platform`, `PlatformCategory` and `platformIsDesktop()` do not change (`Platform` is serialised). The 29 layout sites read the window class, the 30 input sites keep reading touch, the 33 OS sites stay. On the desktop the class is always `Desktop` and on a phone always `Compact`, so both get exactly today's values.
- The class reaches `SharedComponentViewModel` as a flow in place of the frozen `hasDesktopSplit`.

### 2.2 One shared layout, one composition

- As built (lot 3): `TwoPaneLayout` stays an `expect` with its four actuals. The Android and iOS actuals are thin and call one shared `TouchTwoPaneLayout`, which hands `MobileTwoPaneLayout` what the window class says; `MobileTwoPaneLayout` shows `TabletTwoPanes` (`TabletPanes.kt`) while the class is `Tablet`, and the phone's one pane otherwise. The desktop and web actuals are untouched (the web's narrow path passes no tablet).
- `TabletTwoPanes` is library-free (one custom `Layout`, no `java.awt`, no splitpane dependency), with a 32 dp wide touch strip on the handle's bar and a knob as tall as a finger.
- The editor and the rendered pane are wrapped once in `movableContentOf` in `MobileTwoPaneLayout`, so a change of class moves them instead of rebuilding them: text, scroll and folds stay. A field that moves gives up the focus: if the editor had it, `NoteeMainScreen` asks for it again with the retry loop that already exists. A paragraph being typed in the rendered note does not take it back (the user taps again).
- Side by side, the panes know it (`LocalPaneInUseOfTwo`): a note just emptied in the editor does not send the caret to the rendered note, and the search opened from the note's island shows once, in the island.
- Tablet view state (Editor / Both / Rendered, split ratio, explorer docked, forced mode) lives in `DeviceSettings`, apart from the desktop's `desktopLayout`. No Room change.
- Crossing the breakpoint: going to `Compact` shows the pane the owner was in (the last one touched); going to `Tablet` restores the tablet's last view, widened to « Both » if that view would hide the pane he was in. The app opening on a tablet shows the view as it was left, the editor alone included.

### 2.3 Keyboard

- iOS: `OnFocusBehavior.DoNothing`, `.ignoresSafeArea()` on the SwiftUI side, Compose insets only, the IME inset passed to the bar backdrop, `adaptToSoftKeyboard = true`.
- Hardware keyboard, as built (lot 4): one `PlatformOs.isApple` rule (Mac or iOS) for Cmd in the shortcuts, the menus' labels, the table and explorer selections, the whiteboard and the Settings search. Typing with a hardware keyboard needed no change: the editor drops its focus only when the soft keyboard goes from open to closed. Left as they are: the quick palette (Cmd+P) and the Shortcuts section of Settings stay desktop only, and the editor does not take the focus by itself on a note change.

### 2.4 Other screens in Tablet

- **Agenda**, as built (lot 5): a Tablet window uses the desktop's split with the side note (`AgendaNoteSplitPane`) and its divider, dragged by finger. Under 720 dp of Agenda width the Agenda stands alone, with no caret to unfold the note, and the choice made (open or closed) comes back when there is room again. The Agenda's own column keeps the touch layout.
- **Settings**, as built (lot 5): full screen; from 840 dp in a Tablet window the four groups stand in two columns (General and Security on the left, Interface and Data on the right) in one scroll, with the title and the search across both; today's single column below. This is simpler than the list and detail first written here: the sections, their search and their jumps are untouched, so the risk is low. A list on the left with the chosen section on the right stays possible later.
- **Notes Map**: already follows the width; checked only.
- **Whiteboard**, as built (lot 5, on phones too): a second finger cancels what the first was doing (nothing stored, no undo step) and both pan and zoom; once a stylus is seen, the stylus holds the tool and a finger only moves the board; the stylus's eraser end erases whatever the tool; a touch the system cancels (a palm as the pen comes near) leaves nothing; a finger places a text, a sticky note, a card or an image when it lifts. The decisions are pure functions in `WhiteboardPointerInput.kt`. **No pressure in this work**: it changes the board's file format, so it is a separate decision.

## 3. Two looks (pictures in `tablet-mode/`)

- **A · Atelier.** The desktop's rail with 48 dp targets, an explorer that docks in landscape and slides over the note in portrait, a selector « Éditeur / Les deux / Rendu », the coral handle between the panes.
- **B · Feuille.** The phone grown up: the rendered note first, the floating island, the editor on the right behind a coral handle with a knob, no rail; every other action is in the drawer.
- Below 600 dp wide (Split View, Stage Manager, a narrow Android window) both become today's phone layout.

**Chosen by the owner on 24 Dec: B · Feuille, as drawn.** (A, with B's gesture on the handle, was the one recommended.) So there is no rail and no docked explorer in Tablet: the drawer keeps every other action, as on the phone. (Changed since: the list docks beside a pane, 3.1, and the rail is back at the window's edge, « Built after his remark on the bottom bar » below.)

The owner, the same day, while lot 1 was being built: *« Autorise le full screen d'un mode ou l'autre même en paysage »*. So in landscape as in portrait either pane can take the whole window (the rendered note alone, the editor alone); the knob on the edge brings the other one back.

### 3.1 Second proposal, after look B was seen running (24 Dec)

The owner, looking at look B on the iPad simulator, in his words:

- on the explorer drawer, which covers the window but 56 dp: *« ça s'ouvre peut être un poil trop? »*;
- *« en tablette il pourrait exister en plus de la note je pense (quand celle ci n'est pas mise en full screeen) »*;
- on the handle and its round knob: *« c assez différent de la version desktop, un juste millieu a trouver? »*;
- *« par contre l'editor doit être à gauche et le rendu à droite quand les 2 sont visible (comme de partout) »*;
- on look A's left panel and tabs: *« cette partie est pas mal dans un sens leftPanel et system de tab comme sur desktop »*;
- on the rendered pane's header, its title and three dots: *« garde aussi cette entête pour la partie rendu »*;
- then, on the sheet below: *« pour le panel de gauche fait en sorte que ce soit comme sur tel (un seul tenant) quand il apparait mais par contre pas par dessus car en paysage la largeur permet l'affichage des 2 sans soucis »*;
- and: *« quand il y a les 2 a la fois affiché il passe par dessus par contre (editor et rendu) »*.

The sheet drawn for him is `tablet-mode/tablette-v2-light.jpg` and `tablet-mode/tablette-v2-dark.jpg` (`mockup.html?v=sheet2`; mockups, not captures of code): the desktop's arrangement sized for a finger. Its left panel is look A's rail and explorer card, which his last two remarks replace with the phone's own panel.

**Built on 24 Dec, seen on the iPad simulator (landscape, dark):**

- **The editor on the left, the note on the right** (`TabletPanes.kt`). What is kept on the device is unchanged: the split is still the note's share of the width. The half knob that brings the editor back now waits on the left edge at mid-height, clear of the note's island.
- **A tablet has the phone's panel without the drawer** (`MobileTwoPaneLayout.kt`: `PanelBeside`, `PanelOver`). The panel is the phone's, in one piece, 320 dp wide, as a card like the panes. (Changed since: the rail stands apart at the window's edge and only the list comes and goes, see below.)
  - While **one pane has the window** (the editor alone, the note alone, the Agenda and the other single screens) and the window is 720 dp wide or more, the panel stands **beside** it and the pane makes room. It stays when a note is chosen in it, closes with its own ✕ or the menu button, and `TabletSettings` keeps whether it was open.
  - While **the editor and the note both show**, the panel comes **over** them with a scrim, as the drawer did but no wider than itself. A note chosen in it, the scrim, its ✕ or Back send it away. Over the panes it is the drawer's shape and no longer a card (« quand le left panel est flottant il y a un petit gap autour du panel, il est mal intégré »): against the window's left edge, from the screen's top edge to its bottom edge over the system's bars (`reachingTheTopEdge` and `reachingTheBottomEdge` in `NavigationBarBackdrop.kt`), its right corners rounded, a shadow and no border, the rail's column carried on behind the bars, and the scrim over the whole screen, the status bar included. What it shows starts under the status bar and ends above the bottom strip. Beside a pane it stays a card with the panes' margins.
  - A phone's window keeps the drawer.

**Built after his choice of handle** (« Barre du desktop : barre corail à trois crans comme sur desktop, élargie pour le doigt »):

- **The handle is the desktop's bar.** Coral, half the height, three grips, 8 dp wide and 12 dp while a finger holds it; a strip 32 dp wide along the whole height answers to the finger. The round knob and its two arrows are gone. The notches stay.
- **A pane alone keeps a tab.** The bar sent to an edge turns into a small coral tab with a caret, in the gap the folded pane left: on the left edge when the note has the window, on the right edge when the editor has it. A tap brings both panes back; it can be dragged too. It is 16 dp by 72 dp and stands outside the pane's card, so it covers nothing of the note: what he asked for on 1.0.282's half knob (« ce serait mieux un truc comme ça que la demi sphère orange sur tablette, elle prend trop de place », with a picture of a slim coral pill and its caret, and « ne le met pas par dessus la vue rendue pour ne rien cacher »).
- **The note has the desktop's band** (« garde aussi cette entête pour la partie rendu »): the title, the note switcher (always shown, no pointer hovers on a tablet), and at its end the layout's three dots, their signs always shown. Green gives the window to the note, coral to the editor, amber puts the note edge to edge: no margin, no corner, no tab, the panel only over it. Edge to edge the band has one grey dot, which goes back to what showed before. As on the desktop, the note alone has no green dot. The full screen is not a view the device keeps: what it remembers for each orientation stays as it was, a turn of the tablet keeps the note edge to edge, and the app opens again on the view that showed before it.
- **The editor's tabs stand in the same band** (« cette partie est pas trop soignée je trouve », on the phone's strip left over the editor: its tab cut by the card's round corner, big uneven buttons). Same height, colour and line as the note's band; the tabs drawn as the desktop draws them, clear of the corner; the four buttons (new note, previous, next, search) in equal 36 dp squares with 20 dp signs, in the muted colour of the note's title.
- How it is wired: `CompositionScreen` shows its band on a touch device when `LocalPaneTouchBand` is provided, and `NoteeTabContent` draws its band when `LocalTabsInBand` is true; `TabletPanes` provides both, around the rendered pane and around the editor. Phones provide nothing and keep their strip and no band. The height and the colour are one value each, `TouchBandHeight` and `NoteeColors.paneBand`.

**Built after his remark on the bottom bar** (« en mode tablette supprime la barre et switch orange en bas et met plutot le rail vertical classique », with a picture of the phone's bar under the editor alone and one of the panel's rail):

- **The rail holds the window's left edge** (`MobileTwoPaneLayout.kt`: `TabletRail`). It is the panel's own rail (`MobileDrawerRail`), on the window's colour, beside the panes and beside the Agenda and the other single screens. It leaves only while the note is edge to edge. Its first button opens the list (☰) and closes it (✕). A tool of the rail that acts on the list (new folder, new container, select, the tree's menu) shows the list first.
- **A tablet has no bottom bar and no switch.** The editor alone no longer has the phone's bar: the rail opens the list, and the handle's tab brings the note back. A phone's window keeps its bar.
- **The list comes and goes beside the rail.** Beside one pane it is a card like the panes, 264 dp wide, and the pane makes room (`PanelBeside`). Over the two panes it is the phone's open drawer, in one piece with the rail (`PanelOver`): against the rail, their line between them, from the screen's top edge to its bottom edge over the system's bars, its right corners rounded, a shadow and no border, a scrim on what it leaves in sight. The rail stays in reach beside it. Edge to edge, where the window shows no rail, the list brings the rail with it, as before.
- The rail takes 49 dp of the window's width, up to the edge of its widest capsule; a card beside it brings its own 8 dp margin. The list is the only content that goes from one holder to the other, and both holders are in the same composition.

**Drawn, not built, waiting for his word:**

- **The note's tabs over the editor**, as on the desktop (`NoteeTabContent` is already in `EditorScreen`).

## 4. Lots

| # | Lot | Proof | Model |
|---|---|---|---|
| 1 | iOS builds and runs: Swift import, search path, shared scheme, `Local.xcconfig` (ignored) for `TEAM_ID`, Info.plist (arm64, photo usage text), window size, safe areas, Koin guard, demo notes | the app opens on the iPad and iPhone simulators | Sonnet for the edits, Opus for what the first run shows |
| 2 | Window class: enum, local, resolver, preference and its Settings row (7 locales), the flow into the view model | unit tests of the breakpoints, `StringResourcesTest` | Sonnet |
| 3 | Tablet shell, look B: shared layout, the rendered note first, the editor on the right behind the coral handle with its knob (dragged to an edge, it folds that pane), the floating island, the drawer for the rest, state kept across a change of class, the layout sites that look B touches, `SharedComponentViewModel` collecting the window class flow (left from lot 2; its first value is `Compact`, so collect it, do not read it once); no mobile release before this lot, the Settings row of lot 2 does nothing yet | whole-app tests at 1194x834, 834x1194, 375x834 with a live resize (text, scroll, focus kept) | Fable for the look, Opus for state and focus, Sonnet for the sites |
| 4 | Keyboard: IME and safe areas on iOS and Android tablets, Cmd shortcuts, focus rules | simulator and emulator runs, key tests | Opus |
| 5 | Agenda, Settings in two columns, Notes Map check, whiteboard stylus | targeted tests, captures | Sonnet, Opus for the whiteboard input |
| 6 | Drive on iPad: PKCE and token core in common code (new, the desktop's own code is left alone), `IosDriveAuth` with `ASWebAuthenticationSession`, Keychain, the Drive warning and padlock in the iOS header | tests with a mock engine and a fake browser, a real sign-in on the simulator | Opus |
| 7 | `tools/ios/build-ipa.sh` (`sim`, `device`, `ipa`), the install guide, `.gitignore`, version bump | a `.ipa` in `dist/`, the script run on the simulator | Sonnet |
| 8 | Checks: Light and Dark captures in landscape, portrait and narrow Split View; phone, desktop and web unchanged; review | pictures looked at, targeted suites | Opus |

## 5. What the owner copies, and where

- **Nothing in `local.properties` for iOS.** An iOS OAuth client has no secret; its id is public and goes in the code, like the desktop's.
- **`iosApp/Configuration/Local.xcconfig`** (ignored by git): one line, `TEAM_ID=<his Personal Team id>`. The bundle id stays `com.melanoxy.noteelus.Noteelus`, the one the Google iOS client is registered for. If Apple refuses that id for his team, a suffix is added there and the Google client is edited to match.
- Not known before a real try: whether Google's sign-in and the Keychain survive SideStore's re-signing, which changes the bundle id. The Xcode install does not change it.
- In Xcode once: sign in with his Apple ID so the Personal Team exists.

## 6. Left out, each one a decision of its own

- Encrypted containers on the iPad (needs a CryptoKit bridge written in Swift).
- Calendar and Tasks on the iPad; Face ID; background sync; LAN.
- Whiteboard pressure (file format).
- Compose Multiplatform 1.13: only if the simulator shows the keyboard inset bugs it fixes.
