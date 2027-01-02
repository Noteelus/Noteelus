/* 7-language i18n runtime (English built-in; non-English dictionaries loaded on demand from /assets/i18n/<lang>.js). */
(function () {
  var BUNDLE_VER = "33";
  var langMeta = {
    en: { full: "English", short: "EN" },
    "zh-CN": { full: "简体中文", short: "中文" },
    ru: { full: "Русский", short: "RU" },
    es: { full: "Español", short: "ES" },
    "pt-BR": { full: "Português (Brasil)", short: "PT" },
    fr: { full: "Français", short: "FR" },
    tr: { full: "Türkçe", short: "TR" }
  };

  var guidePrefixMap = {
    en: "",
    "zh-CN": "zh-cn",
    ru: "ru",
    es: "es",
    "pt-BR": "pt-br",
    fr: "fr",
    tr: "tr"
  };

  function guideHomePath(lang) {
    var pref = guidePrefixMap[lang] || "";
    return pref ? "/guide/" + pref + "/" : "/guide/";
  }

  var dict = {
    en: {
      "theme.light": "Light",
      "theme.dark": "Dark",
      "nav.features": "Features",
      "nav.maps": "Maps",
      "nav.spaces": "Spaces",
      "nav.privacy": "Privacy",
      "nav.updates": "Updates",
      "nav.guide": "Guide",
      "nav.community": "Community",
      "nav.download": "Download",
      "nav.web": "Anywhere",
      "nav.dl.more": "More access options",
      "nav.dl.app": "Download the app",
      "nav.dl.app.sub": "macOS, Windows, Linux, Android",
      "nav.dl.web": "Open in browser",
      "nav.dl.web.sub": "Lightweight 'Anywhere' version (Drive)",
      "hero.platforms": "macOS · Windows · Linux · Android · <a href=\"/anywhere/\" title=\"Noteelus Anywhere\">Web</a>",
      "dl.web.arch": "Browser access via Google Drive (no install)",
      "dl.web.open": "Open",
      "hero.title": "Plain text, quietly <em>coming alive</em>.",
      "hero.sub": "A quiet, private space for your notes, weekly agenda, budgets, travel maps, and photos. Stored on your own devices. No account. No server.",
      "hero.cta": "Download Free",
      "hero.explore": "Explore features",
      "deck.t1": "Notes & Budgets",
      "deck.t2": "Travel Maps",
      "deck.t3": "Spaces",
      "deck.t4": "Private Lock",
      "deck.c1": "Write naturally on the left and watch your clean page update on the right.",
      "deck.c2": "Pin your trips on an interactive 3D globe or clean 2D map, completely offline.",
      "deck.c3": "Keep Personal, Work, and Travel neatly separated with their own colors.",
      "deck.c4": "Protect sensitive folders with a password that only you know.",
      "f1.eyebrow": "Smart notes",
      "f1.title": "Notes that add up for you.",
      "f1.lede": "Plan a monthly budget, adjust a recipe, or track a project. Change a number and your totals and charts update on the spot, without juggling spreadsheets.",
      "f1.p1": "Interactive checklists, tables, and charts",
      "f1.p2": "Automatic totals that update as you type",
      "f1.p3": "Save any note as a clean PDF or image",
      "maps.eyebrow": "Travel maps",
      "maps.title": "Map your trips, even without internet.",
      "maps.lede": "Turn your itinerary into a spinning 3D globe or a clean 2D route map. Attach your trip photos and check every stop on a plane with zero connection.",
      "maps.m.preview": "Preview",
      "maps.m.3d": "3D Globe",
      "maps.m.2d": "2D Map",
      "sp.eyebrow": "Spaces",
      "sp.title": "Separate Spaces for every part of your life.",
      "sp.lede": "Keep Personal, Work, and Travel apart with their own folders and colors. Each Space stays local by default, or syncs with its own Google Drive account.",
      "sp.s1": "Personal",
      "sp.s2": "Work",
      "sp.s3": "Travel",
      "sp.local": "Local only",
      "sp.p1": "One calm home for personal notes, projects, and trips",
      "sp.p2": "Switch Spaces instantly without losing your place",
      "agenda.title": "A calm weekly agenda, right inside your notes.",
      "agenda.lede": "Arrange your week with reusable magnets, tasks, day notes, a resizable side note workspace, and optional Google Calendar sync.",
      "agenda.link": "Explore the Agenda guide",
      "wb.title": "Sketch diagrams on an infinite whiteboard.",
      "wb.lede": "Create standalone boards or embed live diagrams directly inside any note with shapes, connectors, sticky notes, freehand ink, and note cards.",
      "wb.link": "Explore the Whiteboards guide",
      "nmap.title": "See how every note connects on a live graph.",
      "nmap.lede": "Open the interactive Notes Map in a workspace to trace note links, backlinks, folders, and isolated hubs, then jump straight to any note.",
      "nmap.link": "Explore the Notes Map guide",
      "gal.eyebrow": "Files gallery",
      "gal.title": "Every photo, video, and PDF in one gallery.",
      "gal.lede": "Browse every picture, GIF, video clip, voice memo, and document across your notes in one place, and reuse them anytime.",
      "gal.p1": "Filter by photos, videos, GIFs, sounds, or PDFs",
      "gal.p2": "See which notes use each file at a glance",
      "lib.title": "Read and organize your comics offline.",
      "lib.lede": "Browse CBZ, CBR, CB7, CBT, and PDF comics in one full-pane library with an infinite Continue Reading carousel, 3D folders and series stacks, multi-language metadata, semantic recommendations, offline local VO/VF translation, Drive sync, and local Wi-Fi streaming.",
      "lib.link": "Explore the Library guide",
      "priv.eyebrow": "Privacy",
      "priv.title": "Private by default. Lock what matters.",
      "priv.lede": "No account to sign up for, no servers reading your notes. Everything stays on your device, and you can lock any sensitive folder with your own password.",
      "priv.t1.h": "Saved on your device",
      "priv.t1.p": "Works completely offline, with automatic local backups saved whenever you want.",
      "priv.t2.h": "Password-locked folders",
      "priv.t2.p": "Sensitive folders stay locked behind your password until you choose to open them.",
      "priv.t3.h": "Optional Google Drive sync",
      "priv.t3.p": "Keep your computer and phone in sync directly through your own Google Drive.",
      "dev.eyebrow": "Desktop & Phone",
      "dev.title": "Calm on any screen, day or night.",
      "dev.lede": "Enjoy the same clean reading and editing experience across macOS, Windows, Linux, and Android, in Light Paper or Dark Ink.",
      "dev.t.title": "Light & Dark Ink",
      "dev.t.desc": "Warm white paper for daytime, deep Ink for quiet evening focus.",
      "dev.m.title": "Made for desktop and phone",
      "dev.m.desc": "Comfortable side-by-side editing on Mac and Windows, pocket reading on Android, and instant access on the Web.",
      "qa.1.q": "Is Noteelus free?",
      "qa.1.a": "Yes. Noteelus is completely free, with no subscription, no ads, and no account required.",
      "qa.2.q": "Does it work offline?",
      "qa.2.a": "Yes. Your notes, photos, budgets, and travel maps all work without an internet connection.",
      "qa.3.q": "Can I sync between my computer and phone?",
      "qa.3.a": "Yes. If you choose to connect Google Drive, your notes sync directly through your own Drive folder.",
      "qa.4.q": "What if I forget a locked folder's password?",
      "qa.4.a": "You can unlock it with the recovery key shown when you create the lock. Nobody else has access to your private folders.",
      "close.title": "Ready for a calmer notebook?",
      "close.sub": "Free for macOS, Windows, Linux, and Android.",
      "close.cta": "Download Noteelus",
      "foot.note": "A calm, private home for your notes, plans, and trips.",
      "foot.prod": "Product",
      "foot.legal": "Legal & Source",
      "foot.supp": "Support",
      "foot.home": "Home",
      "foot.priv": "Privacy Policy",
      "foot.terms": "Terms of Use",
      "foot.notices": "Third-Party Notices",
      "foot.bug": "Report a bug",
      "dl.tag": "Downloads",
      "dl.h1": "Download Noteelus",
      "dl.sub": "Pick your device below. Free, offline, and no account required.",
      "dl.rec": "Your device:",
      "dl.all": "View all releases on GitHub",
      "dl.guide": "First-launch help",
      "dl.mac.btn": "Download for macOS",
      "dl.win.btn": "Download for Windows",
      "dl.linux.btn": "Download for Linux",
      "dl.and.btn": "Download for Android",
      "dl.mac.desc": "Native app for macOS 12 and later.",
      "dl.win.desc": "Works on Windows 10 and Windows 11.",
      "dl.linux.desc": "Portable AppImage for modern 64-bit Linux distributions (FUSE 3).",
      "dl.and.desc": "Works on Android phones and tablets.",
      "dl.mac.guide": "Open the <code>.pkg</code> installer. If macOS asks for permission, open <b>System Settings → Privacy &amp; Security</b> and click <b>Open Anyway</b>.",
      "dl.win.guide": "Open the <code>.exe</code> installer. If Windows SmartScreen appears, click <b>More info</b> → <b>Run anyway</b>.",
      "dl.linux.guide": "Make the <code>.AppImage</code> file executable (<code>chmod +x Noteelus-*.AppImage</code> or right-click → <b>Properties</b>) and run it.",
      "dl.and.guide": "Tap the downloaded <code>.apk</code> file on your Android device and allow install when asked.",
      "dl.tip": "<b>Already using Noteelus on Mac or Windows?</b> You can also send the Android app straight to your phone from <i>Settings → Install on my phone</i>.",
      "dl.detected": "Detected for your device",
      "dl.other": "Other platforms & architectures",
      "dl.mac.arch": "Apple Silicon (M-series)",
      "dl.mac.intel.arch": "Intel (x86_64)",
      "dl.mac.intel.desc": "Native app for macOS 12 and later.",
      "dl.win.arch": "64-bit (x64)",
      "dl.linux.arch": "64-bit (x86_64)",
      "dl.and.arch": "Universal (APK)",
      "dl.ios.soon": "iPhone & iPad coming soon",
      "dl.soon.badge": "Coming soon",
      "dl.other.os": "Choose your platform below to download Noteelus.",
      "rn.tag": "Updates",
      "rn.h1": "Release Notes",
      "rn.sub": "Recent improvements across desktop and mobile.",
      "rn.jump": "Jump to version",
      "foot.coffee": "Buy me a coffee",
      "close.indie": "Built independently, free forever.",
      "dl.thanks.title": "Download started",
      "dl.thanks.body": "Noteelus is free and built independently. If it helps you, you can thank the developer with a coffee.",
      "dl.thanks.cta": "Buy me a coffee on Ko-fi",
      "com.h1": "Community",
      "com.sub": "Questions, ideas, and bug reports.",
      "com.signin": "Sign in with Google",
      "com.signout": "Sign out",
      "com.signin.hint": "Sign in to post or vote",
      "com.new": "New post",
      "com.team": "Team",
      "com.cat.all": "All",
      "com.cat.question": "Questions",
      "com.cat.idea": "Ideas",
      "com.cat.bug": "Bugs",
      "com.cat.one.question": "Question",
      "com.cat.one.idea": "Idea",
      "com.cat.one.bug": "Bug",
      "com.sort.recent": "Recent",
      "com.sort.votes": "Most voted",
      "com.search.ph": "Search posts...",
      "com.status.open": "Open",
      "com.status.answered": "Answered",
      "com.status.planned": "Planned",
      "com.status.done": "Done",
      "com.status.closed": "Closed",
      "com.badge.pinned": "Pinned",
      "com.badge.locked": "Locked",
      "com.empty": "No posts yet. Start the conversation!",
      "com.empty.filter": "No posts match your filter.",
      "com.loading": "Loading posts...",
      "com.loadmore": "Load more",
      "com.back": "Back to all posts",
      "com.replies.title": "Replies",
      "com.replies.none": "No replies yet. Be the first to answer.",
      "com.reply.ph": "Write a reply...",
      "com.reply.send": "Post reply",
      "com.reply.signin": "Sign in with Google to reply to this thread.",
      "com.reply.locked": "This thread is locked and no longer accepts new replies.",
      "com.form.newTitle": "New post",
      "com.form.editTitle": "Edit post",
      "com.form.category": "Category",
      "com.form.title": "Title",
      "com.form.titlePh": "Short summary of your question, idea, or bug",
      "com.form.platform": "Platform (optional)",
      "com.form.platformNone": "Not specified",
      "com.form.version": "App version (optional)",
      "com.form.versionPh": "e.g. 1.9.10",
      "com.form.body": "Details",
      "com.form.bodyPh": "Describe your question, idea, or steps to reproduce...",
      "com.form.bodyHint": "Plain text, `inline code`, ```code blocks```, and https:// links are supported.",
      "com.form.privacyNote": "Your Google name, avatar, and post will be visible publicly.",
      "com.form.cancel": "Cancel",
      "com.form.publish": "Publish",
      "com.form.save": "Save changes",
      "com.act.edit": "Edit",
      "com.act.delete": "Delete",
      "com.act.pin": "Pin",
      "com.act.unpin": "Unpin",
      "com.act.lock": "Lock",
      "com.act.unlock": "Unlock",
      "com.act.markAnswered": "Mark answered",
      "com.act.reopen": "Reopen",
      "com.act.ban": "Ban user",
      "com.act.upvote": "Upvote",
      "com.act.confirm": "Confirm",
      "com.act.confirmDeleteThread": "Delete this post permanently?",
      "com.act.confirmDeleteReply": "Delete this reply permanently?",
      "com.act.confirmBan": "Ban this user from posting or voting?",
      "com.err.generic": "Something went wrong. Please try again.",
      "com.err.cooldown": "Please wait 20 seconds between posts.",
      "com.err.banned": "Your account is restricted from posting.",
      "com.err.popupBlocked": "Sign-in popup was blocked by your browser. Redirecting...",
      "com.err.notFound": "This post could not be found.",
      "com.err.titleShort": "Title must be between 5 and 140 characters.",
      "com.err.bodyShort": "Details must be between 10 and 4000 characters.",
      "com.setup.title": "Community forum setup in progress",
      "com.setup.body": "The web forum is being connected. In the meantime, you can reach out via GitHub Issues or email.",
      "com.setup.issues": "Open GitHub Issues",
      "com.setup.email": "Email support",
      "com.demo.banner": "Local preview mode: Firebase is not configured yet. Changes stay in memory only (see docs/COMMUNITY_FIREBASE_SETUP.md).",
      "com.stats.admin": "Dashboard",
      "com.stats.downloads": "Downloads",
      "com.stats.latest": "Latest",
      "com.stats.releases": "Releases",
      "com.stats.discussions": "Discussions",
      "com.stats.shipped": "Ideas shipped"
    }
  };

  if (window.__nlDict) {
    for (var preKey in window.__nlDict) {
      if (Object.prototype.hasOwnProperty.call(window.__nlDict, preKey)) {
        dict[preKey] = window.__nlDict[preKey];
      }
    }
  }

  var pendingCallbacks = {};
  var activeTargetLang = null;

  function normalizeLang(tag) {
    if (!tag) return null;
    var n = String(tag).trim().replace(/_/g, "-").toLowerCase();
    if (n === "zh" || n === "zh-cn" || n.indexOf("zh-hans") === 0) return "zh-CN";
    if (n === "pt" || n === "pt-br" || n.indexOf("pt-br-") === 0) return "pt-BR";
    if (n === "ru" || n.indexOf("ru-") === 0) return "ru";
    if (n === "es" || n.indexOf("es-") === 0) return "es";
    if (n === "fr" || n.indexOf("fr-") === 0) return "fr";
    if (n === "tr" || n.indexOf("tr-") === 0) return "tr";
    if (n === "en" || n.indexOf("en-") === 0) return "en";
    return null;
  }

  function detectLang() {
    var guideLang = normalizeLang(document.documentElement.getAttribute("data-guide-lang"));
    if (guideLang && langMeta[guideLang]) return guideLang;
    var q = normalizeLang(new URLSearchParams(window.location.search).get("lang"));
    if (q && langMeta[q]) return q;
    try {
      var saved = normalizeLang(localStorage.getItem("noteelus_lang"));
      if (saved && langMeta[saved]) return saved;
    } catch (_) {}
    var langs = navigator.languages && navigator.languages.length ? navigator.languages : [navigator.language || navigator.userLanguage || "en"];
    for (var i = 0; i < langs.length; i++) {
      var m = normalizeLang(langs[i]);
      if (m && langMeta[m]) return m;
    }
    return "en";
  }

  function onDictLoaded(lang, table) {
    if (table) dict[lang] = table;
    var list = pendingCallbacks[lang];
    delete pendingCallbacks[lang];
    if (list) {
      for (var i = 0; i < list.length; i++) {
        list[i](dict[lang] || dict.en);
      }
    }
  }

  function ensureDict(lang, cb) {
    if (dict[lang]) {
      cb(dict[lang]);
      return;
    }
    if (window.__nlDict && window.__nlDict[lang]) {
      dict[lang] = window.__nlDict[lang];
      cb(dict[lang]);
      return;
    }
    if (!pendingCallbacks[lang]) pendingCallbacks[lang] = [];
    pendingCallbacks[lang].push(cb);
    var existing = document.querySelector('script[data-i18n-bundle="' + lang + '"]');
    if (!existing) {
      var s = document.createElement("script");
      s.src = "/assets/i18n/" + lang + ".js?v=" + BUNDLE_VER;
      s.async = true;
      s.setAttribute("data-i18n-bundle", lang);
      s.onerror = function () { onDictLoaded(lang, dict.en); };
      document.head.appendChild(s);
    } else {
      existing.addEventListener("error", function () { onDictLoaded(lang, dict.en); }, { once: true });
    }
  }

  function refreshLangMenu(lang) {
    var meta = langMeta[lang] || langMeta.en;
    document.querySelectorAll("[data-lang-full]").forEach(function (el) {
      if (el.textContent !== meta.full) el.textContent = meta.full;
    });
    document.querySelectorAll("[data-lang-short]").forEach(function (el) {
      if (el.textContent !== meta.short) el.textContent = meta.short;
    });
    document.querySelectorAll("[data-lang-opt]").forEach(function (opt) {
      opt.setAttribute("aria-selected", opt.getAttribute("data-lang-opt") === lang ? "true" : "false");
    });
  }

  function refreshThemeLabel(lang) {
    var d = dict[lang] || dict.en;
    var isDark = document.documentElement.getAttribute("data-theme") === "dark";
    var nextTxt = isDark ? d["theme.light"] : d["theme.dark"];
    document.querySelectorAll("[data-theme-toggle]").forEach(function (btn) {
      btn.setAttribute("aria-label", nextTxt);
      btn.setAttribute("title", nextTxt);
      var lbl = btn.querySelector("[data-theme-label]");
      if (lbl) lbl.textContent = nextTxt;
    });
  }

  function applyDomTranslations(l, d) {
    document.querySelectorAll("[data-i18n]").forEach(function (el) {
      var k = el.getAttribute("data-i18n");
      if (d[k] !== undefined && el.textContent !== d[k]) el.textContent = d[k];
    });
    document.querySelectorAll("[data-i18n-html]").forEach(function (el) {
      var k = el.getAttribute("data-i18n-html");
      if (d[k] !== undefined && el.innerHTML !== d[k]) el.innerHTML = d[k];
    });
    document.querySelectorAll("[data-i18n-aria]").forEach(function (el) {
      var k = el.getAttribute("data-i18n-aria");
      if (d[k] !== undefined) {
        el.setAttribute("aria-label", d[k]);
        el.setAttribute("title", d[k]);
      }
    });
    document.querySelectorAll("[data-i18n-placeholder]").forEach(function (el) {
      var k = el.getAttribute("data-i18n-placeholder");
      if (d[k] !== undefined) el.setAttribute("placeholder", d[k]);
    });
    refreshLangMenu(l);
    refreshThemeLabel(l);
    if (!document.documentElement.hasAttribute("data-guide-lang")) {
      var targetGuideHome = guideHomePath(l);
      document.querySelectorAll("a[href]").forEach(function (a) {
        var href = a.getAttribute("href");
        var m = href && href.match(/^\/guide\/(?:(?:zh-cn|ru|es|pt-br|fr|tr)\/)?(.*)$/);
        if (m) {
          var nextHref = targetGuideHome + m[1];
          if (href !== nextHref) a.setAttribute("href", nextHref);
        }
      });
    }
    try {
      document.dispatchEvent(new CustomEvent("noteelus:langchange", { detail: { lang: l } }));
    } catch (_) {}
  }

  function setLang(lang, persist) {
    var norm = normalizeLang(lang) || "en";
    var l = langMeta[norm] ? norm : "en";
    activeTargetLang = l;
    document.documentElement.lang = l;
    if (persist) {
      try { localStorage.setItem("noteelus_lang", l); } catch (_) {}
    }
    refreshLangMenu(l);
    ensureDict(l, function (d) {
      if (activeTargetLang !== l) return;
      applyDomTranslations(l, d);
    });
  }

  window.NoteelusI18n = { dict: dict, setLang: setLang, onDictLoaded: onDictLoaded };

  var isGuidePage = document.documentElement.hasAttribute("data-guide-lang");
  var initialHtmlLang = normalizeLang(document.documentElement.getAttribute("data-initial-lang") || document.documentElement.lang) || "en";
  var current = detectLang();
  document.documentElement.lang = current;

  function bootI18n() {
    if (isGuidePage) {
      // Guide pages (including topbar & footer) are pre-rendered in their target language at build time.
      refreshLangMenu(current);
      return;
    }
    if (current === "en" && initialHtmlLang === "en") {
      // HTML is already English: skip redundant text/innerHTML mutations so LCP text nodes stay untouched.
      refreshLangMenu("en");
      refreshThemeLabel("en");
      return;
    }
    setLang(current, false);
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", onReady);
  } else {
    onReady();
  }

  function onReady() {
    bootI18n();

    document.querySelectorAll("[data-lang-menu]").forEach(function (menu) {
      var trigger = menu.querySelector("[data-lang-trigger]");
      var popover = menu.querySelector("[data-lang-popover]");
      if (!trigger || !popover) return;
      var opts = Array.prototype.slice.call(popover.querySelectorAll("[data-lang-opt]"));

      function closeMenu(restoreFocus) {
        if (popover.hidden) return;
        popover.hidden = true;
        trigger.setAttribute("aria-expanded", "false");
        if (restoreFocus) trigger.focus();
      }

      trigger.addEventListener("click", function (e) {
        e.stopPropagation();
        var opening = popover.hidden;
        popover.hidden = !opening;
        trigger.setAttribute("aria-expanded", opening ? "true" : "false");
      });

      opts.forEach(function (opt, idx) {
        opt.addEventListener("click", function () {
          var chosen = opt.getAttribute("data-lang-opt");
          if (isGuidePage) {
            var norm = normalizeLang(chosen) || "en";
            try { localStorage.setItem("noteelus_lang", norm); } catch (_) {}
            var slug = document.documentElement.getAttribute("data-guide-slug") || "";
            var targetPath = guideHomePath(norm) + (slug ? slug + "/" : "");
            closeMenu(false);
            if (window.location.pathname !== targetPath) {
              window.location.href = targetPath + (window.location.hash || "");
            }
            return;
          }
          setLang(chosen, true);
          closeMenu(true);
        });
        opt.addEventListener("keydown", function (e) {
          if (e.key === "ArrowDown") {
            e.preventDefault();
            opts[(idx + 1) % opts.length].focus();
          } else if (e.key === "ArrowUp") {
            e.preventDefault();
            opts[(idx - 1 + opts.length) % opts.length].focus();
          } else if (e.key === "Escape") {
            e.preventDefault();
            closeMenu(true);
          }
        });
      });

      document.addEventListener("click", function (e) {
        if (!menu.contains(e.target)) closeMenu(false);
      });
      document.addEventListener("keydown", function (e) {
        if (e.key === "Escape") closeMenu(true);
      });
    });
  }
})();
