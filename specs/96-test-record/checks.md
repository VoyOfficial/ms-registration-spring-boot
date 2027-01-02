# Checks — Registro de teste Space Adventure Canela

Provas para `/speckit.verify`. Implementação nesta branch; o verificador independente ainda não rodou.

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [x] C1: A origem do registro em produção é o seed Flyway `V21` (linha 93), reforçado pela janela da `V22` (linha 24). Não é insert de teste no banco de produção nem insert manual no Render.
  - Prova: inspeção de `src/main/resources/db/migration/V21__seed_default_recommended_places.sql` (id `ChIJSpaceAdvCanelaTest01`) e `V22__refresh_default_recommended_places.sql` (mesmo id); `src/test/resources/application.yaml` com Flyway desligado e H2; `RecommendedPlacesIntegrationTest` semeia H2 via `RecommendedPlacesTestData`

- [x] C2: V1–V46, inclusive V21 e V22, permanecem byte a byte iguais às de `develop` @ `6fcf079`. A limpeza entra só numa migration nova.
  - Prova: `git diff origin/develop...HEAD -- src/main/resources/db/migration` não altera nenhum arquivo V1–V46; `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` lista só o arquivo novo (V47 ou a versão renumerada)

- [x] C3: Depois do Flyway até a migration nova, `registration.place` não tem `google_place_id = 'ChIJSpaceAdvCanelaTest01'`. Os dez outros ids da V21 continuam presentes. A seed intacta é a linha com identidade V21 completa, `origin = GOOGLE`, o id de teste, `merged_into_id` vazio e nenhuma linha absorvida.
  - Prova: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47DeletesIntactSeedWithoutAbsorbedRows,RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47RemovesTestPlaceAndDependents`

- [x] C4: A migration nova é idempotente. Apaga a seed só quando ela está intacta, não absorvida, com identidade V21 completa e sem nenhuma linha absorvida. Nos outros casos só limpa o `google_place_id` de teste e o vínculo Google de teste. Nunca aposenta, apaga ou reatribui linha real. A prova migra até a versão anterior e reexecuta o SQL na segunda passagem.
  - Prova: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceMigrationTest`

- [x] C5: `GET /v1/places/recommendations` em Gramado (`latitude=-29.3746`, `longitude=-50.8764`) num Postgres migrado até a versão nova não devolve `ChIJSpaceAdvCanelaTest01`. A prova é HTTP nesse banco, não só SQL.
  - Prova: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceHttpPostgresTest`

- [x] C6: Nearby (`GET /v1/places`) e discover (`GET /v1/places/discover`) no mesmo banco não devolvem esse id. `status = false` sozinho não seria suficiente, porque essas listas não filtram `status`. Snapshot de discover que cite o id interno ignora lugar ausente.
  - Prova: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceHttpPostgresTest`; inspeção de `PlaceJpaRepository.findNearbyPlacesByCoordinates` e `findByBoundingBox` sem filtro de `status`; `DiscoverPlacesService.pageFrozen` ignora id ausente

- [x] C7: Fixture de teste em `src/test` pode continuar usando o id sintético. Produção não lê `src/test/resources`.
  - Prova: `git diff origin/develop...HEAD -- src/test/java/br/voy/testsupport/RecommendedPlacesTestData.java src/test/resources/db/seed/recommended-places-issue-31.sql` vazio; `src/main/resources/application.yaml` aponta Flyway para `classpath:db/migration`

- [x] C8: Migration Flyway com versão maior que 46 não insere `google_place_id` contendo `Test`. Citar o id histórico num `DELETE` de limpeza é permitido.
  - Prova: `./mvnw test -Dtest=FlywayMigrationTestPlaceIdGuardTest`

- [x] C9: Esta issue não altera `GET /v1/places/{placeId}` (#84) nem `POST /v1/places/search` (#97). Testes de detalhe da #84 que usam `ChIJSpaceAdvCanelaTest01` só valem enquanto a linha existir; esta issue não edita esses testes.
  - Prova: `git diff origin/develop...HEAD -- src/main/java/br/voy/domain/service/GetPlaceDetailsService.java src/main/java/br/voy/domain/service/SearchPlacesService.java src/main/java/br/voy/application/controller/PlaceController.java src/test/java/br/voy/domain/service/GetPlaceDetailsServiceTest.java` vazio

- [x] C10: Testes de migration e HTTP desta issue rodam contra Postgres real migrado pelo Flyway (`IT_DATASOURCE_*` / `NearbyV2PostgresSupport`). H2, Mockito ou repositório em memória sozinhos não fecham o critério.
  - Prova: `RemoveSpaceAdventureCanelaTestPlaceMigrationTest` e `RemoveSpaceAdventureCanelaTestPlaceHttpPostgresTest` usam `NearbyV2PostgresSupport` / `IT_DATASOURCE_*`; `RefreshDefaultRecommendedPlacesMigrationTest` em H2 não é a prova de C3–C6

- [x] C11: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção da migration nova e dos testes; `wc -l` em cada arquivo do Landing ≤ 1000

- [x] C12: `./mvnw clean verify` verde com `IT_DATASOURCE_*`.
  - Prova: `./mvnw clean verify`

- [x] C13: Se um lugar real sem Google id absorveu a seed e herdou `ChIJSpaceAdvCanelaTest01`, a V47 mantém o sobrevivente e os dados dele, zera esse `google_place_id` e remove só o vínculo Google de teste. A seed absorvida permanece PUBLISHED e fundida. Nunca aposenta, apaga ou reatribui linha real.
  - Prova: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47KeepsSurvivorThatInheritedTestGoogleId`

- [x] C14: Se a seed V21 absorveu um ou mais lugares reais, inclusive um filho `GOOGLE` sem `google_place_id`, a V47 não apaga a seed, não move OSM nem Tripadvisor, não aposenta a seed e não solta os filhos. A seed fica PUBLISHED. Cada filho conserva os dependentes que já estavam nele. A Tripadvisor da própria seed não é copiada para o filho. Só o id de teste e o vínculo Google de teste somem. Trade-off aceito: com linha absorvida, Space Adventure Canela pode continuar nas listas, porque a V47 nunca aposenta linha real.
  - Prova: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47KeepsPublishedSeedSurvivorWithoutMovingChildLinks,RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47KeepsPublishedSeedWithGoogleChildMissingGoogleId,RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47RemovesTestPlaceAndDependents,RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47KeepsTwoChildrenOwnDependents`

- [x] C15: Cadeias seed → mid → root e seed → Fonte → root mantêm mid, Fonte e root. Uma seed absorvida que ainda segura o id de teste permanece PUBLISHED e fundida, sem apagar o sobrevivente. Seed absorvida com campos alterados não faz a V47 apagar o sobrevivente real. Só o id de teste e o vínculo Google de teste são limpos.
  - Prova: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47KeepsSeedMidRootChain,RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47KeepsSeedFonteRootChain,RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47KeepsPublishedMergedSeedStillHoldingTestGoogleId,RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47KeepsRealHolderWhenAbsorbedSeedDrifted`

- [x] C16: Um sobrevivente GOOGLE que só herdou `ChIJSpaceAdvCanelaTest01` permanece publicado e sem o id de teste.
  - Prova: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47KeepsExactIdentityGoogleSurvivor,RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47KeepsDriftedSeedHoldingTestGoogleId`

- [x] C17: Um lugar GOOGLE recomendado, sem Google id, que absorveu a seed e herdou o id de teste, permanece publicado; a seed absorvida permanece fundida e o id de teste some.
  - Prova: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47KeepsRecommendedGoogleSurvivorThatInheritedTestId`

- [x] C18: A Fonte sem Google id que absorveu a seed e herdou o id de teste permanece publicada; a seed absorvida permanece fundida.
  - Prova: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47KeepsFonteWithoutGoogleIdThatInheritedTestId`

- [x] C19: Um sobrevivente com identidade V21 que absorveu a seed derivada permanece publicado.
  - Prova: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47KeepsIdentitySurvivorThatAbsorbedDriftedSeed`

- [x] C20: Seed derivada com filho GOOGLE sem id: o filho e a seed ficam publicados; nada é aposentado.
  - Prova: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47LeavesDriftedSeedAndGoogleChildPublished`

- [x] C21: Detentor real sem filhos, só com o vínculo Google de teste, não é apagado.
  - Prova: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47KeepsLonelyRealHolderOfTestGoogleId`

- [x] C22: Seed derivada também nas coordenadas, absorvida por sobrevivente com identidade V21: o sobrevivente segue PUBLISHED e nada é aposentado.
  - Prova: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceMigrationTest#v47KeepsIdentitySurvivorThatAbsorbedFullyDriftedSeed`

## Implementação

- `./mvnw test -Dtest=FlywayMigrationTestPlaceIdGuardTest,RemoveSpaceAdventureCanelaTestPlaceMigrationTest,RemoveSpaceAdventureCanelaTestPlaceHttpPostgresTest`: 23 tests, 0 failures
- `./mvnw clean verify` com `IT_DATASOURCE_*`: Surefire 598/0/0/0, Failsafe 60/0/0/2, BUILD SUCCESS
- Postgres migrado: Flyway 47; `ChIJSpaceAdvCanelaTest01` ausente; 10 ids V21 restantes
- Com linha absorvida: seed permanece PUBLISHED; só o id e o vínculo de teste são limpos

## Handoff

- Plano: specs/96-test-record/plan.md
- Landing: `V47__remove_space_adventure_canela_test_place.sql`, `RemoveSpaceAdventureCanelaTestPlaceMigrationTest`, `RemoveSpaceAdventureCanelaTestPlaceHttpPostgresTest`, `FlywayMigrationTestPlaceIdGuardTest`
- Fora de escopo: editar V1–V46, #84 detalhe local, #97 Café da banca, fixtures `src/test`, OpenAPI, pull request
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Decisões adotadas: A1 DELETE só da seed intacta, B1 FKs da seed no caminho limpo, C1 guard Flyway (INSERT, não DELETE), D1 fixtures intactas, E1 V47 renumerável, F1 só o id Test, G1 snapshot intacto, H1 sem #84/#97
