---
type: workitem
id: ISSUE-83
title: Login do admin recusado quando a senha diverge de ADMIN_INITIAL_PASSWORD
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/83
tags: [bug, auth, login, admin]
---

# ISSUE-83 — Login do admin recusado (401)

## Objetivo

Permitir realinhar a credencial do admin já existente com `ADMIN_EMAIL` e `ADMIN_INITIAL_PASSWORD`, para o login de produção voltar a 200, sem senha em migration e sem o valor em log.

## Sessions

- [[2026-12-31-issue-83-admin-login-lean-plan]]
- [[2026-12-31-issue-83-admin-login-lean-checks]]
- [[2026-12-31-issue-83-admin-login-implement]]
- [[2026-12-31-issue-83-admin-login-lean-checks-after-implement]]
- [[2026-12-31-issue-83-admin-login-review-fix]]
- [[2026-12-31-issue-83-admin-login-lean-checks-after-fix-r1]]
- [[2026-12-31-issue-83-admin-login-code-review]]

## Relacionado

- [[ISSUE-72]]
- [[ISSUE-73]]
- [[ISSUE-75]]
