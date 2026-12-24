# 安装与日常使用

Noteelus 打开即可直接使用，无需登录账号，也不要求联网。

## 1. 在电脑或手机上安装

前往[下载页面](/download/)获取对应系统的免费安装包：

| 设备 | 文件 | 首次打开提示 |
|:-----|:-----|:-------------|
| **Mac**（Apple 芯片与 Intel） | `.pkg` | 如果 macOS 提示无法验证开发者，请打开**系统设置 → 隐私与安全性**，然后点击**仍要打开**。 |
| **Windows 10 / 11** | `.exe` | 如果出现 Windows SmartScreen 提示，请点击**更多信息 → 仍要运行**。 |
| **Linux (x86_64)** | `.AppImage` / Snap | 为 `.AppImage` 添加可执行权限（`chmod +x Noteelus-*.AppImage` 或右键 → **属性**）后运行（依赖 FUSE 3，备用方案：`--appimage-extract-and-run`）。在 Ubuntu 及支持 Snap 的发行版上，也可运行 `sudo snap install noteelus`。 |
| **Android 手机或平板** | `.apk` | 轻触下载好的 `.apk` 文件，并在系统提示时允许安装。 |
| **网页端（Noteelus Anywhere）** | [在浏览器中打开](/anywhere/) | 无需安装应用，即可在任意现代浏览器中访问通过 Google Drive 同步的笔记与加密容器。 |

> [!tip] 已经在 Mac、Windows 或 Linux 上使用 Noteelus？
> 在电脑上打开**设置 → 安装到手机**，连接到同一个家庭 Wi-Fi 后用 Android 手机相机扫描二维码即可传输安装包。完整步骤请参阅[电脑与手机同步](/guide/phone-and-sync/)。

## 2. 选择适合自己的书写方式

你可以直接在成品页面上操作，也可以与纯文本编辑器并排使用：

- **纯净页面**：阅读或演示时可折叠左侧编辑器。你依然可以直接勾选复选框、修改食谱或预算数字、添加地图行程点，还可以通过右键菜单（或点击**插入块**）直接在页面上添加标题、列表、照片或表格。
- **并排视图（桌面端）**：左侧保留纯文本编辑器，右侧实时显示渲染后的页面，输入时即时更新，底部配有格式工具栏。
- **平板模式（Android 平板与 iPad）**：在宽屏平板上，Noteelus 会并排显示笔记与编辑器，将日程的侧边笔记放在本周视图旁，并以双栏布局显示设置。可在**设置 → 平板模式**中调整。
- **手机布局（Android 与 iOS）**：在小屏幕上舒适地浏览清单、行程和食谱，需要补充内容时轻触即可进入编辑。

::media{light="/assets/comp-mobile.jpg?v=7" dark="/assets/comp-mobile-dark.jpg?v=7" alt="智能手机上的 Noteelus 正在显示里斯本旅行笔记。" caption="在 Android 手机与平板上查看和更新旅行计划、清单与笔记，iPhone 与 iPad 版正在开发中。"}

## 3. 主题、字体、语言与窗口置顶

打开**设置**（左侧栏的齿轮图标），可以调整 Noteelus 的外观和行为：

- **主题**：选择**跟随系统**、适合白天阅读的**浅色**纸张主题，或三种深色配色（**石墨灰**、**墨黑**、**摩卡棕**），以及你喜欢的强调色。
- **按视图分组的字体设置**：可为编辑视图（等宽字体包括 JetBrains Mono、IBM Plex Mono 与 PT Mono）和阅读视图（包括 Inter、Literata 与 Nunito）分别选择字体。
- **7 种界面语言**：可随时切换**跟随系统**，或选择 **English**、**Français**、**Español**、**Português (Brasil)**、**Русский**、**Türkçe** 与 **简体中文**。
- **保持窗口置顶**：点击窗口栏上的图钉按钮（或在设置中开启**保持在其他窗口之上**），即可将食谱、清单或会议纪要固定在浏览器或视频通话窗口上方。
- **从设置中打开本指南**：随时在应用内前往**设置 → 关于 → 使用指南**，即可回到本页面。

::media{light="/assets/comp-themes.jpg?v=7" dark="/assets/comp-themes-dark.jpg?v=7" alt="Noteelus 的浅色纸张与深色墨黑主题对比。" caption="白天使用浅色纸张主题，夜间切换为石墨灰、墨黑或摩卡棕。"}

::media{light="/assets/guide/guide-settings.jpg?v=3" dark="/assets/guide/guide-settings-dark.jpg?v=3" alt="Noteelus 设置面板，显示语言、Google Drive、锁定和外观选项。" caption="在设置中管理语言、可选 Google Drive 同步、自动锁定时间与主题选项。"}
