---
type: session
date: 2026-12-23
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-23-issue-67-lean-checks-round-14]]
---

# Session: Issue 67 — lean-checks round 14 independente

## Objetivo

Rodar `/speckit.lean-checks` numa sessao nova sobre `plan/67-v2-nearby-places` e conferir o holder Google absorvido, a pagina 2 da V1, o mapeamento Tripadvisor na fusao, V45, `findExpiredGoogle`, o matcher limitado e a reingestao no sobrevivente.

## Completado

- [x] C1–C16 conferidos contra `plan.md` e as provas de `checks.md`
- [x] Provas Postgres novas para conflito do holder absorvido, sobrevivente publicado, `findExpiredGoogle`, caixa do matcher e reingestao
- [x] Pagina 2 da V1 deixa de mostrar pendente oculto; V45 segue a cadeia `merged_into_id`
- [x] `./mvnw clean verify` com `IT_DATASOURCE_*`: Surefire 526/0/0/0, Failsafe 35/0/0/2

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `NearbyV2Round14PostgresTest` | Provas Postgres do round 14 |
| `NearbyV2V1HttpPostgresTest` | Pendente oculto na pagina 2 |
| `V2SchemaMigrationTest` | V45 na cadeia de fusao |
| `checks.md` / `tasks.md` | Provas independentes do round 14 |

## Proximo passo

`/speckit.verify` numa sessao independente. Sem pull request.
