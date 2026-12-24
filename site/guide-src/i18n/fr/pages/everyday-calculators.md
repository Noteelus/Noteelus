# Budgets, recettes et listes

Noteelus sait calculer des totaux, ajuster des quantités et actualiser des graphiques directement dans vos notes, sans avoir besoin d'ouvrir un tableur séparé pour les calculs du quotidien.

## Adapter automatiquement les recettes

Placez un compteur **Portions** en haut d'une note de recette. Dès que vous modifiez ce nombre pour 2, 6 ou 10 convives, tous les poids d'ingrédients dans le tableau se mettent à jour immédiatement. Vous pouvez aussi ajouter un interrupteur Oui/Non (par exemple *Pâte maison ?*) pour afficher la préparation correspondante.

::media{light="/assets/guide/guide-recipe.jpg?v=3" dark="/assets/guide/guide-recipe-dark.jpg?v=3" alt="Note de recette Tarte aux pommes de Mamie dans Noteelus avec compteur de portions, interrupteur pâte maison et tableau d'ingrédients ajusté automatiquement." caption="Modifiez le champ 'Nombre de parts' sur la page pour recalculer automatiquement chaque quantité d'ingrédient."}

> [!tip] Pratique en cuisine
> Épinglez la fenêtre au-dessus des autres sur ordinateur (**Toujours au premier plan**) ou ouvrez la recette sur votre téléphone Android grâce à la [Synchronisation ordinateur et mobile](/guide/phone-and-sync/). Vous pouvez même joindre un court mémo audio de minuteur juste sous les étapes.

## Suivre ses budgets mensuels et de voyage

Notez vos dépenses prévues et réelles dans un simple tableau. Dès que vous changez un montant, les écarts par ligne, les totaux de colonnes, le solde restant et les graphiques intégrés s'actualisent instantanément.

::media{light="/assets/guide/guide-smart-notes.jpg?v=3" dark="/assets/guide/guide-smart-notes-dark.jpg?v=3" alt="Note Budget mensuel en vue partagée dans Noteelus avec carte de budget interactive, tableau Dépenses calculé et graphique en barres Prévu vs Dépensé." caption="Modifiez un chiffre dans la note ou le tableau pour actualiser aussitôt totaux, solde restant et graphiques en barres."}

:::example[Exemple de budget mensuel en direct]
::var[Budget mensuel (€)]{budget=2200}

Table: Depenses
| Poste | Prevu | Depense | Ecart |
|:------|------:|--------:|------:|
| Loyer | 1150 | 1150 | =prevu - depense |
| Courses | 420 | 378 {bg=green} | =prevu - depense |
| Sorties | 120 | 165 {bg=red} | =prevu - depense |
| **Total** | =sum(depenses.prevu) | =sum(depenses.depense) | =sum(depenses.ecart) |

Restant : **${budget - sum(depenses.depense)} EUR**
---result---
::var[Budget mensuel (€)]{budget=2200}

| Poste | Prevu | Depense | Ecart |
|:------|------:|--------:|------:|
| Loyer | 1150 | 1150 | 0 |
| Courses | 420 | 378 {bg=green} | 42 |
| Sorties | 120 | 165 {bg=red} | -45 |
| **Total** | 1690 | 1693 | -3 |

Restant : **507 EUR**
:::

## Créer tableaux et graphiques avec la barre d'outils

Inutile de retenir la syntaxe pour profiter des notes dynamiques :

- **Insérer des blocs prêts à l'emploi** : cliquez sur **Champ**, **Tableau** ou **Graphique** dans la barre d'outils du bas (ou faites un clic droit dans la note) pour insérer un modèle de départ.
- **Édition rapide des tableaux** : survolez un tableau et cliquez sur les boutons **+** sur le bord droit ou inférieur pour ajouter des colonnes et des lignes. Appuyez sur [[Tab]] pour passer d'une cellule à l'autre, sur [[Entrée]] pour ajouter une ligne dessous, ou faites un clic droit sur une cellule pour la colorer en vert, rouge ou bleu. Vous pouvez aussi placer des **images intégrées et des cases à cocher interactives** directement dans les cellules.
- **Réglages visuels des graphiques** : cliquez sur un graphique (**Courbe**, **Barres** ou **Secteurs**) ou survolez-le pour modifier son type, ses couleurs, son titre ou sa hauteur sans toucher au texte.

*(Pour les 13 fonctions intégrées, les listes déroulantes et les totaux entre notes, consultez [Formules, champs et graphiques](/guide/formulas-and-charts/).)*
