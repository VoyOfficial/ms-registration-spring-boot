---
type: session
date: 2026-12-24
workitems: [ISSUE-73]
tags: [session, auth, login, rate-limit, fix]
status: in-progress
parent_workitem: [[ISSUE-73]]
parent_session: [[2026-12-24-issue-73-login-rate-limit-implement]]
---

# Session: Issue 73 — correções da review r1

## Objetivo

Corrigir os 12 itens da review r1 em `feat/73-login-rate-limit`. Sem pull request.

## Completado

- [x] Purge limitado de linhas expiradas, `timestamptz` e `Retry-After` via `NOW()`
- [x] `resetEmail` não apaga lock ativo; login reconsulta o lock antes do JWT
- [x] Signup consome o teto no upsert atômico antes de criar o usuário
- [x] `CF-Connecting-IP` só aceita literal IPv4/IPv6
- [x] `./mvnw clean verify` verde: Surefire 562, Failsafe 52 (2 skipped)

## Próximo passo

Sessão independente de `/speckit.verify`. Sem pull request nesta sessão.
