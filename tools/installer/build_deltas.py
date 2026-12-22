#!/usr/bin/env python3
"""Generates cross-platform app update deltas (.ndelta) for Noteelus releases.

Formats:
  - NBD1 (file delta, used for Linux AppImage and Android APK, and patched files inside NTD1):
      GZIP-compressed stream (mtime=0) containing:
        magic: b"NBD1" (4B)
        oldSize: uint64 BE, oldSha256: 32B
        newSize: uint64 BE, newSha256: 32B
        ops:
          0x00 END
          0x01 COPY   (oldOffset: uint64 BE, length: uint32 BE)   [max 16 MiB per op]
          0x02 INSERT (length: uint32 BE, bytes)                   [max 16 MiB per op]

  - NTD1 (tree delta, used for macOS .pkg -> Noteelus.app and Windows NSIS .exe -> app dir):
      ZIP archive containing manifest.json, patches/<n>.nbd1 (stored), and files/<n> (deflated).
"""
from __future__ import annotations

import argparse
import concurrent.futures
import gzip
import hashlib
import io
import json
import os
import pathlib
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import threading
import urllib.request
import zipfile
import zlib

REPO_ROOT = pathlib.Path(__file__).resolve().parent.parent.parent
DEFAULT_DIST = REPO_ROOT / "dist"
DEFAULT_CACHE = REPO_ROOT / "tools" / "installer" / "cache" / "prev-releases"
DEFAULT_CHANGELOG = REPO_ROOT / "site" / "CHANGELOG.md"
GITHUB_REPO = "Noteelus/noteelus.github.io"
RELEASE_BASE_URL = f"https://github.com/{GITHUB_REPO}/releases/download"

DEFAULT_DEPTH = 3
MAX_DELTA_RATIO = 0.85
MAX_OP_BYTES = 16 * 1024 * 1024  # 16 MiB: safely fits in signed int32 on JVM DataInputStream

NBD1_MAGIC = b"NBD1"
NBDZ_MAGIC = b"NBDZ"
NBDZ_MAX_FILE_BYTES = 1 << 28  # 256 MiB max window for zstd --patch-from
OP_END = 0x00
OP_COPY = 0x01
OP_INSERT = 0x02

PLATFORMS = ("mac-apple-silicon", "mac-intel", "windows", "linux-x64", "android")
ASSET_TEMPLATES = {
    "mac-apple-silicon": "Noteelus-{version}-mac-apple-silicon.pkg",
    "mac-intel": "Noteelus-{version}-mac-intel.pkg",
    "windows": "Noteelus-{version}-windows.exe",
    "linux-x64": "Noteelus-{version}-linux-x86_64.AppImage",
    "android": "Noteelus-{version}-android.apk",
}
DELTA_KIND = {
    "mac-apple-silicon": "tree",
    "mac-intel": "tree",
    "windows": "tree",
    "linux-x64": "file",
    "android": "file",
}

WIN_KEEP_TOP = {"noteelus.exe", "noteelus.ico", "app", "runtime"}
JAR_HASH_RE = re.compile(r"^(.+)-[0-9a-f]{16,64}\.jar$", re.IGNORECASE)
SEMVER_RE = re.compile(r"^(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.-]+))?$")


def parse_semver(raw: str) -> tuple[int, int, int] | None:
    cleaned = raw.strip().lstrip("vV")
    m = SEMVER_RE.match(cleaned)
    if not m or m.group(4) is not None:
        return None
    return (int(m.group(1)), int(m.group(2)), int(m.group(3)))


def sha256_bytes(data: bytes) -> bytes:
    return hashlib.sha256(data).digest()


def sha256_file_hex(path: pathlib.Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        while True:
            chunk = f.read(65536)
            if not chunk:
                break
            h.update(chunk)
    return h.hexdigest().lower()


def _write_copy_ops(writer, old_offset: int, length: int) -> None:
    pos = old_offset
    rem = length
    while rem > 0:
        chunk = min(rem, MAX_OP_BYTES)
        writer.write(struct.pack(">BQI", OP_COPY, pos, chunk))
        pos += chunk
        rem -= chunk


def _write_insert_ops(writer, data: bytes | memoryview) -> None:
    total = len(data)
    pos = 0
    while pos < total:
        chunk = min(total - pos, MAX_OP_BYTES)
        writer.write(struct.pack(">BI", OP_INSERT, chunk))
        writer.write(data[pos : pos + chunk])
        pos += chunk


def build_nbd1_bytes(old_b: bytes, new_b: bytes, *, key_len: int = 32, min_match: int = 64) -> bytes:
    """Computes a deterministic NBD1 binary delta using content-defined anchor matching."""
    n_old = len(old_b)
    n_new = len(new_b)
    old_sha = sha256_bytes(old_b)
    new_sha = sha256_bytes(new_b)

    buf = io.BytesIO()
    with gzip.GzipFile(filename="", mode="wb", compresslevel=9, fileobj=buf, mtime=0) as gz:
        gz.write(NBD1_MAGIC)
        gz.write(struct.pack(">Q", n_old))
        gz.write(old_sha)
        gz.write(struct.pack(">Q", n_new))
        gz.write(new_sha)

        if n_old < key_len or n_new < min_match:
            if n_new > 0:
                _write_insert_ops(gz, new_b)
        else:
            # Anchor on ZIP local headers plus ~1/1024 (<=60 MB) or ~1/2048 (>60 MB) content markers.
            pat = re.compile(rb"PK\x03\x04|\x00[\x00-\x3f]" if n_new <= 60 * 1024 * 1024 else rb"PK\x03\x04|\x00[\x00-\x1f]")
            idx: dict[bytes, int] = {}
            for m in pat.finditer(old_b):
                p = m.start()
                if p + key_len <= n_old:
                    k = old_b[p : p + key_len]
                    if k not in idx:
                        idx[k] = p

            lit_start = 0
            pos = 0
            for m in pat.finditer(new_b):
                i = m.start()
                if i < pos or i + key_len > n_new:
                    continue
                p = idx.get(new_b[i : i + key_len])
                if p is None:
                    continue

                # Extend backward up to lit_start.
                back = 0
                max_back = min(i - lit_start, p)
                while back + 4096 <= max_back and new_b[i - back - 4096 : i - back] == old_b[p - back - 4096 : p - back]:
                    back += 4096
                while back < max_back and new_b[i - back - 1] == old_b[p - back - 1]:
                    back += 1

                m_new = i - back
                m_old = p - back

                # Extend forward.
                mlen = key_len + back
                while (
                    m_new + mlen + 4096 <= n_new
                    and m_old + mlen + 4096 <= n_old
                    and new_b[m_new + mlen : m_new + mlen + 4096] == old_b[m_old + mlen : m_old + mlen + 4096]
                ):
                    mlen += 4096
                while m_new + mlen < n_new and m_old + mlen < n_old and new_b[m_new + mlen] == old_b[m_old + mlen]:
                    mlen += 1

                if mlen >= min_match:
                    if m_new > lit_start:
                        _write_insert_ops(gz, memoryview(new_b)[lit_start:m_new])
                    _write_copy_ops(gz, m_old, mlen)
                    pos = m_new + mlen
                    lit_start = pos

            if lit_start < n_new:
                _write_insert_ops(gz, memoryview(new_b)[lit_start:n_new])

        gz.write(struct.pack(">B", OP_END))

    return buf.getvalue()


def create_nbd1(old_bytes: bytes, new_bytes: bytes, out_path: pathlib.Path) -> int:
    delta_bytes = build_nbd1_bytes(old_bytes, new_bytes)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_bytes(delta_bytes)
    return len(delta_bytes)


def find_zstd_bin() -> str | None:
    found = shutil.which("zstd")
    if found:
        return found
    for candidate in ("/opt/homebrew/bin/zstd", "/usr/local/bin/zstd"):
        if pathlib.Path(candidate).is_file():
            return candidate
    return None


def build_nbdz_bytes(old_b: bytes, new_b: bytes, *, level: int = 11, threads: int = 4) -> bytes | None:
    """Computes an NBDZ binary delta wrapping a zstd --patch-from frame, or None if unavailable/too large."""
    zstd_bin = find_zstd_bin()
    n_old = len(old_b)
    n_new = len(new_b)
    if not zstd_bin or n_old == 0 or max(n_old, n_new) > NBDZ_MAX_FILE_BYTES:
        return None
    window_log = max(20, min(28, max(n_old, n_new, 1).bit_length()))
    with tempfile.TemporaryDirectory(prefix="noteelus-nbdz-") as tmp_str:
        tmp = pathlib.Path(tmp_str)
        old_p = tmp / "old.bin"
        new_p = tmp / "new.bin"
        out_p = tmp / "patch.zst"
        old_p.write_bytes(old_b)
        new_p.write_bytes(new_b)
        cmd = [zstd_bin, f"-{level}", f"-T{max(1, threads)}", f"--long={window_log}", "--patch-from", str(old_p), str(new_p), "-o", str(out_p)]
        proc = subprocess.run(cmd, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        if proc.returncode != 0 or not out_p.is_file():
            return None
        payload = out_p.read_bytes()
    header = NBDZ_MAGIC + struct.pack(">Q", n_old) + sha256_bytes(old_b) + struct.pack(">Q", n_new) + sha256_bytes(new_b) + struct.pack(">B", window_log)
    return header + payload


def create_nbdz(old_bytes: bytes, new_bytes: bytes, out_path: pathlib.Path, *, level: int = 11, threads: int = 4) -> int:
    delta_bytes = build_nbdz_bytes(old_bytes, new_bytes, level=level, threads=threads)
    if delta_bytes is None:
        raise RuntimeError("zstd unavailable or file exceeds NBDZ 256 MiB limit")
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_bytes(delta_bytes)
    return len(delta_bytes)


def build_best_patch_bytes(old_b: bytes, new_b: bytes) -> tuple[bytes, str]:
    """Returns (patch_bytes, ext) preferring NBDZ (zstd --patch-from) and falling back to NBD1 (gzip)."""
    if len(old_b) >= 65536 and max(len(old_b), len(new_b)) <= NBDZ_MAX_FILE_BYTES:
        nbdz = build_nbdz_bytes(old_b, new_b)
        if nbdz is not None:
            return nbdz, "nbdz"
    return build_nbd1_bytes(old_b, new_b), "nbd1"


def read_nbd1_header(path: pathlib.Path) -> tuple[int, str, int, str]:
    """Returns (old_size, old_sha256_hex, new_size, new_sha256_hex) from an NBD1 or NBDZ file."""
    with path.open("rb") as f:
        prefix = f.read(4)
    if prefix == NBDZ_MAGIC:
        with path.open("rb") as f:
            header = f.read(85)
        if len(header) != 85 or header[:4] != NBDZ_MAGIC:
            raise ValueError(f"Invalid NBDZ header in {path}")
        old_size = struct.unpack_from(">Q", header, 4)[0]
        old_sha = header[12:44].hex()
        new_size = struct.unpack_from(">Q", header, 44)[0]
        new_sha = header[52:84].hex()
        return old_size, old_sha, new_size, new_sha
    with gzip.open(path, "rb") as gz:
        header = gz.read(4 + 8 + 32 + 8 + 32)
    if len(header) != 84 or header[:4] != NBD1_MAGIC:
        raise ValueError(f"Invalid NBD1 header in {path}")
    old_size = struct.unpack_from(">Q", header, 4)[0]
    old_sha = header[12:44].hex()
    new_size = struct.unpack_from(">Q", header, 44)[0]
    new_sha = header[52:84].hex()
    return old_size, old_sha, new_size, new_sha


def _read_exact(stream, n: int) -> bytes:
    out = bytearray()
    while len(out) < n:
        chunk = stream.read(n - len(out))
        if not chunk:
            raise ValueError("Unexpected EOF in NBD1 stream")
        out.extend(chunk)
    return bytes(out)


def apply_nbd1_stream(old_path: pathlib.Path, gz_stream, out_path: pathlib.Path, expected_new_sha256: str | None = None) -> None:
    header = _read_exact(gz_stream, 84)
    if header[:4] != NBD1_MAGIC:
        raise ValueError("Invalid NBD1 magic")
    old_size = struct.unpack_from(">Q", header, 4)[0]
    old_sha = header[12:44]
    new_size = struct.unpack_from(">Q", header, 44)[0]
    new_sha = header[52:84]

    if old_path.stat().st_size != old_size:
        raise ValueError(f"Old file size mismatch: {old_path.stat().st_size} != {old_size}")
    actual_old_sha = bytes.fromhex(sha256_file_hex(old_path))
    if actual_old_sha != old_sha:
        raise ValueError("Old file SHA-256 mismatch")

    out_path.parent.mkdir(parents=True, exist_ok=True)
    digest = hashlib.sha256()
    written = 0
    try:
        with old_path.open("rb") as fold, out_path.open("wb") as fout:
            while True:
                op_b = gz_stream.read(1)
                if not op_b:
                    raise ValueError("Missing OP_END in NBD1 stream")
                op = op_b[0]
                if op == OP_END:
                    break
                if op == OP_COPY:
                    old_off, length = struct.unpack(">QI", _read_exact(gz_stream, 12))
                    if length <= 0 or old_off + length > old_size:
                        raise ValueError("Out-of-bounds OP_COPY")
                    fold.seek(old_off)
                    rem = length
                    while rem > 0:
                        chunk = fold.read(min(rem, 65536))
                        if not chunk:
                            raise ValueError("Unexpected EOF reading old file")
                        fout.write(chunk)
                        digest.update(chunk)
                        written += len(chunk)
                        rem -= len(chunk)
                elif op == OP_INSERT:
                    length = struct.unpack(">I", _read_exact(gz_stream, 4))[0]
                    if length <= 0:
                        raise ValueError("Invalid OP_INSERT length")
                    rem = length
                    while rem > 0:
                        chunk = gz_stream.read(min(rem, 65536))
                        if not chunk:
                            raise ValueError("Unexpected EOF reading OP_INSERT")
                        fout.write(chunk)
                        digest.update(chunk)
                        written += len(chunk)
                        rem -= len(chunk)
                else:
                    raise ValueError(f"Unknown NBD1 op: {op:#x}")

        if written != new_size:
            raise ValueError(f"Output size mismatch: {written} != {new_size}")
        actual_new_sha = digest.digest()
        if actual_new_sha != new_sha:
            raise ValueError("Output SHA-256 mismatch against NBD1 header")
        if expected_new_sha256 and actual_new_sha.hex() != expected_new_sha256.lower():
            raise ValueError("Output SHA-256 mismatch against expected hash")
    except Exception:
        out_path.unlink(missing_ok=True)
        raise


def apply_nbd1(old_path: pathlib.Path, delta_path: pathlib.Path, out_path: pathlib.Path, expected_new_sha256: str | None = None) -> None:
    with gzip.open(delta_path, "rb") as gz:
        apply_nbd1_stream(old_path, gz, out_path, expected_new_sha256=expected_new_sha256)


def apply_nbdz_stream(old_path: pathlib.Path, raw_stream, out_path: pathlib.Path, expected_new_sha256: str | None = None) -> None:
    header = _read_exact(raw_stream, 85)
    if header[:4] != NBDZ_MAGIC:
        raise ValueError("Invalid NBDZ magic")
    old_size = struct.unpack_from(">Q", header, 4)[0]
    old_sha = header[12:44]
    new_size = struct.unpack_from(">Q", header, 44)[0]
    new_sha = header[52:84]
    window_log = header[84]
    if window_log < 10 or window_log > 28:
        raise ValueError(f"Invalid NBDZ windowLog: {window_log}")
    if old_size > NBDZ_MAX_FILE_BYTES:
        raise ValueError(f"NBDZ old_size exceeds limit: {old_size}")
    if old_path.stat().st_size != old_size:
        raise ValueError(f"Old file size mismatch: {old_path.stat().st_size} != {old_size}")
    actual_old_sha = bytes.fromhex(sha256_file_hex(old_path))
    if actual_old_sha != old_sha:
        raise ValueError("Old file SHA-256 mismatch")

    zstd_bin = find_zstd_bin()
    if not zstd_bin:
        raise RuntimeError("zstd is required to apply NBDZ patches")

    out_path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="noteelus-nbdz-apply-") as tmp_str:
        zst_p = pathlib.Path(tmp_str) / "patch.zst"
        with zst_p.open("wb") as fz:
            shutil.copyfileobj(raw_stream, fz, length=65536)
        try:
            subprocess.run(
                [zstd_bin, "-d", "-f", f"--long={window_log}", "--patch-from", str(old_path), str(zst_p), "-o", str(out_path)],
                check=True,
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )
            if out_path.stat().st_size != new_size:
                raise ValueError(f"Output size mismatch: {out_path.stat().st_size} != {new_size}")
            actual_new_sha = bytes.fromhex(sha256_file_hex(out_path))
            if actual_new_sha != new_sha:
                raise ValueError("Output SHA-256 mismatch against NBDZ header")
            if expected_new_sha256 and actual_new_sha.hex() != expected_new_sha256.lower():
                raise ValueError("Output SHA-256 mismatch against expected hash")
        except Exception:
            out_path.unlink(missing_ok=True)
            raise


def apply_patch_stream(old_path: pathlib.Path, raw_stream, out_path: pathlib.Path, expected_new_sha256: str | None = None) -> None:
    prefix = _read_exact(raw_stream, 4)
    chained = io.BytesIO(prefix + raw_stream.read()) if not hasattr(raw_stream, "peek") else None
    if chained is not None:
        stream = chained
    else:
        stream = _PrefixStream(prefix, raw_stream)
    if prefix[:2] == b"\x1f\x8b":
        with gzip.GzipFile(fileobj=stream, mode="rb") as gz:
            apply_nbd1_stream(old_path, gz, out_path, expected_new_sha256=expected_new_sha256)
    elif prefix == NBDZ_MAGIC:
        apply_nbdz_stream(old_path, stream, out_path, expected_new_sha256=expected_new_sha256)
    else:
        raise ValueError(f"Unknown patch format magic: {prefix!r}")


class _PrefixStream:
    def __init__(self, prefix: bytes, stream) -> None:
        self._buf = prefix
        self._stream = stream

    def read(self, size: int = -1) -> bytes:
        if self._buf:
            if size is None or size < 0:
                out = self._buf + self._stream.read()
                self._buf = b""
                return out
            out = self._buf[:size]
            self._buf = self._buf[size:]
            if len(out) < size:
                out += self._stream.read(size - len(out))
            return out
        return self._stream.read(size)


def apply_patch(old_path: pathlib.Path, delta_path: pathlib.Path, out_path: pathlib.Path, expected_new_sha256: str | None = None) -> None:
    with delta_path.open("rb") as raw:
        apply_patch_stream(old_path, raw, out_path, expected_new_sha256=expected_new_sha256)


def _jar_prefix(rel_posix: str) -> str | None:
    parts = rel_posix.rsplit("/", 1)
    folder = parts[0] + "/" if len(parts) == 2 else ""
    name = parts[-1]
    m = JAR_HASH_RE.match(name)
    if not m:
        return None
    return folder + m.group(1)


def _collect_tree(root: pathlib.Path) -> tuple[dict[str, tuple[str, pathlib.Path]], dict[str, str]]:
    """Returns (files_map, symlinks_map) keyed by sorted POSIX relative paths."""
    files: dict[str, tuple[str, pathlib.Path]] = {}
    symlinks: dict[str, str] = {}
    for p in sorted(root.rglob("*"), key=lambda x: x.relative_to(root).as_posix()):
        rel = p.relative_to(root).as_posix()
        if p.is_symlink():
            symlinks[rel] = os.readlink(p)
        elif p.is_file():
            files[rel] = (sha256_file_hex(p), p)
    return files, symlinks


def create_ntd1(
    old_dir: pathlib.Path,
    new_dir: pathlib.Path,
    from_version: str,
    to_version: str,
    platform: str,
    out_path: pathlib.Path,
    *,
    old_collected: tuple[dict[str, tuple[str, pathlib.Path]], dict[str, str]] | None = None,
    new_collected: tuple[dict[str, tuple[str, pathlib.Path]], dict[str, str]] | None = None,
) -> int:
    old_files, _old_symlinks = old_collected if old_collected is not None else _collect_tree(old_dir)
    new_files, new_symlinks = new_collected if new_collected is not None else _collect_tree(new_dir)

    old_by_jar_prefix: dict[str, list[str]] = {}
    for rel in old_files:
        pref = _jar_prefix(rel)
        if pref is not None:
            old_by_jar_prefix.setdefault(pref, []).append(rel)

    all_paths = sorted(set(new_files.keys()) | set(new_symlinks.keys()))
    entries: list[dict] = []
    patch_counter = 0
    file_counter = 0

    out_path.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(out_path, "w") as zf:
        def add_file_entry(rel: str, data: bytes, sha: str, mode: int) -> None:
            nonlocal file_counter
            data_name = f"files/{file_counter}"
            file_counter += 1
            zinfo = zipfile.ZipInfo(data_name, date_time=(2020, 1, 1, 0, 0, 0))
            zinfo.compress_type = zipfile.ZIP_DEFLATED
            zf.writestr(zinfo, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=6)
            entries.append({
                "path": rel,
                "op": "add",
                "sha256": sha,
                "dataEntry": data_name,
                "mode": mode,
            })

        for rel in all_paths:
            if rel in new_symlinks:
                entries.append({
                    "path": rel,
                    "op": "symlink",
                    "target": new_symlinks[rel],
                })
                continue

            new_sha, new_p = new_files[rel]
            mode = new_p.stat().st_mode & 0o777
            old_entry = old_files.get(rel)
            if old_entry is not None and old_entry[0] == new_sha:
                entries.append({
                    "path": rel,
                    "op": "copy",
                    "sha256": new_sha,
                    "mode": mode,
                })
                continue

            candidate_old_rel: str | None = None
            if old_entry is not None:
                candidate_old_rel = rel
            else:
                pref = _jar_prefix(rel)
                if pref is not None and pref in old_by_jar_prefix:
                    candidate_old_rel = old_by_jar_prefix[pref][0]

            new_bytes = new_p.read_bytes()
            if candidate_old_rel is not None and len(new_bytes) >= 65536:
                old_bytes = old_files[candidate_old_rel][1].read_bytes()
                patch_bytes, patch_ext = build_best_patch_bytes(old_bytes, new_bytes)
                full_comp_len = len(zlib.compress(new_bytes, level=6))
                if len(patch_bytes) < full_comp_len:
                    patch_name = f"patches/{patch_counter}.{patch_ext}"
                    patch_counter += 1
                    zinfo = zipfile.ZipInfo(patch_name, date_time=(2020, 1, 1, 0, 0, 0))
                    zinfo.compress_type = zipfile.ZIP_STORED
                    zf.writestr(zinfo, patch_bytes, compress_type=zipfile.ZIP_STORED)
                    entry = {
                        "path": rel,
                        "op": "patch",
                        "sha256": new_sha,
                        "patchEntry": patch_name,
                        "mode": mode,
                    }
                    if candidate_old_rel != rel:
                        entry["oldPath"] = candidate_old_rel
                    entries.append(entry)
                    continue

            add_file_entry(rel, new_bytes, new_sha, mode)

        manifest = {
            "format": "NTD1",
            "fromVersion": from_version,
            "toVersion": to_version,
            "platform": platform,
            "entries": entries,
        }
        zinfo = zipfile.ZipInfo("manifest.json", date_time=(2020, 1, 1, 0, 0, 0))
        zinfo.compress_type = zipfile.ZIP_DEFLATED
        zf.writestr(
            zinfo,
            json.dumps(manifest, separators=(",", ":")).encode("utf-8"),
            compress_type=zipfile.ZIP_DEFLATED,
            compresslevel=6,
        )

    return out_path.stat().st_size


def _safe_rel_path(root: pathlib.Path, rel: str) -> pathlib.Path:
    if not rel or rel.startswith("/") or "\\" in rel:
        raise ValueError(f"Unsafe relative path: {rel!r}")
    parts = rel.split("/")
    if any(part in ("", ".", "..") for part in parts):
        raise ValueError(f"Unsafe path segment in: {rel!r}")
    root_resolved = root.resolve()
    target = (root_resolved / rel).resolve()
    if target == root_resolved or root_resolved not in target.parents:
        raise ValueError(f"Path escapes root: {rel!r}")
    return target


def apply_ntd1(old_dir: pathlib.Path, delta_path: pathlib.Path, out_dir: pathlib.Path) -> None:
    if out_dir.exists():
        shutil.rmtree(out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(delta_path, "r") as zf:
        manifest = json.loads(zf.read("manifest.json").decode("utf-8"))
        if manifest.get("format") != "NTD1":
            raise ValueError(f"Unsupported tree delta format: {manifest.get('format')!r}")
        for entry in manifest["entries"]:
            rel = entry["path"]
            op = entry["op"]
            out_path = _safe_rel_path(out_dir, rel)
            out_path.parent.mkdir(parents=True, exist_ok=True)
            if op == "symlink":
                target = entry["target"]
                root_resolved = out_dir.resolve()
                resolved_target = (out_path.parent / target).resolve()
                if not target or target.startswith("/") or "\\" in target or (resolved_target != root_resolved and root_resolved not in resolved_target.parents):
                    raise ValueError(f"Unsafe symlink target: {target!r}")
                os.symlink(target, out_path)
            elif op == "copy":
                src_path = _safe_rel_path(old_dir, rel)
                shutil.copyfile(src_path, out_path)
                actual = sha256_file_hex(out_path)
                if actual != entry["sha256"]:
                    raise ValueError(f"Copy SHA-256 mismatch for {rel}")
                mode = entry.get("mode")
                if isinstance(mode, int):
                    os.chmod(out_path, mode)
            elif op == "patch":
                old_rel = entry.get("oldPath") or rel
                src_path = _safe_rel_path(old_dir, old_rel)
                with zf.open(entry["patchEntry"], "r") as raw_patch:
                    apply_patch_stream(src_path, raw_patch, out_path, expected_new_sha256=entry["sha256"])
                mode = entry.get("mode")
                if isinstance(mode, int):
                    os.chmod(out_path, mode)
            elif op == "add":
                data = zf.read(entry["dataEntry"])
                actual = hashlib.sha256(data).hexdigest().lower()
                if actual != entry["sha256"]:
                    raise ValueError(f"Add SHA-256 mismatch for {rel}")
                out_path.write_bytes(data)
                mode = entry.get("mode")
                if isinstance(mode, int):
                    os.chmod(out_path, mode)
            else:
                raise ValueError(f"Unknown NTD1 entry op: {op!r}")


def _find_extracted_mac_app(expanded_dir: pathlib.Path) -> pathlib.Path:
    standard = expanded_dir / "Noteelus-app.pkg" / "Payload" / "Noteelus.app"
    if standard.is_dir() and (standard / "Contents" / "Info.plist").is_file():
        return standard
    for p in expanded_dir.rglob("Noteelus.app"):
        if p.is_dir() and (p / "Contents" / "Info.plist").is_file():
            return p
    raise FileNotFoundError(f"Could not find Noteelus.app inside {expanded_dir}")


def extract_installer_tree(platform: str, installer_path: pathlib.Path, out_dir: pathlib.Path) -> pathlib.Path:
    """Extracts a macOS .pkg or Windows NSIS .exe into out_dir and returns the app root path."""
    if out_dir.exists():
        shutil.rmtree(out_dir)
    if platform in ("mac-apple-silicon", "mac-intel"):
        subprocess.run(["pkgutil", "--expand-full", str(installer_path), str(out_dir)], check=True)
        return _find_extracted_mac_app(out_dir)
    if platform == "windows":
        sevenzip = shutil.which("7zz") or ("/opt/homebrew/bin/7zz" if pathlib.Path("/opt/homebrew/bin/7zz").is_file() else None)
        if not sevenzip:
            raise RuntimeError("7zz is required to extract Windows NSIS installers (brew install sevenzip)")
        out_dir.mkdir(parents=True, exist_ok=True)
        subprocess.run([sevenzip, "x", "-y", f"-o{out_dir}", str(installer_path)], check=True, stdout=subprocess.DEVNULL)
        # Keep only the actual installed app payload (exclude $PLUGINSDIR, Uninstall.exe, etc.)
        for child in list(out_dir.iterdir()):
            if child.name.lower() not in WIN_KEEP_TOP:
                if child.is_dir() and not child.is_symlink():
                    shutil.rmtree(child)
                else:
                    child.unlink(missing_ok=True)
        if not (out_dir / "Noteelus.exe").is_file() or not (out_dir / "app" / "Noteelus.cfg").is_file():
            raise RuntimeError(f"Unexpected Windows installer layout in {installer_path}")
        return out_dir
    raise ValueError(f"Platform {platform} does not use tree extraction")


def _fetch_github_releases() -> list[dict]:
    url = f"https://api.github.com/repos/{GITHUB_REPO}/releases?per_page=20"
    req = urllib.request.Request(
        url,
        headers={
            "Accept": "application/vnd.github+json",
            "User-Agent": "Noteelus-Delta-Builder",
        },
    )
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        if isinstance(data, list):
            return data
    except Exception:
        pass

    try:
        proc = subprocess.run(
            ["gh", "api", f"repos/{GITHUB_REPO}/releases?per_page=20"],
            capture_output=True,
            text=True,
            timeout=15,
        )
        if proc.returncode == 0:
            data = json.loads(proc.stdout)
            if isinstance(data, list):
                return data
    except Exception:
        pass
    return []


def _changelog_versions(changelog_path: pathlib.Path) -> list[str]:
    if not changelog_path.is_file():
        return []
    versions: list[str] = []
    for raw in changelog_path.read_text(encoding="utf-8").splitlines():
        m = re.match(r"## \[([^\]]+)\] - \d{4}-\d{2}-\d{2}", raw.strip())
        if m:
            versions.append(m.group(1).strip())
    return versions


def discover_previous_versions(
    target_version: str,
    depth: int,
    dist_dir: pathlib.Path,
    changelog_path: pathlib.Path = DEFAULT_CHANGELOG,
    offline: bool = False,
) -> tuple[list[str], dict[str, dict[str, str]]]:
    """Returns (versions_newest_first, download_urls_by_version_and_name)."""
    target_sv = parse_semver(target_version)
    if target_sv is None:
        raise ValueError(f"Invalid target version: {target_version!r}")

    found: dict[str, tuple[int, int, int]] = {}
    urls: dict[str, dict[str, str]] = {}

    if not offline:
        for rel in _fetch_github_releases():
            if not isinstance(rel, dict) or rel.get("draft") or rel.get("prerelease"):
                continue
            tag = str(rel.get("tag_name") or "").strip().lstrip("vV")
            sv = parse_semver(tag)
            if sv is None or sv >= target_sv:
                continue
            found[tag] = sv
            asset_map: dict[str, str] = {}
            for a in rel.get("assets") or []:
                if isinstance(a, dict) and isinstance(a.get("name"), str) and isinstance(a.get("browser_download_url"), str):
                    asset_map[a["name"]] = a["browser_download_url"]
            urls[tag] = asset_map

    if not found:
        # Offline fallback: versions in CHANGELOG.md that have at least one asset in dist/
        for ver in _changelog_versions(changelog_path):
            sv = parse_semver(ver)
            if sv is None or sv >= target_sv:
                continue
            if any((dist_dir / tmpl.format(version=ver)).is_file() for tmpl in ASSET_TEMPLATES.values()):
                found[ver] = sv

    ordered = sorted(found.keys(), key=lambda v: found[v], reverse=True)
    return ordered[:depth], urls


def resolve_old_artifact(
    platform: str,
    from_version: str,
    dist_dir: pathlib.Path,
    cache_dir: pathlib.Path,
    urls_by_version: dict[str, dict[str, str]],
    offline: bool,
) -> pathlib.Path | None:
    name = ASSET_TEMPLATES[platform].format(version=from_version)
    local = dist_dir / name
    if local.is_file():
        return local
    cached = cache_dir / name
    if cached.is_file():
        return cached
    if offline:
        return None
    url = urls_by_version.get(from_version, {}).get(name) or f"{RELEASE_BASE_URL}/v{from_version}/{name}"
    if not url.startswith("https://github.com/Noteelus/noteelus.github.io/releases/download/"):
        print(f"  Refusing untrusted baseline URL for {name}: {url}")
        return None
    cache_dir.mkdir(parents=True, exist_ok=True)
    tmp = cached.with_suffix(cached.suffix + ".part")
    try:
        print(f"  Downloading baseline {name} ...")
        req = urllib.request.Request(url, headers={"User-Agent": "Noteelus-Delta-Builder"})
        with urllib.request.urlopen(req, timeout=180) as resp, tmp.open("wb") as out:
            shutil.copyfileobj(resp, out, length=65536)
        tmp.replace(cached)
        return cached
    except Exception as exc:
        tmp.unlink(missing_ok=True)
        print(f"  Could not fetch baseline {name}: {exc}")
        return None


def _verify_generated_delta(
    platform: str,
    old_source: pathlib.Path,
    new_source: pathlib.Path,
    delta_path: pathlib.Path,
    tmp_root: pathlib.Path,
    from_ver: str,
) -> None:
    if DELTA_KIND[platform] == "file":
        rebuilt = tmp_root / f"verify-{platform}-{from_ver}.bin"
        apply_patch(old_source, delta_path, rebuilt, expected_new_sha256=sha256_file_hex(new_source))
        rebuilt.unlink(missing_ok=True)
    else:
        out_tree = tmp_root / f"verify-{platform}-{from_ver}"
        apply_ntd1(old_source, delta_path, out_tree)
        expected_f, expected_l = _collect_tree(new_source)
        actual_f, actual_l = _collect_tree(out_tree)
        if expected_l != actual_l or {k: v[0] for k, v in expected_f.items()} != {k: v[0] for k, v in actual_f.items()}:
            delta_path.unlink(missing_ok=True)
            raise RuntimeError(f"Verification failed for {delta_path.name}")
        shutil.rmtree(out_tree, ignore_errors=True)


def generate_deltas(
    *,
    target_version: str,
    depth: int,
    dist_dir: pathlib.Path,
    platforms: list[str],
    from_versions: list[str] | None = None,
    cache_dir: pathlib.Path = DEFAULT_CACHE,
    offline: bool = False,
    verify: bool = False,
    max_ratio: float = MAX_DELTA_RATIO,
) -> list[pathlib.Path]:
    if from_versions:
        target_sv = parse_semver(target_version)
        prev_versions = [
            v.strip()
            for v in from_versions
            if v.strip() and (target_sv is None or parse_semver(v.strip()) is None or parse_semver(v.strip()) < target_sv)
        ][:depth]
        urls_by_version: dict[str, dict[str, str]] = {}
    else:
        prev_versions, urls_by_version = discover_previous_versions(
            target_version=target_version,
            depth=depth,
            dist_dir=dist_dir,
            offline=offline,
        )

    if not prev_versions:
        print(f"No previous releases found before v{target_version}; skipping delta generation.")
        return []

    print(f"Generating deltas for v{target_version} from previous releases: {', '.join('v' + v for v in prev_versions)}")
    created_map: dict[tuple[str, str], pathlib.Path] = {}
    cache_lock = threading.Lock()
    print_lock = threading.Lock()

    with tempfile.TemporaryDirectory(prefix="noteelus-deltas-") as tmp_str:
        tmp_root = pathlib.Path(tmp_str)
        extracted_cache: dict[tuple[str, str], pathlib.Path] = {}
        tree_meta_cache: dict[tuple[str, str], tuple[dict[str, tuple[str, pathlib.Path]], dict[str, str]]] = {}

        def get_tree_and_meta(
            plat: str,
            ver: str,
            installer: pathlib.Path,
        ) -> tuple[pathlib.Path, tuple[dict[str, tuple[str, pathlib.Path]], dict[str, str]]]:
            key = (plat, ver)
            with cache_lock:
                if key in extracted_cache and key in tree_meta_cache:
                    return extracted_cache[key], tree_meta_cache[key]
            tree_dir = extract_installer_tree(plat, installer, tmp_root / f"tree-{plat}-{ver}")
            collected = _collect_tree(tree_dir)
            with cache_lock:
                extracted_cache[key] = tree_dir
                tree_meta_cache[key] = collected
            return tree_dir, collected

        # Resolve all baselines upfront (fast local/cache lookup or download) and extract tree artifacts once each.
        jobs: list[tuple[str, str, pathlib.Path, pathlib.Path, int, str]] = []
        tree_artifacts: dict[tuple[str, str], pathlib.Path] = {}
        for platform in platforms:
            new_name = ASSET_TEMPLATES[platform].format(version=target_version)
            new_path = dist_dir / new_name
            if not new_path.is_file():
                print(f"[{platform}] Target artifact missing ({new_name}); skipping.")
                continue
            full_size = new_path.stat().st_size
            kind = DELTA_KIND[platform]
            if kind == "tree":
                tree_artifacts[(platform, target_version)] = new_path

            for from_ver in prev_versions:
                old_path = resolve_old_artifact(platform, from_ver, dist_dir, cache_dir, urls_by_version, offline=offline)
                if old_path is None:
                    print(f"[{platform}] Missing baseline for v{from_ver}; skipping.")
                    continue
                if kind == "tree":
                    tree_artifacts[(platform, from_ver)] = old_path
                jobs.append((platform, from_ver, old_path, new_path, full_size, kind))

        max_workers = min(4, max(1, os.cpu_count() or 4))

        if tree_artifacts:
            with concurrent.futures.ThreadPoolExecutor(max_workers=max_workers) as pool:
                futs = [
                    pool.submit(get_tree_and_meta, plat, ver, path)
                    for (plat, ver), path in tree_artifacts.items()
                ]
                for fut in futs:
                    fut.result()

        def run_job(job: tuple[str, str, pathlib.Path, pathlib.Path, int, str]) -> tuple[tuple[str, str], pathlib.Path | None]:
            platform, from_ver, old_path, new_path, full_size, kind = job
            out_name = f"Noteelus-delta-{from_ver}-to-{target_version}-{platform}.ndelta"
            out_path = dist_dir / out_name
            if kind == "file":
                patch_bytes, _patch_ext = build_best_patch_bytes(old_path.read_bytes(), new_path.read_bytes())
                out_path.parent.mkdir(parents=True, exist_ok=True)
                out_path.write_bytes(patch_bytes)
                delta_size = len(patch_bytes)
            else:
                old_tree, old_meta = get_tree_and_meta(platform, from_ver, old_path)
                new_tree, new_meta = get_tree_and_meta(platform, target_version, new_path)
                delta_size = create_ntd1(
                    old_tree,
                    new_tree,
                    from_ver,
                    target_version,
                    platform,
                    out_path,
                    old_collected=old_meta,
                    new_collected=new_meta,
                )

            ratio = delta_size / full_size if full_size > 0 else 1.0
            if ratio >= max_ratio:
                with print_lock:
                    print(
                        f"[{platform}] v{from_ver} -> v{target_version}: "
                        f"{delta_size / 1e6:.2f} MB ({ratio * 100:.1f}% of {full_size / 1e6:.2f} MB) >= {max_ratio * 100:.0f}% threshold; discarding."
                    )
                out_path.unlink(missing_ok=True)
                return (platform, from_ver), None

            if verify:
                if kind == "file":
                    _verify_generated_delta(platform, old_path, new_path, out_path, tmp_root, from_ver)
                else:
                    old_tree, _ = get_tree_and_meta(platform, from_ver, old_path)
                    new_tree, _ = get_tree_and_meta(platform, target_version, new_path)
                    _verify_generated_delta(platform, old_tree, new_tree, out_path, tmp_root, from_ver)

            with print_lock:
                print(
                    f"[{platform}] v{from_ver} -> v{target_version}: "
                    f"{delta_size / 1e6:.2f} MB ({ratio * 100:.1f}% of {full_size / 1e6:.2f} MB) -> {out_name}"
                )
            return (platform, from_ver), out_path

        if jobs:
            with concurrent.futures.ThreadPoolExecutor(max_workers=max_workers) as pool:
                for key, result_path in pool.map(run_job, jobs):
                    if result_path is not None:
                        created_map[key] = result_path

    created: list[pathlib.Path] = []
    for platform in platforms:
        for from_ver in prev_versions:
            p = created_map.get((platform, from_ver))
            if p is not None:
                created.append(p)
    return created


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Generate cross-platform .ndelta update patches.")
    parser.add_argument("--version", required=True, help="Target release version (e.g. 1.0.267)")
    parser.add_argument("--depth", type=int, default=DEFAULT_DEPTH, help=f"Number of previous releases (default: {DEFAULT_DEPTH})")
    parser.add_argument("--dist", type=pathlib.Path, default=DEFAULT_DIST, help="Directory with installers")
    parser.add_argument("--platforms", default=",".join(PLATFORMS), help="Comma-separated platform keys")
    parser.add_argument("--from-versions", default="", help="Optional comma-separated baseline versions override")
    parser.add_argument("--cache-dir", type=pathlib.Path, default=DEFAULT_CACHE, help="Cache dir for downloaded baselines")
    parser.add_argument("--offline", action="store_true", help="Do not query GitHub or download baseline installers")
    parser.add_argument("--verify", action="store_true", help="Reconstruct and verify every generated delta")
    parser.add_argument("--max-ratio", type=float, default=MAX_DELTA_RATIO, help="Keep deltas strictly below this fraction of full size")
    args = parser.parse_args(argv)

    plats = [p.strip() for p in args.platforms.split(",") if p.strip()]
    for p in plats:
        if p not in PLATFORMS:
            raise SystemExit(f"Unknown platform key: {p}")

    from_vers = [v.strip() for v in args.from_versions.split(",") if v.strip()] if args.from_versions else None
    generate_deltas(
        target_version=args.version,
        depth=max(0, args.depth),
        dist_dir=args.dist,
        platforms=plats,
        from_versions=from_vers,
        cache_dir=args.cache_dir,
        offline=args.offline,
        verify=args.verify,
        max_ratio=args.max_ratio,
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
