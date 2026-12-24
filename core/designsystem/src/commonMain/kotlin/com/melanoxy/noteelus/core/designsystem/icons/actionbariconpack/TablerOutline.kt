package com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// A Tabler outline icon from its SVG paths: a 24 unit box, a 2 unit round stroke, no fill, as the
// pack's other icons are drawn
internal fun tablerOutline(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .apply {
            paths.forEach { path ->
                addPath(
                    pathData = addPathNodes(path),
                    fill = SolidColor(Color(0x00000000)),
                    stroke = SolidColor(Color(0xFF000000)),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                    strokeLineMiter = 4f,
                )
            }
        }
        .build()

// Tabler's « box », the owner's choice for a container
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Box: ImageVector
    get() = box ?: tablerOutline(
        "Box",
        "M12 3l8 4.5l0 9l-8 4.5l-8 -4.5l0 -9l8 -4.5",
        "M12 12l8 -4.5",
        "M12 12l0 9",
        "M12 12l-8 -4.5",
    ).also { box = it }

private var box: ImageVector? = null

// The box with a plus at its lower right, as Tabler draws its « -plus » icons, for Nouveau conteneur
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.BoxPlus: ImageVector
    get() = boxPlus ?: tablerOutline(
        "BoxPlus",
        "M20 12v-4.5l-8 -4.5l-8 4.5v9l8 4.5",
        "M12 12l8 -4.5",
        "M12 12l0 9",
        "M12 12l-8 -4.5",
        "M16 18h6",
        "M19 15v6",
    ).also { boxPlus = it }

private var boxPlus: ImageVector? = null

// Tabler's « palette », for a container's Couleur
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Palette: ImageVector
    get() = palette ?: tablerOutline(
        "Palette",
        "M12 21a9 9 0 0 1 0 -18c4.97 0 9 3.582 9 8c0 1.06 -.474 2.078 -1.318 2.828c-.844 .75 -1.989 1.172 -3.182 1.172h-2.5a2 2 0 0 0 -1 3.75a1.3 1.3 0 0 1 -1 2.25",
        "M7.5 10.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        "M11.5 7.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        "M15.5 10.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
    ).also { palette = it }

private var palette: ImageVector? = null

// Tabler's « chevron-left » and « chevron-right », for the tab bar's previous and next note
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.ChevronLeft: ImageVector
    get() = chevronLeft ?: tablerOutline("ChevronLeft", "M15 6l-6 6l6 6").also { chevronLeft = it }

private var chevronLeft: ImageVector? = null

val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.ChevronRight: ImageVector
    get() = chevronRight ?: tablerOutline("ChevronRight", "M9 6l6 6l-6 6").also { chevronRight = it }

private var chevronRight: ImageVector? = null

// Tabler's « chevron-down », for the note switcher dropdown in the pane header
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.ChevronDown: ImageVector
    get() = chevronDown ?: tablerOutline("ChevronDown", "M6 9l6 6l6 -6").also { chevronDown = it }

private var chevronDown: ImageVector? = null

// Tabler's « fingerprint »: the lock screen's button that asks the system again
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Fingerprint: ImageVector
    get() = fingerprint ?: tablerOutline(
        "Fingerprint",
        "M18.9 7a8 8 0 0 1 1.1 5v1a6 6 0 0 0 .8 3",
        "M8 11a4 4 0 0 1 8 0v1a10.05 10.05 0 0 0 2 6",
        "M12 11v2a14 14 0 0 0 2.5 8",
        "M8 15a18 18 0 0 0 1.8 6",
        "M4.9 19a22 22 0 0 1 -.9 -7v-1a8 8 0 0 1 12 -6.95",
    ).also { fingerprint = it }

private var fingerprint: ImageVector? = null

// The app's padlock (Lock) with its shackle open, as Tabler's « lock-open » opens it: the same body
// and keyhole, so that the two read as one padlock in two states. An encrypted container that is
// open shows it in the place of its box (the owner, 12 November), and « Déverrouiller… » too
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.LockOpen: ImageVector
    get() = lockOpen ?: tablerOutline(
        "LockOpen",
        "M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6a2 2 0 0 1 2 -2z",
        "M8 11v-5a4 4 0 0 1 8 0",
        "M12 15v2",
    ).also { lockOpen = it }

private var lockOpen: ImageVector? = null

// Tabler's « key », for « Changer le mot de passe… »
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Key: ImageVector
    get() = key ?: tablerOutline(
        "Key",
        "M16.555 3.843l3.602 3.602a2.877 2.877 0 0 1 0 4.069l-2.643 2.643a2.877 2.877 0 0 1 -4.069 0l-.301 -.301l-6.558 6.558a2 2 0 0 1 -1.239 .578l-.175 .008h-1.172a1 1 0 0 1 -.993 -.883l-.007 -.117v-1.172a2 2 0 0 1 .467 -1.284l.119 -.13l.414 -.414h2v-2h2v-2l2.144 -2.144l-.301 -.301a2.877 2.877 0 0 1 0 -4.069l2.643 -2.643a2.877 2.877 0 0 1 4.069 0z",
        "M15 9h.01",
    ).also { key = it }

private var key: ImageVector? = null

// Tabler's « lock-off », for « Retirer le chiffrement… »
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.LockOff: ImageVector
    get() = lockOff ?: tablerOutline(
        "LockOff",
        "M15 11h2a2 2 0 0 1 2 2v2m0 4a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6a2 2 0 0 1 2 -2h4",
        "M11 16a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        "M8 11v-3m.719 -3.289a4 4 0 0 1 7.281 2.289v4",
        "M3 3l18 18",
    ).also { lockOff = it }

private var lockOff: ImageVector? = null

// Tabler's « refresh », for Google Drive « Synchroniser maintenant »
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Refresh: ImageVector
    get() = refresh ?: tablerOutline(
        "Refresh",
        "M20 11a8.1 8.1 0 0 0 -15.5 -2m-.5 -4v4h4",
        "M4 13a8.1 8.1 0 0 0 15.5 2m.5 4v-4h-4",
    ).also { refresh = it }

private var refresh: ImageVector? = null

// Tabler's « external-link », for Google Drive « Ouvrir le dossier Drive »
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.ExternalLink: ImageVector
    get() = externalLink ?: tablerOutline(
        "ExternalLink",
        "M12 6h-6a2 2 0 0 0 -2 2v10a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-6",
        "M11 13l9 -9",
        "M15 4h5v5",
    ).also { externalLink = it }

private var externalLink: ImageVector? = null

// Tabler's « logout », for Google Drive « Se déconnecter »
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Logout: ImageVector
    get() = logout ?: tablerOutline(
        "Logout",
        "M14 8v-2a2 2 0 0 0 -2 -2h-7a2 2 0 0 0 -2 2v12a2 2 0 0 0 2 2h7a2 2 0 0 0 2 -2v-2",
        "M9 12h12l-3 -3",
        "M18 15l3 -3",
    ).also { logout = it }

private var logout: ImageVector? = null

// Tabler's « world », for public Drive sharing
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.World: ImageVector
    get() = world ?: tablerOutline(
        "World",
        "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0",
        "M3.6 9h16.8",
        "M3.6 15h16.8",
        "M11.5 3a17 17 0 0 0 0 18",
        "M12.5 3a17 17 0 0 1 0 18",
    ).also { world = it }

private var world: ImageVector? = null

// Tabler's « link », for copying a shared Drive link
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Link: ImageVector
    get() = link ?: tablerOutline(
        "Link",
        "M9 15l6 -6",
        "M11 6l.463 -.536a5 5 0 0 1 7.071 7.072l-.534 .464",
        "M13 18l-.397 .534a5.068 5.068 0 0 1 -7.127 0a4.972 4.972 0 0 1 0 -7.071l.524 -.463",
    ).also { link = it }

private var link: ImageVector? = null

// Tabler's « unlink », for revoking or disconnecting a shared Drive link
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Unlink: ImageVector
    get() = unlink ?: tablerOutline(
        "Unlink",
        "M17 22v-2",
        "M9 15l6 -6",
        "M11 6l.463 -.536a5 5 0 0 1 7.071 7.072l-.534 .464",
        "M13 18l-.397 .534a5.068 5.068 0 0 1 -7.127 0a4.972 4.972 0 0 1 0 -7.071l.524 -.463",
        "M20 17h2",
        "M2 7h2",
        "M7 2v2",
    ).also { unlink = it }

private var unlink: ImageVector? = null

// Tabler's « link-plus », for connecting a shared Drive link
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.LinkPlus: ImageVector
    get() = linkPlus ?: tablerOutline(
        "LinkPlus",
        "M9 15l6 -6",
        "M11 6l.463 -.536a5 5 0 0 1 7.072 7.072l-.535 .464",
        "M12.603 18.534a5.07 5.07 0 0 1 -7.127 0a4.972 4.972 0 0 1 0 -7.071l.524 -.463",
        "M16 19h6",
        "M19 16v6",
    ).also { linkPlus = it }

private var linkPlus: ImageVector? = null

// Tabler's « info-circle », for Note Details
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.InfoCircle: ImageVector
    get() = infoCircle ?: tablerOutline(
        "InfoCircle",
        "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0",
        "M12 9h.01",
        "M11 12h1v4h1",
    ).also { infoCircle = it }

private var infoCircle: ImageVector? = null

// Tabler's « cloud », for Drive media storage policy
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Cloud: ImageVector
    get() = cloud ?: tablerOutline(
        "Cloud",
        "M6.657 18c-2.572 0 -4.657 -2.007 -4.657 -4.483c0 -2.475 2.085 -4.482 4.657 -4.482c.393 -1.762 1.794 -3.2 3.675 -3.773c1.88 -.572 3.956 -.193 5.444 1c1.488 1.19 2.162 3.007 1.77 4.769h.99c1.913 0 3.464 1.56 3.464 3.486c0 1.927 -1.551 3.487 -3.465 3.487h-11.878",
    ).also { cloud = it }

private var cloud: ImageVector? = null

// Tabler's « cloud-download », for downloading media locally from Drive
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.CloudDownload: ImageVector
    get() = cloudDownload ?: tablerOutline(
        "CloudDownload",
        "M19 18a3.5 3.5 0 0 0 0 -7h-1a5 4.5 0 0 0 -11 -2a4.6 4.4 0 0 0 -2.1 8.4",
        "M12 13l0 9",
        "M9 19l3 3l3 -3",
    ).also { cloudDownload = it }

private var cloudDownload: ImageVector? = null

// Tabler's « cloud-off », for removing local copy while keeping on Drive
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.CloudOff: ImageVector
    get() = cloudOff ?: tablerOutline(
        "CloudOff",
        "M3 3l18 18",
        "M18.745 14.749a3.5 3.5 0 0 0 .255 -3.749h-1a5 4.5 0 0 0 -9.974 -1.49",
        "M6.657 18c-2.572 0 -4.657 -2.007 -4.657 -4.483c0 -2.165 1.594 -3.972 3.713 -4.391",
        "M6.657 18h11.343",
    ).also { cloudOff = it }

private var cloudOff: ImageVector? = null

// Tabler's « circle-arrow-up », for app update advertising
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.CircleArrowUp: ImageVector
    get() = circleArrowUp ?: tablerOutline(
        "CircleArrowUp",
        "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0",
        "M12 8l-4 4",
        "M12 8v8",
        "M16 12l-4 -4",
    ).also { circleArrowUp = it }

private var circleArrowUp: ImageVector? = null

// Tabler's « browser », for per-note / folder / container / space link browser selection
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Browser: ImageVector
    get() = browser ?: tablerOutline(
        "Browser",
        "M4 4m0 1a1 1 0 0 1 1 -1h14a1 1 0 0 1 1 1v14a1 1 0 0 1 -1 1h-14a1 1 0 0 1 -1 -1z",
        "M4 8l16 0",
        "M8 4l0 4",
    ).also { browser = it }

private var browser: ImageVector? = null

// Tabler's « history », for restoring a note's previous local version
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.History: ImageVector
    get() = history ?: tablerOutline(
        "History",
        "M12 8l0 4l2 2",
        "M3.05 11a9 9 0 1 1 .5 4m-.5 5v-5h5",
    ).also { history = it }

private var history: ImageVector? = null

// Tabler's « download », the classic download icon used everywhere outside note downloads
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Download: ImageVector
    get() = download ?: tablerOutline(
        "Download",
        "M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2 -2v-2",
        "M7 11l5 5l5 -5",
        "M12 4l0 12",
    ).also { download = it }

private var download: ImageVector? = null

// Tabler's « icons », for choosing a note's custom icon
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Icons: ImageVector
    get() = icons ?: tablerOutline(
        "Icons",
        "M6.5 6.5m-3.5 0a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0",
        "M2.5 21h8l-4 -7z",
        "M14 3l7 7",
        "M14 10l7 -7",
        "M14 14h7v7h-7z",
    ).also { icons = it }

private var icons: ImageVector? = null

// Tabler's « copy », for copying a code block in the rendered pane
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Copy: ImageVector
    get() = copy ?: tablerOutline(
        "Copy",
        "M7 7m0 2.667a2.667 2.667 0 0 1 2.667 -2.667h8.666a2.667 2.667 0 0 1 2.667 2.667v8.666a2.667 2.667 0 0 1 -2.667 2.667h-8.666a2.667 2.667 0 0 1 -2.667 -2.667z",
        "M4.012 16.737a2.005 2.005 0 0 1 -1.012 -1.737v-10c0 -1.1 .9 -2 2 -2h10c.75 0 1.158 .385 1.5 1",
    ).also { copy = it }

private var copy: ImageVector? = null

// Tabler's « repeat », for looping audio playback
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Repeat: ImageVector
    get() = repeatIcon ?: tablerOutline(
        "Repeat",
        "M4 12v-3a3 3 0 0 1 3 -3h13m-3 -3l3 3l-3 3",
        "M20 12v3a3 3 0 0 1 -3 3h-13m3 3l-3 -3l3 -3",
    ).also { repeatIcon = it }

private var repeatIcon: ImageVector? = null

// Tabler's « maximize », for entering in-app full screen on media
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Maximize: ImageVector
    get() = maximizeIcon ?: tablerOutline(
        "Maximize",
        "M4 8v-2a2 2 0 0 1 2 -2h2",
        "M4 16v2a2 2 0 0 0 2 2h2",
        "M16 4h2a2 2 0 0 1 2 2v2",
        "M16 20h2a2 2 0 0 0 2 -2v-2",
    ).also { maximizeIcon = it }

private var maximizeIcon: ImageVector? = null

// Tabler's « minimize », for exiting in-app full screen on media
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Minimize: ImageVector
    get() = minimizeIcon ?: tablerOutline(
        "Minimize",
        "M15 19v-2a2 2 0 0 1 2 -2h2",
        "M15 5v2a2 2 0 0 0 2 2h2",
        "M5 15h2a2 2 0 0 1 2 2v2",
        "M5 9h2a2 2 0 0 0 2 -2v-2",
    ).also { minimizeIcon = it }

private var minimizeIcon: ImageVector? = null

// Tabler's « mail », for native email sharing actions
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Mail: ImageVector
    get() = mailIcon ?: tablerOutline(
        "Mail",
        "M3 7a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-10z",
        "M3 7l9 6l9 -6",
    ).also { mailIcon = it }

private var mailIcon: ImageVector? = null

// Tabler's « bookmark-plus », for bookmarking the open note from the mobile rail (distinct from the Favorites filter)
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.BookmarkPlus: ImageVector
    get() = bookmarkPlusIcon ?: tablerOutline(
        "BookmarkPlus",
        "M12.5 17l-6.5 4v-17a1 1 0 0 1 1 -1h10a1 1 0 0 1 1 1v7.5",
        "M16 19h6",
        "M19 16v6",
    ).also { bookmarkPlusIcon = it }

private var bookmarkPlusIcon: ImageVector? = null

// Tabler's « arrows-sort », for the mobile explorer sort toggle pill
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.ArrowsSort: ImageVector
    get() = arrowsSortIcon ?: tablerOutline(
        "ArrowsSort",
        "M3 9l4 -4l4 4m-4 -4v14",
        "M21 15l-4 4l-4 -4m4 4v-14",
    ).also { arrowsSortIcon = it }

private var arrowsSortIcon: ImageVector? = null

// Tabler's « stack-2 », for the mobile rail tree-view menu
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Stack2: ImageVector
    get() = stack2Icon ?: tablerOutline(
        "Stack2",
        "M12 4l-8 4l8 4l8 -4l-8 -4",
        "M4 12l8 4l8 -4",
        "M4 16l8 4l8 -4",
    ).also { stack2Icon = it }

private var stack2Icon: ImageVector? = null

// Coffee cup outline matching the Noteelus Ko-fi support icon, for Settings > About
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.Coffee: ImageVector
    get() = coffeeIcon ?: ImageVector.Builder(
        name = "Coffee",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        listOf(
            "M3.5 7.5h13v6.2a5.3 5.3 0 0 1 -5.3 5.3h-2.4a5.3 5.3 0 0 1 -5.3 -5.3v-6.2z",
            "M16.5 9.2h2a2.5 2.5 0 0 1 0 5h-2",
        ).forEach { path ->
            addPath(
                pathData = addPathNodes(path),
                fill = SolidColor(Color(0x00000000)),
                stroke = SolidColor(Color(0xFF000000)),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                strokeLineMiter = 4f,
            )
        }
    }.build().also { coffeeIcon = it }

private var coffeeIcon: ImageVector? = null

// Filled heart layered inside ActionbarIconPack.Coffee for the Ko-fi support button
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.CoffeeHeart: ImageVector
    get() = coffeeHeartIcon ?: ImageVector.Builder(
        name = "CoffeeHeart",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        addPath(
            pathData = addPathNodes("M10 15.2l-2.1 -2.05a1.48 1.48 0 0 1 2.1 -2.08a1.48 1.48 0 0 1 2.1 2.08z"),
            fill = SolidColor(Color(0xFF000000)),
            stroke = null,
        )
    }.build().also { coffeeHeartIcon = it }

private var coffeeHeartIcon: ImageVector? = null

// Tabler's « text-scan-2 » without its lines: a T in the four corners of a frame, the glyph the
// desktop's tray already gives « Extraire le texte (OCR) ». For the same on a picture of a note
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.TextScan: ImageVector
    get() = textScanIcon ?: tablerOutline(
        "TextScan",
        "M4 8v-2a2 2 0 0 1 2 -2h2",
        "M4 16v2a2 2 0 0 0 2 2h2",
        "M16 4h2a2 2 0 0 1 2 2v2",
        "M16 20h2a2 2 0 0 0 2 -2v-2",
        "M8 9h8",
        "M12 9v7",
    ).also { textScanIcon = it }

private var textScanIcon: ImageVector? = null

// Tabler's « qrcode », for « Partager par lien / QR code »
val com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack.QrCode: ImageVector
    get() = qrCode ?: tablerOutline(
        "QrCode",
        "M4 5a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
        "M7 17l0 .01",
        "M14 5a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
        "M7 7l0 .01",
        "M4 15a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
        "M17 7l0 .01",
        "M14 14l3 0",
        "M20 14l0 .01",
        "M14 14l0 3",
        "M14 20l3 0",
        "M17 17l3 0",
        "M20 17l0 3",
    ).also { qrCode = it }

private var qrCode: ImageVector? = null
