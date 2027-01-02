---
type: session
date: 2027-01-01
workitems: [ISSUE-96]
tags: [session, place, flyway, migration]
status: in-progress
parent_workitem: [[ISSUE-96]]
parent_session: [[2027-01-01-issue-96-v21-identity]]
---

# Session: Issue 96 — V47 só na seed intacta

## Objetivo

Tirar da V47 os fallbacks que aposentavam ou apagavam outra linha quando a identidade V21 já não batia. Branch `fix/96-test-record` em `cd32094`. Sem comentário no PR.

## Completado

- [x] Só a seed intacta, com identidade V21 única na árvore, é apagada ou aposentada
- [x] Fallbacks de filho, candidato único e detentor sem filhos removidos
- [x] Sobrevivente com identidade V21 que absorveu seed derivada continua publicado
- [x] Provas Postgres dos três casos novos e ajuste dos testes que dependiam dos fallbacks

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `V47__remove_space_adventure_canela_test_place.sql` | Regra só da seed intacta |
| `RemoveSpaceAdventureCanelaTestPlaceMigrationTest` | Casos derivados e detentor real |
| `specs/96-test-record/plan.md` | Regra final |
| `specs/96-test-record/checks.md` | Provas C19–C21 |

## Próximo passo

Revisão da correção. Sem comentário no PR.
