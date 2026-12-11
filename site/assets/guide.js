/* Noteelus User Guide interactive behaviors: sidebar drawer, search modal, copy buttons, TOC scrollspy. */
(function () {
  var searchIndexPromise = null;

  var rootEl = document.documentElement;
  var searchIndexUrl = rootEl.getAttribute("data-guide-search") || "/guide/search-index.json";
  var copiedLabel = rootEl.getAttribute("data-copied-label") || "Copied";
  var searchEmptyTpl = rootEl.getAttribute("data-search-empty") || 'No matching pages for "{q}".';

  function loadSearchIndex() {
    if (!searchIndexPromise) {
      searchIndexPromise = fetch(searchIndexUrl)
        .then(function (r) {
          if (!r.ok) throw new Error("Failed to load guide index");
          return r.json();
        })
        .catch(function () {
          return [];
        });
    }
    return searchIndexPromise;
  }

  function copyText(text, btn) {
    function markCopied() {
      var prev = btn.textContent;
      btn.classList.add("is-copied");
      btn.textContent = copiedLabel;
      setTimeout(function () {
        btn.classList.remove("is-copied");
        btn.textContent = prev;
      }, 1600);
    }

    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(markCopied).catch(function () {});
      return;
    }
    try {
      var ta = document.createElement("textarea");
      ta.value = text;
      ta.style.position = "fixed";
      ta.style.opacity = "0";
      document.body.appendChild(ta);
      ta.select();
      document.execCommand("copy");
      document.body.removeChild(ta);
      markCopied();
    } catch (_) {}
  }

  function buildSnippetNode(text, query) {
    var span = document.createElement("span");
    span.className = "guide-search-item-snippet";
    var raw = text || "";
    var q = query.trim().toLowerCase();
    if (!q) {
      span.textContent = raw.slice(0, 120);
      return span;
    }
    var lower = raw.toLowerCase();
    var idx = lower.indexOf(q);
    var start = idx >= 0 ? Math.max(0, idx - 36) : 0;
    var end = Math.min(raw.length, start + 130);
    var slice = (start > 0 ? "…" : "") + raw.slice(start, end) + (end < raw.length ? "…" : "");

    if (idx < 0) {
      span.textContent = slice;
      return span;
    }
    var rel = slice.toLowerCase().indexOf(q);
    if (rel < 0) {
      span.textContent = slice;
      return span;
    }
    span.appendChild(document.createTextNode(slice.slice(0, rel)));
    var mark = document.createElement("mark");
    mark.textContent = slice.slice(rel, rel + q.length);
    span.appendChild(mark);
    span.appendChild(document.createTextNode(slice.slice(rel + q.length)));
    return span;
  }

  document.addEventListener("DOMContentLoaded", function () {
    // 1. Mobile sidebar drawer
    var sidebar = document.querySelector("[data-guide-sidebar]");
    var backdrop = document.querySelector("[data-guide-backdrop]");
    var menuBtn = document.querySelector("[data-guide-menu-btn]");
    var closeSidebarBtn = document.querySelector("[data-guide-sidebar-close]");

    function setSidebarOpen(open) {
      if (!sidebar || !backdrop) return;
      sidebar.setAttribute("data-open", open ? "true" : "false");
      backdrop.setAttribute("data-open", open ? "true" : "false");
      if (menuBtn) menuBtn.setAttribute("aria-expanded", open ? "true" : "false");
      document.body.style.overflow = open ? "hidden" : "";
    }

    if (menuBtn) {
      menuBtn.addEventListener("click", function () {
        var open = sidebar && sidebar.getAttribute("data-open") === "true";
        setSidebarOpen(!open);
      });
    }
    if (closeSidebarBtn) {
      closeSidebarBtn.addEventListener("click", function () { setSidebarOpen(false); });
    }
    if (backdrop) {
      backdrop.addEventListener("click", function () { setSidebarOpen(false); });
    }

    // 2. Copy buttons on code blocks & split examples
    document.querySelectorAll("[data-copy-btn]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        var container = btn.closest(".code-wrap, .example-pane-source");
        var code = container ? container.querySelector("pre") : null;
        if (code) copyText(code.textContent || "", btn);
      });
    });

    // 3. Right-hand "On this page" ScrollSpy
    var tocLinks = Array.prototype.slice.call(document.querySelectorAll(".guide-toc-link"));
    if (tocLinks.length && "IntersectionObserver" in window) {
      var headingMap = [];
      tocLinks.forEach(function (link) {
        var id = (link.getAttribute("href") || "").replace(/^#/, "");
        var el = id ? document.getElementById(id) : null;
        if (el) headingMap.push({ el: el, link: link });
      });

      function setActiveToc(activeLink) {
        tocLinks.forEach(function (l) {
          l.classList.toggle("is-active", l === activeLink);
        });
      }

      if (headingMap.length) setActiveToc(headingMap[0].link);

      var observer = new IntersectionObserver(function (entries) {
        entries.forEach(function (entry) {
          if (entry.isIntersecting) {
            var match = headingMap.find(function (h) { return h.el === entry.target; });
            if (match) setActiveToc(match.link);
          }
        });
      }, { rootMargin: "-82px 0px -70% 0px", threshold: 0 });

      headingMap.forEach(function (h) { observer.observe(h.el); });
    }

    // 4. Native <dialog> Search modal
    var dialog = document.querySelector("[data-guide-search-dialog]");
    var searchInput = document.querySelector("[data-guide-search-input]");
    var resultsBox = document.querySelector("[data-guide-search-results]");
    var searchClose = document.querySelector("[data-guide-search-close]");
    var searchOpenBtns = document.querySelectorAll("[data-guide-search-open]");
    var selectedIdx = 0;
    var renderedItems = [];

    function updateSelected(nextIdx) {
      if (!renderedItems.length) return;
      selectedIdx = (nextIdx + renderedItems.length) % renderedItems.length;
      renderedItems.forEach(function (el, idx) {
        el.setAttribute("aria-selected", idx === selectedIdx ? "true" : "false");
        if (idx === selectedIdx) el.scrollIntoView({ block: "nearest" });
      });
    }

    function renderResults(entries, query) {
      if (!resultsBox) return;
      resultsBox.textContent = "";
      renderedItems = [];
      selectedIdx = 0;

      var q = (query || "").trim().toLowerCase();
      var matches;
      if (!q) {
        matches = entries.slice(0, 8).map(function (e) {
          return { entry: e, snippet: e.description || e.text, score: 1 };
        });
      } else {
        matches = [];
        entries.forEach(function (e) {
          var title = (e.title || "").toLowerCase();
          var desc = (e.description || "").toLowerCase();
          var headings = (e.headings || []).join(" ").toLowerCase();
          var text = (e.text || "").toLowerCase();
          var score = 0;
          if (title.indexOf(q) >= 0) score += 100;
          if (headings.indexOf(q) >= 0) score += 45;
          if (desc.indexOf(q) >= 0) score += 30;
          if (text.indexOf(q) >= 0) score += 10;
          if (score > 0) {
            var snippet = text.indexOf(q) >= 0 ? e.text : (e.description || e.text);
            matches.push({ entry: e, snippet: snippet, score: score });
          }
        });
        matches.sort(function (a, b) { return b.score - a.score; });
        matches = matches.slice(0, 12);
      }

      if (!matches.length) {
        var empty = document.createElement("div");
        empty.className = "guide-search-empty";
        empty.textContent = searchEmptyTpl.replace("{q}", query.trim());
        resultsBox.appendChild(empty);
        return;
      }

      matches.forEach(function (m, idx) {
        var a = document.createElement("a");
        a.className = "guide-search-item";
        a.href = m.entry.url;
        a.setAttribute("role", "option");
        a.setAttribute("aria-selected", idx === 0 ? "true" : "false");

        var head = document.createElement("div");
        head.className = "guide-search-item-head";
        var t = document.createElement("span");
        t.className = "guide-search-item-title";
        t.textContent = m.entry.title;
        var sec = document.createElement("span");
        sec.className = "guide-search-item-sec";
        sec.textContent = m.entry.section;
        head.appendChild(t);
        head.appendChild(sec);

        a.appendChild(head);
        a.appendChild(buildSnippetNode(m.snippet, q));
        a.addEventListener("mouseenter", function () { updateSelected(idx); });
        resultsBox.appendChild(a);
        renderedItems.push(a);
      });
    }

    function openSearch() {
      if (!dialog) return;
      setSidebarOpen(false);
      if (typeof dialog.showModal === "function") {
        if (!dialog.open) dialog.showModal();
      } else {
        dialog.setAttribute("open", "");
      }
      if (searchInput) {
        searchInput.focus();
        searchInput.select();
      }
      loadSearchIndex().then(function (entries) {
        renderResults(entries, searchInput ? searchInput.value : "");
      });
    }

    function closeSearch() {
      if (!dialog) return;
      if (typeof dialog.close === "function" && dialog.open) dialog.close();
      else dialog.removeAttribute("open");
    }

    searchOpenBtns.forEach(function (btn) {
      btn.addEventListener("click", openSearch);
    });
    if (searchClose) searchClose.addEventListener("click", closeSearch);
    if (dialog) {
      dialog.addEventListener("click", function (e) {
        if (e.target === dialog) closeSearch();
      });
    }
    if (searchInput) {
      searchInput.addEventListener("input", function () {
        loadSearchIndex().then(function (entries) {
          renderResults(entries, searchInput.value);
        });
      });
      searchInput.addEventListener("keydown", function (e) {
        if (e.key === "ArrowDown") {
          e.preventDefault();
          updateSelected(selectedIdx + 1);
        } else if (e.key === "ArrowUp") {
          e.preventDefault();
          updateSelected(selectedIdx - 1);
        } else if (e.key === "Enter" && renderedItems[selectedIdx]) {
          e.preventDefault();
          window.location.href = renderedItems[selectedIdx].href;
        }
      });
    }

    document.addEventListener("keydown", function (e) {
      if ((e.metaKey || e.ctrlKey) && (e.key === "k" || e.key === "K") && !e.shiftKey && !e.altKey) {
        var tag = document.activeElement && document.activeElement.tagName;
        if (tag !== "INPUT" && tag !== "TEXTAREA") {
          e.preventDefault();
          if (dialog && dialog.open) closeSearch();
          else openSearch();
        }
      } else if (e.key === "Escape") {
        setSidebarOpen(false);
      }
    });
  });
})();
