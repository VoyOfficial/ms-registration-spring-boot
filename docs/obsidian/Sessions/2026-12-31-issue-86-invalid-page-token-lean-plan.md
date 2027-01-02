---
type: session
date: 2026-12-31
workitems: [ISSUE-86]
tags: [session, bug, place, pagination, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-86]]
parent_session: none
---

# Session: Issue 86 — lean-plan token de paginação inválido

## Objetivo

Rodar `/speckit.lean-plan` para a #86 em `fix/86-invalid-page-token` a partir de `develop` @ `6fcf079`. Só o plano e os checks. Sem código de produção, sem `/speckit.tasks`, sem `/speckit.implement`, sem pull request.

## Links

- **Work Item**: [[ISSUE-86]]
- **Sessions Anteriores**: none
- **Módulos**: [[Modules/place]]
- **Relacionado**: [[ISSUE-68]], [[ISSUE-66]], [[ISSUE-54]]

## Completado

- [x] Issue #86 lida (QA 31/12/2026, produção, `develop` @ `6fcf079`). Sem comentários. Sem parent.
- [x] Work Item `ISSUE-86` não existia; sessão anterior da issue não existia
- [x] Reuso: `InvalidPaginationTokenException`, `InvalidPaginationTokenAdvice`, `error.places.pagination.token.invalid`, `PaginationTokenEncoder.decode`
- [x] `specs/86-invalid-page-token/plan.md` com Problem, Flow, Impact, Relations, Surface, Landing, Criteria e decisões A–F
- [x] `specs/86-invalid-page-token/checks.md` com C1–C13
- [x] Commit `2185820` e push de `fix/86-invalid-page-token`

## Decisões técnicas

- A: token inválido em recomendações e busca responde **400** + `DefaultResponse`, igual ao nearby
- B: a busca continua lendo `nextPageToken` só da query
- C: inválido é o que o encoder já rejeita; sem vínculo à busca e sem expiração
- D: token omitido ou em branco continua primeira página
- E: testes novos em classe própria e IT Postgres/Flyway; não crescer arquivo acima de 1000 linhas
- F: sem migration; V1–V46 intactas

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `specs/86-invalid-page-token/plan.md` | Plano lean da #86 |
| `specs/86-invalid-page-token/checks.md` | Checks C1–C13 para `/speckit.verify` |
| `docs/obsidian/Sessions/2026-12-31-issue-86-invalid-page-token-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-86.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #86 entra em Active |

## Próximos passos

- [ ] Revisão humana de `specs/86-invalid-page-token/plan.md`
- [ ] `/speckit.lean-checks` numa sessão nova
- [ ] Implementação numa sessão seguinte; overlap com #85, #87, #90, #93 (`GetRecommendedPlacesService`) e #94 (`SearchPlacesService`)
- [ ] Sem pull request nesta etapa
