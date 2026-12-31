---
type: session
date: 2026-12-31
workitems: [ISSUE-91]
tags: [session, place, implement]
status: in-progress
parent_workitem: [[ISSUE-91]]
parent_session: [[2026-12-31-issue-91-place-name-length-lean-checks]]
---

# Session: Issue 91 — tasks e implementação do overflow de nome

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/91-place-name-length` a partir de `7523125`. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] Branch atualizada com `git pull --ff-only` até `7523125`
- [x] `specs/91-place-name-length/tasks.md` T001–T018
- [x] V47, persistência, matcher, `PlaceModel.googleTypes` TEXT
- [x] `PlaceGoogleTextLengthIT` e testes V2/curadoria
- [x] `./mvnw clean verify` com `IT_DATASOURCE_*`: Surefire 577/0/0/0, Failsafe 68/0/0/2

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/main/resources/db/migration/V47__widen_place_google_text.sql` | Alarga texto Google de `place` |
| `PlaceRowDefaults`, `PlacePersistService`, `PlaceRegistryService`, `OwnBasePlaceMatcher`, `PlaceModel` | Tetos 255, match histórico de 50, `google_types` TEXT |
| `PlaceGoogleTextLengthIT` | Provas C1–C6, C9, C10, C13 no Postgres migrado |
| Testes V2, curadoria, `AuthAcceptance` | Contrato novo e Flyway 47 |
| `docs/changes/2026-12-31-place-name-length.md` | Registro da mudança |

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
