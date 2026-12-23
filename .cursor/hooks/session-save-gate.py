#!/usr/bin/env python3
"""Ask for session save only after code, spec, or commit. Silent on read-only turns."""

from __future__ import annotations

import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from session_snapshot import capture, git, interesting, load_snapshot

FOLLOWUP = (
    "Houve codigo, spec ou commit nesta branch. "
    "Atualize a sessao em docs/obsidian/Sessions/ e docs/obsidian/CURRENT_WORK.md. "
    "Workflow: .cursor/rules/harness-engineering.mdc."
)


def emit(message: str | None = None) -> None:
    payload = {"followup_message": message} if message else {}
    json.dump(payload, sys.stdout)
    sys.stdout.write("\n")


def saved_path(path: str) -> bool:
    return path.startswith("docs/obsidian/Sessions/") or path == "docs/obsidian/CURRENT_WORK.md"


def commit_names(root: Path, sha: str) -> tuple[list[str], bool]:
    parents = git(root, "rev-list", "--parents", "-n", "1", sha).split()
    merge = len(parents) > 2
    if merge:
        return git(root, "diff", "--name-only", f"{sha}^1", sha).splitlines(), True
    return git(root, "show", "--pretty=format:", "--name-only", sha).splitlines(), False


def range_needs_session(root: Path, since: str) -> bool:
    if not since:
        return False
    commits = git(root, "rev-list", "--first-parent", "--reverse", f"{since}..HEAD").splitlines()
    last_work = -1
    last_save = -1
    for index, sha in enumerate(commits):
        names, merge = commit_names(root, sha)
        if any(interesting(name) for name in names):
            last_work = index
        if not merge and any(saved_path(name) for name in names):
            last_save = index
    return last_work >= 0 and last_save < last_work


def needs_followup(root: Path, data: dict) -> bool:
    current = capture(root)
    snapshot = load_snapshot(root, data)
    if snapshot is None:
        dirty = bool(current["fingerprints"])
        return dirty or range_needs_session(
            root, git(root, "merge-base", "HEAD", "origin/develop").strip()
        )
    unchanged = (
        current["head"] == snapshot.get("head")
        and current["status"] == snapshot.get("status")
        and current["fingerprints"] == snapshot.get("fingerprints")
    )
    if unchanged:
        return False
    if current["fingerprints"]:
        return current["fingerprints"] != snapshot.get("fingerprints") or range_needs_session(
            root, str(snapshot.get("head") or "")
        )
    return range_needs_session(root, str(snapshot.get("head") or ""))


def main() -> int:
    raw = sys.stdin.read()
    try:
        data = json.loads(raw) if raw.strip() else {}
    except json.JSONDecodeError:
        emit()
        return 0
    if data.get("status") != "completed":
        emit()
        return 0
    try:
        loop_count = int(data.get("loop_count") or 0)
    except (TypeError, ValueError):
        loop_count = 0
    if loop_count > 0:
        emit()
        return 0
    roots = data.get("workspace_roots") or []
    root = Path(roots[0]).resolve() if roots else Path.cwd()
    if not needs_followup(root, data):
        emit()
        return 0
    emit(FOLLOWUP)
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception:
        emit()
        raise SystemExit(0)
