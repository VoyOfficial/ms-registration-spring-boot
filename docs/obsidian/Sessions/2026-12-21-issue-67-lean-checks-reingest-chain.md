---
type: session
date: 2026-12-21
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-21-issue-67-lean-checks-curator-chain]]
---

# Session: Issue 67 — lean-checks reingest is_chain

## Objetivo

Rodar `/speckit.lean-checks` de novo na V2 e fechar o furo de prova: a reingestao precisa atualizar `is_chain` a partir da fonte aberta.

## Completado

- [x] C1–C16 reexecutados contra o plano, o schema Flyway e `./mvnw clean verify`
- [x] C1 deixa de citar `AuthAcceptance`, que nao e classe de teste
- [x] `IsChainIngestionPostgresTest` prova que a reingestao liga e desliga `is_chain`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `IsChainIngestionPostgresTest` | Reingest atualiza `is_chain` no schema migrado |
| `checks.md` | C1 aponta so para testes executaveis |

## Proximo passo

`/speckit.verify` numa sessao independente. Sem pull request.
