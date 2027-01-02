# Bibliothèque BD et lecteur

Rangez, organisez et lisez vos bandes dessinées, mangas et albums illustrés dans Noteelus. Ouvrez la **Bibliothèque** depuis la barre d'outils ou le menu latéral pour parcourir votre collection en plein panneau, hors ligne, synchronisée via Google Drive ou diffusée en Wi-Fi local.

::media{light="/assets/guide/guide-library.jpg?v=6" dark="/assets/guide/guide-library-dark.jpg?v=6" alt="Bibliothèque BD Noteelus affichant le carrousel infini Continuer la lecture, les coffrets 3D de dossiers, les piles 3D de séries et les filtres de statut" caption="La Bibliothèque BD plein panneau dans Noteelus avec le carrousel Continuer la lecture, les coffrets 3D de dossiers, les piles 3D de séries et les filtres de statut."}

## Formats, import et dossiers externes

Noteelus lit les fichiers `.cbz`, `.cbr`, `.cb7`, `.cbt` et `.pdf`.

- **Importer des BD** : cliquez sur **Importer des BD** pour ajouter des fichiers directement dans votre Espace actif.
- **Pièces jointes de notes** : toute BD ou tout PDF marqué comme BD joint à une note apparaît automatiquement dans la Bibliothèque.
- **Dossiers externes** : ouvrez **Sources** pour relier des dossiers de votre ordinateur, téléphone ou tablette sans copier les fichiers dans vos notes. Un cache portable `.noteelus-comics/` évite les analyses répétées au rebranchement. Choisissez la fréquence d'actualisation (**Manuel**, **À l'ouverture**, **À la fermeture** ou **Ouverture et fermeture**).
- **Détecteur de doublons** : lorsqu'un album est présent en double dans vos dossiers, Noteelus le signale dans **Sources** pour faciliter le tri.

## Organiser et parcourir sa collection

- **Carrousel Continuer la lecture** : reprenez vos séries et albums en cours depuis le carrousel infini en haut, avec la couverture active centrée. Masquez individuellement un élément et retrouvez les éléments masqués dans la liste repliable de **Sources**.
- **Vues Dossiers et Tout** : naviguez entre **Dossiers** (sous-dossiers présentés en coffrets 3D avec fil d'Ariane) et **Tout**. Les séries de plusieurs tomes apparaissent en piles 3D de vraies couvertures.
- **Filtres, tri et recherche rapide** : filtrez par **Tous**, **Favoris**, **En cours**, **Non lus** ou **Lus**. Triez par Récent, Ajouté récemment, Titre (A à Z) ou Progression. Vous pouvez aussi rechercher vos BD depuis la recherche rapide (`⌘P` / `Ctrl+P`).
- **Fiche Série et Album** : ouvrez une série ou un album seul pour afficher la bannière floutée, le résumé, les auteurs, les tomes (Grille ou Liste) et la section **Dans le même esprit** (Histoire et thème, Style de dessin, Mêmes auteurs).

## Métadonnées multilingues et recherche sémantique

- **Métadonnées en ligne** : complétez une fiche manuellement ou en lot depuis **Sources**. Les sources s'adaptent automatiquement à la langue de l'application (BnF SRU en français, Apple Books, Google Books, MangaDex, Wikipédia localisé, Open Library et Jikan). Activez **Compléter automatiquement à l'ouverture** pour enrichir les nouvelles séries.
- **Recherche sémantique BD (ordinateur)** : lorsque la recherche sémantique est active, Noteelus indexe séries et albums par histoire, thème et style de dessin (avec une option pour inclure des planches intérieures). La réindexation se lance automatiquement en cas de changement et les vecteurs se synchronisent vers le mobile via Google Drive.

## Lecteur intégré

- **Modes d'affichage et sens** : page simple, double page intelligente ou défilement vertical Webtoon, de gauche à droite (LTR) ou de droite à gauche (RTL, manga).
- **Navigation clavier (ordinateur)** : changez de page avec les flèches Gauche/Droite ou Espace, allez au début ou à la fin avec Début/Fin et fermez le lecteur avec Échap.
- **Zoom, signets et réglages d'image** : Ajuster à la page, À la largeur, À la hauteur, Taille originale et loupe réglable. Enregistrez des signets, choisissez un fond et ajustez luminosité, contraste, gamma ou rotation. Revenir à la page 1 conserve le statut Lu.

## Traduction locale hors ligne (ordinateur)

Traduisez vos BD, comics, mangas et webtoons directement sur votre ordinateur sans envoyer aucune page vers un service distant.

- **Installer un pack** : ouvrez **Réglages > Inférence locale** ou cliquez sur le bouton **VO/VF** dans le lecteur pour installer **BD et Comics** (nécessaire pour l'écriture latine et la traduction), ainsi que le pack optionnel **Manga et Manhwa** pour le japonais vertical, le coréen et le chinois.
- **Traduire une page ou un tome** : ouvrez le panneau **VO/VF** (`Shift+V`) pour choisir les langues source et cible, puis traduisez la page en cours ou tout le tome. L'intérieur des bulles est nettoyé tout en conservant les contours dessinés et les logos.
- **Basculer, apercevoir, retoucher ou supprimer** : appuyez sur `V` pour alterner entre la VO et le calque traduit, maintenez `O` pour apercevoir la VO, changez le style de lettrage, retouchez une bulle ou supprimez une traduction enregistrée en un clic.
- **Export et lecture sur mobile** : exportez une copie `.cbz` traduite depuis le panneau du lecteur. Vos téléphones et tablettes affichent les calques traduits synchronisés via Google Drive ou Wi-Fi local (LAN) sans installer de modèle sur mobile.

Installer le pack **BD & Comics** active aussi le traducteur hors ligne, l'assistant d'écriture, **Poser une question à mes notes** et la **Gomme magique**, détaillés dans [IA locale, traduction et Gomme magique](/guide/local-ai/).

## Synchronisation Drive, diffusion LAN et sauvegardes

- **Synchronisation Google Drive** : la progression, les signets, les favoris et les métadonnées (`comics-state.json`), le catalogue des dossiers externes (`comics-catalog.json`) et les vecteurs sémantiques (`comic-semantic-index.nidx`) se synchronisent automatiquement entre vos appareils.
- **Diffusion Wi-Fi local (LAN)** : dans **Sources**, activez le serveur LAN intégré avec son code d'accès à 6 chiffres. Vos autres appareils sur le même Wi-Fi détectent automatiquement la bibliothèque (sans saisir d'adresse IP ; la saisie manuelle reste disponible en repli) pour parcourir les couvertures et lire les pages en streaming.
- **Sauvegardes portables** : exportez votre progression et vos métadonnées en JSON depuis **Sources**, ou importez une sauvegarde sur un autre appareil.
