# Writing & Formatting

Noteelus uses clean, readable Markdown. You do not have to memorize syntax — the bottom toolbar can insert headings, styles, checklists, tables, and blocks for you, and you can also type them directly.

## Headings, Paragraphs & Line Breaks

Start a line with `#` for a title, `##` for a section heading, or `###` through `######` for smaller subheadings. Unlike strict Markdown, **single line breaks show up right where you type them**, without needing an extra blank line.

## Emphasis, Colors & Highlights

:::example[Text styles and inline colors]
**Bold**, *italic*, ***both***, ~~strikethrough~~, and `inline code`.

:red[Urgent], :green[confirmed], :blue[link note], :hl[highlighted], and :u[underlined].

Travel route: Paris -> Lisbon.
---result---
**Bold**, *italic*, ***both***, ~~strikethrough~~, and `inline code`.

:red[Urgent], :green[confirmed], :blue[link note], :hl[highlighted], and :u[underlined].

Travel route: Paris -> Lisbon.
:::

> [!note] Literal symbols
> Put a backslash `\` before a symbol if you want to show it literally without formatting — for example `\$budget` or `\*not italic\*`.

## Lists & Interactive Checklists

Use `-` for bullet lists and `1.` for numbered lists. Add `[ ]` or `[x]` to create interactive checkboxes — clicking a checkbox in the rendered page updates the Markdown file automatically.

:::example[Interactive checklists]
- [x] Pack passport and charger
- [ ] Download offline map
- [ ] Buy metro pass
---result---
- [x] Pack passport and charger
- [ ] Download offline map
- [ ] Buy metro pass
:::

## Callouts & Collapsible Sections

Callouts draw attention to tips, warnings, or key reminders:

```markdown
> [!tip] Optional custom title
> Add helpful advice here.

> [!note]
> Background detail to keep in mind.

> [!important]
> Something you do not want to miss.

> [!warning]
> Watch out before taking this action.
```

Need to tuck away long details, packing lists, or technical notes? Wrap them inside a `:::details` block (add `{open}` if you want it expanded by default):

```markdown
:::details[Click to expand packing list]
- Rain jacket
- Universal adapter
:::

:::details[Open by default]{open}
This section starts expanded.
:::
```

## Links & Linked Notes

- **Web links**: Paste any `https://...` URL directly, or write `[Noteelus site](https://noteelus.github.io/)`.
- **Link another note**: Type `::note[` in the editor (or use the Link button in the toolbar) to pick any note from your workspace:

```markdown
::note[Monthly Budget]{budget=c436986d-64b8-4c57-91d0-789b124f22ba}
```

Clicking the card opens that note, and you can even read its variables (for example `$budget.remaining`) right inside the current note.

## Custom Note Icons

Give any note its own recognizable icon from **127 curated monochrome icons** organized into 8 categories (*General*, *Work & Projects*, *Tech & Code*, *People & Communication*, *Everyday & Finance*, *Travel & Nature*, *Learning & Creative*, and *Objects & Markers*). Right-click a note in the Explorer (or open its tab menu) and choose **Icon…** with instant search.
