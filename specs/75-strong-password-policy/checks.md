# Checks — Política de senha forte

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [x] C1: A regra única exige mínimo 8 caracteres, máximo 72 bytes UTF-8, 1 maiúscula, 1 minúscula, 1 dígito e 1 caractere especial. Cada falha aponta a própria chave i18n.
  - Prova: `./mvnw test -Dtest=PasswordPolicyTest,StrongPasswordValidatorTest`

- [x] C2: `POST /v1/users` com senha fraca responde **422**, informa a regra que falhou e não insere o usuário.
  - Prova: `./mvnw test -Dtest=UserControllerTest#dontShouldToRegistryUserWithAWeakPassword && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#weakPasswordsReturn422WithTheFailedRule`

- [x] C3: `POST /v1/admin/curators` com senha fraca responde **422**, informa a regra que falhou e não insere o curador.
  - Prova: `./mvnw test -Dtest=AdminCuratorControllerTest#weakCuratorPasswordReturns422 && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#weakPasswordsReturn422WithTheFailedRule`

- [x] C4: `ADMIN_INITIAL_PASSWORD` fraca, sem admin ainda, não cria o admin e loga aviso sem o valor da senha. Admin já existente não dispara esse aviso.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AdminBootstrapWeakPasswordIT,AdminBootstrapExistingAdminWeakPasswordIT,AdminBootstrapIT`

- [x] C5: HTTP, serviços e bootstrap usam o mesmo `PasswordPolicy`. `LoginRequest` não aplica a regra.
  - Prova: `./mvnw test -Dtest=UserRegistryServiceTest#weakPasswordIsRejected,CreateCuratorServiceTest#weakPasswordIsRejected,StrongPasswordValidatorTest`; inspeção de `LoginRequest` sem `@StrongPassword`

- [x] C6: `POST /v1/auth/login` autentica hash bcrypt de senha fraca já gravada.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#legacyWeakPasswordStillLogsIn`

- [x] C7: Unidade da regra e ITs contra Postgres migrado pelo Flyway cobrem signup, curador, bootstrap e login legado. Mockito ou H2 sozinhos não fecham o critério.
  - Prova: `./mvnw test -Dtest=PasswordPolicyTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT,LoginAuthApiTokenIT,AdminBootstrapWeakPasswordIT,AdminBootstrapExistingAdminWeakPasswordIT`

- [x] C8: README e OpenAPI documentam a regra. A tabela de variáveis do README permanece contínua, inclusive `ADMIN_INITIAL_PASSWORD`.
  - Prova: `./mvnw test -Dtest=OpenApiDocsSmokeTest`; inspeção de `README.md`

- [x] C9: Depois do merge da #73, 422 de senha fraca em `POST /v1/users` não incrementa o teto de signup por IP.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SignupRateLimitIT#weakPassword422DoesNotConsumeSignupCap`

- [x] C10: Nenhuma migration V1–V46 é editada. Esta issue não adiciona migration.
  - Prova: `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` vazio; `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#migrationsStartAtV23WithoutSecrets`

- [x] C11: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL/YAML tocado ≤ 1000

- [x] C12: `./mvnw clean verify` verde com `IT_DATASOURCE_*`.
  - Prova: `./mvnw clean verify`

## Lean-checks do plano

- Criteria 1–12 têm C1–C12.
- O plano não existia em `specs/` no tip `17d9a66`; foi derivado da issue #75 e do Landing já presente.
- ITs rodaram com `IT_DATASOURCE_URL=jdbc:postgresql://localhost:5432/voy_nearby_v2_it` e Flyway até V46.
- `./mvnw clean verify` em `17d9a66` com o README corrigido: Surefire 575/0/0/0, Failsafe 60/0/0/2.

## Handoff

- Plano: specs/75-strong-password-policy/plan.md
- Landing: `PasswordPolicy`, `@StrongPassword`, `UserRequest`, `CreateCuratorRequest`, `UserRegistryService`, `CreateCuratorService`, `AdminBootstrap`, `ExceptionHandlerAdvice`, OpenAPI, README, ITs Postgres
- Fora de escopo: rate limit (#73), CAPTCHA, reaplicar a regra no login, migration, refresh/logout
- Verificador: `/speckit.verify` numa sessão que não implementou este código
