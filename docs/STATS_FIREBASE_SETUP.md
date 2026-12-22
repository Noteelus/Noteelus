# Configuration du tableau de bord Stats (100 % gratuit & frugal)

Ce guide explique comment activer la collecte quotidienne automatique des statistiques Noteelus vers Cloud Firestore (**plan gratuit Spark**), **sans aucun script de tracking, sans cookie et sans modification de la politique de confidentialité**.

### Architecture frugale
- **Compteurs agrégés anonymes sur le site web uniquement** (zéro cookie, zéro adresse IP, zéro empreinte, zéro tracking dans l'app desktop/mobile) : un ping `visits` par session et un ping `dl_total` par clic de téléchargement / plateforme vers `siteDaily/YYYY-MM-DD`.
- **1 GitHub Action quotidienne** (`site/.github/workflows/sync-stats.yml`, sur le dépôt **public** `Noteelus/noteelus.github.io`, donc minutes gratuites et illimitées).
- **2 écritures Firestore de synthèse par jour** (sur 20 000/jour gratuites) + **nettoyage automatique** des `siteDaily/YYYY-MM-DD` de plus de 35 jours :
  - `publicStats/summary` (< 1 Ko) : affiché discrètement dans `/community/` (1 lecture mise en cache 30 min en `sessionStorage`).
  - `adminStats/dashboard` (~30–80 Ko) : lisible uniquement par l'admin sur `https://noteelus.github.io/dashboard/` (`noindex`, non référencé dans le menu public ; `/stats/` redirige vers `/dashboard/`), avec en plus le **Live Today** lu depuis `siteDaily/{aujourd'hui}` et les **50 derniers crash events live** lus depuis `crashEvents` (3 lectures total par ouverture).
- **Événements de crash anonymes (`crashEvents/{eventId}`)** : envoi automatique au redémarrage après un plantage (désactivable dans *Paramètres → À propos*), messages d'exception toujours retirés via `withoutMessages`, dédup + plafond 5/jour/appareil, et purge automatique dans `sync_stats.py` (> 30 jours ou > 500 documents).
- Les historiques de plus de 400 jours sont archivés automatiquement par année dans `adminStats/archive_YYYY`.
- **Auto-entretien permanent :** si aucun commit n'a eu lieu sur `main` depuis 45 jours, le workflow pousse un commit vide `[skip ci]` (sans redéployer GitHub Pages) pour éviter que GitHub ne mette le cron en pause après 60 jours. La clé Service Account Firebase n'expire pas.

---

## 1. Publier les nouvelles règles Firestore

1. Ouvrez [console.firebase.google.com](https://console.firebase.google.com/) → projet `noteelus-community`.
2. Allez dans **Build → Firestore Database → Rules**.
3. Remplacez le contenu par celui de `docs/firebase/firestore.rules` (qui ajoute `publicStats`, `adminStats` et `crashEvents` en création validée / lecture & suppression admin uniquement).
4. Dans **Firestore Database → Indexes → Single-field**, désactivez l'indexation sur `crashEvents.stackTrace` (ou déployez `docs/firebase/firestore.indexes.json`).
5. Cliquez sur **Publish**.

---

## 2. Générer la clé Service Account & l'ajouter à GitHub

1. Dans Firebase Console : **Project Settings (engrenage) → Service accounts → Generate new private key**.
2. Téléchargez le fichier JSON (ne le committez jamais dans git).
3. Ajoutez-le comme secret GitHub sur `Noteelus/noteelus.github.io` :

```bash
gh secret set FIREBASE_SERVICE_ACCOUNT --repo Noteelus/noteelus.github.io < ~/Downloads/noteelus-community-firebase-adminsdk-*.json
```

*(Optionnel : supprimez ensuite le fichier JSON téléchargé de `~/Downloads`.)*

---

## 3. Connecter Google Search Console (gratuit, 0 cookie)

Réutilise le **même Service Account** — aucun nouveau secret à créer.

1. Dans [Google Cloud Console](https://console.cloud.google.com/) (projet `noteelus-community`), activez **Google Search Console API** (`webmasters.googleapis.com`).
2. Copiez l'adresse `client_email` du Service Account (visible dans Firebase → *Service accounts*, format `firebase-adminsdk-...@noteelus-community.iam.gserviceaccount.com`).
3. Dans [Google Search Console](https://search.google.com/search-console) → sélectionnez `https://noteelus.github.io/` → **Paramètres → Utilisateurs et autorisations → Ajouter un utilisateur**.
4. Collez le `client_email` avec l'autorisation **Restreint** (lecture seule).

Le script détecte automatiquement la propriété (`https://noteelus.github.io/` ou `sc-domain:noteelus.github.io`). Si vous utilisez une autre URL, définissez la variable GitHub `GSC_SITE_URL`.

---

## 4. Optionnel : Trafic GitHub 14 jours (vues, clones, referrers)

Le `GITHUB_TOKEN` par défaut des Actions ne donne pas accès à `/traffic/*`. Pour activer les vues et referrers GitHub :

1. GitHub → **Settings → Developer settings → Fine-grained tokens → Generate new token**.
2. Ciblez uniquement le dépôt `Noteelus/noteelus.github.io`.
3. Permissions du dépôt : **Administration → Read-only**.
4. Ajoutez le token comme secret :

```bash
gh secret set GH_TRAFFIC_TOKEN --repo Noteelus/noteelus.github.io
```

---

## 5. Lancer la première synchronisation

```bash
gh workflow run sync-stats.yml --repo Noteelus/noteelus.github.io
```

Puis vérifiez le résultat :
- **Stats publiques :** `https://noteelus.github.io/community/` (bandeau compact en haut de la page).
- **Dashboard privé admin :** `https://noteelus.github.io/dashboard/` (ou via le bouton **Dashboard** qui apparaît à côté de votre badge **Team** dans `/community/` une fois connecté).

### Test local sans écrire dans Firestore

```bash
python3 site/scripts/sync_stats.py --dry-run
```
