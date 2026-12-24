---
type: decision
date: 2026-12-23
status: closed
tags: [harness, tokens]
---

# 012 - Harness token budget

## Contexto

O always-on deste repo ainda carregava o playbook de implementacao, graphify e o ponteiro do Spec Kit em todo turno. Abrir Java tambem anexava arquitetura e SOLID.

## Decisao

- Um unico always-on: `.cursor/rules/harness-engineering.mdc`, com `AGENTS.md` curto. Teto conjunto: 4500 bytes.
- Glob `src/**/*.java`: so `ms-registration.mdc` e `code-conventions.mdc`.
- `architecture.mdc` e `solid-principles.mdc` ficam no feedforward, sem glob.
- Startup le branch e `docs/obsidian/CURRENT_WORK.md`. Sessao, grafo e glossario ficam para o feedforward, por recorte.
- `docs/obsidian/`, `specs/` e o harness continuam versionados. Este repo nao usa overlay local.
- Sem espelho Kiro. Gates de DoD, live IT de Places, verify independente e hooks git permanecem.
- Referencia morta sai do harness: formato de commit aponta para `harness-engineering.mdc`, e convencao recorrente fica em `docs/obsidian/Decisions/`. Plugin e MCP ficam num checklist humano, sem editar `~/.cursor`.

## Consequencias

Provas: `python3 specs/harness-token-budget/prove.py` e `python3 specs/harness-token-budget-r2/prove.py`.
