/* Noteelus Community Forum — Firebase Auth (Google) + Cloud Firestore (Spark free tier).
 * Strict DOM-based safe rendering (no HTML string injection); local preview fallback on localhost.
 */
(function () {
  var FIREBASE_VER = "11.6.1";
  var PAGE_SIZE = 20;
  var REPLIES_PAGE_SIZE = 50;

  var cfg = window.NOTEELUS_FIREBASE_CONFIG || {};
  var admins = Array.isArray(window.NOTEELUS_COMMUNITY_ADMINS) ? window.NOTEELUS_COMMUNITY_ADMINS : [];
  var appCheckKey = typeof window.NOTEELUS_APP_CHECK_KEY === "string" ? window.NOTEELUS_APP_CHECK_KEY.trim() : "";

  var isConfigured = Boolean(cfg.apiKey && cfg.projectId && cfg.appId);
  var isLocalHost = window.location.hostname === "localhost" || window.location.hostname === "127.0.0.1";
  var forceDemo = new URLSearchParams(window.location.search).get("demo") === "1";
  var useDemoMode = !isConfigured && (isLocalHost || forceDemo);

  var state = {
    user: null,
    authResolved: false,
    category: "all",
    sort: "recent",
    threads: [],
    lastDoc: null,
    hasMore: false,
    loading: false,
    hasLoaded: false,
    loadingDetail: false,
    loadingReplies: false,
    activeThreadId: null,
    activeThread: null,
    replies: [],
    votedIds: new Set(),
    editingThreadId: null
  };

  var fb = null;
  var demoData = null;
  var loadSeq = 0;
  var detailSeq = 0;

  var els = {
    signedOut: document.getElementById("com-signed-out"),
    signedIn: document.getElementById("com-signed-in"),
    signinBtn: document.getElementById("com-signin-btn"),
    signoutBtn: document.getElementById("com-signout-btn"),
    newBtn: document.getElementById("com-new-btn"),
    userAvatar: document.getElementById("com-user-avatar"),
    userName: document.getElementById("com-user-name"),
    teamBadge: document.getElementById("com-team-badge"),
    statsLink: document.getElementById("com-stats-link"),
    publicStats: document.getElementById("com-public-stats"),
    statDownloads: document.getElementById("com-stat-downloads"),
    statVersion: document.getElementById("com-stat-version"),
    statReleases: document.getElementById("com-stat-releases"),
    statDiscussions: document.getElementById("com-stat-discussions"),
    statShippedWrap: document.getElementById("com-stat-shipped-wrap"),
    statShipped: document.getElementById("com-stat-shipped"),
    demoBanner: document.getElementById("com-demo-banner"),
    demoClose: document.getElementById("com-demo-close"),
    setupCard: document.getElementById("com-setup-card"),
    toast: document.getElementById("com-toast"),
    listView: document.getElementById("com-list-view"),
    detailView: document.getElementById("com-detail-view"),
    filterMenu: document.getElementById("com-filter-menu"),
    filterTrigger: document.getElementById("com-filter-trigger"),
    filterPopover: document.getElementById("com-filter-popover"),
    filterIco: document.getElementById("com-filter-ico"),
    filterDot: document.getElementById("com-filter-dot"),
    filterLabel: document.getElementById("com-filter-label"),
    catBtns: Array.prototype.slice.call(document.querySelectorAll("#com-filter-popover [data-cat]")),
    sortBtns: Array.prototype.slice.call(document.querySelectorAll("[data-sort]")),
    skeleton: document.getElementById("com-skeleton"),
    feed: document.getElementById("com-feed"),
    threadList: document.getElementById("com-thread-list"),
    empty: document.getElementById("com-empty"),
    loadMoreBtn: document.getElementById("com-load-more"),
    backBtn: document.getElementById("com-back-btn"),
    detailSkeleton: document.getElementById("com-detail-skeleton"),
    detailCard: document.getElementById("com-detail-card"),
    repliesSection: document.getElementById("com-replies-section"),
    repliesHeading: document.getElementById("com-replies-heading"),
    repliesSkeleton: document.getElementById("com-replies-skeleton"),
    repliesPanel: document.getElementById("com-replies-panel"),
    repliesList: document.getElementById("com-replies-list"),
    repliesEmpty: document.getElementById("com-replies-empty"),
    replyForm: document.getElementById("com-reply-form"),
    replyInput: document.getElementById("com-reply-input"),
    replySubmit: document.getElementById("com-reply-submit"),
    replySigninBox: document.getElementById("com-reply-signin-box"),
    replySigninBtn: document.getElementById("com-reply-signin-btn"),
    replyLockedBox: document.getElementById("com-reply-locked-box"),
    postDialog: document.getElementById("com-post-dialog"),
    postForm: document.getElementById("com-post-form"),
    dialogTitle: document.getElementById("com-dialog-title"),
    dialogClose: document.getElementById("com-dialog-close"),
    dialogCancel: document.getElementById("com-dialog-cancel"),
    dialogSubmit: document.getElementById("com-dialog-submit"),
    postTitleInput: document.getElementById("com-post-title"),
    postBodyInput: document.getElementById("com-post-body"),
    formError: document.getElementById("com-form-error"),
    confirmDialog: document.getElementById("com-confirm-dialog"),
    confirmMsg: document.getElementById("com-confirm-msg"),
    confirmCancel: document.getElementById("com-confirm-cancel"),
    confirmOk: document.getElementById("com-confirm-ok")
  };

  function currentLang() {
    return document.documentElement.lang || "en";
  }

  function t(key) {
    var i18n = window.NoteelusI18n && window.NoteelusI18n.dict;
    var lang = currentLang();
    var dict = (i18n && (i18n[lang] || i18n.en)) || {};
    if (dict[key] !== undefined) return dict[key];
    if (i18n && i18n.en && i18n.en[key] !== undefined) return i18n.en[key];
    return key;
  }

  function isUserAdmin(uid) {
    return Boolean(uid && (uid === "noteelus-team" || admins.indexOf(uid) !== -1));
  }

  function toMillis(ts) {
    if (!ts) return 0;
    if (typeof ts === "number") return ts;
    if (typeof ts.toMillis === "function") return ts.toMillis();
    if (typeof ts.seconds === "number") return ts.seconds * 1000;
    return 0;
  }

  function formatRelativeTime(ts) {
    var ms = toMillis(ts);
    if (!ms) return "";
    var diffSec = Math.round((ms - Date.now()) / 1000);
    var absSec = Math.abs(diffSec);
    var lang = currentLang();
    try {
      if (typeof Intl !== "undefined" && Intl.RelativeTimeFormat) {
        var rtf = new Intl.RelativeTimeFormat(lang, { numeric: "auto" });
        if (absSec < 60) return rtf.format(diffSec, "second");
        if (absSec < 3600) return rtf.format(Math.round(diffSec / 60), "minute");
        if (absSec < 86400) return rtf.format(Math.round(diffSec / 3600), "hour");
        if (absSec < 2592000) return rtf.format(Math.round(diffSec / 86400), "day");
        return new Intl.DateTimeFormat(lang, { dateStyle: "medium" }).format(new Date(ms));
      }
    } catch (_) {}
    return new Date(ms).toLocaleDateString();
  }

  function showToast(msg) {
    if (!els.toast) return;
    els.toast.textContent = msg;
    els.toast.hidden = false;
    window.clearTimeout(showToast._timer);
    showToast._timer = window.setTimeout(function () {
      els.toast.hidden = true;
    }, 5500);
  }

  function clearNode(node) {
    while (node.firstChild) node.removeChild(node.firstChild);
  }

  function svgEl(viewBox, pathD) {
    var svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    svg.setAttribute("viewBox", viewBox);
    svg.setAttribute("fill", "none");
    svg.setAttribute("stroke", "currentColor");
    svg.setAttribute("stroke-width", "1.6");
    svg.setAttribute("stroke-linecap", "round");
    svg.setAttribute("stroke-linejoin", "round");
    svg.setAttribute("aria-hidden", "true");
    var path = document.createElementNS("http://www.w3.org/2000/svg", "path");
    path.setAttribute("d", pathD);
    svg.appendChild(path);
    return svg;
  }

  function renderAvatar(container, name, photoUrl) {
    clearNode(container);
    var initials = (name || "?").trim().slice(0, 1).toUpperCase() || "?";
    var fallback = function () {
      clearNode(container);
      container.textContent = initials;
    };
    if (photoUrl && /^https:\/\/lh[0-9]*\.googleusercontent\.com\//i.test(photoUrl)) {
      var img = document.createElement("img");
      img.src = photoUrl;
      img.alt = "";
      img.referrerPolicy = "no-referrer";
      img.addEventListener("error", fallback);
      container.appendChild(img);
    } else {
      fallback();
    }
  }

  function renderInlineText(parent, text) {
    var tokenRe = /(`[^`\n]+`|https:\/\/[^\s<>()]+[^\s<>().,;!?])/g;
    var lastIdx = 0;
    var match;
    while ((match = tokenRe.exec(text)) !== null) {
      if (match.index > lastIdx) {
        parent.appendChild(document.createTextNode(text.slice(lastIdx, match.index)));
      }
      var tok = match[0];
      if (tok.charAt(0) === "`") {
        var code = document.createElement("code");
        code.textContent = tok.slice(1, -1);
        parent.appendChild(code);
      } else {
        var a = document.createElement("a");
        a.href = tok;
        a.textContent = tok;
        a.target = "_blank";
        a.rel = "noopener noreferrer nofollow";
        parent.appendChild(a);
      }
      lastIdx = tokenRe.lastIndex;
    }
    if (lastIdx < text.length) {
      parent.appendChild(document.createTextNode(text.slice(lastIdx)));
    }
  }

  function renderFormattedBody(container, rawText) {
    clearNode(container);
    var text = String(rawText || "").replace(/\r\n?/g, "\n");
    var parts = text.split(/```/);
    for (var i = 0; i < parts.length; i++) {
      if (i % 2 === 1) {
        var pre = document.createElement("pre");
        var code = document.createElement("code");
        code.textContent = parts[i].replace(/^\n+|\n+$/g, "");
        pre.appendChild(code);
        container.appendChild(pre);
      } else {
        var paragraphs = parts[i].split(/\n{2,}/);
        for (var pIdx = 0; pIdx < paragraphs.length; pIdx++) {
          var block = paragraphs[pIdx].trim();
          if (!block) continue;
          var p = document.createElement("p");
          var lines = block.split("\n");
          for (var lIdx = 0; lIdx < lines.length; lIdx++) {
            if (lIdx > 0) p.appendChild(document.createElement("br"));
            renderInlineText(p, lines[lIdx]);
          }
          container.appendChild(p);
        }
      }
    }
  }

  function makeBadge(text, className) {
    var span = document.createElement("span");
    span.className = "com-badge " + className;
    span.textContent = text;
    return span;
  }

  function renderDetailBadges(thread) {
    var row = document.createElement("div");
    row.className = "com-badges";

    if (thread.pinned) {
      row.appendChild(makeBadge(t("com.badge.pinned"), "com-badge-pinned"));
    }

    var cat = thread.category || "question";
    row.appendChild(makeBadge(t("com.cat.one." + cat), "com-badge-" + cat));

    var status = thread.status || "open";
    if (status !== "open") {
      row.appendChild(makeBadge(t("com.status." + status), "com-badge-status-" + status));
    }

    if (thread.locked) {
      row.appendChild(makeBadge(t("com.badge.locked"), "com-badge-locked"));
    }

    return row;
  }

  function loadLocalVotes(uid) {
    state.votedIds = new Set();
    if (!uid) return;
    try {
      var raw = localStorage.getItem("noteelus_votes_" + uid);
      if (raw) {
        var arr = JSON.parse(raw);
        if (Array.isArray(arr)) {
          arr.forEach(function (id) { state.votedIds.add(id); });
        }
      }
    } catch (_) {}
  }

  function saveLocalVotes(uid) {
    if (!uid) return;
    try {
      localStorage.setItem("noteelus_votes_" + uid, JSON.stringify(Array.from(state.votedIds)));
    } catch (_) {}
  }

  function syncUrl() {
    var params = new URLSearchParams();
    if (forceDemo) params.set("demo", "1");
    if (state.activeThreadId) {
      params.set("t", state.activeThreadId);
    } else {
      if (state.category !== "all") params.set("cat", state.category);
      if (state.sort !== "recent") params.set("sort", state.sort);
    }
    var qs = params.toString();
    var target = window.location.pathname + (qs ? "?" + qs : "");
    if (window.location.pathname + window.location.search !== target && window.history && window.history.pushState) {
      window.history.pushState(null, "", target);
    }
  }

  function readUrlState() {
    var params = new URLSearchParams(window.location.search);
    var cat = params.get("cat");
    var sort = params.get("sort");
    var tid = params.get("t");
    state.category = (cat === "question" || cat === "idea" || cat === "bug") ? cat : "all";
    state.sort = sort === "votes" ? "votes" : "recent";
    state.activeThreadId = tid || null;
  }

  function updateToolbarControls() {
    els.catBtns.forEach(function (btn) {
      btn.setAttribute("aria-selected", btn.getAttribute("data-cat") === state.category ? "true" : "false");
    });
    if (els.filterLabel) {
      var key = "com.cat." + state.category;
      els.filterLabel.setAttribute("data-i18n", key);
      els.filterLabel.textContent = t(key);
    }
    if (els.filterIco && els.filterDot) {
      if (state.category === "all") {
        els.filterIco.removeAttribute("hidden");
        els.filterDot.setAttribute("hidden", "");
      } else {
        els.filterIco.setAttribute("hidden", "");
        els.filterDot.className = "com-dot com-dot-" + state.category;
        els.filterDot.removeAttribute("hidden");
      }
    }
    els.sortBtns.forEach(function (btn) {
      btn.setAttribute("aria-pressed", btn.getAttribute("data-sort") === state.sort ? "true" : "false");
    });
  }

  function updateAuthBar() {
    if (!state.authResolved && document.documentElement.getAttribute("data-com-auth") === "pending") {
      return;
    }
    document.documentElement.removeAttribute("data-com-auth");
    var u = state.user;
    if (u) {
      els.signedOut.hidden = true;
      els.signedIn.hidden = false;
      els.userName.textContent = u.displayName || "Google User";
      renderAvatar(els.userAvatar, u.displayName, u.photoURL);
      els.teamBadge.hidden = !isUserAdmin(u.uid);
      if (els.statsLink) els.statsLink.hidden = !isUserAdmin(u.uid);
    } else {
      els.signedOut.hidden = false;
      els.signedIn.hidden = true;
      if (els.statsLink) els.statsLink.hidden = true;
    }
    if (state.activeThreadId && state.activeThread) {
      updateReplyComposerVisibility();
    }
  }

  function updateReplyComposerVisibility() {
    var thread = state.activeThread;
    if (!thread) return;
    var admin = state.user && isUserAdmin(state.user.uid);
    if (thread.locked && !admin) {
      els.replyForm.hidden = true;
      els.replySigninBox.hidden = true;
      els.replyLockedBox.hidden = false;
    } else if (!state.user) {
      els.replyForm.hidden = true;
      els.replySigninBox.hidden = false;
      els.replyLockedBox.hidden = true;
    } else {
      els.replyForm.hidden = false;
      els.replySigninBox.hidden = true;
      els.replyLockedBox.hidden = true;
    }
  }

  function getVisibleThreads() {
    var items = state.threads.slice();
    if (state.category !== "all") {
      items = items.filter(function (th) { return th.category === state.category; });
    }
    items.sort(function (a, b) {
      if (Boolean(a.pinned) !== Boolean(b.pinned)) return a.pinned ? -1 : 1;
      if (state.sort === "votes") {
        var vd = (b.voteCount || 0) - (a.voteCount || 0);
        if (vd !== 0) return vd;
      }
      return toMillis(b.lastActivityAt || b.createdAt) - toMillis(a.lastActivityAt || a.createdAt);
    });
    return items;
  }

  function fillTriEl() {
    var svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    svg.setAttribute("viewBox", "0 0 12 12");
    svg.setAttribute("fill", "currentColor");
    svg.setAttribute("stroke", "none");
    svg.setAttribute("aria-hidden", "true");
    var path = document.createElementNS("http://www.w3.org/2000/svg", "path");
    path.setAttribute("d", "M5.35 3.1a.8.8 0 0 1 1.3 0l3.7 5.2A.8.8 0 0 1 9.7 9.5H2.3a.8.8 0 0 1-.65-1.2l3.7-5.2z");
    svg.appendChild(path);
    return svg;
  }

  function createVoteButton(thread) {
    var btn = document.createElement("button");
    btn.type = "button";
    btn.className = "com-vote-btn";
    var voted = Boolean(state.user && state.votedIds.has(thread.id));
    btn.setAttribute("aria-pressed", voted ? "true" : "false");
    btn.setAttribute("aria-label", t("com.act.upvote") + " (" + (thread.voteCount || 0) + ")");
    btn.appendChild(fillTriEl());
    var cnt = document.createElement("span");
    cnt.textContent = String(thread.voteCount || 0);
    btn.appendChild(cnt);
    btn.addEventListener("click", function (e) {
      e.preventDefault();
      e.stopPropagation();
      handleToggleVote(thread.id);
    });
    return btn;
  }

  function renderThreadList() {
    if (!state.hasLoaded || (state.loading && state.threads.length === 0)) {
      if (els.skeleton) els.skeleton.hidden = false;
      els.feed.hidden = true;
      els.empty.hidden = true;
      els.loadMoreBtn.hidden = true;
      return;
    }

    if (els.skeleton) els.skeleton.hidden = true;
    clearNode(els.threadList);
    var items = getVisibleThreads();
    var hasItems = items.length > 0;
    els.feed.hidden = !hasItems;
    if (!hasItems) {
      els.empty.textContent = state.category !== "all" ? t("com.empty.filter") : t("com.empty");
      els.empty.hidden = false;
    } else {
      els.empty.hidden = true;
    }

    items.forEach(function (thread) {
      var row = document.createElement("article");
      row.className = "com-row";
      row.addEventListener("click", function () {
        openThread(thread.id, true);
      });

      var main = document.createElement("div");
      main.className = "com-row-main";

      // Line 1: Title + optional status/pin pill
      var head = document.createElement("div");
      head.className = "com-row-head";

      var h2 = document.createElement("h2");
      h2.className = "com-row-title";
      var link = document.createElement("a");
      link.className = "com-row-link";
      link.href = "?t=" + encodeURIComponent(thread.id) + (forceDemo ? "&demo=1" : "");
      link.textContent = thread.title || "";
      link.addEventListener("click", function (e) {
        e.preventDefault();
        e.stopPropagation();
        openThread(thread.id, true);
      });
      h2.appendChild(link);
      head.appendChild(h2);

      var status = thread.status || "open";
      if (status !== "open") {
        head.appendChild(makeBadge(t("com.status." + status), "com-badge-status-" + status));
      }
      if (thread.pinned) {
        head.appendChild(makeBadge(t("com.badge.pinned"), "com-badge-pinned"));
      }
      if (thread.locked) {
        head.appendChild(makeBadge(t("com.badge.locked"), "com-badge-locked"));
      }
      main.appendChild(head);

      // Line 2: ● Category · Author · relative time · replies
      var meta = document.createElement("div");
      meta.className = "com-row-meta";

      var cat = thread.category || "question";
      var catSpan = document.createElement("span");
      catSpan.className = "com-row-cat";
      var dotEl = document.createElement("i");
      dotEl.className = "com-dot com-dot-" + cat;
      dotEl.setAttribute("aria-hidden", "true");
      catSpan.appendChild(dotEl);
      var catLabel = document.createElement("span");
      catLabel.textContent = t("com.cat.one." + cat);
      catSpan.appendChild(catLabel);
      meta.appendChild(catSpan);

      var sep1 = document.createElement("span");
      sep1.className = "com-sep";
      sep1.textContent = "·";
      meta.appendChild(sep1);

      var authorName = document.createElement("span");
      authorName.textContent = thread.authorName || "User";
      meta.appendChild(authorName);
      if (isUserAdmin(thread.authorUid)) {
        meta.appendChild(makeBadge(t("com.team"), "com-badge-team"));
      }

      var sep2 = document.createElement("span");
      sep2.className = "com-sep";
      sep2.textContent = "·";
      meta.appendChild(sep2);

      var timeSpan = document.createElement("span");
      timeSpan.textContent = formatRelativeTime(thread.lastActivityAt || thread.createdAt);
      meta.appendChild(timeSpan);

      main.appendChild(meta);
      row.appendChild(main);

      var aside = document.createElement("div");
      aside.className = "com-row-aside";

      var repliesBadge = document.createElement("span");
      repliesBadge.className = "com-reply-count";
      repliesBadge.appendChild(svgEl("0 0 16 16", "M2.5 3.8A1.8 1.8 0 0 1 4.3 2h7.4a1.8 1.8 0 0 1 1.8 1.8v5.4a1.8 1.8 0 0 1-1.8 1.8H6.6L3.4 13.7V11A1.8 1.8 0 0 1 2.5 9.2V3.8z"));
      var rc = document.createElement("span");
      rc.textContent = String(thread.replyCount || 0);
      repliesBadge.appendChild(rc);
      aside.appendChild(repliesBadge);

      aside.appendChild(createVoteButton(thread));
      row.appendChild(aside);

      els.threadList.appendChild(row);
    });

    els.loadMoreBtn.hidden = !state.hasMore || state.loading;
  }

  function renderDetailView() {
    var thread = state.activeThread;
    if (!thread) return;
    els.listView.hidden = true;
    els.detailView.hidden = false;
    if (els.detailSkeleton) els.detailSkeleton.hidden = true;
    els.detailCard.hidden = false;
    if (els.repliesSection) els.repliesSection.hidden = false;

    clearNode(els.detailCard);

    var top = document.createElement("div");
    top.className = "com-detail-top";

    var headMain = document.createElement("div");
    headMain.className = "com-detail-head-main";
    headMain.appendChild(renderDetailBadges(thread));

    var titleEl = document.createElement("h1");
    titleEl.className = "com-detail-title";
    titleEl.textContent = thread.title || "";
    headMain.appendChild(titleEl);

    var authorRow = document.createElement("div");
    authorRow.className = "com-detail-author";
    var av = document.createElement("span");
    av.className = "com-avatar com-avatar-md";
    renderAvatar(av, thread.authorName, thread.authorPhoto);
    authorRow.appendChild(av);
    var nameEl = document.createElement("strong");
    nameEl.textContent = thread.authorName || "User";
    authorRow.appendChild(nameEl);
    if (isUserAdmin(thread.authorUid)) {
      authorRow.appendChild(makeBadge(t("com.team"), "com-badge-team"));
    }
    var dateEl = document.createElement("span");
    dateEl.textContent = "· " + formatRelativeTime(thread.createdAt);
    authorRow.appendChild(dateEl);
    headMain.appendChild(authorRow);

    top.appendChild(headMain);
    top.appendChild(createVoteButton(thread));
    els.detailCard.appendChild(top);

    var bodyEl = document.createElement("div");
    bodyEl.className = "com-body";
    renderFormattedBody(bodyEl, thread.body || "");
    els.detailCard.appendChild(bodyEl);

    var isOwner = Boolean(state.user && state.user.uid === thread.authorUid);
    var isAdmin = Boolean(state.user && isUserAdmin(state.user.uid));

    if (isOwner || isAdmin) {
      var actions = document.createElement("div");
      actions.className = "com-detail-actions";

      var leftGroup = document.createElement("div");
      leftGroup.className = "com-action-group";

      if ((isOwner && !thread.locked) || isAdmin) {
        var editBtn = document.createElement("button");
        editBtn.type = "button";
        editBtn.className = "com-mini-btn";
        editBtn.textContent = t("com.act.edit");
        editBtn.addEventListener("click", function () { openPostDialog(thread); });
        leftGroup.appendChild(editBtn);
      }

      if (isOwner && thread.category === "question" && !thread.locked) {
        var ansBtn = document.createElement("button");
        ansBtn.type = "button";
        ansBtn.className = "com-mini-btn";
        var nextSt = thread.status === "answered" ? "open" : "answered";
        ansBtn.textContent = nextSt === "answered" ? t("com.act.markAnswered") : t("com.act.reopen");
        ansBtn.addEventListener("click", function () {
          handleUpdateThreadStatus(thread.id, nextSt);
        });
        leftGroup.appendChild(ansBtn);
      }

      if (isAdmin || (isOwner && (thread.replyCount || 0) === 0)) {
        var delBtn = document.createElement("button");
        delBtn.type = "button";
        delBtn.className = "com-mini-btn is-danger";
        delBtn.textContent = t("com.act.delete");
        delBtn.addEventListener("click", function () {
          confirmAction(t("com.act.confirmDeleteThread"), function () {
            handleDeleteThread(thread.id);
          });
        });
        leftGroup.appendChild(delBtn);
      }

      actions.appendChild(leftGroup);

      if (isAdmin) {
        var adminGroup = document.createElement("div");
        adminGroup.className = "com-action-group";

        var statusSel = document.createElement("select");
        statusSel.className = "com-admin-select";
        ["open", "answered", "planned", "done", "closed"].forEach(function (st) {
          var opt = document.createElement("option");
          opt.value = st;
          opt.textContent = t("com.status." + st);
          if ((thread.status || "open") === st) opt.selected = true;
          statusSel.appendChild(opt);
        });
        statusSel.addEventListener("change", function () {
          handleUpdateThreadStatus(thread.id, statusSel.value);
        });
        adminGroup.appendChild(statusSel);

        var pinBtn = document.createElement("button");
        pinBtn.type = "button";
        pinBtn.className = "com-mini-btn";
        pinBtn.textContent = thread.pinned ? t("com.act.unpin") : t("com.act.pin");
        pinBtn.addEventListener("click", function () {
          handleToggleThreadFlag(thread.id, "pinned", !thread.pinned);
        });
        adminGroup.appendChild(pinBtn);

        var lockBtn = document.createElement("button");
        lockBtn.type = "button";
        lockBtn.className = "com-mini-btn";
        lockBtn.textContent = thread.locked ? t("com.act.unlock") : t("com.act.lock");
        lockBtn.addEventListener("click", function () {
          handleToggleThreadFlag(thread.id, "locked", !thread.locked);
        });
        adminGroup.appendChild(lockBtn);

        actions.appendChild(adminGroup);
      }

      els.detailCard.appendChild(actions);
    }

    renderReplies();
    updateReplyComposerVisibility();
  }

  function renderReplies() {
    clearNode(els.repliesList);
    if (state.loadingReplies) {
      els.repliesHeading.textContent = t("com.replies.title");
      if (els.repliesSkeleton) els.repliesSkeleton.hidden = false;
      els.repliesPanel.hidden = true;
      els.repliesEmpty.hidden = true;
      return;
    }
    if (els.repliesSkeleton) els.repliesSkeleton.hidden = true;
    var count = state.replies.length;
    els.repliesHeading.textContent = t("com.replies.title") + (count ? " (" + count + ")" : "");
    els.repliesPanel.hidden = count === 0;
    els.repliesEmpty.hidden = count > 0;

    state.replies.forEach(function (reply) {
      var card = document.createElement("article");
      card.className = "com-reply-card";

      var head = document.createElement("div");
      head.className = "com-reply-head";

      var author = document.createElement("div");
      author.className = "com-author-inline";
      var av = document.createElement("span");
      av.className = "com-avatar com-avatar-sm";
      renderAvatar(av, reply.authorName, reply.authorPhoto);
      author.appendChild(av);
      var nm = document.createElement("strong");
      nm.textContent = reply.authorName || "User";
      author.appendChild(nm);
      if (reply.isAdmin || isUserAdmin(reply.authorUid)) {
        author.appendChild(makeBadge(t("com.team"), "com-badge-team"));
      }
      var tm = document.createElement("span");
      tm.style.fontSize = "12.5px";
      tm.style.color = "var(--muted)";
      tm.textContent = "· " + formatRelativeTime(reply.createdAt);
      author.appendChild(tm);
      head.appendChild(author);

      var isOwner = Boolean(state.user && state.user.uid === reply.authorUid);
      var isAdmin = Boolean(state.user && isUserAdmin(state.user.uid));
      if (isOwner || isAdmin) {
        var act = document.createElement("div");
        act.className = "com-action-group";
        var delBtn = document.createElement("button");
        delBtn.type = "button";
        delBtn.className = "com-mini-btn is-danger";
        delBtn.textContent = t("com.act.delete");
        delBtn.addEventListener("click", function () {
          confirmAction(t("com.act.confirmDeleteReply"), function () {
            handleDeleteReply(reply.id);
          });
        });
        act.appendChild(delBtn);
        head.appendChild(act);
      }

      card.appendChild(head);

      var body = document.createElement("div");
      body.className = "com-body";
      renderFormattedBody(body, reply.body || "");
      card.appendChild(body);

      els.repliesList.appendChild(card);
    });
  }

  function confirmAction(message, onConfirm) {
    els.confirmMsg.textContent = message;
    var cleanup = function () {
      els.confirmOk.removeEventListener("click", onOk);
      els.confirmCancel.removeEventListener("click", onCancel);
    };
    var onOk = function () {
      cleanup();
      els.confirmDialog.close();
      onConfirm();
    };
    var onCancel = function () {
      cleanup();
      els.confirmDialog.close();
    };
    els.confirmOk.addEventListener("click", onOk);
    els.confirmCancel.addEventListener("click", onCancel);
    els.confirmDialog.showModal();
  }

  function openPostDialog(threadToEdit) {
    if (!state.user) {
      handleSignIn();
      return;
    }
    state.editingThreadId = threadToEdit ? threadToEdit.id : null;
    els.dialogTitle.textContent = threadToEdit ? t("com.form.editTitle") : t("com.form.newTitle");
    els.dialogSubmit.textContent = threadToEdit ? t("com.form.save") : t("com.form.publish");
    els.formError.hidden = true;

    var cat = threadToEdit ? threadToEdit.category : (state.category !== "all" ? state.category : "question");
    var radio = els.postForm.querySelector('input[name="category"][value="' + cat + '"]');
    if (radio) radio.checked = true;

    els.postTitleInput.value = threadToEdit ? (threadToEdit.title || "") : "";
    els.postBodyInput.value = threadToEdit ? (threadToEdit.body || "") : "";
    els.postDialog.showModal();
    els.postTitleInput.focus();
  }

  function initDemoData() {
    var now = Date.now();
    demoData = {
      threads: [
        {
          id: "sync-spaces-drive",
          category: "question",
          title: "How to sync separate Spaces with different Google Drive accounts?",
          body: "You can connect each Space (for example Personal and Work) to its own Google account so notes and attachments never mix.\n\nWhere is this configured in the app?",
          authorUid: "noteelus-team",
          authorName: "Noteelus",
          authorPhoto: "",
          status: "answered",
          pinned: true,
          locked: false,
          voteCount: 14,
          replyCount: 1,
          createdAt: now - 86400000 * 3,
          updatedAt: now - 86400000 * 2,
          lastActivityAt: now - 3600000 * 5
        },
        {
          id: "reusable-note-templates",
          category: "idea",
          title: "Reusable note templates for trips and monthly budgets",
          body: "Being able to pick a starter template such as `Trip checklist` or `Monthly budget` when creating a new note would save time for recurring itineraries and trackers.",
          authorUid: "noteelus-team",
          authorName: "Noteelus",
          authorPhoto: "",
          status: "planned",
          pinned: false,
          locked: false,
          voteCount: 23,
          replyCount: 1,
          createdAt: now - 86400000 * 2,
          updatedAt: now - 86400000 * 2,
          lastActivityAt: now - 3600000 * 10
        },
        {
          id: "globe-zoom-split-view",
          category: "bug",
          title: "3D Globe map resets zoom level after switching from Split View",
          body: "Steps to reproduce:\n1. Open a note with a ```map``` block in 3D Globe mode.\n2. Zoom into a city.\n3. Switch from Split View to Pretty View.\n\nExpected: the globe keeps the current zoom level and camera position.",
          authorUid: "noteelus-team",
          authorName: "Noteelus",
          authorPhoto: "",
          status: "open",
          pinned: false,
          locked: false,
          voteCount: 7,
          replyCount: 1,
          createdAt: now - 3600000 * 14,
          updatedAt: now - 3600000 * 12,
          lastActivityAt: now - 3600000 * 12
        },
        {
          id: "export-folder-pdf-markdown",
          category: "question",
          title: "Exporting a folder of notes to PDF or Markdown",
          body: "Can I back up or share an entire folder of notes outside Noteelus, including attached photos?",
          authorUid: "noteelus-team",
          authorName: "Noteelus",
          authorPhoto: "",
          status: "open",
          pinned: false,
          locked: false,
          voteCount: 5,
          replyCount: 1,
          createdAt: now - 3600000 * 20,
          updatedAt: now - 3600000 * 18,
          lastActivityAt: now - 3600000 * 18
        }
      ],
      replies: {
        "sync-spaces-drive": [
          {
            id: "r1",
            body: "Open `Settings -> Spaces`, select the Space you want to sync, and click Connect Google Drive. Each Space keeps its own independent OAuth token and Drive folder.",
            authorUid: "noteelus-team",
            authorName: "Noteelus",
            authorPhoto: "",
            isAdmin: true,
            createdAt: now - 3600000 * 5,
            updatedAt: now - 3600000 * 5
          }
        ],
        "reusable-note-templates": [
          {
            id: "r2",
            body: "Upvote this post or reply below with the templates you would use most often (travel itinerary, expense log, packing list, weekly review).",
            authorUid: "noteelus-team",
            authorName: "Noteelus",
            authorPhoto: "",
            isAdmin: true,
            createdAt: now - 3600000 * 10,
            updatedAt: now - 3600000 * 10
          }
        ],
        "globe-zoom-split-view": [
          {
            id: "r3",
            body: "Tracked for an upcoming release so the 3D globe camera state persists when toggling between Split View and Pretty View.",
            authorUid: "noteelus-team",
            authorName: "Noteelus",
            authorPhoto: "",
            isAdmin: true,
            createdAt: now - 3600000 * 12,
            updatedAt: now - 3600000 * 12
          }
        ],
        "export-folder-pdf-markdown": [
          {
            id: "r4",
            body: "Yes. Right-click (or long-press) any folder or Space and choose `Export -> Folder (.zip)` to export all Markdown files and attachments, or export an individual note as `.md`, `.png`, or `.pdf`.",
            authorUid: "noteelus-team",
            authorName: "Noteelus",
            authorPhoto: "",
            isAdmin: true,
            createdAt: now - 3600000 * 18,
            updatedAt: now - 3600000 * 18
          }
        ]
      }
    };
  }

  async function initFirebase() {
    var base = "https://www.gstatic.com/firebasejs/" + FIREBASE_VER + "/";
    var authImport = import(base + "firebase-auth.js");
    var coreMods = await Promise.all([
      import(base + "firebase-app.js"),
      import(base + "firebase-firestore.js")
    ]);
    var appMod = coreMods[0];
    var fsMod = coreMods[1];

    var app = appMod.initializeApp(cfg);
    if (appCheckKey) {
      import(base + "firebase-app-check.js").then(function (acMod) {
        acMod.initializeAppCheck(app, {
          provider: new acMod.ReCaptchaV3Provider(appCheckKey),
          isTokenAutoRefreshEnabled: true
        });
      }).catch(function () {});
    }

    var db = fsMod.getFirestore(app);
    fb = { app: app, auth: null, db: db, provider: null, authMod: null, fsMod: fsMod, authReady: null };

    fb.authReady = authImport.then(function (authMod) {
      var auth = authMod.getAuth(app);
      var provider = new authMod.GoogleAuthProvider();
      provider.setCustomParameters({ prompt: "select_account" });
      fb.auth = auth;
      fb.provider = provider;
      fb.authMod = authMod;

      authMod.getRedirectResult(auth).catch(function () {});

      authMod.onAuthStateChanged(auth, function (user) {
        state.user = user || null;
        state.authResolved = true;
        try {
          if (state.user) localStorage.setItem("noteelus_com_auth_hint", "1");
          else localStorage.removeItem("noteelus_com_auth_hint");
        } catch (_) {}
        loadLocalVotes(state.user ? state.user.uid : null);
        updateAuthBar();
        if (state.activeThreadId && state.activeThread) {
          reconcileActiveThreadVote().then(function () {
            if (state.activeThreadId && state.activeThread) {
              renderDetailView();
            }
          });
        } else if (!state.activeThreadId && state.hasLoaded) {
          renderThreadList();
        }
      });
    }).catch(function () {
      state.authResolved = true;
      updateAuthBar();
    });
  }

  async function mapFirestoreError(err) {
    var code = err && err.code ? String(err.code) : "";
    if (code.indexOf("permission-denied") !== -1 && fb && state.user) {
      try {
        var rlSnap = await fb.fsMod.getDoc(fb.fsMod.doc(fb.db, "rateLimits", state.user.uid));
        if (rlSnap.exists()) {
          var rl = rlSnap.data();
          if (rl && rl.banned) return t("com.err.banned");
          if (rl && rl.lastPostAt && Date.now() - toMillis(rl.lastPostAt) < 22000) {
            return t("com.err.cooldown");
          }
        }
      } catch (_) {}
    }
    return t("com.err.generic");
  }

  async function handleSignIn() {
    if (useDemoMode) {
      state.user = { uid: "demo-guest", displayName: "Demo User", photoURL: "" };
      loadLocalVotes(state.user.uid);
      updateAuthBar();
      renderThreadList();
      if (state.activeThreadId && state.activeThread) renderDetailView();
      return;
    }
    if (!fb) return;
    if (!fb.auth && fb.authReady) {
      await fb.authReady;
    }
    if (!fb.auth) return;
    try {
      await fb.authMod.signInWithPopup(fb.auth, fb.provider);
    } catch (err) {
      if (err && (err.code === "auth/popup-blocked" || err.code === "auth/operation-not-supported-in-this-environment")) {
        showToast(t("com.err.popupBlocked"));
        await fb.authMod.signInWithRedirect(fb.auth, fb.provider);
      } else if (err && err.code !== "auth/popup-closed-by-user") {
        showToast(t("com.err.generic"));
      }
    }
  }

  async function handleSignOut() {
    if (useDemoMode) {
      state.user = null;
      state.votedIds = new Set();
      updateAuthBar();
      renderThreadList();
      if (state.activeThreadId && state.activeThread) renderDetailView();
      return;
    }
    if (!fb || !fb.auth) return;
    await fb.authMod.signOut(fb.auth);
  }

  async function loadThreads(append) {
    if (append && state.loading) return;
    var seq = ++loadSeq;
    if (useDemoMode) {
      state.threads = demoData.threads.slice();
      state.hasMore = false;
      state.loading = false;
      state.hasLoaded = true;
      renderThreadList();
      return;
    }
    if (!fb) return;
    state.loading = true;
    if (!append) {
      state.threads = [];
      state.lastDoc = null;
      state.hasMore = false;
      state.hasLoaded = false;
      if (els.skeleton) els.skeleton.hidden = false;
      els.feed.hidden = true;
      clearNode(els.threadList);
      els.empty.hidden = true;
      els.loadMoreBtn.hidden = true;
    } else {
      els.loadMoreBtn.disabled = true;
    }

    var fs = fb.fsMod;
    var orderField = state.sort === "votes" ? "voteCount" : "lastActivityAt";
    var colRef = fs.collection(fb.db, "threads");
    var constraints = [];
    if (state.category !== "all") {
      constraints.push(fs.where("category", "==", state.category));
    }
    constraints.push(fs.orderBy(orderField, "desc"));
    if (append && state.lastDoc) {
      constraints.push(fs.startAfter(state.lastDoc));
    }
    constraints.push(fs.limit(PAGE_SIZE));

    try {
      var snap = await fs.getDocs(fs.query.apply(null, [colRef].concat(constraints)));
      if (seq !== loadSeq) return;
      var docs = snap.docs.map(function (d) {
        return Object.assign({ id: d.id }, d.data());
      });
      state.threads = append ? state.threads.concat(docs) : docs;
      state.lastDoc = snap.docs.length ? snap.docs[snap.docs.length - 1] : null;
      state.hasMore = snap.docs.length === PAGE_SIZE;
    } catch (err) {
      if (seq !== loadSeq) return;
      if (err && err.code === "failed-precondition") {
        try {
          var fallbackSnap = await fs.getDocs(fs.query(colRef, fs.orderBy("lastActivityAt", "desc"), fs.limit(50)));
          if (seq !== loadSeq) return;
          state.threads = fallbackSnap.docs.map(function (d) {
            return Object.assign({ id: d.id }, d.data());
          });
          state.lastDoc = null;
          state.hasMore = false;
        } catch (_) {
          if (seq === loadSeq) showToast(t("com.err.generic"));
        }
      } else {
        showToast(t("com.err.generic"));
      }
    } finally {
      if (seq === loadSeq) {
        state.loading = false;
        state.hasLoaded = true;
        els.loadMoreBtn.disabled = false;
        renderThreadList();
      }
    }
  }

  async function reconcileActiveThreadVote() {
    if (useDemoMode || !fb || !state.user || !state.activeThreadId) return;
    try {
      var voteSnap = await fb.fsMod.getDoc(
        fb.fsMod.doc(fb.db, "threads", state.activeThreadId, "votes", state.user.uid)
      );
      if (voteSnap.exists()) state.votedIds.add(state.activeThreadId);
      else state.votedIds.delete(state.activeThreadId);
      saveLocalVotes(state.user.uid);
    } catch (_) {}
  }

  async function openThread(threadId, updateHistory) {
    var seq = ++detailSeq;
    state.activeThreadId = threadId;
    if (updateHistory) syncUrl();
    document.documentElement.removeAttribute("data-com-view");
    els.listView.hidden = true;
    els.detailView.hidden = false;

    if (useDemoMode) {
      var found = demoData.threads.find(function (th) { return th.id === threadId; });
      if (!found) {
        showToast(t("com.err.notFound"));
        closeDetail(true);
        return;
      }
      state.activeThread = found;
      state.replies = (demoData.replies[threadId] || []).slice();
      state.loadingDetail = false;
      state.loadingReplies = false;
      renderDetailView();
      window.scrollTo({ top: 0, behavior: "auto" });
      return;
    }
    if (!fb) return;

    var cached = state.threads.find(function (th) { return th.id === threadId; });
    if (cached) {
      state.activeThread = cached;
      state.replies = [];
      state.loadingDetail = false;
      state.loadingReplies = true;
      renderDetailView();
      window.scrollTo({ top: 0, behavior: "auto" });
    } else {
      state.activeThread = null;
      state.replies = [];
      state.loadingDetail = true;
      state.loadingReplies = true;
      if (els.detailSkeleton) els.detailSkeleton.hidden = false;
      els.detailCard.hidden = true;
      if (els.repliesSection) els.repliesSection.hidden = true;
    }

    var fs = fb.fsMod;
    try {
      var results = await Promise.all([
        fs.getDoc(fs.doc(fb.db, "threads", threadId)),
        fs.getDocs(
          fs.query(
            fs.collection(fb.db, "threads", threadId, "replies"),
            fs.orderBy("createdAt", "asc"),
            fs.limit(REPLIES_PAGE_SIZE)
          )
        ),
        reconcileActiveThreadVote()
      ]);
      if (seq !== detailSeq) return;
      var snap = results[0];
      var repSnap = results[1];
      if (!snap.exists()) {
        state.loadingDetail = false;
        state.loadingReplies = false;
        showToast(t("com.err.notFound"));
        closeDetail(true);
        return;
      }
      state.activeThread = Object.assign({ id: snap.id }, snap.data());
      state.replies = repSnap.docs.map(function (d) {
        return Object.assign({ id: d.id }, d.data());
      });
      state.loadingDetail = false;
      state.loadingReplies = false;
      renderDetailView();
      if (!cached) window.scrollTo({ top: 0, behavior: "auto" });
    } catch (_) {
      if (seq !== detailSeq) return;
      state.loadingDetail = false;
      state.loadingReplies = false;
      if (els.detailSkeleton) els.detailSkeleton.hidden = true;
      showToast(t("com.err.generic"));
      if (!state.activeThread) {
        closeDetail(true);
      } else {
        renderReplies();
      }
    }
  }

  function closeDetail(updateHistory) {
    ++detailSeq;
    document.documentElement.removeAttribute("data-com-view");
    state.activeThreadId = null;
    state.activeThread = null;
    state.replies = [];
    state.loadingDetail = false;
    state.loadingReplies = false;
    if (els.detailSkeleton) els.detailSkeleton.hidden = true;
    els.detailView.hidden = true;
    els.listView.hidden = false;
    if (updateHistory) syncUrl();
    if (!state.hasLoaded) loadThreads(false);
    else renderThreadList();
  }

  async function handleToggleVote(threadId) {
    if (!state.user) {
      handleSignIn();
      return;
    }

    var target = state.threads.find(function (th) { return th.id === threadId; });
    if (!target && state.activeThread && state.activeThread.id === threadId) {
      target = state.activeThread;
    }
    if (!target) return;

    if (useDemoMode) {
      var already = state.votedIds.has(threadId);
      if (already) {
        state.votedIds.delete(threadId);
        target.voteCount = Math.max(0, (target.voteCount || 0) - 1);
      } else {
        state.votedIds.add(threadId);
        target.voteCount = (target.voteCount || 0) + 1;
      }
      saveLocalVotes(state.user.uid);
      if (state.activeThreadId === threadId) renderDetailView();
      else renderThreadList();
      return;
    }

    var fs = fb.fsMod;
    var uid = state.user.uid;
    var threadRef = fs.doc(fb.db, "threads", threadId);
    var voteRef = fs.doc(fb.db, "threads", threadId, "votes", uid);

    try {
      var voteSnap = await fs.getDoc(voteRef);
      var hasVoted = voteSnap.exists();
      var batch = fs.writeBatch(fb.db);
      if (hasVoted) {
        batch.delete(voteRef);
        batch.update(threadRef, { voteCount: fs.increment(-1) });
        await batch.commit();
        state.votedIds.delete(threadId);
        target.voteCount = Math.max(0, (target.voteCount || 0) - 1);
      } else {
        batch.set(voteRef, { createdAt: fs.serverTimestamp() });
        batch.update(threadRef, { voteCount: fs.increment(1) });
        await batch.commit();
        state.votedIds.add(threadId);
        target.voteCount = (target.voteCount || 0) + 1;
      }
      saveLocalVotes(uid);
      if (state.activeThread && state.activeThread.id === threadId) {
        state.activeThread.voteCount = target.voteCount;
        renderDetailView();
      } else {
        renderThreadList();
      }
    } catch (err) {
      showToast(await mapFirestoreError(err));
    }
  }

  async function handleSubmitPost(e) {
    e.preventDefault();
    if (!state.user) return;
    var catInput = els.postForm.querySelector('input[name="category"]:checked');
    var category = catInput ? catInput.value : "question";
    var title = els.postTitleInput.value.trim();
    var body = els.postBodyInput.value.trim();

    if (title.length < 5 || title.length > 140) {
      els.formError.textContent = t("com.err.titleShort");
      els.formError.hidden = false;
      return;
    }
    if (body.length < 10 || body.length > 4000) {
      els.formError.textContent = t("com.err.bodyShort");
      els.formError.hidden = false;
      return;
    }
    els.formError.hidden = true;
    els.dialogSubmit.disabled = true;

    try {
      if (useDemoMode) {
        var now = Date.now();
        if (state.editingThreadId) {
          var ex = demoData.threads.find(function (th) { return th.id === state.editingThreadId; });
          if (ex) {
            ex.category = category;
            ex.title = title;
            ex.body = body;
            ex.updatedAt = now;
          }
          els.postDialog.close();
          if (state.activeThreadId === state.editingThreadId) renderDetailView();
          else renderThreadList();
        } else {
          var newId = "demo-" + now;
          var newThread = {
            id: newId,
            category: category,
            title: title,
            body: body,
            authorUid: state.user.uid,
            authorName: state.user.displayName || "Demo User",
            authorPhoto: state.user.photoURL || "",
            status: "open",
            pinned: false,
            locked: false,
            voteCount: 0,
            replyCount: 0,
            createdAt: now,
            updatedAt: now,
            lastActivityAt: now
          };
          demoData.threads.unshift(newThread);
          demoData.replies[newId] = [];
          els.postDialog.close();
          await loadThreads(false);
          await openThread(newId, true);
        }
        return;
      }

      var fs = fb.fsMod;
      if (state.editingThreadId) {
        await fs.updateDoc(fs.doc(fb.db, "threads", state.editingThreadId), {
          category: category,
          title: title,
          body: body,
          updatedAt: fs.serverTimestamp()
        });
        els.postDialog.close();
        await openThread(state.editingThreadId, false);
        await loadThreads(false);
      } else {
        var threadRef = fs.doc(fs.collection(fb.db, "threads"));
        var batch = fs.writeBatch(fb.db);
        var nowTs = fs.serverTimestamp();
        batch.set(threadRef, {
          category: category,
          title: title,
          body: body,
          authorUid: state.user.uid,
          authorName: (state.user.displayName || "User").slice(0, 60),
          authorPhoto: (/^https:\/\/lh[0-9]*\.googleusercontent\.com\//i.test(state.user.photoURL || "") ? state.user.photoURL : "").slice(0, 300),
          status: "open",
          pinned: false,
          locked: false,
          voteCount: 0,
          replyCount: 0,
          lastReplyId: "",
          lastDeletedReplyId: "",
          createdAt: nowTs,
          updatedAt: nowTs,
          lastActivityAt: nowTs
        });
        if (!isUserAdmin(state.user.uid)) {
          batch.set(fs.doc(fb.db, "rateLimits", state.user.uid), { lastPostAt: nowTs, lastDocId: threadRef.id }, { merge: true });
        }
        await batch.commit();
        els.postDialog.close();
        await loadThreads(false);
        await openThread(threadRef.id, true);
      }
    } catch (err) {
      els.formError.textContent = await mapFirestoreError(err);
      els.formError.hidden = false;
    } finally {
      els.dialogSubmit.disabled = false;
    }
  }

  async function handleSubmitReply(e) {
    e.preventDefault();
    if (!state.user || !state.activeThreadId) return;
    var body = els.replyInput.value.trim();
    if (body.length < 2 || body.length > 3000) return;

    els.replySubmit.disabled = true;
    try {
      if (useDemoMode) {
        var now = Date.now();
        var list = demoData.replies[state.activeThreadId] || (demoData.replies[state.activeThreadId] = []);
        list.push({
          id: "r-" + now,
          body: body,
          authorUid: state.user.uid,
          authorName: state.user.displayName || "Demo User",
          authorPhoto: state.user.photoURL || "",
          isAdmin: isUserAdmin(state.user.uid),
          createdAt: now,
          updatedAt: now
        });
        state.activeThread.replyCount = list.length;
        state.activeThread.lastActivityAt = now;
        els.replyInput.value = "";
        await openThread(state.activeThreadId, false);
        return;
      }

      var fs = fb.fsMod;
      var threadId = state.activeThreadId;
      var threadRef = fs.doc(fb.db, "threads", threadId);
      var replyRef = fs.doc(fs.collection(fb.db, "threads", threadId, "replies"));
      var batch = fs.writeBatch(fb.db);
      var nowTs = fs.serverTimestamp();

      batch.set(replyRef, {
        body: body,
        authorUid: state.user.uid,
        authorName: (state.user.displayName || "User").slice(0, 60),
        authorPhoto: (state.user.photoURL || "").slice(0, 300),
        isAdmin: isUserAdmin(state.user.uid),
        createdAt: nowTs,
        updatedAt: nowTs
      });
      batch.update(threadRef, {
        replyCount: fs.increment(1),
        lastActivityAt: nowTs,
        lastReplyId: replyRef.id
      });
      if (!isUserAdmin(state.user.uid)) {
        batch.set(fs.doc(fb.db, "rateLimits", state.user.uid), { lastPostAt: nowTs, lastDocId: replyRef.id }, { merge: true });
      }
      await batch.commit();
      els.replyInput.value = "";
      await openThread(threadId, false);
    } catch (err) {
      showToast(await mapFirestoreError(err));
    } finally {
      els.replySubmit.disabled = false;
    }
  }

  async function handleDeleteReply(replyId) {
    if (!state.activeThreadId) return;
    try {
      if (useDemoMode) {
        var list = demoData.replies[state.activeThreadId] || [];
        demoData.replies[state.activeThreadId] = list.filter(function (r) { return r.id !== replyId; });
        state.activeThread.replyCount = demoData.replies[state.activeThreadId].length;
        await openThread(state.activeThreadId, false);
        return;
      }
      var fs = fb.fsMod;
      var threadId = state.activeThreadId;
      var batch = fs.writeBatch(fb.db);
      batch.delete(fs.doc(fb.db, "threads", threadId, "replies", replyId));
      batch.update(fs.doc(fb.db, "threads", threadId), {
        replyCount: fs.increment(-1),
        lastDeletedReplyId: replyId
      });
      await batch.commit();
      await openThread(threadId, false);
    } catch (err) {
      showToast(await mapFirestoreError(err));
    }
  }

  async function handleDeleteThread(threadId) {
    try {
      if (useDemoMode) {
        demoData.threads = demoData.threads.filter(function (th) { return th.id !== threadId; });
        delete demoData.replies[threadId];
        closeDetail(true);
        await loadThreads(false);
        return;
      }
      await fb.fsMod.deleteDoc(fb.fsMod.doc(fb.db, "threads", threadId));
      state.threads = state.threads.filter(function (th) { return th.id !== threadId; });
      closeDetail(true);
    } catch (err) {
      showToast(await mapFirestoreError(err));
    }
  }

  async function handleUpdateThreadStatus(threadId, status) {
    try {
      if (useDemoMode) {
        if (state.activeThread && state.activeThread.id === threadId) {
          state.activeThread.status = status;
          renderDetailView();
        }
        return;
      }
      var fs = fb.fsMod;
      await fs.updateDoc(fs.doc(fb.db, "threads", threadId), {
        status: status,
        updatedAt: fs.serverTimestamp()
      });
      if (state.activeThread && state.activeThread.id === threadId) {
        state.activeThread.status = status;
        renderDetailView();
      }
      var inList = state.threads.find(function (th) { return th.id === threadId; });
      if (inList) inList.status = status;
    } catch (err) {
      showToast(await mapFirestoreError(err));
    }
  }

  async function handleToggleThreadFlag(threadId, field, value) {
    try {
      if (useDemoMode) {
        if (state.activeThread && state.activeThread.id === threadId) {
          state.activeThread[field] = value;
          renderDetailView();
        }
        return;
      }
      var fs = fb.fsMod;
      var payload = { updatedAt: fs.serverTimestamp() };
      payload[field] = value;
      await fs.updateDoc(fs.doc(fb.db, "threads", threadId), payload);
      if (state.activeThread && state.activeThread.id === threadId) {
        state.activeThread[field] = value;
        renderDetailView();
      }
      var inList = state.threads.find(function (th) { return th.id === threadId; });
      if (inList) inList[field] = value;
    } catch (err) {
      showToast(await mapFirestoreError(err));
    }
  }

  function wireEvents() {
    els.signinBtn.addEventListener("click", handleSignIn);
    els.replySigninBtn.addEventListener("click", handleSignIn);
    els.signoutBtn.addEventListener("click", handleSignOut);
    els.newBtn.addEventListener("click", function () { openPostDialog(null); });
    els.demoClose.addEventListener("click", function () { els.demoBanner.hidden = true; });

    var closeFilterMenu = function (restoreFocus) {
      if (!els.filterPopover || els.filterPopover.hidden) return;
      els.filterPopover.hidden = true;
      els.filterTrigger.setAttribute("aria-expanded", "false");
      if (restoreFocus) els.filterTrigger.focus();
    };

    var openFilterMenu = function (focusTarget) {
      if (!els.filterPopover) return;
      els.filterPopover.hidden = false;
      els.filterTrigger.setAttribute("aria-expanded", "true");
      if (focusTarget) focusTarget.focus();
    };

    if (els.filterTrigger && els.filterPopover) {
      els.filterTrigger.addEventListener("click", function (e) {
        e.stopPropagation();
        if (els.filterPopover.hidden) openFilterMenu(null);
        else closeFilterMenu(false);
      });

      els.filterTrigger.addEventListener("keydown", function (e) {
        if (e.key === "ArrowDown" || e.key === "ArrowUp") {
          e.preventDefault();
          var selected = els.filterPopover.querySelector('[aria-selected="true"]');
          var fallback = e.key === "ArrowUp" ? els.catBtns[els.catBtns.length - 1] : els.catBtns[0];
          openFilterMenu(selected || fallback);
        }
      });

      els.catBtns.forEach(function (btn, idx) {
        btn.addEventListener("click", function () {
          state.category = btn.getAttribute("data-cat") || "all";
          updateToolbarControls();
          closeFilterMenu(true);
          syncUrl();
          loadThreads(false);
        });
        btn.addEventListener("keydown", function (e) {
          if (e.key === "ArrowDown") {
            e.preventDefault();
            els.catBtns[(idx + 1) % els.catBtns.length].focus();
          } else if (e.key === "ArrowUp") {
            e.preventDefault();
            els.catBtns[(idx - 1 + els.catBtns.length) % els.catBtns.length].focus();
          } else if (e.key === "Escape") {
            e.preventDefault();
            closeFilterMenu(true);
          }
        });
      });

      document.addEventListener("click", function (e) {
        if (els.filterMenu && !els.filterMenu.contains(e.target)) closeFilterMenu(false);
      });
      document.addEventListener("keydown", function (e) {
        if (e.key === "Escape") closeFilterMenu(false);
      });
    }

    els.sortBtns.forEach(function (btn) {
      btn.addEventListener("click", function () {
        state.sort = btn.getAttribute("data-sort") === "votes" ? "votes" : "recent";
        updateToolbarControls();
        syncUrl();
        loadThreads(false);
      });
    });

    els.loadMoreBtn.addEventListener("click", function () { loadThreads(true); });
    els.backBtn.addEventListener("click", function () { closeDetail(true); });
    els.replyForm.addEventListener("submit", handleSubmitReply);

    els.dialogClose.addEventListener("click", function () { els.postDialog.close(); });
    els.dialogCancel.addEventListener("click", function () { els.postDialog.close(); });
    els.postForm.addEventListener("submit", handleSubmitPost);

    window.addEventListener("popstate", function () {
      readUrlState();
      updateToolbarControls();
      if (state.activeThreadId) {
        openThread(state.activeThreadId, false);
      } else {
        closeDetail(false);
      }
    });

    document.addEventListener("noteelus:langchange", function () {
      updateToolbarControls();
      if (cachedPublicStats) renderPublicStats(cachedPublicStats);
      if (state.activeThreadId && state.activeThread) {
        renderDetailView();
      } else if (!state.activeThreadId && state.hasLoaded) {
        renderThreadList();
      }
    });
  }

  var PUB_STATS_CACHE_KEY = "noteelus_pub_stats_v1";
  var PUB_STATS_TTL_MS = 30 * 60 * 1000;
  var cachedPublicStats = null;

  function formatStatNum(val) {
    var n = Number(val);
    if (!isFinite(n)) return "—";
    try {
      return new Intl.NumberFormat(currentLang()).format(n);
    } catch (_) {
      return String(n);
    }
  }

  function renderPublicStats(data) {
    if (!els.publicStats || !data || typeof data.downloadsTotal !== "number") return;
    cachedPublicStats = data;
    if (els.statDownloads) els.statDownloads.textContent = formatStatNum(data.downloadsTotal);
    if (els.statVersion) els.statVersion.textContent = data.latestVersion || "—";
    if (els.statReleases) els.statReleases.textContent = formatStatNum(data.releasesCount || 0);
    if (els.statDiscussions) els.statDiscussions.textContent = formatStatNum(data.threadsTotal || 0);
    var shipped = Number(data.ideasShipped || 0);
    if (els.statShippedWrap && els.statShipped) {
      if (shipped > 0) {
        els.statShipped.textContent = formatStatNum(shipped);
        els.statShippedWrap.hidden = false;
      } else {
        els.statShippedWrap.hidden = true;
      }
    }
    els.publicStats.hidden = false;
  }

  function loadPublicStats() {
    if (!els.publicStats) return;
    if (useDemoMode) {
      renderPublicStats({
        downloadsTotal: 844,
        latestVersion: "v1.0.254",
        releasesCount: 146,
        threadsTotal: 12,
        ideasShipped: 3
      });
      return;
    }
    try {
      var raw = sessionStorage.getItem(PUB_STATS_CACHE_KEY);
      if (raw) {
        var parsed = JSON.parse(raw);
        if (parsed && parsed.ts && Date.now() - parsed.ts < PUB_STATS_TTL_MS && parsed.data) {
          renderPublicStats(parsed.data);
          return;
        }
      }
    } catch (_) {}
    if (!fb || !fb.db || !fb.fsMod) return;
    fb.fsMod.getDoc(fb.fsMod.doc(fb.db, "publicStats", "summary")).then(function (snap) {
      if (!snap.exists()) return;
      var data = snap.data();
      if (!data) return;
      try {
        sessionStorage.setItem(PUB_STATS_CACHE_KEY, JSON.stringify({ ts: Date.now(), data: data }));
      } catch (_) {}
      renderPublicStats(data);
    }).catch(function () {});
  }

  async function boot() {
    wireEvents();
    readUrlState();
    updateToolbarControls();
    updateAuthBar();

    if (!isConfigured && !useDemoMode) {
      state.authResolved = true;
      updateAuthBar();
      document.documentElement.removeAttribute("data-com-view");
      if (els.skeleton) els.skeleton.hidden = true;
      els.detailView.hidden = true;
      els.setupCard.hidden = false;
      els.listView.hidden = true;
      return;
    }

    if (useDemoMode) {
      state.authResolved = true;
      updateAuthBar();
      initDemoData();
      loadPublicStats();
      if (state.activeThreadId) {
        state.threads = demoData.threads.slice();
        state.hasLoaded = true;
        await openThread(state.activeThreadId, false);
      } else {
        await loadThreads(false);
      }
      return;
    }

    if (state.activeThreadId) {
      els.listView.hidden = true;
      els.detailView.hidden = false;
      if (els.detailSkeleton) els.detailSkeleton.hidden = false;
      els.detailCard.hidden = true;
      if (els.repliesSection) els.repliesSection.hidden = true;
      document.documentElement.removeAttribute("data-com-view");
    }

    try {
      await initFirebase();
      loadPublicStats();
      if (state.activeThreadId) {
        await openThread(state.activeThreadId, false);
      } else {
        await loadThreads(false);
      }
    } catch (_) {
      state.authResolved = true;
      updateAuthBar();
      document.documentElement.removeAttribute("data-com-view");
      if (els.skeleton) els.skeleton.hidden = true;
      els.detailView.hidden = true;
      els.setupCard.hidden = false;
      els.listView.hidden = true;
    }
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", boot);
  } else {
    boot();
  }
})();
