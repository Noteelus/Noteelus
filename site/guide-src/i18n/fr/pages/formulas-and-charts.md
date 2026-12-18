# Formules, champs et graphiques

Référence complète de la syntaxe des champs interactifs, calculs, tableaux, graphiques et cartes de voyage Noteelus.

## Champs interactifs (`::var`)

Chaque ligne `::var` crée un champ modifiable sur la page rendue. Modifier sa valeur à droite met automatiquement à jour le texte brut à gauche.

```markdown
::var[Nom de l'hôte]{hote="Camille"}
::var[Budget mensuel (€)]{budget=2450}
::var-edit-int[Convives]{invites=6}
::var[Pâte maison ?]{maison=true}
::var[Quartier]{quartier=Alfama options=Alfama,Baixa,"Bairro Alto",Belém}
::var-ro[Adresse]{adresse="12 rue des Érables"}
::var[Part par personne (€)]{part=${budget / invites}}
::var-hide{restant=${budget - sum(depenses.depense)}}
```

- `::var-edit-int` n'accepte que des nombres entiers.
- `options=...` affiche une liste déroulante de choix.
- `::var-ro` affiche un champ en lecture seule.
- `::var-hide` calcule une valeur sans afficher de carte, afin que vous puissiez citer `$restant` directement dans le texte.

## Calculs en ligne, tableaux nommés et valeurs entre notes

- Affichez une variable dans le texte avec `$nom`, ou calculez une expression dans `${...}` (par exemple `${budget - sum(depenses.depense)}`).
- Placez `Table: Depenses` juste au-dessus d'un tableau Markdown pour lui donner un nom. Commencez une cellule par `=` pour écrire une formule (en citant d'autres colonnes sur la même ligne comme `=prevu - depense` ou toute une colonne comme `=sum(depenses.depense)`), et ajoutez `{bg=green}`, `{bg=red}` ou `{bg=blue}` en fin de cellule pour la colorer.
- Lisez des valeurs depuis une note liée (`::note[Budget]{budget=UUID}`) avec `$budget.restant`.

## Les 13 fonctions intégrées

| Fonction | Exemple | Ce qu'elle calcule |
|:---------|:--------|:-------------------|
| `sum(list)` | `=sum(depenses.depense)` | Somme des nombres d'une colonne ou liste (`SUM`) |
| `avg(list)` | `=avg(depenses.depense)` | Moyenne des nombres (`AVG`) |
| `min(list)` | `=min(depenses.depense)` | Plus petit nombre |
| `max(list)` | `=max(depenses.depense)` | Plus grand nombre |
| `count(list)` | `=count(depenses.poste)` | Nombre de valeurs non vides |
| `round(x, n)` | `=round(budget / 7, 2)` | Arrondit `x` à `n` décimales (`ROUND`) |
| `abs(x)` | `=abs(-45)` | Valeur absolue (`45`) |
| `floor(x)` | `=floor(7.8)` | Arrondi à l'entier inférieur (`7`) |
| `ceil(x)` | `=ceil(7.2)` | Arrondi à l'entier supérieur (`8`) |
| `if(cond, a, b)` | `=if(invites > 4, "Grande table", "Petite")` | Renvoie `a` si vrai, sinon `b` (`IF`) |
| `len(value)` | `=len(hote)` | Nombre de caractères d'un texte ou d'éléments d'une liste |
| `upper(text)` | `=upper(hote)` | Texte en MAJUSCULES |
| `lower(text)` | `=lower(hote)` | Texte en minuscules |

## Graphiques en direct (`graph-line`, `graph-bar`, `graph-pie`)

Alimentez vos graphiques depuis les colonnes d'un tableau ou des listes simples, et précisez `{height=120..600 colors=...}` avec `orange`, `blue`, `gold`, `green`, `violet`, `pink`, `teal` ou `red` (ou modifiez ces réglages visuellement en cliquant sur le graphique) :

::media{light="/assets/guide/guide-charts.jpg?v=1" dark="/assets/guide/guide-charts-dark.jpg?v=1" alt="Noteelus affichant un graphique en courbe et un graphique en secteurs alimentés par les colonnes d'un tableau" caption="Blocs graph-line et graph-pie alimentés directement depuis les colonnes d'un tableau dans la note."}

````markdown
```graph-bar Prévu vs Dépensé (€) {height=220 colors=blue,orange}
x: depenses.poste
y: depenses.prevu
y: depenses.depense
```

```graph-pie Répartition du budget {colors=violet,green,blue,orange,teal}
x: ["Loyer", "Courses", "Sorties"]
y: [1150, 378, 165]
```
````

## Options des cartes {#map-settings-reference}

Ajustez n'importe quel bloc `map-3d` ou `map-2d` depuis sa barre d'outils au survol, ou modifiez directement son texte :

````markdown
```map-3d Voyage en Asie {height=380 style=dots color=orange unit=km}
- Paris
  date: 2026-04-02
  mode: flight
  Départ en soirée depuis CDG.

- Hakone
  date: 2026-04-05
  mode: land
  coords: 35.2324, 139.1069
  Ryokan avec vue sur le mont Fuji.
```
````

- **Options d'en-tête** : `height=280..680`, `style=dots|wireframe`, `color=orange|blue|gold|green|violet|pink|teal|red`, `unit=km|mi`, `timeline=full|minimal|off`, `route=on|off`, `visited=on|off`, `graticule=on|off`, `shadow=on|off`, et vue caméra enregistrée `view=lat,lon,zoom`.
- **Champs d'étape** : `date:` (`AAAA-MM-JJ`), `mode:` (`auto`, `flight`, `land`, `boat`, `walk`), `coords:` (`lat, lon`), `pays:` / `country:` (code sur 2 lettres), texte descriptif et `![Légende](photo.jpg)`.
