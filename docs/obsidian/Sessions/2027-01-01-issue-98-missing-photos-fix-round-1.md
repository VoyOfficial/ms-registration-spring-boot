---
type: session
date: 2027-01-01
workitems: [ISSUE-98]
tags: [session, bugfix, place, photos, review]
status: in-progress
parent_workitem: [[ISSUE-98]]
parent_session: [[2026-12-31-issue-98-missing-photos-implement]]
---

# Session: Issue 98 — correções da rodada 1

## Objetivo

Fechar a rodada 1 de `fix/98-missing-photos` a partir de `62c4eb2`: carimbo só em falta confirmada, provas de C3/C8/C9, um pool de foto e um caminho em `pageFrozen`. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] Timeout e IO da Photo de lista sobem; `photo_checked_at` só em Details sem referência ou Photo sem bytes
- [x] `GoogleFallbackService.attachPhotos` usa `ListPhotoFillService`; pool `fallback-photo` removido
- [x] Discover exige o fill e preenche a página atual uma vez
- [x] ITs Postgres: C3 página 2, C8 Details/Photo/timeout em recomendações e discover, C9 quota em recomendações
- [x] Landing cita `AuthAcceptance` e a Photo de lista em `GooglePlacesAdapter` / `PlacesApiClient`
- [x] Helpers nos ITs para o gate jscpd do range (5,5%)
- [x] `./mvnw clean verify` verde: Surefire 613/0/0/0, Failsafe 60/0/0/2
- [x] Push normal para `origin/fix/98-missing-photos` em `82cf5c3`

## Decisões

- `fetchListPhoto` lança `ListPhotoFetchException` em timeout ou IO; `null` da Photo não carimba.
- Um único pool `list-photo-fill`; o discover não chama mais `attachPhotos` em paralelo ao fill.
- Testes de timeout ficam por último (`@Order(Integer.MAX_VALUE)`): o fill em background do timeout ocupava o pool de 2 threads e fazia o GET seguinte perder a foto.

## Commits

- `909bea7` fix(place/photos): stamp photo_checked_at only after a confirmed empty photo
- `ceef7b9` refactor(place/photos): share list photo fill and drop the extra pool
- `7f7af53` test(place/photos): prove C3 C8 C9 and list photo timeout
- `413d73c` docs(specs/98-missing-photos): record round 1 landing and C8 proofs
- `82cf5c3` test(place/photos): extract helpers so the push range stays under duplication

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `src/main/java/br/voy/domain/service/ListPhotoFillService.java` | Não carimba falha transitória |
| `src/main/java/br/voy/infrastructure/agents/PlacesApiClient.java` | `fetchListPhoto` lança em IO |
| `src/main/java/br/voy/domain/exception/googlePlaces/ListPhotoFetchException.java` | Falha transitória da Photo |
| `src/main/java/br/voy/domain/service/GoogleFallbackService.java` | Delega foto ao fill |
| `src/main/java/br/voy/domain/service/DiscoverPlacesService.java` | Fill obrigatório da página |
| `src/test/java/br/voy/application/controller/MissingListPhotosHttpPostgresTest.java` | Provas C3, C8, C9 |
| `src/test/java/br/voy/application/controller/MissingListPhotosDiscoverHttpPostgresTest.java` | Provas C8 no discover |
| `specs/98-missing-photos/plan.md` | Landing com AuthAcceptance e Photo de lista |
| `specs/98-missing-photos/checks.md` | Provas C8 e C9 |
| `docs/changes/2026-12-31-missing-list-photos.md` | Carimbo só em falta confirmada |

## Relacionado

- [[ISSUE-67]]
- [[ISSUE-98]]
- [[Modules/place]]

## Próximo passo

Verify independente PASS em [[2027-01-01-issue-98-missing-photos-verify]]. Sem pull request neste passo.
