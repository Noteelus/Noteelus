#!/usr/bin/env python3
"""Compares captures of the showcase and the guide with tools/modularize/reference-captures.sha256,
the pictures the app drew before composeApp was split.

    compare_captures.py <folder of one run> [<folder of another run>...]

A folder holds showcase-raw/ and guide-raw/ as ShowcaseCaptureTest and GuideCaptureTest write them
under build/. A still picture must be the reference one byte for byte, in every run. A frame of an
animation is drawn while the clock runs (a scroll half way, a scroll bar fading, a title that
arrives one frame early), so a few frames differ from one run to the next of the same code: a
frame holds when one of the runs gives the reference one. Two or three runs settle it.
"""
import hashlib
import pathlib
import sys

REFERENCE = pathlib.Path(__file__).with_name("reference-captures.sha256")


def main():
    runs = [pathlib.Path(folder) for folder in sys.argv[1:]]
    if not runs:
        sys.exit(__doc__)
    reference = dict(line.split()[::-1] for line in REFERENCE.read_text().splitlines())
    seen = {name: set() for name in reference}
    for run in runs:
        for name in reference:
            file = run / name
            seen[name].add(hashlib.sha256(file.read_bytes()).hexdigest() if file.is_file() else None)
    stills = [name for name in reference if "/frames/" not in name]
    frames = [name for name in reference if "/frames/" in name]
    wrong_stills = sorted(name for name in stills if seen[name] != {reference[name]})
    wrong_frames = sorted(name for name in frames if reference[name] not in seen[name])
    print(f"{len(runs)} run(s). Stills: {len(stills) - len(wrong_stills)} of {len(stills)} are the reference ones. "
          f"Frames: {len(frames) - len(wrong_frames)} of {len(frames)} are the reference ones in at least one run.")
    for name in wrong_stills:
        print("  STILL  ", name, "(missing)" if None in seen[name] else "")
    for name in wrong_frames:
        print("  frame  ", name, "(missing)" if None in seen[name] else "")
    sys.exit(1 if wrong_stills or any(None in seen[name] for name in wrong_frames) else 0)


if __name__ == "__main__":
    main()
