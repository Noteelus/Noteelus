# Writing, Formatting & Note Links

Format notes using the bottom toolbar buttons, or type plain Markdown directly in Split View. Unlike strict Markdown, **a single line break appears right where you press Enter**.

## Text Styles, Colors & Highlights

:::example[Text styles and inline colors]
**Bold**, *italic*, ***both***, ~~strikethrough~~, and `inline code`.

:red[Urgent], :green[confirmed], :blue[reference], :hl[highlighted], and :u[underlined].

Route: Paris -> Lisbon.
---result---
**Bold**, *italic*, ***both***, ~~strikethrough~~, and `inline code`.

:red[Urgent], :green[confirmed], :blue[reference], :hl[highlighted], and :u[underlined].

Route: Paris -> Lisbon.
:::

> [!note] Literal symbols
> Put a backslash `\` before a symbol to keep it as plain text (for example `\$budget` or `\*not italic\*`).

## Headings, Lists & Interactive Checklists

Start a line with `#` through `######` for headings, `-` for bullet lists, `1.` for numbered lists, and `- [ ]` or `- [x]` for interactive checkboxes you can tick directly on the rendered page.

:::example[Interactive checklists]
- [x] Book hotel in Alfama
- [ ] Download offline map
- [ ] Pack universal adapter
---result---
- [x] Book hotel in Alfama
- [ ] Download offline map
- [ ] Pack universal adapter
:::

## Callouts & Collapsible Sections

Use callouts (`tip`, `note`, `important`, or `warning`) to draw attention to key points:

```markdown
> [!tip] Optional title
> Helpful reminder or tip.

> [!warning]
> Watch out before doing this.
```

Hide long checklists or extra details inside a collapsible `:::details` block (add `{open}` to start expanded):

```markdown
:::details[Click to expand packing list]
- Rain jacket
- Travel charger
:::

:::details[Open by default]{open}
Starts expanded automatically.
:::
```

## Web Links & Linked Notes

- **Web links**: Paste any `https://...` address directly, or write `[Noteelus](https://noteelus.github.io/)`. You can pick which browser opens links per Space, Container, Folder, or Note (see [Spaces, Browsers & Quick Search](/guide/spaces-and-organization/#choose-which-web-browser-opens-your-links)).
- **Link another note**: Type `::note[` in the editor (or click **Link a note** in the toolbar) to pick any note in your workspace:

```markdown
::note[Monthly Budget]{budget=c436986d-64b8-4c57-91d0-789b124f22ba}
```

Clicking the card opens that note, and you can also read its variables (such as `$budget.remaining`) inside the current note.

## Web Clips (Visual Cards)

When you save a page with [Menu Bar Webclip](/guide/quick-capture-and-clipboard/#4-quick-note-screen-ocr-webclip), Noteelus inserts a `:::webclip` container block (`mode="easel"`, `mode="article"`, or `mode="bookmark"`):

```markdown
:::webclip[Noteelus User Guide]{url="https://noteelus.github.io/guide/" mode="easel" vw=1280 vh=800 sy=0 updated="2026-12-11T09:00:00Z" domain="noteelus.github.io"}
![Noteelus User Guide](webclip_snapshot.png)
:::
```

- **Visual Card (`easel`)**: Renders the captured snapshot inside an interactive card with a one-click **Refresh** button and optional `crop="left,top,width,height"` / scroll (`vw`, `vh`, `sy`) attributes.
- **Article (`article`)** & **Bookmark (`bookmark`)**: Keep the extracted offline Markdown body or summary `excerpt` inside the same `:::webclip` block so everything travels cleanly with your note.

## Sizing & Arranging Images in Text

Besides using the visual **Photo Editor**, you can adjust how an embedded photo appears on the page with optional attributes:

```markdown
![Lisbon sunset](photo.png){w=60% align=center}
![Zoomed detail](photo.png){w=40% crop=50,10,45,60}
![Rotated](photo.png){w=30% rot=90}
```

## Images & Checkboxes Inside Tables

You can place embedded images (`![Alt](photo.png)`) and interactive checkboxes (`[ ]` / `[x]`) directly inside table cells to build visual checklists, comparison matrices, or packing tables. Large tables scroll and virtualize smoothly to stay fast on long notes.
