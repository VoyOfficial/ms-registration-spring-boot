---
type: session
date: 2026-12-31
workitems: [ISSUE-87]
tags: [session, bugfix, place, recommendations, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-87]]
parent_session: none
---

# Session: Issue 87 — lean-plan pageSize e range em recomendações

## Objetivo

Rodar `/speckit.lean-plan` para a #87 em `fix/87-pagesize-range-validation` a partir de `develop` @ `6fcf079`. Só o plano e os checks. Sem código de produção, sem pull request.

## Completado

- [x] Issue #87 lida (sem comentários). QA de 31/12/2026: `pageSize=0`, `pageSize=-5` e `range=-1` devolvem 200 com o padrão
- [x] Irmãs #80–#99 lidas. #85, #86, #90 e #93 também tocam `GetRecommendedPlacesService`
- [x] `specs/87-pagesize-range-validation/plan.md` com Problem, Flow, Impact, Relations, Surface, Landing, Criteria e decisões D1–D8
- [x] `specs/87-pagesize-range-validation/checks.md` com C1–C10 para `/speckit.verify`
- [x] Commit `bb42793` e push de `fix/87-pagesize-range-validation`
- [x] Work Item `ISSUE-87` criado; não havia sessão anterior desta issue

## Decisões acordadas

- D1: validar só na camada de request (`@Validated` + `@Min` / `@DecimalMin`)
- D2: anotar os `@RequestParam` existentes; sem DTO novo
- D3: manter 400 + `DefaultResponse`
- D4: chaves novas `error.places.recommendation.page.size.invalid` e `error.places.recommendation.range.invalid`
- D5: aceitar `range=0`
- D6: teto máximo de `pageSize` continua no serviço
- D7: `ConstraintViolationException` vira 400 `DefaultResponse`
- D8: serviço e `GetRecommendedPlacesServiceTest` intactos

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/87-pagesize-range-validation/plan.md` | Plano lean da #87 |
| `specs/87-pagesize-range-validation/checks.md` | Checks C1–C10 |
| `docs/obsidian/Sessions/2026-12-31-issue-87-pagesize-range-validation-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-87.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #87 entra em Active |

## Relacionado

- [[ISSUE-85]]
- [[ISSUE-86]]
- [[ISSUE-90]]
- [[ISSUE-93]]
- [[Modules/place]]

## Próximo passo

Implementação numa sessão nova: ler o plano e `checks.md`, aplicar o Landing, provar C1–C10. Sem pull request.
