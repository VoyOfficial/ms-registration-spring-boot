# Implementation Plan: Login (admin, usuário, curador)

**Branch**: `plan/72-login-auth` | **Date**: 2026-12-17 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/72-login-auth/spec.md` (issue #72, decisões L1–L14)

## Summary

O serviço passa a autenticar admin, curador e usuário comum por email e senha. O JWT de usuário sai em `X-User-Token` (1 hora, HMAC-SHA256) e o `Authorization: Bearer` continua só com o `API_ACCESS_TOKEN`. O papel é lido do banco em toda chamada. O signup público cria apenas USER. Um bootstrap cria o único admin a partir de variáveis de ambiente. Um admin cria curadores num endpoint transacional. A aplicação recusa subir sem `JWT_HMAC_SECRET` de pelo menos 32 bytes.

## Technical Context

**Language/Version**: Java 17, Spring Boot 2.7.9

**Primary Dependencies**: Spring Web, Validation, Data JPA, Flyway 9.5.1, `spring-security-oauth2-jose` (JWT, sem cadeia de segurança servlet), `spring-security-crypto` (bcrypt). Sem `spring-boot-starter-security`.

**Storage**: PostgreSQL, schema `registration`. Migrations novas V23–V25. Testes de aceite em Postgres real (Testcontainers) com Flyway. A suíte existente continua em H2 com Flyway desligado.

**Testing**: JUnit 5, MockMvc, Postgres real com Flyway (`*IT.java`). Sem Docker neste ambiente, a IT usa o Postgres local (`voy_login_it` / `voy_login_noadmin`, usuário `postgres`) em vez de Testcontainers. Conexão via `IT_DATASOURCE_*`. `./mvnw clean verify` (Surefire + Failsafe).

**Target Platform**: Linux, contexto HTTP `/api/registration`.

**Project Type**: Microsserviço REST (Clean Architecture: domain / application / infrastructure).

**Performance Goals**: Nenhum alvo novo. O login faz uma leitura por email e um bcrypt custo 12. O papel é uma leitura por chamada protegida.

**Constraints**: Sem senha em migration, log, erro ou token. Sem refresh, logout ou rate limit. Sem alterar a branch `plan/67-v2-nearby-places`. Sem PR.

**Scale/Scope**: Um admin e os curadores do lançamento. Signup público implementado, abertura para o público fica na #73.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

`.specify/memory/constitution.md` está com o template vazio. Os gates reais são os de `.cursor/rules/` (arquitetura, convenções, Flyway, i18n, testes).

| Gate | Resultado |
| --- | --- |
| Domínio sem JPA, Spring Web ou pacote `infrastructure` | Passa. Hash e JWT ficam atrás de portas (`PasswordHasher`, `AccessTokenIssuer`). |
| Controller só fala com UseCase | Passa. |
| Mensagens de erro em `messages.properties` | Passa. |
| Flyway novo, sem editar V1–V22 | Passa. V23, V24, V25. |
| Testes por camada mais IT de aceite em Postgres | Passa. |
| Complexidade extra | A rota `POST /v1/curators/places` não existe em `develop` e é exigida pelo teste 5. Entra um fluxo mínimo de curadoria, não o restante da #67. |

Reavaliação pós-design: os mesmos gates seguem válidos. Nenhuma violação a justificar.

## Project Structure

### Documentation (this feature)

```text
specs/72-login-auth/
├── plan.md
├── spec.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── auth-login.md
│   ├── signup.md
│   ├── admin-curators.md
│   └── curator-places.md
├── checks.md
└── tasks.md
```

### Source Code (repository root)

```text
src/main/java/br/voy/
├── domain/
│   ├── entity/RoleName.java
│   ├── entity/User.java                    # email, password (transitório), passwordHash
│   ├── exception/                          # credencial, email duplicado, 401, 403
│   ├── ports/PasswordHasher.java
│   ├── ports/AccessTokenIssuer.java
│   ├── ports/CurrentUserPort.java          # já existe
│   ├── repository/                         # User, Role, Curator, CuratedPlace
│   ├── usecase/                            # Login, CreateCurator, CuratePlace
│   └── service/                            # implementações
├── application/
│   ├── controller/                         # Auth, AdminCurator, CuratorPlace, User
│   ├── controller/request|response/
│   ├── advice/ExceptionHandlerAdvice.java
│   └── util/CurrentUserHelper.java
└── infrastructure/
    ├── config/security/                    # filtro JWT, checagem do segredo, bootstrap
    ├── model/                              # User (JPA). Role, user_role, curator and place_curation stay on JDBC.
    └── repository/                         # jpa for User/Place; JDBC for Role, Curator, CuratedPlace

src/main/resources/db/migration/V23__*.sql
src/main/resources/db/migration/V24__*.sql
src/main/resources/db/migration/V25__*.sql
src/test/java/br/voy/                         # unitários + *IT.java (Postgres)
```

**Structure Decision**: Um único serviço. Código novo segue os pacotes que já existem. O filtro de usuário fica ao lado do `ApiAccessTokenFilter` e não substitui o cabeçalho dele.

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
| --- | --- | --- |
| Endpoint de curadoria mínimo nesta issue | O teste 5 exige 201/403/401 em `POST /v1/curators/places` e essa rota não está em `develop` | Só documentar a regra deixaria o teste sem rota. Trazer a #67 inteira inclui V23–V31 e a V31 descartada. |
