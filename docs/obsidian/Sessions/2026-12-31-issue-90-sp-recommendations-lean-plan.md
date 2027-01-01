---
type: session
date: 2026-12-31
workitems: [ISSUE-90]
tags: [session, bug, place, recommendations, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-90]]
parent_session: none
---

# Session: Issue 90 — lean-plan recomendações vazias em São Paulo

## Objetivo

Rodar `/speckit.lean-plan` para a #90 em `fix/90-sp-recommendations` a partir de `develop` @ `6fcf079`. Plano e checks. Sem código de produção, sem `/speckit.implement`, sem pull request.

## Completado

- [x] Issue #90 lida (sem comentários). QA 31/12/2026 contra produção Render, `develop` @ `6fcf079`
- [x] Spec `specs/67-v2-nearby-local-first/` e contrato de `GET /v1/places/recommendations` conferidos
- [x] Diagnóstico: 404 é o contrato (sem patrocinado ativo em SP). O bug é a latência do caminho vazio (1–2,6 s)
- [x] Reprodução local: Gramado 200; SP 404; com 150 orgânicos + fotos o 404 local sobe para ~330–430 ms; SQL da caixa ~0,085 ms
- [x] Logs Render da janela de QA: chamadas SP com intervalos 1,5–3,1 s; nearby SP já tinha 17–52 lugares Google orgânicos
- [x] `specs/90-sp-recommendations/plan.md` e `checks.md` (C1–C13). Decisões A–G adotadas
- [x] Commit `ca29ab4` e push de `fix/90-sp-recommendations`. Sem PR
- [x] Work Item `ISSUE-90` criado; não havia sessão anterior desta issue
- [x] Depois do plano, outra sessão rodou lean-checks independentes (`53ed99f`, `8b03bf2`) e fechou gaps no plano e nos checks

## Diagnóstico curto

`findActiveRecommendedPlaces` expande 10→50 km (9 caixas). Cada volta usa `findPlacesWithinBoundingBox`, que carrega todo lugar publicado e a foto principal, e o Java descarta orgânico. SP não tem patrocínio; o 404 está certo e lento.

## Decisões acordadas

- A: manter 404 `não encontrado`
- B: caminho vazio lê uma vez no teto de expansão; com patrocinado, o loop atual permanece
- C: candidatos sem foto; hidratar só a página 200
- D: sem migration; V1–V46 intactas
- E: teto do probe = teto do loop vigente; #93 continua dona do `range`
- F: prova por IT Postgres+Flyway e uma leitura no vazio; sem SLA Render no CI
- G: não semear patrocínio em São Paulo

## Overlap

#85, #86, #87 e #93 também tocam `GetRecommendedPlacesService`. Esta branch não implementa essas issues. Diff futuro mínimo no loop 136–163.

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `specs/90-sp-recommendations/plan.md` | Plano lean da #90 |
| `specs/90-sp-recommendations/checks.md` | C1–C13 |
| `docs/obsidian/Sessions/2026-12-31-issue-90-sp-recommendations-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-90.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #90 entra em Active |

## Relacionado

- [[ISSUE-67]]
- [[ISSUE-93]]
- [[2026-12-31-issue-90-lean-checks]]
- [[Modules/place]]
- [[Decisions/001-recommended-places-stay-in-domain]]

## Próximo passo

Implementar o Landing numa sessão nova, a partir do plano e dos checks já conferidos. Sem pull request.
