/* Noteelus site behaviors: Light/Dark theme, 4-tab hero deck, interactive Markdown sandbox, map switcher, OS release loader. */
(function () {
  var REPO = "Noteelus/noteelus.github.io";
  var FALLBACK_RELEASES = "https://github.com/" + REPO + "/releases/latest";

  // 1. Light Paper / Dark Ink Theme
  function applyTheme(theme) {
    var root = document.documentElement;
    if (theme === "dark") {
      root.setAttribute("data-theme", "dark");
    } else {
      root.removeAttribute("data-theme");
    }
    try { localStorage.setItem("noteelus_theme", theme); } catch (_) {}
    document.querySelectorAll("[data-theme-toggle]").forEach(function (btn) {
      btn.setAttribute("aria-pressed", theme === "dark" ? "true" : "false");
      var lbl = btn.querySelector("[data-theme-label]");
      if (lbl) {
        var lang = root.lang === "fr" ? "fr" : "en";
        lbl.textContent = theme === "dark"
          ? (lang === "fr" ? "Clair" : "Light")
          : (lang === "fr" ? "Sombre" : "Dark");
      }
    });
  }

  var initialTheme = "light";
  try {
    var savedTheme = localStorage.getItem("noteelus_theme");
    if (savedTheme === "dark" || savedTheme === "light") initialTheme = savedTheme;
  } catch (_) {}
  applyTheme(initialTheme);

  document.addEventListener("DOMContentLoaded", function () {
    applyTheme(document.documentElement.getAttribute("data-theme") === "dark" ? "dark" : "light");

    document.querySelectorAll("[data-theme-toggle]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        var next = document.documentElement.getAttribute("data-theme") === "dark" ? "light" : "dark";
        applyTheme(next);
      });
    });

    // 2. Hero 4-Tab Showcase Deck
    var reduceMotion = matchMedia("(prefers-reduced-motion: reduce)").matches;
    var deckTabs = document.querySelectorAll("[data-deck-tab]");
    var deckPanels = document.querySelectorAll("[data-deck-panel]");
    function selectDeck(id) {
      deckTabs.forEach(function (t) {
        t.setAttribute("aria-selected", t.getAttribute("data-deck-tab") === id ? "true" : "false");
      });
      deckPanels.forEach(function (p) {
        var match = p.getAttribute("data-deck-panel") === id;
        p.hidden = !match;
        var v = p.querySelector("video");
        if (v) {
          if (match && !reduceMotion) {
            var playP = v.play();
            if (playP && playP.catch) playP.catch(function () {});
          } else {
            v.pause();
          }
        }
      });
    }
    deckTabs.forEach(function (t) {
      t.addEventListener("click", function () { selectDeck(t.getAttribute("data-deck-tab")); });
    });

    // 3. Chapter 01 Interactive "Plain Text -> Living Sheet" Sandbox
    var inBudget = document.getElementById("sb-budget");
    var inFood = document.getElementById("sb-food");
    if (inBudget && inFood) {
      function updateSandbox() {
        var budget = Math.max(500, Math.min(9999, parseInt(inBudget.value, 10) || 2200));
        var food = Math.max(0, Math.min(2500, parseInt(inFood.value, 10) || 0));
        var rentPlan = 1150, rentSpent = 1150;
        var foodPlan = 420;
        var livePlan = 120, liveSpent = 165;

        var foodDiff = foodPlan - food;
        var totalPlan = rentPlan + foodPlan + livePlan; // 1690
        var totalSpent = rentSpent + food + liveSpent;
        var totalDiff = totalPlan - totalSpent;
        var remaining = budget - totalSpent;

        var set = function (id, txt) {
          var el = document.getElementById(id);
          if (el) el.textContent = txt;
        };

        set("sb-code-total", String(totalSpent));
        set("sb-code-rem", String(remaining));
        set("sb-code-rem2", String(remaining));
        set("sb-tbl-food", String(food));
        set("sb-tbl-food-diff", String(foodDiff));
        set("sb-tbl-total-spent", String(totalSpent));
        set("sb-tbl-total-diff", String(totalDiff));
        set("sb-out-rem", remaining + " USD");

        var foodCell = document.getElementById("sb-tbl-food");
        if (foodCell) foodCell.className = food > foodPlan ? "cell-warn" : "";

        // Update live SVG bar heights (max Y scale = 1400, plot height = 66)
        var maxVal = 1400;
        var barH = function (val) { return Math.max(4, Math.min(66, Math.round((val / maxVal) * 66))); };
        var barFoodSpent = document.getElementById("sb-bar-food-spent");
        if (barFoodSpent) {
          var h = barH(food);
          barFoodSpent.setAttribute("height", String(h));
          barFoodSpent.setAttribute("y", String(72 - h));
        }
      }
      inBudget.addEventListener("input", updateSandbox);
      inFood.addEventListener("input", updateSandbox);
      updateSandbox();
    }

    // 4. Chapter 02 Blueprint Map Mode Switcher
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
              var p = vid.play();
              if (p && p.catch) p.catch(function () {});
            } else {
              vid.pause();
            }
          }
        });
      });
    });

    // 5. Lazy Video Playback via IntersectionObserver
    var videos = document.querySelectorAll("video");
    videos.forEach(function (v) {
      if (v.poster) v.style.backgroundImage = "url(" + v.poster + ")";
    });
    if (!reduceMotion && "IntersectionObserver" in window && videos.length) {
      var io = new IntersectionObserver(function (entries) {
        entries.forEach(function (e) {
          var v = e.target;
          var insideHidden = v.closest("[hidden]");
          if (e.isIntersecting && !insideHidden) {
            var p = v.play();
            if (p && p.catch) p.catch(function () {});
          } else {
            v.pause();
          }
        });
      }, { rootMargin: "35% 0px" });
      videos.forEach(function (v) { io.observe(v); });
    }

    // 6. Download Matrix OS detection & GitHub Releases loader
    var osCards = document.querySelectorAll("[data-os-card]");
    if (osCards.length) {
      var ua = (navigator.userAgent || "").toLowerCase();
      var plat = (navigator.platform || "").toLowerCase();
      var os = /android/.test(ua) ? "android" : (/win/.test(ua) || /win/.test(plat)) ? "win" : "mac";

      osCards.forEach(function (card) {
        card.classList.toggle("is-detected", card.getAttribute("data-os-card") === os);
      });

      var osNames = { mac: "macOS (Apple Silicon .pkg)", win: "Windows 10/11 (.exe)", android: "Android (.apk)" };
      var osLabelEl = document.getElementById("detected-os-name");
      if (osLabelEl) osLabelEl.textContent = osNames[os];

      var primaryCta = document.getElementById("os-primary-cta");
      fetch("https://api.github.com/repos/" + REPO + "/releases/latest", { headers: { Accept: "application/vnd.github+json" } })
        .then(function (r) { return r.ok ? r.json() : null; })
        .then(function (rel) {
          if (!rel || !Array.isArray(rel.assets) || !rel.assets.length) return;
          var verBadge = document.getElementById("release-version");
          if (verBadge && rel.tag_name) {
            verBadge.textContent = rel.tag_name;
            verBadge.hidden = false;
          }
          var macAsset = rel.assets.find(function (a) { return /mac.*\.pkg$/i.test(a.name); });
          var winAsset = rel.assets.find(function (a) { return /windows.*\.exe$/i.test(a.name); });
          var andAsset = rel.assets.find(function (a) { return /android.*\.apk$/i.test(a.name); });

          var urls = {
            mac: macAsset ? macAsset.browser_download_url : FALLBACK_RELEASES,
            win: winAsset ? winAsset.browser_download_url : FALLBACK_RELEASES,
            android: andAsset ? andAsset.browser_download_url : FALLBACK_RELEASES
          };
          if (primaryCta) primaryCta.href = urls[os];
          ["mac", "win", "android"].forEach(function (k) {
            var a = document.getElementById("dl-" + k);
            if (a) a.href = urls[k];
          });
        })
        .catch(function () {});
    }
  });
})();
