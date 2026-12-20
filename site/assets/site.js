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
  });
})();
