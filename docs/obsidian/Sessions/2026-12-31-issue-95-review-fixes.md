---
type: session
date: 2026-12-31
workitems: [ISSUE-95]
tags: [session, place, dedup, review]
status: in-progress
parent_workitem: [[ISSUE-95]]
parent_session: [[2026-12-31-issue-95-implement]]
---

# Session: Issue 95 — correções da revisão round 1

## Objetivo

Corrigir os achados da revisão independente de `b864596` em `fix/95-duplicate-places`. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] Tokens de rua só antes da porta; cidade, UF e bairro não geram overlap
- [x] Porta vem do número depois da vírgula; `Rua 7 de Setembro` e `Rua 15 de Novembro` cobertos
- [x] Semente V21 sem categoria/`google_types` funde com gêmeo Google só de tipos genéricos
- [x] Nome gravado só permanece no casamento por endereço; `google_place_id` atualiza o nome
- [x] `resolveIncoming` para quando o incoming sobrevive à fusão por endereço
- [x] Busca do IT exige HTTP 200; cura exercita `onReady` e o caminho assíncrono
- [x] Heal usa `taskExecutor`; `PublishedPlaceFinder` unifica nome-depois-endereço
- [x] Commit `d87fab9` — `./mvnw clean verify` verde: Surefire 601/0/0/0, Failsafe 69/0/0/2

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/main/java/br/voy/domain/service/PlaceAddressNormalizer.java` | Porta e tokens de rua |
| `src/main/java/br/voy/domain/service/AddressDedupRule.java` | Semente em branco + tipos genéricos |
| `src/main/java/br/voy/domain/service/PublishedPlaceFinder.java` | Fallback compartilhado |
| `src/main/java/br/voy/domain/service/PlacePersistService.java` | Nome no match por Google id |
| `src/main/java/br/voy/domain/service/CurationService.java` | Usa `PublishedPlaceFinder` |
| `src/main/java/br/voy/domain/service/EntityResolutionService.java` | Para o loop se o incoming sobrevive |
| `src/main/java/br/voy/infrastructure/config/DedupHealOnStartup.java` | `taskExecutor` |
| `src/test/java/br/voy/application/controller/DuplicatePlacesDedupIT.java` | Busca 200, V21, heal async |
| `specs/95-duplicate-places/checks.md` | Prova C10 atualizada |

## Próximo passo

Nova revisão independente de `d87fab9`. `/speckit.verify` só numa sessão que não implementou este código. Sem pull request.
