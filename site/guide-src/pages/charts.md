# Live Charts

Turn any named table (`Table: Expenses`) or list of numbers into a clean line, bar, or pie chart. Whenever a number changes in your note, the chart redraws immediately.

## Three Chart Types

Start a fenced block with `graph-line` (or simply `graph`), `graph-bar`, or `graph-pie`, followed by an optional title and `{settings}`:

| Fence keyword | Best for | Needs `x:`? |
|:--------------|:---------|:------------|
| `graph-line` (or `graph`) | Trends over days, weeks, or numbers | Yes |
| `graph-bar` | Comparing categories side by side | Yes |
| `graph-pie` | Proportions of a whole | Optional |

## Plotting From a Table

Feed `x:` and one or more `y:` lines directly from your table columns:

````markdown
Table: Week
| Day | High (°C) | Low (°C) |
|:----|----------:|---------:|
| Mon | 12 | 4 |
| Tue | 15 | 6 |
| Wed | 14 | 5 |

```graph-line Weekly Temperatures (°C) {height=220 colors=orange,blue}
x: week.day
y: week.high
y: week.low
```
````

Want a bar comparison or breakdown pie instead? Use the exact same pattern:

````markdown
```graph-bar Planned vs Spent ($) {height=240 colors=blue,orange}
x: expenses.item
y: expenses.plan
y: expenses.spent
```

```graph-pie Where the budget goes {colors=violet,green,blue,orange,teal}
x: ["Rent", "Food", "Live"]
y: [1150, 378, 165]
```
````

## Customizing Height & Colors

You do not have to edit `{height=... colors=...}` by hand if you do not want to: hover or click a rendered chart in the right pane to switch between **Line**, **Bar**, and **Pie**, change the title, adjust height (`120` to `600` dp), or pick series colors visually. Noteelus writes the exact attribute update cleanly back into your note, ready for Undo at any time.

Available built-in palette names: `orange`, `blue`, `gold`, `green`, `violet`, `pink`, `teal`, `red`.
