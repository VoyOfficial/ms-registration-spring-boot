---
type: session
date: 2026-12-20
workitems: [ISSUE-72]
tags: [session, auth, login, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-72]]
parent_session: [[2026-12-17-issue-72-login-auth]]
---

# Session: Issue 72 — lean-checks

## Objetivo

Derivar `checks.md` do plano aceito e fechar as provas da #72 contra Postgres com Flyway.

## Completado

- [x] `specs/72-login-auth/checks.md` com C1–C13
- [x] Provas de TTL, HMAC-SHA256, bootstrap sem variáveis, PII e migrations V23–V25
- [x] Testes de camada para login, criar curador e curadoria mínima
- [x] `./mvnw clean verify` verde

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.

## Arquivos principais

- `specs/72-login-auth/checks.md`
- `src/test/java/br/voy/application/controller/AuthAcceptance.java`
- `src/test/java/br/voy/application/controller/LoginAuthIT.java`
