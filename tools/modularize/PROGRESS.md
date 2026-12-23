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
| `modtool.py` | `check` (la carte contre le graphe), `plan <module>` (ce qui bloque), `move <module>` (`git mv`, `--force` quand le blocage est un faux positif), `rename` (packages alignés sur les dossiers, imports suivis), `public --apply` (les `internal` de premier niveau qui traversent une frontière), `unseal <journal de build>` (pareil depuis les erreurs du compilateur : membres de classes, constructeurs, types exposés), `uses <nom>` |
| `reference-captures.sha256` | Les 704 captures (showcase + guide) qui sortent identiques deux fois de suite sur le monolithe : la référence de l'étape 6. Les images sont dans `build/modularize-reference/` du worktree (hors git, 687 Mo) |
| `measure.sh` | Les quatre mesures de compilation incrémentale, une ligne ajoutée à `docs/perf/build-times.md` |
| `build-shape.sh` | La « forme » du build (source sets, options du compilateur, tests, jars, dépendances résolues) dans un dossier, pour comparer deux états |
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
| 0 Préparation | faite (reste : fusion sur `main`, avec l'étape 1) |
| 1 Fondations | modules sortis ; suite complète et self-test de fin d'étape en cours |
| 2 Données | à faire |
| 3 Widgets et whiteboard | à faire |
| 4 Noyau éditeur | à faire |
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

À faire, dans l'ordre : `core:platform`, `data:notes`, `data:drive`, `data:lan`, `data:importing`, `data:search`, `data:agenda`, `data:keychain`, `data:mcp`, `data:update`, widgets vers `core:designsystem`, `feature:whiteboard`, `feature:pane`, `feature:shell`, `feature:editor`, `feature:explorer`, `feature:agenda`, `feature:settings`, `feature:keychain`, `feature:notesmap`, `feature:capture`, `feature:tiny`.

`modules.json` contient pour la suite la carte grossière de la planification (`data:core` et `feature:editor` pas encore scindés). Elle s'affine module par module ; `modtool.py check` donne les liens qui vont encore dans le mauvais sens.

## Repères

- Noms qui ne doivent jamais changer (tenus par `StoredNamesTest`) : `com.melanoxy.noteelus.MainKt`, `MainActivity`, `MainApplication`, `data.drive.DriveSignInActivity`, `data.drive.DriveSyncWorker`, `data.agenda.AgendaReminderWorker`, `data.keychain.autofill.AutofillAuthActivity`, `data.keychain.autofill.NoteelusAutofillService`. Donc `main.kt` reste dans le package racine, et `:data:drive`, `:data:agenda`, `:data:keychain` gardent leurs packages.
- Libellés qui ressemblent à des packages et n'en sont pas (trousseau, verrou, extras Android) : liste dans `StoredNamesTest`. `modtool.py rename` ne suit que les noms de déclarations déplacées, il ne les touche pas.
- Hors du code Kotlin, des noms de classes sont écrits dans : `androidApp/src/main/AndroidManifest.xml`, `androidApp/proguard-rules.pro`, `composeApp/proguard-desktop.pro`, `tools/cipher/AndroidCheck.java`, `tools/pdf-fixtures/PdfFixtureMaker.kt.txt`, `tools/site/build_media.sh`, `build_guide_media.sh`. `rename` les suit, `StoredNamesTest` le vérifie.
- `composeApp/build.gradle.kts` écrit `DriveBuildSecret.kt` et `WebBuildConfig.kt` dans le package `data.drive` avec des constantes `internal` : ces deux tâches suivront `:data:drive`.
- Un deuxième fichier s'appelle `Platform.kt` (`fileKit/core/platform/util/`) : dans la carte, un fichier isolé se nomme par son chemin sous le package de l'app.
- Brouillon concurrent à surveiller : branche `shared-platform-sources-draft` (source sets JVM et Skia partagés, touche `composeApp/build.gradle.kts`).

## Dernière commande verte

`./gradlew :composeApp:compileKotlinDesktop :composeApp:compileTestKotlinDesktop :androidApp:compileDebugKotlin :composeApp:compileKotlinIosSimulatorArm64 :composeApp:compileKotlinWasmJs` sur `ab0ea4ccc` (23 décembre, 147 s avec le cache de build).
