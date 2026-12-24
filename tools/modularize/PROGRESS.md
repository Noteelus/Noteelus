# Découpage de `composeApp` : journal de reprise

Le plan approuvé est dans `tools/modularize/PLAN.md`. Ce fichier dit où on en est. À lire en premier après toute coupure.

## Consignes de Mathieu (23 décembre 2026)

- Découpage complet, packages renommés selon les modules, tests unitaires avec leur module.
- « fait toutes les étapes sans mon accord, pose les questions maintenant ou jamais » : les étapes 0 à 6 s'enchaînent sans demander de feu vert. Aucune question n'est en attente.
- Si `main` reçoit des commits entre-temps : rebaser la branche de travail dessus avant de fusionner.
- Si un garde-fou de données ne peut pas rester vert : garder l'ancien nom tel quel plutôt que changer un comportement.

## Où travailler

- Worktree : `.claude/worktrees/modularize`, branche `worktree-modularize`.
- Parti de `3668f4df4` (1.0.279), rebasé le 23 décembre au soir sur `00042c2ab` (la revue de code de l'autre conversation, qui a supprimé 195 fichiers de tests).
- `local.properties` y est copié (AGENTS.md §2).
- Fusion sur `main` et `git push origin main` à la fin de chaque étape verte.

## Outils (`tools/modularize/`)

| Fichier | Rôle |
|---|---|
| `modules.json` | La carte : les modules dans l'ordre où ils sortent, et les packages que chacun prend |
| `modtool.py` | `check` (la carte contre le graphe), `plan <module>` (ce qui bloque), `move <module>` (`git mv`, `--force` quand le blocage est un faux positif), `rename` (packages alignés sur les dossiers, imports suivis), `smartcast <journal>` (écrit les smart casts que Kotlin refuse sur une propriété d'un autre module), `public --apply` (les `internal` de premier niveau qui traversent une frontière), `unseal <journal de build>` (pareil depuis les erreurs du compilateur : membres de classes, constructeurs, types exposés), `uses <nom>` |
| `reference-captures.sha256` | Les 704 captures (showcase + guide) qui sortent identiques deux fois de suite sur le monolithe : la référence de l'étape 6. Les images sont dans `build/modularize-reference/` du worktree (hors git, 687 Mo) |
| `compare_captures.py` | compare une ou plusieurs prises de captures à la référence : images fixes strictes, images d'animation tolérantes à l'horloge |
| `measure.sh` | Les quatre mesures de compilation incrémentale, une ligne ajoutée à `docs/perf/build-times.md` |
| `build-shape.sh` | La « forme » du build (source sets, options du compilateur, tests, jars, dépendances résolues) dans un dossier, pour comparer deux états |
| `proguard_check.py` | Vérifie que chaque classe qu'une règle ProGuard/R8 gardait par son package sur le monolithe est encore gardée (un fichier qui change de package sort du motif sans aucune erreur). À lancer à la fin de chaque étape |
| `repo_paths.py` | Passage des tests à `RepoPaths` (fait, gardé pour mémoire) |

Garde-fous dans `composeApp/src/desktopTest/.../modularize/` : `SerialNamesTest` (mots écrits dans les notes et entre appareils), `StoredNamesTest` (classes connues d'Android, d'un écran d'accueil ou d'un client IA ; libellés du trousseau ; toute classe nommée dans un manifeste, une règle ProGuard ou un script existe).

## Méthode pour un module

1. `modtool.py plan :x:y` : régler ce qui bloque. Une déclaration mal placée va dans un fichier à elle (même package, même code), puis une règle `files` de `modules.json` l'envoie dans le bon module : `rename` suit alors toutes ses références. Commit.
2. Écrire `x/y/build.gradle.kts`, l'ajouter à `settings.gradle.kts` et aux dépendances de `composeApp` (et de `androidApp` si `MainActivity` ou `MainApplication` s'en servent). `modtool.py move :x:y`. Commit de pur déplacement.
3. `modtool.py rename`, puis `modtool.py public --apply`, puis compiler bureau + tests en boucle avec `modtool.py unseal <journal>` jusqu'à zéro erreur. Commit.
4. Vérifier : Android, iOS et wasm ; `verifyModulePackages` ; tests du module ; tests de l'app qui s'en servent ; `com.melanoxy.noteelus.modularize.*`.

Ce que le compilateur demande en plus, à chaque module :

- **Smart casts** : Kotlin ne fait pas de smart cast sur une propriété publique d'un autre module (`if (row.x != null) f(row.x)`). Une valeur locale la tient (`val x = row.x`), mêmes contrôles dans le même ordre.
- **Aides de tests** : un fichier d'aide de `desktopTest` n'est vu que par les tests de son module. `RepoPaths` est dans `:testing:fixtures` (qui ne dépend de rien). Une aide qu'un seul test d'un autre module utilisait : ce test reçoit ses propres valeurs.
- **Chemins relatifs dans les tests** : le dossier de travail d'un test est celui de son module. Passer par `RepoPaths.source("Fichier.kt")`, `RepoPaths.inModule(...)` ou `RepoPaths.composeResource(...)`.
- Les boucles de compilation de plus de 10 minutes (iOS + wasm après un gros module) : les lancer en arrière-plan.

## État

| Étape | État |
|---|---|
| 0 Préparation | faite, sur `main` |
| 1 Fondations | faite, sur `main` (vérification de fin d'étape ci-dessous) |
| 2 Données | faite (vérification de fin d'étape ci-dessous) |
| 3 Widgets, shell et whiteboard | faite : widgets dans `:core:designsystem`, `:feature:shell`, `:feature:whiteboard` |
| 4 Noyau éditeur | faite : `:feature:pane`, `:feature:editor`, `:feature:explorer` |
| 5 Features feuilles | faite : `:feature:keychain`, `:feature:agenda`, `:feature:notesmap`, `:feature:capture`, `:feature:settings`, `:feature:tiny` |
| 6 Finitions | voir « Étapes 3 à 6, fin » plus bas |

### Étape 0, détail

- [x] Tests garde-fous écrits avant tout renommage, verts
- [x] `RepoPaths` : plus aucun test ne lit le dépôt par un chemin relatif à `composeApp` ; `ContentDescriptionsTest`, `StringResourcesTest`, `AndroidIcuRegexSafetyTest`, `ContainerKeyFileTest` parcourent tous les modules
- [x] `build-logic` (`noteelus.kmp.library`, `noteelus.kmp.compose`, `noteelus.room`), `composeApp` et `androidApp` convertis ; forme du build identique à celle de `main` (261 + 117 configurations résolues à l'identique)
- [x] Les 5 cibles compilent
- [x] Mesures de référence (`docs/perf/build-times.md`) : 1,6 s sans changement, 49,5 s écran d'agenda, 53,9 s parser + tests, 53,9 s parser + un test
- [x] Captures de référence : 754 images, 704 identiques d'un passage à l'autre (les 48 images d'animation du showcase et 2 du guide trousseau varient)
- [x] Suite desktop complète sur le monolithe converti (`ad603e214`) : 421 classes, 4178 tests, 2 échecs. `StoredNamesTest` (un libellé de ma liste, corrigé depuis) et `PaneEmptyNoteTest.spaceThenEnterThenTypingOnEmptyNoteKeepsFocusAndNeverDuplicates` (instable : vert deux fois de suite seul)
- [x] `tools/self-test.sh` : 40 contrôles OK, `Drive sign-in parts: set up in this build`
- [ ] Fusion sur `main`

`verifyModulePackages` existe (tâche de `noteelus.kmp.library`, désactivée pour `composeApp` jusqu'à l'étape 6). `noteelus.kmp.feature` reste à écrire, au premier module de feature.

Copie de vérification : `/private/tmp/claude-501/s/745823837104/scratchpad/verify` (worktree détaché, `local.properties` copié) pour les suites longues pendant que le travail continue ici. À recréer si le scratchpad a été vidé, à supprimer à la fin (`git worktree remove --force`).

### Modules

Faits (compilés sur les 5 cibles, tests du module et garde-fous verts) :

| Module | Contenu | Notes |
|---|---|---|
| `:core:common` | `Platform`, `utils`, `FileType`, `normalizeHexColor`, dossier de données du bureau, `DeviceSettings` | |
| `:core:resources` | `composeResources`, `Res` public dans `com.melanoxy.noteelus.core.resources` | |
| `:core:database` | `data.local` → `core.database` (`dao`, `converters`, `entities`, `model`), `schemas/` | schéma 29 identique octet pour octet ; seul module avec KSP |
| `:core:crypto` | `data.cipher` → `core.crypto`, `LockHash*` → `core.crypto.lock`, `ByteArrayRandomAccessSource` | `tools/cipher/AndroidCheck.java` ne compilait déjà plus avant (5e paramètre de `CipherSuite`) : à signaler |
| `:testing:fixtures` | `RepoPaths` (dans `desktopMain`) | ne dépend d'aucun module ; les doublures qui connaissent les données iront dans un autre module |
| `:core:designsystem` | `ui.theme` → `.theme`, `ui.icons` → `.icons`, `ui.components.utils` → `.utils`, `LocalDrawsPdf` | `BackGoesToThePreviousNote` (désactivée, jamais appelée) supprimée |
| `:core:filekit` | `ui.components.fileKit`, `fileDrop` → `.drop`, `FilePicker`, `AppConfiguration`, lecteur EXIF → `.exif` | |
| `:core:notee` | `notee` → `core.notee`, `data.whiteboard` → `.whiteboard`, `ui.components.codeDetector` → `.code`, `SearchOption`, `codeThemeOf` | 943 tests dans le module ; règles ProGuard suivies |

Mesure après l'étape 1 (8 modules) : écran d'agenda 35,2 s, parser + tests 9,7 s, parser + un test 7,0 s.

Vérification de fin d'étape 1 (copie de vérification, suite complète une fois) : 4178 tests, 421 classes. Rouges : `ConformanceTest` (sa liste `notee1/conformance-v1.txt` était partie à tort avec `:core:notee`, remise dans les ressources de test de l'app, verte depuis) ; `ExplorerSearchTest.escapeClearsTheFieldOnDesktop` et `PaneTextsTest.aSectionsTitleIsTypedInWithItsBracketEscaped` (tests d'UI à délai, rouges sous charge, verts seuls). `tools/self-test.sh` : passé, 40 lignes, « Drive sign-in parts: set up in this build ».

Captures : les 54 images fixes sont identiques octet pour octet. Sur les 650 images d'animation, 15 diffèrent à chaque prise, jamais les mêmes d'une prise à l'autre : elles sont dessinées pendant que l'horloge tourne (défilement en cours, barre de défilement qui s'estompe, titre arrivé une image plus tôt). `compare_captures.py <prise> [<prise>...]` tient compte de cela : une image fixe doit être la référence dans chaque prise, une image d'animation dans au moins une.

### Étape 2 : carte des modules de données

Le plan prévoyait `:core:platform` puis `:data:notes`, `:data:drive`... Le graphe a montré qu'une partie de Drive est sous les notes (le coffre attrape `DriveException`, le verrou d'app lit `DriveAuth`, la galerie liste des `DriveFile`). D'où un module de plus, `:core:drive` : le client REST de Drive et le contrat du compte Google, qui ne connaissent pas les notes. `:data:drive` garde son package (noms épinglés) avec la connexion et la synchronisation.

Ordre de sortie (celui de `modules.json`) : `core:platform`, `core:drive`, `data:update` (avec `data.install`), `data:importing`, `data:notes` (`data.vault`, `data.repository`, `data.lock`, `data.demo`, et les services qui connaissent le coffre → `data.notes.services`), `data:drive`, `data:lan`, `data:agenda`, `data:search`, `data:keychain`, `data:mcp`.

Avant chaque nouveau module, les modules déjà sortis reçoivent les fichiers que la carte leur envoie depuis (`modtool.py move <module existant>` puis `rename`) : `core:common` (version de l'app, interrupteurs desktop, types MIME, parties d'un nom stocké, `TextEditSpan`, `FileDeviceSettings`), `core:database` (`LanDirectSettings`), `core:crypto` (`SealedItems`, `DriveMd5`), `core:designsystem` (`NoteeDialogBoxStateItem`, donc dépendance vers `core:filekit`), `core:notee` (`NoteToHtml`, `NoteeAgentSpec`, `AttachmentNames`, états de la barre de recherche).

Restent dans l'app (clé `stay` de la carte) : `SaveOnExit`, `WebPlatformServices`, `AwtSystemClipboard`, `DesktopMcpCoordinator`, `DesktopSemanticCoordinator` : de la colle entre services, lue par la seule injection.

Faux positif connu de `plan` : `NoteeAgentSpec.kt` « utilise » `bool`, `int`, `str` de `McpProtocolModels.kt` (ce sont des mots de son texte) : `move --force`.

Ensuite : widgets vers `core:designsystem`, `feature:whiteboard`, `feature:pane`, `feature:shell`, `feature:editor`, `feature:explorer`, `feature:agenda`, `feature:settings`, `feature:keychain`, `feature:notesmap`, `feature:capture`, `feature:tiny`, puis l'étape 6.

### Étape 2, fin

Modules sortis : `:core:platform`, `:core:drive` (ajouté : la partie de Drive que les notes lisent), `:data:update`, `:data:importing`, `:data:notes`, `:data:drive`, `:data:lan`, `:data:agenda`, `:data:search`, `:data:keychain`, `:data:mcp`, et deux modules de tests ajoutés au plan : `:testing:core` (doublures des services de plateforme, bases en mémoire, `FakeDrive`, `TestScene`) et `:testing:data` (`VaultFixture`, `SyncDevice`, faux réseau local).

Vérification (copie de vérification, `32b782b86`) : suite complète 421 classes, 4178 tests, 2 rouges. `ContainerKeyFileTest.onlyTheCipherBuildsACipher` comptait les doublures des modules `:testing:` comme du code d'app depuis qu'elles ont quitté `desktopTest` : `RepoPaths.mainKotlinFiles` les laisse de côté. `PaneInsertRouteTest.aloneThePaneGivesTheCaretToTheTextOfTheNewBlock` : instable, voir plus bas. `tools/self-test.sh` : 40 contrôles OK, `Drive sign-in parts: set up in this build`. Captures, trois prises : les 54 images fixes identiques, 648 des 650 images d'animation retrouvées dans au moins une prise ; les 2 autres (`spaces/frame_014` et `015`) diffèrent par une tache de 10 px qui se déplace d'une image à l'autre (un élément dessiné pendant que l'horloge tourne).

Trois pièges silencieux trouvés, tous corrigés dans `noteelus.kmp.library` ou outillés :

- **Sérialisation** : une classe `@Serializable` dans un module sans le plugin de sérialisation compile, et n'échoue qu'à la lecture ou à l'écriture. Le plugin est appliqué à tous les modules.
- **Compilateur Compose** : une classe compilée sans lui est tenue pour instable par les écrans des autres modules, qui se redessinent alors plus qu'avant. Il est appliqué à tous les modules, avec le runtime Compose (comme le monolithe, où tout était compilé avec).
- **ProGuard/R8** : une règle `-keep class ...data.capture.** { *; }` ne suit pas un fichier qui change de package. 37 fichiers étaient dans ce cas ; `proguard_check.py` le vérifie désormais.

Le secret du client Drive de bureau (`DriveBuildSecret.kt`) est encore généré par `composeApp` (lu par `di/AppModules.desktop.kt` et `selftest`) : les scripts Windows et Linux sont inchangés. À revoir à l'étape 6. Les bibliothèques natives du Mac sont construites par `composeApp` pour des liaisons qui sont dans `:core:platform` : `MacAvVideoPlayerTest`, `MacAvSoundPlayerTest`, `JavaFxVideoPlayerTest`, `DesktopMediaEditorEngineTest`, `VideoEffectsModelAndExportTest` restent dans l'app pour cette raison.

### Étapes 3 et 4 : carte des features

Le reste de l'app n'a plus qu'une boucle : le cœur de l'éditeur (77 fichiers, 34 000 lignes : rendu des blocs ↔ écran de composition). La carte coupe autour, et le graphe ne compte plus aucune dépendance vers le haut :

| Module | Contenu | Dépend de (features) |
|---|---|---|
| `:core:designsystem` (complété) | widgets sans feature : menu, boîte de dialogue, barres de défilement, arbre (Bonsai), champs de texte, tooltip, lignes de réglages, briques de la barre d'outils | |
| `:feature:shell` | barre d'action, onglets, arbre de l'explorateur, espaces, tiroir du téléphone, verrou, dialogues des conteneurs et de Drive, menus de partage, barre de titre Mac | aucune |
| `:feature:whiteboard` | le tableau blanc (canevas, éditeur, inspecteur) | shell |
| `:feature:pane` | une note dessinée bloc par bloc (`compositionViewItems`, écran de composition), îlots flottants, barre de recherche, synchronisation du défilement | shell, whiteboard |
| `:feature:editor` | `CompositionViewModel`, `EditorViewModel`, éditeur de texte, barre d'outils, éditeur média, galerie, export, deux panneaux | shell, whiteboard, pane |
| `:feature:explorer` | `SharedComponentViewModel`, documents importés | shell, pane, editor, keychain |

`:feature:shell` passe avant le whiteboard (qui lit le glisser-déposer de l'explorateur) : il sort à l'étape 3 et non à l'étape 4 comme le plan l'écrivait.

Tests : `EditorTestApp` (qui monte les view models de l'app) et le banc `PaneKeyBench*` restent dans `composeApp` (clé `stay`), donc tous les tests d'écran qui s'en servent aussi, comme convenu. `TestScene` va dans `:testing:core`.

`PaneInsertRouteTest.aloneThePaneGivesTheCaretToTheTextOfTheNewBlock` était rouge une fois sur trois, avant comme après le découpage. Ce n'était pas le test : dans l'app, `insertAfterItem` écrit le bloc, la note est reconstruite aussitôt sur un autre fil, et `insertedToFocus` n'était posé qu'après l'écriture ; une construction passée avant ne donnait pas le curseur au nouveau bloc, et rien ne reconstruisait. Corrigé dans `74de07e1e` (`insertedToFocusChanges` relance une construction) : 36 passages verts de suite. C'est le seul changement de comportement de tout le découpage, à signaler à Mathieu.

## Repères

- Noms qui ne doivent jamais changer (tenus par `StoredNamesTest`) : `com.melanoxy.noteelus.MainKt`, `MainActivity`, `MainApplication`, `data.drive.DriveSignInActivity`, `data.drive.DriveSyncWorker`, `data.agenda.AgendaReminderWorker`, `data.keychain.autofill.AutofillAuthActivity`, `data.keychain.autofill.NoteelusAutofillService`. Donc `main.kt` reste dans le package racine, et `:data:drive`, `:data:agenda`, `:data:keychain` gardent leurs packages.
- Libellés qui ressemblent à des packages et n'en sont pas (trousseau, verrou, extras Android) : liste dans `StoredNamesTest`. `modtool.py rename` ne suit que les noms de déclarations déplacées, il ne les touche pas.
- Hors du code Kotlin, des noms de classes sont écrits dans : `androidApp/src/main/AndroidManifest.xml`, `androidApp/proguard-rules.pro`, `composeApp/proguard-desktop.pro`, `tools/cipher/AndroidCheck.java`, `tools/pdf-fixtures/PdfFixtureMaker.kt.txt`, `tools/site/build_media.sh`, `build_guide_media.sh`. `rename` les suit, `StoredNamesTest` le vérifie.
- `WebBuildConfig.kt` est écrit par `:core:drive`. `DriveBuildSecret.kt` (le secret OAuth du bureau, jamais dans git) reste écrit par `composeApp` dans le package `data.drive` : seule l'app le lit, et `tools/installer/build-on-windows.ps1` connaît son chemin. Dette notée dans `docs/ARCHITECTURE.md`.
- Un deuxième fichier s'appelle `Platform.kt` (`fileKit/core/platform/util/`) : dans la carte, un fichier isolé se nomme par son chemin sous le package de l'app.
- Brouillon concurrent à surveiller : branche `shared-platform-sources-draft` (source sets JVM et Skia partagés, touche `composeApp/build.gradle.kts`).

## Étapes 3 à 6, fin

Sortis après `:feature:shell`, chacun en deux commits (pur déplacement, puis packages) : `:feature:whiteboard`, `:feature:pane` (126 fichiers), `:feature:editor` (50), `:feature:keychain`, `:feature:agenda`, `:feature:notesmap`, `:feature:capture` (54), `:feature:explorer`, `:feature:settings`, `:feature:tiny`. Puis sept tests rendus à leurs modules, et les 164 fichiers restants de `composeApp` rangés sous `app.*` (`2eb12f387`) avec `verifyModulePackages` actif (`modulePackage` = `com.melanoxy.noteelus.app`, le package racine gardé pour `App.kt`, `main.kt`, `MainViewController.kt`, `Main.wasmJs.kt`).

Ce qui a bougé avec le code, parce qu'un module ne voit pas les ressources de l'app :

- les fonds de capture et les icônes de la barre de menus : `feature/capture/src/desktopMain/resources/{capture,tray}` (mêmes chemins dans le classpath) ;
- les deux bibliothèques natives du Mac (`noteelus_avplayer.m`, `noteelus_capture.m`) et leurs tâches `compileMacAvPlayerDylib` / `compileMacCaptureDylib` : `:core:platform`, qui porte les liaisons. Elles voyagent dans `core-platform-desktop.jar`.

Écarts avec le plan : 34 modules et non 28, dont 32 bibliothèques sous `composeApp` et `androidApp` (`:core:drive`, `:testing:core`, `:testing:data` ajoutés ; `:feature:shell` sorti avant le whiteboard ; `:feature:keychain` avant `:feature:explorer`, qui s'en sert). `EditorTestApp` et les tests qui montent l'app par lui (une centaine) restent dans `composeApp` sous `app.pane`, `app.editor`... : suite possible, le déplacer dans un module `:testing:*`.

Harnais de test : `EditorTestApp.waitForEditorText` attend aussi que le pane soit construit depuis ce texte (`992258cdf`). `PaneTextsTest` était rouge 4 fois sur 12 seul sur le monolithe, 12 verts sur 12 depuis.

Tests instables connus, déjà là avant, non traités : `PaneInsertRouteTest.besideTheEditorTheKeysGoToTheEditor` (2 sur 36), `DriveConflictDialogTest` sous charge, `PaneEmptyNoteTest`, `ExplorerSearchTest.escapeClearsTheFieldOnDesktop`, `LanSpaceSyncTest.conflictingEditsTypedWhileTheConnectionWasDyingKeepTheReplacedOne`. `tools/cipher/AndroidCheck.java` ne compilait déjà plus avant le découpage.

Vérifications de fin d'étape (copie de vérification, suite complète de tous les modules, deux prises de captures, self-test release, audits) :

| Commit | Suite | Captures | Self-test | Audits |
|---|---|---|---|---|
| `44ac99581` (fin étape 3) | 4178 tests, 1 rouge (le curseur après +, corrigé depuis) | 54/54 fixes, 649/650 animées | 40 lignes, réussi, Drive présent | propres |
| `3e0c17008` (fin étape 5) | 4178 tests, 1 rouge (`PaneTextsTest`, harnais corrigé depuis) | 54/54 fixes, 641/650 animées (défilements en cours) | 40 lignes, réussi, Drive présent | propres |
| `992258cdf` (fin, 24 décembre) | 421 classes, 4178 tests, 0 rouge | 54/54 fixes, 650/650 animées | 40 lignes, réussi, Drive présent, vidéo par AVFoundation (bibliothèque native lue dans le jar de `:core:platform`) | propres |

## Contrôles de l'étape 6 (24 décembre, version 1.0.280)

| Contrôle | Résultat |
|---|---|
| Schémas Room | les 29 fichiers de `core/database/schemas/` sont ceux du monolithe (`00042c2ab`), octet pour octet |
| `:composeApp:linkDebugFrameworkIosSimulatorArm64` | réussi (122 s) |
| `:composeApp:wasmJsBrowserDistribution` | réussi (459 s), ressources sous `composeResources/com.melanoxy.noteelus.core.resources/` |
| `./tools/release.sh` (les cinq installeurs, 451 s) | réussi : self-test de l'app réduite passé, Drive présent ; `.pkg` Apple silicon et Intel, `.exe` Windows, AppImage Linux, `.apk` ; deltas depuis 1.0.271, 1.0.277 et 1.0.278 (39 Mo sur 117 pour le bureau : tous les jars de l'app changent de nom) |
| App du `.pkg` | 1.0.280, signature valide, 148 jars dont un par module ; les deux bibliothèques natives dans le jar de `:core:platform`, les fonds de capture et les icônes de barre de menus dans celui de `:feature:capture`, l'APK dans `resources/install` |
| APK release (R8) sur l'émulateur `Small_Phone_API_35` | installé et ouvert : note d'accueil, explorateur, réglages (1.0.280), saisie dans le pane, agenda ; aucun plantage. Émulateur lancé en `-read-only` (l'ancienne installation qui s'y trouve est signée d'une autre clé) : rien n'y a été gardé |
| `tools/installer/test-linux.sh` (Ubuntu 22.04 dans Docker) | passé : self-test et poignée de main MCP ; Docker refermé |
| Mesures finales (`docs/perf/build-times.md`) | écran d'agenda 6,2 s (49,5 avant), parser + tests 9,3 s (53,9), parser + un test 7,5 s (53,9), sans changement 2,4 s (1,6) |

Non fait : l'installeur Windows n'a pas été lancé (pas de Windows ici) ; les installeurs sont dans `dist/` du dépôt principal ; rien n'est publié sur le site.

`/Applications/Noteelus.app` : remplacée le 24 décembre par l'app du `.pkg` Apple silicon 1.0.280, à la demande de Mathieu, la fenêtre fermée. Le pont `Noteelus --mcp` lancé par Antigravity tournait encore : l'ancienne app a été déplacée puis supprimée (ses fichiers restent ouverts pour lui), il passera à la 1.0.280 au prochain démarrage d'Antigravity. Self-test de l'app installée : 38 contrôles, réussi, Drive présent.

Dans ce terminal, `pkgbuild` écrit « write: Permission denied » sur sa sortie d'erreur, même pour un paquet d'essai vide : sans effet sur le paquet.
