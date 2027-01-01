# Checks — Dedup resolve devolve 422 em erro de validação

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: `POST /v1/admin/places/dedup/{id}/resolve` com corpo `{}` e admin autenticado responde **422**, `StandardError` com `error=Validation`, `message=Validation Error` e `errors.decision`. O mesmo vale para `decision` vazio ou só espaço. A reprodução da issue (`POST /api/registration/v1/admin/places/dedup/999999999/resolve`, corpo `{}`, sem `X-User-Token`) também responde **422**.
  - Prova: `./mvnw test -Dtest=DedupResolveValidationHttpPostgresTest#dedupResolveBlankDecisionReturns422,DedupResolveValidationHttpPostgresTest#dedupResolveIssueReproductionReturns422,PlaceDedupAdminControllerTest#blankDecisionReturns422`

- [ ] C2: A URI de produção com context-path `/api/registration/v1/admin/places/dedup/{id}/resolve` também cai no 422 (o advice remove o prefixo antes de classificar). A prova MockMvc envia essa URI com `.contextPath("/api/registration")`; sem isso o dispatcher devolve 404 e o advice nem classifica o path.
  - Prova: `./mvnw test -Dtest=DedupResolveValidationHttpPostgresTest#dedupResolveIssueReproductionReturns422,PlaceDedupAdminControllerTest#blankDecisionWithContextPathReturns422,PlaceDedupAdminControllerTest#prefixedUriWithoutContextPathReturns404`

- [ ] C3: Decisão presente e diferente de `MERGE` / `KEEP_SEPARATE` continua **422** com `dedup.decision.invalid`.
  - Prova: `./mvnw test -Dtest=DedupResolveValidationHttpPostgresTest#dedupResolveUnknownDecisionReturns422`

- [ ] C4: Resolve válido continua **200**; sem JWT com corpo válido continua **401**; não-admin continua **403**; candidato inexistente **404**; par já resolvido **409**.
  - Prova: `./mvnw test -Dtest=NearbyV2AdminHttpPostgresTest#dedupResolveHttp,DedupResolveValidationHttpPostgresTest#dedupResolveUnknownCandidateReturns404`

- [ ] C5: Login, `POST /v1/users`, `POST /v1/admin/curators`, `POST /v1/curators/places` e `PUT /v1/curators/places/{placeId}/tripadvisor-mapping` continuam **422** em Bean Validation inválida.
  - Prova: `./mvnw test -Dtest=AuthControllerTest#invalidLoginBodyReturns422,UserControllerTest#dontShouldToRegistryUser,AdminCuratorControllerTest#invalidCuratorBodyReturns422,CuratorPlaceControllerTest#blankCuratorBodyReturns422 && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=TripadvisorMappingIT`

- [ ] C6: `POST /v1/places` com corpo inválido continua **400**. Esta issue não padroniza todas as rotas.
  - Prova: `./mvnw test -Dtest=PlaceControllerTest#dontShouldToRegistryRecommendationPlaceWhenToReceiveInvalidRequest`

- [ ] C7: Esta issue não altera a ordem autenticação vs validação. Sem `X-User-Token` e corpo inválido, o resolve devolve **422** (status de validação), não **401**. A #88 trata o 401.
  - Prova: `./mvnw test -Dtest=DedupResolveValidationHttpPostgresTest#dedupResolveIssueReproductionReturns422`; inspeção do diff de `ExceptionHandlerAdvice` sem filtro/interceptor novo; `git diff origin/develop...HEAD -- src/main/java` sem arquivo de segurança além do advice e da descrição OpenAPI do resolve

- [ ] C8: OpenAPI do POST de resolve declara 422. `./mvnw clean verify` verde. A prova HTTP da issue roda contra Postgres migrado pelo Flyway, sem repositório em memória e sem Mockito como única prova.
  - Prova: `./mvnw test -Dtest=DedupResolveValidationHttpPostgresTest#dedupResolveBlankDecisionReturns422,DedupResolveValidationHttpPostgresTest#dedupResolveIssueReproductionReturns422,OpenApiDocsSmokeTest,ArchitectureFitnessTest && ./mvnw clean verify`

- [ ] C9: Nenhuma migration V1–V46 é editada. Esta issue não adiciona V47.
  - Prova: `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` vazio

- [ ] C10: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL/YAML tocado ≤ 1000

- [ ] C11: O diff de `ExceptionHandlerAdvice` limita-se ao reconhecimento do path de dedup em `usesUnprocessableValidation`. Handlers de 401/403 e a lista/prefixo já existentes permanecem.
  - Prova: `git diff origin/develop...HEAD -- src/main/java/br/voy/application/advice/ExceptionHandlerAdvice.java`

## Lean-checks do plano

- Criteria 1–11 têm C1–C11.
- Conferência independente em `9d242d7`: o `{}` atual no resolve ainda é **400**; `POST /v1/curators/places` com `{}` já é **422**.
- MockMvc com URI `/api/registration/...` **sem** `.contextPath("/api/registration")` responde **404**; com `.contextPath`, o advice vê `$.path` de produção. O plano e o C2 agora exigem esse par.
- A reprodução da issue não manda `X-User-Token`. C1 e C7 passam a exigir **422** nesse POST, contra Postgres Flyway.
- Criteria 1 pedia `decision` só com espaço; o Landing agora inclui `{"decision":" "}`.
- C8 cita o IT Postgres da issue, não só o smoke OpenAPI.
- Decisões A–F adotadas em 31/12/2026 estão fechadas no Problem, Flow, Impact, Surface, Landing, Criteria e na seção Decisões acordadas.
- Não há lista "Decisões em aberto".
- A restringe o 422 ao path de resolve do dedup; Tripadvisor permanece no prefixo de curadoria.
- D deixa a ordem auth/validação para a #88; depois deste fix o furo de ordem no resolve continua **422**, não **401**.
- E recusa V47.
- F exige IT no Postgres Flyway.
- Landing cita overlap mínimo com a #88 em `ExceptionHandlerAdvice`.
- Gates do projeto no plano: Postgres real + Flyway, `./mvnw clean verify`, sem comentário/javadoc de comportamento, teto de 1000 linhas, sem migration.
- A implementação já está no branch: advice, OpenAPI, fixture, classe Postgres dedicada e helper 422.
- Lean-checks em `5ebeda96` alinhou tasks, Handoff e `docs/changes` à classe `DedupResolveValidationHttpPostgresTest`. A URI prefixada sem `.contextPath` ganhou a prova `prefixedUriWithoutContextPathReturns404`.
- jscpd no range `origin/develop...HEAD` fica acima de 7% porque `ExceptionHandlerAdvice.java` entra inteiro no conjunto e já media 13.76% em `develop`. O review confirmou que essa duplicação é pré-existente. Esta issue não reescreve o advice para baixar o número; o diff de produção continua só em `usesUnprocessableValidation` e na descrição OpenAPI 422.

## Handoff

- Plano: specs/89-dedup-422/plan.md
- Landing: `ExceptionHandlerAdvice.usesUnprocessableValidation`, `PlaceDedupAdminController` (descrição OpenAPI 422), `NearbyV2HttpPostgresFixture`, `DedupResolveValidationHttpPostgresTest`, `ValidationErrorAssertions`, `NearbyV2AdminHttpPostgresTest`, `PlaceDedupAdminControllerTest`, `CuratorPlaceControllerTest`, `OpenApiDocsSmokeTest`, `TripadvisorMappingIT`, `AuthControllerTest`, `UserControllerTest`, `AdminCuratorControllerTest`, `PlaceControllerTest`, `ArchitectureFitnessTest`, `docs/changes/2026-12-31-dedup-resolve-validation-422.md`
- Fora de escopo: #88 (auth antes da validação), 422 global, mapping Tripadvisor além da regressão, migration, `PlaceDedupResolveService`
- Integração: overlap só no advice com a #88; reconciliar no merge
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: já no branch; próximo passo é `/speckit.verify`
