# Recherche sémantique locale & multimodale (EmbeddingGemma 2)

Noteelus intègre une recherche sémantique locale et optionnelle basée sur **EmbeddingGemma 2 (Q4, Apache 2.0)** via **ONNX Runtime 1.23.2** sur Desktop, avec synchronisation d'index chiffré/léger sur Google Drive pour **Android et iOS (sans runtime ML ni téléchargement de modèle sur mobile)**.

---

## 1. Principes d'architecture

1. **Opt-in et modulaire sur Desktop :** Aucun poids de modèle n'est inclus dans l'installeur. L'utilisateur active la fonctionnalité dans *Réglages → Recherche sémantique* et télécharge à la demande :
   - **Pack Texte & documents (~206 Mo)** : `tokenizer.json`, `model_q4.onnx` + `model_q4.onnx_data` et configs Hugging Face (`onnx-community/embeddinggemma-2-ONNX`).
   - **Pack Vision (~109 Mo, optionnel)** : `vision_encoder_q4.onnx` + `.onnx_data` pour indexer images, GIFs, posters vidéo et captures Maccy.
   - **Pack Audio (~189 Mo, optionnel)** : `audio_encoder_q4.onnx` + `.onnx_data` pour indexer les notes vocales et sons (`16 kHz` mono, 128 filtres Mel HTK).
2. **Sécurité & Vérification des téléchargements :**
   - Manifeste hébergé sur `https://noteelus.github.io/models.json` (`site/models.json`) avec liste blanche de domaines (`huggingface.co/onnx-community/embeddinggemma-2-ONNX/resolve/` et `github.com/Noteelus/noteelus.github.io/releases/download/`), refus du path traversal, vérification stricte de taille et SHA-256 avant renommage atomique `.part`.
   - Mises à jour du modèle : vérification périodique (24 h) + bannière « Mettre à jour » / « Plus tard », et réindexation automatique si l'utilisateur accepte.
3. **Budget mémoire au repos nul (0 Mo) :** Les sessions ONNX Runtime (`OrtSession`) sont chargées paresseusement à la première requête ou phase d'indexation et libérées automatiquement après **5 minutes d'inactivité**.
4. **Représentation vectorielle compacte (Matryoshka 256D `int8`) :**
   - Les embeddings 768D bruts de `model_q4.onnx` sont tronqués aux **256 premières dimensions** puis normalisés L2 (`SemanticVectorCodec`).
   - Quantification symétrique `int8` (`[float32 scale BE | 256 signed bytes]` = **260 octets / vecteur**), permettant un produit scalaire sans allocation sur Desktop et mobile.
5. **Empreinte binaire Desktop maîtrisée :** `onnxruntime:1.23.2` est filtré au packaging (`tools/release.sh` et `tools/installer/build-windows.sh`) pour ne conserver que les bibliothèques natives de la cible (`osx-aarch64`, `osx-x64`, `win-x64`) et supprimer les `.dSYM`.

---

## 2. Stockage Room v24, Scellement & Chiffrement

- **Table `semantic_vector` (Schema v24, `MIGRATION_23_24`) :**
  - Clé primaire `itemKey`, métadonnées (`ownerKind`, `ownerUuid`, `containerUuid`, `spaceUuid`, `modality`, `modelId`, `modelVersion`, `dims`, `contentHash`, `updatedAt`, `deletedAt`).
  - Lignes en clair : `vectorBytes`, `snippet`, `lineNumber` renseignés ; `sealedPayload = NULL`.
  - Lignes de conteneurs chiffrés (non-Trousseau) : `modality = "SEALED"`, `vectorBytes = NULL`, `snippet = NULL`, `lineNumber = NULL`, et `sealedPayload = AES-GCM(...)` scellé via `ContainerVault.sealSemanticPiece` (`PieceKind.SemanticIndex`).
- **Garde SQLite (`SealedRowsGuard.kt`) :** Des triggers `BEFORE INSERT` et `BEFORE UPDATE` refusent toute écriture en clair pour un `containerUuid` non nul, et inversement tout `sealedPayload` sur une ligne en clair.
- **Exclusion stricte :**
  - Les conteneurs Trousseau (`isKeychain == true`) ne sont **jamais** indexés, scellés ni synchronisés.
  - Les conteneurs chiffrés verrouillés ne sont ni ouverts ni supprimés pendant l'indexation Desktop. Lors d'un déchiffrement permanent (`ContainerVault.openAll`), les vecteurs scellés du conteneur sont purgés proprement avant réindexation en clair.
  - L'audio d'un conteneur chiffré est décodé uniquement en mémoire / tube (`AudioSystem` ou `ffmpeg pipe:0`), jamais via fichier temporaire disque (`allowTempFile = false`).

---

## 3. Synchronisation Google Drive & Mobile (Android / iOS)

- **Desktop (`canWriteIndex = true`) :** `SemanticDriveSyncService` publie et fusionne (LWW par `updatedAt` + rétention des tombstones 90 jours) :
  - `semantic-index.nidx` par Espace en clair.
  - `sealed-semantic-index.nidx` par conteneur chiffré non-Trousseau (uniquement les blobs AES-GCM `sealedB64`, zéro texte ni vecteur en clair).
- **Android / iOS (`canWriteIndex = false`) :** `SyncedSemanticSearchService` reçoit les snapshots via Google Drive et stocke les vecteurs quantifiés en base locale. Sans aucun modèle ni calcul d'embedding, `SimilarNotesEngine` compare directement les vecteurs `int8` en mémoire pour alimenter **« Notes similaires »** (y compris dans les conteneurs chiffrés ouverts en RAM via `ContainerVault.openSemanticPiece`).

---

## 4. Prétraitements & Tokenisation purs Kotlin

- **`Gemma4BpeTokenizer` :** Port BPE complet de `tokenizer.json` (`▁`, `byte_fallback <0xNN>`, tokens spéciaux multimodaux `<|image>`, `<|video>`, `<|audio>`, troncature stricte à `maxLength`).
- **`Gemma4ImagePreprocessor` :** Redimensionnement préservant le ratio divisible par 48 (`patch_size = 16 × pooling = 3`), correction EXIF, extraction patchs HWC `(pH, pW, dy, dx, c)` dans `[0, 1]` et coordonnées `(col, row)` avec padding `-1`, échantillonnage uniforme des keyframes vidéo.
- **`Gemma4AudioPreprocessor` :** Rééchantillonnage mono 16 kHz, padding semicausal, fenêtre de Hann périodique (`320 / hop 160 / FFT 512`), **spectre de magnitude** (`sqrt(re² + im²)`), banc de 128 filtres Mel HTK (`0..8000 Hz`), `ln(mel + 0.001)` et masque de validité `input_features_mask`.

---

## 5. Surfaces intégrées (v1)

1. **Réglages (`Réglages → Recherche sémantique`) :** Activation, gestion des packs modulaires avec barre de progression, état RAM (*actif / en veille 0 Mo*), statistiques d'index, réindexation manuelle, vérification/mise à jour du modèle, options Drive et *Notes similaires*.
2. **DeepSearch hybride (`⌘P` & tiroir explorer) :** Résultats lexicaux instantanés enrichis à 140 ms par **Reciprocal Rank Fusion (RRF)** (`LEXICAL_WEIGHT = 1.6`, `SEMANTIC_WEIGHT = 1.0`, `K = 60`), badges discrets `Sémantique` / `Visuel` / `Audio`.
3. **MCP `search_notes` :** Paramètre `mode` (`hybrid` par défaut, `lexical`, `semantic`) retournant `match_type` et `semantic_score`.
4. **Notes similaires (`SimilarNotesStrip.kt`) :** Bandeau repliable sous la note ouverte (Desktop & Android), cliquable pour naviguer entre notes liées.
5. **Galerie de fichiers (`NoteFilesGallery`) & Presse-papiers Maccy :** Recherche sémantique texte/visuel/audio dans les pièces jointes ; indexation strictement locale de l'historique presse-papiers dans `<appDataDir>/clipboard-history/vectors.bin` (jamais synchronisé sur Drive, purgé immédiatement lors de la suppression ou du vidage).
