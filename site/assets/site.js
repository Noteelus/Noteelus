/* Interactive behaviors: lazy looping videos, word-by-word scroll reveal, OS-aware GitHub Releases loader. */
(function () {
  var REPO = "noteelus/noteelus.github.io";
  var FALLBACK_RELEASES = "https://github.com/" + REPO + "/releases/latest";

  // 1. Videos play while visible, poster stays behind to prevent black flash
  var clips = document.querySelectorAll(".stage video, .bento video");
  clips.forEach(function (v) {
    if (v.poster) v.style.backgroundImage = "url(" + v.poster + ")";
  });
  var reduceMotion = matchMedia("(prefers-reduced-motion: reduce)").matches;
  if (!reduceMotion && "IntersectionObserver" in window && clips.length) {
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (e) {
        var v = e.target;
        if (e.isIntersecting) {
          v.preload = "auto";
          if (v.paused) {
            var p = v.play();
            if (p && p.catch) p.catch(function () {});
          }
        } else {
          v.pause();
        }
      });
    }, { rootMargin: "50% 0px" });
    clips.forEach(function (v) { io.observe(v); });
  }

  // 2. Word-by-word scroll illumination for .statement
  function setupWordReveal() {
    var ws = document.querySelectorAll(".statement .w");
    if (!ws.length) return;
    if (reduceMotion) {
      ws.forEach(function (w) { w.classList.add("on"); });
      return;
    }
    var p = ws[0].parentNode;
    var ticking = false;
    function update() {
      ticking = false;
      var nodes = document.querySelectorAll(".statement .w");
      if (!nodes.length) return;
      var r = p.getBoundingClientRect();
      var vh = window.innerHeight || 800;
      var t = (vh * 0.85 - r.top) / (vh * 0.85 - vh * 0.42 + r.height);
      var n = Math.round(Math.max(0, Math.min(1, t)) * nodes.length);
      nodes.forEach(function (w, i) { w.classList.toggle("on", i < n); });
    }
    if (!window.__noteelusRevealBound) {
      window.__noteelusRevealBound = true;
      window.addEventListener("scroll", function () {
        if (!ticking) { ticking = true; requestAnimationFrame(update); }
      }, { passive: true });
      window.addEventListener("resize", update, { passive: true });
      window.addEventListener("noteelus:words-updated", update);
    }
    update();
  }
  setupWordReveal();

  // 3. Download page: OS detection, platform guide tabs, and live GitHub Releases asset resolution
  function detectOS() {
    var ua = (navigator.userAgent || "").toLowerCase();
    var plat = (navigator.platform || "").toLowerCase();
    if (/android/.test(ua)) return "android";
    if (/win/.test(ua) || /win/.test(plat)) return "win";
    return "mac";
  }

  var tabBtns = document.querySelectorAll("[data-platform-tab]");
  var tabPanels = document.querySelectorAll("[data-platform-panel]");
  function selectPlatform(os) {
    tabBtns.forEach(function (b) {
      b.setAttribute("aria-selected", b.getAttribute("data-platform-tab") === os ? "true" : "false");
    });
    tabPanels.forEach(function (p) {
      p.hidden = p.getAttribute("data-platform-panel") !== os;
    });
    var primaryBtn = document.getElementById("primary-download");
    if (primaryBtn) {
      var targetKey = os === "win" ? "dl.btn.win" : os === "android" ? "dl.btn.android" : "dl.btn.mac";
      primaryBtn.setAttribute("data-i18n", targetKey);
      var lang = document.documentElement.lang || "en";
      if (window.NoteelusI18n && window.NoteelusI18n.dict[lang] && window.NoteelusI18n.dict[lang][targetKey]) {
        primaryBtn.textContent = window.NoteelusI18n.dict[lang][targetKey];
      }
      primaryBtn.setAttribute("data-os", os);
    }
  }

  if (tabBtns.length) {
    var detected = detectOS();
    selectPlatform(detected);
    tabBtns.forEach(function (btn) {
      btn.addEventListener("click", function () {
        selectPlatform(btn.getAttribute("data-platform-tab"));
      });
    });

    // Fetch latest GitHub release assets cleanly; keep release-page fallback if no release yet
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

        var byOs = {
          mac: macAsset ? macAsset.browser_download_url : FALLBACK_RELEASES,
          win: winAsset ? winAsset.browser_download_url : FALLBACK_RELEASES,
          android: andAsset ? andAsset.browser_download_url : FALLBACK_RELEASES
        };
        var primaryBtn = document.getElementById("primary-download");
        if (primaryBtn) {
          var currentOs = primaryBtn.getAttribute("data-os") || detected;
          primaryBtn.href = byOs[currentOs] || FALLBACK_RELEASES;
        }
        ["mac", "win", "android"].forEach(function (k) {
          var cardLink = document.getElementById("dl-" + k);
          if (cardLink && byOs[k]) cardLink.href = byOs[k];
        });
      })
      .catch(function () {});
  }
})();
