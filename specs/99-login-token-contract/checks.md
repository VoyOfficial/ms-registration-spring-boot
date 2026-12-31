# Checks — Contrato do token no login

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: `POST /v1/auth/login` com credencial válida responde **200** e o JSON traz `token` com JWT HMAC-SHA256, claims `userId`, `exp`, `iat`, `iss=voy-ms-registration`, `aud=voy-app` e validade de 1 hora.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#validLoginReturnsTokenWithClaims`

- [ ] C2: A resposta 200 do login **não** inclui cabeçalho `X-User-Token` e **não** coloca o JWT em `Authorization`.
  - Prova: `./mvnw test -Dtest=AuthControllerTest#validLoginReturnsTheToken && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#validLoginReturnsTokenWithClaims`

- [ ] C3: O valor de `token` do corpo, enviado no cabeçalho de **pedido** `X-User-Token`, é aceito pelo filtro; chamada autenticada de usuário segue 200/201 conforme a rota.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#curatorPlaceAccessFollowsRoleAndActiveFlag,LoginMainConfigIT`

- [ ] C4: Com `REQUIRE_API_TOKEN=true`, o login exige `Authorization: Bearer <API_ACCESS_TOKEN>` e continua devolvendo o JWT só no corpo `token`. O pedido seguinte usa os dois cabeçalhos.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthApiTokenIT`

- [ ] C5: 401, 422 e 429 do login não emitem JWT no corpo nem em `X-User-Token`. 401 de credencial permanece genérico.
  - Prova: `./mvnw test -Dtest=AuthControllerTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#wrongPasswordAndUnknownEmailReturnIdentical401,LoginAuthIT#invalidLoginAndSignupBodiesReturn422,LoginRateLimitIT#emailLockoutReturns429EvenWithCorrectPassword`

- [ ] C6: OpenAPI do login declara 200 com `LoginResponse.token`. O scheme `userJwt` continua cabeçalho de pedido `X-User-Token`. O 200 do login não declara cabeçalho de resposta `X-User-Token`.
  - Prova: `./mvnw test -Dtest=OpenApiDocsSmokeTest`

- [ ] C7: README e `docs/remote-deploy.md` descrevem os dois passos: ler `token` do corpo; enviar `X-User-Token` nas chamadas seguintes. Bearer permanece o token da API.
  - Prova: inspeção de `README.md` e `docs/remote-deploy.md` no diff `develop...HEAD`; o texto cita `POST /v1/auth/login`, campo `token` e cabeçalho de pedido `X-User-Token`

- [ ] C8: Nenhuma migration nova. V1–V46 intactas. Schema inalterado.
  - Prova: `git diff develop...HEAD -- src/main/resources/db/migration` vazio; `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#migrationsStartAtV23WithoutSecrets`

- [ ] C9: ITs de aceite contra Postgres real migrado pelo Flyway. `./mvnw clean verify` verde.
  - Prova: `./mvnw clean verify`

- [ ] C10: Nenhum arquivo da #83 ou da #88 entra neste Landing. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: `git diff develop...HEAD --name-only` confrontado com o Landing do `plan.md`; `AdminBootstrap` e a ordem 401/422 das rotas autenticadas fora do diff; `wc -l` nos arquivos tocados

## Handoff

- Plano: specs/99-login-token-contract/plan.md
- Landing: OpenAPI do login, README, `docs/remote-deploy.md`, `docs/changes/2026-12-31-login-token-contract.md`, ITs/controller tests que lêem `token` do corpo e recusam `X-User-Token` na resposta do login
- Fora de escopo: emitir JWT no cabeçalho de resposta; #83; #88; app mobile; migration; refresh/logout
- Verificador: `/speckit.verify` numa sessão que não implementou este código
