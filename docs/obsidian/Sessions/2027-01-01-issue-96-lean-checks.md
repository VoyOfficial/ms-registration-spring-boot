---
type: session
date: 2027-01-01
workitems: [ISSUE-96]
tags: [session, place, flyway, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-96]]
parent_session: [[2027-01-01-issue-96-code-review-r7]]
---

# Session: Issue 96 — lean-checks C13–C15 da regra conservadora

## Objetivo

Rodar `/speckit.lean-checks` novo em `fix/96-test-record` a partir de `91eee7ee`. Alinhar plano, checks, tasks e Landing à regra aprovada pelo Marlon. Sem PR, sem merge, sem comentário no GitHub.

## Completado

- [x] V47 confere: só apaga a seed intacta, não absorvida, com identidade V21 completa e sem linha absorvida
- [x] C13, C14 e C15 reescritos: com linha absorvida a seed fica PUBLISHED; só o id e o vínculo de teste somem
- [x] Plano, Landing e tasks ligados a C13–C15 descrevem o mesmo trade-off
- [x] Testes `Hides` renomeados para `KeepsPublished`; asserções e SQL intactos
- [x] `./mvnw clean verify` verde

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/96-test-record/plan.md` | Criteria, Landing e Flow alinhados à V47 |
| `specs/96-test-record/checks.md` | C13–C15 e provas com os nomes novos |
| `specs/96-test-record/tasks.md` | T003, T004 e meta de US1 |
| `RemoveSpaceAdventureCanelaTestPlaceMigrationTest` | Só rename de três métodos e DisplayName |
| `docs/obsidian/Sessions/2027-01-01-issue-96-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-96.md` | Link da sessão |
| `docs/obsidian/CURRENT_WORK.md` | Próximo passo da #96 |

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
