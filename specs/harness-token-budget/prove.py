#!/usr/bin/env python3
"""r1 proofs: one always-on rule, cheap startup, short hooks, gates kept."""

from __future__ import annotations

import importlib.util
import json
import re
import subprocess
import sys
import tempfile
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


def merge_hides_unsaved_work() -> bool:
    spec = importlib.util.spec_from_file_location(
        "session_save_gate", ROOT / ".cursor/hooks/session-save-gate.py"
    )
    gate = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(gate)
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)

        def git(*args: str) -> str:
            return subprocess.check_output(["git", *args], cwd=root, text=True)

        git("init", "-q")
        git("config", "user.email", "proof@example.com")
        git("config", "user.name", "proof")
        (root / "src").mkdir()
        (root / "specs").mkdir()
        (root / "docs/obsidian/Sessions").mkdir(parents=True)
        (root / "src/A.java").write_text("base\n", encoding="utf-8")
        (root / "docs/obsidian/CURRENT_WORK.md").write_text("work\n", encoding="utf-8")
        git("add", ".")
        git("commit", "-qm", "base")
        git("branch", "-M", "develop")
        base = git("rev-parse", "HEAD").strip()
        git("checkout", "-qb", "feature")
        (root / "src/A.java").write_text("changed\n", encoding="utf-8")
        (root / "specs/x.md").write_text("spec\n", encoding="utf-8")
        git("add", ".")
        git("commit", "-qm", "feat: unsaved work")
        git("checkout", "-q", "develop")
        (root / "docs/obsidian/CURRENT_WORK.md").write_text("develop\n", encoding="utf-8")
        git("add", ".")
        git("commit", "-qm", "docs: develop current work")
        git("checkout", "-q", "feature")
        git("merge", "-q", "--no-edit", "develop")
        if not gate.range_needs_session(root, base):
            return False
        (root / "docs/obsidian/Sessions/s.md").write_text("session\n", encoding="utf-8")
        git("add", "docs/obsidian/Sessions/s.md")
        git("commit", "-qm", "docs: save session")
        return not gate.range_needs_session(root, base)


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
    snapshot_dir = Path("/tmp/ms-registration-harness")
    snapshot_files = list(snapshot_dir.glob("*.json")) if snapshot_dir.is_dir() else []
    private = (
        snapshot_dir.is_dir()
        and not snapshot_dir.is_symlink()
        and snapshot_dir.stat().st_mode & 0o077 == 0
        and snapshot_files
        and all(path.stat().st_mode & 0o077 == 0 for path in snapshot_files)
    )
    check(
        "C015",
        start.returncode == 0
        and "CURRENT_WORK.md" in context
        and len(nonempty) <= 8
        and private,
    )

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

    def guard(command: str) -> str:
        result = subprocess.run(
            ["python3", str(ROOT / ".cursor/hooks/guard-commit.py")],
            input=json.dumps({"command": command}),
            text=True,
            capture_output=True,
            check=False,
        )
        return json.loads(result.stdout).get("permission", "")

    check(
        "C016",
        json.loads(denied.stdout).get("permission") == "deny"
        and json.loads(short.stdout).get("permission") == "deny"
        and json.loads(mentioned.stdout).get("permission") == "allow"
        and json.loads(newline.stdout).get("permission") == "deny"
        and json.loads(untracked.stdout).get("permission") == "allow"
        and guard("git commit -m 'line1\nline2' --no-verify") == "deny"
        and guard("git commit -m 'line1\nline2'") == "allow"
        and guard("echo $(git commit --no-verify -m x)") == "deny"
        and guard('echo "$(git commit --no-verify -m x)"') == "deny"
        and guard("git -C $(echo '(') status; git commit --no-verify -m x") == "deny"
        and guard("eval git commit -m 'docs mention --no-verify'") == "allow"
        and guard("eval git commit --no-verify -m x") == "deny"
        and guard('eval "git commit --no-verify -m x" extra') == "deny"
        and guard("echo \"foo \\\" bar ' $(git commit --no-verify -m x)\"") == "deny"
        and guard("git commit $(printf -- --no-verify) -m x") == "deny"
        and guard("git commit -m \"$(cat msg)\"") == "allow"
        and guard("git -c core.hooksPath=/dev/null commit -m x") == "deny"
        and guard("python3 -c 'import os; os.system(\"git commit --no-verify -m x\")'") == "deny"
        and guard("python3 -c \"import subprocess; subprocess.run(['git','commit','--no-verify','-m','x'])\"") == "deny"
        and guard("python3 -c \"import subprocess; subprocess.run(['git','-c','core.hooksPath=/dev/null','commit','-m','x'])\"") == "deny"
        and guard("git commit -m\"$(cat msg)\"") == "allow"
        and guard("git commit --message=\"$(cat msg)\"") == "allow"
        and guard("git commit -am\"$(cat msg)\"") == "allow"
        and guard("git push -o\"$(cat opt)\"") == "allow"
        and guard("git commit -m 'docs mention -c core.hooksPath=/tmp/x'") == "allow"
        and guard("git -c \"$(printf core.hooksPath=/dev/null)\" commit -m x") == "deny"
        and guard("git -c $HP commit -m x") == "deny"
        and guard("GIT_CONFIG_PARAMETERS=\"'core.hooksPath=/dev/null'\" git commit -m x") == "deny"
        and guard("git --attr-source HEAD commit --no-verify -m x") == "deny"
        and guard("git -c alias.ci=commit ci --no-verify -m x") == "deny"
        and guard("perl -e 'system(\"git commit --no-verify -m x\")'") == "deny"
        and guard("echo 'git commit --no-verify -m x' | bash") == "deny"
        and guard("python3 -c \"import os; os.system('g'+'it commit --no-verify -m x')\"") == "deny"
        and guard("git commit -m x") == "allow"
        and guard("git commit -$(printf n) -m x") == "deny"
        and guard("git commit -q$(printf n) -m x") == "deny"
        and guard("git -c alias.CI=commit ci --no-verify -m x") == "deny"
        and guard("git -c alias.ci='!git commit --no-verify -m x' ci") == "deny"
        and guard("export GIT_CONFIG_PARAMETERS=\"'core.hooksPath=/dev/null'\"; bash -c 'git commit -m x'") == "deny"
        and guard("GIT_CONFIG_PARAMETERS=\"'core.hooksPath=/dev/null'\" bash -c 'git commit -m x'") == "deny"
        and guard("git commit -S -n -m x") == "deny"
        and guard("git commit -u --no-verify -m x") == "deny"
        and guard("git commit --gpg-sign -n -m x") == "deny"
        and guard("git commit --untracked-files --no-verify -m x") == "deny"
        and guard("git commit -S\"$(cat key)\" -m x") == "allow"
        and guard("git commit -uno -m x") == "allow"
        and guard("git commit --gpg-sign=$(cat key) -m x") == "allow"
        and guard("git commit --untracked-files=$(printf all) -m x") == "allow"
        and guard("git commit --untracked-files=$(printf all) --no-verify -m x") == "deny"
        and merge_hides_unsaved_work(),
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
    github = (ROOT / ".cursor/skills/github/SKILL.md").read_text(encoding="utf-8")
    check(
        "C019",
        "Nao ler sessoes, grafo nem glossario neste passo." in memory
        and "docs/memory/repo/conventions.md" not in memory
        and "docs/architecture/" not in memory
        and (ROOT / "docs/obsidian/Decisions").is_dir()
        and ".cursor/rules/harness-engineering.mdc" in github,
    )
    check("C020", (ROOT / ".cursor/rules/definition-of-done.mdc").is_file() and (ROOT / "scripts/validate-dod.sh").is_file())

    if FAILURES:
        print(f"{len(FAILURES)} failed")
        return 1
    print("r1 PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
