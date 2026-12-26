/* Noteelus site behaviors: Light/Dark theme + adaptive media, map view switcher, lazy clips, OS release loader. */
(function () {
  var REPO = "Noteelus/noteelus.github.io";
  var FALLBACK_RELEASES = "https://github.com/" + REPO + "/releases/latest";
  var reduceMotion = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  var supportsWebm = (function () {
    try {
      var testVid = document.createElement("video");
      return !!(testVid.canPlayType && testVid.canPlayType('video/webm; codecs="vp9"'));
    } catch (_) {
      return false;
    }
  })();

  function detectSystemTheme() {
    return window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light";
  }

  // Video bytes wait for the window load event so they never compete with the LCP poster,
  // CSS, or above-the-fold images. Posters are attached lazily too (except the hero's).
  var pageLoaded = document.readyState === "complete";

  // Videos marked data-small ship 720 px variants (name-720.ext) for phones and narrow columns.
  function wantsSmall(v) {
    if (!v.hasAttribute("data-small")) return false;
    if (v.dataset.small) return v.dataset.small === "1";
    var small;
    if (v.hasAttribute("data-eager-video") && typeof window.__nlHeroSmall === "boolean") {
      small = window.__nlHeroSmall; // same decision as the <head> poster preload
    } else {
      var w = v.clientWidth || (v.parentNode && v.parentNode.clientWidth) || window.innerWidth;
      small = w * Math.min(window.devicePixelRatio || 1, 2) <= 800;
    }
    v.dataset.small = small ? "1" : "0";
    return small;
  }

  function sized(v, url) {
    return url && wantsSmall(v) ? url.replace(/(\.[a-z0-9]+)(\?[^#]*)?$/i, "-720$1$2") : url;
  }

  function resolveVideoSrc(v, isDark) {
    if (supportsWebm) {
      var webm = isDark ? v.getAttribute("data-webm-dark") : v.getAttribute("data-webm-light");
      if (webm) return sized(v, webm);
    }
    return sized(v, isDark ? v.getAttribute("data-src-dark") : v.getAttribute("data-src-light"));
  }

  function setPoster(v, url) {
    if (url && v.getAttribute("poster") !== url) {
      v.setAttribute("poster", url);
      v.style.backgroundImage = "url(" + url + ")";
    }
  }

  function hydrateVideo(v) {
    if (!v.dataset) return;
    if (v.dataset.pendingPoster) {
      setPoster(v, v.dataset.pendingPoster);
      delete v.dataset.pendingPoster;
    }
    if (!pageLoaded) return;
    var pending = v.dataset.pendingSrc;
    if (pending) {
      if (v.getAttribute("src") !== pending) {
        v.setAttribute("src", pending);
        v.load();
      }
      delete v.dataset.pendingSrc;
    }
  }

  function syncThemeVideos(theme) {
    var isDark = theme === "dark";
    document.querySelectorAll("video[data-src-light][data-src-dark]").forEach(function (v) {
      var targetSrc = resolveVideoSrc(v, isDark);
      var targetPoster = sized(v, isDark ? v.getAttribute("data-poster-dark") : v.getAttribute("data-poster-light"));
      var currentSrc = v.getAttribute("src");
      var rect = v.getBoundingClientRect();
      var nearViewport = rect.height > 0 && rect.top < window.innerHeight * 1.35 && rect.bottom > -window.innerHeight * 0.35;
      var visible = nearViewport && !v.closest("[hidden]");
      if (targetPoster) {
        if (v.hasAttribute("poster") || v.hasAttribute("data-eager-video") || visible) {
          setPoster(v, targetPoster);
          delete v.dataset.pendingPoster;
        } else {
          v.dataset.pendingPoster = targetPoster;
        }
      }
      if (!targetSrc) return;
      var shouldLoadNow = Boolean(currentSrc) || (pageLoaded && (v.hasAttribute("data-eager-video") || visible));
      if (!shouldLoadNow) {
        if (v.dataset) v.dataset.pendingSrc = targetSrc;
        return;
      }
      if (v.dataset) delete v.dataset.pendingSrc;
      if (currentSrc !== targetSrc) {
        var wasPlaying = !v.paused;
        v.setAttribute("src", targetSrc);
        v.load();
        if (!reduceMotion && !v.closest("[hidden]") && (wasPlaying || nearViewport)) {
          var p = v.play();
          if (p && p.catch) p.catch(function () {});
        }
      }
    });
  }

  function applyTheme(theme, persist) {
    var root = document.documentElement;
    if (theme === "dark") root.setAttribute("data-theme", "dark");
    else root.removeAttribute("data-theme");
    if (persist) {
      try { localStorage.setItem("noteelus_theme", theme); } catch (_) {}
    }
    var lang = root.lang || "en";
    var i18nDicts = window.NoteelusI18n && window.NoteelusI18n.dict;
    var exactDict = i18nDicts && i18nDicts[lang];
    var fallbackDict = i18nDicts && i18nDicts.en;
    document.querySelectorAll("[data-theme-toggle]").forEach(function (btn) {
      btn.setAttribute("aria-pressed", theme === "dark" ? "true" : "false");
      var attrLbl = btn.getAttribute(theme === "dark" ? "data-label-light" : "data-label-dark");
      var d = exactDict || (!attrLbl && fallbackDict) || null;
      var nextTxt = d ? (theme === "dark" ? d["theme.light"] : d["theme.dark"]) : (attrLbl || (theme === "dark" ? "Light" : "Dark"));
      btn.setAttribute("aria-label", nextTxt);
      btn.setAttribute("title", nextTxt);
      var lbl = btn.querySelector("[data-theme-label]");
      if (lbl) lbl.textContent = nextTxt;
    });
    syncThemeVideos(theme);
  }

  var initialTheme = detectSystemTheme();
  try {
    var savedTheme = localStorage.getItem("noteelus_theme");
    if (savedTheme === "dark" || savedTheme === "light") initialTheme = savedTheme;
  } catch (_) {}
  applyTheme(initialTheme, false);

  if (!pageLoaded) {
    window.addEventListener("load", function () {
      pageLoaded = true;
      syncThemeVideos(document.documentElement.getAttribute("data-theme") === "dark" ? "dark" : "light");
    });
  }

  if (window.matchMedia) {
    var mq = window.matchMedia("(prefers-color-scheme: dark)");
    var onOsTheme = function (e) {
      var saved = null;
      try { saved = localStorage.getItem("noteelus_theme"); } catch (_) {}
      if (saved !== "dark" && saved !== "light") {
        applyTheme(e.matches ? "dark" : "light", false);
      }
    };
    if (mq.addEventListener) mq.addEventListener("change", onOsTheme);
  }

  document.addEventListener("DOMContentLoaded", function () {
    applyTheme(document.documentElement.getAttribute("data-theme") === "dark" ? "dark" : "light", false);

    document.querySelectorAll("[data-theme-toggle]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        var next = document.documentElement.getAttribute("data-theme") === "dark" ? "light" : "dark";
        applyTheme(next, true);
      });
    });

    // Travel Maps View Switcher (Preview / 3D / 2D)
    var mapBtns = document.querySelectorAll("[data-map-mode]");
    var mapViews = document.querySelectorAll("[data-map-view]");
    mapBtns.forEach(function (btn) {
      btn.addEventListener("click", function () {
        var mode = btn.getAttribute("data-map-mode");
        mapBtns.forEach(function (b) { b.setAttribute("aria-selected", b === btn ? "true" : "false"); });
        mapViews.forEach(function (v) {
          var active = v.getAttribute("data-map-view") === mode;
          v.hidden = !active;
          var vid = v.querySelector("video");
          if (vid) {
            if (active && !reduceMotion) {
              pageLoaded = true; // explicit user request: load right away
              hydrateVideo(vid);
              if (!vid.getAttribute("src")) syncThemeVideos(document.documentElement.getAttribute("data-theme") === "dark" ? "dark" : "light");
              var p = vid.play();
              if (p && p.catch) p.catch(function () {});
            } else {
              vid.pause();
            }
          }
        });
      });
    });

    // Lazy Video Playback via IntersectionObserver
    var videos = document.querySelectorAll("video");
    videos.forEach(function (v) {
      if (v.poster) v.style.backgroundImage = "url(" + v.poster + ")";
    });
    if ("IntersectionObserver" in window && videos.length) {
      var io = new IntersectionObserver(function (entries) {
        entries.forEach(function (e) {
          var v = e.target;
          var insideHidden = v.closest("[hidden]");
          if (e.isIntersecting && !insideHidden) {
            if (v.dataset && v.dataset.pendingPoster) {
              setPoster(v, v.dataset.pendingPoster);
              delete v.dataset.pendingPoster;
            }
            if (reduceMotion) return;
            hydrateVideo(v);
            if (!v.getAttribute("src")) return;
            var p = v.play();
            if (p && p.catch) p.catch(function () {});
          } else if (!reduceMotion) {
            v.pause();
          }
        });
      }, { rootMargin: "35% 0px" });
      videos.forEach(function (v) { io.observe(v); });
    }

    // Release Notes Version Jump Dropdown (/release-notes/)
    document.querySelectorAll("[data-version-menu]").forEach(function (menu) {
      var trigger = menu.querySelector("[data-version-trigger]");
      var popover = menu.querySelector("[data-version-popover]");
      var currentLabel = menu.querySelector("[data-version-current]");
      if (!trigger || !popover || !currentLabel) return;
      var opts = Array.prototype.slice.call(popover.querySelectorAll("[data-version-opt]"));
      if (!opts.length) return;

      function selectVersion(ver) {
        var matched = null;
        opts.forEach(function (opt) {
          var isMatch = opt.getAttribute("data-version-opt") === ver;
          opt.setAttribute("aria-selected", isMatch ? "true" : "false");
          if (isMatch) matched = opt;
        });
        if (matched) currentLabel.textContent = ver;
        return matched;
      }

      function syncFromHash() {
        var hash = (window.location.hash || "").replace(/^#/, "");
        if (hash) selectVersion(hash);
      }

      function openMenu(focusTarget) {
        if (popover.hidden) {
          popover.hidden = false;
          trigger.setAttribute("aria-expanded", "true");
        }
        var selected = popover.querySelector('[aria-selected="true"]') || opts[0];
        if (selected && selected.scrollIntoView) {
          selected.scrollIntoView({ block: "nearest" });
        }
        if (focusTarget) focusTarget.focus();
      }

      function closeMenu(restoreFocus) {
        if (popover.hidden) return;
        popover.hidden = true;
        trigger.setAttribute("aria-expanded", "false");
        if (restoreFocus) trigger.focus();
      }

      trigger.addEventListener("click", function (e) {
        e.stopPropagation();
        if (popover.hidden) openMenu(null);
        else closeMenu(false);
      });

      trigger.addEventListener("keydown", function (e) {
        if (e.key === "ArrowDown" || e.key === "ArrowUp") {
          e.preventDefault();
          var selected = popover.querySelector('[aria-selected="true"]');
          var fallback = e.key === "ArrowUp" ? opts[opts.length - 1] : opts[0];
          openMenu(selected || fallback);
        }
      });

      opts.forEach(function (opt, idx) {
        opt.addEventListener("click", function (e) {
          e.preventDefault();
          var ver = opt.getAttribute("data-version-opt");
          var href = opt.getAttribute("href");
          selectVersion(ver);
          closeMenu(false);
          var target = ver ? document.getElementById(ver) : null;
          if (target && target.scrollIntoView) {
            target.scrollIntoView({ behavior: reduceMotion ? "auto" : "smooth", block: "start" });
          }
          if (href) {
            if (window.history && window.history.replaceState) {
              window.history.replaceState(null, "", href);
            } else {
              window.location.hash = href;
            }
          }
        });

        opt.addEventListener("keydown", function (e) {
          if (e.key === "ArrowDown") {
            e.preventDefault();
            opts[(idx + 1) % opts.length].focus();
          } else if (e.key === "ArrowUp") {
            e.preventDefault();
            opts[(idx - 1 + opts.length) % opts.length].focus();
          } else if (e.key === "Home") {
            e.preventDefault();
            opts[0].focus();
          } else if (e.key === "End") {
            e.preventDefault();
            opts[opts.length - 1].focus();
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
      window.addEventListener("hashchange", syncFromHash);
      syncFromHash();
    });

    // Platform + Architecture Auto-Detection & GitHub Releases Loader (/download/)
    var detected = detectPlatformAndArch();
    var seeded = window.__nlRelease || null;
    var releaseState = {
      tag: seeded && seeded.version ? "v" + seeded.version : null,
      assets: seeded && seeded.assets ? {
        mac: seeded.assets["mac-apple-silicon"] || null,
        "mac-intel": seeded.assets["mac-intel"] || null,
        win: seeded.assets.windows || null,
        linux: seeded.assets["linux-x64"] || null,
        android: seeded.assets.android || null
      } : null
    };

    function currentDict() {
      var lang = document.documentElement.lang || "en";
      var i18n = window.NoteelusI18n && window.NoteelusI18n.dict;
      return (i18n && (i18n[lang] || i18n.en)) || null;
    }

    function detectPlatformAndArch() {
      var uad = navigator.userAgentData;
      var uadPlat = (uad && uad.platform ? uad.platform : "").toLowerCase();
      var ua = (navigator.userAgent || "").toLowerCase();
      var plat = (navigator.platform || "").toLowerCase();
      var os = "other";

      if (/iphone|ipad|ipod/.test(ua) || (/mac/.test(plat) && navigator.maxTouchPoints > 1)) {
        os = "ios";
      } else if (uadPlat === "android" || /android/.test(ua)) {
        os = "android";
      } else if (uadPlat === "windows" || /win/.test(ua) || /win/.test(plat)) {
        os = "win";
      } else if (uadPlat === "macos" || /mac/.test(ua) || /mac/.test(plat)) {
        os = "mac";
      } else if (uadPlat === "linux" || /linux/.test(ua) || /linux/.test(plat)) {
        os = "linux";
      }

      var arch = os === "mac" ? "arm64" : (os === "win" || os === "linux") ? "x64" : os === "android" ? "universal" : "";
      if (os === "mac") {
        try {
          var c = document.createElement("canvas");
          var gl = c.getContext("webgl") || c.getContext("experimental-webgl");
          if (gl) {
            var ext = gl.getExtension("WEBGL_debug_renderer_info");
            var rnd = ext ? String(gl.getParameter(ext.UNMASKED_RENDERER_WEBGL) || "").toLowerCase() : "";
            if ((/\bintel\b/.test(rnd) || /\bamd\b/.test(rnd)) && rnd.indexOf("apple") === -1) {
              arch = "x64";
            }
          }
        } catch (_) {}
      }
      return { os: os, arch: arch };
    }

    function formatBytes(bytes) {
      if (!bytes || isNaN(bytes)) return "";
      var mb = Math.round(bytes / (1024 * 1024));
      return mb > 0 ? mb + " MB" : Math.max(1, Math.round(bytes / 1024)) + " KB";
    }

    function renderDownloadUi(fromInit) {
      var d = currentDict();
      var os = detected.os;
      var platformKey = (os === "mac" && detected.arch === "x64") ? "mac-intel" : os;
      var supported = os === "mac" || os === "win" || os === "linux" || os === "android";
      var metaMap = {
        mac: { arch: "dl.mac.arch", desc: "dl.mac.desc", btn: "dl.mac.btn", guide: "dl.mac.guide" },
        "mac-intel": { arch: "dl.mac.intel.arch", desc: "dl.mac.intel.desc", btn: "dl.mac.btn", guide: "dl.mac.guide" },
        win: { arch: "dl.win.arch", desc: "dl.win.desc", btn: "dl.win.btn", guide: "dl.win.guide" },
        linux: { arch: "dl.linux.arch", desc: "dl.linux.desc", btn: "dl.linux.btn", guide: "dl.linux.guide" },
        android: { arch: "dl.and.arch", desc: "dl.and.desc", btn: "dl.and.btn", guide: "dl.and.guide" }
      };
      var meta = metaMap[platformKey];
      var titles = { mac: "macOS", win: "Windows", linux: "Linux", android: "Android", ios: "iPhone & iPad", other: "Noteelus" };
      var assets = releaseState.assets;
      var activeAsset = supported && assets ? assets[platformKey] : null;

      // /download/ page single-focus card + subtle platform/arch picker
      var primaryCard = document.getElementById("dl-primary-card");
      if (!primaryCard) return;

      var verBadge = document.getElementById("release-version");
      if (verBadge && releaseState.tag) {
        verBadge.textContent = releaseState.tag;
        verBadge.hidden = false;
      }

      var pillEl = document.getElementById("dl-detected-pill");
      var titleEl = document.getElementById("detected-os-title");
      var archEl = document.getElementById("detected-os-arch");
      var descEl = document.getElementById("detected-os-desc");
      var ctaEl = document.getElementById("os-primary-cta");
      var fileMetaEl = document.getElementById("detected-file-meta");
      var guideWrap = document.getElementById("detected-guide-wrap");
      var guideEl = document.getElementById("detected-os-guide");

      if (titleEl) titleEl.textContent = titles[os] || "Noteelus";

      if (supported && meta) {
        if (pillEl) {
          pillEl.hidden = false;
          if (d && d["dl.detected"]) pillEl.textContent = d["dl.detected"];
        }
        if (archEl) {
          archEl.hidden = false;
          if (d && d[meta.arch]) archEl.textContent = d[meta.arch];
        }
        if (descEl && d && d[meta.desc]) descEl.textContent = d[meta.desc];
        if (ctaEl) {
          ctaEl.hidden = false;
          if (d && d[meta.btn]) ctaEl.textContent = d[meta.btn];
          ctaEl.href = activeAsset && activeAsset.url ? activeAsset.url : FALLBACK_RELEASES;
        }
        if (fileMetaEl) {
          fileMetaEl.hidden = false;
          if (activeAsset && activeAsset.name) {
            var sz = formatBytes(activeAsset.size);
            fileMetaEl.textContent = sz ? activeAsset.name + " · " + sz : activeAsset.name;
            fileMetaEl.classList.remove("is-empty");
          } else {
            fileMetaEl.textContent = "\u00a0";
            fileMetaEl.classList.add("is-empty");
          }
        }
        if (guideEl && d && d[meta.guide]) guideEl.innerHTML = d[meta.guide];
        if (guideWrap) guideWrap.hidden = false;
      } else {
        if (pillEl) pillEl.hidden = os !== "ios";
        if (archEl) {
          archEl.hidden = os !== "ios";
          if (os === "ios") archEl.textContent = "iOS";
        }
        if (descEl && d) {
          if (os === "ios") descEl.textContent = d["dl.ios.soon"];
          else descEl.textContent = d["dl.other.os"];
        }
        if (ctaEl) ctaEl.hidden = true;
        if (fileMetaEl) fileMetaEl.hidden = true;
        if (guideWrap) guideWrap.hidden = true;
      }

      document.querySelectorAll("[data-os-row]").forEach(function (row) {
        var rowOs = row.getAttribute("data-os-row");
        row.classList.toggle("is-current", supported && rowOs === platformKey);
      });

      ["mac", "mac-intel", "win", "linux", "android"].forEach(function (p) {
        var asset = assets ? assets[p] : null;
        var a = document.getElementById("dl-" + p);
        if (a) a.href = asset && asset.url ? asset.url : FALLBACK_RELEASES;
        var s = document.getElementById("size-" + p);
        if (s) {
          var txt = asset ? formatBytes(asset.size) : "";
          s.hidden = false;
          s.textContent = txt || "\u00a0";
          s.classList.toggle("is-empty", !txt);
        }
      });
    }

    if (document.getElementById("dl-primary-card")) {
      renderDownloadUi(true);
      document.addEventListener("noteelus:langchange", function () { renderDownloadUi(false); });

      var thanksEl = document.getElementById("dl-thanks");
      var thanksClose = document.getElementById("dl-thanks-close");
      if (thanksEl) {
        document.querySelectorAll("[data-dl-trigger]").forEach(function (trigger) {
          trigger.addEventListener("click", function () {
            if (typeof window.__nlTrackDl === "function") {
              window.__nlTrackDl(trigger, detected);
            }
            thanksEl.hidden = false;
            var rect = thanksEl.getBoundingClientRect();
            if (rect.top < 72 || rect.bottom > window.innerHeight) {
              thanksEl.scrollIntoView({ behavior: reduceMotion ? "auto" : "smooth", block: "nearest" });
            }
          });
        });
        if (thanksClose) {
          thanksClose.addEventListener("click", function () {
            thanksEl.hidden = true;
          });
        }
      }

      if (navigator.userAgentData && navigator.userAgentData.getHighEntropyValues) {
        navigator.userAgentData.getHighEntropyValues(["architecture", "bitness"]).then(function (hints) {
          var a = (hints && hints.architecture ? hints.architecture : "").toLowerCase();
          if (detected.os === "mac" && a === "x86") {
            detected.arch = "x64";
            renderDownloadUi(true);
          } else if (detected.os === "win" && a === "arm") {
            detected.arch = "arm64";
            renderDownloadUi(false);
          }
        }).catch(function () {});
      }

      function loadFromGitHubApi() {
        return fetch("https://api.github.com/repos/" + REPO + "/releases/latest", { headers: { Accept: "application/vnd.github+json" } })
          .then(function (r) { return r.ok ? r.json() : null; })
          .then(function (rel) {
            if (!rel || !Array.isArray(rel.assets) || !rel.assets.length) return;
            var macAsset = rel.assets.find(function (a) { return /mac.*(apple-silicon|arm64).*\.pkg$/i.test(a.name); }) ||
              rel.assets.find(function (a) { return /mac.*\.pkg$/i.test(a.name) && !/(intel|x86_64|x64)/i.test(a.name); });
            var macIntelAsset = rel.assets.find(function (a) { return /mac.*(intel|x86_64|x64).*\.pkg$/i.test(a.name); });
            var winAsset = rel.assets.find(function (a) { return /windows.*\.exe$/i.test(a.name); });
            var linuxAsset = rel.assets.find(function (a) { return /linux.*(x86_64|amd64|x64).*\.AppImage$/i.test(a.name); });
            var andAsset = rel.assets.find(function (a) { return /android.*\.apk$/i.test(a.name); });
            releaseState.tag = rel.tag_name || null;
            releaseState.assets = {
              mac: macAsset ? { url: macAsset.browser_download_url, name: macAsset.name, size: macAsset.size } : null,
              "mac-intel": macIntelAsset ? { url: macIntelAsset.browser_download_url, name: macIntelAsset.name, size: macIntelAsset.size } : null,
              win: winAsset ? { url: winAsset.browser_download_url, name: winAsset.name, size: winAsset.size } : null,
              linux: linuxAsset ? { url: linuxAsset.browser_download_url, name: linuxAsset.name, size: linuxAsset.size } : null,
              android: andAsset ? { url: andAsset.browser_download_url, name: andAsset.name, size: andAsset.size } : null
            };
            renderDownloadUi(false);
          });
      }

      fetch("/update.json", { headers: { Accept: "application/json" } })
        .then(function (r) { return r.ok ? r.json() : null; })
        .then(function (manifest) {
          if (!manifest || !manifest.version || !manifest.assets) {
            return loadFromGitHubApi();
          }
          var a = manifest.assets;
          var mac = a["mac-apple-silicon"];
          var macIntel = a["mac-intel"];
          var win = a.windows;
          var linux = a["linux-x64"];
          var and = a.android;
          var hasAnySize = [mac, macIntel, win, linux, and].some(function (item) { return item && item.size; });
          releaseState.tag = "v" + manifest.version;
          releaseState.assets = {
            mac: mac ? { url: mac.url, name: mac.name, size: mac.size } : null,
            "mac-intel": macIntel ? { url: macIntel.url, name: macIntel.name, size: macIntel.size } : null,
            win: win ? { url: win.url, name: win.name, size: win.size } : null,
            linux: linux ? { url: linux.url, name: linux.name, size: linux.size } : null,
            android: and ? { url: and.url, name: and.name, size: and.size } : null
          };
          renderDownloadUi(false);
          if (!hasAnySize) {
            return loadFromGitHubApi();
          }
        })
        .catch(function () {
          loadFromGitHubApi().catch(function () {});
        });
    }

    // Frugal cookie-free aggregate counters (zero cookies, zero IP, zero user ID).
    // Writes anonymous +1 increments to Firestore siteDaily/YYYY-MM-DD.
    (function initFrugalCounters() {
      var host = (window.location.hostname || "").toLowerCase();
      var path = window.location.pathname || "/";
      var ua = navigator.userAgent || "";
      var IGNORE_KEY = "noteelus_ignore_me_v1";

      function lsGet(k) {
        try { return window.localStorage.getItem(k); } catch (_) { return null; }
      }
      function lsSet(k, v) {
        try { window.localStorage.setItem(k, v); } catch (_) {}
      }
      function lsRemove(k) {
        try { window.localStorage.removeItem(k); } catch (_) {}
      }
      function ssGet(k) {
        try { return window.sessionStorage.getItem(k); } catch (_) { return null; }
      }
      function ssSet(k, v) {
        try { window.sessionStorage.setItem(k, v); } catch (_) {}
      }

      try {
        var topQs = new URLSearchParams(window.location.search || "");
        var nt = topQs.get("notrack");
        if (nt === "1") lsSet(IGNORE_KEY, "1");
        else if (nt === "0") lsRemove(IGNORE_KEY);
      } catch (_) {}

      window.__nlTrackDl = function () {};

      if (
        !host ||
        host === "localhost" ||
        host === "127.0.0.1" ||
        window.location.protocol === "file:" ||
        path.indexOf("/stats") === 0 ||
        path.indexOf("/dashboard") === 0 ||
        lsGet(IGNORE_KEY) === "1" ||
        navigator.webdriver === true ||
        /bot|crawl|spider|slurp|lighthouse|headless|preview/i.test(ua)
      ) {
        return;
      }

      var FS_PROJECT = "noteelus-community";
      var COMMIT_URL = "https://firestore.googleapis.com/v1/projects/" + FS_PROJECT + "/databases/(default)/documents:commit";
      var todayUtc = new Date().toISOString().slice(0, 10);
      var DOC_NAME = "projects/" + FS_PROJECT + "/databases/(default)/documents/siteDaily/" + todayUtc;

      function cleanKey(s, maxLen) {
        var out = String(s || "").toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_+|_+$/g, "");
        return out.slice(0, maxLen || 26) || "other";
      }

      function normalizeRef(rawRef) {
        var h = String(rawRef || "").toLowerCase().replace(/^www\./, "");
        if (!h || h === "noteelus.github.io") return "direct";
        if (/(^|\.)google\./.test(h)) return "google";
        if (/(^|\.)bing\./.test(h)) return "bing";
        if (/duckduckgo\./.test(h)) return "duckduckgo";
        if (/ecosia\./.test(h)) return "ecosia";
        if (/yandex\./.test(h)) return "yandex";
        if (/baidu\./.test(h)) return "baidu";
        if (/yahoo\./.test(h)) return "yahoo";
        if (/reddit\.com$|redd\.it$/.test(h)) return "reddit";
        if (/news\.ycombinator\.com$/.test(h)) return "hackernews";
        if (/(^|\.)github\.com$/.test(h)) return "github";
        if (/youtube\.com$|youtu\.be$/.test(h)) return "youtube";
        if (/^(twitter|x)\.com$|^t\.co$/.test(h)) return "x";
        if (/producthunt\.com$/.test(h)) return "producthunt";
        if (/alternativeto\.net$/.test(h)) return "alternativeto";
        if (/ko-fi\.com$/.test(h)) return "kofi";
        if (/linkedin\.com$|lnkd\.in$/.test(h)) return "linkedin";
        if (/bsky\.app$/.test(h)) return "bluesky";
        if (/mastodon\./.test(h)) return "mastodon";
        if (/lemmy\./.test(h)) return "lemmy";
        if (/facebook\.com$|fb\.com$/.test(h)) return "facebook";
        if (/instagram\.com$/.test(h)) return "instagram";
        if (/discord\.(com|gg)$/.test(h)) return "discord";
        return cleanKey(h.replace(/\.(com|org|net|io|co|fr|de|es|it|br|ru|tr|cn)$/, ""), 24);
      }

      function detectLanding(p) {
        var norm = (p || "/").toLowerCase();
        if (norm === "/" || norm === "/index.html") return "home";
        if (norm.indexOf("/download") === 0) return "download";
        if (norm.indexOf("/guide") === 0) return "guide";
        if (norm.indexOf("/community") === 0) return "community";
        if (norm.indexOf("/release-notes") === 0) return "release_notes";
        if (norm.indexOf("/compare/obsidian") === 0) return "compare_obsidian";
        if (norm.indexOf("/compare/notion") === 0) return "compare_notion";
        if (norm.indexOf("/compare/password") === 0) return "compare_vault";
        if (norm.indexOf("/compare/offline-travel") === 0) return "compare_travel";
        if (norm.indexOf("/compare/math-charts") === 0) return "compare_math";
        if (norm.indexOf("/fr/") === 0 || norm === "/fr") return "fr";
        return "other";
      }

      var TZ_CC = {
        "Europe/Paris":"FR","Europe/Monaco":"FR","Europe/Brussels":"BE","Europe/Luxembourg":"LU",
        "Europe/Zurich":"CH","Europe/Geneva":"CH","Europe/London":"GB","Europe/Belfast":"GB",
        "Europe/Dublin":"IE","Europe/Berlin":"DE","Europe/Busingen":"DE","Europe/Vienna":"AT",
        "Europe/Amsterdam":"NL","Europe/Madrid":"ES","Atlantic/Canary":"ES","Europe/Ceuta":"ES",
        "Europe/Lisbon":"PT","Atlantic/Azores":"PT","Atlantic/Madeira":"PT","Europe/Rome":"IT",
        "Europe/Vatican":"IT","Europe/San_Marino":"IT","Europe/Stockholm":"SE","Europe/Oslo":"NO",
        "Europe/Copenhagen":"DK","Europe/Helsinki":"FI","Europe/Warsaw":"PL","Europe/Prague":"CZ",
        "Europe/Bratislava":"SK","Europe/Budapest":"HU","Europe/Bucharest":"RO","Europe/Sofia":"BG",
        "Europe/Athens":"GR","Europe/Zagreb":"HR","Europe/Ljubljana":"SI","Europe/Belgrade":"RS",
        "Europe/Kiev":"UA","Europe/Kyiv":"UA","Europe/Minsk":"BY","Europe/Chisinau":"MD",
        "Europe/Vilnius":"LT","Europe/Riga":"LV","Europe/Tallinn":"EE","Europe/Reykjavik":"IS",
        "Europe/Moscow":"RU","Europe/Kaliningrad":"RU","Europe/Samara":"RU","Asia/Yekaterinburg":"RU",
        "Asia/Omsk":"RU","Asia/Novosibirsk":"RU","Asia/Krasnoyarsk":"RU","Asia/Irkutsk":"RU",
        "Asia/Yakutsk":"RU","Asia/Vladivostok":"RU","Europe/Istanbul":"TR","Asia/Istanbul":"TR",
        "America/New_York":"US","America/Chicago":"US","America/Denver":"US","America/Los_Angeles":"US",
        "America/Phoenix":"US","America/Anchorage":"US","Pacific/Honolulu":"US","America/Detroit":"US",
        "America/Indiana/Indianapolis":"US","America/Toronto":"CA","America/Vancouver":"CA",
        "America/Montreal":"CA","America/Edmonton":"CA","America/Winnipeg":"CA","America/Halifax":"CA",
        "America/St_Johns":"CA","America/Mexico_City":"MX","America/Monterrey":"MX","America/Tijuana":"MX",
        "America/Sao_Paulo":"BR","America/Rio_Branco":"BR","America/Manaus":"BR","America/Fortaleza":"BR",
        "America/Recife":"BR","America/Belem":"BR","America/Bahia":"BR","America/Cuiaba":"BR",
        "America/Argentina/Buenos_Aires":"AR","America/Buenos_Aires":"AR","America/Santiago":"CL",
        "America/Bogota":"CO","America/Lima":"PE","America/Caracas":"VE","America/Montevideo":"UY",
        "America/Guayaquil":"EC","America/La_Paz":"BO","America/Asuncion":"PY","America/Costa_Rica":"CR",
        "America/Panama":"PA","America/Guatemala":"GT","America/Havana":"CU","America/Santo_Domingo":"DO",
        "Asia/Tokyo":"JP","Asia/Seoul":"KR","Asia/Shanghai":"CN","Asia/Chongqing":"CN","Asia/Harbin":"CN",
        "Asia/Urumqi":"CN","Asia/Hong_Kong":"HK","Asia/Macau":"MO","Asia/Taipei":"TW",
        "Asia/Singapore":"SG","Asia/Kuala_Lumpur":"MY","Asia/Bangkok":"TH","Asia/Ho_Chi_Minh":"VN",
        "Asia/Saigon":"VN","Asia/Jakarta":"ID","Asia/Makassar":"ID","Asia/Manila":"PH",
        "Asia/Kolkata":"IN","Asia/Calcutta":"IN","Asia/Karachi":"PK","Asia/Dhaka":"BD",
        "Asia/Colombo":"LK","Asia/Kathmandu":"NP","Asia/Almaty":"KZ","Asia/Tashkent":"UZ",
        "Asia/Tbilisi":"GE","Asia/Yerevan":"AM","Asia/Baku":"AZ","Asia/Dubai":"AE",
        "Asia/Riyadh":"SA","Asia/Qatar":"QA","Asia/Kuwait":"KW","Asia/Jerusalem":"IL",
        "Asia/Tel_Aviv":"IL","Asia/Amman":"JO","Asia/Beirut":"LB","Asia/Tehran":"IR",
        "Australia/Sydney":"AU","Australia/Melbourne":"AU","Australia/Brisbane":"AU",
        "Australia/Perth":"AU","Australia/Adelaide":"AU","Australia/Hobart":"AU","Pacific/Auckland":"NZ",
        "Africa/Casablanca":"MA","Africa/Algiers":"DZ","Africa/Tunis":"TN","Africa/Cairo":"EG",
        "Africa/Johannesburg":"ZA","Africa/Lagos":"NG","Africa/Nairobi":"KE","Africa/Dakar":"SN",
        "Africa/Abidjan":"CI","Africa/Accra":"GH","Indian/Reunion":"FR","America/Guadeloupe":"FR",
        "America/Martinique":"FR","America/Cayenne":"FR"
      };

      function detectCountry() {
        try {
          var tz = Intl.DateTimeFormat().resolvedOptions().timeZone || "";
          if (TZ_CC[tz]) return TZ_CC[tz];
          if (tz.indexOf("America/") === 0) return "US";
          if (tz.indexOf("Europe/") === 0) return "EU";
          if (tz.indexOf("Asia/") === 0) return "AS";
          if (tz.indexOf("Africa/") === 0) return "AF";
          if (tz.indexOf("Australia/") === 0) return "AU";
        } catch (_) {}
        return "ZZ";
      }

      function detectLangShort() {
        var raw = String((navigator.languages && navigator.languages[0]) || navigator.language || document.documentElement.lang || "en").toLowerCase();
        var m = raw.match(/^([a-z]{2})/);
        return m ? m[1] : "en";
      }

      function getAttribution() {
        var refKey = "noteelus_ref_v1";
        var landKey = "noteelus_land_v1";
        var qs = new URLSearchParams(window.location.search || "");
        var explicitRef = qs.get("ref") || qs.get("utm_source") || "";
        var savedRef = null;
        var savedLand = null;
        try {
          savedRef = sessionStorage.getItem(refKey);
          savedLand = sessionStorage.getItem(landKey);
        } catch (_) {}

        var ref = savedRef;
        if (explicitRef) {
          ref = normalizeRef(explicitRef);
          try { sessionStorage.setItem(refKey, ref); } catch (_) {}
        } else if (!ref) {
          var docRefHost = "";
          if (document.referrer) {
            try { docRefHost = new URL(document.referrer).hostname; } catch (_) {}
          }
          ref = normalizeRef(docRefHost);
          try { sessionStorage.setItem(refKey, ref); } catch (_) {}
        }

        var land = savedLand;
        if (!land) {
          land = detectLanding(path);
          try { sessionStorage.setItem(landKey, land); } catch (_) {}
        }
        return { ref: ref, land: land };
      }

      function sendIncrements(fields) {
        if (!fields || !fields.length || typeof fetch !== "function") return;
        var unique = [];
        fields.forEach(function (f) {
          if (f && unique.indexOf(f) === -1) unique.push(f);
        });
        if (unique.length > 8) unique = unique.slice(0, 8);
        var payload = {
          writes: [{
            transform: {
              document: DOC_NAME,
              fieldTransforms: unique.map(function (f) {
                return { fieldPath: f, increment: { integerValue: "1" } };
              })
            }
          }]
        };
        try {
          fetch(COMMIT_URL, {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(payload),
            keepalive: true
          }).catch(function () {});
        } catch (_) {}
      }

      var attr = getAttribution();
      var cc = detectCountry();
      var lang = detectLangShort();
      var osKey = cleanKey((detected && detected.os) || "other", 12);

      // 1. One visit ping per UTC day (6–8 fields, strictly <= 8 Firestore rule cap)
      var visitDayKey = "noteelus_visit_day_v1";
      var prevVisitDay = lsGet(visitDayKey);
      var sessionVisitFlag = "noteelus_visit_v1_" + todayUtc;
      if (prevVisitDay !== todayUtc && !ssGet(sessionVisitFlag)) {
        var isReturning = Boolean(prevVisitDay && prevVisitDay !== todayUtc);
        lsSet(visitDayKey, todayUtc);
        ssSet(sessionVisitFlag, "1");
        var visFields = [
          "visits",
          "cc_" + cc,
          "ref_" + attr.ref,
          "land_" + attr.land,
          "lang_" + lang,
          "os_" + osKey
        ];
        if (attr.ref !== "direct") visFields.push("vis_ext");
        if (isReturning) visFields.push("vis_return");
        sendIncrements(visFields);
      }

      // 1b. Human engagement signal: waited 5s visible + interacted (scroll/pointer/key), once per UTC day
      var engDayKey = "noteelus_eng_day_v1";
      var engagedSent = lsGet(engDayKey) === todayUtc;
      var interacted = false;
      var waited = false;
      var waitTimer = null;

      function markEngaged(force) {
        if (engagedSent || lsGet(engDayKey) === todayUtc) {
          engagedSent = true;
          return;
        }
        if (!force && !(interacted && waited)) return;
        engagedSent = true;
        lsSet(engDayKey, todayUtc);
        var curAttr = getAttribution();
        var engFields = curAttr.ref !== "direct" ? ["engaged", "engaged_ext"] : ["engaged"];
        sendIncrements(engFields);
      }

      function onInteract() {
        interacted = true;
        markEngaged(false);
      }
      function onScroll() {
        if (window.scrollY > 120) {
          interacted = true;
          window.removeEventListener("scroll", onScroll);
          markEngaged(false);
        }
      }
      function armWaitTimer() {
        if (waited || engagedSent || waitTimer) return;
        if (document.visibilityState === "visible") {
          waitTimer = setTimeout(function () {
            waitTimer = null;
            if (document.visibilityState === "visible") {
              waited = true;
              markEngaged(false);
            }
          }, 5000);
        }
      }
      if (!engagedSent) {
        window.addEventListener("scroll", onScroll, { passive: true });
        document.addEventListener("pointerdown", onInteract, { once: true, passive: true });
        document.addEventListener("keydown", onInteract, { once: true, passive: true });
        document.addEventListener("visibilitychange", armWaitTimer);
        armWaitTimer();
      }

      // 2. Download click ping (1 per platform per UTC day, 5–6 fields)
      window.__nlTrackDl = function (trigger, det) {
        var id = (trigger && trigger.id) || "";
        var href = ((trigger && trigger.getAttribute("href")) || "").toLowerCase();
        var plat = "mac";
        if (id === "dl-mac-intel" || /mac.*(intel|x86_64|x64)/.test(href)) plat = "mac_intel";
        else if (id === "dl-win" || /windows.*\.exe/.test(href)) plat = "win";
        else if (id === "dl-linux" || /linux.*\.appimage/.test(href)) plat = "linux";
        else if (id === "dl-android" || /android.*\.apk/.test(href)) plat = "android";
        else if (id === "dl-mac" || /mac.*(apple-silicon|arm64)/.test(href)) plat = "mac";
        else if (det && det.os === "mac" && det.arch === "x64") plat = "mac_intel";
        else if (det && (det.os === "win" || det.os === "linux" || det.os === "android" || det.os === "mac")) plat = det.os;

        markEngaged(true);

        var dlDayKey = "noteelus_dl_day_v1_" + plat;
        var dlFlag = "noteelus_dl_v1_" + plat + "_" + todayUtc;
        if (lsGet(dlDayKey) === todayUtc || ssGet(dlFlag)) return;
        lsSet(dlDayKey, todayUtc);
        ssSet(dlFlag, "1");

        var curAttr = getAttribution();
        var dlFields = [
          "dl_total",
          "dl_" + plat,
          "dl_cc_" + cc,
          "dl_ref_" + curAttr.ref,
          "dl_land_" + curAttr.land
        ];
        if (curAttr.ref !== "direct") dlFields.push("dl_ext");
        sendIncrements(dlFields);
      };

      // 3. Outbound support & reach clicks (1 per channel per session, 1 field)
      document.addEventListener("click", function (ev) {
        var target = ev.target;
        var a = target && target.closest ? target.closest("a[href]") : null;
        if (!a) return;
        var href = (a.getAttribute("href") || "").toLowerCase();
        var ch = "";
        if (href.indexOf("ko-fi.com") !== -1) ch = "kofi";
        else if (href.indexOf("googlegroups.com") !== -1) ch = "support";
        else if (href.indexOf("/feed.xml") !== -1) ch = "rss";
        else if (href.indexOf("github.com/noteelus") !== -1 && href.indexOf("/releases/download/") === -1) ch = "github";
        if (!ch) return;
        var outFlag = "noteelus_out_v1_" + ch;
        try {
          if (sessionStorage.getItem(outFlag)) return;
          sessionStorage.setItem(outFlag, "1");
        } catch (_) {}
        sendIncrements(["out_" + ch]);
      });
    })();

    // Split Download / Anywhere menu in topbar
    document.querySelectorAll("[data-dl-split]").forEach(function (wrap) {
      var btn = wrap.querySelector("[data-dl-split-toggle]");
      var pop = wrap.querySelector("[data-dl-split-popover]");
      if (!btn || !pop) return;
      function close() {
        pop.hidden = true;
        btn.setAttribute("aria-expanded", "false");
      }
      function open() {
        pop.hidden = false;
        btn.setAttribute("aria-expanded", "true");
      }
      btn.addEventListener("click", function (ev) {
        ev.stopPropagation();
        if (pop.hidden) open(); else close();
      });
      document.addEventListener("click", function (ev) {
        if (!pop.hidden && !wrap.contains(ev.target)) close();
      });
      document.addEventListener("keydown", function (ev) {
        if (ev.key === "Escape" && !pop.hidden) {
          close();
          btn.focus();
        }
      });
    });
  });
})();
