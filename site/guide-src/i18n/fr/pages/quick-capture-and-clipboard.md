# Captures et presse-papiers

Sur macOS, Windows et Linux, Noteelus ajoute une icône `#` dans votre barre de menu (ou zone de notification) pour capturer des écrans, des pages défilantes, des vidéos avec son, des Webclips, des notes rapides et vos éléments copiés depuis n'importe quelle application.

Par défaut, fermer la fenêtre principale laisse Noteelus actif dans la barre de menu. Choisissez **Quitter** depuis le clic droit sur l'icône (ou appuyez sur [[⌘Q]] sur macOS) pour enregistrer votre travail, terminer la synchronisation Google Drive si elle est activée et fermer l'app. Vous pouvez activer ou désactiver l'icône et ce comportement à tout moment dans **Réglages → Tray, Captures & Presse-papiers**.

## 1. Ouvrir le menu tray et choisir une destination

- **Clic gauche sur `#`** : ouvre le menu tray avec deux onglets : **Captures** et **Presse-papiers**.
- **Clic droit sur `#`** : ouvre le menu système (**Ouvrir Noteelus**, **Réglages**, **Quitter**). L'icône d'engrenage dans le menu tray ouvre directement **Réglages → Tray, Captures & Presse-papiers**.
- **Sélecteur Enregistrer dans** : en bas de l'onglet **Captures**, les captures vont par défaut dans **Presse-papiers** pour être prêtes à coller tout de suite. Ouvrez le menu déroulant **Enregistrer dans** à tout moment pour changer la destination : **Presse-papiers**, **Captures (Inbox)**, **Note active**, **Nouvelle note** ou une **note spécifique** choisie dans **Réglages → Tray, Captures & Presse-papiers**.
- **Carte d'aperçu ou enregistrement direct** : après chaque capture, une petite fenêtre d'aperçu permet de confirmer ou changer la destination, ajouter une légende, copier le résultat, cliquer sur **Éditer** pour annoter une image, cliquer sur **OCR & Traduire** sur les captures avec le pack [IA locale](/guide/local-ai/), ou annuler. Si vous préférez enregistrer sans étape de confirmation, activez **Enregistrement direct silencieux** dans **Réglages → Tray, Captures & Presse-papiers**.

::media{light="/assets/guide/guide-tray-capture.jpg?v=3" dark="/assets/guide/guide-tray-capture-dark.jpg?v=3" alt="Fenêtre tray de Noteelus montrant l'onglet Captures avec le menu Enregistrer dans ouvert sur Presse-papiers et l'onglet Presse-papiers côte à côte." caption="Faites un clic gauche sur # dans la barre de menu pour lancer une capture, changer la destination Enregistrer dans (Presse-papiers par défaut) ou parcourir votre presse-papiers récent."}

## 2. Captures d'écran, annotations et capture défilante

### Capture d'écran (zone, fenêtre ou plein écran)

Appuyez sur [[⌃⇧2]] (ou [[Ctrl+Alt+Shift+2]] sous Windows/Linux) ou choisissez **Capture d'écran** dans le menu tray :

- Tracez un rectangle à l'écran pour capturer une zone, cliquez sur une fenêtre pour la capturer ou prenez tout l'écran. Appuyez sur [[Espace]] pendant la sélection pour basculer entre les modes **Zone** et **Fenêtre**.
- Depuis l'aperçu après capture (ou depuis l'aperçu agrandi d'une image dans l'historique du presse-papiers), cliquez sur **Éditer** pour ouvrir l'**éditeur d'annotations** : dessinez à main levée avec l'outil **Stylo**, ajoutez des formes déplaçables et modifiables, des **flèches courbes en direct**, des zones surlignées, du floutage (masquage) et des textes regroupés dans des capsules et menus déroulants compacts.
- Utilisez l'**outil Arrière-plan** pour encadrer vos captures sur des fonds abstraits avec des curseurs de marge, d'arrondi et d'ombre en direct, déplacez librement la fenêtre par sa poignée supérieure ou ses bords, et appuyez sur [[⌘S]] ([[Ctrl+S]] sous Windows/Linux) pour enregistrer directement sur le disque.

### Capture défilante manuelle

Appuyez sur [[⌃⇧3]] (ou [[Ctrl+Alt+Shift+3]] sous Windows) ou choisissez **Capture défilante** dans le menu tray pour réunir une longue page web, une conversation ou un document en une seule grande image :

1. Tracez la zone verticale que vous voulez enregistrer.
2. Faites défiler **manuellement à votre rythme** au trackpad, à la molette ou avec la barre de défilement (Noteelus ne fait jamais défiler la page automatiquement à votre place).
3. Suivez l'assemblage en direct, puis cliquez sur **Arrêter** une fois en bas.

## 3. Enregistrement vidéo et GIF avec audio

Appuyez sur [[⌃⇧4]] (ou [[Ctrl+Alt+Shift+4]] sous Windows/Linux) ou choisissez **Enregistrer la vidéo** dans le menu tray pour capturer image et son :

- Sélectionnez une **Zone**, une **Fenêtre** ou le **Plein écran**.
- Choisissez le format de sortie (**MP4** à 30 images/s par défaut, réglable de 10 à 60 images/s dans les Réglages, ou un court **GIF**).
- Sélectionnez la source audio : **Aucun audio**, **Microphone**, **Audio système** ou **Micro + Système**.
- Un **compte à rebours 3-2-1** vous prépare avant le début de la capture. Pendant l'enregistrement, un point rouge s'affiche sur l'icône `#` avec une barre flottante compacte indiquant le minuteur, pause/reprise (selon le système), coupure du micro et le bouton **Arrêter**.
- Après l'enregistrement, vous pouvez recouper les extrémités, supprimer des pauses, ajouter des effets ou changer de piste audio à tout moment dans Noteelus avec l'[Éditeur vidéo assisté](/guide/photos-and-video-editor/#assisted-video-editor).

## 4. Note rapide, OCR d'écran et Webclip {#4-quick-note-screen-ocr-webclip}

- **Note rapide** ([[⌃⇧N]] / [[Ctrl+Alt+Shift+N]]) : ouvre un petit éditeur flottant depuis n'importe quelle application, prérempli avec le texte sélectionné au premier plan lorsqu'il est disponible, prêt à être enregistré dans votre note de destination. Avec le pack [IA locale](/guide/local-ai/) installé, les boutons **Auto-organiser** et **Traduire** apparaissent dans l'en-tête.
- **Traducteur local** : ouvrez **Traducteur local** depuis le menu tray pour traduire du texte ou des images OCR hors ligne. Voir [IA locale, traduction et Gomme magique](/guide/local-ai/).
- **Extraire le texte (OCR)** : choisissez **Extraire le texte (OCR)** dans le menu tray puis tracez un cadre sur n'importe quelle image, diapositive, PDF scanné ou texte non sélectionnable à l'écran. Noteelus reconnaît le texte localement sur votre appareil (Apple Vision sur macOS, Windows OCR sur Windows) pour le copier ou l'enregistrer dans une note.
- **Webclip** ([[⌃⇧W]] / [[Ctrl+Alt+Shift+W]]) : enregistre une page web sans aucune extension de navigateur. Noteelus détecte l'URL et le titre de l'onglet actif de votre navigateur (ou lit une URL copiée dans votre presse-papiers), récupère l'aperçu initial automatiquement, propose une actualisation automatique facultative par note et affiche une barre d'adresse compacte façon mini-navigateur dans trois formats :
  - **Carte web** : enregistre une carte visuelle hors ligne dans votre note avec le titre de la page, le domaine, la date et un bouton **Actualiser** pour mettre à jour l'aperçu en un clic.
  - **Article** : extrait le texte et les images de la page dans votre note pour une lecture hors ligne confortable.
  - **Signet** : enregistre une fiche compacte avec le lien, le domaine et un extrait.

Pour la syntaxe brute `:::webclip` et ses attributs, consultez [Webclips (Cartes web)](/guide/writing-and-formatting/#web-clips-visual-cards).

::media{light="/assets/guide/guide-webclip-easel.jpg?v=3" dark="/assets/guide/guide-webclip-easel-dark.jpg?v=3" alt="Note Noteelus affichant un Webclip en mode Signet et une capture hors ligne en mode Carte web." caption="Enregistrez des Signets compacts ou des aperçus complets en Carte web directement dans vos notes."}

## 5. Historique local du presse-papiers et note liée

Ouvrez l'onglet **Presse-papiers** dans le menu tray ou appuyez sur [[⌃⇧V]] ([[Ctrl+Alt+Shift+V]] sous Windows/Linux) depuis n'importe quelle application pour retrouver textes, liens, images et fichiers copiés :

- **Copier ou recoller aussitôt** : cliquez sur une ligne pour la copier dans le presse-papiers, ou appuyez sur [[Entrée]] dans la palette pour la coller dans l'application que vous utilisiez. Appuyez sur [[Shift+Entrée]] pour coller en texte brut sans mise en forme.
- **Insérer au curseur** : cliquez sur le bouton orange **`+`** sur une ligne (ou appuyez sur [[⌘Entrée]] / [[Ctrl+Entrée]]) pour insérer l'élément directement à l'emplacement du curseur dans n'importe quelle application active (y compris Noteelus).
- **Épingler les éléments importants** : appuyez sur [[⌘P]] ([[Ctrl+P]] sous Windows/Linux) ou cliquez sur l'épingle pour garder vos extraits fréquents en haut afin qu'ils restent conservés lorsque vous videz l'historique.
- **Traduire en local** : cliquez sur le bouton de traduction sur n'importe quel texte ou image copiée (les images passent par l'OCR local) lorsque le pack [IA locale](/guide/local-ai/) est installé.
- **Strictement privé et local** : l'historique du presse-papiers reste stocké localement sur votre ordinateur et n'est **jamais synchronisé sur Google Drive**. Les mots de passe issus de gestionnaires et les contenus masqués sont ignorés automatiquement. Vous pouvez mettre l'historique en pause, exclure des applications, régler la limite (200 éléments par défaut) ou masquer l'historique lorsque Noteelus est verrouillé dans **Réglages → Tray, Captures & Presse-papiers**.

### Lier l'historique du presse-papiers à une note (optionnel)

Dans **Réglages → Tray, Captures & Presse-papiers**, vous pouvez lier l'historique du presse-papiers à une note Noteelus de votre choix pour journaliser chaque nouvel élément copié dans l'ordre chronologique :

- Choisissez si les éléments les plus récents s'ajoutent en haut ou en bas de la note, et s'il faut inclure le nom de l'application source et les images copiées.
- Les mots de passe et contenus confidentiels ne sont jamais écrits dans la note liée, et vider l'historique du presse-papiers plus tard n'efface pas les entrées déjà enregistrées dans la note.

::media{light="/assets/guide/guide-clipboard-palette.jpg?v=3" dark="/assets/guide/guide-clipboard-palette-dark.jpg?v=3" alt="Palette flottante Historique du presse-papiers de Noteelus avec recherche, éléments épinglés, miniature d'image, libellé de note liée et raccourcis clavier." caption="Appuyez sur ⌃⇧V (ou Ctrl+Alt+Shift+V) depuis n'importe quelle application pour chercher, épingler, recoller aussitôt ou ajouter un élément à une note Noteelus."}

## 6. Autorisations et application verrouillée

> [!note] Autorisations macOS à la première utilisation
> macOS demande une fois l'accès à **Enregistrement de l'écran** (captures d'écran, capture défilante, vidéo, OCR), **Micro** (si vous enregistrez le microphone), **Automatisation** (pour lire l'onglet actif du navigateur avec Webclip) et **Accessibilité** (pour recoller directement depuis l'Historique du presse-papiers).

> [!tip] Capturer lorsque Noteelus est verrouillé
> Vous pouvez toujours prendre des captures d'écran, enregistrer des clips, écrire une note rapide et utiliser l'historique du presse-papiers quand Noteelus est verrouillé. Au moment d'enregistrer, Noteelus vous permet de déverrouiller sur place avec Touch ID ou votre mot de passe, ou de diriger la capture vers une destination non verrouillée.
