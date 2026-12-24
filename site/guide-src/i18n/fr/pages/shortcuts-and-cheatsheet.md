# Raccourcis et aide-mémoire

Raccourcis clavier sur ordinateur pour macOS et Windows/Linux, suivis d'un pense-bête de syntaxe condensé sur une page.

## Navigation et Espaces

| Action | macOS | Windows / Linux |
|:-------|:------|:----------------|
| Palette de recherche rapide (notes et commandes) | [[⌘P]] | [[Ctrl+P]] |
| Ouvrir la galerie unifiée Médias | [[⇧⌘F]] | [[Ctrl+Shift+F]] |
| Ouvrir ou fermer l'Agenda hebdomadaire | [[⇧⌘A]] | [[Ctrl+Shift+A]] |
| Ouvrir la Carte des notes | [[⇧⌘G]] | [[Ctrl+Shift+G]] |
| Note précédente dans l'historique | [[⌘[]] | [[Alt+←]] |
| Note suivante dans l'historique | [[⌘]]] | [[Alt+→]] |
| Aller à l'Espace 1 à 9 | [[Ctrl+1]] … [[Ctrl+9]] | [[Alt+1]] … [[Alt+9]] |
| Passer à l'Espace précédent / suivant | [[Ctrl+Alt+←]] / [[Ctrl+Alt+→]] | [[Ctrl+Alt+←]] / [[Ctrl+Alt+→]] |

## Captures globales et presse-papiers (ordinateur)

Ces raccourcis fonctionnent depuis n'importe quelle application tant que Noteelus est ouvert (personnalisez ou désactivez chaque raccourci dans **Réglages → Tray, Captures & Presse-papiers**) :

| Action | macOS | Windows / Linux |
|:-------|:------|:----------------|
| Ouvrir l'historique du presse-papiers | [[⌃⇧V]] | [[Ctrl+Alt+Shift+V]] |
| Note rapide | [[⌃⇧N]] | [[Ctrl+Alt+Shift+N]] |
| Capture d'écran (zone / fenêtre / plein écran) | [[⌃⇧2]] | [[Ctrl+Alt+Shift+2]] |
| Basculer Zone / Fenêtre pendant une capture | [[Espace]] | [[Espace]] |
| Enregistrer la capture annotée sur le disque | [[⌘S]] | [[Ctrl+S]] |
| Capture défilante (manuelle) | [[⌃⇧3]] | [[Ctrl+Alt+Shift+3]] |
| Capture vidéo et audio | [[⌃⇧4]] | [[Ctrl+Alt+Shift+4]] |
| Webclip (Carte web / Article / Signet) | [[⌃⇧W]] | [[Ctrl+Alt+Shift+W]] |

Dans la palette **Historique du presse-papiers** (`⌃⇧V` / `Ctrl+Alt+Shift+V`) :

| Action | macOS | Windows / Linux |
|:-------|:------|:----------------|
| Coller l'élément choisi dans l'app précédente | [[Entrée]] | [[Entrée]] |
| Coller en texte brut | [[Shift+Entrée]] | [[Shift+Entrée]] |
| Envoyer l'élément choisi vers Noteelus | [[⌘Entrée]] | [[Ctrl+Entrée]] |
| Épingler / désépingler l'élément choisi | [[⌘P]] | [[Ctrl+P]] |

## Écriture, mise en forme et tableaux

| Action | macOS | Windows / Linux |
|:-------|:------|:----------------|
| Rechercher dans la note ouverte | [[⌘F]] | [[Ctrl+F]] |
| Rechercher et remplacer dans la note | [[⌥⌘F]] | [[Ctrl+H]] |
| Gras / Italique / Souligné | [[⌘B]] / [[⌘I]] / [[⌘U]] | [[Ctrl+B]] / [[Ctrl+I]] / [[Ctrl+U]] |
| Insérer un lien / lier une note | [[⌘K]] | [[Ctrl+K]] |
| Annuler / Rétablir | [[⌘Z]] / [[⇧⌘Z]] | [[Ctrl+Z]] / [[Ctrl+Y]] |
| Cellule suivante / précédente | [[Tab]] / [[Shift+Tab]] | [[Tab]] / [[Shift+Tab]] |
| Ajouter une ligne de tableau dessous | [[Entrée]] | [[Entrée]] |

## Éditeur vidéo assisté

| Action | Raccourci |
|:-------|:----------|
| Lire / Mettre en pause l'aperçu du montage | [[Espace]] |
| Reprendre la lecture depuis le début | Bouton de redémarrage |
| Définir le début / la fin ici | [[I]] / [[O]] |
| Scinder le passage au curseur | [[S]] |
| Effets vidéo (Zoom, Projecteur, Flou, Vitesse) | Survoler le bouton d'effets |
| Avancer / reculer d'une image ou de 1 s | [[←]] / [[→]] (maintenir [[Shift]] pour 1 s) |
| Zoomer dans la frise | [[⌘]] / [[Ctrl]] + molette |

## Pense-bête de syntaxe sur une page

````markdown
# Grand titre     ## Titre moyen
**gras**  *italique*  ~~barré~~  `code`  a -> b
:red[rouge]  :green[vert]  :blue[bleu]  :hl[surligné]  :u[souligné]

- [ ] Élément à cocher
> [!tip] Titre d'encadré
> Texte d'astuce utile.

:::details[Section repliable]
Détails masqués ici.
:::

::var[Budget (€)]{budget=2200}
::var-hide{restant=${budget - sum(depenses.depense)}}
::note[Note liée]{ref=UUID}

Table: Depenses
| Poste | Prevu | Depense | Ecart |
|:------|------:|--------:|------:|
| Courses | 420 | 378 {bg=green} | =prevu - depense |
| **Total** | =sum(depenses.prevu) | =sum(depenses.depense) | =sum(depenses.ecart) |

```graph-bar Budget {height=220 colors=blue,orange}
x: depenses.poste
y: depenses.prevu
y: depenses.depense
```

```map-3d Voyage {height=380 style=dots color=orange unit=km}
- Paris
  date: 2026-04-02
  mode: flight
- Tokyo
```
````
