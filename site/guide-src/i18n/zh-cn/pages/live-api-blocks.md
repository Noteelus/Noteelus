# 实时网络数据（API 块）

`api` 代码块允许笔记**仅在你点击刷新 (↻) 时**从 `https://` 地址获取实时 JSON 数据（例如在旅行笔记中查看目的地当前天气），并将任意字段显示在正文或表格中。

::media{light="/assets/guide/guide-api-blocks.jpg?v=1" dark="/assets/guide/guide-api-blocks-dark.jpg?v=1" alt="Noteelus 笔记中的实时 API 代码块，显示刷新后的里斯本天气与格式化公式结果" caption="直接在笔记内刷新的 Open-Meteo API 块，获取的实时数值可复用在公式与正文中。"}

## 示例：实时目的地天气

Open-Meteo 免费且不需要 API 密钥。将这段代码添加到旅行笔记中：

````markdown
```api lisbon
GET https://api.open-meteo.com/v1/forecast?latitude=38.72&longitude=-9.14&current=temperature_2m,wind_speed_10m
```

里斯本当前气温 **$lisbon.current.temperature_2m °C**，风速 **$lisbon.current.wind_speed_10m km/h**。
````

- **按需请求、离线安全**：不会在后台自动运行。离线时卡片只会提示无法连接，笔记的其他功能照常使用。
- **仅限 HTTPS**：不支持明文 `http://` 地址。

## 从笔记字段传入动态参数

你可以用 `${...}` 把同一篇笔记中的变量插入请求网址：

````markdown
::var[纬度]{lat=35.68}
::var[经度]{lon=139.69}

```api forecast
GET https://api.open-meteo.com/v1/forecast?latitude=${lat}&longitude=${lon}&current=temperature_2m
```
````

## 仅保存在本机的 API 密钥（`{{key}}`）

切勿将私人 API 密钥直接粘贴进 Markdown 笔记正文：

1. 将密钥保存在本机 Noteelus 的本地密钥存储库中，并严格绑定到单一目标域名（例如 `api.example.com`）。
2. 在请求头或网址中使用 `{{my_key}}` 安全引用它：

````markdown
```api metrics
GET https://api.example.com/v1/summary
Authorization: Bearer {{my_key}}
```
````

Noteelus 会在发送请求前核验密钥是否绑定到 `api.example.com`，并且绝不会把密钥写入笔记文本或同步文件中。
