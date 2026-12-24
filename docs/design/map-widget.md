# Widget Carte — `NoteeMap` (` ```map `, ` ```map-3d `, ` ```map-2d `)

Widget cartographique de voyage inspiré de Polarsteps, conçu dans l'esprit minimaliste et éditorial de Noteelus : 100 % hors-ligne par défaut, gratuit à vie (données **Natural Earth 50m / 10m** domaine public embarquées), rendu unifié Compose `Canvas` sur Desktop, Android, iOS et export PDF/PNG.

## Aperçus validés (Light & Dark)

- [3D Points — Light](map-widget/v2-1-3d-dots-light.png) · [3D Points — Dark Ink](map-widget/v2-2-3d-dots-dark.png)
- [2D Blueprint — Light](map-widget/v2-3-2d-blueprint-light.png) · [2D Blueprint — Dark Ink](map-widget/v2-4-2d-blueprint-dark.png)
- [2D Intercontinental + Recherche — Dark Graphite](map-widget/v2-5-2d-blueprint-world-dark.png) · [3D Filaire — Light](map-widget/v2-6-3d-wireframe-light.png)

## Syntaxe Markdown

Dans la continuité exacte de ` ```graph-line ` / ` ```graph-bar ` :

````markdown
```map-3d Japon & Corée 2026 {height=440 style=dots color=coral}
- Paris | 48.8566, 2.3522 | FR | 2026-04-01 | flight | Départ CDG | ![CDG](a1b2c3d4-0000-4000-8000-000000000001.jpg)
- Tokyo | 35.6762, 139.6503 | JP | 2026-04-02 | land | Yanaka & Shibuya
- Kyoto | 35.0116, 135.7681 | JP | 2026-04-07 | land | Fushimi Inari | ![Torii](a1b2c3d4-0000-4000-8000-000000000002.jpg)
```
````

- **Fence words** : `map` / `map-3d` (globe 3D) et `map-2d` (carte 2D Blueprint).
- **Réglages de la première ligne** : `{height=440 style=dots|wireframe color=orange|blue|gold|green|violet|pink|teal|red unit=km|mi timeline=on|off route=on|off visited=on|off graticule=on|off}`.
- **Tolérance de saisie manuelle** : une ligne simple `- Tokyo` sans coordonnées est automatiquement résolue via l'index local embarqué.
- **Pièces jointes** : les photos `![légende](uuid.ext)` dans un bloc ` ```map ` réutilisent le stockage local/chiffré de Noteelus et sont recensées par `attachmentNamesOf` (Drive, coffre chiffré, galerie des fichiers).

## Architecture technique

1. **Ressources embarquées (`composeResources/files/map/`)** :
   - `world_geo.bin` (~97 Ko) : 369 côtes extérieures Natural Earth 50m (précision 0.05°, zéro frontière interne parasite), 179 pays (ISO-A2, noms FR/EN, centroïdes, polygones de détection/teinte), et 3 690 points Fibonacci uniformes pré-calculés pour le globe 3D Points.
   - `places_index.bin` (1,53 Mo, 0,89 Mo une fois compressé dans l'app) : 66 395 lieux, écrits par `tools/map/build_places_index.py`. D'abord la première liste (7 467 villes et pays de Natural Earth, avec exonymes français et alias anglais), puis 58 928 villes, les plus peuplées d'abord : celles de plus de 5 000 habitants de GeoNames (CC BY 4.0) et les communes françaises de 2 000 habitants et plus de la liste officielle (geo.api.gouv.fr, Licence Ouverte 2.0). Une commune homonyme d'une plus grande porte son département : « Valence (Tarn-et-Garonne) ».
     - **La première liste ne change jamais** : les notes nomment ses villes sans coordonnées. Elle répond avant la seconde, mots entiers compris (« Washington » reste Washington, D.C.).
     - **Une ville de la seconde liste est toujours écrite avec `coords:` et `pays:`**, pour qu'un appareil pas encore à jour affiche l'étape.
     - Une photo ou un point posé à moins de 8 km d'une ville de la première liste prend son nom, sinon celui de la ville la plus proche.
2. **Couche domaine (`com.melanoxy.noteelus.notee`)** :
   - `NoteeMapFence.kt` : parseur tolérant, calcul de distances Haversine, durée en jours, pays traversés.
   - `NoteeMapSettings.kt` : lecture/réécriture minimale des réglages de fence et mutations d'étapes (ajout, édition, suppression, réordonnancement, ajout/retrait de photos) avec support natif d'*Annuler*.
   - `NoteeMapExif.kt` : parseur EXIF JPEG/TIFF pure Kotlin (`commonMain`) extrayant coordonnées GPS et date de prise de vue à l'import photo.
   - `NoteeMapWorldData.kt` & `NoteeMapPlaces.kt` : décodeurs binaires + recherche locale insensible aux accents + fallback géocodage en ligne gratuit **Photon OSM** via `NoteeApiFetcher`, seulement sur clic. Les lieux passent devant les rues, arrêts et commerces, et une recherche en échec se distingue d'une recherche sans résultat.
3. **UI (`ui/components/items/compositionViewItems/noteeMap/`)** :
   - **3D Globe** : rendu **Points** par défaut + **Filaire** en 2e style, sphère mate subtile, rotation fluide `yaw`/`pitch`, arcs géodésiques surélevés (avion) ou collés (terrestre/bateau), mise en teinte des pays visités.
   - **2D Blueprint** : côtes lissées quadratiques haute précision, grille architecturale adaptative avec repères `+` et coordonnées en marge, courbes fluides entre étapes, cadrage automatique intelligent + recentrage.
   - **Frise verticale éditoriale** : axe droit épuré (sans courbe zig-zag), dates discrètes à gauche, compteur monospace cumulé sur l'étape active, étiquettes numérotées `01 PARIS`, réordonnancement rapide `↑ ↓`.
   - **Fiche d'étape, popovers & plein écran** : fiche photo flottante ouvrant `LocalNoteeLargeViewer`, popover `+ Étape` (recherche hybride, placement manuel sur carte, import photo EXIF), panneau `Réglages` façon `NoteeGraphPanel`, et vue plein écran via `NoteeFullWindow`.
