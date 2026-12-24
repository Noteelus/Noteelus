# Guide complet : publier Noteelus sur `https://noteelus.github.io/` (100 % gratuit sur GitHub)

Ce guide explique l'architecture en place pour **`https://noteelus.github.io/`** :
- **Dépôt privé (`MattAzerty/Noteelus`)** : contient le code source de l'application, `site-teaser/` (page d'attente publiée pendant le développement) et `site/` (le site vitrine complet + README prêt pour le lancement public).
- **Dépôt public (`Noteelus/noteelus.github.io`)** : sert actuellement la **page teaser** sur `https://noteelus.github.io/` (avec `privacy.html` et `terms.html` valides pour Google OAuth), **sans binaires ni captures de l'app tant que Noteelus n'est pas finalisé**.

---

## Quand vous serez prêt pour le lancement public

### 1. Remplacer la page teaser par le site complet (`site/`)
Depuis la racine du repo privé `Noteelus` :
```bash
# Aperçu des modifications sans pousser (optionnel)
./tools/site/sync_public_repo.sh --dry-run

# Synchronise site/, régénère /release-notes/ et déploie https://noteelus.github.io/
./tools/site/sync_public_repo.sh
```
GitHub Actions (`.github/workflows/pages.yml`) mettra automatiquement en ligne le site complet, la page `/download/`, les `/release-notes/` et le README détaillé.

### 2. Publier la première GitHub Release (Mac Apple Silicon & Intel, Windows, Linux, Android)
La page `https://noteelus.github.io/download/` détecte le système du visiteur et récupère automatiquement les liens depuis `Noteelus/noteelus.github.io/releases/latest` selon ces motifs de noms :
- macOS (Apple Silicon) : `*mac-apple-silicon*.pkg`
- macOS (Intel) : `*mac-intel*.pkg`
- Windows : `*windows*.exe`
- Linux (x86_64) : `*linux-x86_64*.AppImage`
- Android : `*android*.apk`

```bash
# 1. Construire les installeurs dans dist/
./tools/release.sh

# 2. (Optionnel si Docker est lancé) Smoke test du binaire Linux
./tools/installer/test-linux.sh

# 3. Publier la release sur Noteelus/noteelus.github.io (installeurs + .zsync AppImage + deltas .ndelta)
VERSION=$(sed -n 's/.*packageVersion = "\(.*\)".*/\1/p' composeApp/build.gradle.kts)
EXTRA_ASSETS=()
[ -f "dist/Noteelus-$VERSION-linux-x86_64.AppImage.zsync" ] && EXTRA_ASSETS+=("dist/Noteelus-$VERSION-linux-x86_64.AppImage.zsync")
for d in dist/Noteelus-delta-*-to-"$VERSION"-*.ndelta; do
  [ -f "$d" ] && EXTRA_ASSETS+=("$d")
done
gh release create "v$VERSION" \
  "dist/Noteelus-$VERSION-mac-apple-silicon.pkg" \
  "dist/Noteelus-$VERSION-mac-intel.pkg" \
  "dist/Noteelus-$VERSION-windows.exe" \
  "dist/Noteelus-$VERSION-linux-x86_64.AppImage" \
  "dist/Noteelus-$VERSION-android.apk" \
  "${EXTRA_ASSETS[@]}" \
  --repo Noteelus/noteelus.github.io \
  --title "Noteelus $VERSION" \
  --notes "See full changelog at https://noteelus.github.io/release-notes/#v$VERSION"
```

---

## Mettre à jour Google Cloud Console (OAuth)
Dès maintenant (même avec la page teaser en ligne, puisque `privacy.html` et `terms.html` sont déjà publiés sur `https://noteelus.github.io/`), vous pouvez configurer **Google Cloud Console → Projet `noteelus` → Google Auth Platform / Branding** :
- **Application home page** : `https://noteelus.github.io/`
- **Privacy policy link** : `https://noteelus.github.io/privacy.html`
- **Terms of service link** : `https://noteelus.github.io/terms.html`
- **Authorized domains** : `noteelus.github.io`

---

## Workflow à chaque nouvelle version
1. Ajoutez la section `## [X.Y.Z] - AAAA-MM-JJ` en haut de **`site/CHANGELOG.md`**.
2. Compilez les installeurs (`./tools/release.sh`) et publiez la release (`gh release create ... --repo Noteelus/noteelus.github.io`) **avant** de synchroniser le site public, afin que les applications détectant la mise à jour ne tombent jamais sur des liens 404.
3. Exécutez `./tools/site/sync_public_repo.sh` : le script régénère automatiquement `/release-notes/` ainsi que **`site/update.json`** (avec les tailles et sommes SHA-256 calculées depuis `dist/`) puis déploie sur `https://noteelus.github.io/`.

*(Si l'UI change beaucoup, vous pouvez aussi regénérer les captures Retina & GIFs dans `site/assets/` via `NOTEELUS_CAPTURE_SHOWCASE=1 ./gradlew :composeApp:desktopTest --tests "com.melanoxy.noteelus.app.ShowcaseCaptureTest"` puis `./tools/site/build_media.sh`.)*
