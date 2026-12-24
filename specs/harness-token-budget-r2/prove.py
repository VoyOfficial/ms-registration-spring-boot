#!/usr/bin/env python3
"""r2 proofs: thin Java glob, feedforward excerpts, trimmed rules keep policy."""

from __future__ import annotations

import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RULES = ROOT / ".cursor/rules"
FAILURES: list[str] = []

CEILINGS = {
    "architecture.mdc": 4500,
    "solid-principles.mdc": 2500,
    "validation-pyramid.mdc": 3500,
    "documentation.mdc": 3000,
    "pre-commit-hooks.mdc": 6000,
    "definition-of-done.mdc": 6500,
}

POLICY = {
    "architecture.mdc": ["domain", "application", "infrastructure", "Flyway", "UseCase", "toDomain"],
    "solid-principles.mdc": ["Single Responsibility", "Open/Closed", "Liskov", "Interface Segregation", "Dependency Inversion"],
    "validation-pyramid.mdc": ["Mockito", "@WebMvcTest", "@DataJpaTest", "run-places-live-it.sh"],
    "documentation.mdc": ["ingles", "docs/changes/", "docs/obsidian/"],
    "pre-commit-hooks.mdc": ["spotless:check", "checkstyle:check", "--no-verify", "jscpd"],
    "definition-of-done.mdc": ["Gate 1", "Gate 2", "Gate 3", "Gate 4", "Gate 5", "run-places-live-it.sh"],
}


def check(claim: str, ok: bool, detail: str = "") -> None:
    if ok:
        print(f"PASS {claim}")
    else:
        print(f"FAIL {claim} {detail}".rstrip())
        FAILURES.append(claim)


def frontmatter(path: Path) -> str:
    text = path.read_text(encoding="utf-8")
    return text.split("---", 2)[1] if text.startswith("---") else ""


def main() -> int:
    r1 = subprocess.run(
        ["python3", str(ROOT / "specs/harness-token-budget/prove.py")],
        cwd=ROOT,
        check=False,
    )
    check("C001", r1.returncode == 0, "r1 regression")

    globbed = []
    for path in sorted(RULES.glob("*.mdc")):
        fm = frontmatter(path)
        if re.search(r"^globs:\s*", fm, re.M):
            globbed.append(path.name)
    check("C002", globbed == ["code-conventions.mdc", "ms-registration.mdc"], str(globbed))

    for name in ("architecture.mdc", "solid-principles.mdc"):
        fm = frontmatter(RULES / name)
        check(f"C003-{name}", "globs:" not in fm and "alwaysApply: false" in fm)

    harness = (RULES / "harness-engineering.mdc").read_text(encoding="utf-8")
    check("C004", "architecture.mdc" in harness and "solid-principles.mdc" in harness)
    check("C005", "Nao tratar arquitetura e SOLID como anexo automatico do source." in harness)
    check("C006", "Recorte do grafo" in harness and "Dump integral so se o recorte nao bastar" in harness)

    memory = (RULES / "memory-system.mdc").read_text(encoding="utf-8")
    check("C007", "Nao ler o arquivo inteiro por padrao." in memory)
    check("C008", "Sessao mais recente da Issue" in memory)

    playbook = (RULES / "ms-registration.mdc").read_text(encoding="utf-8")
    check("C009", "Feedforward / feature nova" in playbook)
    check("C010", "Java em contexto (`src/**/*.java`)" in playbook)

    graphify = (RULES / "graphify.mdc").read_text(encoding="utf-8")
    check("C011", "alwaysApply: false" in frontmatter(RULES / "graphify.mdc") and "recorte" in graphify)

    for name, ceiling in CEILINGS.items():
        size = (RULES / name).stat().st_size
        check(f"C012-{name}", size <= ceiling, f"bytes={size} ceiling={ceiling}")

    for name, tokens in POLICY.items():
        text = (RULES / name).read_text(encoding="utf-8")
        missing = [token for token in tokens if token not in text]
        check(f"C013-{name}", not missing, f"missing={missing}")

    check("C014", (RULES / "architecture.mdc").is_file() and (RULES / "solid-principles.mdc").is_file())
    check("C015", "testing-workflow.mdc" in harness and "definition-of-done.mdc" in harness)

    if FAILURES:
        print(f"{len(FAILURES)} failed")
        return 1
    print("r2 PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
