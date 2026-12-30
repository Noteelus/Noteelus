/* Noteelus Dashboard — quiet editorial admin dashboard (3 Firestore reads, strict DOM rendering). */
(function () {
  var FIREBASE_VER = "11.6.1";
  var SVG_NS = "http://www.w3.org/2000/svg";
  var IGNORE_KEY = "noteelus_ignore_me_v1";

  function lsGet(k) {
    try { return window.localStorage.getItem(k); } catch (_) { return null; }
  }
  function lsSet(k, v) {
    try { window.localStorage.setItem(k, v); } catch (_) {}
  }

  var cfg = window.NOTEELUS_FIREBASE_CONFIG || {};
  var admins = Array.isArray(window.NOTEELUS_COMMUNITY_ADMINS) ? window.NOTEELUS_COMMUNITY_ADMINS : [];
  var isConfigured = Boolean(cfg.apiKey && cfg.projectId && cfg.appId);
  var isLocalHost = window.location.hostname === "localhost" || window.location.hostname === "127.0.0.1";
  var useDemoMode = new URLSearchParams(window.location.search).get("demo") === "1" && (isLocalHost || !isConfigured);

  var regionNames = null;
  try {
    if (typeof Intl !== "undefined" && Intl.DisplayNames) {
      regionNames = new Intl.DisplayNames(["en"], { type: "region" });
    }
  } catch (_) {}

  var state = {
    user: null,
    data: null,
    liveToday: null,
    liveCrashes: [],
    metric: "vis",
    range: "30",
    detailTab: "search",
    showAllReleases: false,
    platDenoised: true,
    relDenoised: true,
    crashFilter: "all"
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
    metaLine: document.getElementById("st-meta-line"),
    ignoreBtn: document.getElementById("st-ignore-btn"),
    exportJsonBtn: document.getElementById("st-export-json-btn"),
    refreshBtn: document.getElementById("st-refresh-btn"),
    signoutBtn: document.getElementById("st-signout-btn"),
    emptyCard: document.getElementById("st-empty-card"),
    content: document.getElementById("st-content"),
    figures: document.getElementById("st-figures"),
    metricBtns: Array.prototype.slice.call(document.querySelectorAll("#st-metric-tabs [data-metric]")),
    rangeBtns: Array.prototype.slice.call(document.querySelectorAll("#st-range-tabs [data-range]")),
    chartSummary: document.getElementById("st-chart-summary"),
    chartLegend: document.getElementById("st-chart-legend"),
    chartSvg: document.getElementById("st-chart-svg"),
    chartTip: document.getElementById("st-chart-tip"),
    chartEmpty: document.getElementById("st-chart-empty"),
    splitStrip: document.getElementById("st-split-strip"),
    platSub: document.getElementById("st-plat-sub"),
    platModeBtn: document.getElementById("st-plat-mode-btn"),
    platforms: document.getElementById("st-platforms"),
    detailBtns: Array.prototype.slice.call(document.querySelectorAll("#st-detail-tabs [data-detail]")),
    detailBody: document.getElementById("st-detail-body"),
    crashSub: document.getElementById("st-crash-sub"),
    crashExportBtn: document.getElementById("st-crash-export-btn"),
    crashClearAll: document.getElementById("st-crash-clear-all"),
    crashFilterBtns: Array.prototype.slice.call(document.querySelectorAll("#st-crash-filters [data-crash-filter]")),
    crashMeta: document.getElementById("st-crash-meta"),
    crashList: document.getElementById("st-crash-list"),
    relSub: document.getElementById("st-rel-sub"),
    relModeBtn: document.getElementById("st-rel-mode-btn"),
    relToggle: document.getElementById("st-rel-toggle"),
    relTbody: document.getElementById("st-releases-tbody"),
    foot: document.getElementById("st-foot")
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

  function downloadJson(filename, payload) {
    try {
      var json = JSON.stringify(payload, null, 2);
      var blob = new Blob([json], { type: "application/json;charset=utf-8" });
      var url = URL.createObjectURL(blob);
      var a = document.createElement("a");
      a.href = url;
      a.download = filename;
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      setTimeout(function () { URL.revokeObjectURL(url); }, 1000);
    } catch (_) {}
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
      return new Intl.NumberFormat("en-US").format(Math.round(n));
    } catch (_) {
      return String(Math.round(n));
    }
  }

  function fmtPct(v) {
    var n = Number(v);
    if (!isFinite(n)) return "—";
    return (n % 1 === 0 ? n.toFixed(0) : n.toFixed(1)) + "%";
  }

  function fmtPos(v) {
    var n = Number(v);
    if (!isFinite(n) || n <= 0) return "—";
    return n.toFixed(1);
  }

  function formatRelative(iso) {
    if (!iso) return "not synced";
    var d = new Date(iso);
    if (isNaN(d.getTime())) return String(iso);
    var mins = Math.round((Date.now() - d.getTime()) / 60000);
    if (mins < 2) return "just now";
    if (mins < 60) return mins + "m ago";
    if (mins < 1440) return Math.round(mins / 60) + "h ago";
    return Math.round(mins / 1440) + "d ago";
  }

  var REGION_FALLBACK = {
    EU: "Europe",
    AS: "Asia",
    AF: "Africa",
    ZZ: "Unknown",
    USA: "United States",
    FRA: "France",
    DEU: "Germany",
    GBR: "United Kingdom",
    CAN: "Canada",
    BRA: "Brazil",
    ESP: "Spain",
    ITA: "Italy",
    PRT: "Portugal",
    NLD: "Netherlands",
    BEL: "Belgium",
    CHE: "Switzerland",
    RUS: "Russia",
    TUR: "Türkiye",
    CHN: "China",
    JPN: "Japan",
    KOR: "South Korea",
    IND: "India",
    AUS: "Australia",
    MEX: "Mexico",
    POL: "Poland",
    SWE: "Sweden",
    NOR: "Norway",
    DNK: "Denmark",
    FIN: "Finland",
    UKR: "Ukraine",
    ARG: "Argentina",
    SGP: "Singapore",
    TWN: "Taiwan",
    HKG: "Hong Kong",
    IDN: "Indonesia",
    VNM: "Vietnam",
    THA: "Thailand"
  };

  function formatRegion(code) {
    var c = String(code || "").toUpperCase();
    if (REGION_FALLBACK[c]) return REGION_FALLBACK[c];
    if (regionNames && /^[A-Z]{2}$/.test(c)) {
      try {
        var name = regionNames.of(c);
        if (name) return name;
      } catch (_) {}
    }
    return c || "Unknown";
  }

  var LANDING_MAP = {
    home: "/",
    download: "/download/",
    guide: "/guide/",
    community: "/community/",
    release_notes: "/release-notes/",
    compare_obsidian: "/compare/obsidian-alternative/",
    compare_notion: "/compare/notion-alternative/",
    compare_vault: "/compare/password-protected-notes-app/",
    compare_travel: "/compare/offline-travel-planner-app/",
    compare_math: "/compare/math-charts-notes-app/",
    fr: "/fr/",
    other: "Other"
  };

  function formatLanding(key) {
    return LANDING_MAP[key] || key || "/";
  }

  var SOURCE_MAP = {
    direct: "Direct / none",
    google: "Google",
    bing: "Bing",
    duckduckgo: "DuckDuckGo",
    ecosia: "Ecosia",
    yandex: "Yandex",
    baidu: "Baidu",
    yahoo: "Yahoo",
    reddit: "Reddit",
    hackernews: "Hacker News",
    github: "GitHub",
    youtube: "YouTube",
    x: "X / Twitter",
    producthunt: "Product Hunt",
    alternativeto: "AlternativeTo",
    kofi: "Ko-fi",
    linkedin: "LinkedIn",
    bluesky: "Bluesky",
    mastodon: "Mastodon",
    lemmy: "Lemmy",
    facebook: "Facebook",
    instagram: "Instagram",
    discord: "Discord"
  };

  function formatSource(key) {
    return SOURCE_MAP[key] || key || "Other";
  }

  function showGate(mode, errMsg) {
    els.loading.hidden = true;
    els.dashboard.hidden = true;
    els.gate.hidden = false;
    els.gateErr.hidden = !errMsg;
    if (errMsg) els.gateErr.textContent = errMsg;
    if (mode === "forbidden") {
      els.gateTitle.textContent = "Access denied";
      els.gateDesc.textContent = "This account is not listed as an admin.";
      els.signinBtn.hidden = true;
      els.gateSignoutBtn.hidden = false;
    } else {
      els.gateTitle.textContent = "Dashboard";
      els.gateDesc.textContent = "Admin access only. Sign in with Google to continue.";
      els.signinBtn.hidden = false;
      els.gateSignoutBtn.hidden = true;
    }
  }

  function buildDemoData() {
    var history = [];
    var now = new Date();
    var cum = 620;
    var cumDelta = 0;
    for (var i = 29; i >= 0; i--) {
      var dt = new Date(now.getTime() - i * 86400000);
      var ds = dt.toISOString().slice(0, 10);
      var delta = i === 29 ? 0 : 4 + ((i * 7) % 13);
      var dDelta = i < 12 ? Math.max(0, Math.round(delta * 0.45)) : 0;
      cum += delta;
      cumDelta += dDelta;
      var visDay = 22 + ((i * 5) % 28);
      var extVDay = Math.round(visDay * 0.62);
      var sDlDay = Math.max(0, delta - (i % 4) - dDelta);
      var extDlDay = Math.round(sDlDay * 0.65);
      var estDelta = Math.max(0, Math.round(delta * 0.25));
      history.push({
        d: ds,
        dl: cum,
        dDl: delta,
        dlD: cumDelta,
        dDlD: dDelta,
        eDl: Math.round(cum * 0.22),
        dEDl: estDelta,
        gscC: 2 + (i % 5),
        gscI: 45 + ((i * 11) % 60),
        ghV: 18 + ((i * 9) % 32),
        vis: visDay,
        extV: extVDay,
        sDl: sDlDay,
        extDl: extDlDay,
        eng: Math.round(visDay * 0.45),
        retV: Math.round(visDay * 0.15),
        anyV: i % 3 === 0 ? 2 : 1,
        cr: i % 9 === 0 ? 2 : (i % 5 === 0 ? 1 : 0)
      });
    }
    var upd30Tot = Math.max(0, cum - 620 - 184);
    var delta30Tot = cumDelta;
    var fullUpd30Tot = Math.max(0, upd30Tot - delta30Tot);
    return {
      updatedAt: now.toISOString(),
      sources: {
        releases: { ok: true },
        repos: { ok: true },
        site: { ok: true },
        gsc: { ok: true },
        traffic: { ok: true },
        community: { ok: true },
        crashes: { ok: true }
      },
      downloads: {
        total: cum,
        fullTotal: cum - cumDelta,
        deltaTotal: cumDelta,
        estTotal: 210,
        estFullTotal: 158,
        estDeltaTotal: 52,
        botNoiseTotal: Math.max(0, cum - 210),
        linuxBotOffset: 2,
        estRecent7d: {
          total: 24,
          full: 14,
          delta: 10,
          raw: 162,
          noise: 138,
          releases: 8,
          platforms: { android: 9, windows: 4, macArm: 6, macIntel: 1, linux: 4, other: 0 },
          deltaPlatforms: { android: 4, windows: 1, macArm: 3, macIntel: 0, linux: 2 }
        },
        estRecent30d: {
          total: 92,
          full: 58,
          delta: 34,
          raw: 640,
          noise: 548,
          releases: 28,
          platforms: { android: 34, windows: 16, macArm: 22, macIntel: 6, linux: 14, other: 0 },
          deltaPlatforms: { android: 14, windows: 4, macArm: 10, macIntel: 2, linux: 4 }
        },
        estPlatforms: { android: 82, windows: 46, macArm: 52, macIntel: 16, linux: 14, other: 0 },
        estDeltaPlatforms: { android: 18, windows: 8, macArm: 16, macIntel: 4, linux: 6 },
        zsyncChecks: 19,
        releasesCount: 146,
        latestVersion: "v1.0.266",
        deltas: { d1: 9, d7: 64, d30: cum - 620, deltaD1: 4, deltaD7: 26, deltaD30: delta30Tot, estD7: 24, estD30: 92 },
        split: {
          new7d: 26,
          upd7d: 38,
          delta7d: 26,
          fullUpd7d: 12,
          new30d: 184,
          upd30d: upd30Tot,
          delta30d: delta30Tot,
          fullUpd30d: fullUpd30Tot
        },
        platforms: { android: 248, windows: 233, macArm: 205, macIntel: 157, linux: 2, other: 0 },
        deltaPlatforms: { android: 14, windows: 18, macArm: 16, macIntel: 6, linux: 2 },
        recentReleases: [
          { tag: "v1.0.266", date: "2026-12-21", total: 24, d: 15, est: 5, estD: 3, bf: 19, p: { a: 5, w: 7, ms: 6, mi: 4, l: 2 }, dp: { a: 3, w: 5, ms: 4, mi: 2, l: 1 }, ep: { a: 2, w: 1, ms: 1, mi: 0, l: 1 }, edp: { a: 1, w: 1, ms: 0, mi: 0, l: 1 } },
          { tag: "v1.0.262", date: "2026-12-21", total: 35, d: 18, est: 8, estD: 4, bf: 27, p: { a: 5, w: 15, ms: 9, mi: 4, l: 2 }, dp: { a: 2, w: 8, ms: 5, mi: 2, l: 1 }, ep: { a: 2, w: 2, ms: 2, mi: 1, l: 1 }, edp: { a: 1, w: 1, ms: 1, mi: 0, l: 1 } },
          { tag: "v1.0.250", date: "2026-12-18", total: 17, d: 0, est: 4, estD: 0, bf: 13, p: { a: 5, w: 7, ms: 3, mi: 2, l: 0 }, dp: { a: 0, w: 0, ms: 0, mi: 0, l: 0 }, ep: { a: 2, w: 1, ms: 1, mi: 0, l: 0 }, edp: { a: 0, w: 0, ms: 0, mi: 0, l: 0 } },
          { tag: "v1.0.249", date: "2026-12-18", total: 4, d: 0, est: 0, estD: 0, bf: 4, p: { a: 1, w: 1, ms: 1, mi: 1, l: 0 }, dp: { a: 0, w: 0, ms: 0, mi: 0, l: 0 }, ep: { a: 0, w: 0, ms: 0, mi: 0, l: 0 }, edp: { a: 0, w: 0, ms: 0, mi: 0, l: 0 } },
          { tag: "v1.0.248", date: "2026-12-18", total: 6, d: 0, est: 1, estD: 0, bf: 5, p: { a: 3, w: 1, ms: 1, mi: 1, l: 0 }, dp: { a: 0, w: 0, ms: 0, mi: 0, l: 0 }, ep: { a: 1, w: 0, ms: 0, mi: 0, l: 0 }, edp: { a: 0, w: 0, ms: 0, mi: 0, l: 0 } }
        ]
      },
      history: history,
      site: {
        days30: { visits: 960, dlClicks: 184, convPct: 19.2, extVisits: 620, extDlClicks: 118, nonFrVisits: 650, nonFrDlClicks: 120, engaged: 430, engagedExt: 290, engPct: 44.8, returning: 125, anywhereVisits: 18, anywhereReturn: 6 },
        days7: { visits: 240, dlClicks: 42, convPct: 17.5, extVisits: 155, extDlClicks: 28, nonFrVisits: 162, nonFrDlClicks: 29, engaged: 110, engagedExt: 75, engPct: 45.8, returning: 32, anywhereVisits: 5, anywhereReturn: 2 },
        today: { visits: 34, dlClicks: 7, extVisits: 21, extDlClicks: 4, nonFrVisits: 22, nonFrDlClicks: 5, engaged: 15, engagedExt: 10, engPct: 44.1, returning: 4, anywhereVisits: 1, anywhereReturn: 0 },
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
          { lang: "en", v: 410 }, { lang: "fr", v: 295 }, { lang: "es", v: 94 }, { lang: "pt", v: 68 }
        ],
        byOs: [
          { os: "mac", v: 360 }, { os: "win", v: 290 }, { os: "android", v: 210 }, { os: "linux", v: 60 }
        ],
        outbound30d: { kofi: 11, support: 6, github: 48, rss: 4 }
      },
      gsc: {
        endDate: history[history.length - 3].d,
        days28: { clicks: 112, impressions: 1940, ctr: 5.8, position: 14.2 },
        topQueries: [
          { q: "noteelus", c: 42, i: 118, ctr: 35.6, p: 1.2 },
          { q: "offline notes app mac windows", c: 19, i: 410, ctr: 4.6, p: 9.8 },
          { q: "free offline travel map notes", c: 11, i: 260, ctr: 4.2, p: 11.4 }
        ],
        topPages: [
          { url: "/", c: 58, i: 940, ctr: 6.2, p: 11.1 },
          { url: "/download/", c: 27, i: 310, ctr: 8.7, p: 7.4 },
          { url: "/compare/obsidian-alternative/", c: 14, i: 390, ctr: 3.6, p: 16.5 }
        ],
        topCountries: [
          { code: "FRA", c: 38, i: 520 },
          { code: "USA", c: 29, i: 610 },
          { code: "DEU", c: 11, i: 180 }
        ],
        devices: [
          { dev: "desktop", c: 76, i: 1220 },
          { dev: "mobile", c: 34, i: 680 }
        ]
      },
      github: {
        totalStars: 3,
        totalForks: 1,
        traffic14d: {
          views14d: 95,
          uniques14d: 54,
          clones14d: 12,
          referrers: [
            { r: "noteelus.github.io", v: 7, u: 4 },
            { r: "github.com", v: 6, u: 5 },
            { r: "Google", v: 1, u: 1 }
          ],
          paths: [
            { path: "/Noteelus/noteelus.github.io", v: 41, u: 25 },
            { path: "/Noteelus/noteelus.github.io/releases", v: 36, u: 22 }
          ]
        }
      },
      community: {
        threads: 3,
        replies: 3,
        votes: 4,
        uniqueAuthors: 2,
        byCategory: { question: 1, idea: 1, bug: 1 },
        byStatus: { open: 1, answered: 1, planned: 0, done: 1, closed: 0 }
      },
      issues: {
        open: 0,
        closed: 5,
        total: 5,
        crashes: 4,
        comments: 5,
        prsOpen: 0,
        prsClosed: 0,
        recent: [
          { repo: "site", num: 5, state: "closed", title: "Release Linux version", comments: 1, date: "2026-12-18", url: "https://github.com/Noteelus/noteelus.github.io/issues/5", crash: false },
          { repo: "site", num: 4, state: "closed", title: "Crash (1.0.247): IllegalArgumentException", comments: 1, date: "2026-12-18", url: "https://github.com/Noteelus/noteelus.github.io/issues/4", crash: true },
          { repo: "site", num: 3, state: "closed", title: "Crash (1.0.247): IllegalArgumentException", comments: 1, date: "2026-12-18", url: "https://github.com/Noteelus/noteelus.github.io/issues/3", crash: true }
        ]
      },
      crashes: {
        total30d: 7,
        total7d: 6,
        today: 2,
        fatal30d: 4,
        nonFatal30d: 3,
        fatalToday: 1,
        nonFatalToday: 1,
        uniqueGroups30d: 4,
        byPlatform: { macos: 3, android: 1, windows: 3 },
        byVersion: [{ v: "1.0.266", c: 6 }, { v: "1.0.262", c: 1 }],
        groups: [
          {
            fp: "9a7b3c1d2e4f5061",
            ex: "java.lang.IllegalStateException",
            kind: "fatal",
            count: 3,
            firstSeen: new Date(now.getTime() - 2 * 86400000).toISOString(),
            lastSeen: new Date(now.getTime() - 1800000).toISOString(),
            versions: ["1.0.266", "1.0.262"],
            platforms: ["macos", "windows"],
            sampleSystem: "Mac OS X 15.2 (aarch64), Java 21.0.5 · METAL",
            sampleTrace: "java.lang.IllegalStateException\n\tat com.melanoxy.noteelus.ui.Editor.save(Editor.kt:142)\n\tat com.melanoxy.noteelus.AppKt.App(App.kt:212)"
          },
          {
            fp: "33445566778899aa",
            ex: "NonFatal.ui.edt_freeze",
            kind: "nonfatal",
            count: 2,
            firstSeen: new Date(now.getTime() - 86400000).toISOString(),
            lastSeen: new Date(now.getTime() - 900000).toISOString(),
            versions: ["1.0.266"],
            platforms: ["windows"],
            sampleSystem: "Windows 11 (amd64), Java 21 · DIRECT3D",
            sampleTrace: "NonFatal.ui.edt_freeze\n\tat com.melanoxy.noteelus.feature.editor.EditorScreen.render(EditorScreen.kt:42)"
          },
          {
            fp: "5566778899aabbcc",
            ex: "NonFatal.graphics.skiko_software_fallback",
            kind: "nonfatal",
            count: 1,
            firstSeen: new Date(now.getTime() - 3 * 86400000).toISOString(),
            lastSeen: new Date(now.getTime() - 3 * 86400000).toISOString(),
            versions: ["1.0.266"],
            platforms: ["windows"],
            sampleSystem: "Windows 11 (amd64), Java 21 · SOFTWARE_FAST",
            sampleTrace: "NonFatal.graphics.skiko_software_fallback\n\tat DesktopGraphicsConfig.publishWindowRenderer(api=SOFTWARE_FAST,configured=auto)"
          },
          {
            fp: "1122aabb3344ccdd",
            ex: "java.io.IOException",
            kind: "fatal",
            count: 1,
            firstSeen: new Date(now.getTime() - 6 * 86400000).toISOString(),
            lastSeen: new Date(now.getTime() - 6 * 86400000).toISOString(),
            versions: ["1.0.266"],
            platforms: ["android"],
            sampleSystem: "Android 16 (API 36)",
            sampleTrace: "java.io.IOException\n\tat com.melanoxy.noteelus.data.drive.DriveClient.upload(DriveClient.kt:88)"
          }
        ],
        prunedDocs: 0
      },
      seo: {
        health: {
          pages: 146,
          sitemapUrls: 146,
          orphanCount: 0,
          brokenLinkCount: 0,
          missingMetaCount: 0,
          dupTitleCount: 0,
          longTitles: 12,
          hasLlms: true,
          hasFeed: true,
          hasIndexNow: true,
          hasRobots: true
        },
        sitemaps: [{ path: "/sitemap.xml", submitted: 146, indexed: 112, warnings: 0, errors: 0, lastDownloaded: "2026-12-19" }],
        opportunities: {
          striking: [
            { q: "offline notes app mac windows", c: 19, i: 410, ctr: 4.6, p: 9.8 },
            { q: "free offline travel map notes", c: 11, i: 260, ctr: 4.2, p: 11.4 }
          ],
          lowCtr: [
            { q: "obsidian alternative offline", c: 9, i: 380, ctr: 2.4, p: 18.2 }
          ]
        }
      }
    };
  }

  function makeFigure(label, value, subNode) {
    var col = el("div", "st-fig");
    col.appendChild(el("div", "st-fig-lbl", label));
    col.appendChild(el("div", "st-fig-val", value));
    col.appendChild(subNode);
    return col;
  }

  function renderFigures(data) {
    clearNode(els.figures);
    var dl = data.downloads || {};
    var site = data.site || {};
    var s30 = site.days30 || { visits: 0, dlClicks: 0, convPct: 0 };
    var live = state.liveToday;

    // 1. External visits (30d)
    var visTot = Number(s30.visits || 0) || Number((live && live.visits) || 0);
    var extVis = s30.extVisits !== undefined
      ? Number(s30.extVisits || 0)
      : (site.byReferrer || []).reduce(function (acc, r) { return r.ref === "direct" ? acc : acc + Number(r.v || 0); }, 0);
    var visSub = el("div", "st-fig-sub");
    var visParts = [];
    if (visTot > 0) visParts.push(fmtInt(visTot) + " total");
    if (Number(s30.engaged || 0) > 0) {
      visParts.push(fmtInt(s30.engaged) + " engaged" + (visTot > 0 ? " (" + fmtPct((Number(s30.engaged) / visTot) * 100) + ")" : ""));
    }
    if (Number(s30.returning || 0) > 0) visParts.push(fmtInt(s30.returning) + " returning");
    if (Number(s30.nonFrVisits || 0) > 0) visParts.push(fmtInt(s30.nonFrVisits) + " non-FR");
    if (Number(s30.anywhereVisits || 0) > 0) visParts.push(fmtInt(s30.anywhereVisits) + " Anywhere");
    visSub.textContent = visParts.length ? visParts.join(" · ") : "Awaiting visits (referrals/search)";
    var extFig = makeFigure("External visits (30d)", visTot > 0 ? fmtInt(extVis) : "—", visSub);
    extFig.title = "Non-direct visits (search engines, Reddit, HN, GitHub, etc.). Self-excluded devices never ping.";
    els.figures.appendChild(extFig);

    // 2. Site downloads (30d)
    var dlTot = Number(s30.dlClicks || 0) || Number((live && live.dl_total) || 0);
    var extDl = s30.extDlClicks !== undefined
      ? Number(s30.extDlClicks || 0)
      : (site.byReferrer || []).reduce(function (acc, r) { return r.ref === "direct" ? acc : acc + Number(r.dl || 0); }, 0);
    var conv = visTot > 0 ? (dlTot / visTot) * 100 : 0;
    var dlSiteSub = el("div", "st-fig-sub");
    if (visTot > 0 || dlTot > 0) {
      var dlParts = [fmtInt(extDl) + " external", fmtPct(conv) + " conv"];
      if (Number(s30.nonFrDlClicks || 0) > 0) dlParts.push(fmtInt(s30.nonFrDlClicks) + " non-FR");
      dlSiteSub.textContent = dlParts.join(" · ");
    } else {
      dlSiteSub.textContent = "Clicks on /download/ & CTAs";
    }
    var dlSiteFig = makeFigure("Site downloads (30d)", dlTot > 0 ? fmtInt(dlTot) : "—", dlSiteSub);
    dlSiteFig.title = "Installer download button clicks on noteelus.github.io (deduplicated once per platform per UTC day).";
    els.figures.appendChild(dlSiteFig);

    // 3. Est. real GH downloads (7d, bot-floor subtracted)
    var est7 = dl.estRecent7d;
    var est30 = dl.estRecent30d;
    var ghVal = est7 ? Number(est7.total || 0) : (dl.estTotal !== undefined ? Number(dl.estTotal || 0) : Number(dl.total || 0));
    var ghLabel = est7 ? "Est. real GH (7d)" : (dl.estTotal !== undefined ? "Est. real GH (all)" : "Downloads & updates");
    var ghSub = el("div", "st-fig-sub");
    if (est7) {
      var est7Linux = Number((est7.platforms && est7.platforms.linux) || 0);
      ghSub.appendChild(document.createTextNode(fmtInt(est7.full || 0) + " full · "));
      ghSub.appendChild(el("span", "st-delta-num", fmtInt(est7.delta || 0) + " delta"));
      ghSub.appendChild(document.createTextNode(" · " + fmtInt(est7Linux) + " Linux (other OS)"));
      if (Number(est7.betaTotal || 0) > 0) {
        ghSub.appendChild(document.createTextNode(" · " + fmtInt(est7.stableTotal || 0) + " stable / " + fmtInt(est7.betaTotal || 0) + " beta"));
      }
      if (Number(est7.noise || 0) > 0) {
        ghSub.appendChild(document.createTextNode(" · ~" + fmtInt(est7.noise) + " bots filtered"));
      }
    } else if (dl.estTotal !== undefined) {
      ghSub.textContent = fmtInt(dl.estFullTotal || 0) + " full · " + fmtInt(dl.estDeltaTotal || 0) + " delta · ~" + fmtInt(dl.botNoiseTotal || 0) + " bots filtered";
    } else {
      ghSub.textContent = fmtInt(dl.releasesCount || 0) + " releases (raw " + fmtInt(dl.total || 0) + ")";
    }
    var ghFig = makeFigure(ghLabel, fmtInt(ghVal), ghSub);
    var tipBits = ["Raw all-time GitHub: " + fmtInt(dl.total || 0)];
    if (dl.estTotal !== undefined) tipBits.push("Est. real all-time: " + fmtInt(dl.estTotal || 0));
    if (est30) tipBits.push("Est. real 30d: " + fmtInt(est30.total || 0) + " (raw " + fmtInt(est30.raw || 0) + ")");
    if (dl.linuxBotOffset) tipBits.push("Linux bot offset: +" + dl.linuxBotOffset + "/release");
    ghFig.title = tipBits.join(" · ");
    els.figures.appendChild(ghFig);

    // 4. Search & community
    var g = data.gsc && data.gsc.days28;
    var com = data.community || {};
    var gh = data.github || {};
    var iss = data.issues || {};
    var cSub = el("div", "st-fig-sub");
    if (g) {
      cSub.appendChild(document.createTextNode(fmtInt(g.impressions || 0) + " impr · " + fmtPct(g.ctr || 0) + " CTR · "));
    }
    if ((iss.open || 0) > 0) {
      cSub.appendChild(el("span", "st-accent-num", fmtInt(iss.open) + " open"));
      cSub.appendChild(document.createTextNode(" · "));
    }
    cSub.appendChild(document.createTextNode(fmtInt(gh.totalStars || 0) + " stars · " + fmtInt(com.threads || 0) + " threads"));
    els.figures.appendChild(makeFigure("Search clicks (28d)", g ? fmtInt(g.clicks || 0) : "—", cSub));
  }

  function rowBreakdown(r) {
    var total = Math.max(0, Number(r.dDl || 0));
    var delta = Math.min(total, Math.max(0, Number(r.dDlD || 0)));
    var fullAssets = Math.max(0, total - delta);
    var siteClicks = Math.max(0, Number(r.sDl || 0));
    var newSite = Math.min(fullAssets, siteClicks);
    var fullUpd = Math.max(0, fullAssets - newSite);
    return { total: total, newSite: newSite, delta: delta, fullUpd: fullUpd, fullAssets: fullAssets, siteClicks: siteClicks };
  }

  function extDirectBreakdown(r, totalKey, extKey) {
    var total = Math.max(0, Number(r[totalKey] || 0));
    var ext = Math.min(total, Math.max(0, Number(r[extKey] || 0)));
    var direct = Math.max(0, total - ext);
    return { total: total, ext: ext, direct: direct };
  }

  function metricValue(r, metric) {
    if (metric === "dDlFullUpd") return rowBreakdown(r).fullUpd;
    return Number(r[metric] || 0);
  }

  function buildLegendRow(className, items) {
    var row = el("div", className);
    (items || [
      ["is-new", "New installs (site clicks)"],
      ["is-delta", "Delta updates (.ndelta)"],
      ["is-full-upd", "Full updates / direct GitHub"]
    ]).forEach(function (pair) {
      var item = el("span", "st-legend-item");
      item.appendChild(el("span", "st-legend-dot " + pair[0]));
      item.appendChild(document.createTextNode(pair[1]));
      row.appendChild(item);
    });
    return row;
  }

  function hasMetricData(history, metric) {
    if (!Array.isArray(history) || !history.length) return false;
    if (metric === "vis" || metric === "dl" || metric === "dDl") return true;
    return history.some(function (row) { return metricValue(row, metric) > 0; });
  }

  function renderChart(data) {
    var allRows = Array.isArray(data.history) ? data.history.slice() : [];
    els.metricBtns.forEach(function (btn) {
      var m = btn.getAttribute("data-metric");
      var avail = hasMetricData(allRows, m);
      btn.disabled = !avail;
      btn.setAttribute("aria-selected", m === state.metric ? "true" : "false");
    });
    if (!hasMetricData(allRows, state.metric)) {
      state.metric = hasMetricData(allRows, "vis") ? "vis" : "dDl";
      els.metricBtns.forEach(function (btn) {
        btn.setAttribute("aria-selected", btn.getAttribute("data-metric") === state.metric ? "true" : "false");
      });
    }
    els.rangeBtns.forEach(function (btn) {
      btn.setAttribute("aria-pressed", btn.getAttribute("data-range") === state.range ? "true" : "false");
    });

    clearNode(els.chartSvg);
    if (els.chartLegend) clearNode(els.chartLegend);
    els.chartTip.hidden = true;

    var kinds = {
      vis: "stacked-ext",
      sDl: "stacked-ext",
      eng: "bar",
      dEDl: "bar",
      dDl: "stacked",
      dDlD: "bar",
      dDlFullUpd: "bar",
      dl: "line",
      gscC: "bar",
      gscI: "line",
      ghV: "bar",
      cr: "bar"
    };
    var kind = kinds[state.metric] || "bar";
    var rows = allRows;
    if (state.range !== "all") {
      var lim = parseInt(state.range, 10) || 30;
      if (rows.length > lim) rows = rows.slice(rows.length - lim);
    }

    if (!rows.length) {
      els.chartSummary.textContent = "";
      if (els.chartLegend) els.chartLegend.hidden = true;
      els.chartSvg.style.display = "none";
      els.chartEmpty.textContent = "History builds daily after the first sync.";
      els.chartEmpty.hidden = false;
      return;
    }

    els.chartSvg.style.display = "block";
    els.chartEmpty.hidden = true;

    var vals = rows.map(function (r) { return metricValue(r, state.metric); });
    var sum = vals.reduce(function (a, b) { return a + b; }, 0);
    var maxV = Math.max.apply(null, vals.concat([1]));
    var minV = kind === "line" ? Math.min.apply(null, vals) : 0;
    if (kind === "line" && maxV === minV) {
      minV = Math.max(0, minV - 1);
      maxV = maxV + 1;
    }

    if (kind === "stacked-ext") {
      var extKey = state.metric === "vis" ? "extV" : "extDl";
      var totExt = 0;
      var totDir = 0;
      rows.forEach(function (r) {
        var b = extDirectBreakdown(r, state.metric, extKey);
        totExt += b.ext;
        totDir += b.direct;
      });
      els.chartSummary.textContent = "";
      els.chartSummary.appendChild(document.createTextNode(fmtInt(sum) + " total · "));
      els.chartSummary.appendChild(el("span", "st-new-num", fmtInt(totExt) + " external"));
      els.chartSummary.appendChild(document.createTextNode(" · " + fmtInt(totDir) + " direct · " + rows.length + "d"));
      if (els.chartLegend) {
        els.chartLegend.appendChild(buildLegendRow("st-chart-legend-inner", [
          ["is-new", state.metric === "vis" ? "External (referrals / search)" : "External click"],
          ["is-full-upd", "Direct"]
        ]));
        els.chartLegend.hidden = false;
      }
    } else if (state.metric === "dDl") {
      var totNew = 0;
      var totDelta = 0;
      var totFullUpd = 0;
      rows.forEach(function (r) {
        var b = rowBreakdown(r);
        totNew += b.newSite;
        totDelta += b.delta;
        totFullUpd += b.fullUpd;
      });
      els.chartSummary.textContent = "";
      els.chartSummary.appendChild(document.createTextNode(fmtInt(sum) + " raw total · "));
      els.chartSummary.appendChild(el("span", "st-new-num", fmtInt(totNew) + " new (site)"));
      els.chartSummary.appendChild(document.createTextNode(" · "));
      els.chartSummary.appendChild(el("span", "st-delta-num", fmtInt(totDelta) + " delta"));
      els.chartSummary.appendChild(document.createTextNode(" · " + fmtInt(totFullUpd) + " full upd/GH · " + rows.length + "d"));
      if (els.chartLegend) {
        els.chartLegend.appendChild(buildLegendRow("st-chart-legend-inner"));
        els.chartLegend.hidden = false;
      }
    } else {
      if (els.chartLegend) els.chartLegend.hidden = true;
      if (state.metric === "dl") {
        var gain = vals.length >= 2 ? vals[vals.length - 1] - vals[0] : 0;
        els.chartSummary.textContent = fmtInt(vals[vals.length - 1]) + " total · +" + fmtInt(gain) + " over " + rows.length + "d";
      } else {
        els.chartSummary.textContent = fmtInt(sum) + " total · peak " + fmtInt(Math.max.apply(null, vals)) + "/day · " + rows.length + "d";
      }
    }

    var W = 880;
    var H = 220;
    var padL = 38;
    var padR = 12;
    var padT = 14;
    var padB = 26;
    var plotW = W - padL - padR;
    var plotH = H - padT - padB;

    function xFor(idx) {
      if (rows.length === 1) return padL + plotW / 2;
      return padL + (idx / (rows.length - 1)) * plotW;
    }

    function yFor(v) {
      return padT + plotH - ((v - minV) / (maxV - minV || 1)) * plotH;
    }

    [0, 0.5, 1].forEach(function (frac) {
      var gv = minV + (maxV - minV) * frac;
      var gy = yFor(gv);
      els.chartSvg.appendChild(svgEl("line", { x1: padL, y1: gy, x2: W - padR, y2: gy, class: "st-grid-line" }));
      var lbl = svgEl("text", { x: padL - 8, y: gy + 4, "text-anchor": "end", class: "st-axis-lbl" });
      lbl.textContent = fmtInt(gv);
      els.chartSvg.appendChild(lbl);
    });

    var xIndices = rows.length === 1 ? [0] : rows.length <= 2 ? [0, rows.length - 1] : [0, Math.floor((rows.length - 1) / 2), rows.length - 1];
    xIndices.forEach(function (idx, pos) {
      var tx = rows.length === 1 ? padL + plotW / 2 : xFor(idx);
      var anchor = pos === 0 && rows.length > 1 ? "start" : pos === xIndices.length - 1 && rows.length > 1 ? "end" : "middle";
      var t = svgEl("text", { x: tx, y: H - 6, "text-anchor": anchor, class: "st-axis-lbl" });
      t.textContent = String(rows[idx].d).slice(5);
      els.chartSvg.appendChild(t);
    });

    var barNodes = [];
    if (kind === "stacked-ext") {
      var extK = state.metric === "vis" ? "extV" : "extDl";
      var slotWE = plotW / Math.max(rows.length, 1);
      var barWE = Math.max(3, Math.min(24, slotWE * 0.62));
      rows.forEach(function (r, idx) {
        var bx = padL + idx * slotWE + (slotWE - barWE) / 2;
        var b = extDirectBreakdown(r, state.metric, extK);
        var g = svgEl("g", { class: "st-bar-group" });
        var curY = padT + plotH;
        [
          [b.ext, "st-series-bar st-bar-new"],
          [b.direct, "st-series-bar st-bar-full-upd"]
        ].forEach(function (seg) {
          var v = seg[0];
          if (v <= 0) return;
          var h = Math.max(2, (v / maxV) * plotH);
          var sy = Math.max(padT, curY - h);
          var actualH = Math.max(0, curY - sy);
          g.appendChild(svgEl("rect", {
            x: bx.toFixed(1),
            y: sy.toFixed(1),
            width: barWE.toFixed(1),
            height: actualH.toFixed(1),
            class: seg[1]
          }));
          curY = sy;
        });
        barNodes.push(g);
        els.chartSvg.appendChild(g);
      });
    } else if (kind === "stacked") {
      var slotW = plotW / Math.max(rows.length, 1);
      var barW = Math.max(3, Math.min(24, slotW * 0.62));
      rows.forEach(function (r, idx) {
        var bx = padL + idx * slotW + (slotW - barW) / 2;
        var b = rowBreakdown(r);
        var g = svgEl("g", { class: "st-bar-group" });
        var curY = padT + plotH;
        [
          [b.newSite, "st-series-bar st-bar-new"],
          [b.delta, "st-series-bar st-bar-delta"],
          [b.fullUpd, "st-series-bar st-bar-full-upd"]
        ].forEach(function (seg) {
          var v = seg[0];
          if (v <= 0) return;
          var h = Math.max(2, (v / maxV) * plotH);
          var sy = Math.max(padT, curY - h);
          var actualH = Math.max(0, curY - sy);
          g.appendChild(svgEl("rect", {
            x: bx.toFixed(1),
            y: sy.toFixed(1),
            width: barW.toFixed(1),
            height: actualH.toFixed(1),
            class: seg[1]
          }));
          curY = sy;
        });
        barNodes.push(g);
        els.chartSvg.appendChild(g);
      });
    } else if (kind === "bar") {
      var singleClass = (state.metric === "dDlD" || state.metric === "dEDl" || state.metric === "eng")
        ? "st-series-bar st-bar-delta"
        : state.metric === "sDl"
          ? "st-series-bar st-bar-new"
          : state.metric === "dDlFullUpd"
            ? "st-series-bar st-bar-full-upd"
            : "st-series-bar";
      var slotW2 = plotW / Math.max(rows.length, 1);
      var barW2 = Math.max(3, Math.min(24, slotW2 * 0.62));
      rows.forEach(function (r, idx) {
        var bx = padL + idx * slotW2 + (slotW2 - barW2) / 2;
        var by = yFor(vals[idx]);
        var bh = Math.max(vals[idx] > 0 ? 2 : 0, padT + plotH - by);
        var rect = svgEl("rect", {
          x: bx.toFixed(1),
          y: by.toFixed(1),
          width: barW2.toFixed(1),
          height: bh.toFixed(1),
          rx: 1.5,
          class: singleClass
        });
        barNodes.push(rect);
        els.chartSvg.appendChild(rect);
      });
    } else {
      var pts = rows.map(function (r, idx) { return xFor(idx).toFixed(1) + "," + yFor(vals[idx]).toFixed(1); });
      var lineD = "M" + pts.join(" L");
      var areaD = lineD + " L" + xFor(rows.length - 1).toFixed(1) + "," + (padT + plotH) + " L" + xFor(0).toFixed(1) + "," + (padT + plotH) + " Z";
      els.chartSvg.appendChild(svgEl("path", { d: areaD, class: "st-series-area" }));
      els.chartSvg.appendChild(svgEl("path", { d: lineD, class: "st-series-line" }));
      if (rows.length <= 35) {
        rows.forEach(function (r, idx) {
          els.chartSvg.appendChild(svgEl("circle", { cx: xFor(idx).toFixed(1), cy: yFor(vals[idx]).toFixed(1), r: 2.2, class: "st-series-dot" }));
        });
      }
    }

    var crosshair = svgEl("line", { x1: 0, y1: padT, x2: 0, y2: padT + plotH, class: "st-crosshair", visibility: "hidden" });
    var hoverDot = svgEl("circle", { cx: 0, cy: 0, r: 4, class: "st-hover-dot", visibility: "hidden" });
    els.chartSvg.appendChild(crosshair);
    els.chartSvg.appendChild(hoverDot);

    var hitRect = svgEl("rect", { x: padL, y: padT, width: plotW, height: plotH, fill: "transparent" });
    var activeBar = -1;
    var isBarLike = kind === "bar" || kind === "stacked" || kind === "stacked-ext";
    function onPointer(ev) {
      var rect = els.chartSvg.getBoundingClientRect();
      if (!rect.width) return;
      var svgX = ((ev.clientX - rect.left) / rect.width) * W;
      var rel = Math.max(0, Math.min(1, (svgX - padL) / plotW));
      var idx = rows.length === 1 ? 0 : Math.round(rel * (rows.length - 1));
      if (activeBar !== idx && barNodes[activeBar]) barNodes[activeBar].classList.remove("is-active");
      if (barNodes[idx]) {
        barNodes[idx].classList.add("is-active");
        activeBar = idx;
      }
      var cx = isBarLike ? padL + idx * (plotW / rows.length) + (plotW / rows.length) / 2 : xFor(idx);
      var cy = yFor(vals[idx]);
      crosshair.setAttribute("x1", cx.toFixed(1));
      crosshair.setAttribute("x2", cx.toFixed(1));
      crosshair.setAttribute("visibility", "visible");
      if (kind === "line") {
        hoverDot.setAttribute("cx", cx.toFixed(1));
        hoverDot.setAttribute("cy", cy.toFixed(1));
        hoverDot.setAttribute("visibility", "visible");
      }
      var tipText;
      if (kind === "stacked-ext") {
        var ek = state.metric === "vis" ? "extV" : "extDl";
        var eb = extDirectBreakdown(rows[idx], state.metric, ek);
        tipText = rows[idx].d + " · " + fmtInt(eb.total) + " total — " +
          fmtInt(eb.ext) + " external · " + fmtInt(eb.direct) + " direct";
        if (state.metric === "vis" && Number(rows[idx].eng || 0) > 0) {
          tipText += " · " + fmtInt(rows[idx].eng) + " engaged";
        }
      } else if (state.metric === "dDl") {
        var br = rowBreakdown(rows[idx]);
        tipText = rows[idx].d + " · " + fmtInt(br.total) + " raw — " +
          fmtInt(br.newSite) + " new · " +
          fmtInt(br.delta) + " delta · " +
          fmtInt(br.fullUpd) + " full upd/GH";
      } else {
        tipText = rows[idx].d + "  ·  " + fmtInt(vals[idx]);
      }
      els.chartTip.textContent = tipText;
      els.chartTip.hidden = false;
      var pctLeft = (cx / W) * 100;
      els.chartTip.style.left = pctLeft > 62 ? "auto" : Math.max(4, pctLeft) + "%";
      els.chartTip.style.right = pctLeft > 62 ? (100 - pctLeft) + "%" : "auto";
    }
    hitRect.addEventListener("pointermove", onPointer);
    hitRect.addEventListener("pointerdown", onPointer);
    hitRect.addEventListener("pointerleave", function () {
      if (barNodes[activeBar]) barNodes[activeBar].classList.remove("is-active");
      activeBar = -1;
      crosshair.setAttribute("visibility", "hidden");
      hoverDot.setAttribute("visibility", "hidden");
      els.chartTip.hidden = true;
    });
    els.chartSvg.appendChild(hitRect);
  }

  function renderSplitStrip(data) {
    clearNode(els.splitStrip);
    var dl = data.downloads || {};
    var split = dl.split;
    if (!split) {
      els.splitStrip.hidden = true;
      return;
    }
    var n7 = Number(split.new7d || 0);
    var u7 = Number(split.upd7d || 0);
    var d7 = Number(split.delta7d || 0);
    var fu7 = split.fullUpd7d !== undefined ? Number(split.fullUpd7d || 0) : Math.max(0, u7 - d7);
    var n30 = Number(split.new30d || 0);
    var u30 = Number(split.upd30d || 0);
    var d30 = Number(split.delta30d || 0);
    var fu30 = split.fullUpd30d !== undefined ? Number(split.fullUpd30d || 0) : Math.max(0, u30 - d30);
    if (n7 + u7 + n30 + u30 === 0 && Number(dl.deltaTotal || 0) === 0) {
      els.splitStrip.hidden = true;
      return;
    }

    function pair(lbl, newC, deltaC, fullUpdC) {
      var tot = newC + deltaC + fullUpdC;
      var wrap = el("div", "st-split-pair");
      wrap.appendChild(el("strong", "", lbl));
      var bar = el("div", "st-split-bar");
      if (tot > 0) {
        var bn = el("div", "st-split-new");
        bn.style.width = ((newC / tot) * 100).toFixed(1) + "%";
        bar.appendChild(bn);
        if (deltaC > 0) {
          var bd = el("div", "st-split-delta");
          bd.style.width = ((deltaC / tot) * 100).toFixed(1) + "%";
          bar.appendChild(bd);
        }
        var bu = el("div", "st-split-upd");
        bu.style.width = ((fullUpdC / tot) * 100).toFixed(1) + "%";
        bar.appendChild(bu);
      }
      wrap.appendChild(bar);
      var txt = el("span");
      txt.appendChild(el("span", "st-new-num", fmtInt(newC) + " new"));
      txt.appendChild(document.createTextNode(" · "));
      if (deltaC > 0) {
        var updSum = deltaC + fullUpdC;
        var share = updSum > 0 ? " · " + fmtPct((deltaC / updSum) * 100) + " updates via delta" : "";
        txt.appendChild(el("span", "st-delta-num", fmtInt(deltaC) + " delta"));
        txt.appendChild(document.createTextNode(" · " + fmtInt(fullUpdC) + " full upd / GH" + share));
      } else {
        txt.appendChild(document.createTextNode(fmtInt(fullUpdC) + " full upd / GH"));
      }
      wrap.appendChild(txt);
      return wrap;
    }

    els.splitStrip.appendChild(buildLegendRow("st-split-legend"));
    els.splitStrip.appendChild(pair("7d", n7, d7, fu7));
    els.splitStrip.appendChild(pair("30d", n30, d30, fu30));
    if (Number(dl.deltaTotal || 0) > 0) {
      var fullTot = dl.fullTotal !== undefined ? Number(dl.fullTotal || 0) : Math.max(0, Number(dl.total || 0) - Number(dl.deltaTotal || 0));
      var allTime = el("div", "st-split-total");
      allTime.textContent = "All-time releases: " + fmtInt(fullTot) + " full installers · " + fmtInt(dl.deltaTotal) + " delta updates (.ndelta)";
      if (Number(dl.zsyncChecks || 0) > 0) {
        allTime.textContent += " · " + fmtInt(dl.zsyncChecks) + " .zsync checks";
      }
      els.splitStrip.appendChild(allTime);
    }
    els.splitStrip.hidden = false;
  }

  function buildPropList(headLeft, headRight, rows) {
    var list = el("div", "st-list");
    if (headLeft || headRight) {
      var head = el("div", "st-list-head");
      head.appendChild(el("span", "", headLeft || ""));
      head.appendChild(el("span", "", headRight || ""));
      list.appendChild(head);
    }
    var maxVal = Math.max.apply(null, rows.map(function (r) { return Number(r.bar || r.primaryNum || 0); }).concat([1]));
    rows.forEach(function (r) {
      var row = el("div", "st-list-row");
      var bg = el("div", "st-row-bg");
      var w = (Number(r.bar || r.primaryNum || 0) / maxVal) * 100;
      bg.style.width = (w > 0 ? Math.max(2, w) : 0).toFixed(1) + "%";
      row.appendChild(bg);
      if (Number(r.deltaBar || 0) > 0) {
        var db = el("div", "st-row-bg-delta");
        var dw = (Number(r.deltaBar) / maxVal) * 100;
        db.style.width = (dw > 0 ? Math.max(1.5, dw) : 0).toFixed(1) + "%";
        row.appendChild(db);
      }
      var lbl = el("span", "st-row-label", r.label);
      if (r.title) lbl.title = r.title;
      row.appendChild(lbl);
      var met = el("span", "st-row-metrics");
      met.appendChild(el("span", "st-row-primary", r.primary));
      if (r.secondary !== undefined && r.secondary !== null && r.secondary !== "") {
        met.appendChild(el("span", "st-row-secondary", r.secondary));
      }
      row.appendChild(met);
      list.appendChild(row);
    });
    return list;
  }

  function renderPlatforms(data) {
    clearNode(els.platforms);
    var dl = data.downloads || {};
    var hasDenoised = Boolean(dl.estRecent30d || dl.estPlatforms);
    var useDenoised = state.platDenoised && hasDenoised;
    if (els.platModeBtn) {
      els.platModeBtn.hidden = !hasDenoised;
      els.platModeBtn.textContent = useDenoised ? "Denoised 30d" : "Raw all-time";
    }

    var p;
    var dp;
    var totalNum;
    var deltaTot;
    var fullTot;
    if (useDenoised) {
      var src = dl.estRecent30d || null;
      p = src ? (src.platforms || {}) : (dl.estPlatforms || {});
      dp = src ? (src.deltaPlatforms || {}) : (dl.estDeltaPlatforms || {});
      totalNum = src ? Number(src.total || 0) : Number(dl.estTotal || 0);
      deltaTot = src ? Number(src.delta || 0) : Number(dl.estDeltaTotal || 0);
      fullTot = src ? Number(src.full || 0) : Math.max(0, totalNum - deltaTot);
      var noise = src ? Number(src.noise || 0) : Number(dl.botNoiseTotal || 0);
      var est7L = Number((dl.estRecent7d && dl.estRecent7d.platforms && dl.estRecent7d.platforms.linux) || 0);
      els.platSub.textContent = fmtInt(totalNum) + " est. real" +
        (noise > 0 ? " · ~" + fmtInt(noise) + " bots filtered" : "") +
        (est7L > 0 ? " · Linux (not your OS): " + fmtInt(est7L) + " / 7d" : "");
    } else {
      p = dl.platforms || {};
      dp = dl.deltaPlatforms || {};
      deltaTot = Number(dl.deltaTotal || 0);
      totalNum = Number(dl.total || 0);
      fullTot = dl.fullTotal !== undefined ? Number(dl.fullTotal || 0) : Math.max(0, totalNum - deltaTot);
      els.platSub.textContent = fmtInt(totalNum) + " raw" + (deltaTot > 0 ? " · " + fmtInt(fullTot) + " full · " + fmtInt(deltaTot) + " delta" : "");
    }
    var total = Math.max(1, totalNum);

    var items = [
      { label: "Android", val: Number(p.android || 0), dVal: Number(dp.android || 0), otherOs: false },
      { label: "Windows", val: Number(p.windows || 0), dVal: Number(dp.windows || 0), otherOs: false },
      { label: "macOS Apple Silicon", val: Number(p.macArm || 0), dVal: Number(dp.macArm || 0), otherOs: false },
      { label: "macOS Intel", val: Number(p.macIntel || 0), dVal: Number(dp.macIntel || 0), otherOs: false },
      { label: "Linux", val: Number(p.linux || 0), dVal: Number(dp.linux || 0), otherOs: true }
    ].sort(function (a, b) { return b.val - a.val; });

    els.platforms.appendChild(
      buildPropList(
        useDenoised ? "OS (est. real, bot floor removed)" : "OS (raw GitHub)",
        deltaTot > 0 ? "Total · Full / Delta" : "Downloads / Share",
        items.map(function (it) {
          var fullVal = Math.max(0, it.val - it.dVal);
          var sharePct = fmtPct((it.val / total) * 100);
          var sec = it.dVal > 0
            ? (fmtInt(fullVal) + " full · " + fmtInt(it.dVal) + " delta")
            : sharePct;
          return {
            label: it.otherOs ? (it.label + " (other OS)") : it.label,
            title: it.dVal > 0
              ? (fmtInt(it.val) + " total (" + sharePct + ") = " + fmtInt(fullVal) + " full installers + " + fmtInt(it.dVal) + " delta updates")
              : (fmtInt(it.val) + " total (" + sharePct + ")"),
            primaryNum: it.val,
            deltaBar: it.dVal,
            primary: fmtInt(it.val),
            secondary: sec
          };
        })
      )
    );
  }

  function renderDetailPanel(data) {
    var hasGhTraffic = Boolean(data.github && data.github.traffic14d);
    els.detailBtns.forEach(function (btn) {
      var tab = btn.getAttribute("data-detail");
      if (tab === "github") btn.hidden = !hasGhTraffic;
      btn.setAttribute("aria-selected", tab === state.detailTab ? "true" : "false");
    });

    clearNode(els.detailBody);
    var site = data.site || {};
    var gsc = data.gsc;
    var tab = state.detailTab;

    if (tab === "sources") {
      var refs = site.byReferrer || [];
      if (!refs.length) {
        els.detailBody.appendChild(el("p", "st-detail-note", "No referring visits recorded yet."));
        return;
      }
      els.detailBody.appendChild(
        buildPropList(
          "Source (30d)",
          "Visits / DL",
          refs.slice(0, 10).map(function (r) {
            return {
              label: formatSource(r.ref),
              title: r.ref,
              primaryNum: r.v,
              primary: fmtInt(r.v),
              secondary: r.dl > 0 ? fmtInt(r.dl) + " dl" : "—"
            };
          })
        )
      );
      var tip = el("div", "st-inline-summary");
      tip.textContent = "Append ?ref=reddit or ?ref=hn to shared links to measure campaigns.";
      els.detailBody.appendChild(tip);
      return;
    }

    if (tab === "countries") {
      var sCc = site.byCountry || [];
      if (sCc.length) {
        els.detailBody.appendChild(
          buildPropList(
            "Country (30d, timezone)",
            "Visits / DL",
            sCc.slice(0, 10).map(function (c) {
              return {
                label: formatRegion(c.cc),
                primaryNum: c.v,
                primary: fmtInt(c.v),
                secondary: c.dl > 0 ? fmtInt(c.dl) + " dl" : "—"
              };
            })
          )
        );
      } else if (gsc && gsc.topCountries && gsc.topCountries.length) {
        els.detailBody.appendChild(
          buildPropList(
            "Country (Search Console, 28d)",
            "Clicks / Impr",
            gsc.topCountries.slice(0, 10).map(function (c) {
              return {
                label: formatRegion(c.code),
                primaryNum: c.i || c.c,
                primary: fmtInt(c.c),
                secondary: fmtInt(c.i)
              };
            })
          )
        );
      } else {
        els.detailBody.appendChild(el("p", "st-detail-note", "No country data yet."));
      }
      return;
    }

    if (tab === "pages") {
      var lands = site.byLanding || [];
      if (!lands.length) {
        els.detailBody.appendChild(el("p", "st-detail-note", "No entry pages recorded yet."));
        return;
      }
      els.detailBody.appendChild(
        buildPropList(
          "Entry page (30d)",
          "Visits / DL",
          lands.slice(0, 10).map(function (l) {
            return {
              label: formatLanding(l.land),
              title: formatLanding(l.land),
              primaryNum: l.v,
              primary: fmtInt(l.v),
              secondary: l.dl > 0 ? fmtInt(l.dl) + " dl" : "—"
            };
          })
        )
      );
      if ((site.byLang && site.byLang.length) || (site.byOs && site.byOs.length)) {
        var sumLine = el("div", "st-inline-summary");
        if (site.byLang && site.byLang.length) {
          var lTxt = site.byLang.slice(0, 4).map(function (x) { return x.lang.toUpperCase() + " " + fmtInt(x.v); }).join(" · ");
          var lSpan = el("span");
          lSpan.appendChild(el("strong", "", "Lang: "));
          lSpan.appendChild(document.createTextNode(lTxt));
          sumLine.appendChild(lSpan);
        }
        if (site.byOs && site.byOs.length) {
          var oTxt = site.byOs.slice(0, 4).map(function (x) { return x.os + " " + fmtInt(x.v); }).join(" · ");
          var oSpan = el("span");
          oSpan.appendChild(el("strong", "", "OS: "));
          oSpan.appendChild(document.createTextNode(oTxt));
          sumLine.appendChild(oSpan);
        }
        els.detailBody.appendChild(sumLine);
      }
      return;
    }

    if (tab === "search") {
      if (!gsc) {
        els.detailBody.appendChild(el("p", "st-detail-note", "Search Console is not connected."));
        return;
      }
      var queries = gsc.topQueries || [];
      if (queries.length) {
        els.detailBody.appendChild(el("div", "st-detail-subhead", "Queries · 28d"));
        els.detailBody.appendChild(
          buildPropList(
            "Query",
            "Clicks / Impr",
            queries.slice(0, 6).map(function (q) {
              return {
                label: q.q,
                title: q.q + " (pos " + fmtPos(q.p) + ")",
                primaryNum: q.i || q.c,
                primary: fmtInt(q.c),
                secondary: fmtInt(q.i)
              };
            })
          )
        );
      }
      var pages = gsc.topPages || [];
      if (pages.length) {
        els.detailBody.appendChild(el("div", "st-detail-subhead", "Top pages · 28d"));
        els.detailBody.appendChild(
          buildPropList(
            "Page",
            "Clicks / Impr",
            pages.slice(0, 5).map(function (p) {
              return {
                label: p.url,
                title: p.url + " (pos " + fmtPos(p.p) + ")",
                primaryNum: p.i || p.c,
                primary: fmtInt(p.c),
                secondary: fmtInt(p.i)
              };
            })
          )
        );
      }
      if (!queries.length && !pages.length) {
        els.detailBody.appendChild(el("p", "st-detail-note", "No Search Console rows for the last 28 days."));
      }
      return;
    }

    if (tab === "seo") {
      var seo = data.seo || {};
      var h = seo.health || null;
      var sitemaps = seo.sitemaps || [];
      var opps = seo.opportunities || {};
      var healthRows = [];

      if (sitemaps.length) {
        var sm = sitemaps[0];
        healthRows.push({
          label: "Sitemap indexed (Google)",
          primaryNum: sm.indexed || sm.submitted || 1,
          primary: fmtInt(sm.indexed || 0),
          secondary: "of " + fmtInt(sm.submitted || 0)
        });
      }
      if (h) {
        healthRows.push({ label: "Indexable pages", primaryNum: h.pages || 0, primary: fmtInt(h.pages || 0), secondary: fmtInt(h.sitemapUrls || 0) + " in sitemap" });
        healthRows.push({ label: "Orphan pages", primaryNum: h.orphanCount || 0, primary: fmtInt(h.orphanCount || 0), secondary: h.orphanCount === 0 ? "clean" : "fix" });
        healthRows.push({ label: "Broken internal links", primaryNum: h.brokenLinkCount || 0, primary: fmtInt(h.brokenLinkCount || 0), secondary: h.brokenLinkCount === 0 ? "clean" : "fix" });
        healthRows.push({ label: "Missing meta tags", primaryNum: h.missingMetaCount || 0, primary: fmtInt(h.missingMetaCount || 0), secondary: h.missingMetaCount === 0 ? "clean" : "fix" });
        healthRows.push({ label: "Titles > 65 chars", primaryNum: h.longTitles || 0, primary: fmtInt(h.longTitles || 0), secondary: "info" });
      }
      if (healthRows.length) {
        els.detailBody.appendChild(el("div", "st-detail-subhead", "Site health"));
        els.detailBody.appendChild(buildPropList("Check", "Count", healthRows));
      } else {
        els.detailBody.appendChild(el("p", "st-detail-note", "Run sync-stats to populate the SEO audit."));
      }

      if (h) {
        var assetsLine = el("div", "st-inline-summary");
        assetsLine.textContent = [
          "llms.txt: " + (h.hasLlms ? "yes" : "no"),
          "feed.xml: " + (h.hasFeed ? "yes" : "no"),
          "IndexNow: " + (h.hasIndexNow ? "yes" : "no"),
          "robots.txt: " + (h.hasRobots ? "yes" : "no")
        ].join(" · ");
        els.detailBody.appendChild(assetsLine);
      }

      var striking = opps.striking || [];
      if (striking.length) {
        els.detailBody.appendChild(el("div", "st-detail-subhead", "Striking distance (pos 4–20)"));
        els.detailBody.appendChild(
          buildPropList(
            "Query",
            "Impr / Pos",
            striking.slice(0, 6).map(function (q) {
              return { label: q.q, title: q.q + " (" + fmtPct(q.ctr) + " CTR)", primaryNum: q.i, primary: fmtInt(q.i), secondary: "pos " + fmtPos(q.p) };
            })
          )
        );
      }

      var lowCtr = opps.lowCtr || [];
      if (lowCtr.length) {
        els.detailBody.appendChild(el("div", "st-detail-subhead", "Low CTR (< 3.5%)"));
        els.detailBody.appendChild(
          buildPropList(
            "Query",
            "Impr / CTR",
            lowCtr.slice(0, 6).map(function (q) {
              return { label: q.q, title: q.q + " (pos " + fmtPos(q.p) + ")", primaryNum: q.i, primary: fmtInt(q.i), secondary: fmtPct(q.ctr) };
            })
          )
        );
      }
      return;
    }

    if (tab === "community") {
      var com = data.community || {};
      var cats = com.byCategory || {};
      var sts = com.byStatus || {};
      els.detailBody.appendChild(el("div", "st-detail-subhead", "Categories"));
      els.detailBody.appendChild(
        buildPropList("", "Threads", [
          { label: "Questions", primaryNum: cats.question || 0, primary: fmtInt(cats.question || 0) },
          { label: "Ideas", primaryNum: cats.idea || 0, primary: fmtInt(cats.idea || 0) },
          { label: "Bugs", primaryNum: cats.bug || 0, primary: fmtInt(cats.bug || 0) }
        ])
      );
      els.detailBody.appendChild(el("div", "st-detail-subhead", "Status"));
      els.detailBody.appendChild(
        buildPropList("", "Threads", [
          { label: "Open", primaryNum: sts.open || 0, primary: fmtInt(sts.open || 0) },
          { label: "Answered", primaryNum: sts.answered || 0, primary: fmtInt(sts.answered || 0) },
          { label: "Planned", primaryNum: sts.planned || 0, primary: fmtInt(sts.planned || 0) },
          { label: "Done", primaryNum: sts.done || 0, primary: fmtInt(sts.done || 0) },
          { label: "Closed", primaryNum: sts.closed || 0, primary: fmtInt(sts.closed || 0) }
        ])
      );
      var foot = el("div", "st-inline-summary");
      foot.textContent = fmtInt(com.replies || 0) + " replies · " + fmtInt(com.votes || 0) + " votes · " + fmtInt(com.uniqueAuthors || 0) + " contributors";
      els.detailBody.appendChild(foot);
      return;
    }

    if (tab === "issues") {
      var iss = data.issues || {};
      var recent = iss.recent || [];
      var out30 = (data.site && data.site.outbound30d) || { kofi: 0, support: 0, github: 0, rss: 0 };

      var sum = el("div", "st-inline-summary");
      sum.style.marginTop = "0";
      sum.style.paddingTop = "0";
      sum.style.borderTop = "0";
      sum.textContent =
        fmtInt(iss.open || 0) + " open · " +
        fmtInt(iss.closed || 0) + " closed · " +
        fmtInt(iss.crashes || 0) + " crashes · " +
        fmtInt((iss.prsOpen || 0) + (iss.prsClosed || 0)) + " PRs";
      els.detailBody.appendChild(sum);

      els.detailBody.appendChild(el("div", "st-detail-subhead", "Recent GitHub issues"));
      if (recent.length) {
        var list = el("div", "st-issue-list");
        recent.slice(0, 8).forEach(function (it) {
          var a = el("a", "st-issue-row");
          a.href = it.url || "https://github.com/Noteelus/noteelus.github.io/issues";
          a.target = "_blank";
          a.rel = "noopener noreferrer";
          var main = el("span", "st-issue-main");
          main.appendChild(el("span", "st-issue-num", (it.repo === "app" ? "app#" : "#") + it.num));
          main.appendChild(el("span", "st-issue-title", it.title || "Issue"));
          a.appendChild(main);
          var meta = el("span", "st-issue-meta");
          meta.appendChild(el("span", it.state === "open" ? "st-issue-open" : "", it.state || ""));
          meta.appendChild(el("span", "", (it.date || "").slice(5)));
          a.appendChild(meta);
          list.appendChild(a);
        });
        els.detailBody.appendChild(list);
      } else {
        els.detailBody.appendChild(el("p", "st-detail-note", "No issues reported yet."));
      }

      els.detailBody.appendChild(el("div", "st-detail-subhead", "Support & outbound · 30d"));
      var channels = [
        { label: "Google Group (noteelus-support)", url: "https://groups.google.com/g/noteelus-support", clicks: out30.support || 0 },
        { label: "Ko-fi", url: "https://ko-fi.com/noteelus", clicks: out30.kofi || 0 },
        { label: "GitHub (issues & repo)", url: "https://github.com/Noteelus/noteelus.github.io/issues", clicks: out30.github || 0 },
        { label: "Atom RSS feed", url: "/feed.xml", clicks: out30.rss || 0 }
      ];
      var chList = el("div", "st-issue-list");
      channels.forEach(function (ch) {
        var row = el("a", "st-issue-row");
        row.href = ch.url;
        if (ch.url.indexOf("http") === 0) {
          row.target = "_blank";
          row.rel = "noopener noreferrer";
        }
        row.appendChild(el("span", "st-issue-title", ch.label + " ↗"));
        row.appendChild(el("span", "st-issue-meta", fmtInt(ch.clicks) + " clicks"));
        chList.appendChild(row);
      });
      els.detailBody.appendChild(chList);
      return;
    }

    if (tab === "github" && hasGhTraffic) {
      var tr = data.github.traffic14d;
      els.detailBody.appendChild(el("div", "st-detail-subhead", "Referrers · 14d"));
      els.detailBody.appendChild(
        buildPropList(
          "Source",
          "Views / Uniq",
          (tr.referrers || []).slice(0, 6).map(function (r) {
            return { label: r.r, primaryNum: r.v, primary: fmtInt(r.v), secondary: fmtInt(r.u) };
          })
        )
      );
      els.detailBody.appendChild(el("div", "st-detail-subhead", "Paths · 14d"));
      els.detailBody.appendChild(
        buildPropList(
          "Path",
          "Views / Uniq",
          (tr.paths || []).slice(0, 5).map(function (p) {
            return { label: p.path, title: p.title || p.path, primaryNum: p.v, primary: fmtInt(p.v), secondary: fmtInt(p.u) };
          })
        )
      );
    }
  }

  function toIsoTime(val) {
    if (!val) return "";
    if (typeof val === "string") return val;
    if (typeof val.toDate === "function") {
      try { return val.toDate().toISOString(); } catch (_) {}
    }
    if (typeof val.seconds === "number") {
      return new Date(val.seconds * 1000).toISOString();
    }
    return "";
  }

  function isNonFatalEvent(ex, kind) {
    return kind === "nonfatal" || String(ex || "").indexOf("NonFatal.") === 0;
  }

  function mergeCrashGroups(data) {
    var syncedAt = (data && data.updatedAt) ? String(data.updatedAt) : "";
    var hist = (data && data.crashes) || {};
    var targetVer = String(
      hist.targetVersion ||
      ((data && data.downloads && data.downloads.latestVersion) || "")
    ).trim().replace(/^v/i, "");
    var groupsByFp = {};
    var byPlat = {};
    var platSrc = hist.byPlatform || {};
    Object.keys(platSrc).forEach(function (k) { byPlat[k] = Number(platSrc[k] || 0); });

    (Array.isArray(hist.groups) ? hist.groups : []).forEach(function (g) {
      if (!g || !g.fp) return;
      var ex = String(g.ex || "UnknownException");
      groupsByFp[g.fp] = {
        fp: String(g.fp),
        ex: ex,
        kind: isNonFatalEvent(ex, g.kind) ? "nonfatal" : "fatal",
        count: Number(g.count || 0),
        firstSeen: String(g.firstSeen || ""),
        lastSeen: String(g.lastSeen || ""),
        versions: Array.isArray(g.versions) ? g.versions.slice() : [],
        platforms: Array.isArray(g.platforms) ? g.platforms.slice() : [],
        sampleSystem: String(g.sampleSystem || "?"),
        sampleTrace: String(g.sampleTrace || ""),
        liveDocIds: [],
        isLiveNew: false
      };
    });

    var liveNewCount = 0;
    var liveFatalNew = 0;
    var liveNonFatalNew = 0;
    var todayUtc = new Date().toISOString().slice(0, 10);
    var liveTodayCount = 0;
    (state.liveCrashes || []).forEach(function (ev) {
      if (!ev || !ev.id) return;
      var ts = toIsoTime(ev.createdAt);
      var fp = String(ev.fingerprint || "unknown");
      var ex = String(ev.exceptionClass || "UnknownException");
      var kind = isNonFatalEvent(ex, ev.kind) ? "nonfatal" : "fatal";
      var plat = String(ev.platform || "other").toLowerCase();
      var ver = String(ev.version || "?").trim().replace(/^v/i, "");
      if (targetVer && ver !== targetVer) return;
      var isNewer = Boolean(syncedAt && ts && ts > syncedAt) || !syncedAt;
      if (ts && ts.slice(0, 10) === todayUtc && isNewer) liveTodayCount++;

      var grp = groupsByFp[fp];
      if (!grp) {
        grp = {
          fp: fp,
          ex: ex,
          kind: kind,
          count: 0,
          firstSeen: ts,
          lastSeen: ts,
          versions: ver ? [ver] : [],
          platforms: plat ? [plat] : [],
          sampleSystem: String(ev.system || "?"),
          sampleTrace: String(ev.stackTrace || ""),
          liveDocIds: [],
          isLiveNew: false
        };
        groupsByFp[fp] = grp;
      }
      grp.liveDocIds.push(ev.id);
      if (isNewer) {
        grp.count += 1;
        grp.isLiveNew = true;
        liveNewCount += 1;
        if (kind === "nonfatal") liveNonFatalNew += 1;
        else liveFatalNew += 1;
        byPlat[plat] = (byPlat[plat] || 0) + 1;
        if (ts && (!grp.lastSeen || ts > grp.lastSeen)) {
          grp.lastSeen = ts;
          grp.sampleSystem = String(ev.system || grp.sampleSystem);
          if (ev.stackTrace) grp.sampleTrace = String(ev.stackTrace);
        }
        if (ver && grp.versions.indexOf(ver) === -1 && grp.versions.length < 6) grp.versions.push(ver);
        if (plat && grp.platforms.indexOf(plat) === -1) grp.platforms.push(plat);
      } else if (!grp.sampleTrace && ev.stackTrace) {
        grp.sampleTrace = String(ev.stackTrace);
      }
    });

    var groups = Object.keys(groupsByFp).map(function (fp) { return groupsByFp[fp]; });
    groups.sort(function (a, b) {
      if (b.count !== a.count) return b.count - a.count;
      return String(b.lastSeen || "").localeCompare(String(a.lastSeen || ""));
    });

    var fatalGroups = 0;
    var nonFatalGroups = 0;
    var sumFatal = 0;
    var sumNonFatal = 0;
    groups.forEach(function (g) {
      if (g.kind === "nonfatal") {
        nonFatalGroups += 1;
        sumNonFatal += g.count;
      } else {
        fatalGroups += 1;
        sumFatal += g.count;
      }
    });

    var hasSplit = hist.fatal30d !== undefined || hist.nonFatal30d !== undefined;
    var fatal30d = hasSplit ? Number(hist.fatal30d || 0) + liveFatalNew : sumFatal;
    var nonFatal30d = hasSplit ? Number(hist.nonFatal30d || 0) + liveNonFatalNew : sumNonFatal;

    return {
      total30d: Number(hist.total30d || 0) + liveNewCount,
      fatal30d: fatal30d,
      nonFatal30d: nonFatal30d,
      fatalGroups: fatalGroups,
      nonFatalGroups: nonFatalGroups,
      today: Number(hist.today || 0) + liveTodayCount,
      uniqueGroups: groups.length,
      liveNewCount: liveNewCount,
      targetVersion: targetVer,
      byPlatform: byPlat,
      groups: groups
    };
  }

  function renderCrashes(data) {
    if (!els.crashList || !els.crashSub || !els.crashMeta) return;
    clearNode(els.crashList);
    clearNode(els.crashMeta);

    var merged = mergeCrashGroups(data);
    var subParts = [
      fmtInt(merged.fatal30d) + " fatal",
      fmtInt(merged.nonFatal30d) + " non-fatal",
      fmtInt(merged.uniqueGroups) + " groups"
    ];
    if (merged.targetVersion) subParts.unshift("v" + merged.targetVersion + " only");
    if (merged.today > 0) subParts.push(fmtInt(merged.today) + " today");
    els.crashSub.textContent = subParts.join(" · ");

    if (els.crashFilterBtns && els.crashFilterBtns.length) {
      els.crashFilterBtns.forEach(function (btn) {
        var mode = btn.getAttribute("data-crash-filter");
        btn.setAttribute("aria-selected", mode === state.crashFilter ? "true" : "false");
        if (mode === "all") btn.textContent = "All (" + fmtInt(merged.total30d) + ")";
        else if (mode === "fatal") btn.textContent = "Fatal (" + fmtInt(merged.fatal30d) + ")";
        else if (mode === "nonfatal") btn.textContent = "Non-fatal (" + fmtInt(merged.nonFatal30d) + ")";
      });
    }

    if (els.crashExportBtn) {
      els.crashExportBtn.hidden = !(merged.groups.length > 0 || state.liveCrashes.length > 0);
    }
    if (els.crashClearAll) {
      var liveCount = state.liveCrashes.length;
      if (liveCount > 0 && fb && !useDemoMode) {
        els.crashClearAll.hidden = false;
        els.crashClearAll.disabled = false;
        els.crashClearAll.textContent = "Clear all live (" + fmtInt(liveCount) + ")";
      } else {
        els.crashClearAll.hidden = true;
      }
    }

    var platKeys = Object.keys(merged.byPlatform).sort(function (a, b) {
      return merged.byPlatform[b] - merged.byPlatform[a];
    });
    if (merged.liveNewCount > 0 || platKeys.length > 0) {
      els.crashMeta.hidden = false;
      if (merged.liveNewCount > 0) {
        els.crashMeta.appendChild(el("span", "st-crash-pill st-crash-pill-live", "+" + fmtInt(merged.liveNewCount) + " live since sync"));
      }
      platKeys.forEach(function (k) {
        if (merged.byPlatform[k] > 0) {
          els.crashMeta.appendChild(el("span", "st-crash-pill", k + ": " + fmtInt(merged.byPlatform[k])));
        }
      });
    } else {
      els.crashMeta.hidden = true;
    }

    var visibleGroups = merged.groups.filter(function (grp) {
      if (state.crashFilter === "fatal") return grp.kind !== "nonfatal";
      if (state.crashFilter === "nonfatal") return grp.kind === "nonfatal";
      return true;
    });

    if (!visibleGroups.length) {
      var emptyMsg = state.crashFilter === "fatal"
        ? "No fatal crash events recorded in the last 30 days."
        : state.crashFilter === "nonfatal"
          ? "No non-fatal diagnostic events recorded in the last 30 days."
          : "No crash or diagnostic events recorded in the last 30 days.";
      els.crashList.appendChild(el("p", "st-crash-empty", emptyMsg));
      return;
    }

    visibleGroups.forEach(function (grp) {
      var details = el("details", "st-crash-item");
      var summary = el("summary", "st-crash-summary");

      var main = el("span", "st-crash-main");
      main.appendChild(el("span", "st-crash-count", fmtInt(grp.count) + "×"));
      var isNonFatal = grp.kind === "nonfatal";
      main.appendChild(el("span", "st-crash-pill " + (isNonFatal ? "st-crash-pill-nonfatal" : "st-crash-pill-fatal"), isNonFatal ? "non-fatal" : "fatal"));
      main.appendChild(el("span", "st-crash-ex", grp.ex));
      if (grp.isLiveNew) {
        main.appendChild(el("span", "st-crash-pill st-crash-pill-live", "live"));
      }
      summary.appendChild(main);

      var right = el("span", "st-crash-right");
      var verTxt = grp.versions.slice(0, 2).join(", ");
      if (verTxt) right.appendChild(el("span", "", "v" + verTxt));
      if (grp.platforms.length) right.appendChild(el("span", "", grp.platforms.join("/")));
      if (grp.lastSeen) right.appendChild(el("span", "", formatRelative(grp.lastSeen)));
      summary.appendChild(right);
      details.appendChild(summary);

      var body = el("div", "st-crash-body");
      var detailParts = [
        "Type: " + (isNonFatal ? "non-fatal" : "fatal"),
        "Fingerprint: " + grp.fp,
        "System: " + grp.sampleSystem
      ];
      if (grp.versions.length) detailParts.push("Versions: " + grp.versions.join(", "));
      body.appendChild(el("div", "st-crash-detail-line", detailParts.join(" · ")));

      if (grp.sampleTrace) {
        body.appendChild(el("pre", "st-crash-trace", grp.sampleTrace));
      }

      var actions = el("div", "st-crash-actions");
      var copyBtn = el("button", "st-text-btn", "Copy trace");
      copyBtn.type = "button";
      copyBtn.addEventListener("click", function () {
        var text = grp.ex + " (" + grp.versions.join(", ") + " · " + grp.sampleSystem + ")\n" + grp.sampleTrace;
        if (navigator.clipboard && navigator.clipboard.writeText) {
          navigator.clipboard.writeText(text).then(function () {
            copyBtn.textContent = "Copied";
            setTimeout(function () { copyBtn.textContent = "Copy trace"; }, 1400);
          }).catch(function () {});
        }
      });
      actions.appendChild(copyBtn);

      if (grp.liveDocIds.length > 0 && fb && !useDemoMode) {
        var delBtn = el("button", "st-text-btn st-crash-del", "Delete raw (" + grp.liveDocIds.length + ")");
        delBtn.type = "button";
        delBtn.addEventListener("click", function () {
          delBtn.disabled = true;
          delBtn.textContent = "Deleting…";
          Promise.all(grp.liveDocIds.map(function (id) {
            return fb.fsMod.deleteDoc(fb.fsMod.doc(fb.db, "crashEvents", id)).catch(function () {});
          })).then(function () {
            var idSet = {};
            grp.liveDocIds.forEach(function (id) { idSet[id] = true; });
            state.liveCrashes = state.liveCrashes.filter(function (ev) { return !idSet[ev.id]; });
            if (state.data) renderCrashes(state.data);
          });
        });
        actions.appendChild(delBtn);
      }

      body.appendChild(actions);
      details.appendChild(body);
      els.crashList.appendChild(details);
    });
  }

  function renderReleases(data) {
    clearNode(els.relTbody);
    var all = (data.downloads && data.downloads.recentReleases) || [];
    var hasDenoised = all.some(function (r) { return r.est !== undefined; });
    var useDenoised = state.relDenoised && hasDenoised;
    if (els.relModeBtn) {
      els.relModeBtn.hidden = !hasDenoised;
      els.relModeBtn.textContent = useDenoised ? "Denoised" : "Raw";
    }
    var limit = state.showAllReleases ? all.length : Math.min(10, all.length);
    var shown = all.slice(0, limit);
    els.relSub.textContent = shown.length + " of " + fmtInt((data.downloads && data.downloads.releasesCount) || all.length) +
      (useDenoised ? " · Denoised (bot floor subtracted)" : " · Raw GitHub counts");
    if (all.length > 10) {
      els.relToggle.hidden = false;
      els.relToggle.textContent = state.showAllReleases ? "Show 10" : "Show all " + all.length;
    } else {
      els.relToggle.hidden = true;
    }

    var maxTot = Math.max.apply(null, all.map(function (r) {
      return useDenoised && r.est !== undefined ? Number(r.est || 0) : Number(r.total || 0);
    }).concat([1]));
    shown.forEach(function (r) {
      var p = (useDenoised && r.ep) ? r.ep : (r.p || {});
      var dp = (useDenoised && r.edp) ? r.edp : (r.dp || {});
      var rTot = (useDenoised && r.est !== undefined) ? Number(r.est || 0) : Number(r.total || 0);
      var rDelta = (useDenoised && r.estD !== undefined) ? Math.min(rTot, Math.max(0, Number(r.estD || 0))) : Math.min(rTot, Math.max(0, Number(r.d || 0)));
      var rFull = Math.max(0, rTot - rDelta);
      var tr = el("tr");
      var verTd = el("td", "mono", r.tag || "—");
      if (r.pre) {
        verTd.appendChild(el("span", "st-beta-pill", "beta"));
      }
      tr.appendChild(verTd);
      tr.appendChild(el("td", "muted", r.date || "—"));
      var fullTd = el("td", "num", fmtInt(rFull));
      fullTd.title = fmtInt(rFull) + " full installer downloads" + (useDenoised ? " (denoised; raw " + fmtInt(Math.max(0, Number(r.total || 0) - Number(r.d || 0))) + ")" : "");
      tr.appendChild(fullTd);
      var deltaTd = el("td", rDelta > 0 ? "num st-delta-num" : "num muted", rDelta > 0 ? (fmtInt(rDelta) + (rTot > 0 ? " (" + fmtPct((rDelta / rTot) * 100) + ")" : "")) : "—");
      if (rDelta > 0) {
        deltaTd.title = fmtInt(rDelta) + " delta updates (.ndelta) out of " + fmtInt(rTot) + " total";
      }
      tr.appendChild(deltaTd);
      var totTd = el("td", "num");
      totTd.appendChild(el("strong", "", fmtInt(rTot)));
      if (useDenoised && Number(r.bf || 0) > 0) {
        totTd.title = fmtInt(rTot) + " est. real · ~" + fmtInt(r.bf) + " bots filtered (raw " + fmtInt(r.total || 0) + ")";
      }
      tr.appendChild(totTd);
      ["a", "w", "ms", "mi", "l"].forEach(function (k) {
        var pv = Number(p[k] || 0);
        var dv = Math.min(pv, Math.max(0, Number(dp[k] || 0)));
        var fv = Math.max(0, pv - dv);
        var td = el("td", "num muted");
        if (dv > 0) {
          td.appendChild(document.createTextNode(fmtInt(fv)));
          td.appendChild(el("span", "st-delta-badge", "+" + fmtInt(dv) + "Δ"));
          td.title = fmtInt(fv) + " full + " + fmtInt(dv) + " delta = " + fmtInt(pv) + " total";
        } else {
          td.appendChild(document.createTextNode(fmtInt(pv)));
        }
        tr.appendChild(td);
      });
      var barTd = el("td", "bar-col");
      var track = el("div", "st-thin-bar");
      var fullFill = el("div", "st-thin-bar-full");
      fullFill.style.width = ((rFull / maxTot) * 100).toFixed(1) + "%";
      track.appendChild(fullFill);
      if (rDelta > 0) {
        var deltaFill = el("div", "st-thin-bar-delta");
        deltaFill.style.width = ((rDelta / maxTot) * 100).toFixed(1) + "%";
        track.appendChild(deltaFill);
      }
      barTd.appendChild(track);
      tr.appendChild(barTd);
      els.relTbody.appendChild(tr);
    });
  }

  function updateIgnoreBtn() {
    if (!els.ignoreBtn) return;
    var ignored = lsGet(IGNORE_KEY) === "1";
    els.ignoreBtn.textContent = ignored ? "Device ignored ✓" : "Counting this device";
    els.ignoreBtn.classList.toggle("st-ignore-on", ignored);
    els.ignoreBtn.title = ignored
      ? "This browser is excluded from site visit and download counters. Click to re-enable."
      : "This browser is currently counted. Click to ignore your own visits and downloads.";
  }

  function renderDashboard(data) {
    state.data = data;
    els.gate.hidden = true;
    els.loading.hidden = true;
    els.dashboard.hidden = false;
    els.demoBanner.hidden = !useDemoMode;
    updateIgnoreBtn();

    if (!data) {
      els.metaLine.textContent = "Waiting for first sync";
      els.emptyCard.hidden = false;
      els.content.hidden = true;
      return;
    }

    els.emptyCard.hidden = true;
    els.content.hidden = false;

    var metaParts = ["Synced " + formatRelative(data.updatedAt)];
    if (state.liveToday) {
      var tv = Number(state.liveToday.visits || 0);
      var tExt = state.liveToday.vis_ext !== undefined
        ? Number(state.liveToday.vis_ext || 0)
        : Math.max(0, tv - Number(state.liveToday.ref_direct || 0));
      var td = Number(state.liveToday.dl_total || 0);
      var tEng = Number(state.liveToday.engaged || 0);
      var tAny = Number(state.liveToday.anywhere_vis || 0);
      if (tv > 0 || td > 0 || tAny > 0) {
        var todayBits = ["Today: " + fmtInt(tExt) + " ext / " + fmtInt(tv) + " visits", fmtInt(td) + " site dl"];
        if (tEng > 0) todayBits.push(fmtInt(tEng) + " engaged");
        if (tAny > 0) todayBits.push(fmtInt(tAny) + " Anywhere");
        metaParts.push(todayBits.join(" · "));
      }
    }
    els.metaLine.textContent = metaParts.join(" · ");

    // Choose a useful default detail tab once on load
    if (!state._tabPicked) {
      state._tabPicked = true;
      var hasRefs = Boolean(data.site && data.site.byReferrer && data.site.byReferrer.length);
      state.detailTab = hasRefs ? "sources" : "search";
    }

    renderFigures(data);
    renderChart(data);
    renderSplitStrip(data);
    renderPlatforms(data);
    renderDetailPanel(data);
    renderCrashes(data);
    renderReleases(data);

    clearNode(els.foot);
    var links = el("div", "st-foot-links");
    [
      ["Search Console", "https://search.google.com/search-console?resource_id=https%3A%2F%2Fnoteelus.github.io%2F"],
      ["Firebase", "https://console.firebase.google.com/project/noteelus-community/firestore"],
      ["Google Group", "https://groups.google.com/g/noteelus-support"],
      ["Issues", "https://github.com/Noteelus/noteelus.github.io/issues"],
      ["Ko-fi", "https://ko-fi.com/noteelus"]
    ].forEach(function (pair) {
      var a = el("a", "", pair[0]);
      a.href = pair[1];
      a.target = "_blank";
      a.rel = "noopener noreferrer";
      links.appendChild(a);
    });
    els.foot.appendChild(links);
    els.foot.appendChild(el("span", "", "Daily sync 06:15 UTC"));
  }

  function seedDemoLiveCrashes() {
    state.liveCrashes = [
      {
        id: "demo_live_1",
        fingerprint: "9a7b3c1d2e4f5061",
        version: "1.0.266",
        platform: "macos",
        system: "Mac OS X 15.2 (aarch64), Java 21.0.5",
        exceptionClass: "java.lang.IllegalStateException",
        stackTrace: "java.lang.IllegalStateException\n\tat com.melanoxy.noteelus.ui.Editor.save(Editor.kt:142)\n\tat com.melanoxy.noteelus.AppKt.App(App.kt:212)",
        createdAt: new Date(Date.now() + 60000).toISOString()
      }
    ];
  }

  async function loadDashboard() {
    els.gate.hidden = true;
    els.dashboard.hidden = true;
    els.loading.hidden = false;

    if (useDemoMode) {
      state.liveToday = { visits: 34, dl_total: 7 };
      seedDemoLiveCrashes();
      renderDashboard(buildDemoData());
      return;
    }

    try {
      var todayUtc = new Date().toISOString().slice(0, 10);
      var crashesQuery = fb.fsMod.query(
        fb.fsMod.collection(fb.db, "crashEvents"),
        fb.fsMod.orderBy("createdAt", "desc"),
        fb.fsMod.limit(50)
      );
      var snaps = await Promise.all([
        fb.fsMod.getDoc(fb.fsMod.doc(fb.db, "adminStats", "dashboard")),
        fb.fsMod.getDoc(fb.fsMod.doc(fb.db, "siteDaily", todayUtc)).catch(function () { return null; }),
        fb.fsMod.getDocs(crashesQuery).catch(function () { return null; })
      ]);
      state.liveToday = snaps[1] && snaps[1].exists() ? snaps[1].data() : null;
      state.liveCrashes = [];
      if (snaps[2] && typeof snaps[2].forEach === "function") {
        snaps[2].forEach(function (d) {
          var obj = d.data() || {};
          obj.id = d.id;
          state.liveCrashes.push(obj);
        });
      }
      renderDashboard(snaps[0].exists() ? snaps[0].data() : null);
    } catch (err) {
      var msg = err && err.code ? String(err.code) : "Could not load dashboard";
      showGate("forbidden", msg);
    }
  }

  async function initFirebase() {
    var base = "https://www.gstatic.com/firebasejs/" + FIREBASE_VER + "/";
    var mods = await Promise.all([
      import(base + "firebase-app.js"),
      import(base + "firebase-auth.js"),
      import(base + "firebase-firestore.js")
    ]);
    var app = mods[0].initializeApp(cfg);
    var auth = mods[1].getAuth(app);
    var db = mods[2].getFirestore(app);
    var provider = new mods[1].GoogleAuthProvider();
    provider.setCustomParameters({ prompt: "select_account" });
    fb = { app: app, auth: auth, db: db, provider: provider, authMod: mods[1], fsMod: mods[2] };

    mods[1].getRedirectResult(auth).catch(function () {});
    mods[1].onAuthStateChanged(auth, function (user) {
      state.user = user || null;
      if (!user) {
        showGate("signin", "");
      } else if (!isAdmin(user.uid)) {
        showGate("forbidden", "");
      } else {
        if (!useDemoMode && lsGet(IGNORE_KEY) === null) {
          lsSet(IGNORE_KEY, "1");
        }
        updateIgnoreBtn();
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
      els.gateErr.textContent = "Sign-in failed.";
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
    if (els.ignoreBtn) {
      els.ignoreBtn.addEventListener("click", function () {
        var next = lsGet(IGNORE_KEY) === "1" ? "0" : "1";
        lsSet(IGNORE_KEY, next);
        updateIgnoreBtn();
      });
    }
    if (els.platModeBtn) {
      els.platModeBtn.addEventListener("click", function () {
        state.platDenoised = !state.platDenoised;
        if (state.data) renderPlatforms(state.data);
      });
    }
    if (els.relModeBtn) {
      els.relModeBtn.addEventListener("click", function () {
        state.relDenoised = !state.relDenoised;
        if (state.data) renderReleases(state.data);
      });
    }
    if (els.exportJsonBtn) {
      els.exportJsonBtn.addEventListener("click", function () {
        if (!state.data) return;
        var day = new Date().toISOString().slice(0, 10);
        downloadJson("noteelus-dashboard-" + day + ".json", {
          exportedAt: new Date().toISOString(),
          dashboard: state.data,
          liveToday: state.liveToday,
          liveCrashes: state.liveCrashes
        });
      });
    }
    if (els.crashExportBtn) {
      els.crashExportBtn.addEventListener("click", function () {
        if (!state.data) return;
        var merged = mergeCrashGroups(state.data);
        var day = new Date().toISOString().slice(0, 10);
        downloadJson("noteelus-crashes-" + day + ".json", {
          exportedAt: new Date().toISOString(),
          summary: {
            total30d: merged.total30d,
            fatal30d: merged.fatal30d,
            nonFatal30d: merged.nonFatal30d,
            today: merged.today,
            uniqueGroups: merged.uniqueGroups,
            liveNewCount: merged.liveNewCount,
            byPlatform: merged.byPlatform
          },
          groups: merged.groups,
          liveRaw: state.liveCrashes
        });
      });
    }
    if (els.crashFilterBtns && els.crashFilterBtns.length) {
      els.crashFilterBtns.forEach(function (btn) {
        btn.addEventListener("click", function () {
          state.crashFilter = btn.getAttribute("data-crash-filter") || "all";
          if (state.data) renderCrashes(state.data);
        });
      });
    }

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

    els.detailBtns.forEach(function (btn) {
      btn.addEventListener("click", function () {
        state.detailTab = btn.getAttribute("data-detail");
        if (state.data) renderDetailPanel(state.data);
      });
    });

    els.relToggle.addEventListener("click", function () {
      state.showAllReleases = !state.showAllReleases;
      if (state.data) renderReleases(state.data);
    });

    if (els.crashClearAll) {
      els.crashClearAll.addEventListener("click", function () {
        if (!fb || useDemoMode || !state.liveCrashes.length) return;
        var ids = state.liveCrashes.map(function (ev) { return ev.id; }).filter(Boolean);
        if (!ids.length) return;
        if (!window.confirm("Delete all " + ids.length + " live crash event document(s) from Firestore?")) return;
        els.crashClearAll.disabled = true;
        els.crashClearAll.textContent = "Clearing…";
        Promise.all(ids.map(function (id) {
          return fb.fsMod.deleteDoc(fb.fsMod.doc(fb.db, "crashEvents", id)).catch(function () {});
        })).then(function () {
          state.liveCrashes = [];
          if (state.data) renderCrashes(state.data);
        });
      });
    }
  }

  function boot() {
    wireEvents();
    if (useDemoMode) {
      state.liveToday = { visits: 34, dl_total: 7 };
      seedDemoLiveCrashes();
      renderDashboard(buildDemoData());
      return;
    }
    if (!isConfigured) {
      showGate("signin", "Missing Firebase config.");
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
