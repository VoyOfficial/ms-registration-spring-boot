---
type: session
date: 2027-01-01
workitems: [ISSUE-96]
tags: [session, place, flyway, migration]
status: in-progress
parent_workitem: [[ISSUE-96]]
parent_session: [[2027-01-01-issue-96-intact-seed-only]]
---

# Session: Issue 96 — V47 só sem linha absorvida

## Objetivo

Impedir que a V47 aposente um sobrevivente com identidade V21 quando a seed derivou também as coordenadas. Branch `fix/96-test-record` em `8aac3b1`. Sem comentário no PR.

## Completado

- [x] A seed só é apagada quando está intacta e não tem linha absorvida
- [x] Com qualquer linha absorvida, a raiz permanece publicada e só o id de teste é limpo
- [x] Prova Postgres da seed derivada também nas coordenadas
- [x] Caminho limpo continua apagando a seed intacta

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `V47__remove_space_adventure_canela_test_place.sql` | Apaga só a seed intacta sem filho absorvido |
| `RemoveSpaceAdventureCanelaTestPlaceMigrationTest` | Caminho limpo e seed derivada nas coordenadas |
| `RemoveSpaceAdventureCanelaTestPlaceMigrationTest` | Casos com linha absorvida deixam a raiz publicada |
| `specs/96-test-record/plan.md` | Regra final |
| `specs/96-test-record/checks.md` | Prova C22 |

## Próximo passo

Revisão da correção. Sem comentário no PR.
