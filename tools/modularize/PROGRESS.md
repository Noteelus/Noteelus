# Découpage de `composeApp` : journal de reprise

Le plan approuvé est dans `tools/modularize/PLAN.md`. Ce fichier dit où on en est. À lire en premier après toute coupure.

## Consignes de Mathieu (23 décembre 2026)

- Découpage complet, packages renommés selon les modules, tests unitaires avec leur module.
- « fait toutes les étapes sans mon accord, pose les questions maintenant ou jamais » : les étapes 0 à 6 s'enchaînent sans demander de feu vert. Aucune question n'est en attente.
- Si `main` reçoit des commits entre-temps : rebaser la branche de travail dessus avant de fusionner.
- Si un garde-fou de données ne peut pas rester vert : garder l'ancien nom tel quel plutôt que changer un comportement.

## Où travailler

- Worktree : `.claude/worktrees/modularize`, branche `worktree-modularize`, parti de `3668f4df4` (main du 23 décembre, version 1.0.279).
- `local.properties` y est copié (AGENTS.md §2).
- Fusion sur `main` et `git push origin main` à la fin de chaque étape verte.

## État

| Étape | État |
|---|---|
| 0 Préparation | en cours |
| 1 Fondations | à faire |
| 2 Données | à faire |
| 3 Widgets et whiteboard | à faire |
| 4 Noyau éditeur | à faire |
| 5 Features feuilles | à faire |
| 6 Finitions | à faire |

### Étape 0, détail

- [ ] Mesures de référence (`tools/modularize/measure.sh`, résultats dans `docs/perf/build-times.md`)
- [ ] Captures de référence (empreintes dans `tools/modularize/reference-captures.sha256`)
- [ ] Tests garde-fous : noms de sérialisation, noms stockés par Android, noms cités par le manifeste et ProGuard
- [ ] `RepoPaths` et tests qui lisent le dépôt par chemin relatif
- [ ] `build-logic` et `composeApp` converti aux conventions
- [ ] Vérification : 5 cibles, suite desktop, `tools/self-test.sh`
- [ ] Fusion sur `main`

### Modules (28)

À faire, dans l'ordre : `core:common`, `core:resources`, `core:database`, `core:crypto`, `core:designsystem` (thème + icônes), `core:filekit`, `core:notee`, `testing:fixtures`, `core:platform`, `data:notes`, `data:drive`, `data:lan`, `data:importing`, `data:search`, `data:agenda`, `data:keychain`, `data:mcp`, `data:update`, widgets vers `core:designsystem`, `feature:whiteboard`, `feature:pane`, `feature:shell`, `feature:editor`, `feature:explorer`, `feature:agenda`, `feature:settings`, `feature:keychain`, `feature:notesmap`, `feature:capture`, `feature:tiny`.

Faits : aucun.

## Repères

- Noms qui ne doivent jamais changer : `com.melanoxy.noteelus.data.keychain.autofill.NoteelusAutofillService`, `com.melanoxy.noteelus.data.drive.DriveSyncWorker`, `com.melanoxy.noteelus.data.agenda.AgendaReminderWorker` ; noms de sérialisation de `BoardColor`, `BoardElement`, `LanMessage` ; JSON du dernier schéma Room.
- `tools/modularize/analysis/` : scripts bruts de la session de planification (graphe de dépendances par fichier, carte candidate `v1.json`). Ils lisent encore `composeApp/src` seul et des chemins du scratchpad : à réécrire en un outil unique au début de l'étape 1.
- Brouillon concurrent à surveiller : branche `shared-platform-sources-draft` (source sets JVM et Skia partagés, touche `composeApp/build.gradle.kts`).

## Dernière commande verte

Aucune encore.
