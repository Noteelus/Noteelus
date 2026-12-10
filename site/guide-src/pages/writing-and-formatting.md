# Writing, Formatting & Note Links

You can format any note using the bottom toolbar buttons — or type simple Markdown directly in Split View. Unlike strict Markdown, **a single line break shows up right where you press Enter**.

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

> [!note] Showing symbols literally
> Put a backslash `\` before a symbol if you want to keep it as plain text — for example `\$budget` or `\*not italic\*`.

## Headings, Lists & Interactive Checklists

Start a line with `#` through `######` for headings, `-` for bullet lists, `1.` for numbered lists, and `- [ ]` / `- [x]` for interactive checkboxes you can tick directly on the rendered page.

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

Highlight important reminders with callouts (`tip`, `note`, `important`, or `warning`):

```markdown
> [!tip] Optional title
> Helpful reminder or secret trick.

> [!warning]
> Watch out before doing this.
```

Tuck away long lists, reference notes, or extra details inside a collapsible `:::details` block (add `{open}` to start expanded):

```markdown
:::details[Click to expand packing list]
- Rain jacket
- Travel charger
:::

:::details[Open by default]{open}
Starts expanded automatically.
:::
```

## Linking Web Pages & Other Notes

- **Web links**: Paste any `https://...` address directly, or write `[Noteelus](https://noteelus.github.io/)`. *(Remember: you can pick which browser opens links per Space, Container, Folder, or Note — see [Spaces, Browsers & Quick Search](/guide/spaces-and-organization/#pick-which-web-browser-opens-your-links).)*
- **Link another note**: Type `::note[` in the editor (or click **Link a note** in the toolbar) to choose any note in your workspace:

```markdown
::note[Monthly Budget]{budget=c436986d-64b8-4c57-91d0-789b124f22ba}
```

Clicking the card opens that note, and you can also read its variables (such as `$budget.remaining`) right inside the current note.

## Sizing & Arranging Images in Text

Besides using the visual **Photo Editor**, you can also fine-tune how an embedded photo appears on the page with simple attributes:

```markdown
![Lisbon sunset](photo.png){w=60% align=center}
![Zoomed detail](photo.png){w=40% crop=50,10,45,60}
![Rotated](photo.png){w=30% rot=90}
```
