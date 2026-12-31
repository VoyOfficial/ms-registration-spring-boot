# Checks — Paginação da busca: ordem global entre páginas

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: Na ordem padrão (`Mais próximo` / `ordination` ausente), a menor distância da página 2 é **maior ou igual** à maior distância da página 1. O cenário do QA (página 1 termina ~2,08 km e a página 2 começa ~0,05 km) deixa de ocorrer.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustKeepClosestOrderAcrossPagesWhenGoogleLaterPageHasNearerHit && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchPlacesPaginationIT#pageTwoDoesNotRestartCloserDistances`

- [ ] C2: A concatenação das páginas é exatamente o ranking global da `ordination` pedida sobre o conjunto combinado (banco + Google dentro de 5 km, deduplicado por `googlePlaceId`).
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustEmitPagesAsSlicesOfTheCombinedSortedSet`

- [ ] C3: `Mais avaliados` e `Mais comentados` também preservam a ordem global entre páginas (rating ou `userRatingsTotal` da página 2 não supera o último item da página 1, com o desempate da decisão G).
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustKeepMostRatedOrderAcrossPages,SearchPlacesServiceTest#mustKeepMostCommentedOrderAcrossPages`

- [ ] C4: Um hit do Google mais perto que os matches locais entra na página 1 quando pertence ao topo do ranking, mesmo que o banco já tivesse 20 lugares dentro de 5 km.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustPlaceNearerGoogleHitOnFirstPageEvenWhenDbFillsPageSize`

- [ ] C5: A continuação com `nextPageToken` válido da mesma busca **não** chama `GooglePlacesPort.textSearch`.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustNotCallGoogleOnValidContinuation && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchPlacesPaginationIT#continuationDoesNotCallGoogle`

- [ ] C6: A primeira página esgota o Text Search até 3 páginas ou até o Google não devolver token, com retry de token ainda não aceito.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustWalkGoogleTextSearchPagesUntilExhaustedOrCap,SearchPlacesServiceTest#mustRetryGoogleTextSearchWhenPageTokenIsNotReady`

- [ ] C7: Places a mais de 5 km continuam fora, inclusive hits do Google. Filtro `types` e persistência `saveIfAbsent` permanecem.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustIgnoreHigherRatedPlacesOutsideSearchRadius,SearchPlacesServiceTest#mustFilterByPortugueseTypeLabels,SearchPlacesServiceTest#mustSupplementFromGoogleTextSearchWithoutDuplicates,SearchPlacesRadiusIntegrationTest`

- [ ] C8: Zero resultados na primeira busca continua **204**. Continuação vazia continua **200** com lista vazia. Query sem `place`/`latitude`/`longitude` continua **400**.
  - Prova: `./mvnw test -Dtest=PlaceSearchControllerTest#mustReturn204WhenSearchHasZeroResults,PlaceSearchControllerTest#mustReturn200EmptyWhenSearchContinuationHasNoItems,PlaceSearchControllerTest#mustReturn400WhenSearchMissingLatitudeOrLongitude,PlaceSearchControllerTest#mustReturn400WhenSearchPlaceIsBlank`

- [ ] C9: Snapshot e ordem sobrevivem a restart da JVM no mesmo Postgres migrado (V47). Token expirado ou snapshot sumido segue a decisão D (hoje: primeira página, até a #86).
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchPlacesPaginationIT#orderSurvivesNewSpringContextOnSamePostgres,SearchPlacesPaginationIT#missingSnapshotFollowsCurrentInvalidTokenBehavior`

- [ ] C10: Token de continuação fica amarrado a `place`, coordenadas (4 casas), `types` e `ordination`. Token de outra busca não continua o ranking anterior.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustNotContinueRankingWhenSearchBindingChanges`

- [ ] C11: ITs da issue contra Postgres real + Flyway. `./mvnw clean verify` verde. Mockito sozinho não fecha C1/C5/C9.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchPlacesPaginationIT && ./mvnw clean verify`

- [ ] C12: Nenhuma migration V1–V46 é editada. V47 não contém segredo. Esta branch não implementa #86 nem #92.
  - Prova: `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` contém só `V47__search_snapshot.sql`; `git diff origin/develop...HEAD -- src/main/java/br/voy/domain/service/SearchPlacesService.java` não introduz `InvalidPaginationTokenException` se a #86 ainda não estiver em `develop`; V47 sem senha/chave

- [ ] C13: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL/YAML tocado ≤ 1000

- [ ] C14: Nearby, discover e recommendations mantêm o contrato e a paginação atuais.
  - Prova: `./mvnw test -Dtest=GetNearbyPlacesServiceTest,DiscoverPlacesServiceTest,GetRecommendedPlacesServiceTest,PlaceSearchControllerTest`

## Lean-checks do plano

- Criteria 1–14 têm C1–C14.
- Decisões A–J adotadas em 31/12/2026 estão fechadas no Problem, Flow, Impact, Surface, Landing, Criteria e na seção Decisões acordadas.
- Não há lista "Decisões em aberto".
- A exige coleta de todas as páginas do Text Search (teto 3) antes de paginar.
- B exige snapshot V47, sem reutilizar `discover_snapshot`.
- C exige Google na primeira página mesmo com 20 hits locais.
- D deixa o status de token inválido com a #86.
- Overlap #92 registrado: primeira página pode chamar mais Google; continuação não chama.
- Gates do projeto: Postgres real + Flyway, `./mvnw clean verify`, sem comentário/javadoc de comportamento, teto de 1000 linhas, sem segredo.

## Handoff

- Plano: specs/94-search-pagination-order/plan.md
- Landing: `SearchPlacesService`, `SearchSnapshot`, `SearchSnapshotPort`, `SearchPaginationToken`, `JdbcSearchSnapshotAdapter`, `V47__search_snapshot.sql`, `SearchPlacesServiceTest`, `SearchPlacesPaginationIT`
- Fora de escopo: #86 (token inválido), #92 (refetch de foto/Google), nearby/discover/recommendations, campo `query` no body, edição de V1–V46
- Integração: mergear `develop` se #86 ou #92 entrarem antes de um PR futuro; esta sessão não abre PR
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; esta sessão só fecha o plano e os checks
