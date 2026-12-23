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
| 3 Widgets, shell et whiteboard | en cours : widgets dans `:core:designsystem` et `:feature:shell` faits, `:feature:whiteboard` à sortir |
| 4 Noyau éditeur | à faire : `:feature:pane`, `:feature:editor`, `:feature:explorer` |
| 5 Features feuilles | à faire |
| 6 Finitions | à faire |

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

Test instable connu : `PaneInsertRouteTest.aloneThePaneGivesTheCaretToTheTextOfTheNewBlock` perd parfois la demande de focus (1 rouge sur 8 passages seul sur le monolithe `00042c2ab`, 3 sur 8 après découpage). Une course entre le rendu du nouveau bloc et la demande de focus, déjà là avant.

## Repères

- Noms qui ne doivent jamais changer (tenus par `StoredNamesTest`) : `com.melanoxy.noteelus.MainKt`, `MainActivity`, `MainApplication`, `data.drive.DriveSignInActivity`, `data.drive.DriveSyncWorker`, `data.agenda.AgendaReminderWorker`, `data.keychain.autofill.AutofillAuthActivity`, `data.keychain.autofill.NoteelusAutofillService`. Donc `main.kt` reste dans le package racine, et `:data:drive`, `:data:agenda`, `:data:keychain` gardent leurs packages.
- Libellés qui ressemblent à des packages et n'en sont pas (trousseau, verrou, extras Android) : liste dans `StoredNamesTest`. `modtool.py rename` ne suit que les noms de déclarations déplacées, il ne les touche pas.
- Hors du code Kotlin, des noms de classes sont écrits dans : `androidApp/src/main/AndroidManifest.xml`, `androidApp/proguard-rules.pro`, `composeApp/proguard-desktop.pro`, `tools/cipher/AndroidCheck.java`, `tools/pdf-fixtures/PdfFixtureMaker.kt.txt`, `tools/site/build_media.sh`, `build_guide_media.sh`. `rename` les suit, `StoredNamesTest` le vérifie.
- `composeApp/build.gradle.kts` écrit `DriveBuildSecret.kt` et `WebBuildConfig.kt` dans le package `data.drive` avec des constantes `internal` : ces deux tâches suivront `:data:drive`.
- Un deuxième fichier s'appelle `Platform.kt` (`fileKit/core/platform/util/`) : dans la carte, un fichier isolé se nomme par son chemin sous le package de l'app.
- Brouillon concurrent à surveiller : branche `shared-platform-sources-draft` (source sets JVM et Skia partagés, touche `composeApp/build.gradle.kts`).

## Dernière commande verte

`./gradlew :androidApp:compileDebugKotlin :composeApp:compileKotlinIosSimulatorArm64 :composeApp:compileKotlinWasmJs :feature:shell:verifyModulePackages :core:designsystem:verifyModulePackages` avec `:feature:shell` sorti (24 décembre), puis `:feature:shell:desktopTest`, `:core:designsystem:desktopTest` et les tests d'écran de l'app (369 tests, le seul rouge est le test instable ci-dessus).
