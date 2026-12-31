# Checks — Registro suspeito na busca (Issue #97)

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: Com `ordination = Mais avaliados`, um lugar com `userRatingsTotal` abaixo de `voy.places.search.min-ratings-for-rank` (default 10) não fica à frente de um lugar com nota menor e volume no mínimo, só porque a nota crua é maior. Caso do QA: 4,5/1316 vem antes de 5,0/2.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest,SearchRatingConfidenceTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchSuspiciousRecordsHttpPostgresTest#mostRatedPrefersHighVolumeOverPerfectLowVolume`

- [ ] C2: Com o mínimo default, `userRatingsTotal = 10` ainda ranqueia pela nota; `9` não ranqueia pela nota. Nota nula ou volume nulo não ranqueia pela nota. Desempate: distância.
  - Prova: `./mvnw test -Dtest=SearchRatingConfidenceTest,SearchPlacesServiceTest#mostRatedTreatsNineRatingsAsUnrankedAndTenAsRanked`

- [ ] C3: `Mais comentados` continua ordenando por `userRatingsTotal` desc e distância. `Mais próximo` (default) continua ordenando por distância. O mínimo de avaliações não esconde o lugar nessas duas ordens.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#mustOrderByMostCommented,SearchPlacesServiceTest#mustOrderByClosestByDefault,SearchPlacesServiceTest#lowVolumePlaceStillAppearsWhenClosestOrMostCommented`

- [ ] C4: Dois publicados com o mesmo `PlaceNameNormalizer.matchKey` e distância ≤ `duplicate-radius-meters` (default 50) aparecem uma vez na busca. O sobrevivente é o de maior `userRatingsTotal`; empate de volume, maior nota; empate de nota, menor `id`. Vale para origem Google.
  - Prova: `./mvnw test -Dtest=SearchDuplicateCollapserTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchSuspiciousRecordsHttpPostgresTest#sameNormalizedNameWithinFiftyMetersCollapsesToHighestVolume`

- [ ] C5: O par do QA ("Café da banca" 5,0/2 e "Café da Banca" 4,5/1316, ~5 m) devolve só o de 1.316 avaliações. A regra não cita esses nomes no código de produção.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchSuspiciousRecordsHttpPostgresTest#qaCafePairReturnsOnlyHighVolumeSurvivor`; `rg -n "Café da banca|Cafe da banca|Café da Banca" src/main/java` vazio

- [ ] C6: Distância > 50 m ou `matchKey` diferente: os dois continuam na lista. A #95 (nomes PT/EN distintos) fica fora.
  - Prova: `./mvnw test -Dtest=SearchDuplicateCollapserTest#keepsSameNameBeyondFiftyMetersAndDifferentNamesNearby`

- [ ] C7: Hit Google da busca que casa com sobrevivente publicado pelo critério 4 não cria linha nova via `saveIfAbsent`. Hit sem casamento continua gravando como hoje.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#googleHitMatchingPublishedSurvivorDoesNotPersist && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchSuspiciousRecordsHttpPostgresTest#googleDuplicateDoesNotInsertSecondRow`

- [ ] C8: A linha não sobrevivente **não** é apagada, despublicada nem fundida por esta issue. Some só da resposta da busca.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchSuspiciousRecordsHttpPostgresTest#collapsedDuplicateRemainsPublishedInPostgres`

- [ ] C9: A busca aplica `HardExclusionPolicy`: `PENDING_REVIEW`, `merged_into_id` preenchido, fechado permanente e coordenada inválida não entram.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#searchAppliesHardExclusionPolicy && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchSuspiciousRecordsHttpPostgresTest#searchHidesPendingMergedClosedAndInvalidCoordinates`

- [ ] C10: Contrato HTTP da busca permanece: query atual, 200/204/400, raio 5 km, página 20, `rating` e `userRatingsTotal` no JSON com os valores gravados.
  - Prova: `./mvnw test -Dtest=PlaceSearchControllerTest,SearchPlacesRadiusIntegrationTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchSuspiciousRecordsHttpPostgresTest#responseKeepsStoredRatingAndReviewCount`

- [ ] C11: Mínimo de avaliações e raio de duplicata lêem `voy.places.search.*`. Sem regra por destino e sem lista manual de lugares.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest#minRatingsAndDuplicateRadiusComeFromProperties`; `rg -n "Gramado|Canela|Café da banca" src/main/java/br/voy/domain/service/SearchPlacesService.java src/main/java/br/voy/domain/service/SearchDuplicateCollapser.java src/main/java/br/voy/domain/service/SearchRatingConfidence.java` vazio

- [ ] C12: Nenhuma migration V1–V46 é editada. Esta issue não adiciona migration. Independente de V47 nas irmãs #91/#96.
  - Prova: `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` vazio

- [ ] C13: ITs da issue contra Postgres real migrado pelo Flyway. Mockito ou H2 sozinhos não fecham os critérios 1, 4, 5, 7 e 8.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=SearchSuspiciousRecordsHttpPostgresTest`

- [ ] C14: `./mvnw clean verify` verde. `ArchitectureFitnessTest` e `OpenApiDocsSmokeTest` verdes.
  - Prova: `./mvnw test -Dtest=ArchitectureFitnessTest,OpenApiDocsSmokeTest && ./mvnw clean verify`

- [ ] C15: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/YAML tocado ≤ 1000

- [ ] C16: Nearby, discover, recommendations, LocalScore e o seed de teste da #96 ficam intocados neste Landing.
  - Prova: `git diff --name-only origin/develop...HEAD` sem `DiscoverPlacesService`, `GetNearbyPlacesService`, `GetRecommendedPlacesService`, `LocalScoreCalculator`, `LocalRelevanceComparator`, `V21__seed_default_recommended_places.sql`, `V22__refresh_default_recommended_places.sql`

## Lean-checks do plano

- Criteria 1–16 têm C1–C16.
- Decisões A–G de 31/12/2026 estão fechadas no Problem, Flow, Impact, Surface, Landing, Criteria e em Decisões acordadas.
- Não há lista "Decisões em aberto".
- A regra é genérica: mínimo de avaliações no ranking e colapso por nome normalizado + 50 m. Sem ação por lugar.
- Overlap anotado: #80/#82 ranking local-first fora; #95 nomes distintos fora; #96 seed de teste fora; #94/#86 paginação fora.
- Sem migration. V47 não é reservada por esta issue.

## Handoff

- Plano: specs/97-suspicious-records/plan.md
- Landing: `SearchPlacesService`, `SearchDuplicateCollapser`, `SearchRatingConfidence`, `SearchPlacesProperties`, `HardExclusionPolicy` (reuso), `application.yaml`, ITs Postgres
- Fora de escopo: ação manual no par do QA, LocalScore/discover/nearby (#80/#82), duplicata PT/EN (#95), seed `ChIJSpaceAdvCanelaTest01` (#96), paginação da busca (#94/#86), fusão persistida, migration
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; esta sessão só fecha o plano e os checks
