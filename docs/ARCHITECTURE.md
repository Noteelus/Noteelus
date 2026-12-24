# Architecture: the Gradle modules of Noteelus

Noteelus was one Gradle module, `composeApp`, of 320 000 lines. Since December 2026 it is 34
modules that compile separately: 32 libraries, the app (`composeApp`) and its Android shell
(`androidApp`). Nothing the app shows or does changed with the split: the same
code, in other folders and packages.

Why: a change now recompiles its own module and the ones above it, not the whole app. Measures are
in [docs/perf/build-times.md](perf/build-times.md).

## The one rule

**A module only depends on modules below it.**

```
composeApp            the app itself: start, Koin, main screen, windows, self-test
   feature            screens and their view models
      data            the notes, their sync, their search: no screen
         core         what the rest is built on: no note, no screen of the app
```

`androidApp` is the Android application (manifest, activity) on top of `composeApp`.
`testing` holds what the tests of several modules share; only tests depend on it.

Gradle enforces the rule: a module that names a class of a module it does not depend on does not
compile, and a dependency upwards is a cycle Gradle refuses.

Within a layer, a module may depend on another of the same layer when the map below says so
(`:data:drive` on `:data:notes`, `:feature:editor` on `:feature:pane`), never in a circle.

## The map

Lines are of main code, tests left out.

### core

| Module | What it holds | Lines |
|---|---|---|
| `:core:common` | The platform the app runs on, the app's version, `getString`, small pure helpers | 1 100 |
| `:core:resources` | `composeResources`: the words in seven languages, fonts, pictures, demo notes. `Res` is public | |
| `:core:database` | Room: entities, DAOs, migrations, `schemas/`. The only module where KSP runs | 6 400 |
| `:core:crypto` | The cipher of encrypted containers, the hash of the app lock. Bytes in, bytes out | 3 100 |
| `:core:filekit` | File pickers and save dialogs of each platform, files dropped on a window, EXIF | 6 000 |
| `:core:designsystem` | Theme, the three icon packs, the widgets no feature owns (menu, dialog box, tree, scroll bars, text fields, settings rows) | 19 400 |
| `:core:notee` | The Notee language: parser, block model, writers of each block, the whiteboard's model, code colouring | 25 000 |
| `:core:platform` | What the app asks of the machine: data folder, key store, clipboard, zip, PDF, sound and video, links, crash traces. Builds the two native libraries of the Mac | 17 700 |
| `:core:drive` | Google Drive as a remote folder: REST client, account contract, ranged reads | 2 000 |

### data

| Module | What it holds | Lines |
|---|---|---|
| `:data:notes` | The vault of sealed containers, the repositories, the editing session of an open note, the app lock, a note's files, backups | 15 500 |
| `:data:drive` | The sync with Google Drive: sign-in, the engine, shared links, several accounts, Android's background sync | 17 300 |
| `:data:lan` | The sync between two devices on one network, the merge of text typed on both sides | 7 000 |
| `:data:importing` | A document made elsewhere (PDF, Word, OpenDocument, RTF, HTML, zip) turned into a note | 15 800 |
| `:data:search` | Deep search, semantic search and its index | 10 200 |
| `:data:agenda` | Tasks and events, recurrence, reminders, Google Calendar and Tasks | 8 400 |
| `:data:keychain` | The passwords in an encrypted container, Android's autofill, the desktop's quick fill | 3 400 |
| `:data:mcp` | The MCP server and its tools over the notes, the agenda and the search | 5 300 |
| `:data:update` | The app's updates (manifest, checks, delta patchers), the phone installer by QR code | 3 700 |

### feature

| Module | What it holds | Lines |
|---|---|---|
| `:feature:shell` | The frame around the notes: action bar, tabs, the explorer's tree, spaces, lock screen, the dialogs of containers, Drive and updates | 15 800 |
| `:feature:whiteboard` | The whiteboard's canvas, editor and palette | 6 000 |
| `:feature:pane` | A note drawn, block by block, and typing in what is shown | 41 500 |
| `:feature:editor` | The view models of the pane and of the source editor, the toolbar, the two panes, media editor, files gallery, export | 28 500 |
| `:feature:explorer` | The view model every screen shares, documents that come in from outside | 5 400 |
| `:feature:capture` | Desktop capture: screenshots and their annotation editor, web clips, clipboard history, tray, shortcuts | 21 400 |
| `:feature:keychain` | The keychain's screens | 3 600 |
| `:feature:agenda` | The agenda's screens | 16 700 |
| `:feature:notesmap` | The map of the notes | 4 300 |
| `:feature:settings` | The settings | 9 100 |
| `:feature:tiny` | Tiny Noteelus: a file opened from outside in a small window | 2 900 |

Among features: `whiteboard` is on `shell`; `pane` on `shell` and `whiteboard`; `editor` on
`pane`; `explorer` on `editor` and `keychain`; `capture` on `editor`; `settings` on `capture`,
`keychain` and `explorer`; `tiny` on `explorer`. `agenda`, `keychain` and `notesmap` only need
`shell` or nothing.

### The app and the tests

| Module | What it holds |
|---|---|
| `:composeApp` | `App.kt`, the entry point of each platform, the Koin modules (`app.di`), the main screen (`app.mainScreen`), the desktop's windows, the glue between modules (MCP, semantic search, saving on exit), the self-test, the speed measures. About 11 000 lines. Also the packaging: installers, ProGuard, the iOS framework, the web build |
| `:androidApp` | The Android application: manifest, `MainActivity`, `MainApplication`, R8 rules |
| `:testing:fixtures` | `RepoPaths`: how a test finds a file of the repository. Depends on nothing |
| `:testing:core` | Stand-ins for `:core:platform`, a database in memory, a Drive in memory, `TestScene` |
| `:testing:data` | A vault ready to lock, a device that syncs, a network in memory |

## Packages

A file's package is its folder and starts with its module's package:
`:feature:pane` is `com.melanoxy.noteelus.feature.pane`, `:data:drive` is
`com.melanoxy.noteelus.data.drive`, and `composeApp` is `com.melanoxy.noteelus.app`.
The task `verifyModulePackages` checks it in every module, with the tests (`./gradlew check`).

The root package `com.melanoxy.noteelus` keeps four files of `composeApp`: `App.kt`, `main.kt`
(`MainKt`, the desktop's main class), `MainViewController.kt` (called from Swift) and
`Main.wasmJs.kt`.

Some names leave the process and must never change. `StoredNamesTest` and `SerialNamesTest`
(`composeApp`, package `app.guards`) keep them:

- classes Android stores by name: `data.drive.DriveSignInActivity`, `data.drive.DriveSyncWorker`,
  `data.agenda.AgendaReminderWorker`, `data.keychain.autofill.NoteelusAutofillService`,
  `data.keychain.autofill.AutofillAuthActivity`, `MainActivity`, `MainApplication`;
- the names written in notes and sent between devices (`BoardElement`, `BoardColor`, `LanMessage`);
- the Room schema: `core/database/schemas/` is the database as users have it.

## Build files

`build-logic/` holds four convention plugins, so that a module's `build.gradle.kts` is about ten
lines: what it is, and what it depends on.

| Plugin | Gives a module |
|---|---|
| `noteelus.kmp.library` | The five targets (Android, iOS arm64 and simulator, desktop, wasmJs), the `nonWebMain` source set, the compiler options, the serialization and Compose compilers, `verifyModulePackages`, how the desktop tests run |
| `noteelus.kmp.compose` | The same, with the Compose libraries |
| `noteelus.kmp.feature` | The same, with the core modules every screen uses, Koin and lifecycle |
| `noteelus.room` | Room and KSP (`:core:database` only) |

Three things every module has, each learned the hard way:

- the **serialization** compiler: a `@Serializable` class in a module without it compiles and
  fails when the app runs;
- the **Compose** compiler: a class compiled without it is taken as unstable by the screens of
  other modules, which then redraw more than they need;
- a **jar named after its whole path** (`data-agenda-desktop.jar`), since `:data:agenda` and
  `:feature:agenda` end with the same word.

## Tests

A test lives in the module it tests and runs on the desktop: `./gradlew :core:notee:desktopTest`.
`./gradlew desktopTest` runs them all.

The tests that mount the whole app stay in `composeApp`: they build it with `EditorTestApp`
(`app.editor`) or with the app's Koin graph. So do the tests that read the whole repository
(`app.guards`: strings, content descriptions, stored names, ProGuard-safe regexes).

A helper two modules' tests share goes in a `:testing:*` module, in `desktopMain`.

## Adding code

- **To an existing module**: put the file in the folder of its package. If it needs a module not
  yet in the `build.gradle.kts`, add it there, and check it is a module below.
- **A new feature**: a folder `feature/<name>`, a `build.gradle.kts` with
  `id("noteelus.kmp.feature")`, an `include` in `settings.gradle.kts`, and
  `implementation(projects.feature.<name>)` in `composeApp/build.gradle.kts`. Its Koin module is
  declared in `composeApp` (`app.di`).
- **Something two modules need** goes down to the lowest module that makes sense, never sideways
  between two features.
- A declaration used from another module must be `public`. A class kept by a ProGuard rule that
  names its package (`composeApp/proguard-desktop.pro`, `androidApp/proguard-rules.pro`) must still
  be covered after a move: `python3 tools/modularize/proguard_check.py`.

## Known debts

Left as they are, so that the split changed no behaviour:

- `:core:designsystem` depends on `:core:database`: the theme reads the appearance settings as the
  database stores them.
- `:core:platform` depends on `:core:designsystem` and `:core:notee`: a few services show a
  window or read a block.
- `:feature:pane` is 41 500 lines. Its contract with the view models could be cut out under the
  block renderers if its compile time matters.
- About a hundred tests of the pane and the editor are in `composeApp` only because they use
  `EditorTestApp`. Moved to a `:testing:*` module, it would let them follow their modules.
- `DriveBuildSecret.kt` (the desktop's OAuth secret, never in git) is generated by `composeApp`
  into the package `data.drive`: the Windows build script knows that path.
- The Gradle configuration cache is not on.

## The tools of the split

`tools/modularize/` keeps what cut the modules out, and what still guards them:

- `modules.json`: which package went to which module;
- `modtool.py`: reads the sources, builds the graph of uses, moves and renames;
- `proguard_check.py`: every class a ProGuard rule kept by its package is still kept;
- `import_audit.py`: no import changed what a name stands for;
- `compare_captures.py`: the app's captures before and after, pixel by pixel;
- `measure.sh`: the four compile measures of `docs/perf/build-times.md`;
- `PLAN.md` and `PROGRESS.md`: the plan and the journal of the split.
