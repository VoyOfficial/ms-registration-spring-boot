---
type: session
date: 2026-12-31
workitems: [ISSUE-96]
tags: [session, place, flyway, merge]
status: in-progress
parent_workitem: [[ISSUE-96]]
parent_session: [[2026-12-31-issue-96-implement]]
---

# Session: Issue 96 — V47 não apaga sobrevivente que herdou o id de teste

## Objetivo

Corrigir perda de dado em `V47`: o DELETE pelo `google_place_id` atual apagava o lugar real quando o merge moveu `ChIJSpaceAdvCanelaTest01` para o sobrevivente.

## Completado

- [x] V47 identifica o seed V21 por nome, endereço, cidade, coordenadas e `origin = GOOGLE`
- [x] Sobrevivente real permanece; `google_place_id` de teste e o vínculo GOOGLE desse id são limpos
- [x] Teste Postgres do merge e caso sem merge
- [x] `./mvnw clean verify`: Surefire 582/0/0/0, Failsafe 60/0/0/2

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `V47__remove_space_adventure_canela_test_place.sql` | Identifica o seed V21, não o detentor atual do id |
| `RemoveSpaceAdventureCanelaTestPlaceMigrationTest` | Caso de merge |
| `specs/96-test-record/plan.md` | Criteria 3, 4 e 13 |
| `specs/96-test-record/checks.md` | C3, C4 e C13 |

## Próximo passo

`/speckit.verify` numa sessão que não implementou. Sem comentário no PR.
