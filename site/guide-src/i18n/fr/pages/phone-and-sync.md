# Synchronisation ordinateur et mobile

Rédigez à votre bureau sur Mac, Windows ou Linux, retrouvez les mêmes notes sur votre téléphone Android, ou ouvrez-les dans un navigateur avec **Noteelus Anywhere** (`/anywhere/`).

## 1. Installer Noteelus sur téléphone Android par QR code

Si Noteelus est déjà installé sur votre ordinateur Mac, Windows ou Linux, vous pouvez transférer l'application Android directement sur votre réseau Wi-Fi domestique :

1. Ouvrez **Réglages → Installer sur mon téléphone** sur votre ordinateur.
2. Scannez le QR code avec l'appareil photo de votre téléphone Android (les deux appareils doivent être sur le même réseau Wi-Fi).
3. Ouvrez le lien, autorisez l'installation lorsqu'elle est demandée et lancez Noteelus.
4. Si votre ordinateur est connecté à Google Drive, connectez-vous au même compte Google sur votre téléphone pour récupérer vos notes.

Sur mobile et sur le web, ouvrez **Réglages → Notes et données → Installer sur mon ordinateur** pour partager, copier ou ouvrir directement les liens d'installation pour macOS, Windows et Linux.

::media{light="/assets/guide/guide-phone-install.jpg?v=3" dark="/assets/guide/guide-phone-install-dark.jpg?v=3" alt="Fenêtre Installer sur mon téléphone de Noteelus affichant un QR code et les étapes d'installation sur Android." caption="Envoyez le programme d'installation Android directement depuis votre ordinateur via le Wi-Fi local avec un QR code."}

## 2. Noteelus Anywhere (application web)

Ouvrez [Noteelus Anywhere](/anywhere/) dans n'importe quel navigateur moderne pour lire et modifier vos notes synchronisées via Google Drive et vos coffres chiffrés sans installer d'application :

- **Session limitée à l'onglet** : les rechargements restent connectés dans le même onglet, avec une option **Se souvenir de cet appareil** (désactivée par défaut) pour se reconnecter en un clic.
- **Lecture chiffrée en mémoire** : les photos, pistes audio et vidéos chiffrées sont déchiffrées directement en RAM sans cache non chiffré sur le disque.

## 3. Synchroniser entre appareils avec Google Drive & Agenda

La synchronisation avec Google Drive et Google Agenda est facultative. Lorsque vous l'activez dans **Réglages → Google Drive & Agenda** :

- **Limité à son propre dossier Drive** : Noteelus crée un unique dossier `Noteelus` dans votre Google Drive et n'a accès qu'aux fichiers qu'il y crée. Il ne peut voir aucun autre fichier ni aucune autre photo de votre Drive.
- **Synchronisation directe** : les données circulent directement entre vos appareils et votre Google Drive, sans aucun serveur intermédiaire Noteelus.
- **Un compte Google par Espace** : synchronisez **Personnel** avec votre Gmail personnel, **Travail** avec votre compte professionnel, et gardez un Espace privé strictement en **Local uniquement**.
- **Connexion unique pour Agenda et Drive** : une seule connexion Google autorise à la fois Drive et Google Agenda (vous pouvez aussi ajouter des comptes dédiés à l'agenda). Les magnets, tâches, objectifs et notes épinglées se synchronisent en privé dans votre dossier Drive `Noteelus`.
- **Protection contre les conflits** : si vous modifiez la même note hors ligne sur deux appareils, Noteelus conserve les deux versions au lieu d'écraser votre travail en silence.
- **Bibliothèque BD et ordre de l'Explorateur** : progression de lecture, signets, métadonnées (`comics-state.json`), catalogue des dossiers externes (`comics-catalog.json`), vecteurs sémantiques BD (`comic-semantic-index.nidx`) et ordre manuel de l'Explorateur se synchronisent via votre Google Drive. Sur le même Wi-Fi, activez aussi le serveur LAN dans **Bibliothèque → Sources** pour diffuser vos BD vers iPad, Android ou un autre ordinateur.
- **iOS et iPadOS via SideStore** : un `.ipa` non signé est publié avec la source SideStore `https://noteelus.github.io/ios/source.json` pour une installation sans fil.

> [!tip] Déconnexion propre sur un seul appareil
> Se déconnecter de Google Drive dans les Réglages ne déconnecte que cet appareil. Une option vous laisse choisir entre conserver vos notes locales sur l'appareil ou les retirer proprement.

## 4. Économiser l'espace téléphone avec le stockage intelligent

Dans **Réglages → Google Drive → Stockage par défaut**, choisissez comment les pièces jointes sont conservées sur chaque appareil :

- **Garder en local** : conserve chaque photo, vidéo et PDF téléchargés hors ligne sur cet appareil.
- **Médias volumineux sur Drive (≥ 3 Mo)** : garde les petites images en local tout en laissant les vidéos et gros fichiers sur Drive, avec lecture vidéo en streaming à la demande.
- **En ligne uniquement (Drive)** : réduit au minimum l'espace utilisé sur l'appareil en ne récupérant les pièces jointes qu'au moment où vous les ouvrez.

::media{light="/assets/comp-mobile.jpg?v=7" dark="/assets/comp-mobile-dark.jpg?v=7" alt="Noteelus sur Android affichant une note de voyage synchronisée." caption="Consultez et modifiez vos notes synchronisées sur téléphones et tablettes Android (support iPhone et iPad en cours de développement)."}

## 5. Mises à jour delta rapides et sauvegardes ZIP locales

Sur macOS, Windows, Linux et Android, Noteelus télécharge automatiquement des **mises à jour delta** compactes entre les versions récentes, et revient au programme d'installation complet si nécessaire.

Même sans Google Drive, vous pouvez sauvegarder ou exporter tout votre carnet à tout moment :

- **Sauvegarde automatique en ZIP** : choisissez un dossier sur votre ordinateur ou disque externe dans **Réglages → Sauvegarde automatique** pour enregistrer régulièrement des archives `.zip` (les 7 dernières sont conservées).
- **Exporter en PDF ou image** : enregistrez n'importe quelle note en PDF imprimable (avec tableaux, graphiques et cartes cadrées) ou en image haute résolution.
- **Télécharger en Markdown + `media/`** : exportez une note, un dossier, un conteneur ou tout un Espace. Les photos, vidéos et PDF associés sont regroupés automatiquement dans un dossier `media/` à l'intérieur d'une archive `.zip` pour rester lisibles partout.
