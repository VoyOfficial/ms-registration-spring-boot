# Checks — Paginação da busca: ordem global entre páginas

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: Na ordem padrão (`Mais próximo` / `ordination` ausente), a menor distância da página 2 é **maior ou igual** à maior distância da página 1. O cenário do QA (página 1 termina ~2,08 km e a página 2 começa ~0,05 km) deixa de ocorrer.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustKeepClosestOrderAcrossPagesWhenGoogleLaterPageHasNearerHit && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchPlacesPaginationIT#pageTwoDoesNotRestartCloserDistances`

- [ ] C2: A concatenação das páginas é exatamente o ranking global da `ordination` pedida sobre o conjunto coletado na primeira página (local dentro de 5 km; mais Google dentro de 5 km só quando a página local não encheu), deduplicado por `googlePlaceId`.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustEmitPagesAsSlicesOfTheCombinedSortedSet,SearchPlacesServiceTest#mustEmitPagesAsSlicesOfTheLocalSortedSetWhenGoogleIsSkipped,SearchPlacesServiceTest#mustKeepSnapshotOrderWhenFindPlacesByIdsDoesNotPreserveOrder && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchPlacesPaginationIT#continuationKeepsSnapshotOrderWhenFindByIdsReturnsPrimaryKeyOrder`

- [ ] C3: `Mais avaliados` e `Mais comentados` também preservam a ordem global entre páginas (rating ou `userRatingsTotal` da página 2 não supera o último item da página 1, com o desempate da decisão G).
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustKeepMostRatedOrderAcrossPages,SearchPlacesServiceTest#mustKeepMostCommentedOrderAcrossPages,SearchPlacesServiceTest#mustKeepMostRatedOrderWhenGoogleLaterPageHasHigherRating,SearchPlacesServiceTest#mustKeepMostCommentedOrderWhenGoogleLaterPageHasMoreComments`

- [ ] C4: Página local com pelo menos 20 lugares elegíveis **não** chama Google na primeira página; o ranking congelado é o conjunto local coletado. Página local incompleta ainda consulta o Google, e um hit Google mais perto pode entrar na página 1.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustSkipGoogleWhenDbFillsPage,SearchPlacesServiceTest#mustPlaceNearerGoogleHitOnFirstPageWhenLocalPageIsShort && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchPlacesPaginationIT#fullLocalPageDoesNotCallGoogle`

- [ ] C5: A continuação com `nextPageToken` válido da mesma busca **não** chama `GooglePlacesPort.textSearch` (nem `textSearchWithoutPhotos`).
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustNotCallGoogleOnValidContinuation && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchPlacesPaginationIT#continuationDoesNotCallGoogle`

- [ ] C6: Quando a página local não enche, a primeira página esgota o Text Search até 3 páginas ou até o Google não devolver token. Retry de token ainda não aceito: primeira tentativa imediata, depois `2 s` + `2 s`. No máximo 3 Text Search por busca nova; continuações somam 0.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustWalkGoogleTextSearchPagesUntilExhaustedOrCap,SearchPlacesServiceTest#mustRetryGoogleTextSearchWhenPageTokenIsNotReady,SearchPlacesServiceTest#mustSkipGoogleWhenDbFillsPage`

- [ ] C7: Places a mais de 5 km continuam fora, inclusive hits do Google. Filtro `types` e persistência `saveIfAbsent` permanecem.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustIgnoreHigherRatedPlacesOutsideSearchRadius,SearchPlacesServiceTest#mustFilterByPortugueseTypeLabels,SearchPlacesServiceTest#mustSupplementFromGoogleTextSearchWithoutDuplicates,SearchPlacesRadiusIntegrationTest`

- [ ] C8: Zero resultados na primeira busca continua **204**. Continuação vazia continua **200** com lista vazia. Query sem `place`/`latitude`/`longitude` continua **400**. Token omitido, vazio ou em branco (`isBlank()`) continua primeira página.
  - Prova: `./mvnw test -Dtest=PlaceSearchControllerTest#mustReturn204WhenSearchHasZeroResults,PlaceSearchControllerTest#mustReturn200EmptyWhenSearchContinuationHasNoItems,PlaceSearchControllerTest#mustReturn400WhenSearchMissingLatitudeOrLongitude,PlaceSearchControllerTest#mustReturn400WhenSearchPlaceIsBlank,SearchPlacesServiceTest#mustTreatBlankTokenAsFirstPage`

- [ ] C9: Snapshot e ordem sobrevivem a restart da JVM no mesmo Postgres migrado. Token expirado, snapshot sumido, token adulterado ou de outra busca responde **400** `error.places.pagination.token.invalid` e não chama Google.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchPlacesPaginationIT#orderSurvivesNewSpringContextOnSamePostgres,SearchPlacesPaginationIT#expiredOrMissingSnapshotReturns400,SearchPlacesPaginationIT#invalidTokenReturns400WithoutGoogle`

- [ ] C10: Token de continuação fica amarrado a `place`, coordenadas (4 casas), `types` e `ordination`. Token de outra busca responde **400**, não continua o ranking anterior e não vira primeira página.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustRejectContinuationWhenSearchBindingChanges && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchPlacesPaginationIT#bindingMismatchReturns400` — o teste de unidade e o IT recusam mudança de `place`, coordenadas, `types` e `ordination`

- [ ] C11: ITs da issue contra Postgres real + Flyway. `./mvnw clean verify` verde. Mockito sozinho não fecha C1/C5/C9.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchPlacesPaginationIT && ./mvnw clean verify`

- [ ] C12: Nenhuma migration V1–V46 é editada. A migration do snapshot não contém segredo e usa V47 ou o próximo número livre no merge. Esta branch não implementa a união/fotos da #92 nem o 400 de recomendações da #86.
  - Prova: `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` contém só a migration nova do snapshot (`V47__search_snapshot.sql` ou o próximo número livre); V1–V46 intactas; migration sem senha/chave; `git diff origin/develop...HEAD -- src/main/java/br/voy/domain/service/GetRecommendedPlacesService.java` vazio; o diff de busca não introduz união nearby por categoria nem `photo-budget-ms`

- [ ] C13: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL/YAML tocado ≤ 1000

- [ ] C14: Nearby, discover e recommendations mantêm o contrato e a paginação atuais.
  - Prova: `./mvnw test -Dtest=GetNearbyPlacesServiceTest,DiscoverPlacesServiceTest,GetRecommendedPlacesServiceTest,PlaceSearchControllerTest`

- [ ] C15: Snapshot: TTL 1800 s, teto 200, purge/evict no `put` pelo índice `expires_at`, sem job agendado. Coleta de até 3 páginas Google só ocorre com página local incompleta, sem download de foto de ranking, e o retry de token fica no máximo em 8 s de espera.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustSkipGoogleWhenDbFillsPage,SearchPlacesServiceTest#mustWalkGoogleTextSearchPagesUntilExhaustedOrCap && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchPlacesPaginationIT#snapshotExpiresAndCapEvictsOldest`; inspeção de `JdbcSearchSnapshotAdapter` (purge no `put`, sem `@Scheduled`) e de que a coleta Google do ranking não chama `getPlacePhotos` / `mapResults` por hit

- [ ] C16: OpenAPI do 400 da busca cita `error.places.pagination.token.invalid`. Gate 2 Places live IT verde na implementação.
  - Prova: `./mvnw test -Dtest=OpenApiDocsSmokeTest` e, na implementação, `RUN_PLACES_LIVE_IT=true ./scripts/run-places-live-it.sh`

## Lean-checks do plano

- Criteria 1–16 têm C1–C16.
- Decisões A–M adotadas em 31/12/2026 estão fechadas no Problem, Flow, Impact, Surface, Landing, Criteria e na seção Decisões acordadas.
- Não há lista "Decisões em aberto".
- A exige coleta de todas as páginas do Text Search (teto 3) antes de paginar, só quando a página local não enche.
- B exige snapshot na próxima migration livre, sem reutilizar `discover_snapshot`.
- C pula Google quando a página local enche; o ranking congelado usa o que a primeira página coletou (#92 vence).
- D/E: token inválido, expirado, snapshot sumido ou vínculo diferente → 400; `isBlank()` = primeira página (#86 vence).
- K limita 3 Text Search, sem foto de ranking, retry de token ≤ 8 s.
- H/L: TTL 1800, teto 200, purge no `put`, V47 ou próximo número livre no merge.
- Gates do projeto: Postgres real + Flyway, `./mvnw clean verify`, sem comentário/javadoc de comportamento, teto de 1000 linhas, sem segredo.

## Handoff

- Plano: specs/94-search-pagination-order/plan.md
- Landing: `SearchPlacesService`, `SearchSnapshot`, `SearchSnapshotPort`, `SearchPaginationToken`, `JdbcSearchSnapshotAdapter`, migration do snapshot, OpenAPI 400 em `PlaceController`, `SearchPlacesServiceTest`, `SearchPlacesPaginationIT`, `OpenApiDocsSmokeTest`
- Fora de escopo: união/fotos/#92, 400 de recomendações/#86, nearby/discover/recommendations, campo `query` no body, edição de V1–V46
- Integração: mergear `develop` se #86 ou #92 entrarem antes de um PR futuro; renumerar a migration se V47 já existir; esta sessão não abre PR
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; esta sessão só fecha o plano e os checks
