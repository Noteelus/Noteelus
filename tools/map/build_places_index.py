#!/usr/bin/env python3
"""Builds core/resources/.../files/map/places_index.bin, the towns the maps know offline.

    curl -O https://download.geonames.org/export/dump/cities5000.zip && unzip cities5000.zip
    python3 tools/map/build_places_index.py cities5000.txt

The file holds two lists, in this order:
  1. the core: the Natural Earth towns and countries of the first maps, kept as they are. Notes
     name them without their coordinates, so an entry must never leave this list or move.
  2. the GeoNames towns (CC BY 4.0) of 5,000 inhabitants and more that the core lacks, the largest
     first, with the flag EXTENDED: the notes always carry their coordinates.
The core is read back from the file itself, so the script can run again on a newer GeoNames dump.

Format NMP2, little endian: "NMP2", i32 count, then the columns, each entry in the same order:
flags u8[], iso 2 ASCII letters[], lat i32[] and lon i32[] (degrees x 10,000), then the names and
the other names (separated by |) as UTF-8 text, one line per entry, each text after its i32 size.
"""
import collections
import difflib
import math
import pathlib
import re
import struct
import sys
import unicodedata
import zlib

ROOT = pathlib.Path(__file__).resolve().parents[2]
INDEX = ROOT / "core/resources/src/commonMain/composeResources/files/map/places_index.bin"
COUNTRY, CAPITAL, EXTENDED = 1, 2, 4

# Quarters of a town, and places that are gone
NOT_TOWNS = {"PPLX", "PPLW", "PPLH", "PPLQ", "PPLCH"}

# The districts of Paris, Lyon and Marseille, which GeoNames files as towns ("Marseille 13")
DISTRICT = re.compile(r"^(Paris|Lyon|Marseille) \d\d")

# Entries that are a quarter or a remark of an editor rather than a town
ODD_NAME = re.compile(r"https?:|Street / |\(Kreis ")

# Where an apostrophe inside a name is a soft sign or a syllable break that nobody types
SOFT_SIGNS = {"RU", "UA", "BY", "KZ", "KG", "UZ", "TJ", "TM", "CN", "KR", "KP", "ET", "ER"}

# Misspelt in Natural Earth: the old name stays as another name, notes may hold it
CORE_NAMES = {"Poitier": "Poitiers", "St.-Brieuc": "Saint-Brieuc"}

# What a French reader types. A name is only added to a town that GeoNames also knows by it.
FRENCH_NAMES = """
FR Dunkerque
ES Tolède Grenade Cordoue Séville Cadix Salamanque Ségovie Saragosse Pampelune Saint-Sébastien Gérone
ES Tarragone Carthagène Valence La_Corogne Saint-Jacques-de-Compostelle Palma_de_Majorque Lérida Barcelone
IT Vérone Sienne Pise Lucques Padoue Vicence Mantoue Ferrare Ravenne Modène Parme Plaisance Crémone Bergame
IT Trente Trévise Ancône Pérouse Assise Syracuse Catane Palerme Messine Agrigente Tarente Caserte Salerne
IT Sorrente Livourne Gênes Savone Vintimille Turin Coni Aoste Novare Alexandrie Pavie Côme Viterbe Venise
IT Rome Naples Florence Bologne Milan Brescia Trieste Urbin Pompéi
DE Aix-la-Chapelle Trèves Mayence Coblence Spire Ratisbonne Augsbourg Nuremberg Fribourg-en-Brisgau
DE Wurtzbourg Magdebourg Constance Sarrebruck Deux-Ponts Brunswick Dresde Hanovre Duisbourg Göttingue
DE Cologne Munich Hambourg Francfort-sur-le-Main Brême Ratisbonne Heidelberg Lunebourg Passau
CH Bâle Berne Lucerne Soleure Saint-Gall Schaffhouse Winterthour Coire Thoune Bienne Brigue Zoug Viège
CH Bellinzone Genève Zurich
BE Anvers Gand Bruges Louvain Malines Courtrai Ostende Alost Ypres Termonde Audenarde Roulers Renaix
BE Tirlemont Lierre Hal Furnes Tongres Saint-Trond Vilvorde Grammont Dixmude Bruxelles Hasselt
NL La_Haye Bois-le-Duc Leyde Groningue Nimègue Flessingue Bréda
GB Londres Édimbourg Cantorbéry Douvres
PT Lisbonne Coïmbre
GR Athènes Thessalonique Corinthe Delphes Héraklion La_Canée Corfou Sparte Le_Pirée Rhodes
AT Vienne Salzbourg
PL Varsovie Cracovie Dantzig
DK Copenhague Elseneur
RO Bucarest
MA Marrakech Tanger Fès Meknès Tétouan
TR Smyrne Andrinople Antioche
EG Le_Caire Louxor Assouan Alexandrie Port-Saïd
PS Bethléem Hébron
LB Beyrouth Tyr Sidon
SY Damas Alep Palmyre
"""


def fold(text):
    text = unicodedata.normalize("NFD", text.lower())
    text = "".join(c for c in text if not unicodedata.combining(c))
    return " ".join("".join(c if c.isalnum() else " " for c in text).split())


def distance_km(a, b):
    dlat = math.radians(b[0] - a[0])
    dlon = math.radians(b[1] - a[1]) * math.cos(math.radians((a[0] + b[0]) / 2))
    return 6371 * math.hypot(dlat, dlon)


def read_index(data):
    entries = []
    if data[:4] == b"NMP1":
        at = 6
        for _ in range(struct.unpack_from("<H", data, 4)[0]):
            flags, iso, lat, lon = struct.unpack_from("<B2sii", data, at)
            at += 11
            texts = []
            for _ in range(2):
                size = data[at]
                texts.append(data[at + 1:at + 1 + size].decode())
                at += 1 + size
            entries.append([flags, iso.decode().strip().upper(), lat, lon, *texts])
        return entries
    assert data[:4] == b"NMP2"
    count = struct.unpack_from("<i", data, 4)[0]
    at = 8
    flags = data[at:at + count]
    isos = data[at + count:at + 3 * count].decode("ascii")
    at += 3 * count
    lats = struct.unpack_from(f"<{count}i", data, at)
    lons = struct.unpack_from(f"<{count}i", data, at + 4 * count)
    at += 8 * count
    columns = []
    for _ in range(2):
        size = struct.unpack_from("<i", data, at)[0]
        columns.append(data[at + 4:at + 4 + size].decode().split("\n"))
        at += 4 + size
    return [[flags[i], isos[2 * i:2 * i + 2].strip(), lats[i], lons[i], columns[0][i], columns[1][i]]
            for i in range(count)]


def write_index(entries):
    out = bytearray(b"NMP2" + struct.pack("<i", len(entries)))
    out += bytes(e[0] for e in entries)
    out += "".join(e[1].ljust(2)[:2] for e in entries).encode("ascii")
    out += struct.pack(f"<{len(entries)}i", *(e[2] for e in entries))
    out += struct.pack(f"<{len(entries)}i", *(e[3] for e in entries))
    for column in (4, 5):
        assert not any("\n" in e[column] for e in entries)
        text = "\n".join(e[column] for e in entries).encode()
        out += struct.pack("<i", len(text)) + text
    return bytes(out)


def names_of(entry):
    return {fold(n) for n in [entry[4], *entry[5].split("|")]} - {""}


def add_name(entry, name):
    if fold(name) not in names_of(entry):
        entry[5] = "|".join(filter(None, [entry[5], name]))
        return True
    return False


def alike(names, others):
    """The same name in two spellings: Maanshan and Ma'anshan, Villarica and Villarrica."""
    return any(difflib.SequenceMatcher(None, a.replace(" ", ""), b.replace(" ", "")).ratio() >= 0.86
               for a in names for b in others)


def main(dump):
    entries = [e for e in read_index(INDEX.read_bytes()) if not e[0] & EXTENDED]
    core_size = len(entries)
    for entry in entries:
        entry[4] = entry[4].replace("\u200e", "")
        if entry[4] in CORE_NAMES:
            old, entry[4] = entry[4], CORE_NAMES[entry[4]]
            add_name(entry, old)

    towns = []
    for line in open(dump, encoding="utf-8"):
        r = line.rstrip("\n").split("\t")
        population = int(r[14] or 0)
        if r[7] in NOT_TOWNS or (population < 5000 and r[7] not in ("PPLA", "PPLC")):
            continue
        name = re.sub("[’‘ʼ']", "", r[1]) if r[8] in SOFT_SIGNS else r[1]
        if ODD_NAME.search(name) or r[8] == "FR" and DISTRICT.match(name):
            continue
        towns.append((population, name, r[8], float(r[4]), float(r[5]), r[7],
                      {fold(n) for n in [r[1], r[2], *r[3].split(",")]} - {""}))
    countries = {t[2] for t in towns}
    towns.sort(key=lambda t: (-t[0], t[1], t[2]))

    french = collections.defaultdict(dict)
    for line in FRENCH_NAMES.split("\n"):
        iso, *names = line.split() or [""]
        for name in names:
            name = name.replace("_", " ")
            french[iso][fold(name)] = name

    grid = collections.defaultdict(list)
    for entry in entries:
        if not entry[0] & COUNTRY:
            grid[(entry[2] // 5000, entry[3] // 5000)].append(entry)

    matched = renamed = 0
    used, french_done, seen = set(), set(), set()
    for population, name, iso, lat, lon, code, known in towns:
        cell = (round(lat * 10000) // 5000, round(lon * 10000) // 5000)
        near = []
        for entry in (e for dy in (-1, 0, 1) for dx in (-1, 0, 1) for e in grid[(cell[0] + dy, cell[1] + dx)]):
            if id(entry) in used or (entry[1] != iso and entry[1] in countries):
                continue
            km = distance_km((lat, lon), (entry[2] / 1e4, entry[3] / 1e4))
            if km < 30 and names_of(entry) & known or km < 6 and alike(names_of(entry), {fold(name)}):
                near.append((km, id(entry), entry))
        if near:
            entry = min(near)[2]
            used.add(id(entry))
            matched += 1
            renamed += add_name(entry, name)
        else:
            # A second town of the same name in the same country cannot be told from the first in a list
            if (fold(name), iso) in seen:
                continue
            entry = [EXTENDED | (CAPITAL if code == "PPLC" else 0), iso, round(lat * 1000) * 10, round(lon * 1000) * 10, name, ""]
            entries.append(entry)
            if " / " in name:  # two languages: Donostia / San Sebastián
                other, entry[4] = name.split(" / ", 1)
                add_name(entry, other)
        seen.add((fold(name), iso))
        for key in french[iso].keys() & known:
            if (iso, key) not in french_done:
                french_done.add((iso, key))
                add_name(entry, french[iso][key])
                if iso == "FR" and entry[0] & EXTENDED:  # Dunkerque, which GeoNames calls Dunkirk
                    entry[4], entry[5] = french[iso][key], name

    data = write_index(entries)
    assert read_index(data) == entries
    INDEX.write_bytes(data)
    missing = [n for iso, names in french.items() for key, n in names.items() if (iso, key) not in french_done]
    print(f"{len(entries)} places: {core_size} core ({matched} found in GeoNames, {renamed} given its name too), "
          f"{len(entries) - core_size} added; {len(data):,} bytes, {len(zlib.compress(data, 9)):,} compressed")
    print("core towns not found in GeoNames:", core_size - matched - sum(e[0] & COUNTRY for e in entries))
    print("French names GeoNames does not give:", ", ".join(missing) or "none")


if __name__ == "__main__":
    main(sys.argv[1])
