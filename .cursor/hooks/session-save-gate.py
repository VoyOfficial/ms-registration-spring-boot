#!/usr/bin/env python3
"""Ask for session save only after code, spec, or commit. Silent on read-only turns."""

from __future__ import annotations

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


def dirty(root: Path) -> bool:
    status = git(root, "status", "--porcelain")
    for line in status.splitlines():
        path = line[3:].strip()
        if " -> " in path:
            path = path.split(" -> ", 1)[1]
        if interesting(path) or path.startswith("specs/"):
            return True
    return False


def tip_needs_session(root: Path) -> bool:
    names = git(root, "log", "-1", "--name-only", "--pretty=format:").splitlines()
    touched = any(interesting(line) for line in names)
    saved = any(
        line.startswith("docs/obsidian/Sessions/") or line == "docs/obsidian/CURRENT_WORK.md"
        for line in names
    )
    return touched and not saved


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
    if not dirty(root) and not tip_needs_session(root):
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
