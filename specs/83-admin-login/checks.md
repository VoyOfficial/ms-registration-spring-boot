# Checks — Reset da senha do admin (Issue #83)

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [x] C1: Com admin já existente e `ADMIN_PASSWORD_RESET` ausente ou `false`, mudar `ADMIN_INITIAL_PASSWORD` e reiniciar **não** altera o hash. Login com a senha nova continua **401** genérico; login com a senha antiga continua **200**.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AdminBootstrapPasswordResetFlagOffIT,AdminBootstrapPasswordResetDefaultIT`

- [x] C2: Com admin já existente, hash divergente, senha nova forte e `ADMIN_PASSWORD_RESET=true`, a subida grava bcrypt custo 12. `POST /v1/auth/login` com `ADMIN_EMAIL` + `ADMIN_INITIAL_PASSWORD` passa a **200**. A senha antiga passa a **401**. Segundo `run` com a flag ainda ligada e credencial já alinhada **não** regrava o hash.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AdminBootstrapPasswordResetIT#flagOnRewritesHashAndAdminLoginReturns200,AdminBootstrapPasswordResetIT#secondRunWithFlagOnDoesNotRewriteMatchingHash`

- [x] C3: Reset com `ADMIN_INITIAL_PASSWORD` fraca **não** altera hash nem email, loga aviso sem o valor, e o login com a senha antiga permanece **200**.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AdminBootstrapPasswordResetWeakIT`

- [x] C4: Reset com `ADMIN_EMAIL` diferente atualiza o email do único ADMIN. Login no email novo com a senha configurada → **200**. Login no email antigo → **401**. Se o email novo já pertence a outro usuário, hash e emails ficam como estavam.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AdminBootstrapPasswordResetEmailIT,AdminBootstrapPasswordResetEmailConflictIT`

- [x] C5: Sem ADMIN ainda, flag ligada cai na criação da #72/#75 (não duplica; senha fraca não cria). Sem `ADMIN_EMAIL` **ou** sem `ADMIN_INITIAL_PASSWORD`, reset não altera nada. As provas desta regra ligam a flag; os ITs atuais com flag default `false` não fecham este critério.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AdminBootstrapPasswordResetCreateIT,AdminBootstrapPasswordResetCreateWeakIT,AdminBootstrapPasswordResetMissingEnvIT,AdminBootstrapPasswordResetMissingPasswordIT`

- [x] C6: Logs de conflito, senha fraca e sucesso do reset, no logger de `AdminBootstrap`, não contêm senha, hash nem email.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AdminBootstrapPasswordResetIT#resetLogsDoNotContainSecretOrEmail,AdminBootstrapPasswordResetWeakIT,AdminBootstrapPasswordResetEmailConflictIT#conflictLogsDoNotContainEmail`

- [x] C7: Reset que grava credencial apaga a linha EMAIL do email antigo e do novo, inclusive lock vigente. Admin que estava em lockout de email consegue login após o reset, salvo lockout de IP ainda vigente. `resetEmail` da #73 continua sem apagar lock ativo. Reset idempotente não mexe em `login_attempt`.
  - Prova: `./mvnw test -Dtest=ResetAdminCredentialsServiceTest#successClearsOldAndNewEmailLocks && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AdminBootstrapPasswordResetRateLimitIT,AdminBootstrapPasswordResetEmailIT#resetClearsOldAndNewEmailLocks,LoginRateLimitIT#resetEmailDoesNotClearActiveLock,AdminBootstrapPasswordResetIT#idempotentResetLeavesLoginAttemptUntouched`

- [x] C8: Default da flag é `false`. `AdminBootstrapIT`, `AdminBootstrapMissingEnvIT`, `AdminBootstrapWeakPasswordIT` e `AdminBootstrapExistingAdminWeakPasswordIT` continuam verdes.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AdminBootstrapPasswordResetDefaultIT,AdminBootstrapIT,AdminBootstrapMissingEnvIT,AdminBootstrapWeakPasswordIT,AdminBootstrapExistingAdminWeakPasswordIT`

- [x] C9: README e `docs/remote-deploy.md` documentam o reset em produção. A tabela de env do README permanece contínua e inclui `ADMIN_PASSWORD_RESET`. `render.yaml` lista as env de admin/JWT/reset com `sync: false` e sem valor.
  - Prova: inspeção de `README.md`, `docs/remote-deploy.md` e `render.yaml`; `rg` nesses arquivos não encontra senha nem hash reais

- [x] C10: Nenhuma migration V1–V46 é editada. Esta issue não adiciona migration. Código, yaml e docs não trazem senha nem hash reais.
  - Prova: `git diff --name-only origin/develop...HEAD` sem `src/main/resources/db/migration/`; `rg` no diff sem senha/hash de produção

- [x] C11: `AuthController`, `LoginResponse` e o contrato 200 do login **não** mudam nesta branch (overlap #99).
  - Prova: `git diff --name-only origin/develop...HEAD` sem `AuthController.java` e sem `LoginResponse.java`; `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT,LoginAuthApiTokenIT,LoginMainConfigIT`

- [x] C12: ITs da issue contra Postgres real + Flyway. Mockito ou H2 sozinhos não fecham o critério. ITs que alteram o admin usam `noAdminUrl` e limpam o que criaram; o admin compartilhado de `mainUrl` permanece o das ITs de login. `./mvnw clean verify` verde.
  - Prova: inspeção das ITs de reset (`PostgresItSupport.noAdminUrl()` e `@AfterEach` de limpeza); `./mvnw test -Dtest=ResetAdminCredentialsServiceTest,ArchitectureFitnessTest && ./mvnw clean verify`

- [x] C13: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL/YAML/MD tocado ≤ 1000

- [x] C14: Continua um único ADMIN, papel em `registration.role` / `registration.user_role`. Sem `is_admin`, sem tabela `admin`.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AdminBootstrapPasswordResetIT#resetKeepsSingleAdminRoleRow`; `git diff origin/develop...HEAD` sem `is_admin` e sem tabela `admin`

## Lean-checks do plano

- Criteria 1–14 têm C1–C14.
- Decisões A–J de 31/12/2026 estão fechadas no Problem, Flow, Impact, Surface, Landing, Criteria e na seção Decisões acordadas.
- Lean-checks independentes no mesmo dia: `resetEmail` não apaga lock EMAIL vigente; ITs de reset isoladas em `noAdminUrl`; C5 exige flag ligada; C2 cobre reset idempotente; logs do reset ficam no logger de `AdminBootstrap`.
- Overlap #99: C11 impede mudança do contrato 200 do login.
- Gates do projeto no plano: Postgres real + Flyway, `./mvnw clean verify`, sem comentário/javadoc de comportamento, teto de 1000 linhas, sem segredo, sem migration nesta issue.

## Handoff

- Plano: specs/83-admin-login/plan.md
- Landing: `AdminBootstrap`, `ResetAdminCredentialsUseCase`/`ResetAdminCredentialsService`, `UserRepository`/`RoleRepository` e adapters, `LoginAttemptPort`/`JdbcLoginAttemptAdapter` (método novo; `resetEmail` intacto), `application.yaml`, README, `docs/remote-deploy.md`, `render.yaml`, ITs Postgres em `noAdminUrl`
- Fora de escopo: contrato do token (#99), 401/422 (#88), dedup (#89), reset de curador/usuário, logout/revogação, migration, `is_admin`/tabela `admin`, mudança de `resetEmail`
- Integração: branch `fix/83-admin-login` a partir de `develop` @`6fcf079`. Sem PR nesta sessão. Se a #99 entrar em `develop` antes de um PR futuro, mergear `develop` e preservar o 200 que `develop` tiver.
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; esta sessão só fecha o plano e os checks
