---
type: session
date: 2026-12-25
workitems: [ISSUE-75]
tags: [session, auth, password, rate-limit]
status: in-progress
parent_workitem: [[ISSUE-75]]
parent_session: [[2026-12-24-issue-75-review-fixes-round-2]]
---

# Session: Issue 75 — merge de develop com a #73

## Objetivo

Mesclar `origin/develop` (`1e38ec8`) em `feat/75-strong-password-policy` e manter a política de senha junto com o teto de cadastro por IP.

## Completado

- [x] Merge commit, sem rebase
- [x] Conflitos resolvidos mantendo `@StrongPassword` 422 e o cap de signup da #73
- [x] 422 de senha fraca não consome o cap; IT Postgres `weakPassword422DoesNotConsumeSignupCap`
- [x] Fixtures da #73 passaram a usar `Secret1!` e `Admin1!pass`
- [x] `./mvnw clean verify`: Surefire 575/0/0/0, Failsafe 60/0/0/2

## Próximo passo

Sem pull request nesta sessão.
