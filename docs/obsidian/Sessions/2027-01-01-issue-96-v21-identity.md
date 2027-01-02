---
type: session
date: 2027-01-01
workitems: [ISSUE-96]
tags: [session, place, flyway, migration]
status: in-progress
parent_workitem: [[ISSUE-96]]
parent_session: [[2027-01-01-issue-96-google-child-seed]]
---

# Session: Issue 96 — seed pela identidade da linha V21

## Objetivo

Corrigir a V47 em `fix/96-test-record` (`9958b9e`): `start_recommendation` aposentava um sobrevivente real que herdou o id de teste. Sem comentário no PR.

## Completado

- [x] Seed identificada pela identidade da linha V21, que o merge não copia para o sobrevivente
- [x] `start_recommendation` deixou de escolher a seed
- [x] Provas Postgres do patrocinado recomendado e da Fonte sem Google id
- [x] Testes anteriores da V47 seguem verdes

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `V47__remove_space_adventure_canela_test_place.sql` | Identidade V21 no lugar de `start_recommendation` |
| `RemoveSpaceAdventureCanelaTestPlaceMigrationTest` | Patrocinado e Fonte sem Google id |
| `specs/96-test-record/plan.md` | Regra e critérios C17–C18 |
| `specs/96-test-record/checks.md` | Provas novas |

## Próximo passo

Revisão da correção. Sem comentário no PR.
