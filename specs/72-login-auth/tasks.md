# Tasks: Login (admin, usuário, curador)

**Input**: Design documents from `/specs/72-login-auth/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/

**Tests**: Obrigatórios pela L13. Integração contra Postgres com Flyway. Unitários nos serviços novos.

**Organization**: Por história. Todas são P1 e compartilham a fundação.

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

- [X] T001 Add `spring-security-oauth2-jose` and `spring-security-crypto` to `pom.xml`

## Phase 2: Foundational

- [X] T002 Add `V23__user_credentials.sql` (email, password_hash, nullable profile columns) in `src/main/resources/db/migration/`
- [X] T003 Add `V24__roles.sql` (`registration.role`, `registration.user_role`, seed ADMIN/CURATOR/USER) in `src/main/resources/db/migration/`
- [X] T004 Add `V25__curator.sql` (`registration.curator`, `registration.place_curation`) in `src/main/resources/db/migration/`
- [X] T005 Add JWT and admin properties to `src/main/resources/application.yaml` and a 32-byte test secret to `src/test/resources/application.yaml`
- [X] T006 Add i18n keys to `src/main/resources/messages.properties`
- [X] T007 Fail startup in `src/main/java/br/voy/infrastructure/config/security/JwtHmacSecretEnvironmentPostProcessor.java` and register it in `src/main/resources/META-INF/spring.factories`

## Phase 3: User Story 1 - Login (P1)

**Goal**: Email e senha viram um JWT de 1 hora em `X-User-Token`.

**Independent Test**: `LoginAuthIT` cenários de login e token rejeitado.

- [X] T008 [US1] Extend `User` and `UserRepository` with email and password hash in `src/main/java/br/voy/domain/`
- [X] T009 [US1] Add `PasswordHasher` and `AccessTokenIssuer` ports and infrastructure adapters
- [X] T010 [US1] Implement `LoginUseCase` / `LoginService` in `src/main/java/br/voy/domain/service/LoginService.java`
- [X] T011 [US1] Add `AuthController` `POST /v1/auth/login` and `LoginRequest` / `LoginResponse`
- [X] T012 [US1] Read `X-User-Token` in `JwtUserAuthenticationFilter` and validate `exp`, `iss` and `aud`
- [X] T013 [US1] Point `CurrentUserHelper` at the security context

## Phase 4: User Story 3 - Signup (P1)

**Goal**: `POST /v1/users` exige só email e senha, grava só USER e recusa papel.

**Independent Test**: `LoginAuthIT#publicSignupCannotSetRole` e `invalidLoginAndSignupBodiesReturn422`.

- [X] T014 [US3] Relax `UserRequest` and null-safe `UserResponse` in `src/main/java/br/voy/application/controller/`
- [X] T015 [US3] Hash the password, reject duplicate email and assign USER in `UserRegistryService`
- [X] T016 [US3] Map signup validation to 422 and duplicate email to 409 in `ExceptionHandlerAdvice`
- [X] T017 [US3] Stop logging name, CPF, phone, email and password in `UserController` and `RelationalUserRepository`

## Phase 5: User Story 4 - Admin e curador (P1)

**Goal**: Bootstrap do admin e `POST /v1/admin/curators` transacional.

**Independent Test**: `AdminBootstrapIT` e `LoginAuthIT#adminCreatesCuratorAtomically`.

- [X] T018 [US4] Implement `CreateCuratorService` in one transaction
- [X] T019 [US4] Add `AdminCuratorController` `POST /v1/admin/curators` with 201/409/422/401/403
- [X] T020 [US4] Implement `AdminBootstrap` from `ADMIN_EMAIL` and `ADMIN_INITIAL_PASSWORD`

## Phase 6: User Story 2 - Curadoria (P1)

**Goal**: `POST /v1/curators/places` exige CURATOR ativo.

**Independent Test**: `LoginAuthIT#curatorPlaceAccessFollowsRoleAndActiveFlag`.

- [X] T021 [US2] Implement `CuratePlaceService` and `CuratorPlaceController`
- [X] T022 [US2] Return 401 without a valid token and 403 for a user or a deactivated curator

## Phase 7: User Story 5 - Segredo e API token (P1)

**Goal**: Falha rápida do segredo e os mesmos fluxos com `REQUIRE_API_TOKEN=true`.

**Independent Test**: `JwtHmacSecretStartupTest` e `LoginAuthApiTokenIT`.

- [X] T023 [US5] Cover startup failure for an empty or short secret in `JwtHmacSecretStartupTest`
- [X] T024 [US5] Repeat the acceptance flows with both headers in `LoginAuthApiTokenIT`

## Phase 8: Polish

- [X] T025 Run `./mvnw clean verify` and mark these tasks done

## Dependencies

Setup → Foundation → US1 → US3 e US4 (dependem do usuário e do hash) → US2 (depende do curador) → US5.

## Parallel execution

T002, T003 e T004 são sequenciais por número de migration. T008 e T009 podem andar juntos depois da V23. Os ITs esperam os controllers.

## Implementation strategy

MVP é o login (US1) com o filtro. Em seguida signup, admin/curador e a rota de curadoria, que é o que a L13 exercita junto. O gate final é `./mvnw clean verify`.
