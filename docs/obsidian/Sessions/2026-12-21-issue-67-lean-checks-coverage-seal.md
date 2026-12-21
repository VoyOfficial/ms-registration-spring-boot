---
type: session
date: 2026-12-21
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-21-issue-67-lean-checks-reingest-chain]]
---

# Session: Issue 67 — lean-checks coverage seal and curator seed

## Objetivo

Rodar `/speckit.lean-checks` na V2 e fechar furos de prova: fallback e seed exigem o selo de cobertura, falha do Google devolve 200 com a base, e curadores nascem sem seed.

## Completado

- [x] C1–C16 reexecutados contra o plano, o schema Flyway e `./mvnw clean verify`
- [x] Fallback e seed recusam destino sem `coverage_verified_at`
- [x] Discover HTTP devolve 200 com a base quando o Google falha
- [x] Schema migrado nao semeia `registration.curator`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `GoogleFallbackServiceTest` | Destino sem selo nao chama o Google |
| `RecommendationSeedPolicyTest` | Seed vazio sem selo |
| `NearbyV2HttpPostgresTest` | Google down devolve 200; selo ausente nao chama Google |
| `V2SchemaMigrationTest` | Contagem zero em `registration.curator` |
| `checks.md` | C11 e C14 citam as provas novas |

## Proximo passo

`/speckit.verify` numa sessao independente. Sem pull request.
