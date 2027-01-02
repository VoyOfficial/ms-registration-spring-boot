---
type: session
date: 2026-12-31
workitems: [ISSUE-96]
tags: [session, place, flyway, merge]
status: in-progress
parent_workitem: [[ISSUE-96]]
parent_session: [[2026-12-31-issue-96-merge-survivor-fix]]
---

# Session: Issue 96 — V47 devolve vínculos quando o seed é o sobrevivente

## Objetivo

Fechar o review de `995c3a3`: o seed V21 tem id baixo e pode absorver um lugar real. A V47 desfazia o merge e apagava OSM/Tripadvisor movidos para o seed.

## Completado

- [x] Rehome de `place_source_link` não-teste e Tripadvisor para o filho de menor id
- [x] Identificação: seed absorvido com identidade V21, ou detentor do id de teste sem seed V21 absorvido nele
- [x] Testes de seed sobrevivente, drift e sobrevivente GOOGLE com identidade V21
- [x] Comentários `// cenary` `// action` `// validation` no caso sem merge
- [x] `./mvnw clean verify`: Surefire 585/0/0/0, Failsafe 60/0/0/2

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `V47__remove_space_adventure_canela_test_place.sql` | Rehome e regra de identificação |
| `RemoveSpaceAdventureCanelaTestPlaceMigrationTest` | Casos novos |
| `specs/96-test-record/plan.md` | Criteria 3, 4, 14, 15 |
| `specs/96-test-record/checks.md` | C3, C4, C14, C15 |

## Próximo passo

`/speckit.verify` numa sessão que não implementou. Sem comentário no PR.
