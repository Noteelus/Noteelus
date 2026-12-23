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
| `modtool.py` | `check` (la carte contre le graphe), `plan <module>` (ce qui bloque), `move <module>` (`git mv`), `rename` (packages alignés sur les dossiers, imports suivis), `public` (les `internal` qui traversent une frontière), `uses <nom>` |
| `measure.sh` | Les quatre mesures de compilation incrémentale, une ligne ajoutée à `docs/perf/build-times.md` |
| `build-shape.sh` | La « forme » du build (source sets, options du compilateur, tests, jars, dépendances résolues) dans un dossier, pour comparer deux états |
| `repo_paths.py` | Passage des tests à `RepoPaths` (fait, gardé pour mémoire) |

Garde-fous dans `composeApp/src/desktopTest/.../modularize/` : `SerialNamesTest` (mots écrits dans les notes et entre appareils), `StoredNamesTest` (classes connues d'Android, d'un écran d'accueil ou d'un client IA ; libellés du trousseau ; toute classe nommée dans un manifeste, une règle ProGuard ou un script existe).

## Méthode pour un module

1. `modtool.py plan :x:y` : régler ce qui bloque (déplacer la déclaration fautive vers le bas, sans la modifier). Commit.
2. Écrire `x/y/build.gradle.kts`, l'ajouter à `settings.gradle.kts` et aux dépendances de `composeApp`. `modtool.py move :x:y`. Commit de pur déplacement.
3. `modtool.py rename`, puis `modtool.py public --apply`, puis compiler et corriger. Commit.
4. Vérifier : bureau (main + tests), Android, puis iOS et wasm ; tests du module ; `StoredNamesTest`.

## État

| Étape | État |
|---|---|
| 0 Préparation | en cours (vérifications finales) |
| 1 Fondations | à faire |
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
- [ ] Mesures de référence (`docs/perf/build-times.md`)
- [ ] Captures de référence
- [ ] Suite desktop complète, `tools/self-test.sh`
- [ ] Fusion sur `main`

À faire au début de l'étape 1 : plugins `noteelus.kmp.feature` et `verifyModulePackages` (ils ne servent qu'à partir du premier module).

### Modules

À faire, dans l'ordre : `core:common`, `core:resources`, `core:database`, `core:crypto`, `core:designsystem` (thème + icônes), `core:filekit`, `core:notee`, `testing:fixtures`, `core:platform`, `data:notes`, `data:drive`, `data:lan`, `data:importing`, `data:search`, `data:agenda`, `data:keychain`, `data:mcp`, `data:update`, widgets vers `core:designsystem`, `feature:whiteboard`, `feature:pane`, `feature:shell`, `feature:editor`, `feature:explorer`, `feature:agenda`, `feature:settings`, `feature:keychain`, `feature:notesmap`, `feature:capture`, `feature:tiny`.

Faits : aucun.

`modules.json` contient pour l'instant la carte grossière de la planification (20 modules, `data:core` et `feature:editor` pas encore scindés) : 137 liens vont dans le mauvais sens sur le `main` du 23 décembre. Elle s'affine module par module.

## Repères

- Noms qui ne doivent jamais changer (tenus par `StoredNamesTest`) : `com.melanoxy.noteelus.MainKt`, `MainActivity`, `MainApplication`, `data.drive.DriveSignInActivity`, `data.drive.DriveSyncWorker`, `data.agenda.AgendaReminderWorker`, `data.keychain.autofill.AutofillAuthActivity`, `data.keychain.autofill.NoteelusAutofillService`. Donc `main.kt` reste dans le package racine, et `:data:drive`, `:data:agenda`, `:data:keychain` gardent leurs packages.
- Libellés qui ressemblent à des packages et n'en sont pas (trousseau, verrou, extras Android) : liste dans `StoredNamesTest`. `modtool.py rename` ne suit que les noms de déclarations déplacées, il ne les touche pas.
- Hors du code Kotlin, des noms de classes sont écrits dans : `androidApp/src/main/AndroidManifest.xml`, `androidApp/proguard-rules.pro`, `composeApp/proguard-desktop.pro`, `tools/cipher/AndroidCheck.java`, `tools/pdf-fixtures/PdfFixtureMaker.kt.txt`, `tools/site/build_media.sh`, `build_guide_media.sh`. `rename` les suit, `StoredNamesTest` le vérifie.
- `composeApp/build.gradle.kts` écrit `DriveBuildSecret.kt` et `WebBuildConfig.kt` dans le package `data.drive` avec des constantes `internal` : ces deux tâches suivront `:data:drive`.
- Un deuxième fichier s'appelle `Platform.kt` (`fileKit/core/platform/util/`) : dans la carte, un fichier isolé se nomme par son chemin sous le package de l'app.
- Brouillon concurrent à surveiller : branche `shared-platform-sources-draft` (source sets JVM et Skia partagés, touche `composeApp/build.gradle.kts`).

## Dernière commande verte

`./gradlew :composeApp:compileKotlinDesktop :composeApp:compileTestKotlinDesktop :androidApp:compileDebugKotlin :composeApp:compileKotlinIosSimulatorArm64 :composeApp:compileKotlinWasmJs` sur `ab0ea4ccc` (23 décembre, 147 s avec le cache de build).
