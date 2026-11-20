/* Bilingual EN/FR dictionary for Noteelus public site. Defaults to English. */
(function () {
  var dict = {
    en: {
      "nav.features": "Features",
      "nav.why": "Why Noteelus",
      "nav.questions": "Questions",
      "nav.releases": "Release Notes",
      "nav.github": "GitHub",
      "nav.download": "Download",
      "hero.pill": "Mac · Windows · Android · iOS soon",
      "hero.title": "Write in plain text.<br>See it come alive.",
      "hero.sub": "The local-first note workspace for Mac, Windows and Android. Spaces, live formulas, offline 3D maps and encrypted vaults — no account, no server.",
      "hero.cta": "Download Noteelus",
      "hero.gh": "View on GitHub",
      "intro.label": "Introducing Noteelus",
      "intro.statement": "Plain-text notes that stay readable anywhere, paired with live formulas, charts, offline travel maps and encrypted vaults — kept on your own devices.",
      "spaces.title": "Spaces keep work, life and travel apart.",
      "spaces.lede": "Each Space carries its own folders, accent color and optional Google Drive account. Switch in one swipe.",
      "trio.map.title": "Offline 3D & 2D Journey Maps",
      "trio.map.desc": "Natural Earth coastlines, 7,467 built-in places, EXIF GPS photos and printable editorial plates — zero API key required.",
      "trio.vault.title": "Encrypted Vault Containers",
      "trio.vault.desc": "Seal any container with its own password and one-time recovery key. Titles, text and files stay encrypted locally and on Drive.",
      "trio.themes.title": "Four Handcrafted Themes",
      "trio.themes.desc": "Choose clean Light or three calibrated dark palettes — Graphite, Ink and Moka — paired with five Space accents.",
      "essentials.title": "The essentials, done properly.",
      "bento.split.title": "Live Split View, Formulas & Charts",
      "bento.split.desc": "Edit Markdown on the left; watch tables calculate, fields respond and charts redraw instantly on the right.",
      "bento.files.title": "Unified Files Gallery",
      "bento.files.desc": "Every image, GIF, video, audio clip and PDF across your notes in one gallery — filter by type and reuse without copying.",
      "bento.maps.title": "3D Globe & 2D Blueprint",
      "bento.maps.desc": "Flip any itinerary between a dotted 3D globe and an architectural 2D blueprint in one click, 100% offline.",
      "bento.mobile.title": "Mac, Windows & Android",
      "bento.mobile.desc": "One shared Kotlin Multiplatform engine across desktop and phone, synced straight through your own Google Drive.",
      "spec.1.title": "1-click PDF & PNG export",
      "spec.1.desc": "Clean print-ready pages from any note",
      "spec.2.title": "Daily local backups",
      "spec.2.desc": "Automatic ZIP snapshots to your folder",
      "spec.3.title": "Direct block editing",
      "spec.3.desc": "Drag blocks, toggle checkboxes & edit tables live",
      "spec.4.title": "English & Français",
      "spec.4.desc": "Instant switch in Settings, zero restart",
      "weight.title": "Local-first. Never locked in.",
      "weight.lede": "Your notes live in standard SQLite & plain Markdown syntax on your own hardware — never trapped behind a subscription or cloud vendor.",
      "weight.note": "Zero Noteelus servers. Zero accounts. Works offline forever.",
      "weight.p1.name": "Noteelus Servers",
      "weight.p1.val": "0",
      "weight.p2.name": "Trackers & Analytics",
      "weight.p2.val": "0",
      "weight.p3.name": "Offline Features",
      "weight.p3.val": "100%",
      "weight.p4.name": "Export Formats",
      "weight.p4.val": "MD · ZIP · PDF · PNG",
      "duo.1.title": "Plain text, forever portable",
      "duo.1.p": "Every note exports cleanly as standard Markdown (.md), folder archives (.zip), images or PDFs. Even if you move away years from now, every word stays yours.",
      "duo.2.title": "Private by design",
      "duo.2.p": "No Noteelus account, no telemetry, no crash upload. Optional Google Drive sync speaks directly from your device to your own Drive using only the non-sensitive drive.file scope.",
      "duo.2.link": "Read the Privacy Policy",
      "story.title": "Why Noteelus",
      "story.p1": "I wanted one fast, quiet place for everything I write — travel itineraries with real maps, household budgets with working formulas, project specs and private notes — without paying a monthly rent for my own thoughts.",
      "story.p2": "Most Markdown apps force you to choose between fragile plugins, cloud lock-in, or mobile apps that feel like afterthoughts. So I built Noteelus from scratch in Kotlin Multiplatform: one codebase running natively on Mac, Windows, Android and soon iOS.",
      "story.p3": "Nothing depends on a server of mine. Your vault stays sealed with your keys, your backups stay in your folders, and if you connect Google Drive, data travels strictly between your devices and your Drive.",
      "story.beta": "<b>In active beta.</b> Found a bug or have an idea? <a href=\"https://github.com/noteelus/noteelus.github.io/issues\" target=\"_blank\" rel=\"noopener\">Open an issue on GitHub</a> or email <a href=\"mailto:noteelus-support@googlegroups.com\">noteelus-support@googlegroups.com</a>.",
      "faq.title": "Questions",
      "faq.1.q": "Is Noteelus free, and does it require an account?",
      "faq.1.a": "Yes, Noteelus is completely free and has no Noteelus account at all. Open it and start writing immediately — everything stays locally on your device.",
      "faq.2.q": "How does Google Drive sync work?",
      "faq.2.a": "Sync is optional. If you connect your Google account, Noteelus requests only the non-sensitive drive.file permission, meaning it can see and sync only the \"Noteelus\" folder it created — never the rest of your Google Drive. You can bind separate Google accounts to different Spaces.",
      "faq.3.q": "How secure are Encrypted Containers?",
      "faq.3.a": "Each encrypted container uses strong client-side authenticated encryption with its own password and a one-time recovery key. Note titles, bodies and attachments stay encrypted locally when locked and inside Google Drive. If you lose both the password and recovery key, nobody — including the developer — can recover those notes.",
      "faq.4.q": "Which platforms are supported?",
      "faq.4.a": "macOS (Apple Silicon .pkg), Windows (64-bit .exe installer) and Android (.apk). An iPhone & iPad build shares the same core and is coming next.",
      "faq.5.q": "Why do macOS or Windows show a security prompt during beta?",
      "faq.5.a": "While Noteelus is in independent beta, installers are not yet notarized through paid Apple/Microsoft developer certificates. Our Download page includes clear two-step instructions for macOS Gatekeeper and Windows SmartScreen.",
      "faq.6.q": "Can I export all my notes anytime?",
      "faq.6.a": "Yes. Export any note as .md, .png or .pdf, export any Space or folder as a .zip archive, or enable daily automatic backups to a local folder of your choice.",
      "cta.title": "Your notes belong to you.",
      "cta.sub": "Free for Mac, Windows and Android. Zero tracking, offline-first.",
      "cta.fine": "macOS Apple Silicon · Windows 10/11 · Android 8+",
      "foot.desc": "Local-first notes with live formulas, maps & vaults.",
      "foot.col1": "Noteelus",
      "foot.col2": "Project",
      "foot.col3": "Contact",
      "foot.releases": "GitHub Releases",
      "foot.privacy": "Privacy Policy",
      "foot.terms": "Terms of Use",
      "foot.notices": "Open-Source Notices",
      "foot.issue": "Report a bug",
      "dl.title": "Download Noteelus",
      "dl.lede": "Free beta builds for macOS, Windows and Android. No account required.",
      "dl.btn.mac": "Download for macOS (.pkg)",
      "dl.btn.win": "Download for Windows (.exe)",
      "dl.btn.android": "Download for Android (.apk)",
      "dl.btn.all": "All GitHub Releases",
      "dl.anim.caption": "Open the installer package to place Noteelus into Applications.",
      "dl.card.mac.desc": "Apple Silicon (M1–M4) native .pkg installer with bundled JRE.",
      "dl.card.win.desc": "Windows 10/11 64-bit installer (.exe) with bundled runtime.",
      "dl.card.and.desc": "Universal Android APK (can also be sent directly from desktop).",
      "dl.guide.mac": "1. Download and double-click the <code>.pkg</code> file.<br>2. If macOS says the developer cannot be verified, open <b>System Settings → Privacy &amp; Security</b>, scroll down and click <b>Open Anyway</b>.<br>3. Follow the installer — Noteelus lands cleanly in <code>/Applications</code>.",
      "dl.guide.win": "1. Download and run the <code>.exe</code> installer.<br>2. If Windows SmartScreen appears, click <b>More info</b> → <b>Run anyway</b>.<br>3. Complete the setup wizard — Noteelus adds a Start Menu &amp; optional Desktop shortcut.",
      "dl.guide.and": "1. Download the <code>.apk</code> on your phone (or send it from Noteelus Desktop via <i>Settings → Install on my phone</i>).<br>2. Tap the downloaded APK and allow installation from your browser if prompted.<br>3. Optional: enable Google Drive sync to mirror your Spaces cleanly.",
      "rn.title": "Release Notes",
      "rn.lede": "Every milestone shipped in Noteelus — new features, refinements and fixes."
    },
    fr: {
      "nav.features": "Fonctionnalités",
      "nav.why": "Pourquoi Noteelus",
      "nav.questions": "Questions",
      "nav.releases": "Nouveautés",
      "nav.github": "GitHub",
      "nav.download": "Télécharger",
      "hero.pill": "Mac · Windows · Android · iOS bientôt",
      "hero.title": "Écrivez en texte brut.<br>Voyez-le prendre vie.",
      "hero.sub": "L'espace de notes local-first pour Mac, Windows et Android. Espaces, formules en direct, cartes 3D hors-ligne et coffres chiffrés — sans compte, sans serveur.",
      "hero.cta": "Télécharger Noteelus",
      "hero.gh": "Voir sur GitHub",
      "intro.label": "Voici Noteelus",
      "intro.statement": "Des notes en texte brut lisibles partout, enrichies de formules dynamiques, graphiques, cartes de voyage hors-ligne et coffres chiffrés — toujours chez vous.",
      "spaces.title": "Les Espaces séparent travail, vie perso et voyages.",
      "spaces.lede": "Chaque Espace possède ses dossiers, sa couleur d'accent et son propre compte Google Drive optionnel. Changez d'un geste.",
      "trio.map.title": "Cartes de voyage 3D & 2D hors-ligne",
      "trio.map.desc": "Côtes Natural Earth, 7 467 lieux intégrés, photos GPS EXIF et planches imprimables — sans aucune clé API.",
      "trio.vault.title": "Conteneurs chiffrés",
      "trio.vault.desc": "Scellez un conteneur avec son mot de passe et sa clé de secours unique. Titres, notes et fichiers restent chiffrés localement et sur Drive.",
      "trio.themes.title": "Quatre thèmes soignés",
      "trio.themes.desc": "Choisissez le mode Clair ou trois palettes sombres calibrées — Graphite, Ink et Moka — avec cinq accents d'Espace.",
      "essentials.title": "L'essentiel, sans compromis.",
      "bento.split.title": "Vue scindée en direct, formules & graphiques",
      "bento.split.desc": "Modifiez le Markdown à gauche : les tableaux calculent, les champs réagissent et les graphiques se redessinent à droite.",
      "bento.files.title": "Galerie unifiée des fichiers",
      "bento.files.desc": "Images, GIF, vidéos, sons et PDF rassemblés au même endroit — filtrez par type et réutilisez sans dupliquer.",
      "bento.maps.title": "Globe 3D & Carte Blueprint 2D",
      "bento.maps.desc": "Passez d'un globe 3D en trame de points à une carte architecturale 2D en un clic, 100 % hors-ligne.",
      "bento.mobile.title": "Mac, Windows & Android",
      "bento.mobile.desc": "Un même moteur Kotlin Multiplatform sur ordinateur et téléphone, synchronisé via votre propre Google Drive.",
      "spec.1.title": "Export PDF & PNG en 1 clic",
      "spec.1.desc": "Des pages prêtes à imprimer depuis toute note",
      "spec.2.title": "Sauvegardes locales quotidiennes",
      "spec.2.desc": "Archives ZIP automatiques dans votre dossier",
      "spec.3.title": "Édition directe sur le rendu",
      "spec.3.desc": "Déplacez les blocs, cochez et éditez les tableaux",
      "spec.4.title": "Français & English",
      "spec.4.desc": "Changement instantané dans les Réglages",
      "weight.title": "Local-first. Jamais enfermé.",
      "weight.lede": "Vos notes restent sur vos appareils en SQLite et syntaxe Markdown claire — jamais piégées derrière un abonnement ou un cloud propriétaire.",
      "weight.note": "Zéro serveur Noteelus. Zéro compte. Fonctionne hors-ligne pour toujours.",
      "weight.p1.name": "Serveurs Noteelus",
      "weight.p1.val": "0",
      "weight.p2.name": "Traceurs & télémétrie",
      "weight.p2.val": "0",
      "weight.p3.name": "Fonctions hors-ligne",
      "weight.p3.val": "100 %",
      "weight.p4.name": "Formats d'export",
      "weight.p4.val": "MD · ZIP · PDF · PNG",
      "duo.1.title": "Texte brut, portable à vie",
      "duo.1.p": "Chaque note s'exporte en Markdown standard (.md), archive (.zip), image ou PDF. Même si vous changez d'outil dans dix ans, vos données vous appartiennent.",
      "duo.2.title": "Privé par conception",
      "duo.2.p": "Aucun compte Noteelus, aucune télémétrie, aucun envoi de crash. La synchronisation Google Drive optionnelle communique uniquement entre votre appareil et votre Drive via le scope limité drive.file.",
      "duo.2.link": "Lire la politique de confidentialité",
      "story.title": "Pourquoi Noteelus",
      "story.p1": "Je voulais un endroit rapide et apaisé pour tout ce que j'écris — carnets de voyage avec de vraies cartes, budgets avec formules automatiques, notes de projet et coffres privés — sans louer mes propres pensées au mois.",
      "story.p2": "Trop d'applications Markdown obligent à choisir entre des plugins fragiles, un cloud fermé ou une version mobile bâclée. J'ai donc conçu Noteelus en Kotlin Multiplatform : une seule base fluide sur Mac, Windows, Android et bientôt iOS.",
      "story.p3": "Rien ne dépend d'un serveur à moi. Vos conteneurs chiffrés restent verrouillés par vos clés, vos sauvegardes dorment dans vos dossiers et Google Drive reste strictement entre vos appareils et votre compte.",
      "story.beta": "<b>Bêta active.</b> Un bug ou une suggestion ? <a href=\"https://github.com/noteelus/noteelus.github.io/issues\" target=\"_blank\" rel=\"noopener\">Ouvrez une issue GitHub</a> ou écrivez à <a href=\"mailto:noteelus-support@googlegroups.com\">noteelus-support@googlegroups.com</a>.",
      "faq.title": "Questions",
      "faq.1.q": "Noteelus est-il gratuit et faut-il créer un compte ?",
      "faq.1.a": "Oui, Noteelus est 100 % gratuit et ne demande aucun compte Noteelus. Lancez l'app et écrivez immédiatement : tout reste en local sur votre appareil.",
      "faq.2.q": "Comment fonctionne la synchronisation Google Drive ?",
      "faq.2.a": "Elle est entièrement optionnelle. Noteelus demande uniquement l'autorisation limitée drive.file : l'app ne voit que le dossier « Noteelus » qu'elle crée, jamais le reste de votre Drive. Vous pouvez même associer un compte Google distinct par Espace.",
      "faq.3.q": "Quel est le niveau de sécurité des conteneurs chiffrés ?",
      "faq.3.a": "Chaque conteneur chiffré est protégé côté client par un chiffrement authentifié avec mot de passe dédié et clé de secours unique. Titres, textes et pièces jointes restent scellés localement et sur Drive. Sans mot de passe ni clé de secours, personne — pas même le développeur — ne peut les relire.",
      "faq.4.q": "Quelles plateformes sont prises en charge ?",
      "faq.4.a": "macOS (Apple Silicon .pkg), Windows (installeur 64 bits .exe) et Android (.apk). La version iPhone & iPad partage le même cœur et arrive ensuite.",
      "faq.5.q": "Pourquoi macOS ou Windows affichent-ils un avertissement en bêta ?",
      "faq.5.a": "En phase bêta indépendante, les installeurs ne sont pas encore notarisés via des certificats payants Apple/Microsoft. La page Télécharger explique clairement les deux clics pour Gatekeeper et SmartScreen.",
      "faq.6.q": "Puis-je exporter toutes mes notes à tout moment ?",
      "faq.6.a": "Oui. Exportez n'importe quelle note en .md, .png ou .pdf, un dossier ou Espace complet en .zip, ou activez la sauvegarde quotidienne automatique vers le dossier de votre choix.",
      "cta.title": "Vos notes vous appartiennent.",
      "cta.sub": "Gratuit sur Mac, Windows et Android. Zéro traceur, hors-ligne d'abord.",
      "cta.fine": "macOS Apple Silicon · Windows 10/11 · Android 8+",
      "foot.desc": "Notes local-first avec formules, cartes et coffres.",
      "foot.col1": "Noteelus",
      "foot.col2": "Projet",
      "foot.col3": "Contact",
      "foot.releases": "Releases GitHub",
      "foot.privacy": "Confidentialité",
      "foot.terms": "Conditions d'utilisation",
      "foot.notices": "Licences tierces",
      "foot.issue": "Signaler un bug",
      "dl.title": "Télécharger Noteelus",
      "dl.lede": "Versions bêta gratuites pour macOS, Windows et Android. Aucun compte requis.",
      "dl.btn.mac": "Télécharger pour macOS (.pkg)",
      "dl.btn.win": "Télécharger pour Windows (.exe)",
      "dl.btn.android": "Télécharger pour Android (.apk)",
      "dl.btn.all": "Toutes les releases GitHub",
      "dl.anim.caption": "Ouvrez le paquet d'installation pour placer Noteelus dans Applications.",
      "dl.card.mac.desc": "Installeur natif Apple Silicon (M1–M4) .pkg avec moteur inclus.",
      "dl.card.win.desc": "Installeur Windows 10/11 64 bits (.exe) autonome.",
      "dl.card.and.desc": "APK Android universel (également transférable depuis l'app bureau).",
      "dl.guide.mac": "1. Téléchargez puis double-cliquez sur le fichier <code>.pkg</code>.<br>2. Si macOS indique un développeur non vérifié, ouvrez <b>Réglages Système → Confidentialité et sécurité</b> puis cliquez sur <b>Ouvrir quand même</b>.<br>3. Suivez l'assistant : Noteelus s'installe dans <code>/Applications</code>.",
      "dl.guide.win": "1. Téléchargez et lancez l'installeur <code>.exe</code>.<br>2. Si Windows SmartScreen s'affiche, cliquez sur <b>Informations complémentaires</b> → <b>Exécuter quand même</b>.<br>3. Terminez l'installation pour créer le raccourci.",
      "dl.guide.and": "1. Téléchargez l'<code>.apk</code> sur votre téléphone (ou envoyez-le depuis Noteelus ordinateur via <i>Réglages → Installer sur mon téléphone</i>).<br>2. Touchez le fichier téléchargé et autorisez l'installation si demandé.<br>3. Optionnel : connectez Google Drive pour synchroniser vos Espaces.",
      "rn.title": "Notes de version",
      "rn.lede": "Toutes les avancées de Noteelus — nouveautés, améliorations et correctifs."
    }
  };

  function detectLang() {
    var params = new URLSearchParams(window.location.search);
    var q = params.get("lang");
    if (q === "fr" || q === "en") return q;
    try {
      var saved = localStorage.getItem("noteelus_lang");
      if (saved === "fr" || saved === "en") return saved;
    } catch (_) {}
    var nav = (navigator.language || "en").toLowerCase();
    return nav.startsWith("fr") && q !== "en" ? "en" : "en"; // Default EN for global / OAuth parity; user clicks FR pill anytime
  }

  function applyLang(lang) {
    var table = dict[lang] || dict.en;
    document.documentElement.lang = lang;
    try { localStorage.setItem("noteelus_lang", lang); } catch (_) {}

    document.querySelectorAll("[data-i18n]").forEach(function (el) {
      var key = el.getAttribute("data-i18n");
      if (table[key] !== undefined) el.textContent = table[key];
    });
    document.querySelectorAll("[data-i18n-html]").forEach(function (el) {
      var key = el.getAttribute("data-i18n-html");
      if (table[key] !== undefined) el.innerHTML = table[key];
    });
    document.querySelectorAll(".lang-switch button").forEach(function (btn) {
      btn.setAttribute("aria-pressed", btn.getAttribute("data-lang") === lang ? "true" : "false");
    });

    // Rebuild word spans if intro statement changed
    var st = document.querySelector(".statement");
    if (st && table["intro.statement"]) {
      var words = table["intro.statement"].split(/\s+/);
      st.innerHTML = words.map(function (w) { return '<span class="w">' + w + "</span>"; }).join(" ");
      window.dispatchEvent(new Event("noteelus:words-updated"));
    }
  }

  window.NoteelusI18n = { apply: applyLang, dict: dict };

  document.addEventListener("DOMContentLoaded", function () {
    document.querySelectorAll(".lang-switch button").forEach(function (btn) {
      btn.addEventListener("click", function () {
        applyLang(btn.getAttribute("data-lang"));
      });
    });
    applyLang(detectLang());
  });
})();
