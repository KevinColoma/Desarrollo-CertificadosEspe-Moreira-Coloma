#!/usr/bin/env python3
"""Compare two approved PUBLIC inventories offline; never invoke a database client."""

import argparse
import json
import re
from pathlib import Path


FIELD_COUNTS = {"ROLE": 7, "SYSTEM": 5, "OBJECT": 10, "COLUMN": 9}
STAGE_MARKER = "SIGI4C_STAGE_OK:public-inventory"
DIAGNOSTIC = re.compile(r"^(?:SP2|ORA|PLS|TNS|LRM)-[0-9]+")


def parse_inventory(text):
    identity = []
    counts = []
    rows = set()
    completed = False
    for raw_line in text.splitlines():
        line = raw_line.strip()
        if DIAGNOSTIC.match(line):
            raise ValueError("Oracle or client diagnostic in the inventory")
        if line == STAGE_MARKER:
            if completed or len(identity) != 1 or counts != [len(rows)]:
                raise ValueError("Duplicate or incomplete PUBLIC inventory")
            completed = True
            continue
        if not line.startswith("SIGI4C_PUBLIC"):
            continue
        if completed:
            raise ValueError("Unexpected data after the inventory marker")
        if match := re.fullmatch(r"SIGI4C_PUBLIC_PDB\|1920191437\|([A-F0-9]{32})", line):
            if identity:
                raise ValueError("Duplicate inventory identity")
            identity.append(match[1])
        elif match := re.fullmatch(r"SIGI4C_PUBLIC_COUNT\|([0-9]+)", line):
            if not identity or counts:
                raise ValueError("Unexpected inventory count")
            counts.append(int(match[1]))
        elif line.startswith("SIGI4C_PUBLIC|"):
            _, kind, serialized = line.split("|", maxsplit=2)
            fields = json.loads(serialized)
            if (not identity or counts or kind not in FIELD_COUNTS or not isinstance(fields, list)
                    or len(fields) != FIELD_COUNTS[kind]
                    or any(value is not None and not isinstance(value, str) for value in fields)):
                raise ValueError("Invalid PUBLIC inventory row")
            row = (kind, *fields)
            if row in rows:
                raise ValueError("Duplicate PUBLIC inventory row")
            rows.add(row)
        else:
            raise ValueError("Invalid PUBLIC inventory line")
    if not completed:
        raise ValueError("Missing PUBLIC inventory completion marker")
    return identity[0], rows


def compare(before, after):
    before_guid, before_rows = parse_inventory(before)
    after_guid, after_rows = parse_inventory(after)
    if before_guid != after_guid:
        raise ValueError("PUBLIC inventories have different PDB identities")
    return after_rows - before_rows, before_rows - after_rows


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("before", type=Path)
    parser.add_argument("after", type=Path)
    args = parser.parse_args()
    try:
        if args.before.samefile(args.after):
            raise ValueError("Use two independent before/after inventories")
        added, removed = compare(args.before.read_text(encoding="utf-8"), args.after.read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        parser.exit(1, f"{error}\n")
    if added or removed:
        for label, rows in (("Added", added), ("Removed", removed)):
            for row in sorted(json.dumps(row, ensure_ascii=True) for row in rows):
                print(f"{label}: {row}")
        parser.exit(1, "PUBLIC or reachable-role grants changed; review before continuing\n")
    print("PUBLIC inventory unchanged, including grants reachable through nested roles")


if __name__ == "__main__":
    main()
