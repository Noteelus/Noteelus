#!/usr/bin/env python3
"""Reads or embeds the .upd_info ELF64 section of an AppImage binary."""
from __future__ import annotations

import pathlib
import struct
import sys


def find_upd_info_section(data: bytes | bytearray) -> tuple[int, int]:
    """Parses the ELF64 section header table and returns (sh_offset, sh_size) for .upd_info."""
    if len(data) < 64 or data[:4] != b"\x7fELF":
        raise ValueError("Not a valid ELF binary")
    if data[4] != 2 or data[5] != 1:
        raise ValueError("Only 64-bit little-endian ELF binaries are supported")

    e_shoff = struct.unpack_from("<Q", data, 40)[0]
    e_shentsize, e_shnum, e_shstrndx = struct.unpack_from("<HHH", data, 58)
    if e_shoff == 0 or e_shnum == 0 or e_shstrndx >= e_shnum:
        raise ValueError("ELF binary has no valid section header table")
    if e_shoff + e_shnum * e_shentsize > len(data):
        raise ValueError("ELF section header table extends past end of file")

    str_sh_off = e_shoff + e_shstrndx * e_shentsize
    str_off, str_size = struct.unpack_from("<QQ", data, str_sh_off + 24)
    if str_off + str_size > len(data):
        raise ValueError("ELF section string table extends past end of file")
    shstrtab = bytes(data[str_off : str_off + str_size])

    for i in range(e_shnum):
        off = e_shoff + i * e_shentsize
        sh_name, _sh_type, _sh_flags, _sh_addr, sh_offset, sh_size = struct.unpack_from("<IIQQQQ", data, off)
        end = shstrtab.find(b"\x00", sh_name)
        name = shstrtab[sh_name : end if end != -1 else len(shstrtab)].decode("ascii", "replace")
        if name == ".upd_info":
            if sh_offset + sh_size > len(data):
                raise ValueError(".upd_info section extends past end of file")
            return sh_offset, sh_size

    raise ValueError("No .upd_info section found in ELF binary")


def read_upd_info(appimage_path: pathlib.Path) -> str:
    with appimage_path.open("rb") as f:
        header = f.read(64)
        if len(header) < 64 or header[:4] != b"\x7fELF":
            raise ValueError("Not a valid ELF binary")
        e_shoff = struct.unpack_from("<Q", header, 40)[0]
        e_shentsize, e_shnum = struct.unpack_from("<HH", header, 58)
        table_end = e_shoff + e_shnum * e_shentsize
        # Read enough bytes to cover header, section table, and runtime sections
        f.seek(0)
        head = f.read(max(table_end, 1024 * 1024))
    sh_offset, sh_size = find_upd_info_section(head)
    if sh_offset + sh_size <= len(head):
        raw = head[sh_offset : sh_offset + sh_size]
    else:
        with appimage_path.open("rb") as f:
            f.seek(sh_offset)
            raw = f.read(sh_size)
    return raw.split(b"\x00", 1)[0].decode("utf-8", "replace")


def embed_upd_info(appimage_path: pathlib.Path, update_info: str) -> None:
    encoded = update_info.encode("utf-8")
    with appimage_path.open("r+b") as f:
        header = f.read(64)
        if len(header) < 64 or header[:4] != b"\x7fELF":
            raise ValueError("Not a valid ELF binary")
        e_shoff = struct.unpack_from("<Q", header, 40)[0]
        e_shentsize, e_shnum = struct.unpack_from("<HH", header, 58)
        table_end = e_shoff + e_shnum * e_shentsize
        f.seek(0)
        head = f.read(max(table_end, 1024 * 1024))
        sh_offset, sh_size = find_upd_info_section(head)
        if len(encoded) + 1 > sh_size:
            raise ValueError(
                f"Update info ({len(encoded)} bytes + NUL) exceeds .upd_info section size ({sh_size} bytes)"
            )
        payload = encoded + b"\x00" * (sh_size - len(encoded))
        f.seek(sh_offset)
        f.write(payload)
        f.flush()

    actual = read_upd_info(appimage_path)
    if actual != update_info:
        raise RuntimeError(f"Verification failed: expected {update_info!r}, got {actual!r}")


def main(argv: list[str]) -> int:
    if len(argv) == 3 and argv[1] == "--read":
        print(read_upd_info(pathlib.Path(argv[2])))
        return 0
    if len(argv) != 3:
        print(f"Usage: {argv[0]} <appimage_path> <update_info_string>", file=sys.stderr)
        print(f"       {argv[0]} --read <appimage_path>", file=sys.stderr)
        return 2
    embed_upd_info(pathlib.Path(argv[1]), argv[2])
    print(f"Embedded .upd_info in {argv[1]}: {argv[2]}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
