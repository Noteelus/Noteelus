# Shortcuts & Quick Reference

Keep this page bookmarked as your handy desk reference for desktop keyboard shortcuts and Noteelus syntax.

## Navigation & Spaces

| Action | macOS | Windows / Linux |
|:-------|:------|:----------------|
| Quick Command Palette (search notes & actions) | [[⌘P]] | [[Ctrl+P]] |
| Open Unified Files Gallery | [[⇧⌘F]] | [[Ctrl+Shift+F]] |
| Previous note in history | [[⌘[]] | [[Alt+←]] |
| Next note in history | [[⌘]]] | [[Alt+→]] |
| Jump to Space 1–9 | [[Ctrl+1]] … [[Ctrl+9]] | [[Alt+1]] … [[Alt+9]] |
| Cycle Spaces left / right | [[Ctrl+Alt+←]] / [[Ctrl+Alt+→]] | [[Ctrl+Alt+←]] / [[Ctrl+Alt+→]] |

## Editing & Tables

| Action | macOS | Windows / Linux |
|:-------|:------|:----------------|
| Find in current note | [[⌘F]] | [[Ctrl+F]] |
| Find & Replace in current note | [[⌥⌘F]] | [[Ctrl+H]] |
| Bold / Italic / Underline | [[⌘B]] / [[⌘I]] / [[⌘U]] | [[Ctrl+B]] / [[Ctrl+I]] / [[Ctrl+U]] |
| Insert link / note link | [[⌘K]] | [[Ctrl+K]] |
| Undo / Redo | [[⌘Z]] / [[⇧⌘Z]] | [[Ctrl+Z]] / [[Ctrl+Y]] |
| Next / Previous table cell | [[Tab]] / [[Shift+Tab]] | [[Tab]] / [[Shift+Tab]] |
| Insert table row below | [[Enter]] | [[Enter]] |

## Media Editor (Video Timeline)

| Action | Shortcut |
|:-------|:---------|
| Play / Pause preview of cut result | [[Space]] |
| Mark Start / End here | [[I]] / [[O]] |
| Split passage at playhead | [[S]] |
| Step frame / Fine seek | [[←]] / [[→]] (hold [[Shift]] for ±1s) |
| Zoom timeline | [[⌘]] / [[Ctrl]] + scroll |

## One-Page Syntax Cheat Sheet

````markdown
# Heading 1       ## Heading 2
**bold**  *italic*  ~~strike~~  `code`  a -> b
:red[red]  :green[green]  :blue[blue]  :hl[highlight]  :u[underline]

- [ ] Checklist item
> [!tip] Callout title
> Helpful tip text.

:::details[Collapsible section]
Hidden details here.
:::

::var[Budget ($)]{budget=2200}
::var-hide{left=${budget - sum(expenses.spent)}}
::note[Linked note]{ref=UUID}

Table: Expenses
| Item | Plan | Spent | Diff |
|:-----|-----:|------:|-----:|
| Food | 420 | 378 {bg=green} | =plan - spent |
| **Total** | =sum(expenses.plan) | =sum(expenses.spent) | =sum(expenses.diff) |

```graph-bar Budget {height=220 colors=blue,orange}
x: expenses.item
y: expenses.plan
y: expenses.spent
```

```map-3d Trip {height=380 style=dots color=orange unit=km}
- Paris
  date: 2026-04-02
  mode: flight
- Tokyo
```
````
