---
type: session
date: 2026-12-24
workitems: [ISSUE-75]
tags: [session, auth, password, review]
status: in-progress
parent_workitem: [[ISSUE-75]]
parent_session: [[2026-12-24-issue-75-code-review]]
---

# Session: Issue 75 — correções da revisão round 1

## Objetivo

Corrigir os seis achados da revisão independente de `1bb6c8a` em `feat/75-strong-password-policy`.

## Completado

- [x] README fecha a tabela de env antes da política de senha
- [x] IT de login com hash bcrypt de senha fraca legada
- [x] IT HTTP cobre senha sem minúscula (`SECRET1!`)
- [x] Bootstrap só avalia a política depois de confirmar que não há admin
- [x] `docs/changes/2026-12-24-strong-password-policy.md`
- [x] `PasswordPolicy.requireSatisfied` usado pelos dois serviços
- [x] `./mvnw clean verify` verde: Surefire 564/0/0/0, Failsafe 42/0/0/2
- [x] Merge de `02a3d93` manteve a sessão [[2026-12-24-issue-75-code-review]]

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `README.md` | Tabela de env restaurada; política depois da tabela |
| `src/main/java/br/voy/infrastructure/config/security/AdminBootstrap.java` | Política só se não houver admin |
| `src/main/java/br/voy/domain/utils/PasswordPolicy.java` | `requireSatisfied` |
| `src/test/java/br/voy/application/controller/AuthAcceptance.java` | Login legado e falta de minúscula |
| `src/test/java/br/voy/application/controller/AdminBootstrapExistingAdminWeakPasswordIT.java` | Admin existente com senha fraca leftover |
| `docs/changes/2026-12-24-strong-password-policy.md` | Registro da mudança |

## Próximo passo

Sem pull request nesta sessão.
