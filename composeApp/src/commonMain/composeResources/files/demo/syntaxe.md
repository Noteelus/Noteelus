::notee{v=1}
# Syntaxe en un coup d'œil

Chaque élément du langage Notee, une fois, sous un titre qui le nomme. Ouvrez l'éditeur à côté du rendu pour voir ce qu'on tape : le texte entre `accents graves` est la syntaxe, ce qui suit est le résultat.

## Titres

`#` en début de ligne fait un titre, `##` un sous-titre, et ainsi de suite jusqu'à six. Les niveaux 3 à 6 ont la même taille.

### Titre de niveau 3

#### Titre de niveau 4

## Paragraphe et retour à la ligne

Une ligne de texte est un paragraphe.
Un retour à la ligne s'affiche tel quel, sans ligne vide.

## Gras, italique, barré

`**gras**` donne **gras**, `*italique*` donne *italique*, `***les deux***` donne ***les deux*** et `~~barré~~` donne ~~barré~~.

## Code dans la ligne

Entre accents graves, le texte reste tel quel : `git commit -m "fini"`.

## Couleurs, surlignage, soulignement

`:red[mot]` donne :red[rouge], puis :green[vert] et :blue[bleu]. `:hl[mot]` donne :hl[surligné] et `:u[mot]` donne :u[souligné]. Une couleur peut contenir du gras : :red[**urgent**].

## Liens

`[mot](adresse)` pose un lien sur un mot : [l'aide de Markdown](https://commonmark.org/help/). Une adresse seule est déjà un lien : https://commonmark.org

## Flèche

`a -> b` s'affiche : Paris -> Lisbonne.

## Échappement

Une barre oblique inverse garde le signe tel quel : \$budget n'est pas une valeur, \*ceci\* n'est pas en italique.

## Listes

- Une puce
- Une autre puce
  - Une puce dans la puce

Et une liste numérotée :

1. Premier
2. Deuxième
3. Troisième

## Cases à cocher

- [x] Une case cochée
- [ ] Une case à cocher : touchez-la, la note s'écrit

## Citation

> Une citation commence par `>`, sur une ou plusieurs lignes.

## Encadrés

> [!note]
> Une note : une information à garder en tête.

> [!tip] Une astuce, avec son titre
> Un encadré peut porter son propre titre.

> [!important]
> Ce qu'il ne faut pas manquer.

> [!warning]
> Attention à ce qui suit.

> [!caution]
> Prudence : ce geste ne se rattrape pas.

## Section repliable

:::details[Cliquez pour ouvrir]

Une section repliable contient n'importe quels blocs :

- une liste,
- du **texte**,
- même un tableau.

:::

:::details[Ouverte au départ]{open}

Avec `{open}`, elle s'ouvre d'elle-même.

:::

## Séparateur

Trois tirets seuls sur une ligne, entre deux lignes vides :

---

## Bloc de code

```kotlin
fun bonjour(nom: String) = "Bonjour, $nom !"
```

## Tableau

Une ligne `Table: nom` nomme le tableau, la ligne de tirets aligne les colonnes, `=` commence une formule et `{bg=green}` colore une case.

Table: Fruits
| Fruit {bg=blue} | Quantité | Prix (€) | Total (€) |
|:----------------|:--------:|---------:|----------:|
| Pommes {bg=green} | 6 | 0,40 | =quantité * prix |
| Poires {bg=blue} | 4 | 0,55 | =quantité * prix |
| Citrons {bg=red} | 2 | 0,30 | =quantité * prix |
| **Total** | =sum(fruits.quantité) | | =sum(fruits.total) |

## Champs

Un champ se modifie dans le panneau, et la note s'écrit d'elle-même.

::var[Prénom de l'hôte, du texte]{prénom="Camille"}
::var[Budget de la soirée (€), un nombre]{budget=60}
::var-edit-int[Nombre d'invités, un entier]{invités=6}
::var[Apéritif prévu ?]{apéro=true}
::var[Le plat principal, au choix]{plat=lasagnes options=lasagnes,"tarte salée",curry}
::var-ro[L'adresse, en lecture seule]{adresse="12 rue des Lilas"}
::var[Part de chacun (€), calculée]{part=${budget / invités}}
::var-hide{marge=${budget - sum(fruits.total)}}

Le dernier champ, `::var-hide`, ne s'affiche pas mais se lit comme les autres.

## Valeurs et formules

`$nom` lit une valeur, `${…}` la calcule : bonjour $prénom ! Avec $budget € pour $invités personnes, chacun paie ${budget / invités} €. Il reste $marge € après les fruits, et ${if(apéro, "l'apéritif est prévu", "pas d'apéritif")}.

Table: Fonctions
| Fonction | Ce qu'elle calcule | Résultat |
|:---------|:-------------------|---------:|
| `sum` | la somme des prix | =sum(fruits.prix) |
| `avg` | leur moyenne | =avg(fruits.prix) |
| `min` | le plus petit | =min(fruits.prix) |
| `max` | le plus grand | =max(fruits.prix) |
| `count` | combien de fruits | =count(fruits.fruit) |
| `round` | le budget par jour, arrondi | =round(budget / 7, 1) |
| `abs` | la valeur absolue de -12 | =abs(-12) |
| `floor` | 7,8 arrondi en dessous | =floor(7.8) |
| `ceil` | 7,2 arrondi au-dessus | =ceil(7.2) |
| `if` | une condition | =if(invités > 4, "grande tablée", "petit comité") |
| `len` | les lettres du prénom | =len(prénom) |
| `upper` | le prénom en capitales | =upper(prénom) |
| `lower` | « BONJOUR » en minuscules | =lower("BONJOUR") |

## Graphiques

Une courbe, des barres ou un camembert, nourris par un tableau, des champs ou des listes.

Table: Semaine
| Jour | Maxi (°C) | Mini (°C) |
|:-----|----------:|----------:|
| lun | 8 | 2 |
| mar | 11 | 4 |
| mer | 13 | 6 |
| jeu | 10 | 5 |
| ven | 12 | 3 |

```graph-line Températures de la semaine (°C) {height=220 colors=orange,blue}
x: semaine.jour
y: semaine.maxi
y: semaine.mini
```

```graph-bar Fruits achetés {colors=green}
x: fruits.fruit
y: fruits.quantité
```

```graph-pie Le budget de la soirée {colors=green,gold}
x: ["Fruits", "Reste"]
y: [sum(fruits.total), marge]
```

## Cartes

Une carte de voyage en globe **3D** (`map-3d`, styles `dots` ou `wireframe`) ou en carte **2D** (`map-2d`), avec distance, pays visités, itinéraire éditorial et photos d'étapes. Un simple nom de ville (`- Tokyo`) retrouve ses coordonnées hors-ligne.

```map-3d Tour d'Asie {height=340 style=dots color=orange}
- Paris
  date: 2026-04-02
  mode: flight
  Départ

- Tokyo

- Kyoto
  date: 2026-04-07
  mode: land
  Fushimi Inari
```

```map-2d Escapade portugaise {height=280 color=blue timeline=off}
- Paris
  date: 2027-03-12
  mode: flight

- Lisbonne
  date: 2027-03-12
  mode: land
  ![Lisbonne](49920eb6-6357-4d78-baa9-cfd32945879a.png)
```

## Données d'une API

Une boîte `api` interroge une adresse ; touchez ↻ pour la lire. Celle-ci, Open-Meteo, ne demande aucune clé.

```api meteo
GET https://api.open-meteo.com/v1/forecast?latitude=45.78&longitude=3.08&current=temperature_2m,wind_speed_10m
```

Il fait $meteo.current.temperature_2m °C à Clermont-Ferrand, avec un vent de $meteo.current.wind_speed_10m km/h. Sans réseau, la boîte le dit et le reste de la note s'affiche.

## Images

Une image seule, à 60 % de la largeur et centrée :

![Lisbonne au coucher du soleil](49920eb6-6357-4d78-baa9-cfd32945879a.png){w=60% align=center}

La même, recadrée sur le soleil :

![Le soleil, recadré](49920eb6-6357-4d78-baa9-cfd32945879a.png){w=40% crop=50,10,45,60}

Tournée d'un quart de tour :

![La tarte, tournée](93593688-7f1b-45eb-b03d-639ba4ec1cee.png){w=30% rot=90}

Des images sur une même ligne forment une galerie :

![Lisbonne](49920eb6-6357-4d78-baa9-cfd32945879a.png) ![Le tram 28](60cfbe19-fdd4-4c48-b5c9-fec14eec0a93.png) ![La tarte](93593688-7f1b-45eb-b03d-639ba4ec1cee.png)

## Son

![Le minuteur du four](b8f9dcfb-1f1a-46f7-b39c-866c07b572a4.wav)

## Vidéo

![Une courte vidéo](81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4){w=50% align=center}

## Fichier joint

![Réservation de l'hôtel](c14a2b08-3f47-4683-96b3-c897c396430f.pdf)

## Tableau blanc

```board Architecture Atlas {file=d4e5f601-7a8b-4c9d-9e0f-112233445566.noteeboard h=280}
- @note[Projet Atlas : suivi](e7f2880a-6950-4820-8328-3d3663528768)
- [s1] App mobile
- [s2] API Atlas
- [s3] Base locale
- [s4] Paiement
```

## Carte web (Webclip)

:::webclip[Guide Noteelus]{url="https://noteelus.github.io/guide/" mode="bookmark" domain="noteelus.github.io" excerpt="Formules, graphiques, cartes hors-ligne, agenda hebdomadaire et tableaux blancs."}
:::

## Lien vers une autre note

::note[Budget du mois]{budget_mois=c436986d-64b8-4c57-91d0-789b124f22ba}

Un lien ouvre l'autre note et lit ses valeurs : il reste $budget_mois.reste € ce mois-ci.

## Marqueur de version

La première ligne de cette note, `::notee{v=1}`, dit pour quelle version du langage elle est écrite. Elle ne s'affiche pas ; une note d'une version plus récente afficherait un bandeau.

---

Retour au point de départ :

::note[Bienvenue]{bienvenue=9d589599-f801-4186-9c2a-660621359295}
