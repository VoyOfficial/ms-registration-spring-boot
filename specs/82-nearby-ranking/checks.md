# Checks — Nearby usa o ranking local-first

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: Com `voy.places.v2.nearby-enabled=true`, `GET /v1/places` ordena pelo `LocalRelevanceComparator` (locais por LocalScore → demais → em observação por hotspot/distância), não só por distância. Distância permanece filtro do raio. A prova HTTP usa os quatro grupos no mesmo raio.
  - Prova: `./mvnw test -Dtest=GetNearbyPlacesLocalRankingTest,NearbyLocalRankingHttpPostgresTest#localGroupsOutrankDistanceOrder`

- [ ] C2: Um lugar `is_local=true` mais longe, com LocalScore maior, sai antes de um não local mais perto, quando ambos estão no raio de `GET /v1/places`.
  - Prova: `./mvnw test -Dtest=NearbyLocalRankingHttpPostgresTest#fartherLocalOutranksCloserNonLocal`

- [ ] C3: A resposta do nearby inclui `isLocal`, `origin`, `inObservation` e `lastResort` coerentes com o `Place` de domínio; o item local não sai com `isLocal=false` só porque o serviço remontou o `Place`. `lastResort` no nearby não ganha o overlay do discover.
  - Prova: `./mvnw test -Dtest=NearbyLocalRankingHttpPostgresTest#nearbyResponseKeepsLocalAndOrigin`

- [ ] C4: Contrato V1 permanece com a flag ligada: raio padrão 5 km, página 20, token inválido **400** + `DefaultResponse`, e o nearby não herda raio 10 km nem token **422** do discover.
  - Prova: `./mvnw test -Dtest=V1NearbyContractTest,NearbyV2V1FlagHttpPostgresTest,NearbyLocalRankingHttpPostgresTest#invalidTokenStays400AndFiveKmDefaultHolds`

- [ ] C5: Com ranking ligado, a página 2 continua a ordem local, sem repetir nem pular id da página 1. A fixture tem ordem local diferente da ordem só por distância. Token da versão só-distância, com ranking ligado, responde **400**.
  - Prova: `./mvnw test -Dtest=NearbyLocalRankingHttpPostgresTest#secondPageContinuesLocalOrder,NearbyLocalRankingHttpPostgresTest#oldDistanceTokenIs400WhenRankingOn,NearbyPaginationTokenTest`

- [ ] C6: Flag desligada restaura a ordem por distância, id e `googlePlaceId` e o token V1 atual (VERSION 2, cursor de distância).
  - Prova: `./mvnw test -Dtest=GetNearbyPlacesLocalRankingTest#flagOffKeepsDistanceOrder,NearbyPaginationTokenTest,NearbyV2V1HttpPostgresTest`

- [ ] C7: Default de produção da flag é `true` e o serviço lê a propriedade. Env `VOY_PLACES_V2_NEARBY_ENABLED` sobrescreve. O yaml de teste permanece `false`.
  - Prova: `./mvnw test -Dtest=NearbyRankingFlagConfigTest,NearbyLocalRankingHttpPostgresTest#fartherLocalOutranksCloserNonLocal,GetNearbyPlacesLocalRankingTest#flagOffKeepsDistanceOrder`. `NearbyRankingFlagConfigTest` lê o yaml de produção (default `true` + env) e o yaml de teste (`false`).

- [ ] C8: Página incompleta ainda completa com o Google da V1; os hits entram na mesma ordem local e nas exclusões duras já existentes. A prova é IT HTTP + Postgres com a flag ligada.
  - Prova: `./mvnw test -Dtest=NearbyLocalRankingHttpPostgresTest#googleFillIsReorderedByLocalRelevance`

- [ ] C9: Esta issue não altera LocalScore, `is_local`, `is_chain`, filtro de tipo, discover, ingestão nem jobs.
  - Prova: o diff `develop..HEAD` não edita `LocalScoreCalculator`, `LocalPlaceSignals`, `LocalRelevanceComparator`, `HardExclusionPolicy`, `DiscoverPlacesService` nem jobs de ingestão. `./mvnw test -Dtest=LocalRelevanceComparatorTest,DiscoverPlacesServiceTest`

- [ ] C10: Nenhuma migration V1–V46 é editada. Esta issue não adiciona V47.
  - Prova: o diff `develop..HEAD` em `src/main/resources/db/migration/` está vazio.

- [ ] C11: ITs da ordem e dos campos V2 rodam contra Postgres migrado pelo Flyway. Mockito ou H2 sozinhos não fecham o critério.
  - Prova: `./mvnw test -Dtest=NearbyLocalRankingHttpPostgresTest` com `IT_DATASOURCE_*` apontando ao Postgres real.

- [ ] C12: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção do diff de `GetNearbyPlacesService` e `NearbyPaginationToken`; `wc -l` desses arquivos e dos testes novos.

- [ ] C13: `./mvnw clean verify` verde com `IT_DATASOURCE_*`. `ArchitectureFitnessTest` e `ApiDocumentationValidatorTest` verdes. Os testes Mockito atuais de nearby seguem verdes sem Spring injetar a flag.
  - Prova: `./mvnw test -Dtest=ArchitectureFitnessTest,ApiDocumentationValidatorTest,GetNearbyPlacesServiceTest,HardExclusionListsTest && ./mvnw clean verify`

## Handoff

- Plano: specs/82-nearby-ranking/plan.md
- Landing: `GetNearbyPlacesService`, `NearbyPaginationToken`, `application.yaml` (`voy.places.v2.nearby-enabled`), OpenAPI da operação nearby se a descrição mudar, `README.md` (`VOY_PLACES_V2_NEARBY_ENABLED`), testes `GetNearbyPlacesLocalRankingTest`, `NearbyLocalRankingHttpPostgresTest`, `NearbyPaginationTokenTest`, `NearbyRankingFlagConfigTest`, `NearbyV2V1FlagHttpPostgresTest`
- Fora de escopo: fórmula LocalScore / `is_local` / filtro de tipo (#80), base própria e jobs (#81), discover, search, recommendations, app mobile, migration V47, lista manual de hotspot, seed de curador
- Verificador: `/speckit.verify` numa sessão que não implementou este código
