#!/usr/bin/env python3
"""Guard destructive git when skip-worktree files exist. Does not run for git status."""

from __future__ import annotations

import json
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from git_command import destructive, invocations


def skipped(root: Path) -> bool:
    result = subprocess.run(
        ["git", "ls-files", "-v"],
        cwd=root,
        check=False,
        capture_output=True,
        text=True,
    )
    return any(line.startswith("S ") or line.startswith("S\t") for line in result.stdout.splitlines())


def main() -> int:
    raw = sys.stdin.read()
    try:
        data = json.loads(raw) if raw.strip() else {}
    except json.JSONDecodeError:
        json.dump({"permission": "allow"}, sys.stdout)
        sys.stdout.write("\n")
        return 0
    command = str(data.get("command") or "")
    root = Path(data.get("cwd") or ".").resolve()
    blocked = False
    for name, args, repo, _override in invocations(command):
        if not destructive(name, args):
            continue
        target = Path(repo) if repo and repo != "SUBST" else root
        if not target.is_absolute():
            target = (root / target).resolve()
        if skipped(target):
            blocked = True
            break
    if blocked:
        json.dump(
            {
                "permission": "deny",
                "agent_message": "Ha arquivos skip-worktree. Nao use reset/clean/stash destrutivo.",
                "user_message": "Hook bloqueou git destrutivo com skip-worktree.",
            },
            sys.stdout,
        )
        sys.stdout.write("\n")
        return 0
    json.dump({"permission": "allow"}, sys.stdout)
    sys.stdout.write("\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
