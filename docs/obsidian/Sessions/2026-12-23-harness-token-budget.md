---
type: session
date: 2026-12-23
workitems: []
tags: [session, workflow, harness, tokens]
status: closed
parent_workitem: none
parent_session: none
---

# Session: Harness token budget

## Work Item

- Nenhum. Atualizacao de workflow a partir do playbook de token budget do projeto irmao.

## Contexto

O agente pagava playbook, graphify e Spec Kit em todo turno. O glob de Java ainda anexava arquitetura e SOLID.

## O que foi feito

- Always-on ficou so `harness-engineering.mdc` mais o ponteiro `AGENTS.md` (2287 bytes).
- Playbook e convencoes carregam no glob `src/**/*.java`. Arquitetura e SOLID sairam do glob.
- Startup nao le sessao, grafo nem glossario. Feedforward pede Work Item, sessao mais recente e recorte.
- Hooks curtos: sessionStart, guarda de commit/push, guarda de git destrutivo, verify e session save.
- `CURRENT_WORK.md` ficou abaixo de 2500 bytes, sem URL.
- Rules longas de arquitetura, SOLID, piramide e documentacao foram reescritas sem tirar a politica.
- `docs/obsidian/` e `specs/` continuam commitados.

## Decisoes tecnicas

- [[Decisions/012-harness-token-budget]]

## Arquivos modificados

- `.cursor/rules/harness-engineering.mdc`, `ms-registration.mdc`, `architecture.mdc`, `solid-principles.mdc`
- `.cursor/hooks.json` e `.cursor/hooks/`
- `specs/harness-token-budget/prove.py`, `specs/harness-token-budget-r2/prove.py`
- `docs/obsidian/CURRENT_WORK.md`

## Proximos passos

- Verify independente numa sessao que nao implementou este harness.
