#!/usr/bin/env python3
"""What release.yml reads in CHANGELOG.md and in the tags.

A section "## v1.2.0" publishes every app under the tag v1.2.0.
A section "## Clock v1.2.1" publishes that app alone, under the tag clock-v1.2.1.

  tools/release.py resolve        the outputs of the release to build (from GitHub Actions variables)
  tools/release.py notes <tag>    the changelog text of that tag
  tools/release.py pending        the next tag the changelog still has to publish, or nothing
"""
import os
import re
import subprocess
import sys
from pathlib import Path

from apps import all_ids, properties

CHANGELOG = Path(__file__).resolve().parent.parent / "CHANGELOG.md"
NUMBER = r"\d+\.\d+\.\d+(?:-[0-9A-Za-z.]+)?"
HEADING = re.compile(rf"(?:([A-Za-z]+) +)?v({NUMBER})")
TAG = re.compile(rf"(?:([a-z]+)-)?v({NUMBER})")


class Refused(Exception):
    pass


def app_id(word):
    """The folder of the app called "word" (its folder or its file name, any case)."""
    for i in all_ids():
        if word.lower() in (i, properties(i)["name"].lower()):
            return i
    raise Refused(f"Unknown app: {word}. Apps: {', '.join(all_ids())}")


def tag_of(app, version):
    return f"{app}-v{version}" if app else f"v{version}"


def sections(text):
    """(heading, body) of every "## " section, comments left out."""
    text = re.sub(r"<!--.*?-->", "", text.replace("\r", ""), flags=re.S)
    parts = re.split(r"^## +(.*)$", text, flags=re.M)
    return [(parts[i].strip(), parts[i + 1].strip()) for i in range(1, len(parts), 2)]


def release_of(heading):
    """(app or "", version) of a heading, None when it is not a version."""
    match = HEADING.fullmatch(heading)
    if not match:
        return None
    return (app_id(match.group(1)) if match.group(1) else ""), match.group(2)


def pending(text, tags):
    """The releases still to publish: the versions above the first published one, oldest first."""
    found = []
    for heading, _ in sections(text):
        release = release_of(heading)
        if release is None or tag_of(*release) in tags:
            break
        found.append(release)
    return found[::-1]


def notes(text, tag):
    for heading, body in sections(text):
        match = HEADING.fullmatch(heading)
        if match and tag_of(app_id(match.group(1)) if match.group(1) else "", match.group(2)) == tag:
            return body
    return ""


def order(version):
    number, _, suffix = version.partition("-")
    return tuple(int(n) for n in number.split(".")), not suffix, suffix


def check(app, version, tags):
    """An update is only offered when its number is higher than what the app already has."""
    # macOS and Linux packages cannot be numbered 0.x
    if version.startswith("0."):
        raise Refused(f"The first version is 1.0.0, not {version}")
    for tag in tags:
        match = TAG.fullmatch(tag)
        if not match or tag == tag_of(app, version):
            continue
        other, published = match.group(1) or "", match.group(2)
        # a release of every app has to be above all of them
        if (not app or other in ("", app)) and order(version) <= order(published):
            raise Refused(f"{tag_of(app, version)} is not higher than {tag}, already published")


def resolve(env, text, tags):
    """The outputs of release.yml, as a dict; {"reason": ...} when there is nothing to publish."""
    typed = env.get("IN_VERSION", "").strip()
    from_changelog = not typed and env.get("GITHUB_REF_TYPE") == "branch"
    if from_changelog:
        found = pending(text, tags)
        if not found:
            return {"reason": "CHANGELOG.md has no new version at the top: nothing to publish."}
        app, version = found[0]
    else:
        match = TAG.fullmatch(typed or env.get("GITHUB_REF_NAME", "")) or TAG.fullmatch("v" + typed)
        if not match:
            raise Refused(f"Not a version: {typed or env.get('GITHUB_REF_NAME')}")
        app, version = match.group(1) or env.get("IN_APP", "").strip(), match.group(2)
        app = app_id(app) if app else ""
    # Box ticked and no suffix yet: the version says it too
    if env.get("IN_PRERELEASE") == "true" and "-" not in version:
        version += "-beta"
    check(app, version, tags)
    every = " ".join(f"{i}:{properties(i)['name']}" for i in ([app] if app else all_ids()))
    return {
        "tag": tag_of(app, version),
        "version": version,
        "prerelease": "true" if "-" in version else "false",
        "app": app,
        "title": f"{app.capitalize() if app else 'Librairy'} v{version}",
        "apps": every,
        "chain": "true" if from_changelog else "false",
    }


def published_tags():
    out = subprocess.run(["git", "ls-remote", "--tags", "--refs", "origin"], cwd=CHANGELOG.parent,
                         capture_output=True, text=True, check=True).stdout
    return {line.split("refs/tags/", 1)[1] for line in out.splitlines()}


def main():
    text = CHANGELOG.read_text(encoding="utf-8")
    try:
        if sys.argv[1:] == ["resolve"]:
            for key, value in resolve(os.environ, text, published_tags()).items():
                print(f"{key}={value}")
        elif sys.argv[1:] == ["pending"]:
            found = pending(text, published_tags())
            print(tag_of(*found[0]) if found else "")
        elif len(sys.argv) == 3 and sys.argv[1] == "notes":
            print(notes(text, sys.argv[2]))
        else:
            raise SystemExit(__doc__)
    except Refused as refused:
        print(f"::error::{refused}", file=sys.stderr)
        raise SystemExit(1)


if __name__ == "__main__":
    main()
