#!/usr/bin/env python3
"""Block --no-verify and commit -n. Ignore the same text inside a message."""

from __future__ import annotations

import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from git_command import commit_skips_hooks, invocations, push_skips_hooks


def emit(payload: dict) -> None:
    json.dump(payload, sys.stdout)
    sys.stdout.write("\n")


def bypasses(command: str) -> bool:
    for subcommand, args, _repo, override in invocations(command):
        if subcommand == "commit" and (commit_skips_hooks(args) or override):
            return True
        if subcommand == "push" and (push_skips_hooks(args) or override):
            return True
    return False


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
