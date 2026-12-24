# AI 助手（MCP）

在 macOS、Windows 和 Linux 上，将 Claude Desktop、Claude Code、Cursor、Gemini CLI 或 Antigravity 等本地 AI 助手直接连接到你的 Noteelus 笔记、实时公式、每周日程与附件。

所有通信都通过 Model Context Protocol（MCP）在你自己的电脑本地完成。你的数据不会经过任何 Noteelus 服务器，而且 MCP 在你手动开启之前保持关闭状态。

::media{light="/assets/guide/guide-mcp-server.jpg?v=3" dark="/assets/guide/guide-mcp-server-dark.jpg?v=3" alt="Noteelus 的 AI 连接器 (MCP) 设置界面，展示服务器开关、权限切换、空间筛选、Claude Desktop、Cursor、Claude Code、Antigravity 和 Gemini CLI 一键配置、手动连接按钮、近期活动日志以及浮动 MCP 编辑提示。" caption="在 设置 -> AI 连接器 (MCP) 中开启本地 MCP 服务器，选择要开放的空间与权限，并一键连接支持的 AI 应用。"}

## 1. 一键开启并连接

1. 在桌面端打开**设置 → AI 连接器 (MCP)**。
2. 开启**启用本地 MCP 服务器**。Noteelus 会启动一个仅绑定 `127.0.0.1` 的本地服务器（默认端口 `41731`），并显示绿色的**监听中**状态标签。
3. 在**连接 AI 助手**下，点击 **Claude Desktop**、**Cursor**、**Claude Code**、**Antigravity** 或 **Gemini CLI**（Noteelus 也会自动检测 **Gemini**）旁的**安装**。Noteelus 会更新对应应用的 MCP 配置文件，同时保留你已配置的其他 MCP 服务器。
4. 重启你的 AI 助手（或重新加载其 MCP 服务器），即可看到 `noteelus` 工具。

如果 AI 助手调用工具时 Noteelus 处于关闭状态，`Noteelus --mcp` 启动器会在菜单栏或系统托盘中静默唤醒 Noteelus 并转发请求。

## 2. 助手可以做什么

根据你授予的权限，连接后的助手可以实时协助处理笔记本内容：

- **搜索与阅读笔记**：浏览空间、容器与文件夹，进行忽略重音符号的全文或语义搜索（支持 `modality` 与 PDF `page` 结果），查找相似笔记（`find_similar_notes`），搜索附件（`search_attachments`），查看屏幕当前打开的笔记，以及读取完整 Markdown 内容。
- **安全编辑笔记**：新建笔记、精确替换片段、追加内容、重命名、移动或将笔记移入废纸篓（不会永久删除）。
- **处理实时公式与表格（Notee 1）**：读取公式计算结果，在不破坏格式的前提下修改 `::var` 字段，在表格汇总行之前插入新行，更新单个单元格，并即时检查公式错误。
- **整理每周日程**：查看本周任务、磁贴、日历事件与目标，添加或更新任务（包含**子任务**），放置或勾选磁贴，并将任务关联到笔记。
- **查看与添加附件**：列出并读取笔记中的文本文档（PDF、DOCX、ODT、RTF、Markdown、代码）和图片，或将磁盘上的本地文件附加到笔记（无 50 MiB 大小限制）。
- **可选剪贴板历史（Maccy）**：默认关闭。如需让助手搜索近期复制的片段或查看复制的图片，可开启**允许剪贴板历史（Maccy）**。来自密码管理器和隐藏标记的内容始终被排除。

## 3. 隐私、范围与可撤回保护

Noteelus 对每一次 MCP 请求都执行严格的本地保护：

- **只读或读写模式**：随时在**只读**（所有写入工具都会从助手的工具列表中隐藏）与**读写**之间切换。
- **允许的空间**：开放**所有空间**，或仅勾选特定空间（例如仅允许**工作**，让**个人**空间保持不可见）。
- **钥匙串始终不可访问**：钥匙串中的密码、2FA 验证码和银行卡即使在解锁状态下也不会暴露给任何 MCP 客户端。
- **已锁定的加密文件夹保持不可见**：锁定状态的加密容器无法列出或读取。已解锁的加密笔记可以原地编辑，但 MCP 禁止将其移出到未加密文件夹。
- **自动版本快照与废纸篓**：每次 AI 修改笔记之前，Noteelus 都会在版本历史中自动保存一条 `MCP_EDIT` 快照，方便随时对比或恢复旧版本。通过 MCP 删除笔记只会移入废纸篓。
- **应用锁会立即暂停访问**：当 Noteelus 处于锁定状态时，MCP 服务器会拒绝所有请求，直到你解锁应用。
- **实时可见**：开启**AI 编辑时显示通知**后，助手修改笔记时会弹出带**打开**按钮的轻提示；你也可以在设置中随时查看或清空**近期活动**日志。

## 4. 手动配置（其他 MCP 客户端）

在**设置 → AI 连接器 (MCP)** 中，你可以点击**复制 stdio** 或**复制 HTTP** 来配置其他兼容 MCP 的客户端：

- **Stdio（`Noteelus --mcp`，推荐）**：即使 Noteelus 已关闭也能使用（后台静默唤醒），且无需在客户端配置文件中保存令牌：

```json
{
  "mcpServers": {
    "noteelus": {
      "command": "/Applications/Noteelus.app/Contents/MacOS/Noteelus",
      "args": ["--mcp"]
    }
  }
}
```

- **直连 Streamable HTTP（`127.0.0.1`）**：使用保存在系统钥匙串中的 256 位 Bearer 令牌（随时点击**重新生成令牌**即可立即吊销旧令牌）：

```json
{
  "mcpServers": {
    "noteelus": {
      "url": "http://127.0.0.1:41731/mcp",
      "headers": {
        "Authorization": "Bearer YOUR_TOKEN"
      }
    }
  }
}
```

> [!tip] Google Drive 同步自动保持一致
> 通过 MCP 完成的编辑会立即保存在本地，如果你开启了 Google Drive 同步，改动会自动同步到其他设备。
