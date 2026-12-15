#!/usr/bin/env python3
"""Flips error-codes.txt rows to D once their code ships.

A `-` row is shipped when its code appears in the app's sources at the released commit (tests and
desktopRust/, which Sonora does not ship, left out).

  tools/error-codes.py flip [REF]   flip the rows shipped at REF (default HEAD) in error-codes.txt
  tools/error-codes.py check [REF]  list them and exit 1 if any is still `-`: the release workflow runs this
"""
import re
import subprocess
import sys
from pathlib import Path

LEDGER = Path(__file__).resolve().parent.parent / "error-codes.txt"
ROW = re.compile(r"^(E\d{5}) - (.*)$")


def shipped_codes(ref: str) -> set[str]:
    out = subprocess.run(
        ["git", "grep", "-ohwE", r"E[0-9]{5}", ref, "--", ".",
         ":(exclude)error-codes.txt", ":(exclude)desktopRust/**", ":(glob,exclude)**/*Test/**"],
        cwd=LEDGER.parent, capture_output=True, text=True,
    )
    if out.returncode not in (0, 1):
        sys.exit(f"git grep failed: {out.stderr.strip()}")
    return {line.rsplit(":", 1)[-1] for line in out.stdout.split()}


def pending(lines: list[str], codes: set[str]) -> list[int]:
    return [
        i for i, line in enumerate(lines)
        if (m := ROW.match(line)) and m.group(1) in codes and not m.group(2).startswith("(example)")
    ]


def main() -> None:
    if len(sys.argv) not in (2, 3) or sys.argv[1] not in ("flip", "check"):
        sys.exit(__doc__)
    ref = sys.argv[2] if len(sys.argv) == 3 else "HEAD"
    lines = LEDGER.read_text().splitlines(keepends=True)
    rows = pending(lines, shipped_codes(ref))
    for i in rows:
        print(lines[i].rstrip())
    if sys.argv[1] == "check":
        if rows:
            print(f"{len(rows)} shipped codes still `-`: run tools/error-codes.py flip and commit", file=sys.stderr)
            sys.exit(1)
        return
    for i in rows:
        lines[i] = lines[i].replace(" - ", " D ", 1)
    LEDGER.write_text("".join(lines))
    print(f"flipped {len(rows)} rows to D")


if __name__ == "__main__":
    main()
