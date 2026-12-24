# Assistants IA (MCP)

Connectez vos assistants IA locaux tels que Claude Desktop, Claude Code, Cursor, Gemini CLI ou Antigravity directement à vos notes Noteelus, à vos formules en direct, à votre Agenda hebdomadaire et à vos pièces jointes sur macOS, Windows et Linux.

Tout fonctionne en local sur votre ordinateur grâce au protocole MCP (Model Context Protocol). Vos données ne transitent par aucun serveur Noteelus, et le serveur MCP reste désactivé tant que vous ne l'activez pas volontairement.

::media{light="/assets/guide/guide-mcp-server.jpg?v=3" dark="/assets/guide/guide-mcp-server-dark.jpg?v=3" alt="Réglages du Connecteur IA (MCP) dans Noteelus montrant l'activation du serveur, les permissions, le filtrage par Espaces, l'installation en un clic pour Claude Desktop, Cursor, Claude Code, Antigravity et Gemini CLI, les boutons de copie manuelle, le journal d'activité récente et la notification flottante d'édition MCP." caption="Activez le serveur MCP local dans Réglages -> Connecteur IA (MCP), choisissez vos Espaces et permissions, puis connectez vos assistants IA en un clic."}

## 1. Activer et connecter en un clic

1. Ouvrez **Réglages → Connecteur IA (MCP)** sur ordinateur.
2. Activez **Activer le serveur MCP local**. Noteelus démarre un serveur local strictement limité à `127.0.0.1` (port `41731` par défaut) et affiche le voyant vert **En écoute**.
3. Dans **Connecter un assistant IA**, cliquez sur **Installer** en face de **Claude Desktop**, **Cursor**, **Claude Code**, **Antigravity** ou **Gemini CLI** (Noteelus détecte également **Gemini**). Noteelus met à jour le fichier de configuration MCP de l'application tout en préservant vos autres serveurs MCP existants.
4. Redémarrez votre assistant IA (ou rechargez ses serveurs MCP) pour voir apparaître les outils `noteelus`.

Si Noteelus est fermé lorsque votre assistant appelle un outil, le lanceur `Noteelus --mcp` réveille discrètement Noteelus dans la barre de menu ou la zone de notification et relaie la requête.

## 2. Ce que votre assistant peut faire

Selon les permissions choisies, un assistant connecté peut interagir avec votre carnet en temps réel :

- **Rechercher et lire vos notes** : parcourir vos Espaces, containers et dossiers, effectuer une recherche plein texte insensible aux accents ou sémantique (résultats `modality` et `page` pour les PDF), trouver des notes similaires (`find_similar_notes`), rechercher dans les pièces jointes (`search_attachments`), consulter la note actuellement ouverte à l'écran et lire son contenu Markdown complet.
- **Modifier vos notes en sécurité** : créer des notes, corriger un passage précis, ajouter une section, renommer, déplacer ou envoyer à la Corbeille (sans jamais supprimer définitivement).
- **Utiliser les formules et tableaux dynamiques (Notee 1)** : lire les valeurs calculées, modifier un champ `::var` sans casser la mise en forme, insérer une ligne avant la ligne de total d'un tableau, modifier une cellule et vérifier immédiatement les erreurs de formule.
- **Organiser votre Agenda hebdomadaire** : consulter les tâches, magnets, événements et objectifs de la semaine, ajouter ou mettre à jour des tâches (y compris les **sous-tâches**), placer ou cocher des magnets et relier des tâches à vos notes.
- **Consulter et joindre des fichiers** : lister et lire les documents texte (PDF, DOCX, ODT, RTF, Markdown, code) et images joints à une note, ou joindre des fichiers locaux depuis votre disque sans limite de 50 Mio.
- **Historique du presse-papiers (Maccy) en option** : désactivé par défaut. Activez **Autoriser l'historique du presse-papiers (Maccy)** si vous souhaitez que l'assistant puisse rechercher vos copies récentes ou lire une image copiée. Les éléments issus des gestionnaires de mots de passe restent toujours exclus.

## 3. Confidentialité, périmètre et réversibilité

Noteelus applique des garde-fous locaux stricts à chaque requête MCP :

- **Lecture seule ou Lecture et écriture** : basculez à tout moment entre **Lecture seule** (tous les outils d'écriture disparaissent de la liste exposée à l'assistant) et **Lecture et écriture**.
- **Espaces autorisés** : autorisez **Tous les Espaces** ou sélectionnez uniquement certains Espaces (par exemple **Travail** seul, en gardant **Personnel** invisible).
- **Le Trousseau est toujours exclu** : vos mots de passe, codes 2FA et cartes bancaires ne sont jamais visibles ni accessibles via MCP, même lorsque le Trousseau est déverrouillé.
- **Les dossiers chiffrés verrouillés restent invisibles** : un coffre verrouillé ne peut être ni listé ni lu. Les notes d'un coffre déverrouillé peuvent être modifiées sur place, mais MCP refuse de les déplacer vers un dossier non chiffré.
- **Historique automatique et Corbeille** : avant chaque modification IA, Noteelus enregistre un instantané `MCP_EDIT` dans l'historique des versions de la note afin de pouvoir comparer ou restaurer une version antérieure. Une suppression via MCP déplace uniquement la note dans la Corbeille.
- **Verrouillage de l'application** : dès que Noteelus est verrouillé, le serveur MCP bloque tout accès jusqu'au déverrouillage.
- **Suivi en direct** : activez **Afficher une notification lors des éditions IA** pour voir apparaître un bandeau discret avec un bouton **Ouvrir** à chaque modification, et consultez ou videz le journal **Activité récente** dans les Réglages.

## 4. Configuration manuelle (autres clients MCP)

Dans **Réglages → Connecteur IA (MCP)**, utilisez **Copier stdio** ou **Copier HTTP** pour tout autre client compatible MCP :

- **Stdio (`Noteelus --mcp`, recommandé)** : fonctionne même lorsque Noteelus est fermé (réveil discret en arrière-plan) et ne nécessite aucun jeton dans le fichier de configuration du client :

```json
{
  "mcpServers": {
    "noteelus": {
      "command": "/Applications/Noteelus.app/Contents/MacOS/Noteelus",
      "args": ["--mcp"]
    }
  }
}
```

- **HTTP Streamable direct (`127.0.0.1`)** : utilise un jeton Bearer 256 bits enregistré dans le trousseau du système (cliquez sur **Régénérer le jeton** à tout moment pour révoquer immédiatement les jetons précédents) :

```json
{
  "mcpServers": {
    "noteelus": {
      "url": "http://127.0.0.1:41731/mcp",
      "headers": {
        "Authorization": "Bearer VOTRE_JETON"
      }
    }
  }
}
```

> [!tip] Synchronisation Google Drive automatique
> Les modifications effectuées via MCP sont enregistrées localement immédiatement et synchronisées automatiquement vers Google Drive si la synchronisation est activée.
