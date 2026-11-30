#!/usr/bin/env python3
"""Merge this project's vox_battlepass assets into an existing Minecraft resource pack.

Usage:
  python tools/merge_resource_pack.py input-pack.zip output-pack.zip

All existing archive entries are copied byte-for-byte. The script refuses to
replace any path already present in the input archive.
"""
from __future__ import annotations

import argparse
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("input", type=Path, help="Original resource-pack ZIP")
    parser.add_argument("output", type=Path, help="Merged resource-pack ZIP")
    args = parser.parse_args()

    project_root = Path(__file__).resolve().parents[1]
    additions = project_root / "resource-pack-additions"
    new_files = sorted(p for p in additions.rglob("*") if p.is_file())
    if not new_files:
        raise SystemExit("No additions found under resource-pack-additions/")

    with ZipFile(args.input, "r") as source, ZipFile(args.output, "w", ZIP_DEFLATED, compresslevel=9) as target:
        existing = set(source.namelist())
        conflicts = [p.relative_to(additions).as_posix() for p in new_files
                     if p.relative_to(additions).as_posix() in existing]
        if conflicts:
            raise SystemExit("Refusing to overwrite existing resource path(s): " + ", ".join(conflicts))
        for info in source.infolist():
            target.writestr(info, source.read(info.filename))
        for path in new_files:
            target.write(path, path.relative_to(additions).as_posix())

    print(f"Merged {len(new_files)} new files into {args.output}")


if __name__ == "__main__":
    main()
