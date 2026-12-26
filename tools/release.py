#!/usr/bin/env python3
"""The two things release.yml reads in CHANGELOG.md.

  tools/release.py version        the version of the newest section, or nothing when it is not a version yet
  tools/release.py notes v1.2.0   the text of that section
"""
import re
import sys
from pathlib import Path

CHANGELOG = Path(__file__).resolve().parent.parent / "CHANGELOG.md"
VERSION = re.compile(r"v(\d+\.\d+\.\d+(?:-[0-9A-Za-z.]+)?)")


def sections(text):
    """(heading, body) of every "## " section, comments left out."""
    text = re.sub(r"<!--.*?-->", "", text.replace("\r", ""), flags=re.S)
    parts = re.split(r"^## +(.*)$", text, flags=re.M)
    return [(parts[i].strip(), parts[i + 1].strip()) for i in range(1, len(parts), 2)]


def newest_version(text):
    found = sections(text)
    match = VERSION.fullmatch(found[0][0]) if found else None
    return match.group(1) if match else ""


def notes(text, tag):
    return next((body for heading, body in sections(text) if heading == tag), "")


def main():
    text = CHANGELOG.read_text(encoding="utf-8")
    if sys.argv[1:] == ["version"]:
        print(newest_version(text))
    elif len(sys.argv) == 3 and sys.argv[1] == "notes":
        print(notes(text, sys.argv[2]))
    else:
        raise SystemExit(__doc__)


if __name__ == "__main__":
    main()
