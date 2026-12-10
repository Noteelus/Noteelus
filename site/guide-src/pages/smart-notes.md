# Smart Notes: Formulas & Tables

Noteelus lets you mix plain notes with live numbers, editable fields, and spreadsheet-style tables — ideal for monthly budgets, trip costs, or scaling recipes without opening a spreadsheet app.

::media{light="/assets/guide/guide-smart-notes.jpg" dark="/assets/guide/guide-smart-notes-dark.jpg" alt="Noteelus Split View showing a live Monthly Budget note with interactive fields, table formulas, and bar chart." caption="Edit a number on the left (or in the rendered card on the right) and totals, text, and charts recalculate instantly."}

## Interactive Fields (`::var`)

A `::var` line creates a clean interactive card in the rendered page. When you change its value in the right pane, Noteelus updates the Markdown text automatically.

```markdown
::var[Host name]{host="Camille"}
::var[Monthly budget ($)]{budget=2450}
::var-edit-int[Guests]{guests=6}
::var[Drinks included?]{drinks=true}
::var[Main dish]{dish=lasagna options=lasagna,"veggie tart",curry}
::var-ro[Address]{address="12 Maple Street"}
::var[Cost per guest ($)]{share=${budget / guests}}
::var-hide{remaining=${budget - sum(expenses.spent)}}
```

- `::var-edit-int` restricts input to whole numbers.
- `options=...` turns the field into a quick dropdown/choice picker.
- `::var-ro` displays a read-only value.
- `::var-hide` computes a value silently without rendering a card, so you can reference `$remaining` smoothly inside a sentence.

## Using Values & Formulas Inline

Reference any field with `$name`, or compute an expression inside `${...}`:

:::example[Live budget calculation]
::var[Monthly budget ($)]{budget=2200}
::var[Rent ($)]{rent=1150}

After rent, you have **${budget - rent} USD** left.
---result---
::var[Monthly budget ($)]{budget=2200}
::var[Rent ($)]{rent=1150}

After rent, you have **1050 USD** left.
:::

## Smart Tables (`Table: Name`)

Add `Table: Name` right above a Markdown table to give it a name you can reference in formulas and charts. Inside any cell, start with `=` to run a calculation using other columns in the same row or whole columns like `expenses.spent`.

:::example[Calculated table with cell shading]
Table: Expenses
| Item | Plan | Spent | Diff |
|:-----|-----:|------:|-----:|
| Rent | 1150 | 1150 | =plan - spent |
| Food | 420 | 378 {bg=green} | =plan - spent |
| Live | 120 | 165 {bg=red} | =plan - spent |
| **Total** | =sum(expenses.plan) | =sum(expenses.spent) | =sum(expenses.diff) |
---result---
| Item | Plan | Spent | Diff |
|:-----|-----:|------:|-----:|
| Rent | 1150 | 1150 | 0 |
| Food | 420 | 378 {bg=green} | 42 |
| Live | 120 | 165 {bg=red} | -45 |
| **Total** | 1690 | 1693 | -3 |
:::

> [!tip] Fast table editing
> Press [[Tab]] or [[Shift+Tab]] inside a table in the editor to jump between cells, press [[Enter]] to add a row underneath, or hover a table to click the quiet **+** buttons for adding rows and columns. Right-click (or long-press on touch) any cell to insert, move, align, or color cells (`{bg=green}`, `{bg=red}`, `{bg=blue}`).

## Cross-Note Values

When you link another note with `::note[November Budget]{budget=UUID}`, you can read any variable or table column defined in that note:

```markdown
Remaining from November: **$budget.remaining USD**
```

## Built-in Functions Reference

Noteelus supports 13 built-in functions inside `${...}` and `=` table cells:

| Function | Example | What it does |
|:---------|:--------|:-------------|
| `sum(list)` | `=sum(expenses.spent)` | Adds all numbers in a column or list |
| `avg(list)` | `=avg(expenses.spent)` | Average of numbers in a column or list |
| `min(list)` | `=min(expenses.spent)` | Smallest number |
| `max(list)` | `=max(expenses.spent)` | Largest number |
| `count(list)` | `=count(expenses.item)` | Number of non-empty items |
| `round(x, n)` | `=round(budget / 7, 2)` | Rounds `x` to `n` decimal places |
| `abs(x)` | `=abs(-45)` | Absolute value (`45`) |
| `floor(x)` | `=floor(7.8)` | Rounds down (`7`) |
| `ceil(x)` | `=ceil(7.2)` | Rounds up (`8`) |
| `if(cond, a, b)` | `=if(guests > 4, "Big table", "Small")` | Conditional choice |
| `len(value)` | `=len(host)` | Length of text or number of items in a list |
| `upper(text)` | `=upper(host)` | Converts text to UPPERCASE |
| `lower(text)` | `=lower(host)` | Converts text to lowercase |
