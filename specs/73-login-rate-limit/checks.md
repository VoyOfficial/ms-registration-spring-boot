# Checks — Limitar tentativas de login

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [x] C1: Após 5 falhas seguidas no mesmo email dentro da janela de 15 minutos, o próximo `POST /v1/auth/login` responde **429** com `Retry-After` inteiro ≥ 1, inclusive se a senha enviada estiver correta. Lockout de 15 minutos.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginRateLimitIT#emailLockoutReturns429EvenWithCorrectPassword`

- [x] C2: Após 20 falhas no mesmo IP contra emails diferentes, o IP fica bloqueado com o mesmo 429 + `Retry-After`.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginRateLimitIT#ipLockoutReturns429AcrossEmails`

- [x] C3: Email inexistente e email existente, ambos bloqueados, devolvem **status, corpo e cabeçalhos iguais**. A mensagem não cita email nem existência de conta.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginRateLimitIT#lockedExistingAndUnknownEmailReturnIdentical429`

- [x] C4: Abaixo do teto, falha de credencial continua **401** genérico (`error.auth.invalid.credentials`), igual à #72.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginRateLimitIT#failuresBelowCapStayGeneric401`

- [x] C5: Login bem-sucedido zera o contador **daquele email** e **não** zera o contador do IP; a próxima falha isolada no email volta a 401, não a 429.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginRateLimitIT#successfulLoginResetsOnlyEmailCounter`

- [x] C6: Passado o lockout, o login válido volta a **200** e o bloqueio some sem intervenção manual.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginRateLimitIT#loginSucceedsAfterLockoutExpires`

- [x] C7: Corpo inválido (**422**) e API token ausente (**401** do filtro) **não** incrementam contador.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginRateLimitIT#validationAndMissingApiTokenDoNotIncrement`

- [x] C8: Limites, janela, lockout e `enabled` lêem `voy.security.login-rate-limit.*`. Com `enabled=false`, o login volta ao comportamento da #72.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginRateLimitIT#disabledLimitRestoresUnlimitedGeneric401`

- [x] C9: Contadores e lockouts persistem no Postgres migrado (V46+). Restart da JVM no teste de integração não libera um bloqueio ainda vigente.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginRateLimitIT#lockoutSurvivesNewSpringContextOnSamePostgres`

- [x] C10: O IP da chave é `CF-Connecting-IP` quando o cabeçalho vem presente e não vazio; senão `request.getRemoteAddr()`. O valor mais à esquerda de um `X-Forwarded-For` enviado pelo cliente **não** entra na chave.
  - Prova: `./mvnw test -Dtest=ClientIpResolverTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginRateLimitIT#clientIpPrefersCfConnectingIpAndIgnoresForwardedFor`

- [x] C11: OpenAPI do login e do signup declara 429. `./mvnw clean verify` verde. ITs da issue contra Postgres real + Flyway, sem repositório em memória e sem Mockito como única prova.
  - Prova: `./mvnw test -Dtest=OpenApiDocsSmokeTest,ArchitectureFitnessTest && ./mvnw clean verify`

- [x] C12: Nenhum arquivo da política de senha (#75) é alterado. Nenhuma migration V1–V45 é editada. Código e migrations novas não trazem segredo.
  - Prova: `git diff --name-only origin/develop...HEAD` sem arquivos da #75 e sem `V1`–`V45`; `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginRateLimitIT#loginAttemptMigrationHasNoSecrets`

- [x] C13: O bloqueio de email e de IP é checado **antes** da busca do usuário e **antes** do bcrypt.
  - Prova: `./mvnw test -Dtest=LoginServiceTest#blockedLoginSkipsUserLookupAndBcrypt`

- [x] C14: Cada incremento usa um único `INSERT ... ON CONFLICT ... DO UPDATE ... RETURNING`. IT de concorrência dispara tentativas paralelas contra Postgres real e afirma que nenhuma escapa da contagem.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginRateLimitConcurrencyIT`

- [x] C15: `POST /v1/users` tem teto próprio só por IP, separado dos contadores de login. Estouro → 429 + `Retry-After` com chave `error.auth.signup.too.many.attempts`. 422 de signup não incrementa.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SignupRateLimitIT`

- [x] C16: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL/YAML tocado ≤ 1000

- [x] C17: `LoginAuthIT`, `LoginAuthApiTokenIT` e `LoginMainConfigIT` continuam verdes com o limite ligado nos defaults de produção.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT,LoginAuthApiTokenIT,LoginMainConfigIT`

## Lean-checks do plano

- Criteria 1–17 têm C1–C17.
- Decisões A–G de 24/12/2026 estão fechadas no Problem, Flow, Impact, Surface, Landing, Criteria e na seção Decisões acordadas.
- Não há lista "Decisões em aberto".
- D exige `CF-Connecting-IP` quando presente, senão `getRemoteAddr()`, sem modo `render`/`remote-addr`.
- C torna o teto de signup obrigatório, com IT próprio.
- G exige o upsert `INSERT ... ON CONFLICT ... DO UPDATE ... RETURNING` e o IT de concorrência em Postgres real.
- Landing cita V46+, isolamento dos ITs já existentes e o merge de `develop` depois da #75, antes de qualquer PR.
- Gates do projeto no plano: Postgres real + Flyway, `./mvnw clean verify`, sem comentário/javadoc de comportamento, teto de 1000 linhas, sem segredo.

## Handoff

- Plano: specs/73-login-rate-limit/plan.md
- Landing: `LoginUseCase`/`LoginService`, `UserRegistryUseCase`/`UserRegistryService`, `LoginAttemptPort`, `JdbcLoginAttemptAdapter`, `ClientIpResolver`, properties de login e signup, `AuthController`, `UserController`, `ExceptionHandlerAdvice`, `V46__login_attempt.sql`, ITs Postgres
- Fora de escopo: política de senha (#75), abrir cadastro público, CAPTCHA, Redis/Key Value, refresh/logout, app mobile, edição de V1–V45
- Integração: mergear `develop` nesta branch depois que a #75 entrar, antes de qualquer PR da #73
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; esta sessão só fecha o plano e deriva os checks
