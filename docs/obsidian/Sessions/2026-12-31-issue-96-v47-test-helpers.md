---
type: session
date: 2026-12-31
workitems: [ISSUE-96]
tags: [session, place, flyway, test]
status: in-progress
parent_workitem: [[ISSUE-96]]
parent_session: [[2026-12-31-issue-96-seed-survivor-rehome]]
---

# Session: Issue 96 — helpers compartilhados nos testes V47

## Objetivo

Registrar `064f50ed` em `fix/96-test-record`: o setup de merge dos testes de migration V47 ficou duplicado. Sem `/speckit.verify`. Sem comentário no PR.

## Completado

- [x] `insertPhoto` e `moveTestIdOntoSurvivor` nos casos de sobrevivente real e identidade V21
- [x] `mergedIntoWhere` para leitura de `merged_into_id` por id ou `google_place_id`
- [x] Revisão de segurança em PR #103 em `064f50ed`: sem achados
- [x] Gate jscpd do push: 0% de duplicação no arquivo de teste
- [x] Sessão e `CURRENT_WORK.md` atualizados depois do commit `064f50e`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `RemoveSpaceAdventureCanelaTestPlaceMigrationTest` | Helpers de foto, merge e `merged_into_id` |
| `docs/obsidian/Sessions/2026-12-31-issue-96-v47-test-helpers.md` | Sessão deste registro |
| `docs/obsidian/Work Items/Bugs/ISSUE-96.md` | Link desta sessão |
| `docs/obsidian/CURRENT_WORK.md` | Issue 96 aponta para esta sessão |

## Próximo passo

`/speckit.verify` numa sessão que não implementou. Sem comentário no PR.
