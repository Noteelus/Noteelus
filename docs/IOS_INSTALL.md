# Installer Noteelus sur iPad, sans payer (0 €)

Deux routes : **Xcode et un câble** (la seule essayée), ou **SideStore**, qui renouvelle et met à jour l'app par Wi-Fi mais dépend d'outils tiers. Dans les deux cas, l'app signée avec un compte Apple gratuit cesse de s'ouvrir au bout de **7 jours** et doit être renouvelée.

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

## 3. Route 2 : SideStore, sans câble après la première fois

SideStore est une app tierce qui signe Noteelus sur l'iPad même, avec votre identifiant Apple gratuit, et le renouvelle par Wi-Fi. Elle lit une « source » : un fichier que Noteelus publie et qui annonce chaque version.

Cette route n'a **pas été essayée** avec Noteelus. Ce qui suit a été lu dans la documentation et le code de SideStore le 24 décembre 2026.

### 3.1 Ce qu'elle donne, et ce qu'elle ne donne pas

| | |
|---|---|
| Renouvellement des 7 jours | Sur l'iPad, par Wi-Fi, sans le Mac. SideStore le fait en arrière-plan quand iPadOS lui en laisse l'occasion ; un raccourci programmé le rend plus sûr (3.4). |
| Nouvelle version de Noteelus | SideStore affiche une notification « New Update Available » ; il reste à ouvrir SideStore et à toucher **Update**. Rien ne s'installe tout seul. |
| Le Mac | Nécessaire la première fois (3.2). Il peut le redevenir : le fichier d'appairage que SideStore utilise peut cesser de marcher après une mise à jour d'iPadOS ou une réinitialisation. |
| Vos notes | SideStore installe Noteelus sous un autre identifiant (le vôtre, suivi de l'identifiant de votre équipe Apple). C'est donc **une autre app** que celle installée par Xcode, avec ses propres notes. Pour passer de l'une à l'autre, synchronisez avec Google Drive avant. |
| Places | Un compte gratuit a 3 apps par appareil, et SideStore en est une. 10 identifiants d'app par période de 7 jours. |
| Google Drive | La connexion passe par la feuille de connexion du système et ne dépend pas de l'identifiant de l'app : elle devrait marcher. Non essayé sous SideStore. |

Risques connus à cette date :

- **LocalDevVPN**, l'app VPN locale que SideStore exige à chaque installation et renouvellement, a été signalée retirée de l'App Store ([dépôt du projet](https://github.com/jkcoxson/LocalDevVPN)). Qui l'a déjà téléchargée la retrouve dans ses achats. La documentation de SideStore cite aussi AltStore PAL (Union européenne) comme moyen de l'obtenir, et un réglage avec WireGuard, donné comme ancien et peu fiable ([discussion](https://github.com/SideStore/SideStore/issues/1826)). **Vérifiez d'abord que vous pouvez l'installer** : sans elle, cette route s'arrête là.
- SideStore **0.6.4 et plus ancien ne se connectent plus** au compte Apple. Prenez la version 0.7.0-alpha ou plus récente sur la [page des versions](https://github.com/SideStore/SideStore/releases).
- Un rapport ouvert décrit un renouvellement qui échoue sur un iPad sous iPadOS 27.3 ([#1847](https://github.com/SideStore/SideStore/issues/1847)). Un seul rapport, non confirmé.

### 3.2 Installer SideStore (une fois, avec le Mac)

Suivez le [guide officiel](https://docs.sidestore.io/docs/installation/install). En résumé :

1. Sur l'iPad, installez **LocalDevVPN**.
2. Sur le Mac, installez **iloader** depuis le site de SideStore. Branchez l'iPad, connectez-vous dans iloader avec votre identifiant Apple, choisissez l'iPad puis **Install SideStore**.
3. Sur l'iPad : Réglages → Général → **VPN et gestion de l'appareil** → faites confiance au profil ; le Mode développeur est déjà actif si vous avez suivi la route 1.
4. Dans iloader : **Manage Pairing File** → **Place**, à côté de SideStore.
5. Sur l'iPad : activez le VPN, ouvrez SideStore, connectez-vous avec **le même identifiant Apple**, puis touchez le compteur « 7 DAYS » à côté de SideStore pour le renouveler une première fois.

SideStore garde votre identifiant Apple et son mot de passe dans le trousseau de l'iPad. Sa documentation dit que l'identifiant peut être un second compte, distinct de celui de l'iPad.

### 3.3 Ajouter Noteelus

La source de Noteelus n'est **pas encore en ligne**. Une fois publiée, son adresse ne changera plus (SideStore reconnaît une source à son adresse) :

```text
https://noteelus.github.io/ios/source.json
```

Dans SideStore, ajoutez cette adresse comme source. Ou ouvrez sur l'iPad le lien `sidestore://source?url=https://noteelus.github.io/ios/source.json` (SideStore doit déjà être installé). Puis installez Noteelus **depuis cette source** : une app installée à partir d'un fichier `.ipa` ne reçoit pas les mises à jour de la source.

Laissez la case qui ajoute l'identifiant d'équipe (« Append Team ID ») comme elle est : décochée, le renouvellement viserait un autre identifiant et l'app expirerait ([#1831](https://github.com/SideStore/SideStore/issues/1831)).

### 3.4 Renouveler sans y penser

- Le VPN doit être actif et l'iPad en Wi-Fi au moment du renouvellement.
- Noteelus doit être fermé : SideStore saute les apps en cours d'utilisation.
- SideStore fournit une action **Refresh All Apps** pour l'app Raccourcis. Une automatisation quotidienne, à une heure où l'iPad est déverrouillé, renouvelle sans attendre le bon vouloir d'iPadOS (un rapport dit qu'elle échoue sur un iPad verrouillé, [#1723](https://github.com/SideStore/SideStore/issues/1723)).
- Une app expirée ne s'ouvre plus, mais **ne la supprimez pas** : renouvelez-la ou réinstallez-la par-dessus, ses notes partiraient avec elle.

### 3.5 Publier une version (pour qui construit Noteelus)

```bash
tools/ios/build-ipa.sh ipa
```

```bash
tools/ios/sidestore_source.py dist/Noteelus-<version>-ios-unsigned.ipa
```

Le premier écrit `dist/Noteelus-<version>-ios-unsigned.ipa`, non signé : SideStore le signe sur l'iPad. Le second lit ce fichier et écrit la source (`dist/sidestore/source.json` par défaut, `--out site/ios/source.json` pour celle du site). Il refuse un `.ipa` signé, qui porterait le profil et les appareils de son auteur.

Deux règles, que le script vérifie :

- chaque version publiée a un numéro **plus grand** que la précédente : SideStore ne propose une mise à jour que dans ce cas ;
- le `.ipa` est mis en ligne **avant** la source : SideStore refuse un téléchargement qui n'a pas la taille, la version et l'empreinte annoncées.

### 3.6 AltStore Classic

Autre outil, même fichier `.ipa`. Il passe par **AltServer** sur le Mac ([guide officiel](https://faq.altstore.io/altstore-classic/how-to-install-altstore-macos)) : l'installation et le renouvellement demandent le Mac allumé sur le même réseau Wi-Fi. Non essayé.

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
| « Java heap space » pendant `linkReleaseFrameworkIosArm64` | L'assemblage final de l'app demande environ 12 Go de mémoire à Gradle. Le projet en demande 16 pour `device` et `ipa` ; fermez les autres compilations en cours et relancez. |
| Identifiant d'app refusé (« bundle identifier is not available ») | Voir ci-dessous. |
| « maximum number of apps » ou « App IDs » | Supprimez une autre app installée avec ce compte, ou attendez 7 jours pour les App ID. |

**Identifiant d'app refusé :** ajoutez à `iosApp/Configuration/Local.xcconfig` une ligne avec un suffixe à vous :

```
BUNDLE_ID=com.melanoxy.noteelus.Noteelus.perso
```

Puis, dans la console Google, mettez ce même identifiant dans le client **Noteelus iOS**, sans quoi la connexion à Drive risque d'échouer (le changement peut mettre quelques heures à s'appliquer). Gardez ensuite ce suffixe : en changer crée une autre app, avec ses propres notes.
