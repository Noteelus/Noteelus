# Formulas, Fields & Live Charts

Full syntax reference for Noteelus interactive fields, calculations, tables, charts, and travel maps.

## Interactive Fields (`::var`)

Every `::var` line becomes an editable field on the rendered page. Changing it on the right updates the plain text on the left automatically.

```markdown
::var[Host name]{host="Camille"}
::var[Monthly budget ($)]{budget=2450}
::var-edit-int[Guests]{guests=6}
::var[Homemade pastry?]{homemade=true}
::var[Neighborhood]{area=Alfama options=Alfama,Baixa,"Bairro Alto",Belém}
::var-ro[Address]{address="12 Maple Street"}
::var[Share per person ($)]{share=${budget / guests}}
::var-hide{remaining=${budget - sum(expenses.spent)}}
```

- `::var-edit-int` accepts whole numbers only.
- `options=...` renders a dropdown choice picker.
- `::var-ro` renders a read-only field.
- `::var-hide` computes a value without showing a field card, so you can reference `$remaining` directly in text.

## Inline Math, Named Tables & Cross-Note Values

- Display a variable inline with `$name`, or calculate an expression inside `${...}` (for example `${budget - sum(expenses.spent)}`).
- Put `Table: Expenses` directly above a pipe table to name it. Start cells with `=` for formulas (referencing other columns in the same row like `=plan - spent` or full columns like `=sum(expenses.spent)`), and add `{bg=green}`, `{bg=red}`, or `{bg=blue}` at the end of a cell to shade it.
- Read values from a linked note (`::note[Budget]{budget=UUID}`) using `$budget.remaining`.

## All 13 Built-in Functions

| Function | Example | What it computes |
|:---------|:--------|:-----------------|
| `sum(list)` | `=sum(expenses.spent)` | Sum of numbers in a column or list |
| `avg(list)` | `=avg(expenses.spent)` | Average of numbers |
| `min(list)` | `=min(expenses.spent)` | Smallest number |
| `max(list)` | `=max(expenses.spent)` | Largest number |
| `count(list)` | `=count(expenses.item)` | Number of non-empty items |
| `round(x, n)` | `=round(budget / 7, 2)` | Rounds `x` to `n` decimal places |
| `abs(x)` | `=abs(-45)` | Absolute value (`45`) |
| `floor(x)` | `=floor(7.8)` | Rounds down (`7`) |
| `ceil(x)` | `=ceil(7.2)` | Rounds up (`8`) |
| `if(cond, a, b)` | `=if(guests > 4, "Big table", "Small")` | Picks `a` when true, `b` when false |
| `len(value)` | `=len(host)` | Characters in text or items in a list |
| `upper(text)` | `=upper(host)` | UPPERCASE text |
| `lower(text)` | `=lower(host)` | lowercase text |

## Live Charts (`graph-line`, `graph-bar`, `graph-pie`)

Feed charts from table columns or plain lists, and set `{height=120..600 colors=...}` using `orange`, `blue`, `gold`, `green`, `violet`, `pink`, `teal`, or `red` (or change these visually by clicking the rendered chart):

::media{light="/assets/guide/guide-charts.jpg?v=1" dark="/assets/guide/guide-charts-dark.jpg?v=1" alt="Noteelus note rendering a live line chart and a live donut pie chart fed by Markdown table columns" caption="Live graph-line and graph-pie blocks rendered directly from table columns inside a note."}

````markdown
```graph-bar Planned vs Spent ($) {height=220 colors=blue,orange}
x: expenses.item
y: expenses.plan
y: expenses.spent
```

```graph-pie Budget Split {colors=violet,green,blue,orange,teal}
x: ["Rent", "Food", "Live"]
y: [1150, 378, 165]
```
````

## Map Settings Reference

Adjust any `map-3d` or `map-2d` block from its hover toolbar, or edit its text directly:

````markdown
```map-3d Asia Trip {height=380 style=dots color=orange unit=km}
- Paris
  date: 2026-04-02
  mode: flight
  Evening departure from CDG.

- Hakone
  date: 2026-04-05
  mode: land
  coords: 35.2324, 139.1069
  Ryokan overlooking Mt. Fuji.
```
````

- **Header options**: `height=280..680`, `style=dots|wireframe`, `color=orange|blue|gold|green|violet|pink|teal|red`, `unit=km|mi`, `timeline=full|minimal|off`, `route=on|off`, `visited=on|off`, `graticule=on|off`, `shadow=on|off`, and saved camera view `view=lat,lon,zoom`.
- **Step fields**: `date:` (`YYYY-MM-DD`), `mode:` (`auto`, `flight`, `land`, `boat`, `walk`), `coords:` (`lat, lon`), `pays:` / `country:` (2-letter code), plain-text notes, and `![Caption](photo.jpg)`.
