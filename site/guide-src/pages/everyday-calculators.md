# Budgets, Recipes & Live Lists

Sometimes a plain text note is not quite enough, yet opening a full spreadsheet feels way too heavy. Noteelus lets ordinary notes do the math for you — live, quietly, and right on the page.

## Cooking & Scaling Recipes Automatically

Cooking for 6 friends instead of 8? Put a **Servings** counter at the top of your recipe note. Every time you change that one number, Noteelus recalculates every ingredient weight on the spot — and can even swap cooking tips depending on toggles like *Homemade pastry?*.

::media{light="/assets/guide/guide-recipe.jpg" dark="/assets/guide/guide-recipe-dark.jpg" alt="Grandma's Apple Tart recipe note in Noteelus with servings counter, homemade pastry toggle, and auto-scaling ingredient table." caption="Change 'How many servings?' right on the page and watch every ingredient quantity adjust instantly."}

> [!tip] Keep the Recipe Floating While You Cook
> Click the **Pin** button in the top bar (or *Settings → Keep on top of other windows*) so your recipe stays visible next to a cooking video, or pull it up on your phone in the kitchen via [Google Drive Sync](/guide/phone-and-sync/). You can even embed a short kitchen timer sound right below the steps!

## Monthly & Trip Budgets That Add Up for You

Track household expenses, split a vacation with friends, or plan a home renovation in one readable page. Change any planned or spent amount and your totals, remaining balance, and charts update on the spot.

::media{light="/assets/guide/guide-smart-notes.jpg" dark="/assets/guide/guide-smart-notes-dark.jpg" alt="Monthly Budget note in Noteelus Split View with interactive budget card, calculated Expenses table, and Planned vs Spent bar chart." caption="Edit a number directly in the note or table — totals, remaining budget, and bar charts recalculate live."}

:::example[See how simple a live budget note is]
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

## Assisted Buttons — No Need to Memorize Syntax

You never have to remember special symbols to build a smart note:

- **Insert from the toolbar**: Click **Field**, **Table**, or **Graph** in the bottom formatting bar (or right-click anywhere in a note) to insert ready-made templates.
- **Easy table editing**: Hover over any table and click the quiet **+** buttons along the right or bottom edge to add columns and rows. Press [[Tab]] to move across cells, [[Enter]] to add a row underneath, or right-click a cell to shade it green, red, or blue.
- **Visual chart customization**: Click or hover any chart (**Line**, **Bar**, or **Pie**) to switch chart type, pick colors, or resize it visually without editing text.

*(Ready to dive into all 13 built-in functions, dropdown fields, and cross-note totals? Check [Formulas, Fields & Live Charts](/guide/formulas-and-charts/) whenever you need it.)*
