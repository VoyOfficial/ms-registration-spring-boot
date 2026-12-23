#!/usr/bin/env python3
"""r1 proofs: one always-on rule, cheap startup, short hooks, gates kept."""

from __future__ import annotations

import json
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RULES = ROOT / ".cursor/rules"
FAILURES: list[str] = []


def check(claim: str, ok: bool, detail: str = "") -> None:
    if ok:
        print(f"PASS {claim}")
    else:
        print(f"FAIL {claim} {detail}".rstrip())
        FAILURES.append(claim)


def frontmatter(path: Path) -> str:
    text = path.read_text(encoding="utf-8")
    if not text.startswith("---"):
        return ""
    return text.split("---", 2)[1]


def always_on(path: Path) -> bool:
    return bool(re.search(r"^alwaysApply:\s*true\s*$", frontmatter(path), re.M))


def glob_of(path: Path) -> str:
    match = re.search(r"^globs:\s*(.+)$", frontmatter(path), re.M)
    return match.group(1).strip() if match else ""


def main() -> int:
    rules = sorted(RULES.glob("*.mdc"))
    always = [path for path in rules if always_on(path)]
    check("C001", [path.name for path in always] == ["harness-engineering.mdc"], str([p.name for p in always]))

    always_bytes = (ROOT / "AGENTS.md").stat().st_size + sum(path.stat().st_size for path in always)
    check("C002", always_bytes <= 4500, f"always-on bytes={always_bytes}")

    playbook = RULES / "ms-registration.mdc"
    conventions = RULES / "code-conventions.mdc"
    check(
        "C003",
        (not always_on(playbook))
        and (not always_on(conventions))
        and "src/**/*.java" in glob_of(playbook)
        and "src/**/*.java" in glob_of(conventions),
    )

    for name in ("graphify.mdc", "specify-rules.mdc", "architecture.mdc", "solid-principles.mdc"):
        check(f"C004-{name}", not always_on(RULES / name))

    harness = (RULES / "harness-engineering.mdc").read_text(encoding="utf-8")
    check("C005", "Startup nao le sessao, grafo nem glossario." in harness)
    check("C006", "definition-of-done.mdc" in harness and "/speckit.verify" in harness and "--no-verify" in harness)
    check("C007", "<type>(<module>/<file>): <description>" in harness)
    check("C008", "nao achou" in harness and "Sessao mais recente" in harness)

    current = ROOT / "docs/obsidian/CURRENT_WORK.md"
    current_text = current.read_text(encoding="utf-8")
    check("C009", current.stat().st_size <= 2500, f"bytes={current.stat().st_size}")
    check("C010", "http://" not in current_text and "https://" not in current_text)

    hooks = json.loads((ROOT / ".cursor/hooks.json").read_text(encoding="utf-8"))
    events = hooks.get("hooks", {})
    check("C011", {"sessionStart", "beforeShellExecution", "stop"} <= set(events))
    matchers = [item.get("matcher", "") for item in events.get("beforeShellExecution", [])]
    benign = ["git status", "git log", "git diff", "git branch"]
    check(
        "C012",
        all(not re.search(matcher, command) for matcher in matchers for command in benign),
        str(matchers),
    )
    check(
        "C013",
        any(re.search(matcher, "git commit -m x") for matcher in matchers)
        and any(re.search(matcher, "git -C . commit -m x") for matcher in matchers)
        and any(re.search(matcher, "git --no-pager push") for matcher in matchers),
    )
    check("C014", any(re.search(matcher, "git push") for matcher in matchers))

    start = subprocess.run(
        ["python3", str(ROOT / ".cursor/hooks/session-start.py")],
        input=json.dumps({"workspace_roots": [str(ROOT)]}),
        text=True,
        capture_output=True,
        check=False,
    )
    start_payload = json.loads(start.stdout)
    context = start_payload.get("additional_context", "")
    nonempty = [line for line in context.splitlines() if line.strip()]
    check("C015", start.returncode == 0 and "CURRENT_WORK.md" in context and len(nonempty) <= 8)

    denied = subprocess.run(
        ["python3", str(ROOT / ".cursor/hooks/guard-commit.py")],
        input=json.dumps({"command": "git commit --no-verify -m x"}),
        text=True,
        capture_output=True,
        check=False,
    )
    short = subprocess.run(
        ["python3", str(ROOT / ".cursor/hooks/guard-commit.py")],
        input=json.dumps({"command": "git commit -n -m x"}),
        text=True,
        capture_output=True,
        check=False,
    )
    mentioned = subprocess.run(
        ["python3", str(ROOT / ".cursor/hooks/guard-commit.py")],
        input=json.dumps({"command": 'git commit -m "docs mention --no-verify"'}),
        text=True,
        capture_output=True,
        check=False,
    )
    newline = subprocess.run(
        ["python3", str(ROOT / ".cursor/hooks/guard-commit.py")],
        input=json.dumps({"command": "git status\ngit commit --no-verify -m x"}),
        text=True,
        capture_output=True,
        check=False,
    )
    untracked = subprocess.run(
        ["python3", str(ROOT / ".cursor/hooks/guard-commit.py")],
        input=json.dumps({"command": "git commit -uno -m x"}),
        text=True,
        capture_output=True,
        check=False,
    )
    check(
        "C016",
        json.loads(denied.stdout).get("permission") == "deny"
        and json.loads(short.stdout).get("permission") == "deny"
        and json.loads(mentioned.stdout).get("permission") == "allow"
        and json.loads(newline.stdout).get("permission") == "deny"
        and json.loads(untracked.stdout).get("permission") == "allow",
    )

    ignored = subprocess.run(
        ["git", "check-ignore", "-q", "docs/obsidian/CURRENT_WORK.md"],
        cwd=ROOT,
        check=False,
    )
    specs_ignored = subprocess.run(
        ["git", "check-ignore", "-q", "specs/harness-token-budget/prove.py"],
        cwd=ROOT,
        check=False,
    )
    check("C017", ignored.returncode != 0 and specs_ignored.returncode != 0)

    verify = subprocess.run(
        ["python3", str(ROOT / ".cursor/hooks/spec-lean-verify-gate.py")],
        input=json.dumps({"status": "completed", "loop_count": 0, "workspace_roots": [str(ROOT)]}),
        text=True,
        capture_output=True,
        check=False,
    )
    # Existing checks.md on develop may fire; the gate must still return JSON and stay quiet when status is not completed.
    quiet = subprocess.run(
        ["python3", str(ROOT / ".cursor/hooks/spec-lean-verify-gate.py")],
        input=json.dumps({"status": "running", "workspace_roots": [str(ROOT)]}),
        text=True,
        capture_output=True,
        check=False,
    )
    check("C018", verify.returncode == 0 and quiet.returncode == 0 and json.loads(quiet.stdout) == {})

    memory = (RULES / "memory-system.mdc").read_text(encoding="utf-8")
    check("C019", "Nao ler sessoes, grafo nem glossario neste passo." in memory)
    check("C020", (ROOT / ".cursor/rules/definition-of-done.mdc").is_file() and (ROOT / "scripts/validate-dod.sh").is_file())

    if FAILURES:
        print(f"{len(FAILURES)} failed")
        return 1
    print("r1 PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
