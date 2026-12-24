# AI Assistants (MCP)

Connect local AI assistants such as Claude Desktop, Claude Code, Cursor, Gemini CLI, or Antigravity directly to your Noteelus notes, live formulas, Weekly Agenda, and attachments on macOS, Windows, and Linux.

Everything runs locally on your computer through the Model Context Protocol (MCP). Your data never passes through a Noteelus cloud server, and MCP stays turned off until you explicitly enable it.

::media{light="/assets/guide/guide-mcp-server.jpg?v=3" dark="/assets/guide/guide-mcp-server-dark.jpg?v=3" alt="Noteelus AI Connector (MCP) settings showing server controls, permissions, Space filters, one-click assistant setup for Claude Desktop, Cursor, Claude Code, Antigravity, and Gemini CLI, manual connection buttons, recent activity log, and a floating MCP edit notification." caption="Enable the local MCP server in Settings -> AI Connector (MCP), choose which Spaces and permissions to expose, and connect supported AI apps in one click."}

## 1. Enable & Connect in One Click

1. Open **Settings → AI Connector (MCP)** on desktop.
2. Turn on **Enable local MCP server**. Noteelus starts a local server bound strictly to `127.0.0.1` (default port `41731`) and displays a green **Listening** status pill.
3. Under **Connect an AI assistant**, click **Install** next to **Claude Desktop**, **Cursor**, **Claude Code**, **Antigravity**, or **Gemini CLI** (Noteelus also detects **Gemini**). Noteelus updates that app's MCP configuration file cleanly while preserving any other MCP servers you already use.
4. Restart your AI assistant (or reload its MCP servers) so the `noteelus` tools appear.

If Noteelus is closed when your assistant calls a tool, the `Noteelus --mcp` launcher wakes Noteelus quietly in the menu bar or system tray and relays the request.

## 2. What Your Assistant Can Do

Depending on your permissions, a connected assistant can work with your notebook in real time:

- **Search & read notes**: Browse Spaces, containers, and folders, run accent-insensitive full-text or semantic search (`modality` and PDF `page` results), find related notes (`find_similar_notes`), search attachments (`search_attachments`), inspect the note currently open on screen, and read full Markdown content.
- **Edit notes safely**: Create notes, patch specific lines, append sections, rename, move, or trash notes (never permanently deleted).
- **Work with live formulas & tables (Notee 1)**: Read evaluated field values, update a `::var` field without breaking formatting, append a row before a table's total footer, update a single cell, and check formula errors immediately.
- **Organize your Weekly Agenda**: Inspect the week's tasks, magnets, events, and goals, add or update tasks (including **subtasks**), place or check off magnets, and link tasks to notes.
- **Inspect & attach files**: List and read text documents (PDF, DOCX, ODT, RTF, Markdown, code) and images attached to a note, or attach local files from disk with no 50 MiB size limit.
- **Optional Clipboard History (Maccy)**: Disabled by default. Turn on **Allow clipboard history (Maccy)** if you want assistants to search recent copied snippets or inspect copied images. Password-manager and concealed items are always excluded.

## 3. Privacy, Scope & Reversibility

Noteelus applies strict local safeguards to every MCP request:

- **Read-only or Read & write**: Switch between **Read only** (all editing tools disappear from the assistant's tool list) and **Read & write** anytime.
- **Allowed Spaces**: Limit access to **All Spaces** or pick only specific Spaces (for example **Work** only, keeping **Personal** invisible).
- **Keychain is always off-limits**: Passwords, 2FA codes, and payment cards in your Keychain never appear to MCP clients, even while unlocked.
- **Locked encrypted containers stay invisible**: Locked vaults cannot be read or listed. Unlocked encrypted notes can be edited in place, and MCP refuses to move them out into an unencrypted folder.
- **Automatic version history & Trash**: Before every AI edit, Noteelus saves an automatic `MCP_EDIT` snapshot in the note's version history so you can compare or restore any earlier version. Deleting a note via MCP only moves it to Trash.
- **App Lock blocks all requests**: Whenever Noteelus is locked, the MCP server pauses access until you unlock the app.
- **Live visibility**: Turn on **Show notification on AI edits** to see a floating toast with an **Open** link whenever an assistant modifies a note, and review or clear the **Recent activity** log inside Settings.

## 4. Manual Configuration (Other MCP Clients)

In **Settings → AI Connector (MCP)**, use **Copy stdio** or **Copy HTTP** for any other MCP-compatible client:

- **Stdio (`Noteelus --mcp`, recommended)**: Works even when Noteelus is closed (wakes quietly in the background) and needs no token in your client config file:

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

- **Direct Streamable HTTP (`127.0.0.1`)**: Uses a 256-bit Bearer token stored in your OS keychain (click **Regenerate token** anytime to revoke previous tokens immediately):

```json
{
  "mcpServers": {
    "noteelus": {
      "url": "http://127.0.0.1:41731/mcp",
      "headers": {
        "Authorization": "Bearer YOUR_TOKEN"
      }
    }
  }
}
```

> [!tip] Google Drive sync stays automatic
> Edits made through MCP are saved locally right away and picked up automatically by Google Drive sync if you have it enabled.
