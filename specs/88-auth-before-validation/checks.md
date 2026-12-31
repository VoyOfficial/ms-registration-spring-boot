# Checks — Autenticar antes de validar o corpo

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: Sem `X-User-Token`, com corpo `{}`, `POST /v1/admin/curators`, `POST /v1/curators/places` e `PUT /v1/curators/places/{id}/tripadvisor-mapping` respondem **401**, não 422. Com `REQUIRE_API_TOKEN=true`, o `Authorization: Bearer` da API vai junto.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AuthBeforeValidationIT#unauthenticatedInvalidBodiesReturn401,LoginAuthIT#unauthenticatedInvalidProtectedBodiesReturn401,LoginAuthApiTokenIT#unauthenticatedInvalidProtectedBodiesReturn401`

- [ ] C2: O mesmo 401 vale para JWT expirado, assinatura inválida, sem `exp`, `iss`/`aud` errado, valor malformado ou `X-User-Token` em branco, mesmo com corpo inválido.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AuthBeforeValidationIT#invalidJwtWithInvalidBodyReturns401`

- [ ] C3: O 401 sem login e corpo inválido tem status, `message` `Missing or invalid user token` e corpo canônico iguais ao 401 sem login e corpo válido. Sem mapa `errors` de validação.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AuthBeforeValidationIT#unauthenticated401BodyMatchesValidPayload401`

- [ ] C4: `GET /v1/curators/places` e `POST /v1/admin/places/dedup/{id}/resolve` sem JWT também respondem **401** antes da validação (dedup com `{}` deixa de ser 400 nesse caso).
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AuthBeforeValidationIT#listAndDedupWithoutJwtReturn401`

- [ ] C5: Com JWT válido, corpo inválido continua **422** em `POST /v1/admin/curators`, `POST /v1/curators/places` e `PUT /v1/curators/places/{id}/tripadvisor-mapping`. Dedup com admin e `{}` continua **400** nesta issue.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AuthBeforeValidationIT#authenticatedInvalidBodiesKeepValidationStatus`

- [ ] C6: Com JWT válido e corpo válido, 201/200/403/409 seguem a #72 (admin cria curador; curador ativo cura; usuário comum e curador inativo recebem 403). Mapping com curador ativo e corpo válido continua **200**.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#adminCreatesCuratorAtomically,LoginAuthIT#curatorPlaceAccessFollowsRoleAndActiveFlag,TripadvisorMappingIT`

- [ ] C7: `POST /v1/auth/login` e `POST /v1/users` com corpo inválido e sem `X-User-Token` continuam **422**.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#invalidLoginAndSignupBodiesReturn422,AuthBeforeValidationIT#publicLoginAndSignupInvalidBodiesStay422`

- [ ] C8: Com `REQUIRE_API_TOKEN=true`, API token ausente numa rota protegida continua **401** da API, mesmo com corpo inválido, e a mensagem permanece `Missing or invalid API access token`.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AuthBeforeValidationIT#missingApiTokenBeatsUserAuthAndValidation`

- [ ] C9: Papel insuficiente com JWT válido e corpo **inválido** continua o status de validação (422/400), não 403. Papel insuficiente com corpo válido continua **403**.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AuthBeforeValidationIT#wrongRoleInvalidBodyKeepsValidationStatus,LoginAuthIT#curatorPlaceAccessFollowsRoleAndActiveFlag`

- [ ] C10: `JwtUserAuthenticationFilter` segue opcional nas rotas públicas. Nearby/search/recommendations sem `X-User-Token` não passam a 401.
  - Prova: `./mvnw test -Dtest=RequireUserAuthenticationFilterTest`; `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AuthBeforeValidationIT#publicPlaceReadsStayOpenWithoutUserJwt`

- [ ] C11: ITs desta issue (`AuthBeforeValidationIT`) rodam contra Postgres real migrado pelo Flyway (V46) via `PostgresItSupport`. Mockito ou H2 sozinhos não fecham o critério. `./mvnw clean verify` verde com `IT_DATASOURCE_*`.
  - Prova: inspeção de `AuthBeforeValidationIT` com `PostgresItSupport` e Flyway ligado; `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AuthBeforeValidationIT && ./mvnw clean verify`

- [ ] C12: Nenhuma migration V1–V46 é editada. Esta issue não adiciona `V47`. `ExceptionHandlerAdvice` não é editado.
  - Prova: `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration src/main/java/br/voy/application/advice/ExceptionHandlerAdvice.java` vazio

- [ ] C13: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java tocado ≤ 1000

- [ ] C14: Testes `@SpringBootTest` das rotas protegidas que exercitam 201/200/403/422 enviam JWT. `LoginAuthIT`, `LoginAuthApiTokenIT` e `LoginMainConfigIT` continuam verdes.
  - Prova: `./mvnw test -Dtest=AdminCuratorControllerTest,CuratorPlaceControllerTest,PlaceDedupAdminControllerTest,CuratorPlaceJwtAuthenticationTest,NearbyV2AdminHttpPostgresTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT,LoginAuthApiTokenIT,LoginMainConfigIT,TripadvisorMappingIT`

## Handoff

- Plano: specs/88-auth-before-validation/plan.md
- Landing: `RequireUserAuthenticationFilter`, `JwtUserAuthenticationConfig`, `AuthBeforeValidationIT`, ajuste de `AuthAcceptance`, `AuthFlowBase` e dos `@SpringBootTest` das rotas protegidas
- Fora de escopo: `ExceptionHandlerAdvice` e 400 vs 422 (#89), gate global no `JwtUserAuthenticationFilter`, papel no filtro, migration/`V47`, login no header (#99), reset da senha do admin (#83)
- Overlap: #89 edita `ExceptionHandlerAdvice`; esta branch não toca esse arquivo. Dedup autenticado com `{}` permanece 400 até a #89.
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; esta sessão só fecha o plano e os checks
