/* Noteelus Private Admin Stats Dashboard — Firebase Auth (Google) + 1 Firestore doc read.
 * Strict DOM rendering (createElement / textContent only; zero HTML string injection).
 */
(function () {
  var FIREBASE_VER = "11.6.1";
  var SVG_NS = "http://www.w3.org/2000/svg";

  var cfg = window.NOTEELUS_FIREBASE_CONFIG || {};
  var admins = Array.isArray(window.NOTEELUS_COMMUNITY_ADMINS) ? window.NOTEELUS_COMMUNITY_ADMINS : [];
  var isConfigured = Boolean(cfg.apiKey && cfg.projectId && cfg.appId);
  var isLocalHost = window.location.hostname === "localhost" || window.location.hostname === "127.0.0.1";
  var useDemoMode = new URLSearchParams(window.location.search).get("demo") === "1" && (isLocalHost || !isConfigured);

  var state = {
    user: null,
    data: null,
    liveToday: null,
    metric: "dDl",
    range: "30"
  };

  var fb = null;

  var els = {
    gate: document.getElementById("st-auth-gate"),
    gateTitle: document.getElementById("st-gate-title"),
    gateDesc: document.getElementById("st-gate-desc"),
    gateErr: document.getElementById("st-gate-err"),
    signinBtn: document.getElementById("st-signin-btn"),
    gateSignoutBtn: document.getElementById("st-gate-signout-btn"),
    loading: document.getElementById("st-loading"),
    dashboard: document.getElementById("st-dashboard"),
    demoBanner: document.getElementById("st-demo-banner"),
    updated: document.getElementById("st-updated"),
    refreshBtn: document.getElementById("st-refresh-btn"),
    signoutBtn: document.getElementById("st-signout-btn"),
    sourcePills: document.getElementById("st-source-pills"),
    setupDrawer: document.getElementById("st-setup-drawer"),
    setupBody: document.getElementById("st-setup-body"),
    emptyCard: document.getElementById("st-empty-card"),
    content: document.getElementById("st-content"),
    liveToday: document.getElementById("st-live-today"),
    kpis: document.getElementById("st-kpis"),
    splitSection: document.getElementById("st-split-section"),
    splitSub: document.getElementById("st-split-sub"),
    splitBody: document.getElementById("st-split-body"),
    metricBtns: Array.prototype.slice.call(document.querySelectorAll("#st-metric-tabs [data-metric]")),
    rangeBtns: Array.prototype.slice.call(document.querySelectorAll("#st-range-tabs [data-range]")),
    chartTitle: document.getElementById("st-chart-title"),
    chartSummary: document.getElementById("st-chart-summary"),
    chartSvg: document.getElementById("st-chart-svg"),
    chartTip: document.getElementById("st-chart-tip"),
    chartEmpty: document.getElementById("st-chart-empty"),
    chartWrap: document.getElementById("st-chart-wrap"),
    platSub: document.getElementById("st-plat-sub"),
    platforms: document.getElementById("st-platforms"),
    comSub: document.getElementById("st-com-sub"),
    community: document.getElementById("st-community"),
    audSub: document.getElementById("st-aud-sub"),
    audBody: document.getElementById("st-aud-body"),
    gscSub: document.getElementById("st-gsc-sub"),
    gscBody: document.getElementById("st-gsc-body"),
    trafficSection: document.getElementById("st-traffic-section"),
    trafficSub: document.getElementById("st-traffic-sub"),
    trafficBody: document.getElementById("st-traffic-body"),
    relSub: document.getElementById("st-rel-sub"),
    relTbody: document.getElementById("st-releases-tbody"),
    footprint: document.getElementById("st-footprint")
  };

  function el(tag, className, text) {
    var node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined && text !== null) node.textContent = String(text);
    return node;
  }

  function svgEl(tag, attrs) {
    var node = document.createElementNS(SVG_NS, tag);
    if (attrs) {
      Object.keys(attrs).forEach(function (k) {
        node.setAttribute(k, String(attrs[k]));
      });
    }
    return node;
  }

  function clearNode(node) {
    while (node && node.firstChild) node.removeChild(node.firstChild);
  }

  function isAdmin(uid) {
    return Boolean(uid && admins.indexOf(uid) !== -1);
  }

  function fmtInt(v) {
    var n = Number(v);
    if (!isFinite(n)) return "—";
    try {
      return new Intl.NumberFormat(undefined).format(Math.round(n));
    } catch (_) {
      return String(Math.round(n));
    }
  }

  function fmtPct(v) {
    var n = Number(v);
    if (!isFinite(n)) return "—";
    return n.toFixed(1) + "%";
  }

  function fmtPos(v) {
    var n = Number(v);
    if (!isFinite(n) || n <= 0) return "—";
    return n.toFixed(1);
  }

  function formatUpdated(iso) {
    if (!iso) return "Not synced yet";
    var d = new Date(iso);
    if (isNaN(d.getTime())) return String(iso);
    var diffMin = Math.round((Date.now() - d.getTime()) / 60000);
    var rel = "";
    if (diffMin < 2) rel = "just now";
    else if (diffMin < 60) rel = diffMin + "m ago";
    else if (diffMin < 1440) rel = Math.round(diffMin / 60) + "h ago";
    else rel = Math.round(diffMin / 1440) + "d ago";
    return "Last sync: " + d.toLocaleString() + " (" + rel + ")";
  }

  function showGate(mode, errMsg) {
    els.loading.hidden = true;
    els.dashboard.hidden = true;
    els.gate.hidden = false;
    els.gateErr.hidden = !errMsg;
    if (errMsg) els.gateErr.textContent = errMsg;
    if (mode === "forbidden") {
      els.gateTitle.textContent = "Admin access only";
      els.gateDesc.textContent = "This Google account is not listed as an admin for Noteelus Stats.";
      els.signinBtn.hidden = true;
      els.gateSignoutBtn.hidden = false;
    } else {
      els.gateTitle.textContent = "Private Noteelus Stats";
      els.gateDesc.textContent = "Sign in with your admin Google account to view downloads, Search Console metrics, GitHub activity, and community health.";
      els.signinBtn.hidden = false;
      els.gateSignoutBtn.hidden = true;
    }
  }

  function buildDemoData() {
    var history = [];
    var now = new Date();
    var cum = 620;
    for (var i = 29; i >= 0; i--) {
      var dt = new Date(now.getTime() - i * 86400000);
      var ds = dt.toISOString().slice(0, 10);
      var delta = i === 29 ? 0 : 4 + ((i * 7) % 13);
      cum += delta;
      history.push({
        d: ds,
        dl: cum,
        dDl: delta,
        p: { a: Math.round(cum * 0.29), w: Math.round(cum * 0.28), ms: Math.round(cum * 0.24), mi: Math.round(cum * 0.18), l: 1 },
        st: 2 + (i < 10 ? 1 : 0),
        th: 12,
        gscC: 2 + (i % 5),
        gscI: 45 + ((i * 11) % 60),
        ghV: 18 + ((i * 9) % 32),
        vis: 22 + ((i * 5) % 28),
        sDl: Math.max(0, delta - (i % 4))
      });
    }
    return {
      updatedAt: now.toISOString(),
      sources: {
        releases: { ok: true, note: cum + " downloads across 146 releases" },
        repos: { ok: true, note: "3 stars, 1 forks" },
        site: { ok: true, note: "960 visits, 184 site dl (30d)" },
        gsc: { ok: true, note: "112 clicks / 1,940 impr (28d)" },
        traffic: { ok: true, note: "340 views / 14d" },
        community: { ok: true, note: "12 threads, 28 replies" }
      },
      downloads: {
        total: cum,
        releasesCount: 146,
        latestVersion: "v1.0.254",
        latestDate: now.toISOString().slice(0, 10),
        deltas: { d1: 9, d7: 64, d30: cum - 620 },
        split: { new7d: 42, upd7d: 22, new30d: 184, upd30d: Math.max(0, cum - 620 - 184) },
        platforms: { android: 248, windows: 233, macArm: 205, macIntel: 157, linux: 1, other: 0 },
        recentReleases: [
          { tag: "v1.0.254", date: "2026-12-20", total: 6, p: { a: 2, w: 2, ms: 1, mi: 1, l: 0 } },
          { tag: "v1.0.253", date: "2026-12-18", total: 35, p: { a: 11, w: 10, ms: 8, mi: 6, l: 0 } },
          { tag: "v1.0.250", date: "2026-12-15", total: 17, p: { a: 5, w: 5, ms: 4, mi: 2, l: 1 } },
          { tag: "v1.0.249", date: "2026-12-13", total: 4, p: { a: 1, w: 1, ms: 1, mi: 1, l: 0 } },
          { tag: "v1.0.248", date: "2026-12-10", total: 6, p: { a: 2, w: 2, ms: 1, mi: 1, l: 0 } }
        ]
      },
      history: history,
      site: {
        days30: { visits: 960, dlClicks: 184, convPct: 19.2 },
        days7: { visits: 240, dlClicks: 42, convPct: 17.5 },
        today: { visits: 34, dlClicks: 7 },
        byCountry: [
          { cc: "FR", v: 310, dl: 64, conv: 20.6 },
          { cc: "US", v: 245, dl: 48, conv: 19.6 },
          { cc: "DE", v: 98, dl: 21, conv: 21.4 },
          { cc: "BR", v: 74, dl: 14, conv: 18.9 },
          { cc: "GB", v: 62, dl: 11, conv: 17.7 }
        ],
        byReferrer: [
          { ref: "reddit", v: 280, dl: 68, conv: 24.3 },
          { ref: "google", v: 210, dl: 42, conv: 20.0 },
          { ref: "direct", v: 190, dl: 34, conv: 17.9 },
          { ref: "hackernews", v: 140, dl: 22, conv: 15.7 },
          { ref: "github", v: 90, dl: 12, conv: 13.3 }
        ],
        byLanding: [
          { land: "home", v: 410, dl: 84, conv: 20.5 },
          { land: "download", v: 130, dl: 51, conv: 39.2 },
          { land: "compare_obsidian", v: 160, dl: 24, conv: 15.0 },
          { land: "guide", v: 145, dl: 14, conv: 9.7 }
        ],
        byLang: [
          { lang: "en", v: 410 }, { lang: "fr", v: 295 }, { lang: "es", v: 94 },
          { lang: "pt", v: 68 }, { lang: "de", v: 51 }, { lang: "ru", v: 42 }
        ],
        byOs: [
          { os: "mac", v: 360 }, { os: "win", v: 290 }, { os: "android", v: 210 }, { os: "linux", v: 60 }, { os: "ios", v: 40 }
        ],
        dlByPlatform30d: { mac: 56, macIntel: 32, win: 49, linux: 4, android: 43 }
      },
      gsc: {
        siteUrl: "https://noteelus.github.io/",
        endDate: history[history.length - 3].d,
        days28: { clicks: 112, impressions: 1940, ctr: 5.77, position: 14.2 },
        days7: { clicks: 31, impressions: 510, ctr: 6.08, position: 12.6 },
        topQueries: [
          { q: "noteelus", c: 42, i: 118, ctr: 35.6, p: 1.2 },
          { q: "offline notes app mac windows", c: 19, i: 410, ctr: 4.6, p: 9.8 },
          { q: "free offline travel map notes", c: 11, i: 260, ctr: 4.2, p: 11.4 },
          { q: "obsidian alternative offline", c: 9, i: 380, ctr: 2.4, p: 18.2 }
        ],
        topPages: [
          { url: "/", c: 58, i: 940, ctr: 6.2, p: 11.1 },
          { url: "/download/", c: 27, i: 310, ctr: 8.7, p: 7.4 },
          { url: "/compare/obsidian-alternative/", c: 14, i: 390, ctr: 3.6, p: 16.5 }
        ],
        topCountries: [
          { code: "FRA", c: 38, i: 520 },
          { code: "USA", c: 29, i: 610 },
          { code: "DEU", c: 11, i: 180 },
          { code: "BRA", c: 9, i: 150 }
        ],
        devices: [
          { dev: "desktop", c: 76, i: 1220 },
          { dev: "mobile", c: 34, i: 680 },
          { dev: "tablet", c: 2, i: 40 }
        ]
      },
      github: {
        totalStars: 2,
        totalForks: 0,
        repos: {
          site: { name: "Noteelus/noteelus.github.io", stars: 0, forks: 0, openIssues: 0 },
          app: { name: "Noteelus/Noteelus", stars: 2, forks: 0, openIssues: 0 }
        },
        traffic14d: {
          views14d: 340,
          uniques14d: 148,
          clones14d: 12,
          cloneUniques14d: 5,
          referrers: [
            { r: "noteelus.github.io", v: 132, u: 74 },
            { r: "Google", v: 86, u: 45 },
            { r: "reddit.com", v: 41, u: 28 }
          ],
          paths: [
            { path: "/Noteelus/noteelus.github.io", title: "Repository", v: 115, u: 68 },
            { path: "/Noteelus/noteelus.github.io/releases", title: "Releases", v: 98, u: 54 }
          ]
        }
      },
      community: {
        threads: 12,
        replies: 28,
        votes: 49,
        uniqueAuthors: 9,
        byCategory: { question: 5, idea: 4, bug: 3 },
        byStatus: { open: 4, answered: 3, planned: 1, done: 3, closed: 1 }
      },
      meta: { docBytes: 14820, historyDays: history.length }
    };
  }

  function renderSources(sources) {
    clearNode(els.sourcePills);
    clearNode(els.setupBody);
    var labels = {
      releases: "Releases",
      repos: "Repos",
      site: "Site live",
      gsc: "Google Search",
      traffic: "GH Traffic",
      community: "Community"
    };
    var missing = [];
    Object.keys(labels).forEach(function (key) {
      var info = (sources && sources[key]) || { ok: false, note: "Not reported yet" };
      var pill = el("span", "st-src-pill " + (info.ok ? "is-ok" : "is-skip"));
      pill.appendChild(el("i", "st-src-dot"));
      pill.appendChild(document.createTextNode(labels[key]));
      if (info.note) pill.title = info.note;
      els.sourcePills.appendChild(pill);
      if (!info.ok) missing.push({ label: labels[key], note: info.note || "Not configured" });
    });

    if (missing.length) {
      missing.forEach(function (m) {
        var line = el("div", "st-setup-line");
        line.appendChild(el("strong", "", m.label + ": "));
        line.appendChild(document.createTextNode(m.note));
        els.setupBody.appendChild(line);
      });
      els.setupDrawer.hidden = false;
    } else {
      els.setupDrawer.hidden = true;
    }
  }

  function makeKpi(lbl, val, subNodes) {
    var card = el("div", "st-kpi");
    card.appendChild(el("div", "st-kpi-lbl", lbl));
    card.appendChild(el("div", "st-kpi-val", val));
    var sub = el("div", "st-kpi-sub");
    subNodes.forEach(function (n) { sub.appendChild(n); });
    card.appendChild(sub);
    return card;
  }

  function ccToFlag(code) {
    var c = String(code || "").toUpperCase();
    if (!/^[A-Z]{2}$/.test(c) || c === "ZZ" || c === "AS" || c === "AF") return "";
    return String.fromCodePoint(127397 + c.charCodeAt(0), 127397 + c.charCodeAt(1)) + " ";
  }

  function topKeyFromDoc(doc, prefix) {
    var bestK = "";
    var bestV = 0;
    Object.keys(doc || {}).forEach(function (k) {
      if (k.indexOf(prefix) === 0) {
        var v = Number(doc[k] || 0);
        if (v > bestV) {
          bestV = v;
          bestK = k.slice(prefix.length);
        }
      }
    });
    return bestK ? { key: bestK, val: bestV } : null;
  }

  function renderLiveToday(liveDoc) {
    clearNode(els.liveToday);
    if (!liveDoc) {
      els.liveToday.hidden = true;
      return;
    }
    var vis = Number(liveDoc.visits || 0);
    var dl = Number(liveDoc.dl_total || 0);
    var conv = vis > 0 ? (dl / vis) * 100 : 0;
    var topCc = topKeyFromDoc(liveDoc, "cc_");
    var topRef = topKeyFromDoc(liveDoc, "ref_");

    var badge = el("span", "st-live-badge");
    badge.appendChild(el("i", "st-live-dot"));
    badge.appendChild(document.createTextNode("Today (live)"));
    els.liveToday.appendChild(badge);

    function addItem(lbl, val) {
      var item = el("span", "st-live-item");
      item.appendChild(el("strong", "", val));
      item.appendChild(document.createTextNode(lbl));
      els.liveToday.appendChild(item);
    }
    addItem("visits", fmtInt(vis));
    addItem("site downloads", fmtInt(dl));
    if (vis > 0) addItem("conversion", fmtPct(conv));
    if (topCc) addItem("top country", ccToFlag(topCc.key) + topCc.key.toUpperCase() + " (" + fmtInt(topCc.val) + ")");
    if (topRef) addItem("top source", topRef.key + " (" + fmtInt(topRef.val) + ")");
    els.liveToday.hidden = false;
  }

  function renderSplit(data) {
    clearNode(els.splitBody);
    var split = data.downloads && data.downloads.split;
    var site = data.site;
    if (!split || !site) {
      els.splitSection.hidden = true;
      return;
    }
    var tot30 = (split.new30d || 0) + (split.upd30d || 0);
    var tot7 = (split.new7d || 0) + (split.upd7d || 0);
    if (tot30 === 0 && tot7 === 0 && !(site.days30 && site.days30.visits > 0)) {
      els.splitSection.hidden = true;
      return;
    }
    els.splitSection.hidden = false;
    els.splitSub.textContent = "GitHub total vs /download/ clicks · conv " + fmtPct((site.days30 && site.days30.convPct) || 0);

    var grid = el("div", "st-split-grid");
    function addBlock(title, newCnt, updCnt, visits) {
      var total = newCnt + updCnt;
      var newPct = total > 0 ? (newCnt / total) * 100 : 0;
      var updPct = total > 0 ? (updCnt / total) * 100 : 0;
      var blk = el("div", "st-split-block");
      var head = el("div", "st-split-head");
      head.appendChild(el("strong", "", title));
      head.appendChild(el("span", "", fmtInt(total) + " total · " + fmtInt(visits) + " site visits"));
      blk.appendChild(head);
      var track = el("div", "st-stack-track");
      if (newCnt > 0) {
        var sn = el("div", "st-stack-new");
        sn.style.width = Math.max(2, newPct).toFixed(1) + "%";
        track.appendChild(sn);
      }
      if (updCnt > 0) {
        var su = el("div", "st-stack-upd");
        su.style.width = Math.max(2, updPct).toFixed(1) + "%";
        track.appendChild(su);
      }
      blk.appendChild(track);
      var leg = el("div", "st-split-legend");
      var l1 = el("span", "st-leg-item");
      var sw1 = el("i", "st-leg-swatch");
      sw1.style.background = "var(--st-ok)";
      l1.appendChild(sw1);
      l1.appendChild(document.createTextNode("New (/download/): " + fmtInt(newCnt) + " (" + fmtPct(newPct) + ")"));
      var l2 = el("span", "st-leg-item");
      var sw2 = el("i", "st-leg-swatch");
      sw2.style.background = "var(--st-chart-stroke)";
      l2.appendChild(sw2);
      l2.appendChild(document.createTextNode("Updates / GitHub: " + fmtInt(updCnt) + " (" + fmtPct(updPct) + ")"));
      leg.appendChild(l1);
      leg.appendChild(l2);
      blk.appendChild(leg);
      grid.appendChild(blk);
    }

    addBlock("Last 7 days", Number(split.new7d || 0), Number(split.upd7d || 0), Number((site.days7 && site.days7.visits) || 0));
    addBlock("Last 30 days", Number(split.new30d || 0), Number(split.upd30d || 0), Number((site.days30 && site.days30.visits) || 0));
    els.splitBody.appendChild(grid);
  }

  function renderAudience(data) {
    clearNode(els.audBody);
    var s = data.site;
    if (!s || (!((s.byCountry || []).length) && !((s.byReferrer || []).length) && !((s.byLanding || []).length))) {
      els.audSub.textContent = "Collecting first visits…";
      els.audBody.appendChild(el("p", "st-gsc-note", "Anonymous aggregate counters are active on noteelus.github.io (zero cookies, zero IP). Data appears live in Today above and rolls up here nightly."));
      return;
    }
    var d30 = s.days30 || {};
    els.audSub.textContent = fmtInt(d30.visits || 0) + " visits · " + fmtInt(d30.dlClicks || 0) + " dl clicks · " + fmtPct(d30.convPct || 0) + " conv (30d)";

    var grid = el("div", "st-aud-grid");

    // Countries
    var ccWrap = el("div");
    ccWrap.appendChild(el("h3", "st-subhead", "Countries (timezone)"));
    var ccRows = (s.byCountry || []).map(function (r) {
      return [
        { text: ccToFlag(r.cc) + r.cc },
        { text: fmtInt(r.v), cls: "num" },
        { text: fmtInt(r.dl), cls: "num" },
        { text: fmtPct(r.conv), cls: "num" }
      ];
    });
    ccWrap.appendChild(ccRows.length ? buildTable([{ label: "Country" }, { label: "Vis", cls: "num" }, { label: "DL", cls: "num" }, { label: "Conv", cls: "num" }], ccRows) : el("p", "st-gsc-note", "No data yet."));
    grid.appendChild(ccWrap);

    // Referrers
    var refWrap = el("div");
    refWrap.appendChild(el("h3", "st-subhead", "Top sources"));
    var refRows = (s.byReferrer || []).map(function (r) {
      return [
        { text: r.ref, cls: "wrap-cell", title: r.ref },
        { text: fmtInt(r.v), cls: "num" },
        { text: fmtInt(r.dl), cls: "num" },
        { text: fmtPct(r.conv), cls: "num" }
      ];
    });
    refWrap.appendChild(refRows.length ? buildTable([{ label: "Source" }, { label: "Vis", cls: "num" }, { label: "DL", cls: "num" }, { label: "Conv", cls: "num" }], refRows) : el("p", "st-gsc-note", "No data yet."));
    grid.appendChild(refWrap);

    // Landing pages
    var landWrap = el("div");
    landWrap.appendChild(el("h3", "st-subhead", "Entry pages"));
    var landRows = (s.byLanding || []).map(function (r) {
      return [
        { text: r.land, cls: "wrap-cell", title: r.land },
        { text: fmtInt(r.v), cls: "num" },
        { text: fmtInt(r.dl), cls: "num" },
        { text: fmtPct(r.conv), cls: "num" }
      ];
    });
    landWrap.appendChild(landRows.length ? buildTable([{ label: "Page" }, { label: "Vis", cls: "num" }, { label: "DL", cls: "num" }, { label: "Conv", cls: "num" }], landRows) : el("p", "st-gsc-note", "No data yet."));
    grid.appendChild(landWrap);
    els.audBody.appendChild(grid);

    if ((s.byLang && s.byLang.length) || (s.byOs && s.byOs.length)) {
      var extra = el("div", "st-gsc-subgrid");
      extra.style.marginTop = "18px";
      var lgWrap = el("div");
      lgWrap.appendChild(el("h3", "st-subhead", "Browser languages"));
      var lgRow = el("div", "st-chip-row");
      (s.byLang || []).forEach(function (l) {
        var chip = el("span", "st-chip");
        chip.appendChild(el("strong", "", l.lang.toUpperCase()));
        chip.appendChild(document.createTextNode(fmtInt(l.v)));
        lgRow.appendChild(chip);
      });
      lgWrap.appendChild(lgRow);
      extra.appendChild(lgWrap);

      var osWrap = el("div");
      osWrap.appendChild(el("h3", "st-subhead", "Visitor OS"));
      var osRow = el("div", "st-chip-row");
      (s.byOs || []).forEach(function (o) {
        var chip = el("span", "st-chip");
        chip.appendChild(el("strong", "", o.os));
        chip.appendChild(document.createTextNode(fmtInt(o.v)));
        osRow.appendChild(chip);
      });
      osWrap.appendChild(osRow);
      extra.appendChild(osWrap);
      els.audBody.appendChild(extra);
    }
  }

  function renderKpis(data) {
    clearNode(els.kpis);
    var dl = data.downloads || {};
    var deltas = dl.deltas || {};
    els.kpis.appendChild(
      makeKpi("Downloads", fmtInt(dl.total || 0), [
        el("span", "st-delta", "+" + fmtInt(deltas.d1 || 0) + " / 24h"),
        el("span", "", "+" + fmtInt(deltas.d7 || 0) + " 7d"),
        el("span", "", "+" + fmtInt(deltas.d30 || 0) + " 30d")
      ])
    );

    if (data.gsc && data.gsc.days28) {
      var g = data.gsc.days28;
      els.kpis.appendChild(
        makeKpi("Google clicks (28d)", fmtInt(g.clicks || 0), [
          el("span", "", fmtInt(g.impressions || 0) + " impr"),
          el("span", "", fmtPct(g.ctr || 0) + " CTR"),
          el("span", "", "pos " + fmtPos(g.position || 0))
        ])
      );
    } else {
      els.kpis.appendChild(
        makeKpi("Google Search", "—", [el("span", "", "Connect GSC API (free)")])
      );
    }

    var gh = data.github || {};
    var ghSub = [el("span", "", fmtInt(gh.totalForks || 0) + " forks")];
    if (gh.traffic14d) {
      ghSub.push(el("span", "", fmtInt(gh.traffic14d.views14d || 0) + " views / 14d"));
      ghSub.push(el("span", "", fmtInt(gh.traffic14d.uniques14d || 0) + " uniq"));
    } else {
      ghSub.push(el("span", "", fmtInt(dl.releasesCount || 0) + " releases"));
    }
    els.kpis.appendChild(makeKpi("GitHub stars", fmtInt(gh.totalStars || 0), ghSub));

    var com = data.community || {};
    var shipped = (com.byStatus && com.byStatus.done) || 0;
    els.kpis.appendChild(
      makeKpi("Community posts", fmtInt(com.threads || 0), [
        el("span", "", fmtInt(com.replies || 0) + " replies"),
        el("span", "", fmtInt(com.votes || 0) + " votes"),
        el("span", "st-delta", fmtInt(shipped) + " shipped")
      ])
    );
  }

  function hasMetricData(history, metric) {
    if (!Array.isArray(history) || !history.length) return false;
    if (metric === "dl" || metric === "dDl") return true;
    return history.some(function (row) { return Number(row[metric] || 0) > 0; });
  }

  function syncChartControls(history) {
    els.metricBtns.forEach(function (btn) {
      var m = btn.getAttribute("data-metric");
      var avail = hasMetricData(history, m);
      btn.disabled = !avail;
      btn.setAttribute("aria-pressed", m === state.metric ? "true" : "false");
    });
    if (!hasMetricData(history, state.metric)) {
      state.metric = "dDl";
      els.metricBtns.forEach(function (btn) {
        btn.setAttribute("aria-pressed", btn.getAttribute("data-metric") === state.metric ? "true" : "false");
      });
    }
    els.rangeBtns.forEach(function (btn) {
      btn.setAttribute("aria-pressed", btn.getAttribute("data-range") === state.range ? "true" : "false");
    });
  }

  function renderChart(data) {
    var allRows = Array.isArray(data.history) ? data.history.slice() : [];
    syncChartControls(allRows);
    clearNode(els.chartSvg);
    els.chartTip.hidden = true;

    var metricMeta = {
      dDl: { title: "Daily downloads (GitHub)", kind: "bar" },
      dl: { title: "Cumulative downloads", kind: "line" },
      vis: { title: "Site visits (cookie-free)", kind: "bar" },
      sDl: { title: "New downloads (/download/)", kind: "bar" },
      gscC: { title: "Google Search clicks", kind: "bar" },
      gscI: { title: "Google Search impressions", kind: "line" },
      ghV: { title: "GitHub views", kind: "bar" }
    };
    var meta = metricMeta[state.metric] || metricMeta.dDl;
    els.chartTitle.textContent = meta.title;

    var rows = allRows;
    if (state.range !== "all") {
      var lim = parseInt(state.range, 10) || 30;
      if (rows.length > lim) rows = rows.slice(rows.length - lim);
    }

    if (rows.length === 0) {
      els.chartSummary.textContent = "—";
      els.chartSvg.style.display = "none";
      els.chartEmpty.textContent = "No history snapshots yet. Data builds day by day after the first sync.";
      els.chartEmpty.hidden = false;
      return;
    }

    els.chartSvg.style.display = "block";
    els.chartEmpty.hidden = true;

    var vals = rows.map(function (r) { return Number(r[state.metric] || 0); });
    var sum = vals.reduce(function (a, b) { return a + b; }, 0);
    var maxV = Math.max.apply(null, vals.concat([1]));
    var minV = meta.kind === "line" ? Math.min.apply(null, vals) : 0;
    if (meta.kind === "line" && maxV === minV) {
      minV = Math.max(0, minV - 1);
      maxV = maxV + 1;
    }

    if (state.metric === "dl") {
      var gain = vals.length >= 2 ? vals[vals.length - 1] - vals[0] : 0;
      els.chartSummary.textContent = fmtInt(vals[vals.length - 1]) + " total (+" + fmtInt(gain) + " in window)";
    } else {
      els.chartSummary.textContent = fmtInt(sum) + " total · peak " + fmtInt(Math.max.apply(null, vals)) + "/day · " + rows.length + "d";
    }

    var W = 800;
    var H = 240;
    var padL = 44;
    var padR = 14;
    var padT = 16;
    var padB = 30;
    var plotW = W - padL - padR;
    var plotH = H - padT - padB;

    function xFor(idx) {
      if (rows.length === 1) return padL + plotW / 2;
      return padL + (idx / (rows.length - 1)) * plotW;
    }

    function yFor(v) {
      var ratio = (v - minV) / (maxV - minV || 1);
      return padT + plotH - ratio * plotH;
    }

    // Horizontal gridlines (0, 50%, 100%)
    [0, 0.5, 1].forEach(function (frac) {
      var gv = minV + (maxV - minV) * frac;
      var gy = yFor(gv);
      els.chartSvg.appendChild(svgEl("line", { x1: padL, y1: gy, x2: W - padR, y2: gy, class: "st-grid-line" }));
      var lbl = svgEl("text", { x: padL - 8, y: gy + 4, "text-anchor": "end", class: "st-axis-lbl" });
      lbl.textContent = fmtInt(gv);
      els.chartSvg.appendChild(lbl);
    });

    // X axis labels (first, middle, last)
    var xIndices = rows.length === 1 ? [0] : rows.length <= 2 ? [0, rows.length - 1] : [0, Math.floor((rows.length - 1) / 2), rows.length - 1];
    xIndices.forEach(function (idx, pos) {
      var tx = rows.length === 1 ? padL + plotW / 2 : xFor(idx);
      var anchor = pos === 0 && rows.length > 1 ? "start" : pos === xIndices.length - 1 && rows.length > 1 ? "end" : "middle";
      var t = svgEl("text", { x: tx, y: H - 8, "text-anchor": anchor, class: "st-axis-lbl" });
      t.textContent = String(rows[idx].d).slice(5);
      els.chartSvg.appendChild(t);
    });

    var crosshair = svgEl("line", { x1: 0, y1: padT, x2: 0, y2: padT + plotH, class: "st-crosshair", visibility: "hidden" });
    var hoverDot = svgEl("circle", { cx: 0, cy: 0, r: 4.5, class: "st-series-dot", visibility: "hidden" });

    if (meta.kind === "bar") {
      var slotW = plotW / Math.max(rows.length, 1);
      var barW = Math.max(4, Math.min(28, slotW * 0.66));
      rows.forEach(function (r, idx) {
        var bx = padL + idx * slotW + (slotW - barW) / 2;
        var by = yFor(vals[idx]);
        var bh = Math.max(2, padT + plotH - by);
        var rect = svgEl("rect", {
          x: bx.toFixed(1),
          y: by.toFixed(1),
          width: barW.toFixed(1),
          height: bh.toFixed(1),
          rx: 2,
          class: "st-series-bar"
        });
        els.chartSvg.appendChild(rect);
      });
    } else {
      var pts = rows.map(function (r, idx) { return xFor(idx).toFixed(1) + "," + yFor(vals[idx]).toFixed(1); });
      var lineD = "M" + pts.join(" L");
      var areaD = lineD + " L" + xFor(rows.length - 1).toFixed(1) + "," + (padT + plotH) + " L" + xFor(0).toFixed(1) + "," + (padT + plotH) + " Z";
      els.chartSvg.appendChild(svgEl("path", { d: areaD, class: "st-series-area" }));
      els.chartSvg.appendChild(svgEl("path", { d: lineD, class: "st-series-line" }));
      if (rows.length <= 45) {
        rows.forEach(function (r, idx) {
          els.chartSvg.appendChild(svgEl("circle", { cx: xFor(idx).toFixed(1), cy: yFor(vals[idx]).toFixed(1), r: 2.5, class: "st-series-dot" }));
        });
      }
    }

    els.chartSvg.appendChild(crosshair);
    els.chartSvg.appendChild(hoverDot);

    // Interactive invisible hit layer
    var hitRect = svgEl("rect", { x: padL, y: padT, width: plotW, height: plotH, fill: "transparent" });
    function onPointer(ev) {
      var rect = els.chartSvg.getBoundingClientRect();
      if (!rect.width) return;
      var svgX = ((ev.clientX - rect.left) / rect.width) * W;
      var rel = Math.max(0, Math.min(1, (svgX - padL) / plotW));
      var idx = rows.length === 1 ? 0 : Math.round(rel * (rows.length - 1));
      var row = rows[idx];
      var cx = meta.kind === "bar"
        ? padL + idx * (plotW / rows.length) + (plotW / rows.length) / 2
        : xFor(idx);
      var cy = yFor(vals[idx]);
      crosshair.setAttribute("x1", cx.toFixed(1));
      crosshair.setAttribute("x2", cx.toFixed(1));
      crosshair.setAttribute("visibility", "visible");
      hoverDot.setAttribute("cx", cx.toFixed(1));
      hoverDot.setAttribute("cy", cy.toFixed(1));
      hoverDot.setAttribute("visibility", "visible");
      els.chartTip.textContent = row.d + " · " + fmtInt(vals[idx]);
      els.chartTip.hidden = false;
      var pctLeft = (cx / W) * 100;
      els.chartTip.style.left = pctLeft > 65 ? "auto" : Math.max(2, pctLeft) + "%";
      els.chartTip.style.right = pctLeft > 65 ? (100 - pctLeft) + "%" : "auto";
    }
    hitRect.addEventListener("pointermove", onPointer);
    hitRect.addEventListener("pointerdown", onPointer);
    hitRect.addEventListener("pointerleave", function () {
      crosshair.setAttribute("visibility", "hidden");
      hoverDot.setAttribute("visibility", "hidden");
      els.chartTip.hidden = true;
    });
    els.chartSvg.appendChild(hitRect);
  }

  function renderPlatforms(data) {
    clearNode(els.platforms);
    var dl = data.downloads || {};
    var p = dl.platforms || {};
    var total = Math.max(1, Number(dl.total || 0));
    els.platSub.textContent = fmtInt(dl.total || 0) + " total";

    var items = [
      { key: "android", label: "Android (.apk)", val: Number(p.android || 0), color: "var(--st-bar-android)" },
      { key: "windows", label: "Windows (.exe)", val: Number(p.windows || 0), color: "var(--st-bar-win)" },
      { key: "macArm", label: "macOS Apple Silicon (.pkg)", val: Number(p.macArm || 0), color: "var(--st-bar-arm)" },
      { key: "macIntel", label: "macOS Intel (.pkg)", val: Number(p.macIntel || 0), color: "var(--st-bar-intel)" },
      { key: "linux", label: "Linux (.AppImage)", val: Number(p.linux || 0), color: "var(--st-bar-linux)" }
    ].sort(function (a, b) { return b.val - a.val; });

    items.forEach(function (item) {
      var pct = (item.val / total) * 100;
      var row = el("div", "st-bar-row");
      var top = el("div", "st-bar-top");
      top.appendChild(el("span", "st-bar-name", item.label));
      var vSpan = el("span", "st-bar-val");
      vSpan.appendChild(el("strong", "", fmtInt(item.val)));
      vSpan.appendChild(document.createTextNode(" · " + fmtPct(pct)));
      top.appendChild(vSpan);
      var track = el("div", "st-bar-track");
      var fill = el("div", "st-bar-fill");
      fill.style.width = (item.val > 0 ? Math.max(1.5, pct) : 0) + "%";
      fill.style.background = item.color;
      track.appendChild(fill);
      row.appendChild(top);
      row.appendChild(track);
      els.platforms.appendChild(row);
    });
  }

  function renderCommunity(data) {
    clearNode(els.community);
    var com = data.community || {};
    var cats = com.byCategory || {};
    var sts = com.byStatus || {};
    els.comSub.textContent = fmtInt(com.uniqueAuthors || 0) + " contributors";

    var statsRow = el("div", "st-com-stats-row");
    [
      { val: com.threads || 0, lbl: "Threads" },
      { val: com.replies || 0, lbl: "Replies" },
      { val: com.votes || 0, lbl: "Votes" }
    ].forEach(function (s) {
      var box = el("div", "st-mini-stat");
      box.appendChild(el("span", "st-mini-val", fmtInt(s.val)));
      box.appendChild(el("span", "st-mini-lbl", s.lbl));
      statsRow.appendChild(box);
    });
    els.community.appendChild(statsRow);

    var catWrap = el("div");
    catWrap.appendChild(el("div", "st-chip-group-lbl", "Categories"));
    var catRow = el("div", "st-chip-row");
    [
      { label: "Questions", val: cats.question || 0 },
      { label: "Ideas", val: cats.idea || 0 },
      { label: "Bugs", val: cats.bug || 0 }
    ].forEach(function (c) {
      var chip = el("span", "st-chip");
      chip.appendChild(el("strong", "", fmtInt(c.val)));
      chip.appendChild(document.createTextNode(c.label));
      catRow.appendChild(chip);
    });
    catWrap.appendChild(catRow);
    els.community.appendChild(catWrap);

    var stWrap = el("div");
    stWrap.appendChild(el("div", "st-chip-group-lbl", "Status"));
    var stRow = el("div", "st-chip-row");
    [
      { label: "Open", val: sts.open || 0 },
      { label: "Answered", val: sts.answered || 0 },
      { label: "Planned", val: sts.planned || 0 },
      { label: "Done", val: sts.done || 0 },
      { label: "Closed", val: sts.closed || 0 }
    ].forEach(function (c) {
      var chip = el("span", "st-chip");
      chip.appendChild(el("strong", "", fmtInt(c.val)));
      chip.appendChild(document.createTextNode(c.label));
      stRow.appendChild(chip);
    });
    stWrap.appendChild(stRow);
    els.community.appendChild(stWrap);
  }

  function buildTable(headers, rows) {
    var scroll = el("div", "st-table-scroll");
    var table = el("table", "st-table");
    var thead = el("thead");
    var htr = el("tr");
    headers.forEach(function (h) {
      var th = el("th", h.cls || "", h.label);
      htr.appendChild(th);
    });
    thead.appendChild(htr);
    table.appendChild(thead);
    var tbody = el("tbody");
    rows.forEach(function (cells) {
      var tr = el("tr");
      cells.forEach(function (c) {
        var td = el("td", c.cls || "", c.text);
        if (c.title) td.title = c.title;
        tr.appendChild(td);
      });
      tbody.appendChild(tr);
    });
    table.appendChild(tbody);
    scroll.appendChild(table);
    return scroll;
  }

  function renderGsc(data) {
    clearNode(els.gscBody);
    var g = data.gsc;
    if (!g) {
      els.gscSub.textContent = "Not connected";
      var note = el("p", "st-gsc-note");
      note.appendChild(document.createTextNode("Google Search Console is free and adds zero scripts to your site. Enable "));
      note.appendChild(el("code", "", "webmasters.googleapis.com"));
      note.appendChild(document.createTextNode(" in Google Cloud and add your Service Account email as a "));
      note.appendChild(el("strong", "", "Restricted"));
      note.appendChild(document.createTextNode(" user in Search Console (see "));
      note.appendChild(el("code", "", "docs/STATS_FIREBASE_SETUP.md"));
      note.appendChild(document.createTextNode(")."));
      els.gscBody.appendChild(note);
      return;
    }

    els.gscSub.textContent = "28d ending " + (g.endDate || "—");
    var grid = el("div", "st-gsc-subgrid");

    var qWrap = el("div");
    qWrap.appendChild(el("h3", "st-subhead", "Top queries"));
    var qRows = (g.topQueries || []).map(function (r) {
      return [
        { text: r.q, cls: "wrap-cell", title: r.q },
        { text: fmtInt(r.c), cls: "num" },
        { text: fmtInt(r.i), cls: "num" },
        { text: fmtPct(r.ctr), cls: "num" },
        { text: fmtPos(r.p), cls: "num" }
      ];
    });
    qWrap.appendChild(
      qRows.length
        ? buildTable(
            [
              { label: "Query" },
              { label: "Clicks", cls: "num" },
              { label: "Impr", cls: "num" },
              { label: "CTR", cls: "num" },
              { label: "Pos", cls: "num" }
            ],
            qRows
          )
        : el("p", "st-gsc-note", "No search queries recorded yet.")
    );
    grid.appendChild(qWrap);

    var pWrap = el("div");
    pWrap.appendChild(el("h3", "st-subhead", "Top pages"));
    var pRows = (g.topPages || []).map(function (r) {
      return [
        { text: r.url, cls: "wrap-cell", title: r.url },
        { text: fmtInt(r.c), cls: "num" },
        { text: fmtInt(r.i), cls: "num" },
        { text: fmtPct(r.ctr), cls: "num" },
        { text: fmtPos(r.p), cls: "num" }
      ];
    });
    pWrap.appendChild(
      pRows.length
        ? buildTable(
            [
              { label: "Page" },
              { label: "Clicks", cls: "num" },
              { label: "Impr", cls: "num" },
              { label: "CTR", cls: "num" },
              { label: "Pos", cls: "num" }
            ],
            pRows
          )
        : el("p", "st-gsc-note", "No page metrics recorded yet.")
    );
    grid.appendChild(pWrap);
    els.gscBody.appendChild(grid);

    if ((g.topCountries && g.topCountries.length) || (g.devices && g.devices.length)) {
      var extra = el("div", "st-gsc-subgrid");
      extra.style.marginTop = "18px";
      var cWrap = el("div");
      cWrap.appendChild(el("h3", "st-subhead", "Countries"));
      var cRow = el("div", "st-chip-row");
      (g.topCountries || []).forEach(function (c) {
        var chip = el("span", "st-chip");
        chip.appendChild(el("strong", "", c.code));
        chip.appendChild(document.createTextNode(fmtInt(c.c) + " / " + fmtInt(c.i)));
        cRow.appendChild(chip);
      });
      cWrap.appendChild(cRow);
      extra.appendChild(cWrap);

      var dWrap = el("div");
      dWrap.appendChild(el("h3", "st-subhead", "Devices"));
      var dRow = el("div", "st-chip-row");
      (g.devices || []).forEach(function (d) {
        var chip = el("span", "st-chip");
        chip.appendChild(el("strong", "", d.dev));
        chip.appendChild(document.createTextNode(fmtInt(d.c) + " clicks"));
        dRow.appendChild(chip);
      });
      dWrap.appendChild(dRow);
      extra.appendChild(dWrap);
      els.gscBody.appendChild(extra);
    }
  }

  function renderTraffic(data) {
    clearNode(els.trafficBody);
    var tr = data.github && data.github.traffic14d;
    if (!tr) {
      els.trafficSection.hidden = true;
      return;
    }
    els.trafficSection.hidden = false;
    els.trafficSub.textContent = fmtInt(tr.views14d || 0) + " views · " + fmtInt(tr.uniques14d || 0) + " unique · " + fmtInt(tr.clones14d || 0) + " clones";

    var refWrap = el("div");
    refWrap.appendChild(el("h3", "st-subhead", "Top referrers"));
    var refRows = (tr.referrers || []).map(function (r) {
      return [
        { text: r.r, cls: "wrap-cell", title: r.r },
        { text: fmtInt(r.v), cls: "num" },
        { text: fmtInt(r.u), cls: "num" }
      ];
    });
    refWrap.appendChild(
      refRows.length
        ? buildTable([{ label: "Source" }, { label: "Views", cls: "num" }, { label: "Uniq", cls: "num" }], refRows)
        : el("p", "st-gsc-note", "No referrer data.")
    );
    els.trafficBody.appendChild(refWrap);

    var pathWrap = el("div");
    pathWrap.appendChild(el("h3", "st-subhead", "Popular paths"));
    var pathRows = (tr.paths || []).map(function (p) {
      return [
        { text: p.path, cls: "wrap-cell", title: p.title || p.path },
        { text: fmtInt(p.v), cls: "num" },
        { text: fmtInt(p.u), cls: "num" }
      ];
    });
    pathWrap.appendChild(
      pathRows.length
        ? buildTable([{ label: "Path" }, { label: "Views", cls: "num" }, { label: "Uniq", cls: "num" }], pathRows)
        : el("p", "st-gsc-note", "No path data.")
    );
    els.trafficBody.appendChild(pathWrap);
  }

  function renderReleases(data) {
    clearNode(els.relTbody);
    var rels = (data.downloads && data.downloads.recentReleases) || [];
    els.relSub.textContent = "Showing " + rels.length + " of " + fmtInt((data.downloads && data.downloads.releasesCount) || rels.length);
    var maxTot = Math.max.apply(null, rels.map(function (r) { return Number(r.total || 0); }).concat([1]));

    rels.forEach(function (r) {
      var p = r.p || {};
      var tr = el("tr");
      tr.appendChild(el("td", "", r.tag || "—"));
      tr.appendChild(el("td", "", r.date || "—"));
      var totTd = el("td", "num");
      totTd.appendChild(el("strong", "", fmtInt(r.total || 0)));
      tr.appendChild(totTd);
      tr.appendChild(el("td", "num", fmtInt(p.a || 0)));
      tr.appendChild(el("td", "num", fmtInt(p.w || 0)));
      tr.appendChild(el("td", "num", fmtInt(p.ms || 0)));
      tr.appendChild(el("td", "num", fmtInt(p.mi || 0)));
      tr.appendChild(el("td", "num", fmtInt(p.l || 0)));
      var barTd = el("td", "bar-col");
      var track = el("div", "st-inline-bar");
      var fill = el("div", "st-inline-bar-fill");
      fill.style.width = ((Number(r.total || 0) / maxTot) * 100).toFixed(1) + "%";
      track.appendChild(fill);
      barTd.appendChild(track);
      tr.appendChild(barTd);
      els.relTbody.appendChild(tr);
    });
  }

  function renderDashboard(data) {
    state.data = data;
    els.gate.hidden = true;
    els.loading.hidden = true;
    els.dashboard.hidden = false;
    els.demoBanner.hidden = !useDemoMode;

    if (!data) {
      els.updated.textContent = "Waiting for first sync";
      els.emptyCard.hidden = false;
      els.content.hidden = true;
      renderSources({});
      return;
    }

    els.emptyCard.hidden = true;
    els.content.hidden = false;
    els.updated.textContent = formatUpdated(data.updatedAt);

    renderSources(data.sources || {});
    renderLiveToday(state.liveToday);
    renderKpis(data);
    renderSplit(data);
    renderChart(data);
    renderPlatforms(data);
    renderCommunity(data);
    renderAudience(data);
    renderGsc(data);
    renderTraffic(data);
    renderReleases(data);

    var meta = data.meta || {};
    var kb = ((meta.docBytes || 0) / 1024).toFixed(1);
    clearNode(els.footprint);
    els.footprint.appendChild(el("span", "", "Storage footprint: " + kb + " KB / 1,024 KB doc limit · " + fmtInt(meta.historyDays || (data.history || []).length) + " history days"));
    els.footprint.appendChild(el("span", "", "Frugal mode: 2 Firestore reads · 0 cookies · 0 IP stored"));
  }

  async function loadDashboard() {
    els.gate.hidden = true;
    els.dashboard.hidden = true;
    els.loading.hidden = false;

    if (useDemoMode) {
      state.liveToday = { visits: 34, dl_total: 7, cc_FR: 12, ref_reddit: 11 };
      renderDashboard(buildDemoData());
      return;
    }

    try {
      var todayUtc = new Date().toISOString().slice(0, 10);
      var snaps = await Promise.all([
        fb.fsMod.getDoc(fb.fsMod.doc(fb.db, "adminStats", "dashboard")),
        fb.fsMod.getDoc(fb.fsMod.doc(fb.db, "siteDaily", todayUtc)).catch(function () { return null; })
      ]);
      state.liveToday = snaps[1] && snaps[1].exists() ? snaps[1].data() : null;
      renderDashboard(snaps[0].exists() ? snaps[0].data() : null);
    } catch (err) {
      var msg = err && err.code ? String(err.code) : "Could not load dashboard";
      showGate("forbidden", "Firestore error: " + msg);
    }
  }

  async function initFirebase() {
    var base = "https://www.gstatic.com/firebasejs/" + FIREBASE_VER + "/";
    var mods = await Promise.all([
      import(base + "firebase-app.js"),
      import(base + "firebase-auth.js"),
      import(base + "firebase-firestore.js")
    ]);
    var appMod = mods[0];
    var authMod = mods[1];
    var fsMod = mods[2];
    var app = appMod.initializeApp(cfg);
    var auth = authMod.getAuth(app);
    var db = fsMod.getFirestore(app);
    var provider = new authMod.GoogleAuthProvider();
    provider.setCustomParameters({ prompt: "select_account" });
    fb = { app: app, auth: auth, db: db, provider: provider, authMod: authMod, fsMod: fsMod };

    authMod.getRedirectResult(auth).catch(function () {});
    authMod.onAuthStateChanged(auth, function (user) {
      state.user = user || null;
      if (!user) {
        showGate("signin", "");
      } else if (!isAdmin(user.uid)) {
        showGate("forbidden", "");
      } else {
        loadDashboard();
      }
    });
  }

  async function handleSignIn() {
    if (!fb) return;
    els.gateErr.hidden = true;
    try {
      await fb.authMod.signInWithPopup(fb.auth, fb.provider);
    } catch (err) {
      if (err && err.code === "auth/popup-blocked") {
        await fb.authMod.signInWithRedirect(fb.auth, fb.provider);
        return;
      }
      els.gateErr.textContent = "Sign-in failed. Please try again.";
      els.gateErr.hidden = false;
    }
  }

  async function handleSignOut() {
    if (!fb) return;
    try {
      await fb.authMod.signOut(fb.auth);
    } catch (_) {}
  }

  function wireEvents() {
    els.signinBtn.addEventListener("click", handleSignIn);
    els.gateSignoutBtn.addEventListener("click", handleSignOut);
    els.signoutBtn.addEventListener("click", handleSignOut);
    els.refreshBtn.addEventListener("click", loadDashboard);

    els.metricBtns.forEach(function (btn) {
      btn.addEventListener("click", function () {
        if (btn.disabled) return;
        state.metric = btn.getAttribute("data-metric");
        if (state.data) renderChart(state.data);
      });
    });

    els.rangeBtns.forEach(function (btn) {
      btn.addEventListener("click", function () {
        state.range = btn.getAttribute("data-range");
        if (state.data) renderChart(state.data);
      });
    });
  }

  function boot() {
    wireEvents();
    if (useDemoMode) {
      renderDashboard(buildDemoData());
      return;
    }
    if (!isConfigured) {
      showGate("signin", "Firebase config is missing in /community/firebase-config.js.");
      return;
    }
    els.gate.hidden = true;
    els.loading.hidden = false;
    initFirebase().catch(function () {
      showGate("signin", "Could not initialize Firebase.");
    });
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", boot);
  } else {
    boot();
  }
})();
