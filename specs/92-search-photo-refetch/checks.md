# Checks — Busca local-first e reuso de foto (Issue #92)

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [x] C1: Com 20 lugares publicados no raio de 5 km cujo `google_types` contém `restaurant`, foto principal já em `place_photos` e nome sem o termo `restaurante`, `POST /v1/places/search?place=restaurante&latitude=-23.5614&longitude=-46.6559` devolve 200 com 20 itens e não chama `textSearch`, `textSearchWithoutPhotos` nem `fetchListPhoto`. A união local deduplica por `googlePlaceId`.
  - Prova: `./mvnw test -Dtest=SearchPhotoRefetchHttpPostgresTest` (Postgres migrado; o caso de 20 restaurants afirma 200, 20 itens e `never()` nos três métodos do porto). `./mvnw test -Dtest=SearchPlacesServiceTest` cobre o skip e o dedup da união com `findNearbyPlacesByCoordinates` stubado.
- [x] C2: A segunda chamada idêntica também não chama Google nem baixa foto; `photo` vem do banco.
  - Prova: `./mvnw test -Dtest=SearchPhotoRefetchHttpPostgresTest` (segunda POST idêntica: `never()` em `textSearch`, `textSearchWithoutPhotos` e `fetchListPhoto`; `photo` base64 igual ao seed).
- [x] C3: Termo livre (`Pizza`, `Hard Rock`) continua no match por nome; 20 hits de nome no raio pulam o Google, como hoje. Body `types` só filtra; não une nearby por categoria.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest,SearchPlacesRadiusIntegrationTest,PlaceSearchFilterMapperTest` (`Pizza`/`Hard Rock` sem token de categoria; skip com página de nome cheia verifica `never()` em `textSearch` e `textSearchWithoutPhotos`; `Pizza` + `Restaurantes` não usa nearby como fonte da união; mapper: termo livre vazio, `restaurante`→`restaurant`).
- [x] C4: Página local incompleta chama `textSearchWithoutPhotos` (não o `textSearch` que baixa foto de cada hit). Depois de `saveIfAbsent`, os hits Google voltam por `findPlacesByGooglePlaceIds`. Hits com `googlePlaceId` já gravado reusam a linha, o `id` e a foto locais.
  - Prova: `./mvnw test -Dtest=SearchPhotoRefetchHttpPostgresTest,GooglePlacesAdapterTest,GooglePlacesAdapterMockTest,SearchPlacesServiceTest` (página local com 5 itens: só `textSearchWithoutPhotos`; adapter/mock sem `getPlacePhotos` e adapter ainda chama `textSearchQuery`; hit já gravado com foto local não dispara `fetchListPhoto` e a resposta traz o base64 do banco).
- [x] C5: Depois da ordenação e da paginação, a busca baixa foto de lista só das linhas da página atual que ainda não têm banner, dentro de `voy.places.search.photo-budget-ms`. Hit fora da página não dispara download. Foto nova é gravada em `place_photos` (único por `(place_id, photo_reference)` da V42); referência já gravada não reinsere. Estouro do orçamento devolve o lugar sem foto e a lista segue 200.
  - Prova: `./mvnw test -Dtest=SearchPhotoRefetchHttpPostgresTest,SearchPlacesServiceTest` (HTTP: Google com mais hits do que a página, `fetchListPhoto` só nos ids da página sem foto, linha gravada em `place_photos`, segunda gravação da mesma referência não falha; service: orçamento estourado devolve 200 sem banner e não chama `fetchListPhoto` para hit fora da página).
- [x] C6: `PlaceResponse.photo` permanece base64 cru, sem API key e sem galeria. Esta issue não troca o campo para URL.
  - Prova: `./mvnw test -Dtest=PlaceResponseTest,SearchPhotoRefetchHttpPostgresTest` (`photo` casa `^[A-Za-z0-9+/=]+$`, sem `key=`, `photos` omitido).
- [x] C7: Raio 5 km, `types`, ordenação, page size 20, 204 vazio e 200 de fim de página permanecem. Token e ordem da página 2 não são reescritos aqui (#94).
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest,SearchPlacesRadiusIntegrationTest,PlaceSearchControllerTest` (service/radius: 5 km, filtro `types`, ordenação, skip com página cheia; controller: 204, 200 vazio de continuação, 400 de parâmetro, binding de `types`/`ordination`. `PlaceSearchControllerTest` mocka o UseCase e não fecha raio sozinho).
- [x] C8: `/discover`, `/recommendations` e o attach de foto do fallback V2 não mudam (#98). Nearby V1 não muda.
  - Prova: `git diff develop...HEAD -- src/main/java/br/voy/domain/service/DiscoverPlacesService.java src/main/java/br/voy/domain/service/GetRecommendedPlacesService.java src/main/java/br/voy/domain/service/GoogleFallbackService.java src/main/java/br/voy/domain/service/GetNearbyPlacesService.java` vazio; `./mvnw test -Dtest=DiscoverPlacesServiceTest,GetRecommendedPlacesServiceTest,GoogleFallbackServiceTest,GetNearbyPlacesServiceTest`
- [x] C9: Nenhuma migration V1–V46 é editada. Esta issue não adiciona V47.
  - Prova: `git diff develop...HEAD -- src/main/resources/db/migration` vazio
- [x] C10: Provas HTTP da issue contra Postgres migrado pelo Flyway. Mockito ou H2 sozinhos não fecham os critérios 1, 2, 4 e 5.
  - Prova: `./mvnw test -Dtest=SearchPhotoRefetchHttpPostgresTest` com `IT_DATASOURCE_*` e schema Flyway real. `SearchPlacesRadiusIntegrationTest` e `PlaceSearchControllerTest` usam H2 e não fecham C1, C2, C4 nem C5.
- [x] C11: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção do diff de `src/main` e `wc -l` nos arquivos do Landing
- [x] C12: `./mvnw clean verify` verde com `IT_DATASOURCE_*`. `ArchitectureFitnessTest` verde.
  - Prova: `./mvnw clean verify` e `./mvnw test -Dtest=ArchitectureFitnessTest,ApiDocumentationValidatorTest,OpenApiDocsSmokeTest`

## Handoff

- Plano: specs/92-search-photo-refetch/plan.md
- Landing: `SearchPlacesService`, `PlaceSearchFilterMapper`, `GooglePlacesPort.textSearchWithoutPhotos`, `GooglePlacesAdapter` (`textSearchQuery` + `mapResultsWithoutPhotos`), `GooglePlacesAdapterMock`, `application.yaml` (`voy.places.search.photo-budget-ms`); OpenAPI da busca só se a descrição mudar; testes `SearchPlacesServiceTest`, `PlaceSearchFilterMapperTest`, `GooglePlacesAdapterTest`, `GooglePlacesAdapterMockTest`, `SearchPhotoRefetchHttpPostgresTest`, `SearchPlacesRadiusIntegrationTest`, `PlaceSearchControllerTest`, `PlaceResponseTest`
- Fora de escopo: paginação/#94, token inválido/#86, fotos de discover e recommendations/#98, `GoogleFallbackService`, nearby V1, troca de `photo` para URL, `HardExclusionPolicy` na busca, quota Google na busca, migration V47, app mobile, `varchar(50)`/#91
- Verificador: `/speckit.verify` numa sessão que não implementou este código
