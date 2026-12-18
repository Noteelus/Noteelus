# Recherche sémantique locale & multimodale (EmbeddingGemma 2)

Noteelus intègre une recherche sémantique locale et optionnelle basée sur **EmbeddingGemma 2 (Q4, Apache 2.0)** via **ONNX Runtime 1.23.2** sur Desktop, avec synchronisation d'index chiffré/compressé sur Google Drive pour **Android et iOS (sans runtime ML ni téléchargement de modèle sur mobile)** et relais LAN optionnel pour les requêtes mobiles.

---

## 1. Principes d'architecture

1. **Opt-in et modulaire sur Desktop :** Aucun poids de modèle n'est inclus dans l'installeur. L'utilisateur active la fonctionnalité dans *Réglages → Recherche sémantique* et télécharge à la demande :
   - **Pack Texte & documents (~206 Mo)** : `tokenizer.json`, `model_q4.onnx` + `model_q4.onnx_data` et configs Hugging Face (`onnx-community/embeddinggemma-2-ONNX`).
   - **Pack Vision (~109 Mo, optionnel)** : `vision_encoder_q4.onnx` + `.onnx_data` pour indexer images, GIFs, posters/keyframes vidéo, PDF scannés (fallback PDFBox → Vision) et captures Maccy.
   - **Pack Audio (~189 Mo, optionnel)** : `audio_encoder_q4.onnx` + `.onnx_data` pour indexer les notes vocales et sons (`16 kHz` mono, 128 filtres Mel HTK).
2. **Sécurité & Vérification des téléchargements :**
   - Manifeste hébergé sur `https://noteelus.github.io/models.json` (`site/models.json`) avec liste blanche de domaines (`huggingface.co/onnx-community/embeddinggemma-2-ONNX/resolve/` et `github.com/Noteelus/noteelus.github.io/releases/download/`), refus du path traversal, vérification stricte de taille et SHA-256 avant renommage atomique `.part`.
   - Mises à jour du modèle : vérification périodique (24 h) + bannière « Mettre à jour » / « Plus tard », et réindexation automatique si l'utilisateur accepte.
3. **Concurrence, latence et budget mémoire au repos nul (0 Mo) :**
   - Sessions ONNX Runtime (`OrtSession`) chargées paresseusement et protégées par des mutex **séparés** (`textMutex`, `visionMutex`, `audioMutex`, jamais imbriqués) + priorité interactive (`embedQuery`) afin qu'une indexation image/audio de fond ne bloque jamais une recherche utilisateur `⌘P`.
   - Cache binaire `tokenizer.json.nbt` (validé par taille + mtime) accélérant drastiquement le réveil après veille ; déchargement automatique des encodeurs média après 20 s / fin d'indexation et du backbone texte après **5 minutes d'inactivité**.
   - Parallélisme CPU adapté (`<= 6` threads texte, `<= 8` threads + CPU arena pour Vision/Audio).
4. **Représentation vectorielle compacte (Matryoshka 256D `int8`) & cache RAM :**
   - Troncature Matryoshka 256D + normalisation L2 + quantification symétrique `int8` (**260 octets / vecteur**).
   - `SemanticVectorMemoryCache` conserve en RAM les vecteurs décodés/déchiffrés (~2,6 Mo pour 10 000 vecteurs) avec purge + mise à zéro immédiate des vecteurs scellés au verrouillage d'un conteneur ou d'`AppLock`, évitant les scans SQLite et déchiffrements AES-GCM à chaque frappe.
   - Cache LRU des requêtes (`64` entrées) dans `DesktopSemanticCoordinator`.

---

## 2. Extraction, Chunking & Calibration anti-anisotropie

- **Notes (`SemanticTextChunker`) :**
  - Extraction via le vrai AST Notee (`parseNoteeBlocks` / `parseNoteeInline`), incluant `excerpt` et `domain` des `:::webclip`, textes des graphiques, cartes, tableaux et whiteboards.
  - Injection du contexte hiérarchique (`Espace / Conteneur / Dossier`) dans le préfixe document `title: ... | text: ...` et préservation des titres de section (`#` / `##` / `###`) sur les chunks de continuation.
  - Détection automatique de tâche de requête (`search result`, `question answering`, `code retrieval`).
- **Pièces jointes (`DesktopSemanticIndexer` + `DesktopAttachmentExtractor`) :**
  - Collecte complète des embeds autonomes, embeds inline (listes/citations/paragraphes), cartes (`map`) et images de tableaux blancs (`board` / `board-canvas`), avec fusion multi-légendes et lecture de `DocumentFileEntity.fileDescription`.
  - Empreinte rapide tête+queue (`fastFileFingerprint` / `fastReaderFingerprint`) avant lecture complète + déchiffrement batch en une passe des notes scellées.
  - Extraction PDF page par page via Apache PDFBox 3.0.4 (numéro de page 1-based stocké dans `lineNumber` pour ouverture directe à la page depuis `⌘P`) + **fallback Vision sur les 3 premières pages** pour les PDF scannés sans couche texte.
  - Support Office (`.docx`, `.odt`, `.rtf`, `.xlsx`, `.pptx`, `.ods`, `.odp`), HTML et fichiers texte/code source, chunkés sans altération Markdown Notee (jusqu'à 24 chunks).
  - Titres multimodaux filtrés des noms techniques auto-générés (`CleanShot`, `IMG_`, `PXL_`, `Screenshot`, UUID) transmis aux encodeurs Image, Vidéo et Audio (`title: ... | text: ...`).
- **Calibration (`SemanticRanking`) :**
  - **Seuil adaptatif** (plancher + z-score + marge relative au top score) éliminant le bruit anisotrope (~0,60) dans DeepSearch, Explorateur, Galerie, Agenda, Réglages et Presse-papiers.
  - **Suppression d'anisotropie** (centrage par soustraction de la direction moyenne du corpus) et centroïdes de notes (intégrant les pièces jointes liées) partagés entre `SimilarNotesEngine`, la recherche de fichiers similaires et `NotesMapEngine`.

---

## 3. Stockage Room v24, Scellement & Synchronisation Drive / Mobile

- **Table `semantic_vector` (Schema v24) & `SealedRowsGuard.kt` :** inchangés (aucune migration de schéma). Conteneurs Trousseau (`isKeychain == true`) strictement exclus ; conteneurs chiffrés scellés en AES-256-GCM.
- **Synchronisation Google Drive (`SemanticDriveSyncService`) :**
  - Fusion LWW par `updatedAt` + tombstones 90 jours pour `semantic-index.nidx` (en clair) et `sealed-semantic-index.nidx` (chiffré).
  - Compression transparente **RFC 1951 DEFLATE** (`DEFLATE1:<base64>`) à l'upload Desktop, décompressée en pur Kotlin (`Inflate.kt`) sur Desktop, Android et iOS (100 % rétro-compatible JSON en clair).
- **Android / iOS (`SyncedSemanticSearchService`) :**
  - **Notes similaires**, **Fichiers similaires** (Galerie) et **Carte des notes** (avec type dédié `NotesMapNodeKind.DOCUMENT` pour PDF/Office) fonctionnent hors-ligne sans modèle local.
  - **Relais LAN optionnel (`LanSpaceService`) :** lorsqu'un appareil mobile est relié au Mac/PC sur le réseau local, les requêtes texte `⌘P` / Galerie peuvent être encodées en 20 ms par le Desktop (retourne 260 octets) pour exécuter la recherche sémantique multimodale sur les vecteurs Room locaux du mobile.

---

## 4. Surfaces intégrées

1. **Réglages (`Réglages → Recherche sémantique`)** & recherche sémantique dans les Réglages.
2. **DeepSearch hybride (`⌘P` & tiroir explorateur) :** RRF pondéré par confiance, badge de page PDF (`p.N`) avec ouverture directe du PDF à la page correspondante et aperçu surligné.
3. **Notes similaires (`SimilarNotesStrip.kt`) :** centroïdes + suppression d'anisotropie (Desktop & mobile).
4. **Carte des notes (`NotesMapEngine.kt`) :** nœuds `NOTE`, `DOCUMENT`, `IMAGE`, `VIDEO`, `AUDIO`, suppression d'anisotropie, debounce adapté pendant l'indexation.
5. **Galerie de fichiers (`NoteFilesGallery.kt`) :** recherche texte/visuel/audio + bouton **« Similaires »** (recherche par image/fichier similaire sans ré-encodage).
6. **Agenda (`DesktopAgendaSemanticRanker.kt`) :** suggestions cross-tab notes/PJ/événements/tâches alimentées par le cache RAM.
7. **Presse-papiers Maccy (`ClipboardSemanticIndex.kt`)** : index strictement local avec seuil adaptatif et titre d'application filtré sur les captures.
8. **MCP (`McpServerEngine.kt`) :** `search_notes` (enrichi avec `modality` et `page`), `find_similar_notes` et `search_attachments`.
