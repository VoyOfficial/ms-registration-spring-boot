---
type: session
date: 2026-12-31
workitems: [ISSUE-96]
tags: [session, place, recommendations, flyway, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-96]]
parent_session: [[2026-12-31-issue-96-lean-plan]]
---

# Session: Issue 96 — lean-checks do plano do registro de teste

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/96-test-record` em `b596124`. Conferir o plano contra o código e os gates. Fechar gaps em `plan.md` e `checks.md`. Sem código de produção, sem pull request.

## Completado

- [x] Issue #96 e overlap #84 lidos; V21 linha 93 e V22 linha 24 conferidos
- [x] FKs sem cascade conferidas: `place_source_link`, `place_curation`, `place_dedup_candidate`, `place_tripadvisor_mapping`, `merged_into_id`
- [x] Nearby/discover sem filtro de `status`; `pageFrozen` ignora id ausente
- [x] Gaps de prova, guard, sequência Flyway e overlap #84 fechados no plano e nos checks
- [x] Nenhum arquivo em `src/` alterado

## Gaps fechados

- Guard lia qualquer literal `Test` e quebraria a própria migration de `DELETE`
- Provas C3–C5 apontavam Failsafe para classe `*Test`, que o Failsafe não executa
- C4 pedia filhos depois do migrate completo, quando a linha já teria sido apagada
- Idempotência media só o histórico Flyway, sem reexecutar o SQL
- C5/C6 aceitavam SQL ou inspeção no lugar do HTTP em Postgres migrado
- C2 diffava só quatro arquivos de V1–V46
- Criteria pinava Postgres 18 sem o repositório pinar essa versão
- Overlap #84 não dizia que testes de detalhe com o id sintético só valem enquanto a linha existir

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/96-test-record/plan.md` | Landing, Criteria e overlap #84 fechados |
| `specs/96-test-record/checks.md` | Provas C1–C12 alinhadas ao plano |
| `docs/obsidian/Sessions/2026-12-31-issue-96-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-96.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | Próximo passo da #96 |

## Próximo passo

Implementar o Landing numa sessão nova. `/speckit.verify` numa sessão que não implementou o código. Sem pull request.
