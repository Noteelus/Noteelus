# Installer Noteelus sur iPad, sans payer (0 €)

Deux routes : **Xcode et un câble** (recommandée), ou un fichier **`.ipa`** pour SideStore ou AltStore (plus fragile). Dans les deux cas, l'app signée avec un compte Apple gratuit cesse de s'ouvrir au bout de **7 jours** et doit être renouvelée.

---

## 1. Ce qu'il faut

- Un Mac Apple silicon avec **Xcode** (App Store), ouvert au moins une fois.
- Un JDK 21 (Corretto 21 ou celui d'Android Studio).
- L'iPad et un câble USB.
- Un identifiant Apple gratuit.

Limites d'un compte gratuit ([page Apple](https://developer.apple.com/support/compare-memberships/), lue le 24 décembre 2026) : profils valables 7 jours, 3 apps par appareil, 3 appareils, 10 identifiants d'app (App ID).

---

## 2. Route 1 : Xcode et le script (recommandée)

### 2.1 Essayer dans le simulateur (aucun compte nécessaire)

```bash
tools/ios/build-ipa.sh sim
tools/ios/build-ipa.sh sim "iPad mini (A17 Pro)"   # un simulateur précis
```

### 2.2 Préparer la signature (une seule fois)

1. Xcode → **Settings → Accounts** → **+** → votre identifiant Apple.
2. Même écran → **Manage Certificates** → **+** → **Apple Development**.
3. Lisez votre identifiant d'équipe (les 10 caractères après `OU=`) :

```bash
security find-certificate -c "Apple Development" -p | openssl x509 -noout -subject
```

Ne choisissez pas l'équipe dans l'onglet *Signing & Capabilities* du projet : Xcode l'écrirait dans un fichier suivi par git. Le script la range dans `iosApp/Configuration/Local.xcconfig`, ignoré par git.

### 2.3 Installer sur l'iPad

1. Branchez l'iPad, déverrouillez-le, touchez **Se fier à cet ordinateur**.
2. La première fois (remplacez les `X` par votre identifiant d'équipe) :

```bash
TEAM_ID=XXXXXXXXXX tools/ios/build-ipa.sh device
```

3. Les fois suivantes :

```bash
tools/ios/build-ipa.sh device
DEVICE="Mon iPad" tools/ios/build-ipa.sh device   # si plusieurs appareils : le nom de l'iPad
```

4. Sur l'iPad, la première fois :
   - **Réglages → Confidentialité et sécurité → Mode développeur** : activer, redémarrer, confirmer (iPadOS 16 et plus). L'option n'apparaît qu'après un premier branchement au Mac avec Xcode.
   - **Réglages → Général → VPN et gestion de l'appareil** : faire confiance à votre compte.
5. Si l'installation ou le lancement a échoué à cause de ces réglages, relancez la commande.

### 2.4 Renouveler tous les 7 jours

Relancez `tools/ios/build-ipa.sh device`. L'app est réinstallée par-dessus, les notes restent. **Ne supprimez pas l'app** : ses notes partiraient avec elle.

---

## 3. Route 2 : le fichier `.ipa` (SideStore ou AltStore)

```bash
tools/ios/build-ipa.sh ipa
```

Le fichier `dist/Noteelus-<version>-ios-unsigned.ipa` n'est pas signé : SideStore ou AltStore le signent avec votre identifiant Apple à l'installation.

Cette route n'a **pas été essayée** avec Noteelus, et elle dépend d'outils tiers. Prenez-les seulement sur leurs sites officiels. Passer d'une route à l'autre peut créer une seconde app, vide (l'identifiant de l'app peut changer). Pour la même raison, la connexion à Google Drive et le trousseau (Keychain), où l'app garde ses secrets, peuvent ne plus fonctionner (non essayé). La route Xcode, elle, ne change pas l'identifiant.

### AltStore Classic

1. Sur le Mac, installez **AltServer** ([guide officiel](https://faq.altstore.io/altstore-classic/how-to-install-altstore-macos)).
2. Branchez l'iPad, activez la synchronisation Wi-Fi dans le Finder.
3. Menu AltServer → **Install AltStore** → votre iPad, puis faites confiance et activez le Mode développeur (voir 2.3, point 4).
4. Copiez le `.ipa` sur l'iPad, puis dans AltStore → **My Apps** → **+** (geste à vérifier, non relu dans la documentation).
5. Le renouvellement passe par AltServer. Depuis la version 2.3, un « Remote AltServer » permet aussi de se passer du Mac ; cette version demande iPadOS 17.4 ([notes de version](https://faq.altstore.io/release-notes/altstore)).

### SideStore

1. Sur le Mac, installez **iloader**, puis suivez le [guide officiel](https://docs.sidestore.io/docs/installation/install) pour installer SideStore.
2. SideStore exige une app VPN locale, **LocalDevVPN**, activée à chaque installation et renouvellement.
3. **Signalé, à vérifier :** en décembre 2026, Apple a retiré LocalDevVPN de l'App Store ([dépôt du projet](https://github.com/jkcoxson/LocalDevVPN)). Des utilisateurs citent un contournement avec WireGuard ([discussion](https://github.com/SideStore/SideStore/issues/1826), non essayé). La documentation de SideStore renvoie encore vers l'App Store ou AltStore PAL.
4. SideStore compte lui-même parmi les 3 apps : il reste 2 places.

---

## 4. Ce qui ne marche pas encore sur iPad

- Les dossiers chiffrés (conteneurs).
- L'Agenda avec Google Calendar et Tasks.
- Le déverrouillage par Face ID.
- La synchronisation en arrière-plan.
- Le partage en réseau local.
- La pression du stylet sur le tableau blanc.

Ce qui est là : le mode Tablette (la note et son éditeur côte à côte, **Réglages → Apparence → Mode tablette**) et la connexion à Google Drive par la fenêtre de connexion du système. Cette connexion n'a **pas encore été essayée** avec un vrai compte sur un iPad. L'état du jour est dans `docs/BACKLOG.md`.

---

## 5. Google Drive

1. **Rien à copier dans `local.properties`** pour iOS : le client OAuth iOS n'a pas de secret.
2. Dans [console.cloud.google.com](https://console.cloud.google.com/), projet `noteelus` → **Google Auth Platform → Audience** : l'état de publication doit être **In production**. En **Testing**, la connexion expire au bout de 7 jours ([documentation Google](https://developers.google.com/identity/protocols/oauth2)). C'était « In production » le 4 novembre (`docs/design/google-oauth-ids.md`) ; les noms de menus sont à vérifier dans la console.
3. Le client **Noteelus iOS** (**Google Auth Platform → Clients**) doit porter l'identifiant d'app `com.melanoxy.noteelus.Noteelus`.

---

## 6. Dépannage

| Problème | Que faire |
|---|---|
| « Développeur non approuvé » | Réglages → Général → VPN et gestion de l'appareil → faire confiance. |
| L'app ne s'ouvre plus après quelques jours | Profil expiré : relancez `tools/ios/build-ipa.sh device`, sans supprimer l'app. |
| « no team », « requires a development team » ou « No Account for Team » | Refaites le 2.2. Vérifiez la ligne `TEAM_ID=` de `iosApp/Configuration/Local.xcconfig` (le `OU=`, pas le code entre parenthèses). Pour la corriger, relancez avec `TEAM_ID=` suivi du bon identifiant : il remplace l'ancien. |
| « Unable to log in with account », « login details … were rejected » | La session de Xcode a expiré : Xcode → Settings → Accounts, sélectionnez le compte et reconnectez-vous, puis relancez le script. |
| Appareil introuvable | Câble, iPad déverrouillé, « Se fier à cet ordinateur », puis `xcrun devicectl list devices`. |
| Identifiant d'app refusé (« bundle identifier is not available ») | Voir ci-dessous. |
| « maximum number of apps » ou « App IDs » | Supprimez une autre app installée avec ce compte, ou attendez 7 jours pour les App ID. |

**Identifiant d'app refusé :** ajoutez à `iosApp/Configuration/Local.xcconfig` une ligne avec un suffixe à vous :

```
BUNDLE_ID=com.melanoxy.noteelus.Noteelus.perso
```

Puis, dans la console Google, mettez ce même identifiant dans le client **Noteelus iOS**, sans quoi la connexion à Drive risque d'échouer (le changement peut mettre quelques heures à s'appliquer). Gardez ensuite ce suffixe : en changer crée une autre app, avec ses propres notes.
