#!/usr/bin/env python3
"""Block --no-verify and commit -n. Ignore the same text inside a message."""

from __future__ import annotations

import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from git_command import commit_skips_hooks, hooks_path_overridden, invocations, push_skips_hooks


def emit(payload: dict) -> None:
    json.dump(payload, sys.stdout)
    sys.stdout.write("\n")


def bypasses(command: str) -> bool:
    saw_write = False
    for subcommand, args, _repo in invocations(command):
        if subcommand == "commit" and commit_skips_hooks(args):
            return True
        if subcommand == "push" and push_skips_hooks(args):
            return True
        if subcommand in {"commit", "push"}:
            saw_write = True
    return saw_write and hooks_path_overridden(command)


def main() -> int:
    raw = sys.stdin.read()
    try:
        data = json.loads(raw) if raw.strip() else {}
    except json.JSONDecodeError:
        emit({"permission": "allow"})
        return 0
    command = str(data.get("command") or "")
    if bypasses(command):
        emit(
            {
                "permission": "deny",
                "agent_message": "Commit/push sem --no-verify. Formato em .cursor/rules/harness-engineering.mdc.",
                "user_message": "Hook bloqueou --no-verify.",
            }
        )
        return 0
    emit(
        {
            "permission": "allow",
            "agent_message": "Commit: Conventional Commits em .cursor/rules/harness-engineering.mdc. Nao pule hooks.",
        }
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
