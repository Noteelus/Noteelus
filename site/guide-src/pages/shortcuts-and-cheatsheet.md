# Shortcuts & Quick Reference

Desktop keyboard shortcuts for macOS and Windows/Linux, followed by a compact syntax cheat sheet.

## Navigation & Spaces

| Action | macOS | Windows / Linux |
|:-------|:------|:----------------|
| Quick Command Palette (search notes & actions) | [[⌘P]] | [[Ctrl+P]] |
| Open Unified Media Gallery | [[⇧⌘F]] | [[Ctrl+Shift+F]] |
| Open or close Weekly Agenda | [[⇧⌘A]] | [[Ctrl+Shift+A]] |
| Open interactive Notes Map | [[⇧⌘G]] | [[Ctrl+Shift+G]] |
| Previous note in history | [[⌘[]] | [[Alt+←]] |
| Next note in history | [[⌘]]] | [[Alt+→]] |
| Jump to Space 1–9 | [[Ctrl+1]] … [[Ctrl+9]] | [[Alt+1]] … [[Alt+9]] |
| Cycle Spaces left / right | [[Ctrl+Alt+←]] / [[Ctrl+Alt+→]] | [[Ctrl+Alt+←]] / [[Ctrl+Alt+→]] |

## Global Capture & Clipboard (Desktop)

These shortcuts work from any app while Noteelus is running (customize or disable any shortcut individually in **Settings → Capture & Clipboard**):

| Action | macOS | Windows / Linux |
|:-------|:------|:----------------|
| Open Clipboard History | [[⌃⇧V]] | [[Ctrl+Alt+Shift+V]] |
| Quick Note | [[⌃⇧N]] | [[Ctrl+Alt+Shift+N]] |
| Screenshot (Area / Window / Full Screen) | [[⌃⇧2]] | [[Ctrl+Alt+Shift+2]] |
| Toggle Area / Window during screenshot | [[Space]] | [[Space]] |
| Save annotated screenshot to disk | [[⌘S]] | [[Ctrl+S]] |
| Manual Scroll Capture | [[⌃⇧3]] | [[Ctrl+Alt+Shift+3]] |
| Record Video & Audio | [[⌃⇧4]] | [[Ctrl+Alt+Shift+4]] |
| Webclip (Visual Card / Article / Bookmark) | [[⌃⇧W]] | [[Ctrl+Alt+Shift+W]] |

Inside the **Clipboard History** palette (`⌃⇧V` / `Ctrl+Alt+Shift+V`):

| Action | macOS | Windows / Linux |
|:-------|:------|:----------------|
| Paste selected item into previous app | [[Enter]] | [[Enter]] |
| Paste as plain text | [[Shift+Enter]] | [[Shift+Enter]] |
| Send selected item to Noteelus | [[⌘Enter]] | [[Ctrl+Enter]] |
| Pin / unpin selected item | [[⌘P]] | [[Ctrl+P]] |

## Writing, Formatting & Tables

| Action | macOS | Windows / Linux |
|:-------|:------|:----------------|
| Find in current note | [[⌘F]] | [[Ctrl+F]] |
| Find & Replace in current note | [[⌥⌘F]] | [[Ctrl+H]] |
| Bold / Italic / Underline | [[⌘B]] / [[⌘I]] / [[⌘U]] | [[Ctrl+B]] / [[Ctrl+I]] / [[Ctrl+U]] |
| Insert link / note link | [[⌘K]] | [[Ctrl+K]] |
| Undo / Redo | [[⌘Z]] / [[⇧⌘Z]] | [[Ctrl+Z]] / [[Ctrl+Y]] |
| Next / Previous table cell | [[Tab]] / [[Shift+Tab]] | [[Tab]] / [[Shift+Tab]] |
| Insert table row below | [[Enter]] | [[Enter]] |

## Assisted Video Editor

| Action | Shortcut |
|:-------|:---------|
| Play / Pause preview of finished cut | [[Space]] |
| Restart playback from beginning | Restart button |
| Mark Start / End here | [[I]] / [[O]] |
| Split passage at playhead | [[S]] |
| Video effects (Zoom, Spotlight, Blur, Speed) | Hover effects pill |
| Step frame / Jump ±1s | [[←]] / [[→]] (hold [[Shift]] for ±1s) |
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
