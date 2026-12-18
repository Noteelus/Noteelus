# 电脑与手机同步

在 Mac 或 Windows 电脑桌前写好笔记，出门时即可在 Android 手机上打开同样的笔记、清单、预算和离线地图。

## 1. 通过二维码在 Android 手机上安装 Noteelus

如果电脑上已经安装了 Noteelus，你可以直接通过家庭 Wi-Fi 把 Android 应用传到手机上：

1. 在电脑上打开**设置 → 安装到手机**。
2. 用 Android 手机相机扫描二维码（两台设备需连接到同一 Wi-Fi 网络）。
3. 打开链接，按提示允许安装并启动 Noteelus。
4. 如果电脑连接了 Google Drive，在手机上登录同一个 Google 账号即可拉取你的笔记。

::media{light="/assets/guide/guide-phone-install.jpg?v=2" dark="/assets/guide/guide-phone-install-dark.jpg?v=2" alt="Noteelus 安装到手机对话框，显示二维码和分步 Android 安装说明。" caption="通过本地 Wi-Fi 用二维码直接从电脑将 Android 安装包发送至手机。"}

## 2. 使用 Google Drive 与日历在多设备间同步

Google Drive 和 Google 日历同步完全可选。当你在**设置 → Google Drive 与日历**中开启后：

- **仅限你自己的 Drive**：Noteelus 会在你的 Google Drive 中创建一个 `Noteelus` 文件夹，且仅能访问它自己在该文件夹内创建的文件，无法查看你的其他 Drive 文件或照片。
- **设备直连同步**：数据直接在你的设备与 Google Drive 之间传输，中间没有第三方 Noteelus 服务器。
- **每个空间可绑定不同 Google 账号**：用个人 Gmail 同步**个人**空间，用工作账号同步**工作**空间，而把私密空间保持为**仅存本地**。
- **一次登录同时连接 Drive 与日历**：一次 Google 授权即可同时连接 Drive 和 Google 日历（也可以额外添加仅用于日历的账号）。日程磁贴、待办任务、本周目标与置顶笔记都会通过 Drive `Noteelus` 文件夹私密同步。
- **冲突保护**：如果你在两台设备上离线修改了同一篇笔记，Noteelus 会同时保留两个版本，不会默默覆盖你的修改。

> [!tip] 仅退出当前设备
> 在设置中断开 Google Drive 只会退出当前这一台设备的登录。通过可选开关，你可以自行决定是保留该设备上的本地笔记，还是将其干净移除。

## 3. 用智能媒体存储节省手机空间

在**设置 → Google Drive → 默认媒体存储**中，你可以按设备分别设置附件的保存方式：

- **本地保留**：将所有照片、视频和 PDF 下载并保留在当前设备，随时离线查看。
- **大型媒体存至 Google Drive（≥ 3 MB）**：小尺寸照片保留在本地，较大的视频和文件仅存于 Drive；点击播放时再按需流式加载视频。
- **仅在线**：最大限度节省本地存储空间，仅在打开附件时从云端获取。

::media{light="/assets/comp-mobile.jpg?v=6" dark="/assets/comp-mobile-dark.jpg?v=6" alt="Android 上的 Noteelus 正在显示已同步的旅行笔记。" caption="在 Android 上查看和编辑已同步的笔记（iPhone 与 iPad 版即将推出）。"}

## 4. 本地 ZIP 备份与导出

即使不使用 Google Drive，你也可以随时备份或导出全部内容：

- **自动本地 ZIP 备份**：在**设置 → 自动备份**中选择电脑或外接硬盘上的任意文件夹，即可定期自动保存 `.zip` 备份包。
- **导出为 PDF 或图片**：将任意笔记保存为适合打印的 PDF（完整保留表格、图表与固定视角的地图）或高分辨率图片。
- **导出为 Markdown + `media/`**：导出单篇笔记、文件夹、容器或整个空间。被引用的照片、视频或 PDF 会自动打包到 `.zip` 压缩包内的 `media/` 文件夹中，确保在任何工具中都能正常查看。
