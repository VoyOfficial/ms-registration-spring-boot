---
type: session
date: 2026-12-31
workitems: [ISSUE-95]
tags: [session, place, dedup, implement]
status: in-progress
parent_workitem: [[ISSUE-95]]
parent_session: [[2026-12-31-issue-95-lean-checks]]
---

# Session: Issue 95 — tasks e implementação

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/95-duplicate-places` a partir de `80c0b72`. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] `specs/95-duplicate-places/tasks.md`
- [x] Regra genérica de endereço (porta, CEP ignorado, tokens de rua, complemento)
- [x] Matcher publicado inclusive `GOOGLE`; upsert preserva nome; busca oculta absorvido
- [x] Cura assíncrona após ready, só pares da regra de endereço
- [x] `DuplicatePlacesDedupIT` no Postgres Flyway
- [x] Commit `b864596` — `./mvnw clean verify` verde: Surefire 597/0/0/0, Failsafe 68/0/0/2

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/95-duplicate-places/tasks.md` | Tasks da implementação |
| `src/main/java/br/voy/domain/service/PlaceAddressNormalizer.java` | Normalização de endereço |
| `src/main/java/br/voy/domain/service/AddressDedupRule.java` | Regra de endereço + tipos |
| `src/main/java/br/voy/domain/service/PublishedPlaceAddressMatcher.java` | Matcher publicado, inclusive GOOGLE |
| `src/main/java/br/voy/domain/service/EntityResolutionService.java` | Score efetivo, resolveIncoming, heal |
| `src/main/java/br/voy/domain/service/PlacePersistService.java` | findExisting por endereço |
| `src/main/java/br/voy/domain/service/CurationService.java` | Casamento por endereço |
| `src/main/java/br/voy/infrastructure/config/DedupHealOnStartup.java` | Cura após ready |
| `src/main/java/br/voy/infrastructure/repository/jpa/PlaceJpaRepository.java` | Busca sem absorvido |
| `src/test/java/br/voy/application/controller/DuplicatePlacesDedupIT.java` | IT Postgres |

## Próximo passo

Revisão independente de `b864596`. Sem pull request.
