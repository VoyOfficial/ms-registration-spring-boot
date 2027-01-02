---
type: session
date: 2026-12-31
workitems: [ISSUE-85]
tags: [session, bug, recommendations, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-85]]
parent_session: none
---

# Session: Issue 85 — lean-plan faixa de latitude em recomendações

## Objetivo

Rodar `/speckit.lean-plan` para a #85 em `fix/85-latitude-validation` a partir de `develop` @`6fcf079`. Só o plano e os checks pedidos na rodada autônoma. Sem código de produção, sem pull request.

## Completado

- [x] Issue #85 lida (sem comentários). QA 31/12/2026, produção, `develop` @`6fcf079`
- [x] Work Item `ISSUE-85` criado; não havia sessão anterior desta issue; parent nenhum
- [x] `specs/85-latitude-validation/plan.md` com Problem, Flow, Impact, Relations, Surface, Landing, Criteria e decisões A–I
- [x] `specs/85-latitude-validation/checks.md` C1–C10
- [x] Irmãs #86/#87/#90/#93 isoladas: service de recomendações fora do Landing

## Decisões adotadas

- A: validar no controller/request; service intocado
- B: 400 + `DefaultResponse`
- C: só `/recommendations`
- D: latitude e longitude; `NaN` e infinito recusados
- E: duas chaves i18n em português; latitude primeiro se as duas falham
- F: advice próprio, `ExceptionHandlerAdvice` intocado
- G: `(0, 0)` continua faixa válida
- H: nenhuma migration
- I: IT contra Postgres Flyway

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/85-latitude-validation/plan.md` | Plano lean da #85 |
| `specs/85-latitude-validation/checks.md` | Checks C1–C10 |
| `docs/obsidian/Sessions/2026-12-31-issue-85-latitude-validation-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-85.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #85 entra em Active |

## Relacionado

- [[ISSUE-66]]
- [[Modules/place]]

## Próximo passo

Implementação numa sessão seguinte, seguindo o plano e os checks. Sem pull request nesta sessão.
