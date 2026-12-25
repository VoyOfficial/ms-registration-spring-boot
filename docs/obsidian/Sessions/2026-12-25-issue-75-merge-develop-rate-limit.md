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

Mesclar `origin/develop` (`1e38ec859fa06058983a41b6669a2ec9e0752255`) em `feat/75-strong-password-policy` e manter a política de senha da #75 junto com o teto de cadastro por IP da #73.

## Completado

- [x] Merge commit `3241a3538c2d3f5d336a40c0e34372b02b2a7fc3`, sem rebase
- [x] Conflitos resolvidos mantendo `@StrongPassword` 422 e o cap de signup da #73
- [x] Ordem do signup da develop preservada: lock, validação, depois `consumeSignupAttempt`
- [x] 422 de senha fraca não consome o cap; IT Postgres `weakPassword422DoesNotConsumeSignupCap`
- [x] Fixtures da #73 passaram a usar `Secret1!` e `Admin1!pass`
- [x] `./mvnw clean verify`: Surefire 575/0/0/0, Failsafe 60/0/0/2

## Decisões técnicas

- Bean Validation rejeita senha fraca antes de `UserRegistryService`, então o 422 não incrementa o cap.
- O serviço também chama `PasswordPolicy.requireSatisfied` antes de `consumeSignupAttempt`.
- Login continua aceitando hash de senha fraca legada.

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `src/main/java/br/voy/domain/service/UserRegistryService.java` | Cap da #73 e `PasswordPolicy.requireSatisfied` |
| `src/main/java/br/voy/application/advice/ExceptionHandlerAdvice.java` | 422 de senha e 429 de rate limit |
| `src/main/resources/messages.properties` | Mensagens das duas issues |
| `src/test/java/br/voy/application/controller/AuthFlowBase.java` | Limpa `login_attempt` e mantém o teste de login legado |
| `src/test/java/br/voy/application/controller/SignupRateLimitIT.java` | 422 de senha fraca não consome o cap |
| `src/test/java/br/voy/domain/service/UserRegistryServiceTest.java` | Senha fraca não consome o cap |
| `docs/obsidian/CURRENT_WORK.md` | Issue 75 aponta para esta sessão |

## Próximo passo

Sem pull request nesta sessão.
