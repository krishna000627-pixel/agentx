#!/usr/bin/env python3
"""Prints a field of the release that version.json builds.

The highest version_code among stable (top level), beta and alpha wins, as in Gradle's ReleaseConfig.

Usage: release_version.py <field> [path/to/version.json]
  name       the version name: 3.0.0, 3.0.0-beta.1 or 3.0.0-alpha.1
  code       the version code
  channel    stable, beta or alpha
  changelog  its changelog as a numbered Markdown list (1. …), one item per entry: the GitHub release notes
"""
import json
import os
import subprocess
import sys


def release(data):
    releases = {}
    for channel in ("stable", "beta", "alpha"):
        block = data if channel == "stable" else data.get(channel)
        if not isinstance(block, dict) or type(block.get("version_code")) is not int:
            continue
        code = block["version_code"]
        if code in releases:
            raise ValueError(f"version.json: {channel} and {releases[code][1]} both use version_code {code}")
        releases[code] = (block, channel)
    if not releases:
        raise ValueError("version.json: missing integer version_code")
    return releases[max(releases)]


def _previous_lines(path, channel, current_code):
    """Collect normalized changelog lines from the most recent earlier release in git."""
    root = os.path.dirname(os.path.dirname(os.path.abspath(path)))
    rel = os.path.relpath(os.path.abspath(path), root)
    r = subprocess.run(("git", "-C", root, "log", "--format=%H", "-n", "12", "--", rel), capture_output=True, text=True)
    if r.returncode != 0:
        return set()
    seen = set()
    for sha in filter(None, r.stdout.splitlines()):
        show = subprocess.run(("git", "-C", root, "show", f"{sha}:{rel}"), capture_output=True, text=True)
        if show.returncode != 0:
            continue
        try:
            old_data = json.loads(show.stdout)
        except ValueError:
            continue
        block = old_data if channel == "stable" else old_data.get(channel)
        if not isinstance(block, dict) or type(block.get("version_code")) is not int:
            continue
        if block["version_code"] >= current_code:
            continue
        raw = block.get("changelog", [])
        items = raw if isinstance(raw, list) else str(raw).splitlines()
        for item in items:
            key = str(item).strip().lstrip("•-* ").strip().lower()
            if key:
                seen.add(key)
    return seen


def _dedupe_changelog(changelog, path, channel, current_code):
    items = changelog if isinstance(changelog, list) else str(changelog or "").splitlines()
    cleaned = []
    seen_here = set()
    for entry in items:
        text = str(entry).strip().lstrip("•-* ").strip()
        key = text.lower()
        if not key or key in seen_here:
            continue
        seen_here.add(key)
        cleaned.append(text)
    if not cleaned:
        return []
    prev = _previous_lines(path, channel, current_code)
    fresh = [text for text in cleaned if text.lower() not in prev]
    return fresh if fresh else cleaned


def main():
    if len(sys.argv) not in (2, 3) or sys.argv[1] not in ("name", "code", "channel", "changelog"):
        sys.exit(__doc__)
    path = sys.argv[2] if len(sys.argv) == 3 else os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "version.json")
    with open(path, encoding="utf-8") as f:
        r, channel = release(json.load(f))
    field = sys.argv[1]
    if field == "name":
        print(r["version_name"])
    elif field == "code":
        print(r["version_code"])
    elif field == "channel":
        print(channel)
    else:
        items = _dedupe_changelog(r.get("changelog", []), path, channel, r["version_code"])
        # numbered list items: plain lines would run together into one paragraph in the release notes
        print("\n".join(f"{i}. {entry}" for i, entry in enumerate(items, 1)))


if __name__ == "__main__":
    main()
