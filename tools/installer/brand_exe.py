#!/usr/bin/env python3
"""Gives jpackage's Windows launcher the app's icon and name, on the Mac.

    python3 tools/installer/brand_exe.py <launcher.exe> <icon.ico> <out.exe> <name> <version>

On Windows, jpackage does this with a system call that no other system has. Here the file is
rewritten directly: the launcher's resources (its version text and its manifest) are read, the
icon is added, the version text is replaced by the app's, and the resource section is written
again. The section that follows it (.reloc, the last one) moves down to make room.

The launcher is signed by the JDK's vendor. A changed file no longer matches that signature, so
the signature is removed, as it is in any jpackage app.
"""
import struct
import sys

RT_ICON, RT_GROUP_ICON, RT_VERSION = 3, 14, 16
LANG_EN_US = 1033


def align(value, step):
    return (value + step - 1) // step * step


# ---- reading the resources ----

def read_resources(data, raw, rva):
    """Every resource as {(type, name, language): bytes}. Only numbered ones are expected."""
    found = {}

    def walk(offset, path):
        named, numbered = struct.unpack_from("<HH", data, raw + offset + 12)
        if named:
            raise SystemExit("The launcher has resources with a text name: not handled")
        for k in range(numbered):
            ident, target = struct.unpack_from("<II", data, raw + offset + 16 + 8 * k)
            if target & 0x80000000:
                walk(target & 0x7FFFFFFF, path + (ident,))
            else:
                data_rva, size, _, _ = struct.unpack_from("<IIII", data, raw + target)
                start = raw + data_rva - rva
                found[path + (ident,)] = data[start:start + size]

    walk(0, ())
    return found


# ---- writing the resources ----

def build_resources(resources, rva):
    """The bytes of a resource section holding these resources, to be loaded at this address."""
    tree = {}
    for (kind, name, lang), body in sorted(resources.items()):
        tree.setdefault(kind, {}).setdefault(name, {})[lang] = body

    # The three levels of tables come first, then one 16-byte entry per resource, then the data
    tables = 16 + 8 * len(tree)
    for names in tree.values():
        tables += 16 + 8 * len(names)
        for langs in names.values():
            tables += 16 + 8 * len(langs)
    entries_at = tables
    data_at = align(entries_at + 16 * len(resources), 8)

    out = bytearray(data_at)
    cursor = {"table": 0, "entry": entries_at}
    blobs = bytearray()

    def table(count):
        at = cursor["table"]
        struct.pack_into("<IIHHHH", out, at, 0, 0, 0, 0, 0, count)
        cursor["table"] = at + 16 + 8 * count
        return at

    root = table(len(tree))
    for i, (kind, names) in enumerate(tree.items()):
        kind_table = table(len(names))
        struct.pack_into("<II", out, root + 16 + 8 * i, kind, 0x80000000 | kind_table)
        for j, (name, langs) in enumerate(names.items()):
            name_table = table(len(langs))
            struct.pack_into("<II", out, kind_table + 16 + 8 * j, name, 0x80000000 | name_table)
            for k, (lang, body) in enumerate(langs.items()):
                entry = cursor["entry"]
                cursor["entry"] = entry + 16
                struct.pack_into("<II", out, name_table + 16 + 8 * k, lang, entry)
                struct.pack_into("<IIII", out, entry, rva + data_at + len(blobs), len(body), 0, 0)
                blobs += body + bytes(align(len(body), 8) - len(body))
    assert cursor["table"] == tables and cursor["entry"] == entries_at + 16 * len(resources)
    return bytes(out + blobs)


# ---- the icon ----

def icon_resources(ico):
    """The icon file as resources: one per picture, and the group that lists them."""
    reserved, kind, count = struct.unpack_from("<HHH", ico, 0)
    assert (reserved, kind) == (0, 1), "not an .ico file"
    resources = {}
    group = struct.pack("<HHH", 0, 1, count)
    for i in range(count):
        width, height, colours, _, planes, bits, size, offset = struct.unpack_from("<BBBBHHII", ico, 6 + 16 * i)
        resources[(RT_ICON, i + 1, LANG_EN_US)] = ico[offset:offset + size]
        group += struct.pack("<BBBBHHIH", width, height, colours, 0, planes, bits, size, i + 1)
    resources[(RT_GROUP_ICON, 1, LANG_EN_US)] = group
    return resources


# ---- the version text ----

def version_node(key, value=b"", text=True, children=()):
    """One node of a version resource: lengths, a key, a value, then its children, each on 4 bytes.

    text says what the value is; the nodes that only hold children are marked as text too."""
    head = (key + "\0").encode("utf-16le")
    body = bytearray(6) + head
    body += bytes(align(len(body), 4) - len(body))
    body += value
    for child in children:
        body += bytes(align(len(body), 4) - len(body))
        body += child
    # A text value is counted in characters, any other in bytes
    struct.pack_into("<HHH", body, 0, len(body), len(value) // 2 if text else len(value), 1 if text else 0)
    return bytes(body)


def version_resource(name, version):
    numbers = ([int(part) for part in version.split(".")] + [0, 0, 0, 0])[:4]
    high, low = (numbers[0] << 16) | numbers[1], (numbers[2] << 16) | numbers[3]
    fixed = struct.pack("<13I", 0xFEEF04BD, 0x00010000, high, low, high, low, 0x3F, 0, 0x40004, 1, 0, 0, 0)
    strings = [
        ("CompanyName", name),
        ("FileDescription", name),
        ("FileVersion", version),
        ("InternalName", name),
        ("OriginalFilename", name + ".exe"),
        ("ProductName", name),
        ("ProductVersion", version),
    ]
    table = version_node("040904b0", children=[
        version_node(key, (value + "\0").encode("utf-16le")) for key, value in strings
    ])
    return version_node("VS_VERSION_INFO", fixed, text=False, children=[
        version_node("StringFileInfo", children=[table]),
        version_node("VarFileInfo", children=[version_node("Translation", struct.pack("<HH", 0x0409, 0x04B0), text=False)]),
    ])


# ---- the file ----

def checksum(data, at):
    """The checksum Windows expects in the header: a folded sum of the file's 16-bit words."""
    total = 0
    padded = data + bytes(len(data) % 2)
    for i in range(0, len(padded), 2):
        if at <= i < at + 4:
            continue
        total += struct.unpack_from("<H", padded, i)[0]
        total = (total & 0xFFFF) + (total >> 16)
    total = (total & 0xFFFF) + (total >> 16)
    return total + len(data)


def brand(exe, ico, name, version):
    pe = struct.unpack_from("<I", exe, 0x3C)[0]
    assert exe[pe:pe + 4] == b"PE\0\0", "not a Windows program"
    sections_count, = struct.unpack_from("<H", exe, pe + 6)
    optional = pe + 24
    assert struct.unpack_from("<H", exe, optional)[0] == 0x20B, "a 64-bit program is expected"
    section_align, file_align = struct.unpack_from("<II", exe, optional + 32)
    directories = optional + 112
    table = optional + struct.unpack_from("<H", exe, pe + 20)[0]

    sections = []
    for i in range(sections_count):
        at = table + 40 * i
        sec_name, vsize, rva, rsize, raw = struct.unpack_from("<8sIIII", exe, at)
        sections.append({"at": at, "name": sec_name.rstrip(b"\0"), "vsize": vsize, "rva": rva, "rsize": rsize, "raw": raw})
    rsrc, reloc = sections[-2], sections[-1]
    # The rewrite relies on this order: the resources, then the relocations, then nothing
    assert rsrc["name"] == b".rsrc" and reloc["name"] == b".reloc", [s["name"] for s in sections]
    assert rsrc["raw"] + rsrc["rsize"] == reloc["raw"], "the two last sections are expected to touch"
    assert struct.unpack_from("<II", exe, directories + 8 * 2)[0] == rsrc["rva"]
    assert struct.unpack_from("<II", exe, directories + 8 * 5)[0] == reloc["rva"]

    # The debug records sit before the resources in the file, so moving what follows keeps them right
    debug_rva, debug_size = struct.unpack_from("<II", exe, directories + 8 * 6)
    for s in sections:
        if s["rva"] <= debug_rva < s["rva"] + s["vsize"]:
            debug_raw = s["raw"] + debug_rva - s["rva"]
            for at in range(debug_raw, debug_raw + debug_size, 28):
                assert struct.unpack_from("<I", exe, at + 24)[0] < rsrc["raw"], "debug data after the resources"

    resources = read_resources(exe, rsrc["raw"], rsrc["rva"])
    resources = {key: body for key, body in resources.items() if key[0] not in (RT_ICON, RT_GROUP_ICON, RT_VERSION)}
    resources.update(icon_resources(ico))
    resources[(RT_VERSION, 1, LANG_EN_US)] = version_resource(name, version)
    new_rsrc = build_resources(resources, rsrc["rva"])

    reloc_body = exe[reloc["raw"]:reloc["raw"] + reloc["rsize"]]
    new_rsrc_raw = align(len(new_rsrc), file_align)
    new_reloc_rva = align(rsrc["rva"] + len(new_rsrc), section_align)
    new_reloc_raw = rsrc["raw"] + new_rsrc_raw

    out = bytearray(exe[:rsrc["raw"]])
    out += new_rsrc + bytes(new_rsrc_raw - len(new_rsrc))
    out += reloc_body

    struct.pack_into("<II", out, rsrc["at"] + 8, len(new_rsrc), rsrc["rva"])
    struct.pack_into("<II", out, rsrc["at"] + 16, new_rsrc_raw, rsrc["raw"])
    struct.pack_into("<II", out, reloc["at"] + 8, reloc["vsize"], new_reloc_rva)
    struct.pack_into("<II", out, reloc["at"] + 16, reloc["rsize"], new_reloc_raw)

    struct.pack_into("<II", out, directories + 8 * 2, rsrc["rva"], len(new_rsrc))
    reloc_size = struct.unpack_from("<II", exe, directories + 8 * 5)[1]
    struct.pack_into("<II", out, directories + 8 * 5, new_reloc_rva, reloc_size)
    # The signature of the JDK's vendor no longer holds for a changed file
    struct.pack_into("<II", out, directories + 8 * 4, 0, 0)

    # The size of all the initialised data, and of the program once loaded
    initialised, = struct.unpack_from("<I", exe, optional + 8)
    struct.pack_into("<I", out, optional + 8, initialised + new_rsrc_raw - rsrc["rsize"])
    struct.pack_into("<I", out, optional + 56, align(new_reloc_rva + reloc["vsize"], section_align))
    struct.pack_into("<I", out, optional + 64, 0)
    struct.pack_into("<I", out, optional + 64, checksum(bytes(out), optional + 64))
    return bytes(out)


def main():
    if len(sys.argv) != 6:
        raise SystemExit(__doc__)
    launcher, icon, out, name, version = sys.argv[1:]
    branded = brand(open(launcher, "rb").read(), open(icon, "rb").read(), name, version)
    with open(out, "wb") as f:
        f.write(branded)


if __name__ == "__main__":
    main()
