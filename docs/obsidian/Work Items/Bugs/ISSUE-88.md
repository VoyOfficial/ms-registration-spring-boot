---
type: workitem
id: ISSUE-88
title: Autenticar antes de validar o corpo nas rotas de admin e curador
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/88
tags: [bug, auth, curator, admin]
---

# ISSUE-88 — Autenticar antes de validar o corpo

## Objetivo

Nas rotas que exigem `X-User-Token`, falta ou invalidez do JWT devolve 401 antes da validação do corpo. Sem login, corpo inválido deixa de responder 422.

## Sessions

- [[2026-12-31-issue-88-lean-plan]]
- [[2026-12-31-issue-88-lean-checks]]
- [[2026-12-31-issue-88-implement]]
- [[2027-01-02-issue-85-pr-102-security-review]]

## Relacionado

- [[ISSUE-72]]
- [[ISSUE-73]]
- [[ISSUE-75]]
