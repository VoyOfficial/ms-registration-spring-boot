---
type: session
date: 2026-12-31
workitems: [ISSUE-97]
tags: [session, bugfix, place, search, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-97]]
parent_session: [[2026-12-31-issue-97-suspicious-records-lean-plan]]
---

# Session: Issue 97 — lean-checks independente do plano

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/97-suspicious-records` em `4bf44ba`. Conferir `specs/97-suspicious-records/plan.md` e `checks.md` contra a issue #97, o código atual da busca e os gates do repositório. Corrigir só gaps reais do plano e dos checks. Sem código de produção, sem pull request.

## Completado

- [x] Issue #97 lida (sem comentários). Contrato real: query `place`/`latitude`/`longitude`, não o body `query` do texto de QA
- [x] Plano conferido contra `SearchPlacesService`, `HardExclusionPolicy`, `PlaceNameNormalizer`, `OwnBasePlaceMatcher`, Failsafe vs Surefire e `ArchitectureFitnessTest`
- [x] Gaps reais fechados em `plan.md` e `checks.md`
- [x] Nenhum arquivo em `src/` alterado

## Gaps fechados

- Provas Failsafe com `*HttpPostgresTest` não executam: Failsafe 2.22 só pega `*IT`. As provas passaram a `./mvnw test -Dtest=SearchSuspiciousRecordsHttpPostgresTest`
- `SearchPlacesProperties` em `infrastructure.config` faria o `domain` importar `infrastructure` e quebraria `ArchitectureFitnessTest`. Config ficou em `@Value` no `domain`
- `Mais avaliados` precisava pôr lugar ranqueável na frente mesmo quando o 5,0/2 está mais perto
- Recusar `saveIfAbsent` em qualquer casamento publicado impediria gravar o hit Google que vence o grupo
- Colapso por encadeamento A–B–C podia juntar A com C além de 50 m; o grupo passou a ser só contra o sobrevivente
- `googlePlaceId` do não sobrevivente precisava entrar em `shownPlaceIds` para não voltar na página seguinte
- `HardExclusionPolicy` tem de correr antes de `normalizePlace`
- C10/C13 passaram a exigir Postgres migrado para raio, página 20 e JSON da nota; H2 sozinho não fecha
- Overlap da #98 (fotos) ficou explícito

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/97-suspicious-records/plan.md` | Gaps de ranking, colapso, persistência, arquitetura e Gate 2 |
| `specs/97-suspicious-records/checks.md` | C1–C16 com provas Surefire/Postgres alinhadas |
| `docs/obsidian/Sessions/2026-12-31-issue-97-suspicious-records-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-97.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | Próximo passo da #97 |

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-67]]
- [[ISSUE-95]]
- [[ISSUE-96]]
- [[ISSUE-98]]
- [[Modules/place]]

## Próximo passo

Implementar o Landing numa sessão nova, a partir de `plan.md` e `checks.md`. Sem pull request nesta sessão.
