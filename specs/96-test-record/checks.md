# Checks — Registro de teste Space Adventure Canela

Provas para `/speckit.verify`. A implementação ainda não rodou nesta branch: todos os itens começam abertos.

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: A origem do registro em produção é o seed Flyway `V21` (linha 93), reforçado pela janela da `V22` (linha 24). Não é insert de teste no banco de produção nem insert manual no Render.
  - Prova: inspeção de `src/main/resources/db/migration/V21__seed_default_recommended_places.sql` (id `ChIJSpaceAdvCanelaTest01`) e `V22__refresh_default_recommended_places.sql` (mesmo id); `src/test/resources/application.yaml` com Flyway desligado e H2; `RecommendedPlacesIntegrationTest` semeia H2 via `RecommendedPlacesTestData`

- [ ] C2: V1–V46, inclusive V21 e V22, permanecem byte a byte iguais às de `develop` @ `6fcf079`. A limpeza entra só numa migration nova.
  - Prova: `git diff origin/develop...HEAD -- src/main/resources/db/migration/V1__create_schema_if_not_exists.sql src/main/resources/db/migration/V21__seed_default_recommended_places.sql src/main/resources/db/migration/V22__refresh_default_recommended_places.sql src/main/resources/db/migration/V46__login_attempt.sql` vazio; `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` lista só o arquivo novo (V47 ou a versão renumerada)

- [ ] C3: Depois do Flyway até a migration nova, `registration.place` não tem `google_place_id = 'ChIJSpaceAdvCanelaTest01'`. Os dez outros ids da V21 continuam presentes.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=RemoveSpaceAdventureCanelaTestPlaceMigrationTest`

- [ ] C4: A migration nova é idempotente e apaga dependentes com FK sem cascade (`place_source_link` da V27 incluso) antes de apagar o lugar.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=RemoveSpaceAdventureCanelaTestPlaceMigrationTest`

- [ ] C5: `GET /v1/places/recommendations` em Gramado (`latitude=-29.3746`, `longitude=-50.8764`) num Postgres migrado até a versão nova não devolve `ChIJSpaceAdvCanelaTest01`.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=RemoveSpaceAdventureCanelaTestPlaceMigrationTest` (consulta HTTP ou SQL no mesmo banco migrado, conforme o teste nomear)

- [ ] C6: Nearby/discover no mesmo banco não devolvem esse id. `status = false` sozinho não seria suficiente, porque essas listas não filtram `status`.
  - Prova: o mesmo IT afirma ausência da linha; inspeção de `PlaceJpaRepository.findNearbyPlacesByCoordinates` e `findByBoundingBox` sem filtro de `status`

- [ ] C7: Fixture de teste em `src/test` pode continuar usando o id sintético. Produção não lê `src/test/resources`.
  - Prova: `git diff origin/develop...HEAD -- src/test/java/br/voy/testsupport/RecommendedPlacesTestData.java src/test/resources/db/seed/recommended-places-issue-31.sql` vazio; `application.yaml` de produção aponta Flyway para `classpath:db/migration`

- [ ] C8: Migration Flyway com versão maior que 46 não introduz `google_place_id` contendo `Test`.
  - Prova: `./mvnw test -Dtest=FlywayMigrationTestPlaceIdGuardTest`

- [ ] C9: Esta issue não altera `GET /v1/places/{placeId}` (#84) nem `POST /v1/places/search` (#97).
  - Prova: `git diff origin/develop...HEAD -- src/main/java/br/voy/domain/service/GetPlaceDetailsService.java src/main/java/br/voy/domain/service/SearchPlacesService.java src/main/java/br/voy/application/controller/PlaceController.java` vazio

- [ ] C10: ITs desta issue rodam contra Postgres 18 migrado pelo Flyway (`IT_DATASOURCE_*`). H2, Mockito ou repositório em memória sozinhos não fecham o critério.
  - Prova: `RemoveSpaceAdventureCanelaTestPlaceMigrationTest` usa `NearbyV2PostgresSupport` / `IT_DATASOURCE_*`; `RefreshDefaultRecommendedPlacesMigrationTest` em H2 não é a prova de C3–C5

- [ ] C11: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção da migration nova e dos testes; `wc -l` em cada arquivo do Landing ≤ 1000

- [ ] C12: `./mvnw clean verify` verde com `IT_DATASOURCE_*`.
  - Prova: `./mvnw clean verify`

## Handoff

- Plano: specs/96-test-record/plan.md
- Landing: migration Flyway nova, `RemoveSpaceAdventureCanelaTestPlaceMigrationTest`, `FlywayMigrationTestPlaceIdGuardTest`
- Fora de escopo: editar V1–V46, #84 detalhe local, #97 Café da banca, fixtures `src/test`, OpenAPI, pull request
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Decisões adotadas: A1 DELETE, B1 FKs primeiro, C1 guard Flyway, D1 fixtures intactas, E1 V47 renumerável, F1 só o id Test, G1 snapshot intacto, H1 sem #84/#97
