/* Original EN/FR bilingual dictionary for Noteelus editorial site. */
(function () {
  var dict = {
    en: {
      "nav.syntax": "Syntax",
      "nav.maps": "Maps",
      "nav.spaces": "Spaces",
      "nav.security": "Privacy",
      "nav.releases": "Releases",
      "nav.download": "Download",
      "hero.meta.left": "LOCAL-FIRST NOTEBOOK · KOTLIN MULTIPLATFORM",
      "hero.meta.right": "macOS · Windows · Android · iOS soon",
      "hero.title": "Plain-text notes that <em>calculate, map &amp; seal</em>.",
      "hero.sub": "Noteelus pairs human-readable Markdown with live table math, interactive charts, offline 3D travel globes and client-side encrypted vaults — stored directly on your own devices.",
      "hero.cta": "Download Beta",
      "hero.try": "Try live syntax",
      "deck.t1.idx": "01 / WORKSPACE",
      "deck.t1.lbl": "Split View & Formulas",
      "deck.t2.idx": "02 / CARTOGRAPHY",
      "deck.t2.lbl": "Offline 3D & 2D Maps",
      "deck.t3.idx": "03 / ORGANIZATION",
      "deck.t3.lbl": "Arc-Style Spaces",
      "deck.t4.idx": "04 / ENCRYPTION",
      "deck.t4.lbl": "Zero-Knowledge Vault",
      "deck.c1": "Explorer, syntax-highlighted editor and live Pretty view side by side.",
      "deck.c2": "Natural Earth coastlines and 7,467 built-in cities — zero API key.",
      "deck.c3": "Dedicated folder trees, accent colors and optional Drive accounts per Space.",
      "deck.c4": "Lock sensitive containers individually with their own password and recovery key.",
      "ch1.num": "01 / PROGRAMMABLE TEXT",
      "ch1.title": "Write Markdown. Get a live spreadsheet.",
      "ch1.lede": "Type regular tables and ::var fields — Noteelus evaluates formulas inline while you edit, updates cross-note totals and redraws charts on every keystroke. Try editing the numbers below:",
      "ch1.live": "LIVE SANDBOX",
      "ch1.rem": "Remaining:",
      "ch1.chart": "Planned vs Spent ($)",
      "ch2.num": "02 / OFFLINE CARTOGRAPHY",
      "ch2.title": "Travel itineraries mapped right inside the note.",
      "ch2.lede": "Embed a 3D dotted globe or a 2D architectural blueprint using a plain Markdown fence. Noteelus bundles Natural Earth coastlines and 7,467 cities, extracts GPS from photo EXIF metadata and frames camera views for crisp PDF export.",
      "ch2.m.motion": "Motion",
      "ch2.m.3d": "3D Dotted Globe",
      "ch2.m.2d": "2D Blueprint",
      "ch2.f1.t": "Zero External API",
      "ch2.f1.d": "100% offline vector atlas bundled inside the app, including cut-paper continent shadows.",
      "ch2.f2.t": "Photo EXIF Parsing",
      "ch2.f2.d": "Drop trip photos to automatically detect coordinates and shooting dates on your device.",
      "ch2.f3.t": "Persistent Camera",
      "ch2.f3.d": "Pan, zoom and save the exact globe angle directly into the Markdown header.",
      "ch3.num": "03 / SPACES & MEDIA",
      "ch3.title": "Separate contexts. One unified library.",
      "ch3.lede": "Group containers and folders into distinct Spaces — Personal, Work, Travel — each with its own accent palette and optional Google Drive account. Below, manage every image, GIF, video, audio memo and PDF from one gallery.",
      "ch3.g.title": "Unified Files Gallery",
      "ch3.g.desc": "Filter attachments by type, trace back which notes reference each file, and insert existing media into new notes without duplicating bytes on disk.",
      "ch4.num": "04 / LOCAL-FIRST SECURITY",
      "ch4.title": "Private by architecture, sealed at rest.",
      "ch4.lede": "Noteelus runs without user accounts or central servers. When you need extra protection for sensitive folders, container encryption seals titles, text and files before storage or sync.",
      "ch4.l1.t": "LAYER 01 · ON YOUR DEVICE",
      "ch4.l1.h": "Plain SQLite & open exports",
      "ch4.l1.p": "Everything writes locally first. Export any note as .md, .png or .pdf, or export an entire Space as .zip anytime.",
      "ch4.l2.t": "LAYER 02 · SEALED CONTAINERS",
      "ch4.l2.h": "Authenticated client-side vault",
      "ch4.l2.p": "Per-container password plus a one-time recovery key. Locked containers show only their name and a padlock.",
      "ch4.l3.t": "LAYER 03 · OPTIONAL SYNC",
      "ch4.l3.h": "Direct Google Drive (drive.file)",
      "ch4.l3.p": "Uses only the non-sensitive drive.file scope — Noteelus touches solely the folder it creates, directly between your device and Google.",
      "ch5.num": "05 / CRAFT & PLATFORMS",
      "ch5.title": "Four themes. Desktop and pocket.",
      "ch5.lede": "One shared Kotlin Multiplatform engine delivers identical rendering across macOS, Windows and Android — with iPhone and iPad on the way.",
      "ch5.t.title": "Light + Graphite, Ink & Moka",
      "ch5.t.desc": "Calibrated contrast across four themes and five Space accent swatches.",
      "ch5.m.title": "Android & Desktop Sync",
      "ch5.m.desc": "Touch-tuned reading bar on phones paired with multi-pane split editing on desktop.",
      "idx.1.t": "Print-Ready PDF & PNG",
      "idx.1.d": "Export clean Light-paper plates of any note, including tables, charts and maps.",
      "idx.2.t": "Daily Local ZIP Backups",
      "idx.2.d": "Schedule automatic snapshots to any local folder or external drive.",
      "idx.3.t": "Direct Pane Editing",
      "idx.3.d": "Drag block handles, toggle checkboxes and edit table cells directly in Pretty view.",
      "idx.4.t": "Cross-Note Variables",
      "idx.4.d": "Reference live $var totals from one note cleanly inside an overview note.",
      "idx.5.t": "English & Français",
      "idx.5.d": "Switch the entire workspace language instantly in Settings without restarting.",
      "idx.6.t": "Zero Lock-In",
      "idx.6.d": "Standard Markdown files and attachments leave cleanly whenever you ask.",
      "qa.1.q": "Does Noteelus require an account or subscription?",
      "qa.1.a": "No. Noteelus is free, has no login wall and connects to zero Noteelus servers.",
      "qa.2.q": "What can Google Drive sync access?",
      "qa.2.a": "Only the dedicated Noteelus folder it creates, thanks to Google's non-sensitive drive.file permission.",
      "qa.3.q": "What happens if I forget a Vault password?",
      "qa.3.a": "Use the one-time recovery key generated when sealing the container. Nobody else — including the developer — can decrypt it.",
      "qa.4.q": "Why are beta installers unsigned?",
      "qa.4.a": "During independent beta, macOS Gatekeeper and Windows SmartScreen may show a prompt. Our Download page walks through opening them in two clicks.",
      "close.title": "Ready when your notes matter.",
      "close.sub": "Free local-first builds for macOS, Windows and Android.",
      "close.cta": "Go to Downloads",
      "dl.h1": "Download Noteelus",
      "dl.sub": "Select your operating system below. Zero telemetry, zero account required.",
      "dl.rec": "Detected platform:",
      "dl.all": "View all GitHub Releases",
      "dl.guide": "Beta first-launch guide",
      "dl.mac.btn": "Download .pkg",
      "dl.win.btn": "Download .exe",
      "dl.and.btn": "Download .apk",
      "dl.mac.desc": "Native Apple Silicon installer (M1–M4) with bundled runtime.",
      "dl.win.desc": "Windows 10 & 11 64-bit standalone installer.",
      "dl.and.desc": "Universal Android APK with full offline engine and Drive sync.",
      "dl.mac.guide": "Double-click the <code>.pkg</code>. If macOS Gatekeeper blocks an unverified developer, open <b>System Settings → Privacy &amp; Security</b> and click <b>Open Anyway</b>.",
      "dl.win.guide": "Launch the <code>.exe</code>. If Windows SmartScreen appears, click <b>More info</b> → <b>Run anyway</b>.",
      "dl.and.guide": "Open the <code>.apk</code> on Android and confirm browser install permission when prompted.",
      "dl.tip": "<b>Already on Desktop?</b> Noteelus Mac and Windows bundle the matching Android APK inside <i>Settings → Install on my phone</i>.",
      "rn.h1": "Release Notes",
      "rn.sub": "Milestone history of Noteelus across desktop and mobile."
    },
    fr: {
      "nav.syntax": "Syntaxe",
      "nav.maps": "Cartes",
      "nav.spaces": "Espaces",
      "nav.security": "Sécurité",
      "nav.releases": "Versions",
      "nav.download": "Télécharger",
      "hero.meta.left": "CARNET LOCAL-FIRST · KOTLIN MULTIPLATFORM",
      "hero.meta.right": "macOS · Windows · Android · iOS bientôt",
      "hero.title": "Le texte brut qui <em>calcule, cartographie &amp; scelle</em>.",
      "hero.sub": "Noteelus réunit Markdown lisible, formules en direct, graphiques, globes 3D hors-ligne et coffres chiffrés côté client — directement sur vos appareils.",
      "hero.cta": "Télécharger la bêta",
      "hero.try": "Tester la syntaxe",
      "deck.t1.idx": "01 / ESPACE",
      "deck.t1.lbl": "Vue scindée & Formules",
      "deck.t2.idx": "02 / CARTOGRAPHIE",
      "deck.t2.lbl": "Cartes 3D & 2D hors-ligne",
      "deck.t3.idx": "03 / ORGANISATION",
      "deck.t3.lbl": "Espaces & Couleurs",
      "deck.t4.idx": "04 / CHIFFREMENT",
      "deck.t4.lbl": "Coffre Zero-Knowledge",
      "deck.c1": "Explorateur, éditeur syntaxique et rendu côte à côte en temps réel.",
      "deck.c2": "Côtes Natural Earth et 7 467 villes intégrées — zéro clé API.",
      "deck.c3": "Arborescences, couleurs d'accent et comptes Drive optionnels par Espace.",
      "deck.c4": "Verrouillez un conteneur avec son propre mot de passe et sa clé de secours.",
      "ch1.num": "01 / TEXTE PROGRAMMABLE",
      "ch1.title": "Écrivez en Markdown. Obtenez un tableau vivant.",
      "ch1.lede": "Tapez vos tableaux et champs ::var — Noteelus calcule les formules dans la marge, met à jour vos totaux inter-notes et redessine les graphiques à la frappe. Testez ci-dessous :",
      "ch1.live": "BAC À SABLE EN DIRECT",
      "ch1.rem": "Reste :",
      "ch1.chart": "Prévu vs Dépensé ($)",
      "ch2.num": "02 / CARTOGRAPHIE HORS-LIGNE",
      "ch2.title": "Vos itinéraires tracés au cœur de la note.",
      "ch2.lede": "Intégrez un globe 3D en points ou une carte Blueprint 2D en simple bloc Markdown. Noteelus embarque les côtes Natural Earth et 7 467 lieux, lit les données EXIF GPS de vos photos et mémorise votre cadrage.",
      "ch2.m.motion": "Aperçu animé",
      "ch2.m.3d": "Globe 3D Points",
      "ch2.m.2d": "Blueprint 2D",
      "ch2.f1.t": "Zéro API externe",
      "ch2.f1.d": "Atlas vectoriel 100 % hors-ligne embarqué dans l'app, avec ombres papier découpé.",
      "ch2.f2.t": "Lecture EXIF des photos",
      "ch2.f2.d": "Glissez des photos de voyage pour extraire coordonnées GPS et dates en local.",
      "ch2.f3.t": "Caméra mémorisée",
      "ch2.f3.d": "Pivotez, zoomez et conservez l'angle exact directement dans l'en-tête de la note.",
      "ch3.num": "03 / ESPACES & MÉDIAS",
      "ch3.title": "Des contextes séparés. Une galerie unifiée.",
      "ch3.lede": "Regroupez vos dossiers par Espace — Personnel, Travail, Voyages — avec chacun son accent et son compte Google Drive optionnel. Ci-dessous, retrouvez images, GIF, vidéos, sons et PDF sans jamais les dupliquer.",
      "ch3.g.title": "Galerie unifiée des fichiers",
      "ch3.g.desc": "Filtrez par média, visualisez dans quelles notes chaque pièce jointe apparaît et réutilisez-la d'un clic sans copier le fichier.",
      "ch4.num": "04 / SÉCURITÉ LOCAL-FIRST",
      "ch4.title": "Privé par architecture, scellé sur disque.",
      "ch4.lede": "Noteelus fonctionne sans compte utilisateur ni serveur central. Pour vos dossiers sensibles, le chiffrement par conteneur scelle titres, textes et pièces jointes avant stockage ou synchro.",
      "ch4.l1.t": "COUCHE 01 · SUR VOTRE APPAREIL",
      "ch4.l1.h": "SQLite local & exports ouverts",
      "ch4.l1.p": "Tout s'écrit d'abord sur votre appareil. Exportez toute note en .md, .png ou .pdf, ou un Espace entier en .zip.",
      "ch4.l2.t": "COUCHE 02 · CONTENEURS SCELLÉS",
      "ch4.l2.h": "Chiffrement authentifié côté client",
      "ch4.l2.p": "Mot de passe dédié et clé de secours unique. Verrouillé, un conteneur n'expose ni titres ni fichiers.",
      "ch4.l3.t": "COUCHE 03 · SYNCHRO OPTIONNELLE",
      "ch4.l3.h": "Google Drive direct (drive.file)",
      "ch4.l3.p": "N'utilise que l'accès limité drive.file : Noteelus ne voit que le dossier qu'il crée, directement entre vous et Google.",
      "ch5.num": "05 / FINITION & PLATEFORMES",
      "ch5.title": "Quatre thèmes. Bureau et poche.",
      "ch5.lede": "Un cœur unique Kotlin Multiplatform assure un rendu identique sur macOS, Windows et Android — et bientôt iPhone et iPad.",
      "ch5.t.title": "Clair + Graphite, Ink & Moka",
      "ch5.t.desc": "Contraste calibré sur quatre thèmes et cinq couleurs d'accent.",
      "ch5.m.title": "Continuité Android & Bureau",
      "ch5.m.desc": "Barre tactile soignée sur mobile et édition multi-panneaux fluide sur ordinateur.",
      "idx.1.t": "Export PDF & PNG soigné",
      "idx.1.d": "Générez des planches prêtes à imprimer avec tableaux, graphiques et cartes.",
      "idx.2.t": "Sauvegardes ZIP quotidiennes",
      "idx.2.d": "Programmez des copies automatiques vers le dossier local de votre choix.",
      "idx.3.t": "Édition directe dans le rendu",
      "idx.3.d": "Déplacez les blocs à la poignée, cochez les cases et éditez les cellules en direct.",
      "idx.4.t": "Variables inter-notes",
      "idx.4.d": "Affichez le total $var d'une note de détail directement dans votre note de synthèse.",
      "idx.5.t": "Français & English",
      "idx.5.d": "Changez la langue de toute l'interface dans les Réglages sans redémarrer.",
      "idx.6.t": "Zéro enfermement",
      "idx.6.d": "Vos fichiers Markdown et médias restent libres et exportables à tout moment.",
      "qa.1.q": "Noteelus demande-t-il un compte ou un abonnement ?",
      "qa.1.a": "Non. Noteelus est gratuit, sans inscription et ne contacte aucun serveur Noteelus.",
      "qa.2.q": "À quoi accède la synchro Google Drive ?",
      "qa.2.a": "Uniquement au dossier Noteelus créé par l'application, via le scope restreint drive.file.",
      "qa.3.q": "Que faire si j'oublie le mot de passe d'un coffre ?",
      "qa.3.a": "Utilisez la clé de secours remise lors du verrouillage. Personne — pas même le développeur — ne peut déchiffrer sans elle.",
      "qa.4.q": "Pourquoi les bêta affichent-elles une alerte OS ?",
      "qa.4.a": "En bêta indépendante, les paquets ne sont pas encore notarisés. La page Télécharger indique les deux clics pour Gatekeeper et SmartScreen.",
      "close.title": "Prêt quand vos notes comptent.",
      "close.sub": "Versions local-first gratuites pour macOS, Windows et Android.",
      "close.cta": "Aller aux téléchargements",
      "dl.h1": "Télécharger Noteelus",
      "dl.sub": "Choisissez votre système ci-dessous. Zéro traceur, aucun compte requis.",
      "dl.rec": "Plateforme détectée :",
      "dl.all": "Voir toutes les releases GitHub",
      "dl.guide": "Guide de premier lancement (bêta)",
      "dl.mac.btn": "Télécharger .pkg",
      "dl.win.btn": "Télécharger .exe",
      "dl.and.btn": "Télécharger .apk",
      "dl.mac.desc": "Installeur natif Apple Silicon (M1–M4) avec moteur inclus.",
      "dl.win.desc": "Installeur autonome Windows 10 & 11 (64 bits).",
      "dl.and.desc": "APK Android universel avec moteur hors-ligne et synchro Drive.",
      "dl.mac.guide": "Double-cliquez sur le <code>.pkg</code>. Si macOS affiche une alerte, ouvrez <b>Réglages Système → Confidentialité et sécurité</b> puis <b>Ouvrir quand même</b>.",
      "dl.win.guide": "Lancez l'<code>.exe</code>. Si Windows SmartScreen s'affiche, cliquez sur <b>Informations complémentaires</b> → <b>Exécuter quand même</b>.",
      "dl.and.guide": "Ouvrez l'<code>.apk</code> sur votre téléphone et autorisez l'installation depuis le navigateur si demandé.",
      "dl.tip": "<b>Déjà sur ordinateur ?</b> Noteelus Mac et Windows incluent l'APK Android dans <i>Réglages → Installer sur mon téléphone</i>.",
      "rn.h1": "Notes de version",
      "rn.sub": "Historique des versions de Noteelus sur ordinateur et mobile."
    }
  };

  function detectLang() {
    var q = new URLSearchParams(window.location.search).get("lang");
    if (q === "fr" || q === "en") return q;
    try {
      var saved = localStorage.getItem("noteelus_lang");
      if (saved === "fr" || saved === "en") return saved;
    } catch (_) {}
    return "en";
  }

  function applyLang(lang) {
    var t = dict[lang] || dict.en;
    document.documentElement.lang = lang;
    try { localStorage.setItem("noteelus_lang", lang); } catch (_) {}

    document.querySelectorAll("[data-i18n]").forEach(function (el) {
      var k = el.getAttribute("data-i18n");
      if (t[k] !== undefined) el.textContent = t[k];
    });
    document.querySelectorAll("[data-i18n-html]").forEach(function (el) {
      var k = el.getAttribute("data-i18n-html");
      if (t[k] !== undefined) el.innerHTML = t[k];
    });
    document.querySelectorAll(".lang-toggle button").forEach(function (b) {
      b.setAttribute("aria-pressed", b.getAttribute("data-lang") === lang ? "true" : "false");
    });

    // Sync theme toggle button label text
    var isDark = document.documentElement.getAttribute("data-theme") === "dark";
    document.querySelectorAll("[data-theme-label]").forEach(function (lbl) {
      lbl.textContent = isDark ? (lang === "fr" ? "Clair" : "Light") : (lang === "fr" ? "Sombre" : "Dark");
    });
  }

  window.NoteelusI18n = { apply: applyLang, dict: dict };

  document.addEventListener("DOMContentLoaded", function () {
    document.querySelectorAll(".lang-toggle button").forEach(function (b) {
      b.addEventListener("click", function () { applyLang(b.getAttribute("data-lang")); });
    });
    applyLang(detectLang());
  });
})();
