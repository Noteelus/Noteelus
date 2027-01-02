# IA locale, traduction et Gomme magique

Sur macOS, Windows et Linux, Noteelus propose des outils d'IA locale optionnels qui fonctionnent entièrement hors ligne sur votre ordinateur : un traducteur local, un assistant d'écriture dans l'éditeur, **Poser une question à mes notes**, la **Gomme magique** pour les photos et la traduction OCR intégrée.

Ces fonctions reposent sur des modèles ONNX locaux (**Qwen3-1.7B INT4**, **LaMa**, **RT-DETR-v2** et **PP-OCRv5 / Apple Vision / Manga-OCR**) sans appel à un service cloud. Rien n'est activé tant que vous ne téléchargez pas le pack.

## 1. Activer et télécharger le pack IA locale

1. Ouvrez **Réglages → Inférence locale** sur ordinateur.
2. Installez **BD & Comics (~1,7 Go)**. Ce seul pack active à la fois la traduction de BD hors ligne et tous les outils d'IA locale décrits sur cette page. Activez aussi l'interrupteur de traduction à cet endroit si vous traduisez des BD.
3. Optionnel : ajoutez **Manga & Manhwa (~535 Mo)** pour l'OCR japonais vertical, coréen et chinois.

Si vous ouvrez un outil d'IA locale avant l'installation, Noteelus affiche un bandeau de téléchargement en un clic directement dans la fenêtre. Chaque fichier téléchargé est vérifié par empreinte SHA-256.

L'inférence ONNX locale s'exécute uniquement sur ordinateur. Sur Android et iOS, les index sémantiques et traductions de BD créés sur ordinateur se synchronisent via Google Drive ou le réseau local (LAN) pour être consultés sur téléphone.

## 2. Traducteur local hors ligne

Traduisez du texte entre 14 langues avec détection automatique de la langue source, inversion des langues, collage du presse-papiers, **OCR image**, copie et **Enregistrer en note**.

Ouvrez le **Traducteur local** depuis l'un de ces accès :

- **Recherche rapide (`⌘P` / `Ctrl+P`)** : sélectionnez **Traducteur local**.
- **Barre d'outils de l'éditeur** : cliquez sur **IA locale**, puis sur **Traducteur local**.
- **Barre de menu / zone de notification** : cliquez gauche sur `#` puis ouvrez **Traducteur local**.
- **Tiny Noteelus** : cliquez sur le bouton **Traducteur local** pour traduire le texte de l'onglet actif.
- **Historique du presse-papiers** : cliquez sur le bouton de traduction sur n'importe quel texte ou image copiée (les images sont d'abord lues par OCR local).

## 3. Assistant d'écriture et organisation des notes

Dans la barre d'outils de l'éditeur, ouvrez le menu **IA locale** pour traiter la sélection, le paragraphe courant ou toute la note :

- **Traduire la sélection / le paragraphe** : affichez un aperçu, remplacez le texte sur place ou insérez la traduction en dessous en mode bilingue.
- **Traduire toute la note** : traduction bloc par bloc qui conserve la mise en forme Noteelus. Remplacez la note ou créez une **Nouvelle note copiée**.
- **Corriger orthographe et grammaire** : corrige les fautes et tournures.
- **Reformuler** : choisissez **Plus concis**, **Plus clair** ou **Plus formel**.
- **Nettoyer un texte collé / OCR** : supprime les retours à la ligne parasites et erreurs de reconnaissance.
- **Résumer en points clés** : transforme une longue note en liste synthétique.
- **Structurer un compte-rendu** : organise des notes brutes en sections claires.
- **Extraire les tâches → Agenda** : détecte les actions, échéances et priorités, puis vous laisse choisir celles à ajouter à votre [Agenda hebdomadaire](/guide/weekly-agenda/).
- **Auto-organiser (titre, résumé, tags)** : propose un titre, un résumé court et des tags à appliquer en un clic.

## 4. Poser une question à mes notes (Mini-RAG local)

Appuyez sur [[⌘P]] ([[Ctrl+P]] sous Windows et Linux), tapez une question en langage naturel sur vos notes, puis cliquez sur **Poser une question à mes notes**.

Noteelus rassemble les passages pertinents en combinant la [Recherche sémantique et visuelle](/guide/semantic-search/) (EmbeddingGemma 2) et la recherche lexicale, puis génère une réponse locale avec Qwen3-1.7B. Les puces de sources cliquables sous la réponse ouvrent directement chaque note citée.

## 5. Gomme magique sur les photos (LaMa)

Effacez un élément, un défaut ou du texte sur une photo en local grâce au modèle LaMa :

1. Ouvrez le menu **•••** d'une photo dans une note et choisissez **Éditer l'image** (ou activez l'outil depuis l'éditeur photo sur ordinateur).
2. Sélectionnez **Gomme magique** et réglez la taille du **Pinceau**.
3. Peignez sur la zone à effacer, puis cliquez sur **Effacer**.
4. Utilisez **Annuler l'effacement** pour revenir en arrière ou **Effacer le masque** pour recommencer la sélection.

## 6. Traduction OCR, capture rapide et BD

- **Images dans les notes** : ouvrez **••• → Extraire le texte** puis utilisez la barre **Traduire** intégrée pour traduire le texte reconnu, avant de cliquer sur **Copier** ou **Insérer la traduction**.
- **Carte d'aperçu après capture** : sur une capture d'écran, cliquez sur **OCR & Traduire** pour lire et traduire le texte directement.
- **Capture texte rapide** : utilisez les boutons **Auto-organiser** et **Traduire** sur le texte avant enregistrement.
- **Traduction de BD** : le même pack IA locale active la traduction de bulles hors ligne, la bascule VO/VF et la retouche dans [Bibliothèque BD et lecteur](/guide/comic-library/).

## 7. Confidentialité et dossiers verrouillés

- **Traitement 100 % local** : textes, captures, photos et questions sont traités sur votre ordinateur et ne sont jamais envoyés vers un serveur d'IA externe.
- **Dossiers scellés et verrouillés** : les conteneurs verrouillés ne sont jamais lus. Les caches liés aux dossiers chiffrés restent chiffrés et sont purgés au verrouillage.

> [!tip] Facile à supprimer à tout moment
> Vous pouvez supprimer les packs de modèles téléchargés ou vider le cache de traduction à tout moment depuis **Réglages → Inférence locale**, sans toucher à vos notes ni à vos pièces jointes.
