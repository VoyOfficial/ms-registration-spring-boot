---
type: workitem
id: ISSUE-99
title: Contrato do token no login
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/99
tags: [task, auth, login]
---

# ISSUE-99 — Contrato do token no login

## Objetivo

Alinhar o contrato do login à decisão da #72: o JWT de 1 hora sai no corpo `{ "token" }` e as chamadas seguintes enviam esse valor no cabeçalho de pedido `X-User-Token`.

## Sessions

- [[2026-12-31-issue-99-login-token-contract-lean-plan]]
- [[2026-12-31-issue-99-login-token-contract-lean-checks]]
- [[2026-12-31-issue-99-login-token-contract-implement]]

## Relacionado

- [[ISSUE-72]]
- [[ISSUE-73]]
