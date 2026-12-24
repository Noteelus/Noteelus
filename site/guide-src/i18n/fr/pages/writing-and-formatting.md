# Écriture, mise en forme et liens

Mettez vos notes en forme avec les boutons de la barre d'outils en bas, ou tapez directement en Markdown dans la vue partagée. Contrairement au Markdown strict, **un simple saut de ligne apparaît exactement là où vous appuyez sur Entrée**.

## Styles de texte, couleurs et surlignage

:::example[Styles de texte et couleurs en ligne]
**Gras**, *italique*, ***les deux***, ~~barré~~ et `code en ligne`.

:red[Urgent], :green[confirmé], :blue[référence], :hl[surligné] et :u[souligné].

Trajet : Paris -> Lisbonne.
---result---
**Gras**, *italique*, ***les deux***, ~~barré~~ et `code en ligne`.

:red[Urgent], :green[confirmé], :blue[référence], :hl[surligné] et :u[souligné].

Trajet : Paris -> Lisbonne.
:::

> [!note] Caractères littéraux
> Placez une barre oblique inverse `\` devant un symbole pour le garder tel quel en texte brut (par exemple `\$budget` ou `\*pas en italique\*`).

## Titres, listes et cases à cocher interactives

Commencez une ligne par `#` à `######` pour les titres, `-` pour les listes à puces, `1.` pour les listes numérotées et `- [ ]` ou `- [x]` pour des cases à cocher interactives cliquables directement sur la page.

:::example[Listes à cocher interactives]
- [x] Réserver l'hôtel à Alfama
- [ ] Télécharger la carte hors ligne
- [ ] Emporter l'adaptateur universel
---result---
- [x] Réserver l'hôtel à Alfama
- [ ] Télécharger la carte hors ligne
- [ ] Emporter l'adaptateur universel
:::

## Encadrés et sections repliables

Utilisez des encadrés (`tip`, `note`, `important` ou `warning`) pour mettre un point clé en évidence :

```markdown
> [!tip] Titre facultatif
> Rappel ou astuce utile.

> [!warning]
> Vérifiez ce point avant de continuer.
```

Masquez de longues listes ou des précisions dans un bloc repliable `:::details` (ajoutez `{open}` pour qu'il soit ouvert par défaut) :

```markdown
:::details[Cliquer pour afficher la liste de bagages]
- Veste de pluie
- Chargeur de voyage
:::

:::details[Ouvert par défaut]{open}
Cette section s'affiche dépliée automatiquement.
:::
```

## Liens web et notes liées

- **Liens web** : collez directement n'importe quelle adresse `https://...`, ou écrivez `[Noteelus](https://noteelus.github.io/)`. Vous pouvez choisir quel navigateur ouvre les liens par Espace, Conteneur, Dossier ou Note (voir [Espaces, navigateurs et recherche](/guide/spaces-and-organization/#choose-which-web-browser-opens-your-links)).
- **Lier une autre note** : tapez `::note[` dans l'éditeur (ou cliquez sur **Lier une note** dans la barre d'outils) pour choisir n'importe quelle note de votre espace :

```markdown
::note[Budget mensuel]{budget=c436986d-64b8-4c57-91d0-789b124f22ba}
```

Cliquer sur la carte ouvre cette note, et vous pouvez aussi lire ses variables (comme `$budget.restant`) dans la note courante.

## Webclips (Cartes web) {#web-clips-visual-cards}

Lorsque vous enregistrez une page avec [Webclip depuis la barre de menu](/guide/quick-capture-and-clipboard/#4-quick-note-screen-ocr-webclip), Noteelus insère un bloc `:::webclip` (`mode="easel"`, `mode="article"` ou `mode="bookmark"`) :

```markdown
:::webclip[Guide utilisateur Noteelus]{url="https://noteelus.github.io/guide/" mode="easel" vw=1280 vh=800 sy=0 updated="2026-12-11T09:00:00Z" domain="noteelus.github.io"}
![Guide utilisateur Noteelus](webclip_snapshot.png)
:::
```

- **Carte web (`easel`)** : affiche la capture de la page dans une carte interactive avec un bouton **Actualiser** en un clic et des attributs facultatifs `crop="gauche,haut,largeur,hauteur"` ou de défilement (`vw`, `vh`, `sy`).
- **Article (`article`)** et **Signet (`bookmark`)** : conservent le texte Markdown extrait hors ligne ou le résumé `excerpt` à l'intérieur du même bloc `:::webclip` pour que tout voyage avec votre note.

## Taille et disposition des images dans le texte

En plus de l'**Éditeur photo assisté**, vous pouvez ajuster l'affichage d'une image insérée grâce à des attributs facultatifs :

```markdown
![Coucher de soleil à Lisbonne](photo.png){w=60% align=center}
![Détail zoomé](photo.png){w=40% crop=50,10,45,60}
![Pivotée](photo.png){w=30% rot=90}
```

## Images et cases à cocher dans les tableaux

Vous pouvez insérer des images intégrées (`![Texte](photo.png)`) et des cases à cocher interactives (`[ ]` / `[x]`) directement dans les cellules d'un tableau pour créer des listes visuelles, des comparatifs ou des tableaux de bagages. Les grands tableaux défilent et se virtualisent de manière fluide pour rester rapides sur les longues notes.
