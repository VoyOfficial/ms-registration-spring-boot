#!/usr/bin/env python3
"""Cheap session startup. Points at the workflow rule. Does not read sessions or graphs."""

from __future__ import annotations

import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from session_snapshot import write_snapshot


def main() -> int:
    raw = sys.stdin.read()
    try:
        data = json.loads(raw) if raw.strip() else {}
    except json.JSONDecodeError:
        data = {}
    roots = data.get("workspace_roots") or []
    root = Path(roots[0]) if roots else Path.cwd()
    try:
        write_snapshot(root, data)
    except Exception:
        pass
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
