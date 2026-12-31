---
type: session
date: 2026-12-31
workitems: [ISSUE-98]
tags: [session, bugfix, place, photos, implement]
status: in-progress
parent_workitem: [[ISSUE-98]]
parent_session: [[2026-12-31-issue-98-missing-photos-lean-checks]]
---

# Session: Issue 98 — tasks e implementação das fotos ausentes

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/98-missing-photos` a partir de `f88ebb6`. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] `specs/98-missing-photos/tasks.md` (T001–T021)
- [x] V47 `photo_checked_at`; fill da página em recomendações e discover
- [x] Heal de `saveIfAbsent`; Details sem galeria; mock com `photo_reference`
- [x] ITs Postgres + Flyway; `./mvnw clean verify` verde (Surefire 601, Failsafe 60, 2 skipped live Google)
- [x] `SearchPlacesService` e `GetPlaceDetailsService` fora do diff

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/98-missing-photos/tasks.md` | Tasks da implementação |
| `src/main/java/br/voy/domain/service/ListPhotoFillService.java` | Fill da página atual |
| `src/main/resources/db/migration/V47__place_photo_checked_at.sql` | Cache negativo |
| `docs/changes/2026-12-31-missing-list-photos.md` | Registro da mudança |

## Relacionado

- [[ISSUE-67]]
- [[ISSUE-98]]
- [[Modules/place]]

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request neste passo.
