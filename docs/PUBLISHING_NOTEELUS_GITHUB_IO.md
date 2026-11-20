# Guide complet : publier Noteelus sur `https://noteelus.github.io/` (100 % gratuit sur GitHub)

Ce guide explique pas à pas comment mettre en ligne le site vitrine, le README de présentation, les notes de version et les téléchargements de Noteelus sur **`https://noteelus.github.io/`** sans acheter de nom de domaine ni payer d'hébergement, tout en gardant le dépôt principal de code source (`MattAzerty/Noteelus`) **privé**.

---

## Vue d'ensemble de l'architecture GitHub (0 €)

- **Dépôt privé (`MattAzerty/Noteelus`)** : contient tout le code source, les outils de build (`tools/release.sh`) et le dossier source du site (`site/`).
- **Organisation gratuite (`noteelus`) + dépôt public (`noteelus/noteelus.github.io`)** :
  - Sert le site vitrine en HTTPS sur **`https://noteelus.github.io/`** via **GitHub Pages** (déployé automatiquement par GitHub Actions).
  - Sert les installeurs (`.pkg`, `.exe`, `.apk`) via **GitHub Releases** (jusqu'à 2 Go par fichier, bande passante illimitée).
  - Héberge le README vitrine en anglais et en français, les **GitHub Issues** pour le support utilisateur, ainsi que `privacy.html` et `terms.html` pour l'écran de consentement Google OAuth.

> **Important :** sur un compte GitHub gratuit, **GitHub Pages** et les **Releases publiques** nécessitent que le dépôt `noteelus/noteelus.github.io` soit **Public**. Ne copiez jamais de code source confidentiel ni de secrets (`local.properties`, clés privées) dans `site/`.

---

## Étape 1 — Créer l'organisation `noteelus` et le dépôt `noteelus.github.io`

1. Connectez-vous sur [github.com](https://github.com) avec votre compte `MattAzerty`.
2. Ouvrez [github.com/organizations/plan](https://github.com/organizations/plan) → choisissez **Create a free organization** (Free — \$0/month).
3. Nom de l'organisation : **`noteelus`** (vérifié disponible). Email de contact : `noteelus-support@googlegroups.com`. Validez.
4. Dans l'organisation `noteelus`, cliquez sur **New repository** :
   - **Owner** : `noteelus`
   - **Repository name** : **`noteelus.github.io`** *(exactement ce nom pour obtenir l'URL racine `https://noteelus.github.io/`)*
   - **Visibility** : **Public**
   - Laissez décochés `Add a README`, `.gitignore` et `License` (ou initialisez une branche vide).

*(Alternative CLI si vous préférez créer le repo une fois l'organisation `noteelus` créée :)*
```bash
gh repo create noteelus/noteelus.github.io --public --description "Noteelus — Local-first notes with live formulas, offline 3D maps & encrypted vaults"
```

---

## Étape 2 — Pousser le site et activer GitHub Pages

1. Depuis la racine du repo privé `Noteelus`, vérifiez le contenu prêt à publier dans `site/` puis synchronisez-le vers `noteelus/noteelus.github.io` :
   ```bash
   # Aperçu sans pousser (optionnel)
   ./tools/site/sync_public_repo.sh --dry-run

   # Premier envoi vers https://github.com/noteelus/noteelus.github.io
   ./tools/site/sync_public_repo.sh
   ```
   *(Si le dépôt `noteelus/noteelus.github.io` est complètement vide sans branche `main`, faites la toute première initialisation manuellement une seule fois :)*
   ```bash
   WORK=$(mktemp -d)
   cp -R site/. "$WORK/"
   cd "$WORK"
   git init -b main
   git add -A
   git commit -m "feat: initial Noteelus website, README and release notes pipeline"
   git remote add origin https://github.com/noteelus/noteelus.github.io.git
   git push -u origin main
   ```

2. Activez **GitHub Pages** sur **`https://github.com/noteelus/noteelus.github.io/settings/pages`** :
   - **Build and deployment → Source** : choisissez **`GitHub Actions`** *(et non « Deploy from a branch » : le workflow `.github/workflows/pages.yml` régénère automatiquement `/release-notes/` depuis `CHANGELOG.md` avant publication)*.
   - Une fois le premier workflow terminé (onglet **Actions**, ~30 secondes), cochez **Enforce HTTPS** dans *Settings → Pages*.

3. Vérifiez toutes les URLs en ligne :
   - `https://noteelus.github.io/`
   - `https://noteelus.github.io/download/`
   - `https://noteelus.github.io/release-notes/`
   - `https://noteelus.github.io/privacy.html`
   - `https://noteelus.github.io/terms.html`
   - `https://github.com/noteelus/noteelus.github.io` (le README vitrine avec les GIFs animés)

---

## Étape 3 — Publier la première GitHub Release (Mac, Windows, Android)

La page `https://noteelus.github.io/download/` détecte automatiquement le système du visiteur et interroge l'API GitHub de `noteelus/noteelus.github.io/releases/latest` pour récupérer les liens directs de téléchargement selon les motifs de nom suivants :

- macOS : `*mac*.pkg` (ex. `Noteelus-1.0.43-mac-apple-silicon.pkg`)
- Windows : `*windows*.exe` (ex. `Noteelus-1.0.43-windows.exe`)
- Android : `*android*.apk` (ex. `Noteelus-1.0.43-android.apk`)

Pour publier une version depuis `Noteelus` :

```bash
# 1. Construire les installeurs (Mac .pkg, Windows .exe, Android .apk) dans dist/
./tools/release.sh

# 2. Publier la release sur le dépôt public noteelus/noteelus.github.io
VERSION=$(sed -n 's/.*packageVersion = "\(.*\)".*/\1/p' composeApp/build.gradle.kts)
gh release create "v$VERSION" \
  "dist/Noteelus-$VERSION-mac-apple-silicon.pkg" \
  "dist/Noteelus-$VERSION-windows.exe" \
  "dist/Noteelus-$VERSION-android.apk" \
  --repo noteelus/noteelus.github.io \
  --title "Noteelus $VERSION" \
  --notes "See full changelog at https://noteelus.github.io/release-notes/#v$VERSION"
```

Dès que la release est en ligne, `/download/` affiche automatiquement le badge de version (`v1.0.43`) et pointe chaque bouton directement vers le bon binaire hébergé par GitHub.

---

## Étape 4 — Mettre à jour Google Cloud Console (OAuth) et l'ancien repo

Actuellement, `docs/design/google-oauth-ids.md` référence `https://mattazerty.github.io/noteelus-releases/`. Pour que l'écran de connexion Google Drive affiche **`noteelus.github.io`** au lieu de `mattazerty.github.io` :

1. Ouvrez **Google Cloud Console** → Projet **`noteelus`** → **Google Auth Platform / Branding** :
   - **Application home page** : `https://noteelus.github.io/`
   - **Privacy policy link** : `https://noteelus.github.io/privacy.html`
   - **Terms of service link** : `https://noteelus.github.io/terms.html`
   - **Authorized domains** : ajoutez `noteelus.github.io` (vous pouvez conserver `mattazerty.github.io` le temps de la transition).
   - **App logo** *(optionnel)* : vous pouvez importer `site/assets/icon-256.png`.
2. Enregistrez les modifications et mettez à jour la note dans `docs/design/google-oauth-ids.md`.
3. Sur l'ancien repo `MattAzerty/noteelus-releases`, vous pouvez soit le supprimer s'il n'est plus utilisé, soit y laisser une simple redirection `<meta http-equiv="refresh" content="0; url=https://noteelus.github.io/">` si vous y activez Pages un jour.

---

## Étape 5 — Workflow à chaque nouvelle version de Noteelus

1. Mettez à jour **`site/CHANGELOG.md`** en ajoutant une section `## [X.Y.Z] - AAAA-MM-JJ` en haut du fichier.
2. Compilez les installeurs dans le repo privé :
   ```bash
   ./tools/release.sh
   ```
3. Publiez la GitHub Release sur `noteelus/noteelus.github.io` (commande `gh release create ...` ci-dessus).
4. Synchronisez le site (met à jour `CHANGELOG.md`, régénère `/release-notes/index.html` et déploie automatiquement sur `https://noteelus.github.io/`) :
   ```bash
   ./tools/site/sync_public_repo.sh
   ```

---

## Bonus — Recapturer les screenshots & GIFs après une refonte UI

Toutes les captures du site et du README sont générées à la demande directement depuis la vraie UI Compose de Noteelus (sans lancer d'app manuellement) :

```bash
# 1. Capturer les screenshots Retina et séquences d'images dans build/showcase-raw/
NOTEELUS_CAPTURE_SHOWCASE=1 ./gradlew :composeApp:desktopTest --tests "com.melanoxy.noteelus.ShowcaseCaptureTest"

# 2. Encoder les JPG, vidéos MP4 et GIFs optimisés dans site/assets/
./tools/site/build_media.sh

# 3. Vérifier localement dans un navigateur puis synchroniser
python3 -m http.server 8765 --directory site
./tools/site/sync_public_repo.sh
```
