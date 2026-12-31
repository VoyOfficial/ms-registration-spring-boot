---
type: session
date: 2026-12-31
workitems: [ISSUE-94]
tags: [session, bug, place, search, pagination, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-94]]
parent_session: [[2026-12-31-issue-94-search-pagination-order-fix-r1]]
---

# Session: Issue 94 — lean-checks depois da implementação

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/94-search-pagination-order` depois da implementação em `0f870d0`. Conferir plano, checks, tasks e código. Cada critério precisa de prova que falhe se o comportamento sumir. Sem pull request.

## Completado

- [x] HEAD inicial `0f870d0`; durante a conferência entrou o fix `c245156`
- [x] C1–C16 conferidos contra o plano, `checks.md`, `tasks.md` e o código
- [x] Provas de C2, C3, C10 e C15 reforçadas: reorder do snapshot, Google na página seguinte para rating/comentários, vínculo do token e evict do snapshot mais antigo
- [x] C6 passou a apontar `mustSkipGoogleWhenDbFillsPage` depois que o wrapper `mustNotCallGoogleWhenLocalPageFills` saiu no fix
- [x] Rebase em `c245156`; `./mvnw clean verify` verde: Surefire 595, Failsafe 69 (2 skipped)
- [x] Places live IT verde (`PlacesApiClientIT`)
- [x] Commit `bd458c1` em `fix/94-search-pagination-order`

## Gaps fechados

- Continuação ainda passava se `findPlacesByIds` ditasse a ordem no lugar do snapshot
- `Mais avaliados` e `Mais comentados` só eram provados com página local cheia, sem Google
- Vínculo do token só era recusado quando `place` mudava
- Teto do snapshot só conferia a contagem, sem exigir o evict do mais antigo
- C6 citava um teste removido no fix round 1

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `specs/94-search-pagination-order/checks.md` | Provas de C2, C3, C6 e C10 |
| `src/test/java/br/voy/domain/service/SearchPlacesServiceTest.java` | Reorder, rating/comentários com Google, vínculo |
| `src/test/java/br/voy/application/controller/SearchPlacesPaginationIT.java` | Ordem do snapshot no Postgres e evict do mais antigo |
| `docs/obsidian/Sessions/2026-12-31-issue-94-search-pagination-order-lean-checks-after-implement.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-94.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | Próximo passo da #94 |

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
