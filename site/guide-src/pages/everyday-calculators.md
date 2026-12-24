# Budgets, Recipes & Live Lists

Noteelus can calculate totals, scale quantities, and update charts inside ordinary notes, so you do not need to open a separate spreadsheet for everyday math.

## Scale Recipes Automatically

Put a **Servings** counter at the top of a recipe note. Whenever you change that number for 2, 6, or 10 guests, every ingredient weight in the table updates immediately. You can also add a Yes/No toggle (such as *Homemade pastry?*) to display matching prep notes.

::media{light="/assets/guide/guide-recipe.jpg?v=3" dark="/assets/guide/guide-recipe-dark.jpg?v=3" alt="Grandma's Apple Tart recipe note in Noteelus with servings counter, homemade pastry toggle, and auto-scaling ingredient table." caption="Change 'How many servings?' on the page to recalculate every ingredient quantity automatically."}

> [!tip] Handy while cooking
> Pin the window on top on your computer (*Keep on top of other windows*) or open the recipe on your Android phone via [Computer & Phone Sync](/guide/phone-and-sync/). You can even attach a short kitchen timer audio clip right below the steps.

## Track Monthly & Trip Budgets

Write down planned and actual expenses in a simple table. Whenever you adjust a number, row differences, column totals, your remaining balance, and embedded charts update right away.

::media{light="/assets/guide/guide-smart-notes.jpg?v=3" dark="/assets/guide/guide-smart-notes-dark.jpg?v=3" alt="Monthly Budget note in Noteelus Split View with interactive budget card, calculated Expenses table, and Planned vs Spent bar chart." caption="Edit a number in the note or table to update totals, remaining budget, and bar charts immediately."}

:::example[Live monthly budget example]
::var[Monthly budget ($)]{budget=2200}

Table: Expenses
| Item | Plan | Spent | Diff |
|:-----|-----:|------:|-----:|
| Rent | 1150 | 1150 | =plan - spent |
| Food | 420 | 378 {bg=green} | =plan - spent |
| Live | 120 | 165 {bg=red} | =plan - spent |
| **Total** | =sum(expenses.plan) | =sum(expenses.spent) | =sum(expenses.diff) |

Remaining: **${budget - sum(expenses.spent)} USD**
---result---
::var[Monthly budget ($)]{budget=2200}

| Item | Plan | Spent | Diff |
|:-----|-----:|------:|-----:|
| Rent | 1150 | 1150 | 0 |
| Food | 420 | 378 {bg=green} | 42 |
| Live | 120 | 165 {bg=red} | -45 |
| **Total** | 1690 | 1693 | -3 |

Remaining: **507 USD**
:::

## Build Tables & Charts With the Toolbar

You do not need to memorize syntax to use live notes:

- **Insert ready-made blocks**: Click **Field**, **Table**, or **Graph** in the bottom toolbar (or right-click in a note) to insert a starting template.
- **Fast table editing**: Hover over a table and click the **+** buttons on its right or bottom edge to add columns and rows. Press [[Tab]] to move across cells, [[Enter]] to add a new row below, or right-click a cell to color it green, red, or blue. You can also put **embedded images and interactive checkboxes** straight inside table cells.
- **Visual chart controls**: Click or hover over any chart (**Line**, **Bar**, or **Pie**) to change its type, colors, title, or height without editing text.

*(For all 13 built-in functions, dropdown fields, and cross-note totals, see [Formulas, Fields & Live Charts](/guide/formulas-and-charts/).)*
