<p align="center">
  <a href="https://noteelus.github.io/?lang=fr"><img src="assets/readme-hero.jpg" width="960" alt="Noteelus — Écrivez en texte brut, voyez-le prendre vie. Vue scindée avec Espaces, éditeur Markdown, formules, graphiques et conteneur chiffré."></a>
</p>

<p align="center">
  <a href="https://noteelus.github.io/download/?lang=fr"><b>Télécharger pour Mac, Windows &amp; Android</b></a> ·
  <a href="https://github.com/noteelus/noteelus.github.io/releases/latest"><b>GitHub Releases</b></a><br>
  <sub>Gratuit, local-first, sans compte ni traceur. <a href="https://noteelus.github.io/?lang=fr">noteelus.github.io</a> · <a href="README.md">English</a></sub>
</p>

<p align="center">
  Des notes Markdown en texte brut enrichies de formules dynamiques, graphiques, cartes de voyage 3D/2D hors-ligne et coffres chiffrés côté client — conçu en Kotlin Multiplatform pour macOS, Windows, Android (et bientôt iOS).
</p>

---

## Pourquoi Noteelus

Je voulais un espace rapide et apaisé pour tout ce que j'écris — carnets de voyage avec de vraies cartes, budgets avec formules automatiques, suivis de projet et notes sensibles — sans payer d'abonnement mensuel ni confier mes écrits à un serveur tiers.

Trop d'outils imposent un choix entre des plugins fragiles, l'enfermement cloud ou une application mobile au rabais. Noteelus repose sur un cœur unique Kotlin Multiplatform : syntaxe Markdown claire sur votre appareil, rendu instantané côte à côte, et synchronisation optionnelle directement via votre propre Google Drive.

## En images

<p align="center">
  <img src="assets/gifs/spaces.gif" width="960" alt="Changement entre les Espaces Personnel, Travail et Voyages dans Noteelus — mise à jour de l'arborescence, de l'accent et de la note ouverte.">
</p>

<table>
  <tr>
    <td width="50%">
      <img src="assets/gifs/split-live.gif" alt="Vue scindée en direct : édition Markdown avec recalcul immédiat des tableaux, formules et graphiques"><br>
      <b>Vue scindée en direct, formules &amp; graphiques.</b> Tapez le Markdown à gauche : les tableaux calculent, les champs <code>::var</code> réagissent et les graphiques se redessinent à droite.
    </td>
    <td width="50%">
      <img src="assets/gifs/maps.gif" alt="Globe 3D en points et carte architecturale Blueprint 2D générés hors-ligne dans une note"><br>
      <b>Cartes de voyage 3D &amp; 2D hors-ligne.</b> Tracez vos étapes sur un globe 3D ou une carte Blueprint 2D grâce aux côtes Natural Earth et 7 467 lieux embarqués.
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="assets/comp-vault.jpg" alt="Thème sombre Graphite avec conteneur chiffré verrouillé et boîte de déverrouillage"><br>
      <b>Conteneurs chiffrés.</b> Verrouillez un conteneur avec son mot de passe et sa clé de secours unique : titres, textes et pièces jointes restent chiffrés localement et sur Drive.
    </td>
    <td width="50%">
      <img src="assets/comp-files-gallery.jpg" alt="Galerie unifiée des fichiers regroupant images, GIF, vidéos, sons et PDF avec filtres"><br>
      <b>Galerie unifiée des fichiers.</b> Images, GIF, vidéos, sons et PDF rassemblés au même endroit — filtrez par type et réutilisez sans dupliquer.
    </td>
  </tr>
</table>

<p align="center"><sub>Pour voir les vidéos fluides et les captures haute définition : <a href="https://noteelus.github.io/?lang=fr">noteelus.github.io</a>.</sub></p>

## Fonctionnalités

| Fonction | Détails |
|---|---|
| **Espaces (Spaces)** | Séparez **Personnel**, **Travail** et **Voyages** avec chacun son arborescence, sa couleur d'accent et son compte Google Drive optionnel. |
| **Markdown programmable** | Markdown standard + champs `::var`, formules de tableau (`=sum(...)`, `=prévu - dépensé`), pastilles colorées (`{bg=red}`) et variables inter-notes. |
| **Graphiques intégrés** | Blocs ` ```graph `, ` ```graph-bar ` et ` ```graph-pie ` branchés sur vos tableaux, recalculés à la frappe. |
| **Cartes 3D & 2D hors-ligne** | Globe 3D en trame de points/filaire (`map-3d`) et carte Blueprint 2D (`map-2d`), lecture EXIF GPS des photos et planche imprimable. |
| **Conteneurs chiffrés** | Chiffrement authentifié côté client par conteneur avec mot de passe dédié et clé de secours affichée une seule fois. |
| **Galerie unifiée des fichiers** | Joignez photos, GIF, vidéos, mémos vocaux et PDF ; retrouvez dans quelles notes ils apparaissent et réutilisez-les sans copie. |
| **Édition directe** | Déplacez les blocs à la poignée, cochez les cases, pliez les sections et modifiez les cellules directement dans le panneau rendu. |
| **Exports & Sauvegardes** | Export **`.md`**, **`.png`**, **`.pdf`**, archives **`.zip`** de dossiers ou d'Espaces, et sauvegarde locale quotidienne automatique. |
| **Quatre thèmes** | Mode **Clair** + trois palettes sombres calibrées (**Graphite**, **Ink**, **Moka**) et cinq accents. |
| **Bilingue** | Interface complète en **Français** et **English**, bascule instantanée dans les Réglages. |

## Vie privée & connexions réseau

Noteelus n'a **ni compte Noteelus, ni serveur Noteelus, ni traceur, ni télémétrie**. Tout fonctionne 100 % hors-ligne par défaut.

| Connexion | Quand ? | Rôle |
|---|---|---|
| **Aucune** | Usage hors-ligne normal | Notes, formules, graphiques, cartes, exports et coffres chiffrés tournent intégralement sur votre appareil. |
| **Google Drive (`drive.file`)** | Uniquement si vous connectez Google dans *Réglages → Google Drive* | Synchronise uniquement le dossier `Noteelus` créé par l'app. Les conteneurs chiffrés partent scellés de votre appareil. |
| **Photon (OpenStreetMap)** | Uniquement lors d'une recherche manuelle en ligne dans une carte | Résout un lieu absent des 7 467 villes embarquées. |
| **Blocs `::api` personnels** | Uniquement si vous écrivez un appel d'API dans une note | Interroge l'URL que vous avez choisie depuis votre appareil. |

Liens légaux : [Politique de confidentialité](https://noteelus.github.io/privacy.html) · [Conditions d'utilisation](https://noteelus.github.io/terms.html)

## Signaler un bug

- [Ouvrir une issue GitHub](https://github.com/noteelus/noteelus.github.io/issues)
- Email : [noteelus-support@googlegroups.com](mailto:noteelus-support@googlegroups.com)
- Licences open-source : [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)
