# Agenda hebdomadaire Noteelus (vue B1 + Liste)

**Statut : spécification validée sur maquette interactive (12 décembre 2026).**  
**Objectif :** proposer dans Noteelus un agenda hebdomadaire calme, lisible sur Desktop et Mobile, combinant :
1. des **magnets réutilisables** pour rythmer la semaine en un geste,
2. des **tâches simples** par jour et pour la semaine (avec report en 1 clic),
3. un lien léger vers les **notes Noteelus** (notes épinglées + lien direct sur un jour ou un rendez-vous),
4. une **synchronisation bidirectionnelle avec Google Agenda**, liée au compte Google de chaque Espace.

---

## 1. Ancrage dans Noteelus & Multi-Espaces

### 1.1 Un nouveau lieu (`isAPlace = true`) : `Agenda`
À l’image de `Fichiers` (`FilesEntry.kt`), l’Agenda est un **lieu** de l’application, et non une action sur la note ouverte :
- **Desktop (`DesktopActionBar` & `DesktopPureTopBar`) :**
  - Icône `Agenda` dans la capsule inférieure « Lieux » de `DesktopActionBar` (avec `Fichiers`, au-dessus de la pastille d’Espace) et dans `DesktopPureTopBar`.
  - Nouvelle action `ActionBarAction.OpenAgenda`, nouvelle icône vectorielle `AgendaEntrySign` (style ligne Tabler cohérent avec `FilesEntrySign`, vérifiée unique dans le pack d’icônes) et nouveau raccourci clavier `KeyShortcut.AGENDA` (sans collision avec `KeyShortcut.FILES` ni `Cmd+Shift+L` du Trousseau).
- **Mobile (`MobileTwoPaneLayout`) :**
  - Icône `Agenda` dans l’en-tête du tiroir à côté de `Fichiers` et de l’engrenage `Réglages` (cible tactile ≥ `44.dp`).
  - Quand le lieu `Agenda` est actif sur mobile, le bouton d’inversion (`Transfer`) de `MobileActionBar` bascule rapidement entre la vue **Jour** et la vue **Semaine** ; le grip principal continue d’ouvrir le tiroir.
- **Refactorisation prérequis codebase (Lot A2) :**
  - `FilesEntry.kt` utilise actuellement `actionStateItems.firstOrNull { it.isAPlace }` : généraliser pour identifier explicitement chaque lieu (`placeKind` ou action cible) afin d’afficher `Agenda` et `Fichiers` côte à côte.
  - `DesktopActionBar.kt` associe actuellement `KeyShortcut.FILES.keysName()` à tout item `isAPlace` : lire le raccourci directement depuis `ActionStateItem`.

### 1.2 Filtrage par Espace & thème dynamique
- **Espace actif par défaut :** l’Agenda filtre sur `activeSpaceId` et hérite de son `AccentColor` dynamique (`Notee.colors.accent`).
- **Basculeur rapide `Espace actif | Tous les espaces` :** dans l’en-tête de l’Agenda, l’utilisateur peut afficher tous ses Espaces ensemble. En mode `Tous`, chaque rendez-vous, tâche, magnet et note épinglée affiche une micro-pastille colorée (`6.dp`) identifiant son Espace.

---

## 2. Architecture visuelle retenue : B1 (`5+2 | 7j | Liste`) & Mobile

La direction retenue privilégie une lecture chronologique pleine largeur, sans panneau latéral permanent qui comprimerait les colonnes, dans les palettes authentiques de Noteelus (`IslandWhite`/`SnowWhite` en clair ; `Graphite`, `Ink` et `Moka` en sombre).

### 2.1 Desktop : 3 modes dans le sélecteur segmenté (`5+2 | 7j | Liste`)
- **En-tête unique :**
  - Titre `Semaine XX · début – fin` + pastille `Aujourd’hui`,
  - Sélecteur segmenté **`5+2 | 7j | Liste`** (persisté dans `DeviceSettings`),
  - Filtre d’Espace (`Espace actif | Tous`),
  - Navigation `◀ Cette sem. ▶`,
  - Indicateur discret de statut Google Agenda,
  - Bouton d’action primaire `+ Rendez-vous`.
- **Rail de magnets (1 ligne compacte sous l’en-tête, commun aux 3 modes) :**
  - Affiche la palette des magnets favoris de l’Espace + un bouton `+` pour créer/éditer ses magnets.
  - Pose en **glisser-déposer** sur n’importe quel jour (colonne ou ligne) **ou** en **clic pour armer → clic sur le jour**.

Les 3 modes d’affichage Desktop :
1. **`5+2` (par défaut) :**
   - 5 colonnes pleine hauteur (`Lun → Ven`) + `Sam` et `Dim` empilés dans la 6e colonne.
   - Bandeau bas **« Cette semaine »** repliable en 1 clic.
2. **`7j` :**
   - 7 colonnes égales sur toute la largeur du panneau + même bandeau bas « Cette semaine » repliable.
3. **`Liste` (inspiré de l’Option C, aussi utilisé comme repli responsive sous `840.dp`) :**
   - **À gauche (~60 %) :** 7 bandes horizontales (`Lun → Dim`) dans une carte Noteelus unifiée (`1.dp` de séparation) : badge jour à gauche, rendez-vous Google Agenda et tâches en long au centre (sans troncature), et **magnets alignés en colonne visuelle à droite**.
   - **À droite (~40 %, min `310.dp`) :** panneau **Focus** avec sélecteur `Focus · <Jour sélectionné> | Cette semaine` pour consulter/éditer le détail complet du jour ou la synthèse hebdomadaire.

### 2.2 Hiérarchie calme dans une journée
Dans chaque jour (colonnes `5+2` / `7j` et panneau Focus `Liste`), l’information suit toujours le même ordre clair :
1. **Temps fixé — Google Agenda (en haut) :** filet vertical `3.dp` aux couleurs du calendrier/Espace, horaire en `tabular-nums`, titre, lien optionnel `↗ Note` cliquable.
2. **Tâches du jour (au centre) :** case à cocher nette, point d’accent discret si prioritaire (`★` au survol), lien optionnel vers une note Noteelus.
3. **Magnets (ancrés en ligne d’horizon au pied de la colonne en `5+2`/`7j`, ou alignés à droite en `Liste`) :**
   - Jetons teintés doux (icône Tabler + libellé court + précision optionnelle type `18h · Escalade`).
   - Clic simple = marquer fait / à faire (`✓`).
   - Clic droit ou clic sur `···` (affiché au survol uniquement) = `NoteeMenu` contextuel :
     - `Préciser (heure / lieu)…`
     - `Répéter chaque semaine` (`L · M · M · J · V · S · D`)
     - `Promouvoir en événement Google Agenda`
     - `Retirer`

### 2.3 Bandeau « Cette semaine » (modes `5+2` et `7j`)
Repliable en 1 clic sur une ligne de résumé (`Cap · N tâche(s) · M notes`), il regroupe 3 zones horizontales calmes :
1. **Cap de la semaine :** objectif éditable en 1 ligne.
2. **À caser dans la semaine :** tâches sans jour fixe + bannière contextuelle **`Reporter N tâche(s) de sem. XX`** (1 clic pour rapatrier les tâches non cochées de la semaine précédente, ou `Ignorer`).
3. **Notes épinglées :** 1 à 3 raccourcis vers des notes réelles de l’Espace (ex. `Courses`, `Menus de la semaine`, `Prépa sprint Q4`) ouvrant directement la note au clic.

### 2.4 Mobile (Android & iOS)
- **En-tête compact :** pastille Espace + `Sem. XX` + sélecteur segmenté `Jour | Semaine`.
- **Vue `Jour` (défaut) :**
  - Ruban des 7 jours (`L M M J V S D`) avec micro-points d’activité (RDV + magnets).
  - 3 cartes dans la même hiérarchie (**Google Agenda → À faire aujourd’hui → Magnets du jour**).
  - **Rail horizontal de magnets en 1 tap** juste au-dessus de `MobileActionBar` pour poser un magnet sur le jour sélectionné sans glisser-déposer.
- **Vue `Semaine` :**
  - Regroupe `Cap de la semaine`, `Reporter`, `À faire cette semaine`, `Notes épinglées`, suivi de l’aperçu cliquable des 7 jours (équivalent mobile du mode `Liste`).

---

## 3. Modèle de données Room 3 (`v18 -> v19`) & `DeviceSettings`

Conformément à l’invariant v10+ (`AGENTS.md`), le schéma passe de `version = 18` (`NoteeDatabase.kt`) à `version = 19` via une migration forward explicite **`MIGRATION_18_19`** dans `buildNoteeDatabase`. Aucune table existante n’est altérée ou vidée.

### 3.1 Nouvelles tables SQLite / Room
1. **`agenda_magnet_template`**
   - `uuid: String` (PK)
   - `spaceId: String` (indexé)
   - `label: String`
   - `iconKey: String`
   - `color: String` (nom `ContainerColor` / `AccentColor`)
   - `position: Int`
   - `defaultRecurrenceMask: Int` (bitmask `0..127`, Lun=1..Dim=64)
   - `updatedAt: Long`
   - `deletedAt: Long?`
   - *Seed paresseux :* 8 modèles de base (`Sport`, `Courses`, `Télétravail`, `Médecin`, `Lessive`, `Resto`, `Focus`, `Ménage`) créés à la première ouverture d’un Espace s’il n’en possède aucun.
2. **`agenda_magnet_instance`**
   - `uuid: String` (PK)
   - `spaceId: String` (indexé)
   - `templateUuid: String`
   - `dateIso: String` (`YYYY-MM-DD`, indexé avec `spaceId`)
   - `detail: String`
   - `done: Boolean`
   - `recurrenceMask: Int`
   - `promotedGoogleEventId: String?`
   - `position: Int`
   - `updatedAt: Long`
   - `deletedAt: Long?`
3. **`agenda_task`**
   - `uuid: String` (PK)
   - `spaceId: String` (indexé)
   - `dateIso: String?` (non-null pour une tâche datée sur un jour)
   - `weekIso: String?` (ex. `2026-W50` pour une tâche « Cette semaine » sans jour fixe)
   - `title: String`
   - `done: Boolean`
   - `priority: Boolean`
   - `linkedNoteUuid: String?`
   - `position: Int`
   - `updatedAt: Long`
   - `deletedAt: Long?`
4. **`agenda_week_meta`**
   - Clé primaire composite `(spaceId, weekIso)`
   - `goalText: String`
   - `rolloverDismissed: Boolean`
   - `updatedAt: Long`
5. **`agenda_pinned_note`**
   - `uuid: String` (PK)
   - `spaceId: String` (indexé)
   - `noteUuid: String`
   - `position: Int`
   - `updatedAt: Long`
   - `deletedAt: Long?`
6. **`agenda_calendar_event_cache`** *(cache local uniquement, non poussé sur Drive)*
   - Clé primaire composite `(accountEmail, calendarId, eventId)`
   - `spaceId: String` (indexé)
   - `title: String`
   - `startEpochMs: Long`
   - `endEpochMs: Long`
   - `allDay: Boolean`
   - `timeZone: String`
   - `colorHex: String?`
   - `location: String?`
   - `etag: String?`
   - `dirtyOp: String?` (`null` | `"UPSERT"` | `"DELETE"` pour file hors-ligne)
   - `updatedAt: Long`
7. **`agenda_event_note_link`** *(synchronisé sur Drive)*
   - `uuid: String` (PK)
   - `spaceId: String` (indexé)
   - `calendarId: String`
   - `eventId: String`
   - `noteUuid: String`
   - `updatedAt: Long`
   - `deletedAt: Long?`

### 3.2 Préférences locales (`DeviceSettings`, hors schéma DB)
- `agenda.desktop.view_mode`: `"5+2"` | `"7j"` | `"list"` (défaut `"5+2"`)
- `agenda.desktop.strip_open`: `Boolean` (défaut `true`)
- `agenda.scope_all_spaces`: `Boolean` (défaut `false`)
- `agenda.selected_calendars.<accountEmail>`: liste sérialisée des `calendarId` actifs

---

## 4. Synchronisation Google Drive (données Noteelus)

Les magnets, tâches, objectifs de semaine, notes épinglées et liens note ↔ événement appartiennent exclusivement à Noteelus : ils ne polluent jamais Google Agenda et sont synchronisés par Espace via `MultiAccountDriveSync`.

- **Fichier distant :** `Noteelus/<Space>/agenda.json` avec `appProperties["kind"] = "agenda"` et `schemaVersion = 1`.
- **Contenu :** `templates`, `magnetInstances`, `tasks`, `weekMetas`, `pinnedNotes`, `eventNoteLinks`.
- **Fusion déterministe par élément (LWW sur `uuid`) :**
  - Lors d’une synchro montante/descendante, les deux ensembles sont fusionnés élément par élément selon `max(updatedAt)` (et `deletedAt` prioritaire à `updatedAt` égal) au lieu d’écraser tout le fichier ou d’ouvrir une modale de conflit bloquante si deux appareils posent chacun un magnet le même jour.
  - Les tombstones (`deletedAt != null`) sont purgés au bout de 90 jours.

---

## 5. Intégration Google Agenda (API v3 & OAuth incrémental)

Aujourd’hui (`docs/design/google-oauth-ids.md`, projet Google Cloud `noteelus` / `242726323767`), l’application ne demande que le scope non sensible `https://www.googleapis.com/auth/drive.file`.

- **OAuth incrémental obligatoire :**
  - La connexion Google Drive initiale reste strictement inchangée (`drive.file` seul).
  - Les scopes Google Agenda (`https://www.googleapis.com/auth/calendar.events` et `https://www.googleapis.com/auth/calendar.calendarlist.readonly`) ne sont demandés que lorsque l’utilisateur active **« Connecter Google Agenda »** dans `Réglages > Agenda` (par compte Google lié à un Espace).
- **Synchro lecture + écriture simple :**
  - Lecture incrémentale via `syncToken` sur une fenêtre glissante (`-4 semaines` à `+12 semaines`), choix des calendriers visibles par Espace.
  - Création, modification et suppression simple d’un rendez-vous (titre, date/heure ou journée entière, calendrier cible) via la file locale `dirtyOp` pour fonctionner hors-ligne et rejouer au retour réseau.
  - **Promotion d’un magnet :** l’action `Promouvoir en événement Google Agenda` ouvre la modale RDV pré-remplie (titre du magnet + précision) et crée l’événement dans Google Agenda.
- **Autonomie complète :** si Google Agenda n’est pas connecté (ou hors-ligne), toute la partie Noteelus (magnets, tâches, report, notes épinglées, synchro Drive) fonctionne normalement sans erreur bloquante.

---

## 6. Confidentialité, sécurité & règles Noteelus

- **Verrouillage (`AppLock`) :** l’écran Agenda est masqué sous l’écran de verrouillage comme le reste de l’application.
- **Conteneurs Trousseau (`isKeychain = true`) & conteneurs chiffrés :**
  - Les notes d’un conteneur Trousseau ne sont jamais proposées dans le sélecteur de notes épinglées ou de liens d’agenda.
  - Une note épinglée provenant d’un conteneur chiffré actuellement verrouillé masque son titre/aperçu (`Note chiffrée`) tant que le conteneur n’est pas déverrouillé.
- **Strings & accessibilité :** parité stricte `values/strings.xml` / `values-fr-rFR/strings.xml`, appels via `com.melanoxy.noteelus.utils.getString` hors `@Composable`, `stringResource(...)` ou `null` pour `contentDescription`.

---

## 7. Découpage en lots d’implémentation

1. **Lot A1 — Socle données & domaine :**
   - `MIGRATION_18_19` (`NoteeDatabase` v19), entités/DAOs Room, `AgendaRepository`, matérialisation paresseuse des récurrences de magnets, logique de report de semaine.
   - Vérification : tests unitaires domaine + `NoteeDatabaseUpgradeTest` (v18 → v19).
2. **Lot A2 — UI Desktop (`5+2 | 7j | Liste`) & Mobile (`Jour | Semaine`) :**
   - Généralisation de `isAPlace` dans `DesktopActionBar`, `DesktopPureTopBar`, `FilesEntry.kt` et `MobileTwoPaneLayout`.
   - `AgendaScreen` complet (B1 + vue `Liste` à la Option C, glisser-déposer et clic magnets, modale gestion de magnets, bandeau `Cette semaine` repliable, sélecteur de note à épingler/lier).
   - Vérification : tests UI, `StringResourcesTest`, `ContentDescriptionsTest`, génération d’aperçus Light/Dark Desktop & Mobile (`docs/design/agenda/*.png`) pour validation visuelle avant release.
3. **Lot A3 — Synchro Google Drive (`agenda.json`) :**
   - Sérialisation/fusion LWW par `uuid` intégrée à `MultiAccountDriveSync`.
   - Vérification : tests multi-appareils sur fake Drive.
4. **Lot A4 — Google Agenda (OAuth incrémental & REST v3) :**
   - `CalendarAuth` (OAuth incrémental par compte d’Espace), `CalendarClient`, cache local `agenda_calendar_event_cache`, file hors-ligne `dirtyOp`, promotion de magnet, section `Réglages > Agenda`.
   - Vérification : tests sur fake Calendar API + vérification manuelle macOS & Android.
