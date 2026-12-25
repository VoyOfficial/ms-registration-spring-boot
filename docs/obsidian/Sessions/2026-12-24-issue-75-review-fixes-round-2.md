---
type: session
date: 2026-12-24
workitems: [ISSUE-75]
tags: [session, auth, password, review]
status: in-progress
parent_workitem: [[ISSUE-75]]
parent_session: [[2026-12-24-issue-75-review-fixes]]
---

# Session: Issue 75 — correções da revisão round 2

## Objetivo

Corrigir os achados da revisão r2 de `e56fd3a` em `feat/75-strong-password-policy`.

## Completado

- [x] `AdminBootstrapExistingAdminWeakPasswordIT` usa `voy_login_noadmin`, semeia e apaga o seed
- [x] Cada 422 de senha fraca afirma que o email não foi inserido
- [x] `docs/changes/2026-12-24-strong-password-policy.md` registra Surefire 564 e Failsafe 42
- [x] `PasswordPolicy.requireSatisfied` lança com `if` explícito
- [x] DB vazio: ExistingAdmin IT, depois LoginAuthIT (14) e LoginAuthApiTokenIT (16), todos verdes
- [x] `./mvnw clean verify`: Surefire 564/0/0/0, Failsafe 42/0/0/2

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `src/test/java/br/voy/application/controller/AdminBootstrapExistingAdminWeakPasswordIT.java` | Isolado no banco sem admin |
| `src/test/java/br/voy/application/controller/AuthAcceptance.java` | 422 sem insert |
| `src/main/java/br/voy/domain/utils/PasswordPolicy.java` | `requireSatisfied` explícito |
| `docs/changes/2026-12-24-strong-password-policy.md` | Contagens do verify |

## Próximo passo

Sem pull request nesta sessão.
