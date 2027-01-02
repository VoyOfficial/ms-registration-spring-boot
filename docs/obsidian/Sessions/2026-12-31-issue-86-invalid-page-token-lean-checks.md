---
type: session
date: 2026-12-31
workitems: [ISSUE-86]
tags: [session, bug, place, pagination, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-86]]
parent_session: [[2026-12-31-issue-86-invalid-page-token-lean-plan]]
---

# Session: Issue 86 — lean-checks independente do plano

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `specs/86-invalid-page-token/plan.md` e `checks.md` em `fix/86-invalid-page-token` @ `e987dad`. Conferir o plano contra a issue #86 e o código em `6fcf079`. Corrigir só lacunas reais de plano e checks. Sem código de produção, sem pull request.

## Links

- **Work Item**: [[ISSUE-86]]
- **Sessions Anteriores**: [[2026-12-31-issue-86-invalid-page-token-lean-plan]]
- **Módulos**: [[Modules/place]]
- **Relacionado**: [[ISSUE-68]], [[ISSUE-66]], [[ISSUE-54]]

## Completado

- [x] Issue #86 relida. Sem comentários. Sem parent.
- [x] Causa no código conferida: `decodeOffset` e `decodePagination` engolem `IllegalArgumentException` e devolvem a primeira página
- [x] Testes atuais `testGetRecommendedPlacesWithPaginationShouldHandleInvalidToken` e `mustTreatInvalidTokenAsFirstPage` ainda passam esperando a primeira página
- [x] Criteria 1–14 alinhados a C1–C14 depois dos ajustes
- [x] Sem código de produção. Sem PR.

## Gaps encontrados e corrigidos

- Token `" "` : o encoder e a busca usam `isEmpty()`; nearby/discover usam `isBlank()`. Sem `isBlank()` no decode, Criteria 4 quebrava depois que o `catch` deixasse de engolir a falha
- C3 pedia três formas inválidas nas duas rotas; o Landing da busca e o IT só citavam um token
- C4 pedia blank; o IT do Landing só citava token omitido
- C5 da busca: `nearbyPageSize` 20 e o seed V21/V22 não emitem `nextPageToken` na primeira página
- `PostgresItSupport` é package-private em `br.voy.application.controller`
- OpenAPI 400 de recomendações precisa conservar `missing`, range e pageSize
- `./mvnw clean verify` exige `IT_DATASOURCE_*`
- Gate 2 Places faltava em Criteria/checks, embora o Landing já pedisse o live IT
- Provas Failsafe sem `test-compile` não rodavam numa árvore limpa

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `specs/86-invalid-page-token/plan.md` | Fecha as lacunas de blank, seed da busca, pacote do IT, OpenAPI, Gate 2 e `IT_DATASOURCE_*` |
| `specs/86-invalid-page-token/checks.md` | C1–C14 com provas alinhadas ao Landing |
| `docs/obsidian/Sessions/2026-12-31-issue-86-invalid-page-token-lean-checks.md` | Sessão desta revisão |
| `docs/obsidian/Work Items/Bugs/ISSUE-86.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | #86 aponta para esta sessão |

## Próximos passos

- [ ] Implementação numa sessão seguinte
- [ ] `/speckit.verify` numa sessão que não implementou o código
- [ ] Sem pull request nesta etapa
