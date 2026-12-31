# Checks — Contrato do token no login

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: `POST /v1/auth/login` com credencial válida responde **200** e o JSON traz `token` com JWT HMAC-SHA256, claims `userId`, `exp`, `iat`, `iss=voy-ms-registration`, `aud=voy-app` e validade de 1 hora.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#validLoginReturnsTokenWithClaims`

- [ ] C2: A resposta 200 do login **não** inclui cabeçalho `X-User-Token` e **não** coloca o JWT em `Authorization`.
  - Prova: `./mvnw test -Dtest=AuthControllerTest#validLoginReturnsTheToken && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#validLoginReturnsTokenWithClaims,LoginAuthApiTokenIT#userTokenUsesItsOwnHeaderBesideTheApiToken`. Depois do Landing, esses testes afirmam `header().doesNotExist("X-User-Token")` (ou equivalente MockMvc) e ausência de JWT em `Authorization` na resposta 200. `AuthControllerTest` sozinho (H2/Mockito) não fecha o critério.

- [ ] C3: O valor de `token` do corpo, enviado no cabeçalho de **pedido** `X-User-Token`, é aceito pelo filtro numa rota que exige usuário: `POST /v1/curators/places` segue 201 para curador ativo, 403 para usuário comum e 401 sem token. `GET /v1/users/{id}` não fecha este critério.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#curatorPlaceAccessFollowsRoleAndActiveFlag`. A prova lê `token` do corpo do login (`AuthAcceptance.tokenOf`) e reenvia esse valor em `X-User-Token`. `LoginMainConfigIT` não entra aqui: `GET /v1/users/{id}` é público.

- [ ] C4: Com `REQUIRE_API_TOKEN=true`, o login exige `Authorization: Bearer <API_ACCESS_TOKEN>` e continua devolvendo o JWT só no corpo `token`. O pedido seguinte usa os dois cabeçalhos.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthApiTokenIT#missingApiTokenIsRejectedBeforeLogin,LoginAuthApiTokenIT#userTokenUsesItsOwnHeaderBesideTheApiToken,LoginAuthApiTokenIT#curatorPlaceAccessFollowsRoleAndActiveFlag`. Depois do Landing, o 200 com API token afirma corpo `token` e ausência de `X-User-Token` na resposta; o fluxo de curadoria reenvia o `token` do corpo junto com o Bearer da API.

- [ ] C5: 401, 422 e 429 do login não emitem JWT no corpo nem em `X-User-Token`. 401 de credencial permanece genérico.
  - Prova: `./mvnw test -Dtest=AuthControllerTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#wrongPasswordAndUnknownEmailReturnIdentical401,LoginAuthIT#invalidLoginAndSignupBodiesReturn422,LoginRateLimitIT#emailLockoutReturns429EvenWithCorrectPassword`. Depois do Landing, 401/422/429 do login afirmam corpo sem campo `token` e resposta sem cabeçalho `X-User-Token`. O 401 de credencial continua a mensagem genérica `Invalid email or password`.

- [ ] C6: OpenAPI do login declara 200 com `LoginResponse.token`. O scheme `userJwt` continua cabeçalho de pedido `X-User-Token`. O 200 do login não declara cabeçalho de resposta `X-User-Token`.
  - Prova: `./mvnw test -Dtest=OpenApiDocsSmokeTest`. Depois do Landing, o smoke afirma que o 200 de `/v1/auth/login` referencia `LoginResponse` com propriedade `token`, que `userJwt` permanece header de pedido `X-User-Token`, e que o 200 do login não declara cabeçalho de resposta `X-User-Token`.

- [ ] C7: README e `docs/remote-deploy.md` descrevem os dois passos: ler `token` do corpo; enviar `X-User-Token` nas chamadas seguintes. Bearer permanece o token da API.
  - Prova: inspeção de `README.md` e `docs/remote-deploy.md` no diff `origin/develop...HEAD`; o texto cita `POST /v1/auth/login`, campo `token` do corpo e cabeçalho de pedido `X-User-Token`; Bearer continua `API_ACCESS_TOKEN`. A tabela de env do README permanece contínua.

- [ ] C8: Nenhuma migration nova. V1–V46 intactas. Schema inalterado.
  - Prova: `git diff origin/develop...HEAD -- src/main/resources/db/migration` vazio; `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#migrationsStartAtV23WithoutSecrets`

- [ ] C9: ITs de aceite contra Postgres real migrado pelo Flyway. `./mvnw clean verify` verde.
  - Prova: inspeção de `LoginAuthIT`, `LoginAuthApiTokenIT` e `LoginRateLimitIT` com `PostgresItSupport` e Flyway ligado; `./mvnw clean verify` com `IT_DATASOURCE_*`. Mockito, H2 ou `AuthControllerTest` sozinhos não fecham o aceite.

- [ ] C10: Nenhum arquivo exclusivo da #83 (`AdminBootstrap`, reset) ou da #88 (`RequireUserAuthenticationFilter`, ordem 401/422) entra neste Landing. Arquivos compartilhados (`README.md`, `docs/remote-deploy.md`, `AuthAcceptance`, `AuthFlowBase`) só mudam para o contrato do token. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: `git diff --name-only origin/develop...HEAD` confrontado com o Landing do `plan.md`; `AdminBootstrap`, `RequireUserAuthenticationFilter` e `JwtUserAuthenticationConfig` fora do diff; `invalidLoginAndSignupBodiesReturn422` não muda a ordem 401/422 da #88; inspeção dos arquivos do Landing sem comentário/javadoc de comportamento; `wc -l` nos arquivos tocados ≤ 1000

## Lean-checks do plano

- Criteria 1–10 têm C1–C10.
- Decisão A–D permanece: login 200 devolve `{ "token" }`; `X-User-Token` é cabeçalho de pedido; app mobile fora deste repositório; #83/#88 fora do contrato 200.
- Conferência independente em 31/12/2026: `GET /v1/users/{id}` é público e saiu da prova do critério 3; provas C2/C4/C5/C6 passam a exigir as afirmações que falham se o contrato sumir; overlap de `README.md`/`docs/remote-deploy.md` com a #83 e de `AuthAcceptance`/`AuthFlowBase` com a #88 ficou explícito.
- Mobile: `AxiosAdapter` em `voy-app-react-native` (`develop`) devolve só `{ statusCode, body }`; `HttpResponse` não expõe cabeçalhos. Manter o corpo preserva o cliente.
- Esta sessão não implementa o Landing e não altera `src/`.

## Handoff

- Plano: specs/99-login-token-contract/plan.md
- Landing: OpenAPI do login, README, `docs/remote-deploy.md`, `docs/changes/2026-12-31-login-token-contract.md`, ITs/controller tests que lêem `token` do corpo e recusam `X-User-Token` na resposta do login
- Fora de escopo: emitir JWT no cabeçalho de resposta; reset do admin (#83); `RequireUserAuthenticationFilter` e 401/422 (#88); app mobile; migration; refresh/logout
- Integração: branch `fix/99-login-token-contract` a partir de `develop` @`6fcf079`. Sem PR nesta sessão. Se a #83 ou a #88 entrar em `develop` antes de um PR futuro, mergear `develop` e preservar o reset e a ordem 401/422.
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; esta sessão só fecha o plano e os checks
