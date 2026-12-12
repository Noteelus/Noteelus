# Configuration du forum Communauté (`/community/`) sur Firebase Spark (100 % gratuit)

Ce guide explique comment activer l'espace **Community** (*Questions / Ideas / Bugs*) sur `https://noteelus.github.io/community/` en restant **strictement sur le plan gratuit Firebase Spark** (aucune carte bancaire, aucune facturation possible).

---

## 1. Créer un nouveau projet Firebase (plan Spark uniquement)

1. Allez sur [console.firebase.google.com](https://console.firebase.google.com/) → **Ajouter un projet** (ex. `noteelus-community`).
2. **Important :** créez un **nouveau projet dédié** et n'associez **aucun compte de facturation Google Cloud**. Tant que le projet reste sur le plan **Spark**, Google ne peut jamais vous facturer.
3. Désactivez Google Analytics lors de la création (inutile et garde la page légère).

---

## 2. Activer la connexion Google (Authentication)

1. Menu **Build → Authentication → Get started**.
2. Onglet **Sign-in method** → activez **Google**, indiquez l'e-mail d'assistance (`noteelus-support@googlegroups.com`), puis **Save**.
3. Onglet **Settings → Authorized domains** → cliquez sur **Add domain** et ajoutez `noteelus.github.io` (`localhost` et `127.0.0.1` sont déjà autorisés pour les tests locaux).

---

## 3. Créer Cloud Firestore + coller les règles & index

1. Menu **Build → Firestore Database → Create database**.
2. Choisissez **Standard edition** → emplacement Europe (`eur3` ou `europe-west1`) → **Start in production mode**.
3. Onglet **Rules** : copiez tout le contenu de `docs/firebase/firestore.rules` et cliquez sur **Publish**.
4. Onglet **Indexes → Composite** : créez les 2 index définis dans `docs/firebase/firestore.indexes.json` sur la collection `threads` :
   - **Index 1 :** `category` (`Ascending`) + `lastActivityAt` (`Descending`)
   - **Index 2 :** `category` (`Ascending`) + `voteCount` (`Descending`)
   *(Ou déployez-les via `firebase deploy --only firestore` si vous utilisez Firebase CLI.)*

---

## 4. Copier la configuration Web dans le site

1. Dans Firebase Console, cliquez sur l'icône engrenage **Project Settings → General → Your apps → Web (`</>`)**.
2. Enregistrez l'app (ex. `noteelus-web`, **sans** Firebase Hosting).
3. Copiez les 4 valeurs (`apiKey`, `authDomain`, `projectId`, `appId`) dans `site/community/firebase-config.js` :

```js
window.NOTEELUS_FIREBASE_CONFIG = {
  apiKey: "...",
  authDomain: "noteelus-community.firebaseapp.com",
  projectId: "noteelus-community",
  appId: "..."
};
```

---

## 5. Définir votre compte Admin (modération)

1. Ouvrez la page `/community/` (localement ou après publication) et connectez-vous une première fois avec votre compte Google.
2. Dans Firebase Console → **Authentication → Users**, copiez votre **User UID**.
3. Collez ce UID à deux endroits :
   - Dans `site/community/firebase-config.js` (`window.NOTEELUS_COMMUNITY_ADMINS`), pour afficher les boutons admin dans l'interface.
   - Dans les **Firestore Rules** (`function isAdmin()`) en remplaçant `'REPLACE_WITH_YOUR_ADMIN_UID'`, puis cliquez sur **Publish** (c'est cette règle serveur qui protège réellement la modération).

---

## 6. Optionnel : Activer App Check (anti-bot gratuit)

1. Dans Firebase Console → **Build → App Check**, enregistrez votre app Web avec **reCAPTCHA v3** (gratuit sur Spark).
2. Collez la clé publique du site reCAPTCHA v3 dans `window.NOTEELUS_APP_CHECK_KEY` dans `site/community/firebase-config.js`.

---

## 7. Publier sur `https://noteelus.github.io/`

Une fois `site/community/firebase-config.js` rempli :

```bash
./tools/site/sync_public_repo.sh
```
