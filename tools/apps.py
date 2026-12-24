#!/usr/bin/env python3
"""Lists the apps of the suite (apps/*/app.properties) for the workflows.

  tools/apps.py                    every app:            clock:Horloge recorder:Dictaphone ...
  tools/apps.py --only clock       some apps only (ids separated by spaces or commas)
  tools/apps.py --changed <ref>    only the apps touched since <ref>; every app when the shared code changed
"""
import argparse
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
# no app has to be built for a change of these
SITE_ONLY = ("docs/", "site/", "tools/site.py", ".github/workflows/deploy-site.yml")


def properties(app_id):
    """app.properties as a dict (simple key=value lines, # for comments)."""
    pairs = {}
    for line in (ROOT / "apps" / app_id / "app.properties").read_text(encoding="utf-8").splitlines():
        if line.strip() and not line.lstrip().startswith("#"):
            key, _, value = line.partition("=")
            pairs[key.strip()] = value.strip()
    return pairs


def all_ids():
    return sorted(p.parent.name for p in (ROOT / "apps").glob("*/app.properties"))


def changed_ids(ref):
    ids = all_ids()
    diff = subprocess.run(["git", "diff", "--name-only", ref, "HEAD"], cwd=ROOT, capture_output=True, text=True)
    if diff.returncode != 0:  # first push of a branch, or history not fetched
        return ids
    touched = set()
    for path in diff.stdout.splitlines():
        if path.startswith(SITE_ONLY) or path.endswith(".md"):
            continue
        app = re.match(r"apps/([^/]+)/", path)
        if not app:
            return ids
        touched.add(app.group(1))
    return [i for i in ids if i in touched]


def main():
    args = argparse.ArgumentParser()
    args.add_argument("--only", default="")
    args.add_argument("--changed", default="")
    args = args.parse_args()
    ids = all_ids()
    only = re.split(r"[\s,]+", args.only.strip()) if args.only.strip() else []
    unknown = [i for i in only if i not in ids]
    if unknown:
        raise SystemExit(f"Unknown app: {', '.join(unknown)}. Apps: {', '.join(ids)}")
    if only:
        ids = [i for i in ids if i in only]
    elif args.changed:
        ids = changed_ids(args.changed)
    print(" ".join(f"{i}:{properties(i)['name']}" for i in ids))


if __name__ == "__main__":
    main()
