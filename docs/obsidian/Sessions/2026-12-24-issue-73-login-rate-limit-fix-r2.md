---
type: session
date: 2026-12-24
workitems: [ISSUE-73]
tags: [session, auth, login, rate-limit, fix]
status: in-progress
parent_workitem: [[ISSUE-73]]
parent_session: [[2026-12-24-issue-73-login-rate-limit-fix-r1]]
---

# Session: Issue 73 — correções da review r2

## Objetivo

Corrigir os 4 Lows da review r2 em `feat/73-login-rate-limit`. Sem pull request.

## Completado

- [x] `CF-Connecting-IP` aceita IPv4-mapped IPv6 (`::ffff:203.0.113.10`)
- [x] C3 compara valores de cabeçalho, ignora `Date`, Retry-After dentro de 1s
- [x] `LoginMainConfigIT` afirma window/lockout de signup em 15 minutos
- [x] `./mvnw clean verify` verde: Surefire 563, Failsafe 52 (2 skipped)

## Próximo passo

Sessão independente de `/speckit.verify`. Sem pull request nesta sessão.
