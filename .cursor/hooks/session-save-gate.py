#!/usr/bin/env python3
"""Ask for session save only after code, spec, or commit. Silent on read-only turns."""

from __future__ import annotations

import hashlib
import json
import subprocess
import sys
from pathlib import Path

FOLLOWUP = (
    "Houve codigo, spec ou commit nesta branch. "
    "Atualize a sessao em docs/obsidian/Sessions/ e docs/obsidian/CURRENT_WORK.md. "
    "Workflow: .cursor/rules/harness-engineering.mdc."
)


def emit(message: str | None = None) -> None:
    payload = {"followup_message": message} if message else {}
    json.dump(payload, sys.stdout)
    sys.stdout.write("\n")


def git(root: Path, *args: str) -> str:
    result = subprocess.run(
        ["git", *args], cwd=root, check=False, capture_output=True, text=True
    )
    return result.stdout if result.returncode == 0 else ""


def interesting(path: str) -> bool:
    return path.endswith(".java") or path.startswith("specs/")


def saved_path(path: str) -> bool:
    return path.startswith("docs/obsidian/Sessions/") or path == "docs/obsidian/CURRENT_WORK.md"


def porcelain_paths(status: str) -> set[str]:
    paths: set[str] = set()
    for line in status.splitlines():
        path = line[3:].strip()
        if " -> " in path:
            path = path.split(" -> ", 1)[1]
        if interesting(path):
            paths.add(line)
    return paths


def snapshot_path(root: Path) -> Path:
    digest = hashlib.sha256(str(root.resolve()).encode()).hexdigest()[:16]
    return Path("/tmp/ms-registration-harness") / f"{digest}.json"


def load_snapshot(root: Path) -> dict | None:
    path = snapshot_path(root)
    if not path.is_file():
        return None
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError):
        return None
    return data if isinstance(data, dict) else None


def range_needs_session(root: Path, since: str) -> bool:
    if not since:
        return False
    commits = git(root, "rev-list", "--reverse", f"{since}..HEAD").splitlines()
    last_work = -1
    last_save = -1
    for index, sha in enumerate(commits):
        names = git(root, "show", "--pretty=format:", "--name-only", sha).splitlines()
        if any(interesting(name) for name in names):
            last_work = index
        if any(saved_path(name) for name in names):
            last_save = index
    return last_work >= 0 and last_save < last_work


def needs_followup(root: Path) -> bool:
    status = git(root, "status", "--porcelain")
    head = git(root, "rev-parse", "HEAD").strip()
    snapshot = load_snapshot(root)
    if snapshot is None:
        return bool(porcelain_paths(status)) or range_needs_session(
            root, git(root, "merge-base", "HEAD", "origin/develop").strip()
        )
    if head == snapshot.get("head") and status == snapshot.get("status"):
        return False
    dirty_now = porcelain_paths(status)
    dirty_then = porcelain_paths(str(snapshot.get("status") or ""))
    if dirty_now != dirty_then:
        return True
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
    if not needs_followup(root):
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
