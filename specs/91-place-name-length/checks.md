# Checks — Salvar lugar do Google com nome acima de 50 caracteres

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

`*IT` roda no Failsafe. `*PostgresTest` e `*ControllerTest` rodam no Surefire (`./mvnw test`). Failsafe com `-Dit.test=DiscoverHttpPostgresTest` não executa esses testes.

- [ ] C1: Depois do Flyway até V47, `registration.place.name` é `varchar(255)`. Insert do nome `Toda Hora Borges de Medeiros: Restaurante, Conveniência e Delivery` (66 caracteres) não falha.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceGoogleTextLengthIT#nameColumnAcceptsQaGoogleName`

- [ ] C2: `POST /v1/places/search?place=&latitude=&longitude=` com Google stub devolvendo esse nome responde **200**, grava a linha com o nome completo e não loga falha de persistência por overflow.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceGoogleTextLengthIT#searchPersistsFullGoogleName`

- [ ] C3: Nearby (`saveIfAbsent`) grava o mesmo nome completo no Postgres migrado.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceGoogleTextLengthIT#nearbySaveIfAbsentPersistsFullGoogleName`

- [ ] C4: `address` é `varchar(255)`. `saveIfAbsent` grava endereço Google com mais de 100 caracteres por inteiro. Fallback deixa de gravar `substring(0, 100)`.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceGoogleTextLengthIT#addressLongerThan100Persists` e `./mvnw test -Dtest=NearbyV2Round16HttpPostgresTest`

- [ ] C5: `city` e `contact` são `varchar(255)`. Registry grava cidade com 32 caracteres e telefone com mais de 20.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceGoogleTextLengthIT#registryPersistsLongCityAndContact`

- [ ] C6: `google_types` é `TEXT`. Join de tipos Google persiste sem `value too long`.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceGoogleTextLengthIT#googleTypesPersistAsText`

- [ ] C7: Fallback discover reusa linha OSM cujo nome gravado é o clip histórico `substring(0, 50)` do nome Google longo, e a linha OSM passa a guardar o nome completo depois do match.
  - Prova: `./mvnw test -Dtest=DiscoverHttpPostgresTest#fallbackMatchesClippedLongName,DiscoverHttpPostgresTest#closedFallbackClosesClippedLongOsmName`

- [ ] C8: `POST /v1/curators/places` com `CuratorPlaceRequest` continua recusando nome com 51 caracteres (**422**).
  - Prova: `./mvnw test -Dtest=CuratorPlaceControllerTest#curatorNameLongerThan50Still422`

- [ ] C9: Nome com 256 caracteres não derruba o persist: grava 255. V1–V46 não são editadas. A migration nova não contém segredo.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceGoogleTextLengthIT#nameLongerThan255IsClipped` e `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` sem `V1`–`V46`

- [ ] C10: ITs da issue rodam contra Postgres real migrado pelo Flyway (`ddl-auto=none`). H2 e Mockito sozinhos não fecham o critério.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceGoogleTextLengthIT`

- [ ] C11: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL tocado ≤ 1000. `DiscoverHttpPostgresTest` está em 923 linhas: prova nova de overflow fica no `PlaceGoogleTextLengthIT`

- [ ] C12: `./mvnw clean verify` verde com `IT_DATASOURCE_*`. Testes V2 de clip 50/100 são atualizados para o novo contrato e ficam verdes.
  - Prova: `./mvnw clean verify` e `./mvnw test -Dtest=NearbyV2Round16HttpPostgresTest,DiscoverHttpPostgresTest`

- [ ] C13: Depois da V47 no Postgres migrado, não há view em `registration`; PK, uniques e `idx_place_visibility_lat_lon` seguem válidos; o `ALTER TYPE` não reescreve `registration.place` no schema Flyway sem view.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceGoogleTextLengthIT#widenedColumnsKeepIndexesAndHaveNoViews`

## Handoff

- Plano: specs/91-place-name-length/plan.md
- Landing: `V47__widen_place_google_text.sql`, `PlaceRowDefaults`, `PlacePersistService`, `OwnBasePlaceMatcher`, `PlaceModel.googleTypes`, `PlaceGoogleTextLengthIT`, testes V2 de clip, `CuratorPlaceControllerTest`
- Fora de escopo: irmãs #80–#90 e #92–#99, alargar `state`/`document`/`category`/`google_place_id`/`about`, subir `@Size` da curadoria, PR, merge, comentário GitHub
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; esta sessão só revisou o plano e os checks, sem código de produção
