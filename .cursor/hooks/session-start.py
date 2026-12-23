#!/usr/bin/env python3
"""Cheap session startup. Points at the workflow rule. Does not read sessions or graphs."""

from __future__ import annotations

import hashlib
import json
import subprocess
import sys
from pathlib import Path


def git(root: Path, *args: str) -> str:
    result = subprocess.run(
        ["git", *args], cwd=root, check=False, capture_output=True, text=True
    )
    return result.stdout if result.returncode == 0 else ""


def snapshot_path(root: Path) -> Path:
    digest = hashlib.sha256(str(root.resolve()).encode()).hexdigest()[:16]
    folder = Path("/tmp/ms-registration-harness")
    folder.mkdir(parents=True, exist_ok=True)
    return folder / f"{digest}.json"


def write_snapshot(root: Path) -> None:
    payload = {
        "head": git(root, "rev-parse", "HEAD").strip(),
        "status": git(root, "status", "--porcelain"),
    }
    try:
        snapshot_path(root).write_text(json.dumps(payload), encoding="utf-8")
    except OSError:
        return


def main() -> int:
    raw = sys.stdin.read()
    try:
        data = json.loads(raw) if raw.strip() else {}
    except json.JSONDecodeError:
        data = {}
    roots = data.get("workspace_roots") or []
    root = Path(roots[0]) if roots else Path.cwd()
    write_snapshot(root)
    current = root / "docs/obsidian/CURRENT_WORK.md"
    if not current.is_file():
        context = (
            "Startup falhou: docs/obsidian/CURRENT_WORK.md ausente. "
            "Siga .cursor/rules/harness-engineering.mdc."
        )
    else:
        context = (
            "Startup: leia a branch e docs/obsidian/CURRENT_WORK.md. "
            "Nao leia sessao, grafo ou glossario agora. "
            "Workflow: .cursor/rules/harness-engineering.mdc."
        )
    json.dump({"additional_context": context}, sys.stdout)
    sys.stdout.write("\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
