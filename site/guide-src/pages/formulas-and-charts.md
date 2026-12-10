# Formulas, Fields & Live Charts

This page gathers the full syntax reference behind Noteelus's live budgets, scaling recipes, interactive charts, and travel maps.

## Interactive Fields (`::var`)

Every `::var` line becomes an editable control in the rendered page — changing it on the right updates the plain text on the left automatically.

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
- `options=...` displays a quick dropdown picker.
- `::var-ro` renders a read-only field.
- `::var-hide` computes a value quietly without showing a field card, ready to display inline as `$remaining`.

## Inline Math, Named Tables & Cross-Note Values

- Display a value anywhere in text with `$name`, or run a calculation inside `${...}` (for example `${budget - sum(expenses.spent)}`).
- Add `Table: Expenses` directly above a pipe table to name it, start cells with `=` for formulas (using other columns in the same row like `=plan - spent` or full columns like `=sum(expenses.spent)`), and add `{bg=green}`, `{bg=red}`, or `{bg=blue}` at the end of a cell to shade it.
- Read values from a linked note (`::note[Budget]{budget=UUID}`) with `$budget.remaining`.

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

Feed charts from table columns or plain lists, and customize `{height=120..600 colors=...}` using `orange`, `blue`, `gold`, `green`, `violet`, `pink`, `teal`, or `red` (or adjust everything visually by clicking the rendered chart):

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

Customize any `map-3d` or `map-2d` block visually from its hover toolbar, or directly in text:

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

- **Header options**: `height=280..680`, `style=dots|wireframe`, `color=orange|blue|gold|green|violet|pink|teal|red`, `unit=km|mi`, `timeline=full|minimal|off`, `route=on|off`, `visited=on|off`, `graticule=on|off`, `shadow=on|off`, and saved camera framing `view=lat,lon,zoom`.
- **Step fields**: `date:` (`YYYY-MM-DD`), `mode:` (`auto`, `flight`, `land`, `boat`, `walk`), `coords:` (`lat, lon`), `pays:` / `country:` (2-letter code), plain-text notes, and `![Caption](photo.jpg)`.
