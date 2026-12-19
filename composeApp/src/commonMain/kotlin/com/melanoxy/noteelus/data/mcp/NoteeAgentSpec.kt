package com.melanoxy.noteelus.data.mcp

/**
 * Shared Notee 1 syntax reference used both by Google Drive's `AGENTS.md` and by the local
 * Noteelus MCP server (`instructions` and `noteelus://guide/notee1`).
 */
internal val NOTEE_1_SYNTAX_REFERENCE: String = """
## 3. Notee 1 Syntax Reference

Noteelus notes use **Notee 1** (clean Markdown + unified directives + live formulas). Leave a blank line around block directives, tables, graphs, maps, and `:::details` sections.

### Core Markdown & Inline Formatting
- Headings: `# H1` through `###### H6` (requires space after `#`; `#tag` stays plain text).
- Emphasis: `**bold**`, `*italic*`, `***bold italic***`, `~~strike~~`, `` `inline code` ``.
- Inline colour & highlights: `:red[text]`, `:green[text]`, `:blue[text]`, `:hl[highlighted]`, `:u[underlined]`.
- Links & arrows: `[label](https://example.com)`, bare `https://...` autolinks, `a -> b` displays as `a → b` (spaces required around `->`).
- Lists & tasks: `- item`, `1. item`, `- [ ] todo`, `- [x] done` (indent by 2+ spaces for nested items, up to 8 levels).
- Quotes & callouts:
  ```markdown
  > Quote line

  > [!tip]
  > Supported callout types: note, tip, important, warning, caution.
  ```
- Divider: `---` (leave a blank line above).
- Code block: ```` ```kotlin ```` ... ```` ``` ```` (always close fences on their own line).
- Collapsible section:
  ```markdown
  :::details[Section title]

  Any Notee 1 blocks inside. Use more colons (::::) on the outer block to nest.

  :::
  ```

### Interactive Fields (`::var`) & Formulas
- Declare a field on its own line:
  - `::var[Budget (€)]{budget=80}` (editable number)
  - `::var[Store]{store=Market options=Market,"Super U"}` (choice dropdown; quote items with spaces or commas)
  - `::var-edit-int[Guests]{guests=3}` (optional mode `edit|ro|hide` and type `str|num|int|bool|choice`)
  - `::var-hide{remaining=${'$'}{budget - sum(expenses.total)}}` (computed `${'$'}{...}` is always read-only)
- Read values inline anywhere: `${'$'}budget`, `${'$'}{remaining / guests}`.
- Formula syntax: numbers use `.` (`1.5`, never `1,5`); strings `"..."`; booleans `true`/`false`; lists `[1, 2]`; operators `+ - * / % ^ == != < <= > >= and or not`; access `a.b`, `a[0]`, `a["key"]`; functions `sum avg min max count round abs floor ceil if len upper lower`.
- Names are case-insensitive (`${'$'}Budget` = `${'$'}budget`), accents matter (`qte` != `qté`).

### Named Tables with Formulas
Put `Table: name` on the line directly above the header (no blank line between them):
```markdown
Table: expenses
| Item      | Qty | Price | Total                 |
|-----------|----:|------:|----------------------:|
| Pasta     | 2   | 1.20  | =qty * price          |
| **Total** |     |       | =sum(expenses.total)  |
```
- Column slugs: lowercase, drop `(...)` groups, non-alphanumerics -> `_`, leading digit gets `_` (e.g. `Price (€)` -> `price`, `Unit price` -> `unit_price`).
- A row containing `=sum(table.col)` in its own column is automatically treated as a footer row (excluded from `sum`, `avg`, etc., avoiding `#CYCLE`).
- Optional cell background colour at end of cell: `| Museum {bg=blue} |` (`red`, `blue`, `green`, `yellow`, `purple`, `orange`, `grey`).

### Linking Another Note (`::note`)
Use a note's `uuid` from `INDEX.md` to read its `::var` fields and named `Table:` columns (depth 1, max 16 links per note, plain notes only):
```markdown
::note[Annual Budget]{annual=7c9e6679-7425-40de-944b-e07fc1f90ae7}

Remaining savings: ${'$'}annual.savings (€), total items: ${'$'}{sum(annual.expenses.total)}
```

### Charts (`graph-line`, `graph-bar`, `graph-pie`)
````markdown
```graph-bar Spending {height=260}
x: expenses.item
y: expenses.total
```
````
`x:` and `y:` accept table column paths, linked note paths (`annual.expenses.total`), or literal lists (`[10, 20, 30]`). Multiple `y:` lines add series.

### Travel Maps (`map-3d`, `map-2d`, `map`)
````markdown
```map-3d Japan 2026 {height=440 style=dots color=coral}
- Paris | 48.8566, 2.3522 | FR | 2026-04-01 | flight | Departure CDG
- Tokyo | 35.6762, 139.6503 | JP | 2026-04-02 | land | Yanaka & Shibuya
- Kyoto | 35.0116, 135.7681 | JP | 2026-04-07 | land | Fushimi Inari
```
````
- Settings: `style=dots|wireframe`, `color=coral|orange|blue|gold|green|violet|pink|teal|red`, `unit=km|mi`, `timeline=on|off`, `route=on|off`, `visited=on|off`, `graticule=on|off`.
- Simple lines like `- Tokyo` without coordinates are auto-resolved from Noteelus's offline city index.

### Whiteboards (`board`, `board-canvas`)
- Standalone whiteboards (`board-canvas`) and inline whiteboards (`board`) store vector geometry in a `.noteeboard` JSON file.
- Use `read_whiteboard`, `create_whiteboard`, and `update_whiteboard` rather than hand-editing `.noteeboard` files or fence UUIDs.

### API Blocks & Embeds
- API block (device keys `{{key}}` stay local and never sync):
  ````markdown
  ```api weather
  GET https://api.open-meteo.com/v1/forecast?latitude=48.85&longitude=2.35&current=temperature_2m
  ```
  ````
- Media embeds use `![caption](stored-uuid.ext)` (optional `{w=60% align=center}`). Only reference stored filenames that already exist in Noteelus.

### Pitfalls to Avoid
- **`_` is NEVER emphasis:** `_italic_` stays literal text (`unit_price` is safe); always use `*italic*`.
- **No `~~~` fences and no `+` list bullets:** always use ```` ``` ```` and `- `.
- **Escape literal `${'$'}` before letters:** write `\${'$'}US` or `\${'$'}total` if you mean literal text (otherwise `${'$'}US` renders as a `#NOM?` error chip; `${'$'}5` before a digit stays plain text). Use `\` before punctuation (`\*`, `\#`, `\|`, `\=`).
- **Decimal separators:** formulas (`${'$'}{...}` and `=...`) ALWAYS require `.` (`1.5`). Never use space thousands separators (`1 200` is parsed as text).
- **Never leave fences or `:::` unclosed:** an unclosed ```` ``` ```` or `:::` renders as a red error card.
""".trimIndent()

internal val MCP_SERVER_INSTRUCTIONS: String = """
You are connected directly to a live local Noteelus desktop app via MCP.

Key rules:
1. Language: match the user's language for titles, note content, and agenda tasks unless asked otherwise.
2. Start fast & preserve context: use `get_active_context` when the user refers to "this note" or "the open note". Prefer `search_notes` (hybrid lexical + semantic search) or `get_workspace_tree(include_notes=false)` to explore Spaces, Containers, and Folders before listing notes; scope `get_workspace_tree` by `space` when listing notes so large workspaces do not flood your context.
3. Safe editing: always call `read_note` before editing an existing note and pass its `content_hash` as `base_hash`. Prefer targeted tools (`patch_note`, `append_note`, `set_field`, `append_table_row`, `update_table_cell`) over `overwrite_note`. Every edit saves an automatic version snapshot and live Undo step.
4. Notee 1 intelligence: notes use Notee 1 Markdown (live `::var` fields, named `Table:` formulas, charts, travel maps, `:::details`, `::note` links). Read resource `noteelus://guide/notee1` before authoring advanced Notee 1 blocks, and inspect `diagnostics` returned by write tools to fix formula or syntax errors immediately.
5. Security boundaries: Keychain (Trousseau) containers and locked encrypted containers are never accessible. Moving a note out of an encrypted container and permanent deletion are disabled (trash is recoverable).
""".trimIndent()
