# Découper `composeApp` en modules Gradle

## Contexte

`composeApp` est un module unique de **320 000 lignes de code** (768 fichiers en `commonMain`, 5 cibles : Android, iOS ×2, desktop, wasmJs) et **193 000 lignes de tests** (640 fichiers). Conséquences sur la boucle de travail :

- chaque modification relance KSP/Room sur tout le module, alors que Room ne concerne que 53 fichiers ;
- un changement d'API dans un fichier très utilisé (thème, entité, ressource) invalide tout, tests compris ;
- aucun parallélisme ni évitement de compilation entre parties indépendantes (agenda, import, capture, parser Notee...).

Objectif : des modules qui compilent séparément, découpés par couche et par feature, **sans aucun changement visuel ni fonctionnel**.

### Ce que l'analyse a montré (graphe de dépendances fichier par fichier)

- Le code forme aujourd'hui **un seul cycle géant de 374 fichiers / 199 000 lignes** (données ↔ UI).
- Ce cycle tient à peu de chose : un découpage candidat ne viole le graphe que sur **~150 liens, portés par ~45 déclarations mal placées** (ex. `FileType` défini dans `ui.screens.composition` mais utilisé par une entité Room ; `getAppVersion()` défini dans `ui.screens.settings` mais utilisé par les rapports de crash).
- Deux noyaux sont réellement soudés, avec des coutures mesurées :
  - éditeur (93 000 lignes) : cœur de 34 000 lignes (rendu des blocs ↔ pane), 20 000 en dessous (widgets, whiteboard), 25 000 au-dessus (view models, écrans, éditeur média), 14 000 indépendantes (barre d'action, onglets, dialogues) ;
  - données (65 000 lignes) : cœur de 25 000 lignes (vault ↔ session d'édition ↔ moteur Drive), lui aussi tenu par une dizaine de symboles (`attachmentNamesOf`, `DriveException`, `LanTextMerge`...).

### Décisions prises avec Mathieu

| Sujet | Décision |
|---|---|
| Profondeur | Découpage complet, par étapes, chaque étape verte avant la suivante |
| Packages | Renommés pour refléter les modules |
| Tests | Les tests unitaires suivent leur module ; les tests d'UI qui montent l'app restent dans `composeApp` |
| Démarrage | **Attendre la fin de l'autre conversation.** Rien ne commence avant |
| Exécution | **D'une traite jusqu'à l'implémentation totale** : les étapes 0 à 6 s'enchaînent sans demander de feu vert entre elles |

## Architecture cible (28 modules)

Package de base : `com.melanoxy.noteelus.<groupe>.<module>`. Règle unique : **le package d'un fichier commence par le package de son module**.

| Module | Contenu (packages actuels) | Lignes ≈ |
|---|---|---|
| `:composeApp` | Coquille : `App.kt`, `main`, `MainViewController`, DI (`di`), navigation, écran principal, fenêtres desktop, selftest, perf, tests d'UI d'app | 10 000 |
| **core** | *ne connaît ni données ni feature* | |
| `:core:common` | `Platform`, `utils`, `getAppVersion()`, petites fonctions pures | 600 |
| `:core:resources` | `composeResources` (7 langues, polices, images, démo), `Res` public, `getString` | n/a |
| `:core:database` | `data.local.*` : entités, DAO, base Room, migrations, `schemas/`. **Seul module avec KSP** | 6 400 |
| `:core:crypto` | `data.cipher`, hachage du verrou | 2 500 |
| `:core:designsystem` | `ui.theme`, `ui.icons.*`, widgets génériques sortis de `ui.components.items` (menus, boîte de dialogue, snackbar, sélecteur de couleur, barres de défilement, `SettingsComponents`) | 20 000 |
| `:core:filekit` | `ui.components.fileKit`, `fileDrop` | 5 000 |
| `:core:platform` | Services de plateforme de `data.services` : stockage de fichiers, trousseau, presse-papiers, zip, diagnostics, ouvreurs | 15 000 |
| `:core:notee` | `notee`, `notee.format`, modèle du whiteboard, `codeDetector` | 25 000 |
| **data** | *ne connaît aucune feature* | |
| `:data:notes` | `data.vault`, `data.repository.*`, session d'édition, fichiers de note, zip, verrou d'app | 20 000 |
| `:data:drive` | `data.drive` | 17 000 |
| `:data:lan` | `data.lan` | 6 000 |
| `:data:importing` | `data.importing` | 16 000 |
| `:data:search` | `data.search`, `data.semantic` | 11 000 |
| `:data:agenda` | `data.agenda` | 8 500 |
| `:data:keychain` | `data.keychain` (dont le service Autofill) | 4 000 |
| `:data:mcp` | `data.mcp` | 6 000 |
| `:data:update` | `data.update`, `data.install` | 4 000 |
| **feature** | *UI + view models* | |
| `:feature:whiteboard` | `items.whiteboard` | 6 500 |
| `:feature:pane` | Rendu d'une note : `compositionViewItems.*` + contrat du pane (`Pane*`, `NoteeShown*`) | 34 000 |
| `:feature:editor` | `CompositionViewModel`, écrans composition et éditeur, éditeur média, galerie de fichiers, export | 25 000 |
| `:feature:shell` | Barre d'action, onglets, deux panneaux, écran de verrou, dialogues vault et Drive | 14 000 |
| `:feature:explorer` | `fileTree`, `space`, `SharedComponentViewModel`, hôte d'import | 12 000 |
| `:feature:agenda` · `:feature:settings` · `:feature:keychain` · `:feature:notesmap` · `:feature:tiny` | `ui.screens.<nom>` | 3 000 à 17 000 |
| `:feature:capture` | `data.capture` + `ui.capture` (soudés, surtout desktop) | 22 000 |
| `:testing:fixtures` | Doublures partagées : `FakeDrive`, `SyncDevice`, `VaultFixture`, `InMemoryFileStorageManager`, `TestDatabases`, `RepoPaths` (desktop seul) | 2 500 |

### Sens des dépendances (vers le bas uniquement, vérifié par Gradle)

```
composeApp
 └ feature   explorer, tiny → editor → pane → whiteboard │ shell │ settings → keychain, capture │ agenda, notesmap
     └ data      mcp → agenda, search │ lan → drive → notes │ importing, keychain, update
         └ core      notee, platform → filekit, crypto, designsystem → database → resources → common
```

`implementation` par défaut ; `api` seulement quand un type du module dépendu apparaît dans une signature publique.

## DRY : plugins de convention (`build-logic/`, build inclus)

| Plugin | Rôle |
|---|---|
| `noteelus.kmp.library` | Les 5 cibles, hiérarchie de source sets reprise telle quelle de `composeApp/build.gradle.kts` (dont `nonWebMain`), options du compilateur (`-Xexpect-actual-classes`, `-Xbackend-threads=0`, JVM 11), namespace Android et nom d'archive dérivés du chemin du projet (`data-agenda-desktop.jar` : pas de collision entre `:data:agenda` et `:feature:agenda`), tâche `desktopTest` commune (forks, propriétés `noteelus.*=off`) |
| `noteelus.kmp.compose` | Plugins Compose + dépendances Compose communes, `compose.desktop.common` en desktop |
| `noteelus.kmp.feature` | `compose` + Koin + lifecycle + dépendances core usuelles |
| `noteelus.room` | Room + KSP sur les 5 cibles, `schemaDirectory` |
| `noteelus.package-guard` | Tâche `verifyModulePackages` branchée sur `check` : échoue si un fichier a un package hors de son module |

Le `build.gradle.kts` de chaque module tient alors en une dizaine de lignes. `composeApp/build.gradle.kts` garde ce qui est propre à l'app : packaging desktop, ProGuard, tâches Windows/Linux/Mac Intel, framework iOS, wasm.

## Méthode

**Du bas vers le haut** : un module ne peut sortir que si tout ce dont il dépend est déjà sorti. Pour chaque module, trois commits :

1. **Casser les cycles** : déplacer la déclaration fautive vers le module du dessous, sans la modifier. Si la dépendance est réellement mutuelle : la plus petite interface dans le module du dessous, implémentée au-dessus, branchée dans le module Koin existant. Aucune logique changée.
2. **Déplacer** : `git mv` des fichiers (toutes plateformes, `expect` et `actual` ensemble, tests unitaires compris) vers le dossier final. Contenu intact : commit de pur renommage.
3. **Renommer** : lignes `package` et `import` réécrites par script ; `internal` → public là où le symbole traverse désormais une frontière (≈170 pour le code, ≈210 pour les tests restés dans `composeApp`).

Outils : les scripts d'analyse de cette session (`depgraph_all.py`, `eval.py`, `tests.py`, `inner.py`, carte `v1.json` dans `/private/tmp/claude-501/s/745823837104/scratchpad/`) sont copiés dans `tools/modularize/` à l'étape 0, complétés d'un `move.py` (déplacement + réécriture des imports). S'ils ont disparu (le scratchpad est volatil), ils se récrivent depuis la transcription.

Déclarations à redescendre déjà identifiées (extrait) : `FileType`, `getAppVersion`, `normalizeHexColor`, `LOCK_ITERATIONS`/`secureRandomBytes`, `SettingsComponents.kt`, `driveSizeText`/`formatDriveDateTime`, `explorerDateLabel`, `LocalAppConfiguration`, `apiAnswersFileName`, `attachmentNamesOf`, `mimeTypeOf`, `DriveException`, `NoteeDialogBoxStateItem`, `SearchOption`, types `Explorer*`, fonctions pures de `LanTextMerge`, constantes `CALENDAR_*_SCOPE`, interrupteurs desktop `KEY_STORE_SWITCH`/`NOTIFICATIONS_SWITCH`/`UPDATE_SWITCH`, `ClipboardHistoryStore`, `captureWindowShadow`, `appDataDirectory`.

## Garde-fous « aucun changement »

Les noms qui sortent du processus ne doivent pas bouger. Posés **avant le premier renommage**, sur le monolithe :

| Risque | Parade |
|---|---|
| `NoteelusAutofillService` (choix de l'utilisateur stocké par Android), `DriveSyncWorker`, `AgendaReminderWorker` (noms stockés par WorkManager) | `:data:keychain`, `:data:drive`, `:data:agenda` gardent leurs packages actuels : ces noms ne changent pas. Test qui vérifie que chaque nom du manifeste Android existe |
| JSON polymorphe : `BoardColor`, `BoardElement` (dans les notes), `LanMessage` (entre appareils) | Test doré des noms de sérialisation, écrit avant ; `@SerialName("<ancien nom>")` là où le nom était implicite |
| Room | Dossier `schemas/<nom complet de la base>` renommé par `git mv` ; le JSON du dernier schéma reste identique octet pour octet ; `NoteeDatabaseUpgradeTest` vert. Aucune migration ajoutée, aucune version changée |
| Règles ProGuard/R8 (`proguard-desktop.pro`, `androidApp/proguard-rules.pro`), listes de classes de `SelfTestChecks.kt` | Réécrites vers les nouveaux packages ; prouvées par `tools/self-test.sh` (release, 30 contrôles) et un build R8 lancé sur l'émulateur |
| Tests qui lisent le dépôt par chemin relatif (`schemas/`, `src/commonMain/...`, `../docs/...`, ≈30 tests) | Passage à `RepoPaths` (racine trouvée par `settings.gradle.kts`). `ContentDescriptionsTest`, `StringResourcesTest`, `AndroidIcuRegexSafetyTest` parcourent **tous** les modules : ils ne doivent pas couvrir moins qu'avant |
| Ressources Android (`R.layout.autofill_dataset_item`, `R.drawable.ic_stat_noteelus_agenda`) | Déplacées avec leur code ; import de `R` mis à jour |
| Rendu | Captures `ShowcaseCaptureTest` et `GuideCaptureTest` avant/après, comparées pixel à pixel |

## Étapes

Préalable : l'autre conversation est terminée et `main` est calme. Travail dans un worktree `modularize` (avec `local.properties` copié), fusion sur `main` et `git push origin main` après chaque étape verte. Le graphe est recalculé sur le `main` du moment ; si le brouillon `shared-platform-sources-draft` (source sets JVM et Skia partagés) a été fusionné, le plugin de convention reprend ces source sets.

| # | Étape | Contenu |
|---|---|---|
| 0 | Préparation | Mesures de référence ; captures de référence ; tests garde-fous ; `RepoPaths` ; `build-logic` et `composeApp` converti aux conventions (aucun fichier déplacé) |
| 1 | Fondations | `:core:common`, `:core:resources`, `:core:database`, `:core:crypto`, `:core:designsystem` (thème + icônes), `:core:filekit`, `:core:notee`, `:testing:fixtures` |
| 2 | Données | `:core:platform`, `:data:notes`, `:data:drive`, `:data:lan`, `:data:importing`, `:data:search`, `:data:agenda`, `:data:keychain`, `:data:mcp`, `:data:update` |
| 3 | Widgets | Widgets génériques de `ui.components.items` vers `:core:designsystem` ; `:feature:whiteboard` |
| 4 | Noyau éditeur | `:feature:pane`, `:feature:shell`, `:feature:editor`, `:feature:explorer`. L'affectation fichier par fichier est arrêtée avec le graphe à ce moment-là |
| 5 | Features feuilles | `:feature:agenda`, `:feature:settings`, `:feature:keychain`, `:feature:notesmap`, `:feature:capture`, `:feature:tiny` |
| 6 | Finitions | `composeApp` réduit à la coquille (`app.*`) ; `verifyModulePackages` actif ; outils et docs ; vérification complète ; mesures finales ; version |

### Exécution continue jusqu'au bout

- Une fois lancé, le travail va de l'étape 0 à l'étape 6 sans pause ni question entre les étapes : une étape verte est fusionnée, poussée, et la suivante démarre aussitôt.
- **Journal de reprise** `tools/modularize/PROGRESS.md`, commité avec chaque module : liste des 28 modules (fait / en cours / à faire), cycle en cours de traitement, dernière commande verte. Après une coupure (limite d'usage, contexte résumé, redémarrage), la session reprend exactement là, sans rien refaire ni redemander.
- Un obstacle ordinaire (erreur de compilation, test rouge, script à corriger) se traite sur place. Un module qui résiste est fini avant de passer au suivant : pas d'étape laissée à moitié sur `main`.
- Seuls arrêts possibles, signalés tout de suite avec le constat :
  1. un garde-fou de données ne peut pas rester vert sans changer un comportement (schéma Room, nom sérialisé, nom stocké par Android) ;
  2. `main` a bougé sous le worktree d'une façon qui demande un choix de Mathieu ;
  3. une décision de produit apparaît.
- Fin = les 28 modules en place, `composeApp` réduit à sa coquille, toutes les vérifications de l'étape 6 vertes, mesures finales écrites, worktree `modularize` supprimé.

## Outils et documents à mettre à jour

- **Inchangé** grâce au maintien de `:composeApp` comme module d'app : toutes les tâches `:composeApp:*` de `tools/release.sh`, `self-test.sh`, `perf-run.sh`, `build-windows.sh`, `build-linux.sh`, `build-on-windows.ps1`, `build_web.sh` ; les chemins `composeApp/build/compose/...` ; le jar principal `composeApp-desktop*.jar` ; `composeApp/icons` ; le projet Xcode (`MainViewControllerKt` seul utilisé par Swift).
- **À corriger** : chemin de `DriveBuildSecret.kt` et `WebBuildConfig.kt` (les tâches de génération suivent `:data:drive`) dans `build-windows.sh`, `build-linux.sh`, `build-on-windows.ps1`, `build_web.sh` ; `tools/cipher/android-check.sh` (dossier des classes) ; `tools/site/sync_public_repo.sh:48` (chemin compté) ; `tools/demo/make-media.py` (dossier `composeResources`) ; noms de tests dans `build_media.sh` et `build_guide_media.sh` s'ils changent.
- **Docs** : `AGENTS.md` (les 4 chemins `AppVersion.*.kt`, chemin de `strings.xml`, nouvelle section « carte des modules et règle des dépendances »), `README.md`, `tools/gemini/common.md`, nouveau `docs/ARCHITECTURE.md` (table ci-dessus). Les briefs et rapports datés ne sont pas réécrits.

## Vérification

À chaque module sorti :

- compilation des 5 cibles : `:composeApp:compileKotlinDesktop`, `:composeApp:compileTestKotlinDesktop`, `:androidApp:compileDebugKotlin`, `:composeApp:compileKotlinIosSimulatorArm64`, `:composeApp:compileKotlinWasmJs` ;
- tests du module déplacé (`:<module>:desktopTest`) et tests d'app qui s'en servent.

À la fin de chaque étape :

- suite desktop complète, une fois (changement d'infrastructure partagée) ;
- `tools/self-test.sh` : 30 contrôles verts et `Drive sign-in parts: set up in this build`.

À la fin (étape 6) :

- captures showcase et guide identiques pixel à pixel aux références ;
- dernier schéma Room identique ; test doré des noms de sérialisation vert ;
- `:androidApp:assembleRelease` (R8) installé et ouvert sur l'émulateur ; `:composeApp:wasmJsBrowserDistribution` ; `:composeApp:linkDebugFrameworkIosSimulatorArm64` ;
- installeurs par `./tools/release.sh` avec version incrémentée aux 7 endroits (AGENTS.md §2), `.app` installée dans `/Applications` seulement. Pas de publication sur le site : rien de visible ne change.

**Mesures** (avant, puis après chaque étape, consignées dans `docs/perf/build-times.md`, deuxième passage retenu) :

1. sans changement : `:composeApp:compileKotlinDesktop` ;
2. corps d'une fonction privée modifié dans un écran d'agenda ;
3. fonction publique ajoutée dans le parser Notee, avec compilation des tests ;
4. modification + un test du parser (`--tests`).

## Limites à connaître

- Modifier un fichier de `:feature:pane` (34 000 lignes) recompile toujours dans ce module ; le gain est que le reste n'est plus touché. Si les mesures le justifient, sa scission (contrat du pane sous les rendus de blocs) est une suite possible, hors de ce plan.
- `:core:designsystem` dépend de `:core:database` (le thème lit des entités de préférences) : dette notée dans `docs/ARCHITECTURE.md`, non corrigée ici pour ne rien changer au comportement.
- La première mise à jour publiée après le découpage aura un delta complet (tous les jars changent de nom ou de contenu).
- Le cache de configuration Gradle n'est pas activé par ce plan ; à mesurer séparément à l'étape 6.
