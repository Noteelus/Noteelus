# Recherche sémantique et visuelle

Retrouvez vos notes, documents PDF, photos, vidéos, enregistrements vocaux et éléments copiés d'après leur sens sur macOS et Windows, même lorsque vous n'avez plus les mots exacts en tête.

Tout s'exécute localement sur votre ordinateur grâce au modèle ouvert **EmbeddingGemma 2 (Q4, licence Apache 2.0)** sur ONNX Runtime. Aucune donnée n'est envoyée vers un service d'IA externe, et la fonction reste inactive tant que vous ne l'activez pas.

::media{light="/assets/guide/guide-semantic-search.jpg?v=2" dark="/assets/guide/guide-semantic-search-dark.jpg?v=2" alt="Réglages de la Recherche sémantique dans Noteelus montrant les packs Texte, Vision et Audio, la synchronisation d'index Google Drive, la Recherche rapide hybride avec badges Sémantique et Visuel et la Carte des notes interactive." caption="Activez la recherche sémantique dans Réglages -> Recherche sémantique, téléchargez les packs utiles et explorez vos notes liées dans DeepSearch et la Carte des notes sur ordinateur et téléphone."}

## 1. Activer et télécharger les packs

1. Ouvrez **Réglages → Recherche sémantique** sur ordinateur.
2. Activez **Activer la recherche sémantique**.
3. Choisissez les packs à télécharger à la demande :
   - **Texte et documents (~206 Mo)** : indexe vos notes, blocs de code, pièces jointes texte (PDF, DOCX, ODT, RTF, Markdown), la recherche MCP et les textes du presse-papiers.
   - **Vision (+109 Mo, en option)** : indexe photos, GIF, images clés des vidéos et captures du presse-papiers pour les retrouver par description sans légende manuelle.
   - **Audio (+189 Mo, en option)** : indexe les notes vocales et fichiers audio par le sens.

Chaque fichier téléchargé est vérifié par empreinte SHA-256. Lorsqu'une version plus récente du modèle est disponible, une bannière vous propose de mettre à jour ou de reporter.

Pour libérer la mémoire vive au repos, le moteur se décharge automatiquement après 5 minutes d'inactivité (0 Mo en RAM).

## 2. Où fonctionne la recherche sémantique

Une fois activée, la recherche par le sens complète la recherche par mots-clés sur cinq surfaces :

- **Recherche rapide (`⌘P` / `Ctrl+P`) et Explorateur** : les résultats exacts apparaissent instantanément, puis les notes et médias proches par le sens s'ajoutent avec un badge **Sémantique**, **Visuel** ou **Audio**.
- **Carte des notes (`⇧⌘G` / `Ctrl+Shift+G`)** : ouvrez l'icône de carte dans la barre latérale pour explorer vos notes indexées sous forme de constellation 2D, avec nébuleuses thématiques, liens `::note`, vue radar Locale autour d'une note sélectionnée, concepts clés, notes les plus proches et blocs vectorisés.
- **Bibliothèque Fichiers** : ouvrez la galerie des fichiers et décrivez le sujet d'une photo, d'une vidéo, d'un son ou d'un document PDF pour le retrouver sans connaître son nom de fichier.
- **Historique du presse-papiers (Maccy)** : recherchez par idée dans vos textes et captures copiés depuis la palette bureau (les vecteurs restent uniquement en local dans `clipboard-history/vectors.bin`, jamais sur Drive, et sont purgés dès la suppression d'un élément).
- **Assistants IA (MCP)** : lorsque le serveur MCP local est activé, l'outil `search_notes` accepte les modes `hybrid` (par défaut), `lexical` et `semantic`.

## 3. Explorer la Carte des notes

::media{light="/assets/guide/guide-notes-map.jpg?v=2" dark="/assets/guide/guide-notes-map-dark.jpg?v=2" alt="Carte des notes interactive dans Noteelus affichant les nébuleuses thématiques, liens sémantiques, liens ::note, médias indexés et l'inspecteur en verre flottant avec concepts clés, notes les plus proches, empreinte vecteur 256D et blocs vectorisés." caption="Ouvrez la Carte des notes depuis la barre latérale ou via ⇧⌘G / Ctrl+Shift+G pour explorer vos clusters sémantiques, liens et passages vectorisés."}

- **Ouvrir la carte** : cliquez sur l'icône carte dans la barre latérale ou utilisez `⇧⌘G` (`Ctrl+Shift+G` sous Windows et Linux).
- **Vues Tout et Locale** : basculez entre **Tout** (la constellation 2D complète avec nébuleuses par thème, liens sémantiques, liens explicites `::note`, médias joints et filtres par Espace ou seuil de similarité) et **Local** (anneaux concentriques de proximité centrés sur la note sélectionnée).
- **Inspecteur flottant** : cliquez sur un nœud pour voir ses concepts clés, ses notes les plus proches avec pourcentage de similarité, l'empreinte vecteur 256D et ses blocs vectorisés, puis ouvrir la note ou passer en vue Locale.
- **Réindexation automatique** : chaque modification de note met à jour ses vecteurs en arrière-plan. Vous pouvez aussi relancer une réindexation manuelle depuis la jauge de couverture en haut à gauche de la carte ou dans **Réglages → Recherche sémantique**.

## 4. Téléphone et synchronisation Google Drive

Votre téléphone ne télécharge aucun modèle et n'exécute aucun calcul d'IA en local. Activez simplement **Synchroniser l'index via Google Drive** sur ordinateur :

- Votre ordinateur calcule des vecteurs quantifiés compacts (256 dimensions, `int8`) et les synchronise via votre Google Drive (`semantic-index.nidx`).
- Android et iOS utilisent directement cet index synchronisé pour afficher la **Carte des notes** sur téléphone, sans téléchargement de modèle ni calcul local.

## 5. Confidentialité, coffres verrouillés et Trousseau

- **Traitement 100 % local** : textes, images et pistes audio restent sur votre ordinateur sans appel API externe.
- **Dossiers chiffrés** : dans un coffre déverrouillé, les vecteurs sont scellés en AES-GCM avant stockage et synchronisation (`sealed-semantic-index.nidx`), et l'audio chiffré est décodé uniquement en mémoire sans fichier temporaire sur disque.
- **Exclusion stricte** : les coffres verrouillés restent invisibles et le **Trousseau** (mots de passe, codes 2FA, cartes) n'est jamais indexé. L'indexation se met aussi en pause lorsque **Verrouiller l'app** est actif.

> [!tip] Facile à désactiver ou nettoyer
> Vous pouvez couper la recherche sémantique ou supprimer les packs Vision, Audio ou Texte à tout moment depuis **Réglages → Recherche sémantique** sans toucher à aucune note.
