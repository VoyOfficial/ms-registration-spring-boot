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

Impedir que a V47 aposente um sobrevivente com identidade V21 quando a seed derivou também as coordenadas. Branch `fix/96-test-record`, HEAD `91eee7e`. Sem comentário no PR.

## Completado

- [x] A seed só é apagada quando está intacta e não tem linha absorvida (`26ff04b`)
- [x] Com qualquer linha absorvida, a raiz permanece publicada e só o id de teste é limpo
- [x] Prova Postgres da seed derivada também nas coordenadas
- [x] Caminho limpo continua apagando a seed intacta
- [x] Provas reunidas em `RemoveSpaceAdventureCanelaTestPlaceMigrationTest`, abaixo de 1000 linhas (`25081ab`)
- [x] Setup de sobrevivente compartilhado para o gate jscpd (`91eee7e`)
- [x] `./mvnw clean verify` com `IT_DATASOURCE_*`: Surefire 598/0/0/0, Failsafe 60/0/0/2

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `V47__remove_space_adventure_canela_test_place.sql` | Apaga só a seed intacta sem filho absorvido |
| `RemoveSpaceAdventureCanelaTestPlaceMigrationTest` | Caminho limpo, seed derivada nas coordenadas e casos com linha absorvida |
| `specs/96-test-record/plan.md` | Regra final |
| `specs/96-test-record/checks.md` | Prova C22 |
| `docs/obsidian/CURRENT_WORK.md` | Issue 96 aponta para esta sessão |

## Próximo passo

A revisão independente em `91eee7e` registrou APPROVE 8/10. Sem comentário no PR. Sem merge.
