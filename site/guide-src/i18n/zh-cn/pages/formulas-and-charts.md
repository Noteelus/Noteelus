# 公式、字段与实时图表

Noteelus 互动字段、计算公式、表格、图表与旅行地图的完整语法参考。

## 互动字段（`::var`）

每一行 `::var` 都会在渲染页面上生成可编辑字段。在右侧页面修改数值时，左侧的纯文本也会同步自动更新。

```markdown
::var[接待人]{host="Camille"}
::var[月度预算 ($)]{budget=2450}
::var-edit-int[人数]{guests=6}
::var[自制酥皮？]{homemade=true}
::var[街区]{area=Alfama options=Alfama,Baixa,"Bairro Alto",Belém}
::var-ro[地址]{address="12 Maple Street"}
::var[人均分摊 ($)]{share=${budget / guests}}
::var-hide{remaining=${budget - sum(expenses.spent)}}
```

- `::var-edit-int` 仅接受整数。
- `options=...` 会渲染一个下拉选项选择器。
- `::var-ro` 会渲染只读字段。
- `::var-hide` 仅在后台计算数值而不显示字段卡片，方便你在正文中直接引用 `$remaining`。

## 行内计算、命名表格与跨笔记引用

- 在正文中用 `$name` 显示变量值，或用 `${...}` 计算表达式（例如 `${budget - sum(expenses.spent)}`）。
- 在管道符表格正上方加上 `Table: Expenses` 即可为表格命名。单元格以 `=` 开头即可输入公式（可引用同行其他列，如 `=plan - spent`，或整列，如 `=sum(expenses.spent)`）；在单元格末尾加上 `{bg=green}`、`{bg=red}` 或 `{bg=blue}` 可为单元格填色。
- 使用 `$budget.remaining` 可以读取已关联笔记（`::note[Budget]{budget=UUID}`）中的变量值。

## 全部 13 个内置函数

| 函数 | 示例 | 计算说明 |
|:-----|:-----|:---------|
| `sum(list)` | `=sum(expenses.spent)` | 对一列或列表中的数字求和 |
| `avg(list)` | `=avg(expenses.spent)` | 计算平均值 |
| `min(list)` | `=min(expenses.spent)` | 获取最小值 |
| `max(list)` | `=max(expenses.spent)` | 获取最大值 |
| `count(list)` | `=count(expenses.item)` | 统计非空项目数量 |
| `round(x, n)` | `=round(budget / 7, 2)` | 将 `x` 四舍五入保留 `n` 位小数 |
| `abs(x)` | `=abs(-45)` | 绝对值（`45`） |
| `floor(x)` | `=floor(7.8)` | 向下取整（`7`） |
| `ceil(x)` | `=ceil(7.2)` | 向上取整（`8`） |
| `if(cond, a, b)` | `=if(guests > 4, "大桌", "小桌")` | 条件为真时返回 `a`，否则返回 `b` |
| `len(value)` | `=len(host)` | 文本字符数或列表元素个数 |
| `upper(text)` | `=upper(host)` | 转为大写字母 |
| `lower(text)` | `=lower(host)` | 转为小写字母 |

## 实时图表（`graph-line`、`graph-bar`、`graph-pie`）

图表可以从表格列或普通列表读取数据，并通过 `{height=120..600 colors=...}` 指定高度与颜色（可选 `orange`、`blue`、`gold`、`green`、`violet`、`pink`、`teal` 或 `red`），也可以直接点击渲染后的图表进行可视化调整：

::media{light="/assets/guide/guide-charts.jpg?v=2" dark="/assets/guide/guide-charts-dark.jpg?v=2" alt="Noteelus 笔记中由表格列直接驱动的实时折线图与环形饼图" caption="在笔记内根据表格列实时生成的 graph-line 折线图与 graph-pie 饼图块。"}

````markdown
```graph-bar 计划与实际支出 ($) {height=220 colors=blue,orange}
x: expenses.item
y: expenses.plan
y: expenses.spent
```

```graph-pie 预算分布 {colors=violet,green,blue,orange,teal}
x: ["房租", "餐饮", "休闲"]
y: [1150, 378, 165]
```
````

## 地图设置参考 {#map-settings-reference}

可以通过悬停工具栏调整任意 `map-3d` 或 `map-2d` 代码块，也可以直接编辑其文本参数：

````markdown
```map-3d 亚洲之旅 {height=380 style=dots color=orange unit=km}
- Paris
  date: 2026-04-02
  mode: flight
  从巴黎戴高乐机场晚间出发。

- Hakone
  date: 2026-04-05
  mode: land
  coords: 35.2324, 139.1069
  可远眺富士山的温泉旅馆。
```
````

- **标题行选项**：`height=280..680`、`style=dots|wireframe`、`color=orange|blue|gold|green|violet|pink|teal|red`、`unit=km|mi`、`timeline=full|minimal|off`、`route=on|off`、`visited=on|off`、`graticule=on|off`、`shadow=on|off`，以及已保存的视角参数 `view=lat,lon,zoom`。
- **行程点字段**：`date:`（`YYYY-MM-DD`）、`mode:`（`auto`、`flight`、`land`、`boat`、`walk`）、`coords:`（`lat, lon`）、`pays:` / `country:`（2 位国家代码）、纯文本备注以及 `![图片说明](photo.jpg)`。
