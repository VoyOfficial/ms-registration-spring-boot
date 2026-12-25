---
type: workitem
id: ISSUE-73
title: Limitar tentativas de login (força bruta)
status: in-progress
date: 2026-12-24
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/73
tags: [task, auth, login, rate-limit]
---

# ISSUE-73 — Limitar tentativas de login (força bruta)

## Objetivo

Limitar falhas de login por email e por IP, responder 429 com `Retry-After` sem revelar se o email existe, e deixar o signup público pronto para abrir.

## Sessions

- [[2026-12-24-issue-73-login-rate-limit-lean-plan]]
- [[2026-12-24-issue-73-login-rate-limit-lean-checks]]
- [[2026-12-24-issue-73-login-rate-limit-implement]]
- [[2026-12-24-issue-73-login-rate-limit-fix-r1]]
- [[2026-12-24-issue-73-login-rate-limit-fix-r2]]

## Relacionado

- [[ISSUE-72]]
