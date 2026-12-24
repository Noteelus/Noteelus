# 快捷键与速查表

macOS 与 Windows/Linux 桌面端快捷键一览，以及浓缩单页语法速查表。

## 导航与空间

| 操作 | macOS | Windows / Linux |
|:-----|:------|:----------------|
| 快速命令面板（搜索笔记与操作） | [[⌘P]] | [[Ctrl+P]] |
| 打开统一媒体图库 | [[⇧⌘F]] | [[Ctrl+Shift+F]] |
| 打开或关闭每周日程 | [[⇧⌘A]] | [[Ctrl+Shift+A]] |
| 打开交互式笔记地图 | [[⇧⌘G]] | [[Ctrl+Shift+G]] |
| 历史中的上一篇笔记 | [[⌘[]] | [[Alt+←]] |
| 历史中的下一篇笔记 | [[⌘]]] | [[Alt+→]] |
| 跳转到第 1–9 个空间 | [[Ctrl+1]] … [[Ctrl+9]] | [[Alt+1]] … [[Alt+9]] |
| 向左 / 向右切换空间 | [[Ctrl+Alt+←]] / [[Ctrl+Alt+→]] | [[Ctrl+Alt+←]] / [[Ctrl+Alt+→]] |

## 全局捕获与剪贴板（桌面端）

只要 Noteelus 正在运行，这些快捷键在任意应用中都能生效（可在**设置 → 托盘、截屏与剪贴板**中单独修改或关闭）：

| 操作 | macOS | Windows / Linux |
|:-----|:------|:----------------|
| 打开剪贴板历史 | [[⌃⇧V]] | [[Ctrl+Alt+Shift+V]] |
| 快速笔记 | [[⌃⇧N]] | [[Ctrl+Alt+Shift+N]] |
| 屏幕截图（区域 / 窗口 / 全屏） | [[⌃⇧2]] | [[Ctrl+Alt+Shift+2]] |
| 截图时切换区域 / 窗口模式 | [[Space]] | [[Space]] |
| 将标注截图保存到磁盘 | [[⌘S]] | [[Ctrl+S]] |
| 手动滚动截图 | [[⌃⇧3]] | [[Ctrl+Alt+Shift+3]] |
| 录制视频与音频 | [[⌃⇧4]] | [[Ctrl+Alt+Shift+4]] |
| Webclip（网页卡片 / 文章 / 书签） | [[⌃⇧W]] | [[Ctrl+Alt+Shift+W]] |

在**剪贴板历史**面板（`⌃⇧V` / `Ctrl+Alt+Shift+V`）中：

| 操作 | macOS | Windows / Linux |
|:-----|:------|:----------------|
| 将选中内容粘贴回上一个应用 | [[Enter]] | [[Enter]] |
| 粘贴为纯文本 | [[Shift+Enter]] | [[Shift+Enter]] |
| 发送选中内容到 Noteelus | [[⌘Enter]] | [[Ctrl+Enter]] |
| 置顶 / 取消置顶选中项 | [[⌘P]] | [[Ctrl+P]] |

## 书写、排版与表格

| 操作 | macOS | Windows / Linux |
|:-----|:------|:----------------|
| 在当前笔记中查找 | [[⌘F]] | [[Ctrl+F]] |
| 在当前笔记中查找与替换 | [[⌥⌘F]] | [[Ctrl+H]] |
| 加粗 / 斜体 / 下划线 | [[⌘B]] / [[⌘I]] / [[⌘U]] | [[Ctrl+B]] / [[Ctrl+I]] / [[Ctrl+U]] |
| 插入链接 / 链接笔记 | [[⌘K]] | [[Ctrl+K]] |
| 撤销 / 重做 | [[⌘Z]] / [[⇧⌘Z]] | [[Ctrl+Z]] / [[Ctrl+Y]] |
| 下一个 / 上一个表格单元格 | [[Tab]] / [[Shift+Tab]] | [[Tab]] / [[Shift+Tab]] |
| 在下方插入表格行 | [[Enter]] | [[Enter]] |

## 辅助视频编辑器

| 操作 | 快捷键 |
|:-----|:-------|
| 播放 / 暂停成片预览 | [[Space]] |
| 从头重新播放 | 重新开始按钮 |
| 设为起点 / 设为终点 | [[I]] / [[O]] |
| 在播放头位置分割片段 | [[S]] |
| 视频效果（缩放、聚光灯、模糊、变速） | 悬停效果胶囊 |
| 逐帧微调 / 前后跳转 ±1 秒 | [[←]] / [[→]]（按住 [[Shift]] 为 ±1 秒） |
| 缩放时间轴 | [[⌘]] / [[Ctrl]] + 滚轮 |

## 单页语法速查表

````markdown
# 一级标题        ## 二级标题
**加粗**  *斜体*  ~~删除线~~  `代码`  a -> b
:red[红色]  :green[绿色]  :blue[蓝色]  :hl[高亮]  :u[下划线]

- [ ] 待办复选框
> [!tip] 提示标题
> 实用提示内容。

:::details[可折叠区块]
默认隐藏的详细内容。
:::

::var[预算 ($)]{budget=2200}
::var-hide{left=${budget - sum(expenses.spent)}}
::note[关联笔记]{ref=UUID}

Table: Expenses
| 项目 | Plan | Spent | Diff |
|:-----|-----:|------:|-----:|
| 餐饮 | 420 | 378 {bg=green} | =plan - spent |
| **合计** | =sum(expenses.plan) | =sum(expenses.spent) | =sum(expenses.diff) |

```graph-bar 预算 {height=220 colors=blue,orange}
x: expenses.item
y: expenses.plan
y: expenses.spent
```

```map-3d 旅行 {height=380 style=dots color=orange unit=km}
- Paris
  date: 2026-04-02
  mode: flight
- Tokyo
```
````
