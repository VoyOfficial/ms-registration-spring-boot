---
type: session
date: 2027-01-01
workitems: [ISSUE-93]
tags: [session, bugfix, place, recommendations, review]
status: in-progress
parent_workitem: [[ISSUE-93]]
parent_session: [[2026-12-31-issue-93-recommendations-radius-fix-r1]]
---

# Session: Issue 93 — revisão independente do raio duro

## Objetivo

Revisar `fix/93-recommendations-radius` contra `develop` (`6fcf079`), em sessão que não implementou o código. Spec: `specs/93-recommendations-radius/`. Sem pull request.

## Completado

- [x] Round 1 em `1f7f606`: APPROVE 9/10. Cinco Lows (captura do bbox 10 km, DisplayName/marcadores, rename dos testes de expansão, `.dockerignore`, HEAD stale da sessão)
- [x] Round 2 em `b8d747d`: os cinco Lows fechados. Produção inalterada desde `1f7f606`
- [x] `./mvnw clean verify` verde nos dois rounds com `IT_DATASOURCE_*`: Surefire 586/0/0/0, Failsafe 60/0/0/2
- [x] IT `RecommendedPlacesRadiusHttpPostgresTest` no Postgres `voy_nearby_v2_it`, Flyway até v46
- [x] Veredito do round 2: CHANGES REQUESTED, 7/10. Blocker: evasão do gate de duplicação em `GetRecommendedPlacesRadiusTest`

## Achados

- Blocker Pass 2: `b8d747d` troca imports por FQCN e renomeia mocks só para o jscpd do range de push cair de 7,82% para 6,91%. Correção: restaurar imports/nomes do módulo e reduzir duplicação de verdade
- Low: `@DisplayName` de `rangeAboveLimitStillReturns400` descreve mal a rejeição
- Low: marcadores `// cenary` / `// action` vazios em alguns testes HTTP

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `docs/obsidian/Sessions/2027-01-01-issue-93-recommendations-radius-code-review.md` | Sessão desta revisão |
| `docs/obsidian/Work Items/Bugs/ISSUE-93.md` | Link da sessão de review |
| `docs/obsidian/CURRENT_WORK.md` | Issue 93 aponta para o CHANGES REQUESTED em `b8d747d` |

## Relacionado

- [[ISSUE-93]]
- [[Modules/place]]
- [[2026-12-31-issue-93-recommendations-radius-fix-r1]]

## Próximo passo

Desfazer o FQCN/rename de `b8d747d` e baixar a duplicação do range de push sem evasão. Sem pull request.
