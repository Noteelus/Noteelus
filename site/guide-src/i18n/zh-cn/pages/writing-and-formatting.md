# 书写、排版与笔记链接

使用底部工具栏按钮设置格式，或者直接在并排视图中输入纯 Markdown。与严格 Markdown 不同，在 Noteelus 中**按一次回车键就会直接换行**。

## 文字样式、颜色与高亮

:::example[文字样式与行内颜色]
**加粗**、*斜体*、***粗斜体***、~~删除线~~和`行内代码`。

:red[紧急]、:green[已确认]、:blue[参考]、:hl[高亮]和:u[下划线]。

路线：Paris -> Lisbon。
---result---
**加粗**、*斜体*、***粗斜体***、~~删除线~~和`行内代码`。

:red[紧急]、:green[已确认]、:blue[参考]、:hl[高亮]和:u[下划线]。

路线：Paris -> Lisbon。
:::

> [!note] 保留符号原样显示
> 在符号前加上反斜杠 `\` 即可将其作为纯文本显示（例如 `\$budget` 或 `\*not italic\*`）。

## 标题、列表与互动复选框

在行首输入 `#` 到 `######` 可创建标题，`-` 创建无序列表，`1.` 创建有序列表，`- [ ]` 或 `- [x]` 创建可在渲染页面上直接点击勾选的互动复选框。

:::example[互动复选框]
- [x] 预订阿尔法玛酒店
- [ ] 下载离线地图
- [ ] 打包万能转换插头
---result---
- [x] 预订阿尔法玛酒店
- [ ] 下载离线地图
- [ ] 打包万能转换插头
:::

## 提示框与可折叠区块

使用提示框（`tip`、`note`、`important` 或 `warning`）突出显示重点内容：

```markdown
> [!tip] 可选标题
> 实用的提醒或小贴士。

> [!warning]
> 操作前请先留意这里的风险。
```

把较长的清单或补充细节收进可折叠的 `:::details` 区块中（加上 `{open}` 可默认展开）：

```markdown
:::details[点击展开行李清单]
- 防雨外套
- 旅行充电器
:::

:::details[默认展开]{open}
打开笔记时会自动处于展开状态。
:::
```

## 网页链接与关联笔记

- **网页链接**：直接粘贴任意 `https://...` 网址，或写成 `[Noteelus](https://noteelus.github.io/)`。你可以按空间、容器、文件夹或单篇笔记指定用哪个浏览器打开链接（参阅[空间、浏览器与快速搜索](/guide/spaces-and-organization/#choose-which-web-browser-opens-your-links)）。
- **关联另一篇笔记**：在编辑器中输入 `::note[`（或点击工具栏中的**链接笔记**），即可从工作区选取任意笔记：

```markdown
::note[月度预算]{budget=c436986d-64b8-4c57-91d0-789b124f22ba}
```

点击卡片即可打开该笔记，你还可以在当前笔记中直接读取它的变量（例如 `$budget.remaining`）。

## Webclip（网页卡片） {#web-clips-visual-cards}

使用[菜单栏 Webclip](/guide/quick-capture-and-clipboard/#4-quick-note-screen-ocr-webclip) 保存网页时，Noteelus 会插入一个 `:::webclip` 容器块（`mode="easel"`、`mode="article"` 或 `mode="bookmark"`）：

```markdown
:::webclip[Noteelus User Guide]{url="https://noteelus.github.io/guide/" mode="easel" vw=1280 vh=800 sy=0 updated="2026-12-11T09:00:00Z" domain="noteelus.github.io"}
![Noteelus User Guide](webclip_snapshot.png)
:::
```

- **网页卡片（`easel`）**：将捕获的网页快照渲染为互动卡片，带有一键**刷新**按钮，并支持可选的 `crop="left,top,width,height"` 与滚动属性（`vw`、`vh`、`sy`）。
- **文章（`article`）**与**书签（`bookmark`）**：将提取出的离线 Markdown 正文或摘要 `excerpt` 直接保存在同一个 `:::webclip` 块中，随笔记一起完整保存。

## 在文本中调整图片大小与排版

除了使用可视化的**辅助图片编辑器**之外，你也可以用可选属性直接在文本中微调嵌入图片的显示方式：

```markdown
![里斯本日落](photo.png){w=60% align=center}
![放大细节](photo.png){w=40% crop=50,10,45,60}
![旋转图片](photo.png){w=30% rot=90}
```

## 在表格内放入图片与复选框

你可以在表格单元格内直接放入嵌入图片（`![说明文字](photo.png)`）与互动复选框（`[ ]` / `[x]`），用来制作可视化清单、对比矩阵或行李表。大型表格支持流畅滚动与虚拟化渲染，在长笔记中也能保持快速响应。
