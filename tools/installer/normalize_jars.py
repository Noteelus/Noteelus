#!/usr/bin/env python3
"""Rewrites unsigned JAR archives deterministically (sorted entries, fixed timestamps).

Eliminates wall-clock timestamp churn so unchanged JARs produce identical bytes across builds,
dramatically shrinking binary and tree-level app update deltas.
"""
from __future__ import annotations

import os
import pathlib
import sys
import tempfile
import zipfile

FIXED_DATE_TIME = (2020, 1, 1, 0, 0, 0)
SIGNATURE_EXTS = (".sf", ".dsa", ".rsa", ".ec")
ALREADY_COMPRESSED_EXTS = (
    ".apk",
    ".bin",
    ".zip",
    ".jar",
    ".png",
    ".jpg",
    ".jpeg",
    ".webp",
    ".gif",
    ".mp4",
    ".webm",
    ".woff2",
)
FILE_ATTR = 0o644 << 16
DIR_ATTR = 0o755 << 16
UNIX_CREATE_SYSTEM = 3


def is_signed_jar(zf: zipfile.ZipFile) -> bool:
    for name in zf.namelist():
        upper = name.upper()
        if upper.startswith("META-INF/") and "/" not in name[9:] and upper.lower().endswith(SIGNATURE_EXTS):
            return True
    return False


def normalize_jar(jar_path: pathlib.Path) -> bool:
    """Normalizes a single JAR in place. Returns True if rewritten, False if skipped."""
    with zipfile.ZipFile(jar_path, "r") as zin:
        if is_signed_jar(zin):
            return False
        infos = sorted(zin.infolist(), key=lambda info: info.filename)
        fd, tmp_name = tempfile.mkstemp(prefix=".norm-", suffix=".jar", dir=str(jar_path.parent))
        os.close(fd)
        tmp_path = pathlib.Path(tmp_name)
        try:
            with zipfile.ZipFile(tmp_path, "w") as zout:
                for info in infos:
                    is_dir = info.is_dir()
                    already_compressed = info.filename.lower().endswith(ALREADY_COMPRESSED_EXTS)
                    comp_type = zipfile.ZIP_STORED if (is_dir or already_compressed) else zipfile.ZIP_DEFLATED
                    out_info = zipfile.ZipInfo(filename=info.filename, date_time=FIXED_DATE_TIME)
                    out_info.compress_type = comp_type
                    out_info.extra = b""
                    out_info.comment = b""
                    out_info.create_system = UNIX_CREATE_SYSTEM
                    out_info.external_attr = DIR_ATTR if is_dir else FILE_ATTR
                    out_info.internal_attr = info.internal_attr
                    data = b"" if is_dir else zin.read(info.filename)
                    if comp_type == zipfile.ZIP_DEFLATED:
                        zout.writestr(out_info, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=6)
                    else:
                        zout.writestr(out_info, data, compress_type=zipfile.ZIP_STORED)
            # Preserve existing file mode if possible
            try:
                mode = jar_path.stat().st_mode & 0o777
                os.chmod(tmp_path, mode)
            except OSError:
                pass
            os.replace(tmp_path, jar_path)
            return True
        except Exception:
            tmp_path.unlink(missing_ok=True)
            raise


def collect_jars(paths: list[str]) -> list[pathlib.Path]:
    jars: list[pathlib.Path] = []
    for raw in paths:
        p = pathlib.Path(raw)
        if p.is_file() and p.suffix.lower() == ".jar":
            jars.append(p)
        elif p.is_dir():
            jars.extend(sorted(j for j in p.rglob("*.jar") if j.is_file()))
        else:
            raise FileNotFoundError(f"Path not found or not a .jar/directory: {p}")
    return jars


def main(argv: list[str]) -> int:
    if len(argv) < 2:
        print(f"Usage: {argv[0]} <dir_or_jar> [...]", file=sys.stderr)
        return 2
    jars = collect_jars(argv[1:])
    rewritten = 0
    skipped = 0
    for jar in jars:
        if normalize_jar(jar):
            rewritten += 1
        else:
            skipped += 1
    print(f"Normalized {rewritten} JAR(s) ({skipped} signed skipped)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
