---
type: session
date: 2027-01-01
workitems: [ISSUE-96]
tags: [session, place, flyway, migration]
status: in-progress
parent_workitem: [[ISSUE-96]]
parent_session: [[2026-12-31-issue-96-conservative-v47]]
---

# Session: Issue 96 — seed com filho GOOGLE sem id

## Objetivo

Corrigir a V47 em `fix/96-test-record` (`2ffca70`) para reconhecer a seed quando um filho absorvido tem `origin = GOOGLE` e `google_place_id` vazio. Sem comentário no PR.

## Completado

- [x] A raiz GOOGLE que segura o id de teste e ainda tem `start_recommendation` da V21 é a seed, mesmo com filho GOOGLE sem id
- [x] Se o detentor do id é outra linha, a seed absorvida só entra quando é única
- [x] Filho real solto; seed aposentada; Space Adventure Canela fora das listas publicadas
- [x] Teste renomeado para `v47HidesSeedSurvivorWithoutMovingChildLinks`
- [x] Prova Postgres `v47HidesSeedWithGoogleChildMissingGoogleId`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `V47__remove_space_adventure_canela_test_place.sql` | Raiz detentora do id de teste volta a ser a seed |
| `RemoveSpaceAdventureCanelaTestPlaceMigrationTest` | Filho GOOGLE sem id e rename do teste de seed sobrevivente |
| `specs/96-test-record/plan.md` | Regra da raiz detentora |
| `specs/96-test-record/checks.md` | Prova C14 |

## Próximo passo

Revisão da correção. Sem comentário no PR.
