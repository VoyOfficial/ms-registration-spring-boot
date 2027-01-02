---
type: session
date: 2026-12-31
workitems: [ISSUE-96]
tags: [session, place, recommendations, flyway, implement]
status: in-progress
parent_workitem: [[ISSUE-96]]
parent_session: [[2026-12-31-issue-96-lean-checks]]
---

# Session: Issue 96 — tasks e implementação da limpeza V47

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/96-test-record` a partir de `b8f1c1b`. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] `git pull --ff-only` até `b8f1c1b`
- [x] `specs/96-test-record/tasks.md` T001–T013
- [x] `V47__remove_space_adventure_canela_test_place.sql`
- [x] Testes Surefire Postgres: migration, HTTP, guard
- [x] `AuthAcceptance` passa a aceitar Flyway 47 como última versão
- [x] `./mvnw clean verify`: Surefire 581/0/0/0, Failsafe 60/0/0/2

## Desvios

- `AuthAcceptance` pinava a última versão Flyway em 46; atualizado para 47 para o verify fechar
- V47 usa SQL idempotente em statements, não bloco `DO $$`, para reexecutar o arquivo no teste
- Postgres local é 16.16; o plano já registra que o repositório não pina 18
- `/speckit.tasks` tradicional gerou `tasks.md`; o fluxo Lean padrão não pede esse arquivo

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/main/resources/db/migration/V47__remove_space_adventure_canela_test_place.sql` | Remove o seed de teste |
| `RemoveSpaceAdventureCanelaTestPlaceMigrationTest` | C3–C4 |
| `RemoveSpaceAdventureCanelaTestPlaceHttpPostgresTest` | C5–C6 |
| `FlywayMigrationTestPlaceIdGuardTest` | C8 |
| `AuthAcceptance` | Última versão Flyway 47 |

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
