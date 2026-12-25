#!/usr/bin/env python3
"""Adds Open With document types and Spotlight/App metadata to a macOS Info.plist."""

import plistlib
import sys
from pathlib import Path

DOCUMENT_TYPES = [
    {
        "CFBundleTypeName": "Markdown Document",
        "CFBundleTypeRole": "Editor",
        "LSHandlerRank": "Alternate",
        "CFBundleTypeExtensions": ["md", "markdown"],
        "LSItemContentTypes": ["net.daringfireball.markdown"],
    },
    {
        "CFBundleTypeName": "Plain Text Document",
        "CFBundleTypeRole": "Editor",
        "LSHandlerRank": "Alternate",
        "CFBundleTypeExtensions": ["txt"],
        "LSItemContentTypes": ["public.plain-text"],
    },
    {
        "CFBundleTypeName": "JSON Document",
        "CFBundleTypeRole": "Editor",
        "LSHandlerRank": "Alternate",
        "CFBundleTypeExtensions": ["json"],
        "LSItemContentTypes": ["public.json"],
    },
    {
        "CFBundleTypeName": "Word Document",
        "CFBundleTypeRole": "Viewer",
        "LSHandlerRank": "Alternate",
        "CFBundleTypeExtensions": ["docx"],
        "LSItemContentTypes": ["org.openxmlformats.wordprocessingml.document"],
    },
    {
        "CFBundleTypeName": "OpenDocument Text",
        "CFBundleTypeRole": "Viewer",
        "LSHandlerRank": "Alternate",
        "CFBundleTypeExtensions": ["odt"],
        "LSItemContentTypes": ["org.oasis-open.opendocument.text"],
    },
    {
        "CFBundleTypeName": "Rich Text Document",
        "CFBundleTypeRole": "Viewer",
        "LSHandlerRank": "Alternate",
        "CFBundleTypeExtensions": ["rtf"],
        "LSItemContentTypes": ["public.rtf"],
    },
    {
        "CFBundleTypeName": "HTML Document",
        "CFBundleTypeRole": "Viewer",
        "LSHandlerRank": "Alternate",
        "CFBundleTypeExtensions": ["html", "htm"],
        "LSItemContentTypes": ["public.html"],
    },
    {
        "CFBundleTypeName": "PDF Document",
        "CFBundleTypeRole": "Viewer",
        "LSHandlerRank": "Alternate",
        "CFBundleTypeExtensions": ["pdf"],
        "LSItemContentTypes": ["com.adobe.pdf"],
    },
    {
        "CFBundleTypeName": "Comic Book ZIP Archive",
        "CFBundleTypeRole": "Viewer",
        "LSHandlerRank": "Alternate",
        "CFBundleTypeExtensions": ["cbz"],
        "LSItemContentTypes": ["public.cbz-archive", "com.noteelus.cbz"],
    },
    {
        "CFBundleTypeName": "Comic Book RAR Archive",
        "CFBundleTypeRole": "Viewer",
        "LSHandlerRank": "Alternate",
        "CFBundleTypeExtensions": ["cbr"],
        "LSItemContentTypes": ["public.cbr-archive", "com.noteelus.cbr"],
    },
    {
        "CFBundleTypeName": "Comic Book 7-Zip Archive",
        "CFBundleTypeRole": "Viewer",
        "LSHandlerRank": "Alternate",
        "CFBundleTypeExtensions": ["cb7"],
        "LSItemContentTypes": ["public.cb7-archive", "com.noteelus.cb7"],
    },
    {
        "CFBundleTypeName": "Comic Book TAR Archive",
        "CFBundleTypeRole": "Viewer",
        "LSHandlerRank": "Alternate",
        "CFBundleTypeExtensions": ["cbt"],
        "LSItemContentTypes": ["public.cbt-archive", "com.noteelus.cbt"],
    },
]

IMPORTED_UTIS = [
    {
        "UTTypeIdentifier": "net.daringfireball.markdown",
        "UTTypeDescription": "Markdown Document",
        "UTTypeConformsTo": ["public.plain-text"],
        "UTTypeTagSpecification": {
            "public.filename-extension": ["md", "markdown"],
            "public.mime-type": ["text/markdown", "text/x-markdown"],
        },
    },
    {
        "UTTypeIdentifier": "org.oasis-open.opendocument.text",
        "UTTypeDescription": "OpenDocument Text",
        "UTTypeConformsTo": ["public.data", "public.content", "public.composite-content"],
        "UTTypeTagSpecification": {
            "public.filename-extension": ["odt"],
            "public.mime-type": ["application/vnd.oasis.opendocument.text"],
        },
    },
    {
        "UTTypeIdentifier": "com.noteelus.cbz",
        "UTTypeDescription": "Comic Book ZIP Archive",
        "UTTypeConformsTo": ["public.archive", "public.data"],
        "UTTypeTagSpecification": {
            "public.filename-extension": ["cbz"],
            "public.mime-type": ["application/vnd.comicbook+zip", "application/x-cbz"],
        },
    },
    {
        "UTTypeIdentifier": "com.noteelus.cbr",
        "UTTypeDescription": "Comic Book RAR Archive",
        "UTTypeConformsTo": ["public.archive", "public.data"],
        "UTTypeTagSpecification": {
            "public.filename-extension": ["cbr"],
            "public.mime-type": ["application/vnd.comicbook-rar", "application/x-cbr"],
        },
    },
    {
        "UTTypeIdentifier": "com.noteelus.cb7",
        "UTTypeDescription": "Comic Book 7-Zip Archive",
        "UTTypeConformsTo": ["public.archive", "public.data"],
        "UTTypeTagSpecification": {
            "public.filename-extension": ["cb7"],
            "public.mime-type": ["application/x-cb7"],
        },
    },
    {
        "UTTypeIdentifier": "com.noteelus.cbt",
        "UTTypeDescription": "Comic Book TAR Archive",
        "UTTypeConformsTo": ["public.archive", "public.data"],
        "UTTypeTagSpecification": {
            "public.filename-extension": ["cbt"],
            "public.mime-type": ["application/x-cbt"],
        },
    },
]


def patch_plist(path: Path) -> None:
    with path.open("rb") as f:
        data = plistlib.load(f)

    data["LSApplicationCategoryType"] = "public.app-category.productivity"
    data["CFBundleDisplayName"] = "Noteelus"
    data["MDItemDescription"] = (
        "Minimalist offline notes app with live math, charts, travel maps, and locked vaults."
    )
    data["MDItemKeywords"] = (
        "notes, markdown, offline, math, charts, maps, budget, agenda, vault, productivity"
    )
    data["CFBundleGetInfoString"] = (
        "Noteelus · Minimalist offline notes app with live math, charts, travel maps, and locked vaults."
    )
    data["NSHumanReadableCopyright"] = "Copyright © 2026 Noteelus"

    data["CFBundleDocumentTypes"] = DOCUMENT_TYPES
    existing_utis = [
        uti
        for uti in data.get("UTImportedTypeDeclarations", [])
        if uti.get("UTTypeIdentifier") not in {item["UTTypeIdentifier"] for item in IMPORTED_UTIS}
    ]
    data["UTImportedTypeDeclarations"] = existing_utis + IMPORTED_UTIS
    data.setdefault(
        "NSMicrophoneUsageDescription",
        "Noteelus records microphone audio during screen video captures when you enable the microphone.",
    )
    data.setdefault(
        "NSCameraUsageDescription",
        "Noteelus records your webcam overlay during screen video captures when you enable Record Camera.",
    )
    data.setdefault(
        "NSScreenCaptureUsageDescription",
        "Noteelus captures screenshots, scroll captures, and screen recordings when you trigger a capture.",
    )
    data.setdefault(
        "NSAppleEventsUsageDescription",
        "Noteelus reads the active browser tab URL and title when you trigger a Webclip.",
    )
    data.setdefault("NSUserNotificationAlertStyle", "banner")

    with path.open("wb") as f:
        plistlib.dump(data, f, fmt=plistlib.FMT_XML, sort_keys=False)


def main() -> int:
    if len(sys.argv) != 2:
        print(f"Usage: {sys.argv[0]} <Info.plist>", file=sys.stderr)
        return 1
    patch_plist(Path(sys.argv[1]))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
