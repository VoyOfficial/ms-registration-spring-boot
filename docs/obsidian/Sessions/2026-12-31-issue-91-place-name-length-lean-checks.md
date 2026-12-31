---
type: session
date: 2026-12-31
workitems: [ISSUE-91]
tags: [session, place, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-91]]
parent_session: [[2026-12-31-issue-91-place-name-length-lean-plan]]
---

# Session: Issue 91 — lean-checks independente do plano de overflow de nome

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/91-place-name-length` em `0448b7d`. Conferir o plano e os checks contra a issue #91, o código e o Postgres. Sem código de produção, sem pull request.

## Completado

- [x] Issue #91 lida (sem comentários, sem parent)
- [x] Work Item [[ISSUE-91]] e sessão [[2026-12-31-issue-91-place-name-length-lean-plan]] encontrados
- [x] Plano conferido contra persist Google, Flyway V1–V46 e Postgres 16
- [x] Gaps reais fechados em `specs/91-place-name-length/plan.md` e `checks.md` (C1–C13)
- [x] Commit `086aaf2` na branch; sem `src/`

## Gaps fechados

- Curadoria é `POST /v1/curators/places`, não `/v1/admin/places`
- Search liga query `place`, `latitude`, `longitude`
- `about` continua `varchar(250)`; V13 não substituiu a coluna da V7
- `*PostgresTest` roda no Surefire; Failsafe só pega `*IT`
- `PlaceRegistryIntegrationTest` é H2 e não fecha C5
- Matcher usa o clip histórico `substring(0, 50)` só quando o nome OSM tem 50 caracteres
- `google_types` vira `TEXT` sem clip; `PlaceModel` precisa de `columnDefinition = "TEXT"` por causa do `ddl-auto=update` no Render
- `DiscoverHttpPostgresTest` tem 923 linhas; prova nova de overflow fica no `*IT`
- V47: sem view no Flyway; `ALTER` de varchar mais largo / `TEXT` não reescreve a tabela; view dependente bloqueia o `ALTER`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/91-place-name-length/plan.md` | Gaps do lean-checks independente; Criteria 13 |
| `specs/91-place-name-length/checks.md` | C1–C13 com provas Surefire/Failsafe corretas |
| `docs/obsidian/Sessions/2026-12-31-issue-91-place-name-length-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-91.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | Active aponta o lean-checks da #91 |

## Próximo passo

Implementar o Landing numa sessão nova com `/speckit.lean-checks`. Sem pull request.
