# Notee 1, aide-mémoire

````
CE QU'ON TAPE                                    CE QUE LE PANNEAU AFFICHE
# Titre   ## Sous-titre   ### …                  en début de ligne, suivi d'une espace ; C# et #tag restent du texte
**gras**  *italique*  ***les deux***  ~~barré~~  `code`     sur une seule ligne ; le _ reste un _
:red[rouge] :green[…] :blue[…] :hl[surligné] :u[souligné]   c'est le bouton Couleur qui les écrit
[lien](https://…)    https://… est cliquable     a -> b s'affiche a → b
- point   1. point   - [ ] à faire   - [x] fait  toucher la case dans le panneau écrit le x
> citation
> [!tip]                                         encadré : note, tip, important, warning, caution
> Prendre les sacs.
---                                              séparateur ; laisser une ligne vide au-dessus
![La plage](….jpg)                               bouton Média ; des lignes d'images qui se suivent = côte à côte
![Liste dictée](….m4a)   ![Ticket](….pdf)        un son donne un lecteur, un autre fichier une puce
Table: courses                                   donne un nom au tableau juste en dessous
| Article   | Qté | Prix | Total               |
|-----------|----:|-----:|--------------------:|  c'est cette ligne qui fait le tableau
| Pâtes     | 2   | 1,20 | =qté * prix         |  = commence une formule ; colonnes par leur nom
| **Total** |     |      | =sum(courses.total) |  ligne de total : pas comptée dans la colonne
::var[Budget (€)]{budget=80}                     champ : 80 ou 12,50 = nombre, true/false = oui/non, "…" = texte
::var[Magasin]{magasin=marché options=marché,"Super U"}    une liste de choix
::var-edit-int[Personnes]{nb=3}                  niveaux facultatifs : edit|ro|hide et str|num|int|bool|choice
::var-hide{reste=${budget - sum(courses.total)}}           valeur ${…} = calculée, lecture seule
$budget   $meteo.current.temperature_2m   ${reste / 3}     lire ou calculer partout ; $5 reste du texte
```graph-bar Dépenses                            graph-line | graph-bar | graph-pie
x: courses.article                               x: et y: sont des formules : colonne, [8, 12, 16], chemin d'API
y: courses.total                                 un y: par série
```
```api meteo                                     GET https://site/… puis des en-têtes « Nom: valeur » ; ↻ rafraîchit
GET https://…?ville=${ville}                     seuls ${…} et {{github}} sont remplis ; la clé reste sur CET appareil
```
```kotlin   …   ```                              du code coloré ; sans ``` de fin : une ligne rouge, la suite est lue normalement
:::details[Titre]   …   :::                      section repliable, n'importe quels blocs dedans
\ devant un signe = le signe tel quel :  \$budget  \:red[x]  \*  \|  \=  \#  \-
Formules  42  3.5  "texte"  true  [1, 2]   + - * / % ^   == != < <= > >=   and or not   a.b  a[0]  a["clé"]
          sum avg min max count round abs floor ceil if len upper lower      dans une formule : 1.5, pas 1,5
Erreurs   une pastille rouge à sa place : #NOM? #CYCLE #DIV/0 #TYPE #SYNTAX ; le reste de la note s'affiche
Inconnu   :x[…]  ::x  :::x  ```x   →  du texte, une ligne grise, un cadre ou du code ; jamais réécrit
````

- **Majuscules.** Elles ne comptent pas dans les noms : `$Budget` = `$budget`. Les accents comptent : `qte` n'est pas `qté`.
- **Nombres.** Une cellule ou un champ accepte `1.20` ou `1,20`. Le panneau affiche toujours `1,20`.
- **Fautes.** Une ligne `::` mal écrite devient une ligne rouge qui dit pourquoi. Les lignes suivantes s'affichent normalement.
