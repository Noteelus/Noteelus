package com.melanoxy.noteelus.data.lan

// The page of a share, whole in one answer: no script, no file of its own to ask for, so that it
// shows on any browser of a network that may have no Internet. Its colours are the app's (light,
// and the Graphite dark background), and follow the reader's own theme
internal fun lanSharePage(files: List<LanSharedFile>, texts: LanSharePageTexts, pathOf: (index: Int) -> String): String =
    page(texts, title = (texts.title ?: files.first().displayName) + " · Noteelus") {
        if (texts.title != null) append("<h1>").append(texts.title.htmlEscaped()).append("</h1>")
        append("<ul>")
        files.forEachIndexed { index, file ->
            append("<li><i>").append(extensionLabelOf(file.displayName).htmlEscaped()).append("</i><div><b>")
            append(file.displayName.htmlEscaped()).append("</b><small>").append(texts.sizeOf(file.sizeBytes).htmlEscaped()).append("</small></div>")
            append("<a href=\"").append(pathOf(index).htmlEscaped()).append("\" download aria-label=\"")
            append(texts.download.htmlEscaped()).append(' ').append(file.displayName.htmlEscaped()).append("\">")
            append(PAGE_ARROW).append("<span>").append(texts.download.htmlEscaped()).append("</span></a></li>")
        }
        append("</ul>")
    }

// What a protected share shows first. Nothing of the files is on it, not even their names
internal fun lanShareCodePage(texts: LanSharePageTexts, problem: String?, action: String, field: String): String =
    page(texts, title = "Noteelus") {
        append("<form method=\"post\" action=\"").append(action.htmlEscaped()).append("\"><label for=\"code\">").append(texts.askCode.htmlEscaped()).append("</label>")
        append("<input id=\"code\" name=\"").append(field).append("\" inputmode=\"numeric\" pattern=\"[0-9]*\" maxlength=\"").append(LAN_SHARE_CODE_LENGTH)
        append("\" autocomplete=\"off\" required autofocus")
        if (problem != null) append(" aria-invalid=\"true\" aria-describedby=\"problem\"")
        append(">")
        if (problem != null) append("<p id=\"problem\" role=\"alert\">").append(problem.htmlEscaped()).append("</p>")
        append("<button>").append(texts.enterCode.htmlEscaped()).append("</button></form>")
    }

private fun page(texts: LanSharePageTexts, title: String, content: StringBuilder.() -> Unit): String = buildString {
    append("<!DOCTYPE html><html lang=\"").append(texts.languageTag.htmlEscaped()).append("\"><head><meta charset=\"utf-8\">")
    append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><meta name=\"color-scheme\" content=\"light dark\">")
    append("<meta name=\"robots\" content=\"noindex\"><title>").append(title.htmlEscaped()).append("</title>")
    append("<style>").append(PAGE_STYLE).append("</style></head><body><main>")
    append("<header>").append(PAGE_MARK).append("<span>Noteelus</span></header><section>")
    content()
    append("</section><footer>").append(texts.keepOpen.htmlEscaped()).append("</footer></main></body></html>")
}

private fun extensionLabelOf(name: String): String =
    name.substringAfterLast('.', "").uppercase().takeIf { it.length in 1..4 } ?: "…"

internal fun String.htmlEscaped(): String = buildString(length) {
    for (char in this@htmlEscaped) when (char) {
        '&' -> append("&amp;")
        '<' -> append("&lt;")
        '>' -> append("&gt;")
        '"' -> append("&quot;")
        '\'' -> append("&#39;")
        else -> append(char)
    }
}

// The app's mark, and the arrow of its download icon
private const val PAGE_MARK =
    "<svg width=\"22\" height=\"22\" viewBox=\"0 0 24 24\" fill=\"none\" stroke-width=\"2.4\" stroke-linecap=\"round\" stroke-linejoin=\"round\" aria-hidden=\"true\">" +
        "<path transform=\"translate(1.1 1.2)\" stroke=\"#1985F6\" d=\"M5 9H19M5 15H19M11 4L7 20M17 4L13 20\"/>" +
        "<path stroke=\"#FF8169\" d=\"M5 9H19M5 15H19M11 4L7 20M17 4L13 20\"/></svg>"
private const val PAGE_ARROW =
    "<svg width=\"16\" height=\"16\" viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"2.2\" stroke-linecap=\"round\" stroke-linejoin=\"round\" aria-hidden=\"true\">" +
        "<path d=\"M12 4v11M7 11l5 5 5-5M5 20h14\"/></svg>"

private const val PAGE_STYLE =
    ":root{--bg:#f4f5f8;--card:#fff;--line:#e2e5ec;--text:#22252b;--muted:#6d727c;--tile:#f1f2f5;--accent:#ff876f;--on:#2b1410;--bad:#c4321f}" +
        "@media(prefers-color-scheme:dark){:root{--bg:#1e1f22;--card:#26272b;--line:#3a3b40;--text:#e6e6e8;--muted:#9a9ca2;--tile:#34353a;--bad:#ff8a7a}}" +
        "*{box-sizing:border-box;margin:0;padding:0}" +
        "body{background:var(--bg);color:var(--text);font:15px/1.45 system-ui,-apple-system,'Segoe UI',Roboto,sans-serif;-webkit-text-size-adjust:100%}" +
        "main{min-height:100vh;min-height:100dvh;max-width:520px;margin:0 auto;padding:28px 16px;display:flex;flex-direction:column;justify-content:center;gap:16px}" +
        "header{display:flex;align-items:center;justify-content:center;gap:8px;font-weight:600}" +
        "section{background:var(--card);border:1px solid var(--line);border-radius:12px;overflow:hidden}" +
        "h1{font-size:17px;line-height:1.35;font-weight:600;padding:16px 18px;overflow-wrap:anywhere}" +
        "ul{list-style:none}ul:first-child li:first-child{border-top:0}li{display:flex;align-items:center;gap:12px;padding:12px 18px;border-top:1px solid var(--line)}" +
        "i{flex:none;width:40px;height:40px;border-radius:8px;background:var(--tile);color:var(--muted);font:600 11px/40px system-ui,sans-serif;text-align:center}" +
        "li div{flex:1;min-width:0}b{display:block;font-weight:500;overflow-wrap:anywhere}small{color:var(--muted);font-size:13px}" +
        "form{display:flex;flex-direction:column;align-items:center;gap:14px;padding:22px 18px 18px}label{text-align:center}" +
        "input{width:168px;height:56px;border:1px solid var(--line);border-radius:8px;background:var(--tile);color:var(--text);font:600 28px/1 ui-monospace,Menlo,Consolas,monospace;letter-spacing:.32em;text-indent:.32em;text-align:center}" +
        "input:focus{outline:2px solid var(--accent);outline-offset:1px}input[aria-invalid]{border-color:var(--bad)}form p{color:var(--bad);font-size:14px;text-align:center}" +
        "button{align-self:stretch;min-height:44px;border:0;border-radius:8px;background:var(--accent);color:var(--on);font:600 14px system-ui,-apple-system,'Segoe UI',Roboto,sans-serif;cursor:pointer}" +
        "button:hover{filter:brightness(1.05)}button:active{filter:brightness(.94)}button:focus-visible{outline:2px solid var(--text);outline-offset:2px}" +
        "a{flex:none;display:inline-flex;align-items:center;gap:7px;min-height:44px;padding:0 14px;border-radius:8px;background:var(--accent);color:var(--on);font-weight:600;font-size:14px;text-decoration:none}" +
        "a:hover{filter:brightness(1.05)}a:active{filter:brightness(.94)}a:focus-visible{outline:2px solid var(--text);outline-offset:2px}" +
        "li:only-child{flex-wrap:wrap}li:only-child a{flex:1 0 100%;justify-content:center}" +
        "@media(max-width:420px){li:not(:only-child) a{padding:0 14px}li:not(:only-child) a span{display:none}}" +
        "footer{color:var(--muted);font-size:13px;text-align:center;padding:0 12px}"
