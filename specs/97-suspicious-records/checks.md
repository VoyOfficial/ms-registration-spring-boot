# Checks — Registro suspeito na busca (Issue #97)

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

Provas HTTP+Postgres desta issue usam `*HttpPostgresTest` no Surefire (`./mvnw test`), com `IT_DATASOURCE_*` e `NearbyV2PostgresSupport`. Failsafe 2.22 só executa `*IT` / `IT*` / `*ITCase`; `-Dit.test=SearchSuspiciousRecordsHttpPostgresTest` não roda teste nenhum.

- [x] C1: Com `ordination = Mais avaliados`, um lugar com `userRatingsTotal` abaixo de `voy.places.search.min-ratings-for-rank` (default 10) não fica à frente de um lugar com volume no mínimo, mesmo que a nota crua seja maior ou que o lugar de pouco volume esteja mais perto. Caso do QA: 4,5/1316 vem antes de 5,0/2.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mostRatedKeepsHighVolumeAheadOfCloserPerfectLowVolume,SearchRatingConfidenceTest && ./mvnw test -Dtest=SearchSuspiciousRecordsHttpPostgresTest#mostRatedPrefersHighVolumeOverCloserPerfectLowVolume`

- [x] C2: Com o mínimo default, `userRatingsTotal = 10` ainda ranqueia pela nota; `9` não ranqueia pela nota. Nota nula ou volume nulo não ranqueia pela nota. Entre não ranqueáveis, e no empate de nota ranqueável, o desempate é distância.
  - Prova: `./mvnw test -Dtest=SearchRatingConfidenceTest,SearchPlacesServiceTest#mostRatedTreatsNineRatingsAsUnrankedAndTenAsRanked,SearchPlacesServiceTest#mostRatedOrdersUnrankedPlacesByDistance`

- [x] C3: `Mais comentados` continua ordenando por `userRatingsTotal` desc e distância. `Mais próximo` (default) continua ordenando por distância. O mínimo de avaliações não esconde o lugar nessas duas ordens.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustOrderByMostCommented,SearchPlacesServiceTest#mustOrderByClosestByDefault,SearchPlacesServiceTest#lowVolumePlaceStillAppearsWhenClosestOrMostCommented`

- [x] C4: O mesmo `googlePlaceId` aparece uma vez e conserva id e foto da linha persistida. Dois publicados com o mesmo `PlaceNameNormalizer.matchKey` e distância ≤ `duplicate-radius-meters` (default 50) do sobrevivente aparecem uma vez na busca. O sobrevivente é o de maior `userRatingsTotal`; empate de volume, maior nota; empate de nota, menor `id` (`id` nulo perde para `id` preenchido). Vale para origem Google. Encadeamento A–B e B–C dentro do raio não junta A com C se A–C passa do raio. Todo `googlePlaceId` e todo id interno do grupo entra em `shownPlaceIds` quando o sobrevivente é emitido. A página seguinte bloqueia o candidato cujo próprio `googlePlaceId` ou próprio id interno já foi mostrado. Lugar local sem `googlePlaceId` não se repete entre páginas, e a página seguinte traz resultados novos. Se o perdedor já saiu numa página só de banco, a página seguinte devolve o vencedor Google ainda não mostrado e não repete o perdedor.
  - Prova: `./mvnw test -Dtest=SearchDuplicateCollapserTest,SearchPlacesServiceTest#googleSurvivorWinsRegardlessOfHitOrderWhenPageWouldFill,SearchPlacesServiceTest#pageTwoKeepsRemainingDbAndGoogleHitAfterDbOnlyFirstPage,SearchPlacesServiceTest#pageTwoKeepsGooglePageOneLeftoversAndNextPageHits,SearchPlacesServiceTest#pageTwoReturnsGoogleWinnerWhenLeftoverDbRowLosesThePair,SearchPlacesServiceTest#pageTwoReturnsGoogleWinnerWhenGhostAlreadyFilledDbPage,SearchPlacesServiceTest#pageTwoDoesNotRepeatLocalPlacesWithoutGoogleId,SearchPlacesServiceTest#combinedSearchKeepsStoredIdAndPhotoForSameGooglePlaceId,SearchPlacesServiceTest#sameGooglePlaceIdAppearsOnceDespiteNameOrDistance,SearchPlacesServiceTest#googleHitDoesNotRestorePendingLocalPlace,SearchPlacesServiceTest#pageTwoReturnsGoogleWinnerWhoseNameDoesNotContainTheQuery,SearchPlacesServiceTest#searchCallsGoogleOnceWhenFirstGooglePageIsShort && ./mvnw test -Dtest=SearchSuspiciousRecordsHttpPostgresTest#sameNormalizedNameWithinFiftyMetersCollapsesToHighestVolume,SearchSuspiciousRecordsHttpPostgresTest#collapsedGooglePlaceIdDoesNotReturnOnNextPage,SearchSuspiciousRecordsHttpPostgresTest#googlePairCrossingPageBoundaryKeepsSameFirstPageForEitherHitOrder,SearchSuspiciousRecordsHttpPostgresTest#pageTwoKeepsRemainingDbAndGoogleHitAfterDbOnlyFirstPage,SearchSuspiciousRecordsHttpPostgresTest#pageTwoKeepsGooglePageOneLeftoversAndNextPageHits,SearchSuspiciousRecordsHttpPostgresTest#pageTwoReturnsGoogleWinnerWhenLeftoverDbRowLosesThePair,SearchSuspiciousRecordsHttpPostgresTest#pageTwoReturnsGoogleWinnerWhenGhostAlreadyFilledDbPage,SearchSuspiciousRecordsHttpPostgresTest#pageTwoDoesNotRepeatLocalPlacesWithoutGoogleId,SearchSuspiciousRecordsHttpPostgresTest#combinedSearchKeepsStoredIdAndPhotoForSameGooglePlaceId,SearchSuspiciousRecordsHttpPostgresTest#sameGooglePlaceIdAppearsOnceDespiteNameOrDistance,SearchSuspiciousRecordsHttpPostgresTest#pageTwoReturnsGoogleWinnerWhoseNameDoesNotContainTheQuery,SearchSuspiciousRecordsHttpPostgresTest#searchCallsGoogleOnceWhenFirstGooglePageIsShort`

- [x] C5: O par do QA ("Café da banca" 5,0/2 e "Café da Banca" 4,5/1316, ~5 m) devolve só o de 1.316 avaliações. A regra não cita esses nomes no código de produção.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#googleSurvivorWinsRegardlessOfHitOrderWhenPageWouldFill,SearchSuspiciousRecordsHttpPostgresTest#qaCafePairReturnsOnlyHighVolumeSurvivor,SearchSuspiciousRecordsHttpPostgresTest#qaCafePairFromGoogleQueryCafeReturnsOnlyHighVolumeSurvivor,SearchSuspiciousRecordsHttpPostgresTest#googlePairCrossingPageBoundaryKeepsSameFirstPageForEitherHitOrder`; `rg -n "Café da banca|Cafe da banca|Café da Banca" src/main/java` vazio

- [x] C6: Distância > 50 m do sobrevivente ou `matchKey` diferente: os dois continuam na lista, salvo quando os dois têm o mesmo `googlePlaceId`. A #95 (nomes PT/EN distintos) fica fora.
  - Prova: `./mvnw test -Dtest=SearchDuplicateCollapserTest#keepsSameNameBeyondFiftyMetersAndDifferentNamesNearby,SearchDuplicateCollapserTest#doesNotChainBeyondSurvivorRadius,SearchSuspiciousRecordsHttpPostgresTest#sameGooglePlaceIdAppearsOnceDespiteNameOrDistance`

- [x] C7: Hit Google da busca que casa pelo critério 4 e perde para o sobrevivente publicado não cria linha nova via `saveIfAbsent`. Hit que vence o grupo, ou hit sem casamento, continua gravando como hoje.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#googleHitLosingToPublishedSurvivorDoesNotPersist,SearchPlacesServiceTest#googleHitWinningPublishedGroupStillPersists && ./mvnw test -Dtest=SearchSuspiciousRecordsHttpPostgresTest#googleLoserDoesNotInsertSecondRow,SearchSuspiciousRecordsHttpPostgresTest#googleWinnerInsertsSurvivorRow`

- [x] C8: A linha não sobrevivente **não** é apagada, despublicada nem fundida por esta issue. Some só da resposta da busca.
  - Prova: `./mvnw test -Dtest=SearchSuspiciousRecordsHttpPostgresTest#collapsedDuplicateRemainsPublishedInPostgres`

- [x] C9: A busca aplica `HardExclusionPolicy` antes de `normalizePlace`: `PENDING_REVIEW`, `merged_into_id` preenchido, fechado permanente e coordenada inválida não entram. Hit Google com o mesmo `googlePlaceId` de linha local excluída também não entra.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#searchAppliesHardExclusionPolicy && ./mvnw test -Dtest=SearchSuspiciousRecordsHttpPostgresTest#searchHidesPendingMergedClosedAndInvalidCoordinates,SearchSuspiciousRecordsHttpPostgresTest#googleHitDoesNotRestorePendingLocalPlace,SearchPlacesServiceTest#googleHitDoesNotRestorePendingLocalPlace`

- [x] C10: Contrato HTTP da busca permanece: query atual, 200/204/400, raio 5 km, página 20, `rating` e `userRatingsTotal` no JSON com os valores gravados. OpenAPI de `ordination` cita o mínimo de avaliações em `Mais avaliados`.
  - Prova: `./mvnw test -Dtest=PlaceSearchControllerTest,SearchPlacesRadiusIntegrationTest,OpenApiDocsSmokeTest && ./mvnw test -Dtest=SearchSuspiciousRecordsHttpPostgresTest#responseKeepsStoredRatingAndReviewCount,SearchSuspiciousRecordsHttpPostgresTest#searchStillRespectsFiveKilometerRadiusAndPageSizeTwenty`

- [x] C11: Mínimo de avaliações e raio de duplicata lêem `voy.places.search.*` via `@Value` no `domain`. Sem regra por destino e sem lista manual de lugares. Sem `@ConfigurationProperties` em `infrastructure.config`.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#minRatingsAndDuplicateRadiusComeFromProperties,SearchSuspiciousRecordsPropertiesHttpPostgresTest#searchReadsMinRatingsAndDuplicateRadiusFromProperties,ArchitectureFitnessTest`; `rg -n "Gramado|Canela|Café da banca|ConfigurationProperties" src/main/java/br/voy/domain/service/SearchPlacesService.java src/main/java/br/voy/domain/service/SearchDuplicateCollapser.java src/main/java/br/voy/domain/service/SearchRatingConfidence.java` vazio; `test ! -f src/main/java/br/voy/infrastructure/config/SearchPlacesProperties.java`

- [x] C12: Nenhuma migration V1–V46 é editada. Esta issue não adiciona migration. Independente de V47 nas irmãs #91/#96.
  - Prova: `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` vazio

- [x] C13: ITs da issue contra Postgres real migrado pelo Flyway, classe `*HttpPostgresTest` no Surefire com `IT_DATASOURCE_*`. Failsafe só pega `*IT`. Mockito ou H2 sozinhos não fecham os critérios 1, 4, 5, 7, 8 e 10.
  - Prova: `./mvnw test -Dtest=SearchSuspiciousRecordsHttpPostgresTest,SearchSuspiciousRecordsPropertiesHttpPostgresTest`

- [x] C14: `./mvnw clean verify` verde com `IT_DATASOURCE_*`. `ArchitectureFitnessTest` e `OpenApiDocsSmokeTest` verdes. Mudança no caminho de busca exige o Gate 2 live de Places no DoD quando houver `PLACES_API_KEY` real.
  - Prova: `./mvnw test -Dtest=ArchitectureFitnessTest,OpenApiDocsSmokeTest && ./mvnw clean verify`; Gate 2: `PlacesApiClientIT` / smoke live se `PLACES_API_KEY` real estiver definida

- [x] C15: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/YAML tocado ≤ 1000

- [x] C16: Nearby, discover, recommendations, LocalScore, o seed de teste da #96 e as fotos da #98 ficam intocados neste Landing.
  - Prova: `git diff --name-only origin/develop...HEAD` sem `DiscoverPlacesService`, `GetNearbyPlacesService`, `GetRecommendedPlacesService`, `LocalScoreCalculator`, `LocalRelevanceComparator`, `V21__seed_default_recommended_places.sql`, `V22__refresh_default_recommended_places.sql`

## Lean-checks do plano

- Criteria 1–16 têm C1–C16.
- Decisões A–G de 31/12/2026 estão fechadas no Problem, Flow, Impact, Surface, Landing, Criteria e em Decisões acordadas.
- Não há lista "Decisões em aberto".
- A regra é genérica: mínimo de avaliações no ranking e colapso por nome normalizado + 50 m do sobrevivente. Sem ação por lugar.
- Overlap anotado: #80/#82 ranking local-first fora; #95 nomes distintos fora; #96 seed de teste fora; #98 fotos fora; #94/#86 paginação fora.
- Sem migration. V47 não é reservada por esta issue.
- Conferência independente em `4bf44ba`: Failsafe não executa `*HttpPostgresTest`; `@ConfigurationProperties` em `infrastructure.config` quebra `ArchitectureFitnessTest`; `Mais avaliados` precisa pôr ranqueável na frente mesmo se o 5,0/2 estiver mais perto; persistência não pode recusar o hit Google que vence o grupo; colapso não pode encadear além do raio nem deixar o `googlePlaceId` perdedor voltar na página seguinte.
- Conferência independente em `f52c8cb` contra `develop` `6fcf079`: Criteria 4, Flow e Landing passam a citar a página só de banco, o lookup `findExistingGooglePlaceIds` e a regra da rodada 4 (vencedor Google ainda não mostrado depois do fantasma já emitido). As provas C4 já cobriam esse caso.

## Handoff

- Plano: specs/97-suspicious-records/plan.md
- Landing: `SearchPlacesService.java`, `SearchDuplicateCollapser.java`, `SearchRatingConfidence.java`, `PlaceRepository.java`, `PlaceJpaRepository.java`, `RelationalPlaceRepository.java`, `SearchPlacesRequest.java`, `HardExclusionPolicy.java` (reuso), `application.yaml`, `SearchPlacesServiceTest.java`, `SearchDuplicateCollapserTest.java`, `SearchRatingConfidenceTest.java`, `SearchSuspiciousRecordsHttpPostgresTest.java`, `SearchSuspiciousRecordsPropertiesHttpPostgresTest.java`, `MapPlaceRepository.java`, `OpenApiDocsSmokeTest.java`
- Fora de escopo: ação manual no par do QA, LocalScore/discover/nearby (#80/#82), duplicata PT/EN (#95), seed `ChIJSpaceAdvCanelaTest01` (#96), fotos (#98), paginação da busca (#94/#86), fusão persistida, migration, `*Properties` em `infrastructure.config`
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: já no branch; esta sessão confere plano, checks, Landing e provas contra o código da rodada 4
