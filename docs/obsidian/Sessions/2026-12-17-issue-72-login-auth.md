---
type: session
date: 2026-12-17
workitems: [ISSUE-72]
tags: [session, auth, login, curator]
status: open
parent_workitem: [[ISSUE-72]]
parent_session: none
---

# Session: Issue 72 — login admin, usuário e curador

## Objetivo

Login por email e senha, JWT em `X-User-Token`, papéis no banco, bootstrap do admin e criação de curador.

## Completado

- [x] `specs/72-login-auth/` via `/speckit.plan`, `checks.md` e `/speckit.tasks` + `/speckit.implement`
- [x] Migrations V23–V25 (sem senha e sem a V31)
- [x] Login, signup só USER, `POST /v1/admin/curators`, `POST /v1/curators/places`
- [x] `./mvnw clean verify` verde contra Postgres real

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.

## Arquivos principais

- `src/main/java/br/voy/domain/service/LoginService.java`
- `src/main/java/br/voy/infrastructure/config/security/JwtUserAuthenticationFilter.java`
- `src/main/java/br/voy/application/controller/AuthController.java`
