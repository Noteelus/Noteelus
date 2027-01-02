# Recherche sémantique et visuelle

Retrouvez vos notes, documents PDF, photos, vidéos, enregistrements vocaux et éléments copiés d'après leur sens sur macOS, Windows et Linux, même lorsque vous n'avez plus les mots exacts en tête.

Tout s'exécute localement sur votre ordinateur grâce au modèle ouvert **EmbeddingGemma 2 (Q4, licence Apache 2.0)** sur ONNX Runtime. Aucune donnée n'est envoyée vers un service d'IA externe, et la fonction reste inactive tant que vous ne l'activez pas.

::media{light="/assets/guide/guide-semantic-search.jpg?v=3" dark="/assets/guide/guide-semantic-search-dark.jpg?v=3" alt="Réglages de la Recherche sémantique dans Noteelus montrant les packs Texte, Vision et Audio, la synchronisation d'index Google Drive, la Recherche rapide hybride avec badges Sémantique et Visuel et la Carte des notes interactive." caption="Activez la recherche sémantique dans Réglages → Inférence locale, téléchargez les packs utiles et explorez vos notes liées dans DeepSearch et la Carte des notes sur ordinateur et téléphone."}

## 1. Activer et télécharger les packs

1. Ouvrez **Réglages → Inférence locale** sur ordinateur.
2. Activez **Activer la recherche sémantique**.
3. Choisissez les packs à télécharger à la demande :
   - **Texte et documents (~206 Mo)** : indexe vos notes, tableaux blancs, cartes `:::webclip`, blocs de code, PDF page par page, fichiers bureautiques (DOCX, XLSX, PPTX, ODT, ODS, ODP), RTF, Markdown, fichiers de code source, la recherche MCP et les textes du presse-papiers.
   - **Vision (+109 Mo, en option)** : indexe photos, GIF, images clés des vidéos, captures du presse-papiers et PDF numérisés (3 premières pages) pour les retrouver par description sans légende manuelle.
   - **Audio (+189 Mo, en option)** : indexe les notes vocales et fichiers audio par le sens.

Chaque fichier téléchargé est vérifié par empreinte SHA-256. Lorsqu'une version plus récente du modèle est disponible, une bannière vous propose de mettre à jour ou de reporter.

Pour libérer la mémoire vive au repos, le moteur se décharge automatiquement après 5 minutes d'inactivité (0 Mo en RAM).

## 2. Où fonctionne la recherche sémantique

Une fois activée, la recherche par le sens complète la recherche par mots-clés sur six surfaces :

- **Recherche rapide (`⌘P` / `Ctrl+P`) et Explorateur** : les résultats exacts apparaissent instantanément, puis les notes et médias proches par le sens s'ajoutent avec un badge **Sémantique**, **Visuel** ou **Audio**. Les PDF correspondants affichent un badge de page (`p.N`) et s'ouvrent directement à cette page. Associée au pack [IA locale](/guide/local-ai/), la recherche sémantique active aussi **Poser une question à mes notes** dans `⌘P` / `Ctrl+P`.
- **Carte des notes (`⇧⌘G` / `Ctrl+Shift+G`)** : ouvrez l'icône de carte dans la barre latérale pour explorer vos notes et documents indexés sous forme de carte topographique en courbes de niveau, avec étiquettes de groupes, liens `::note`, vue radar Locale autour d'une note sélectionnée, concepts clés, notes les plus proches et blocs vectorisés.
- **Bibliothèque Médias** : ouvrez la galerie **Médias** depuis la barre d'outils ou la barre latérale et décrivez le sujet d'une photo, d'une vidéo, d'un son ou d'un document PDF, ou choisissez un fichier, puis **Filtrer** et **Voir les similaires** ou **Exclure les similaires**.
- **Bibliothèque BD** : indexez vos séries et albums seuls par histoire, thème et style de dessin (avec option pour inclure des planches intérieures) afin d'alimenter les recommandations **Dans le même esprit** et la recherche sémantique. Les vecteurs sont synchronisés en version compressée (`comic-semantic-index.nidx`) via Google Drive.
- **Historique du presse-papiers (Maccy)** : recherchez par idée dans vos textes et captures copiés depuis la palette bureau (les vecteurs restent uniquement en local dans `clipboard-history/vectors.bin`, jamais sur Drive, et sont purgés dès la suppression d'un élément).
- **Assistants IA (MCP)** : lorsque le serveur MCP local est activé, `search_notes` accepte les modes `hybrid` (par défaut), `lexical` et `semantic` avec les métadonnées `modality` et `page` pour les PDF, aux côtés de `find_similar_notes` et `search_attachments`.

## 3. Explorer la Carte des notes

::media{light="/assets/guide/guide-notes-map.jpg?v=3" dark="/assets/guide/guide-notes-map-dark.jpg?v=3" alt="Carte des notes interactive dans Noteelus affichant les courbes de niveau topographiques, liens sémantiques, liens ::note, documents et médias indexés et l'inspecteur en verre flottant avec concepts clés, notes les plus proches, empreinte vecteur 256D et blocs vectorisés." caption="Ouvrez la Carte des notes depuis la barre latérale ou via ⇧⌘G / Ctrl+Shift+G pour explorer vos groupes sémantiques topographiques, liens et passages vectorisés."}

- **Ouvrir la carte** : cliquez sur l'icône carte dans la barre latérale ou utilisez `⇧⌘G` (`Ctrl+Shift+G` sous Windows et Linux).
- **Vues Tout et Locale** : basculez entre **Tout** (une carte topographique en courbes d'altitude regroupant vos thèmes sémantiques, liens `::note` et nœuds document, média ou non indexés, filtrables par Espace ou seuil de similarité) et **Local** (anneaux concentriques de proximité centrés sur la note sélectionnée). Sur téléphone, l'en-tête compact sur deux lignes garde Recherche, Espaces et Filtres accessibles en mode portrait.
- **Inspecteur flottant** : cliquez sur un nœud pour voir ses concepts clés, ses notes les plus proches avec pourcentage de similarité, l'empreinte vecteur 256D et ses blocs vectorisés, puis ouvrir la note ou passer en vue Locale.
- **Réindexation automatique** : chaque modification de note met à jour ses vecteurs en arrière-plan. Vous pouvez aussi relancer une réindexation manuelle depuis la jauge de couverture en haut à gauche de la carte ou dans **Réglages → Inférence locale**.

## 4. Téléphone et synchronisation Google Drive

Votre téléphone ne télécharge aucun modèle et n'exécute aucun calcul d'IA en local. Activez simplement **Synchroniser l'index via Google Drive** sur ordinateur :

- Votre ordinateur calcule des vecteurs quantifiés compacts (256 dimensions, `int8`) et les synchronise en version compressée via votre Google Drive (`semantic-index.nidx`).
- Android et iOS utilisent directement cet index synchronisé pour afficher la **Carte des notes** sur téléphone, sans téléchargement de modèle ni calcul local.
- Sur le même réseau Wi-Fi, vous pouvez aussi activer le **relais LAN de vectorisation des requêtes** authentifié (facultatif) afin que votre téléphone envoie ses requêtes de recherche au moteur local de votre ordinateur.

## 5. Confidentialité, coffres verrouillés et Trousseau

- **Traitement 100 % local** : textes, images et pistes audio restent sur votre ordinateur sans appel API externe.
- **Dossiers chiffrés** : dans un coffre déverrouillé, les vecteurs sont scellés en AES-GCM avant stockage et synchronisation (`sealed-semantic-index.nidx`), et l'audio chiffré est décodé uniquement en mémoire sans fichier temporaire sur disque.
- **Exclusion stricte** : les coffres verrouillés restent invisibles et le **Trousseau** (mots de passe, codes 2FA, cartes) n'est jamais indexé. L'indexation se met aussi en pause lorsque **Verrouiller l'app** est actif.

> [!tip] Facile à désactiver ou nettoyer
> Vous pouvez couper la recherche sémantique ou supprimer les packs Vision, Audio ou Texte à tout moment depuis **Réglages → Inférence locale** sans toucher à aucune note.
