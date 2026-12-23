#!/usr/bin/env python3
"""Block --no-verify on commit/push. Matcher must not see status/log/diff/branch."""

from __future__ import annotations

import json
import sys


def main() -> int:
    raw = sys.stdin.read()
    try:
        data = json.loads(raw) if raw.strip() else {}
    except json.JSONDecodeError:
        json.dump({"permission": "allow"}, sys.stdout)
        sys.stdout.write("\n")
        return 0
    command = str(data.get("command") or "")
    if "--no-verify" in command:
        json.dump(
            {
                "permission": "deny",
                "agent_message": "Commit/push sem --no-verify. Formato em .cursor/rules/harness-engineering.mdc.",
                "user_message": "Hook bloqueou --no-verify.",
            },
            sys.stdout,
        )
        sys.stdout.write("\n")
        return 0
    json.dump(
        {
            "permission": "allow",
            "agent_message": "Commit: Conventional Commits em .cursor/rules/harness-engineering.mdc. Nao pule hooks.",
        },
        sys.stdout,
    )
    sys.stdout.write("\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
