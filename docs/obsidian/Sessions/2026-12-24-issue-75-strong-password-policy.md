---
type: session
date: 2026-12-24
workitems: [ISSUE-75]
tags: [session, auth, password]
status: in-progress
parent_workitem: [[ISSUE-75]]
parent_session: none
---

# Session: Issue 75 — política de senha forte

## Objetivo

Implementar a regra de senha forte da issue 75 em `feat/75-strong-password-policy`: mínimo 8 caracteres, máximo 72 bytes, 1 maiúscula, 1 minúscula, 1 dígito e 1 caractere especial.

## Completado

- [x] Work Item [[ISSUE-75]] criado; não havia sessão anterior desta issue
- [x] `PasswordPolicy` centraliza a regra; `@StrongPassword` valida signup e criação de curador
- [x] 422 com mensagem i18n da regra que falhou
- [x] Bootstrap recusa `ADMIN_INITIAL_PASSWORD` fraca, não cria o admin e loga aviso sem o valor
- [x] Login não reaplica a regra
- [x] README e OpenAPI documentam a regra
- [x] Sem migration
- [x] `./mvnw clean verify` verde: Surefire 563/0/0/0, Failsafe 39/0/0/2
- [x] Commits `136d06b` e `6feeec8` em `feat/75-strong-password-policy`

## Decisões técnicas

- A regra vive em `PasswordPolicy` para HTTP, serviços e bootstrap usarem o mesmo critério.
- Bean Validation devolve 422 com `errors.password`.
- `/speckit.lean-plan` foi pulado; a implementação saiu direto da issue.

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `src/main/java/br/voy/domain/utils/PasswordPolicy.java` | Regra reutilizável |
| `src/main/java/br/voy/application/validation/strongPassword/` | Constraint e validator |
| `src/main/java/br/voy/application/controller/request/UserRequest.java` | `@StrongPassword` no signup |
| `src/main/java/br/voy/application/controller/request/CreateCuratorRequest.java` | `@StrongPassword` no curador |
| `src/main/java/br/voy/domain/service/UserRegistryService.java` | Recusa senha fraca antes do hash |
| `src/main/java/br/voy/domain/service/CreateCuratorService.java` | Recusa senha fraca antes do hash |
| `src/main/java/br/voy/infrastructure/config/security/AdminBootstrap.java` | Não cria admin com senha fraca |
| `src/main/java/br/voy/application/advice/ExceptionHandlerAdvice.java` | 422 para `WeakPasswordException` |
| `src/main/resources/messages.properties` | Mensagens da regra |
| `README.md` | Política documentada |
| `src/main/java/br/voy/infrastructure/config/openapi/OpenApiConfig.java` | Política no OpenAPI |
| `src/test/java/br/voy/domain/utils/PasswordPolicyTest.java` | Unidade da regra |
| `src/test/java/br/voy/application/controller/AdminBootstrapWeakPasswordIT.java` | IT de bootstrap com senha fraca |
| `docs/obsidian/Work Items/Tasks/ISSUE-75.md` | Work item |
| `docs/obsidian/CURRENT_WORK.md` | Issue 75 em Active |

## Próximo passo

Abrir pull request quando for pedido. Sem pull request nesta sessão.
