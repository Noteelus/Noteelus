# Photos, vidéos et éditeur

Glissez vos photos, GIF animés, vidéos, mémos vocaux et PDF directement dans n'importe quelle note. Noteelus intègre aussi des éditeurs photo et vidéo pour recadrer vos images et découper vos clips sans quitter l'application.

## Ajouter et organiser vos médias

- **Import rapide** : déposez des fichiers sur une note, collez une capture d'écran depuis le presse-papiers ou cliquez sur **Média** dans la barre d'outils.
- **Galeries côte à côte** : placez deux photos ou plus sur la même ligne pour les disposer en mosaïque horizontale.
- **GIF animés** : ils s'animent directement dans la note. Survolez ou touchez un GIF pour le mettre en pause ou le relancer, ou désactivez la lecture automatique dans *Réglages → Apparence*.
- **Extraire le texte d'une image** : ouvrez le menu **•••** de l'image et choisissez **Extraire le texte**. Noteelus la lit sur votre appareil, affiche le texte pour que vous puissiez le corriger, puis l'insère sous l'image ou le copie. Sur ordinateur, avec le pack [IA locale](/guide/local-ai/) installé, vous pouvez aussi traduire le texte extrait directement dans la fenêtre. Sur Android, il lit l'alphabet latin, et le chinois quand le téléphone est réglé en chinois. Sur Linux, installez d'abord Tesseract.
- **Réutiliser sans doublons** : réutiliser la même image ou le même PDF dans plusieurs notes ne conserve qu'une seule copie. Dans **Joindre des fichiers**, cliquez sur **Utiliser d'anciens fichiers** pour piocher parmi les fichiers déjà présents dans votre espace de travail.

## Éditeur photo assisté

Activez **Éditer avant l'import** dans **Joindre des fichiers** pour retoucher une photo avant de l'ajouter à votre note :

- Ajustez librement le cadre de recadrage ou choisissez un format prédéfini (**Original**, **1:1**, **16:9**, **4:3** ou **3:2**).
- Pivotez à gauche ou à droite de 90°, appliquez un miroir horizontal ou vertical et vérifiez les dimensions finales en direct.
- Ajoutez une description facultative sous l'aperçu avant de cliquer sur **Ajouter**.
- **Gomme magique (ordinateur)** : sur une photo dans une note, ouvrez **••• → Éditer l'image**, activez **Gomme magique** et peignez sur un élément ou du texte pour l'effacer en local avec LaMa. Voir [IA locale, traduction et Gomme magique](/guide/local-ai/).

::media{light="/assets/guide/guide-image-editor.jpg?v=3" dark="/assets/guide/guide-image-editor-dark.jpg?v=3" alt="Éditeur photo assisté de Noteelus affichant un coucher de soleil à Lisbonne avec cadre de recadrage interactif, formats prédéfinis et boutons de rotation/miroir." caption="Recadrez, pivotez, retournez et légendez vos photos avant de les insérer dans une note."}

## Éditeur vidéo assisté {#assisted-video-editor}

Raccourcissez le début et la fin d'un clip, supprimez un temps mort au milieu, ajoutez des effets visuels ou coupez une bande-son bruyante directement dans Noteelus. L'éditeur vidéo fonctionne **avant l'import** comme **après l'import** (cliquez sur **••• → Éditer la vidéo** sur n'importe quelle vidéo déjà insérée dans une note).

::media{light="/assets/guide/guide-video-editor.jpg?v=3" dark="/assets/guide/guide-video-editor-dark.jpg?v=3" alt="Éditeur vidéo assisté de Noteelus montrant une frise avec passages conservés et coupés, boutons Début/Fin, bouton d'effets vidéo et sélecteur de piste audio." caption="Coupez les extrémités ou des passages au milieu, ajoutez des effets de zoom, projecteur, flou ou vitesse, vérifiez le montage avec Espace et choisissez la piste audio."}

### Comment découper et ajouter des effets

1. **Définir le début et la fin** : glissez les poignées sur la frise, ou placez le curseur et cliquez sur **Début ici** ([[I]]) et **Fin ici** ([[O]]).
2. **Couper un passage au milieu** : placez le curseur au début de la partie à retirer et cliquez sur **Scinder** ([[S]]), scindez à nouveau là où la bonne séquence reprend, sélectionnez le passage indésirable et cliquez sur **Couper ce passage**.
3. **Ajouter des effets vidéo** : survolez le bouton des effets pour choisir **Zoom**, **Projecteur**, **Flou** ou **Vitesse**, puis placez et redimensionnez les effets directement sur la frise.
4. **Prévisualiser le résultat** : appuyez sur [[Espace]] (ou cliquez sur **Lire**) pour voir la vidéo en sautant les passages coupés avant l'export, et cliquez sur le bouton de redémarrage pour revenir au début.
5. **Zoomer dans la frise** : utilisez `+` / `−` (ou [[⌘]]/[[Ctrl]] + molette) pour effectuer des coupes précises.
6. **Piste audio et image d'aperçu** : sur les vidéos multipistes, sélectionnez la piste audio à garder ou choisissez **Sans audio** pour couper le son. Une fois la vidéo dans la note, cliquez sur **••• → Choisir l'aperçu** pour définir l'image fixe affichée sur la page.
7. **Double appui sur mobile** : en plein écran et en grand affichage sur Android, touchez deux fois le côté gauche ou droit de la vidéo pour reculer ou avancer de 5 secondes (touchez à nouveau pour enchaîner ±10 s, ±15 s).

> [!tip] Qualité d'origine préservée dès que possible
> Noteelus évite tout réencodage inutile sur les découpes compatibles et prend en charge les fichiers `.mp4`, `.mov`, `.mkv`, `.webm` et `.avi`.

## Galerie unifiée Médias

Cliquez sur **Médias** dans la barre de gauche (ou appuyez sur [[⇧⌘F]] / [[Ctrl+Shift+F]]) pour parcourir toutes les pièces jointes de votre espace :

- Filtrez par **Images**, **GIF**, **Vidéos**, **Sons** ou **PDF**.
- Choisissez un fichier et cliquez sur **Filtrer** pour voir les fichiers similaires, les exclure, ou exclure tous les fichiers qu'une note utilise. Les mêmes choix sont dans le menu `⋮` de chaque fichier. Trouver les fichiers similaires demande la recherche sémantique.
- Les filtres actifs viennent en premier dans la rangée des types de fichiers. Cliquez sur un filtre pour le retirer.
- Voyez **quelles notes utilisent chaque fichier** et ouvrez l'une d'elles en un clic.
- **Importez des fichiers autonomes** directement dans la galerie **Médias** sans les rattacher d'abord à une note, et **envoyez des fichiers via le réseau local** vers les appareils Noteelus proches sur le même Wi-Fi.
- **Diagnostic et nettoyage** : consultez le nombre de notes liées, les fichiers corrompus, les résidus inutilisés (`0 note`) et les doublons Google Drive, avec des actions de nettoyage intégrées.
- Cliquez sur **Enregistrer une copie…** sur n'importe quelle image, vidéo, piste audio ou PDF pour l'exporter hors de Noteelus.

::media{light="/assets/comp-files-gallery.jpg?v=6" dark="/assets/comp-files-gallery-dark.jpg?v=6" alt="Galerie unifiée Médias de Noteelus affichant photos, GIF, vidéos, mémos vocaux et PDF." caption="Parcourez toutes vos photos, vidéos, notes vocales et PDF dans la galerie Médias."}
