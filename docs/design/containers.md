# Containers in the explorer

**Status: design, built from the owner's two answers of 11 Nov 2026; reviewed by him once he can try it.** His words: "en plus des dossiers et notes, pour l'arborescence il faudrait aussi la notion de conteneur (auquel on pourrait affecter une couleur) dans lequel on peut mettre des dossiers/notes".

## What it is

- **A container** is a new level above folders. It has a name and a colour. It holds **folders, and notes directly**.
- **A folder** holds notes only, as today. It is at the root, or in one container.
- **A note** is in a folder, or directly in a container. Three levels at most: container, folder, note.
- **Nothing is forced into a container**: today's folders stay at the root and keep working. A container cannot hold another container.
- **The colour** is chosen among the app's accent colours (Réglages > Couleur d'accent) plus a neutral grey. It colours the container's icon, and a thin bar of that colour runs down the left of everything the container holds. The same bar in both themes; nothing is tinted.

## In the explorer

- A container row looks like a folder row with its own icon in its colour, a little bolder, and opens and closes as a folder does. **The icon is the box** (Tabler's `box`, the owner's choice of 11 November among eight), drawn in the app's icon pack as its other icons are. Its content is indented one step, with the bar.
- **New:** the explorer's bar gets « Nouveau conteneur » next to « Nouveau dossier ». With a container highlighted, « Nouveau dossier » and « Nouvelle note » create inside it.
- **Menu of a container** (the app's menu component): Renommer, Couleur (a row of colour dots), Nouveau dossier, Nouvelle note, Copier, Couper, Coller, Supprimer.
- **Moving:** Couper and Coller move a folder or a note into a container, out of it, or to another one; a drag of a row onto a container does the same when the explorer has drag and drop. The manual order, the Nom and Date sorts, the favourites filter and the search apply inside each level as they do today. The search shows a found note with its container and folder.
- **Deleting a container** sends its notes to the Corbeille (each keeps where it came from, so Restaurer puts it back, and makes the container and the folder again if they are gone); its empty folders go with it. It asks first, saying how many notes.
- **Copier** on a container copies it with its folders and notes, named « <nom> (copie) ».

## In the note's data and on Drive

- The database gets a container table (uuid, name, colour, position, deleted or not), a folder gets the container it is in (or none), and a note may be in a container without a folder. **No migration**: everything in the app today is test data (the owner, 11 November), so the new schema may start from an empty database.
- **On Drive** a container is a folder of « Noteelus », marked as a container with its colour in the file's own properties; its folders and its direct notes are inside it. What is on Drive today is test data and needs no conversion.
- The zip of everything, Télécharger of a folder and the automatic backup keep the tree: a container is a folder of the zip. An import of a zip that has such folders makes containers again when it holds the marker file the export writes.
- Links between notes (`::note`) go by the note's uuid: moving a note into a container breaks nothing.

## Lots

| lot | what | hours | who |
|---|---|---|---|
| C1 | The data: the table, the migration, the DAO and repository calls (create, rename, colour, move in and out, delete to the Corbeille and restore, copy), with their tests | 6 | Opus |
| C2 | The explorer: the row, the bar, the menus, the colour dots, new, cut and paste, sort, favourites and search inside containers, the dialogs, both themes and a phone's width | 8 | Opus for the tree and the moves, Gemini for the menu, the dots and the dialogs |
| C3 | Drive: containers go both ways, a move in or out is one change, a conflict of names keeps both | 5 | Opus |
| C4 | Zip, Télécharger, backup and import keep the tree | 3 | Gemini, checked by Opus |

About 22 h. C1 first, then C2, C3 and C4 on it.

## Questions for the owner

1. **The word.** The app says « Conteneur ». « Espace » or « Classeur » may read better: tell me.
2. **A folder moved into a container keeps its notes**; a note is in one place only. A favourite stays a favourite.
3. **The colours** are the five accent colours and grey. A free colour picker can come later.
