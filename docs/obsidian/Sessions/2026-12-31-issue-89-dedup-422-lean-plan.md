---
type: session
date: 2026-12-31
workitems: [ISSUE-89]
tags: [session, bugfix, dedup, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-89]]
parent_session: none
---

# Session: Issue 89 — lean-plan dedup resolve 422

## Objetivo

Rodar `/speckit.lean-plan` para a GitHub #89 em `fix/89-dedup-422` a partir de `develop` @`6fcf079`. Só o plano e os checks. Sem código de produção, sem `/speckit.implement`, sem pull request.

## Completado

- [x] Issue #89 lida (sem comentários). QA de 31/12/2026 contra produção: `POST /v1/admin/places/dedup/{id}/resolve` com `{}` devolve 400; as outras rotas de autenticação/curadoria devolvem 422
- [x] Causa conferida: `ExceptionHandlerAdvice.usesUnprocessableValidation` não reconhece o path de resolve. O mapping Tripadvisor já cai no prefixo `/v1/curators/places/`
- [x] `specs/89-dedup-422/plan.md` com Problem, Flow, Impact, Relations, Surface, Landing, Criteria e decisões A–F adotadas
- [x] `specs/89-dedup-422/checks.md` com C1–C11 para `/speckit.verify`
- [x] Commit `9d242d7` e push de `fix/89-dedup-422`
- [x] Work Item local da GitHub #89 deste repositório criado em `Bugs/`; `Tasks/ISSUE-89.md` continua sendo a issue do app (`voy-app-react-native#89`)

## Decisões técnicas

- A: só o path de resolve do dedup passa de 400 para 422
- B: prefixo `/v1/admin/places/dedup/` e sufixo `/resolve`, inclusive com context-path `/api/registration`
- C: mapping Tripadvisor permanece no prefixo de curadoria
- D: auth antes da validação fica na #88; overlap só em `ExceptionHandlerAdvice`
- E: nenhuma migration; V1–V46 intactas
- F: prova HTTP no Postgres Flyway (`NearbyV2AdminHttpPostgresTest`) mais controller e OpenAPI

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/89-dedup-422/plan.md` | Plano lean da #89 |
| `specs/89-dedup-422/checks.md` | Checks C1–C11 |
| `docs/obsidian/Sessions/2026-12-31-issue-89-dedup-422-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-89.md` | Work Item da GitHub #89 deste repositório |
| `docs/obsidian/CURRENT_WORK.md` | #89 entra em Active |

## Relacionado

- [[ISSUE-89]]
- [[Modules/place]]
- GitHub #88 (auth antes da validação; mesmo advice)

## Próximo passo

Implementação numa sessão nova, seguindo `specs/89-dedup-422/plan.md` e `checks.md`. Sem pull request nesta sessão de plano.
