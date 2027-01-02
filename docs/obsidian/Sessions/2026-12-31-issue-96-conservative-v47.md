---
type: session
date: 2026-12-31
workitems: [ISSUE-96]
tags: [session, place, flyway, migration]
status: in-progress
parent_workitem: [[ISSUE-96]]
parent_session: [[2026-12-31-issue-96-v47-test-helpers]]
---

# Session: Issue 96 — V47 conservadora no grafo de merge

## Objetivo

Corrigir a V47 em `fix/96-test-record` para não apagar nem reatribuir lugar real em cadeia, vários filhos ou seed absorvida com campos alterados. Sem comentário no PR.

## Completado

- [x] Seed identificada pelo id de teste e pela árvore `merged_into_id`, sem nome ou endereço
- [x] Seed só é apagada quando ainda segura o id de teste, não está absorvida, não tem filho e não tem vínculo real
- [x] Nos casos ambíguos a seed é aposentada; filhos diretos da seed raiz são soltos, sem mover OSM nem Tripadvisor
- [x] Provas Flyway Postgres das cadeias, dois filhos, mapping da seed, seed fundida com o id e seed absorvida com drift

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `V47__remove_space_adventure_canela_test_place.sql` | Regra conservadora da árvore de merge |
| `RemoveSpaceAdventureCanelaTestPlaceMigrationTest` | Casos de cadeia, filhos e seed absorvida |
| `specs/96-test-record/plan.md` | Regra e critérios C3, C4, C14–C16 |
| `specs/96-test-record/checks.md` | Provas dos critérios novos |

## Próximo passo

Revisão da correção. Sem comentário no PR.
