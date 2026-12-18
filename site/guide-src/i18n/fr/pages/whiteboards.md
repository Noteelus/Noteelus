# Tableaux blancs infinis

Dessinez des schémas d'architecture, cartes mentales et tableaux visuels directement dans Noteelus, soit en fichier `.noteeboard` autonome dans votre arborescence, soit intégré au cœur d'une note Markdown.

::media{light="/assets/guide/guide-whiteboard.jpg?v=1" dark="/assets/guide/guide-whiteboard-dark.jpg?v=1" alt="Tableau blanc infini Noteelus avec groupes, connecteurs légendés, post-its, carte de note liée et minicarte" caption="Le tableau Architecture Atlas dans Noteelus avec cadres, formes, connecteurs, post-it, carte de note liée et minicarte de navigation."}

## Ce que vous pouvez poser sur le canevas

- **Formes et cadres** : Rectangles, boîtes arrondies, losanges, cercles et cadres nommés pour regrouper vos blocs.
- **Post-its et texte** : Notes autocollantes colorées et zones de texte libres.
- **Connecteurs** : Flèches et liaisons orthogonales aimantées aux formes, avec étiquette optionnelle.
- **Encre à main levée** : Outil stylo pour croquis rapides en complément des blocs structurés.
- **Cartes de note liées** : Ajoutez une note existante comme carte d'aperçu interactive pour l'ouvrir directement depuis le schéma.
- **Navigation et minicarte** : Zoomez et déplacez-vous sur une toile infinie, affichez la grille et recentrez la vue avec la minicarte ou le bouton Ajuster.

## Tableau autonome ou intégré dans une note

- **Tableau autonome** : Créez un tableau blanc depuis l'arborescence ; il s'ouvre en pleine largeur dans l'espace actif et se synchronise comme vos notes.
- **Tableau intégré** : Affichez un fichier `.noteeboard` directement dans une note pour réunir texte, tableaux et schémas sur une même page.

## Référence avancée & syntaxe

Intégrez un fichier tableau existant dans une note Markdown via un bloc `board` :

````markdown
```board Architecture Atlas {file=d4e5f601-7a8b-4c9d-9e0f-112233445566.noteeboard h=320}
```
````

- `file` : Nom du fichier `.noteeboard` enregistré dans les fichiers de l'Espace actif.
- `h` : Hauteur d'aperçu optionnelle dans la note (en dp, par exemple `240` à `560`).
